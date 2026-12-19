package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.Paintings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One snowball is all it takes. */
@Mixin(Snowball.class)
abstract class SnowballMixin {
	@Inject(method = "onHit", at = @At("HEAD"))
	private void livingseasons$knockSnowLoose(HitResult hit, CallbackInfo ci) {
		if (hit.getType() == HitResult.Type.BLOCK && ((Snowball) (Object) this).level() instanceof ServerLevel level) {
			Avalanche.trigger(level, BlockPos.containing(hit.getLocation()));
			Paintings.splat(level, (BlockHitResult) hit, Canvas.SNOW);
		}
	}
}
