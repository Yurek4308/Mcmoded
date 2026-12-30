package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Дива, що живуть недовго: зірка й злодюжки, вагони нічного потяга, той, хто під ліжком, постать за склом, страхи зі сну й тінь над схованкою.
 * Тіло в усіх одне, а що робити, вирішує той, хто диво покликав: {@link Stars}, {@link NightTrain}, {@link UnderBed}, {@link Stranger}, {@link Dreams}, {@link Gossip}.
 */
public class Wonder extends Entity {
    public enum Kind {
        STAR(0.9f, 0.9f), IMP(0.8f, 1), CAR(3, 3), UNDER(0.7f, 0.6f), STRANGER(0.6f, 1.8f), FEAR(0.9f, 2.2f), CACHE(0.8f, 0.2f), PALSY(0.7f, 2), HIDER(1.6f, 0.5f);

        final EntityDimensions size;

        Kind(float w, float h) {
            size = EntityDimensions.changing(w, h);
        }
    }

    /** Для старих перевірок: самі собою дива не трапляються. */
    public static boolean off;

    /** Чи дозволяє світ дивам траплятися; «рідше» означає через день. */
    static boolean may(ServerPlayerEntity p) {
        int often = Rules.get(p.getServer(), Rules.Rule.WONDERS);
        return !off && often > 0 && (often >= 100 || Math.floorMod(p.getUuid().hashCode() + p.getServerWorld().getTimeOfDay() / 24000 * 7, 2) == 0);
    }

