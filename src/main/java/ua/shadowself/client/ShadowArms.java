package ua.shadowself.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/** Рідкі руки від першого лиця: гребуть у воді й роблять жест кожної навички. */
public class ShadowArms {
    /** true - звичайні руки не потрібні. */
    public static boolean render(float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, ClientPlayerEntity p, int light) {
        float grow = ShadowAnim.get(p.getId(), ShadowData.SWIM, tickDelta);
        float time = p.age + tickDelta;
        if (grow >= 0.02f && (p.isSwimming() || p.getMainHandStack().isEmpty())) {
            float speed = p.isSwimming() ? 0.3f : 0.1f;
            Liquid.draw(matrices, buffers, Math.max(light, 0x900090), time, 1.0f, 1, q -> {
                swim(q, 1, time * speed, grow);
                swim(q, -1, time * speed, grow);
            });
            return true;
        }
        // У медитації руки лежать на колінах, їх не видно
        if (ShadowAnim.get(p.getId(), ShadowData.MEDITATE, tickDelta) > 0.3f) return true;
        return gesture(tickDelta, matrices, buffers, p, light, time);
    }

    private static void swim(Liquid q, int side, float phase, float grow) {
        float open = 0.5f - 0.5f * MathHelper.cos(phase), sink = (1 - grow) * 0.9f;
        arm(q, side, new Vector3f(side * 0.6f, -0.74f - sink, -0.2f), new Vector3f(side * (0.56f + 0.16f * open), -0.42f - sink, -0.62f),
                new Vector3f(side * (0.17f + 0.45f * open), -0.2f - 0.08f * open - sink, -1.12f + 0.2f * open), 1, true);
    }

    // ---- Жести ----

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** true - звичайні руки ховаються. */
    private static boolean gesture(float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, ClientPlayerEntity p, int light, float time) {
        ShadowPose.Act act = ShadowPose.current(p.getId());
        boolean fists = p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.GAUNTLETS;
        boolean armed = !fists && !p.getMainHandStack().isEmpty();
        // Тінь і той, на кому броня, бачать власні пазурі замість людської руки
        float dark = armed ? 0 : fists ? WeaponRenderer.formed(tickDelta) : Math.max(ShadowAnim.get(p.getId(), ShadowData.FORM, tickDelta), ShadowAnim.get(p.getId(), ShadowData.ARMOR, tickDelta));
        boolean both = act != null && switch (act) {
            case RAISE, PULL, GRASP, SLAM, ROAR, CROSS, RUSH, LEAP -> true;
            default -> false;
        };
        boolean one = act == ShadowPose.Act.PUSH || act == ShadowPose.Act.KNEEL;
        if (!both && !one && dark < 0.02f) return false;
        float t = ShadowPose.time(p.getId(), tickDelta), hit = fists ? 0 : p.getHandSwingProgress(tickDelta);
        int main = p.getMainArm() == Arm.RIGHT ? 1 : -1;
        matrices.push();
        // Руки трохи відстають від погляду
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((p.getPitch(tickDelta) - MathHelper.lerp(tickDelta, p.lastRenderPitch, p.renderPitch)) * 0.1f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((p.getYaw(tickDelta) - MathHelper.lerp(tickDelta, p.lastRenderYaw, p.renderYaw)) * 0.1f));
        Liquid.draw(matrices, buffers, Math.max(light, 0x600060), time, 1.0f, 1, q -> {
            for (int side = -1; side <= 1; side += 2) {
                boolean strikes = side == main && act == ShadowPose.Act.JAB_RIGHT || side != main && act == ShadowPose.Act.JAB_LEFT;
                boolean moves = both && !armed || one && side != main || fists && strikes || both && side != main;
                hand(q, moves ? act : null, side, t, dark, fists, side == main ? hit : 0);
            }
        });
        matrices.pop();
        return dark > 0.5f || both && !armed;
    }

