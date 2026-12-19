package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Draws a layer of snow with the plant's own model standing in it, whatever mod or resource pack that comes from. */
final class SnowyPlantModel extends WrappedModel {
	/** A full block keeps its place, because the light on its top only fits there. */
	private static final float FIELD_GAP = -1.0F / 16.0F;

	private final SnowyPlantBlock block;
	private final Map<BakedQuad, BakedQuad> moved = new ConcurrentHashMap<>();

	SnowyPlantModel(BakedModel snow, SnowyPlantBlock block) {
		super(snow);
		this.block = block;
	}

	@Override
	public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
		List<BakedQuad> snow = inner.getQuads(state, side, random);
		if (state == null) {
			return snow;
		}
		List<BakedQuad> quads = new ArrayList<>(snow.size() + 4);
		boolean full = state.getValue(SnowLayerBlock.LAYERS) == 8;
		if (block.isLow() && !full) {
			for (BakedQuad quad : snow) {
				quads.add(move(quad, FIELD_GAP));
			}
		} else {
			quads.addAll(snow);
		}
		BlockState plant = block.plantIn(state);
		if (plant.isAir()) {
			return quads;
		}
		if (!full) {
			quads.addAll(modelOf(plant).getQuads(plant, side, random));
		}
		if (side == null && plant.hasProperty(DoublePlantBlock.HALF)) {
			// The upper half made room for the snow, so it is drawn from here.
			BlockState upper = plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
			BakedModel model = modelOf(upper);
			addRaised(quads, model.getQuads(upper, null, random));
			for (Direction face : Direction.values()) {
				addRaised(quads, model.getQuads(upper, face, random));
			}
		}
		return quads;
	}

	private void addRaised(List<BakedQuad> target, List<BakedQuad> quads) {
		for (BakedQuad quad : quads) {
			target.add(move(quad, 1.0F));
		}
	}

	private static BakedModel modelOf(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state);
	}

	private BakedQuad move(BakedQuad quad, float up) {
		return moved.computeIfAbsent(quad, original -> {
			int[] vertices = original.getVertices().clone();
			int stride = vertices.length / 4;
			for (int i = 0; i < 4; i++) {
				int y = i * stride + 1;
				vertices[y] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[y]) + up);
			}
			return new BakedQuad(vertices, original.getTintIndex(), original.getDirection(), original.getSprite(), original.isShade());
		});
	}
}
