package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A star on its way down. It ends in a soft flash and a chime, and leaves a shard on wild ground. It breaks nothing. */
public class FallingStarEntity extends Entity {
	private static final int FLIGHT_TICKS = 46;
	private static final double HEIGHT = 78.0;
	private static final double ASIDE = 34.0;
	private static final int WHISTLE_AT = 12;
	private static final double SHOVE_REACH = 3.5;

	private BlockPos place = BlockPos.ZERO;

	public FallingStarEntity(EntityType<? extends FallingStarEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	public static void drop(ServerLevel level, BlockPos place) {
		FallingStarEntity star = new FallingStarEntity(WonderEntities.FALLING_STAR, level);
		float angle = level.getRandom().nextFloat() * Mth.TWO_PI;
		Vec3 target = Vec3.atBottomCenterOf(place);
		Vec3 from = target.add(Mth.cos(angle) * ASIDE, HEIGHT, Mth.sin(angle) * ASIDE);
		star.place = place;
		star.moveTo(from);
		star.setDeltaMovement(target.subtract(from).scale(1.0 / FLIGHT_TICKS));
		level.addFreshEntity(star);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	public void tick() {
		super.tick();
		setPos(position().add(getDeltaMovement()));
		if (level() instanceof ServerLevel server) {
			if (tickCount == WHISTLE_AT) {
				server.playSound(null, place, SeasonSounds.STAR_FALL, SoundSource.AMBIENT, 0.8F, 0.9F + random.nextFloat() * 0.25F);
			}
			if (tickCount >= FLIGHT_TICKS) {
				strike(server, place, random);
				discard();
			}
		} else if (tickCount > FLIGHT_TICKS + 10) {
			discard();
		} else {
			Vec3 way = getDeltaMovement();
			for (int i = 0; i < 3; i++) {
				level().addAlwaysVisibleParticle(WonderBlocks.GLITTER_PARTICLE, true, getX() - way.x * random.nextFloat(), getY() - way.y * random.nextFloat(), getZ() - way.z * random.nextFloat(),
						random.nextGaussian() * 0.03, 0.02, random.nextGaussian() * 0.03);
			}
		}
	}

	/** Where a star comes down. Nobody gets hurt, but whoever stands close is pushed aside. */
	public static void strike(ServerLevel level, BlockPos place, RandomSource random) {
		if (place.getY() <= level.getMinBuildHeight() || level.getBlockState(place.below()).isAir()) {
			return;
		}
		Vec3 at = Vec3.atBottomCenterOf(place);
		level.sendParticles(WonderBlocks.GLITTER_PARTICLE, at.x, at.y + 0.4, at.z, 46, 0.5, 0.4, 0.5, 0.16);
		level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.3, at.z, 12, 0.2, 0.1, 0.2, 0.09);
		level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 0.6, at.z, 1, 0.0, 0.0, 0.0, 0.0);
		level.playSound(null, place, SeasonSounds.STAR_CHIME, SoundSource.AMBIENT, 1.0F, 0.85F + random.nextFloat() * 0.3F);
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(place).inflate(SHOVE_REACH))) {
			Vec3 away = near.position().subtract(at).multiply(1.0, 0.0, 1.0).normalize();
			near.push(away.x * 0.45, 0.28, away.z * 0.45);
			near.hurtMarked = true;
		}
		if (level.getBlockState(place).isAir() && level.getBlockState(place.below()).is(SeasonTags.STARS_REST)) {
			level.setBlockAndUpdate(place, WonderBlocks.STAR_SHARD_BLOCK.defaultBlockState());
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}
}
