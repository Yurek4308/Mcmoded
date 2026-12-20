package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Something to wear against the frost or the heat. Using it puts it on and hands back what was worn before. */
public final class ClothesItem extends Item {
	private final String id;
	/** Where it is worn. */
	public final Clothes place;
	/** How much it keeps out the cold, in points of {@link Body#DEGREES_PER_WARMTH} degrees. */
	public final float warmth;
	/** How many more degrees of heat one can stand in it. Warm clothes have less than none. */
	public final float airy;
	/** The colour until somebody dyes it. */
	public final int color;

	ClothesItem(String id, Clothes place, float warmth, float airy, int color, Properties properties) {
		super(properties);
		this.id = id;
		this.place = place;
		this.warmth = warmth;
		this.airy = airy;
		this.color = color;
	}

	public boolean isLight() {
		return airy > 0.0F;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (!level.isClientSide) {
			ItemStack before = Wardrobe.worn(player, place);
			if (player.containerMenu instanceof WardrobeMenu || ItemStack.matches(before, held)) {
				// An open wardrobe holds a copy of what is worn and would write it back.
				return InteractionResultHolder.fail(held);
			}
			Wardrobe.wear(player, place, held.copyWithCount(1));
			held.consume(1, player);
			level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
			if (held.isEmpty()) {
				return InteractionResultHolder.success(before);
			}
			if (!before.isEmpty()) {
				player.getInventory().placeItemBackInInventory(before);
			}
		}
		return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
	}

	@Override
	public boolean isEnchantable(ItemStack stack) {
		return stack.getMaxStackSize() == 1;
	}

	@Override
	public int getEnchantmentValue() {
		return 15;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		if (warmth > 0.0F) {
			lines.add(Component.translatable("livingseasons.clothes.warmth", Math.round(warmth * Body.DEGREES_PER_WARMTH)).withStyle(ChatFormatting.GOLD));
		}
		if (airy > 0.0F) {
			lines.add(Component.translatable("livingseasons.clothes.airy", Math.round(airy)).withStyle(ChatFormatting.AQUA));
		}
		lines.add(Component.translatable("livingseasons.clothes." + id).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("livingseasons.clothes.use").withStyle(ChatFormatting.DARK_GRAY));
	}
}
