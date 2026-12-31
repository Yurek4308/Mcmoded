package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The stove of a bath house: stones heaped over a firebox. Fired with wood like a fireplace, it makes its room very hot, and
 * water thrown on the hot stones goes up in a cloud of steam. Whoever sits in the steam warms through: a cold goes, and for a
 * while afterwards one is full of strength.
 */
public class SaunaStoveBlock extends FireplaceBlock {
	public static final MapCodec<SaunaStoveBlock> CODEC = simpleCodec(SaunaStoveBlock::new);
	/** Hotter than any fire: a fireplace gives 18. */
	public static final float HEAT = 22.0F;
	/** How long a ladle of water steams, in ticks. */
	public static final int STEAMS = 600;
	/** Stoves steaming now, and till when. */
	private static final Map<Long, Long> STEAMING = new HashMap<>();

	public SaunaStoveBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	/** Water on the hot stones. */
	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		boolean bucket = stack.is(Items.WATER_BUCKET);
		boolean bottle = stack.is(Items.POTION) && stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
		if (!bucket && !bottle) {
			return super.useItemOn(stack, state, level, pos, player, hand, hit);
		}
		if (!state.getValue(LIT)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (level instanceof ServerLevel server) {
			steam(server, pos, bucket ? 2 : 1);
			if (!player.isCreative()) {
				player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(bucket ? Items.BUCKET : Items.GLASS_BOTTLE)));
			}
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	/** A cloud of steam off the stones, and the hiss of it. */
	public static void steam(ServerLevel level, BlockPos pos, int ladles) {
		long until = level.getGameTime() + (long) STEAMS * ladles;
		STEAMING.merge(key(level, pos), until, Math::max);
		level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.8F);
		level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 24 * ladles, 0.4, 0.3, 0.4, 0.04);
	}

	private static long key(Level level, BlockPos pos) {
		return pos.asLong();
	}

	/** Whether this stove still steams. */
	public static boolean isSteaming(Level level, BlockPos pos) {
		Long until = STEAMING.get(key(level, pos));
		return until != null && until > level.getGameTime() && level.getBlockState(pos).getBlock() instanceof SaunaStoveBlock
				&& level.getBlockState(pos).getValue(LIT);
	}

	/** Steam keeps rising from the stones while it lasts. */
	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		STEAMING.entrySet().removeIf(entry -> entry.getValue() <= now);
		if (now % 10L != 0L) {
			return;
		}
		for (Long packed : STEAMING.keySet()) {
			BlockPos pos = BlockPos.of(packed);
			if (level.isLoaded(pos) && isSteaming(level, pos)) {
				level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 3, 0.5, 0.4, 0.5, 0.02);
			}
		}
	}

	static void forget() {
		STEAMING.clear();
	}
}
