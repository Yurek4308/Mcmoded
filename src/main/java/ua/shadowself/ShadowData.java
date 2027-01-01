package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Прокачка гравця. Усі числа балансу зібрані тут, щоб їх було легко міняти. */
public class ShadowData {
    public static final int MAX_LEVEL = 50;

    // Стани, які бачать і сервер, і клієнт
    public static final int FORM = 1, ARMOR = 2, WINGS = 4, MEDITATE = 8, SHIELD = 16, SWIM = 32, SWIM_READY = 64, PUDDLE = 128, TAMED = 256, RESTLESS = 512,
            /** Пози руху: підкат, лежачи, біг стіною ліворуч і праворуч. Не зберігаються. */
            LOW = 1024, PRONE = 2048, WALL_LEFT = 4096, WALL_RIGHT = 8192,
            /** Є зграя охоронців; сидить на власному скакуні. */
            PACK = 16384, STEED = 32768,
            /** Має бодай одну тінь боса. */
            TROPHY = 65536,
            /** Тіло впало, а гравець на хвилину сам став тінню: {@link Carry}. */
            SPIRIT = 131072,
            /** Ходить у картині: тіла біля стіни немає. */
            INSIDE = 262144,
            /** Танцює разом із тінню. */
            DANCE = 524288,
            /** У чужій шкурі: ким саме, знає {@link Morph}. */
            MORPH = 1048576,
            /** Тінь позичено до світанку: {@link Lent}. */
            LENT = 2097152,
            /** Доросла до «Див»: окремий набір на клавіші набору. */
            TRICKS = 4194304,
            /** Очі тіні ввімкнено; і чи вони саме зараз розплющені, бо довкола темно: {@link Sight}. */
            SIGHT = 8388608, SEES = 16777216;
    /** Прапорці, що не є увімкненими здібностями. */
    private static final int PASSIVE = SWIM_READY | TAMED | RESTLESS | 1024 | 2048 | 4096 | 8192 | 16384 | 32768 | 65536 | 131072 | INSIDE | DANCE | LENT | TRICKS | SIGHT | SEES;

    // На якому рівні що відкривається (зброя - у ShadowWeapon)
    public static final int LV_BIND = 2, LV_FORM = 3, LV_SWIM = 4, LV_ARMOR = 5, LV_WINGS = 8, LV_GUARD = 12, LV_SHIELD = 22, LV_POCKET = 5, LV_STEED = 15, LV_SIGHT = 4;
    /** На цьому рівні тінь повстає, і далі без перемоги над нею не піднятися. */
    public static final int LV_REBEL = 25;
    /** Зброя росте разом із тінню: спершу чорне вістря, тут прокидається хижак, а тут вона розпадається на вільні уламки. */
    public static final int LV_PREDATOR = 20, LV_SHARDS = 40;
    /** Відколи вночі відкриваються розломи. */
    public static final int LV_RIFT = 5;
    /** Глибокі розломи, з яких випадають серця, і рівень, вище за який пускає лише перемога над Володарем. */
    public static final int LV_DEEP = 40, LV_LORD = 49;
    /** Дива; очі тіні бачать живе крізь стіни; друга погода в кишені; завтра позичає довше; друга лялька на нитках. */
    public static final int LV_TRICKS = 10, LV_WARM = 19, LV_SKY = 34, LV_LOAN = 37, LV_DOLLS = 39;
    public static final int MAX_RANK = 3;

