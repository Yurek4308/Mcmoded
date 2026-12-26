package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/**
 * Постава зі зброєю між ударами: спокій, напоготові, біг. Чиста математика, тому її можна переглянути й без гри.
 */
final class Poise {
    /** Що зараз відбувається; усе від 0 до 1, кути в радіанах, age - у тіках. */
    static final class Now {
        ShadowWeapon weapon;
        /** guard - щойно бився, calm - зброю тримають у стійці, haste - біжить, fly - летить, run - біжить тінню, legs - ноги вільні від ходи. */
        float guard, calm, haste, fly, run, legs = 1, age;
        /** На скільки градусів зброя зараз прокручена в пальцях. */
        float twirl;
    }

    private Poise() {
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float mix(float k, float a, float b) {
        return a + (b - a) * k;
    }

    /** p - поза після ходи; stance - сюди пишеться {лезо, край, вага} стійки. */
    static void apply(float[] p, float[] stance, Now n) {
        float guard = n.guard, calm = n.calm * (1 - n.fly), haste = n.haste, breath = sin(n.age * 0.09f) * 0.03f;
        ShadowWeapon w = n.weapon;
        Rig.Stance[] stances = w == null ? null : Rig.stances(w);
        if (stances == null) calm = 0;
        if (n.run > 0.01f) { // біг тінню: корпус уперед, руки назад
            float shake = sin(n.age * 0.9f) * 0.06f, armed = w == null ? 1 : 0.45f;
            Moves.arm(p, Moves.RIGHT_ARM, n.run * armed, 1.15f + shake, 0.18f, 0.14f, 0.3f);
            Moves.arm(p, Moves.LEFT_ARM, n.run, 1.15f - shake, -0.18f, -0.14f, 0.3f);
        }
        boolean fists = w == ShadowWeapon.GAUNTLETS;
        float fight = guard * (1 - 0.85f * haste) * (1 - n.fly);
        if (fight > 0.01f) { // щойно билися: ноги ширше, корпус боком, зброя напоготові
            float still = fight * n.legs, bob = sin(n.age * 0.22f);
            Moves.torso(p, p.clone(), fight * (0.45f + 0.55f * n.legs), 0.1f + breath * 0.5f, fists ? 0.2f : 0.3f, 0);
            Moves.angle(p, Moves.RIGHT_LEG, still, FOOT_R, 0.1f, 0.12f);
            Moves.angle(p, Moves.LEFT_LEG, still, FOOT_L, -0.05f, -0.1f);
            // Пружинить на зігнутих колінах
            Moves.plant(p, 24, 1.3f * still + 0.3f * bob * still, still);
            if (fists) { // боксер: кулаки по черзі ледь ходять угору й униз
                Moves.arm(p, Moves.RIGHT_ARM, fight, -1.45f + 0.09f * bob, -0.45f, 0, 1.75f);
                Moves.arm(p, Moves.LEFT_ARM, fight, -1.7f - 0.09f * bob, 0.2f, 0, 1.35f);
            }
        } else if (fists && haste < 0.99f) {
            float k = 0.6f * (1 - haste) * (1 - n.fly);
            Moves.arm(p, Moves.RIGHT_ARM, k, -0.3f + breath, -0.05f, 0.18f, 0.7f);
            Moves.arm(p, Moves.LEFT_ARM, k, -0.3f - breath, 0.05f, -0.18f, 0.7f);
        }
        stance[6] = calm;
        if (calm > 0.01f) {
            // Рука й далі гойдається в такт крокам, лише слабше
            float swing = Moves.clamp(p[Moves.LEFT_LEG + 3] - p[Moves.RIGHT_LEG + 3], -1, 1) * -0.18f * (1 - fight) * (1 - n.legs), wave = 0.035f * sin(n.age * 0.075f + 1);
            Rig.Stance idle = stances[0], ready = stances[1], rush = stances[2];
            float[] arm = new float[3];
            for (int i = 0; i < 3; i++) arm[i] = mix(haste, mix(guard, idle.arm()[i], ready.arm()[i]), rush.arm()[i]);
            Moves.arm(p, Moves.RIGHT_ARM, calm, arm[0] + breath + swing, arm[1] + p[Moves.BODY + 4] * 0.6f, arm[2], mix(haste, mix(guard, w == ShadowWeapon.SCYTHE ? 1.35f : w == ShadowWeapon.SPEAR ? 0.8f : 0.4f, 1.15f), 0.35f));
            if (ready.off() != null) Moves.arm(p, Moves.LEFT_ARM, calm * fight, ready.off()[0] - breath, ready.off()[1], ready.off()[2], 1.1f);
            if (rush.off() != null) Moves.arm(p, Moves.LEFT_ARM, calm * haste, rush.off()[0], rush.off()[1], rush.off()[2], 0.4f);
            // Лезо повертається з пози в позу найкоротшою дугою, а не навпростець крізь кулак
            float[] a = Rig.toward(join(idle), join(ready), guard);
            System.arraycopy(Rig.toward(a, join(rush), haste), 0, stance, 0, 6);
            stance[1] += wave + swing * 0.25f;
            if (n.twirl > 0) { // з нудьги прокручує зброю в пальцях
                float[] axis = {1, 0, 0};
                Rig.turn(stance, 0, axis, n.twirl);
                Rig.turn(stance, 3, axis, n.twirl);
            }
            if (w == ShadowWeapon.SCYTHE || w == ShadowWeapon.SPEAR) { // у бою довгу зброю тримають обома руками
                Rig.Gear g = Rig.gear(w);
                float[] at = Rig.point(Rig.held(p, null, 0, 0, 0, g, stance), w == ShadowWeapon.SCYTHE ? 0 : g.second(), 0);
                Moves.reach(p, Moves.LEFT_ARM, calm * fight, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
            }
        }
        if (n.fly > 0.01f) {
            float wave = sin(n.age * 0.22f) * 0.08f;
            Moves.arm(p, Moves.RIGHT_ARM, n.fly, 0.05f + wave, 0, 0.38f, 0.25f);
            Moves.arm(p, Moves.LEFT_ARM, n.fly, 0.05f - wave, 0, -0.38f, 0.25f);
            Moves.angle(p, Moves.RIGHT_LEG, n.fly, 0.22f + wave * 1.5f, 0, 0.05f);
            Moves.angle(p, Moves.LEFT_LEG, n.fly, 0.12f - wave * 1.5f, 0, -0.05f);
            p[Moves.HEAD + 3] -= 0.55f * n.fly;
        }
    }

    /** Де стоять стопи напоготові: права позаду, ліва попереду. Удари в Moves починаються й закінчуються саме тут. */
    static final float FOOT_R = 0.42f, FOOT_L = -0.46f;

    private static float[] join(Rig.Stance s) {
        return new float[]{s.blade()[0], s.blade()[1], s.blade()[2], s.edge()[0], s.edge()[1], s.edge()[2]};
    }
}
