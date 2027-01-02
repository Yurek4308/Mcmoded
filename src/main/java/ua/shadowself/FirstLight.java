package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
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
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Перша: та, що запалила світло. Її спалах палить усе, до чого дістає, тож рятує лише тінь: стовп, а коли стовпи розтануть -
 * власна тінь, що стає поміж вами. Її не вбивають: коли світла лишається на денці, вона нарешті чує, що тут хтось є.
 */
public class FirstLight extends HostileEntity {
    /** 0 - сидить і чекає, 1..3 - бій, 4 - тихе світло після нього. */
    private static final TrackedData<Integer> PHASE = DataTracker.registerData(FirstLight.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(FirstLight.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> TRICK = DataTracker.registerData(FirstLight.class, TrackedDataHandlerRegistry.INTEGER);
    /** Скільки променів крутиться зараз і куди дивиться перший, у радіанах. */
    private static final TrackedData<Integer> RAYS = DataTracker.registerData(FirstLight.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> ANGLE = DataTracker.registerData(FirstLight.class, TrackedDataHandlerRegistry.FLOAT);
    public static final double SIZE = 1.7;
    private static final int TURN = 56;
    private static final float MOST = 46;

    public enum Trick {
        FLASH(64, 34), BEAMS(28, 30), RAIN(20, 40), LANCE(20, 24), FAN(18, 30), SPARKS(20, 40), NOVA(16, 26), VERDICT(30, 30), HALO(20, 30);

        public final int warn;
        final int rest;

        Trick(int warn, int rest) {
            this.warn = warn;
            this.rest = rest;
        }
    }

    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.first"), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_12);
    private Trick trick = Trick.FAN, wish;
    private static final Trick[][] COMBOS = {{Trick.LANCE, Trick.FAN}, {Trick.LANCE, Trick.LANCE, Trick.RAIN}, {Trick.FAN, Trick.LANCE, Trick.NOVA}, {Trick.RAIN, Trick.LANCE}, {Trick.SPARKS, Trick.FAN, Trick.LANCE}, {Trick.NOVA, Trick.LANCE}, {Trick.HALO, Trick.LANCE, Trick.FAN}};
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private boolean winded;
    private long judged = -9999;
    private int rest = 40, turn, turning, busy, asked = -1000, calm = -1, blinks;
    /** Чи був уже спалах у цій фазі: повз нього не проскочити самою силою. */
    private boolean shone;
    private Vec3d anchor;
    /** Повернута на цей кут між двома тіками: лише для малювання. */
    public float lastAngle;
    /** Скільки світла в ній зараз, для малювання. */
    public float blaze, lastBlaze;
    /** Скільки тіків уже горять промені. */
    public int rayAge;
    AbyssEcho shade;
    private Vec3d shelter;

    public FirstLight(EntityType<? extends FirstLight> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 1024)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 14)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 8)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1)
                .add(EntityAttributes.GENERIC_SCALE, SIZE);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(PHASE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(RAYS, 0);
        b.add(ANGLE, 0f);
    }

    @Override
    protected void initGoals() {
    }

