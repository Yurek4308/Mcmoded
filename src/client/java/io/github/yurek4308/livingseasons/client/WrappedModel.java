package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** A block model built on another one. */
abstract class WrappedModel implements BakedModel {
	protected final BakedModel inner;

	WrappedModel(BakedModel inner) {
		this.inner = inner;
	}

	@Override
	public abstract List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random);

	@Override
	public boolean useAmbientOcclusion() {
		return inner.useAmbientOcclusion();
	}

	@Override
	public boolean isGui3d() {
		return inner.isGui3d();
	}

	@Override
	public boolean usesBlockLight() {
		return inner.usesBlockLight();
	}

	@Override
	public boolean isCustomRenderer() {
		return false;
	}

	@Override
	public TextureAtlasSprite getParticleIcon() {
		return inner.getParticleIcon();
	}

	@Override
	public ItemTransforms getTransforms() {
		return inner.getTransforms();
	}

	@Override
	public ItemOverrides getOverrides() {
		return inner.getOverrides();
	}
}
