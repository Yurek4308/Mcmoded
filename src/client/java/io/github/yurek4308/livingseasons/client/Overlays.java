package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Thin pictures on top of blocks: what sticks to windows and walls, and footprints. */
final class Overlays {
	/** Far enough from the block not to flicker, too near to see the gap. */
	private static final float LIFT = 0.0035F;

	private Overlays() {
	}

	/** Works like the texture of an entity, so that shader packs know what to do with it, but leaves the depth alone. */
	static RenderType type(ResourceLocation texture) {
		return RenderType.create("livingseasons_overlay", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
				RenderType.CompositeState.builder()
						.setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
						.setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
						.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
						.setCullState(RenderStateShard.NO_CULL)
						.setLightmapState(RenderStateShard.LIGHTMAP)
						.setOverlayState(RenderStateShard.OVERLAY)
						.setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
						.setWriteMaskState(RenderStateShard.COLOR_WRITE)
						.createCompositeState(false));
	}

	/** A picture that this mod paints itself. */
	static final class Picture {
		final ResourceLocation id;
		final RenderType type;
		final int width;
		final int height;
		private final DynamicTexture texture;

		Picture(String name, int width, int height) {
			this.width = width;
			this.height = height;
			id = LivingSeasons.id("painted/" + name);
			texture = new DynamicTexture(width, height, false);
			Minecraft.getInstance().getTextureManager().register(id, texture);
			type = type(id);
		}

		/** @param pixels alpha, red, green and blue */
		void show(int[] pixels) {
			show(pixels, 0, 0, width, height);
		}

		void show(int[] pixels, int left, int top, int wide, int high) {
			NativeImage image = texture.getPixels();
			if (image == null) {
				return;
			}
			for (int y = 0; y < high; y++) {
				for (int x = 0; x < wide; x++) {
					int color = pixels[y * wide + x];
					// The game stores red and blue the other way round.
					image.setPixelRGBA(left + x, top + y, color & 0xFF00FF00 | (color & 255) << 16 | color >> 16 & 255);
				}
			}
			texture.bind();
			image.upload(0, left, top, left, top, wide, high, false, false);
		}

		void close() {
			Minecraft.getInstance().getTextureManager().release(id);
		}
	}

	/** Dots per block for everything painted here. */
	static int detail() {
		int wanted = SeasonConfig.get().windowDetail;
		if (wanted > 0) {
			return Math.clamp(Integer.highestOneBit(wanted), 16, 128);
		}
		int pack = Minecraft.getInstance().getModelManager().getBlockModelShaper().getParticleIcon(Blocks.GLASS.defaultBlockState())
				.contents().width();
		// Drops need a few more dots than the blocks of the game to look like drops.
		return Math.clamp(Integer.highestOneBit(pack) * 2, 64, 128);
	}

	/** Adds one corner of a picture on a side of a block. Positions on the side are parts of a block, down from the top. */
	static void corner(VertexConsumer buffer, Vec3 camera, BlockPos pos, Direction face, float depth, float u, float v, float lift,
			float textureU, float textureV, int color, float alpha, int light) {
		float out = depth + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : -1.0F) * (LIFT + lift);
		double x = pos.getX() - camera.x;
		double y = pos.getY() - camera.y;
		double z = pos.getZ() - camera.z;
		switch (face.getAxis()) {
			case X -> {
				x += out;
				y += 1.0 - v;
				z += u;
			}
			case Y -> {
				x += u;
				y += out;
				z += v;
			}
			default -> {
				x += u;
				y += 1.0 - v;
				z += out;
			}
		}
		vertex(buffer, x, y, z, textureU, textureV, color, alpha, light);
	}

	static void vertex(VertexConsumer buffer, double x, double y, double z, float u, float v, int color, float alpha, int light) {
		buffer.addVertex((float) x, (float) y, (float) z)
				.setColor(color >> 16 & 255, color >> 8 & 255, color & 255, Math.clamp(Math.round(alpha * 255.0F), 0, 255))
				.setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
	}
}
