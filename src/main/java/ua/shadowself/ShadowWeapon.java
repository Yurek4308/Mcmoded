package ua.shadowself;

/** Форми зброї: рівень відкриття, шкода, швидкість удару, додаткова дальність. */
public enum ShadowWeapon {
    DAGGER("dagger", 1, 4, 3.0, 0),
    SWORD("sword", 4, 7, 1.7, 0.3),
    GAUNTLETS("gauntlets", 7, 6, 2.4, 0),
    SPEAR("spear", 10, 7, 1.3, 2.0),
    JAVELIN("javelin", 13, 6, 1.2, 1.0),
    BOW("bow", 16, 2, 2.0, 0),
    SCYTHE("scythe", 20, 11, 1.0, 1.0);

    public final String id;
    public final int level;
    public final double damage, speed, reach;

    ShadowWeapon(String id, int level, double damage, double speed, double reach) {
        this.id = id;
        this.level = level;
        this.damage = damage;
        this.speed = speed;
        this.reach = reach;
    }
}
