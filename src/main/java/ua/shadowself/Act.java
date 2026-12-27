package ua.shadowself;

/** Рухи, що не є навичками: дії на праву кнопку, перетікання зброї, пробудження. */
public enum Act {
    PARRY, PARRIED, SOULS, HOOK, HAUL, MARK, JUMP, PUNCH, THROW, BLINK, AWAKEN, ROAR, CHAIN_CAST, CHAIN_HAUL, CHAIN_MILL, CHAIN_SWEEP, CHAIN_BACK, CHAIN_SLAM, CHAIN_ROUND,
    // Рух: порядок той самий, що й у Agile
    ROLL_FORWARD, ROLL_BACK, ROLL_LEFT, ROLL_RIGHT, DASH, DASH_BACK, DASH_LEFT, DASH_RIGHT, KIP, WALL_JUMP,
    // Удари з руху
    HIT_JUMP, HIT_FALL, HIT_CROUCH, HIT_PRONE, HIT_RUN, HIT_ROLL, HIT_SLIDE, HIT_DASH,
    MORPH_DAGGER, MORPH_SWORD, MORPH_GAUNTLETS, MORPH_SPEAR, MORPH_JAVELIN, MORPH_BOW, MORPH_SCYTHE, MORPH_CHAIN;

    public static Act morph(ShadowWeapon w) {
        return values()[MORPH_DAGGER.ordinal() + w.ordinal()];
    }

    /** Перекат, ривок чи стрибок від стіни: власний гравець уже показав його сам. */
    public boolean moves() {
        return ordinal() >= ROLL_FORWARD.ordinal() && ordinal() <= HIT_DASH.ordinal();
    }

    /** Удар із руху. */
    public boolean strikes() {
        return ordinal() >= HIT_JUMP.ordinal() && ordinal() <= HIT_DASH.ordinal();
    }

    public boolean morph() {
        return ordinal() >= MORPH_DAGGER.ordinal();
    }
}
