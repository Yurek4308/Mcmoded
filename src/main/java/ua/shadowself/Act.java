package ua.shadowself;

/** Рухи, що не є навичками: дії на праву кнопку, перетікання зброї, пробудження. */
public enum Act {
    PARRY, PARRIED, SOULS, HOOK, HAUL, MARK, JUMP, PUNCH, THROW, BLINK, AWAKEN, ROAR,
    MORPH_DAGGER, MORPH_SWORD, MORPH_GAUNTLETS, MORPH_SPEAR, MORPH_JAVELIN, MORPH_BOW, MORPH_SCYTHE;

    public static Act morph(ShadowWeapon w) {
        return values()[MORPH_DAGGER.ordinal() + w.ordinal()];
    }

    public boolean morph() {
        return ordinal() >= MORPH_DAGGER.ordinal();
    }
}
