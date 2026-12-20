package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A moving piece of water that has a shape of its own instead of a flat picture. */
abstract class WaterShape extends Particle {
	private static final int PALE = 0xEAF6FF;

	/** Corners of the piece that is drawn right now, as seen from the camera. */
	private final float[] corner = new float[12];
	private final float[] texture = new float[8];
	private final float[] clear = new float[4];
	private int corners;

	WaterShape(ClientLevel level, double x, double y, double z) {
		super(level, x, y, z);
		hasPhysics = false;
	}

	static TextureAtlasSprite picture(String name) {
		return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(LivingSeasons.id(name));
	}

	/** Takes the colour of the water here, made paler, because it is full of air. */
	final void tint(float paleness) {
		int water = BiomeColors.getAverageWaterColor(level, BlockPos.containing(x, y, z));
		rCol = Mth.lerp(paleness, (water >> 16 & 255) / 255.0F, (PALE >> 16 & 255) / 255.0F);
		gCol = Mth.lerp(paleness, (water >> 8 & 255) / 255.0F, (PALE >> 8 & 255) / 255.0F);
		bCol = Mth.lerp(paleness, (water & 255) / 255.0F, (PALE & 255) / 255.0F);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		if (age++ >= lifetime) {
			remove();
		}
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	@Override
	public final void render(VertexConsumer buffer, Camera camera, float partialTick) {
		Vec3 eye = camera.getPosition();
		draw(buffer, (float) (Mth.lerp(partialTick, xo, x) - eye.x), (float) (Mth.lerp(partialTick, yo, y) - eye.y),
				(float) (Mth.lerp(partialTick, zo, z) - eye.z), camera, partialTick);
	}

	/** Draws the shape around its middle, which is given as seen from the camera. */
	abstract void draw(VertexConsumer buffer, float x, float y, float z, Camera camera, float partialTick);

	/** Adds a corner. After the fourth one the piece is drawn. */
	final void corner(VertexConsumer buffer, float x, float y, float z, float u, float v, float alpha, int light) {
		corner[corners * 3] = x;
		corner[corners * 3 + 1] = y;
		corner[corners * 3 + 2] = z;
		texture[corners * 2] = u;
		texture[corners * 2 + 1] = v;
		clear[corners] = alpha;
		if (++corners < 4) {
			return;
		}
		corners = 0;
		// Only the side that faces the camera is drawn by the game, so turn it there.
		boolean away = facing() < 0.0F;
		for (int i = 0; i < 4; i++) {
			int k = away ? 3 - i : i;
			buffer.addVertex(corner[k * 3], corner[k * 3 + 1], corner[k * 3 + 2]).setUv(texture[k * 2], texture[k * 2 + 1])
					.setColor(rCol, gCol, bCol, clear[k]).setLight(light);
		}
	}

	private float facing() {
		float ax = corner[6] - corner[0];
		float ay = corner[7] - corner[1];
		float az = corner[8] - corner[2];
		float bx = corner[9] - corner[3];
		float by = corner[10] - corner[4];
		float bz = corner[11] - corner[5];
		float mx = corner[0] + corner[6];
		float my = corner[1] + corner[7];
		float mz = corner[2] + corner[8];
		return -((ay * bz - az * by) * mx + (az * bx - ax * bz) * my + (ax * by - ay * bx) * mz);
	}

	/** As bright as the air above, because the water itself is darker. */
	@Override
	protected int getLightColor(float partialTick) {
		return LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.6, z));
	}

	/** From 0 to 1 over the life of this shape. */
	final float lived(float partialTick) {
		return Mth.clamp((age - 1 + partialTick) / lifetime, 0.0F, 1.0F);
	}
}
