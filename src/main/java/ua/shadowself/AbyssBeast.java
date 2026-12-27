package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Тварина Безодні. Її не можна поранити: злякана, вона тікає, а якщо зірветься з острова - розтане й колись повернеться. */
public abstract class AbyssBeast extends PathAwareEntity implements Calm {
    /** Що робить просто зараз; значення в кожного виду свої. */
    private static final TrackedData<Integer> STATE = DataTracker.registerData(AbyssBeast.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LOOKS = DataTracker.registerData(AbyssBeast.class, TrackedDataHandlerRegistry.INTEGER);

    /** Середина острова, на якому живе. */
    protected Vec3d home = Vec3d.ZERO;
    /** Чиє це Лігво, якщо живе в ньому. */
    protected java.util.UUID keeper;
    protected int scared, inState;
    protected Vec3d from;

    protected AbyssBeast(EntityType<? extends AbyssBeast> type, World world) {
        super(type, world);
        setPersistent();
        setPathfindingPenalty(PathNodeType.WATER, -1);
        setPathfindingPenalty(PathNodeType.WATER_BORDER, 8);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 10).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.23).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 100).add(EntityAttributes.GENERIC_SCALE, 1).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(LOOKS, 0);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    protected void state(int s) {
        if (state() == s) return;
        inState = 0;
        dataTracker.set(STATE, s);
    }

    /** Різновид: роги, малеча, вдача - з одного числа. */
    public int looks() {
        return dataTracker.get(LOOKS);
    }

    protected void looks(int v) {
        dataTracker.set(LOOKS, v);
    }

    void settle(Vec3d home, int range, java.util.UUID keeper) {
        this.home = home;
        this.keeper = keeper;
        setPositionTarget(BlockPos.ofFloored(home), range);
    }

    public boolean kept() {
        return keeper != null;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            System.arraycopy(mood, 0, was, 0, mood.length);
            feel();
        }
        if (!(getWorld() instanceof ServerWorld w)) return;
        inState++;
        if (scared > 0) scared--;
        if (isTouchingWater() || getY() < home.y - 26) melt();
        else if (age % 60 == 0 && w.getPlayers(p -> p.squaredDistanceTo(this) < 110 * 110).isEmpty()) discard();
    }

    /** Тіло стоїть так, як стоїть, а голова дивиться, куди хоче: ванільна гра повертала б усю тварину за поглядом. */
    @Override
    protected float turnHead(float bodyRotation, float headRotation) {
        bodyYaw += MathHelper.wrapDegrees(getYaw() - bodyYaw) * (getWorld().isClient ? 0.55f : 1);
        return headRotation;
    }

    /** Лише на екрані: як далеко зайшов кожен рух, від 0 до 1, тепер і тік тому. */
    private final float[] mood = new float[14], was = new float[14];

    /** Веде рухи до того, що тварина зараз робить. */
    protected void feel() {
    }

    protected final void lean(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }

    protected final void turn(int i, float by) {
        mood[i] += by;
    }

    public final float mood(int i, float delta) {
        return MathHelper.lerp(delta, was[i], mood[i]);
    }

    /** Стекла з переляку чи від справ: повернеться не одразу. */
    boolean melted;

    /** Стекти в землю, а не зникнути. */
    void melt() {
        melted = true;
        ShadowLogic.puddle(this, 1.1f, 24);
        ShadowLogic.puff(this, 10);
        discard();
    }

    /** Удар проходить крізь: тварина лякається, а тінь про це щось каже. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || isRemoved()) return false;
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) {
            discard();
            return true;
        }
        Entity by = source.getAttacker();
        if (by != null && scared < 60) {
            from = by.getPos();
            scared = 90;
            ShadowLogic.puff(this, 8);
            startled();
            if (by instanceof ServerPlayerEntity p) Lore.say(p, Lore.Line.DONT);
            struck(by);
        }
        return false;
    }

    protected void startled() {
    }

    /** Хто саме вдарив: дехто вміє й відповісти. */
    protected void struck(Entity by) {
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
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    protected final void face(double x, double z, float k) {
        float to = (float) Math.toDegrees(Math.atan2(getX() - x, z - getZ()));
        setYaw(getYaw() + MathHelper.wrapDegrees(to - getYaw()) * k);
        bodyYaw = headYaw = getYaw();
    }

    // ---- Хода без пошуку шляху: тварина сама бачить, куди ступити ----

    /** Швидкість зараз, блоків за тік. */
    protected double pace;
    private float heading = Float.NaN;
    /** Стрибок на бігу: скільки вже летить, скільки всього, як високо. */
    private int air = -1, flight;
    private double high, ground = Double.NaN;
    private Vec3d leap, land;

    protected final void byHand() {
        setAiDisabled(true);
        setNoGravity(true);
        noClip = true;
    }

    private double footing() {
        return Double.isNaN(ground) || Math.abs(ground - getY()) > 3 ? getY() : ground;
    }

    /** Біжить до точки дугою: розганяється, повертає плавно, обминає дерева й прірву. agile - градусів за тік. Повертає відстань, що лишилась; -1 - далі нікуди. */
    protected final double run(ServerWorld w, Vec3d to, double top, float agile) {
        double dx = to.x - getX(), dz = to.z - getZ(), d = Math.hypot(dx, dz);
        if (Float.isNaN(heading) || pace < 0.01) heading = getYaw();
        float best = Fauna.way(w, getX(), footing(), getZ(), Fauna.bearing(dx, dz), heading, Math.min(Math.max(0.7, d), 1.2 + pace * 7), getHeight() > 1);
        if (Float.isNaN(best)) {
            halt();
            face(home.x, home.z, 0.1f);
            heading = getYaw();
            return -1;
        }
        float bend = MathHelper.wrapDegrees(best - heading);
        heading += MathHelper.clamp(bend, -agile, agile);
        double go = top * Math.max(0.25, 1 - Math.abs(bend) / 110) * Math.min(1, 0.25 + d / 1.6);
        pace += (go - pace) * (go > pace ? 0.13 : 0.24);
        double x = getX() - Math.sin(Math.toRadians(heading)) * pace, z = getZ() + Math.cos(Math.toRadians(heading)) * pace, y = Fauna.floor(w, x, footing(), z, 1.6);
        if (Double.isNaN(y) || Math.abs(y - footing()) > 1.15) { // іще не встиг повернути: гальмує, а не йде в прірву
            pace *= 0.4;
            x = getX();
            z = getZ();
            y = footing();
            heading += MathHelper.clamp(MathHelper.wrapDegrees(best - heading), -agile * 2, agile * 2);
        }
        settle(w, x, y, z);
        setYaw(getYaw() + MathHelper.wrapDegrees(heading - getYaw()) * 0.6f);
        bodyYaw = getYaw();
        return d;
    }

    private void settle(ServerWorld w, double x, double y, double z) {
        ground = MathHelper.lerp(0.5, footing(), y);
        double up = 0;
        if (air >= 0) {
            float t = ++air / (float) flight;
            up = 4 * t * (1 - t) * high;
            if (air >= flight) {
                air = -1;
                landed(w);
            }
        }
        setPosition(x, ground + up, z);
    }

    /** Торкнулась землі після стрибка на бігу. */
    protected void landed(ServerWorld w) {
    }

    /** Підскочити, не спиняючись. */
    protected final void bound(double height, int ticks) {
        if (air >= 0) return;
        air = 0;
        flight = ticks;
        high = height;
    }

    protected final boolean airborne() {
        return air >= 0;
    }

    /** Стоїть; якщо був у стрибку - долітає. */
    protected final void halt() {
        pace *= 0.6;
        if (pace < 0.02) pace = 0;
        if (getWorld() instanceof ServerWorld w && (air >= 0 || pace > 0)) {
            double x = getX() - Math.sin(Math.toRadians(getYaw())) * pace, z = getZ() + Math.cos(Math.toRadians(getYaw())) * pace, y = Fauna.floor(w, x, footing(), z, 1.6);
            if (Double.isNaN(y) || Math.abs(y - footing()) > 1.15) {
                x = getX();
                z = getZ();
                y = footing();
                pace = 0;
            }
            settle(w, x, y, z);
        }
    }

    /** Повертає голову до точки, а тіло лишає; далі, ніж дозволяє шия, не викручує. */
    protected final void gaze(double x, double y, double z, float k) {
        double dx = x - getX(), dz = z - getZ();
        float yaw = getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(dx, dz) - getYaw()), -72, 72), tilt = (float) -Math.toDegrees(Math.atan2(y - getY() - getHeight() * 0.85, Math.hypot(dx, dz)));
        headYaw += MathHelper.wrapDegrees(yaw - headYaw) * k;
        setPitch(getPitch() + (MathHelper.clamp(tilt, -40, 40) - getPitch()) * k);
    }

    protected final void gaze(Entity e, float k) {
        gaze(e.getX(), e.getEyeY(), e.getZ(), k);
    }

    /** Дивиться вперед. */
    protected final void ahead(float k) {
        headYaw += MathHelper.wrapDegrees(getYaw() - headYaw) * k;
        setPitch(getPitch() * (1 - k));
    }

    /** Повільно повертається до точки всім тілом. */
    protected final void turnTo(double x, double z, float most) {
        float by = MathHelper.wrapDegrees(Fauna.bearing(x - getX(), z - getZ()) - getYaw());
        setYaw(getYaw() + MathHelper.clamp(by * 0.25f, -most, most));
        bodyYaw = heading = getYaw();
    }

    /** Місце на своєму острові неподалік; null - не знайшлося. */
    protected final Vec3d somewhere(ServerWorld w, Vec3d near, double least, double most) {
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = least + random.nextDouble() * (most - least), x = near.x + Math.cos(a) * d, z = near.z + Math.sin(a) * d, y = Fauna.floor(w, x, near.y, z, 4);
            if (!Double.isNaN(y) && Math.hypot(x - home.x, z - home.z) < getPositionTargetRange()) return new Vec3d(x, y, z);
        }
        return null;
    }

    /** Крок до точки по землі. Де землі немає - стрибок до найближчого каменю попереду. Повертає true, коли дійшов. */
    protected final boolean walk(ServerWorld w, Vec3d to, double speed) {
        double dx = to.x - getX(), dz = to.z - getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < speed + 0.05) return true;
        double x = getX() + dx / d * speed, z = getZ() + dz / d * speed;
        face(to.x, to.z, 0.35f);
        double y = Fauna.floor(w, x, getY(), z, 1.6);
        if (Double.isNaN(y) || Math.abs(y - getY()) > 1.15) {
            for (double f = 1; f < 9; f += 0.5) { // шукає, куди стрибнути
                double lx = getX() + dx / d * f, lz = getZ() + dz / d * f, ly = Fauna.floor(w, lx, getY(), lz, 6);
                if (Double.isNaN(ly) || f < 1.5 && Math.abs(ly - getY()) < 0.6) continue;
                spring(new Vec3d(lx, ly, lz), 7 + (int) (f * 1.6 + Math.abs(ly - getY())), 0.6 + 0.12 * f);
                return f >= d - 0.5; // перестрибнув точку - вона вже позаду, назад не вертатися
            }
            return true; // далі дороги немає: веде до наступної точки
        }
        setPosition(x, MathHelper.lerp(0.5, getY(), y), z);
        ground = getY();
        return false;
    }

    private int hop = -1, span;
    private double arc;

    /** Стрибок дугою в точку. */
    protected final void spring(Vec3d to, int ticks, double height) {
        leap = getPos();
        land = to;
        hop = 0;
        span = ticks;
        arc = height;
        air = -1;
    }

    /** Летить у стрибку; повертає true, доки не торкнеться землі. */
    protected final boolean hopping() {
        if (hop < 0) return false;
        float t = ++hop / (float) span;
        Vec3d at = leap.lerp(land, t);
        setPosition(at.x, at.y + 4 * t * (1 - t) * arc, at.z);
        face(land.x, land.z, 0.4f);
        if (hop < span) return true;
        hop = -1;
        setPosition(land);
        ground = land.y;
        return false;
    }

    /** Наскільки далеко зайшов стрибок у точку: від 0 до 1; -1 - не стрибає. */
    protected final float springing() {
        return hop < 0 ? -1 : hop / (float) span;
    }

    /** Найближчий гравець, якого варто помічати. */
    protected final PlayerEntity close(double range) {
        return getWorld().getClosestPlayer(getX(), getY(), getZ(), range, e -> e instanceof PlayerEntity p && !p.isSpectator() && p.isAlive());
    }

    public abstract Fauna.Species species();
}
