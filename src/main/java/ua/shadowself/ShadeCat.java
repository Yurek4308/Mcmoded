package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Кіт із тіні. Живе як звичайний свійський кіт, крипери його так само бояться, але вбити його не можна: розтечеться й вирине біля господаря. */
public class ShadeCat extends CatEntity {
    public ShadeCat(EntityType<? extends ShadeCat> type, World world) {
        super(type, world);
    }

    static ShadeCat come(ServerPlayerEntity p, ItemStack bell) {
        ServerWorld w = p.getServerWorld();
        ShadeCat c = new ShadeCat(ModEntities.SHADE_CAT, w);
        Vec3d at = Skills.ground(w, p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(1.6)));
        if (Math.abs(at.y - p.getY()) > 3) at = p.getPos();
        c.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw() + 180, 0);
        c.setOwner(p);
        c.setPersistent();
        if (bell.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) c.setCustomName(bell.getName());
        if (!w.spawnEntity(c)) return null;
        ShadowLogic.puddle(c, 1, 30);
        ShadowLogic.puff(c, 12);
        ShadowLogic.sound(c, ModSounds.MEOW, 1);
        return c;
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (player.isSneaking() && isOwner(player) && player.getStackInHand(hand).isEmpty()) { // назад у бубонець
            if (!getWorld().isClient) {
                ItemStack bell = new ItemStack(Curios.BELL);
                if (hasCustomName()) bell.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, getCustomName());
                ShadowLogic.puff(this, 14);
                ShadowLogic.sound(this, ModSounds.FLOW_IN, 1.4f);
                if (!player.getInventory().insertStack(bell)) dropStack(bell);
                discard();
            }
            return ActionResult.success(getWorld().isClient);
        }
        return super.interactMob(player, hand);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) && !(getOwner() instanceof ServerPlayerEntity)) return super.damage(source, amount);
        if (getWorld() instanceof ServerWorld && age % 10 == 0 | hurtTime == 0) {
            hurtTime = 10;
            slip();
        }
        return false;
    }

    /** Розтектися тут і виринути біля господаря. */
    private void slip() {
        ShadowLogic.puddle(this, 0.9f, 24);
        ShadowLogic.puff(this, 8);
        if (getOwner() instanceof ServerPlayerEntity p && p.getWorld() == getWorld()) {
            Vec3d at = Skills.ground(p.getServerWorld(), p.getPos().add(Vec3d.fromPolar(0, random.nextFloat() * 360).multiply(1.5)));
            if (Math.abs(at.y - p.getY()) > 3) at = p.getPos();
            refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
            getNavigation().stop();
            fallDistance = 0;
            setVelocity(Vec3d.ZERO);
            ShadowLogic.puddle(this, 0.9f, 24);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient && random.nextInt(9) == 0) getWorld().addParticle(ModParticles.RISE, getParticleX(0.6), getRandomBodyY(), getParticleZ(0.6), 0, 0.012, 0);
    }

    @Override
    public CatEntity createChild(ServerWorld world, PassiveEntity mate) {
        return null;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return random.nextInt(3) == 0 ? ModSounds.MEOW : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.FLOW_IN;
    }
}
