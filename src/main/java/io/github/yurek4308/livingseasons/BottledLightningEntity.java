package io.github.yurek4308.livingseasons;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

/** A bottle that calls down one bolt where it breaks. The bolt knows its friends: it only strikes monsters, and sets nothing on fire. */
public class BottledLightningEntity extends ThrowableItemProjectile {
	private static final double REACH = 3.5;
	private static final float DAMAGE = 10.0F;

	public BottledLightningEntity(EntityType<? extends BottledLightningEntity> type, Level level) {
		super(type, level);
	}

	BottledLightningEntity(Level level, LivingEntity thrower) {
		super(WonderEntities.BOTTLED_LIGHTNING, thrower, level);
	}

	@Override
	protected Item getDefaultItem() {
		return WonderBlocks.BOTTLED_LIGHTNING;
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel server)) {
			return;
		}
		discard();
		server.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 0.8F, 1.1F);
		server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 40, 0.3, 0.3, 0.3, 0.8);
		LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
		if (bolt == null) {
			return;
		}
		// One that is only to be seen still wakes lightning rods and cleans copper.
		bolt.moveTo(hit.getLocation());
		bolt.setVisualOnly(true);
		Entity thrower = getOwner();
		bolt.setCause(thrower instanceof ServerPlayer player ? player : null);
		server.addFreshEntity(bolt);
		for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, new AABB(blockPosition()).inflate(REACH), near -> near instanceof Enemy)) {
			if (near instanceof Creeper creeper) {
				BallLightningEntity.charge(creeper);
			} else {
				near.hurt(thrower instanceof LivingEntity living ? damageSources().indirectMagic(this, living) : damageSources().lightningBolt(), DAMAGE);
			}
		}
	}
}
