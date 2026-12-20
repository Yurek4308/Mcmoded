package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.Wild;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;

/** How birch sap, mushrooms and berries look. */
final class NatureClient {
	private NatureClient() {
	}

	static void init() {
		BlockRenderLayerMap.INSTANCE.putBlock(BirchSap.SAP_TAP, RenderType.cutout());
		for (Wild wild : Wild.values()) {
			BlockRenderLayerMap.INSTANCE.putBlock(Forage.plant(wild), RenderType.cutout());
		}
	}
}
