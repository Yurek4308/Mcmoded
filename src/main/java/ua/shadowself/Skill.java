package ua.shadowself;

/** Навички: рівень відкриття, ціна в енергії, перезарядка в тіках. */
public enum Skill {
    // Сама тінь
    SCOUT(1, 15, 20), BIND(2, 15, 30), STEP(7, 14, 50), ABSORB(9, 10, 40), GUARD(12, 20, 20),
    // Форма тіні
    FEAR(3, 12, 160), GLOOM(9, 18, 240), DECOY(14, 20, 300), BURST(25, 35, 240),
    // Броня
    SPIKES(5, 14, 80), HARDEN(11, 18, 300), RAM(15, 14, 90), MIRROR(21, 22, 360), WILL(30, 30, 600),
    // Крила
    AIR_DASH(8, 10, 30), DIVE(10, 12, 60), FEATHERS(14, 14, 70), GUST(18, 14, 90), VORTEX(28, 32, 360),
    // Керування тінню
    CLAW(1, 5, 12), SWAP(6, 15, 80), SHADOW_BOOM(8, 18, 100), RETURN(1, 0, 0),
    // Кинджал
    BACKSTAB(1, 12, 40), KNIVES(6, 10, 60), ROT(13, 16, 140), DANCE(21, 30, 300),
    // Меч
    DASH(4, 12, 35), BLADE_WAVE(9, 12, 60), WHIRL(16, 14, 70), SKY_CLEAVE(24, 32, 260),
    // Рукавиці
    SLAM(7, 12, 60), GRAB(12, 12, 70), BARRAGE(19, 16, 110), METEOR(27, 32, 280),
    // Спис
    LUNGE(10, 12, 40), UPPERCUT(15, 12, 70), SPEAR_FOREST(22, 20, 160), DRAGON(30, 30, 260),
    // Метальне копйо
    THROW(13, 8, 20), TRIPLE(18, 14, 60), RAIN(25, 22, 180), THUNDER(33, 34, 280),
    // Лук
    RAPID(16, 12, 60), FAN(21, 14, 80), WEB(28, 18, 160), STARS(36, 34, 300),
    // Коса
    REAP(20, 12, 50), HARVEST(25, 14, 80), SOUL_PULL(31, 18, 160), REAPER(40, 40, 360),
    // Накази зграї
    HUNT(12, 6, 15), VOLLEY(14, 20, 170), FORMATION(12, 0, 6), HOLD(12, 0, 10), RALLY(12, 8, 110),
    // У сідлі
    TRAMPLE(15, 14, 100), STOMP(15, 14, 90), SHADE_LEAP(20, 20, 130), MIRE(26, 16, 200), HURL(32, 26, 220),
    // Ланцюг
    LASSO(18, 14, 90), MILL(23, 18, 170), ANCHOR(29, 20, 280), GALLOWS(35, 32, 320),
    // Тіні босів: відкриваються перемогою, а не рівнем
    SKULLS(1, 40, 900), BREATH(1, 45, 1000), HEARTBEAT(1, 40, 900), CURSE(1, 40, 900), ABYSS(1, 50, 1300),
    // У чужій шкурі
    POWER(6, 16, 110), POUNCE(6, 10, 45), SHIFT(8, 8, 40), GROW(12, 24, 420), BROOD(16, 26, 480),
    // Другий бік навички: та сама кнопка, але присівши
    SEW(10, 14, 16), RELIEF(5, 10, 30), LEND(6, 0, 20), GULP(11, 10, 50),
    // Дива: що тінь уміє зі світом, а не з ворогом
    PUPPET(23, 18, 80), WEATHER(17, 30, 100), SPAN(13, 20, 100), DREAM(10, 12, 60), STILL(38, 0, 2400),
    // Другий бік кроку: взяти в борг у завтрашньої тіні
    LOAN(19, 0, 40);

    public final int level, cost, cooldown;

    Skill(int level, int cost, int cooldown) {
        this.level = level;
        this.cost = cost;
        this.cooldown = cooldown;
    }

