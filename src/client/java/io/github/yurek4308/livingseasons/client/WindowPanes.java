package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.LeafKind;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.Windows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Draws what the weather leaves on windows: running drops, dust, frost, snow and wet leaves. */
final class WindowPanes {
	private static final int REACH = 22;
	private static final int REACH_UP = 10;
	/** The surroundings are searched once in this many ticks, a slice at a time. */
	private static final int SEARCH_TICKS = 20;
	private static final int MOST_SIDES = 900;
	private static final int WHITE = 0xFFFFFF;

	/** One pane with everything that has to be looked up in the world only now and then. */
	private static final class Side {
		final Windows.Pane pane;
		float wind;
		float frost;
		int dust = WHITE;
		int light;
		boolean rainy;
		/** How far away the frame is on the left, at the top, on the right and at the bottom. Glass beside glass has none. */
		final float[] frame = new float[4];

		Side(Windows.Pane pane) {
			this.pane = pane;
		}
	}

	private static final class Window {
		final List<Side> sides = new ArrayList<>();
		long seen;
		LeafKind leaves;
		int searches;
	}

	private static final Map<BlockPos, Window> WINDOWS = new LinkedHashMap<>();
	private static WindowArt.Rain rain;
	private static int detail;
	private static Overlays.Picture rainPicture;
	private static Overlays.Picture frostPicture;
	private static Overlays.Picture dustPicture;
	private static Overlays.Picture sillPicture;
	private static Overlays.Picture flakesPicture;
	private static Overlays.Picture leafPicture;
	/** 1 in the rain. It takes a while until the glass is dry again. */
	private static float wet;
	private static int slice;

	private WindowPanes() {
	}

	static void reset() {
		WINDOWS.clear();
		wet = 0.0F;
	}

	/** Paints all pictures again, in the dots per block of now. */
	static void repaint() {
		detail = 0;
	}

	static int count() {
		return WINDOWS.size();
	}

	private static void paint() {
		detail = Overlays.detail();
		WindowArt art = new WindowArt(detail);
		for (Overlays.Picture old : new Overlays.Picture[] {rainPicture, frostPicture, dustPicture, sillPicture, flakesPicture, leafPicture}) {
			if (old != null) {
				old.close();
			}
		}
		rain = art.new Rain();
		rainPicture = new Overlays.Picture("window_rain", art.size, art.size);
		frostPicture = painted("window_frost", art.size, art.frost());
		dustPicture = painted("window_dust", art.size, art.dust());
		sillPicture = painted("window_sill", art.size, art.sill());
		flakesPicture = painted("window_flakes", art.size, art.flakes());
		leafPicture = painted("window_leaves", art.size, art.leaves());
	}

	private static Overlays.Picture painted(String name, int size, int[] pixels) {
		Overlays.Picture picture = new Overlays.Picture(name, size, size);
		picture.show(pixels);
		return picture;
	}

	static void tick(Minecraft client, ClientLevel level) {
		if (!SeasonConfig.get().windowEffects) {
			WINDOWS.clear();
			return;
		}
		if (detail == 0) {
			paint();
		}
		BlockPos eye = client.gameRenderer.getMainCamera().getBlockPosition();
		search(level, eye);
		boolean raining = level.isRaining();
		wet = raining ? Math.min(1.0F, wet + 0.02F) : Math.max(0.0F, wet - 0.0012F);
		if (wet > 0.0F && !WINDOWS.isEmpty()) {
			float density = SeasonClock.isRunning() && SeasonClock.weather().wet ? SeasonClock.weather().density(SeasonClock.severity()) : 0.7F;
			rain.tick(raining ? Mth.clamp(density * 1.2F - 0.25F, 0.12F, 1.0F) : 0.0F);
			rainPicture.show(rain.pixels);
			if (raining) {
				knock(client, level, density);
			}
		}
	}

	/** Drops patter on glass nearby. */
	private static void knock(Minecraft client, ClientLevel level, float density) {
		RandomSource random = level.getRandom();
		if (!SeasonConfig.get().weatherSounds || WINDOWS.isEmpty() || random.nextFloat() > 0.25F + 0.6F * density || client.player == null) {
			return;
		}
		Vec3 ear = client.player.getEyePosition();
		int number = random.nextInt(WINDOWS.size());
		for (Map.Entry<BlockPos, Window> entry : WINDOWS.entrySet()) {
			if (number-- == 0) {
				Vec3 place = Vec3.atCenterOf(entry.getKey());
				if (place.distanceToSqr(ear) < 64.0 && entry.getValue().sides.stream().anyMatch(side -> side.rainy)) {
					level.playLocalSound(place.x, place.y, place.z, SeasonSounds.RAIN_WINDOW, SoundSource.WEATHER, 0.25F + 0.35F * density,
							0.85F + random.nextFloat() * 0.4F, false);
				}
				return;
			}
		}
	}

