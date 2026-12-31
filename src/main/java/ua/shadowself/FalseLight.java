package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/**
 * Вудильник. У темній печері світиться самотній ліхтар, і це не ліхтар. Паща чекає просто під ним.
 * Збити вогник стрілою, і хижак вивалюється назовні сліпий та безпорадний.
 */
public class FalseLight extends HostileEntity {
    /** Чатує, вирнув і лютує, оглушений, пірнає; лагідна приманка в руках гравця. */
    public static final int LURES = 0, UP = 1, DAZED = 2, DIVES = 3, BAIT = 4;
    public static final int SNAP = 13, LUNGE = 12;
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(FalseLight.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(FalseLight.class, TrackedDataHandlerRegistry.INTEGER);

    /** Жива приманка: кинув, і все вороже йде дивитися на вогник. */
    public static final Item ITEM = Curios.item("live_bait", new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON), 20 * 4, (p, s) -> {
        Vec3d eye = p.getEyePos();
        BlockHitResult hit = p.getWorld().raycast(new RaycastContext(eye, eye.add(p.getRotationVec(1).multiply(16)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        Vec3d at = hit.getPos().subtract(p.getRotationVec(1).multiply(0.4));
        BlockPos b = BlockPos.ofFloored(at);
        for (int i = 0; i < 8 && p.getWorld().getBlockState(b.down()).getCollisionShape(p.getWorld(), b.down()).isEmpty(); i++) b = b.down();
        FalseLight f = new FalseLight(ModEntities.FALSE_LIGHT, p.getWorld());
        f.stage(BAIT);
        f.refreshPositionAndAngles(at.x, b.getY(), at.z, p.getYaw(), 0);
        p.getWorld().spawnEntity(f);
        s.decrementUnlessCreative(1, p);
        ShadowLogic.sound(p, ModSounds.WHOOSH, 1.3f);
        ShadowLogic.say(p, "bait");
        return true;
    });

    private static AttachmentType<Long> last;
    private int t, rest = 30, idle, lunge, moves;
    private float since;
    private boolean told;

    public FalseLight(EntityType<? extends FalseLight> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 14;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 50)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.9)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("lure_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    public static FalseLight create(ServerWorld w, Vec3d at, float yaw, int level) {
        FalseLight f = new FalseLight(ModEntities.FALSE_LIGHT, w);
        f.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(34 + level * 1.7);
        f.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + level * 0.13);
        f.setHealth(f.getMaxHealth());
        Rules.harden(f, w);
        f.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        f.setBodyYaw(yaw);
        f.setHeadYaw(yaw);
        w.spawnEntity(f);
        return f;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, LURES);
        b.add(WINDUP, 0);
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    private void stage(int s) {
        dataTracker.set(STAGE, s);
        t = 0;
        calculateDimensions();
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (STAGE.equals(data)) calculateDimensions();
    }

    /** Доки він під землею, зачепити можна лише вудочку. */
    @Override
    protected EntityDimensions getBaseDimensions(EntityPose pose) {
        return stage() == UP || stage() == DAZED ? EntityDimensions.changing(1.5f, 1.05f) : EntityDimensions.changing(0.55f, 1.35f);
    }

    /** Де висить вогник. */
    public Vec3d lamp() {
        return stage() == LURES || stage() == BAIT ? getPos().add(0, 1.0, 0) : getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.2)).add(0, 1.9, 0);
    }

    // ---- Де чатує ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 59 || Wonder.off || d.level < 7 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (p.getAttachedOrElse(last, -9L) + 2 > day || w.isSkyVisible(p.getBlockPos().up()) || w.getDimension().hasSkyLight() && p.getY() > w.getSeaLevel() - 8 || !Wonder.may(p) || p.getRandom().nextInt(8) != 0) return;
        Vec3d at = place(w, p.getPos(), p, 12, 24, true);
        if (at == null) return;
        p.setAttached(last, day);
        create(w, at, p.getRandom().nextInt(360), d.level);
    }

    /** Темне рівне місце, і щоб вогник було видно здалеку. */
    private static Vec3d place(ServerWorld w, Vec3d by, ServerPlayerEntity p, int min, int max, boolean sight) {
        for (int i = 0; i < 60; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, r = min + w.random.nextInt(max - min + 1);
            int x = MathHelper.floor(by.x + Math.cos(a) * r), z = MathHelper.floor(by.z + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = MathHelper.floor(by.y) + 5; y >= by.y - 8; y--) {
                BlockPos b = new BlockPos(x, y, z);
                if (!w.getBlockState(b.down()).isSolidBlock(w, b.down()) || !w.getBlockState(b.down(2)).isSolidBlock(w, b.down(2)) || !w.getFluidState(b).isEmpty()) continue;
                Vec3d at = Vec3d.ofBottomCenter(b);
                if (!w.isSpaceEmpty(new Box(at.x - 0.9, y + 0.05, at.z - 0.9, at.x + 0.9, y + 2, at.z + 0.9)) || sight && w.getLightLevel(b) > 4) continue;
                if (sight && w.raycast(new RaycastContext(p.getEyePos(), at.add(0, 1, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p)).getType() != HitResult.Type.MISS) continue;
                return at;
            }
        }
        return null;
    }

    // ---- Розум ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        t++;
        if (stage() == BAIT) {
            bait(w);
            return;
        }
        ServerPlayerEntity p = w.getClosestPlayer(getX(), getY(), getZ(), 40, e -> e instanceof ServerPlayerEntity s && !s.isCreative() && !s.isSpectator() && s.isAlive()) instanceof ServerPlayerEntity s ? s : null;
        idle = p == null ? idle + 1 : 0;
        if (idle > 20 * 60) {
            discard();
            return;
        }
        switch (stage()) {
            case LURES -> lures(w, p);
            case UP -> rages(w, p);
            case DAZED -> {
                if (t % 9 == 0) dust(6);
                if (t > 120) stage(DIVES);
            }
            case DIVES -> {
                if (t == 2) playSound(SoundEvents.BLOCK_ROOTED_DIRT_BREAK, 1.3f, 0.5f);
                if (t < 14 && t % 3 == 0) dust(16);
                if (t < 22) return;
                if (++moves > 5 || p == null) {
                    discard();
                    return;
                }
                Vec3d at = place(w, getPos(), p, 8, 18, false);
                if (at != null) refreshPositionAndAngles(at.x, at.y, at.z, random.nextInt(360), 0);
                rest = 40;
                stage(LURES);
            }
        }
    }

    private void lures(ServerWorld w, ServerPlayerEntity p) {
        if (rest > 0) rest--;
        for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, Box.of(lamp(), 1.6, 1.8, 1.6), a -> a.getVelocity().lengthSquared() > 0.05 && a.getOwner() instanceof ServerPlayerEntity)) {
            burst((ServerPlayerEntity) a.getOwner());
            return;
        }
        if (p != null && !told && p.squaredDistanceTo(this) < 13 * 13 && p.canSee(this)) {
            told = true;
            Lore.say(p, Lore.Line.LURE);
        }
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            if (left % 3 == 0) dust(20);
            if (left == 0) snap(w);
            return;
        }
        if (age % 46 == 0) playSound(SoundEvents.BLOCK_LANTERN_STEP, 0.7f, 0.8f); // дзенькає, мов справжній
        LivingEntity t = null;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(1.9, 1, 1.9), this::prey)) if (e.squaredDistanceTo(getX(), e.getY(), getZ()) < 2.1 * 2.1 && (t == null || e instanceof PlayerEntity)) t = e;
        if (t == null || rest > 0) return;
        dataTracker.set(WINDUP, SNAP);
        playSound(SoundEvents.ENTITY_RAVAGER_STEP, 1.6f, 0.5f);
        dust(24);
    }

    private boolean prey(LivingEntity e) {
        return e != this && e.isAlive() && !e.isSpectator() && !(e instanceof FalseLight) && !(e instanceof ShadowEntity) && !(e instanceof PlayerEntity p && p.isCreative());
    }

    private void dust(int n) {
        ServerWorld w = (ServerWorld) getWorld();
        BlockState s = w.getBlockState(getBlockPos().down());
        if (!s.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), getX(), getY() + 0.1, getZ(), n, 0.9, 0.05, 0.9, 0.1);
    }

    private void snap(ServerWorld w) {
        boolean hit = false;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(1.9, 1, 1.9), this::prey)) {
            if (e.squaredDistanceTo(getX(), e.getY(), getZ()) > 1.95 * 1.95 || e.getY() - getY() > 1.35) continue;
            if (!e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 1.3f)) continue;
            Vec3d in = getPos().subtract(e.getPos()).multiply(0.3);
            e.setVelocity(in.x, 0.1, in.z);
            e.velocityModified = true;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 3, false, false), this);
            if (e instanceof ServerPlayerEntity p) {
                ShadowLogic.say(p, "lure_bit");
                Lore.open(p, Lore.Page.LURE);
            }
            hit = true;
        }
        playSound(SoundEvents.ENTITY_EVOKER_FANGS_ATTACK, 1.6f, 0.6f);
        dust(50);
        stage(UP);
        rest = hit ? 26 : 44; // промахнувся й сам отетерів
        since = getHealth();
    }

    /** На поверхні він незграбний: лише стрибає на звук і клацає. */
    private void rages(ServerWorld w, ServerPlayerEntity p) {
        if (rest > 0) rest--;
        if (t > 200 || since - getHealth() > getMaxHealth() * 0.4f || p == null) {
            if (isOnGround()) stage(DIVES);
            return;
        }
        if (lunge > 0) {
            lunge--;
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(0.45), this::prey)) {
                if (!e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE))) continue;
                playSound(SoundEvents.ENTITY_EVOKER_FANGS_ATTACK, 1.2f, 0.8f);
                e.takeKnockback(0.6, getX() - e.getX(), getZ() - e.getZ());
                lunge = 0;
            }
            return;
        }
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            if (left > 4) face(p.getPos());
            if (left == 0) {
                Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                double k = MathHelper.clamp(to.length() * 0.15, 0.35, 0.95);
                setVelocity(to.normalize().multiply(k).add(0, 0.34, 0));
                velocityModified = true;
                lunge = 16;
                rest = 24;
                playSound(SoundEvents.ENTITY_RAVAGER_ATTACK, 1.2f, 0.8f);
            }
            return;
        }
        if (rest == 0 && isOnGround() && p.squaredDistanceTo(this) < 11 * 11) dataTracker.set(WINDUP, LUNGE);
    }

    private void face(Vec3d at) {
        float yaw = (float) Math.toDegrees(MathHelper.atan2(-(at.x - getX()), at.z - getZ()));
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
    }

    /** Вогник лопнув. Без нього він такий самий сліпий, як і ти. */
    private void burst(ServerPlayerEntity p) {
        Vec3d at = lamp();
        ServerWorld w = (ServerWorld) getWorld();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, at, 1, 3, 12));
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.HOSTILE, 1.2f, 0.7f);
        playSound(SoundEvents.ENTITY_RAVAGER_STUNNED, 1.3f, 0.8f);
        dataTracker.set(WINDUP, 0);
        dust(40);
        stage(DAZED);
        ShadowLogic.say(p, "lure_blind");
        ShadowLogic.task(p, "lure_blind", 0.06f);
        Path.done(p, Path.LURE);
        Lore.open(p, Lore.Page.LURE);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (stage() == BAIT || source.isIn(DamageTypeTags.IS_FALL)) return false;
        if (stage() == LURES || stage() == DIVES) {
            if (stage() == LURES && source.getAttacker() instanceof ServerPlayerEntity p) burst(p);
            return false;
        }
        return super.damage(source, stage() == DAZED ? amount * 1.6f : amount);
    }

    // ---- Приманка ----

    /** Хто задивився на вогник і до котрого тіку. */
    private static final java.util.Map<MobEntity, Long> CHARMED = new java.util.WeakHashMap<>();

    /** Доки дивиться на вогник, гравця для нього нема. */
    public static boolean charms(MobEntity m) {
        if (CHARMED.isEmpty()) return false;
        Long till = CHARMED.get(m);
        if (till == null) return false;
        if (till > m.getWorld().getTime() && till < m.getWorld().getTime() + 100) return true;
        CHARMED.remove(m);
        return false;
    }

    private void bait(ServerWorld w) {
        if (t % 40 == 5) playSound(SoundEvents.BLOCK_LANTERN_STEP, 0.8f, 1);
        if (t % 8 == 0) for (MobEntity m : w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(17, 7, 17), m -> Dread.plain(m) && !Grudge.back(m) && !Pals.ours(m))) {
            if (m.getTarget() instanceof PlayerEntity p && m.squaredDistanceTo(p) < 5) continue; // хто вже впритул, той не відведе очей
            CHARMED.put(m, w.getTime() + 14);
            m.setTarget(null);
            if (m.squaredDistanceTo(this) > 5) Echoes.walk(m, getPos(), 0.75);
            else m.getNavigation().stop();
            m.getLookControl().lookAt(getX(), getY() + 1, getZ(), 40, 40);
        }
        if (t < 20 * 14) return;
        ShadowLogic.puff(this, 8);
        playSound(SoundEvents.BLOCK_CANDLE_EXTINGUISH, 1, 0.8f);
        discard();
    }

    // ---- Дрібниці ----

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld().isClient) return;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.6f, 0, 50));
        if (!(source.getAttacker() instanceof ServerPlayerEntity p)) return;
        ShadowLogic.say(p, "lure_dead");
        ShadowLogic.task(p, "lure", 0.14f);
        Path.done(p, Path.LURE);
        Lore.open(p, Lore.Page.LURE);
    }

    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        if (!causedByPlayer) return;
        dropStack(new ItemStack(ITEM, 2 + random.nextInt(2)));
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)));
    }

    @Override
    protected void initGoals() {
    }

    @Override
    public void travel(Vec3d input) {
        super.travel(Vec3d.ZERO);
    }

    @Override
    public void move(MovementType type, Vec3d by) {
        if (stage() == UP || stage() == DAZED || type != MovementType.SELF || by.y < 0) super.move(type, by);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isInsideWall() {
        return false;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return (stage() == UP || stage() == DAZED) && super.canHaveStatusEffect(effect);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_HOGLIN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_HOGLIN_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.55f + random.nextFloat() * 0.12f;
    }

    // ---- Вигляд ----

    private final float[] mood = new float[5], was = new float[5];

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, was[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, was, 0, mood.length);
        int s = stage(), left = windup();
        boolean out = s == UP || s == DAZED;
        mood[0] += ((out ? 1 : s == LURES && left > 0 ? 0.42f : 0) - mood[0]) * (s == DIVES ? 0.16f : 0.42f);
        mood[1] += ((left > 0 ? 1 : s == DAZED ? 0.45f + 0.15f * MathHelper.sin(age * 0.5f) : 0) - mood[1]) * (left > 0 ? 0.28f : 0.6f);
        mood[2] += ((s == DAZED ? 1 : out ? 0.45f + (isOnGround() ? 0 : 0.6f) : 0) - mood[2]) * 0.2f;
        mood[3] += ((s == DAZED || s == DIVES ? 1 : 0) - mood[3]) * (s == DAZED ? 0.7f : 0.03f);
        mood[4] += ((isOnGround() || !out ? 0 : MathHelper.clamp((float) (getY() - prevY) * 2.4f, -1, 1)) - mood[4]) * 0.4f;
    }
}
