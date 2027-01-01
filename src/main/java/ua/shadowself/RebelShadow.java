package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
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
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Власна тінь, що повстала. Знає ті самі прийоми, що й гравець:
 * крок за спину, ривок, списи з рук, двійники, а насамкінець крила й удар з неба.
 * Що ближче до кінця, то більше прийомів: одинадцять замість трьох.
 */
public class RebelShadow extends HostileEntity {
    private static final TrackedData<Integer> PHASE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> CLONE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Копія, що прикидається другом: чужа шкура, чуже ім'я, а власної тіні під ногами нема. */
    private static final TrackedData<Boolean> MIMIC = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Чия це тінь: вона носить його обличчя. */
    private static final TrackedData<Optional<UUID>> FACE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    private final ServerBossBar bar = new ServerBossBar(net.minecraft.text.Text.translatable("entity.shadowself.rebel"), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_6);
    private UUID owner;
    private int timer = 60, life = 500, leaping;
    /** Прийоми: warn - скільки видно позу до удару, phase - з якої фази його знають, near і far - звідки він має сенс. */
    private enum Trick {
        STEP(Skill.STEP, 9, 1, 0, 40), DASH(Skill.DASH, 9, 1, 3, 16), SPEARS(Skill.HARDEN, 9, 1, 4, 40), SERIES(Skill.LUNGE, 9, 1, 0, 4.5),
        WAVES(Skill.BLADE_WAVE, 12, 1, 3, 20), CLONES(Skill.GUARD, 8, 2, 0, 40), DIVE(Skill.MIRE, 10, 2, 0, 30), MIRROR(Skill.MIRROR, 7, 2, 0, 9),
        SKY(Skill.METEOR, 7, 3, 0, 40), HARVEST(Skill.SOUL_PULL, 14, 3, 0, 14), RAIN(Skill.RAIN, 12, 3, 4, 40),
        FACES(Skill.GUARD, 12, 4, 0, 40);

        final Skill pose;
        final int warn, phase;
        final double near, far;

        Trick(Skill pose, int warn, int phase, double near, double far) {
            this.pose = pose;
            this.warn = warn;
            this.phase = phase;
            this.near = near;
            this.far = far;
        }
    }

    /** Прийом, до якого тінь уже готується: поза видна за пів секунди до удару. */
    private Trick pending, before, wish;
    private int windup, sunk, mirror, busy, echoed;
    private ServerPlayerEntity prey;
    private long heard;
    /** Зв'язки: одне витікає з іншого, як у доброго бійця. */
    private static final Trick[][] COMBOS = {{Trick.STEP, Trick.SERIES}, {Trick.DASH, Trick.STEP, Trick.WAVES}, {Trick.SPEARS, Trick.DASH, Trick.SERIES}, {Trick.WAVES, Trick.DASH}, {Trick.SERIES, Trick.STEP, Trick.SPEARS},
            {Trick.DIVE, Trick.WAVES, Trick.DASH}, {Trick.CLONES, Trick.DIVE}, {Trick.HARVEST, Trick.SKY}, {Trick.RAIN, Trick.STEP, Trick.SERIES}, {Trick.SKY, Trick.SERIES, Trick.DASH, Trick.HARVEST}};
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private boolean winded;
    /** Скільки ударів зв'язки вже позаду: кожен наступний слабший за перший. */
    private int run;
    /** Скільки разів поспіль її вдарили: безкарно молотити вона не дасть. */
    private int mash;
    private long struck;
    private final Wits.Mind mind = new Wits.Mind(this);

