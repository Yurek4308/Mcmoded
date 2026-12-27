package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

/**
 * Медуза, що плаває в повітрі. Хто впаде на дзвін, того підкине вгору; сходинками з медуз можна дістатися туди, куди стежок немає.
 * Де вона, кожен рахує сам із часу світу, тому пливе рівно, а підкидає без затримки.
 */
public class AbyssJelly extends Entity implements Calm {
    private static final TrackedData<Vector3f> ANCHOR = DataTracker.registerData(AbyssJelly.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Integer> SEED = DataTracker.registerData(AbyssJelly.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> HITS = DataTracker.registerData(AbyssJelly.class, TrackedDataHandlerRegistry.INTEGER);
    /** Верх дзвона над місцем істоти. */
    public static final double TOP = 1.62;

    boolean kept;
    /** Скільки тіків тому вдарили по дзвону: лише для вигляду. */
    public int struck = 100;
    private int seen;

    public AbyssJelly(EntityType<? extends AbyssJelly> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static AbyssJelly come(ServerWorld w, Vec3d at, int seed) {
        AbyssJelly j = new AbyssJelly(ModEntities.JELLY, w);
        j.dataTracker.set(ANCHOR, at.toVector3f());
        j.dataTracker.set(SEED, seed);
        j.drift();
        j.resetPosition();
        w.spawnEntity(j);
        return j;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(ANCHOR, new Vector3f());
        b.add(SEED, 0);
        b.add(HITS, 0);
    }

    public int seed() {
        return dataTracker.get(SEED);
    }

    private void drift() {
        Vector3f a = dataTracker.get(ANCHOR);
        if (a.lengthSquared() == 0) return;
        double t = getWorld().getTime(), s = seed() * 1.7;
        // Пливе поштовхами: стиснула дзвін - підскочила й подалась уперед, розправила - повільно сідає
        double beat = push((float) (t % 100000), seed()), way = s * 2.1 + t * 0.0031;
        setPosition(a.x + 3.4 * Math.sin(t * 0.0061 + s) + 0.5 * beat * Math.cos(way) + lean.x, a.y + 1.1 * Math.sin(t * 0.0123 + s * 2) + 0.75 * beat, a.z + 3.4 * Math.cos(t * 0.0053 + s * 1.3) + 0.5 * beat * Math.sin(way) + lean.z);
    }

    /** Наскільки поштовх уже підніс: у такт із подихом дзвона. */
    public static float push(float time, int seed) {
        float t = time * 0.011f + seed * 0.37f;
        t -= (float) Math.floor(t);
        float up = net.minecraft.util.math.MathHelper.clamp((t - 0.08f) / 0.34f, 0, 1), down = net.minecraft.util.math.MathHelper.clamp((t - 0.42f) / 0.58f, 0, 1);
        return up * up * (3 - 2 * up) * (1 - down * down * (3 - 2 * down));
    }

    /** Відхилилась від своєї дороги, щоб упіймати того, хто падає. */
    private Vec3d lean = Vec3d.ZERO;

    /** Хто падає згори неподалік, під того вона підпливає. */
    private void help() {
        Vec3d to = Vec3d.ZERO;
        Vector3f a = dataTracker.get(ANCHOR);
        for (PlayerEntity p : getWorld().getPlayers()) {
            if (p.isSpectator() || p.hasVehicle() || p.isOnGround() || p.getAbilities().flying || p.getY() - p.prevY > -0.3) continue;
            double x = p.getX() - getX() + lean.x, z = p.getZ() - getZ() + lean.z, high = p.getY() - a.y, far = Math.hypot(x, z);
            if (high < 1 || high > 22 || far > 6.5) continue;
            to = new Vec3d(x, 0, z).multiply(Math.min(1, 3.2 / Math.max(0.01, far)));
        }
        lean = lean.lerp(to, to == Vec3d.ZERO ? 0.03 : 0.14);
    }

    @Override
    public void tick() {
        super.tick();
        help();
        drift();
        struck++;
        if (dataTracker.get(HITS) != seen) {
            seen = dataTracker.get(HITS);
            if (struck > 6) struck = 0;
        }
        for (PlayerEntity p : getWorld().getPlayers()) {
            if (p.isSpectator() || p.hasVehicle() || p.getAbilities().flying || Math.abs(p.getX() - getX()) > 1.15 || Math.abs(p.getZ() - getZ()) > 1.15) continue;
            double over = p.getY() - getY() - TOP;
            if (getWorld().isClient) {
                if (!p.isMainPlayer() || p.getVelocity().y > -0.06 || over > 0.35 || over < Math.min(-0.5, p.getVelocity().y - 0.3)) continue;
                boolean soft = p.isSneaking();
                Vec3d v = p.getVelocity();
                p.setVelocity(v.x * 1.15, soft ? 0.4 : 1.06, v.z * 1.15);
                p.fallDistance = 0;
                p.setOnGround(false);
                struck = 0;
                for (int i = 0; i < 12; i++) getWorld().addParticle(ModParticles.DROP, getX() + (random.nextDouble() - 0.5) * 1.2, getY() + TOP, getZ() + (random.nextDouble() - 0.5) * 1.2, (random.nextDouble() - 0.5) * 0.25, 0.12, (random.nextDouble() - 0.5) * 0.25);
            } else if (over < 1.4 && over > -1.4) {
                p.fallDistance = 0;
                if (struck > 9 && p instanceof ServerPlayerEntity s) {
                    struck = 0;
                    dataTracker.set(HITS, dataTracker.get(HITS) + 1);
                    getWorld().playSound(null, getX(), getY() + 1, getZ(), ModSounds.JELLY, SoundCategory.NEUTRAL, 0.9f, 0.9f + 0.06f * (seed() % 5));
                    Fauna.bounced(s, this);
                }
            }
        }
        if (getWorld() instanceof ServerWorld w && age % 60 == 0 && w.getPlayers(p -> p.squaredDistanceTo(this) < 105 * 105).isEmpty()) discard();
        else if (getWorld().isClient && random.nextInt(9) == 0) getWorld().addParticle(ModParticles.RISE, getX() + (random.nextDouble() - 0.5), getY() + 0.4, getZ() + (random.nextDouble() - 0.5), 0, 0.01, 0);
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        // Місце рахує кожен сам
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 110 * 110;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
