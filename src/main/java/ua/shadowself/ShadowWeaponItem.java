package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/** Тінь у формі зброї. Предмет існує, лише поки гравець тримає цю форму. */
public class ShadowWeaponItem extends Item {
    /** За скільки тіків рукавиці накопичують повний удар. */
    public static final int CHARGE = 26;
    public final ShadowWeapon weapon;

    public ShadowWeaponItem(ShadowWeapon weapon) {
        super(new Settings().maxCount(1).attributeModifiers(attributes(weapon)));
        this.weapon = weapon;
    }

    // ---- Вигляд: покоління й ранг записані в самому предметі, тому їх бачать усі ----

    public static ItemStack forged(ShadowWeapon w, int stage, int rank) {
        ItemStack stack = new ItemStack(ModItems.WEAPONS[w.ordinal()]);
        if (stage * 10 + rank > 0) stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(stage * 10 + rank));
        return stack;
    }

    /** Тінь якого покоління послала цей предмет. */
    static ItemStack tinted(ItemStack stack, int stage) {
        if (stage > 0) stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(stage * 10));
        return stack;
    }

    static ItemStack forged(ShadowWeapon w, ShadowData d) {
        return forged(w, ShadowData.stage(d.level), d.rank(w));
    }

    private static int look(ItemStack stack) {
        CustomModelDataComponent c = stack.get(DataComponentTypes.CUSTOM_MODEL_DATA);
        return c == null ? 0 : Math.max(0, c.value());
    }

    /** 0 - чорне вістря, 1 - хижак, 2 - гнів, 3 - зброя з розлому. */
    public static int stage(ItemStack stack) {
        return Math.min(3, look(stack) / 10);
    }

    public static int rank(ItemStack stack) {
        return Math.min(ShadowData.MAX_RANK, look(stack) % 10);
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
        if (!(entity instanceof ServerPlayerEntity p)) return;
        ShadowData d = ShadowData.get(p);
        if (d.weapon != weapon.ordinal()) stack.setCount(0);
        else if (look(stack) != ShadowData.stage(d.level) * 10 + d.rank(weapon)) // тінь підросла просто з цією зброєю в руці
            stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(ShadowData.stage(d.level) * 10 + d.rank(weapon)));
    }

    // ---- Удар ----

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayerEntity p)) return true;
        ShadowData d = ShadowData.get(p);
        d.direct = target;
        d.directAt = p.getWorld().getTime();
        int from = Agile.from(p, d);
        landed(p, d, target);
        if (Agile.power(from) != 1) extraDamage(p, target, Math.max(0, (float) weapon.damage + d.level * 0.15f) * (Agile.power(from) - 1) * (Agile.power(from) > 1 ? 1 : 0));
        weigh(p, d, target);
        Agile.landed(p, d, target, from);
        Wrath.struck(p, d, target, weapon, d.hits % 4 == 0);
        if (p.getWorld().getTime() <= d.riposteUntil) Special.riposte(p, d, target);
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
        if (weapon == ShadowWeapon.SCYTHE) Special.soul(p, d, target);
        if (d.rank(weapon) >= ShadowData.MAX_RANK) Skills.wave(p, 1.3f, 9, (float) weapon.damage * 0.8f + d.level * 0.15f); // пробуджена до краю зброя кидає хвилю
        extraDamage(p, target, (float) weapon.damage * 0.5f + d.level * 0.1f);
        d.energy = Math.min(d.maxEnergy(), d.energy + 5);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_FINISH, target.getPos().add(0, target.getHeight() * 0.5, 0), p.getYaw(), weapon.ordinal() + 10 * ShadowData.stage(d.level) + 100 * p.getRandom().nextInt(900), 12));
        ShadowLogic.sound(target, ModSounds.SPLAT, 0.8f);
    }

    /**
     * Вага удару: розріз на тілі, завмирання в мить влучання, хитання й поштовх.
     * Завершальний удар серії важчий за решту.
     */
    static void weigh(ServerPlayerEntity p, ShadowData d, LivingEntity target) {
        weigh(p, d, target, d.hits > 0 && d.hits % 4 == 0 && d.lastHitAt == p.getWorld().getTime());
    }

    static void weigh(ServerPlayerEntity p, ShadowData d, LivingEntity target, boolean heavy) {
        int from = Agile.from(p, d);
        int code = 10 + d.hits % 4 + 10 * ShadowData.stage(d.level) + (heavy ? 100 : 0) + (Agile.trips(from) ? 200 : 0) + 1000 * from;
        ShadowLogic.fx(p, new Net.Fx(Net.FX_HIT, target.getId(), target.getX(), target.getY() + target.getHeight() * 0.6, target.getZ(), p.getYaw(), code, p.getId()));
        if (target.getMaxHealth() >= 100) return; // велетнів ударом не зрушити
        if (d.weapon >= 0) Limbs.strike(p, d, target, ShadowWeapon.values()[d.weapon], heavy, from, 1);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, heavy ? 13 : 6, heavy ? 4 : 1, false, false, false));
        if (heavy) {
            target.takeKnockback(0.75, p.getX() - target.getX(), p.getZ() - target.getZ());
            target.addVelocity(0, 0.12, 0);
            target.velocityModified = true;
        }
    }

    /**
     * Замах ранить усіх, кого дістає лезо, а не лише того, хто під прицілом.
     * Тут лише початок: шкода прийде, коли клієнт скаже, що лезо долетіло, див. {@link #contact}.
     */
    public static void swung(ServerPlayerEntity p) {
        if (!(p.getMainHandStack().getItem() instanceof ShadowWeaponItem item) || item.weapon == ShadowWeapon.BOW || p.isSpectator()) return;
        ShadowData d = ShadowData.get(p);
        long now = p.getWorld().getTime();
        if (now - d.arcAt < 20 / item.weapon.speed * 0.8 && now >= d.arcAt) return;
        d.arcAt = d.swungAt = now;
        d.pack.joint(p, d, item.weapon.contact()); // зграя замахується так, щоб влучити разом
    }

    /** Лезо пролітає перед гравцем: пряме влучання вже пораховано, черга решти. */
    static void contact(ServerPlayerEntity p, ShadowData d) {
        long now = p.getWorld().getTime();
        if (now - d.swungAt > 130 || now < d.swungAt || !p.isAlive() || p.isSpectator()) return;
        d.swungAt = -1000;
        if (p.getMainHandStack().getItem() instanceof ShadowWeaponItem item && item.weapon != ShadowWeapon.BOW) {
            Hollow.swing(p, item.weapon == ShadowWeapon.SCYTHE || item.weapon == ShadowWeapon.SPEAR || item.weapon == ShadowWeapon.CHAIN ? 4.6 : 3.4, (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE));
            item.arc(p, d, now - d.directAt <= 1 ? d.direct : null);
        }
        d.landed = true;
    }

    private void arc(ServerPlayerEntity p, ShadowData d, LivingEntity direct) {
        int from = Agile.from(p, d);
        if (from == Agile.FALL) return; // б'є вже земля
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
            case CHAIN -> { // вантаж летить далеко, а серп косить поруч
                double[] a = Chains.arc(d.hits);
                reach = a[0];
                dot = a[1];
                part = 0.7f;
            }
            case SPEAR, JAVELIN -> {
                reach = weapon == ShadowWeapon.SPEAR ? 5 : 4.2;
                dot = 0.86;
                part = 0.7f;
            }
            default -> dot = 0.45;
        }
        // Положення тіла міняє й те, куди дістає лезо
        switch (from) {
            case Agile.CROUCH, Agile.FROM_DASH -> dot = -1;
            case Agile.JUMP -> dot = Math.min(dot, 0.1);
            case Agile.RUN -> {
                reach += 1;
                dot = Math.min(dot, 0.4);
            }
            case Agile.FROM_ROLL, Agile.FROM_SLIDE -> dot = Math.min(dot, 0);
            case Agile.PRONE -> reach -= 0.3;
            default -> {
            }
        }
        List<LivingEntity> hit = Skills.cone(p, reach, dot);
        hit.removeIf(e -> e == direct || !p.canSee(e));
        if (hit.isEmpty()) return;
        float amount = (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part * Agile.power(from);
        for (LivingEntity e : hit) {
            Skills.hit(p, e, amount);
            e.takeKnockback(weapon == ShadowWeapon.GAUNTLETS ? 0.9 : 0.35, p.getX() - e.getX(), p.getZ() - e.getZ());
        }
        if (direct == null) {
            landed(p, d, hit.get(0));
            Wrath.struck(p, d, hit.get(0), weapon, d.hits % 4 == 0);
        } else if (d.rank(weapon) >= 1 && Wrath.has(d, weapon)) for (LivingEntity e : hit) Wrath.ignite(p, e, 60, 1.2f, 0);
        for (LivingEntity e : hit) {
            weigh(p, d, e);
            Agile.landed(p, d, e, from);
        }
        if (direct == null && p.getWorld().getTime() <= d.riposteUntil) Special.riposte(p, d, hit.get(0));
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

    // ---- Права кнопка: у кожної зброї своя особлива дія ----

    /** Кнопку тримають, а дія стається, коли її відпустять. */
    public boolean holds() {
        return weapon == ShadowWeapon.BOW || weapon == ShadowWeapon.GAUNTLETS || weapon == ShadowWeapon.CHAIN;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
        if (holds()) user.setCurrentHand(hand);
        else if (user instanceof ServerPlayerEntity p) Special.use(p, weapon);
        return TypedActionResult.consume(stack); // без зайвого помаху рукою: у дії власний рух
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return weapon == ShadowWeapon.BOW ? UseAction.BOW : UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return holds() ? 72000 : 0;
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int left) {
        if (user instanceof ServerPlayerEntity p && holds()) Special.holding(p, weapon, 72000 - left);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int left) {
        if (!(user instanceof ServerPlayerEntity p) || !holds()) return;
        Path.done(p, Path.SPECIAL);
        if (weapon == ShadowWeapon.BOW) Special.shoot(p, 72000 - left);
        else if (weapon == ShadowWeapon.CHAIN) Chains.cast(p, 72000 - left);
        else Special.punch(p, 72000 - left);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("stage.shadowself." + stage(stack)).withColor(stage(stack) == 1 ? 0xFF7F8E : stage(stack) == 2 ? 0xFFC46A : ShadowSelf.VIOLET)
                .append(rank(stack) > 0 ? " " + "◆".repeat(rank(stack)) : ""));
        tooltip.add(Text.translatable("tooltip.shadowself." + weapon.id).formatted(Formatting.GRAY));
        if (stage(stack) == 2) tooltip.add(Text.translatable("tooltip.shadowself.wrath." + rank(stack)).formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.shadowself.sever", Math.round(Limbs.chance(weapon, stage(stack), rank(stack)) * 1000) / 10f).formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("special.shadowself." + weapon.id).formatted(Formatting.DARK_PURPLE));
        ModItems.lore(tooltip, weapon.id);
    }
}
