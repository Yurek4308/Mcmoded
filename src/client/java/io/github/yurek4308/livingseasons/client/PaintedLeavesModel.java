package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Leaves with a painted texture, such as cherry blossom, that the game never tints.
 * This model makes them take a colour, so that they can turn in autumn like all the others.
 */
final class PaintedLeavesModel extends WrappedModel {
	private static final int GREY = 0x808080;
	/** The texture of every painted kind of leaves. */
	private static final Map<Block, TextureAtlasSprite> PAINTED = new ConcurrentHashMap<>();
	private static final Map<Block, Integer> AVERAGE = new ConcurrentHashMap<>();

	private final Map<BakedQuad, BakedQuad> tinted = new ConcurrentHashMap<>();

	private PaintedLeavesModel(BakedModel inner) {
		super(inner);
	}

	/** Wraps the model if nothing in it takes a colour yet. */
	static BakedModel wrap(BakedModel model, Block leaves) {
		BlockState state = leaves.defaultBlockState();
		BakedQuad first = null;
		RandomSource random = RandomSource.create(0L);
		for (int i = 0; i <= Direction.values().length; i++) {
			Direction side = i == 0 ? null : Direction.values()[i - 1];
			for (BakedQuad quad : model.getQuads(state, side, random)) {
				if (quad.isTinted()) {
					PAINTED.remove(leaves);
					return model;
				}
				first = quad;
			}
		}
		if (first == null) {
			return model;
		}
		PAINTED.put(leaves, first.getSprite());
		AVERAGE.remove(leaves);
		return new PaintedLeavesModel(model);
	}

	static boolean isPainted(Block leaves) {
		return PAINTED.containsKey(leaves);
	}

	/** The mean colour of the texture. */
	static int colorOf(Block leaves) {
		return AVERAGE.computeIfAbsent(leaves, block -> {
			TextureAtlasSprite sprite = PAINTED.get(block);
			return sprite == null ? GREY : average(sprite.contents().name());
		});
	}

	private static int average(ResourceLocation texture) {
		ResourceLocation file = texture.withPath(path -> "textures/" + path + ".png");
		try (InputStream stream = Minecraft.getInstance().getResourceManager().open(file); NativeImage image = NativeImage.read(stream)) {
			long red = 0;
			long green = 0;
			long blue = 0;
			int count = 0;
			for (int x = 0; x < image.getWidth(); x++) {
				for (int y = 0; y < image.getHeight(); y++) {
					// Stored as alpha, blue, green, red.
					int pixel = image.getPixelRGBA(x, y);
					if ((pixel >>> 24) > 127) {
						red += pixel & 255;
						green += pixel >> 8 & 255;
						blue += pixel >> 16 & 255;
						count++;
					}
				}
			}
			return count == 0 ? GREY : (int) (red / count) << 16 | (int) (green / count) << 8 | (int) (blue / count);
		} catch (IOException e) {
			LivingSeasons.LOGGER.debug("No texture {} to take a colour from", file, e);
			return GREY;
		}
	}

	@Override
	public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
		List<BakedQuad> quads = new ArrayList<>();
		for (BakedQuad quad : inner.getQuads(state, side, random)) {
			quads.add(tinted.computeIfAbsent(quad, original -> new BakedQuad(original.getVertices(), 0, original.getDirection(),
					original.getSprite(), original.isShade())));
		}
		return quads;
	}
}
