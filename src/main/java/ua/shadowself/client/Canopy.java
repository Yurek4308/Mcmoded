package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;
import ua.shadowself.Orchard;
import ua.shadowself.ShadowData;
import ua.shadowself.Slant;

import java.util.ArrayList;
import java.util.List;

/** Тіні дерев: присядь порожньою рукою, і вони проступлять на траві, з плодами між листям. Струсиш - гойднуться. */
public final class Canopy {
    /** Скільки блоків довкола видно й на скільки клітинок ділиться блок. */
    private static final int REACH = 12, FINE = 3, N = REACH * 2 * FINE;
    private static final float[] SHADE = new float[(N + 1) * (N + 1)], SPARE = new float[(N + 1) * (N + 1)], TOP = new float[(N + 1) * (N + 1)];

    private record Dot(double x, double y, double z, int color, int seed) {
    }

    private static final List<Dot> DOTS = new ArrayList<>();
    private static BlockPos mid = BlockPos.ORIGIN;
    private static float[] lay = {0, 0.5f};
    private static float shown, lastShown, shaking;
    private static Vec3d shaken = Vec3d.ZERO;
    private static int wait;
    /** Скільки клітинок затінено: для перевірки. */
    public static int dark;

    private Canopy() {
    }

    static void clear() {
        shown = lastShown = shaking = 0;
        DOTS.clear();
        wait = 0;
        dark = 0;
    }

    static void shake(Net.Fx m) {
        shaken = new Vec3d(m.x(), m.y(), m.z());
        shaking = 1;
    }

    static void tick(MinecraftClient mc) {
        lastShown = shown;
        shaking = Math.max(0, shaking - 0.042f);
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return;
        boolean looks = p.isSneaking() && p.getMainHandStack().isEmpty() && p.isOnGround() && !p.getAbilities().flying && (Net.flags(p) & (ShadowData.PUDDLE | ShadowData.INSIDE | ShadowData.LENT)) == 0;
        if (looks && --wait <= 0) {
            wait = 10;
            cast(mc.world, p);
        }
        shown = MathHelper.clamp(shown + (looks && dark > 0 ? 0.09f : -0.07f), 0, 1);
        if (!looks) wait = 0;
    }

