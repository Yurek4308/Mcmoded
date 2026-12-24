package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/** Руки тіні від першого лиця: кисть справді стискає руків'я, а передпліччя йде від неї вниз, до тіла. Осі - камери. */
final class Grip {
    private static final float SIZE = 0.78f;

    private Grip() {
    }

    /**
     * item - матриця від осей кузні до осей камери, grip і second - де на руків'ї лежать кисті, aid - наскільки прийшла друга рука.
     * side: 1 - головна рука права, -1 - ліва. Матриці вже віддзеркалені для шульги.
     */
    static void hold(Forge.Out out, int stage, Forge.State s, float[] item, float grip, float second, float aid, int side) {
        float[] axis = axis(item, 0), at = Rig.at(item, grip, 0, 0);
        hand(out, stage, s, at, axis, side, 1);
        if (aid <= 0.02f) return;
        float[] far = Rig.at(item, second, 0, 0);
        // Друга рука приходить знизу
        float k = Forge.ease(aid);
        float[] from = {-side * 0.35f, -0.95f, -0.35f};
        hand(out, stage, s, Forge.lerp(from, far, k), axis, -side, 1);
    }

    /** Лук: головна рука тримає його посередині, друга тягне тятиву. */
    static void bow(Forge.Out out, int stage, Forge.State s, float[] item, float pull, int side) {
        float[] axis = axis(item, 0), at = Rig.at(item, 0, Forge.bowAt(0, 0.36f)[1], 0);
        hand(out, stage, s, at, axis, side, 1);
        if (pull <= 0.02f) return;
        float k = Forge.ease(pull * 3), tug = Math.max(0, pull);
        float[] nock = Rig.at(item, 0.01f, Forge.bowAt(0, 0.1f - 0.485f * tug)[1] + 0.03f, 0), from = {-side * 0.4f, -0.9f, -0.35f};
        hand(out, stage, s, Forge.lerp(from, nock, k), axis, -side, 0.72f);
    }

    private static float[] axis(float[] m, int i) {
        float[] a = {m[i], m[4 + i], m[8 + i]};
        Forge.norm(a);
        return a;
    }

    /** Кисть у точці at стискає вісь axis; лікоть - десь унизу за краєм екрана. */
    private static void hand(Forge.Out out, int stage, Forge.State s, float[] at, float[] axis, int side, float big) {
        float size = SIZE * big;
        float[] elbow = {side * 0.62f + at[0] * 0.25f, -1.02f + at[1] * 0.2f, 0.02f + at[2] * 0.2f}, to = Forge.sub(elbow, at);
        Forge.norm(to);
        // Зап'ястя дивиться до ліктя, наскільки дозволяє руків'я
        float[] b = {to[0] + side * 0.12f, to[1] - 0.1f, to[2] + 0.3f};
        float k = b[0] * axis[0] + b[1] * axis[1] + b[2] * axis[2];
        for (int i = 0; i < 3; i++) b[i] -= axis[i] * k;
        Forge.norm(b);
        float[] c = Forge.cross(axis, b);
        if (side < 0) c = new float[]{-c[0], -c[1], -c[2]};
        float[] m = matrix(axis, b, c, at, size);
        Forge.hand(new Placed(out, m), stage, s);
        float[] wrist = {at[0] + b[0] * 0.15f * size, at[1] + b[1] * 0.15f * size, at[2] + b[2] * 0.15f * size}, arm = Forge.sub(elbow, wrist);
        float length = Forge.len(arm);
        Forge.norm(arm);
        float[] y = Forge.cross(c, arm);
        Forge.norm(y);
        float[] z = Forge.cross(arm, y);
        Forge.forearm(new Placed(out, matrix(arm, y, z, wrist, size)), stage, s, length / size);
    }

    private static float[] matrix(float[] x, float[] y, float[] z, float[] at, float size) {
        return new float[]{x[0] * size, y[0] * size, z[0] * size, at[0], x[1] * size, y[1] * size, z[1] * size, at[1], x[2] * size, y[2] * size, z[2] * size, at[2], 0, 0, 0, 1};
    }

    /** Те саме, що й вихід out, але все стоїть у матриці m; ширини масштабуються разом із нею. */
    static final class Placed implements Forge.Out {
        private final Forge.Out to;
        private final float[] m;
        private final float scale;

        Placed(Forge.Out to, float[] m) {
            this.to = to;
            this.m = m;
            this.scale = (float) Math.sqrt(m[0] * m[0] + m[4] * m[4] + m[8] * m[8]);
        }

        private float[] at(float[] v) {
            return Rig.at(m, v[0], v[1], v[2]);
        }

        @Override
        public void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float lit, float vein, int material, float[] uv) {
            if (uv == null) uv = new float[]{a[0], a[1] + a[2], b[0], b[1] + b[2], c[0], c[1] + c[2], d[0], d[1] + d[2]};
            to.face(at(a), at(b), at(c), at(d), ca, cb, cc, cd, lit, vein, material, uv);
        }

        @Override
        public void beam(float[] a, float[] b, float wide, int color, float power) {
            to.beam(at(a), at(b), wide * scale, color, power);
        }

        @Override
        public void spot(float[] a, float size, int color, float power) {
            to.spot(at(a), size * scale, color, power);
        }

        @Override
        public void smoke(float[] a, float[] b, float wideA, float wideB, int color, float alphaA, float alphaB) {
            to.smoke(at(a), at(b), wideA * scale, wideB * scale, color, alphaA, alphaB);
        }

        @Override
        public void ink(float[] a, float[] b, float[] c, float[] d, float u0, float u1, float v0, float v1, int color, float alpha0, float alpha1) {
            to.ink(at(a), at(b), at(c), at(d), u0, u1, v0, v1, color, alpha0, alpha1);
        }
    }
}
