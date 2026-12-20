package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;

/** On hot days animals walk into the shade of a tree or a roof and stay there for a while. */
public final class SeekShadeGoal extends Goal {
	private static final float TOO_HOT = 30.0F;
	private static final int REACH = 12;
	private static final int TRIES = 14;

	private final PathfinderMob animal;
	private BlockPos shade;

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
		float sun = Climate.sun(level, here);
		if (sun < 0.3F || Climate.outdoorTemperature(level, here) + Climate.SUN_DEGREES * sun < TOO_HOT) {
			return false;
		}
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
		animal.getNavigation().moveTo(shade.getX() + 0.5, shade.getY(), shade.getZ() + 0.5, 1.0);
	}

	@Override
	public boolean canContinueToUse() {
		return !animal.getNavigation().isDone();
	}
}
