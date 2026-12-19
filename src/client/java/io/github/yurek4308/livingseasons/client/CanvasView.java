package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.CanvasPayload;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.Windows;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** The drawings around the player. Each one gets a tile of one big picture, so that all of them are drawn at once. */
final class CanvasView {
	private static final int TILES = 32;
	private static final int SIZE = Canvas.SIZE;
	private static final double REACH = 64.0;

	private static final class Entry {
		Canvas canvas;
		int tile = -1;
		boolean drawn;
	}

	private static final Map<Canvas.Key, Entry> CANVASES = new HashMap<>();
	private static final ArrayDeque<Integer> FREE = new ArrayDeque<>();
	private static Overlays.Picture picture;

	private CanvasView() {
	}

	static void reset() {
		CANVASES.clear();
		FREE.clear();
		for (int i = 0; i < TILES * TILES; i++) {
			FREE.add(i);
		}
	}

	static void receive(CanvasPayload payload) {
		Canvas canvas = payload.canvas();
		if (canvas.isEmpty()) {
			remove(payload.key());
		} else {
			changed(payload.key(), canvas);
		}
	}

	private static void remove(Canvas.Key key) {
		Entry old = CANVASES.remove(key);
		if (old != null && old.tile >= 0) {
			FREE.add(old.tile);
		}
	}

	/** The canvas of a side, if there is one. */
	static Canvas get(Canvas.Key key) {
		Entry entry = CANVASES.get(key);
		return entry == null ? null : entry.canvas;
	}

	static void changed(Canvas.Key key, Canvas canvas) {
		Entry entry = CANVASES.computeIfAbsent(key, k -> new Entry());
		entry.canvas = canvas;
		entry.drawn = false;
	}

	/** The canvas with the wiped spots of a pane, or null if nobody has wiped it. */
	static Canvas wiped(net.minecraft.core.BlockPos pos, Windows.Pane pane) {
		return CANVASES.isEmpty() ? null : get(new Canvas.Key(pos, pane.face(), Math.round(pane.depth() * SIZE)));
	}

	static void render(ClientLevel level, Vec3 camera, MultiBufferSource.BufferSource buffers) {
		if (CANVASES.isEmpty()) {
			return;
		}
		if (picture == null) {
			picture = new Overlays.Picture("drawings", TILES * SIZE, TILES * SIZE);
		}
		VertexConsumer buffer = null;
		for (Map.Entry<Canvas.Key, Entry> one : CANVASES.entrySet()) {
			Canvas.Key key = one.getKey();
			Entry entry = one.getValue();
			if (Vec3.atCenterOf(key.pos()).distanceToSqr(camera) > REACH * REACH) {
				continue;
			}
			if (!entry.drawn) {
				if (entry.tile < 0) {
					if (FREE.isEmpty()) {
						continue;
					}
					entry.tile = FREE.poll();
				}
				picture.show(paint(key, entry.canvas), entry.tile % TILES * SIZE, entry.tile / TILES * SIZE, SIZE, SIZE);
				entry.drawn = true;
			}
		}
		for (Map.Entry<Canvas.Key, Entry> one : CANVASES.entrySet()) {
			Canvas.Key key = one.getKey();
			Entry entry = one.getValue();
			if (!entry.drawn || Vec3.atCenterOf(key.pos()).distanceToSqr(camera) > REACH * REACH) {
				continue;
			}
			if (buffer == null) {
				buffer = buffers.getBuffer(picture.type);
			}
			int light = LevelRenderer.getLightColor(level, key.depth() % SIZE == 0 ? key.pos().relative(key.face()) : key.pos());
			float u = entry.tile % TILES / (float) TILES;
			float v = entry.tile / TILES / (float) TILES;
			float part = 1.0F / TILES;
			float depth = key.depth() / (float) SIZE;
			Overlays.corner(buffer, camera, key.pos(), key.face(), depth, 0.0F, 0.0F, 0.003F, u, v, 0xFFFFFF, 1.0F, light);
			Overlays.corner(buffer, camera, key.pos(), key.face(), depth, 0.0F, 1.0F, 0.003F, u, v + part, 0xFFFFFF, 1.0F, light);
			Overlays.corner(buffer, camera, key.pos(), key.face(), depth, 1.0F, 1.0F, 0.003F, u + part, v + part, 0xFFFFFF, 1.0F, light);
			Overlays.corner(buffer, camera, key.pos(), key.face(), depth, 1.0F, 0.0F, 0.003F, u + part, v, 0xFFFFFF, 1.0F, light);
		}
		if (buffer != null) {
			buffers.endBatch(picture.type);
		}
	}

	/** Snow and mud lie thick on the wall: lit from above, with a shadow at the lower edge. */
	private static int[] paint(Canvas.Key key, Canvas canvas) {
		int[] pixels = new int[SIZE * SIZE];
		int seed = key.pos().hashCode();
		for (int v = 0; v < SIZE; v++) {
			for (int u = 0; u < SIZE; u++) {
				byte spot = canvas.at(u, v);
				if (spot != Canvas.SNOW && spot != Canvas.MUD) {
					continue;
				}
				boolean above = v > 0 && canvas.at(u, v - 1) == spot;
				boolean below = v + 1 < SIZE && canvas.at(u, v + 1) == spot;
				boolean beside = u > 0 && canvas.at(u - 1, v) == spot && u + 1 < SIZE && canvas.at(u + 1, v) == spot;
				float grain = Noise.at(u + seed, v, 5);
				float light = (above || v == 0 ? 0.0F : 0.12F) - (below || v == SIZE - 1 ? 0.0F : 0.2F) + (grain - 0.5F) * 0.12F;
				float alpha = above && below && beside ? 1.0F : 0.88F;
				if (spot == Canvas.SNOW) {
					float tone = Math.clamp(0.93F + light * 0.6F, 0.0F, 1.0F);
					pixels[v * SIZE + u] = WindowArt.argb(alpha, tone * 0.96F, tone * 0.98F, tone);
				} else {
					float tone = 1.0F + light * 1.6F;
					// Wet mud is dark and shiny, dry mud light and dull.
					boolean dry = canvas.isDry();
					float shine = !dry && grain > 0.93F ? 0.22F : 0.0F;
					float red = dry ? 0.56F : 0.29F;
					float green = dry ? 0.43F : 0.20F;
					float blue = dry ? 0.31F : 0.13F;
					if (dry && Noise.at((u + seed) / 3 + v / 4, v / 3, 9) > 0.86F) {
						tone *= 0.8F;
					}
					pixels[v * SIZE + u] = WindowArt.argb(alpha, red * tone + shine, green * tone + shine, blue * tone + shine);
				}
			}
		}
		return pixels;
	}
}
