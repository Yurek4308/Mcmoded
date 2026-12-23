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
    /** Технічний предмет: лише картинка для стріли тіні. */
    public static final Item BOLT = register("shadow_bolt", new Item(new Item.Settings()));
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
                }).build());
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
        }
    }
}
