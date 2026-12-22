package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Glows that shader packs show as glows. A pack draws the lightning shader in its own way: one leaves it out, another
 * paints it pale blue and solid. Glowing eyes they all show in the colour they are given, so under a shader pack the
 * glows of the mod are drawn the way eyes are, from the solid middle of a white texture.
 */
final class Glow {
	private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(LivingSeasons.MOD_ID, "textures/misc/glow.png");
	/** The middle of the texture, which is solid white. */
	private static final float MIDDLE = 0.5F;
	private static final RenderType SHADED = RenderType.create("livingseasons_shaded_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
			RenderType.CompositeState.builder()
					.setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
					.setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
					.setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
					.setCullState(RenderStateShard.NO_CULL)
					.setWriteMaskState(RenderStateShard.COLOR_WRITE)
					.createCompositeState(false));

	private Glow() {
	}

	/** The kind to draw with: the plain one without a shader pack. */
	static RenderType type(RenderType plain) {
		return ShaderSupport.isActive() ? SHADED : plain;
	}

	/** Takes corners with a position and a colour, as for the lightning shader, whichever way they are drawn. */
	static VertexConsumer buffer(MultiBufferSource.BufferSource buffers, RenderType plain) {
		RenderType type = type(plain);
		VertexConsumer buffer = buffers.getBuffer(type);
		return type == SHADED ? new Shaded(buffer) : buffer;
	}

	static void end(MultiBufferSource.BufferSource buffers, RenderType plain) {
		buffers.endBatch(type(plain));
	}

	/** Fills in what eyes need. They are added to the picture, so the colour is multiplied by how strong it is. */
	private record Shaded(VertexConsumer inner) implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			inner.addVertex(x, y, z).setUv(MIDDLE, MIDDLE).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			inner.setColor(red * alpha / 255, green * alpha / 255, blue * alpha / 255, alpha);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this;
		}
	}
}
