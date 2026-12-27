package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.JumpingMount;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Скакун із рідкої тіні. Біжить по землі, по воді й лаві, а впершись у стіну - по ній угору й уздовж.
 * Рух, як і в коня, рахує клієнт вершника; сервер перевіряє, топче ворогів і знає, коли скакунові танути.
 */
public class ShadowSteed extends LivingEntity implements JumpingMount {
    /** Скільки тіків він здіймається з калюжі й скільки тане. */
    public static final int RISE = 16, MELT = 16;
    /** Стан, який бачать усі: три біти поверхні (0 - земля, інакше Direction.getId() + 1), далі прапорці. */
    public static final int GALLOP = 8, FLUID = 16, MELTING = 32, REARING = 64, CHARGING = 128;
    private static final int FROM_RIDER = 7 | GALLOP | FLUID;
    /** Половина ширини тіла й висота сідла. */
    public static final double HALF = 0.475;
    private static final double SADDLE = 1.43;

    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(ShadowSteed.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ShadowSteed.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LEVEL = DataTracker.registerData(ShadowSteed.class, TrackedDataHandlerRegistry.INTEGER);
    /** Зростає щоразу, коли скакун здіймається з калюжі знову. */
    private static final TrackedData<Integer> BIRTHS = DataTracker.registerData(ShadowSteed.class, TrackedDataHandlerRegistry.INTEGER);

    // Рахує той, хто веде: клієнт вершника або сервер для скакуна без вершника
    private Direction wall;
    private boolean fluid;
    private int free;
    private float leap;
    private Vec3d pace = Vec3d.ZERO;

    /** Нахил тіла до поверхні й зсув копит до неї: згладжено, однаково на обох боках. */
    private final Quaternionf tilt = new Quaternionf(), lastTilt = new Quaternionf();
    private Vec3d shift = Vec3d.ZERO, lastShift = Vec3d.ZERO;
    private float duck, lastDuck;
    /** Наскільки скакун більший за свою викройку: дорослому вершникові - дорослий кінь. */
    public static final float SIZE = 1.12f;
    private int born, melted, alone, rearing, charging, mire, missile;
    private Vec3d before, arrived;
    private int arriving;
    private final Map<Integer, Integer> trampled = new HashMap<>();
    private final List<Vec3d> puddles = new ArrayList<>();
    private Vec3d thrown = Vec3d.ZERO;

    public ShadowSteed(EntityType<? extends ShadowSteed> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER, Optional.empty());
        builder.add(STATE, 0);
        builder.add(LEVEL, ShadowData.LV_STEED);
        builder.add(BIRTHS, 0);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (BIRTHS.equals(data)) born = age;
    }

