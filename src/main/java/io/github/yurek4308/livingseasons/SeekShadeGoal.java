package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * On hot days animals walk into the shade of a tree or a roof and stay there for a while. In a long snowfall they look
 * for a roof too, and where there is none they huddle up with others of their kind.
 */
public final class SeekShadeGoal extends Goal {
	private static final float TOO_HOT = 30.0F;
	private static final int REACH = 12;
	private static final int TRIES = 14;
	/** After this long in falling snow an animal has had enough of it. */
	private static final long LONG_SNOW = 1200L;
	private static final double HUDDLE_REACH = 14.0;

	private final PathfinderMob animal;
	private BlockPos shade;
	/** Where to go when there is no roof: next to another of its kind. */
	private Vec3 friend;
	/** Since when the snow has been falling on it, or 0. */
	private long snowedSince;

	public SeekShadeGoal(PathfinderMob animal) {
		this.animal = animal;
		setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		Level level = animal.level();
		if (!SeasonConfig.get().animalsSeekShade || animal.getRandom().nextInt(60) != 0 || animal.isVehicle() || animal.isInWater() || animal.isLeashed()) {
			return false;
		}
		BlockPos here = BlockPos.containing(animal.getEyePosition());
		friend = null;
		if (snowedOn(level, here)) {
			return shelter(level, here);
		}
		float sun = Climate.sun(level, here);
		if (sun < 0.3F || Climate.outdoorTemperature(level, here) + Climate.SUN_DEGREES * sun < TOO_HOT) {
			return false;
		}
		return under(level, here);
	}

	/** Whether it has stood in falling snow for a long while. */
	private boolean snowedOn(Level level, BlockPos here) {
		boolean snowing = level.isRaining() && level.canSeeSky(here) && level.getBiome(here).value().getPrecipitationAt(here) == Biome.Precipitation.SNOW;
		if (!snowing) {
			snowedSince = 0L;
			return false;
		}
		long now = level.getGameTime();
		if (snowedSince == 0L) {
			snowedSince = now;
		}
		return now - snowedSince > LONG_SNOW;
	}

	/** A roof if there is one near, or else the others of its kind, so that they stand close together. */
	private boolean shelter(Level level, BlockPos here) {
		if (under(level, here)) {
			return true;
		}
		List<? extends PathfinderMob> others = level.getEntitiesOfClass(animal.getClass(), animal.getBoundingBox().inflate(HUDDLE_REACH), other -> other != animal && other.isAlive());
		PathfinderMob nearest = null;
		for (PathfinderMob other : others) {
			if (nearest == null || other.distanceToSqr(animal) < nearest.distanceToSqr(animal)) {
				nearest = other;
			}
		}
		if (nearest == null || nearest.distanceTo(animal) < animal.getBbWidth() * 1.6F + 0.6F) {
			return false;
		}
		// Up to its side, not into it.
		Vec3 towards = animal.position().subtract(nearest.position()).normalize().scale(animal.getBbWidth() * 1.2 + 0.3);
		friend = nearest.position().add(towards);
		return true;
	}

	private boolean under(Level level, BlockPos here) {
		for (int i = 0; i < TRIES; i++) {
			BlockPos there = here.offset(animal.getRandom().nextInt(REACH * 2 + 1) - REACH, animal.getRandom().nextInt(5) - 2,
					animal.getRandom().nextInt(REACH * 2 + 1) - REACH);
			if (!Climate.isOutside(level, there) && level.getBlockState(there).isAir() && level.getBlockState(there.below()).isSolid()) {
				shade = there;
				return true;
			}
		}
		return false;
	}

	@Override
	public void start() {
		if (friend != null) {
			animal.getNavigation().moveTo(friend.x, friend.y, friend.z, 0.9);
		} else {
			animal.getNavigation().moveTo(shade.getX() + 0.5, shade.getY(), shade.getZ() + 0.5, 1.0);
		}
	}

	@Override
	public boolean canContinueToUse() {
		return !animal.getNavigation().isDone();
	}
}
