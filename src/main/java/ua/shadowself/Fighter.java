package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.Locale;

/** Хто й чим б'ється в бою бестіаріїв. Тіла справжні, удари теж їхні власні, лиш веде їх {@link Bout}. */
public enum Fighter {
    SHADE(Beast.SHADE, 1, Fighter.SWIFT, 0.3, 0,
            new Blow(How.DASH, 1, 12, 8, 0.9f), new Blow(How.HIT, 0, 11, 2.6f, 1), new Blow(How.HIT, 2, 14, 3, 0.75f, 3)),
    HOUND(Beast.HOUND, 1, Fighter.SWIFT, 0.36, 0,
            new Blow(How.LEAP, 0, 10, 7, 1), new Blow(How.HIT, 1, 8, 2.2f, 0.8f), new Blow(How.LEAP, 2, 12, 9, 0.8f, 3)),
    HOLLOW(Beast.HOLLOW, 2, Fighter.MIGHT, 0.19, 0,
            new Blow(How.HIT, 0, 15, 3.1f, 1), new Blow(How.DASH, 2, 18, 9, 1.15f), new Blow(How.HIT, 4, 11, 4.3f, 0.9f), new Blow(How.WAVE, 1, 24, 7, 2.3f)),
    CHANGELING(Beast.CHANGELING, 2, Fighter.SLY, 0.24, 0,
            new Blow(How.LEAP, 1, 12, 7, 1.15f), new Blow(How.HIT, 0, 10, 2.8f, 0.9f), new Blow(How.HIT, 0, 10, 3, 0.65f, 4)),
    SWARM(Beast.SWARM, 2, Fighter.SWIFT, 0.3, 1.1,
            new Blow(How.DASH, 2, 18, 11, 1.05f), new Blow(How.DASH, 2, 14, 7, 0.85f), new Blow(How.TRAP, 4, 24, 14, 2.3f)),
    LURE(Beast.LURE, 2, Fighter.SLY, 0.13, 0,
            new Blow(How.UNDER, 0, 15, 14, 1.15f), new Blow(How.LEAP, 1, 12, 5, 1), new Blow(How.UNDER, 0, 13, 14, 0.9f, 3)),
    TRACKER(Beast.TRACKER, 3, Fighter.MIGHT, 0.27, 0,
            new Blow(How.HIT, 1, 18, 3.3f, 1.1f), new Blow(How.LEAP, 2, 15, 9, 1.05f), new Blow(How.LINE, 3, 22, 12, 1), new Blow(How.LINE, 3, 20, 13, 0.85f, 3)),
    AVENGER(Beast.AVENGER, 3, Fighter.SLY, 0.28, 0,
            new Blow(How.HIT, 0, 13, 3.4f, 1), new Blow(How.SHOT, 1, 17, 12, 0.95f), new Blow(How.HIT, 2, 21, 5, 1.3f), new Blow(How.HIT, 0, 12, 3.8f, 0.85f, 3)),
    VEILED(Beast.VEILED, 3, Fighter.SLY, 0.27, 0.2,
            new Blow(How.HIT, 0, 22, 3.8f, 1), new Blow(How.DASH, 2, 20, 9, 1.05f), new Blow(How.HIT, 1, 26, 5.6f, 1.3f), new Blow(How.BLINK, 1, 15, 16, 2.3f)),
    HUSH(Beast.HUSH, 3, Fighter.SLY, 0.26, 0,
            new Blow(How.HIT, 0, 18, 3.9f, 1), new Blow(How.WAVE, 1, 25, 8, 0.95f), new Blow(How.DASH, 2, 19, 8, 1.05f), new Blow(How.SHOT, 3, 22, 14, 0.85f, 3)),
    REBEL(Beast.REBEL, 4, Fighter.SWIFT, 0.31, 0,
            new Blow(How.BLINK, 0, 10, 14, 1), new Blow(How.HIT, 1, 9, 3.4f, 0.9f), new Blow(How.SHOT, 2, 13, 13, 0.9f), new Blow(How.LEAP, 3, 16, 14, 2.3f)),
    STALKER(Beast.STALKER, 4, Fighter.SWIFT, 0.34, 0,
            new Blow(How.LEAP, 0, 14, 10, 1.15f), new Blow(How.HIT, 1, 10, 2.8f, 1), new Blow(How.BLINK, 2, 14, 16, 2.3f)),
    BLIND(Beast.BLIND, 4, Fighter.MIGHT, 0.18, 0,
            new Blow(How.WAVE, 0, 20, 5, 1.1f), new Blow(How.HIT, 1, 15, 4.2f, 0.95f), new Blow(How.SHOT, 3, 28, 14, 1.1f), new Blow(How.WAVE, 0, 24, 10, 2.3f)),
    LORD(Beast.LORD, 5, Fighter.MIGHT, 0.2, 0,
            new Blow(How.HIT, 0, 15, 6, 0.95f), new Blow(How.LINE, 1, 20, 11, 1.1f), new Blow(How.PULL, 2, 16, 13, 0.75f), new Blow(How.TRAP, 3, 26, 16, 2.3f)),
    FIRST(Beast.FIRST, 5, Fighter.SLY, 0.22, 0.5,
            new Blow(How.DASH, 3, 20, 12, 1), new Blow(How.SHOT, 4, 18, 14, 0.95f), new Blow(How.TRAP, 2, 20, 13, 1), new Blow(How.WAVE, 6, 24, 10, 2.3f));

