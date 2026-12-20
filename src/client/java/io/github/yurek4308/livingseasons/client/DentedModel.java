package io.github.yurek4308.livingseasons.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/** Soft ground with footprints in it: the upper side of the block is built anew, with a floor and walls for every print. */
final class DentedModel extends WrappedModel {
	private static final int DOTS = Dents.DOTS;
	private static final float DOT = 1.0F / DOTS;
	private static final int UNTOUCHED = -1;

	DentedModel(BakedModel inner) {
		super(inner);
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
		byte[] depths = Dents.at(pos);
		int surface = depths == null ? 0 : Dents.surfaceOf(state);
		Renderer renderer = RendererAccess.INSTANCE.getRenderer();
		if (surface == 0 || renderer == null) {
			inner.emitBlockQuads(view, state, pos, randoms, context);
			return;
		}
		float top = surface * DOT;
		context.pushTransform(quad -> !isLid(quad, top));
		inner.emitBlockQuads(view, state, pos, randoms, context);
		context.popTransform();
		new Builder(view, state, pos, depths, surface, inner.getParticleIcon(), renderer, context.getEmitter()).build();
	}

	/** The smooth upper side that the prints replace. */
	private static boolean isLid(QuadView quad, float top) {
		for (int i = 0; i < 4; i++) {
			if (Math.abs(quad.y(i) - top) > 0.002F) {
				return false;
			}
		}
		return true;
	}

	private static final class Builder {
		private final byte[] depths;
		private final int surface;
		private final TextureAtlasSprite sprite;
		private final QuadEmitter emitter;
		private final RenderMaterial smooth;
		private final RenderMaterial flat;
		/** The light above the block. Inside of a full block the game would find none. */
		private final int light;
		private final boolean snow;
		private final boolean sand;
		/** Depths of the blocks around at the same height, or null where no wall is needed. */
		private final byte[][] around = new byte[4][];

		Builder(BlockAndTintGetter view, BlockState state, BlockPos pos, byte[] depths, int surface, TextureAtlasSprite sprite, Renderer renderer, QuadEmitter emitter) {
			this.depths = depths;
			this.surface = surface;
			this.sprite = sprite;
			this.emitter = emitter;
			smooth = renderer.materialFinder().find();
			flat = renderer.materialFinder().ambientOcclusion(TriState.FALSE).find();
			light = LevelRenderer.getLightColor(view, pos.above());
			sand = state.is(BlockTags.SAND);
			snow = !sand && !state.is(Blocks.MUD);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				around[side.get2DDataValue()] = beside(view, pos.relative(side));
			}
		}

		@Nullable
		private byte[] beside(BlockAndTintGetter view, BlockPos pos) {
			BlockState state = view.getBlockState(pos);
			if (Dents.surfaceOf(state) == surface) {
				byte[] there = Dents.at(pos);
				return there == null ? new byte[DOTS * DOTS] : there;
			}
			// The game leaves out the side of a full block that touches another full one.
			return surface == DOTS && state.canOcclude() && state.isCollisionShapeFullBlock(view, pos) ? new byte[DOTS * DOTS] : null;
		}

		/** Depth of a dot, also just outside of the block. Very deep where no wall is needed. */
		private int depth(int x, int z) {
			Direction side = x < 0 ? Direction.WEST : x >= DOTS ? Direction.EAST : z < 0 ? Direction.NORTH : z >= DOTS ? Direction.SOUTH : null;
			byte[] block = side == null ? depths : around[side.get2DDataValue()];
			return block == null ? Byte.MAX_VALUE : block[Math.floorMod(z, DOTS) * DOTS + Math.floorMod(x, DOTS)];
		}