    public static final Codec<ShadowData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(d -> d.level),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(d -> d.xp),
            Codec.FLOAT.optionalFieldOf("energy", 100f).forGetter(d -> d.energy),
            Codec.FLOAT.optionalFieldOf("size", 1f).forGetter(d -> d.size),
            Codec.INT.optionalFieldOf("last_weapon", 0).forGetter(d -> d.lastWeapon),
            Codec.BOOL.optionalFieldOf("greeted", false).forGetter(d -> d.greeted),
            Codec.BOOL.optionalFieldOf("swim", true).forGetter(d -> d.swim),
            Codec.BOOL.optionalFieldOf("tamed", false).forGetter(d -> d.tamed),
            Codec.STRING.optionalFieldOf("absorbed", "").forGetter(d -> d.absorbed),
            Codec.STRING.optionalFieldOf("absorbed_from", "").forGetter(d -> d.absorbedFrom),
            Codec.INT.optionalFieldOf("charges", 0).forGetter(d -> d.charges),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("pocket", List.of()).forGetter(d -> List.copyOf(d.pocket.getHeldStacks())),
            Codec.INT.optionalFieldOf("combos", 0).forGetter(d -> d.combos),
            Codec.INT.optionalFieldOf("awakened", 0).forGetter(d -> d.awakened),
            Codec.LONG.optionalFieldOf("rift_day", -1L).forGetter(d -> d.riftDay),
            Codec.INT.optionalFieldOf("rifts", 0).forGetter(d -> d.rifts)
    ).apply(i, ShadowData::new));

    private static AttachmentType<ShadowData> type;

    // Зберігається
    public int level = 1;
    public int xp;
    public float energy = 100;
    /** Рух (Agile): коли почався останній, доки не вразити, чи вже ухилився, доки гаситься падіння, коли змінилась поза. */
    public long movedAt = -100, dodgeUntil = -1, tumbleUntil = -1, poseAt, strikeAt = -100, plungedAt = -100;
    public boolean dodged, plunging;
    double plungeY;
    public int strike;
    public float size = 1;
    public int lastWeapon;
    public boolean greeted;
    /** Чи перетворювати руки й ноги у воді. */
    public boolean swim = true;

    /** Власну тінь переможено, вона підкорилась. */
    public boolean tamed;
    public String absorbed = "", absorbedFrom = "";
    public int charges;
    /** Відкриті комбо, по біту на кожне. */
    public int combos;
    /** Ранги пробудження зброї, по два біти на кожен вид; з 16-го біта - про яку вже підказано, на що вона здатна; з 24-го - стрій зграї; 26 і 27 - чи вже підказано про зграю й скакуна. */
    public int awakened;
    /** День останнього розлому й скільки їх уже закрито. */
    public long riftDay = -1;
    public int rifts;
    public final SimpleInventory pocket = new SimpleInventory(54);
    /** Пройдені кроки шляху; зберігає їх сама гра як досягнення. */
    public long path;
    /** Кроки від шістдесят четвертого й далі. */
    public long path2;
    public long path3;
    public long path4;

    // Живе лише до виходу зі світу
    public int flags;
    public int weapon = -1;
    public int sentFlags = -1;
    public int sentLevel = -1;
    public int surface, sentSurface;
    public long blockedAt = -1000;
    public long flapAt = -1000;
    public final long[] readyAt = new long[Skill.values().length];
    public Skill lastSkill;
    public long lastSkillAt = -1000, comboUntil;
    /** Удари звичайної серії: кожен четвертий завершальний. */
    public int hits;
    public long lastHitAt = -1000;
    /** Коли востаннє злітали ікла третього покоління. */
    public long flockAt = -1000;
    /** Наскільки гравець зсувається за тік, згладжено: сервер сам цього не знає. */
    public Vec3d drift = Vec3d.ZERO, wasAt;
    /** Скільки перевірок поспіль він на кризі. */
    int onIce;
    /** Дуга удару: коли був останній замах і кого вже дістав прямий удар. */
    public long arcAt = -1000, directAt = -1000, swungAt = -1000;
    /** Останній удар із руху вже долетів. */
    public boolean landed = true;
    public LivingEntity direct;
    /** Права кнопка: коли тиснули востаннє, до якого часу діє парирування й відповідь після нього. */
    public long pressedAt = -1000, parryUntil = -1000, riposteUntil = -1000;
    /** Душі, зібрані косою. */
    public int souls;
    /** Мітка кинджала: на кому або де. */
    public LivingEntity marked;
    public Vec3d markPos;
    public net.minecraft.world.World markWorld;
    public long markUntil = -1000;
    public boolean markReused;
    /** Метальне копйо, до якого можна перенестись. */
    public ShadowBolt stuck;
    /** Зброя, що була в руці перед цією, і мить останнього перетікання. */
    public int other = -1;
    public long morphAt = -1000;
    public RiftEntity rift;
    public long mirrorUntil;
    public double slamRadius;
    public float slamDamage;
    public int slamTicks;
    public boolean slamAirborne;
    Mastery.Cast slamCast;
    public RebelShadow boss;
    /** Володар розломів, поки з ним бʼються. */
    public RiftLord lord;
    public Vec3d meditatePos = Vec3d.ZERO;
    public ShadowEntity controlled;
    public final List<ShadowEntity> shadows = new ArrayList<>();
    public final Pack pack = new Pack();
    public ShadowSteed steed;

    public ShadowData() {
    }

    private ShadowData(int level, int xp, float energy, float size, int lastWeapon, boolean greeted, boolean swim,
                       boolean tamed, String absorbed, String absorbedFrom, int charges, List<ItemStack> pocket, int combos, int awakened, long riftDay, int rifts) {
        this.level = MathHelper.clamp(level, 1, MAX_LEVEL);
        this.xp = xp;
        this.energy = energy;
        this.size = size;
        this.lastWeapon = MathHelper.clamp(lastWeapon, 0, ShadowWeapon.values().length - 1);
        this.greeted = greeted;
        this.swim = swim;
        this.tamed = tamed || level > LV_REBEL; // хто вже прокачався в старій версії, тому бій не потрібен
        this.absorbed = absorbed;
        this.absorbedFrom = absorbedFrom;
        this.charges = charges;
        this.combos = combos;
        this.awakened = awakened;
        this.riftDay = riftDay;
        this.rifts = rifts;
        for (int i = 0; i < Math.min(54, pocket.size()); i++) this.pocket.setStack(i, pocket.get(i));
    }

    public static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("data"),
                b -> b.initializer(ShadowData::new).persistent(CODEC).copyOnDeath());
    }

    public static ShadowData get(PlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    /** Чи увімкнено щось, крім пасивного плавання. */
    public boolean active() {
        return (flags & ~PASSIVE) != 0;
    }

    /** Прапорці без створення даних: безпечно, навіть поки гравець ще завантажується. */
    public static int flagsOf(PlayerEntity p) {
        ShadowData d = p.getAttached(type);
        return d == null ? 0 : d.flags;
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    public void set(int flag, boolean on) {
        flags = on ? flags | flag : flags & ~flag;
    }

    // ---- Баланс ----

    /** На максимальному рівні енергія і кількість тіней без ліміту. */
    public boolean infinite() {
        return level >= MAX_LEVEL;
    }

    public static int xpNeeded(int level) {
        return 30 + level * 12;
    }

    public static float maxEnergy(int level) {
        return 100 + (level - 1) * 10;
    }

    public float maxEnergy() {
        return maxEnergy(level);
    }

    /** Відновлення за тік (20 тіків = 1 секунда). У темряві x3, у медитації ще x2.5. */
    /** Дар Вереса: тінь відпочиває швидше. Рахується щотіка, не зберігається. */
    public float gift = 1;

    public float regen(boolean dark) {
        float r = 0.07f + level * 0.01f;
        if (dark) r *= 3f;
        if (has(MEDITATE)) r *= 2.5f;
        if (tamed) r *= 1.5f;
        return r * gift;
    }

    /** Чим вищий рівень, тим дешевші здібності. */
    public float cost(float base) {
        return base * (1 - level * 0.012f);
    }

    public boolean canSpend(float base) {
        return infinite() || energy >= cost(base);
    }

    public int pocketRows() {
        return MathHelper.clamp(1 + (level - LV_POCKET) / 8, 1, 6);
    }

    public boolean dueling() {
        return lord != null && !lord.isRemoved() && lord.isAlive();
    }

    public boolean fighting() {
        return boss != null && !boss.isRemoved() && boss.isAlive();
    }

    /** Покоління зброї: 0 - вістря, 1 - хижак, 2 - гнів. */
    public static int stage(int level) {
        return level >= LV_SHARDS ? 2 : level >= LV_PREDATOR ? 1 : 0;
    }

    public static int rank(int awakened, ShadowWeapon w) {
        return awakened >> w.ordinal() * 2 & 3;
    }

    public int rank(ShadowWeapon w) {
        return rank(awakened, w);
    }

    /** Біт, де записано, що про цю зброю вже підказано; 23-й зайнятий підказкою про рухи. */
    static int hint(ShadowWeapon w) {
        return 1 << (w.ordinal() < 7 ? 16 + w.ordinal() : 21 + w.ordinal());
    }

    boolean hinted(ShadowWeapon w) {
        return (awakened & hint(w)) != 0;
    }

    /** Скільки ядер треба на наступний ранг. */
    public static int coresFor(int rank) {
        return rank == 0 ? 1 : rank == 1 ? 3 : 6;
    }

    /** Наступне приземлення вдарить по землі. */
    public void armSlam(double radius, float damage) {
        slamRadius = radius;
        slamCast = Mastery.now;
        slamDamage = damage;
        slamTicks = 0;
        slamAirborne = false;
    }

    public boolean spend(float base) {
        if (infinite()) return true;
        float c = cost(base);
        if (energy < c) return false;
        energy -= c;
        return true;
    }

    public int maxShadows() {
        return infinite() ? Integer.MAX_VALUE : 1 + level / 5 + (tamed ? 2 : 0);
    }

    public double scoutRange() {
        return 16 + level * 2;
    }

    public int scoutLife() {
        return 200 + level * 12;
    }

    public int scanRadius() {
        return 5 + level / 8;
    }

    public double shadowSpeed() {
        return 0.35 + level * 0.012;
    }

    public int armorTier() {
        return Math.min(6, 1 + level / 10);
    }

    public float minSize() {
        return Math.max(0.15f, 0.8f - level * 0.015f);
    }

    public float maxSize() {
        return 1.2f + level * 0.056f;
    }
}
