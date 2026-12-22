package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Animals;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sheep in its thick autumn coat gives more wool. Left out quietly where sheep are shorn in another way. */
@Mixin(Sheep.class)
abstract class SheepShearMixin {
	@Inject(method = "shear", require = 0, at = @At("TAIL"))
	private void livingseasons$moreWool(SoundSource source, CallbackInfo info) {
		Animals.sheared((Sheep) (Object) this);
	}
}
