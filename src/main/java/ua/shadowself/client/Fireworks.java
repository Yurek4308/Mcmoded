package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Net;

import static ua.shadowself.client.Props.v;

/** Феєрверк із рідкої тіні: краплі світла складаються в кулю, вінок, вербу, кита, журавля чи нічницю, а тоді повільно опадають. */
final class Fireworks {
    private static final int[][] TINT = {{0xFFC860, 0xFFF0C0}, {0xFF6A7A, 0xFFD0C8}, {0x58E8D0, 0xE0FFF8}, {0xB07CFF, 0xEEDCFF}, {0x78B0FF, 0xE4F2FF}};
    /** Обриси: по колу, у долях розмаху. */
    private static final float[][] WHALE = {{-1, .18f}, {-.92f, .42f}, {-.7f, .52f}, {-.4f, .5f}, {-.1f, .42f}, {.2f, .3f}, {.45f, .18f}, {.65f, .12f}, {.8f, .3f}, {1, .5f}, {.94f, .2f}, {1.02f, -.06f}, {.82f, .02f}, {.62f, -.04f}, {.35f, -.1f}, {.05f, -.18f}, {-.12f, -.42f}, {-.3f, -.24f}, {-.55f, -.2f}, {-.82f, -.1f}, {-1, .18f}, {-.74f, .2f}, {-.74f, .2f}},
            CRANE = {{-1.05f, .5f}, {-.8f, .46f}, {-.5f, .22f}, {-.2f, .1f}, {-.06f, .55f}, {.12f, .95f}, {.3f, .5f}, {.26f, .06f}, {.6f, -.08f}, {1, -.2f}, {.6f, -.2f}, {.3f, -.16f}, {.1f, -.2f}, {-.08f, -.6f}, {-.16f, -.92f}, {-.24f, -.4f}, {-.3f, -.04f}, {-.6f, .12f}, {-.86f, .36f}, {-1.05f, .5f}},
            MOTH = {{0, .3f}, {-.2f, .62f}, {-.62f, .86f}, {-.98f, .7f}, {-.86f, .24f}, {-.4f, .02f}, {-.62f, -.3f}, {-.5f, -.66f}, {-.18f, -.52f}, {0, -.2f}, {.18f, -.52f}, {.5f, -.66f}, {.62f, -.3f}, {.4f, .02f}, {.86f, .24f}, {.98f, .7f}, {.62f, .86f}, {.2f, .62f}, {0, .3f}, {0, 0}, {0, -.2f}};

    private Fireworks() {
    }

    static void draw(Net.Fx d, float age, MatrixStack m, VertexConsumerProvider buffers) {
        float k = MathHelper.clamp(age / d.ticks(), 0, 1), out = 1 - (float) Math.exp(-k * 7), drop = 5.6f * k * k * k, fade = k < 0.5f ? 1 : 1 - (k - 0.5f) / 0.5f;
        int shape = Math.floorMod(Math.round(d.a()), 6);
        int[] c = TINT[Math.floorMod(Math.round(d.b()), TINT.length)];
        float tw = age * 0.8f;
        m.push();
        // Фігури повернуті до пристані
        m.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(-d.x(), -d.z())));
        Metal.draw(m, buffers, Props.FULL, 1, o -> {
            if (k < 0.12f) {
                o.spot(v(0, 0, 0), 20 * (1 - k / 0.12f), c[0], 1);
                o.spot(v(0, 0, 0), 8 * (1 - k / 0.12f), 0xFFFFFF, 1);
            }
            if (shape >= 3) {
                float[][] p = shape == 3 ? WHALE : shape == 4 ? CRANE : MOTH;
                float wide = 9.5f * out;
                for (int i = 0; i + 1 < p.length; i++) for (int j = 0; j < 6; j++) {
                    float t = j / 6f, x = MathHelper.lerp(t, p[i][0], p[i + 1][0]) * wide, y = MathHelper.lerp(t, p[i][1], p[i + 1][1]) * wide - drop * (0.6f + 0.6f * Hide.hash(i, j, 3)), on = fade * (0.7f + 0.3f * MathHelper.sin(tw + i * 2 + j));
                    point(o, x, y, 0.5f * (Hide.hash(i, j, 5) - 0.5f), j == 0 ? 2.1f : 1.35f, c, on);
                }
                return;
            }
            int n = shape == 1 ? 56 : 128;
            for (int i = 0; i < n; i++) {
                float a = i * 2.39996f, h = 1 - 2 * (i + 0.5f) / n, r = MathHelper.sqrt(1 - h * h), far = 8.6f * out * (0.86f + 0.2f * Hide.hash(i, 1, 7)), on = fade * (0.65f + 0.35f * MathHelper.sin(tw + i * 1.7f));
                if (shape == 1) { // два вінки навхрест
                    float w = i * MathHelper.TAU / 28, s = i < 28 ? 1 : 0.62f;
                    float x = MathHelper.cos(w) * far * s, z = MathHelper.sin(w) * far * s;
                    point(o, x, (i < 28 ? 0.35f : -0.2f) * z - drop, z * 0.8f, 1.9f, i < 28 ? c : TINT[(Math.round(d.b()) + 2) % 5], on);
                    continue;
                }
                float x = MathHelper.cos(a) * r * far, y = h * far, z = MathHelper.sin(a) * r * far, low = shape == 2 ? 2.1f * drop * (0.6f + 0.7f * Hide.hash(i, 2, 7)) + 1.4f * k * k : drop;
                point(o, x, y - low, z, 1.7f, c, on);
                float back = shape == 2 ? 0.8f : 0.88f; // хвостик
                o.beam(v(x * back, y * back - low * 0.86f, z * back), v(x, y - low, z), 0.3f, c[0], 0.7f * on);
            }
        });
        m.pop();
    }

    private static void point(Forge.Out o, float x, float y, float z, float size, int[] c, float on) {
        o.spot(v(x, y, z), size, c[0], 0.75f * on);
        o.spot(v(x, y, z), size * 0.32f, c[1], on);
    }
}
