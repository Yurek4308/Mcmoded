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
            float alpha = g.dark * left * left, swell = 0.35f + 0.9f * t;
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> figure(o, g.pose, body, alpha, swell, g.skin.glow(), 0.3f * Math.max(0, 1 - t * 2.2f) * g.dark));
            m.pop();
        }
    }

    /** Силует із брусків: ті самі частини тіла, але з туші. swell - наскільки він розплився, у пікселях. */
    static void figure(Forge.Out o, float[] p, int color, float alpha, float swell, int glow, float light) {
        box(o, Rig.part(p, Moves.HEAD), null, 0, -4, -8, -4, 8, 8, 8, color, alpha, swell, glow, light);
        torso(o, p, color, alpha, swell, glow, light);
        limb(o, p, Moves.RIGHT_ARM, p[Moves.BEND_RIGHT], Moves.UPPER, -3, -2, color, alpha, swell, glow, light);
        limb(o, p, Moves.LEFT_ARM, p[Moves.BEND_LEFT], Moves.UPPER, -1, -2, color, alpha, swell, glow, light);
        limb(o, p, Moves.RIGHT_LEG, p[Moves.KNEE_RIGHT], Moves.THIGH, -2, 0, color, alpha, swell, glow, light);
        limb(o, p, Moves.LEFT_LEG, p[Moves.KNEE_LEFT], Moves.THIGH, -2, 0, color, alpha, swell, glow, light);
    }

    /** Тулуб гнеться дугою, як і справжній: чотири бруски один над одним. */
    private static void torso(Forge.Out o, float[] p, int color, float alpha, float s, int glow, float light) {
        float[] m = Rig.part(p, Moves.BODY), q = new float[3];
        Spine spine = new Spine().set(p[Moves.SPINE], p[Moves.SPINE + 1], p[Moves.SPINE + 2]);
        int rows = 4;
        float[][][] r = new float[rows + 1][4][];
        for (int i = 0; i <= rows; i++) for (int j = 0; j < 4; j++) {
            float x = (4 + s) * (j == 0 || j == 3 ? -1 : 1), z = (2 + s) * (j < 2 ? -1 : 1);
            spine.bend(x, -s + (12 + 2 * s) * i / rows, z, null, q);
            r[i][j] = Rig.at(m, q[0] / 16, q[1] / 16, q[2] / 16);
        }
        for (int i = 0; i < rows; i++) for (int j = 0; j < 4; j++) {
            o.ink(r[i][j], r[i][(j + 1) % 4], r[i + 1][(j + 1) % 4], r[i + 1][j], 0.04f, 0.08f, 0.3f, 0.5f, color, alpha * 0.55f, alpha * 0.55f);
            if (j == 0 && light > 0.02f) o.beam(Forge.lerp(r[i][0], r[i][2], 0.5f), Forge.lerp(r[i + 1][0], r[i + 1][2], 0.5f), 0.035f, glow, light);
        }
    }

    private static void limb(Forge.Out o, float[] p, int part, float bend, float at, float x, float y, int color, float alpha, float swell, int glow, float light) {
        float[] m = Rig.part(p, part);
        box(o, m, null, 0, x, y, -2, 4, at - y, 4, color, alpha, swell, glow, light);
        box(o, Rig.mul(m, Rig.joint(bend, at)), null, 0, x, at, -2, 4, y + 12 - at, 4, color, alpha, swell, glow, light);
    }

    private static final int[][] SIDES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};

    private static void box(Forge.Out o, float[] m, float[] unused, int seed, float x, float y, float z, float w, float h, float d, int color, float alpha, float s, int glow, float light) {
        float[][] v = new float[8][];
        for (int i = 0; i < 8; i++) v[i] = Rig.at(m, (x - s + (i & 1) * (w + 2 * s)) / 16, (y - s + (i >> 1 & 1) * (h + 2 * s)) / 16, (z - s + (i >> 2 & 1) * (d + 2 * s)) / 16);
        for (int[] q : SIDES) o.ink(v[q[0]], v[q[1]], v[q[2]], v[q[3]], 0.04f, 0.08f, 0.3f, 0.5f, color, alpha * 0.55f, alpha * 0.55f);
        if (light > 0.02f) o.beam(Forge.lerp(v[0], v[5], 0.5f), Forge.lerp(v[2], v[7], 0.5f), 0.035f, glow, light);
    }
}