    public RebelShadow(EntityType<? extends RebelShadow> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 80;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 320)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.31)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 8)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SCALE, 1.2);
    }

    public static RebelShadow rise(ServerPlayerEntity p, Vec3d at, boolean clone) {
        return rise(p, at, clone, null);
    }

    private static RebelShadow rise(ServerPlayerEntity p, Vec3d at, boolean clone, ServerPlayerEntity as) {
        ServerWorld w = p.getServerWorld();
        RebelShadow s = new RebelShadow(ModEntities.REBEL, w);
        s.owner = p.getUuid();
        s.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw() + 180, 0);
        s.dataTracker.set(CLONE, clone);
        s.dataTracker.set(FACE, Optional.of(p.getUuid()));
        if (clone) {
            s.base(EntityAttributes.GENERIC_MAX_HEALTH, 12);
            s.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3);
            s.base(EntityAttributes.GENERIC_SCALE, 0.9);
            s.experiencePoints = 0;
        }
        s.setHealth(s.getMaxHealth());
        s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(clone ? ShadowWeapon.DAGGER : ShadowWeapon.SWORD, 1, 0));
        s.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        if (as != null) s.mask(as); // ще до появи: інакше на мить видно чужий ніж
        w.spawnEntity(s);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, clone ? 1 : 2.4f, 1, 40));
        return s;
    }

    private void base(net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> a, double v) {
        EntityAttributeInstance i = getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(PHASE, 1);
        b.add(CLONE, false);
        b.add(MIMIC, false);
        b.add(FACE, Optional.empty());
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 24));
    }

    public int phase() {
        return dataTracker.get(PHASE);
    }

    public UUID face() {
        return dataTracker.get(FACE).orElse(null);
    }

    public boolean mimic() {
        return dataTracker.get(MIMIC);
    }

    private void mask(ServerPlayerEntity as) {
        dataTracker.set(MIMIC, true);
        setCustomName(as.getName());
        setCustomNameVisible(true);
        equipStack(EquipmentSlot.MAINHAND, as.getMainHandStack().copy());
        setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
    }

    /** Маска тримається до першого удару, її чи по ній. */
    private void unmask() {
        if (!mimic() || getWorld().isClient) return;
        dataTracker.set(MIMIC, false);
        setCustomName(null);
        setCustomNameVisible(false);
        equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.DAGGER, 1, 0));
        setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1, 0), 2.2f, 1, 12));
        ShadowLogic.sound(this, ModSounds.SPLAT, 0.6f);
    }

    public boolean isClone() {
        return dataTracker.get(CLONE);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        setAttacking(getTarget() != null);
        if (!(getWorld() instanceof ServerWorld w)) return;
        ServerPlayerEntity p = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
        boolean lost = p == null || !p.isAlive() || p.getWorld() != w || squaredDistanceTo(p) > 72 * 72;
        List<ServerPlayerEntity> all = isClone() ? List.of() : Wits.party(this, 48);
        if (lost && p != null && !all.isEmpty()) lost = false; // господар упав, а друзі ще стоять: бій триває
        if (lost || isClone() && --life <= 0) {
            if (p != null && !isClone()) {
                ShadowLogic.say(p, "rebel_left");
                if (p.isAlive()) Lore.say(p, Lore.Line.REBEL_LEFT);
            }
            ShadowLogic.puff(this, 20);
            discard();
            return;
        }
        if (isClone()) {
            setTarget(p.isCreative() ? null : p);
            return;
        }
        ServerPlayerEntity lord = p;
        if (!all.isEmpty() && (prey == null || !all.contains(prey) || windup == 0 && busy == 0 && sunk == 0 && mirror == 0 && plan.isEmpty() && age % 60 == 0))
            prey = all.size() == 1 ? all.get(0) : Wits.pick(this, 48, q -> q == prey ? 2 : 0);
        if (prey != null && all.contains(prey)) p = prey;
        setTarget(p.isCreative() ? null : p);
        mind.tick();

        float part = getHealth() / getMaxHealth();
        bar.setPercent(part);
        int phase = part > 0.66f ? 1 : part > 0.33f ? 2 : 3;
        if (phase != phase()) {
            dataTracker.set(PHASE, phase);
            ShadowLogic.say(lord, "rebel_phase" + phase);
            plan.clear();
            winded = false;
            mind.breaks();
            if (phase == 2 && all.size() > 1) wish = Trick.FACES;
            if (phase > 1) Lore.say(lord, phase == 2 ? Lore.Line.REBEL_2 : Lore.Line.REBEL_3);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1, 0), 5, 1, 16));
            timer = 30;
            mirror = 0;
            if (sunk > 0) rise();
            if (phase == 3) equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.SCYTHE, 1, 0));
        }
        if (leaping > 0) {
            if (--leaping == 12) setVelocity(p.getPos().subtract(getPos()).multiply(0.12, 0, 0.12).add(0, -1.6, 0));
            if (isOnGround() && leaping < 12) {
                leaping = 0;
                strike(5.5, 11, 1.2);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, getPos(), 5.5f, 1, 15));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, getPos(), 4, 1, 22));
            }
            return;
        }
        if (sunk > 0) {
            crawl(w, p);
            return;
        }
        if (mirror > 0) {
            getNavigation().stop();
            turnTo(p);
            if (--mirror == 0) timer = 16; // не клюнули: сама переходить у наступ
            return;
        }
        if (busy > 0) {
            busy--;
            getNavigation().stop();
            return;
        }
        if (windup > 0) {
            getNavigation().stop();
            turnTo(p);
            if (--windup == 2 && pending == Trick.SPEARS) pose(Skill.THROW); // рука кидає саме тоді, коли вилітають списи
            if (windup == 0) {
                mind.next();
                mind.learns();
                perform(w, p, pending);
            }
            return;
        }
        if (!plan.isEmpty()) {
            begin(plan.poll(), p, 0.7f);
            run++;
            return;
        }
        if (winded) { // вихлюпалась уся: стоїть і збирає себе докупи
            winded = false;
            run = 0;
            mind.tires(34);
            busy = 20;
            timer = Math.max(timer, 24);
            ShadowLogic.sound(this, ModSounds.SPLAT, 0.6f);
            return;
        }
        ShadowData d = ShadowData.get(p);
        long now = w.getTime();
        if (wish == null && age > 60 && Wits.level(this) > 0 && timer > 4 && d.lastSkill != null && d.lastSkillAt > heard && now - d.lastSkillAt < 30) { // побачила твою навичку: один раз повторить її за тобою
            heard = d.lastSkillAt;
            Trick same = echo(d.lastSkill);
            if (same != null && same.phase <= phase + 1 && random.nextFloat() < (Wits.level(this) > 1 ? 0.7f : 0.4f)) {
                if (++echoed % 3 == 1) ShadowLogic.say(p, "rebel_echo");
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_DOME, this, 1.1f, 1, 12));
                timer = Wits.rest(this, 50);
                begin(same, p, 0.8f);
                return;
            }
        }
        if (--timer > 0 || age < 30) return;
        timer = Wits.rest(this, 66 - phase * 13);
        boolean asked = wish != null;
        begin(pick(w, phase, distanceTo(p)), p, 1);
        if (!asked) combo(pending);
        ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.6f);
    }

    private void begin(Trick t, ServerPlayerEntity p, float haste) {
        pending = before = t;
        windup = Math.max(6, Math.round(t.warn * haste));
        mind.eyes(p);
        if (pending != null) mind.tries(pending);
        pose(t.pose);
    }

    /** На яку з її навичок схожа твоя остання. */
    private static Trick echo(Skill s) {
        return switch (s) {
            case STEP -> Trick.STEP;
            case DASH -> Trick.DASH;
            case THROW, HARDEN -> Trick.SPEARS;
            case LUNGE, WHIRL, UPPERCUT -> Trick.SERIES;
            case BLADE_WAVE -> Trick.WAVES;
            case GUARD -> Trick.CLONES;
            case MIRE -> Trick.DIVE;
            case MIRROR -> Trick.MIRROR;
            case METEOR, SKY_CLEAVE -> Trick.SKY;
            case SOUL_PULL, REAP -> Trick.HARVEST;
            case RAIN -> Trick.RAIN;
            default -> null;
        };
    }

    private void combo(Trick first) {
        if (random.nextFloat() > Wits.eager(this, 0.08f * phase())) return;
        List<Trick[]> can = new ArrayList<>();
        for (Trick[] c : COMBOS) {
            boolean knows = c[0] == first && c.length <= phase() + 1;
            for (Trick t : c) knows &= t.phase <= phase();
            if (knows) can.add(c);
        }
        if (!can.isEmpty()) plays(can.get(random.nextInt(can.size())));
    }

    private void plays(Trick[] c) {
        plan.clear();
        run = 0;
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        winded = true;
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i) {
        plays(COMBOS[i % COMBOS.length]);
        plan.addFirst(COMBOS[i % COMBOS.length][0]);
        windup = busy = 0;
    }

    public boolean gasps() {
        return mind.spent();
    }

    private Trick pick(ServerWorld w, int phase, double far) {
        if (wish != null) {
            Trick t = wish;
            wish = null;
            return t;
        }
        List<Trick> can = new ArrayList<>();
        for (Trick t : Trick.values()) {
            if (t.phase > phase || far < t.near || far > t.far || t == before) continue;
            if (t == Trick.CLONES && w.getEntitiesByClass(RebelShadow.class, getBoundingBox().expand(40), RebelShadow::isClone).size() >= 3) continue;
            can.add(t);
            if (t.phase == phase) can.add(t); // нове показує охочіше
        }
        return can.isEmpty() ? Trick.STEP : Sense.taste(mind, can, random);
    }

    /** Замовити прийом за назвою: для перевірки в грі. */
    public void wish(String name) {
        plan.clear();
        winded = false;
        wish = Trick.valueOf(name);
        timer = Math.min(timer, 3);
    }

    public static List<String> tricks() {
        List<String> names = new ArrayList<>();
        for (Trick t : Trick.values()) names.add(t.name());
        return names;
    }

    private void turnTo(LivingEntity t) {
        Vec3d to = t.getPos().subtract(getPos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void pose(Skill pose) {
        Net.Cast cast = new Net.Cast(getId(), pose.ordinal());
        for (ServerPlayerEntity other : PlayerLookup.tracking(this)) ServerPlayNetworking.send(other, cast);
    }

    private void perform(ServerWorld w, ServerPlayerEntity p, Trick which) {
        switch (which) {
            case STEP -> { // крок за спину
                Vec3d to = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(-1.8));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 24));
                if (w.isSpaceEmpty(this, getBoundingBox().offset(to.subtract(getPos())))) refreshPositionAndAngles(to.x, to.y, to.z, p.getYaw(), 0);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 24));
                ShadowLogic.sound(this, ModSounds.STEP, 0.7f);
                if (Wits.level(this) == 0) return;
                busy = 14; // крок за спину - це лише половина прийому
                ShadowTasks.run(t -> {
                    if (!isAlive() || p.getWorld() != w) return false;
                    if (t == 5) {
                        turnTo(p);
                        pose(Skill.BACKSTAB);
                    }
                    if (t < 9) return true;
                    ShadowLogic.sound(this, ModSounds.SWING, 0.9f);
                    strike(3.1, 8, 0.4);
                    return false;
                });
            }
            case DASH -> { // ривок
                Vec3d dir = p.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
                setVelocity(dir.x * 1.5, 0.3, dir.z * 1.5);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 1, 13));
                ShadowTasks.run(t -> {
                    if (!isAlive()) return false;
                    if (squaredDistanceTo(p) < 6) {
                        strike(2.8, 8, 0.8);
                        return false;
                    }
                    return t < 12;
                });
            }
            case SPEARS -> { // віяло списів
                Vec3d dir = p.getEyePos().subtract(getEyePos());
                float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), pitch = (float) -Math.toDegrees(Math.atan2(dir.y, dir.horizontalLength()));
                for (int i = -1; i <= 1; i++) {
                    ShadowBolt b = new ShadowBolt(this, w, 6, 0);
                    b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, 1, 0));
                    b.setVelocity(this, pitch, yaw + i * 11, 0, 1.7f, 1);
                    w.spawnEntity(b);
                }
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.6f);
            }
            case CLONES -> { // двійники
                if (w.getEntitiesByClass(RebelShadow.class, getBoundingBox().expand(40), RebelShadow::isClone).size() < 4) {
                    for (int i = -1; i <= 1; i += 2) rise(p, Skills.ground(w, getPos().add(Vec3d.fromPolar(0, getYaw() + 90 * i).multiply(2.5))), true);
                }
            }
            case SERIES -> { // три удари з кроком уперед, четвертий згори
                busy = 27;
                ShadowTasks.run(t -> {
                    if (!isAlive() || p.getWorld() != w) return false;
                    if (t % 7 == 0) {
                        turnTo(p);
                        pose(new Skill[]{Skill.BLADE_WAVE, Skill.WHIRL, Skill.LUNGE, Skill.SKY_CLEAVE}[t / 7]);
                        ShadowLogic.sound(this, ModSounds.SWING, 0.8f);
                    }
                    if (t % 7 == 3) {
                        Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                        if (to.length() > 1.5) setVelocity(to.normalize().multiply(0.5).add(0, 0.05, 0));
                        boolean last = t > 21;
                        strike(3.4, last ? 9 : 5, last ? 1 : 0.1);
                        if (last) ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(1.6)), 2.8f, 1, 12));
                    }
                    return t < 26;
                });
            }
            case WAVES -> { // серпи рідини: у третій фазі їх три
                int count = phase() == 1 ? 2 : 3;
                busy = count * 7;
                ShadowTasks.run(t -> {
                    if (!isAlive() || p.getWorld() != w) return false;
                    if (t % 7 != 0) return true;
                    turnTo(p);
                    pose(t / 7 % 2 == 0 ? Skill.BLADE_WAVE : Skill.WHIRL);
                    Vec3d from = getPos();
                    Vec3d to = mind.aim(p, 6).subtract(from);
                    Blows.crescent(this, from, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 1.35f, 18, 1, e -> {
                        if (e.damage(getDamageSources().mobAttack(this), 7)) e.takeKnockback(0.4, from.x - e.getX(), from.z - e.getZ());
                    });
                    return t / 7 + 1 < count;
                });
            }
            case DIVE -> { // пірнає в калюжу й полює з-під землі
                sunk = 58;
                setInvisible(true);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.8f, 1, 18));
                ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.5f);
                ShadowLogic.puff(this, 16);
            }
            case MIRROR -> { // чекає на твій удар: вдариш зараз - вирине за спиною
                mirror = 34;
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_DOME, this, 1.35f, 1, 34));
                ShadowLogic.sound(this, ModSounds.SHIELD, 0.7f);
            }
            case HARVEST -> { // стягує до себе й косить колом
                busy = 34;
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 4.4f, 1, 34));
                ShadowLogic.sound(this, ModSounds.HOOK, 0.6f);
                ShadowTasks.run(t -> {
                    if (!isAlive() || p.getWorld() != w) return false;
                    if (t < 18) {
                        for (ServerPlayerEntity q : Wits.party(this, 15)) {
                            Vec3d way = getPos().subtract(q.getPos()).multiply(1, 0, 1);
                            if (way.length() <= 1.6 || w.getTime() <= ShadowData.get(q).dodgeUntil) continue;
                            way = way.normalize().multiply(0.1 + 0.006 * t);
                            q.addVelocity(way.x, 0, way.z);
                            q.velocityModified = true;
                        }
                        return true;
                    }
                    if (t == 20 || t == 28) pose(Skill.REAP);
                    if (t == 23 || t == 31) {
                        ShadowLogic.fx(this, Net.Fx.on(Net.FX_SLASH, this, (float) Math.toRadians(getYaw()), 1, 9));
                        ShadowLogic.sound(this, ModSounds.WHOOSH, 0.6f);
                        strike(4.7, 10, 0.9);
                    }
                    return t < 32;
                });
            }
            case RAIN -> { // списи з неба довкола того місця, де ти стоїш
                busy = 12;
                List<Vec3d> spots = new ArrayList<>();
                spots.add(Skills.ground(w, p.getPos()));
                spots.add(Skills.ground(w, mind.aim(p, 16)));
                for (int i = 0; i < 7; i++) {
                    double a = i * Math.PI * 2 / 7 + random.nextDouble() * 0.5, far = 2.4 + random.nextDouble() * 2.6;
                    spots.add(Skills.ground(w, p.getPos().add(Math.cos(a) * far, 0, Math.sin(a) * far)));
                }
                Blows.rain(this, spots, 22, 7, 1, ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, 1, 0));
            }
            case FACES -> { // кожному його власне обличчя: з юрби виходить по копії на кожного
                busy = 18;
                List<ServerPlayerEntity> all = Wits.party(this, 32);
                for (ServerPlayerEntity q : all) {
                    ServerPlayerEntity as = all.get((all.indexOf(q) + 1) % all.size());
                    RebelShadow s = rise(q, Skills.ground(w, q.getPos().add(getPos().subtract(q.getPos()).multiply(1, 0, 1).normalize().rotateY((random.nextFloat() - 0.5f) * 2.4f).multiply(6.5))), true, as == q ? null : as);
                    s.dataTracker.set(FACE, Optional.of(as.getUuid())); // на тебе йде обличчя друга
                    s.base(EntityAttributes.GENERIC_MAX_HEALTH, 34);
                    s.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5);
                    s.base(EntityAttributes.GENERIC_SCALE, 1);
                    s.setHealth(34);
                    if (all.size() > 1) ShadowLogic.say(q, "rebel_faces");
                }
                ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.5f);
            }
            default -> { // стрибок у небо
                setVelocity(0, 1.25, 0);
                leaping = 26;
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.6f, 1, 28));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false));
                ShadowLogic.sound(this, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.6f);
            }
        }
    }

    /** Калюжа біжить за гравцем, під ним завмирає, темніє - і з неї вибиває шипи разом із самою тінню. */
    private void crawl(ServerWorld w, ServerPlayerEntity p) {
        sunk--;
        getNavigation().stop();
        fallDistance = 0;
        Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (sunk > 16) {
            Vec3d step = to.length() < 0.35 ? Vec3d.ZERO : to.normalize().multiply(Math.min(0.42, to.length()));
            setVelocity(step.x, getVelocity().y, step.z);
            if (sunk % 3 == 0) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.25f, 1, 13));
            if (to.length() < 1 && sunk < 44) sunk = 16;
            return;
        }
        setVelocity(0, getVelocity().y, 0);
        if (sunk == 15) {
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 2.6f, 1, 26));
            ShadowLogic.sound(this, ModSounds.HEARTBEAT, 0.9f);
        }
        if (sunk > 0) return;
        rise();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, getPos(), 2.4f, 1, 22));
        ShadowLogic.sound(this, ModSounds.SPIKES, 0.7f);
        turnTo(p);
        pose(Skill.UPPERCUT);
        if (to.length() < 2.8 && Math.abs(p.getY() - getY()) < 2 && p.damage(getDamageSources().mobAttack(this), 10)) {
            p.addVelocity(0, 0.75, 0);
            p.velocityModified = true;
        }
        timer = 26;
    }

    private void rise() {
        sunk = 0;
        setInvisible(false);
        ShadowLogic.puff(this, 16);
    }

    /** Поки показує прийом, звичайних ударів не додає. */
    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        if (sunk > 0 || mirror > 0 || busy > 0 || windup > 0) return false;
        unmask();
        return super.tryAttack(target);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (sunk > 0 && !source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // рідину не вдариш
        if (mirror > 0 && source.getAttacker() instanceof ServerPlayerEntity p && getWorld() instanceof ServerWorld w) { // дзеркало віддає удар зі спини
            mirror = 0;
            busy = 16;
            timer = 30;
            Vec3d to = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(-1.9));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 20));
            if (w.isSpaceEmpty(this, getBoundingBox().offset(to.subtract(getPos())))) refreshPositionAndAngles(to.x, to.y, to.z, p.getYaw(), 0);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.4f, 1, 24));
            ShadowLogic.sound(this, ModSounds.PARRY, 0.7f);
            ShadowTasks.run(t -> {
                if (!isAlive() || p.getWorld() != w) return false;
                if (t == 4) {
                    turnTo(p);
                    pose(Skill.WHIRL);
                }
                if (t < 8) return true;
                strike(3.2, 9, 1);
                return false;
            });
            return false;
        }
        unmask();
        if (!isClone() && Wits.level(this) > 0 && source.getAttacker() instanceof ServerPlayerEntity p && source.getSource() == p && getWorld() instanceof ServerWorld w) {
            long now = w.getTime();
            mash = now - struck < 34 ? mash + 1 : 1;
            struck = now;
            if (mash > 4 - Wits.level(this) && busy <= 0 && windup <= 0 && !mind.spent()) { // четвертий удар поспіль ловить на клинок і відповідає
                mash = 0;
                busy = 15;
                Vec3d f = p.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
                ShadowLogic.fx(this, new Net.Fx(Net.FX_PARRY, 0, getX() + f.x * 0.8, getEyeY() - 0.2, getZ() + f.z * 0.8, 0, 1, 10));
                ShadowLogic.sound(this, ModSounds.PARRY, 0.8f);
                ShadowTasks.run(t -> {
                    if (!isAlive() || p.getWorld() != w) return false;
                    if (t == 3) {
                        turnTo(p);
                        pose(Skill.WHIRL);
                    }
                    if (t < 7) return true;
                    ShadowLogic.sound(this, ModSounds.WHOOSH, 0.7f);
                    strike(3.6, 10, 1);
                    return false;
                });
                return false;
            }
        }
        return super.damage(source, mind.hurts(amount));
    }

    /** Дістає кожного, хто поруч, а не лише господаря. */
    private void strike(double radius, float damage, double knock) {
        for (ServerPlayerEntity p : Wits.party(this, radius)) {
            p.damage(getDamageSources().mobAttack(this), damage * (run > 0 ? 0.9f : 1));
            p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        }
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
        if (isClone() || owner == null || !(getWorld() instanceof ServerWorld w)) return;
        ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(owner);
        for (RebelShadow s : w.getEntitiesByClass(RebelShadow.class, getBoundingBox().expand(64), RebelShadow::isClone)) s.life = 1;
        dropStack(new ItemStack(ModItems.ESSENCE, 8));
        dropStack(new ItemStack(ModItems.DARK_MATTER, 2));
        dropStack(new ItemStack(ModItems.CORE, 3));
        if (p != null) ShadowLogic.tame(p);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if (!isClone() && !isAiDisabled()) bar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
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