    /** Міць ламає хитрість, хитрість ловить спритність, спритність обминає міць. */
    public static final int MIGHT = 0, SWIFT = 1, SLY = 2;

    /** Навколо себе; крізь; стрибок на; борозна; постріл; хвиля; пастка під ноги; за спину; з-під землі; тягне до себе. */
    public enum How {HIT, DASH, LEAP, LINE, SHOT, WAVE, TRAP, BLINK, UNDER, PULL}

    /** anim - чий це рух у самої істоти, warn - замах, reach - звідки дістане, times - скільки разів поспіль. Останній у кожного - коронний. */
    public record Blow(How how, int anim, int warn, float reach, float power, int times) {
        Blow(How how, int anim, int warn, float reach, float power) {
            this(how, anim, warn, reach, power, 1);
        }
    }

    public final Beast beast;
    public final int cost, role;
    /** Кроків за тік; над землею. */
    final double pace, high;
    final Blow[] blows;

    Fighter(Beast beast, int cost, int role, double pace, double high, Blow... blows) {
        this.beast = beast;
        this.cost = cost;
        this.role = role;
        this.pace = pace;
        this.high = high;
        this.blows = blows;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public int blows() {
        return blows.length;
    }

    public Blow crown() {
        return blows[blows.length - 1];
    }

    public float health() {
        return 40 + 30 * cost;
    }

    public float harm() {
        return 6 + 2.4f * cost;
    }

    /** У скільки разів дужчий проти такого. */
    public static float against(int mine, int his) {
        return mine == MIGHT && his == SLY || mine == SLY && his == SWIFT || mine == SWIFT && his == MIGHT ? 1.25f : 1;
    }

    /** Кого цей гравець уже здолав; тінь із розлому ходить за кожним. */
    public boolean owned(java.util.List<Integer> kills) {
        return this == SHADE || beast.ordinal() < kills.size() && kills.get(beast.ordinal()) > 0;
    }

    MobEntity body(ServerWorld w) {
        MobEntity e = (MobEntity) beast.type().create(w);
        if (e == null) return null;
        switch (this) {
            case SHADE -> e.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.DAGGER, 2, 0));
            case REBEL -> e.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.SWORD, 1, 0));
            case LORD -> e.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.CHAIN, 3, 0));
            case HOLLOW -> ((Hollow) e).dress(1);
            case AVENGER -> {
                ((Avenger) e).dress(0, 3, 0, 2, new ItemStack(Items.IRON_SWORD));
                e.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.SWORD, 1, 0));
            }
            default -> {
            }
        }
        // На арені велетні трохи менші: інакше за ними нікого не видно
        EntityAttributeInstance size = e.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (size != null && (this == LORD || this == FIRST)) size.setBaseValue(this == LORD ? 1.5 : 1.3);
        EntityAttributeInstance hp = e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) hp.setBaseValue(100);
        e.setHealth(100);
        for (EquipmentSlot s : EquipmentSlot.values()) e.setEquipmentDropChance(s, 0);
        e.setAiDisabled(true);
        e.setInvulnerable(true);
        e.setPersistent();
        return e;
    }

    private static void cast(Entity e, Skill s) {
        Net.Cast m = new Net.Cast(e.getId(), s.ordinal());
        for (ServerPlayerEntity p : PlayerLookup.tracking(e)) ServerPlayNetworking.send(p, m);
    }

    /** Показати замах: left - скільки лишилось; 0 - саме вдарив, -1 - просто стоїть чи йде. */
    void show(MobEntity e, Blow b, int left, LivingEntity foe, boolean stunned) {
        int anim = b == null ? 0 : b.anim, warn = Math.max(0, left);
        switch (e) {
            case RiftShade s -> {
                s.puppet(warn);
                if (left == 3) cast(s, anim == 2 ? Skill.BARRAGE : Skill.BACKSTAB);
                if (left == 0 && anim == 1) ShadowLogic.act(s, Act.HIT_DASH);
            }
            case AbyssHound h -> h.puppet(stunned ? AbyssHound.SKID : left > 0 ? AbyssHound.COIL : left == 0 ? anim == 1 ? AbyssHound.BITE : AbyssHound.LUNGE : AbyssHound.TROT, true);
            case Hollow h -> h.puppet(anim, warn);
            case Changeling c -> c.puppet(warn);
            case Swarm s -> s.puppet(left > 0 ? Swarm.FACE : left == 0 && anim != 0 ? anim : Swarm.CLOUD, foe);
            case FalseLight f -> f.puppet(stunned ? FalseLight.DAZED : b != null && b.how == How.UNDER && left == 0 ? FalseLight.DIVES : FalseLight.UP, warn);
            case Tracker t -> t.puppet(anim, warn, stunned);
            case Avenger a -> {
                a.puppet(warn, 0);
                if (left == 3) cast(a, anim == 1 ? Skill.BLADE_WAVE : anim == 2 ? Skill.SLAM : Skill.WHIRL);
            }
            case Veiled v -> v.puppet(anim, warn);
            case Hush h -> h.puppet(anim, warn, anim == 3 && left > 0 ? 1 : 0.4f);
            case RebelShadow r -> {
                if (left == 4) cast(r, anim == 1 ? Skill.WHIRL : anim == 2 ? Skill.BLADE_WAVE : anim == 3 ? Skill.METEOR : Skill.BACKSTAB);
            }
            case Stalker s -> s.puppet(left == 0 && b != null && b.how == How.LEAP ? Stalker.LEAP : left > 0 && b != null && b.how == How.LEAP ? Stalker.COIL : Stalker.CRAWL, warn, 10, foe);
            case Sightless s -> s.puppet(anim, warn, foe == null ? s.getPos() : foe.getPos());
            case RiftLord l -> {
                l.puppet(warn);
                if (left == 4) ShadowLogic.act(l, anim == 0 ? Act.CHAIN_SWEEP : anim == 1 ? Act.CHAIN_SLAM : anim == 2 ? Act.CHAIN_CAST : Act.ROAR);
            }
            case FirstLight f -> {
                f.puppet(anim, warn);
                if (left == 0 && anim == 6) ShadowLogic.act(f, Act.ROAR);
            }
            default -> {
            }
        }
    }
}
