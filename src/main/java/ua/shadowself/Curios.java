package ua.shadowself;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Equipment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;

/** Дивні речі: що міняють загублені на ярмарку й що лишається від тіней після затемнення. */
public final class Curios {
    /** Клапоть сутінків: його лишає відпущена чи переможена тінь. */
    public static final Item SCRAP = plain("dusk_scrap", new Item.Settings().rarity(Rarity.UNCOMMON));
    /** Жетон ярмарку: за нього іграшковик віддає іграшки. */
    public static final Item TOKEN = plain("fair_token", new Item.Settings().rarity(Rarity.UNCOMMON));
    /** Кулька: поки в руці, падаєш повільно. */
    public static final Item BALLOON = plain("fair_balloon", new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    /** Хлопавка: феєрверк із рідкої тіні. */
    public static final Item CRACKER = item("shadow_cracker", new Item.Settings().rarity(Rarity.UNCOMMON), 12, (p, s) -> {
        s.decrementUnlessCreative(1, p);
        Vec3d f = Vec3d.fromPolar(0, p.getYaw());
        FairGames.launch(p.getServerWorld(), p.getPos().add(f.x * 1.2, 0.6, f.z * 1.2), 15 + p.getRandom().nextInt(6), p.getRandom().nextInt(6));
        return true;
    });
    /** Ласощі з ятки кухарки. */
    public static final Item FOG_CANDY = food("fog_candy", 3, 0.3f, false, 0.5f, new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.JUMP_BOOST, 20 * 40, 1), new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING, 20 * 40)),
            HONEY_APPLE = food("honey_apple", 6, 0.9f, false, 0.3f, new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.REGENERATION, 20 * 8), new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.ABSORPTION, 20 * 60)),
            STAR_COOKIE = food("star_cookie", 4, 0.5f, false, 0.25f, new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION, 20 * 120)),
            UZVAR = food("uzvar", 2, 0.4f, true, 1, new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SPEED, 20 * 45));
    /** Кличе затемнення. */
    public static final Item EYE = item("eclipse_eye", new Item.Settings().maxCount(16).rarity(Rarity.RARE), 0, (p, s) -> {
        if (Eclipse.call(p)) {
            s.decrementUnlessCreative(1, p);
            ShadowLogic.puff(p, 20);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 6, 0, 18));
            return true;
        }
        ShadowLogic.say(p, p.getWorld().getRegistryKey() == World.OVERWORLD ? "eye_wait" : "eye_sky");
        return false;
    });
    /** У бубонці сидить кіт. */
    public static final Item BELL = item("cat_bell", new Item.Settings().maxCount(1).rarity(Rarity.EPIC), 10, (p, s) -> {
        ShadeCat c = ShadeCat.come(p, s);
        if (c == null) return false;
        s.decrement(1);
        Lore.say(p, Lore.Line.CAT_NEW);
        Path.done(p, Path.CURIOS);
        return true;
    });
    /** Поки в руці, тінь відпочиває, ніби довкола ніч. */
    public static final Item LANTERN = plain("backward_lantern", new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    /** Повертає туди, де стояв щойно, і в те здоровʼя. */
    public static final Item YESTERDAY = item("yesterday_step", new Item.Settings().maxDamage(16).rarity(Rarity.RARE), 20 * 40, Curios::rewind);
    /** Десь хвилину ніхто тебе не чує. */
    public static final Item HUSH = item("hush_sack", new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON), 20 * 20, (p, s) -> {
        s.decrementUnlessCreative(1, p);
        Curios.QUIET.put(p.getUuid(), p.getServer().getTicks() + 20 * 25);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 5, 0, 16));
        ShadowLogic.say(p, "hush");
        Lore.say(p, Lore.Line.HUSHED);
        return true;
    });
    /** Мушля, що знає дорогу. */
    public static final Item SHELL = item("talking_shell", new Item.Settings().maxCount(1).rarity(Rarity.RARE), 20 * 60, Curios::listen);
    /** Маска: для вільних тіней ти свій, а на ярмарку віддають дешевше. */
    public static final Item MASK = Registry.register(Registries.ITEM, ShadowSelf.id("lost_mask"), new Mask(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));

    public static final Block JAR = Registry.register(Registries.BLOCK, ShadowSelf.id("moth_jar"), new MothJar(AbstractBlock.Settings.create()
            .mapColor(MapColor.ORANGE).strength(0.3f).sounds(BlockSoundGroup.GLASS).luminance(s -> 14).nonOpaque().noCollision().breakInstantly()));
    public static final Item JAR_ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("moth_jar"), new BlockItem(JAR, new Item.Settings().rarity(Rarity.UNCOMMON)) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            words(tooltip, "moth_jar");
        }
    });

    private static final Map<UUID, Integer> QUIET = new HashMap<>();
    private static final Map<UUID, Deque<Step>> TRAILS = new HashMap<>();

    private record Step(Vec3d at, float yaw, float health, net.minecraft.registry.RegistryKey<World> world) {
    }

    private Curios() {
    }

    static void init() {
        MothJar.init();
        Toy.init();
    }

    static void clear() {
        QUIET.clear();
        TRAILS.clear();
    }

    // ---- Предмети ----

    /** Те, що їдять або пʼють: окрім звичайного, повертає ще й темну шкалу - на частку energy. */
    static Item food(String name, int hunger, float rich, boolean drink, float energy, StatusEffectInstance... effects) {
        net.minecraft.component.type.FoodComponent.Builder b = new net.minecraft.component.type.FoodComponent.Builder().nutrition(hunger).saturationModifier(rich).alwaysEdible();
        for (StatusEffectInstance e : effects) b.statusEffect(e, 1);
        return Registry.register(Registries.ITEM, ShadowSelf.id(name), new Item(new Item.Settings().food(b.build()).maxCount(drink ? 16 : 64)) {
            @Override
            public ItemStack finishUsing(ItemStack stack, World world, net.minecraft.entity.LivingEntity user) {
                if (user instanceof ServerPlayerEntity p) {
                    ShadowData d = ShadowData.get(p);
                    d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * energy);
                }
                return super.finishUsing(stack, world, user);
            }

            @Override
            public net.minecraft.util.UseAction getUseAction(ItemStack stack) {
                return drink ? net.minecraft.util.UseAction.DRINK : net.minecraft.util.UseAction.EAT;
            }

            @Override
            public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
                words(tooltip, name);
            }
        });
    }

    private static Item plain(String name, Item.Settings s) {
        return Registry.register(Registries.ITEM, ShadowSelf.id(name), new Item(s) {
            @Override
            public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
                words(tooltip, name);
            }
        });
    }

    static Item item(String name, Item.Settings s, int rest, BiPredicate<ServerPlayerEntity, ItemStack> use) {
        return Registry.register(Registries.ITEM, ShadowSelf.id(name), new Item(s) {
            @Override
            public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
                ItemStack stack = user.getStackInHand(hand);
                if (!(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(stack);
                if (!use.test(p, stack)) return TypedActionResult.fail(stack);
                if (rest > 0 && !p.isCreative()) p.getItemCooldownManager().set(this, rest);
                return TypedActionResult.success(stack);
            }

            @Override
            public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
                words(tooltip, name);
            }
        });
    }

    static void words(List<Text> tooltip, String name) {
        tooltip.add(Text.translatable("tooltip.shadowself." + name).formatted(Formatting.GRAY));
        ModItems.lore(tooltip, name);
    }

    private static class Mask extends Item implements Equipment {
        Mask(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            return equipAndSwap(this, world, user, hand);
        }

        @Override
        public EquipmentSlot getSlotType() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            words(tooltip, "lost_mask");
        }
    }

    // ---- Що вони роблять ----

    public static boolean masked(LivingEntity p) {
        return p.getEquippedStack(EquipmentSlot.HEAD).isOf(MASK);
    }

    static boolean lantern(LivingEntity p) {
        return p.getMainHandStack().isOf(LANTERN) || p.getOffHandStack().isOf(LANTERN);
    }

    static void freed(ServerPlayerEntity p) {
        ShadowLogic.sound(p, ModSounds.SOUL, 1.2f);
    }

    static void tick(ServerPlayerEntity p) {
        if (p.age % 20 == 0) { // слід позаду: дванадцять секунд
            Deque<Step> t = TRAILS.computeIfAbsent(p.getUuid(), k -> new ArrayDeque<>());
            if (!p.isAlive()) t.clear();
            else if (p.isOnGround() || p.isTouchingWater()) t.addLast(new Step(p.getPos(), p.getYaw(), p.getHealth(), p.getWorld().getRegistryKey()));
            while (t.size() > 12) t.removeFirst();
        }
        if ((p.getMainHandStack().isOf(BALLOON) || p.getOffHandStack().isOf(BALLOON)) && !p.isOnGround() && p.age % 4 == 0) p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING, 10, 0, true, false, false));
        Integer until = QUIET.get(p.getUuid());
        if (until == null) return;
        if (p.getServer().getTicks() > until) {
            QUIET.remove(p.getUuid());
            ShadowLogic.say(p, p.getEquippedStack(EquipmentSlot.HEAD).isOf(Straw.BRIM) ? "hat_moves" : "hush_over");
            return;
        }
        if (p.age % 4 == 0) for (MobEntity m : p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(28), m -> m.getTarget() == p && m.getMaxHealth() < 100)) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
        if (p.age % 10 == 0) for (WardenEntity w : p.getServerWorld().getEntitiesByClass(WardenEntity.class, p.getBoundingBox().expand(28), e -> true)) w.removeSuspect(p);
        if (p.age % 8 == 0) p.getServerWorld().spawnParticles(ModParticles.WISP, p.getX(), p.getY() + 0.1, p.getZ(), 1, 0.4, 0.05, 0.4, 0);
    }

    /** Щезнути з очей на стільки тіків. */
    static void hide(ServerPlayerEntity p, int ticks) {
        QUIET.put(p.getUuid(), p.getServer().getTicks() + ticks);
    }

    public static boolean quiet(ServerPlayerEntity p) {
        return QUIET.containsKey(p.getUuid());
    }

    private static boolean rewind(ServerPlayerEntity p, ItemStack stack) {
        Deque<Step> t = TRAILS.get(p.getUuid());
        Step s = t == null ? null : t.peekFirst();
        ShadowData d = ShadowData.get(p);
        if (s == null || s.world != p.getWorld().getRegistryKey() || t.size() < 4 || s.at.squaredDistanceTo(p.getPos()) > 160 * 160 || d.fighting() && s.at.squaredDistanceTo(d.boss.getPos()) > 60 * 60) {
            ShadowLogic.say(p, "yesterday_none");
            return false;
        }
        if (p.hasVehicle()) p.stopRiding();
        ShadowLogic.puddle(p, 1.3f, 26);
        ShadowLogic.puff(p, 16);
        List<Vec3d> way = new ArrayList<>();
        for (Step k : t) way.add(k.at);
        for (int i = 0; i + 1 < way.size(); i++) for (int j = 0; j < 4; j++) { // слід, яким він повернувся
            Vec3d at = way.get(i).lerp(way.get(i + 1), j / 4.0);
            p.getServerWorld().spawnParticles(ModParticles.RISE, at.x, at.y + 0.2, at.z, 1, 0.1, 0.1, 0.1, 0);
        }
        p.networkHandler.requestTeleport(s.at.x, s.at.y, s.at.z, s.yaw, p.getPitch());
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified = true;
        p.fallDistance = 0;
        p.extinguish();
        if (s.health > p.getHealth()) p.setHealth(s.health);
        t.clear();
        ShadowLogic.puddle(p, 1.3f, 26);
        ShadowLogic.sound(p, ModSounds.MORPH, 0.6f);
        Lore.say(p, Lore.Line.YESTERDAY);
        stack.damage(1, p, p.getMainHandStack() == stack ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return true;
    }

    private static final String[] PLACES = {"village_plains", "stronghold", "ancient_city", "trial_chambers", "mansion", "monument", "buried_treasure", "desert_pyramid", "jungle_pyramid"};

    /** Мушля називає сторону світу й кроки до чогось одного: щоразу до іншого. */
    private static boolean listen(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld w = p.getServerWorld();
        if (w.getRegistryKey() != World.OVERWORLD) {
            ShadowLogic.say(p, "shell_silent");
            return false;
        }
        Registry<Structure> all = w.getRegistryManager().get(RegistryKeys.STRUCTURE);
        int from = p.getRandom().nextInt(PLACES.length);
        for (int i = 0; i < PLACES.length; i++) { // шукає лише поблизу, тож гра не завмирає; не знайшлося одного - питає про інше
            String name = PLACES[(from + i * 4) % PLACES.length];
            Optional<net.minecraft.registry.entry.RegistryEntry.Reference<Structure>> s = all.getEntry(RegistryKey.of(RegistryKeys.STRUCTURE, Identifier.ofVanilla(name)));
            if (s.isEmpty()) continue;
            var found = w.getChunkManager().getChunkGenerator().locateStructure(w, RegistryEntryList.of(s.get()), p.getBlockPos(), 7, false);
            if (found == null) continue;
            BlockPos at = found.getFirst();
            double dx = at.getX() - p.getX(), dz = at.getZ() - p.getZ();
            int side = Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8), far = (int) (Math.round(Math.hypot(dx, dz) / 50) * 50);
            p.sendMessage(Text.translatable("msg.shadowself.shell", Text.translatable("msg.shadowself.shell.side." + side), Math.max(50, far), Text.translatable("msg.shadowself.shell." + name)).withColor(0x9FD8E0), false);
            p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS, net.minecraft.sound.SoundCategory.PLAYERS, 1, 1.3f);
            return true;
        }
        ShadowLogic.say(p, "shell_nothing");
        return true;
    }
}
