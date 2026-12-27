package ua.shadowself;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Мала тінь Зорі. Після дна вона оселяється біля домашньої криниці: вночі стрибає лічилку довкола цямриння, вдень дрімає в холодку,
 * а коли господар повертається - махає.
 */
public final class Hearth {
    private static final class Nook {
        AbyssEcho she;
        BlockPos well;
        int away, time, hop;
        AbyssEcho.Pose mode = AbyssEcho.Pose.RIM;
        Vec3d from, to;
        long given = -1;
    }

    private static final Map<UUID, Nook> NOOKS = new HashMap<>();

    private Hearth() {
    }

    static void clear() {
        NOOKS.clear();
    }

    static void leave(ServerPlayerEntity p) {
        Nook n = NOOKS.remove(p.getUuid());
        if (n != null && n.she != null) n.she.discard();
    }

    /** Де зараз мала тінь цього гравця, або null. */
    public static AbyssEcho of(ServerPlayerEntity p) {
        Nook n = NOOKS.get(p.getUuid());
        return n == null || n.she == null || n.she.isRemoved() ? null : n.she;
    }

    static void tick(ServerPlayerEntity p, Abyss.Data a) {
        if (a.bottom == 0) return;
        Nook n = NOOKS.computeIfAbsent(p.getUuid(), k -> new Nook());
        ServerWorld w = p.getServerWorld();
        if (n.she != null && n.she.isRemoved()) n.she = null;
        if (p.age % 60 == 0) {
            BlockPos home = home(p, w, a);
            if (home != null && !home.equals(n.well)) { // оселя змінилась: переходить туди
                if (n.she != null) n.she.fade();
                n.she = null;
                n.well = home;
            } else if (home == null && n.well != null && w.isChunkLoaded(n.well) && !w.getBlockState(n.well).isOf(ModBlocks.WELL)) n.well = null;
        }
        boolean here = n.well != null && n.she != null && n.she.getWorld() == w;
        double far = n.well == null ? 1e9 : Math.sqrt(p.squaredDistanceTo(Vec3d.ofCenter(n.well)));
        if (!here || far > 40) n.away++;
        if (n.well == null) return;
        if (n.she == null) {
            if (far > 56 || p.age % 20 != 0 || !w.shouldTickEntity(n.well) || !w.getBlockState(n.well).isOf(ModBlocks.WELL)) return;
            Vec3d at = rim(n.well, 0);
            n.she = AbyssEcho.come(w, AbyssEcho.Who.LITTLE, AbyssEcho.Pose.RIM, at, 180);
            n.mode = AbyssEcho.Pose.RIM;
            n.time = 0;
            if (n.away < 20 * 30) n.away = 20 * 30; // щойно з'явилась - привітається
            return;
        }
        if (n.she.getWorld() != w) {
            if (far > 200) n.she = null;
            return;
        }
        n.time++;
        act(p, w, n, far);
    }

    /** Домашня криниця: найближча до ліжка, а якщо ліжка немає - та, крізь яку спускався востаннє. */
    private static BlockPos home(ServerPlayerEntity p, ServerWorld w, Abyss.Data a) {
        BlockPos bed = p.getSpawnPointDimension() == w.getRegistryKey() ? p.getSpawnPointPosition() : null;
        BlockPos best = null;
        for (Abyss.Well k : a.wells) {
            if (!k.world().equals(w.getRegistryKey().getValue())) continue;
            if (bed != null && k.pos().getSquaredDistance(bed) < 96 * 96 && (best == null || k.pos().getSquaredDistance(bed) < best.getSquaredDistance(bed))) best = k.pos();
        }
        if (best == null && a.back != null && a.back.world().equals(w.getRegistryKey().getValue()) && a.wells.contains(a.back)) best = a.back.pos();
        return best;
    }

    /** Місце на цямринні. */
    private static Vec3d rim(BlockPos well, int side) {
        double a = side * Math.PI / 2;
        return Vec3d.ofBottomCenter(well).add(Math.cos(a) * 0.42, 0.75, Math.sin(a) * 0.42);
    }

    private static Vec3d ring(ServerWorld w, BlockPos well, int i) {
        double a = i * Math.PI / 4, x = well.getX() + 0.5 + Math.cos(a) * 2.3, z = well.getZ() + 0.5 + Math.sin(a) * 2.3, y = Fauna.floor(w, x, well.getY() + 0.5, z, 2.5);
        return Double.isNaN(y) ? null : new Vec3d(x, y, z);
    }