		void build() {
			int[] colors = new int[DOTS * DOTS];
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					colors[z * DOTS + x] = color(x, z);
				}
			}
			floors(colors);
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					int deep = depths[z * DOTS + x];
					if (deep > 0) {
						walls(x, z, deep);
					}
				}
			}
		}

		/** Deep dots get less light, above all next to a wall. */
		private int color(int x, int z) {
			int deep = depth(x, z);
			if (deep <= 0) {
				return UNTOUCHED;
			}
			float shade = 1.0F - 0.085F * deep;
			shade -= (depth(x - 1, z) < deep ? 0.07F : 0.0F) + (depth(x, z - 1) < deep ? 0.05F : 0.0F) + (depth(x + 1, z) < deep ? 0.03F : 0.0F)
					+ (depth(x, z + 1) < deep ? 0.03F : 0.0F);
			return tint(shade);
		}

		private int tint(float shade) {
			float s = snow || sand ? shade : shade * 0.92F;
			// Shadows in snow are a little blue.
			int red = Math.round(255.0F * s * (snow ? 0.955F : 1.0F));
			int green = Math.round(255.0F * s * (snow ? 0.98F : 1.0F));
			int blue = Math.round(255.0F * s);
			return 0xFF000000 | red << 16 | green << 8 | blue;
		}

		/** Covers dots of the same depth and colour with as few rectangles as a simple search finds. */
		private void floors(int[] colors) {
			boolean[] done = new boolean[DOTS * DOTS];
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					int at = z * DOTS + x;
					if (done[at]) {
						continue;
					}
					int wide = 1;
					while (x + wide < DOTS && !done[at + wide] && same(colors, at, at + wide)) {
						wide++;
					}
					int high = 1;
					while (z + high < DOTS && fits(colors, done, at, at + high * DOTS, wide)) {
						high++;
					}
					for (int dz = 0; dz < high; dz++) {
						for (int dx = 0; dx < wide; dx++) {
							done[at + dz * DOTS + dx] = true;
						}
					}
					float height = (surface - depths[at]) * DOT;
					emitter.square(Direction.UP, x * DOT, 1.0F - (z + high) * DOT, (x + wide) * DOT, 1.0F - z * DOT, 1.0F - height);
					for (int i = 0; i < 4; i++) {
						uv(i, emitter.x(i), emitter.z(i));
					}
					finish(colors[at], colors[at] == UNTOUCHED ? smooth : flat);
				}
			}
		}

		private boolean same(int[] colors, int a, int b) {
			return depths[a] == depths[b] && colors[a] == colors[b];
		}

		private boolean fits(int[] colors, boolean[] done, int first, int row, int wide) {
			for (int dx = 0; dx < wide; dx++) {
				if (done[row + dx] || !same(colors, first, row + dx)) {
					return false;
				}
			}
			return true;
		}

		/** The walls that rise from one dot to the higher dots around it. */
		private void walls(int x, int z, int deep) {
			float low = (surface - deep) * DOT;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				int there = depth(x + side.getStepX(), z + side.getStepZ());
				if (there >= deep) {
					continue;
				}
				float high = (surface - there) * DOT;
				float x0 = x * DOT;
				float z0 = z * DOT;
				// The wall belongs to the dot over there and looks back at this one.
				switch (side) {
					case WEST -> emitter.square(Direction.EAST, 1.0F - z0 - DOT, low, 1.0F - z0, high, 1.0F - x0);
					case EAST -> emitter.square(Direction.WEST, z0, low, z0 + DOT, high, x0 + DOT);
					case NORTH -> emitter.square(Direction.SOUTH, x0, low, x0 + DOT, high, 1.0F - z0);
					default -> emitter.square(Direction.NORTH, 1.0F - x0 - DOT, low, 1.0F - x0, high, z0 + DOT);
				}
				emitter.cullFace(null);
				for (int i = 0; i < 4; i++) {
					uv(i, side.getAxis() == Direction.Axis.X ? emitter.z(i) : emitter.x(i), 1.0F - emitter.y(i));
				}
				finish(tint(0.97F), flat);
			}
		}

		private void uv(int corner, float u, float v) {
			emitter.uv(corner, sprite.getU0() + (sprite.getU1() - sprite.getU0()) * u, sprite.getV0() + (sprite.getV1() - sprite.getV0()) * v);
		}

		private void finish(int color, RenderMaterial material) {
			emitter.color(color, color, color, color);
			if (material == flat) {
				emitter.lightmap(light, light, light, light);
			}
			emitter.material(material);
			emitter.emit();
		}
	}
}