	private static void search(ClientLevel level, BlockPos eye) {
		long now = level.getGameTime();
		slice = (slice + 1) % SEARCH_TICKS;
		int wide = REACH * 2 + 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = slice; dx < wide; dx += SEARCH_TICKS) {
			int x = eye.getX() - REACH + dx;
			for (int z = eye.getZ() - REACH; z <= eye.getZ() + REACH; z++) {
				for (int y = eye.getY() - REACH_UP; y <= eye.getY() + REACH_UP; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					if (Windows.isWindow(state)) {
						look(level, pos.immutable(), state, now);
					}
				}
			}
		}
		if (slice == 0) {
			for (Iterator<Window> i = WINDOWS.values().iterator(); i.hasNext();) {
				if (now - i.next().seen > SEARCH_TICKS * 2L) {
					i.remove();
				}
			}
		}
	}

	private static void look(ClientLevel level, BlockPos pos, BlockState state, long now) {
		Window window = WINDOWS.computeIfAbsent(pos, key -> new Window());
		List<Side> before = List.copyOf(window.sides);
		window.sides.clear();
		window.seen = now;
		RandomSource random = level.getRandom();
		if (window.leaves == null && Windows.hasLeaves() && window.searches++ < 40) {
			// A few looks around are enough to find out whether trees stand nearby.
			for (int i = 0; i < 8; i++) {
				BlockState near = level.getBlockState(pos.offset(random.nextInt(19) - 9, random.nextInt(12) - 2, random.nextInt(19) - 9));
				if (near.getBlock() instanceof LeavesBlock && BareTrees.sheds(near.getBlock())) {
					window.leaves = LeafKind.of(near.getBlock());
				}
			}
		}
		for (Windows.Pane pane : Windows.panes(level, pos, state)) {
			if (!Windows.isExposed(level, pos, pane.face())) {
				continue;
			}
			Side side = new Side(pane);
			BlockPos front = pos.relative(pane.face());
			Direction blowing = SeasonClock.wind();
			side.wind = pane.face() == blowing.getOpposite() ? 1.0F : pane.face() == blowing ? 0.35F : 0.65F;
			float frost = Windows.frost(level, front, pos.relative(pane.face().getOpposite()));
			for (Side old : before) {
				// Frost grows and melts slowly, however fast the weather turns; by a stove it thaws a little faster.
				if (old.pane.face() == pane.face() && old.pane.depth() == pane.depth()) {
					frost = Mth.approach(old.frost, frost, frost < old.frost ? 0.03F : 0.02F);
				}
			}
			side.frost = frost;
			side.light = LevelRenderer.getLightColor(level, front);
			side.rainy = level.getBiome(front).value().getPrecipitationAt(front) == Biome.Precipitation.RAIN;
			side.dust = dustColor(level, pos, pane.face());
			measure(level, pos, state, side);
			window.sides.add(side);
		}
	}

	/** Dust looks like the ground it comes from: yellow in the desert, red in the badlands, grey on bare rock. */
	private static int dustColor(ClientLevel level, BlockPos pos, Direction face) {
		BlockPos.MutableBlockPos ground = pos.relative(face, 3).mutable();
		for (int i = 0; i < 10; i++) {
			BlockState state = level.getBlockState(ground);
			MapColor color = state.getMapColor(level, ground);
			if (state.blocksMotion() && color != MapColor.NONE) {
				int earth = color == MapColor.GRASS || color == MapColor.PLANT || color == MapColor.WOOD ? 0x9C7F58 : color.col;
				int red = (earth >> 16 & 255) * 2 / 3 + 62;
				int green = (earth >> 8 & 255) * 2 / 3 + 56;
				int blue = (earth & 255) * 2 / 3 + 46;
				return Math.min(255, red) << 16 | Math.min(255, green) << 8 | Math.min(255, blue);
			}
			ground.move(Direction.DOWN);
		}
		return 0xB8A587;
	}

	private static void measure(ClientLevel level, BlockPos pos, BlockState state, Side side) {
		Direction right = side.pane.face().getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
		Direction[] ways = {right.getOpposite(), Direction.UP, right, Direction.DOWN};
		for (int i = 0; i < ways.length; i++) {
			int far = 0;
			while (far < 2 && Windows.isWindow(level.getBlockState(pos.relative(ways[i], far + 1)))) {
				far++;
			}
			side.frame[i] = far;
		}
	}

	// Drawing --------------------------------------------------------------------------------------

	static void render(Minecraft client, ClientLevel level, Vec3 camera, MultiBufferSource.BufferSource buffers) {
		if (WINDOWS.isEmpty() || detail == 0) {
			return;
		}
		Vec3 view = Vec3.directionFromRotation(client.gameRenderer.getMainCamera().getXRot(), client.gameRenderer.getMainCamera().getYRot());
		List<BlockPos> positions = new ArrayList<>();
		List<Side> sides = new ArrayList<>();
		List<Window> windows = new ArrayList<>();
		for (Map.Entry<BlockPos, Window> entry : WINDOWS.entrySet()) {
			Vec3 away = Vec3.atCenterOf(entry.getKey()).subtract(camera);
			if (away.lengthSqr() < REACH * REACH && away.dot(view) > -1.5 && sides.size() < MOST_SIDES) {
				for (Side side : entry.getValue().sides) {
					positions.add(entry.getKey());
					sides.add(side);
					windows.add(entry.getValue());
				}
			}
		}
		if (sides.isEmpty()) {
			return;
		}
		float plaster = SeasonClock.plaster();
		float grime = SeasonClock.grime();
		layer(buffers, dustPicture, positions, sides, side -> grime * (0.45F + 0.35F * side.wind), WindowPanes::dustAt, side -> side.dust);
		layer(buffers, frostPicture, positions, sides, side -> side.frost, WindowPanes::frostAt, side -> WHITE);
		layer(buffers, flakesPicture, positions, sides, side -> plaster * side.wind, WindowPanes::flakesAt, side -> WHITE);
		sills(buffers, positions, sides, camera, plaster);
		if (Windows.hasLeaves()) {
			leaves(buffers, positions, sides, windows, level, camera);
		}
		layer(buffers, rainPicture, positions, sides, side -> side.rainy ? wet * (0.4F + 0.6F * side.wind) : 0.0F, WindowPanes::rainAt, side -> WHITE);
	}

	private interface Strength {
		float of(Side side);
	}

	/** How much of a layer lies at a place of the glass. */
	private interface Cover {
		float at(Side side, float strength, float u, float v);
	}

	private interface Tint {
		int of(Side side);
	}

	/** Parts of a block to the nearest frame. */
	private static float toFrame(Side side, float u, float v) {
		Windows.Pane pane = side.pane;
		float left = u - pane.left() + side.frame[0];
		float top = v - pane.top() + side.frame[1];
		float right = pane.right() - u + side.frame[2];
		float bottom = pane.bottom() - v + side.frame[3];
		return Math.min(Math.min(left, right), Math.min(top, bottom));
	}

	private static float frostAt(Side side, float strength, float u, float v) {
		// Ferns start at the frame and meet in the middle.
		float grown = strength * 1.25F - toFrame(side, u, v);
		return Mth.clamp(0.1F * strength + grown * 2.6F, 0.0F, 1.0F) * Math.min(1.0F, strength * 5.0F) * 0.95F;
	}

	private static float dustAt(Side side, float strength, float u, float v) {
		float low = side.pane.bottom() - v + side.frame[3];
		float corner = 1.0F - Mth.clamp(toFrame(side, u, v) * 3.0F, 0.0F, 1.0F);
		return Mth.clamp(strength * (0.55F + 0.45F * corner + 0.35F * (1.0F - Mth.clamp(low, 0.0F, 1.0F))), 0.0F, 0.85F);
	}

	private static float flakesAt(Side side, float strength, float u, float v) {
		return Mth.clamp(strength * 1.1F, 0.0F, 0.95F);
	}

	private static float rainAt(Side side, float strength, float u, float v) {
		return strength;
	}

	private static void layer(MultiBufferSource.BufferSource buffers, Overlays.Picture picture, List<BlockPos> positions, List<Side> sides,
			Strength strength, Cover cover, Tint tint) {
		VertexConsumer buffer = null;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
		for (int i = 0; i < sides.size(); i++) {
			Side side = sides.get(i);
			float strong = strength.of(side);
			if (strong <= 0.02F) {
				continue;
			}
			if (buffer == null) {
				buffer = buffers.getBuffer(picture.type);
			}
			patches(buffer, camera, positions.get(i), side, strong, cover, tint.of(side));
		}
		if (buffer != null) {
			buffers.endBatch(picture.type);
		}
	}

	private static final int GRID = 4;

	private static void patches(VertexConsumer buffer, Vec3 camera, BlockPos pos, Side side, float strength, Cover cover, int color) {
		Windows.Pane pane = side.pane;
		Canvas wiped = CanvasView.wiped(pos, pane);
		if (wiped == null) {
			for (int row = 0; row < GRID; row++) {
				for (int column = 0; column < GRID; column++) {
					patch(buffer, camera, pos, side, strength, cover, color,
							Mth.lerp(column / (float) GRID, pane.left(), pane.right()), Mth.lerp(row / (float) GRID, pane.top(), pane.bottom()),
							Mth.lerp((column + 1) / (float) GRID, pane.left(), pane.right()), Mth.lerp((row + 1) / (float) GRID, pane.top(), pane.bottom()));
				}
			}
			return;
		}
		// Leave out the wiped spots, row by row.
		float spot = 1.0F / Canvas.SIZE;
		for (int v = 0; v < Canvas.SIZE; v++) {
			float top = Math.max(pane.top(), v * spot);
			float bottom = Math.min(pane.bottom(), (v + 1) * spot);
			if (top >= bottom) {
				continue;
			}
			int from = -1;
			for (int u = 0; u <= Canvas.SIZE; u++) {
				boolean covered = u < Canvas.SIZE && wiped.at(u, v) != Canvas.CLEAN;
				if (covered && from < 0) {
					from = u;
				} else if (from >= 0 && (!covered || u - from >= Canvas.SIZE / GRID)) {
					float left = Math.max(pane.left(), from * spot);
					float right = Math.min(pane.right(), u * spot);
					if (left < right) {
						patch(buffer, camera, pos, side, strength, cover, color, left, top, right, bottom);
					}
					from = covered ? u : -1;
				}
			}
		}
	}

	private static void patch(VertexConsumer buffer, Vec3 camera, BlockPos pos, Side side, float strength, Cover cover, int color,
			float left, float top, float right, float bottom) {
		float a = cover.at(side, strength, left, top);
		float b = cover.at(side, strength, left, bottom);
		float c = cover.at(side, strength, right, bottom);
		float d = cover.at(side, strength, right, top);
		if (a + b + c + d <= 0.01F) {
			return;
		}
		point(buffer, camera, pos, side, left, top, color, a);
		point(buffer, camera, pos, side, left, bottom, color, b);
		point(buffer, camera, pos, side, right, bottom, color, c);
		point(buffer, camera, pos, side, right, top, color, d);
	}

	/** The pictures run on from block to block, so that a drop can run down a whole window front. */
	private static void point(VertexConsumer buffer, Vec3 camera, BlockPos pos, Side side, float u, float v, int color, float alpha) {
		int across = side.pane.face().getAxis() == Direction.Axis.X ? pos.getZ() : pos.getX();
		float textureU = (Math.floorMod(across, WindowArt.SPAN) + u) / WindowArt.SPAN;
		float textureV = (Math.floorMod(-pos.getY(), WindowArt.SPAN) + v) / WindowArt.SPAN;
		Overlays.corner(buffer, camera, pos, side.pane.face(), side.pane.depth(), u, v, 0.0F, textureU, textureV, color, alpha, side.light);
	}

	/** Snow that has settled on the lower frame. */
	private static void sills(MultiBufferSource.BufferSource buffers, List<BlockPos> positions, List<Side> sides, Vec3 camera, float plaster) {
		if (plaster <= 0.03F) {
			return;
		}
		VertexConsumer buffer = buffers.getBuffer(sillPicture.type);
		for (int i = 0; i < sides.size(); i++) {
			Side side = sides.get(i);
			Windows.Pane pane = side.pane;
			if (side.frame[3] > 0.0F) {
				continue;
			}
			BlockPos pos = positions.get(i);
			float high = Math.min(pane.bottom() - pane.top(), 0.08F + 0.42F * plaster * side.wind);
			Canvas wiped = CanvasView.wiped(pos, pane);
			int across = pane.face().getAxis() == Direction.Axis.X ? pos.getZ() : pos.getX();
			float offset = Math.floorMod(across, WindowArt.SPAN);
			float spot = 1.0F / 8.0F;
			for (float left = pane.left(); left < pane.right() - 0.001F; left += spot) {
				float right = Math.min(pane.right(), left + spot);
				if (wiped != null && wiped.at(Math.min(Canvas.SIZE - 1, (int) ((left + right) / 2.0F * Canvas.SIZE)),
						Math.min(Canvas.SIZE - 1, (int) ((pane.bottom() - high * 0.5F) * Canvas.SIZE))) == Canvas.CLEAN) {
					continue;
				}
				float top = pane.bottom() - high;
				float u0 = (offset + left) / WindowArt.SPAN;
				float u1 = (offset + right) / WindowArt.SPAN;
				float v1 = high / WindowArt.SPAN;
				Overlays.corner(buffer, camera, pos, pane.face(), pane.depth(), left, top, 0.002F, u0, 0.0F, WHITE, 1.0F, side.light);
				Overlays.corner(buffer, camera, pos, pane.face(), pane.depth(), left, pane.bottom(), 0.002F, u0, v1, WHITE, 1.0F, side.light);
				Overlays.corner(buffer, camera, pos, pane.face(), pane.depth(), right, pane.bottom(), 0.002F, u1, v1, WHITE, 1.0F, side.light);
				Overlays.corner(buffer, camera, pos, pane.face(), pane.depth(), right, top, 0.002F, u1, 0.0F, WHITE, 1.0F, side.light);
			}
		}
		buffers.endBatch(sillPicture.type);
	}

	private static final int[] LEAF_COLORS = {0xDC8A3A, 0xE4C44A, 0xC8523A, 0xA47140};

	/** Now and then the wind presses a leaf against the glass. It stays for half a day. */
	private static void leaves(MultiBufferSource.BufferSource buffers, List<BlockPos> positions, List<Side> sides, List<Window> windows,
			ClientLevel level, Vec3 camera) {
		VertexConsumer buffer = null;
		int halfDay = (int) (level.getGameTime() / 12000L);
		float season = 1.0F - Math.abs(SeasonClock.year() - 2.75F) / 0.4F;
		for (int i = 0; i < sides.size(); i++) {
			LeafKind kind = windows.get(i).leaves;
			Side side = sides.get(i);
			Windows.Pane pane = side.pane;
			BlockPos pos = positions.get(i);
			for (int n = 0; kind != null && n < 3; n++) {
				int seed = halfDay * 31 + n * 7 + pane.face().get2DDataValue();
				if (Noise.at(pos.getX() + seed, pos.getY(), pos.getZ()) > 0.42F * season * (0.4F + 0.6F * side.wind)) {
					continue;
				}
				float size = 0.09F + 0.05F * Noise.at(pos.getX(), pos.getY() + seed, pos.getZ());
				float u = Mth.lerp(Noise.at(pos.getX(), pos.getY(), pos.getZ() + seed), pane.left() + size, pane.right() - size);
				float v = Mth.lerp(Noise.at(pos.getX() + 5, pos.getY() + seed, pos.getZ()), pane.top() + size, pane.bottom() - size);
				Canvas wiped = CanvasView.wiped(pos, pane);
				if (u < pane.left() || v < pane.top() || wiped != null && wiped.at(Mth.clamp((int) (u * Canvas.SIZE), 0, 31),
						Mth.clamp((int) (v * Canvas.SIZE), 0, 31)) == Canvas.CLEAN) {
					continue;
				}
				if (buffer == null) {
					buffer = buffers.getBuffer(leafPicture.type);
				}
				float turn = Noise.at(pos.getX(), pos.getY() + 9, pos.getZ() + seed) * Mth.TWO_PI;
				int shape = Math.floorMod(seed + pos.hashCode(), 4);
				float textureU = shape % 2 * 0.5F;
				float textureV = shape / 2 * 0.5F;
				for (int corner = 0; corner < 4; corner++) {
					float cu = corner < 2 ? -1.0F : 1.0F;
					float cv = corner == 1 || corner == 2 ? 1.0F : -1.0F;
					Overlays.corner(buffer, camera, pos, pane.face(), pane.depth(),
							u + size * (cu * Mth.cos(turn) - cv * Mth.sin(turn)), v + size * (cu * Mth.sin(turn) + cv * Mth.cos(turn)), 0.004F + n * 0.001F,
							textureU + (cu + 1.0F) * 0.25F, textureV + (cv + 1.0F) * 0.25F, LEAF_COLORS[kind.ordinal()], 1.0F, side.light);
				}
			}
		}
		if (buffer != null) {
			buffers.endBatch(leafPicture.type);
		}
	}
}
