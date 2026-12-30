package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Sky;

import java.util.ArrayList;
import java.util.List;

/** Погода з кишені: темна хмара над одним клаптем землі, а з неї дощ, сніг, блискавки чи туман. І навпаки: небо стікає в тінь. */
public final class Skies {
    private static final class Cloud {
        final Net.Cloud m;
        int age, flash;

        Cloud(Net.Cloud m) {
            this.m = m;
        }

        Sky.Kind kind() {
            return Sky.Kind.values()[MathHelper.clamp(m.kind(), 0, Sky.Kind.values().length - 1)];
        }
    }

    private static final List<Cloud> ALL = new ArrayList<>();
    private static int pocket;

    private Skies() {
    }

    /** Блискавка: де вдарила, з якої висоти, яким зломом і коли. */
    private record Bolt(Vec3d at, float high, int seed, long born) {
    }

    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static long clock;

    static void strike(Net.Fx m) {
        BOLTS.add(new Bolt(new Vec3d(m.x(), m.y(), m.z()), m.a(), (int) m.b(), clock));
    }

    public static void clear() {
        ALL.clear();
        BOLTS.clear();
        pocket = 0;
    }

    static void receive(Net.Cloud m) {
        ALL.removeIf(c -> c.m.id() == m.id());
        ALL.add(new Cloud(m));
    }

    static void receive(Net.Pocketed m) {
        pocket = m.kind();
    }

    /** Що лежить у кишені згори; second - під ним. */
    public static Sky.Kind held(boolean second) {
        return Sky.Kind.values()[Math.min(second ? pocket >> 3 & 7 : pocket & 7, Sky.Kind.values().length - 1)];
    }

