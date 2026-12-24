package ua.shadowself;

/** Форми зброї: рівень відкриття, шкода, швидкість удару, додаткова дальність і те, як вона відсікає кінцівки. */
public enum ShadowWeapon {
    DAGGER("dagger", 1, 4, 3.0, 0, 0.06, 0.3, 0.3),
    SWORD("sword", 4, 7, 1.7, 0.3, 0.14, 0.35, 0.42),
    GAUNTLETS("gauntlets", 7, 6, 2.4, 0, 0.08, 0.15, 0.2),
    SPEAR("spear", 10, 7, 1.3, 2.0, 0.07, 0.55, 0.15),
    JAVELIN("javelin", 13, 6, 1.2, 1.0, 0.08, 0.5, 0.15),
    BOW("bow", 16, 2, 2.0, 0, 0.05, 0.35, 0.15),
    SCYTHE("scythe", 20, 11, 1.0, 1.0, 0.22, 0.6, 0.6);

    public final String id;
    public final int level;
    public final double damage, speed, reach;
    /** Шанс відсікти кінцівку з одного влучання, частка ніг проти рук і частка голів серед смертельних ударів. */
    public final double sever, legs, heads;

    ShadowWeapon(String id, int level, double damage, double speed, double reach, double sever, double legs, double heads) {
        this.id = id;
        this.level = level;
        this.damage = damage;
        this.speed = speed;
        this.reach = reach;
        this.sever = sever;
        this.legs = legs;
        this.heads = heads;
    }
}
