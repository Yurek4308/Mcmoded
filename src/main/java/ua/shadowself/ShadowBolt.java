package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Снаряд тіні: стріла лука або кинуте копйо. */
public class ShadowBolt extends ThrownItemEntity {
    private float damage = 4;
    private int bindTicks;
    /** Радіус і сила вибуху, павутина, вогонь, блискавка, самонаведення. */
    public float boom, boomDamage, web;
    public boolean fire, thunder;
    public LivingEntity homing;

    public ShadowBolt(EntityType<? extends ShadowBolt> type, World world) {
        super(type, world);
    }

    public ShadowBolt(LivingEntity owner, World world, float damage, int bindTicks) {
        super(ModEntities.BOLT, owner, world);
        this.damage = damage * (owner instanceof ServerPlayerEntity p ? Skills.power(p) : 1);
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
            getWorld().addParticle(ModParticles.WISP, getX(), getY() + 0.1, getZ(), 0, 0, 0);
        } else if (age > 200) {
            discard();
        } else if (homing != null && age > 12) {
            if (!homing.isAlive()) homing = null;
            else setVelocity(getVelocity().multiply(0.82).add(homing.getPos().add(0, homing.getHeight() * 0.6, 0).subtract(getPos()).normalize().multiply(0.42)));
        }
    }

    @Override
    protected boolean canHit(Entity e) {
        // Свої не заважають: тіні пролітає наскрізь, а бунтівна тінь не ранить двійників
        return super.canHit(e) && !(e instanceof ShadowBolt) && !(getOwner() instanceof RebelShadow && e instanceof RebelShadow);
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (getWorld().isClient) return;
        if (hit.getEntity() instanceof LivingEntity e) e.timeUntilRegen = 0; // щоб віяло влучало всіма снарядами
        hit.getEntity().damage(getDamageSources().thrown(this, getOwner()), damage);
        if (fire) hit.getEntity().setOnFireFor(5);
        if (bindTicks > 0 && hit.getEntity() instanceof LivingEntity target) {
            target.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, bindTicks));
        }
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
        if (getWorld().isClient) return;
        if (getOwner() instanceof ServerPlayerEntity p) {
            Vec3d at = hit.getPos();
            if (boom > 0) Skills.burst(p, at, boom, boomDamage);
            if (thunder) Skills.lightning(p.getServerWorld(), at);
            if (web > 0) {
                for (LivingEntity e : ShadowLogic.enemies(p, at, web)) Skills.hold(p, e, 90);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, web * 0.8f, 0, 60));
            }
        }
        discard();
    }
}
