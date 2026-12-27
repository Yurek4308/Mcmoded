package ua.shadowself.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

/** Привиди руху: у ривку й перекаті тіло лишає позаду власні темні відбитки, що тануть один за одним. */
final class Ghosts {
    private static final int LASTS = 9;

    private record Ghost(Vec3d at, float[] pose, float[] model, Forge.Skin skin, int born, float dark) {
    }

    private static final List<Ghost> LIST = new ArrayList<>();
    private static int clock;

    private Ghosts() {
    }

    static void clear() {
        LIST.clear();
    }

    static void tick() {
        clock++;
        LIST.removeIf(g -> clock - g.born > LASTS);
    }

    /** pose і model - скелет і матриця його моделі відносно ніг. */
    static void add(LivingEntity e, float[] pose, float[] model, Forge.Skin skin, float dark) {
        if (LIST.size() < 90) LIST.add(new Ghost(e.getPos(), pose, model, skin, clock, dark));
    }

    static void render(MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float delta) {
        for (Ghost g : LIST) {
            float t = (clock - g.born + delta) / LASTS, left = 1 - t;
            if (left <= 0 || t < 0.06f || g.at.add(0, 1, 0).squaredDistanceTo(cam) < 3.2) continue; // з власних очей свій відбиток лише заважав би
            m.push();
            m.translate(g.at.x - cam.x, g.at.y - cam.y, g.at.z - cam.z);
            ShadowPose.multiply(m, g.model);
            int body = Forge.blend(Forge.BLACK, g.skin.glow(), 0.05f + 0.16f * t); // темна туш, що до кінця ледь тепліє
            float alpha = 0.72f * g.dark * left * (0.35f + 0.65f * left), swell = 0.35f + 0.9f * t;
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> figure(o, g.pose, body, alpha, swell, g.skin.glow(), 0.3f * Math.max(0, 1 - t * 2.2f) * g.dark));
            m.pop();
        }
    }

    /**
     * Постать, намальована м'якою тушшю: клубок за клубком уздовж кожної кістки. З часом клубки ширшають, розпливаються й тягнуться вгору,
     * тому відбиток не просто гасне, а розходиться, мов дим. swell - наскільки він розплився, у пікселях.
     */
    static void figure(Forge.Out o, float[] p, int color, float alpha, float swell, int glow, float light) {
        float s = swell / 16, away = Math.max(0, swell - 0.35f) / 0.9f;
        float[] body = Rig.part(p, Moves.BODY), q = new float[3], before = null;
        Spine spine = new Spine().set(p[Moves.SPINE], p[Moves.SPINE + 1], p[Moves.SPINE + 2]);
        float[] skull = Rig.part(p, Moves.HEAD);
        puff(o, Rig.at(skull, 0, -0.27f, 0), 0.78f + s, color, alpha, away, 0);
        puff(o, Rig.at(skull, 0, -0.22f, 0), 0.6f + s, color, alpha, away, 0);
        for (int i = 0; i < 5; i++) {
            spine.bend(0, 1.2f + 10 * i / 4f, 0, null, q);
            float[] at = puff(o, Rig.at(body, q[0] / 16, q[1] / 16, q[2] / 16), 0.66f - 0.025f * i + s, color, alpha, away, i + 1);
            if (before != null && light > 0.02f) o.beam(before, at, 0.03f, glow, light);
            before = at;
        }
        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? -1 : 1;
            int arm = side == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM, leg = side == 0 ? Moves.RIGHT_LEG : Moves.LEFT_LEG;
            limb(o, Rig.part(p, arm), Rig.fore(p, arm), x / 16, 0, Moves.UPPER / 16, 0.6f, color, alpha, s, away, 6 + side * 8, glow, light);
            limb(o, Rig.part(p, leg), Rig.shin(p, leg), 0, 0.06f, Moves.THIGH / 16, 0.7f, color, alpha, s, away, 22 + side * 8, glow, light);
        }
    }

    /** Кінцівка - низка клубків, що дрібнішають до кінця. */
    private static void limb(Forge.Out o, float[] near, float[] far, float x, float from, float joint, float to, int color, float alpha, float s, float away, int seed, int glow, float light) {
        float[] before = null;
        for (int i = 0; i < 6; i++) {
            float y = from + (to - from) * i / 5;
            float[] at = puff(o, Rig.at(y < joint ? near : far, x, y, 0), 0.44f - 0.03f * i + s * (1 + 0.1f * i), color, alpha * (1 - 0.07f * i), away, seed + i);
            if (before != null && light > 0.02f && i > 1) o.beam(before, at, 0.024f, glow, light * 0.8f);
            before = at;
        }
    }

    private static float[] puff(Forge.Out o, float[] at, float size, int color, float alpha, float away, int seed) {
        float[] to = drift(at, away, seed);
        o.smoke(to, to, size, size, color, alpha, alpha);
        return to;
    }

    /** Дим сам знаходить дорогу: кожна точка відпливає у свій бік і трохи вгору (вісь y моделі - донизу). */
    private static float[] drift(float[] at, float k, int seed) {
        float w = seed * 2.39f, d = 0.2f * k;
        return new float[]{at[0] + d * (float) Math.sin(w + k * 1.7f), at[1] - 0.24f * k * k + 0.6f * d * (float) Math.sin(w * 1.7f + k), at[2] + d * (float) Math.cos(w * 1.3f + k * 1.4f)};
    }
}
