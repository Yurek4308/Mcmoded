package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Прокачка гравця. Усі числа балансу зібрані тут, щоб їх було легко міняти. */
public class ShadowData {
    public static final int MAX_LEVEL = 50;

    // Стани, які бачать і сервер, і клієнт
    public static final int FORM = 1, ARMOR = 2, WINGS = 4, MEDITATE = 8, SHIELD = 16, SWIM = 32, SWIM_READY = 64;

    // На якому рівні що відкривається (зброя - у ShadowWeapon)
    public static final int LV_BIND = 2, LV_FORM = 3, LV_SWIM = 4, LV_ARMOR = 5, LV_WINGS = 8, LV_GUARD = 12, LV_SHIELD = 22;

    public static final Codec<ShadowData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(d -> d.level),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(d -> d.xp),
            Codec.FLOAT.optionalFieldOf("energy", 100f).forGetter(d -> d.energy),
            Codec.FLOAT.optionalFieldOf("size", 1f).forGetter(d -> d.size),
            Codec.INT.optionalFieldOf("last_weapon", 0).forGetter(d -> d.lastWeapon),
            Codec.BOOL.optionalFieldOf("greeted", false).forGetter(d -> d.greeted),
            Codec.BOOL.optionalFieldOf("swim", true).forGetter(d -> d.swim)
    ).apply(i, ShadowData::new));

    private static AttachmentType<ShadowData> type;

    // Зберігається
    public int level = 1;
    public int xp;
    public float energy = 100;
    public float size = 1;
    public int lastWeapon;
    public boolean greeted;
    /** Чи перетворювати руки й ноги у воді. */
    public boolean swim = true;

    // Живе лише до виходу зі світу
    public int flags;
    public int weapon = -1;
    public int sentFlags = -1;
    public int sentLevel = -1;
    public long blockedAt = -1000;
    public long flapAt = -1000;
    public Vec3d meditatePos = Vec3d.ZERO;
    public ShadowEntity controlled;
    public final List<ShadowEntity> shadows = new ArrayList<>();

    public ShadowData() {
    }

    private ShadowData(int level, int xp, float energy, float size, int lastWeapon, boolean greeted, boolean swim) {
        this.level = MathHelper.clamp(level, 1, MAX_LEVEL);
        this.xp = xp;
        this.energy = energy;
        this.size = size;
        this.lastWeapon = MathHelper.clamp(lastWeapon, 0, ShadowWeapon.values().length - 1);
        this.greeted = greeted;
        this.swim = swim;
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
        return (flags & ~SWIM_READY) != 0;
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
    public float regen(boolean dark) {
        float r = 0.07f + level * 0.01f;
        if (dark) r *= 3f;
        if (has(MEDITATE)) r *= 2.5f;
        return r;
    }

    /** Чим вищий рівень, тим дешевші здібності. */
    public float cost(float base) {
        return base * (1 - level * 0.012f);
    }

    public boolean spend(float base) {
        if (infinite()) return true;
        float c = cost(base);
        if (energy < c) return false;
        energy -= c;
        return true;
    }

    public int maxShadows() {
        return infinite() ? Integer.MAX_VALUE : 1 + level / 5;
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
