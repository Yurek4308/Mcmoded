package ua.shadowself.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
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

    // ---- Жести: та сама хореографія, що й від третьої особи ----

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** true - звичайні руки ховаються. */
    private static boolean gesture(float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, ClientPlayerEntity p, int light, float time) {
        Moves act = ShadowPose.current(p.getId());
        boolean fists = p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.GAUNTLETS;
        boolean armed = !fists && !p.getMainHandStack().isEmpty(), free = act != null && act.edge == Moves.Edge.FREE;
        // Тінь і той, на кому броня, бачать власні пазурі замість людської руки
        float dark = armed ? 0 : fists ? WeaponRenderer.formed(p.getId(), tickDelta) : Math.max(ShadowAnim.get(p.getId(), ShadowData.FORM, tickDelta), ShadowAnim.get(p.getId(), ShadowData.ARMOR, tickDelta));
        if (!free && dark < 0.02f) return false;
        float tick = ShadowPose.time(p.getId(), tickDelta), hit = p.getHandSwingProgress(tickDelta);
        Moves old = free && tick < Moves.JOIN ? ShadowPose.previous(p.getId()) : null;
        float oldTick = ShadowPose.previousTime(p.getId());
        int main = p.getMainArm() == Arm.RIGHT ? 1 : -1;
        matrices.push();
        // Руки трохи відстають від погляду
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((p.getPitch(tickDelta) - MathHelper.lerp(tickDelta, p.lastRenderPitch, p.renderPitch)) * 0.1f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((p.getYaw(tickDelta) - MathHelper.lerp(tickDelta, p.lastRenderYaw, p.renderYaw)) * 0.1f));
        if (fists) ShadowPose.multiply(matrices, ShadowFeel.matrix(p, main, tickDelta));
        if (fists) fists(tickDelta, matrices, buffers, p, light, act, tick, old, oldTick, main, dark, time);
        else Liquid.draw(matrices, buffers, Math.max(light, 0x600060), time, 1.0f, 1, q -> {
            for (int side = -1; side <= 1; side += 2) {
                boolean strong = side == main;
                // Рука, що тримає зброю, малюється разом із нею
                if (armed && (strong || ShadowPose.busy(p, tickDelta))) continue;
                float breath = 0.012f * MathHelper.sin(q.time * 0.08f + side);
                Vector3f at = new Vector3f(side * 0.6f, -1.15f, -0.4f).lerp(new Vector3f(side * 0.58f, -0.44f + breath, -1.06f), dark);
                float spread = 0.75f, show = dark, calm = 1;
                if (old != null && old.edge == Moves.Edge.FREE) at.lerp(hand(old, oldTick, strong, main, side), old.weight(oldTick));
                if (free) {
                    float k = act.weight(tick);
                    at.lerp(hand(act, tick, strong, main, side), k);
                    spread = MathHelper.lerp(k, spread, palm(act, tick));
                    show = Math.max(show, k);
                    calm = 1 - k;
                } else if (strong && hit > 0) { // пазурі розтинають повітря навскоси
                    float k = ease(hit * 1.5f);
                    at.lerp(new Vector3f(side * (0.75f - 1.15f * k), 0.18f - 0.55f * k, -1.15f), Math.min(1, MathHelper.sin(hit * MathHelper.PI) * 1.6f));
                }
                if (show < 0.02f) continue;
                Vector3f shoulder = new Vector3f(side * 0.78f, -1.05f, 0);
                Vector3f elbow = new Vector3f(shoulder).lerp(at, 0.5f).add(side * 0.16f, -0.16f, 0.05f).lerp(new Vector3f(at).add(side * 0.1f, -0.42f, 0.16f), 0.75f * calm);
                arm(q, side, shoulder, elbow, at, spread, false);
            }
        });
        if (fists && free && act.cutTo < 9) for (int side = -1; side <= 1; side += 2) {
            boolean strong = side == main;
            if (act != Moves.SLAM && strong == (act == Moves.FIST_2)) continue;
            float from = Math.max(act.cutFrom, tick - 2.4f), to = Math.min(tick, act.cutTo);
            if (to - from < 0.05f) continue;
            float[][] path = new float[16][];
            float[] fresh = new float[16];
            for (int i = 0; i < 16; i++) {
                float k = MathHelper.lerp(i / 15f, from, to);
                Vector3f at = hand(act, k, strong, main, side);
                path[i] = new float[]{at.x, at.y, at.z};
                fresh[i] = 1 - (tick - k) / 2.4f;
            }
            Metal.draw(matrices, buffers, light, 1, o -> BladeTrail.comet(o, time, Forge.skin(ShadowWeaponItem.stage(p.getMainHandStack())), 1, path, fresh, act == Moves.PUNCH ? 0.16f : 0.11f));
        }
        matrices.pop();
        return dark > 0.5f || free && !armed;
    }

    private static Vector3f hand(Moves act, float tick, boolean strong, int main, int side) {
        float[] f = Eyes.fist(act, tick, strong, side);
        if (f != null) return new Vector3f(f[0], f[1], f[2]);
        float[] d = act.gesture(tick, !strong);
        // Рука, що йде вгору чи назад, не лізе в саме око
        return new Vector3f(side * 0.24f + d[0] * main * 0.74f, -0.3f + d[1] * 0.5f, -0.84f + d[2] * (d[2] < 0 ? 0.42f : 0.7f));
    }

    /** Наскільки розкрита долоня. */
    private static float palm(Moves act, float tick) {
        return switch (act) {
            case SLAM, FIST_1, FIST_2, FIST_3, PUNCH, CHARGE -> 0.1f;
            case CROSS -> 0.35f;
            case GRASP -> 1 - 0.8f * ease((tick - 5.6f) / 1.8f);
            case PULL -> 1 - 0.85f * ease((tick - 3.6f) / 1.6f);
            default -> 1;
        };
    }

    /** Рукавиці від першого лиця: кулаки напоготові, замах відводить правий до плеча, удар кидає його вперед. */
    private static void fists(float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, ClientPlayerEntity p, int light, Moves act, float tick, Moves old, float oldTick, int main, float grow, float time) {
        ItemStack stack = p.getMainHandStack();
        boolean free = act != null && act.edge == Moves.Edge.FREE;
        float charge = p.isUsingItem() ? Math.min(1, (p.getItemUseTime() + tickDelta) / ShadowWeaponItem.CHARGE) : 0, back = ease(charge * 4);
        for (int side = -1; side <= 1; side += 2) {
            boolean strong = side == main;
            Vector3f at = new Vector3f(side * 0.6f, -1.15f, -0.5f).lerp(new Vector3f(side * 0.42f, -0.3f + 0.012f * MathHelper.sin(time * 0.08f + side), -0.95f), Math.min(1, grow * 1.6f));
            if (charge > 0) { // правий кулак тремтить від сили, лівий прикриває
                float shake = 0.008f * charge * MathHelper.sin(time * 3.7f + side);
                at.lerp(strong ? new Vector3f(side * 0.5f, -0.24f + shake, -0.66f + 0.05f * charge) : new Vector3f(side * 0.3f, -0.26f, -1.08f), back);
            } else {
                if (old != null && old.edge == Moves.Edge.FREE && old != Moves.CHARGE) at.lerp(hand(old, oldTick, strong, main, side), old.weight(oldTick));
                if (free) at.lerp(hand(act, tick, strong, main, side), act.weight(tick));
            }
            matrices.push();
            ShadowPose.multiply(matrices, Steel.hand(new float[]{at.x, at.y, at.z}, new float[]{side * 0.62f, -1, -0.45f}, side, 0.72f));
            Metal.gauntlet(ShadowWeaponItem.stage(stack), strong ? WeaponRenderer.state(p, stack, ShadowWeapon.GAUNTLETS, tickDelta, Math.max(0.05f, grow), matrices) : resting(WeaponRenderer.state(p, stack, ShadowWeapon.GAUNTLETS, tickDelta, Math.max(0.05f, grow), matrices)), true, false, matrices, buffers, light);
            matrices.pop();
        }
        ShadowPose.views++;
    }

    /** Накопичує лише той кулак, що битиме. */
    private static Forge.State resting(Forge.State s) {
        return new Forge.State(s.time(), s.grow(), s.spread(), 0, 0, s.gazeA(), s.gazeB(), s.lids(), s.rank(), s.rich(), s.drift());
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
}
