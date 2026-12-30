package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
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

    static void clear() {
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
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, color, 1, q -> {
            q.puddle(0, 0.04f, 0, 1.1f * on, 0.97f);
            for (int s = 0; s < 7; s++) {
                int n = 18;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), a = s * MathHelper.TAU / 7 + t * 5.5f + time * 0.16f, far = 0.1f + 3.4f * t * t * (1 - 0.6f * k);
                    p[i] = new Vector3f(MathHelper.cos(a) * far, t * 9.5f * (1 - 0.35f * k), MathHelper.sin(a) * far);
                    r[i] = (0.05f + 0.07f * t) * on * (0.75f + 0.25f * MathHelper.sin(t * 20 + time * 0.8f));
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
        Liquid.draw(m, buffers, light, time, lit, k == Sky.Kind.SNOW ? 0xC4DCF4 : Liquid.VIOLET, 1, q -> { // хмара з темних крапель, що перетікають одна в одну
            for (int i = 0; i < 17; i++) {
                float a = i * 2.39996f, d = R * 0.86f * MathHelper.sqrt((i + 0.4f) / 17) * on, puff = (1.9f - 0.75f * d / R) * on * (0.94f + 0.06f * MathHelper.sin(time * 0.07f + i * 1.7f));
                q.orb(MathHelper.cos(a + time * 0.004f) * d, high + 0.5f * MathHelper.sin(i * 1.9f + time * 0.03f), MathHelper.sin(a + time * 0.004f) * d, puff, 0.96f);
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
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int i = 0; i < 46; i++) {
                float a = i * 2.39996f + time * 0.0035f * (i % 2 == 0 ? 1 : -1), d = R * MathHelper.sqrt((i + 0.5f) / 46), y = 0.35f + 1.5f * rnd(i, 7) + 0.18f * MathHelper.sin(time * 0.03f + i), size = 3.1f + 1.6f * rnd(i, 8);
                float[] p = {MathHelper.cos(a) * d, y, MathHelper.sin(a) * d};
                o.smoke(p, p, size, size, i % 3 == 0 ? 0x8E98B4 : 0xA9B2C8, 0.34f * on, 0.34f * on);
            }
        });
    }
}
