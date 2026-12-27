package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.EnumSet;

/**
 * Тінь, що під час затемнення відірвалася від свого моба. Тіні тварин цікаві й полохливі: підходять ближче, поки на них не дивишся,
 * і їх можна відпустити додому дотиком. Тіні ворогів люті, і бʼють вони не лише гравця, а й власне тіло.
 */
public class LooseShade extends PathAwareEntity {
    public static final int RISE = 22, MELT = 26;
    private static final TrackedData<Integer> KIND = DataTracker.registerData(LooseShade.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> SMALL = DataTracker.registerData(LooseShade.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> FIERCE = DataTracker.registerData(LooseShade.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> GOING = DataTracker.registerData(LooseShade.class, TrackedDataHandlerRegistry.BOOLEAN);

    private int body = -1, left = -1;
    private boolean wild, paid, stays;
    /** Лише на екрані: скільки вже виростає, скільки тане, і тіло, з якого взято подобу. */
    public int shown, fading, posed = -1;
    public LivingEntity guise;
    public boolean faceless;

    public LooseShade(EntityType<? extends LooseShade> type, World world) {
        super(type, world);
        experiencePoints = 4;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 12).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.26)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 30).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.05);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(KIND, Registries.ENTITY_TYPE.getRawId(EntityType.COW));
        b.add(SMALL, false);
        b.add(GOING, false);
        b.add(FIERCE, false);
    }

    /** Чиї тіні відриваються: тих, хто ходить по землі й не є босом чи самою тінню. */
    static boolean fits(MobEntity e) {
        if (!e.isAlive() || e instanceof LooseShade || e instanceof Calm || e.hasPassengers() || e.hasVehicle() || e instanceof SlimeEntity || e instanceof ShulkerEntity || e instanceof WardenEntity || e instanceof WitherEntity) return false;
        if (Registries.ENTITY_TYPE.getId(e.getType()).getNamespace().equals(ShadowSelf.ID)) return false;
        return e.isOnGround() && e.getWidth() < 2.2f && e.getHeight() < 3.2f && e.getMaxHealth() <= 100;
    }

    /** Вовк, що ховався в чужій тіні: більший за справжнього. */
    static LooseShade wolf(ServerWorld w, Vec3d at, double hp, double hit) {
        LooseShade s = new LooseShade(ModEntities.LOOSE, w);
        s.dataTracker.set(KIND, Registries.ENTITY_TYPE.getRawId(EntityType.WOLF));
        s.wild = true;
        s.dataTracker.set(FIERCE, true);
        s.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(1.8);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(hit);
        s.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.33);
        s.setHealth((float) hp);
        s.stays = true;
        s.calculateDimensions();
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        s.goals();
        w.spawnEntity(s);
        return s;
    }

    static LooseShade tear(ServerWorld w, MobEntity m) {
        LooseShade s = new LooseShade(ModEntities.LOOSE, w);
        s.dataTracker.set(KIND, Registries.ENTITY_TYPE.getRawId(m.getType()));
        s.dataTracker.set(SMALL, m.isBaby());
        s.body = m.getId();
        s.wild = m instanceof Monster;
        s.dataTracker.set(FIERCE, s.wild);
        s.calculateDimensions();
        double hp = MathHelper.clamp(m.getMaxHealth() * 0.7, 6, 36), hit = m.getAttributes().hasAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE) ? MathHelper.clamp(m.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE), 2, 8) : 3;
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(hit);
        s.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(MathHelper.clamp(m.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) * (s.wild ? 1.05 : 1), 0.18, 0.32));
        s.setHealth((float) hp);
        Vec3d side = Vec3d.fromPolar(0, w.random.nextFloat() * 360).multiply(m.getWidth() * 0.5 + s.getWidth() * 0.5 + 0.15);
        Vec3d at = w.isSpaceEmpty(s, s.getDimensions(EntityPose.STANDING).getBoxAt(m.getPos().add(side))) ? m.getPos().add(side) : m.getPos();
        s.refreshPositionAndAngles(at.x, at.y, at.z, m.getYaw(), 0);
        s.bodyYaw = s.headYaw = m.bodyYaw;
        s.goals();
        w.spawnEntity(s);
        ShadowLogic.puddle(m, m.getWidth() + 0.5f, 34);
        ShadowLogic.puddle(s, s.getWidth() + 0.6f, 30);
        ShadowLogic.sound(s, ModSounds.FLOW_OUT, 0.55f + w.random.nextFloat() * 0.2f);
        return s;
    }

    /** Подоба: чиєю тінню була. */
    public EntityType<?> kind() {
        return Registries.ENTITY_TYPE.get(dataTracker.get(KIND));
    }

    public boolean small() {
        return dataTracker.get(SMALL);
    }

    public boolean going() {
        return dataTracker.get(GOING);
    }

    /** Те саме, що {@link #wild}, але відоме й екранові. */
    public boolean fierce() {
        return dataTracker.get(FIERCE);
    }

    public boolean wild() {
        return wild;
    }

    private void goals() {
        goalSelector.add(0, new SwimGoal(this));
        if (wild) {
            goalSelector.add(2, new MeleeAttackGoal(this, 1.12, false));
            targetSelector.add(1, new RevengeGoal(this));
            targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, 10, true, false, e -> !(e instanceof ServerPlayerEntity p) || !Curios.masked(p)));
            targetSelector.add(3, new ActiveTargetGoal<>(this, LivingEntity.class, 20, false, false, e -> e.getId() == body));
        } else goalSelector.add(1, new Peek(this));
        goalSelector.add(5, new WanderAroundFarGoal(this, 0.85));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 9));
        goalSelector.add(7, new LookAroundGoal(this));
    }

    /** Підкрадається до гравця, поки той дивиться деінде, і завмирає під поглядом. */
    private static final class Peek extends Goal {
        private final LooseShade s;
        private PlayerEntity p;
        private int bored;

        Peek(LooseShade s) {
            this.s = s;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }

        @Override
        public boolean canStart() {
            if (bored-- > 0) return false;
            p = s.getWorld().getClosestPlayer(s, 18);
            return p != null && !p.isSpectator() && s.hurtTime == 0;
        }

        @Override
        public boolean shouldContinue() {
            return p.isAlive() && s.squaredDistanceTo(p) < 24 * 24 && s.getAttacker() == null && bored < 20 * 26;
        }

        @Override
        public void stop() {
            s.getNavigation().stop();
            bored = 60 + s.random.nextInt(120);
        }

        @Override
        public void tick() {
            bored++;
            s.getLookControl().lookAt(p, 30, 30);
            Vec3d to = s.getEyePos().subtract(p.getEyePos());
            boolean caught = to.normalize().dotProduct(p.getRotationVec(1)) > 0.62 && p.canSee(s);
            if (caught || s.squaredDistanceTo(p) < 2.6 * 2.6) s.getNavigation().stop();
            else if (s.age % 8 == 0) s.getNavigation().startMovingTo(p, 1.0);
        }
    }

    // ---- Тіло ----

    @Override
    protected EntityDimensions getBaseDimensions(EntityPose pose) {
        EntityDimensions d = kind().getDimensions();
        return small() ? d.scaled(0.5f) : d;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (KIND.equals(data) || SMALL.equals(data)) {
            calculateDimensions();
            guise = null;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            shown++;
            if (going()) fading++;
            if (random.nextInt(5) == 0) getWorld().addParticle(random.nextInt(3) == 0 ? ModParticles.DROP : ModParticles.RISE, getParticleX(0.7), getRandomBodyY(), getParticleZ(0.7), 0, 0.02, 0);
            return;
        }
        if (left > 0) {
            getNavigation().stop();
            if (--left == 0) discard();
            return;
        }
        if (age % 10 != 0) return;
        ServerWorld w = (ServerWorld) getWorld();
        if (stays || Eclipse.dark(w)) return;
        Entity owner = w.getEntityById(body); // сонце вертається: додому, а як тіла вже нема - просто в землю
        if (owner == null || !owner.isAlive() || squaredDistanceTo(owner) > 40 * 40 || Eclipse.depth(w, 0) < 0.15f || squaredDistanceTo(owner) < 2.2 * 2.2) home(owner);
        else {
            setTarget(null);
            getNavigation().startMovingTo(owner, 1.5);
        }
    }

    /** Стекти в землю: до свого тіла або просто так. */
    void home(Entity owner) {
        if (left > 0) return;
        left = MELT;
        dataTracker.set(GOING, true);
        clearGoalsAndTasks();
        ShadowLogic.puddle(this, getWidth() + 0.5f, 30);
        if (owner != null) ShadowLogic.puddle(owner, owner.getWidth() + 0.4f, 24);
        ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.7f);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || going()) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (wild) return ActionResult.PASS;
        // Відпустити: тінь тварини вертається додому й лишає на згадку клапоть
        home(getWorld().getEntityById(body));
        pay(p, 1);
        if (random.nextFloat() < 0.5f) dropStack(new ItemStack(ModItems.ESSENCE));
        ShadowLogic.addXp(p, ShadowData.get(p), 10);
        Lore.say(p, Lore.Line.LET_GO);
        return ActionResult.SUCCESS;
    }

    private void pay(ServerPlayerEntity p, int n) {
        if (paid) return;
        paid = true;
        dropStack(new ItemStack(Curios.SCRAP, n));
        Curios.freed(p);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!(getWorld() instanceof ServerWorld)) return;
        if (source.getAttacker() instanceof ServerPlayerEntity p && wild) pay(p, 1 + (random.nextFloat() < 0.3f ? 1 : 0));
        ShadowLogic.puddle(this, getWidth() + 0.7f, 40);
        ShadowLogic.puff(this, 14);
        ShadowLogic.sound(this, ModSounds.SPLAT, 0.8f);
        discard(); // тінь не падає на бік, а розхлюпується
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!wild && !going() && source.getAttacker() instanceof PlayerEntity) {
            Entity owner = getWorld().getEntityById(body);
            if (getWorld() instanceof ServerWorld) home(owner); // тварин не бʼють: злякалась і втекла
            return false;
        }
        return !going() && super.damage(source, amount);
    }

    @Override
    protected boolean isAffectedByDaylight() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SPLAT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.SPLAT;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return random.nextInt(3) == 0 ? ModSounds.WHISPER : null;
    }

    @Override
    public float getSoundPitch() {
        return 0.8f + random.nextFloat() * 0.3f;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return distanceSquared > 90 * 90;
    }
}