    private static void hand(Liquid q, ShadowPose.Act act, int side, float t, float dark, boolean fists, float hit) {
        float in = ease(t * 4), out = 1 - ease((t - 0.7f) / 0.3f), show = act == null ? 0 : in * out;
        if (show < 0.02f && dark < 0.02f) return;
        float breath = 0.012f * MathHelper.sin(q.time * 0.08f + side);
        Vector3f rest = new Vector3f(side * 0.6f, -1.1f, -0.45f).lerp(fists ? new Vector3f(side * 0.4f, -0.4f + breath, -0.92f) : new Vector3f(side * 0.56f, -0.55f + breath, -0.98f), dark), hand = new Vector3f(rest);
        float spread = 1;
        if (act == null) {
            if (hit > 0) { // пазурі розтинають повітря навскоси
                float k = ease(hit * 1.5f), env = MathHelper.sin(hit * MathHelper.PI);
                rest.lerp(new Vector3f(side * (0.75f - 1.15f * k), 0.18f - 0.55f * k, -1.15f), Math.min(1, env * 1.6f));
            }
        } else switch (act) {
            case JAB_RIGHT, JAB_LEFT -> {
                float go = MathHelper.sin(ease(t * 1.5f) * MathHelper.PI);
                hand = new Vector3f(rest).lerp(new Vector3f(side * 0.1f, -0.12f, -1.75f), go);
            }
            case PUSH -> hand = new Vector3f(side * 0.2f, -0.18f, -0.75f - 0.55f * ease((t - 0.12f) * 4));
            case KNEEL -> hand = new Vector3f(side * 0.34f, -0.5f - 0.12f * ease(t * 3), -1.05f);
            case RAISE -> hand = new Vector3f(side * (0.55f - 0.08f * t), -0.55f + 0.65f * ease(t * 2.2f) + 0.02f * MathHelper.sin(t * 50), -1.0f);
            case PULL -> {
                float back = ease((t - 0.42f) / 0.35f);
                hand = new Vector3f(side * (0.24f + 0.2f * back), -0.2f - 0.12f * back, -1.35f + 0.6f * back);
                spread = 1 - 0.75f * back;
            }
            case GRASP -> { // долоні змикаються, наче паща
                float shut = ease((t - 0.35f) / 0.25f);
                hand = new Vector3f(side * (0.62f - 0.5f * shut), -0.12f - 0.06f * shut, -1.12f);
                spread = 1 - 0.5f * shut;
            }
            case SLAM -> {
                float down = ease((t - 0.36f) / 0.2f);
                hand = new Vector3f(side * 0.3f, 0.32f - 0.85f * down, -0.95f);
                spread = 0.25f;
            }
            case ROAR -> hand = new Vector3f(side * (0.3f + 0.55f * ease((t - 0.2f) * 4)), -0.1f + 0.015f * MathHelper.sin(t * 70), -0.95f);
            case CROSS -> hand = new Vector3f(side * (0.55f - 0.72f * ease(t * 4)), -0.22f, -0.85f + 0.04f * side);
            default -> hand = new Vector3f(side * 0.62f, -0.42f, -0.7f - 0.15f * t);
        }
        hand = new Vector3f(rest).lerp(hand, show);
        Vector3f shoulder = new Vector3f(side * 0.75f, -1.0f, -0.05f);
        Vector3f elbow = new Vector3f(shoulder).lerp(hand, 0.5f).add(side * 0.16f, -0.14f, 0.05f);
        arm(q, side, shoulder, elbow, hand, fists ? Math.min(0.12f, spread) : MathHelper.lerp(show, 0.55f, spread), false);
    }

