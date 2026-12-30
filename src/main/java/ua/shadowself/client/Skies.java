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

    public static void clear() {
        ALL.clear();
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
        if (ALL.isEmpty() || mc.world == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        for (Cloud c : ALL) {
            if (c.m.at().squaredDistanceTo(cam) > 130 * 130) continue;
            MatrixStack m = new MatrixStack();
            m.translate(c.m.at().x - cam.x, c.m.at().y - cam.y, c.m.at().z - cam.z);
            if (c.m.in()) drink(c, delta, time, m, ctx.consumers());
            else pour(mc.world, c, delta, time, m, ctx.consumers());
        }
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

    private static void pour(ClientWorld w, Cloud c, float delta, float time, MatrixStack m, VertexConsumerProvider buffers) {
        float age = c.age + delta, on = ease(age / 26) * (1 - ease((age - c.m.ticks()) / 28)), R = c.m.wide(), high = 7.6f;
        if (on < 0.02f) return;
        Sky.Kind k = c.kind();
        int color = tint(k), light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(c.m.at()).up(2));
        if (k == Sky.Kind.FOG) {
            fog(c, on, R, time, m, buffers);
            return;
        }
        float lit = c.flash > 0 ? 2.6f : 0.75f;
        float flash = c.flash / 6f, day = daylight(w);
        int belly = shade(k == Sky.Kind.SNOW ? 0x55607C : k == Sky.Kind.STORM ? 0x0C0720 : 0x150F2C, day, flash), top = shade(k == Sky.Kind.SNOW ? 0xCBD8EE : k == Sky.Kind.STORM ? 0x54449A : 0x5C5488, day, flash);
        VertexConsumer mist = buffers.getBuffer(Layers.MIST);
        for (int i = 0; i < 84; i++) { // хмара: черево темне й пласке, а верх клубочиться
            float a = i * 2.39996f + time * 0.0016f * (i % 2 == 0 ? 1 : -1), far = MathHelper.sqrt((i + 0.4f) / 84), d = R * 1.02f * far * (0.35f + 0.65f * on), up = i % 4 / 3f, dome = 2.3f * (1 - far * far) * up;
            float size = (3.0f + 1.8f * rnd(i, 11)) * (1 - 0.35f * far) * on, y = high + dome - 0.25f + 0.16f * MathHelper.sin(time * 0.025f + i * 1.7f);
            puff(m, mist, MathHelper.cos(a) * d, y, MathHelper.sin(a) * d, size, mix(belly, top, MathHelper.clamp(up * 0.8f + 0.3f * rnd(i, 12), 0, 1)), 0.62f * on);
        }
        Liquid.draw(m, buffers, light, time, lit, k == Sky.Kind.SNOW ? 0xC4DCF4 : Liquid.VIOLET, 1, q -> {
            if (k != Sky.Kind.SNOW) for (int i = 0; i < 9; i++) { // з черева звисають важкі краплі: набрякають і зриваються
                float a = i * 2.39996f + 0.7f, d = R * 0.72f * MathHelper.sqrt((i + 0.5f) / 9), t = (time * 0.012f + rnd(i, 21)) % 1, long_ = 0.35f + 1.1f * t * t, x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d, root = high - 0.7f;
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
                float t = (time * 0.04f + i * 0.33f) % 1, a = i * 2.1f + MathHelper.floor(time * 0.04f + i * 0.33f) * 1.3f;
                float[] was = null;
                for (int j = 0; j < 6; j++) {
                    float d = R * 0.8f * (j / 5f), z = 0.5f * MathHelper.sin(j * 2.3f + a * 5);
                    float[] now = {MathHelper.cos(a) * d - MathHelper.sin(a) * z, high - 1.1f + 0.25f * MathHelper.sin(j * 3.1f + a), MathHelper.sin(a) * d + MathHelper.cos(a) * z};
                    if (was != null && t < 0.22f) o.beam(was, now, 0.2f, 0xE6DAFF, on * (1 - t / 0.22f));
                    was = now;
                }
            }
        });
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
