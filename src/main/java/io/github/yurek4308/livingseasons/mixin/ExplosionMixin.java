package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.Icicles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
abstract class ExplosionMixin {
	@Shadow
	@Final
	private Level level;
	@Shadow
	@Final
	private double x;
	@Shadow
	@Final
	private double y;
	@Shadow
	@Final
	private double z;

	@Inject(method = "finalizeExplosion", at = @At("TAIL"))
	private void livingseasons$knockSnowLoose(boolean spawnParticles, CallbackInfo ci) {
		if (level instanceof ServerLevel server) {
			Avalanche.trigger(server, BlockPos.containing(x, y, z));
			Icicles.shakeByBlast(server, BlockPos.containing(x, y, z));
		}
	}
}
