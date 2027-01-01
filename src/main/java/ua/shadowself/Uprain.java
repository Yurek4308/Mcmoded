package ua.shadowself;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Дощ навпаки. Краплі відриваються від землі й летять у небо, а з ними все легшає: стрибки, стріли, навіть корови. */
public final class Uprain {
    private static final Identifier LIGHT = ShadowSelf.id("uprain"), FALL = ShadowSelf.id("uprain_fall");
    /** Кого зараз полегшено: усім їм треба повернути вагу. */
    private static final Map<UUID, LivingEntity> LIFTED = new HashMap<>();
    /** Хто випив краплю з пляшки й доки легкий. */
    private static final Map<UUID, Integer> SIPPED = new HashMap<>();
    private static final Map<UUID, Double> FROM = new HashMap<>();
    private static boolean told;

    /** Дощ навпаки в пляшці: ковток, і пів хвилини ти майже нічого не важиш. */
    public static final Item BOTTLE = Registry.register(Registries.ITEM, ShadowSelf.id("rain_bottle"), new Bottle(new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON)));

    private Uprain() {
    }

    static void init() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack s = player.getStackInHand(hand);
            if (!s.isOf(Items.GLASS_BOTTLE) || Omen.RAIN.depth(world, 0) < 0.3f || !world.isSkyVisible(player.getBlockPos().up())) return TypedActionResult.pass(s);
            if (player instanceof ServerPlayerEntity p) {
                s.decrementUnlessCreative(1, p);
                p.getInventory().offerOrDrop(new ItemStack(BOTTLE));
                world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.PLAYERS, 1, 1.5f);
                Path.done(p, Path.UPRAIN_BOTTLE);
            }
            return TypedActionResult.success(s);
        });
        UseEntityCallback.EVENT.register((player, world, hand, e, hit) -> {
            if (player instanceof ServerPlayerEntity p && e instanceof CowEntity c && !c.isBaby() && p.getStackInHand(hand).isOf(Items.BUCKET) && LIFTED.containsKey(c.getUuid()) && high(c) > 1.2) Path.done(p, Path.UPRAIN_MILK);
            return ActionResult.PASS;
        });
    }

    static void clear() {
        for (LivingEntity e : LIFTED.values()) heavy(e);
        LIFTED.clear();
        SIPPED.clear();
        FROM.clear();
    }

    private static double high(Entity e) {
        return e.getY() - e.getWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, e.getBlockX(), e.getBlockZ());
    }

    /** Легкий щойно з пляшки, хоч надворі й сухо. */
    public static boolean light(LivingEntity e) {
        return LIFTED.containsKey(e.getUuid());
    }

    static void tick(MinecraftServer server) {
        ServerWorld w = server.getOverworld();
        int now = server.getTicks();
        if (!Omen.RAIN.on(w)) {
            Omen.RAIN.stop(server);
            long tod = w.getTimeOfDay() % 24000;
            if (now % 200 == 41 && !Wonder.off && w.getTimeOfDay() / 24000 >= 3 && Omen.RAIN.since(server) >= 8 && tod > 1500 && tod < 9000 && !w.isThundering() && !w.getPlayers().isEmpty() && Wonder.may(w.getPlayers().get(0)) && w.random.nextInt(210) == 0) {
                w.setWeather(6000, 0, false, false);
                Omen.RAIN.begin(server);
            }
            told = false;
        }
        float k = Omen.RAIN.depth(w, 0);
        if (k > 0.05f && !told) {
            told = true;
            for (ServerPlayerEntity p : w.getPlayers()) {
                ShadowLogic.say(p, "uprain");
                w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.WEATHER, 0.8f, 0.5f);
            }
        }
        SIPPED.values().removeIf(until -> now > until);
        Set<UUID> here = new HashSet<>();
        if (k > 0) for (ServerPlayerEntity p : w.getPlayers()) {
            if (!p.isSpectator() && open(p)) lift(p, 0.62f * k, here);
            if (now % 20 == 7 && k > 0.5f && open(p)) {
                Lore.open(p, Lore.Page.UPRAIN);
                Lore.say(p, Lore.Line.UPRAIN);
            }
            if (now % 5 != 0) continue;
            for (MobEntity e : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(52, 40, 52), e -> e.isAlive() && e.getMaxHealth() < 200 && !e.hasVehicle() && !(e instanceof Straw) && open(e))) lift(e, e instanceof AnimalEntity ? k : 0.6f * k, here);
        }
        if (now % 5 != 0) for (LivingEntity e : LIFTED.values()) if (!(e instanceof PlayerEntity)) here.add(e.getUuid());
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (SIPPED.containsKey(p.getUuid())) lift(p, 0.66f, here);
            leaps(p);
        }
        for (LivingEntity e : new ArrayList<>(LIFTED.values())) {
            if (!here.contains(e.getUuid()) || e.isRemoved() || !e.isAlive()) { // вага вертається, та не одразу: падати всім разом було б негарно
                LIFTED.remove(e.getUuid());
                heavy(e);
                if (e.isAlive() && !e.isOnGround()) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 240, 0, false, false));
                continue;
            }
            if (e instanceof AnimalEntity a && !a.hasPassengers()) floats(a, k);
            if (!(e instanceof PlayerEntity)) e.fallDistance = 0;
        }
        if (k <= 0) return;
        for (ServerPlayerEntity p : w.getPlayers()) {
            for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(48), a -> !a.hasNoGravity() && a.getVelocity().lengthSquared() > 0.05)) a.addVelocity(0, 0.036 * k, 0);
            if (now % 2 == 0) for (ItemEntity i : w.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(24), ItemEntity::isAlive)) if (w.isSkyVisible(i.getBlockPos()) && high(i) < 0.9) i.addVelocity(0, 0.11 * k, 0);
        }
    }

    private static boolean open(Entity e) {
        return e.getWorld().isSkyVisible(BlockPos.ofFloored(e.getX(), e.getBoundingBox().maxY, e.getZ()));
    }

    private static void lift(LivingEntity e, float k, Set<UUID> here) {
        here.add(e.getUuid());
        LIFTED.put(e.getUuid(), e);
        set(e, EntityAttributes.GENERIC_GRAVITY, LIGHT, -Math.round(k * 50) / 50.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(e, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 14, EntityAttributeModifier.Operation.ADD_VALUE);
    }

    private static void heavy(LivingEntity e) {
        set(e, EntityAttributes.GENERIC_GRAVITY, LIGHT, 0, null);
        set(e, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 0, null);
    }

    private static void set(LivingEntity e, RegistryEntry<EntityAttribute> a, Identifier id, double k, EntityAttributeModifier.Operation how) {
        EntityAttributeInstance i = e.getAttributeInstance(a);
        if (i == null) return;
        EntityAttributeModifier had = i.getModifier(id);
        if (had == null ? k == 0 : had.value() == k) return;
        i.removeModifier(id);
        if (k != 0) i.addTemporaryModifier(new EntityAttributeModifier(id, k, how));
    }

    /** Корова повільно підіймається й зависає, кожна на своїй висоті, і ледь гойдається. */
    private static void floats(AnimalEntity a, float k) {
        double want = (1.6 + Math.floorMod(a.getId() * 7, 9) * 0.55 + 0.4 * Math.sin(a.age * 0.05 + a.getId())) * k, y = high(a);
        Vec3d v = a.getVelocity();
        a.setVelocity(v.x * 0.96 + Math.cos(a.age * 0.013 + a.getId()) * 0.0016, MathHelper.clamp(v.y * 0.9 + (want - y) * 0.006, -0.06, 0.085), v.z * 0.96 + Math.sin(a.age * 0.013 + a.getId()) * 0.0016);
        a.velocityDirty = true;
        if (y > 0.6) a.getNavigation().stop();
        if (a.age % 40 == 0) a.setYaw(a.getYaw() + 9);
    }

    /** Стрибок вищий за хату. */
    private static void leaps(ServerPlayerEntity p) {
        if (!LIFTED.containsKey(p.getUuid()) || p.isOnGround() || p.getAbilities().flying || p.hasVehicle()) {
            FROM.put(p.getUuid(), p.getY());
            return;
        }
        if (p.getY() - FROM.getOrDefault(p.getUuid(), p.getY()) > 2.6) Path.done(p, Path.UPRAIN);
    }

    static void sip(ServerPlayerEntity p, int ticks) {
        SIPPED.put(p.getUuid(), p.getServer().getTicks() + ticks);
        ShadowLogic.say(p, "rain_sip");
    }

    private static final class Bottle extends Item {
        Bottle(Settings s) {
            super(s);
        }

        @Override
        public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
            if (user instanceof ServerPlayerEntity p) {
                sip(p, 20 * 35);
                stack.decrementUnlessCreative(1, p);
                if (!p.isCreative()) p.getInventory().offerOrDrop(new ItemStack(Items.GLASS_BOTTLE));
            }
            return stack;
        }

        @Override
        public int getMaxUseTime(ItemStack stack, LivingEntity user) {
            return 28;
        }

        @Override
        public UseAction getUseAction(ItemStack stack) {
            return UseAction.DRINK;
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            return net.minecraft.item.ItemUsage.consumeHeldItem(world, user, hand);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "rain_bottle");
        }
    }
}
