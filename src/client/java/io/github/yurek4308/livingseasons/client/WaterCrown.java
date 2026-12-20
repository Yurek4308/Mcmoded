package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** The wall of water that is thrown up around something that falls in. It opens like a flower and sinks back. */
final class WaterCrown extends WaterShape {
	private static final int SIDES = 20;
	/** The wall leans outwards in two steps, which makes it look bent. */
	private static final int STEPS = 2;
	private static final int PICTURES = 3;

	private final TextureAtlasSprite[] sprites = new TextureAtlasSprite[PICTURES];
	private final float size;
	/** How much higher or lower than the others each corner stands. */
	private final float[] ragged = new float[SIDES];
	/** How many sides share one picture. */
	private final int shared;

	WaterCrown(ClientLevel level, double x, double y, double z, float size) {
		super(level, x, y, z);
		this.size = size;
		lifetime = 11 + Math.round(6.0F * size);
		for (int i = 0; i < PICTURES; i++) {
			sprites[i] = picture("splash_crown_" + i);
		}
		for (int i = 0; i < SIDES; i++) {
			ragged[i] = 0.78F + 0.44F * random.nextFloat();
		}
		// A picture is about as wide as a block.
		shared = Mth.clamp(Math.round(SIDES / (size * 5.0F)), 2, 7);
		tint(0.7F);
	}

	@Override
	void draw(VertexConsumer buffer, float x, float y, float z, Camera camera, float partialTick) {
		float lived = lived(partialTick);
		float rise = Mth.sin(Mth.PI * (float) Math.pow(lived, 0.6));
		float height = rise * (0.35F + 0.75F * size);
		float foot = 0.28F + 0.62F * size * Mth.sqrt(lived);
		float lean = (0.16F + 0.34F * size) * lived;
		float alpha = 0.88F * Math.min(1.0F, (1.0F - lived) * 3.0F);
		if (height < 0.02F || alpha < 0.02F) {
			return;
		}
		TextureAtlasSprite sprite = sprites[Math.min(PICTURES - 1, (int) (lived * PICTURES))];
		int light = getLightColor(partialTick);
		// The far side first, so that it shines through the near one.
		int far = Math.round((float) Mth.atan2(z, x) / Mth.TWO_PI * SIDES);
		for (int i = 0; i < SIDES; i++) {
			int side = Math.floorMod(far + (i % 2 == 0 ? -1 - i / 2 : i / 2), SIDES);
			for (int step = 0; step < STEPS; step++) {
				wall(buffer, x, y, z, side, step, foot, height, lean, sprite, alpha, light);
			}
		}
	}

	private void wall(VertexConsumer buffer, float x, float y, float z, int side, int step, float foot, float height, float lean, TextureAtlasSprite sprite,
			float alpha, int light) {
		float along = (float) (side % shared) / shared;
		float next = along + 1.0F / shared;
		corner(buffer, x, y, z, side, step, foot, height, lean, sprite, along, alpha, light);
		corner(buffer, x, y, z, side, step + 1, foot, height, lean, sprite, along, alpha, light);
		corner(buffer, x, y, z, side + 1, step + 1, foot, height, lean, sprite, next, alpha, light);
		corner(buffer, x, y, z, side + 1, step, foot, height, lean, sprite, next, alpha, light);
	}

	private void corner(VertexConsumer buffer, float x, float y, float z, int side, int step, float foot, float height, float lean, TextureAtlasSprite sprite,
			float u, float alpha, int light) {
		float angle = side * Mth.TWO_PI / SIDES;
		float up = (float) step / STEPS;
		float radius = foot + lean * up * up;
		float tall = height * ragged[side % SIDES] * up;
		corner(buffer, x + Mth.cos(angle) * radius, y + tall - 0.03F, z + Mth.sin(angle) * radius, sprite.getU(u), sprite.getV(1.0F - up), alpha, light);
	}
}
