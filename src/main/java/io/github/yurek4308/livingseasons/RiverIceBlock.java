package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Thin river ice. It holds a walking player, but cracks and breaks under a sprint or a hard landing. */
public class RiverIceBlock extends IceBlock {
	public static final int MAX_CRACKS = 3;
	public static final IntegerProperty CRACKS = IntegerProperty.create("cracks", 0, MAX_CRACKS);

	public RiverIceBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(CRACKS, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CRACKS);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!level.isClientSide && entity instanceof Player player && SeasonConfig.get().thinIce && !player.isCreative() && !player.isSpectator()) {
			// In the weeks when the ice is new or about to go, it creaks and cracks under anybody on it, all the sooner under heavy armour.
			// Whoever sneaks spreads the weight and stays safe.
			boolean thin = isThin();
			int odds = player.isSprinting() ? thin ? 2 : 3 : thin ? Math.max(40, 220 - player.getArmorValue() * 8) : 0;
			if (odds > 0 && level.getRandom().nextInt(odds) == 0) {
				BlockPos beside = pos.offset(level.getRandom().nextInt(3) - 1, 0, level.getRandom().nextInt(3) - 1);
				crack(level, beside, false);
				crack(level, pos, true);
			}
		}
		super.stepOn(level, pos, state, entity);
	}

	/** Whether the ice is still thin, in its first weeks, or thin again, before and during a thaw. */
	public static boolean isThin() {
		if (!SeasonClock.isRunning()) {
			return false;
		}
		Phase phase = SeasonClock.phase();
		float year = SeasonClock.year();
		return phase == Phase.FIRST_THAW || phase == Phase.WINTER_THAW || phase == Phase.FIRST_FROSTS || year > 3.0F && year < 3.12F;
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
		super.fallOn(level, state, pos, entity, distance);
		if (!level.isClientSide && distance > (isThin() ? 1.0F : 2.5F) && entity instanceof Player && SeasonConfig.get().thinIce) {
			shatter(level, pos);
		}
	}

	/** One more crack. Cracked through, the ice breaks if it may. */
	public static void crack(Level level, BlockPos pos, boolean mayBreak) {
		BlockState state = level.getBlockState(pos);
		if (!state.is(SeasonBlocks.RIVER_ICE)) {
			return;
		}
		int cracks = state.getValue(CRACKS);
		if (cracks < MAX_CRACKS) {
			level.setBlockAndUpdate(pos, state.setValue(CRACKS, cracks + 1));
			level.playSound(null, pos, SeasonSounds.ICE_CRACK, SoundSource.BLOCKS, 1.0F, 1.1F - cracks * 0.12F);
		} else if (mayBreak) {
			shatter(level, pos);
		}
	}

	private static void shatter(Level level, BlockPos pos) {
		// Event 2001 shows the block breaking, with its sound.
		level.levelEvent(2001, pos, Block.getId(level.getBlockState(pos)));
		level.playSound(null, pos, SeasonSounds.ICE_BREAK, SoundSource.BLOCKS, 1.0F, 0.9F + level.getRandom().nextFloat() * 0.2F);
		level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return new ItemStack(Blocks.ICE);
	}
}
