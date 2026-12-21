package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.HammockSeat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever lies in a hammock is as low as somebody in bed, also while awake. */
@Mixin(Player.class)
abstract class PlayerPoseMixin extends LivingEntity {
	private PlayerPoseMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	@Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
	private void livingseasons$lie(CallbackInfo info) {
		Entity vehicle = getVehicle();
		if (vehicle instanceof HammockSeat) {
			setPose(Pose.SLEEPING);
			info.cancel();
		}
	}
}
