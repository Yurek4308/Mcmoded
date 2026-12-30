package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Риболовля у власній калюжі. Дивишся під ноги, закидаєш вудку - і тінь розступається. Що глибша тінь, то більше в ній водиться;
 * унизу, у Безодні, у кожного краю своя риба.
 */
public final class Angling {
    public static final int LEVEL = 5;

    /** Хто клює: край (null - будь-де), з якого рівня, як часто, скільки разів ще смикнеться. */
    public enum Catch {
        INKLING(AbyssRealm.VIOLET, 5, 30, 0), MOON_ROACH(AbyssRealm.VIOLET, 5, 20, 0), WHISPERFIN(AbyssRealm.VIOLET, 8, 12, 1),
        FROSTGILL(AbyssRealm.ICE, 5, 30, 1), GLASS_PIKE(AbyssRealm.ICE, 10, 12, 2),
        PETAL_CARP(AbyssRealm.BLOOM, 5, 30, 1), HONEY_BREAM(AbyssRealm.BLOOM, 10, 13, 1),
        CINDERFIN(AbyssRealm.ASH, 5, 30, 1), ASH_SOLE(AbyssRealm.ASH, 10, 13, 1),
        EYEFISH(null, 15, 7, 2), LANTERN_EEL(null, 25, 5, 3), NOONFISH(null, 30, 2, 4),
        /** Не риба: речі, рука своєї ж тіні й щось, що смикає назад. */
        THING(null, 5, 26, 0), HAND(null, 12, 3, 0), PULL(null, 10, 3, 1);

        final AbyssRealm realm;
        public final int level, often, rounds;
        public Item item;

        Catch(AbyssRealm realm, int level, int often, int rounds) {
            this.realm = realm;
            this.level = level;
            this.often = often;
            this.rounds = rounds;
        }

        public boolean fish() {
            return ordinal() < THING.ordinal();
        }

        int shape() {
            return this == THING ? 4 : this == PULL ? 3 : Math.min(3, 1 + (rounds + 1) / 2);
        }
    }

    public static final int FISH = Catch.THING.ordinal();
    private static AttachmentType<Integer> caught;
    private static final Map<UUID, InkBobber> ON = new HashMap<>();

    private Angling() {
    }

