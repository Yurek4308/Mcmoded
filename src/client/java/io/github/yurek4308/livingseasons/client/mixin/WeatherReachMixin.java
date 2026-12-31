package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Draws falling snow and rain further around, as far as the settings say. The game draws them 10 blocks around with fancy
 * graphics, and keeps the shape of each column of them for 15 blocks around, so 15 is as far as it can go here. Beyond
 * that the mod draws them itself.
 */
@Mixin(LevelRenderer.class)
abstract class WeatherReachMixin {
	@ModifyConstant(method = "renderSnowAndRain", constant = @Constant(intValue = 10, ordinal = 0), require = 0)
	private int livingseasons$reach(int fancy) {
		return Math.clamp(SeasonConfig.get().snowfallDistance, 5, 15);
	}
}
