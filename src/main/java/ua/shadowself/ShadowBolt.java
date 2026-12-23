package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

/** Снаряд тіні: стріла лука або кинуте копйо. */
public class ShadowBolt extends ThrownItemEntity {
    private float damage = 4;
    private int bindTicks;

    public ShadowBolt(EntityType<? extends ShadowBolt> type, World world) {
        super(type, world);
    }

    public ShadowBolt(LivingEntity owner, World world, float damage, int bindTicks) {
        super(ModEntities.BOLT, owner, world);
        this.damage = damage;
        this.bindTicks = bindTicks;
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.BOLT;
    }

    @Override
    protected double getGravity() {
        return 0.015;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            getWorld().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.1, getZ(), 0, 0, 0);
        } else if (age > 200) {
            discard();
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (getWorld().isClient) return;
        hit.getEntity().damage(getDamageSources().thrown(this, getOwner()), damage);
        if (bindTicks > 0 && hit.getEntity() instanceof LivingEntity target) {
            target.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, bindTicks));
        }
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
        if (!getWorld().isClient) discard();
    }
}
