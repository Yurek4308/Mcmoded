package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/** What the seasons do in the End: storms of falling stars that calm the endermen, and chorus trees that spread while they bloom. */
public final class EndLife {
	private static final int ROLL_INTERVAL = 100;
	/** One storm in so many rolls: about every half an hour in the starry months and every three hours otherwise. */
	private static final float ROLLS_STARRY = 380.0F;
	private static final float ROLLS_OTHERWISE = 2200.0F;
	private static final int SHORTEST = 3000;
	private static final int LONGEST = 6000;
	/** Ticks between two stars for each player in the middle of a storm. */
	private static final int STAR_INTERVAL = 40;
	private static final int MOST_STARS = 16;
	private static final int NEAREST = 7;
	private static final int FARTHEST = 46;
	private static final float CALM_FROM = 0.25F;
	private static final int CALM_INTERVAL = 20;
	private static final int CALM_REACH = 64;
	private static final int SPROUT_INTERVAL = 50;
	private static final int SPROUT_REACH = 40;
	private static final int GROVE = 7;
	private static final int MOST_STEMS = 5;

	private EndLife() {
	}

	static void init() {
		ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
			if (EndTime.isHere(to)) {
				player.displayClientMessage(Component.translatable(Happening.STAR_STORM.isOn(to) ? "livingseasons.message.star_storm.begins"
						: "livingseasons.message.end." + EndTime.now().id), true);
			}
		});
	}

	static void tick(@Nullable ServerLevel level) {
		if (level == null || level.players().isEmpty() || !EndTime.isHere(level)) {
			return;
		}
		RandomSource random = level.getRandom();
		long now = level.getGameTime();
		if (now % ROLL_INTERVAL == 0L && SeasonConfig.get().starStorms && !Happening.STAR_STORM.isOn(level)
				&& Happenings.roll(random, Mth.lerp(EndTime.starry(), ROLLS_OTHERWISE, ROLLS_STARRY))) {
			startStorm(level);
		}
		float storm = Happening.STAR_STORM.strength(level, 0.0F);
		if (storm > 0.0F) {
			for (ServerPlayer player : level.players()) {
				if (random.nextFloat() * STAR_INTERVAL < storm && level.getEntities(WonderEntities.FALLING_STAR, star -> true).size() < MOST_STARS) {
					dropStar(level, player.blockPosition(), random);
				}
				if (now % CALM_INTERVAL == 0L && isCalm(level)) {
					level.getEntitiesOfClass(EnderMan.class, player.getBoundingBox().inflate(CALM_REACH), enderman -> enderman.getTarget() instanceof Player)
							.forEach(enderman -> enderman.setTarget(null));
				}
			}
		}
		if (now % SPROUT_INTERVAL == 0L && random.nextFloat() < EndTime.bloom()) {
			BlockPos near = level.players().get(random.nextInt(level.players().size())).blockPosition();
			sprout(level, near.getX() + random.nextInt(SPROUT_REACH * 2 + 1) - SPROUT_REACH, near.getZ() + random.nextInt(SPROUT_REACH * 2 + 1) - SPROUT_REACH);
		}
	}

	/** Endermen look up during a star storm and forgive a stare. */
	public static boolean isCalm(Level level) {
		return Happening.STAR_STORM.strength(level, 0.0F) > CALM_FROM;
	}

	static void startStorm(ServerLevel level) {
		Happenings.start(level.getServer(), Happening.STAR_STORM, SHORTEST + level.getRandom().nextInt(LONGEST - SHORTEST));
	}

	private static void dropStar(ServerLevel level, BlockPos around, RandomSource random) {
		float angle = random.nextFloat() * Mth.TWO_PI;
		float distance = NEAREST + random.nextFloat() * (FARTHEST - NEAREST);
		int x = around.getX() + Math.round(Mth.cos(angle) * distance);
		int z = around.getZ() + Math.round(Mth.sin(angle) * distance);
		if (Snow.isLoaded(level, x, z)) {
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			FallingStarEntity.drop(level, new BlockPos(x, ground > level.getMinBuildHeight() ? ground : around.getY() - 60, z));
		}
	}

	/** A new chorus flower comes up in a wild grove, as long as there is room. */
	public static boolean sprout(ServerLevel level, int x, int z) {
		if (!Snow.isLoaded(level, x, z)) {
			return false;
		}
		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
		if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).is(Blocks.END_STONE) || !level.getChunkAt(pos).getBlockEntities().isEmpty()) {
			return false;
		}
		int stems = 0;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-GROVE, -2, -GROVE), pos.offset(GROVE, 2, GROVE))) {
			BlockState state = level.getBlockState(near);
			if ((state.is(Blocks.CHORUS_PLANT) || state.is(Blocks.CHORUS_FLOWER)) && level.getBlockState(near.below()).is(Blocks.END_STONE)) {
				if (near.closerThan(pos, 3.0)) {
					return false;
				}
				stems++;
			}
		}
		return stems > 0 && stems < MOST_STEMS && level.setBlockAndUpdate(pos, Blocks.CHORUS_FLOWER.defaultBlockState());
	}
}
