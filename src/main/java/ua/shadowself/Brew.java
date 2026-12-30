package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Б'є так, як б'є сам моб. Відьма кидає зілля й п'є його, скелет стріляє, блейз плює вогнем: порожня рука й ліва кнопка.
 * Які зілля кидати, вирішує так само, як справжня відьма: здалеку сповільнити, цілого отруїти, зблизька ослабити, а далі бити.
 */
public final class Brew {
    /** Що в пляшці: колір і чи його п'ють. */
    public enum Potion {
        POISON(0x86E05A), SLOW(0x8FB6FF), WEAK(0xB9A8C8), HARM(0xFF5A78), HEAL(0xFF9AC0), SPEED(0x9FF0FF), FIRE(0xFFB04A), WATER(0x5AA8FF);

        public final int color;

        Potion(int color) {
            this.color = color;
        }
    }

    private static final Map<UUID, Integer> READY = new HashMap<>();

    private Brew() {
    }

    static void clear() {
        READY.clear();
    }

    /** Чи цей моб б'є здалеку. */
    public static boolean slings(EntityType<?> t) {
        return t == EntityType.WITCH || rest(t) > 0;
    }

    /** Чи має гравець зараз чим кинути: подоба стрільця й порожня рука. */
    public static boolean ready(PlayerEntity p) {
        EntityType<?> t = Morph.of(p);
        return t != null && slings(t) && p.getMainHandStack().isEmpty() && !p.isSpectator();
    }

    private static int rest(EntityType<?> t) {
        return t == EntityType.SKELETON || t == EntityType.STRAY || t == EntityType.BOGGED || t == EntityType.PILLAGER ? 18 : t == EntityType.BLAZE ? 26 : t == EntityType.GHAST ? 40 : t == EntityType.SNOW_GOLEM ? 9 : t == EntityType.LLAMA || t == EntityType.TRADER_LLAMA ? 14 : 0;
    }

