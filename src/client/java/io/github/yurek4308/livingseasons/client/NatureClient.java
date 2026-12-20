package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.Wild;
import io.github.yurek4308.livingseasons.MistPayload;
import io.github.yurek4308.livingseasons.MorningMist;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.renderer.RenderType;

/** How birch sap, mushrooms, berries and mist look. */
final class NatureClient {
	private NatureClient() {
	}

	static void init() {
		BlockRenderLayerMap.INSTANCE.putBlock(BirchSap.SAP_TAP, RenderType.cutout());
		ParticleFactoryRegistry.getInstance().register(MorningMist.PUFF, MistParticle.Provider::new);
		ClientPlayNetworking.registerGlobalReceiver(MistPayload.TYPE,
				(payload, context) -> context.client().execute(() -> MorningMist.receive(payload.now(), payload.coming())));
		for (Wild wild : Wild.values()) {
			BlockRenderLayerMap.INSTANCE.putBlock(Forage.plant(wild), RenderType.cutout());
		}
	}
}