    /** Скласти на землю все листя й стовбури, чия тінь дотягується сюди. */
    private static void cast(ClientWorld w, ClientPlayerEntity p) {
        java.util.Arrays.fill(SHADE, 0);
        DOTS.clear();
        dark = 0;
        mid = p.getBlockPos();
        lay = Slant.of(w, p.getPos(), 1);
        if (lay == null) {
            lay = new float[]{0, 0.5f};
            return;
        }
        BlockPos.Mutable b = new BlockPos.Mutable();
        int far = REACH + Math.min(18, MathHelper.ceil(Math.max(Math.abs(lay[0]), Math.abs(lay[1])) * 9)), x0 = mid.getX() - REACH, z0 = mid.getZ() - REACH;
        for (int x = mid.getX() - far; x <= mid.getX() + far; x++) for (int z = mid.getZ() - far; z <= mid.getZ() + far; z++) {
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int top = Math.min(mid.getY() + 24, w.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, x, z));
            for (int y = mid.getY() + 1; y < top; y++) {
                float h = y + 0.5f - mid.getY(), gx = (x + 0.5f + lay[0] * h - x0) * FINE, gz = (z + 0.5f + lay[1] * h - z0) * FINE;
                if (gx < -2 || gz < -2 || gx > N + 2 || gz > N + 2) continue;
                BlockState s = w.getBlockState(b.set(x, y, z));
                boolean leaf = Orchard.leafy(s), log = !leaf && s.isIn(BlockTags.LOGS);
                if (!leaf && !log) continue;
                // Тінь блока витягнута вздовж проміння
                float long_ = 0.5f + 0.5f * Math.min(1.6f, Slant.length(lay)), r = log ? 0.42f : 0.66f;
                int span = MathHelper.ceil((r + long_) * FINE);
                for (int i = Math.max(0, (int) gx - span); i <= Math.min(N, (int) gx + span); i++) for (int j = Math.max(0, (int) gz - span); j <= Math.min(N, (int) gz + span); j++) {
                    float dx = (i - gx) / FINE, dz = (j - gz) / FINE, len = Math.max(0.01f, Slant.length(lay)), a = (dx * lay[0] + dz * lay[1]) / len, c = (dx * lay[1] - dz * lay[0]) / len, d = a * a / (long_ * long_) + c * c / (r * r);
                    if (d < 1) SHADE[i * (N + 1) + j] = Math.min(1, SHADE[i * (N + 1) + j] + (1 - d) * (log ? 1.2f : 0.75f));
                }
                int seed = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0x7FFFFFFF;
                if (leaf && seed % 23 == 0 && DOTS.size() < 60) {
                    double px = x + 0.5 + lay[0] * h, pz = z + 0.5 + lay[1] * h, py = Slant.top(w, b, MathHelper.floor(px), mid.getY(), MathHelper.floor(pz), 3, 5);
                    if (!Double.isNaN(py)) DOTS.add(new Dot(px, py, pz, hue(w, s, seed), seed));
                }
            }
        }
        for (int pass = 0; pass < 2; pass++) { // мʼякі краї
            System.arraycopy(SHADE, 0, SPARE, 0, SHADE.length);
            for (int i = 1; i < N; i++) for (int j = 1; j < N; j++) {
                int k = i * (N + 1) + j;
                SHADE[k] = (SPARE[k] * 2 + SPARE[k - 1] + SPARE[k + 1] + SPARE[k - N - 1] + SPARE[k + N + 1]) / 6;
            }
        }
        for (int i = 0; i <= N; i++) for (int j = 0; j <= N; j++) {
            int k = i * (N + 1) + j;
            float edge = MathHelper.clamp((REACH - 0.4f - (float) Math.hypot(i / (float) FINE - REACH, j / (float) FINE - REACH)) / 2.5f, 0, 1); // далі від тебе тане
            SHADE[k] *= edge;
            if (SHADE[k] < 0.03f) continue;
            dark++;
            double t = Slant.top(w, b, MathHelper.floor(x0 + i / (double) FINE + 1e-3), mid.getY(), MathHelper.floor(z0 + j / (double) FINE + 1e-3), 3, 5);
            TOP[k] = Double.isNaN(t) ? mid.getY() : (float) t;
        }
    }

    private static int hue(ClientWorld w, BlockState s, int seed) {
        if (Orchard.midnight(w) && seed % 3 != 0) return 0xC8B4FF;
        return switch (Orchard.of(w, s)) {
            case ACORN -> 0xD8A860;
            case PEAR -> 0x8A6AE0;
            case NUT -> 0xF2EAD0;
            case CONE -> 0x9CDCFF;
            case FIG -> 0x9AE06A;
            case PLUM -> 0xFFB040;
            case CHERRY -> 0xFF7AB0;
            case MANGO -> 0x4AE0C0;
            case BERRY -> 0xE07AFF;
            case PEPPER -> 0xFF6A3A;
            case MOONFRUIT -> 0xC8B4FF;
        };
    }

    static void render(WorldRenderContext ctx) {
        float delta = ctx.tickCounter().getTickDelta(false), a = MathHelper.lerp(delta, lastShown, shown);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (a <= 0.01f || ctx.consumers() == null || mc.world == null) return;
        a = a * a * (3 - 2 * a);
        float time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        VertexConsumerProvider buffers = ctx.consumers();
        VertexConsumer v = buffers.getBuffer(Layers.UMBRA);
        double x0 = mid.getX() - REACH, z0 = mid.getZ() - REACH;
        float lift = 0.022f;
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            int k = i * (N + 1) + j;
            float s0 = SHADE[k], s1 = SHADE[k + N + 1], s2 = SHADE[k + N + 2], s3 = SHADE[k + 1];
            if (s0 + s1 + s2 + s3 < 0.12f) continue;
            for (int q = 0; q < 4; q++) {
                int di = q == 1 || q == 2 ? 1 : 0, dj = q >= 2 ? 1 : 0, n = k + di * (N + 1) + dj;
                float s = SHADE[n], y = s < 0.03f ? near(k) : TOP[n];
                double x = x0 + (i + di) / (double) FINE, z = z0 + (j + dj) / (double) FINE;
                float[] sway = sway(x, z, time);
                v.vertex((float) (x + sway[0] - cam.x), (float) (y + lift - cam.y), (float) (z + sway[1] - cam.z)).color((int) (150 * a * Math.min(1, s * 1.15f)) << 24 | 0x0C0720);
            }
        }
        MatrixStack m = new MatrixStack();
        for (Dot d : DOTS) {
            float[] sway = sway(d.x, d.z, time);
            float x = (float) (d.x + sway[0] * 1.3 - cam.x), y = (float) (d.y + 0.05 - cam.y), z = (float) (d.z + sway[1] * 1.3 - cam.z), beat = 0.7f + 0.3f * MathHelper.sin(time * 0.1f + d.seed % 50), far = MathHelper.clamp((REACH - (float) Math.hypot(d.x - mid.getX() - 0.5, d.z - mid.getZ() - 0.5)) / 3, 0, 1) * a;
            if (far <= 0.03f) continue;
            Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.6f, d.color, 1, q -> q.puddle(x, y - 0.012f, z, 0.115f * far, 0.98f));
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{x, y + 0.03f, z}, 0.42f, d.color, 0.55f * beat * far));
        }
    }

    private static float near(int k) {
        for (int n : new int[]{k, k + N + 1, k + N + 2, k + 1}) if (SHADE[n] >= 0.03f) return TOP[n];
        return mid.getY();
    }

    /** Вітер легенько, а твоя рука дужче: що далі від стовбура, то більший розмах. */
    private static float[] sway(double x, double z, float time) {
        double far = Math.hypot(x - shaken.x, z - shaken.z);
        float wind = 0.035f * MathHelper.sin(time * 0.06f + (float) (x + z) * 0.35f), hit = shaking <= 0 || far > 26 ? 0 : 0.42f * shaking * MathHelper.sin(time * 1.5f) * (float) Math.min(1, 0.25 + far / 9);
        float len = Math.max(0.1f, Slant.length(lay)), sx = lay[1] / len, sz = -lay[0] / len;
        return new float[]{sx * (wind + hit), sz * (wind + hit)};
    }
}
