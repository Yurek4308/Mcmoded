package ua.shadowself.client;

import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.AbyssEcho;

import static ua.shadowself.client.Props.v;

/** Що в руках у ярмаркового люду: кульки, ліхтарі, кухлі, вата, ходулі й інструменти. Осі моделі: y донизу, z від обличчя назад. */
final class Gear {
    private static final int[] BALLOONS = {0xE05060, 0xF0B848, 0x40B0A8, 0xA868D8, 0xF090A8, 0x6088E0, 0x80C860};

    private Gear() {
    }

    static void draw(AbyssEcho e, PlayerEntityModel<AbyssEcho> model, Props p, float time) {
        MatrixStack m = p.m;
        switch (e.gear()) {
            case AbyssEcho.BALLOONS, AbyssEcho.BALLOON -> hand(model, m, false, () -> {
                int n = e.gear() == AbyssEcho.BALLOONS ? 7 : 1;
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(-model.leftArm.pitch)); // нитка тягнеться прямо вгору
                for (int i = 0; i < n; i++) {
                    double a = i * 2.4 + e.getId(), r = n == 1 ? 0.06 : 0.16 + 0.3 * (i % 3) * 0.55, sway = 0.09 * MathHelper.sin(time * 0.05f + i * 1.7f);
                    double x = Math.cos(a) * r + sway, y = -1.35 - 0.24 * (i % 3) - 0.1 * (i % 2), z = Math.sin(a) * r + 0.06 * MathHelper.sin(time * 0.043f + i);
                    p.of(Props.PLANK).bar(v(0, 0, 0), v(x, y + 0.24, z), 0.006f, 0.006f, 3, 0xD8D0E8);
                    p.of(Props.LINEN).ball(x, y, z, 0.17, 0.215, 6, 8, BALLOONS[(i + e.getId()) % 7]);
                }
            });
            case AbyssEcho.LAMP -> hand(model, m, e.stance() == AbyssEcho.Pose.HOLD, () -> {
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(-(e.stance() == AbyssEcho.Pose.HOLD ? model.rightArm.pitch : model.leftArm.pitch)));
                p.of(Props.PLANK).bar(v(0, 0.55, 0), v(0, -1.05, -0.1), 0.022f, 0xD8B890);
                p.bar(v(0, -1.05, -0.1), v(0, -1.0, -0.42), 0.014f, 0xD8B890);
                double sway = 0.05 * MathHelper.sin(time * 0.07f + e.getId());
                int c = BALLOONS[(e.getId() * 3) % 7];
                p.glow(true, 0).of(Props.PAPER).ball(sway, -0.74, -0.42, 0.17, 0.22, 6, 10, Props.mix(c, 0xFFF0C8, 0.6f));
                PieceRenderer.spot(p, sway, -0.74, -0.42, 1.7f, 0xFFB45E, 0.55f);
            });
            case AbyssEcho.MUG -> hand(model, m, true, () -> {
                p.of(Props.PLANK).box(-0.07, -0.1, -0.16, 0.07, 0.08, -0.02, 0xE0B080);
                p.of(Props.LINEN).box(-0.065, -0.13, -0.155, 0.065, -0.1, -0.025, 0xFFF4E0);
            });
            case AbyssEcho.CANDY -> hand(model, m, true, () -> {
                p.of(Props.PLANK).bar(v(0, 0.1, -0.06), v(0, -0.22, -0.12), 0.012f, 0xF0E0C0);
                p.of(Props.LINEN).ball(0, -0.36, -0.14, 0.15, 0.16, 6, 9, e.getId() % 2 == 0 ? 0xF4B8D8 : 0xC8B8F8);
                p.ball(0.06, -0.46, -0.12, 0.09, 0.09, 5, 7, e.getId() % 2 == 0 ? 0xFFD0E8 : 0xE0D4FF);
            });
            case AbyssEcho.STILTS -> { // ноги довші за самого
                for (int s = 0; s < 2; s++) {
                    var leg = s == 0 ? model.rightLeg : model.leftLeg;
                    m.push();
                    leg.rotate(m);
                    p.of(Props.PLANK).bar(v(0, 0.35, 0.02), v(0, 2.2, 0.02), 0.045f, 0xE0C090);
                    p.box(-0.1, 0.72, -0.16, 0.1, 0.78, 0.12, 0xE0C090);
                    m.pop();
                }
            }
            case AbyssEcho.POLE -> {
                p.of(Props.PLANK).bar(v(0, -0.35, -0.18), v(0, -1.75, -0.1), 0.035f, 0xE0C090);
            }
            default -> {
            }
        }
        switch (e.stance()) {
            case DRUM -> { // барабан при поясі
                m.push();
                m.translate(0, 0.62, -0.42);
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(18));
                p.of(Props.LINEN).cone(0.22, 0.3, -0.2, 0.3, 12, 0, Props.RUBY, Props.IVORY);
                p.cone(-0.2, 0.3, -0.21, 0, 12, 0, 0xFFF4E0);
                p.of(Props.GILT).cone(-0.14, 0.31, -0.21, 0.31, 12, 0, Props.WHITE);
                p.cone(0.23, 0.31, 0.16, 0.31, 12, 0, Props.WHITE);
                m.pop();
                for (int s = 0; s < 2; s++) hand(model, m, s == 0, () -> p.of(Props.PLANK).bar(v(0, 0.05, 0), v(0, 0.12, -0.42), 0.016f, 0xF0D8B0));
            }
            case LUTE -> {
                m.push();
                m.translate(-0.08, 0.5, -0.3);
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(-24));
                p.of(Props.PLANK).ball(0, 0, 0.02, 0.24, 0.29, 7, 10, 0xE8A868);
                p.box(-0.02, -0.05, -0.23, 0.02, 0.1, -0.2, 0x6A4030);
                p.box(0.06, -0.86, -0.17, 0.14, -0.2, -0.1, 0xB07848);
                p.box(0.03, -1.0, -0.15, 0.17, -0.84, -0.06, 0x8A5838);
                p.of(Props.GILT);
                for (int i = 0; i < 4; i++) p.bar(v(0.075 + i * 0.016, -0.88, -0.185), v(-0.03 + i * 0.02, 0.12, -0.24), 0.004f, 0.004f, 3, Props.WHITE);
                m.pop();
            }
            case PIPE -> p.of(Props.PLANK).bar(v(0, -0.12, -0.27), v(0, 0.22, -0.74), 0.026f, 0.036f, 6, 0xE8C080);
            case JUGGLE -> {
                for (int i = 0; i < 5; i++) { // світні краплі ходять колом над руками
                    float t = (time * 0.034f + i / 5f) % 1, a = t * MathHelper.TAU;
                    double x = 0.42 * Math.cos(a), y = -0.25 - 0.95 * Math.max(0, Math.sin(a)) - 0.1 * Math.sin(a), z = -0.5;
                    PieceRenderer.spot(p, x, y, z, 0.85f, BALLOONS[i % 7], 0.75f);
                    Metal.draw(m, p.buffers, Props.FULL, 1, o -> o.spot(v(x, y, z), 0.2f, 0xFFFFFF, 1));
                }
            }
            default -> {
            }
        }
    }

    /** Осі кисті: нуль у долоні. */
    private static void hand(PlayerEntityModel<AbyssEcho> model, MatrixStack m, boolean right, Runnable what) {
        m.push();
        (right ? model.rightArm : model.leftArm).rotate(m);
        m.translate((right ? -1 : 1) * 0.06, 0.62, -0.02);
        what.run();
        m.pop();
    }
}
