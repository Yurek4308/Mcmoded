package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.LeafKind;
import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.level.block.Block;

/** A leaf that sways down and drifts with the wind, in the colour of the tree it came from. */
final class LeafParticle extends TextureSheetParticle {
	private static final int[][] COLORS = {
			{0xE08C36, 0xEAAE48, 0xC8742E}, {0xE6C648, 0xF0D662, 0xCFAA36}, {0xCE5438, 0xDC7046, 0xAE3E2E}, {0xA9733E, 0xBA8A4C, 0x8E6236}
	};

	private final float sway;
	private final float spin;
	/** Speed given by a storm, which fades as the leaf slows down. */
	private double flungX;
	private double flungY;
	private double flungZ;

	private LeafParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, LeafKind kind) {
		super(level, x, y, z);
		pickSprite(sprites);
		int[] colors = COLORS[kind.ordinal()];
		int color = colors[random.nextInt(colors.length)];
		setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
		quadSize = 0.09F + random.nextFloat() * 0.06F;
		lifetime = 160 + random.nextInt(80);
		sway = random.nextFloat() * 6.28F;
		spin = (random.nextFloat() - 0.5F) * 0.2F;
		hasPhysics = true;
		setSize(0.1F, 0.1F);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oRoll = roll;
		if (age++ >= lifetime) {
			remove();
			return;
		}
		if (onGround) {
			return;
		}
		Direction wind = SeasonClock.wind();
		double blow = 0.015 + SeasonClock.windStrength() * 0.22;
		double swing = Math.sin(age * 0.12 + sway) * 0.02;
		xd = wind.getStepX() * blow + swing + flungX;
		zd = wind.getStepZ() * blow + Math.cos(age * 0.1 + sway) * 0.02 + flungZ;
		yd = -0.05 - Math.abs(swing) + flungY;
		flungX *= 0.95;
		flungY *= 0.95;
		flungZ *= 0.95;
		roll += spin;
		move(xd, yd, zd);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
				double xSpeed, double ySpeed, double zSpeed) {
			Block tree = level.getBlockState(BlockPos.containing(x, y + 0.2, z)).getBlock();
			LeafKind kind = BareTrees.all().containsKey(tree) ? LeafKind.of(tree)
					: LeafKind.values()[level.getRandom().nextInt(LeafKind.values().length)];
			LeafParticle leaf = new LeafParticle(level, x, y, z, sprites, kind);
			leaf.flungX = xSpeed;
			leaf.flungY = ySpeed;
			leaf.flungZ = zSpeed;
			return leaf;
		}
	}
}
