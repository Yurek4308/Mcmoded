package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A butterfly that flutters from flower to flower, or a moth that cannot leave a lamp. Two wings on a hinge. */
final class ButterflyParticle extends TextureSheetParticle {
	private static final int FLOWER_REACH = 7;
	private static final double SHY = 2.4;
	private static final double FAR = 40.0;

	private static final List<ButterflyParticle> ALL = new ArrayList<>();

	private final boolean moth;
	/** The lamp of a moth. */
	private final BlockPos lamp;
	private final float size;
	private final float beat;
	@Nullable
	private BlockPos flower;
	private Vec3 target;
	private int patience;
	private int resting;
	private boolean leaving;
	private long lastSeen;
	private float heading;
	private float oldHeading;
	private float flap;
	private float oldFlap;

	private ButterflyParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, boolean moth) {
		super(level, x, y, z);
		this.moth = moth;
		pickSprite(sprites);
		lamp = BlockPos.containing(x, y, z);
		target = new Vec3(x, y, z);
		size = (moth ? 0.09F : 0.16F) + random.nextFloat() * 0.04F;
		beat = random.nextFloat() * Mth.TWO_PI;
		heading = random.nextFloat() * Mth.TWO_PI;
		oldHeading = heading;
		lifetime = 900 + random.nextInt(1200);
		setSize(0.1F, 0.1F);
		// Moths would only get stuck on their lamp.
		hasPhysics = !moth;
		alpha = 0.0F;
		lastSeen = level.getGameTime();
		ALL.add(this);
		if (!moth && random.nextBoolean()) {
			resting = 40 + random.nextInt(80);
			flower = BlockPos.containing(x, y - 0.6, z);
		}
	}

	static void reset() {
		ALL.clear();
	}

	/** The game can throw particles away without a word, so those that have not moved for a while do not count. */
	static int count(boolean moths) {
		ClientLevel now = Minecraft.getInstance().level;
		ALL.removeIf(each -> each.level != now || !each.isAlive() || now.getGameTime() - each.lastSeen > 40L);
		int count = 0;
		for (ButterflyParticle each : ALL) {
			count += each.moth == moths ? 1 : 0;
		}
		return count;
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oldHeading = heading;
		oldFlap = flap;
		lastSeen = level.getGameTime();
		age++;
		if (!leaving && (age > lifetime || !(moth ? SummerLife.isMothTime(level) && level.getBlockState(lamp).getLightEmission() >= SummerLife.BRIGHT : SummerLife.isButterflyTime(level)))) {
			leaving = true;
			resting = 0;
			age = lifetime;
		}
		alpha = Mth.approach(alpha, leaving && age > lifetime + 40 ? 0.0F : 1.0F, 0.05F);
		if (leaving && alpha <= 0.0F || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) > FAR * FAR) {
			remove();
			return;
		}
		Player near = moth ? null : level.getNearestPlayer(x, y, z, SHY, false);
		boolean startled = near != null && (near.isSprinting() || near.distanceToSqr(x, y, z) < 1.4);
		if (resting > 0) {
			resting--;
			flap = 1.1F + 0.4F * Mth.sin(age * 0.07F + beat);
			if (!startled && isFlower(flower)) {
				return;
			}
			resting = 0;
		}
		flap = 0.45F + 0.95F * Mth.sin(age * (moth ? 1.9F : 1.25F) + beat);
		Vec3 here = new Vec3(x, y, z);
		if (startled) {
			target = here.add(here.subtract(near.position()).normalize().scale(5.0)).add(0.0, 1.5, 0.0);
			flower = null;
			patience = 40;
		} else if (leaving) {
			target = here.add(xd * 20.0, 4.0, zd * 20.0);
		} else if (moth) {
			double angle = age * 0.16 + beat + Math.sin(age * 0.05) * 1.5;
			double radius = 0.75 + 0.35 * Math.sin(age * 0.09 + beat * 2.0F);
			target = Vec3.atCenterOf(lamp).add(Math.cos(angle) * radius, 0.15 + 0.35 * Math.sin(age * 0.13 + beat), Math.sin(angle) * radius);
		} else if (here.distanceToSqr(target) < 0.03 || patience-- <= 0) {
			if (isFlower(flower) && here.distanceToSqr(target) < 0.03) {
				resting = 50 + random.nextInt(140);
				xd = 0.0;
				yd = 0.0;
				zd = 0.0;
				flower = flower.immutable();
				return;
			}
			chooseTarget(here);
		}
		Vec3 way = target.subtract(here);
		double distance = Math.max(0.001, way.length());
		// It slows down before it lands, and staggers like any butterfly.
		double speed = Math.min(moth ? 0.09 : startled || leaving ? 0.12 : 0.065, distance * 0.25);
		double stagger = Math.min(1.0, distance);
		xd = Mth.lerp(0.14, xd, way.x / distance * speed + Math.sin(age * 0.21 + beat) * 0.035 * stagger);
		zd = Mth.lerp(0.14, zd, way.z / distance * speed + Math.cos(age * 0.17 + beat) * 0.035 * stagger);
		yd = Mth.lerp(0.18, yd, way.y / distance * speed + Math.sin(age * 0.45 + beat) * 0.045 * stagger);
		if (xd * xd + zd * zd > 0.0002) {
			float wanted = (float) Math.atan2(xd, zd);
			heading += Mth.clamp(Mth.wrapDegrees((wanted - heading) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, -0.35F, 0.35F);
		}
		move(xd, yd, zd);
	}

	private boolean isFlower(@Nullable BlockPos pos) {
		return pos != null && level.getBlockState(pos).is(BlockTags.FLOWERS);
	}

	private void chooseTarget(Vec3 here) {
		patience = 160;
		flower = null;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < 40 && random.nextInt(50) != 0; i++) {
			pos.set(here.x + random.nextInt(FLOWER_REACH * 2 + 1) - FLOWER_REACH, here.y + random.nextInt(6) - 3.5, here.z + random.nextInt(FLOWER_REACH * 2 + 1) - FLOWER_REACH);
			BlockState state = level.getBlockState(pos);
			if (state.is(BlockTags.FLOWERS)) {
				flower = pos.immutable();
				Vec3 offset = state.getOffset(level, pos);
				double top = state.getShape(level, pos).max(Direction.Axis.Y);
				target = new Vec3(pos.getX() + 0.5 + offset.x, pos.getY() + Math.max(0.35, Double.isFinite(top) ? top : 0.6), pos.getZ() + 0.5 + offset.z);
				return;
			}
		}
		target = here.add((random.nextDouble() - 0.5) * 8.0, (random.nextDouble() - 0.55) * 2.5, (random.nextDouble() - 0.5) * 8.0);
		patience = 60;
	}

	@Override
	public void render(VertexConsumer buffer, Camera camera, float partialTick) {
		Vec3 eye = camera.getPosition();
		float px = (float) (Mth.lerp(partialTick, xo, x) - eye.x);
		float py = (float) (Mth.lerp(partialTick, yo, y) - eye.y) + 0.02F;
		float pz = (float) (Mth.lerp(partialTick, zo, z) - eye.z);
		float angle = Mth.lerp(partialTick, oldHeading, heading);
		float wing = Mth.lerp(partialTick, oldFlap, flap);
		float fx = Mth.sin(angle) * size;
		float fz = Mth.cos(angle) * size;
		// On a flower it sits flat, in the air the head is a little higher.
		float lift = resting > 0 ? 0.0F : size * 0.35F;
		int light = getLightColor(partialTick);
		for (int side = -1; side <= 1; side += 2) {
			float out = Mth.cos(wing) * side * 1.5F;
			float ox = fz * out;
			float oy = Mth.sin(wing) * size * 1.5F;
			float oz = -fx * out;
			float[][] corners = {{px + fx, py + lift, pz + fz, getU0(), getV0()}, {px + fx + ox, py + lift + oy, pz + fz + oz, getU1(), getV0()},
					{px - fx + ox, py - lift + oy, pz - fz + oz, getU1(), getV1()}, {px - fx, py - lift, pz - fz, getU0(), getV1()}};
			for (int i = 0; i < 4; i++) {
				vertex(buffer, corners[i], light);
			}
			for (int i = 3; i >= 0; i--) {
				vertex(buffer, corners[i], light);
			}
		}
	}

	private void vertex(VertexConsumer buffer, float[] corner, int light) {
		buffer.addVertex(corner[0], corner[1], corner[2]).setUv(corner[3], corner[4]).setColor(rCol, gCol, bCol, alpha).setLight(light);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites, boolean moth) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new ButterflyParticle(level, x, y, z, sprites, moth);
		}
	}
}
