package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** When the hole in the water closes, a column shoots up in its middle, and its tip breaks into drops. */
final class WaterColumn extends WaterShape {
	private static final int SIDES = 8;
	/** How thick the column is, from the foot to the tip. */
	private static final float[] PROFILE = {1.5F, 0.85F, 0.62F, 0.52F, 0.5F, 0.62F, 0.55F, 0.12F};
	private static final int TIP_DROPS = 14;

	private final TextureAtlasSprite sprite = picture("splash_column");
	private final float size;
	private final float seed = random.nextFloat() * Mth.TWO_PI;
	private int delay;
	private boolean broken;

	WaterColumn(ClientLevel level, double x, double y, double z, float size, int delay) {
		super(level, x, y, z);
		this.size = size;
		this.delay = delay;
		lifetime = 14 + Math.round(7.0F * size);
		tint(0.72F);
	}

	@Override
	public void tick() {
		if (delay > 0) {
			delay--;
			return;
		}
		super.tick();
		if (!broken && age > lifetime * 0.45F) {
			broken = true;
			for (int i = 0; i < TIP_DROPS; i++) {
				float angle = random.nextFloat() * Mth.TWO_PI;
				float out = 0.02F + 0.06F * random.nextFloat();
				Minecraft.getInstance().particleEngine.add(new WaterDrop(level, x, y + height(0.5F) * (0.8F + 0.2F * random.nextFloat()), z, Mth.cos(angle) * out,
						0.04F + 0.12F * random.nextFloat(), Mth.sin(angle) * out, 0.05F + 0.05F * random.nextFloat()));
			}
		}
	}

	private float height(float lived) {
		return (0.35F + 1.35F * size) * Mth.sin(Mth.PI * (float) Math.pow(lived, 0.75));
	}

	@Override
	void draw(VertexConsumer buffer, float x, float y, float z, Camera camera, float partialTick) {
		if (delay > 0) {
			return;
		}
		float lived = lived(partialTick);
		float height = height(lived);
		float alpha = 0.92F * Math.min(1.0F, (1.0F - lived) * 4.0F);
		if (height < 0.05F || alpha < 0.02F) {
			return;
		}
		float thick = (0.1F + 0.15F * size) * (1.0F - 0.35F * lived);
		int light = getLightColor(partialTick);
		int far = Math.round((float) Mth.atan2(z, x) / Mth.TWO_PI * SIDES);
		// The near half covers the far one, so the far one can be left out.
		for (int side = far + SIDES / 4; side < far + SIDES * 3 / 4 + 1; side++) {
			for (int step = 0; step < PROFILE.length - 1; step++) {
				corner(buffer, x, y, z, side, step, 0, thick, height, age + partialTick, alpha, light);
				corner(buffer, x, y, z, side, step + 1, 0, thick, height, age + partialTick, alpha, light);
				corner(buffer, x, y, z, side + 1, step + 1, 1, thick, height, age + partialTick, alpha, light);
				corner(buffer, x, y, z, side + 1, step, 1, thick, height, age + partialTick, alpha, light);
			}
		}
	}

	private void corner(VertexConsumer buffer, float x, float y, float z, int side, int step, int edge, float thick, float height, float time, float alpha, int light) {
		float angle = side * Mth.TWO_PI / SIDES;
		float up = (float) step / (PROFILE.length - 1);
		// It wobbles and bends a little on its way up.
		float wobble = seed + step * 2.1F - time * 0.55F;
		float radius = thick * PROFILE[step] * (1.0F + 0.28F * up * Mth.sin(wobble));
		x += 0.35F * thick * up * Mth.sin(wobble * 0.5F);
		z += 0.35F * thick * up * Mth.cos(wobble * 0.43F);
		int piece = Math.floorMod(side - edge, 4);
		corner(buffer, x + Mth.cos(angle) * radius, y + height * up - 0.02F, z + Mth.sin(angle) * radius, sprite.getU((piece + edge) / 4.0F), sprite.getV(1.0F - up),
				alpha, light);
	}
}
