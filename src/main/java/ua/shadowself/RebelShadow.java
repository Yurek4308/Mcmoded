package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;

/**
 * Власна тінь, що повстала. Знає ті самі прийоми, що й гравець:
 * крок за спину, ривок, списи з рук, двійники, а насамкінець крила й удар з неба.
 */
public class RebelShadow extends HostileEntity {
    private static final TrackedData<Integer> PHASE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> CLONE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Чия це тінь: вона носить його обличчя. */
    private static final TrackedData<Optional<UUID>> FACE = DataTracker.registerData(RebelShadow.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    private final ServerBossBar bar = new ServerBossBar(net.minecraft.text.Text.translatable("entity.shadowself.rebel"), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_6);
    private UUID owner;
    private int timer = 60, life = 500, leaping;
    private int trick;
    /** Прийом, до якого тінь уже готується: поза видна за пів секунди до удару. */
    private int pending = -1, windup;

    public RebelShadow(EntityType<? extends RebelShadow> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 80;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 320)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.31)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 8)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SCALE, 1.2);
    }

    public static RebelShadow rise(ServerPlayerEntity p, Vec3d at, boolean clone) {
        ServerWorld w = p.getServerWorld();
        RebelShadow s = new RebelShadow(ModEntities.REBEL, w);
        s.owner = p.getUuid();
        s.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw() + 180, 0);
        s.dataTracker.set(CLONE, clone);
        s.dataTracker.set(FACE, Optional.of(p.getUuid()));
        if (clone) {
            s.base(EntityAttributes.GENERIC_MAX_HEALTH, 12);
            s.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3);
            s.base(EntityAttributes.GENERIC_SCALE, 0.9);
            s.experiencePoints = 0;
        }
        s.setHealth(s.getMaxHealth());
        s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(clone ? ShadowWeapon.DAGGER : ShadowWeapon.SWORD, 1, 0));
        s.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        w.spawnEntity(s);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, clone ? 1 : 2.4f, 1, 40));
        return s;
    }

    private void base(net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> a, double v) {
        EntityAttributeInstance i = getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(PHASE, 1);
        b.add(CLONE, false);
        b.add(FACE, Optional.empty());
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 24));
    }

    public int phase() {
        return dataTracker.get(PHASE);
    }

    public UUID face() {
        return dataTracker.get(FACE).orElse(null);
    }

    public boolean isClone() {
        return dataTracker.get(CLONE);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        setAttacking(getTarget() != null);
        if (!(getWorld() instanceof ServerWorld w)) return;
        ServerPlayerEntity p = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
        if (p == null || !p.isAlive() || p.getWorld() != w || squaredDistanceTo(p) > 72 * 72 || isClone() && --life <= 0) {
            if (p != null && !isClone()) ShadowLogic.say(p, "rebel_left");
            ShadowLogic.puff(this, 20);
            discard();
            return;
        }
        setTarget(p.isCreative() ? null : p);
        if (isClone()) return;

        float part = getHealth() / getMaxHealth();
        bar.setPercent(part);
        int phase = part > 0.66f ? 1 : part > 0.33f ? 2 : 3;
        if (phase != phase()) {
            dataTracker.set(PHASE, phase);
            ShadowLogic.say(p, "rebel_phase" + phase);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1, 0), 5, 1, 16));
            timer = 30;
            if (phase == 3) equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(ShadowWeapon.SCYTHE, 1, 0));
        }
        if (leaping > 0) {
            if (--leaping == 12) setVelocity(p.getPos().subtract(getPos()).multiply(0.12, 0, 0.12).add(0, -1.6, 0));
            if (isOnGround() && leaping < 12) {
                leaping = 0;
                strike(p, 5.5, 11, 1.2);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, getPos(), 5.5f, 1, 15));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, getPos(), 4, 1, 22));
            }
            return;
        }
        if (windup > 0) {
            getNavigation().stop();
            if (--windup == 2 && pending == 2) pose(Skill.THROW); // рука кидає саме тоді, коли вилітають списи
            if (windup == 0) perform(w, p, pending);
            return;
        }
        if (--timer > 0 || age < 30) return;
        timer = 70 - phase * 12;
        pending = trick++ % (phase + 2);
        windup = 10 - phase;
        Skill pose = switch (pending) {
            case 0 -> Skill.STEP;
            case 1 -> Skill.DASH;
            case 2 -> Skill.HARDEN;
            case 3 -> Skill.GUARD;
            default -> Skill.METEOR;
        };
        pose(pose);
        ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.6f);
    }

    private void pose(Skill pose) {
        Net.Cast cast = new Net.Cast(getId(), pose.ordinal());
        for (ServerPlayerEntity other : PlayerLookup.tracking(this)) ServerPlayNetworking.send(other, cast);
    }

    private void perform(ServerWorld w, ServerPlayerEntity p, int which) {
        switch (which) {
            case 0 -> { // крок за спину
                Vec3d to = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(-1.8));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 24));
                if (w.isSpaceEmpty(this, getBoundingBox().offset(to.subtract(getPos())))) refreshPositionAndAngles(to.x, to.y, to.z, p.getYaw(), 0);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 24));
                ShadowLogic.sound(this, ModSounds.STEP, 0.7f);
            }
            case 1 -> { // ривок
                Vec3d dir = p.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
                setVelocity(dir.x * 1.5, 0.3, dir.z * 1.5);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 1, 13));
                ShadowTasks.run(t -> {
                    if (!isAlive()) return false;
                    if (squaredDistanceTo(p) < 6) {
                        strike(p, 2.8, 8, 0.8);
                        return false;
                    }
                    return t < 12;
                });
            }
            case 2 -> { // віяло списів
                Vec3d dir = p.getEyePos().subtract(getEyePos());
                float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), pitch = (float) -Math.toDegrees(Math.atan2(dir.y, dir.horizontalLength()));
                for (int i = -1; i <= 1; i++) {
                    ShadowBolt b = new ShadowBolt(this, w, 6, 0);
                    b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, 1, 0));
                    b.setVelocity(this, pitch, yaw + i * 11, 0, 1.7f, 1);
                    w.spawnEntity(b);
                }
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.6f);
            }
            case 3 -> { // двійники
                if (w.getEntitiesByClass(RebelShadow.class, getBoundingBox().expand(40), RebelShadow::isClone).size() < 4) {
                    for (int i = -1; i <= 1; i += 2) rise(p, Skills.ground(w, getPos().add(Vec3d.fromPolar(0, getYaw() + 90 * i).multiply(2.5))), true);
                }
            }
            default -> { // стрибок у небо
                setVelocity(0, 1.25, 0);
                leaping = 26;
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.6f, 1, 28));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false));
                ShadowLogic.sound(this, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.6f);
            }
        }
    }

    private void strike(ServerPlayerEntity p, double radius, float damage, double knock) {
        if (squaredDistanceTo(p) > radius * radius) return;
        p.damage(getDamageSources().mobAttack(this), damage);
        p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
        if (isClone() || owner == null || !(getWorld() instanceof ServerWorld w)) return;
        ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(owner);
        for (RebelShadow s : w.getEntitiesByClass(RebelShadow.class, getBoundingBox().expand(64), RebelShadow::isClone)) s.life = 1;
        dropStack(new ItemStack(ModItems.ESSENCE, 8));
        dropStack(new ItemStack(ModItems.DARK_MATTER, 2));
        dropStack(new ItemStack(ModItems.CORE, 3));
        if (p != null) ShadowLogic.tame(p);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if (!isClone()) bar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }
}
