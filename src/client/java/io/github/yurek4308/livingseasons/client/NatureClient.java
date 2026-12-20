package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.Wild;
import io.github.yurek4308.livingseasons.Honey;
import io.github.yurek4308.livingseasons.MistPayload;
import io.github.yurek4308.livingseasons.MorningMist;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;

/** How birch sap, mushrooms, berries, mist and honey look. */
final class NatureClient {
	private NatureClient() {
	}

	static void init() {
		BlockRenderLayerMap.INSTANCE.putBlock(BirchSap.SAP_TAP, RenderType.cutout());
		ParticleFactoryRegistry.getInstance().register(BirchSap.DROP, SapDropParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(MorningMist.PUFF, MistParticle.Provider::new);
		ClientPlayNetworking.registerGlobalReceiver(MistPayload.TYPE,
				(payload, context) -> context.client().execute(() -> MorningMist.receive(payload.now(), payload.coming())));
		ModelLoadingPlugin.register(HoneyModel::load);
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			Honey kind = Honey.in(stack);
			if (kind != null) {
				lines.add(Math.min(1, lines.size()), Component.translatable("livingseasons.honey." + kind.id + ".about").withStyle(ChatFormatting.GRAY));
				lines.add(Math.min(2, lines.size()), Component.translatable("livingseasons.honey." + kind.id + ".help").withStyle(ChatFormatting.GOLD));
			}
		});
		for (Wild wild : Wild.values()) {
			BlockRenderLayerMap.INSTANCE.putBlock(Forage.plant(wild), RenderType.cutout());
		}
	}
}
