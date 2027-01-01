package ua.shadowself;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

public class ModItems {
    public static final Item ESSENCE = register("shadow_essence", new EssenceItem(new Item.Settings().rarity(Rarity.RARE)));
    public static final Item DARK_MATTER = register("dark_matter", new DarkMatterItem(new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));
    public static final Item CORE = register("shadow_core", new CoreItem(new Item.Settings().rarity(Rarity.EPIC).fireproof()));
    public static final Item RIFT_KEY = register("rift_key", new RiftKeyItem(new Item.Settings().maxCount(16).rarity(Rarity.RARE)));
    /** Серце глибокого розлому: із чотирьох складають печатку Володаря. */
    public static final Item HEART = register("rift_heart", new Item(new Item.Settings().maxCount(16).rarity(Rarity.EPIC).fireproof()) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.rift_heart").formatted(Formatting.GRAY));
            lore(tooltip, "heart");
        }
    });
    public static final Item LORD_SEAL = register("lord_seal", new SealItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));
    /** Вирвана сторінка: дописує в літопис чужий запис. */
    public static final Item PAGE = register("chronicle_page", new PageItem(new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON)));
    public static final Item WELL = register("shadow_well", new net.minecraft.item.BlockItem(ModBlocks.WELL, new Item.Settings().rarity(Rarity.RARE)) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.well").formatted(Formatting.GRAY));
            lore(tooltip, "well");
        }
    });
    /** Технічний предмет: лише картинка для стріли тіні. */
    public static final Item BOLT = register("shadow_bolt", new Item(new Item.Settings()));
    /** Технічний предмет: значки досягнень із картинок меню. */
    public static final Item SIGN = register("sign", new Item(new Item.Settings()));
    public static final Item[] WEAPONS = new Item[ShadowWeapon.values().length];

    static {
        for (ShadowWeapon w : ShadowWeapon.values()) {
            WEAPONS[w.ordinal()] = register("shadow_" + w.id, new ShadowWeaponItem(w));
        }
    }

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, ShadowSelf.id(name), item);
    }

    public static void init() {
        Registry.register(Registries.ITEM_GROUP, ShadowSelf.id("main"), FabricItemGroup.builder()
                .icon(() -> new ItemStack(ESSENCE))
                .displayName(Text.translatable("itemGroup.shadowself"))
                .entries((ctx, entries) -> {
                    entries.add(ESSENCE);
                    entries.add(DARK_MATTER);
                    entries.add(CORE);
                    entries.add(RIFT_KEY);
                    entries.add(HEART);
                    entries.add(LORD_SEAL);
                    entries.add(PAGE);
                    entries.add(WELL);
                    for (Angling.Catch c : Angling.Catch.values()) if (c.item != null) entries.add(c.item);
                    for (Item i : new Item[]{Curios.SCRAP, Curios.EYE, Curios.BELL, Curios.LANTERN, Curios.YESTERDAY, Curios.HUSH, Curios.SHELL, Curios.MASK, Curios.JAR_ITEM, HouseCandle.ITEM, HoundBed.ITEM,
                            Curios.TOKEN, Curios.BALLOON, Curios.CRACKER, Curios.FOG_CANDY, Curios.HONEY_APPLE, Curios.STAR_COOKIE, Curios.UZVAR}) entries.add(i);
                    for (Item i : Toy.ITEMS) entries.add(i);
                    entries.add(ChessTable.ITEM);
                    entries.add(StarJar.ITEM);
                    entries.add(NightTrain.TICKET);
                    entries.add(Sightless.EAR);
                    entries.add(Stalker.EXTRA);
                    entries.add(FalseLight.ITEM);
                    entries.add(Commune.EMBER);
                    for (Item i : new Item[]{Feud.OATH, Tracker.TAIL, Brood.FEATHER, Veiled.HALF, Siege.HORN, Hush.THROAT, Rime.HOLE, Straw.BRIM, Dice.BONES, Brolly.ITEM, Whistle.ITEM, Reckoner.ABACUS, Limner.TOOL, Lune.TEAR, Uprain.BOTTLE, Nameless.THREAD, Islet.JAR, Stilter.STILTS, Gloam.BUCKET, Vane.ITEM, Diver.HELMET, Twain.APPLE, Smithy.MALLET, Squall.WHIP, Curator.LENS, Rope.ITEM, Isle.HIDE_ITEM, Burden.CRADLE, Burden.HALF}) entries.add(i);
                    for (Orchard.Fruit f : Orchard.Fruit.values()) entries.add(f.item);
                    AbyssBlocks.ITEMS.forEach(entries::add);
                }).build());
    }

    /** Рядок лору під описом предмета. */
    static void lore(List<Text> tooltip, String id) {
        tooltip.add(Text.translatable("flavor.shadowself." + id).formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
    }

    private static class PageItem extends Item {
        PageItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (user instanceof ServerPlayerEntity p) {
                p.getItemCooldownManager().set(this, 20);
                ShadowLogic.sound(p, net.minecraft.sound.SoundEvents.ITEM_BOOK_PAGE_TURN, 0.8f);
                if (!Lore.found(p)) { // усе вже прочитано: чорнило самої сторінки теж чогось варте
                    ShadowLogic.say(p, "page_known");
                    ShadowLogic.addXp(p, ShadowData.get(p), 60);
                    ShadowLogic.puff(p, 12);
                }
                if (!p.getAbilities().creativeMode) stack.decrement(1);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.page").formatted(Formatting.GRAY));
            lore(tooltip, "page");
        }
    }

    private static class EssenceItem extends Item {
        EssenceItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (user instanceof ServerPlayerEntity p) {
                ShadowData d = ShadowData.get(p);
                d.energy = Math.min(d.maxEnergy(), d.energy + 30);
                ShadowLogic.addXp(p, d, 40);
                ShadowLogic.puff(p, 20);
                if (!p.getAbilities().creativeMode) stack.decrement(1);
                p.getItemCooldownManager().set(this, 10);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.essence").formatted(Formatting.GRAY));
            lore(tooltip, "essence");
        }
    }

    /** Ядро тіні: прокидає ту зброю, форму якої зараз тримає тінь. */
    private static class CoreItem extends Item {
        CoreItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (user instanceof ServerPlayerEntity p) {
                ShadowData d = ShadowData.get(p);
                p.getItemCooldownManager().set(this, 12);
                if (d.weapon < 0) ShadowLogic.say(p, "awake_hold");
                else Special.awaken(p, d, ShadowWeapon.values()[d.weapon]);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.core").formatted(Formatting.GRAY));
            tooltip.add(Text.translatable("tooltip.shadowself.core2").formatted(Formatting.GRAY));
            lore(tooltip, "core");
        }
    }

    /** Осколок розлому: відкриває розлом просто перед гравцем будь-якої пори. */
    private static class RiftKeyItem extends Item {
        RiftKeyItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (user instanceof ServerPlayerEntity p) {
                p.getItemCooldownManager().set(this, 20);
                if (Rifts.call(p) && !p.getAbilities().creativeMode) stack.decrement(1);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.rift_key").formatted(Formatting.GRAY));
            lore(tooltip, "key");
        }
    }

    private static class SealItem extends Item {
        SealItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (user instanceof ServerPlayerEntity p) {
                p.getItemCooldownManager().set(this, 40);
                if (Rifts.summon(p) && !p.getAbilities().creativeMode) stack.decrement(1);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override
        public boolean hasGlint(ItemStack stack) {
            return true;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.lord_seal").formatted(Formatting.GRAY));
            tooltip.add(Text.translatable("tooltip.shadowself.lord_seal.back").formatted(Formatting.GRAY));
            lore(tooltip, "seal");
        }
    }

    private static class DarkMatterItem extends Item {
        DarkMatterItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            user.setCurrentHand(hand);
            return TypedActionResult.consume(user.getStackInHand(hand));
        }

        @Override
        public UseAction getUseAction(ItemStack stack) {
            return UseAction.DRINK;
        }

        @Override
        public int getMaxUseTime(ItemStack stack, LivingEntity user) {
            return 32;
        }

        @Override
        public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
            if (user instanceof ServerPlayerEntity p) {
                ShadowData d = ShadowData.get(p);
                d.energy = d.maxEnergy();
                ShadowLogic.addXp(p, d, 60);
                p.addStatusEffect(new StatusEffectInstance(ModEffects.GROWTH, 20 * 60 * 5, 0, false, false, true));
                ShadowLogic.puff(p, 40);
                if (!p.getAbilities().creativeMode) {
                    stack.decrement(1);
                    ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                    if (stack.isEmpty()) return bottle;
                    if (!p.getInventory().insertStack(bottle)) p.dropItem(bottle, false);
                }
            }
            return stack;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.dark_matter").formatted(Formatting.GRAY));
            lore(tooltip, "matter");
        }
    }
}