    static void sling(ServerPlayerEntity p, ShadowData d) {
        if (!ready(p) || !d.has(ShadowData.MORPH) || READY.getOrDefault(p.getUuid(), 0) > p.age) return;
        EntityType<?> t = Morph.of(p);
        boolean witch = t == EntityType.WITCH;
        if (!d.canSpend(witch ? 4 : 2)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        d.spend(witch ? 4 : 2);
        if (witch) {
            if (p.isSneaking()) drink(p, d);
            else hurl(p, d);
            return;
        }
        READY.put(p.getUuid(), p.age + rest(t));
        p.swingHand(Hand.MAIN_HAND, true);
        float k = d.level, size = 0.7f + 0.3f * d.size;
        if (t == EntityType.BLAZE) {
            for (int i = 0; i < 3; i++) Skills.after(p, 1 + i * 4, () -> {
                Skills.bolt(p, (3 + k * 0.1f) * size, p.getPitch(), p.getYaw(), 1.8f, 2.5f).fire = true;
                ShadowLogic.sound(p, SoundEvents.ENTITY_BLAZE_SHOOT, 1.1f);
            });
            return;
        }
        if (t == EntityType.GHAST) {
            ShadowBolt b = Skills.bolt(p, (4 + k * 0.12f) * size, p.getPitch(), p.getYaw(), 1.4f, 1);
            b.becomeLump();
            b.boom = 3.4f;
            b.boomDamage = (7 + k * 0.25f) * size;
            b.fire = true;
            ShadowLogic.sound(p, SoundEvents.ENTITY_GHAST_SHOOT, 1);
            return;
        }
        boolean snow = t == EntityType.SNOW_GOLEM, llama = t == EntityType.LLAMA || t == EntityType.TRADER_LLAMA;
        Skills.bolt(p, (snow ? 1.5f + k * 0.06f : llama ? 2 + k * 0.08f : 4 + k * 0.16f) * size, p.getPitch(), p.getYaw(), snow || llama ? 1.9f : 2.9f, snow ? 3 : 1.2f);
        ShadowLogic.sound(p, snow ? SoundEvents.ENTITY_SNOW_GOLEM_SHOOT : llama ? SoundEvents.ENTITY_LLAMA_SPIT : t == EntityType.PILLAGER ? SoundEvents.ITEM_CROSSBOW_SHOOT : SoundEvents.ENTITY_SKELETON_SHOOT, 1);
    }

    /** Котру саме кинути: думає, як відьма. */
    private static Potion choose(ServerPlayerEntity p, LivingEntity t) {
        if (t == null) return Potion.values()[p.getRandom().nextInt(4)];
        double far = t.distanceTo(p);
        if (far >= 8 && !t.hasStatusEffect(StatusEffects.SLOWNESS)) return Potion.SLOW;
        if (t.getHealth() >= 8 && !t.hasStatusEffect(StatusEffects.POISON) && !t.hasInvertedHealingAndHarm()) return Potion.POISON;
        if (far <= 3 && !t.hasStatusEffect(StatusEffects.WEAKNESS) && p.getRandom().nextInt(3) == 0) return Potion.WEAK;
        return t.hasInvertedHealingAndHarm() ? Potion.HEAL : Potion.HARM; // мертвим болить від цілющого
    }

    private static void hurl(ServerPlayerEntity p, ShadowData d) {
        READY.put(p.getUuid(), p.age + 20);
        p.swingHand(Hand.MAIN_HAND, true);
        Potion what = choose(p, ShadowLogic.lookTarget(p, p, 18));
        ShadowBolt b = new ShadowBolt(p, p.getServerWorld(), 0, 0);
        b.becomeFlask(what);
        b.setVelocity(p, p.getPitch(), p.getYaw(), -14, 1.05f, 0.6f);
        p.getServerWorld().spawnEntity(b);
        ShadowLogic.sound(p, SoundEvents.ENTITY_WITCH_THROW, 0.9f + p.getRandom().nextFloat() * 0.3f);
        if (p.getRandom().nextInt(4) == 0) ShadowLogic.sound(p, SoundEvents.ENTITY_WITCH_AMBIENT, 1);
        Path.done(p, Path.BREW);
    }

    /** П'є те, чого саме бракує. */
    private static void drink(ServerPlayerEntity p, ShadowData d) {
        READY.put(p.getUuid(), p.age + 70);
        Potion what = p.isOnFire() || p.isInLava() ? Potion.FIRE : p.isSubmergedInWater() ? Potion.WATER : p.getHealth() < p.getMaxHealth() * 0.9f ? Potion.HEAL : Potion.SPEED;
        ShadowTasks.run(t -> {
            if (!p.isAlive() || !d.has(ShadowData.MORPH)) return false;
            if (t % 4 == 0) ShadowLogic.sound(p, SoundEvents.ENTITY_WITCH_DRINK, 1);
            if (t % 5 == 0) p.swingHand(Hand.MAIN_HAND, true);
            if (t < 20) return true;
            switch (what) {
                case FIRE -> {
                    p.extinguish();
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 20 * 40));
                }
                case WATER -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.WATER_BREATHING, 20 * 60));
                case HEAL -> p.heal(6 + d.level * 0.14f);
                default -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 20, 1));
            }
            splash(p, p.getPos().add(0, 0.05, 0), what, 0.7f); // довкола ніг, а не перед самими очима
            return false;
        });
    }

    private static void splash(ServerPlayerEntity p, Vec3d at, Potion what, float size) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_ESSENCE, 0, at.x, at.y, at.z, size, Net.Fx.OWN + 10 * Net.Fx.BREW + 1000 * what.ordinal(), 26));
    }

    /** Пляшка розбилася. */
    static void burst(ServerPlayerEntity p, Vec3d at, LivingEntity struck, Potion what) {
        ShadowData d = ShadowData.get(p);
        float k = d.level, size = 0.75f + 0.25f * d.size;
        double far = 3.4 * size;
        splash(p, at, what, (float) far);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, Skills.ground(p.getServerWorld(), at), (float) far * 0.6f, 0, 40));
        p.getWorld().playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_SPLASH_POTION_BREAK, net.minecraft.sound.SoundCategory.PLAYERS, 1, 0.9f + p.getRandom().nextFloat() * 0.2f);
        List<LivingEntity> all = new ArrayList<>(ShadowLogic.enemies(p, at, far));
        if (struck != null && struck != p && !all.contains(struck)) all.add(struck);
        for (LivingEntity e : all) {
            float near = e == struck ? 1 : (float) Math.max(0.35, 1 - e.getPos().distanceTo(at) / (far * 1.4));
            switch (what) {
                case POISON -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, Math.round((120 + k * 3) * near), k >= 25 ? 1 : 0), p);
                case SLOW -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, Math.round((160 + k * 3) * near), 2), p);
                case WEAK -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, Math.round((200 + k * 4) * near), 1), p);
                default -> Morph.hurt(p, e, (5 + k * 0.26f) * near * size);
            }
            if (what.ordinal() < Potion.HARM.ordinal()) Morph.hurt(p, e, 1 + k * 0.04f);
        }
    }

    /** Для перевірки: чим кинув би в цього. */
    public static Potion test(ServerPlayerEntity p, LivingEntity t) {
        return choose(p, t);
    }
}
