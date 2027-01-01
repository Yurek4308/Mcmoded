package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Гонча: колись стерегла чиюсь межу, а господаря забула. Полює лише зграєю, див. {@link Hunt}.
 * Кожен стрибок видно: присіла, очі спалахнули - і тоді летить. Схибить - ще мить ковзає, не встигаючи стати.
 */
public class AbyssHound extends HostileEntity {
    public static final int TROT = 0, SNIFF = 1, HOWL = 2, STALK = 3, RUN = 4, COIL = 5, LUNGE = 6, BITE = 7, HOP = 8, SNARL = 9, SKID = 10, RUSH = 11, FLEE = 12;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(AbyssHound.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> ALPHA = DataTracker.registerData(AbyssHound.class, TrackedDataHandlerRegistry.BOOLEAN);

    Hunt pack;
    private Vec3d home = Vec3d.ZERO;
    private int range = 16, inState, cool, scared;
    private double pace;
    private float heading;
    private boolean touched;
    private Vec3d course = Vec3d.ZERO;
    private LivingEntity held;
    /** Чи доведе випад до кінця, чи лише лякає. */
    private boolean bluff;
    final Wits.Mind mind = new Wits.Mind(this);

    public AbyssHound(EntityType<? extends AbyssHound> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 16).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_SCALE, 1).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 60);
    }

    static AbyssHound come(ServerWorld w, Vec3d at, Vec3d home, int range, int level, boolean alpha) {
        AbyssHound h = new AbyssHound(ModEntities.HOUND, w);
        h.home = home;
        h.range = range;
        h.dataTracker.set(ALPHA, alpha);
        double hp = (13 + 0.55 * level) * (alpha ? 2.3 : 1);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        h.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue((2.6 + 0.1 * level) * (alpha ? 1.35 : 1));
        h.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(alpha ? 1.32 : 0.95 + w.random.nextFloat() * 0.12);
        h.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(alpha ? 0.5 : 0.1);
        h.setHealth(h.getMaxHealth());
        Rules.harden(h, w);
        h.experiencePoints = alpha ? 14 : 5;
        h.heading = w.random.nextFloat() * 360;
        h.refreshPositionAndAngles(at.x, at.y, at.z, h.heading, 0);
        h.bodyYaw = h.headYaw = h.heading;
        w.spawnEntity(h);
        ShadowLogic.puddle(h, 1.1f, 26);
        return h;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(ALPHA, false);
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        if (state() == s) return;
        inState = 0;
        dataTracker.set(STATE, s);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int s, boolean alpha) {
        state(s);
        dataTracker.set(ALPHA, alpha);
    }

    public boolean alpha() {
        return dataTracker.get(ALPHA);
    }

    /** Найближча гонча, про яку вже варто хвилюватися. */
    static Entity near(ServerWorld w, Vec3d at, double range) {
        return Hunt.nearest(w.getEntitiesByClass(AbyssHound.class, net.minecraft.util.math.Box.of(at, range * 2, 10, range * 2), h -> h.isAlive() && h.squaredDistanceTo(at) < range * range), at);
    }

    /** Лігво зграї. */
    Vec3d home() {
        return home;
    }

    boolean home(Vec3d at, double more) {
        return Math.hypot(at.x - home.x, at.z - home.z) < range + more && Math.abs(at.y - home.y) < 14;
    }

    Vec3d somewhere(ServerWorld w, double least, double most) {
        for (int i = 0; i < 12; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = least + random.nextDouble() * (most - least), x = getX() + Math.cos(a) * d, z = getZ() + Math.sin(a) * d, y = Fauna.floor(w, x, getY(), z, 5);
            if (!Double.isNaN(y) && Math.hypot(x - home.x, z - home.z) < range) return new Vec3d(x, y, z);
        }
        return home;
    }

    // ---- Накази зграї ----

    boolean ready() {
        return cool <= 0 && scared <= 0 && !striking() && hurtTime == 0 && isOnGround();
    }

    boolean striking() {
        return state() >= COIL && state() != SNARL && state() != FLEE && state() != SKID;
    }

    void howl() {
        state(HOWL);
        getWorld().playSound(null, getX(), getY(), getZ(), ModSounds.HOWL, net.minecraft.sound.SoundCategory.HOSTILE, 2.4f, 0.95f + 0.1f * random.nextFloat());
    }

    void feint() {
        bluff = true;
        state(SNARL);
        ShadowLogic.sound(this, ModSounds.HOUND, 1.1f);
    }

    void strike(int how) {
        bluff = false;
        touched = false;
        state(how);
        if (getTarget() != null) mind.eyes(getTarget());
        ShadowLogic.sound(this, ModSounds.CHARGE, alpha() ? 1.2f : 1.7f);
    }

    void scare(int ticks, Entity from) {
        scared = ticks;
        let();
        state(FLEE);
        if (from != null) course = getPos().subtract(from.getPos()).multiply(1, 0, 1).normalize();
    }

    /** Розтектись і зникнути. */
    void slink() {
        ShadowLogic.puddle(this, 1.1f, 24);
        ShadowLogic.puff(this, 10);
        discard();
    }

    /** Для плівок і перевірки. */
    public void test(int what) {
        if (what == HOWL) howl();
        else if (what == SNARL) feint();
        else strike(what);
    }

    public String mood() {
        return pack == null ? "alone" : pack.mode + " " + pack.all.size() + " s" + state();
    }

    // ---- Рух ----

    /** Біжить до точки: сама вибирає, куди ступити; швидкість - блоків за тік. */
    private double run(ServerWorld w, Vec3d to, double top, float agile) {
        double dx = to.x - getX(), dz = to.z - getZ(), d = Math.hypot(dx, dz);
        if (d < 0.2) {
            stay();
            return d;
        }
        float best = Fauna.way(w, getX(), getY(), getZ(), Fauna.bearing(dx, dz), heading, Math.min(Math.max(0.7, d), 1.2 + pace * 5), false);
        if (Float.isNaN(best)) {
            stay();
            return -1;
        }
        float bend = MathHelper.wrapDegrees(best - heading);
        heading += MathHelper.clamp(bend, -agile, agile);
        pace += (top * Math.max(0.3, 1 - Math.abs(bend) / 130) * Math.min(1, 0.3 + d / 2) - pace) * 0.22;
        go(pace);
        setYaw(getYaw() + MathHelper.wrapDegrees(heading - getYaw()) * 0.6f);
        bodyYaw = getYaw();
        return d;
    }

    private void go(double speed) {
        if (hurtTime > 5 || !isOnGround()) return;
        Vec3d f = Vec3d.fromPolar(0, heading);
        setVelocity(f.x * speed, getVelocity().y, f.z * speed);
    }

    private void stay() {
        pace *= 0.6;
        if (isOnGround() && hurtTime < 5) setVelocity(getVelocity().multiply(0.5, 1, 0.5));
    }

    private void turnTo(Vec3d at, float most) {
        float by = MathHelper.wrapDegrees(Fauna.bearing(at.x - getX(), at.z - getZ()) - getYaw());
        setYaw(getYaw() + MathHelper.clamp(by * 0.4f, -most, most));
        bodyYaw = heading = getYaw();
    }

    private void gaze(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        headYaw += MathHelper.wrapDegrees(getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(dx, dz) - getYaw()), -75, 75) - headYaw) * 0.4f;
        setPitch((float) MathHelper.clamp(-Math.toDegrees(Math.atan2(e.getEyeY() - getEyeY(), Math.hypot(dx, dz))), -35, 35));
    }

    private void ahead() {
        headYaw += MathHelper.wrapDegrees(getYaw() - headYaw) * 0.25f;
        setPitch(getPitch() * 0.8f);
    }

    @Override
    protected float turnHead(float bodyRotation, float headRotation) {
        bodyYaw += MathHelper.wrapDegrees(getYaw() - bodyYaw) * (getWorld().isClient ? 0.55f : 1);
        return headRotation;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        inState++;
        if (cool > 0) cool--;
        if (pack == null) new Hunt().add(this);
        pack.think(w);
        if (isRemoved()) return;
        if (isTouchingWater() || getY() < home.y - 26 || age % 40 == 0 && w.getPlayers(p -> p.squaredDistanceTo(this) < 96 * 96).isEmpty()) {
            discard();
            return;
        }
        setTarget(pack.prey(this));
        if (scared > 0) {
            scared--;
            flee(w);
            return;
        }
        if (act(w)) return;
        LivingEntity t = pack.prey(this);
        switch (pack.mode) {
            case ROAM, BREAK -> roam(w);
            case HOWL -> {
                stay();
                if (pack.alpha() == this) {
                    if (state() != HOWL) state(HOWL);
                    if (t != null) turnTo(t.getPos(), 8);
                } else {
                    if (pack.time > 14 + getId() % 9) state(HOWL);
                    if (t != null) gaze(t);
                }
            }
            case STALK -> stalk(w, t);
            case RING -> circle(w, t);
            case LURK -> lurk(w, t);
            case HUNT -> chase(w);
        }
    }

    private void roam(ServerWorld w) {
        AbyssHound a = pack.alpha();
        if (a == this) {
            state(pack.time % 160 > 110 ? SNIFF : TROT);
            if (state() == SNIFF) run(w, getPos().add(Vec3d.fromPolar(0, getYaw() + 40 * MathHelper.sin(inState * 0.14f)).multiply(2)), 0.08, 7);
            else if (pack.goal != null) run(w, pack.goal, 0.19, 7);
            ahead();
            return;
        }
        int i = pack.all.indexOf(this);
        AbyssHound b = i <= 0 ? a : pack.all.get(i - 1);
        Vec3d at = b.getPos().add(Vec3d.fromPolar(0, b.getYaw()).multiply(-2)).add(Vec3d.fromPolar(0, b.getYaw() + 90).multiply(i % 2 == 0 ? 0.9 : -0.9));
        double far = at.subtract(getPos()).horizontalLength();
        state(TROT);
        ahead();
        if (far < 0.8) stay();
        else run(w, at, MathHelper.clamp(0.1 + far * 0.04, 0.1, 0.34), 9);
    }

    /** Крадеться, поки ти не дивишся; глянеш - завмре, припавши до землі. */
    private void stalk(ServerWorld w, LivingEntity t) {
        if (t == null) return;
        state(STALK);
        gaze(t);
        Vec3d to = getPos().subtract(t.getEyePos()).normalize();
        boolean seen = to.dotProduct(t.getRotationVec(1)) > 0.8 && t.canSee(this);
        if (seen) {
            stay();
            turnTo(t.getPos(), 4);
            if (inState % 50 == 25 && random.nextInt(3) == 0) ShadowLogic.sound(this, ModSounds.HOUND, 0.8f);
            return;
        }
        Vec3d at = pack.arc(this);
        if (at.subtract(getPos()).horizontalLength() < 0.6) {
            stay();
            turnTo(t.getPos(), 6);
        } else run(w, at, 0.105, 8);
    }

    /** Лежить у засідці, доки здобич сидить угорі. */
    private void lurk(ServerWorld w, LivingEntity t) {
        if (t == null) return;
        Vec3d at = pack.lurk(this);
        if (at.subtract(getPos()).horizontalLength() < 1.2) {
            stay();
            state(STALK);
            turnTo(t.getPos(), 4);
        } else {
            state(RUN);
            if (run(w, at, 0.3, 10) < 0) stay();
        }
        gaze(t);
    }

    /** У неї цілять: відскакує вбік, поки тятива ще натягнута. */
    void dodge(LivingEntity from) {
        if (random.nextInt(3) != 0 || !isOnGround()) return;
        Vec3d in = from.getPos().subtract(getPos()).multiply(1, 0, 1).normalize(), side = new Vec3d(-in.z, 0, in.x).multiply(random.nextBoolean() ? 1 : -1);
        if (!Sense.safe(this, side, 3)) return;
        setVelocity(side.x * 0.5, 0.26, side.z * 0.5);
        velocityModified = true;
    }

    private void circle(ServerWorld w, LivingEntity t) {
        if (t == null) return;
        double hurt = getHealth() / getMaxHealth();
        // Поранена тримається далі й береже боки
        Vec3d at = pack.slot(this, hurt < 0.35 ? 8.5 : 5.4);
        double far = at.subtract(getPos()).horizontalLength();
        state(far < 0.7 && pace < 0.08 ? STALK : RUN);
        if (run(w, at, MathHelper.clamp(0.13 + far * 0.07, 0.13, 0.42), 12) < 0) turnTo(t.getPos(), 10);
        gaze(t);
    }

    private void chase(ServerWorld w) {
        AbyssDeer d = pack.herd == null ? null : (AbyssDeer) Hunt.nearest(pack.herd.all, getPos());
        if (d == null) {
            roam(w);
            return;
        }
        state(RUN);
        int i = pack.all.indexOf(this);
        Vec3d side = Vec3d.fromPolar(0, d.getYaw() + (i % 2 == 0 ? 90 : -90)).multiply(1.4 * ((i + 1) / 2));
        run(w, d.getPos().add(side), 0.36, 8);
        gaze(d);
        if (d.squaredDistanceTo(this) < 5.5 && cool == 0) {
            cool = 50;
            ShadowLogic.sound(this, ModSounds.HOUND, 1.2f);
            AbyssDeer s = d.looks() == AbyssDeer.STAG ? d : d.herd.other(d, AbyssDeer.STAG);
            if (s != null && s.ready()) s.provoke(this); // старший кидається рогами вперед
        }
    }

    private void flee(ServerWorld w) {
        state(FLEE);
        ahead();
        if (run(w, getPos().add(course.multiply(6)), 0.42, 12) < 0) course = course.rotateY(1.2f + random.nextFloat());
        if (scared == 0) state(TROT);
    }

    // ---- Напад ----

    /** Почате доводить до кінця. Повертає true, поки зайнята. */
    private boolean act(ServerWorld w) {
        LivingEntity t = pack.prey(this);
        if (state() < COIL || state() == FLEE) return false;
        if (t == null) {
            let();
            state(TROT);
            return false;
        }
        Vec3d to = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        double far = to.length();
        switch (state()) {
            case SNARL -> { // лише лякає: сунеться вперед, клацає зубами й відскакує
                gaze(t);
                if (inState < 9) {
                    if (far > 3.2) run(w, t.getPos(), 0.24, 16);
                    else stay();
                } else if (inState == 9) {
                    turnTo(t.getPos(), 40);
                    ShadowLogic.sound(this, ModSounds.SWING, 1.6f);
                    hop(0.42);
                } else if (inState > 20) state(RUN);
                return true;
            }
            case COIL -> {
                turnTo(t.getPos(), 22);
                gaze(t);
                if (inState < 6 && far > 5.2) run(w, t.getPos(), 0.3, 16);
                else stay();
                if (inState > (alpha() ? 15 : 13)) {
                    Vec3d aim = mind.aim(t, 5).subtract(getPos()).multiply(1, 0, 1);
                    double reach = Math.min(8, aim.length() + 0.8);
                    aim = aim.normalize();
                    heading = Fauna.bearing(aim.x, aim.z);
                    setYaw(heading);
                    double speed = MathHelper.clamp(reach / 9.5, 0.4, 0.86);
                    setVelocity(aim.x * speed * 1.55, 0.36 + Math.max(0, t.getY() - getY()) * 0.12, aim.z * speed * 1.55);
                    velocityDirty = true;
                    state(LUNGE);
                    ShadowLogic.sound(this, ModSounds.HOUND, 1.35f);
                    ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 0.9f, 2, 12));
                }
                return true;
            }
            case RUSH -> { // низько, по землі, повз ноги: підрізає
                gaze(t);
                if (inState < 13) {
                    stay();
                    turnTo(t.getPos(), 22);
                    if (inState == 12) course = getPos().add(Blows.ahead(t, 6).subtract(getPos()).multiply(1, 0, 1).normalize().multiply(far + 4.5));
                    return true;
                }
                double left = run(w, course, 0.66, 3);
                pace = Math.max(pace, 0.4);
                if (!touched && far < 1.35 && Math.abs(t.getY() - getY()) < 0.9) {
                    touched = true;
                    pack.bitten(this);
                    if (bite(t, 0.75f, 0.15)) t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 1, false, false));
                }
                if (left < 0.9 || inState > 34) done(24);
                return true;
            }
            case LUNGE -> {
                if (!touched && far < 1.25 + getWidth() * 0.4 && t.getY() - getY() < 1.9 && getY() - t.getY() < 1.7) {
                    touched = true;
                    if (bite(t, 1, 0.25)) {
                        setVelocity(getVelocity().multiply(0.1, 0.4, 0.1));
                        pack.bitten(this);
                        if (random.nextInt(alpha() ? 2 : 3) == 0 && t instanceof ServerPlayerEntity) {
                            held = t;
                            state(BITE);
                            return true;
                        }
                    }
                }
                if (inState > 4 && isOnGround() || inState > 26) {
                    if (touched) {
                        hop(0.55);
                        done(16);
                    } else { // схибила: лапи розʼїхались
                        state(SKID);
                        heading = getYaw();
                        pace = 0.42;
                        w.spawnParticles(ModParticles.DROP, getX(), getY() + 0.1, getZ(), 8, 0.3, 0.05, 0.3, 0.1);
                    }
                }
                return true;
            }
            case SKID -> {
                pace *= 0.86;
                go(pace);
                if (inState > 22) done(20);
                return true;
            }
            case BITE -> hold(w, t, far);
            case HOP -> {
                if (inState > 7 && isOnGround() || inState > 20) state(RUN);
                return true;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Вчепилась і тягне до себе, мотаючи головою. Перекат, ривок чи будь-який удар змусить розтулити щелепи. */
    private void hold(ServerWorld w, LivingEntity t, double far) {
        if (!(held instanceof ServerPlayerEntity p) || !p.isAlive() || far > 3.4 || w.getTime() < ShadowData.get(p).dodgeUntil || hurtTime > 0 || inState > 34) {
            let();
            hop(0.5);
            done(30);
            return;
        }
        turnTo(t.getPos(), 30);
        gaze(t);
        Vec3d back = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
        float best = Fauna.way(w, getX(), getY(), getZ(), Fauna.bearing(back.x, back.z), Fauna.bearing(back.x, back.z), 1.2, false);
        if (!Float.isNaN(best)) {
            Vec3d f = Vec3d.fromPolar(0, best);
            setVelocity(f.x * 0.11, getVelocity().y, f.z * 0.11);
        } else stay();
        if (far > 1.3) {
            p.setVelocity(back.x * 0.16 + 0.05 * Math.cos(inState * 1.1), Math.min(0, p.getVelocity().y), back.z * 0.16 + 0.05 * Math.sin(inState * 1.1));
            p.velocityModified = true;
        }
        if (inState % 11 == 10) bite(t, 0.3f, 0);
    }

    private void let() {
        held = null;
    }

    private boolean bite(LivingEntity t, float part, double knock) {
        if (!t.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part)) return false;
        if (knock > 0) t.takeKnockback(knock, getX() - t.getX(), getZ() - t.getZ());
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, t.getPos().add(0, t.getHeight() * 0.5, 0), 0.75f, 2, 9));
        ShadowLogic.sound(this, ModSounds.CUT, 0.8f);
        return true;
    }

    private void hop(double speed) {
        LivingEntity t = pack.prey(this);
        Vec3d back = t == null ? Vec3d.fromPolar(0, getYaw() + 180) : getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize();
        back = back.rotateY((random.nextFloat() - 0.5f) * 0.9f);
        if (!Fauna.clear(getWorld(), getX(), getY(), getZ(), Fauna.bearing(back.x, back.z), 2.3, false)) return;
        setVelocity(back.x * speed * 1.5, 0.3, back.z * speed * 1.5);
        velocityDirty = true;
    }

    private void done(int rest) {
        mind.learns();
        cool = Wits.rest(this, rest + random.nextInt(14));
        if (state() == SKID) state(RUN);
        else state(HOP);
    }

    /** Удар збив випад. */
    void stagger(int ticks) {
        let();
        cool = ticks + 10;
        if (striking()) state(SKID);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.getAttacker() instanceof AbyssHound) return false;
        // Поки ковзає, не встигаючи стати, відкрита найбільше
        boolean ok = super.damage(source, state() == SKID ? amount * 1.4f : amount);
        if (ok && source.getAttacker() instanceof LivingEntity e && pack != null) {
            if (e instanceof ServerPlayerEntity) pack.provoke(e);
            if (state() == BITE) let();
        }
        return ok;
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (!byPlayer) return;
        if (random.nextInt(3) == 0 || alpha()) dropStack(new ItemStack(ModItems.ESSENCE, alpha() ? 3 : 1));
        if (alpha()) {
            dropStack(new ItemStack(Curios.SCRAP, 1 + random.nextInt(2)));
            if (random.nextInt(4) == 0) dropStack(new ItemStack(ModItems.CORE));
        }
        if (attackingPlayer instanceof ServerPlayerEntity p) {
            Lore.open(p, Lore.Page.HOUNDS);
            if (pack != null && pack.all.stream().noneMatch(h -> h != this && h.isAlive())) relief(p);
        }
    }

    /** Зграї більше немає: сарни, що дивились здаля, підходять подякувати. */
    private void relief(ServerPlayerEntity p) {
        Path.done(p, Path.HOUNDS);
        Kennel.orphan(p, home);
        for (AbyssDeer d : p.getServerWorld().getEntitiesByClass(AbyssDeer.class, getBoundingBox().expand(40, 12, 40), k -> k.herd != null && !k.kept())) {
            if (Fauna.befriend(p, Fauna.Species.DEER)) Fauna.glad(d);
            d.herd.mode = Herd.Mode.LOOK;
            d.herd.who = p;
            d.herd.time = 0;
            d.herd.lasts = 160;
            break;
        }
    }

    // ---- Вигляд ----

    private final float[] mood = new float[12], was = new float[12];

    private void lean(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, was[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, was, 0, mood.length);
        int s = state();
        inState = s == (int) mood[11] ? inState + 1 : 0;
        mood[11] = was[11] = s;
        float moving = limbAnimator.getSpeed();
        lean(0, moving > 0.75f ? 1 : 0, 0.2f);
        lean(1, s == STALK ? 1 : s == COIL || s == RUSH && inState < 13 ? 1.25f : 0, 0.22f);
        lean(2, s == HOWL ? 1 : 0, 0.12f);
        lean(3, s == COIL || s == SNARL || s == RUSH || s == LUNGE ? 1 : s == STALK || s == RUN ? 0.35f : 0, 0.35f);
        lean(4, s == SNIFF ? 1 : 0, 0.15f);
        float up = (float) (getY() - prevY);
        lean(5, s == LUNGE || s == HOP ? MathHelper.clamp(up * 3 + (s == LUNGE ? 0.15f : 0), -1, 1) : 0, 0.45f);
        lean(6, s == BITE ? 1 : 0, 0.4f);
        lean(7, s == SKID ? 1 : 0, 0.35f);
        lean(8, MathHelper.clamp(MathHelper.wrapDegrees(getYaw() - prevYaw) * 0.045f, -0.5f, 0.5f) * Math.min(1, moving), 0.22f);
        lean(9, s == COIL || s == RUSH && inState < 13 ? 1 : 0, 0.3f);
        lean(10, s == FLEE ? 1 : 0, 0.2f);
        if (s == LUNGE && random.nextInt(2) == 0) getWorld().addParticle(ModParticles.DROP, getParticleX(0.4), getRandomBodyY(), getParticleZ(0.4), 0, 0, 0);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return state() == TROT ? null : ModSounds.HOUND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.HOUND;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.HOUND;
    }

    @Override
    public float getSoundPitch() {
        return (alpha() ? 0.75f : 1.1f) + (isDead() ? -0.25f : hurtTime > 0 ? 0.5f : 0) + random.nextFloat() * 0.12f;
    }

    @Override
    protected float getSoundVolume() {
        return 0.8f;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected boolean isDisallowedInPeaceful() {
        return true;
    }
}
