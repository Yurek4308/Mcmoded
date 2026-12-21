package io.github.yurek4308.livingseasons;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Crushed in the hand, it makes its bearer as light as a falling star for a short while. Handy above the void. */
public class StarShardItem extends TipItem {
	public static final int LIGHT_TICKS = 400;
	private static final int PAUSE = 20;

	public StarShardItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel server) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, LIGHT_TICKS));
			server.playSound(null, player.blockPosition(), SeasonSounds.STAR_CHIME, SoundSource.PLAYERS, 0.6F, 1.25F);
			server.sendParticles(WonderBlocks.GLITTER_PARTICLE, player.getX(), player.getY() + 1.0, player.getZ(), 26, 0.35, 0.6, 0.35, 0.05);
			stack.consume(1, player);
		}
		player.awardStat(Stats.ITEM_USED.get(this));
		player.getCooldowns().addCooldown(this, PAUSE);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}
}
