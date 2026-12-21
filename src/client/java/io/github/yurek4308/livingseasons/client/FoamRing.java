package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * A ring of foam that spreads over the water and fades, or a patch of foam in the middle. It lies on the water
 * wherever that is, so it bends down a rapid, ends at the shore and drifts along with the stream.
 */
final class FoamRing extends WaterShape {
	private static final int SIDES = 24;
	private static final int PICTURES = 3;
	/** Higher above the water with shader packs, because those make waves. */
	private static final float LIFT = 0.025F;
	private static final float LIFT_OVER_WAVES = 0.09F;
	private static final double DRIFT = 0.03;
	/** Foam further up or down than this belongs to other water. */
	private static final double STEEPEST = 1.2;

	private final TextureAtlasSprite[] sprites = new TextureAtlasSprite[PICTURES];
	private final float from;
	private final float to;
	private final boolean patch;
	/** How many sides share one picture. */
	private final int shared;
	/** How high the water stands at each corner, or not a number where there is none. Inner corners first. */
	private final float[] water = new float[SIDES * 2];
	private final float start = random.nextFloat() * Mth.TWO_PI;
	private int delay;

	FoamRing(ClientLevel level, double x, double y, double z, float from, float to, int delay, int lifetime, boolean patch) {
		super(level, x, y, z);
		this.from = from;
		this.to = to;
		this.delay = delay;
		this.patch = patch;
		this.lifetime = lifetime;
		for (int i = 0; i < PICTURES; i++) {
			sprites[i] = picture("splash_foam_" + i);
		}
		shared = Mth.clamp(Math.round(SIDES / (to * 4.0F)), 2, SIDES / 2);
		rCol = 0.95F;
		gCol = 0.98F;
		bCol = 1.0F;
		look();
	}

	@Override
	public void tick() {
		if (delay > 0) {
			delay--;
			return;
		}
		super.tick();
		if (!removed) {
			BlockPos pos = BlockPos.containing(x, y - 0.1, z);
			FluidState fluid = level.getFluidState(pos);
			Vec3 stream = fluid.getFlow(level, pos);
			x += stream.x * DRIFT;
			z += stream.z * DRIFT;
			look();
		}
	}

	/** Finds the surface below every corner. */
	private void look() {
		for (int i = 0; i < SIDES * 2; i++) {
			float radius = radius(1.0F, i >= SIDES);
			float angle = start + i % SIDES * Mth.TWO_PI / SIDES;
			double surface = Splashes.surfaceAt(level, x + Mth.cos(angle) * radius, y - 0.05, z + Mth.sin(angle) * radius);
			water[i] = Math.abs(surface - y) < STEEPEST ? (float) (surface - y) : Float.NaN;
		}
	}

	private float radius(float partialTick, boolean outer) {
		float lived = lived(partialTick);
		// Fast at first, then slower and slower.
		float spread = 1.0F - (1.0F - lived) * (1.0F - lived);
		float middle = Mth.lerp(spread, from, to);
		float wide = (0.07F + 0.085F * to) * (0.5F + 0.5F * spread);
		return patch ? outer ? middle : 0.0F : Math.max(0.0F, outer ? middle + wide : middle - wide);
	}

	@Override
	void draw(VertexConsumer buffer, float x, float y, float z, Camera camera, float partialTick) {
		if (delay > 0) {
			return;
		}
		float lived = lived(partialTick);
		float alpha = (patch ? 0.8F : 0.75F) * Math.min(1.0F, (1.0F - lived) * 1.3F) * Math.min(1.0F, lived * 12.0F);
		if (alpha < 0.02F) {
			return;
		}
		TextureAtlasSprite sprite = sprites[Math.min(PICTURES - 1, (int) (lived * PICTURES))];
		float lift = ShaderSupport.isActive() ? LIFT_OVER_WAVES : LIFT;
		float inner = radius(partialTick, false);
		float outer = radius(partialTick, true);
		int light = getLightColor(partialTick);
		for (int i = 0; i < SIDES; i++) {
			int next = (i + 1) % SIDES;
			float low = water[i] + water[next] + water[i + SIDES] + water[next + SIDES];
			if (Float.isNaN(low)) {
				continue;
			}
			float a = start + i * Mth.TWO_PI / SIDES;
			float b = start + (i + 1) * Mth.TWO_PI / SIDES;
			float u = (float) (i % shared) / shared;
			float end = u + 1.0F / shared;
			float middle = patch ? 0.3F : 1.0F;
			corner(buffer, x + Mth.cos(a) * inner, y + water[i] + lift, z + Mth.sin(a) * inner, sprite.getU(u), sprite.getV(middle), alpha, light);
			corner(buffer, x + Mth.cos(a) * outer, y + water[i + SIDES] + lift, z + Mth.sin(a) * outer, sprite.getU(u), sprite.getV(0.0F), alpha, light);
			corner(buffer, x + Mth.cos(b) * outer, y + water[next + SIDES] + lift, z + Mth.sin(b) * outer, sprite.getU(end), sprite.getV(0.0F), alpha, light);
			corner(buffer, x + Mth.cos(b) * inner, y + water[next] + lift, z + Mth.sin(b) * inner, sprite.getU(end), sprite.getV(middle), alpha, light);
		}
	}
}
