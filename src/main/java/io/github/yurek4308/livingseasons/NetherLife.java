package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** What the seasons do in the Nether: ash storms and the ash they leave, and more fungi in the time of spores. */
public final class NetherLife {
	/** A place counts as open when there is this much air above it. Houses and tunnels are lower. */
	public static final int OPEN_HEIGHT = 8;
	private static final int ROLL_INTERVAL = 100;
	/** One storm in so many rolls: about every 25 minutes in autumn and every three hours otherwise. */
	private static final float ROLLS_IN_AUTUMN = 300.0F;
	private static final float ROLLS_OTHERWISE = 2200.0F;
	private static final int SHORTEST = 2400;
	private static final int LONGEST = 5400;
	private static final int RADIUS = 28;
	private static final int REACH_UP = 18;
	private static final int REACH_DOWN = 26;
	private static final int FLAKES = 3;
	private static final int DEEPEST = 3;
	private static final float SETTLES_FROM = 0.6F;
	private static final int GROWTH_INTERVAL = 30;
	private static final int ENOUGH_PLANTS = 6;

	private NetherLife() {
	}

	static void init() {
		ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
			if (NetherTime.isHere(to)) {
				player.displayClientMessage(Component.translatable("livingseasons.message.nether." + NetherTime.now().id), true);
			}
		});
	}

	static void tick(@Nullable ServerLevel level) {
		if (level == null || level.players().isEmpty() || !NetherTime.isHere(level)) {
			return;
		}
		RandomSource random = level.getRandom();
		float ash = NetherTime.ASH.strength();
		if (level.getGameTime() % ROLL_INTERVAL == 0L && SeasonConfig.get().ashStorms && !Happening.ASH_STORM.isOn(level)
				&& Happenings.roll(random, Mth.lerp(ash, ROLLS_OTHERWISE, ROLLS_IN_AUTUMN))) {
			startStorm(level);
		}
		if (Happening.ASH_STORM.strength(level, 0.0F) > SETTLES_FROM) {
			for (ServerPlayer player : level.players()) {
				for (int i = 0; i < FLAKES; i++) {
					settle(level, near(player, random), random);
				}
			}
		}
		if (level.getGameTime() % GROWTH_INTERVAL == 0L && random.nextFloat() < NetherTime.SPORES.strength()) {
			ServerPlayer player = level.players().get(random.nextInt(level.players().size()));
			sprout(level, near(player, random), random);
		}
	}

	static void startStorm(ServerLevel level) {
		Happenings.start(level.getServer(), Happening.ASH_STORM, SHORTEST + level.getRandom().nextInt(LONGEST - SHORTEST));
	}

	private static BlockPos near(ServerPlayer player, RandomSource random) {
		return player.blockPosition().offset(random.nextInt(RADIUS * 2 + 1) - RADIUS, REACH_UP, random.nextInt(RADIUS * 2 + 1) - RADIUS);
	}

	/** The first free block above the ground below this one, or null. There is no map of heights for a world with a roof. */
	@Nullable
	private static BlockPos floorBelow(ServerLevel level, BlockPos from) {
		if (!Snow.isLoaded(level, from.getX(), from.getZ())) {
			return null;
		}
		BlockPos.MutableBlockPos pos = from.mutable();
		boolean free = false;
		for (int i = 0; i < REACH_UP + REACH_DOWN && pos.getY() > level.getMinBuildHeight(); i++) {
			boolean passes = !level.getBlockState(pos).blocksMotion() && level.getFluidState(pos).isEmpty();
			if (free && !passes) {
				return level.getFluidState(pos).isEmpty() ? pos.above() : null;
			}
			free = passes;
			pos.move(Direction.DOWN);
		}
		return null;
	}

	/** Whether the wind and everything it carries can get here. */
	public static boolean isOpen(Level level, BlockPos pos) {
		BlockPos.MutableBlockPos above = pos.mutable();
		for (int i = 0; i < OPEN_HEIGHT; i++) {
			if (level.getBlockState(above.move(Direction.UP)).blocksMotion()) {
				return false;
			}
		}
		return true;
	}

	/** Lets a flake of ash come down from here. It only stays on wild ground in the open. */
	public static boolean settle(ServerLevel level, BlockPos from, RandomSource random) {
		BlockPos pos = floorBelow(level, from);
		if (pos == null || !level.getBlockState(pos.below()).is(SeasonTags.ASH_SETTLES) || !isOpen(level, pos)) {
			return false;
		}
		BlockState there = level.getBlockState(pos);
		BlockState ash = WonderBlocks.ASH.defaultBlockState().setValue(AshBlock.BLOWN, true);
		if (there.is(WonderBlocks.ASH)) {
			int layers = there.getValue(AshBlock.LAYERS);
			if (!there.getValue(AshBlock.BLOWN) || layers >= DEEPEST || random.nextInt(layers + 1) != 0) {
				return false;
			}
			ash = ash.setValue(AshBlock.LAYERS, layers + 1);
		} else if (!there.isAir() || !ash.canSurvive(level, pos)) {
			return false;
		}
		return level.setBlockAndUpdate(pos, ash);
	}

	/** Fungi and roots come up on nylium of any kind, until there are enough of them. */
	static void sprout(ServerLevel level, BlockPos from, RandomSource random) {
		BlockPos pos = floorBelow(level, from);
		if (pos == null || !isOpen(level, pos) || !level.getChunkAt(pos).getBlockEntities().isEmpty()) {
			return;
		}
		BlockPos ground = pos.below();
		BlockState nylium = level.getBlockState(ground);
		if (!nylium.is(BlockTags.NYLIUM) || !(nylium.getBlock() instanceof BonemealableBlock growing) || !growing.isValidBonemealTarget(level, ground, nylium)) {
			return;
		}
		int plants = 0;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
			BlockState state = level.getBlockState(near);
			plants += !state.isAir() && !state.blocksMotion() ? 1 : 0;
		}
		if (plants < ENOUGH_PLANTS) {
			growing.performBonemeal(level, random, ground, nylium);
		}
	}
}
