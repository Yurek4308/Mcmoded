package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.SeasonTicker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "tickChunk", at = @At("TAIL"))
	private void livingseasons$tickSeasons(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
		if (randomTickSpeed > 0) {
			SeasonTicker.tickChunk((ServerLevel) (Object) this, chunk);
		}
	}
}
