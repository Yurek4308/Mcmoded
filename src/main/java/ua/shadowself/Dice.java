package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Гральні кості. Кинув, і на хвилину у світі міняється одне правило, але лише для тебе. Випали однакові - правило тримається дві хвилини. */
public final class Dice {
    /** Стріли вертаються до того, хто пустив; стрибок утричі вищий; тінь б'ється замість тебе; болить тому, хто б'є; кожен удар відкидає вчетверо далі; смерть хибить. */
    public enum Rule {
        ARROWS(0x9AD8F4), JUMP(0xA6EE74), SHADOW(0xB08CFF), PAIN(0xFF6A78), SHOVE(0xFFC04A), LUCK(0xFFF4D8);

        public final int hue;

        Rule(int hue) {
            this.hue = hue;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final class Now {
        final Rule rule;
        final int until;

        Now(Rule rule, int until) {
            this.rule = rule;
            this.until = until;
        }
    }

    /** Скільки котяться, перш ніж правило зміниться; скільки тримається; скільки чекати на новий кидок. */
    public static final int ROLL = 26, LASTS = 20 * 60, WAIT = 20 * 105;
    private static final Map<UUID, Now> ON = new HashMap<>();
    private static final Map<UUID, Rule> BEFORE = new HashMap<>();
    private static AttachmentType<Integer> seen;
    private static boolean busy;
    private static final Identifier JUMP = ShadowSelf.id("dice_jump"), FALL = ShadowSelf.id("dice_fall"), SHOVE = ShadowSelf.id("dice_shove"), WEAK = ShadowSelf.id("dice_weak");

    public static final Item BONES = Registry.register(Registries.ITEM, ShadowSelf.id("bone_dice"), new Bones(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));

    private Dice() {
    }

    static void init() {
        seen = AttachmentRegistry.create(ShadowSelf.id("dice_seen"), a -> a.persistent(Codec.INT).copyOnDeath());
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !misses(p));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (busy || taken <= 0 || !(e instanceof ServerPlayerEntity p)) return;
            Rule r = rule(p);
            LivingEntity by = source.getAttacker() instanceof LivingEntity l && l != p ? l : null;
            if (by == null) return;
            if (r == Rule.PAIN) { // половину вертає тобі, а решту, і ще стільки ж, забирає той, хто вдарив
                busy = true;
                p.heal(taken * 0.5f);
                by.timeUntilRegen = 0;
                by.damage(p.getDamageSources().thorns(p), Math.min(40, taken * 1.5f));
                busy = false;
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, by.getPos().add(0, by.getHeight() * 0.6, 0), 0.9f, 1, 10));
            } else if (r == Rule.SHOVE) { // правило одне для всіх: тебе теж відкине
                Vec3d off = p.getPos().subtract(by.getPos()).multiply(1, 0, 1);
                off = off.lengthSquared() < 0.01 ? Vec3d.ZERO : off.normalize();
                p.setVelocity(off.x * 1.5, 0.55, off.z * 1.5);
                p.velocityModified = true;
            }
        });
    }

    static void clear() {
        ON.clear();
        BEFORE.clear();
    }

    /** Яке правило зараз діє для цього гравця; null - жодне. */
    public static Rule rule(PlayerEntity p) {
        Now n = ON.isEmpty() ? null : ON.get(p.getUuid());
        return n == null ? null : n.rule;
    }

    private static boolean misses(ServerPlayerEntity p) {
        if (rule(p) != Rule.LUCK) return false;
        ends(p, false);
        p.setHealth(p.getMaxHealth() * 0.5f);
        p.timeUntilRegen = 40;
        ServerWorld w = p.getServerWorld();
        Vec3d at = p.getPos();
        for (int i = 0; i < 3; i++) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, 0.4f, 7 - 1.6f * i, 0, 180, 16 + 5 * i, Rule.LUCK.hue));
        for (LivingEntity e : ShadowLogic.enemies(p, at, 5)) e.takeKnockback(1.3, at.x - e.getX(), at.z - e.getZ());
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.7f, 1.4f);
        ShadowLogic.say(p, "dice_missed");
        return true;
    }

    /** rule - номер грані від нуля; -1 - як випаде. */
    public static void roll(ServerPlayerEntity p, int rule, boolean twin) {
        ServerWorld w = p.getServerWorld();
        ends(p, false);
        Rule before = BEFORE.get(p.getUuid());
        int a = rule;
        while (a < 0 || rule < 0 && before != null && before.ordinal() == a) a = p.getRandom().nextInt(6);
        int b = twin ? a : p.getRandom().nextInt(6);
        Rule r = Rule.values()[a];
        BEFORE.put(p.getUuid(), r);
        Vec3d look = Vec3d.fromPolar(0, p.getYaw()), at = Skills.ground(w, p.getPos().add(look.multiply(2.4)).add(0, 1, 0));
        if (Math.abs(at.y - p.getY()) > 2.2) at = p.getPos().add(look.multiply(0.8));
        Net.Roll m = new Net.Roll(p.getId(), at.x, at.y, at.z, p.getYaw(), a, b, p.getRandom().nextInt(9999));
        for (ServerPlayerEntity q : PlayerLookup.around(w, at, 48)) if (ServerPlayNetworking.canSend(q, Net.Roll.ID)) ServerPlayNetworking.send(q, m);
        Vec3d spot = at;
        boolean same = a == b;
        ShadowTasks.run(t -> {
            if (t == 7 || t == 14 || t == 19 || t == 23) w.playSound(null, spot.x, spot.y, spot.z, SoundEvents.BLOCK_BONE_BLOCK_HIT, SoundCategory.PLAYERS, 1.1f - t * 0.03f, 1.3f + t * 0.02f);
            if (t < ROLL) return true;
            if (p.isRemoved() || !p.isAlive() || p.isDisconnected()) return false;
            begins(p, r, same ? LASTS * 2 : LASTS);
            if (same) ShadowLogic.say(p, "dice_twin");
            return false;
        });
    }

    private static void begins(ServerPlayerEntity p, Rule r, int ticks) {
        ON.put(p.getUuid(), new Now(r, p.getServer().getTicks() + ticks));
        tell(p, r, ticks);
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.2f, 0.7f + 0.12f * r.ordinal());
        Hush.send(w, new Net.Ripple(p.getX(), p.getY(), p.getZ(), 0.3f, 4, 0, 180, 18, r.hue));
        Path.done(p, Path.DICE);
        Lore.open(p, Lore.Page.DICE);
        Lore.say(p, Lore.Line.DICE);
        int bits = p.getAttachedOrElse(seen, 0) | 1 << r.ordinal();
        p.setAttached(seen, bits);
        if (bits == 63) Path.done(p, Path.DICE_ALL);
        switch (r) {
            case JUMP -> {
                mod(p, EntityAttributes.GENERIC_JUMP_STRENGTH, JUMP, 0.74, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 14, EntityAttributeModifier.Operation.ADD_VALUE);
            }
            case SHOVE -> mod(p, EntityAttributes.GENERIC_ATTACK_KNOCKBACK, SHOVE, 3.4, EntityAttributeModifier.Operation.ADD_VALUE);
            case SHADOW -> {
                mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, WEAK, -0.75, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                ShadowData d = ShadowData.get(p);
                for (int i = 0; i < 3; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(ticks);
            }
            default -> {
            }
        }
    }

    private static void mod(ServerPlayerEntity p, RegistryEntry<EntityAttribute> a, Identifier id, double k, EntityAttributeModifier.Operation how) {
        EntityAttributeInstance i = p.getAttributeInstance(a);
        if (i == null) return;
        i.removeModifier(id);
        if (k != 0) i.addTemporaryModifier(new EntityAttributeModifier(id, k, how));
    }

    private static void tell(ServerPlayerEntity p, Rule r, int ticks) {
        if (ServerPlayNetworking.canSend(p, Net.Rule.ID)) ServerPlayNetworking.send(p, new Net.Rule(r == null ? -1 : r.ordinal(), ticks));
    }

    private static void ends(ServerPlayerEntity p, boolean loud) {
        Now n = ON.remove(p.getUuid());
        if (n == null) return;
        mod(p, EntityAttributes.GENERIC_JUMP_STRENGTH, JUMP, 0, null);
        mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 0, null);
        mod(p, EntityAttributes.GENERIC_ATTACK_KNOCKBACK, SHOVE, 0, null);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, WEAK, 0, null);
        if (n.rule == Rule.JUMP) p.fallDistance = Math.min(p.fallDistance, 1); // скінчилось у повітрі: не карати
        tell(p, null, 0);
        if (!loud) return;
        ShadowLogic.say(p, "dice_over");
        p.playSoundToPlayer(SoundEvents.BLOCK_BONE_BLOCK_BREAK, SoundCategory.PLAYERS, 0.7f, 1.2f);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.isEmpty() ? null : ON.get(p.getUuid());
        if (n == null) return;
        if (!p.isAlive() || p.getServer().getTicks() > n.until) {
            ends(p, true);
            return;
        }
        if (n.rule == Rule.JUMP && p.isOnGround() && p.age % 10 == 0) p.fallDistance = 0;
        if (n.rule != Rule.ARROWS) return;
        ServerWorld w = p.getServerWorld();
        for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(5), a -> !a.isRemoved() && !(a instanceof net.minecraft.entity.projectile.FishingBobberEntity))) {
            Entity from = a.getOwner();
            Vec3d v = a.getVelocity();
            if (from == p || v.lengthSquared() < 0.04 || p.getBoundingBox().getCenter().subtract(a.getPos()).normalize().dotProduct(v.normalize()) < 0.35) continue;
            double pace = Math.max(1.1, v.length() * 1.15);
            Vec3d to = from == null ? v.multiply(-1) : from.getBoundingBox().getCenter().add(0, a instanceof PersistentProjectileEntity ? 0.035 * from.distanceTo(p) : 0, 0).subtract(a.getPos());
            a.setOwner(p);
            a.setVelocity(to.normalize().multiply(pace));
            a.velocityModified = true;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, a.getPos(), 0.8f, 0, 9));
            w.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 0.6f, 1.7f);
        }
        if (p.age % 4 == 0) for (PersistentProjectileEntity a : w.getEntitiesByClass(PersistentProjectileEntity.class, p.getBoundingBox().expand(48), a -> a.getOwner() == p && a.pickupType == PersistentProjectileEntity.PickupPermission.ALLOWED && a.age > 14 && a.getVelocity().lengthSquared() < 0.01)) {
            ItemStack s = a.getItemStack(); // свої вертаються теж: просто в сагайдак
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, a.getPos(), 0.5f, 0, 8));
            a.discard();
            if (!p.isCreative()) p.getInventory().offerOrDrop(s);
            p.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.3f, 1.6f);
        }
    }

    private static final class Bones extends Item {
        Bones(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack s = user.getStackInHand(hand);
            if (!(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
            p.getItemCooldownManager().set(this, WAIT);
            p.incrementStat(net.minecraft.stat.Stats.USED.getOrCreateStat(this));
            roll(p, -1, false);
            return TypedActionResult.success(s, true);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "bone_dice");
        }
    }
}