    static void init() {
        caught = AttachmentRegistry.create(ShadowSelf.id("caught"), b -> b.persistent(Codec.INT).copyOnDeath());
        fish(Catch.INKLING, 2, 0.05f);
        fish(Catch.MOON_ROACH, 3, 0.08f, new StatusEffectInstance(StatusEffects.NIGHT_VISION, 20 * 90));
        fish(Catch.WHISPERFIN, 3, 0.1f, new StatusEffectInstance(StatusEffects.INVISIBILITY, 20 * 20));
        fish(Catch.FROSTGILL, 3, 0.08f, new StatusEffectInstance(StatusEffects.WATER_BREATHING, 20 * 120));
        fish(Catch.GLASS_PIKE, 5, 0.15f, new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 40));
        fish(Catch.PETAL_CARP, 4, 0.1f, new StatusEffectInstance(StatusEffects.REGENERATION, 20 * 12));
        fish(Catch.HONEY_BREAM, 6, 0.15f, new StatusEffectInstance(StatusEffects.SATURATION, 10));
        fish(Catch.CINDERFIN, 3, 0.1f, new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 20 * 90));
        fish(Catch.ASH_SOLE, 4, 0.12f, new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 40));
        fish(Catch.EYEFISH, 5, 0.2f, new StatusEffectInstance(StatusEffects.LUCK, 20 * 180));
        fish(Catch.LANTERN_EEL, 7, 0.3f, new StatusEffectInstance(StatusEffects.SPEED, 20 * 60, 1), new StatusEffectInstance(StatusEffects.NIGHT_VISION, 20 * 60));
        fish(Catch.NOONFISH, 10, 1, new StatusEffectInstance(StatusEffects.ABSORPTION, 20 * 180, 2), new StatusEffectInstance(StatusEffects.REGENERATION, 20 * 20, 1));
        UseItemCallback.EVENT.register(Angling::use);
    }

    private static void fish(Catch c, int hunger, float energy, StatusEffectInstance... effects) {
        c.item = Curios.food(c.name().toLowerCase(java.util.Locale.ROOT), hunger, 0.4f, false, energy, effects);
    }

    static void clear() {
        ON.clear();
    }

    /** Чи дивиться просто під ноги: тоді вудка летить у калюжу, а не у воду. */
    private static boolean down(PlayerEntity p) {
        if (p.getPitch() < 58 || !p.isOnGround() || p.isTouchingWater() || p.fishHook != null) return false;
        // Дивиться вниз, але у справжню воду: то звичайна риболовля
        return !(p.raycast(6, 1, true) instanceof net.minecraft.util.hit.BlockHitResult h) || p.getWorld().getFluidState(h.getBlockPos()).isEmpty();
    }

    private static TypedActionResult<ItemStack> use(PlayerEntity player, World world, Hand hand) {
        ItemStack rod = player.getStackInHand(hand);
        if (!rod.isOf(Items.FISHING_ROD) || player.isSpectator()) return TypedActionResult.pass(rod);
        if (world.isClient) {
            boolean on = !world.getEntitiesByClass(InkBobber.class, player.getBoundingBox().expand(8), b -> b.ownerId() == player.getId() && b.phase() != InkBobber.GONE).isEmpty();
            return on || down(player) ? TypedActionResult.success(rod) : TypedActionResult.pass(rod);
        }
        ServerPlayerEntity p = (ServerPlayerEntity) player;
        InkBobber b = ON.get(p.getUuid());
        if (b != null && !b.isRemoved() && b.phase() != InkBobber.GONE) {
            p.swingHand(hand, true);
            int was = b.phase();
            b.pull(p);
            if (was != InkBobber.WAIT) rod.damage(1, p, hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            return TypedActionResult.success(rod);
        }
        if (!down(p) || Carry.of(p) != null) return TypedActionResult.pass(rod);
        ShadowData d = ShadowData.get(p);
        if (d.level < LEVEL) {
            ShadowLogic.say(p, "fish_small", LEVEL);
            return TypedActionResult.pass(rod);
        }
        Vec3d at = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(1.7)), f = Odd.floor(p.getServerWorld(), at, 1, 1);
        if (f == null) f = Odd.floor(p.getServerWorld(), at = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(0.9)), 1, 1);
        if (f == null) {
            ShadowLogic.say(p, "fish_room");
            return TypedActionResult.fail(rod);
        }
        if (!d.spend(6)) {
            ShadowLogic.say(p, "no_energy");
            return TypedActionResult.fail(rod);
        }
        cast(p, f);
        p.swingHand(hand, true);
        return TypedActionResult.success(rod);
    }

    public static InkBobber cast(ServerPlayerEntity p, Vec3d at) {
        InkBobber b = new InkBobber(ModEntities.BOBBER, p.getServerWorld());
        b.refreshPositionAndAngles(at.x, at.y + 0.01, at.z, 0, 0);
        b.owner(p);
        p.getServerWorld().spawnEntity(b);
        ON.put(p.getUuid(), b);
        ShadowLogic.sound(p, SoundEvents.ENTITY_FISHING_BOBBER_THROW, 0.7f);
        ShadowLogic.sound(b, ModSounds.FLOW_OUT, 1.1f);
        Lore.say(p, Lore.Line.ANGLE);
        return b;
    }

    static boolean holds(ServerPlayerEntity p) {
        return p.getMainHandStack().isOf(Items.FISHING_ROD) || p.getOffHandStack().isOf(Items.FISHING_ROD);
    }

    private static int enchant(ServerPlayerEntity p, RegistryKey<net.minecraft.enchantment.Enchantment> k) {
        ItemStack rod = p.getMainHandStack().isOf(Items.FISHING_ROD) ? p.getMainHandStack() : p.getOffHandStack();
        return p.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(k).map(e -> EnchantmentHelper.getLevel(e, rod)).orElse(0);
    }

    static int lure(ServerPlayerEntity p) {
        return enchant(p, Enchantments.LURE);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        InkBobber b = ON.get(p.getUuid());
        if (b != null && b.isRemoved()) ON.remove(p.getUuid());
    }

    public static InkBobber of(ServerPlayerEntity p) {
        return ON.get(p.getUuid());
    }

    /** Скільки різних риб уже впіймано. */
    public static int count(ServerPlayerEntity p) {
        return Integer.bitCount(p.getAttachedOrElse(caught, 0));
    }

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(caught);
    }

    /** Хто підпливе цього разу. Нагорі свої, фіолетові; чужих заносить течією, коли тінь уже глибока. */
    static Catch pick(ServerPlayerEntity p, Random r) {
        int level = ShadowData.get(p).level, luck = enchant(p, Enchantments.LUCK_OF_THE_SEA), all = 0;
        boolean below = Abyss.within(p);
        AbyssRealm here = below ? AbyssRealm.at(p.getX(), p.getZ()) : AbyssRealm.VIOLET;
        int[] often = new int[Catch.values().length];
        for (Catch c : Catch.values()) {
            if (level < c.level) continue;
            int n = c.often;
            if (c.realm != null && c.realm != here) n = below ? 0 : level >= 20 ? Math.max(1, n / 8) : 0;
            if (c == Catch.MOON_ROACH && !below && p.getWorld().isDay()) n = 3;
            if (c.fish() && c.often < 10) n += luck * 2;
            if (c == Catch.THING) n -= luck * 3;
            all += often[c.ordinal()] = n;
        }
        int at = r.nextInt(Math.max(1, all));
        for (Catch c : Catch.values()) if ((at -= often[c.ordinal()]) < 0) return c;
        return Catch.INKLING;
    }

    /** Для перевірки. */
    public static void gain(ServerPlayerEntity p, Catch c) {
        InkBobber b = cast(p, p.getPos());
        land(p, b, c);
        b.discard();
    }

    public static Catch test(ServerPlayerEntity p, Random r) {
        return pick(p, r);
    }

    /** Витягнув. */
    static void land(ServerPlayerEntity p, InkBobber b, Catch c) {
        ServerWorld w = p.getServerWorld();
        ShadowData d = ShadowData.get(p);
        Vec3d at = b.getPos().add(b.wantX(), 0.25, b.wantZ());
        w.spawnParticles(ModParticles.DROP, at.x, at.y, at.z, 26, 0.2, 0.1, 0.2, 0.14);
        ShadowLogic.sound(b, ModSounds.SPLAT, 0.8f);
        Path.done(p, Path.ANGLE);
        Lore.open(p, Lore.Page.ANGLE);
        if (c == Catch.PULL) { // хтось унизу сильніший
            Vec3d to = at.subtract(p.getPos()).normalize();
            p.setVelocity(to.x * 0.7, 0.35, to.z * 0.7);
            p.velocityModified = true;
            ShadowLogic.sound(b, ModSounds.EEL, 1.2f);
            p.sendMessage(Text.translatable("msg.shadowself.fish_pull").withColor(ShadowSelf.VIOLET), true);
            ShadowLogic.task(p, "fish", 0.02f);
            return;
        }
        ItemStack s;
        if (c.fish()) {
            s = new ItemStack(c.item);
            int was = p.getAttachedOrElse(caught, 0), now = was | 1 << c.ordinal();
            if (now != was) {
                p.setAttached(caught, now);
                p.sendMessage(Text.translatable("msg.shadowself.fish_new", s.getName(), Integer.bitCount(now), FISH).withColor(0xFFE9B0), true);
                ShadowLogic.sound(p, ModSounds.COMBO, 1.2f);
                ShadowLogic.task(p, "fish_new", 0.05f + 0.01f * c.rounds);
                if (Integer.bitCount(now) >= FISH) {
                    Path.done(p, Path.ALL_FISH);
                    Lore.say(p, Lore.Line.ALL_FISH);
                }
            } else p.sendMessage(Text.translatable("msg.shadowself.fish_got", s.getName()).withColor(ShadowSelf.VIOLET), true);
            p.increaseStat(Stats.FISH_CAUGHT, 1);
        } else if (c == Catch.HAND) {
            s = new ItemStack(d.level >= 20 && p.getRandom().nextInt(4) == 0 ? ModItems.CORE : ModItems.DARK_MATTER);
            Lore.say(p, Lore.Line.HAND);
            ShadowLogic.sound(b, ModSounds.GIGGLE, 0.8f);
        } else {
            s = thing(p.getRandom(), d.level);
            p.sendMessage(Text.translatable("msg.shadowself.fish_got", s.getName()).withColor(ShadowSelf.VIOLET), true);
        }
        ShadowLogic.task(p, "fish", 0.02f + 0.008f * c.rounds);
        ItemEntity e = new ItemEntity(w, at.x, at.y, at.z, s);
        Vec3d to = p.getPos().subtract(at);
        e.setVelocity(to.x * 0.055, 0.36, to.z * 0.055); // злітає дугою, щоб роздивитися, що впіймав
        e.setPickupDelay(14);
        w.spawnEntity(e);
        w.spawnEntity(new net.minecraft.entity.ExperienceOrbEntity(w, p.getX(), p.getY() + 0.5, p.getZ() + 0.5, 1 + p.getRandom().nextInt(6)));
    }

    /** Загублене, що втонуло в тіні. */
    private static ItemStack thing(Random r, int level) {
        Object[][] all = {{ModItems.ESSENCE, 24, 3}, {Items.LEATHER_BOOTS, 8, 1}, {Items.BONE, 10, 3}, {Items.INK_SAC, 12, 3}, {Items.GLASS_BOTTLE, 8, 1}, {Items.STRING, 8, 2}, {Items.LILY_PAD, 5, 1}, {Items.IRON_NUGGET, 8, 7}, {Items.GOLD_NUGGET, 6, 6},
                {Items.NAME_TAG, 3, 1}, {Items.NAUTILUS_SHELL, 3, 1}, {Items.CLOCK, 2, 1}, {Items.LANTERN, 4, 1}, {ModItems.DARK_MATTER, 5, 1}, {Curios.SCRAP, level >= 10 ? 4 : 0, 1}, {Curios.TOKEN, level >= 20 ? 4 : 0, 2}, {Items.SADDLE, 2, 1}, {ModItems.CORE, level >= 20 ? 1 : 0, 1}};
        int sum = 0;
        for (Object[] a : all) sum += (int) a[1];
        int at = r.nextInt(sum);
        for (Object[] a : all) if ((at -= (int) a[1]) < 0) {
            ItemStack s = new ItemStack((Item) a[0], 1 + r.nextInt((int) a[2]));
            if (s.isDamageable()) s.setDamage((int) (s.getMaxDamage() * (0.4f + 0.5f * r.nextFloat())));
            return s;
        }
        return new ItemStack(Items.INK_SAC);
    }
}
