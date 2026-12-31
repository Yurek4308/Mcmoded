package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A flag on a pole to mark a course: for a sled race, a ski run, a race on skates or on foot. Passing one flag starts the
 * clock, passing another at least sixteen blocks away stops it; the best time is kept as a record.
 */
public class RaceFlagBlock extends Block {
	public static final MapCodec<RaceFlagBlock> CODEC = simpleCodec(RaceFlagBlock::new);
	private static final VoxelShape SHAPE = Block.box(7.0, 0.0, 7.0, 9.0, 16.0, 9.0);
	/** A course shorter than this does not count. */
	public static final double SHORTEST = 16.0;
	/** A run longer than this is given up. */
	public static final int LONGEST = 2400;

	private record Start(BlockPos flag, long tick) {
	}

	private static final Map<UUID, Start> RUNNING = new HashMap<>();

	public RaceFlagBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	/** Looked at a few times a second: whether a player passes a flag. */
	static void tick(ServerPlayer player) {
		BlockPos feet = player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
			if (player.level().getBlockState(pos).getBlock() instanceof RaceFlagBlock) {
				pass(player, pos.immutable(), player.level().getGameTime());
				return;
			}
		}
	}

	/** A player passes a flag: the end of a run, if one was going from another flag far enough away, and the start of the next. */
	public static float pass(ServerPlayer player, BlockPos flag, long now) {
		Start start = RUNNING.get(player.getUUID());
		float seconds = -1.0F;
		if (start != null && !start.flag.equals(flag)) {
			long ticks = now - start.tick;
			if (ticks <= LONGEST && Math.sqrt(start.flag.distSqr(flag)) >= SHORTEST) {
				seconds = ticks / 20.0F;
				boolean best = Records.offer(player, Records.RACE, seconds, true, false);
				player.displayClientMessage(Component.translatable(best ? "livingseasons.message.race_best" : "livingseasons.message.race_time",
						Records.format(Records.RACE, seconds), Records.format(Records.RACE, Records.of(player).getOrDefault(Records.RACE, seconds))), true);
				player.serverLevel().playSound(null, flag, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.8F, best ? 1.6F : 1.2F);
				SeasonTriggers.happened(player, "race");
			}
		}
		if (start == null || !start.flag.equals(flag)) {
			RUNNING.put(player.getUUID(), new Start(flag, now));
			if (seconds < 0.0F) {
				player.displayClientMessage(Component.translatable("livingseasons.message.race_start"), true);
			}
		}
		return seconds;
	}

	static void forget() {
		RUNNING.clear();
	}
}