    public int phase() {
        return dataTracker.get(PHASE);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left) {
        dataTracker.set(PHASE, 2);
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public Trick doing() {
        return Trick.values()[Math.floorMod(dataTracker.get(TRICK), Trick.values().length)];
    }

    public int rays() {
        return dataTracker.get(RAYS);
    }

    public float angle() {
        return dataTracker.get(ANGLE);
    }

    public boolean fights() {
        return phase() > 0 && phase() < 4;
    }

    void phase(int p) {
        dataTracker.set(PHASE, p);
    }

    /** Замовити прийом: для перевірки в грі. */
    public void wish(String name) {
        plan.clear();
        winded = false;
        wish = Trick.valueOf(name);
        rest = Math.min(rest, 2);
    }

    // ---- Щотіка ----

    @Override
    public void tick() {
        lastAngle = angle();
        super.tick();
        if (!getWorld().isClient) return;
        lastBlaze = blaze;
        rayAge = rays() > 0 ? rayAge + 1 : 0;
        blaze += ((phase() == 0 ? 0.25f : phase() == 4 ? 0.12f : 1) - blaze) * 0.05f;
        for (int i = 0; i < (fights() ? 2 : 1); i++) getWorld().addParticle(ModParticles.SPARK, getParticleX(0.9), getY() + random.nextFloat() * getHeight(), getParticleZ(0.9), 0, 0.03, 0);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        List<ServerPlayerEntity> near = Depths.guests(w);
        if (near.isEmpty()) {
            if (age > 60) Depths.reset(w);
            return;
        }
        ServerPlayerEntity p = near.stream().filter(ServerPlayerEntity::isAlive).min((a, b) -> Double.compare(squaredDistanceTo(a), squaredDistanceTo(b))).orElse(near.get(0));
        mind.tick();
        if (near.size() > 1 && Wits.level(this) > 0 && fights()) { // дивиться не лише на найближчого, а на кожного по черзі
            List<ServerPlayerEntity> up = near.stream().filter(e -> e.isAlive() && !e.isSpectator()).toList();
            if (!up.isEmpty()) p = up.get(turn % up.size());
        }
        if (calm >= 0) {
            quiet(w, p);
            return;
        }
        if (phase() == 0 || phase() == 4) {
            hover(new Vec3d(0.5, AbyssLand.FLOOR + 0.1, 0.5), 0.08);
            face(p, 3);
            if (phase() == 0 && age > 50 && squaredDistanceTo(p) < 13 * 13) wake(w, p);
            return;
        }
        bar.setPercent(getHealth() / getMaxHealth());
        if (age % 20 == 0) near.forEach(bar::addPlayer); // хто прийшов посеред бою
        if (turning > 0) {
            hover(new Vec3d(0.5, AbyssLand.FLOOR + 3, 0.5), 0.2);
            face(p, 20);
            turning--;
            return;
        }
        float part = getHealth() / getMaxHealth();
        int phase = part > 0.66f ? 1 : part > 0.33f ? 2 : 3;
        if (phase > phase()) {
            next(w, p, phase);
            return;
        }
        if (busy > 0) {
            busy--;
            face(p, 5);
            if (trick != Trick.LANCE) hover(anchor, 0.1);
            return;
        }
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            face(p, trick == Trick.LANCE && left < 8 ? 0 : 9);
            hover(trick == Trick.FLASH ? new Vec3d(0.5, AbyssLand.FLOOR + 2.6, 0.5) : anchor, 0.14);
            if (trick == Trick.FLASH && left % 10 == 0) {
                sound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.4f, 0.6f + (64 - left) / 64f);
                if (left == 40) for (ServerPlayerEntity e : near) e.sendMessage(Text.translatable("msg.shadowself.first_hide" + (phase() == 3 ? "_her" : "")).withColor(0xFFE9B0), true);
            }
            if (left == 0) {
                if (trick != Trick.FLASH && trick != Trick.BEAMS) mind.next();
                mind.learns();
                perform(w, p, near);
                if (!plan.isEmpty()) busy = Math.min(busy, 20);
            }
            return;
        }
        roam(p);
        face(p, 12);
        if (!plan.isEmpty()) {
            trick = plan.poll();
            dataTracker.set(TRICK, trick.ordinal());
            dataTracker.set(WINDUP, Math.max(11, Math.round(trick.warn * 0.65f)));
            mind.eyes(p);
            ShadowLogic.sound(this, ModSounds.SOUL, 1.7f);
            return;
        }
        if (winded) { // світло мерхне: опускається нижче й ледь жевріє
            winded = false;
            mind.tires(Wits.BREATH + 16);
            anchor = new Vec3d(getX(), AbyssLand.FLOOR + 0.2, getZ());
            busy = 44;
            rest = 10;
            sound(SoundEvents.BLOCK_BEACON_DEACTIVATE, 1, 1.5f);
            return;
        }
        if (--rest > 0) return;
        boolean asked = wish != null;
        trick = pick(p);
        if (!asked && trick != Trick.FLASH && trick != Trick.BEAMS) {
            if (near.size() > 1 && Wits.level(this) > 0 && w.getTime() - judged > 420) trick = Trick.VERDICT;
            else combo(trick);
        }
        mind.eyes(p);
        mind.tries(trick);
        dataTracker.set(TRICK, trick.ordinal());
        dataTracker.set(WINDUP, trick.warn);
        ShadowLogic.sound(this, trick == Trick.FLASH ? ModSounds.CHARGE : ModSounds.SOUL, trick == Trick.FLASH ? 0.5f : 1.4f);
        if (trick == Trick.FLASH && phase() == 3) stand(w, p);
    }

    private void combo(Trick first) {
        if (random.nextFloat() > Wits.eager(this, 0.08f * phase())) return;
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
        rest = 0;
    }

    public boolean gasps() {
        return mind.spent();
    }

    /** Вирок: стовп світла чіпляється до одного й палить його, доки хтось не стане поруч і не затулить собою. */
    private void verdict(ServerWorld w, ServerPlayerEntity p, List<ServerPlayerEntity> all, float more) {
        judged = w.getTime();
        ServerPlayerEntity who = all.size() > 1 ? Wits.loner(all.stream().filter(e -> e.isAlive() && !e.isSpectator() && !e.isCreative()).toList()) : p;
        ServerPlayerEntity one = who == null ? p : who;
        busy = 24;
        ShadowLogic.act(this, Act.ROAR);
        for (ServerPlayerEntity e : all) ShadowLogic.say(e, e == one ? "first_verdict" : "first_verdict_help", one.getName());
        double[] at = {one.getX(), one.getZ()};
        int[] over = {0};
        ShadowTasks.run(t -> {
            if (isRemoved() || !fights() || !one.isAlive() || one.isDisconnected() || one.getWorld() != w || t >= 190) return false;
            double dx = one.getX() - at[0], dz = one.getZ() - at[1], far = Math.hypot(dx, dz), step = Math.min(far, t < 16 ? 0.4 : 0.2);
            if (far > 0.01) {
                at[0] += dx / far * step;
                at[1] += dz / far * step;
            }
            Vec3d spot = new Vec3d(at[0], AbyssLand.FLOOR, at[1]);
            boolean shaded = false;
            for (ServerPlayerEntity e : Wits.party(this, 60)) shaded |= e != one && e.squaredDistanceTo(one) < 1.9 * 1.9 && e.squaredDistanceTo(spot) < 2.4 * 2.4;
            if (t % 5 == 0) {
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, spot, 1.7f, 3, 12));
                for (int i = 0; i < 16; i++) w.spawnParticles(shaded ? ModParticles.EMBER : ModParticles.SPARK, at[0], AbyssLand.FLOOR + 0.3 + i * 0.55, at[1], 2, 0.35 + 0.02 * i, 0.12, 0.35 + 0.02 * i, 0.01);
            }
            if (t % 14 == 0) sound(SoundEvents.BLOCK_BEACON_AMBIENT, 1.4f, shaded ? 0.8f : 1.8f);
            if (t < 22) return true;
            if (t % 11 == 0) for (ServerPlayerEntity e : Wits.party(this, 60)) if (e.squaredDistanceTo(spot) < 1.8 * 1.8) {
                e.timeUntilRegen = 0;
                hurt(e, (shaded ? 2 : 5) * more, 0);
            }
            if (!shaded || ++over[0] < 34) return true;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, spot.add(0, 1, 0), 3.2f, 0, 16)); // двоє в одному світлі дають одну темряву
            sound(ModSounds.BURST, 1.2f, 1.3f);
            for (ServerPlayerEntity e : all) ShadowLogic.say(e, "first_shaded");
            plan.clear();
            winded = false;
            if (windup() > 0 && trick != Trick.FLASH) dataTracker.set(WINDUP, 0);
            mind.tires(Wits.BREATH + 40);
            busy = Math.max(busy, 60);
            return false;
        });
    }

    private Trick pick(ServerPlayerEntity p) {
        if (wish != null) {
            Trick t = wish;
            wish = null;
            return t;
        }
        int phase = phase(), k = turn++;
        if (k % 4 == 2) return Trick.FLASH; // те, задля чого весь бій: кожен четвертий
        if (phase >= 2 && k % 4 == 0) return Trick.BEAMS;
        if (distanceTo(p) < 4.5) return Trick.NOVA;
        List<Trick> can = new ArrayList<>(List.of(Trick.RAIN, Trick.LANCE, Trick.FAN));
        if (phase >= 2) can.add(Trick.SPARKS);
        if (Wits.level(this) > 0) can.add(Trick.HALO);
        can.remove(trick);
        return Sense.taste(mind, can, random);
    }

    // ---- Рух: вона не ходить, а пливе ----

    private void hover(Vec3d to, double most) {
        if (to == null) to = getPos();
        Vec3d go = to.subtract(getPos()).multiply(0.16);
        double l = go.length();
        setVelocity(l > most ? go.multiply(most / l) : go);
        velocityModified = true;
    }

    /** Тримається середини купола, щоб стовпи завжди були між нею й стіною. */
    private void roam(ServerPlayerEntity p) {
        if (anchor == null || rest % 30 == 0 || getPos().squaredDistanceTo(anchor) < 1) {
            double a = Math.atan2(p.getZ(), p.getX()) + (random.nextDouble() - 0.5) * 2.4, r = 3 + random.nextDouble() * 9;
            anchor = new Vec3d(0.5 + Math.cos(a) * r, AbyssLand.FLOOR + 0.7 + random.nextDouble() * 1.4, 0.5 + Math.sin(a) * r);
        }
        hover(anchor, phase() == 3 ? 0.3 : 0.2);
    }

    private void face(LivingEntity e, float most) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        float want = (float) Math.toDegrees(Math.atan2(-dx, dz));
        setYaw(getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(want - getYaw()), -most, most));
        setBodyYaw(getYaw());
        setHeadYaw(getYaw());
    }

    private void sound(net.minecraft.sound.SoundEvent s, float volume, float pitch) {
        getWorld().playSound(null, getX(), getY(), getZ(), s, SoundCategory.HOSTILE, volume, pitch);
    }

    // ---- Прийоми ----

    private void hurt(LivingEntity p, float damage, double knock) {
        if (!p.damage(getDamageSources().mobAttack(this), damage)) return;
        if (knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        p.velocityModified = true;
    }

    private void later(int ticks, Runnable what) {
        ShadowTasks.run(t -> {
            if (!isAlive() || isRemoved() || !fights()) return false;
            if (t < ticks) return true;
            what.run();
            return false;
        });
    }

    private void perform(ServerWorld w, ServerPlayerEntity p, List<ServerPlayerEntity> all) {
        float more = phase() == 3 ? 1.25f : phase() == 2 ? 1.1f : 1;
        rest = Wits.rest(this, Math.max(10, trick.rest - phase() * 6));
        busy = 12;
        switch (trick) {
            case FLASH -> flash(w, all);
            case BEAMS -> beams(w, more);
            case RAIN -> {
                busy = 26;
                for (int wave = 0; wave < phase(); wave++) later(1 + wave * 14, () -> {
                    List<Vec3d> spots = new ArrayList<>();
                    for (ServerPlayerEntity e : Depths.guests(w)) for (int i = 0; i < 7; i++) {
                        double a = random.nextDouble() * Math.PI * 2, r = i < 2 ? 0 : 2 + random.nextDouble() * 5;
                        spots.add(floor((i == 1 ? Blows.ahead(e, 16) : e.getPos()).add(Math.cos(a) * r, 0, Math.sin(a) * r)));
                    }
                    Blows.rain(this, spots, 22, 12 * more, 3, bolt());
                });
            }
            case LANCE -> lance(w, more);
            case VERDICT -> verdict(w, p, all, more);
            case FAN -> {
                busy = 30;
                for (int wave = 0; wave < 2; wave++) {
                    int k = wave;
                    later(1 + wave * 15, () -> {
                        ShadowLogic.act(this, Act.PUNCH);
                        int side = phase() == 1 ? 1 : 2;
                        for (int i = -side; i <= side; i++) Blows.crescent(this, floor(getPos()), getYaw() + i * 24 + k * 12, 1.7f, 26, 3, e -> hurt(e, 13 * more, 0.6));
                    });
                }
            }
            case SPARKS -> {
                for (int i = 0; i < 4 + phase(); i++) {
                    int k = i;
                    later(1 + i * 5, () -> {
                        ShadowBolt b = new ShadowBolt(this, w, 9 * more, 0);
                        b.setItem(bolt());
                        double a = Math.toRadians(getYaw()) + (k % 2 == 0 ? 1 : -1) * (0.8 + k * 0.25);
                        b.setPosition(getX(), getY() + 2.4, getZ());
                        b.setVelocity(-Math.sin(a) * 0.7, 0.5, Math.cos(a) * 0.7);
                        b.homing = p;
                        w.spawnEntity(b);
                        sound(ModSounds.SOUL, 0.8f, 1.5f + k * 0.06f);
                    });
                }
            }
            case HALO -> { // світле коло змикається, а за ним друге, і розрив уже з іншого боку
                busy = 34;
                float gap = random.nextInt(360);
                for (ServerPlayerEntity e : all) for (int i = 0; i < (phase() > 1 ? 2 : 1); i++) {
                    int k = i;
                    later(1 + i * 17, () -> {
                        if (e.isAlive() && e.getWorld() == w) Blows.noose(this, floor(e.getPos()), 8.5f, gap + 150 * k, 142, 10, 27, 0xFFE7A0, q -> hurt(q, 12 * more, 0.3));
                    });
                }
            }
            case NOVA -> {
                Vec3d at = floor(getPos());
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.4, 0), 5, 3, 16));
                sound(ModSounds.BURST, 1.2f, 0.8f);
                for (ServerPlayerEntity e : Blows.prey(w, at, 5.4)) hurt(e, 12 * more, 1.7);
                Blows.quake(this, at, 12, 22, 3, e -> hurt(e, 9 * more, 0.8));
            }
        }
    }

    private ItemStack bolt() {
        return ShadowWeaponItem.tinted(new ItemStack(ModItems.BOLT), 2);
    }

    private static Vec3d floor(Vec3d at) {
        return new Vec3d(at.x, AbyssLand.FLOOR, at.z);
    }

    /** Яка частка тіла освітлена: ноги, груди, очі. */
    private float lit(ServerPlayerEntity p) {
        Vec3d from = getPos().add(0, getHeight() * 0.55, 0);
        int seen = 0;
        for (double h : new double[]{0.25, 0.9, p.getStandingEyeHeight()}) {
            Vec3d to = p.getPos().add(0, h, 0);
            if (getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS) seen++;
        }
        return seen / 3f;
    }

    /** Чи сховався за власною тінню: вона стоїть між ним і світлом. */
    private boolean behind(ServerPlayerEntity p) {
        if (shade == null || shade.isRemoved()) return false;
        Vec3d line = shade.getPos().subtract(getPos()).multiply(1, 0, 1), to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
        double far = line.length(), k = to.dotProduct(line) / Math.max(0.1, far), side = Math.abs(to.x * line.z - to.z * line.x) / Math.max(0.1, far);
        return k > far + 0.2 && k < far + 9 && side < 1.5 + (k - far) * 0.09;
    }

    /** Безпечне місце просто зараз: для перевірки в грі. */
    public Vec3d refuge() {
        return shelter;
    }

    private void stand(ServerWorld w, ServerPlayerEntity p) {
        if (shade != null) shade.fade();
        Vec3d to = p.getPos().multiply(1, 0, 1);
        double a = to.lengthSquared() < 1 ? random.nextDouble() * 6.28 : Math.atan2(to.z, to.x) + (random.nextBoolean() ? 1 : -1) * (0.5 + random.nextDouble() * 0.7);
        Vec3d at = new Vec3d(0.5 + Math.cos(a) * 10, AbyssLand.FLOOR, 0.5 + Math.sin(a) * 10);
        shade = AbyssEcho.come(w, AbyssEcho.Who.SELF, AbyssEcho.Pose.GUARD, at, (float) Math.toDegrees(Math.atan2(at.x - 0.5, 0.5 - at.z)));
        shade.owner(p);
        shelter = at.add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
        ShadowLogic.sound(shade, ModSounds.FLOW_OUT, 0.8f);
        // Тінь від неї лягає далі від світла
        for (int i = 1; i <= 4; i++) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at.add(Math.cos(a) * i * 1.9, 0.02, Math.sin(a) * i * 1.9), 1.5f + 0.1f * i, 0, Trick.FLASH.warn + 14));
        Lore.say(p, Lore.Line.BEHIND_ME);
    }

    private void flash(ServerWorld w, List<ServerPlayerEntity> all) {
        busy = 26;
        blinks++;
        shone = true;
        ShadowLogic.act(this, Act.ROAR);
        sound(ModSounds.BURST, 3, 0.5f);
        sound(SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.6f, 1.3f);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.6, 0), 16, 3, 22));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, floor(getPos()).add(0, 0.05, 0), 30, 3, 20));
        for (ServerPlayerEntity p : all) {
            boolean safe = phase() == 3 && behind(p);
            float k = safe ? 0 : lit(p);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Net.Trial(Depths.FLASH, 0, Math.round(k * 100), 0));
            if (k <= 0) { // у затінку тінь лише сильнішає
                ShadowData d = ShadowData.get(p);
                d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * 0.35f);
                ShadowLogic.sound(p, ModSounds.FLOW_IN, 1.2f);
                continue;
            }
            if (p.isCreative() || p.isSpectator()) continue;
            p.timeUntilRegen = 0;
            p.damage(getDamageSources().indirectMagic(this, this), p.getMaxHealth() * (0.42f + 0.1f * phase()) * k);
            p.setOnFireFor(3);
            p.takeKnockback(1.2, getX() - p.getX(), getZ() - p.getZ());
            p.velocityModified = true;
        }
        if (phase() == 2 && !all.isEmpty()) Depths.melt(w, all.get(random.nextInt(all.size())).getPos()); // той стовп, що врятував, удруге не врятує
        if (shade != null) {
            AbyssEcho s = shade;
            shade = null;
            later(14, s::fade);
        }
    }

    private void beams(ServerWorld w, float more) {
        int n = phase() == 3 ? 4 : phase() == 2 ? 3 : 2, lasts = 96, way = random.nextBoolean() ? 1 : -1;
        busy = lasts + 6;
        anchor = new Vec3d(0.5, AbyssLand.FLOOR + 0.1, 0.5);
        float from = (float) (random.nextDouble() * Math.PI * 2);
        java.util.Map<ServerPlayerEntity, Integer> hit = new java.util.HashMap<>();
        dataTracker.set(ANGLE, from);
        dataTracker.set(RAYS, n);
        ShadowTasks.run(t -> {
            if (isRemoved() || !fights() || t >= lasts) {
                if (!isRemoved()) dataTracker.set(RAYS, 0);
                return false;
            }
            float speed = 0.021f * Math.min(1, t / 14f) * (phase() == 3 ? 1.2f : 1), at = angle() + speed * way;
            dataTracker.set(ANGLE, at);
            if (t % 12 == 0) sound(SoundEvents.BLOCK_BEACON_AMBIENT, 1.6f, 1.7f);
            if (t < 12) return true; // розгоряються
            Vec3d eye = floor(getPos()).add(0, 0.8, 0);
            for (ServerPlayerEntity p : Blows.prey(w, getPos(), 40)) {
                if (p.getY() > AbyssLand.FLOOR + 1.15 || hit.getOrDefault(p, -100) > t - 16) continue;
                Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                double r = to.length(), a = Math.atan2(to.z, to.x);
                boolean caught = false;
                for (int i = 0; i < n && !caught; i++) {
                    double off = Math.IEEEremainder(a - at - i * Math.PI * 2 / n, Math.PI * 2);
                    caught = Math.abs(off) < 1 && Math.abs(Math.sin(off)) * r < 0.72;
                }
                if (!caught || w.raycast(new RaycastContext(eye, p.getPos().add(0, 0.7, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() != HitResult.Type.MISS) continue;
                hit.put(p, t);
                hurt(p, 13 * more, 0.5);
            }
            return true;
        });
    }

    /** Простромлює купол наскрізь: лінія на підлозі видна заздалегідь. */
    private void lance(ServerWorld w, float more) {
        Vec3d dir = Vec3d.fromPolar(0, getYaw()), from = floor(getPos());
        int times = phase();
        busy = 20;
        ShadowLogic.act(this, Act.HIT_DASH);
        ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 2.2f, 3, 18));
        sound(ModSounds.WHOOSH, 1.3f, 1.4f);
        Set<LivingEntity> done = new HashSet<>();
        Blows.furrow(this, from, getYaw(), 14, 1.7, 1.15f, 3, done, e -> hurt(e, 15 * more, 0.4));
        Vec3d to = from.add(dir.multiply(20)).add(0, 0.8, 0);
        double far = to.multiply(1, 0, 1).length();
        if (far > 16) to = new Vec3d(to.x * 16 / far, to.y, to.z * 16 / far);
        anchor = to;
        Vec3d goal = to;
        ShadowTasks.run(t -> {
            if (isRemoved() || !fights()) return false;
            Vec3d go = goal.subtract(getPos());
            if (t > 9 || go.length() < 1) return false;
            setVelocity(go.multiply(0.34));
            velocityModified = true;
            for (ServerPlayerEntity p : Blows.prey(w, getPos(), 2.6)) if (done.add(p)) hurt(p, 15 * more, 1);
            return true;
        });
        if (times >= 3 && blinks % 2 == 0) later(18, () -> {
            ServerPlayerEntity p = Depths.guests(w).stream().findFirst().orElse(null);
            if (p == null) return;
            face(p, 180);
            Blows.furrow(this, floor(getPos()), getYaw(), 14, 1.7, 1.15f, 3, new HashSet<>(), e -> hurt(e, 13 * more, 0.4));
        });
    }

    // ---- Фази ----

    private void wake(ServerWorld w, ServerPlayerEntity p) {
        phase(1);
        shone = false;
        turning = TURN;
        rest = 20;
        turn = 0;
        setHealth(getMaxHealth());
        for (ServerPlayerEntity e : Depths.guests(w)) {
            bar.addPlayer(e);
            Lore.say(e, Lore.Line.FIRST_WAKE);
        }
        ShadowLogic.act(this, Act.AWAKEN);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, floor(getPos()).add(0, 0.05, 0), 26, 3, 30));
        sound(ModSounds.AWAKEN, 2, 0.7f);
        sound(SoundEvents.BLOCK_BEACON_ACTIVATE, 2, 0.7f);
    }

    private void next(ServerWorld w, ServerPlayerEntity p, int phase) {
        phase(phase);
        dataTracker.set(WINDUP, 0);
        dataTracker.set(RAYS, 0);
        plan.clear();
        winded = false;
        mind.breaks();
        turning = TURN;
        rest = 10;
        turn = phase == 3 ? 2 : 0;
        shone = false;
        for (ServerPlayerEntity e : Depths.guests(w)) Lore.say(e, phase == 2 ? Lore.Line.FIRST_2 : Lore.Line.FIRST_3);
        ShadowLogic.act(this, Act.ROAR);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.6, 0), 9, 3, 20));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, floor(getPos()).add(0, 0.05, 0), 18, 3, 22));
        sound(ModSounds.BURST, 1.6f, 0.6f);
        for (ServerPlayerEntity e : Blows.prey(w, getPos(), 7)) {
            Vec3d out = e.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
            e.addVelocity(out.x * 1.2, 0.4, out.z * 1.2);
            e.velocityModified = true;
        }
        if (phase == 3) Depths.meltAll(w);
    }

    /** Світла лишилось на денці: бою кінець, далі розмова. */
    private void settle(ServerWorld w) {
        calm = 0;
        phase(4);
        dataTracker.set(WINDUP, 0);
        dataTracker.set(RAYS, 0);
        setHealth(1);
        bar.clearPlayers();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, floor(getPos()).add(0, 0.05, 0), 30, 3, 40));
        sound(SoundEvents.BLOCK_BEACON_DEACTIVATE, 2, 0.6f);
        for (ServerPlayerEntity p : Depths.guests(w)) p.extinguish();
    }

    private void quiet(ServerWorld w, ServerPlayerEntity p) {
        Vec3d seat = new Vec3d(0.5, AbyssLand.FLOOR + 0.1, 0.5);
        hover(seat, 0.12);
        if (shade == null || shade.isRemoved()) face(p, 4);
        else face(shade, 4);
        calm++;
        List<ServerPlayerEntity> all = Depths.guests(w);
        if (calm == 40) for (ServerPlayerEntity e : all) Lore.say(e, Lore.Line.FIRST_WHY);
        if (calm == 170) {
            Vec3d side = p.getPos().subtract(seat).multiply(1, 0, 1);
            side = side.lengthSquared() < 1 ? new Vec3d(0, 0, 1) : side.normalize();
            Vec3d at = seat.add(side.multiply(5)).add(0, -0.1, 0);
            shade = AbyssEcho.come(w, AbyssEcho.Who.SELF, AbyssEcho.Pose.STAND, at, 0);
            shade.owner(p);
            ShadowLogic.sound(shade, ModSounds.FLOW_OUT, 0.8f);
        }
        if (calm > 185 && calm < 260 && shade != null && !shade.isRemoved()) { // підходить і сідає поруч
            Vec3d go = getPos().subtract(shade.getPos()).multiply(1, 0, 1);
            if (go.length() > 1.5) {
                go = go.normalize().multiply(0.09);
                shade.walk(shade.getX() + go.x, AbyssLand.FLOOR, shade.getZ() + go.z);
            }
        }
        if (calm == 200) for (ServerPlayerEntity e : all) Lore.say(e, Lore.Line.WE_ARE);
        if (calm == 262 && shade != null) shade.pose(AbyssEcho.Pose.SIT);
        if (calm == 330) for (ServerPlayerEntity e : all) Lore.say(e, Lore.Line.FIRST_QUIET);
        if (calm == 420) {
            for (ServerPlayerEntity e : all) Depths.reward(e);
            calm = -1;
        }
    }

    // ---- Шкода ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (calm >= 0 || turning > 0 || !(source.getAttacker() instanceof ServerPlayerEntity p) || !(getWorld() instanceof ServerWorld w)) return false;
        if (phase() == 0) {
            if (age > 30) wake(w, p);
            return false;
        }
        if (phase() == 4) { // двічі вдарити - попросити ще один бій
            if (age - asked < 100 && age - asked > 8) {
                if (shade != null) shade.fade();
                shade = null;
                Depths.raise(w);
                wake(w, p);
            } else if (age - asked >= 100) {
                asked = age;
                p.sendMessage(Text.translatable("msg.shadowself.first_again").withColor(0xFFE9B0), true);
            }
            return false;
        }
        amount = mind.hurts(Math.min(MOST, amount) * 0.65f); // більше за 1024 здоровʼя гра не дозволяє, тож міцність тут
        float edge = phase() == 1 ? 0.66f : phase() == 2 ? 0.33f : 0, least = getMaxHealth() * edge + 2;
        if (!shone && getHealth() - amount <= least) { // межа фази: далі пускає лише спалах
            amount = Math.max(0, getHealth() - least);
            if (trick != Trick.FLASH || windup() == 0) wish = Trick.FLASH;
            if (amount <= 0) {
                if (age % 5 == 0) sound(ModSounds.PARRY, 0.7f, 1.6f);
                return false;
            }
        }
        if (getHealth() - amount <= 1) {
            settle(w);
            return true;
        }
        return super.damage(source, amount);
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isDisallowedInPeaceful() {
        return false;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return effect.getEffectType() != StatusEffects.SLOWNESS && effect.getEffectType() != StatusEffects.LEVITATION && super.canHaveStatusEffect(effect);
    }

    /** Відійшов, помер або телепортувався далеко: смужка не має залипати на екрані. */
    @Override
    public void onStoppedTrackingBy(net.minecraft.server.network.ServerPlayerEntity p) {
        super.onStoppedTrackingBy(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
        if (shade != null && !getWorld().isClient) shade.fade();
    }

    /** Для перевірки в грі: до самого краю фази. */
    public void wound(float part) {
        turning = 0;
        setHealth(getMaxHealth() * part);
    }

    public int calm() {
        return calm;
    }
}
