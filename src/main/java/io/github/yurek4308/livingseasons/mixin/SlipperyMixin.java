package io.github.yurek4308.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.yurek4308.livingseasons.Skates;
import io.github.yurek4308.livingseasons.WinterThings;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A crust of freezing rain is as slippery as ice, though it is only a sliver above the ground. On skates ice is even more slippery,
 * which is what makes them glide. Left out quietly where the game moves living things in another way.
 */
@Mixin(LivingEntity.class)
abstract class SlipperyMixin {
	@WrapOperation(method = "travel", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getFriction()F"))
	private float livingseasons$slippery(Block block, Operation<Float> friction) {
		LivingEntity self = (LivingEntity) (Object) this;
		float usual = friction.call(block);
		if (self.level().getBlockState(self.blockPosition()).is(WinterThings.GLAZE)) {
			usual = Math.max(usual, 0.98F);
		}
		return Skates.friction(self, usual);
	}
}
