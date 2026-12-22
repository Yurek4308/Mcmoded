package io.github.yurek4308.livingseasons.smoke;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * The same glow drawn in eight ways, side by side, to see which of them each shader pack shows as a soft light.
 * From the left: lightning, plain colour, particle added, particle blended, eyes, beacon beam, emissive entity, textured.
 */
final class GlowLab {
	private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(LivingSeasons.MOD_ID, "textures/misc/glow.png");
	private static final int COLOR = 0xFFB25E;
	private static final float SIZE = 1.6F;
	private static final float[] RINGS = {0.0F, 0.14F, 0.4F, 1.0F};
	private static final float[] POWER = {1.0F, 0.52F, 0.17F, 0.0F};

	private static final RenderStateShard.ShaderStateShard PARTICLE_SHADER = new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader);
	private static final RenderType LIGHTNING = ringType("livingseasons_lab_lightning", RenderStateShard.RENDERTYPE_LIGHTNING_SHADER);
	private static final RenderType PLAIN = ringType("livingseasons_lab_plain", RenderStateShard.POSITION_COLOR_SHADER);
	private static final RenderType PARTICLE_ADDED = textured("livingseasons_lab_particle_added", DefaultVertexFormat.PARTICLE, PARTICLE_SHADER,
			RenderStateShard.LIGHTNING_TRANSPARENCY, true);
	private static final RenderType PARTICLE_BLENDED = textured("livingseasons_lab_particle_blended", DefaultVertexFormat.PARTICLE, PARTICLE_SHADER,
			RenderStateShard.TRANSLUCENT_TRANSPARENCY, true);
	private static final RenderType TEXTURED = textured("livingseasons_lab_textured", DefaultVertexFormat.POSITION_TEX_COLOR, new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader),
			RenderStateShard.LIGHTNING_TRANSPARENCY, false);
	private static final List<RenderType> WAYS = List.of(LIGHTNING, PLAIN, PARTICLE_ADDED, PARTICLE_BLENDED, RenderType.eyes(GLOW), RenderType.beaconBeam(GLOW, true),
			RenderType.entityTranslucentEmissive(GLOW), TEXTURED);

	private static boolean registered;
	private static BlockPos first;

	private GlowLab() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("59-glow-lab-night", 160).at(0, 2, -27, 0.0F, 4.0F).withShaders().start(stage -> {
					stage.year(2.4F);
					stage.command("season weather clear");
					stage.command("season mist off");
					stage.command("time set 18000");
					show(stage, -10, 3, -16);
				}).check(client -> hide()),
				new Extra("59-glow-lab-mist", 220).at(0, 2, -27, 0.0F, 4.0F).withShaders().start(stage -> {
					NatureScenes.misty(stage, 22300);
					show(stage, -10, 3, -16);
				}).check(client -> hide()));
	}

	private static RenderType ringType(String name, RenderStateShard.ShaderStateShard shader) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
				.setShaderState(shader)
				.setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
				.setCullState(RenderStateShard.NO_CULL)
				.setWriteMaskState(RenderStateShard.COLOR_WRITE)
				.createCompositeState(false));
	}

	private static RenderType textured(String name, VertexFormat format, RenderStateShard.ShaderStateShard shader, RenderStateShard.TransparencyStateShard transparency,
			boolean lightmap) {
		return RenderType.create(name, format, VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
				.setShaderState(shader)
				.setTextureState(new RenderStateShard.TextureStateShard(GLOW, false, false))
				.setTransparencyState(transparency)
				.setLightmapState(lightmap ? RenderStateShard.LIGHTMAP : RenderStateShard.NO_LIGHTMAP)
				.setCullState(RenderStateShard.NO_CULL)
				.setWriteMaskState(RenderStateShard.COLOR_WRITE)
				.createCompositeState(false));
	}

	/** Puts a lantern under each glow, so that the place of each is clear in every picture. */
	static void show(Stage stage, int x, int y, int z) {
		first = stage.at(x, y, z);
		for (int i = 0; i < WAYS.size(); i++) {
			stage.level().setBlockAndUpdate(first.offset(i * 3, -2, 0), Blocks.SPRUCE_FENCE.defaultBlockState());
		}
		SeasonConfig.get().lightsInMist = false;
		if (!registered) {
			registered = true;
			WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> render(Minecraft.getInstance(), context.camera()));
		}
	}

	static void hide() {
		first = null;
		SeasonConfig.get().lightsInMist = true;
	}

	private static void render(Minecraft client, Camera camera) {
		if (first == null) {
			return;
		}
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		Vector3f left = camera.getLeftVector();
		Vector3f up = camera.getUpVector();
		for (int i = 0; i < WAYS.size(); i++) {
			RenderType type = WAYS.get(i);
			Vec3 at = Vec3.atCenterOf(first.offset(i * 3, 0, 0)).subtract(camera.getPosition());
			VertexConsumer buffer = buffers.getBuffer(type);
			if (type == LIGHTNING || type == PLAIN) {
				rings(buffer, at, left, up);
			} else {
				quad(buffer, at, left, up);
			}
			buffers.endBatch(type);
		}
	}

	private static void rings(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up) {
		for (int ring = 0; ring < 3; ring++) {
			int bright = Math.round(POWER[ring] * 255.0F) << 24 | COLOR;
			int faint = Math.round(POWER[ring + 1] * 255.0F) << 24 | COLOR;
			for (int corner = 0; corner < 12; corner++) {
				float from = corner * Mth.TWO_PI / 12;
				float to = (corner + 1) * Mth.TWO_PI / 12;
				point(buffer, at, left, up, RINGS[ring] * SIZE, from, bright);
				point(buffer, at, left, up, RINGS[ring + 1] * SIZE, from, faint);
				point(buffer, at, left, up, RINGS[ring + 1] * SIZE, to, faint);
				point(buffer, at, left, up, RINGS[ring] * SIZE, to, bright);
			}
		}
	}

	private static void point(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up, float radius, float angle, int color) {
		float a = Mth.cos(angle) * radius;
		float b = Mth.sin(angle) * radius;
		buffer.addVertex((float) at.x + left.x() * a + up.x() * b, (float) at.y + left.y() * a + up.y() * b, (float) at.z + left.z() * a + up.z() * b).setColor(color);
	}

	private static void quad(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up) {
		corner(buffer, at, left, up, -1, -1, 0, 1);
		corner(buffer, at, left, up, -1, 1, 0, 0);
		corner(buffer, at, left, up, 1, 1, 1, 0);
		corner(buffer, at, left, up, 1, -1, 1, 1);
	}

	private static void corner(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up, float a, float b, float u, float v) {
		float x = (float) at.x + (left.x() * a + up.x() * b) * SIZE;
		float y = (float) at.y + (left.y() * a + up.y() * b) * SIZE;
		float z = (float) at.z + (left.z() * a + up.z() * b) * SIZE;
		buffer.addVertex(x, y, z, 0xFF000000 | COLOR, u, v, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0.0F, 1.0F, 0.0F);
	}
}
