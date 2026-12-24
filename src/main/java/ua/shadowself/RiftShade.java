package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * Чужа тінь із розлому. Перед кожним ударом вона завмирає і спалахує, тож його видно заздалегідь:
 * відскочити, відбити чи випередити - вибір гравця.
 */
public class RiftShade extends HostileEntity {
    /** Швидкий переслідувач, важкий громило, лучник і вартовий останньої хвилі. */
    public enum Kind {
        STALKER(ShadowWeapon.DAGGER, 13, 0.5f, 2.5f, 0.07f, 0.32, 0.95, 13, 3, 30),
        BRUTE(ShadowWeapon.GAUNTLETS, 30, 1.3f, 4.5f, 0.12f, 0.25, 1.35, 22, 5, 42),
        ARCHER(ShadowWeapon.BOW, 11, 0.45f, 2.5f, 0.07f, 0.29, 1.0, 28, 0, 40),
        GUARDIAN(ShadowWeapon.SCYTHE, 65, 5.5f, 6, 0.15f, 0.29, 1.65, 19, 5, 32);

        public final ShadowWeapon weapon;
        private final float health, healthUp, damage, damageUp;
        private final double speed, size;
        /** Скільки тіків видно замах, за скільки до удару починається сам рух і скільки потім перепочинку. */
        private final int warn, lead, rest;

        Kind(ShadowWeapon weapon, float health, float healthUp, float damage, float damageUp, double speed, double size, int warn, int lead, int rest) {
            this.weapon = weapon;
            this.health = health;
            this.healthUp = healthUp;
            this.damage = damage;
            this.damageUp = damageUp;
            this.speed = speed;
            this.size = size;
            this.warn = warn;
            this.lead = lead;
            this.rest = rest;
        }

        float health(int level) {
            return health + healthUp * level;
        }
    }

    private static final TrackedData<Integer> KIND = DataTracker.registerData(RiftShade.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(RiftShade.class, TrackedDataHandlerRegistry.INTEGER);

    private int rest = 20, dazed, trick, leaping, stepIn = 90, stepping;
    private Vec3d stepTo;
    private boolean leap;

    public RiftShade(EntityType<? extends RiftShade> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SCALE, 1);
    }

    /** Виходить із розлому. */
    static RiftShade step(RiftEntity rift, ServerWorld w, Kind kind, int level) {
        Vec3d out = Vec3d.fromPolar(0, rift.getYaw() + (w.random.nextFloat() - 0.5f) * 90);
        RiftShade s = create(w, kind, level, rift.getPos().add(out.multiply(0.7)).add(0, 0.2, 0));
        if (!w.isSpaceEmpty(s, s.getBoundingBox())) s.refreshPositionAndAngles(rift.getX(), rift.getY() + 0.1, rift.getZ(), 0, 0);
        s.setYaw(rift.getYaw());
        w.spawnEntity(s);
        s.setVelocity(out.multiply(0.55).add(0, 0.28, 0));
        ShadowLogic.sound(s, ModSounds.FLOW_OUT, 0.7f);
        ShadowLogic.puff(s, 14);
        return s;
    }

