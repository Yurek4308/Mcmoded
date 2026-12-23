package ua.shadowself;

import net.minecraft.block.BlockState;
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
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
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
        d.direct = target;
        d.directAt = p.getWorld().getTime();
        spark(p, d, target);
        landed(p, d, target);
        if (weapon == ShadowWeapon.DAGGER && target.getRotationVector().dotProduct(p.getRotationVector()) > 0.4) { // удар у спину
            extraDamage(p, target, 5 + d.level * 0.2f);
            p.getServerWorld().spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.6), target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        } else if (weapon == ShadowWeapon.GAUNTLETS) {
            target.takeKnockback(0.8 + d.level * 0.02, p.getX() - target.getX(), p.getZ() - target.getZ());
        }
        return true;
    }

    /** Кожен четвертий удар серії завершальний: сплеск ранить усіх поруч і повертає трохи енергії. */
    private void landed(ServerPlayerEntity p, ShadowData d, LivingEntity target) {
        long now = p.getWorld().getTime();
        d.hits = now - d.lastHitAt < 34 ? d.hits + 1 : 1;
        d.lastHitAt = now;
        if (d.hits % 4 != 0) return;
        for (LivingEntity e : ShadowLogic.enemies(p, target.getPos(), 2.8)) if (e != target) Skills.hit(p, e, (float) weapon.damage * 0.7f + d.level * 0.12f);
        extraDamage(p, target, (float) weapon.damage * 0.5f + d.level * 0.1f);
        d.energy = Math.min(d.maxEnergy(), d.energy + 5);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, target.getPos().add(0, target.getHeight() * 0.5, 0), 1.9f, 0, 9));
        ShadowLogic.sound(target, ModSounds.SPLAT, 0.8f);
    }

    private static void spark(ServerPlayerEntity p, ShadowData d, LivingEntity target) {
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_HIT, target.getPos().add(0, target.getHeight() * 0.6, 0), p.getYaw(), 10 + d.hits % 4, 7));
    }

    /**
     * Замах ранить усіх, кого дістає лезо, а не лише того, хто під прицілом.
     * Шкода приходить тоді, коли лезо справді пролітає перед гравцем.
     */
    public static void swung(ServerPlayerEntity p) {
        if (!(p.getMainHandStack().getItem() instanceof ShadowWeaponItem item) || item.weapon == ShadowWeapon.BOW || p.isSpectator()) return;
        ShadowData d = ShadowData.get(p);
        long now = p.getWorld().getTime();
        if (now - d.arcAt < 20 / item.weapon.speed * 0.8 && now >= d.arcAt) return;
        d.arcAt = now;
        LivingEntity direct = now - d.directAt <= 1 ? d.direct : null;
        ShadowTasks.run(t -> {
            if (t < 2) return true;
            if (p.isAlive() && p.getMainHandStack().getItem() == item) item.arc(p, d, direct);
            return false;
        });
    }

    private void arc(ServerPlayerEntity p, ShadowData d, LivingEntity direct) {
        double reach = 3, dot = 0.3;
        float part = 0.55f;
        switch (weapon) {
            case DAGGER -> reach = 2.6;
            case SWORD -> {
                reach = 3.5;
                dot = 0.15;
                part = 0.6f;
            }
            case SCYTHE -> {
                reach = 4.6;
                dot = -0.1;
                part = 0.75f;
            }
            case SPEAR, JAVELIN -> {
                reach = weapon == ShadowWeapon.SPEAR ? 5 : 4.2;
                dot = 0.86;
                part = 0.7f;
            }
            default -> dot = 0.45;
        }
        List<LivingEntity> hit = Skills.cone(p, reach, dot);
        hit.removeIf(e -> e == direct || !p.canSee(e));
        if (hit.isEmpty()) return;
        float amount = (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part;
        for (LivingEntity e : hit) {
            Skills.hit(p, e, amount);
            e.takeKnockback(weapon == ShadowWeapon.GAUNTLETS ? 0.9 : 0.35, p.getX() - e.getX(), p.getZ() - e.getZ());
            spark(p, d, e);
        }
        if (direct == null) landed(p, d, hit.get(0));
    }

    /** У творчому режимі зброя не ламає блоки, як і звичайний меч. */
    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return !miner.isCreative();
    }

    private static void extraDamage(ServerPlayerEntity p, LivingEntity target, float amount) {
        target.timeUntilRegen = 0;
        target.damage(p.getDamageSources().playerAttack(p), amount);
    }

    // ---- Права кнопка: перша навичка набору ----

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
        if (weapon == ShadowWeapon.BOW) {
            user.setCurrentHand(hand);
            return TypedActionResult.consume(stack);
        }
        // Без зайвого помаху рукою: у навички власний рух
        if (user instanceof ServerPlayerEntity p) Skills.use(p, Skill.Set.of(weapon).skills[0]);
        return TypedActionResult.consume(stack);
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
