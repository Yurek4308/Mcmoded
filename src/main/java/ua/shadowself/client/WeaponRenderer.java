package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.ModItems;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;

/**
 * Зброя з живої рідини: у руці це не картинка, а форма, що тече, пульсує й відблискує.
 * Щойно взята, вона виростає з руків'я до вістря. У комірці інвентаря лишається звичайна іконка.
 */
public class WeaponRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    private static final float D = 0.70710678f;
    private final ShadowWeapon weapon;
    private final RenderLayer icon;
    /** Коли свою зброю взято: від цього рахується проростання. */
    private static ShadowWeapon held;
    private static float formed = 1, lastFormed = 1;

    private WeaponRenderer(ShadowWeapon weapon) {
        this.weapon = weapon;
        this.icon = RenderLayer.getEntityTranslucent(ShadowSelf.id("textures/item/shadow_" + weapon.id + ".png"));
    }

    static void init() {
        for (ShadowWeapon w : ShadowWeapon.values()) BuiltinItemRendererRegistry.INSTANCE.register(ModItems.WEAPONS[w.ordinal()], new WeaponRenderer(w));
    }

    static void tick(MinecraftClient mc) {
        lastFormed = formed;
        ShadowWeapon now = mc.player.getMainHandStack().getItem() instanceof ua.shadowself.ShadowWeaponItem i ? i.weapon : null;
        if (now != held) {
            held = now;
            formed = lastFormed = 0;
        }
        formed = Math.min(1, formed + 0.11f);
    }

    /** Наскільки зброя вже витекла в руку. */
    static float formed(float tickDelta) {
        float t = MathHelper.lerp(tickDelta, lastFormed, formed);
        return t * t * (3 - 2 * t);
    }

    /** Точка у просторі предмета: a - уздовж руків'я до вістря, b - упоперек, c - товщина. */
    private static Vector3f at(float a, float b, float c) {
        return new Vector3f(0.5f + D * (a + b), 0.5f + D * (a - b), 0.5f + c);
    }

    private static Vector3f dir(float a, float b) {
        return new Vector3f(D * (a + b), D * (a - b), 0).normalize();
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider buffers, int light, int overlay) {
        if (mode == ModelTransformationMode.GUI || mode == ModelTransformationMode.FIXED) {
            VertexConsumer out = buffers.getBuffer(icon);
            MatrixStack.Entry e = matrices.peek();
            float[][] q = {{0, 0, 0, 1}, {1, 0, 1, 1}, {1, 1, 1, 0}, {0, 1, 0, 0}};
            for (float[] v : q) out.vertex(e.getPositionMatrix(), v[0], v[1], 0.5f).color(255, 255, 255, 255).texture(v[2], v[3]).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, 0, 0, 1);
            return;
        }
        // На руках рукавиці малює сам скелет, обидві одразу
        if (weapon == ShadowWeapon.GAUNTLETS && mode != ModelTransformationMode.GROUND) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = mc.getRenderTickCounter().getTickDelta(false);
        float time = mc.world == null ? 0 : mc.world.getTime() % 100000 + delta, grow = 1, pull = 0;
        if (mc.player != null && mc.player.getMainHandStack() == stack) {
            float t = MathHelper.lerp(delta, lastFormed, formed);
            grow = t * t * (3 - 2 * t);
        }
        if (weapon == ShadowWeapon.BOW && mc.world != null) {
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) if (p.isUsingItem() && p.getActiveItem() == stack) pull = Math.min(1, (p.getItemUseTime() + delta) / 14f);
        }
        float g = grow, bent = pull;
        Liquid.draw(matrices, buffers, light, time, 1.0f, 1, q -> shape(q, g, bent));
    }

    private void shape(Liquid q, float g, float pull) {
        switch (weapon) {
            case SWORD -> {
                grip(q, -0.56f, -0.27f, 0.032f, g);
                guard(q, -0.25f, 0.19f, 0.09f, g);
                straight(q, -0.25f, 0.7f, 0.085f, 0.028f, 0, g);
                orbit(q, -0.2f, 0.55f, 0.11f, g, 2);
            }
            case DAGGER -> {
                grip(q, -0.42f, -0.17f, 0.034f, g);
                guard(q, -0.15f, 0.12f, 0.1f, g);
                straight(q, -0.15f, 0.42f, 0.075f, 0.026f, 0.035f, g);
            }
            case SPEAR -> {
                shaft(q, -0.7f, 0.32f, 0.021f, g);
                straight(q, 0.26f, 0.72f, 0.085f, 0.03f, 0, tail(g, 0.6f));
                for (int s = -1; s <= 1; s += 2) wing(q, 0.3f, s, 0.13f, tail(g, 0.7f)); // бічні шипи
                ribbons(q, 0.27f, g);
            }
            case JAVELIN -> {
                shaft(q, -0.68f, 0.4f, 0.017f, g);
                straight(q, 0.36f, 0.7f, 0.045f, 0.03f, 0, tail(g, 0.6f));
                coil(q, -0.3f, 0.36f, 0.042f, g);
            }
            case SCYTHE -> {
                Vector3f[] p = new Vector3f[12];
                float[] r = new float[12];
                for (int i = 0; i < 12; i++) {
                    float t = i / 11f * g;
                    p[i] = at(-0.7f + t * 1.12f, 0.05f * MathHelper.sin(t * 3.1f), 0);
                    r[i] = 0.023f * (1 + 0.2f * MathHelper.sin(t * 16 - q.time * 0.15f));
                }
                q.tube(p, r, 7, 0.98f, 0.98f, 0.02f);
                reaper(q, tail(g, 0.45f));
            }
            case BOW -> bow(q, g, pull);
            case GAUNTLETS -> fist(q, g);
        }
    }

    private static float tail(float g, float from) {
        return MathHelper.clamp((g - from) / (1 - from), 0, 1);
    }

    private static void grip(Liquid q, float from, float to, float radius, float g) {
        int n = 8;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        float open = Math.min(1, g * 3);
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            p[i] = at(from + (to - from) * t * open, 0, 0);
            r[i] = radius * (1 + 0.22f * MathHelper.sin(t * 13)) * (i == 0 ? 1.7f : 1);
        }
        q.tube(p, r, 7, 0.98f, 0.98f, 0.01f);
    }

    /** Гарда: два вигнуті язики рідини. */
    private static void guard(Liquid q, float a, float wide, float rise, float g) {
        float open = tail(g, 0.2f);
        if (open <= 0) return;
        int n = 11;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = (i / (n - 1f) - 0.5f) * 2;
            p[i] = at(a + rise * t * t, t * wide * open, 0);
            r[i] = 0.036f * (1 - 0.8f * t * t) + 0.004f;
        }
        q.tube(p, r, 6, 0.98f, 0.98f, 0.01f);
    }

    /** Пряме лезо; wavy - хвилястість, як у криса. */
    private static void straight(Liquid q, float from, float to, float wide, float thick, float wavy, float g) {
        float open = g;
        if (open <= 0.02f) return;
        int n = 16;
        Vector3f[] c = new Vector3f[n], side = new Vector3f[n];
        float[] w = new float[n], th = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            float body = t < 0.12f ? 0.75f + t * 2 : MathHelper.sqrt(Math.max(0, 1 - (float) Math.pow((t - 0.12f) / 0.88f, 2.6)));
            float live = 1 + 0.07f * MathHelper.sin(t * 15 - q.time * 0.28f);
            c[i] = at(from + (to - from) * t * open, wavy * MathHelper.sin(t * 11 - q.time * 0.05f) * (1 - t * 0.6f), 0);
            side[i] = dir(0, 1);
            w[i] = wide * body * live + 0.002f;
            th[i] = thick * body * (0.8f + 0.2f * live) + 0.001f;
        }
        q.blade(c, side, w, th, 0.98f, 0.02f);
    }

    private static void shaft(Liquid q, float from, float to, float radius, float g) {
        int n = 14;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            p[i] = at(from + (to - from) * t * Math.min(1, g * 1.5f), 0.006f * MathHelper.sin(t * 20 - q.time * 0.1f), 0);
            r[i] = radius * (1 + 0.25f * Math.max(0, MathHelper.sin(t * 18 - q.time * 0.2f))) * (i == 0 ? 0.3f : 1);
        }
        q.tube(p, r, 7, 0.98f, 0.98f, 0.03f);
    }

    private static void wing(Liquid q, float a, int side, float size, float g) {
        if (g <= 0) return;
        Vector3f[] p = new Vector3f[6];
        float[] r = new float[6];
        for (int i = 0; i < 6; i++) {
            float t = i / 5f;
            p[i] = at(a + size * (0.2f + t * t * 1.1f) * g, side * size * MathHelper.sin(t * 1.9f) * g, 0);
            r[i] = 0.028f * (1 - t) + 0.002f;
        }
        q.tube(p, r, 5, 0.98f, 0.98f, 0.02f);
    }

    /** Стрічки рідини, що звисають під вістрям. */
    private static void ribbons(Liquid q, float a, float g) {
        for (int s = 0; s < 3; s++) {
            Vector3f[] p = new Vector3f[7];
            float[] r = new float[7];
            for (int i = 0; i < 7; i++) {
                float t = i / 6f, w = s * 2.09f + q.time * 0.03f;
                p[i] = at(a - t * 0.28f * g, 0.05f * t * MathHelper.sin(q.time * 0.12f + s * 2 - t * 4) + 0.03f * MathHelper.cos(w), 0.05f * t * MathHelper.cos(q.time * 0.1f + s - t * 3) + 0.03f * MathHelper.sin(w));
                r[i] = 0.016f * (1 - t) + 0.002f;
            }
            q.tube(p, r, 5, 0.95f, 0.6f, 0.03f);
        }
    }

    private static void coil(Liquid q, float from, float to, float radius, float g) {
        int n = 30;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = t * 19 - q.time * 0.09f;
            p[i] = at(from + (to - from) * t * g, MathHelper.cos(w) * radius, MathHelper.sin(w) * radius);
            r[i] = 0.011f * MathHelper.sin(0.2f + t * 2.7f) + 0.002f;
        }
        q.tube(p, r, 5, 0.95f, 0.95f, 0.05f);
    }

    /** Краплі, що кружляють уздовж леза. */
    private static void orbit(Liquid q, float from, float to, float radius, float g, int count) {
        for (int i = 0; i < count; i++) {
            float t = (q.time * 0.011f + i / (float) count) % 1, w = t * 9 + i * 2;
            Vector3f c = at(from + (to - from) * t, MathHelper.cos(w) * radius, MathHelper.sin(w) * radius * 0.8f);
            q.drop(c.x, c.y, c.z, 0.017f * MathHelper.sin(t * MathHelper.PI) * g, 0.95f);
        }
    }

    /** Лезо коси: довгий вигнутий серп із краплями на внутрішньому краї. */
    private static void reaper(Liquid q, float g) {
        if (g <= 0.02f) return;
        int n = 18;
        Vector3f[] c = new Vector3f[n], side = new Vector3f[n];
        float[] w = new float[n], th = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f) * g, k = i / (n - 1f), u = 1 - t;
            // Крива від верху держака вперед і вниз
            float x = u * u * u * 0.80f + 3 * u * u * t * 0.62f + 3 * u * t * t * 0.18f + t * t * t * -0.02f;
            float y = u * u * u * 0.82f + 3 * u * u * t * 1.10f + 3 * u * t * t * 1.04f + t * t * t * 0.50f;
            c[i] = new Vector3f(x, y, 0.5f);
            w[i] = 0.092f * MathHelper.sqrt(Math.max(0, 1 - (float) Math.pow(k, 2.2))) * (1 + 0.06f * MathHelper.sin(k * 14 - q.time * 0.25f)) * Math.min(1, 0.5f + k * 5) + 0.002f;
            th[i] = 0.026f * (1 - k * 0.8f) + 0.001f;
        }
        for (int i = 0; i < n; i++) {
            Vector3f along = new Vector3f(c[Math.min(n - 1, i + 1)]).sub(c[Math.max(0, i - 1)]);
            side[i] = new Vector3f(along.y, -along.x, 0).normalize();
        }
        q.blade(c, side, w, th, 0.98f, 0.03f);
        for (int i = 0; i < 3; i++) {
            float fall = (q.time * 0.02f + i * 0.33f) % 1;
            Vector3f from = c[5 + i * 4], s = side[5 + i * 4];
            float d = 0.09f + fall * 0.16f;
            q.drop(from.x + s.x * d, from.y + s.y * d, from.z, 0.02f * (1 - fall) * g, 0.95f);
        }
    }

    private static void bow(Liquid q, float g, float pull) {
        // Плечі: дуга вигином до верхнього лівого кута, тятива по діагоналі
        int n = 17;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = (i / (n - 1f) - 0.5f) * 2 * g;
            float arc = 0.34f * (1 - t * t) - 0.05f * pull * t * t;
            float hook = Math.abs(t) > 0.85f ? (Math.abs(t) - 0.85f) * 0.6f : 0;
            p[i] = bowAt(t * 0.6f * (1 - 0.06f * pull), arc + hook);
            r[i] = 0.037f * (1 - 0.72f * Math.abs(t)) * (1 + 0.15f * MathHelper.sin(t * 9 - q.time * 0.2f)) + 0.004f;
        }
        q.tube(p, r, 7, 0.98f, 0.98f, 0.02f);
        if (g < 0.9f) return;
        Vector3f nock = bowAt(0, -0.05f - 0.42f * pull);
        q.tube(new Vector3f[]{p[0], new Vector3f(p[0]).lerp(nock, 0.5f), nock, new Vector3f(nock).lerp(p[n - 1], 0.5f), p[n - 1]}, new float[]{0.006f, 0.007f, 0.009f, 0.007f, 0.006f}, 5, 0.95f, 0.95f, 0.08f);
        if (pull > 0.05f) {
            Vector3f tip = bowAt(0, 0.5f - 0.36f * pull);
            Vector3f[] a = new Vector3f[7];
            float[] ar = {0.012f, 0.014f, 0.014f, 0.014f, 0.034f, 0.026f, 0.002f};
            for (int i = 0; i < 7; i++) a[i] = new Vector3f(nock).lerp(tip, i / 6f);
            q.tube(a, ar, 6, 0.98f * pull, 0.98f, 0.1f);
        }
    }

    /** along - уздовж тятиви, out - від тятиви до спинки лука. */
    private static Vector3f bowAt(float along, float out) {
        return new Vector3f(0.56f + D * along - D * out, 0.44f + D * along + D * out, 0.5f);
    }

    private static void fist(Liquid q, float g) {
        // Рідка рукавиця: долоня, манжет і чотири пазурі
        Vector3f[] p = new Vector3f[9];
        float[] r = {0.03f, 0.17f, 0.2f, 0.185f, 0.2f, 0.235f, 0.24f, 0.19f, 0.03f};
        for (int i = 0; i < 9; i++) {
            float t = i / 8f;
            p[i] = at(-0.42f + 0.72f * t * g, 0, 0);
            r[i] *= (0.94f + 0.06f * MathHelper.sin(t * 8 - q.time * 0.2f)) * g;
        }
        q.tube(p, r, 9, 0.98f, 0.98f, 0.02f);
        float claws = tail(g, 0.6f);
        for (int f = 0; f < 4 && claws > 0; f++) {
            float b = (f - 1.5f) * 0.115f;
            Vector3f[] c = new Vector3f[7];
            float[] cr = new float[7];
            for (int i = 0; i < 7; i++) {
                float t = i / 6f;
                c[i] = at(0.2f + 0.34f * MathHelper.sin(t * 1.75f) * claws, b * (1 + 0.35f * t), 0.13f * (1 - MathHelper.cos(t * 1.7f)) + 0.05f);
                cr[i] = 0.052f * (1 - t * t) + 0.003f;
            }
            q.tube(c, cr, 6, 0.98f, 0.98f, 0.03f);
        }
    }
}