    /** Кого треба здолати, щоб мати цю силу; null - досить рівня. */
    public Path trophy() {
        return switch (this) {
            case SKULLS -> Path.WITHER;
            case BREATH -> Path.DRAGON;
            case HEARTBEAT -> Path.WARDEN;
            case CURSE -> Path.GUARDIAN;
            case ABYSS -> Path.LORD;
            default -> null;
        };
    }

    /** Що ця сама кнопка робить, коли присісти; null - те саме. */
    public Skill under() {
        return switch (this) {
            case BIND -> SEW;
            case STEP -> LOAN;
            case SCOUT -> RELIEF;
            case GUARD -> LEND;
            case ABSORB -> GULP;
            default -> null;
        };
    }

    /** З якого рівня тінь повторює за господарем останній прийом цієї зброї; 0 - ніколи. По зброї на рівень від сорок першого. */
    public int twin() {
        return switch (this) {
            case DANCE -> 41;
            case SKY_CLEAVE -> 42;
            case METEOR -> 43;
            case DRAGON -> 44;
            case THUNDER -> 45;
            case STARS -> 46;
            case REAPER -> 47;
            case GALLOWS -> 48;
            default -> 0;
        };
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Набір із пʼяти кнопок. Для зброї пʼята кнопка завжди «Скувати». */
    public enum Set {
        SHADOW(SCOUT, BIND, STEP, ABSORB, GUARD),
        FORM(FEAR, GLOOM, STEP, DECOY, BURST),
        ARMOR(SPIKES, HARDEN, RAM, MIRROR, WILL),
        WINGS(AIR_DASH, DIVE, FEATHERS, GUST, VORTEX),
        PACK(HUNT, VOLLEY, FORMATION, HOLD, RALLY),
        STEED(TRAMPLE, STOMP, SHADE_LEAP, MIRE, HURL),
        BOSSES(SKULLS, BREATH, HEARTBEAT, CURSE, ABYSS),
        BEAST(POWER, POUNCE, SHIFT, GROW, BROOD),
        TRICKS(PUPPET, WEATHER, SPAN, DREAM, STILL),
        /** Свій: п'ять улюблених навичок з будь-яких наборів. Складає його сам гравець, і живе він лише на його екрані. */
        OWN(SCOUT, BIND, STEP, ABSORB, GUARD),
        CONTROL(CLAW, BIND, SWAP, SHADOW_BOOM, RETURN),
        DAGGER(BACKSTAB, KNIVES, ROT, DANCE, BIND),
        SWORD(DASH, BLADE_WAVE, WHIRL, SKY_CLEAVE, BIND),
        GAUNTLETS(SLAM, GRAB, BARRAGE, METEOR, BIND),
        SPEAR(LUNGE, UPPERCUT, SPEAR_FOREST, DRAGON, BIND),
        JAVELIN(THROW, TRIPLE, RAIN, THUNDER, BIND),
        BOW(RAPID, FAN, WEB, STARS, BIND),
        SCYTHE(REAP, HARVEST, SOUL_PULL, REAPER, BIND),
        CHAIN(LASSO, MILL, ANCHOR, GALLOWS, BIND);

        public final Skill[] skills;

        Set(Skill... skills) {
            this.skills = skills;
        }

        public static Set of(ShadowWeapon w) {
            return valueOf(w.name());
        }

        public boolean weapon() {
            return ordinal() > CONTROL.ordinal();
        }

        /** Чи може гравець зараз користуватися цим набором. */
        public boolean available(int flags, int weapon, boolean controlling) {
            return switch (this) {
                case SHADOW -> true;
                case FORM -> (flags & ShadowData.FORM) != 0;
                case ARMOR -> (flags & ShadowData.ARMOR) != 0;
                case WINGS -> (flags & ShadowData.WINGS) != 0;
                case PACK -> (flags & ShadowData.PACK) != 0;
                case BOSSES -> (flags & ShadowData.TROPHY) != 0;
                case BEAST -> (flags & ShadowData.MORPH) != 0;
                case STEED -> (flags & ShadowData.STEED) != 0;
                case TRICKS -> (flags & ShadowData.TRICKS) != 0;
                case OWN -> false;
                case CONTROL -> controlling;
                default -> weapon >= 0 && of(ShadowWeapon.values()[weapon]) == this;
            };
        }
    }
}