    static Identifier icon() {
        Sky.Kind k = held(false);
        return ShadowSelf.id("textures/gui/skill/weather" + (k == Sky.Kind.NONE ? "" : "_" + k.id()) + ".png");
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused() || mc.world == null) return;
        clock++;
        BOLTS.removeIf(b -> clock - b.born > 14);
        ALL.removeIf(c -> ++c.age > c.m.ticks() + 30);
        for (Cloud c : ALL) {
            if (c.m.in()) continue;
            Sky.Kind k = c.kind();
            if (c.flash > 0) c.flash--;
            else if (k == Sky.Kind.STORM && mc.world.random.nextInt(34) == 0) c.flash = 6;
            if (c.age < c.m.ticks() && c.age % 9 == 0 && (k == Sky.Kind.RAIN || k == Sky.Kind.STORM)) mc.world.playSound(c.m.at().x, c.m.at().y + 1, c.m.at().z, SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, 0.35f, 1.1f, false);
        }
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float rnd(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() && BOLTS.isEmpty() || mc.world == null) return;
        VertexConsumerProvider.Immediate own = mc.getBufferBuilders().getEntityVertexConsumers();
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        for (Cloud c : ALL) {
            if (c.m.at().squaredDistanceTo(cam) > 130 * 130) continue;
            MatrixStack m = new MatrixStack();
            m.translate(c.m.at().x - cam.x, c.m.at().y - cam.y, c.m.at().z - cam.z);
            if (c.m.in()) drink(c, delta, time, m, own);
            else pour(mc.world, c, delta, time, m, own, cam);
        }
        for (Bolt b : BOLTS) {
            MatrixStack m = new MatrixStack();
            m.translate(b.at.x - cam.x, b.at.y - cam.y, b.at.z - cam.z);
            bolt(b, clock - b.born + delta, m, own);
        }
        own.draw();
    }

    /** Небо стікає лійкою в тінь під ногами. */
    private static void drink(Cloud c, float delta, float time, MatrixStack m, VertexConsumerProvider buffers) {
        float k = MathHelper.clamp((c.age + delta) / c.m.ticks(), 0, 1), on = Math.min(1, k * 6) * (1 - ease((k - 0.75f) / 0.25f));
        if (on < 0.02f) return;
        int color = tint(c.kind());
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inside = mc.options.getPerspective().isFirstPerson() && mc.gameRenderer.getCamera().getPos().subtract(c.m.at()).horizontalLengthSquared() < 1.4; // своїми очима: лійка довкола тебе, а не перед самим носом
        float near = inside ? 1.5f : 0.1f, thin = inside ? 0.45f : 1;
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, color, 1, q -> {
            q.puddle(0, 0.04f, 0, 1.1f * on, 0.97f);
            for (int s = 0; s < 7; s++) {
                int n = 18;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), a = s * MathHelper.TAU / 7 + t * 5.5f + time * 0.16f, far = near * Math.min(1, t * 6) + 3.4f * t * t * (1 - 0.6f * k);
                    p[i] = new Vector3f(MathHelper.cos(a) * far, t * 9.5f * (1 - 0.35f * k), MathHelper.sin(a) * far);
                    r[i] = (0.05f + 0.07f * t) * thin * on * (0.75f + 0.25f * MathHelper.sin(t * 20 + time * 0.8f));
                }
                q.tube(p, r, 6, 0.97f, 0.25f, 0.12f);
            }
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int i = 0; i < 40; i++) { // краплі, сніжинки й іскри летять донизу по спіралі
                float t = 1 - (time * 0.03f + i / 40f) % 1, a = i * 2.4f + t * 7 + time * 0.05f, far = 0.1f + 4.5f * t * t;
                o.spot(new float[]{MathHelper.cos(a) * far, t * 9, MathHelper.sin(a) * far}, 0.1f + 0.12f * t, color, on * 0.9f);
            }
        });
    }

    private static int tint(Sky.Kind k) {
        return switch (k) {
            case SNOW -> 0xD8F0FF;
            case STORM -> 0xB79CFF;
            case FOG -> 0xB8C4D8;
            default -> 0x7FB4FF;
        };
    }

    private static void pour(ClientWorld w, Cloud c, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        float age = c.age + delta, on = ease(age / 26) * (1 - ease((age - c.m.ticks()) / 28)), R = c.m.wide(), high = Sky.HIGH;
        if (on < 0.02f) return;
        Sky.Kind k = c.kind();
        int color = tint(k), light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(c.m.at()).up(2));
        if (k == Sky.Kind.FOG) {
            fog(c, on, R, time, m, buffers);
            return;
        }
        float lit = c.flash > 0 ? 2.6f : 0.75f;
        float day = daylight(w);
        body(c, k, on, R, high, time, day, m, buffers, new Vector3f((float) (cam.x - c.m.at().x), (float) (cam.y - c.m.at().y), (float) (cam.z - c.m.at().z)));
        Liquid.draw(m, buffers, light, time, lit, k == Sky.Kind.SNOW ? 0xC4DCF4 : Liquid.VIOLET, 1, q -> {
            if (k != Sky.Kind.SNOW) for (int i = 0; i < 9; i++) { // з черева звисають важкі краплі: набрякають і зриваються
                float a = i * 2.39996f + 0.7f, d = R * 0.72f * MathHelper.sqrt((i + 0.5f) / 9), t = (time * 0.012f + rnd(i, 21)) % 1, long_ = 0.35f + 1.1f * t * t, x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d, root = high - 1.8f;
                q.tube(new Vector3f[]{new Vector3f(x, root, z), new Vector3f(x, root - long_ * 0.5f, z), new Vector3f(x, root - long_, z)}, new float[]{0.05f * on, 0.035f * on, 0.03f * on}, 6, 0, 0.95f * on, 0.05f);
                q.drop(x, root - long_, z, (0.06f + 0.07f * t) * on, 0.96f);
            }
            if (k != Sky.Kind.SNOW) for (int i = 0; i < 70; i++) { // нитки дощу
                float a = rnd(i, 1) * MathHelper.TAU, d = R * 0.95f * MathHelper.sqrt(rnd(i, 2)), t = (time * 0.075f + rnd(i, 3)) % 1, y = high * (1 - t);
                if (age < 18 + t * 12) continue;
                float x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d;
                q.tube(new Vector3f[]{new Vector3f(x, y, z), new Vector3f(x, y + 0.45f, z), new Vector3f(x, y + 0.95f, z)}, new float[]{0.022f, 0.015f, 0.003f}, 4, 0.9f * on, 0.4f * on, 0.02f);
            }
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            if (k == Sky.Kind.SNOW) for (int i = 0; i < 90; i++) {
                float a = rnd(i, 1) * MathHelper.TAU, d = R * MathHelper.sqrt(rnd(i, 2)), t = (time * 0.014f + rnd(i, 3)) % 1, y = high * (1 - t), sway = 0.35f * MathHelper.sin(time * 0.06f + i);
                o.spot(new float[]{MathHelper.cos(a) * d + sway, y, MathHelper.sin(a) * d + sway * 0.6f}, 0.13f + 0.07f * rnd(i, 4), 0xF4FAFF, on * 0.95f);
            }
            else for (int i = 0; i < 26; i++) { // бризки на землі
                float a = rnd(i, 1) * MathHelper.TAU, d = R * 0.95f * MathHelper.sqrt(rnd(i, 2)), t = (time * 0.075f + rnd(i, 3)) % 1;
                if (t < 0.86f) o.spot(new float[]{MathHelper.cos(a) * d, 0.08f + 0.2f * t, MathHelper.sin(a) * d}, 0.1f * (1 - t), color, on * 0.7f);
            }
            if (c.flash > 0) {
                float f = c.flash / 6f;
                o.spot(new float[]{0, high, 0}, R * 1.5f, 0xDCCBFF, 0.55f * f);
            }
            if (k == Sky.Kind.STORM) for (int i = 0; i < 3; i++) { // іскри повзуть черевом хмари
                float run = time * 0.045f + i * 0.37f, t = run % 1, a = i * 2.1f + MathHelper.floor(run) * 1.3f, off = R * (0.25f + 0.5f * rnd(MathHelper.floor(run), i));
                if (t > 0.26f) continue;
                float[] from = {MathHelper.cos(a) * off, high - 1.7f, MathHelper.sin(a) * off}, to = {MathHelper.cos(a + 1.5f) * R * 0.75f, high - 1.4f, MathHelper.sin(a + 1.5f) * R * 0.75f};
                float power = on * (1 - t / 0.26f) * (0.6f + 0.4f * MathHelper.sin(time * 5));
                float[][] p = crack(from, to, 4, 0.55f, i * 77 + MathHelper.floor(run));
                for (int j = 1; j < p.length; j++) {
                    o.beam(p[j - 1], p[j], 0.34f, 0x8A66FF, power * 0.3f);
                    o.beam(p[j - 1], p[j], 0.08f, 0xEDE4FF, power);
                }
            }
        });
    }

    /** Клуби хмари: x y z розмір прозорість, а колір окремо. Лежать від дальшого до ближчого, інакше м'які краї різали б один одного. */
    private static final int MOST = 44 + 24 * 3 + 30;
    private static final float[][] LUMPS = new float[MOST][5];
    private static final int[] HUES = new int[MOST];
    private static final Integer[] ORDER = new Integer[MOST];
    private static int lumps;

    private static void lump(float x, float y, float z, float size, int hue, float alpha) {
        float[] l = LUMPS[lumps];
        l[0] = x;
        l[1] = y;
        l[2] = z;
        l[3] = size;
        l[4] = alpha;
        HUES[lumps++] = hue;
    }

    /** Тіло хмари: суцільне темне черево, на ньому клуби, кожен світліший згори, а довкола край, що тане. */
    private static void body(Cloud c, Sky.Kind k, float on, float R, float high, float time, float day, MatrixStack m, VertexConsumerProvider buffers, Vector3f eye) {
        int belly = k == Sky.Kind.SNOW ? 0x5C6786 : k == Sky.Kind.STORM ? 0x0C0720 : 0x171132, mid = k == Sky.Kind.SNOW ? 0x93A2C4 : k == Sky.Kind.STORM ? 0x33266A : 0x3F3670, top = k == Sky.Kind.SNOW ? 0xEAF3FF : k == Sky.Kind.STORM ? 0x7260C4 : 0x8478BC;
        float open = 0.35f + 0.65f * on, spin = time * 0.0011f;
        lumps = 0;
        for (int i = 0; i < 44; i++) {
            float a = i * 2.39996f + 2 + spin, far = MathHelper.sqrt((i + 0.5f) / 44), d = R * 0.84f * far * open, x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d;
            float fold = 0.5f + 0.5f * MathHelper.sin(x * 0.9f + time * 0.021f) * MathHelper.cos(z * 0.8f - time * 0.016f);
            lump(x, high + 0.35f * far * far, z, (5.4f - 0.8f * far) * on, mix(belly, mid, 0.75f * fold), 0.55f);
        }
        for (int i = 0; i < 24; i++) {
            float a = i * 2.39996f + 0.4f + spin * 1.4f, far = MathHelper.sqrt((i + 0.6f) / 24), d = R * (0.86f + 0.16f * rnd(i, 41)) * far * open, h = 1 - far * far, breath = 1 + 0.05f * MathHelper.sin(time * 0.032f + i * 1.9f), s = (2.5f + 1.5f * rnd(i, 42)) * on * breath;
            float x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d, y = high + 0.55f + 2.1f * h * (0.5f + 0.5f * rnd(i, 43)) + 0.35f * rnd(i, 44) + 0.1f * MathHelper.sin(time * 0.025f + i);
            lump(x, y - 0.25f, z, s * 1.25f, mix(belly, mid, 0.35f + 0.4f * h), 0.75f);
            lump(x + 0.12f * s, y + 0.18f * s, z - 0.1f * s, s * 0.92f, mix(mid, top, 0.25f + 0.35f * h), 0.6f);
            lump(x - 0.1f * s, y + 0.32f * s, z + 0.08f * s, s * 0.6f, mix(mid, top, 0.6f + 0.4f * h), 0.5f);
        }
        for (int i = 0; i < 30; i++) {
            float a = i * 4.08f + 0.9f - spin, d = R * (0.84f + 0.3f * rnd(i, 21)) * open;
            lump(MathHelper.cos(a) * d, high + 0.1f + 0.8f * rnd(i, 22), MathHelper.sin(a) * d, (2.2f + 1.8f * rnd(i, 23)) * on, mix(belly, mid, 0.45f + 0.4f * rnd(i, 24)), 0.22f);
        }
        for (int i = 0; i < lumps; i++) ORDER[i] = i;
        java.util.Arrays.sort(ORDER, 0, lumps, (p, q) -> Float.compare(gap(q, eye), gap(p, eye)));
        VertexConsumer mist = buffers.getBuffer(Layers.MIST);
        for (int i = 0; i < lumps; i++) {
            float[] l = LUMPS[ORDER[i]];
            float flash = c.flash / 6f * 0.5f;
            for (Bolt b : BOLTS) { // спалах іде зсередини, від того місця, звідки вдарило
                float dx = (float) (b.at.x - c.m.at().x) - l[0], dz = (float) (b.at.z - c.m.at().z) - l[2];
                flash = Math.max(flash, glow(clock - b.born) * (float) Math.exp(-(dx * dx + dz * dz) / 14));
            }
            puff(m, mist, l[0], l[1], l[2], l[3], shade(HUES[ORDER[i]], day, flash), l[4] * Math.min(1, on * 1.4f));
        }
    }

    private static float gap(int i, Vector3f eye) {
        float[] l = LUMPS[i];
        float x = l[0] - eye.x, y = l[1] - eye.y, z = l[2] - eye.z;
        return x * x + y * y + z * z;
    }

    /** Злам між двома точками: середину щоразу відсуває вбік, дедалі менше. */
    private static float[][] crack(float[] a, float[] b, int times, float wide, int seed) {
        int n = 1 << times;
        float[][] p = new float[n + 1][];
        p[0] = a;
        p[n] = b;
        for (int step = n; step > 1; step /= 2, wide *= 0.53f) for (int i = step / 2; i < n; i += step) {
            float[] l = p[i - step / 2], r = p[i + step / 2];
            p[i] = new float[]{(l[0] + r[0]) / 2 + (rnd(seed + i, 1) - 0.5f) * 2 * wide, (l[1] + r[1]) / 2 + (rnd(seed + i, 2) - 0.5f) * 0.7f * wide, (l[2] + r[2]) / 2 + (rnd(seed + i, 3) - 0.5f) * 2 * wide};
        }
        return p;
    }

    /** Блискавка блимає двічі й згасає. */
    private static float glow(float age) {
        return age < 2 ? 1 : age < 3.2f ? 0.22f : age < 5.5f ? 0.9f : Math.max(0, 1 - (age - 5.5f) / 6) * 0.8f;
    }

    private static void bolt(Bolt b, float age, MatrixStack m, VertexConsumerProvider buffers) {
        float f = glow(age);
        if (f < 0.02f) return;
        int seed = b.seed * 13 + (age < 2.6f ? 0 : 400);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            float[][] p = crack(new float[]{(rnd(b.seed, 5) - 0.5f) * 4, b.high, (rnd(b.seed, 6) - 0.5f) * 4}, new float[]{0, 0.05f, 0}, 5, 1.15f, seed);
            limb(o, p, f, 1);
            for (int i = 0; i < 5; i++) { // відноги
                float[] at = p[5 + i * 5];
                float a = rnd(seed + i, 7) * MathHelper.TAU, len = 1.2f + 1.6f * rnd(seed + i, 8);
                limb(o, crack(at, new float[]{at[0] + MathHelper.cos(a) * len, Math.max(0.3f, at[1] - len * 0.9f), at[2] + MathHelper.sin(a) * len}, 3, 0.4f, seed + i * 40), f * 0.7f, 0.5f);
            }
            for (int i = 0; i < 6; i++) { // і ще трохи біжить по землі
                float a = i * 1.047f + rnd(seed + i, 9), len = 0.8f + 1.3f * rnd(seed + i, 10);
                limb(o, crack(new float[]{0, 0.07f, 0}, new float[]{MathHelper.cos(a) * len, 0.07f, MathHelper.sin(a) * len}, 3, 0.25f, seed + i * 60), f * 0.8f, 0.4f);
            }
            o.spot(new float[]{0, 0.2f, 0}, 2.8f * f, 0xA98CFF, 0.75f * f);
            o.spot(new float[]{0, 0.2f, 0}, 0.9f * f, 0xFFFFFF, f);
        });
    }

    private static void limb(Forge.Out o, float[][] p, float f, float thick) {
        for (int i = 1; i < p.length; i++) {
            o.beam(p[i - 1], p[i], 0.62f * thick, 0x7E58FF, f * 0.32f);
            o.beam(p[i - 1], p[i], 0.15f * thick, 0xF6F0FF, f);
        }
    }

    /** Туман: м'які пасма висять над землею й перетікають. */
    private static void fog(Cloud c, float on, float R, float time, MatrixStack m, VertexConsumerProvider buffers) {
        VertexConsumer mist = buffers.getBuffer(Layers.MIST);
        float day = daylight(MinecraftClient.getInstance().world);
        int low = shade(0x9AA4BE, day, 0), high = shade(0xDCE4F2, day, 0);
        for (int i = 0; i < 88; i++) {
            float a = i * 2.39996f + time * 0.0028f * (i % 2 == 0 ? 1 : -1), far = MathHelper.sqrt((i + 0.5f) / 88), d = R * 1.05f * far, y = 0.25f + 1.9f * rnd(i, 7) * (1 - 0.5f * far) + 0.18f * MathHelper.sin(time * 0.03f + i);
            puff(m, mist, MathHelper.cos(a) * d, y, MathHelper.sin(a) * d, 3.6f + 2.4f * rnd(i, 8), mix(low, high, rnd(i, 9)), 0.30f * on * (1 - 0.35f * far));
        }
    }

    // ---- М'які клуби ----

    private static float daylight(ClientWorld w) {
        return MathHelper.clamp(w.getSkyBrightness(1) * 1.15f - 0.12f, 0.16f, 1);
    }

    private static int shade(int c, float day, float flash) {
        return mix(mix(0x04020A, c, day), 0xEDE2FF, 0.75f * flash);
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int k = 0; k <= 16; k += 8) out |= (int) MathHelper.lerp(t, a >> k & 255, b >> k & 255) << k;
        return out;
    }

    /** Клуб, повернутий до ока. */
    private static void puff(MatrixStack m, VertexConsumer out, float x, float y, float z, float size, int color, float alpha) {
        org.joml.Quaternionf turn = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        Vector3f r = new Vector3f(size / 2, 0, 0).rotate(turn), u = new Vector3f(0, size / 2, 0).rotate(turn);
        int c = (int) (255 * MathHelper.clamp(alpha, 0, 1)) << 24 | color;
        MatrixStack.Entry e = m.peek();
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? -1 : 1, b = i < 2 ? -1 : 1;
            out.vertex(e, x + r.x * a + u.x * b, y + r.y * a + u.y * b, z + r.z * a + u.z * b).color(c).texture(a < 0 ? 0.5f : 1, b < 0 ? 1 : 0).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(Liquid.BRIGHT).normal(e, 0, 1, 0);
        }
    }
}
