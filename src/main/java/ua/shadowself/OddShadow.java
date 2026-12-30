package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Чужа тінь: плаский силует на землі. Лежить під тим, хто її відкидає, ходить сама або летить із гравцем на спині. */
public class OddShadow extends Entity {
    /** Подоба: ширина й довжина в блоках. */
    public enum Kind {
        DRAGON(10, 9), MAN(2.6f, 4.6f), TOWER(3.4f, 12), WOLF(4.2f, 3.8f), CHILD(1.7f, 2.4f),
        /** Уві сні: така, як має бути, і ті, що не свої. */
        VILLAGER(2.7f, 4.4f), CAT(2.8f, 4.1f), HORNED(2.7f, 4.6f), BIRD(3.2f, 4.2f);

        public final float wide, tall;

        Kind(float wide, float tall) {
            this.wide = wide;
            this.tall = tall;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Лежить за сонцем, лежить за ліхтарем (напрямок - поворот), іде сама, летить, тане. */
    public static final int CAST = 0, LAMP = 1, WALK = 2, FLY = 3, GOING = 4;
    private static final TrackedData<Integer> KIND = DataTracker.registerData(OddShadow.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> HOST = DataTracker.registerData(OddShadow.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STATE = DataTracker.registerData(OddShadow.class, TrackedDataHandlerRegistry.INTEGER);
    private int left = -1;
    /** Для екрана: наскільки проступила. */
    public float shown, lastShown;
    /** Наскільки підвелася із землі; хода: фаза й розгін. */
    public float up, lastUp, step, lastStep, pace, lastPace;
    public boolean stood;

    public OddShadow(EntityType<? extends OddShadow> type, World world) {
        super(type, world);
        ignoreCameraFrustum = true;
        setNoGravity(true);
    }

    static OddShadow cast(ServerWorld w, Kind k, Entity host, Vec3d at, int state) {
        OddShadow s = new OddShadow(ModEntities.ODD, w);
        s.dataTracker.set(KIND, k.ordinal());
        s.dataTracker.set(HOST, host == null ? 0 : host.getId());
        s.dataTracker.set(STATE, state);
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(KIND, 0);
        b.add(HOST, 0);
        b.add(STATE, 0);
    }

    public Kind kind() {
        return Kind.values()[Math.floorMod(dataTracker.get(KIND), Kind.values().length)];
    }

    void kind(Kind k) {
        dataTracker.set(KIND, k.ordinal());
    }

    public Entity host() {
        int id = dataTracker.get(HOST);
        return id == 0 ? null : getWorld().getEntityById(id);
    }

    void free() {
        dataTracker.set(HOST, 0);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    void state(int s) {
        dataTracker.set(STATE, s);
    }

    /** Розтанути. */
    void fade() {
        if (left >= 0) return;
        left = 16;
        state(GOING);
    }

    /** Куди лежить (градуси) і наскільки розтягнута: удень вирішує сонце, інакше власний поворот. */
    public float[] lie(float delta) {
        if (state() != CAST) return new float[]{getYaw(delta), 1};
        float sun = getWorld().getSkyAngleRadians(delta), side = MathHelper.sin(sun);
        return new float[]{(float) Math.toDegrees(Math.atan2(-side * 1.6f, 0.55f)), 0.75f + 0.55f * Math.abs(side)};
    }

    /** Чи стоїть ця точка на тіні. */
    public boolean under(Vec3d at) {
        if (Math.abs(at.y - getY()) > 1.6) return false;
        float[] lie = lie(1);
        Vec3d to = at.subtract(getPos()), way = Vec3d.fromPolar(0, lie[0]), side = Vec3d.fromPolar(0, lie[0] + 90);
        double along = to.dotProduct(way), across = to.dotProduct(side), tall = kind().tall * lie[1];
        return along > -0.6 && along < tall * 0.92 && Math.abs(across) < Math.max(0.9, kind().wide * 0.32);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            lastShown = shown;
            shown = MathHelper.clamp(shown + (state() == GOING ? -0.07f : 0.045f), 0, 1);
            boolean stands = state() == FLY || state() == WALK;
            stood |= stands;
            lastUp = up;
            up = MathHelper.clamp(up + (stands ? 0.07f : -0.075f), 0, 1);
            double gone = Math.hypot(getX() - prevX, getZ() - prevZ);
            lastPace = pace;
            lastStep = step;
            pace += ((float) Math.min(1, gone * (kind() == Kind.CHILD ? 5 : 6.5f)) - pace) * 0.35f;
            step += (float) gone * (kind() == Kind.CHILD ? 2.6f : 2.0f);
            Entity h = host();
            if (h != null && state() != FLY) setPosition(h.getX(), h.getY(), h.getZ()); // за господарем без жодного відставання
            return;
        }
        if (left >= 0) {
            if (left-- == 0) discard();
            return;
        }
        Entity h = host();
        if (dataTracker.get(HOST) != 0) {
            if (h == null || !h.isAlive()) fade();
            else setPosition(h.getPos());
        }
    }

    /** Щойно присів, щоб торкнутися: доки не відпустить клавішу, це ще не прохання зійти. */
    boolean released;

    public boolean holds() {
        return state() == FLY && !released;
    }

    /** Летить туди, куди дивиться вершник. */
    void soar(Vec3d v) {
        setVelocity(v);
        move(MovementType.SELF, v);
        velocityDirty = true;
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        updater.accept(passenger, getX(), getY() + 0.12, getZ());
        if (passenger instanceof LivingEntity l) l.bodyYaw = getYaw();
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return getPos().add(0, 0.3, 0);
    }

    /** Сісти просто з дороги не можна: лише коли тінь сама підхопить. */
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return state() == FLY && getPassengerList().isEmpty();
    }

    @Override
    public boolean shouldDismountUnderwater() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 96 * 96;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    /** Перший, хто сидить згори. */
    public PlayerEntity rider() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }
}
