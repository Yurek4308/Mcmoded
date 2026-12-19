package io.github.yurek4308.livingseasons;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class MudBallEntity extends ThrowableItemProjectile {
	public MudBallEntity(EntityType<? extends MudBallEntity> type, Level level) {
		super(type, level);
	}

	MudBallEntity(Level level, LivingEntity thrower) {
		super(SeasonEntities.MUD_BALL, thrower, level);
	}

	@Override
	protected Item getDefaultItem() {
		return SeasonItems.MUD_BALL;
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		// Harmless, but a push is a push.
		hit.getEntity().hurt(damageSources().thrown(this, getOwner()), 0.0F);
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (level() instanceof ServerLevel server) {
			Paintings.splat(server, hit, Canvas.MUD);
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (level() instanceof ServerLevel server) {
			server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), getX(), getY(), getZ(), 14,
					0.1, 0.1, 0.1, 0.1);
			server.playSound(null, blockPosition(), SeasonSounds.STEP_MUD, SoundSource.NEUTRAL, 1.0F, 1.1F);
			discard();
		}
	}
}