    private static void go(Nook n, AbyssEcho.Pose mode) {
        n.mode = mode;
        n.time = 0;
        n.she.pose(mode);
    }

    private static void act(ServerPlayerEntity p, ServerWorld w, Nook n, double far) {
        AbyssEcho she = n.she;
        if (n.from != null) { // стрибок: у стрибку не думають
            float t = n.time / 7f;
            Vec3d at = n.from.lerp(n.to, Math.min(1, t));
            she.setPosition(at.x, at.y + (n.from.y - n.to.y > 0.4 || n.to.y - n.from.y > 0.4 ? 2.6 : 1.35) * t * (1 - t), at.z);
            if (t >= 1) {
                she.setPosition(n.to);
                n.from = null;
                w.playSound(null, she.getX(), she.getY(), she.getZ(), net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_STEP, net.minecraft.sound.SoundCategory.NEUTRAL, 0.5f, 1 + n.hop % 5 * 0.12f);
                n.time = 0;
            }
            return;
        }
        if (n.away > 20 * 25 && far < 15 && n.mode != AbyssEcho.Pose.WAVE) { // повернувся!
            n.away = 0;
            go(n, AbyssEcho.Pose.WAVE);
            Lore.say(p, Lore.Line.HOME);
            Lore.open(p, Lore.Page.HOME);
            Path.done(p, Path.HOME);
            return;
        }
        if (far < 30) n.away = 0;
        boolean night = Rifts.night(w);
        switch (n.mode) {
            case WAVE -> {
                she.look(p);
                if (n.time > 90) go(n, AbyssEcho.Pose.RIM);
            }
            case HOP -> { // лічилка: вісім стрибків довкола криниці
                if (n.time < 8) return;
                if (n.hop >= 17 || !night) {
                    n.hop = 0;
                    leap(n, rim(n.well, w.random.nextInt(4)));
                    go(n, AbyssEcho.Pose.RIM);
                    return;
                }
                Vec3d to = ring(w, n.well, ++n.hop);
                if (to != null) leap(n, to);
            }
            case SLEEP -> {
                if (night || n.time > 20 * 90) go(n, AbyssEcho.Pose.RIM);
            }
            default -> {
                if (far < 9) she.look(p);
                else if (n.time % 40 == 0) she.look((float) (Math.toDegrees(Math.atan2(n.well.getX() + 0.5 - she.getX(), she.getZ() - n.well.getZ() - 0.5))) + 180, 1);
                if (n.time > 160 && w.random.nextInt(180) == 0) {
                    if (night) {
                        n.hop = w.random.nextInt(4);
                        go(n, AbyssEcho.Pose.HOP);
                        if (far < 16) Lore.say(p, Lore.Line.HOPS);
                    } else go(n, AbyssEcho.Pose.SLEEP);
                }
            }
        }
    }

    private static void leap(Nook n, Vec3d to) {
        n.from = n.she.getPos();
        n.to = to;
        n.time = 0;
        double dx = to.x - n.from.x, dz = to.z - n.from.z;
        n.she.look((float) Math.toDegrees(Math.atan2(-dx, dz)), 1);
    }

    /** Торкнувся малої тіні: раз на день вона щось дарує. */
    static void touch(ServerPlayerEntity p, AbyssEcho she) {
        Nook n = NOOKS.get(p.getUuid());
        w(she).spawnParticles(ModParticles.RISE, she.getX(), she.getY() + 0.9, she.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
        if (n == null || n.she != she) return;
        long day = Rifts.day(p.getServer().getOverworld());
        if (n.given == day) {
            Lore.say(p, Lore.Line.LITTLE);
            return;
        }
        n.given = day;
        float r = p.getRandom().nextFloat();
        ItemStack gift = r < 0.45f ? new ItemStack(AbyssBlocks.BLOOM, 1 + p.getRandom().nextInt(3)) : r < 0.8f ? new ItemStack(ModItems.ESSENCE, 1 + p.getRandom().nextInt(2)) : r < 0.94f ? new ItemStack(ModItems.DARK_MATTER) : new ItemStack(ModItems.CORE);
        if (!p.getInventory().insertStack(gift)) p.dropItem(gift, false);
        ShadowLogic.sound(she, net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f);
        Lore.say(p, Lore.Line.GIFT);
        if (n.from == null) go(n, AbyssEcho.Pose.WAVE);
    }

    private static ServerWorld w(AbyssEcho e) {
        return (ServerWorld) e.getWorld();
    }

}
