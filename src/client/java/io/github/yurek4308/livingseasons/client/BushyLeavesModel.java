package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Leaves that stick out of their block, so that a crown looks round and full and not like a pile of boxes.
 * Only the outside of a crown gets them. Where the renderer does not support this, the leaves look as usual.
 */
final class BushyLeavesModel extends WrappedModel {
	private static final int SHAPES = 6;
	/** More than a plain cube: another mod or resource pack has already made these leaves bushy. */
	private static final int PLAIN_CUBE = 12;

	private final List<List<BakedQuad>> tufts;

	private BushyLeavesModel(BakedModel inner, List<List<BakedQuad>> tufts) {
		super(inner);
		this.tufts = tufts;
	}

	static BakedModel wrap(BakedModel model, BlockState state) {
		RandomSource random = RandomSource.create(0L);
		BakedQuad example = null;
		int quads = model.getQuads(state, null, random).size();
		for (Direction side : Direction.values()) {
			for (BakedQuad quad : model.getQuads(state, side, random)) {
				example = quad;
				quads++;
			}
		}
		if (example == null || quads > PLAIN_CUBE) {
			return model;
		}
		List<List<BakedQuad>> tufts = new ArrayList<>();
		for (int shape = 0; shape < SHAPES; shape++) {
			List<BakedQuad> tuft = new ArrayList<>();
			float turn = (float) Math.PI * (0.25F + (shape - 2.5F) * 0.05F);
			float lift = (shape % 3 - 1) * 0.06F;
			for (int plane = 0; plane < 2; plane++) {
				float angle = turn + plane * (float) Math.PI / 2.0F;
				addPlane(tuft, example, (float) Math.cos(angle) * 0.82F, (float) Math.sin(angle) * 0.82F, lift);
			}
			tufts.add(tuft);
		}
		return new BushyLeavesModel(model, tufts);
	}

	/** An upright square through the middle of the block, seen from both sides. */
	private static void addPlane(List<BakedQuad> target, BakedQuad example, float dx, float dz, float lift) {
		float low = -0.2F + lift;
		float high = 1.2F + lift;
		float[][] corners = {{-1, high, 0, 0}, {-1, low, 0, 1}, {1, low, 1, 1}, {1, high, 1, 0}};
		TextureAtlasSprite sprite = example.getSprite();
		for (boolean back : new boolean[] {false, true}) {
			int[] vertices = new int[32];
			for (int i = 0; i < 4; i++) {
				float[] corner = corners[back ? 3 - i : i];
				int at = i * 8;
				vertices[at] = Float.floatToRawIntBits(0.5F + corner[0] * dx);
				vertices[at + 1] = Float.floatToRawIntBits(corner[1]);
				vertices[at + 2] = Float.floatToRawIntBits(0.5F + corner[0] * dz);
				vertices[at + 3] = -1;
				vertices[at + 4] = Float.floatToRawIntBits(sprite.getU(corner[2]));
				vertices[at + 5] = Float.floatToRawIntBits(sprite.getV(corner[3]));
				// Lit from above like the top of the crown.
				vertices[at + 7] = 0x7F00;
			}
			target.add(new BakedQuad(vertices, example.getTintIndex(), Direction.UP, sprite, true));
		}
	}

	@Override
	public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
		return inner.getQuads(state, side, random);
	}

	@Override
	public boolean isVanillaAdapter() {
		return false;
	}

	@Override
	public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos, Supplier<RandomSource> randoms, RenderContext context) {
		inner.emitBlockQuads(view, state, pos, randoms, context);
		Renderer renderer = RendererAccess.INSTANCE.getRenderer();
		if (renderer == null || !SeasonConfig.get().bushyLeaves || !isOutside(view, pos)) {
			return;
		}
		RenderMaterial material = renderer.materialFinder().find();
		int shape = (int) (Noise.at(pos.getX(), pos.getY(), pos.getZ()) * (SHAPES - 0.01F));
		for (BakedQuad quad : tufts.get(shape)) {
			context.getEmitter().fromVanilla(quad, material, null).emit();
		}
	}

	private static boolean isOutside(BlockAndTintGetter view, BlockPos pos) {
		BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
		for (Direction side : Direction.values()) {
			BlockState state = view.getBlockState(near.setWithOffset(pos, side));
			if (!(state.getBlock() instanceof LeavesBlock) && !state.canOcclude()) {
				return true;
			}
		}
		return false;
	}
}
