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
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * Soft ground with footprints in it: the upper side of the block is built anew as one smooth surface on a grid of half
 * dots. The middle of each dot lies at its own depth, the middle of each edge halfway to the dot beside it and each
 * corner between four, so that a print keeps its shape but has soft, sloping walls instead of steps. The edge of the
 * block stays level with the ground beside it unless the prints go on there.
 */
final class DentedModel extends WrappedModel {
	private static final int DOTS = Dents.DOTS;
	private static final float DOT = 1.0F / DOTS;
	/** The surface is built on a grid of half dots. */
	private static final int FINE = DOTS * 2;
	private static final float HALF = DOT / 2.0F;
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
		/** Whether the block on each side has prints too, so that the surface may go on down across the edge. */
		private final boolean[] dented = new boolean[4];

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
				dented[side.get2DDataValue()] = Dents.surfaceOf(view.getBlockState(pos.relative(side))) == surface && Dents.at(pos.relative(side)) != null;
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
			int size = FINE + 1;
			float[] deep = new float[size * size];
			for (int z = 0; z <= FINE; z++) {
				for (int x = 0; x <= FINE; x++) {
					deep[z * size + x] = level(x, z);
				}
			}
			boolean[] flat = new boolean[DOTS * DOTS];
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					boolean even = true;
					for (int i = 0; i < 9 && even; i++) {
						even = deep[(z * 2 + i / 3) * size + x * 2 + i % 3] == 0.0F;
					}
					flat[z * DOTS + x] = even;
				}
			}
			untouched(flat);
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					if (!flat[z * DOTS + x]) {
						for (int part = 0; part < 4; part++) {
							hollow(deep, x * 2 + part % 2, z * 2 + part / 2);
						}
					}
				}
			}
		}

		/**
		 * How deep a point of the grid of half dots lies, in dots: the middle of a dot as deep as the dot, other points as
		 * deep as the dots they touch on average. On the edge of the block only if the prints go on next door, which works
		 * it out the same way; the corners of the block stay where they are.
		 */
		private float level(int x, int z) {
			boolean edgeX = x == 0 || x == FINE;
			boolean edgeZ = z == 0 || z == FINE;
			if (edgeX && edgeZ) {
				return 0.0F;
			}
			if (edgeX && !dented[(x == 0 ? Direction.WEST : Direction.EAST).get2DDataValue()]
					|| edgeZ && !dented[(z == 0 ? Direction.NORTH : Direction.SOUTH).get2DDataValue()]) {
				return 0.0F;
			}
			int fromX = x % 2 == 1 ? x / 2 : x / 2 - 1;
			int toX = x / 2;
			int fromZ = z % 2 == 1 ? z / 2 : z / 2 - 1;
			int toZ = z / 2;
			int sum = 0;
			int count = 0;
			for (int dz = fromZ; dz <= toZ; dz++) {
				for (int dx = fromX; dx <= toX; dx++) {
					int d = depth(dx, dz);
					if (d == Byte.MAX_VALUE) {
						return 0.0F;
					}
					sum += d;
					count++;
				}
			}
			return (float) sum / count;
		}

		/** Where nothing has been pressed: as few rectangles as a simple search finds, shaded as the game shades the ground. */
		private void untouched(boolean[] flat) {
			boolean[] done = new boolean[DOTS * DOTS];
			for (int z = 0; z < DOTS; z++) {
				for (int x = 0; x < DOTS; x++) {
					int at = z * DOTS + x;
					if (done[at] || !flat[at]) {
						continue;
					}
					int wide = 1;
					while (x + wide < DOTS && !done[at + wide] && flat[at + wide]) {
						wide++;
					}
					int high = 1;
					while (z + high < DOTS && fits(flat, done, at + high * DOTS, wide)) {
						high++;
					}
					for (int dz = 0; dz < high; dz++) {
						for (int dx = 0; dx < wide; dx++) {
							done[at + dz * DOTS + dx] = true;
						}
					}
					emitter.square(Direction.UP, x * DOT, 1.0F - (z + high) * DOT, (x + wide) * DOT, 1.0F - z * DOT, 1.0F - surface * DOT);
					for (int i = 0; i < 4; i++) {
						uv(i, emitter.x(i), emitter.z(i));
					}
					finish(UNTOUCHED, smooth);
				}
			}
		}

		private static boolean fits(boolean[] flat, boolean[] done, int row, int wide) {
			for (int dx = 0; dx < wide; dx++) {
				if (done[row + dx] || !flat[row + dx]) {
					return false;
				}
			}
			return true;
		}

		/** A quarter of a dot, its four corners each at their own depth and each lit by the way the ground slopes there. */
		private void hollow(float[] deep, int x, int z) {
			int size = FINE + 1;
			for (int i = 0; i < 4; i++) {
				// The order in which the game lists the corners of an upper side.
				int cx = x + (i >= 2 ? 1 : 0);
				int cz = z + (i == 1 || i == 2 ? 1 : 0);
				float d = deep[cz * size + cx];
				int west = Math.max(cx - 1, 0);
				int east = Math.min(cx + 1, FINE);
				int north = Math.max(cz - 1, 0);
				int south = Math.min(cz + 1, FINE);
				// How much deeper it gets towards the east and the south, in dots for each dot.
				float eastwards = (deep[cz * size + east] - deep[cz * size + west]) * 2.0F / (east - west);
				float southwards = (deep[south * size + cx] - deep[north * size + cx]) * 2.0F / (south - north);
				emitter.pos(i, cx * HALF, (surface - d) * DOT, cz * HALF);
				float length = Mth.sqrt(eastwards * eastwards + 1.0F + southwards * southwards);
				emitter.normal(i, eastwards / length, 1.0F / length, southwards / length);
				uv(i, cx * HALF, cz * HALF);
				// Deep places get less light; walls that face the light from the west and north get more.
				emitter.color(i, tint(Mth.clamp(1.0F - 0.07F * d - 0.05F * eastwards - 0.035F * southwards, 0.55F, 1.04F)));
			}
			emitter.nominalFace(Direction.UP);
			emitter.cullFace(null);
			emitter.lightmap(light, light, light, light);
			emitter.material(flat);
			emitter.emit();
		}

		private int tint(float shade) {
			float s = snow || sand ? shade : shade * 0.92F;
			// Shadows in snow are a little blue.
			int red = Math.min(255, Math.round(255.0F * s * (snow ? 0.955F : 1.0F)));
			int green = Math.min(255, Math.round(255.0F * s * (snow ? 0.98F : 1.0F)));
			int blue = Math.min(255, Math.round(255.0F * s));
			return 0xFF000000 | red << 16 | green << 8 | blue;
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
