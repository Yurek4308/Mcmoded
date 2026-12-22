package io.github.yurek4308.livingseasons.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How long a hook waits for a fish to come near. */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
	@Accessor("timeUntilLured")
	int livingseasons$timeUntilLured();

	@Accessor("timeUntilLured")
	void livingseasons$setTimeUntilLured(int ticks);
}
