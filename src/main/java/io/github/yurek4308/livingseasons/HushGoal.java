package io.github.yurek4308.livingseasons;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** When the sun goes dark at noon, animals fall silent, stand still and lower their heads, as if it were night. */
final class HushGoal extends Goal {
	private static final float DUSK = 0.45F;

	private final Animal animal;

	HushGoal(Animal animal) {
		this.animal = animal;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	@Override
	public boolean canUse() {
		return Happening.ECLIPSE.isOn(animal.level()) && Eclipse.darkness(animal.level(), 0.0F) > DUSK
				&& !animal.isInWater() && !animal.isVehicle() && !animal.isLeashed();
	}

	@Override
	public void start() {
		animal.getNavigation().stop();
	}

	@Override
	public void tick() {
		Vec3 ahead = Vec3.directionFromRotation(0.0F, animal.yBodyRot).scale(1.2);
		animal.getLookControl().setLookAt(animal.getX() + ahead.x, animal.getY(), animal.getZ() + ahead.z);
		animal.ambientSoundTime = -animal.getAmbientSoundInterval();
	}
}
