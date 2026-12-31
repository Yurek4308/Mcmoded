package ua.shadowself;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Брила, яку Сліпий кидає туди, куди не може дотягтися. Летить повільно й по дузі, тож відбігти встигнеш. */
public class Boulder extends ThrownEntity {
    private float power = 8;

    public Boulder(EntityType<? extends Boulder> type, World world) {
        super(type, world);
    }

    static Boulder hurl(LivingEntity by, Vec3d from, Vec3d to, float power) {
        Boulder b = new Boulder(ModEntities.BOULDER, by.getWorld());
        b.setOwner(by);
        b.power = power;
        b.setPosition(from);
        Vec3d way = to.add(0, 0.3, 0).subtract(from);
        double flat = Math.sqrt(way.x * way.x + way.z * way.z), t = Math.max(12, flat * 1.25), g = b.getGravity();
        b.setVelocity(way.x / t, way.y / t + g * (t + 1) / 2, way.z / t);
        by.getWorld().spawnEntity(b);
        return b;
    }

    /** Відвалюється від стелі й падає просто сюди. */
    static Boulder fall(LivingEntity by, Vec3d at, float power) {
        Boulder b = new Boulder(ModEntities.BOULDER, by.getWorld());
        double up = 1.6;
        while (up < 9 && by.getWorld().getBlockState(net.minecraft.util.math.BlockPos.ofFloored(at.x, at.y + up + 0.9, at.z)).isAir()) up += 0.5;
        b.setOwner(by);
        b.power = power;
        b.setPosition(at.x, at.y + up, at.z);
        b.setVelocity(0, -0.25, 0);
        by.getWorld().spawnEntity(b);
        return b;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    protected double getGravity() {
        return 0.055;
    }

    @Override
    protected boolean canHit(Entity e) {
        return super.canHit(e) && !(e instanceof Sightless);
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
        if (!(getWorld() instanceof ServerWorld w) || isRemoved()) return;
        Vec3d at = hit.getPos();
        Entity by = getOwner();
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, Box.of(at, 4.4, 4, 4.4), e -> e.isAlive() && e != by && !e.isSpectator())) {
            double far = Math.sqrt(e.squaredDistanceTo(at.x, Math.min(Math.max(at.y, e.getY()), e.getY() + e.getHeight()), at.z));
            if (far > 2.1) continue;
            if (e.damage(getDamageSources().thrown(this, by), power * (far < 1.1 ? 1 : 0.55f))) {
                Vec3d v = e.getPos().subtract(at).multiply(1, 0, 1).normalize();
                e.addVelocity(v.x * 0.5, 0.3, v.z * 0.5);
                e.velocityModified = true;
            }
        }
        BlockState s = Blocks.DEEPSLATE.getDefaultState();
        w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), at.x, at.y + 0.3, at.z, 60, 0.5, 0.3, 0.5, 0.2);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at.add(0, 0.05, 0), 2, 0, 10));
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_DEEPSLATE_BREAK, net.minecraft.sound.SoundCategory.HOSTILE, 2, 0.5f);
        w.syncWorldEvent(net.minecraft.world.WorldEvents.BLOCK_BROKEN, net.minecraft.util.math.BlockPos.ofFloored(at), Block.getRawIdFromState(s));
        discard();
    }
}
