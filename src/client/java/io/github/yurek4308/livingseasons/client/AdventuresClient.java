package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Adventures;
import io.github.yurek4308.livingseasons.JournalPayload;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.RenderType;

/** What the game window does for 1.15: the journal, the spirits, frost crystals and race flags. */
final class AdventuresClient {
	private AdventuresClient() {
	}

	static void init() {
		BlockRenderLayerMap.INSTANCE.putBlock(Adventures.FROST_CRYSTAL, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(Adventures.RACE_FLAG, RenderType.cutout());
		EntityRendererRegistry.register(Adventures.SPIRIT, SpiritRenderer::new);
		ClientPlayNetworking.registerGlobalReceiver(JournalPayload.TYPE,
				(payload, context) -> context.client().execute(() -> context.client().setScreen(new JournalScreen(payload.seen(), payload.records()))));
	}
}
