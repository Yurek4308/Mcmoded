package io.github.yurek4308.livingseasons;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A ball of lightning behind glass, to be thrown. */
public class BottledLightningItem extends TipItem {
	public BottledLightningItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5F, 0.6F);
		if (!level.isClientSide) {
			BottledLightningEntity bottle = new BottledLightningEntity(level, player);
			bottle.setItem(stack);
			bottle.shootFromRotation(player, player.getXRot(), player.getYRot(), -10.0F, 0.9F, 0.6F);
			level.addFreshEntity(bottle);
		}
		player.awardStat(Stats.ITEM_USED.get(this));
		stack.consume(1, player);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}
}
