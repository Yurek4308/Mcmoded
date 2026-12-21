package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;

/** A flying drop. It is longer the faster it flies, and where it falls back into the water it leaves a small ring. */
final class WaterDrop extends WaterShape {
	private static final double GRAVITY = 0.032;
	private static final int PICTURES = 3;
	private static final float RING_CHANCE = 0.22F;

	private final TextureAtlasSprite sprite;
	private final float size;

	WaterDrop(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, float size) {
		super(level, x, y, z);
		this.size = size;
		hasPhysics = true;
		setSize(0.04F, 0.04F);
		setPos(x, y, z);
		xo = x;
		yo = y;
		zo = z;
		xd = dx;
		yd = dy;
		zd = dz;
		lifetime = 50;
		sprite = picture("water_drop_" + random.nextInt(PICTURES));
		tint(0.5F + 0.4F * random.nextFloat());
	}

	@Override
	public void tick() {
		super.tick();
		if (removed) {
			return;
		}
		yd -= GRAVITY;
		move(xd, yd, zd);
		xd *= 0.98;
		yd *= 0.99;
		zd *= 0.98;
		if (onGround) {
			remove();
		} else if (yd < 0.0 && level.getFluidState(BlockPos.containing(x, y, z)).is(FluidTags.WATER)) {
			double surface = Splashes.surfaceAt(level, x, y, z);
			if (y < surface) {
				remove();
				if (random.nextFloat() < RING_CHANCE) {
					Minecraft.getInstance().particleEngine.add(new FoamRing(level, x, surface, z, 0.03F, 0.2F + 3.0F * size, 0, 12, false));
				}
			}
		}
	}

	@Override
	void draw(VertexConsumer buffer, float x, float y, float z, Camera camera, float partialTick) {
		// Along the flight, and across both the flight and the line of sight.
		float speed = (float) Math.sqrt(xd * xd + yd * yd + zd * zd);
		float ax = speed < 0.01F ? 0.0F : (float) xd / speed;
		float ay = speed < 0.01F ? 1.0F : (float) yd / speed;
		float az = speed < 0.01F ? 0.0F : (float) zd / speed;
		float bx = ay * z - az * y;
		float by = az * x - ax * z;
		float bz = ax * y - ay * x;
		float across = Mth.sqrt(bx * bx + by * by + bz * bz);
		if (across < 1.0E-4F) {
			return;
		}
		float wide = size / across;
		float longer = size * (1.0F + 3.0F * Math.min(speed, 0.5F));
		bx *= wide;
		by *= wide;
		bz *= wide;
		ax *= longer;
		ay *= longer;
		az *= longer;
		int light = getLightColor(partialTick);
		corner(buffer, x - ax - bx, y - ay - by, z - az - bz, sprite.getU0(), sprite.getV1(), 0.95F, light);
		corner(buffer, x + ax - bx, y + ay - by, z + az - bz, sprite.getU0(), sprite.getV0(), 0.95F, light);
		corner(buffer, x + ax + bx, y + ay + by, z + az + bz, sprite.getU1(), sprite.getV0(), 0.95F, light);
		corner(buffer, x - ax + bx, y - ay + by, z - az + bz, sprite.getU1(), sprite.getV1(), 0.95F, light);
	}
}
