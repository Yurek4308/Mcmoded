package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ConcretePowderBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Сліди на снігу, піску й багні. Лишаються, лише поки десь поруч є той, хто вміє їх читати. Відбиток дивиться туди, куди дивились ноги,
 * а не туди, куди ти йшов: позадкуєш, і слід збреше.
 */
public final class Tracks {
    /** Скільки живе звичайний слід і скільки той, що лишив хтось навшпиньки. */
    static final int LIFE = 20 * 55, SOFT = 20 * 14;

    /** Один відбиток. depth - наскільки глибокий: у броні грузнеш дужче. */
    public static final class Print {
        final Vec3d at;
        final float yaw, depth;
        final long when;
        final int life;
        final UUID who;
        final boolean prey;

        Print(Vec3d at, float yaw, float depth, long when, int life, UUID who, boolean prey) {
            this.at = at;
            this.yaw = yaw;
            this.depth = depth;
            this.when = when;
            this.life = life;
            this.who = who;
            this.prey = prey;
        }

        public Vec3d at() {
            return at;
        }

        public boolean prey() {
            return prey;
        }

        /** Куди показують носки. */
        Vec3d toes() {
            return Vec3d.fromPolar(0, yaw);
        }
    }

    private static final class Walk {
        Vec3d last;
        boolean left;
        long seen, put;
    }

    private static final Map<ServerWorld, List<Print>> ALL = new HashMap<>();
    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    private Tracks() {
    }

    static void clear() {
        ALL.clear();
        WALKS.clear();
    }

    public static List<Print> of(ServerWorld w) {
        return ALL.computeIfAbsent(w, k -> new ArrayList<>());
    }

    /** Чи лишиться тут слід. */
    static boolean takes(ServerWorld w, Vec3d at) {
        BlockPos b = BlockPos.ofFloored(at.x, at.y + 0.02, at.z);
        if (!w.getFluidState(b).isEmpty()) return false; // вода все змиває
        BlockState in = w.getBlockState(b), s = in.isOf(Blocks.SNOW) ? in : w.getBlockState(BlockPos.ofFloored(at.x, at.y - 0.08, at.z));
        return s.isIn(BlockTags.SNOW) || s.isIn(BlockTags.SAND) || s.isOf(Blocks.SNOW) || s.isOf(Blocks.GRAVEL) || s.isOf(Blocks.MUD) || s.isOf(Blocks.SOUL_SAND) || s.isOf(Blocks.SOUL_SOIL) || s.isOf(Blocks.CLAY) || s.isOf(Blocks.FARMLAND) || s.isOf(Blocks.POWDER_SNOW)
                || s.getBlock() instanceof ConcretePowderBlock;
    }

    /** Де слідопити є, там сліди справжні. Викликається раз на тік для кожного світу, де вони живуть. */
    static void tick(ServerWorld w, List<Tracker> all) {
        List<Print> prints = of(w);
        long now = w.getTime();
        prints.removeIf(p -> now - p.when > p.life);
        for (ServerPlayerEntity p : w.getPlayers()) if (!p.isSpectator() && !p.isCreative() && p.isAlive() && near(all, p, 70)) walks(w, p, prints, now);
        if (now % 2 == 0) for (Tracker t : all) for (MobEntity m : w.getEntitiesByClass(MobEntity.class, t.getBoundingBox().expand(22, 8, 22), m -> m != t && !(m instanceof Tracker))) walks(w, m, prints, now);
        if (now % 200 == 0) WALKS.values().removeIf(x -> now - x.seen > 200);
    }

    private static boolean near(List<Tracker> all, Entity e, double r) {
        for (Tracker t : all) if (t.squaredDistanceTo(e) < r * r) return true;
        return false;
    }

    private static void walks(ServerWorld w, LivingEntity e, List<Print> prints, long now) {
        Walk k = WALKS.computeIfAbsent(e.getUuid(), u -> new Walk());
        k.seen = now;
        boolean me = e instanceof ServerPlayerEntity;
        if (!e.isOnGround() || e.hasVehicle() || me && (!Tracker.smells((ServerPlayerEntity) e) || ((ServerPlayerEntity) e).getAbilities().flying)) {
            k.last = null;
            return;
        }
        double step = me ? e.isSprinting() ? 1.05 : 0.72 : MathHelper.clamp(e.getWidth() * 0.9, 0.5, 1.4);
        if (k.last != null && k.last.squaredDistanceTo(e.getPos()) < step * step && now - k.put < 160) return; // хто стоїть, під тим слід щоразу глибшає
        k.put = now;
        k.last = e.getPos();
        if (!takes(w, e.getPos())) return;
        k.left = !k.left;
        float yaw = me ? e.getYaw() : e.bodyYaw, depth = me ? 0.75f + Math.min(1, e.getArmor() / 20f) * 0.6f : 0.55f;
        boolean soft = e.isSneaking();
        if (soft) depth *= 0.55f;
        Vec3d side = Vec3d.fromPolar(0, yaw + (k.left ? -90 : 90)).multiply(e.getWidth() * 0.24);
        put(w, prints, new Print(e.getPos().add(side), yaw, depth, now, soft ? SOFT : me ? LIFE : LIFE / 2, e.getUuid(), me), k.left);
    }

    public static void put(ServerWorld w, List<Print> prints, Print p, boolean left) {
        prints.add(p);
        if (prints.size() > 900) prints.remove(0);
        send(w, new Net.Tread(p.at.x, p.at.y, p.at.z, p.yaw, left ? 1 : -1, p.depth, p.life));
    }

    private static void send(ServerWorld w, Net.Tread m) {
        for (ServerPlayerEntity q : w.getPlayers()) if (q.squaredDistanceTo(m.x(), m.y(), m.z()) < 64 * 64 && ServerPlayNetworking.canSend(q, Net.Tread.ID)) ServerPlayNetworking.send(q, m);
    }

    /** Замести все, що тут лежить. */
    static int wipe(ServerWorld w, Vec3d at, double r) {
        int n = 0;
        for (Iterator<Print> i = of(w).iterator(); i.hasNext(); ) if (i.next().at.squaredDistanceTo(at) < r * r) {
            i.remove();
            n++;
        }
        if (n > 0) send(w, new Net.Tread(at.x, at.y, at.z, 0, 0, (float) r, 0));
        return n;
    }

    /** Для перевірки: слід, якого ніхто не лишав. */
    public static void fake(ServerPlayerEntity p, Vec3d at, float yaw, int ago) {
        ServerWorld w = p.getServerWorld();
        put(w, of(w), new Print(at, yaw, 1, w.getTime() - ago, LIFE + ago, p.getUuid(), true), true);
    }
}
