package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.LightType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Міст із тіні: ранком і надвечір, коли тіні довгі, тінь вежі чи стовпа твердне, і нею можна перейти прірву.
 * Сідає сонце чи піднімається зависоко - і мосту немає. Якщо стовпа поруч нема, твердне твоя власна тінь, лише вона коротша.
 */
public final class Span {
    /** Від якого нахилу тінь уже міст: стільки блоків на блок висоти. Найдовший міст. */
    static final float LONG = 1.1f;
    private static final int MOST = 44, REACH = 28;

    private Span() {
    }

    /** Чи зараз години довгих тіней. */
    public static boolean hours(ServerWorld w, long later) {
        if (!w.getDimension().hasSkyLight() || w.getDimension().hasFixedTime()) return false;
        float sun = w.getDimension().getSkyAngle(w.getTimeOfDay() + later) * MathHelper.TAU;
        return MathHelper.cos(sun) > 0.02f && Slant.length(Slant.sky(sun)) >= LONG;
    }

    /** Скільки тіків ще протримається, якщо покласти просто зараз. */
    private static int lasts(ServerWorld w) {
        if (!w.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)) return 20 * 90;
        for (int t = 0; t < 20 * 240; t += 20) if (!hours(w, t)) return t;
        return 20 * 240;
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        if (!hours(w, 0) || w.isRaining()) {
            ShadowLogic.say(p, w.isRaining() ? "span_rain" : "span_noon");
            return false;
        }
        int lasts = lasts(w);
        if (lasts < 100) {
            ShadowLogic.say(p, "span_late");
            return false;
        }
        float[] way = Slant.of(w, p.getPos(), 1);
        if (way == null || w.getLightLevel(LightType.SKY, p.getBlockPos().up()) < 10) {
            ShadowLogic.say(p, "span_roof");
            return false;
        }
        double len = Slant.length(way), dx = way[0] / len, dz = way[1] / len;
        int floor = MathHelper.floor(p.getY() + 0.01);
        Vec3d from = p.getPos();
        double high = p.getHeight();
        int half = 0;
        BlockHitResult hit = (BlockHitResult) p.raycast(REACH, 1, false);
        if (hit.getType() == HitResult.Type.BLOCK) { // стовп: усе суцільне над цим місцем
            BlockPos b = hit.getBlockPos();
            int top = b.getY();
            while (top < w.getTopY() && solid(w, new BlockPos(b.getX(), top + 1, b.getZ()))) top++;
            int tall = top + 1 - floor;
            if (tall >= 3) {
                BlockPos base = new BlockPos(b.getX(), floor, b.getZ());
                // Товстий стовп дає ширший міст
                int wide = 0;
                for (int s = -1; s <= 1; s += 2) for (int k = 1; k <= 3; k++) {
                    if (!solid(w, BlockPos.ofFloored(base.getX() + 0.5 - dz * k * s, top - 1, base.getZ() + 0.5 + dx * k * s))) break;
                    wide++;
                }
                from = Vec3d.ofBottomCenter(base);
                high = tall;
                half = Math.min(2, (wide + 1) / 2);
            }
        }
        int far = (int) Math.min(MOST, Math.round(high * len));
        Set<BlockPos> cells = new LinkedHashSet<>();
        for (double t = 0; t <= far; t += 0.4) for (int o = -Math.max(1, half); o <= Math.max(1, half); o++) {
            if (half == 0 && Math.abs(o) == 1 && high < 3) continue; // власна тінь вузенька
            cells.add(BlockPos.ofFloored(from.x + dx * t - dz * o * 0.9, floor - 1, from.z + dz * t + dx * o * 0.9));
        }
        List<BlockPos> laid = new ArrayList<>();
        for (BlockPos b : cells) if (w.isChunkLoaded(b) && w.canPlayerModifyAt(p, b) && w.getBlockState(b).isAir()) laid.add(b);
        if (laid.isEmpty()) {
            ShadowLogic.say(p, "span_none");
            return false;
        }
        int n = laid.size(), run = Math.max(1, n / 26);
        ShadowTasks.run(t -> { // росте від підніжжя
            for (int i = t * run; i < Math.min(n, (t + 1) * run); i++) {
                BlockPos b = laid.get(i);
                ShadeStep.put(w, b, 1, Math.max(20, lasts - t - (i * 30 / n)));
                if (i % 4 == 0) w.spawnParticles(ModParticles.DROP, b.getX() + 0.5, b.getY() + 1.05, b.getZ() + 0.5, 2, 0.3, 0.05, 0.3, 0.03);
            }
            return (t + 1) * run < n;
        });
        Vec3d mid = from.add(dx * far * 0.5, 0, dz * far * 0.5);
        w.playSound(null, mid.x, mid.y, mid.z, ModSounds.FLOW_OUT, net.minecraft.sound.SoundCategory.PLAYERS, 1.2f, 0.6f);
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.7f);
        ShadowLogic.say(p, "span", far, Math.max(1, Math.round(lasts / 20f)));
        ShadowTasks.run(t -> { // за кілька секунд до кінця дошки тремтять
            if (t < lasts - 100) return true;
            if (t == lasts - 100 && !p.isRemoved() && p.getWorld() == w && p.getPos().isInRange(mid, far)) ShadowLogic.say(p, "span_ends");
            if (t % 10 == 0) for (int i = 0; i < n; i += 5) {
                BlockPos b = laid.get(i);
                if (w.isChunkLoaded(b)) w.spawnParticles(ModParticles.WISP, b.getX() + 0.5, b.getY() + 1.05, b.getZ() + 0.5, 1, 0.3, 0.02, 0.3, 0.01);
            }
            return t < lasts;
        });
        Path.done(p, Path.SPAN);
        Lore.open(p, Lore.Page.SPAN);
        return true;
    }

    private static boolean solid(ServerWorld w, BlockPos b) {
        BlockState s = w.getBlockState(b);
        return !s.isAir() && !s.getCollisionShape(w, b).isEmpty() && s.getFluidState().isEmpty();
    }
}
