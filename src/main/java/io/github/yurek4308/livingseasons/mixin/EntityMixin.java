package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever falls into water splashes. The game forgets the height of a fast fall just before, so it is kept here for a moment. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	public float fallDistance;
	@Shadow
	public int tickCount;
	@Unique
	private float livingseasons$fallen;
	@Unique
	private int livingseasons$fallenAt;

	@Inject(method = "move", at = @At("HEAD"))
	private void livingseasons$rememberFall(MoverType type, Vec3 way, CallbackInfo info) {
		if (fallDistance > 0.0F) {
			livingseasons$fallen = fallDistance;
			livingseasons$fallenAt = tickCount;
		}
	}

	@Inject(method = "doWaterSplashEffect", at = @At("HEAD"))
	private void livingseasons$splash(CallbackInfo info) {
		float before = tickCount - livingseasons$fallenAt <= 1 ? livingseasons$fallen : 0.0F;
		Splashes.enter((Entity) (Object) this, Math.max(fallDistance, before));
	}
}
