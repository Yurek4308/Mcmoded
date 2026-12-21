package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.HammockBlockEntity;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.SplashPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.item.component.DyedItemColor;

/** The side of {@link Leisure} that one sees. */
final class LeisureClient {
	private LeisureClient() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(SplashPayload.TYPE,
				(payload, context) -> context.client().execute(() -> WaterSplash.receive(context.client(), payload)));
		BlockEntityRenderers.register(Leisure.HAMMOCK_ENTITY, HammockRenderer::new);
		EntityRendererRegistry.register(Leisure.SWIM_RING, SwimRingRenderer::new);
		EntityRendererRegistry.register(Leisure.HAMMOCK_SEAT, NoopRenderer::new);
		ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 0 ? 0xFF000000 | DyedItemColor.getOrDefault(stack, HammockBlockEntity.TERRACOTTA) : -1,
				Leisure.HAMMOCK_ITEM);
		ClientTickEvents.END_CLIENT_TICK.register(NapVeil::tick);
		ClientTickEvents.END_CLIENT_TICK.register(Dripping::tick);
		HudRenderCallback.EVENT.register((graphics, tickCounter) -> NapVeil.render(graphics, tickCounter.getGameTimeDeltaPartialTick(false)));
	}
}
