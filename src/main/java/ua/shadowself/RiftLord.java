package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Володар розломів, останній ворог. Б'є ланцюгом здалеку, тягне до себе, прориває землю під ногами,
 * а насамкінець відкриває безодню. Кожен прийом видно за пів секунди й більше: на грудях спалахує розлом.
 */
public class RiftLord extends HostileEntity {
    private static final TrackedData<Integer> PHASE = DataTracker.registerData(RiftLord.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(RiftLord.class, TrackedDataHandlerRegistry.INTEGER);
    /** Скільки тіків він виходить із розлому; стільки ж триває перехід між фазами. */
    public static final int RISE = 60, TURN = 46;
    public static final double SIZE = 2.1;
    /** Більше за один удар із нього не зняти: бій має бути боєм. */
    private static final float MOST = 48;

    private enum Trick {
        SWEEP(15, 18), BACK(9, 16), SLAM(20, 26), ROUND(18, 30), HOOK(16, 34), HOLES(16, 34), CALL(18, 40), ABYSS(26, 60), STOMP(18, 30), STAR(22, 32), HANDS(16, 30), PRISON(24, 44), ROCKS(20, 36), THRICE(20, 34), BOND(24, 40);

        final int warn, rest;

        Trick(int warn, int rest) {
            this.warn = warn;
            this.rest = rest;
        }
    }

    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.lord"), BossBar.Color.BLUE, BossBar.Style.NOTCHED_12);
    private UUID owner;
    private Trick trick, wish;
    private int rest = 30, step, turning, busy, stuck, bonded;
    private ServerPlayerEntity prey;
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private boolean winded;
    /** Котрий тік потрійного змаху триває; -1 - жодного. Для перевірки. */
    public volatile int beat = -1;
    private final Wits.Mind mind = new Wits.Mind(this);
    private Vec3d home = Vec3d.ZERO;

    public RiftLord(EntityType<? extends RiftLord> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 500;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 1000)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 14)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 12)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.6)
                .add(EntityAttributes.GENERIC_SCALE, SIZE);
    }

    /** Веде облогу: стоїть оддалік і наказує, доки не прийде його черга; тоді б'ється не до смерті, а до відступу. */
    Siege siege;
    private boolean commands;

    static RiftLord commander(ServerWorld w, Siege s, Vec3d at, Vec3d heart, float health) {
        RiftLord l = new RiftLord(ModEntities.LORD, w);
        l.siege = s;
        l.commands = true;
        l.home = at;
        Vec3d face = heart.subtract(at);
        l.refreshPositionAndAngles(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-face.x, face.z)), 0);
        l.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(health);
        l.addCommandTag("shadowself.met"); // його силу вже порахувала облога
        l.setHealth(l.getMaxHealth());
        l.turning = RISE;
        l.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.CHAIN, 3, 0));
        l.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        w.spawnEntity(l);
        ShadowLogic.fx(l, Net.Fx.at(Net.FX_PUDDLE, at, 6, 4, RISE + 30));
        ShadowLogic.sound(l, ModSounds.RIFT, 0.45f);
        return l;
    }

    /** Спускається сам: туди, де найслабше. */
    void charge(Vec3d at) {
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 4, 4, 30));
        refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
        commands = false;
        turning = RISE / 2;
        rest = 20;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 6, 4, 50));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at, 10, 4, 22));
        ShadowLogic.sound(this, SoundEvents.ENTITY_WITHER_SPAWN, 0.6f);
    }

    boolean commands() {
        return commands;
    }

    public static RiftLord rise(ServerPlayerEntity p, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        RiftLord s = new RiftLord(ModEntities.LORD, w);
        s.owner = p.getUuid();
        s.home = at;
        Vec3d face = p.getPos().subtract(at);
        s.refreshPositionAndAngles(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-face.x, face.z)), 0);
        s.setHealth(s.getMaxHealth());
        s.turning = RISE;
        s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.CHAIN, 3, 0));
        s.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        w.spawnEntity(s);
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_PUDDLE, at, 6, 4, RISE + 30));
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_RING, at, 12, 4, 26));
        ShadowLogic.sound(s, ModSounds.RIFT, 0.45f);
        ShadowLogic.sound(s, SoundEvents.ENTITY_WITHER_SPAWN, 0.55f);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(PHASE, 1);
        b.add(WINDUP, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 40));
    }

    public int phase() {
        return dataTracker.get(PHASE);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int left) {
        dataTracker.set(PHASE, 2);
        dataTracker.set(WINDUP, left);
    }

    /** Скільки лишилось до удару; 0 - не замахується. */
    public int windup() {
        return dataTracker.get(WINDUP);
    }

    private ServerPlayerEntity foe(ServerWorld w) {
        ServerPlayerEntity p = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
        return p == null || p.getWorld() != w ? null : p;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        if (siege != null && !siege.alive()) {
            ShadowLogic.puff(this, 40);
            discard();
            return;
        }
        if (commands) {
            getNavigation().stop();
            bar.setVisible(false);
            if (turning > 0) turning--;
            face(siege.heart(), 6);
            return;
        }
        bar.setVisible(true);
        if (siege != null && getHealth() < getMaxHealth() * 0.08f) {
            siege.yields(this);
            return;
        }
        ServerPlayerEntity p = foe(w);
        List<ServerPlayerEntity> all = all();
        if (siege != null && all.isEmpty()) {
            getNavigation().stop();
            return;
        }
        if (all.isEmpty() && (p == null || !p.isAlive() || p.isSpectator() || squaredDistanceTo(p) > 90 * 90)) { // доки хтось із гурту стоїть, бій триває
            leave(w);
            return;
        }
        mind.tick();
        if (!all.isEmpty() && (prey == null || !all.contains(prey) || windup() == 0 && busy == 0 && plan.isEmpty() && age % 70 == 0)) prey = all.size() == 1 ? all.get(0) : Wits.pick(this, 64, q -> q == prey ? 2 : 0); // не вчепиться в когось одного
        if (prey != null && all.contains(prey)) p = prey;
        setTarget(p.isCreative() ? null : p);
        setAttacking(true);
        bar.setPercent(getHealth() / getMaxHealth());
        if (turning > 0) {
            getNavigation().stop();
            face(p, 20);
            if (--turning == 0 && phase() == 1) ShadowLogic.act(this, Act.ROAR);
            return;
        }
        float part = getHealth() / getMaxHealth();
        int phase = part > 0.66f ? 1 : part > 0.33f ? 2 : 3;
        if (phase > phase()) {
            turn(w, p, phase);
            return;
        }
        if (busy > 0) {
            busy--;
            face(p, trick == Trick.ABYSS ? 4 : 9);
            return;
        }
        double far = distanceTo(p);
        if (windup() > 0) {
            getNavigation().stop();
            face(p, 12);
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            if (trick == Trick.THRICE && left == 9) ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(0, 1.6, 0), 9, 4, 10));
            if (left == 0) {
                if (trick != Trick.BACK) mind.next();
                perform(w, p);
            }
            return;
        }
        // Тримається на відстані ланцюга: ближче сам не лізе, далеко не відпускає
        if (far > 6.5) {
            getNavigation().startMovingTo(p, far > 16 ? 1.5 : 1.1);
            stuck = getNavigation().isIdle() || horizontalCollision ? stuck + 1 : Math.max(0, stuck - 1);
        } else getNavigation().stop();
        face(p, 14);
        if (far > 30 || stuck > 60) { // загнали в яму чи стрибнули на вежу: виходить із власної калюжі поруч
            stuck = 0;
            step(w, p);
            return;
        }
        if (!plan.isEmpty()) { // зв'язка
            rest = 0;
            trick = plan.poll();
            dataTracker.set(WINDUP, Math.max(9, Math.round(trick.warn * (Wits.level(this) > 1 ? 0.6f : 0.75f))));
            ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.6f);
            return;
        }
        if (winded) { // остання крапля впала: спирається на ланцюг і дихає
            winded = false;
            mind.tires(Wits.BREATH + 10);
            busy = 34;
            rest = 10;
            ShadowLogic.sound(this, SoundEvents.ENTITY_RAVAGER_STUNNED, 0.6f);
            return;
        }
        if (--rest > 0) return;
        boolean asked = wish != null;
        trick = pick(p, far);
        if (!asked) combo(trick);
        if (!asked && all.size() > 1 && Wits.level(this) > 0 && bonded <= 0 && step % 4 == 3) trick = Trick.BOND;
        mind.tries(trick);
        dataTracker.set(WINDUP, trick.warn);
        ShadowLogic.sound(this, trick == Trick.ABYSS ? ModSounds.CHARGE : ModSounds.FLOW_IN, 0.5f);
        if (trick == Trick.HOLES) holes(w, p);
    }

    /** Замовити прийом за назвою: для перевірки в грі. */
    public void wish(String name) {
        plan.clear();
        winded = false;
        wish = Trick.valueOf(name);
        rest = Math.min(rest, 2);
    }

    public static List<String> tricks() {
        List<String> names = new ArrayList<>();
        for (Trick t : Trick.values()) names.add(t.name());
        return names;
    }

    private static final Trick[][] COMBOS = {{Trick.SWEEP, Trick.SLAM}, {Trick.HOOK, Trick.ROUND}, {Trick.STOMP, Trick.STAR}, {Trick.SLAM, Trick.STOMP, Trick.ROUND}, {Trick.ROCKS, Trick.HOOK, Trick.STAR}, {Trick.HANDS, Trick.THRICE},
            {Trick.THRICE, Trick.SLAM}, {Trick.ROUND, Trick.THRICE, Trick.STOMP}};

    /** Усі, хто з ним б'ється: удари дістають кожного, а не лише того, хто його покликав. */
    private List<ServerPlayerEntity> all() {
        return Wits.party(this, 64);
    }

    private void combo(Trick first) {
        if (random.nextFloat() > Wits.eager(this, 0.12f * phase())) return;
        List<Trick[]> can = new ArrayList<>();
        for (Trick[] c : COMBOS) if (c[0] == first && c.length <= phase() + 1) can.add(c);
        if (!can.isEmpty()) plays(can.get(random.nextInt(can.size())));
    }

    private void plays(Trick[] c) {
        plan.clear();
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        winded = true;
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i) {
        plays(COMBOS[i % COMBOS.length]);
        plan.addFirst(COMBOS[i % COMBOS.length][0]);
    }

    public boolean gasps() {
        return mind.spent();
    }

    private Trick pick(ServerPlayerEntity p, double far) {
        if (wish != null) {
            Trick t = wish;
            wish = null;
            return t;
        }
        int phase = phase(), turn = step++;
        if (phase == 3 && turn % 6 == 2) return Trick.ABYSS;
        if (phase >= 2 && turn % 5 == 1) return Trick.HOLES;
        if (phase == 3 && turn % 6 == 5) return Trick.PRISON;
        if (turn % 7 == 4 && shades() < 3) return Trick.CALL;
        List<Trick> can = new ArrayList<>();
        if (far > 9) can.addAll(List.of(Trick.SLAM, Trick.HOOK, Trick.HOOK, Trick.STOMP, Trick.ROCKS));
        else if (far < 3.4) can.addAll(List.of(Trick.SWEEP, Trick.ROUND, Trick.THRICE, Trick.STAR));
        else can.addAll(List.of(Trick.THRICE, Trick.SWEEP, Trick.SWEEP, Trick.SLAM, Trick.ROUND, Trick.STAR, Trick.STOMP));
        if (phase >= 2) can.addAll(List.of(Trick.HANDS, Trick.HANDS, Trick.HOOK));
        can.removeIf(t -> t == trick);
        if (Wits.level(this) > 0 && Wits.hides(p)) can.addAll(List.of(Trick.STOMP, Trick.HANDS)); // від цього щит не рятує
        return Sense.taste(mind, can, random);
    }

    private int shades() {
        return getWorld().getEntitiesByClass(RiftShade.class, getBoundingBox().expand(40), e -> true).size();
    }

    private void face(Vec3d at, float most) {
        Vec3d to = at.subtract(getPos());
        float yaw = net.minecraft.util.math.MathHelper.stepUnwrappedAngleTowards(bodyYaw, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void face(LivingEntity e, float most) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        float want = (float) Math.toDegrees(Math.atan2(-dx, dz)), by = net.minecraft.util.math.MathHelper.clamp(net.minecraft.util.math.MathHelper.wrapDegrees(want - getYaw()), -most, most);
        setYaw(getYaw() + by);
        setBodyYaw(getYaw());
        setHeadYaw(getYaw());
        setPitch((float) -Math.toDegrees(Math.atan2(e.getEyeY() - getEyeY(), Math.sqrt(dx * dx + dz * dz))));
    }

    // ---- Прийоми ----

    private void later(int ticks, Runnable what) {
        ShadowTasks.run(t -> {
            if (!isAlive() || isRemoved()) return false;
            if (t < ticks) return true;
            what.run();
            return false;
        });
    }

    private Vec3d front() {
        return Vec3d.fromPolar(0, getYaw());
    }

    /** Чи стоїть гравець у смузі ланцюга: cos - ширина дуги. */
    private boolean reaches(ServerPlayerEntity p, double reach, double cos) {
        Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
        double far = to.length();
        return Math.abs(p.getY() - getY()) < 4 && far < reach && (far < 1.6 || to.normalize().dotProduct(front()) > cos);
    }

    private void hurt(LivingEntity p, float damage, double knock) {
        if (!p.damage(getDamageSources().mobAttack(this), damage)) return;
        p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        p.velocityModified = true;
    }

    /** Ланцюг летить на висоті пояса: хто ліг чи проїхався підкатом, того він мине. */
    private static boolean ducks(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        return d.has(ShadowData.LOW) || d.has(ShadowData.PRONE) || d.has(ShadowData.PUDDLE) || p.isInSneakingPose();
    }

    private void perform(ServerWorld w, ServerPlayerEntity p) {
        float more = phase() == 3 ? 1.25f : phase() == 2 ? 1.1f : 1;
        rest = Wits.rest(this, Math.max(8, trick.rest - phase() * 5));
        busy = 12;
        switch (trick) {
            case SWEEP, BACK -> {
                boolean back = trick == Trick.BACK;
                ShadowLogic.act(this, back ? Act.CHAIN_BACK : Act.CHAIN_SWEEP);
                ShadowLogic.sound(this, ModSounds.SWING, 0.5f);
                later(4, () -> {
                    for (ServerPlayerEntity q : all()) if (reaches(q, 9.5, 0.05) && !ducks(q)) hurt(q, 12 * more, 0.9);
                });
                if (!back) { // за першим махом одразу другий, у зворотний бік
                    trick = Trick.BACK;
                    later(11, () -> dataTracker.set(WINDUP, Trick.BACK.warn));
                }
            }
            case SLAM -> {
                ShadowLogic.act(this, Act.CHAIN_SLAM);
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.5f);
                Vec3d dir = front();
                later(5, () -> {
                    List<ServerPlayerEntity> under = new ArrayList<>();
                    for (ServerPlayerEntity q : all()) if (reaches(q, 11.5, 0.965)) {
                        under.add(q);
                        hurt(q, 19 * more, 0.6);
                    }
                    Vec3d tip = Skills.ground(w, getPos().add(dir.multiply(9.5)));
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, tip, 2.6f, 4, 24));
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, tip, 5, 4, 14));
                    ShadowLogic.sound(this, ModSounds.SLAM, 0.6f);
                    // Від удару землею йде хвиля: її перестрибують
                    for (ServerPlayerEntity q : all()) if (!under.contains(q) && q.isOnGround() && q.getPos().distanceTo(tip) < 5.2) hurt(q, 9 * more, 0.7);
                });
            }
            case ROUND -> {
                ShadowLogic.act(this, Act.CHAIN_ROUND);
                busy = 18;
                java.util.Map<UUID, Integer> hit = new java.util.HashMap<>();
                ShadowTasks.run(t -> {
                    if (!isAlive()) return false;
                    if (t < 4) return true;
                    if (t % 4 == 0) ShadowLogic.sound(this, ModSounds.SWING, 0.55f);
                    if ((t - 4) % 4 == 0) for (ServerPlayerEntity q : all()) if (hit.getOrDefault(q.getUuid(), 0) < 2 && reaches(q, 9, -1) && !ducks(q)) {
                        hit.merge(q.getUuid(), 1, Integer::sum);
                        hurt(q, 11 * more, 1);
                    }
                    return t < 12;
                });
            }
            case HOOK -> hook(w, p, more);
            case HOLES -> busy = 6;
            case CALL -> {
                ShadowLogic.act(this, Act.ROAR);
                ShadowLogic.sound(this, ModSounds.RIFT, 0.8f);
                RiftShade.Kind[] kinds = phase() == 1 ? new RiftShade.Kind[]{RiftShade.Kind.STALKER, RiftShade.Kind.STALKER}
                        : phase() == 2 ? new RiftShade.Kind[]{RiftShade.Kind.STALKER, RiftShade.Kind.ARCHER, RiftShade.Kind.STALKER} : new RiftShade.Kind[]{RiftShade.Kind.BRUTE, RiftShade.Kind.STALKER, RiftShade.Kind.ARCHER};
                for (int i = 0; i < kinds.length; i++) {
                    double a = Math.toRadians(getYaw()) + (i - 1) * 1.1;
                    Vec3d at = Skills.ground(w, getPos().add(-Math.sin(a) * 4, 0, Math.cos(a) * 4));
                    RiftShade s = RiftShade.create(w, kinds[i], 34, at);
                    s.setYaw(getYaw());
                    w.spawnEntity(s);
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.4f, 4, 30));
                }
            }
            case ABYSS -> abyss(w, p);
            case STOMP -> stomp(w, p, more);
            case STAR -> star(w, p, more);
            case HANDS -> hands(w, p, more);
            case PRISON -> prison(w, p, more);
            case ROCKS -> rocks(w, p, more);
            case THRICE -> thrice(w, more);
            case BOND -> bond(w, p);
        }
    }

    /** Тричі довкола себе: угорі, понизу, угорі. Від першого й третього пригинаються, другий перестрибують. */
    private void thrice(ServerWorld w, float more) {
        busy = 40;
        beat = 0;
        ShadowTasks.run(t -> {
            if (!isAlive()) return false;
            beat = t < 34 ? t : -1;
            int i = t / 12, k = t % 12;
            boolean low = i == 1;
            if (k == 0) {
                if (low) ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(0, 0.1, 0), 9.4f, 4, 13)); // понизу біжить світла смуга
                else if (i > 0) ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(0, 1.6, 0), 9, 4, 10));
                ShadowLogic.sound(this, ModSounds.SWING, low ? 0.4f : 0.7f);
            }
            if (k == 3) ShadowLogic.act(this, i % 2 == 0 ? Act.CHAIN_ROUND : Act.CHAIN_SWEEP);
            if (k == 9) for (ServerPlayerEntity q : all()) if (reaches(q, 9.2, -1) && (low ? q.isOnGround() || q.getY() < getY() + 0.35 : !ducks(q))) hurt(q, 10 * more, 0.5);
            return t < 34;
        });
    }

    /** Скувати двох одним ланцюгом. Розійдуться - він стягне їх і вдарить; постоять поруч - розв'яжеться, і Володар похитнеться. */
    private void bond(ServerWorld w, ServerPlayerEntity p) {
        ServerPlayerEntity o = null;
        for (ServerPlayerEntity q : all()) if (q != p && (o == null || q.squaredDistanceTo(p) < o.squaredDistanceTo(p))) o = q;
        if (o == null) return;
        ServerPlayerEntity other = o;
        ShadowLogic.act(this, Act.CHAIN_CAST);
        ShadowLogic.sound(this, ModSounds.HOOK, 0.5f);
        busy = 26;
        bonded = 200;
        Wits.bond(w, p, other, 0x5FE0C8, 200);
        for (ServerPlayerEntity q : List.of(p, other)) ShadowLogic.say(q, "lord_bond");
        int[] near = {0}, strain = {0};
        ShadowTasks.run(t -> {
            bonded = 200 - t;
            boolean over = !isAlive() || !p.isAlive() || !other.isAlive() || p.getWorld() != w || other.getWorld() != w || p.isDisconnected() || other.isDisconnected();
            if (over || t >= 200) {
                Wits.bond(w, p, other, 0, 0);
                bonded = 0;
                return false;
            }
            Vec3d to = other.getPos().subtract(p.getPos());
            double far = to.length();
            if (far > 5.5) {
                Vec3d pull = to.normalize().multiply(Math.min(0.2, 0.05 * (far - 5)));
                p.addVelocity(pull.x, 0, pull.z);
                other.addVelocity(-pull.x, 0, -pull.z);
                p.velocityModified = other.velocityModified = true;
                if (strain[0]++ % 20 == 3) for (ServerPlayerEntity q : List.of(p, other)) { // натягнувся - смикнув
                    hurt(q, 4, 0);
                    ShadowLogic.sound(q, ModSounds.HOOK, 1.3f);
                }
            }
            near[0] = far < 2.6 ? near[0] + 1 : Math.max(0, near[0] - 1);
            if (near[0] < 24) return true;
            Wits.bond(w, p, other, 0, 0); // стали поруч: ланцюг обвис і розв'язався
            bonded = 0;
            plan.clear();
            winded = false;
            dataTracker.set(WINDUP, 0);
            mind.tires(Wits.BREATH + 30);
            busy = Math.max(busy, 50);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 2, 0), 4, 4, 16));
            ShadowLogic.sound(this, ModSounds.BURST, 0.7f);
            for (ServerPlayerEntity q : List.of(p, other)) ShadowLogic.say(q, "lord_bond_broken");
            return false;
        });
    }

    /** Зринає вгору й падає туди, де ти стоятимеш; від удару двома кільцями йде хвиля. */
    private void stomp(ServerWorld w, ServerPlayerEntity p, float more) {
        ShadowLogic.act(this, Act.MORPH_SWORD);
        ShadowLogic.sound(this, ModSounds.WHOOSH, 0.4f);
        ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 2, 4, 26));
        Vec3d at = Skills.ground(w, Blows.ahead(p, 14));
        if (!w.isSpaceEmpty(this, getBoundingBox().offset(at.subtract(getPos())))) at = getPos();
        Vec3d land = at, from = getPos();
        busy = 46;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, land, 3.4f, 4, 34));
        ShadowTasks.run(t -> {
            if (!isAlive()) return false;
            fallDistance = 0;
            if (t < 20) { // дуга рахується сама: стелі й фізика її не зіб'ють
                float k = (t + 1) / 20f;
                Vec3d next = from.lerp(land, k).add(0, 5.2 * Math.sin(k * Math.PI), 0);
                setVelocity(next.subtract(getPos()));
                velocityModified = true;
                setNoGravity(true);
                return true;
            }
            setNoGravity(false);
            setVelocity(Vec3d.ZERO);
            refreshPositionAndAngles(land.x, land.y, land.z, getYaw(), 0);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, land, 3.2f, 4, 24));
            for (ServerPlayerEntity q : all()) if (q.squaredDistanceTo(land) < 3.6 * 3.6) hurt(q, 17 * more, 1.1);
            Blows.quake(this, land, 12, 22, 4, e -> hurt(e, 10 * more, 0.8));
            if (phase() >= 2) later(12, () -> Blows.quake(this, land, 12, 22, 4, e -> hurt(e, 10 * more, 0.8)));
            return false;
        });
    }

    /** Земля лускає зіркою: борозни йдуть від нього на всі боки, а за мить - поміж ними. */
    private void star(ServerWorld w, ServerPlayerEntity p, float more) {
        ShadowLogic.act(this, Act.MORPH_GAUNTLETS);
        ShadowLogic.sound(this, ModSounds.SLAM, 0.5f);
        busy = 34;
        int rays = phase() == 1 ? 6 : 8;
        float turn = getYaw();
        Vec3d from = getPos();
        for (int wave = 0; wave < 2; wave++) {
            float shift = wave * 180f / rays;
            later(wave * 15, () -> {
                Set<LivingEntity> done = new HashSet<>();
                if (shift > 0) {
                    ShadowLogic.act(this, Act.MORPH_GAUNTLETS);
                    ShadowLogic.sound(this, ModSounds.SLAM, 0.6f);
                }
                for (int i = 0; i < rays; i++) Blows.furrow(this, from, turn + shift + i * 360f / rays, 8, 1.7, 1.05f, 4, done, e -> {
                    hurt(e, 11 * more, 0.1);
                    e.addVelocity(0, 0.45, 0);
                    e.velocityModified = true;
                });
            });
        }
    }

    /** Руки зі спини б'ють землю по черзі туди, де ти щойно був. */
    private void hands(ServerWorld w, ServerPlayerEntity p, float more) {
        int count = phase() == 3 ? 5 : 3;
        busy = count * 11 + 10;
        ShadowTasks.run(t -> {
            if (!isAlive() || p.getWorld() != w) return false;
            if (t % 11 != 0) return true;
            int i = t / 11;
            ShadowLogic.act(this, i % 2 == 0 ? Act.PUNCH : Act.MORPH_GAUNTLETS);
            Vec3d at = Skills.ground(w, i % 2 == 0 ? p.getPos() : Blows.ahead(p, 12));
            Blows.burst(this, at, 2.5f, 15, 4, e -> {
                hurt(e, 12 * more, 0.2);
                e.addVelocity(0, 0.55, 0);
                e.velocityModified = true;
            });
            return i + 1 < count;
        });
    }

    /** В'язниця: кільце шипів стискається довкола тебе, але в ньому завжди є просвіт. */
    private void prison(ServerWorld w, ServerPlayerEntity p, float more) {
        ShadowLogic.act(this, Act.AWAKEN);
        ShadowLogic.sound(this, ModSounds.RIFT, 0.6f);
        Vec3d c = Skills.ground(w, p.getPos());
        double gap = random.nextDouble() * Math.PI * 2;
        busy = 40;
        java.util.Map<UUID, Integer> hit = new java.util.HashMap<>();
        ShadowTasks.run(t -> {
            if (!isAlive() || p.getWorld() != w) return false;
            if (t % 9 != 0) return true;
            int ring = t / 9;
            double r = 7.6 - ring * 1.75;
            int n = Math.max(5, (int) (Math.PI * 2 * r / 1.7));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                if (Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees((float) Math.toDegrees(a - gap))) < 32) continue;
                Vec3d at = Skills.ground(w, c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, at, 0.95f, 4, 26));
                for (ServerPlayerEntity q : all()) if (hit.getOrDefault(q.getUuid(), 0) < 3 && q.getPos().subtract(at).horizontalLength() < 1.35 && Math.abs(q.getY() - at.y) < 1.4) {
                    hit.merge(q.getUuid(), 1, Integer::sum);
                    hurt(q, 9 * more, 0.1);
                }
            }
            w.playSound(null, c.x, c.y, c.z, ModSounds.SPIKES, net.minecraft.sound.SoundCategory.HOSTILE, 1.2f, 0.7f + 0.1f * ring);
            if (ring < 3) return true;
            Blows.burst(this, c, 2.7f, 16, 4, e -> hurt(e, 15 * more, 0.3)); // хто лишився всередині
            return false;
        });
    }

    /** Три брили підряд: дві в тебе, одна туди, куди біжиш. */
    private void rocks(ServerWorld w, ServerPlayerEntity p, float more) {
        busy = 34;
        ShadowTasks.run(t -> {
            if (!isAlive() || p.getWorld() != w) return false;
            if (t % 9 != 0) return true;
            ShadowLogic.act(this, Act.THROW);
            Blows.lump(this, Skills.ground(w, t == 9 ? Blows.ahead(p, 22) : Blows.ahead(p, 6)), 2.4f, 4, e -> hurt(e, 12 * more, 0.8));
            return t < 18;
        });
    }

    /** Гак: хто не ухилився, того підтягує впритул, а там уже чекає помах. */
    private void hook(ServerWorld w, ServerPlayerEntity p, float more) {
        ShadowLogic.act(this, Act.CHAIN_CAST);
        ShadowLogic.sound(this, ModSounds.HOOK, 0.6f);
        double far = distanceTo(p);
        int fly = Chains.flight(far);
        busy = fly + 14;
        ShadowLogic.fx(this, new Net.Fx(Net.FX_CHAIN, getId(), p.getX(), p.getY() + 1, p.getZ(), p.getId(), fly + 9, fly + 16));
        boolean[] caught = {false};
        ShadowTasks.run(t -> {
            if (!isAlive() || !p.isAlive() || p.getWorld() != w) return false;
            if (t < fly) return true;
            if (t == fly) {
                ShadowData d = ShadowData.get(p);
                caught[0] = p.canSee(this) && w.getTime() > d.dodgeUntil && p.squaredDistanceTo(this) < 26 * 26 && p.damage(getDamageSources().mobAttack(this), 6 * more);
                if (!caught[0]) return false;
                ShadowLogic.act(this, Act.CHAIN_HAUL);
                ShadowLogic.sound(p, ModSounds.BIND, 0.8f);
            }
            Vec3d way = getPos().subtract(p.getPos());
            double left = way.horizontalLength();
            if (left < 3.6) return false;
            p.setVelocity(way.x / left * 0.95, t == fly ? 0.3 : p.getVelocity().y, way.z / left * 0.95);
            p.velocityModified = true;
            p.fallDistance = 0;
            return t < fly + 10;
        });
        trick = Trick.SWEEP;
        later(fly + 13, () -> {
            if (caught[0]) dataTracker.set(WINDUP, 10);
        });
    }

    /** Земля темніє під ногами й довкола, а за мить звідти вибиває шипи. */
    private void holes(ServerWorld w, ServerPlayerEntity p) {
        int count = phase() == 3 ? 7 : 5, wait = 24;
        List<Vec3d> spots = new ArrayList<>();
        Vec3d lead = p.getPos().add(p.getVelocity().multiply(6, 0, 6));
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = i == 0 ? 0 : 2.8 + random.nextDouble() * 3.4;
            Vec3d at = Skills.ground(w, (i == 1 ? lead : p.getPos()).add(Math.cos(a) * r, 0, Math.sin(a) * r));
            spots.add(at);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 2.1f, 4, wait + 14));
        }
        later(wait, () -> {
            java.util.Set<UUID> hit = new HashSet<>();
            for (Vec3d at : spots) {
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, at, 1.9f, 4, 20));
                for (ServerPlayerEntity q : all()) if (!hit.contains(q.getUuid()) && Math.abs(q.getY() - at.y) < 2.2 && q.getPos().subtract(at).horizontalLength() < 2.2) {
                    hit.add(q.getUuid());
                    hurt(q, 13, 0.2);
                    q.addVelocity(0, 0.5, 0);
                    q.velocityModified = true;
                }
            }
            ShadowLogic.sound(p, ModSounds.SPIKES, 0.7f);
        });
    }

    /** Безодня: усе тягне до грудей Володаря, а насамкінець розривається. Рятує відстань, ривок або стіна. */
    private void abyss(ServerWorld w, ServerPlayerEntity p) {
        int lasts = 58;
        busy = lasts + 8;
        ShadowLogic.act(this, Act.ROAR);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 8, 4, lasts + 10));
        ShadowLogic.sound(this, ModSounds.RIFT, 0.4f);
        ShadowTasks.run(t -> {
            if (!isAlive() || p.getWorld() != w) return false;
            dataTracker.set(WINDUP, Math.max(1, lasts - t));
            if (t < lasts) {
                for (ServerPlayerEntity q : all()) {
                    double far = distanceTo(q);
                    if (far >= 24 || far <= 2 || w.getTime() <= ShadowData.get(q).dodgeUntil) continue;
                    Vec3d way = getPos().subtract(q.getPos()).multiply(1, 0, 1).normalize().multiply(0.075 + 0.05 * t / lasts);
                    q.addVelocity(way.x, 0, way.z);
                    q.velocityModified = true;
                }
                if (t % 14 == 0) ShadowLogic.sound(this, ModSounds.HEARTBEAT, 0.7f);
                return true;
            }
            dataTracker.set(WINDUP, 0);
            for (ServerPlayerEntity q : all()) if (distanceTo(q) < 8.5) hurt(q, 26, 1.8);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.8, 0), 8.5f, 4, 18));
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 9, 4, 16));
            ShadowLogic.sound(this, ModSounds.BURST, 0.4f);
            return false;
        });
    }

    /** Пірнає у власну калюжу й виходить поруч із гравцем. */
    private void step(ServerWorld w, ServerPlayerEntity p) {
        for (int i = 0; i < 12; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            Vec3d at = Skills.ground(w, p.getPos().add(Math.cos(a) * 6, 0, Math.sin(a) * 6));
            if (!w.isSpaceEmpty(this, getBoundingBox().offset(at.subtract(getPos())))) continue;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 3, 4, 24));
            refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 3, 4, 30));
            ShadowLogic.sound(this, ModSounds.STEP, 0.5f);
            rest = 16;
            return;
        }
    }

    private void turn(ServerWorld w, ServerPlayerEntity p, int phase) {
        dataTracker.set(PHASE, phase);
        dataTracker.set(WINDUP, 0);
        plan.clear();
        winded = false;
        mind.breaks();
        turning = TURN;
        rest = 12;
        step = phase == 3 ? 2 : 1; // нова фаза починається зі свого нового прийому
        getNavigation().stop();
        p.sendMessage(Text.translatable("msg.shadowself.lord_phase" + phase).withColor(ShadowSelf.TEAL), true);
        Lore.say(p, phase == 2 ? Lore.Line.VERES_2 : Lore.Line.VERES_3);
        ShadowLogic.act(this, Act.ROAR);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 2, 0), 7, 4, 18));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 10, 4, 20));
        ShadowLogic.sound(this, SoundEvents.ENTITY_WITHER_AMBIENT, 0.5f);
        if (distanceTo(p) < 8) {
            Vec3d out = p.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
            p.addVelocity(out.x * 1.3, 0.45, out.z * 1.3);
            p.velocityModified = true;
        }
        if (phase == 3) p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 80, 0, false, false));
    }

    /** Гравець упав чи втік: Володар іде, а печатка повертається до господаря. */
    private void leave(ServerWorld w) {
        ServerPlayerEntity p = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
        if (p != null) {
            refund(p);
            ShadowLogic.say(p, "lord_left");
            Lore.say(p, Lore.Line.VERES_LEFT);
        }
        for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(48), e -> true)) s.discard();
        ShadowLogic.puff(this, 40);
        discard();
    }

    /**
     * Гравець міг опинитись так далеко, що місце бою вже й не тікає: тоді Володар сам нічого не помітить,
     * тож за ним стежить і гравець.
     */
    static void watch(ServerPlayerEntity p, ShadowData d) {
        RiftLord l = d.lord;
        if (l != null && (l.isRemoved() || l.getWorld() != p.getWorld() || l.squaredDistanceTo(p) > 90 * 90)) l.leave((ServerWorld) l.getWorld());
    }

    static void refund(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (d.lord == null) return;
        d.lord = null;
        ItemStack seal = new ItemStack(ModItems.LORD_SEAL);
        if (p.isAlive() && p.getInventory().insertStack(seal)) return;
        for (int i = 0; i < d.pocket.size(); i++) if (d.pocket.getStack(i).isEmpty()) { // у кишені тіні воно не згубиться навіть після смерті
            d.pocket.setStack(i, seal);
            return;
        }
        p.dropItem(seal, false);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if ((turning > 0 || commands) && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (siege != null && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) amount = Math.min(amount, Math.max(0.1f, getHealth() - 1)); // з облоги він відступає, а не гине
        if (source.isIn(DamageTypeTags.IS_FALL) || source.isIn(DamageTypeTags.IS_FIRE) || source.isIn(DamageTypeTags.IS_DROWNING)) return false;
        if (!source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) amount = Math.min(MOST, amount);
        return super.damage(source, mind.hurts(amount));
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
        if (!(getWorld() instanceof ServerWorld w)) return;
        for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(48), e -> true)) s.kill();
        dropStack(new ItemStack(ModItems.DARK_MATTER, 6));
        dropStack(new ItemStack(ModItems.CORE, 9));
        dropStack(new ItemStack(ModItems.ESSENCE, 16));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 2, 0), 9, 4, 26));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 14, 4, 30));
        ShadowLogic.sound(this, SoundEvents.ENTITY_WITHER_DEATH, 0.6f);
        ServerPlayerEntity p = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
        if (p == null) return;
        ShadowData d = ShadowData.get(p);
        d.lord = null;
        d.energy = d.maxEnergy();
        p.sendMessage(Text.translatable("msg.shadowself.lord_won").withColor(ShadowSelf.TEAL), false);
        Lore.say(p, Lore.Line.VERES_WON);
        Trophies.win(p, Path.LORD);
        ShadowLogic.addXp(p, d, 400);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if (!isAiDisabled()) bar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }
}