    /** Рука від плеча до розчепірених пальців. spread: 1 - розкрита долоня, 0 - кулак. */
    private static void arm(Liquid q, int side, Vector3f shoulder, Vector3f elbow, Vector3f hand, float spread, boolean web) {
        int n = 12;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), u = 1 - t;
            p[i] = new Vector3f(shoulder).mul(u * u).add(new Vector3f(elbow).mul(2 * u * t)).add(new Vector3f(hand).mul(t * t));
            r[i] = MathHelper.lerp(t, 0.135f, 0.062f) * (1 + 0.1f * MathHelper.sin(t * 9 - q.time * 0.35f + side));
        }
        q.tube(p, r, 10, 0.98f, 0.98f, 0.05f);

        Vector3f dir = new Vector3f(hand).sub(elbow).normalize();
        Vector3f across = dir.cross(new Vector3f(0, 1, 0), new Vector3f());
        if (across.lengthSquared() < 0.01f) across.set(1, 0, 0);
        across.normalize();
        Vector3f above = across.cross(dir, new Vector3f()).normalize();
        // Долоня
        q.tube(new Vector3f[]{new Vector3f(dir).mul(-0.07f).add(hand), new Vector3f(hand), new Vector3f(dir).mul(0.06f).add(hand), new Vector3f(dir).mul(0.12f).add(hand)},
                new float[]{0.055f, 0.082f, 0.08f, 0.01f}, 8, 0.98f, 0.98f, 0.04f);
        float reach = web ? 0.37f : 0.17f + 0.13f * spread;
        if (web) {
            q.sheet(6, 8, 0.6f, 0.6f, 0.04f, (s, t, o) -> point(o, hand, dir, across, above, s * (1 - 0.2f * Math.abs(MathHelper.sin(t * MathHelper.PI * 4))), (t - 0.5f) * 2, q.time, reach, 1), (s, t) -> 0.95f - 0.4f * s);
        }
        for (int f = 0; f < 5; f++) {
            Vector3f[] b = new Vector3f[8];
            float[] br = new float[8];
            for (int i = 0; i < 8; i++) {
                float s = i / 7f;
                b[i] = point(new Vector3f(), hand, dir, across, above, s * (f == 0 || f == 4 ? 0.86f : 1.05f), (f - 2) / 2f, q.time, reach, spread);
                br[i] = 0.03f * (1 - 0.82f * s);
            }
            q.tube(b, br, 7, 0.98f, 0.95f, 0.05f);
        }
    }

    private static Vector3f point(Vector3f o, Vector3f palm, Vector3f dir, Vector3f across, Vector3f above, float s, float side, float time, float reach, float spread) {
        float wide = side * (0.055f + 0.15f * s * (0.25f + 0.75f * spread)), far = s * reach * (1 - 0.16f * side * side) * (0.45f + 0.55f * spread);
        float curl = -0.05f * s * s - 0.22f * (1 - spread) * s * s + 0.02f * MathHelper.sin(time * 0.3f - s * 3 + side) * s;
        return o.set(palm).add(dir.x * far + across.x * wide + above.x * curl, dir.y * far + across.y * wide + above.y * curl, dir.z * far + across.z * wide + above.z * curl);
    }

    /** Власні замахи зброєю: чотири різні удари поспіль замість одного й того самого. */
    public static void swing(MatrixStack m, Arm arm, float swing, int chain, ShadowWeapon weapon) {
        int l = arm == Arm.RIGHT ? 1 : -1;
        float env = MathHelper.sin(Math.min(1, swing) * MathHelper.PI), k = ease(Math.min(1, swing * 1.35f));
        boolean thrust = (weapon == ShadowWeapon.SPEAR || weapon == ShadowWeapon.JAVELIN) && chain < 2 || weapon == ShadowWeapon.DAGGER && chain == 2 || weapon == ShadowWeapon.GAUNTLETS;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(l * 45));
        if (thrust) {
            m.translate(-l * 0.28f * env, 0.16f * env, -0.75f * env);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-62 * env));
        } else if (chain == 2) { // згори вниз
            m.translate(-l * 0.22f * env, 0.42f * env * (1 - k), -0.35f * env);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((38 - 150 * k) * env));
        } else {
            float side = chain == 1 ? -1 : 1, sweep = (0.5f - k) * 2 * side;
            m.translate(l * (0.45f * sweep - 0.3f) * env, 0.1f * env, -0.3f * env);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(l * -62 * side * env));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(l * 62 * sweep * env));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-78 * env));
        }
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(l * -45));
    }
}