    private static final TrackedData<Integer> KIND = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.INTEGER), STAGE = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.INTEGER),
            WHAT = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.INTEGER), CLOCK = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.INTEGER), LEAVE = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> PART = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<BlockPos> SPOT = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(Wonder.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    /** Що робить щотіка, що стається від дотику й від удару; лише на сервері. */
    Consumer<Wonder> mind;
    Predicate<ServerPlayerEntity> touch;
    Consumer<ServerPlayerEntity> struck;
    /** Скільки тіків живе й скільки в теперішньому стані; рахує кожна сторона сама. */
    public int since, shown;
    /** Для екрана: що було минулого тіка й куди дійшли рухи. */
    public float eased, lastEased;
    private int was = -1;
    /** Годинник потяга. */
    private int clock = Integer.MIN_VALUE;

    public Wonder(EntityType<? extends Wonder> type, World world) {
        super(type, world);
        noClip = true;
        ignoreCameraFrustum = true; // вагон довший за свою коробку, а зірка падає з самого неба
        setNoGravity(true);
    }

    static Wonder make(ServerWorld w, Kind k, Vec3d at, float yaw, int what, ServerPlayerEntity owner) {
        Wonder e = new Wonder(ModEntities.WONDER, w);
        e.dataTracker.set(KIND, k.ordinal());
        e.dataTracker.set(WHAT, what);
        e.dataTracker.set(OWNER, Optional.ofNullable(owner == null ? null : owner.getUuid()));
        e.calculateDimensions();
        e.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        w.spawnEntity(e);
        return e;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(KIND, 0);
        b.add(STAGE, 0);
        b.add(WHAT, 0);
        b.add(CLOCK, 0);
        b.add(LEAVE, -1);
        b.add(PART, 0f);
        b.add(SPOT, BlockPos.ORIGIN);
        b.add(OWNER, Optional.empty());
    }

    public Kind kind() {
        return Kind.values()[MathHelper.clamp(dataTracker.get(KIND), 0, Kind.values().length - 1)];
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    void stage(int s) {
        dataTracker.set(STAGE, s);
    }

    public int what() {
        return dataTracker.get(WHAT);
    }

    void what(int n) {
        dataTracker.set(WHAT, n);
    }

    /** Частка від 0 до 1: скільки лишилося страху, наскільки розкрито. */
    public float part() {
        return dataTracker.get(PART);
    }

    void part(float k) {
        dataTracker.set(PART, k);
    }

    public UUID ownerId() {
        return dataTracker.get(OWNER).orElse(null);
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return kind().size;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (KIND.equals(data)) calculateDimensions();
    }

    @Override
    public void tick() {
        baseTick();
        shown++;
        if (stage() != was) {
            was = stage();
            since = 0;
        } else since++;
        if (kind() == Kind.CAR) roll();
        if (!getWorld().isClient && age % 60 == 0 && ownerId() != null && ((ServerWorld) getWorld()).getServer().getPlayerManager().getPlayer(ownerId()) == null) { // господар вийшов зі світу
            discard();
            return;
        }
        if (!getWorld().isClient && mind != null) mind.accept(this);
        else if (!getWorld().isClient && age > 40 && mind == null && kind() != Kind.CAR) discard(); // загубилося: ніхто ним не опікується
    }

    // ---- Потяг: де вагон, кожна сторона рахує сама з годинника, тож їде рівно ----

    void rails(BlockPos stop, float yaw, int number, int t) {
        dataTracker.set(SPOT, stop);
        dataTracker.set(WHAT, number);
        setYaw(yaw);
        prevYaw = yaw;
        time(t, -1);
    }

    void time(int t, int leave) {
        dataTracker.set(CLOCK, t);
        dataTracker.set(LEAVE, leave);
        clock = t;
        place(t);
    }

    private int rolled = -1, stuck;

    /** Щотіка веде той, хто пустив потяг: навіть там, де світ уже не тікає. */
    void drive(int t) {
        clock = t;
        place(t);
    }

    public BlockPos stop() {
        return dataTracker.get(SPOT);
    }

    /** Котрий тік подорожі: для коліс і диму. */
    public int clock() {
        return clock;
    }

    public int leave() {
        return dataTracker.get(LEAVE);
    }

    private void roll() {
        if (getWorld().isClient) {
            int now = dataTracker.get(CLOCK);
            clock = clock == Integer.MIN_VALUE || Math.abs(now - clock) > 25 ? now : clock + 1;
        }
        place(clock);
    }

    void place(double t) {
        Vec3d p = NightTrain.at(stop(), getYaw(), what(), NightTrain.way(t, leave()));
        setPosition(p.x, p.y, p.z);
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        if (kind() == Kind.CAR) {
            setYaw(yaw);
            // Вагон рахує свій шлях сам, але лише там, де світ навколо нього вже завантажено. Доти його веде сервер, інакше він так і лишився б за обрієм
            stuck = rolled == age ? stuck + 1 : 0;
            rolled = age;
            if (stuck > 2) setPosition(x, y, z);
            return;
        }
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return kind() == Kind.CAR && getPassengerList().size() < 2;
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        Vec3d along = Vec3d.fromPolar(0, getYaw()).multiply(getPassengerList().indexOf(passenger) == 0 ? 0.55 : -0.85);
        updater.accept(passenger, getX() + along.x, getY() + 0.52, getZ() + along.z);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        Vec3d side = Vec3d.fromPolar(0, getYaw() + 90);
        for (int s = 1; s >= -1; s -= 2) {
            Vec3d at = getPos().add(side.multiply(2.3 * s));
            if (getWorld() instanceof ServerWorld w) at = Skills.ground(w, at.add(0, 1.2, 0));
            if (getWorld().isSpaceEmpty(passenger, passenger.getDimensions(EntityPose.STANDING).getBoxAt(at))) return at;
        }
        return new Vec3d(getX(), getY() + 1, getZ());
    }

    // ---- Дотик і удар ----

    @Override
    public boolean canHit() {
        return switch (kind()) {
            case CAR, IMP, FEAR, STAR, HIDER -> true;
            case UNDER -> stage() > 0;
            default -> false;
        };
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || kind() == Kind.CAR && (player.hasVehicle() || player.isSneaking())) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        return touch != null && touch.test(p) ? ActionResult.CONSUME : ActionResult.PASS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (struck == null || !(source.getAttacker() instanceof ServerPlayerEntity p)) return false;
        struck.accept(p);
        return true;
    }

    @Override
    public boolean isFireImmune() {
        return true;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 190 * 190;
    }
}