    /** Калюжа під ногами здіймається скакуном, і вершник уже в сідлі. */
    static ShadowSteed raise(ServerPlayerEntity p, ShadowData d, Vec3d at) {
        ShadowSteed s = new ShadowSteed(ModEntities.STEED, p.getServerWorld());
        s.dataTracker.set(OWNER, Optional.of(p.getUuid()));
        s.dataTracker.set(LEVEL, d.level);
        s.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw(), 0);
        s.bodyYaw = s.headYaw = s.prevBodyYaw = s.prevHeadYaw = p.getYaw();
        s.setVelocity(p.getVelocity().multiply(1, 0, 1));
        s.setOnGround(p.isOnGround());
        p.getServerWorld().spawnEntity(s);
        s.rise(p);
        p.startRiding(s, true);
        d.steed = s;
        return s;
    }

    private void rise(Entity near) {
        ShadowLogic.fx(near, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.9f, tone(), 40));
        ShadowLogic.puff(this, 24);
        ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.6f);
        ShadowLogic.sound(this, SoundEvents.ENTITY_SKELETON_HORSE_AMBIENT, 0.55f);
    }

    // ---- Що знають усі ----

    public UUID ownerId() {
        return dataTracker.get(OWNER).orElse(null);
    }

    public int level() {
        return dataTracker.get(LEVEL);
    }

    private int state() {
        return dataTracker.get(STATE);
    }

    private void state(int bit, boolean on) {
        int now = state(), next = on ? now | bit : now & ~bit;
        if (next != now) dataTracker.set(STATE, next);
    }

    /** Стіна, по якій біжить, або null. */
    public Direction wall() {
        if (leads()) return wall;
        int code = state() & 7;
        return code == 0 ? null : Direction.byId(code - 1);
    }

    public boolean onFluid() {
        return leads() ? fluid : (state() & FLUID) != 0;
    }

    public boolean gallops() {
        return (state() & GALLOP) != 0;
    }

    public boolean melting() {
        return (state() & MELTING) != 0;
    }

    public boolean rears() {
        return (state() & REARING) != 0;
    }

    public boolean charges() {
        return (state() & CHARGING) != 0;
    }

    /** Стоїть хоч на чомусь: землі, воді чи стіні. */
    public boolean footed() {
        return isOnGround() || onFluid() || wall() != null;
    }

    /** Наскільки виріс із калюжі, 0..1. */
    public float grown(float tickDelta) {
        float t = MathHelper.clamp((age - born + tickDelta) / RISE, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public Quaternionf tilt(float tickDelta) {
        return new Quaternionf(lastTilt).slerp(tilt, tickDelta);
    }

    /** Де середина між копитами відносно позиції. */
    public Vec3d shift(float tickDelta) {
        return lastShift.lerp(shift, tickDelta);
    }

    /** Як низько пригнувся вершник, у блоках. */
    public float duck(float tickDelta) {
        return MathHelper.lerp(tickDelta, lastDuck, duck);
    }

    /** Відтінок калюж: свій у кожного покоління тіні. */
    private int tone() {
        int stage = ShadowData.stage(level());
        return stage == 2 ? 3 : stage;
    }

    /** Рух цим клієнтом (або сервером, коли вершника немає). */
    private boolean leads() {
        return isLogicalSideForUpdatingMovement();
    }

    // ---- Привид: шкоди не зазнає, нікого не штовхає ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        return source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.damage(source, amount);
    }

    @Override
    public boolean canHit() {
        return !melting() && !hasPassengers();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(Entity entity) {
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    /** Без сердець скакуна на екрані: замість них видно голод вершника. */
    @Override
    public boolean isLiving() {
        return false;
    }

    @Override
    public boolean isClimbing() {
        return false;
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean hasNoGravity() {
        return true; // вагу рахує сам рух
    }

    @Override
    public boolean canSprintAsVehicle() {
        return true;
    }

    @Override
    public Iterable<ItemStack> getArmorItems() {
        return List.of();
    }

    @Override
    public ItemStack getEquippedStack(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void equipStack(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public Arm getMainArm() {
        return Arm.RIGHT;
    }

    /** Голова, хвіст і вершник виходять далеко за межі тіла: не зникати, коли саме воно за краєм екрана. */
    @Override
    public Box getVisibilityBoundingBox() {
        return getBoundingBox().expand(1.8);
    }

    // ---- Вершник ----

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengerList().isEmpty();
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hasPassengers() || melting() || !player.getUuid().equals(ownerId())) return ActionResult.PASS;
        if (!getWorld().isClient) player.startRiding(this);
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        Vec3d at = seat(passenger);
        updater.accept(passenger, at.x, at.y, at.z);
        if (passenger instanceof LivingEntity l) l.bodyYaw = bodyYaw;
    }

    /** Крок крізь тінь - це мить, а не довгий політ: ні скакун, ні вершник не пливуть між двома місцями. */
    @Override
    public void updatePositionAndAngles(double x, double y, double z, float yaw, float pitch) {
        boolean far = squaredDistanceTo(x, y, z) > 9;
        super.updatePositionAndAngles(x, y, z, yaw, pitch);
        if (!far || !getWorld().isClient) return;
        resetPosition();
        for (Entity p : getPassengerList()) {
            updatePassengerPosition(p);
            p.resetPosition();
        }
    }

    /**
     * Куди поставити вершника, щоб його очі були там, де голова сидить у сідлі, хоч би як нахилився скакун.
     */
    private Vec3d seat(Entity passenger) {
        double eye = passenger.getStandingEyeHeight(), big = eye / 1.62, g = grown(1);
        Vector3f up = tilt.transform(new Vector3f(0, 1, 0)), ahead = tilt.transform(new Vector3f(-MathHelper.sin(getYaw() * MathHelper.RADIANS_PER_DEGREE), 0, MathHelper.cos(getYaw() * MathHelper.RADIANS_PER_DEGREE)));
        double high = SADDLE * g + 0.6 * big * (1 - g) + 1.02 * big - duck;
        return getPos().add(shift).add(up.x * high - ahead.x * 0.06, up.y * high - ahead.y * 0.06 - eye, up.z * high - ahead.z * 0.06);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        double r = passenger.getWidth() / 2 - 0.001, h = passenger.getHeight();
        Direction w = wall();
        Vec3d off = w == null ? Vec3d.ZERO : Vec3d.of(w.getVector()).multiply(-0.15);
        Vec3d side = Vec3d.fromPolar(0, getYaw() + 90).multiply(0.9);
        for (Vec3d at : new Vec3d[]{getPos().add(off), getPos().add(side), getPos().subtract(side), getPos().add(0, 0.6, 0)}) {
            if (getWorld().isSpaceEmpty(passenger, new Box(at.x - r, at.y + 0.01, at.z - r, at.x + r, at.y + h, at.z + r))) return at;
        }
        return getPos();
    }

    // ---- Стрибок: шкала така сама, як у коня ----

    @Override
    public void setJumpStrength(int strength) {
        leap = strength >= 90 ? 1 : 0.12f + 0.88f * Math.max(0, strength) / 90f;
    }

    @Override
    public boolean canJump() {
        return !melting() && !rears() && footed();
    }

    @Override
    public void startJumping(int height) {
        ShadowLogic.sound(this, ModSounds.WHOOSH, 0.8f);
        ShadowLogic.sound(this, SoundEvents.ENTITY_HORSE_JUMP, 0.6f);
        ShadowLogic.puddle(this, 1.1f, 18);
    }

    @Override
    public void stopJumping() {
    }

    /** Помах крил вершника несе й скакуна. */
    public void flap(Vec3d velocity) {
        setVelocity(velocity);
        pace = velocity.multiply(1, 0, 1);
        free = 4;
        wall = null;
    }

    // ---- Рух ----

    /** Блоків за тік: ристю й учвал. */
    public static double speed(int level, boolean gallop) {
        return gallop ? 0.5 + level * 0.0075 : 0.28 + level * 0.003;
    }

    @Override
    public void travel(Vec3d input) {
        if (!leads()) return;
        if (getControllingPassenger() instanceof PlayerEntity p) ride(p);
        else drift();
    }

    /** Без вершника: стоїть, падає або мчить снарядом. */
    private void drift() {
        wall = null;
        if (missile > 0) {
            move(MovementType.SELF, thrown);
            thrown = new Vec3d(thrown.x, Math.max(-0.7, thrown.y - 0.05), thrown.z);
            return;
        }
        double vy = getVelocity().y - 0.075;
        Vec3d v = new Vec3d(getVelocity().x * 0.8, vy, getVelocity().z * 0.8);
        v = buoy(v);
        move(MovementType.SELF, v);
        setVelocity(isOnGround() || fluid ? new Vec3d(v.x, 0, v.z) : v);
    }

    private void ride(PlayerEntity p) {
        if (free > 0) free--;
        boolean still = age - born < RISE - 3 || rears() || melting();
        float f = still ? 0 : Math.signum(p.forwardSpeed), s = still ? 0 : Math.signum(p.sidewaysSpeed);
        boolean charge = charges();
        if (charge) f = 1;
        boolean gallop = charge || p.isSprinting() && f > 0;
        // Повертається за поглядом, але не миттєво: учвал заносить
        float want = MathHelper.wrapDegrees(p.getYaw() - getYaw());
        if (f != 0 || s != 0 || Math.abs(want) > 65) setYaw(getYaw() + want * (gallop ? 0.3f : 0.42f));
        setPitch(0);
        double top = speed(level(), gallop) * (charge ? 1.75 : 1) * (f < 0 ? 0.4 : 1);
        Vec3d ahead = Vec3d.fromPolar(0, getYaw()), left = Vec3d.fromPolar(0, getYaw() - 90);
        Vec3d wish = ahead.multiply(f).add(left.multiply(s * 0.55));
        if (wish.lengthSquared() > 1) wish = wish.normalize();
        float jump = leap;
        leap = 0;
        p.fallDistance = 0;
        fallDistance = 0;
        if (wall != null) climb(p, wish, top * 0.85, f > 0, jump);
        else run(p, wish, top, f > 0, jump);
    }

    private void run(PlayerEntity p, Vec3d wish, double top, boolean forward, float jump) {
        boolean ground = isOnGround() || fluid;
        pace = pace.lerp(wish.multiply(top), ground ? 0.2 : 0.07);
        double vy = getVelocity().y;
        if (jump > 0 && ground) {
            vy = 0.44 + jump * (0.36 + level() * 0.006);
            pace = pace.add(Vec3d.fromPolar(0, getYaw()).multiply(wish.lengthSquared() > 0 ? 0.1 + 0.2 * jump : 0));
            fluid = false;
            free = 5;
            setOnGround(false);
        } else vy = ground ? -0.08 : Math.max(-2.2, vy - 0.072);
        Vec3d v = new Vec3d(pace.x, vy, pace.z);
        if (free == 0 || vy < 0) v = buoy(v);
        Vec3d from = getPos();
        move(MovementType.SELF, v);
        Vec3d moved = getPos().subtract(from);
        if (horizontalCollision && !fluid) pace = new Vec3d(moved.x, 0, moved.z).lerp(pace, 0.3);
        setVelocity(moved.x, isOnGround() || fluid ? 0 : verticalCollision && vy > 0 ? 0 : v.y, moved.z);
        if (forward && free == 0 && horizontalCollision) mount(p, wish);
    }

    /** Вперся у стіну, вищу за сходинку: далі біжить нею. */
    private void mount(PlayerEntity p, Vec3d wish) {
        Direction d = Direction.getFacing(wish.x, 0, wish.z);
        if (wish.dotProduct(Vec3d.of(d.getVector())) < 0.45 || !touches(d, 0.14, 0) || !tall(d) || tired(p)) return;
        wall = d;
        fluid = false;
        pace = new Vec3d(0, Math.max(0.2, pace.length() * 0.7), 0);
        setVelocity(Vec3d.ZERO);
    }

    private static boolean tired(PlayerEntity p) {
        Net.Sync s = p.getWorld().isClient ? Net.CLIENT.get(p.getId()) : null;
        return s != null && s.level() < ShadowData.MAX_LEVEL && s.energy() < 2;
    }

    /** Чи стіна справді здіймається далі, а не кінчається сходинкою. */
    private boolean tall(Direction d) {
        return !getWorld().isSpaceEmpty(this, getBoundingBox().contract(0.02, 0.02, 0.02).offset(Vec3d.of(d.getVector()).multiply(0.16)).offset(0, 1.15, 0));
    }

    private boolean touches(Direction d, double distance, double up) {
        return !getWorld().isSpaceEmpty(this, getBoundingBox().contract(0.02, 0.3, 0.02).offset(Vec3d.of(d.getVector()).multiply(distance + 0.02)).offset(0, up, 0));
    }

    /**
     * Стіною. Підлогу наче розгорнуто на неї: «до стіни» стає «вгору», «від неї» - «вниз», а вбік лишається вбік.
     */
    private void climb(PlayerEntity p, Vec3d wish, double top, boolean forward, float jump) {
        Vec3d into = Vec3d.of(wall.getVector());
        if (jump > 0) {
            Vec3d look = p.getRotationVector();
            Vec3d v = into.multiply(-0.42 - 0.34 * jump).add(look.multiply(0.22 + 0.2 * jump));
            wall = null;
            free = 9;
            pace = v.multiply(1, 0, 1);
            setVelocity(v.x, Math.max(0.3, 0.34 + 0.42 * jump + look.y * 0.3), v.z);
            move(MovementType.SELF, getVelocity());
            return;
        }
        double in = wish.dotProduct(into);
        Vec3d along = new Vec3d(0, in, 0).add(wish.subtract(into.multiply(in))).multiply(top);
        // Зупинився - рідина поволі сповзає
        if (along.lengthSquared() < 1e-4) along = new Vec3d(0, -0.035, 0);
        pace = pace.lerp(along, 0.24);
        Vec3d from = getPos();
        move(MovementType.SELF, pace.add(into.multiply(0.08)));
        Vec3d moved = getPos().subtract(from);
        setVelocity(moved);
        if (tired(p)) {
            release(into.multiply(-0.15));
            return;
        }
        if (isOnGround() && pace.y < 0.01) { // зійшов на землю
            release(into.multiply(-0.2).add(pace.x, 0, pace.z));
            return;
        }
        if (!touches(wall, 0.2, 0)) {
            if (pace.y > 0.06) { // край: перемахує через нього
                Vec3d over = into.multiply(Math.max(0.26, pace.y * 0.62));
                release(over.add(pace.x, Math.min(0.46, 0.22 + pace.y * 0.36), pace.z));
                free = 7;
            } else {
                Direction round = pace.multiply(1, 0, 1).length() > 0.08 ? Direction.getFacing(-pace.x, 0, -pace.z) : null;
                move(MovementType.SELF, into.multiply(HALF * 1.6));
                if (round != null && touches(round, 0.5, 0)) { // зовнішній ріг: огинає
                    move(MovementType.SELF, Vec3d.of(round.getVector()).multiply(0.5));
                    wall = round;
                } else if (!touches(wall, 0.2, 0)) release(pace);
            }
            return;
        }
        // Внутрішній ріг: з однієї стіни на іншу
        if (horizontalCollision) for (Direction d : Direction.Type.HORIZONTAL) {
            if (d.getAxis() == wall.getAxis() || wish.dotProduct(Vec3d.of(d.getVector())) < 0.5 || !touches(d, 0.12, 0)) continue;
            wall = d;
            return;
        }
    }

    private void release(Vec3d velocity) {
        wall = null;
        pace = velocity.multiply(1, 0, 1);
        setVelocity(velocity);
    }

    /** Поверхня води чи лави тримає копита; пірнув - виштовхує нагору. */
    private Vec3d buoy(Vec3d v) {
        double top = surface(v.y);
        fluid = false;
        if (Double.isNaN(top)) return v;
        double gap = getY() - top;
        if (gap < -0.55) return new Vec3d(v.x * 0.9, Math.min(0.34, Math.max(v.y, 0) + 0.1), v.z * 0.9);
        if (v.y > 0.02 && gap > -0.02) return v;
        if (gap + v.y > 0.001) return v;
        fluid = true;
        fallDistance = 0;
        return new Vec3d(v.x, MathHelper.clamp(-gap, -Math.abs(v.y) - 0.1, 0.2), v.z);
    }

    /** Висота рідини під копитами або NaN. */
    private double surface(double fall) {
        BlockPos.Mutable at = new BlockPos.Mutable();
        int from = MathHelper.floor(getY() + 1.2), to = MathHelper.floor(getY() + Math.min(0, fall) - 0.2);
        for (int y = from; y >= to; y--) {
            at.set(MathHelper.floor(getX()), y, MathHelper.floor(getZ()));
            FluidState s = getWorld().getFluidState(at);
            if (s.isEmpty()) continue;
            if (!s.isIn(FluidTags.WATER) && !s.isIn(FluidTags.LAVA)) continue;
            return getWorld().getFluidState(at.up()).isEmpty() ? y + s.getHeight(getWorld(), at) : y + 1.2; // ще глибше
        }
        return Double.NaN;
    }

    // ---- Щотіку ----

    @Override
    public void tick() {
        lastTilt.set(tilt);
        lastShift = shift;
        super.tick();
        bodyYaw = headYaw = getYaw();
        Direction w = wall();
        Vec3d into = w == null ? Vec3d.ZERO : Vec3d.of(w.getVector());
        Quaternionf to = w == null ? new Quaternionf() : new Quaternionf().rotationTo(0, 1, 0, (float) -into.x, 0, (float) -into.z);
        tilt.slerp(to, 0.32f).normalize();
        shift = shift.lerp(w == null ? Vec3d.ZERO : into.multiply(HALF).add(0, getHeight() / 2, 0), 0.32);
        lastDuck = duck;
        if (getFirstPassenger() != null) duck(getFirstPassenger());
        if (getWorld() instanceof ServerWorld world) serverTick(world);
    }

    /** Під низькою стелею вершник пригинається. */
    private void duck(Entity p) {
        float want = 0;
        if (wall() == null) {
            double eye = getY() + SADDLE * grown(1) + 1.02 * p.getStandingEyeHeight() / 1.62;
            // Пригинається ще перед стелею; на сервері рух приходить пакетами між тіками, тому prevX там мовчить
            Vec3d was = getWorld().isClient ? new Vec3d(prevX, 0, prevZ) : before == null ? getPos() : before, ahead = getPos().subtract(was).multiply(5, 0, 5);
            if (ahead.lengthSquared() > 16) ahead = Vec3d.ZERO;
            for (want = 0; want < 0.9f; want += 0.3f) {
                if (getWorld().isSpaceEmpty(p, new Box(getX() - 0.2, eye - want - 0.15, getZ() - 0.2, getX() + 0.2, eye - want + 0.18, getZ() + 0.2).stretch(ahead))) break;
            }
        }
        duck += (Math.min(0.9f, want) - duck) * 0.45f;
        if (duck < 0.01f) duck = 0;
    }

    private void serverTick(ServerWorld w) {
        if (melting()) {
            if (++melted >= MELT) discard();
            return;
        }
        UUID id = ownerId();
        ServerPlayerEntity owner = id == null ? null : w.getServer().getPlayerManager().getPlayer(id);
        if (owner == null || !owner.isAlive() || owner.getWorld() != w) {
            melt();
            return;
        }
        ShadowData d = ShadowData.get(owner);
        if (d.level != level()) dataTracker.set(LEVEL, d.level);
        if (rearing > 0 && --rearing == 0) state(REARING, false);
        if (charging > 0 && --charging == 0) state(CHARGING, false);
        if (arriving > 0 && --arriving == 0) arrived = null;
        if (missile > 0) {
            fly(owner, d);
            return;
        }
        boolean ridden = getControllingPassenger() == owner;
        if (!ridden) {
            state(FROM_RIDER, false);
            if (++alone > 120 || squaredDistanceTo(owner) > 32 * 32) melt();
        } else alone = 0;
        Vec3d moved = before == null ? Vec3d.ZERO : getPos().subtract(before);
        before = getPos();
        if (ridden && moved.length() < 4) trample(owner, d, moved);
        mire(owner);
    }

    /** Учвал збиває з ніг усіх ворогів на шляху. */
    private void trample(ServerPlayerEntity p, ShadowData d, Vec3d moved) {
        if (moved.length() < (charges() ? 0.3 : 0.4)) return;
        Box path = getBoundingBox().expand(charges() ? 0.75 : 0.4, 0.2, charges() ? 0.75 : 0.4).stretch(moved.multiply(1.6));
        for (LivingEntity e : ShadowLogic.enemies(p, getPos().add(moved), 4)) {
            if (!e.getBoundingBox().intersects(path) || age - trampled.getOrDefault(e.getId(), -100) < 14) continue;
            trampled.put(e.getId(), age);
            Skills.hit(p, e, (charges() ? 8 : 3) + d.level * (charges() ? 0.3f : 0.13f));
            Vec3d side = e.getPos().subtract(getPos()).multiply(1, 0, 1);
            Vec3d out = side.lengthSquared() < 1e-3 ? moved.normalize() : side.normalize().multiply(0.6).add(moved.normalize().multiply(0.7));
            double hold = 1 - 0.7 * e.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE), force = charges() ? 1.15 : 0.7;
            e.setVelocity(out.x * force * hold, (charges() ? 0.5 : 0.36) * hold, out.z * force * hold);
            e.velocityModified = true;
            ShadowLogic.sound(e, ModSounds.SPLAT, 0.8f);
            ShadowLogic.puff(e, 8);
        }
        if (trampled.size() > 60) trampled.values().removeIf(t -> age - t > 40);
    }

    /** Розсипається назад у калюжу. */
    public void melt() {
        if (melting() || getWorld().isClient) return;
        state(MELTING, true);
        removeAllPassengers();
        ShadowLogic.puddle(this, 1.7f, 34);
        ShadowLogic.puff(this, 20);
        ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.65f);
    }

    // ---- Навички в сідлі ----

    void charge(int ticks) {
        charging = ticks;
        state(CHARGING, true);
        trampled.clear();
        ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.2f, tone(), ticks));
        ShadowLogic.sound(this, SoundEvents.ENTITY_SKELETON_HORSE_AMBIENT, 0.8f);
        ShadowLogic.sound(this, ModSounds.WHOOSH, 0.7f);
    }

    /** Стає дибки й б'є копитами в землю. */
    void stomp(ServerPlayerEntity p, ShadowData d) {
        rearing = 13;
        state(REARING, true);
        ShadowLogic.sound(this, SoundEvents.ENTITY_SKELETON_HORSE_AMBIENT, 0.6f);
        ShadowTasks.run(t -> {
            if (isRemoved() || melting() || !p.isAlive()) return false;
            if (t < 14) return true;
            Vec3d at = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.7));
            double r = 4.6 + d.level * 0.03;
            for (LivingEntity e : ShadowLogic.enemies(p, at, r)) {
                Skills.hit(p, e, 7 + d.level * 0.28f);
                Vec3d out = e.getPos().subtract(at).multiply(1, 0, 1).normalize();
                e.setVelocity(out.x * 0.75, 0.5, out.z * 0.75);
                e.velocityModified = true;
            }
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, at, (float) r, 0, 16));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, at, (float) r * 0.55f, 0, 22));
            ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
            return false;
        });
    }

    /** Пірнає в калюжу й виринає далеко попереду разом із вершником. */
    boolean blink(ServerPlayerEntity p, double range) {
        Vec3d dir = Vec3d.fromPolar(0, p.getYaw()), best = null;
        for (double far = range; far >= 3 && best == null; far -= 1) {
            for (double up : new double[]{0, 1, 2, 3, -1, -2, -3, -4}) {
                Vec3d at = getPos().add(dir.multiply(far)).add(0, up, 0);
                Box box = new Box(at.x - HALF, at.y + 0.02, at.z - HALF, at.x + HALF, at.y + 2.4, at.z + HALF);
                if (!getWorld().isSpaceEmpty(this, box) || getWorld().isSpaceEmpty(this, box.offset(0, -0.55, 0)) && getWorld().getFluidState(BlockPos.ofFloored(at.x, at.y - 0.4, at.z)).isEmpty()) continue;
                best = at;
                break;
            }
        }
        if (best == null) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.9f, tone(), 30));
        ShadowLogic.puff(this, 24);
        arrived = best;
        arriving = 30;
        refreshPositionAndAngles(best.x, best.y, best.z, p.getYaw(), 0);
        before = best;
        updatePassengerPosition(p);
        dataTracker.set(BIRTHS, dataTracker.get(BIRTHS) + 1);
        born = age;
        p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.VehicleMoveS2CPacket(this));
        rise(p);
        ShadowLogic.sound(this, ModSounds.STEP, 0.8f);
        return true;
    }

    /** Пакети руху, відправлені ще зі старого місця, після стрибка крізь тінь уже не дійсні. */
    public boolean stale(double x, double y, double z) {
        if (arrived == null) return false;
        if (arrived.squaredDistanceTo(x, y, z) > 9) return true;
        arrived = null;
        return false;
    }

    void mires(int ticks) {
        mire = ticks;
        puddles.clear();
        ShadowLogic.sound(this, ModSounds.SPLAT, 0.6f);
    }

    /** Липкий слід: калюжі з-під копит хапають тих, хто женеться. */
    private void mire(ServerPlayerEntity p) {
        if (mire <= 0) return;
        mire--;
        if (mire > 60 && footed() && (puddles.isEmpty() || puddles.get(puddles.size() - 1).squaredDistanceTo(getPos()) > 2.2 * 2.2)) {
            puddles.add(getPos());
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.35f, tone(), mire));
        }
        if (mire % 5 != 0) return;
        for (Vec3d at : puddles) for (LivingEntity e : ShadowLogic.enemies(p, at, 1.5)) {
            if (e.hasStatusEffect(ModEffects.BOUND)) continue;
            int ticks = e.getMaxHealth() >= 100 ? 15 : 50;
            e.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(ModEffects.BOUND, ticks), p);
            ShadowLogic.fx(e, new Net.Fx(Net.FX_BIND, e.getId(), at.x, at.y, at.z, 0, 0, ticks));
            Skills.hit(p, e, 2 + ShadowData.get(p).level * 0.08f);
        }
    }

    /** Вершник зістрибує, а скакун летить далі й вибухає рідиною. */
    void hurl(ServerPlayerEntity p) {
        thrown = Vec3d.fromPolar(MathHelper.clamp(p.getPitch(), -35, 25), p.getYaw()).multiply(1.15);
        setYaw(p.getYaw());
        missile = 22;
        state(FROM_RIDER, false);
        state(GALLOP, true);
        p.stopRiding();
        p.setVelocity(-thrown.x * 0.3, 0.72, -thrown.z * 0.3);
        p.velocityModified = true;
        ShadowTasks.run(t -> { // зістрибнув сам, тож приземляється м'яко
            p.fallDistance = 0;
            return t < 80 && p.isAlive() && !(t > 3 && p.isOnGround());
        });
        ShadowLogic.sound(this, SoundEvents.ENTITY_SKELETON_HORSE_AMBIENT, 0.9f);
    }

    private void fly(ServerPlayerEntity owner, ShadowData d) {
        boolean hit = horizontalCollision && age > 4 || !ShadowLogic.enemies(owner, getPos().add(0, 0.8, 0), 1.7).isEmpty();
        if (--missile > 0 && !hit) return;
        Skills.burst(owner, getPos(), 5, 10 + d.level * 0.4f);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 2.4f, tone(), 40));
        discard();
    }

    /** Чи везе він зараз свого власника. */
    static ShadowSteed under(PlayerEntity p) {
        return p.getVehicle() instanceof ShadowSteed s && !s.melting() ? s : null;
    }

    /** Що повідомив клієнт вершника: поверхня, чвал, вода. */
    void report(int code) {
        int now = state(), next = now & ~FROM_RIDER | code & FROM_RIDER;
        if (next != now) dataTracker.set(STATE, next);
    }

    /** Що бачить власний клієнт: для звіту серверові. */
    public int riderState(boolean gallop) {
        return (wall == null ? 0 : wall.getId() + 1) | (gallop ? GALLOP : 0) | (fluid ? FLUID : 0);
    }
}
