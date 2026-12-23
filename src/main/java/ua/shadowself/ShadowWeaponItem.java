package ua.shadowself;

import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/** Тінь у формі зброї. Предмет існує, лише поки гравець тримає цю форму. */
public class ShadowWeaponItem extends Item {
    public final ShadowWeapon weapon;

    public ShadowWeaponItem(ShadowWeapon weapon) {
        super(new Settings().maxCount(1).attributeModifiers(attributes(weapon)));
        this.weapon = weapon;
    }

    private static AttributeModifiersComponent attributes(ShadowWeapon w) {
        AttributeModifiersComponent.Builder b = AttributeModifiersComponent.builder()
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(BASE_ATTACK_DAMAGE_MODIFIER_ID,
                        w.damage - 1, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(BASE_ATTACK_SPEED_MODIFIER_ID,
                        w.speed - 4, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND);
        if (w.reach > 0) {
            b.add(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, new EntityAttributeModifier(ShadowSelf.id("reach"),
                    w.reach, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND);
        }
        return b.build();
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayerEntity p && ShadowData.get(p).weapon != weapon.ordinal()) stack.setCount(0);
    }

    // ---- Удар ----

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayerEntity p)) return true;
        ShadowData d = ShadowData.get(p);
        switch (weapon) {
            case DAGGER -> {
                // Удар у спину
                if (target.getRotationVector().dotProduct(p.getRotationVector()) > 0.4) {
                    extraDamage(p, target, 5 + d.level * 0.2f);
                    p.getServerWorld().spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.6), target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
                }
            }
            case GAUNTLETS -> target.takeKnockback(0.8 + d.level * 0.02, p.getX() - target.getX(), p.getZ() - target.getZ());
            case SCYTHE -> {
                for (LivingEntity e : ShadowLogic.enemies(p, target.getPos(), 3)) {
                    if (e != target) e.damage(p.getDamageSources().playerAttack(p), 5 + d.level * 0.12f);
                }
            }
            default -> {
            }
        }
        return true;
    }

    private static void extraDamage(ServerPlayerEntity p, LivingEntity target, float amount) {
        target.timeUntilRegen = 0;
        target.damage(p.getDamageSources().playerAttack(p), amount);
    }

    // ---- Права кнопка ----

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
        if (weapon == ShadowWeapon.BOW) {
            user.setCurrentHand(hand);
            return TypedActionResult.consume(stack);
        }
        if (user instanceof ServerPlayerEntity p) special(p, ShadowData.get(p));
        return TypedActionResult.success(stack, world.isClient);
    }

    private void special(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        LivingEntity stepTarget = null;
        if (weapon == ShadowWeapon.DAGGER) {
            stepTarget = ShadowLogic.lookTarget(p, p, 8 + d.level * 0.3);
            if (stepTarget == null) {
                ShadowLogic.say(p, "no_target");
                return;
            }
        }
        if (!d.spend(12)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        Vec3d look = p.getRotationVector();
        int cooldown = 30;
        switch (weapon) {
            case DAGGER -> { // крок крізь тінь за спину ворогу
                Vec3d back = Vec3d.fromPolar(0, stepTarget.getYaw()).multiply(-1.3);
                Vec3d to = stepTarget.getPos().add(back);
                if (!w.isSpaceEmpty(p, p.getBoundingBox().offset(to.subtract(p.getPos())))) to = stepTarget.getPos();
                ShadowLogic.puff(p, 20);
                ShadowLogic.puddle(p, 0.9f, 24);
                p.teleport(w, to.x, to.y, to.z, stepTarget.getYaw(), 0);
                p.fallDistance = 0;
                ShadowLogic.puddle(p, 0.9f, 24);
            }
            case SWORD, SPEAR -> { // ривок
                double power = weapon == ShadowWeapon.SPEAR ? 1.6 : 1.2;
                p.setVelocity(look.x * power, Math.max(0.15, look.y * 0.6), look.z * power);
                p.velocityModified = true;
                ShadowLogic.puff(p, 14);
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos().add(look.multiply(2.5)), 2.5)) {
                    e.damage(p.getDamageSources().playerAttack(p), (float) weapon.damage + d.level * 0.15f);
                }
            }
            case GAUNTLETS -> { // удар по землі
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 4.5)) {
                    e.damage(p.getDamageSources().playerAttack(p), 4 + d.level * 0.12f);
                    e.takeKnockback(1.2, p.getX() - e.getX(), p.getZ() - e.getZ());
                }
                ShadowLogic.fx(p, new Net.Fx(Net.FX_RING, 0, p.getX(), p.getY(), p.getZ(), 4.2f, 14));
                w.spawnParticles(ModParticles.DROP, p.getX(), p.getY() + 0.2, p.getZ(), 26, 1.4, 0.1, 1.4, 0.15);
                cooldown = 50;
            }
            case SCYTHE -> { // коло косою
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 5)) {
                    e.damage(p.getDamageSources().playerAttack(p), 9 + d.level * 0.2f);
                }
                ShadowLogic.fx(p, new Net.Fx(Net.FX_SLASH, p.getId(), 0, 0, 0, (float) Math.toRadians(p.getYaw()), 11));
                cooldown = 50;
            }
            case JAVELIN -> { // кидок
                ShadowBolt bolt = new ShadowBolt(p, w, 8 + d.level * 0.25f, d.level >= 25 ? 40 : 0);
                bolt.setItem(new ItemStack(this));
                bolt.setVelocity(p, p.getPitch(), p.getYaw(), 0, 2.4f, 0.4f);
                w.spawnEntity(bolt);
                cooldown = 20;
            }
            default -> {
            }
        }
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1, 0.6f);
        p.getItemCooldownManager().set(this, cooldown);
    }

    // ---- Лук ----

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return weapon == ShadowWeapon.BOW ? UseAction.BOW : UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return weapon == ShadowWeapon.BOW ? 72000 : 0;
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (weapon != ShadowWeapon.BOW || !(user instanceof ServerPlayerEntity p)) return;
        ShadowData d = ShadowData.get(p);
        float drawTime = Math.max(8, 20 - d.level * 0.2f); // з рівнем натягується швидше
        float pull = MathHelper.clamp((72000 - remainingUseTicks) / drawTime, 0, 1);
        if (pull < 0.15f) return;
        if (!d.spend(6)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        int arrows = d.level >= 40 ? 3 : 1;
        for (int i = 0; i < arrows; i++) {
            ShadowBolt bolt = new ShadowBolt(p, world, (5 + d.level * 0.22f) * pull, d.level >= 30 ? 20 : 0);
            bolt.setVelocity(p, p.getPitch(), p.getYaw() + (i - (arrows - 1) / 2f) * 6, 0, 3 * pull, 0.3f);
            world.spawnEntity(bolt);
        }
        world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1, 0.7f);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.shadowself." + weapon.id).formatted(Formatting.GRAY));
    }
}
