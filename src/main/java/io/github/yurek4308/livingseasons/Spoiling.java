package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Food that goes off in the heat, if the settings want it. Raw meat and fish in the inventory turn bad now and then on hot days. Ice,
 * snow or an icicle carried along keeps them fresh much longer. What can spoil is the item tag livingseasons:perishable.
 */
public final class Spoiling {
	public static final TagKey<Item> PERISHABLE = TagKey.create(Registries.ITEM, LivingSeasons.id("perishable"));
	public static final TagKey<Item> KEEPS_COOL = TagKey.create(Registries.ITEM, LivingSeasons.id("keeps_food_cool"));
	/** Above this, felt on the body, food begins to go off. */
	private static final float WARM = 24.0F;

	private Spoiling() {
	}

	/** Every twenty seconds: on a hot day perhaps one piece goes bad. */
	static void tick(ServerPlayer player) {
		if (!SeasonConfig.get().foodSpoils || player.isCreative() || player.isSpectator()) {
			return;
		}
		float heat = Body.feltBy(player) - WARM;
		if (heat <= 0.0F) {
			return;
		}
		boolean cooled = false;
		for (int slot = 0; slot < player.getInventory().getContainerSize() && !cooled; slot++) {
			cooled = player.getInventory().getItem(slot).is(KEEPS_COOL);
		}
		// About once an hour of play at 30 degrees, every ten minutes in the worst heat; ice makes it six times rarer.
		float chance = Math.min(0.08F, heat * 0.0015F) / (cooled ? 6.0F : 1.0F);
		if (player.getRandom().nextFloat() >= chance) {
			return;
		}
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(PERISHABLE)) {
				stack.shrink(1);
				player.getInventory().placeItemBackInInventory(new ItemStack(Items.ROTTEN_FLESH));
				player.displayClientMessage(Component.translatable("livingseasons.food_spoiled"), true);
				return;
			}
		}
	}
}
