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

/** A hat, scarf, pair of mittens or pair of boots. Using it puts it on and hands back what was worn before. */
public final class ClothesItem extends Item {
	public final Clothes kind;

	ClothesItem(Clothes kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (!level.isClientSide) {
			ItemStack before = Wardrobe.worn(player, kind);
			Wardrobe.wear(player, kind, held.copyWithCount(1));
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
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("livingseasons.clothes.warmth", Math.round(kind.warmth * Body.DEGREES_PER_WARMTH))
				.withStyle(ChatFormatting.GOLD));
		lines.add(Component.translatable("livingseasons.clothes." + kind.id).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("livingseasons.clothes.use").withStyle(ChatFormatting.DARK_GRAY));
	}
}