    public static RiftShade create(ServerWorld w, Kind kind, int level, Vec3d at) {
        RiftShade s = new RiftShade(ModEntities.SHADE, w);
        s.dataTracker.set(KIND, kind.ordinal());
        s.base(EntityAttributes.GENERIC_MAX_HEALTH, kind.health(level));
        s.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, kind.damage + kind.damageUp * level);
        s.base(EntityAttributes.GENERIC_MOVEMENT_SPEED, kind.speed);
        s.base(EntityAttributes.GENERIC_SCALE, kind.size);
        s.base(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, kind == Kind.GUARDIAN ? 0.8 : kind == Kind.BRUTE ? 0.45 : 0);
        s.setHealth(s.getMaxHealth());
        s.experiencePoints = kind == Kind.GUARDIAN ? 40 : 8;
        s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(kind.weapon, 3, 0));
        s.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        return s;
    }

    private void base(RegistryEntry<EntityAttribute> a, double v) {
        EntityAttributeInstance i = getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(KIND, 0);
        b.add(WINDUP, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public Kind kind() {
        return Kind.values()[Math.floorMod(dataTracker.get(KIND), Kind.values().length)];
    }

    /** Скільки лишилось до удару; 0 - не замахується. */
    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Парирування чи пастка збиває замах. */
    void stagger(int ticks) {
        dazed = Math.max(dazed, kind() == Kind.GUARDIAN ? ticks / 2 : ticks);
        dataTracker.set(WINDUP, 0);
        clearActiveItem();
    }

    void vanish() {
        ShadowLogic.puff(this, 18);
        discard();
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        setAttacking(getTarget() != null);
        if (!(getWorld() instanceof ServerWorld w)) return;
        LivingEntity t = choose(w);
        setTarget(t);
        if (t == null) {
            getNavigation().stop();
            dataTracker.set(WINDUP, 0);
            return;
        }
        getLookControl().lookAt(t, 40, 40);
        if (dazed > 0) {
            dazed--;
            getNavigation().stop();
            return;
        }
        if (leaping > 0) {
            leap(t);
            return;
        }
        if (stepping > 0) {
            if (--stepping == 0 && stepTo != null) {
                ShadowLogic.puddle(this, 0.9f, 20);
                refreshPositionAndAngles(stepTo.x, stepTo.y, stepTo.z, getYaw(), 0);
                ShadowLogic.puddle(this, 0.9f, 20);
                ShadowLogic.sound(this, ModSounds.STEP, 0.9f);
                rest = 4;
            }
            return;
        }
        Kind k = fights();
        int warn = windup();
        double far = distanceTo(t);
        if (warn > 0) {
            getNavigation().stop();
            face(t);
            dataTracker.set(WINDUP, --warn);
            if (warn == k.lead) show();
            if (warn == 0) strike(w, t);
            return;
        }
        if (rest > 0) rest--;
        double reach = (k == Kind.STALKER ? 2.5 : k == Kind.BRUTE ? 3.1 : 4.3) + t.getWidth() * 0.5;
        if (k == Kind.ARCHER) {
            boolean sees = canSee(t);
            // Відходить недовго: хто наздогнав, той має право вдарити
            if (far < 6 && rest > 0 && age % 140 < 45) {
                Vec3d back = getPos().add(getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize().multiply(6));
                if (age % 6 == 0) getNavigation().startMovingTo(back.x, back.y, back.z, 0.95);
            } else if (far > 17 || !sees) {
                if (age % 8 == 0) getNavigation().startMovingTo(t, 1.05);
            } else {
                getNavigation().stop();
                if (rest <= 0) {
                    dataTracker.set(WINDUP, k.warn);
                    setCurrentHand(Hand.MAIN_HAND);
                }
            }
            return;
        }
        if (k == Kind.STALKER && --stepIn <= 0 && far > 4 && far < 18) { // крок крізь тінь за спину; калюжа видає місце
            stepIn = 110 + random.nextInt(60);
            Vec3d at = Skills.ground(w, t.getPos().add(Vec3d.fromPolar(0, t.getYaw() + 180 + random.nextInt(80) - 40).multiply(2.2)));
            if (Math.abs(at.y - t.getY()) < 3 && w.isSpaceEmpty(this, getBoundingBox().offset(at.subtract(getPos())))) {
                stepTo = at;
                stepping = 13;
                getNavigation().stop();
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.1f, 2, 30));
                return;
            }
        }
        if (k == Kind.GUARDIAN && rest <= 0 && far > 6 && far < 18 && isOnGround() && trick % 2 == 1) { // стрибок із ударом об землю
            trick++;
            leap = true;
            dataTracker.set(WINDUP, 16);
            return;
        }
        if (far < reach && rest <= 0 && Math.abs(t.getY() - getY()) < 2.6) {
            if (k != Kind.GUARDIAN && crowded(w)) { // водночас б'ють не більше двох: інші чекають своєї черги
                rest = 6;
                return;
            }
            dataTracker.set(WINDUP, k.warn);
            ShadowLogic.sound(this, ModSounds.CHARGE, k == Kind.STALKER ? 1.7f : k == Kind.BRUTE ? 0.9f : 0.7f);
            return;
        }
        if (far > reach * 0.75) {
            if (age % 6 == 0) getNavigation().startMovingTo(t, 1.1);
        } else getNavigation().stop();
    }

    /** Лучник без руки лука не натягне й кидається врукопаш. */
    private Kind fights() {
        Kind k = kind();
        return k == Kind.ARCHER && (Limbs.mask(this) & Limbs.ARMS) != 0 ? Kind.STALKER : k;
    }

    private boolean crowded(ServerWorld w) {
        int busy = 0;
        for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(9), e -> e != this && e.kind() != Kind.ARCHER)) if (s.windup() > 0) busy++;
        return busy >= 2;
    }

    private LivingEntity choose(ServerWorld w) {
        PlayerEntity best = null;
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || squaredDistanceTo(p) > 64 * 64) continue;
            if (best == null || squaredDistanceTo(p) < squaredDistanceTo(best)) best = p;
        }
        return best;
    }

    private void face(LivingEntity t) {
        Vec3d to = t.getPos().subtract(getPos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    /** Рух удару починається трохи раніше за саму шкоду. */
    private void show() {
        if (leap) return;
        Skill pose = switch (fights()) {
            case STALKER -> trick % 2 == 0 ? Skill.BACKSTAB : Skill.ROT;
            case BRUTE -> Skill.SLAM;
            case GUARDIAN -> trick % 3 == 2 ? Skill.REAPER : Skill.HARVEST;
            default -> null;
        };
        if (pose == null) return;
        Net.Cast cast = new Net.Cast(getId(), pose.ordinal());
        for (ServerPlayerEntity p : PlayerLookup.tracking(this)) ServerPlayNetworking.send(p, cast);
        ShadowLogic.sound(this, ModSounds.SWING, 0.7f);
    }

    private void strike(ServerWorld w, LivingEntity t) {
        Kind k = fights();
        rest = k.rest + random.nextInt(12);
        trick++;
        if (leap) {
            leap = false;
            leaping = 34;
            Vec3d to = t.getPos().subtract(getPos());
            setVelocity(to.x * 0.085, 0.85, to.z * 0.085);
            ShadowLogic.act(this, Act.MORPH_SWORD);
            ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 2, 22));
            return;
        }
        Vec3d look = Vec3d.fromPolar(0, getYaw());
        switch (k) {
            case STALKER -> hurt(t, 3.0, 0.2, 1, 0.35);
            case BRUTE -> {
                hurt(t, 4.0, -0.1, 1, 1.1);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(look.multiply(1.2)), 3.4f, 2, 13));
                ShadowLogic.sound(this, ModSounds.SLAM, 0.9f);
            }
            case ARCHER -> {
                clearActiveItem();
                Vec3d at = t.getPos().add(0, t.getHeight() * 0.62, 0).add(t.getVelocity().multiply(1, 0, 1).multiply(distanceTo(t) * 0.35)), from = getEyePos(), to = at.subtract(from);
                ShadowBolt b = new ShadowBolt(this, w, (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE), 0);
                b.setVelocity(to.normalize().add(0, 0.004 * to.length(), 0).multiply(1.9));
                w.spawnEntity(b);
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.8f);
            }
            case GUARDIAN -> {
                hurt(t, 5.4, -0.3, 1, 0.8);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_SLASH, this, (float) Math.toRadians(getYaw()), 2, 9));
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.6f);
            }
        }
    }

    private void leap(LivingEntity t) {
        leaping--;
        fallDistance = 0;
        if (leaping > 28 || !isOnGround() && leaping > 0) return;
        leaping = 0;
        rest = 30;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 4.6f, 2, 15));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, getPos(), 3.4f, 2, 20));
        ShadowLogic.sound(this, ModSounds.SLAM, 0.7f);
        hurt(t, 4.7, -2, 1.15f, 1);
    }

    private void hurt(LivingEntity t, double radius, double dot, float power, double knock) {
        Vec3d to = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (to.length() > radius || Math.abs(t.getY() - getY()) > 2.8) return;
        if (to.lengthSquared() > 0.3 && to.normalize().dotProduct(Vec3d.fromPolar(0, getYaw())) < dot) return;
        if (t.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * power)) t.takeKnockback(knock, getX() - t.getX(), getZ() - t.getZ());
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.getAttacker() instanceof RiftShade) return false;
        return super.damage(source, amount);
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (!byPlayer) return;
        if (kind() == Kind.GUARDIAN || random.nextFloat() < 0.04f) dropStack(new ItemStack(ModItems.CORE));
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
