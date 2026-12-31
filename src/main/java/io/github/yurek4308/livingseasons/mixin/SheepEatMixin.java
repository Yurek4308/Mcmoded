package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Homestead;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In winter a sheep finds nothing under the snow that grows its wool again: it needs hay. Left out quietly if sheep eat in another way. */
@Mixin(Sheep.class)
abstract class SheepEatMixin {
	@Inject(method = "ate", require = 0, at = @At("HEAD"), cancellable = true)
	private void livingseasons$notUnderTheSnow(CallbackInfo info) {
		Sheep sheep = (Sheep) (Object) this;
		if (Homestead.needsHay(sheep.level(), sheep.blockPosition()) && Homestead.hayNear(sheep.level(), sheep.blockPosition()) == null) {
			info.cancel();
		}
	}
}
