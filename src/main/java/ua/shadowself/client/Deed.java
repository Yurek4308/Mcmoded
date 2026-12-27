package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/**
 * Рух тіла в одну мить: поза до нього, сам удар, друга рука на держаку, стопи на землі й лезо. Чиста математика без жодної залежності від гри.
 */
final class Deed {
    Moves act, old;
    float oldTick, oldTurn;
    ShadowWeapon weapon;
    /** Поза, з якої починається рух. */
    float[] base;
    /** {лезо, край, вага} стійки й те, куди лезо дивилось, коли почався цей рух; null - як у стійці. */
    float[] stance = new float[7], from;
    /** legs - ноги вільні від ходи, aim - нахил погляду, wings - крила за спиною. */
    float legs = 1, aim, wings;

    private boolean on(float tick) {
        return act != null && tick < act.ticks;
    }

    float legs() {
        return act.whole() ? 1 : legs;
    }

    /** Поза в мить tick, поки хребет ще рівний. */
    float[] raw(float tick) {
        float[] pose = base.clone();
        if (on(tick)) {
            if (old != null && tick < Moves.JOIN) old.apply(pose, base, oldTick, old.weight(oldTick), legs, aim);
            float weight = act.weight(tick);
            act.apply(pose, base, tick, weight, legs(), act.cuts() ? aim : aim * 0.5f);
            second(pose, tick);
            if (!act.tumbles()) { // випад опускає стегна, а коліна тримають стопи на землі
                float[] k = act.sample(tick), body = Rig.body(act, tick, legs());
                float feet = legs() * weight * (1 - Moves.clamp(k[Moves.HOP] * 1.5f, 0, 1));
                Moves.plant(pose, 24 + Math.min(0, body[2]), Rig.sink(k, body[2]) * weight * Math.max(0.35f, legs()), feet, act.lift(tick, Moves.LEG_R), act.lift(tick, Moves.LEG_L));
            }
        }
        Moves.clearOfWings(pose, Moves.RIGHT_ARM, wings);
        Moves.clearOfWings(pose, Moves.LEFT_ARM, wings);
        return pose;
    }

    float[] solve(float tick) {
        float[] pose = raw(tick);
        Spine.settle(pose);
        return pose;
    }

    /** Друга рука лягає на держак там, де він зараз є. */
    void second(float[] pose, float tick) {
        if (!on(tick) || !act.both || weapon == null || weapon == ShadowWeapon.BOW) return;
        float weight = act.weight(tick);
        Rig.Gear g = Rig.gear(weapon);
        float[] at = Rig.point(held(pose, tick), g.second(), 0);
        Moves.reach(pose, Moves.LEFT_ARM, weight, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
    }

    /** {оберт, крок, висота, перевертання, осідання} усього тіла. */
    float[] body(float tick) {
        float[] b = Rig.body(act, tick, legs());
        if (old != null && tick < Moves.JOIN) b[0] += oldTurn * (1 - Moves.ease(Math.min(1, tick / Moves.JOIN)));
        return b;
    }

    /** Де лежало б лезо, якби удару не було: щойно він почався - там, де його застав, а далі в стійці. */
    float[] rest(float tick) {
        if (from == null || !on(tick)) return stance;
        float k = Moves.ease(Moves.clamp((tick - 1) / 5, 0, 1));
        float[] r = new float[7];
        System.arraycopy(Rig.toward(from, stance, k), 0, r, 0, 6);
        r[6] = from[6] + (stance[6] - from[6]) * k;
        return r;
    }

    /** Предмет цілком: від простору моделі до простору предмета. */
    float[] held(float[] pose, float tick) {
        boolean acts = on(tick);
        return Rig.held(pose, acts ? act : null, tick, acts ? act.weight(tick) : 0, aim, Rig.gear(weapon), rest(tick));
    }

    /** Поворот кисті, що кладе лезо туди, куди треба; null - зброя лежить як звичайно. */
    float[] wrist(float[] pose, float tick) {
        boolean acts = on(tick);
        return Rig.wrist(Rig.hand(pose), acts ? act : null, tick, acts ? act.weight(tick) : 0, aim, Rig.gear(weapon), rest(tick));
    }

    /** Куди дивиться лезо зараз, у просторі моделі: звідси почнеться наступний рух. */
    float[] blade(float[] pose, float tick) {
        boolean acts = on(tick);
        float[] want = Rig.want(Rig.hand(pose), acts ? act : null, tick, acts ? act.weight(tick) : 0, aim, Rig.gear(weapon), rest(tick)), r = new float[7];
        if (want == null) return null;
        System.arraycopy(want, 0, r, 0, 6);
        r[6] = 1;
        return r;
    }
}
