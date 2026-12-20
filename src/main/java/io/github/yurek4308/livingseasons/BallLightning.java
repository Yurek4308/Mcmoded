package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/** Lets a ball of lightning form somewhere near a player while a strong thunderstorm goes on. */
public final class BallLightning {
	private static final int ROLL_INTERVAL = 200;
	/** About every second strong storm brings one. */
	private static final float ROLLS = 42.0F;
	private static final float STRONG = 0.4F;
	private static final int NEAREST = 9;
	private static final int FARTHEST = 20;
	private static final int WARNING_REACH = 40;

	private BallLightning() {
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % ROLL_INTERVAL != 0L || !SeasonConfig.get().ballLightning || level.players().isEmpty() || !SeasonClock.weather().thunders()
				|| SeasonClock.severity() < STRONG || !Happenings.comesNow(level, ROLLS) || !level.getEntities(WonderEntities.BALL_LIGHTNING, ball -> true).isEmpty()) {
			return;
		}
		form(level, level.players().get(level.getRandom().nextInt(level.players().size())).blockPosition());
	}

	/** @return the new one, or null if there is no room for it */
	@Nullable
	static BallLightningEntity form(ServerLevel level, BlockPos near) {
		RandomSource random = level.getRandom();
		float angle = random.nextFloat() * Mth.TWO_PI;
		float distance = NEAREST + random.nextFloat() * (FARTHEST - NEAREST);
		int x = near.getX() + Math.round(Mth.cos(angle) * distance);
		int z = near.getZ() + Math.round(Mth.sin(angle) * distance);
		return Snow.isLoaded(level, x, z) ? formAt(level, new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1, z)) : null;
	}

	public static BallLightningEntity formAt(ServerLevel level, BlockPos pos) {
		BallLightningEntity ball = new BallLightningEntity(WonderEntities.BALL_LIGHTNING, level);
		ball.moveTo(pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5);
		level.addFreshEntity(ball);
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(pos, WARNING_REACH)) {
				player.displayClientMessage(Component.translatable("livingseasons.message.ball_lightning.near"), true);
			}
		}
		return ball;
	}
}
