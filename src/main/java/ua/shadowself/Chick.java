package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Пташеня Квочки. Іде за мамою ланцюжком, ховається під крило, а загублене пищить, доки хтось не почує. Образити його не можна: лише налякати. */
public class Chick extends PathAwareEntity implements Calm {
    public static final int WALKS = 0, LOST = 1, TUCKED = 2, CARRIED = 3, SCARED = 4;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Chick.class, TrackedDataHandlerRegistry.INTEGER), PEEP = DataTracker.registerData(Chick.class, TrackedDataHandlerRegistry.INTEGER);
    Brood mother;
    int place, scared;
    private int alone, wander;

    public Chick(EntityType<? extends Chick> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 6)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static Chick create(ServerWorld w, Vec3d at, Brood mother, int place) {
        Chick c = new Chick(ModEntities.CHICK, w);
        c.mother = mother;
        c.place = place;
        c.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextInt(360), 0);
        w.spawnEntity(c);
        return c;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, WALKS);
        b.add(PEEP, 0);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    void state(int s) {
        if (state() == s) return;
        dataTracker.set(STATE, s);
        setInvisible(s == TUCKED);
    }

    public boolean peeps() {
        return dataTracker.get(PEEP) > 0;
    }

    void peep(float loud, float pitch) {
        dataTracker.set(PEEP, 12);
        playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, loud, pitch + random.nextFloat() * 0.2f);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        if (dataTracker.get(PEEP) > 0) dataTracker.set(PEEP, dataTracker.get(PEEP) - 1);
        if (mother == null || mother.isRemoved()) {
            if (++alone > 100 || mother == null) {
                ShadowLogic.puff(this, 6);
                discard();
            }
            return;
        }
        switch (state()) {
            case TUCKED -> {
                getNavigation().stop();
                refreshPositionAndAngles(mother.getX(), mother.getY() + 0.1, mother.getZ(), mother.bodyYaw, 0);
            }
            case CARRIED -> {
                if (!(getVehicle() instanceof ServerPlayerEntity p) || !p.isAlive()) {
                    stopRiding();
                    state(LOST);
                    return;
                }
                if (age % 50 == 0) peep(0.5f, 1.7f);
                if (squaredDistanceTo(mother) < 5.5 * 5.5) mother.reunion(p, this);
            }
            case LOST -> {
                getNavigation().stop();
                if (age % 46 == 0) peep(1.6f, 1.9f); // чути здалеку
                Entity p = w.getClosestPlayer(this, 9);
                if (p != null) getLookControl().lookAt(p, 40, 40);
                if (squaredDistanceTo(mother) < 5 * 5) mother.reunion(null, this);
            }
            default -> follows(w);
        }
    }

    private void follows(ServerWorld w) {
        if (scared > 0) {
            scared--;
            state(SCARED);
            if (squaredDistanceTo(mother) < 2.4 * 2.4) {
                state(TUCKED);
                scared = Math.max(scared, 60);
                return;
            }
            if (age % 5 == 0) getNavigation().startMovingTo(mother, 1.7);
            if (age % 16 == 0) peep(0.8f, 1.8f);
            return;
        }
        state(WALKS);
        // Ланцюжком: кожне тримається свого місця в мами за хвостом
        Vec3d spot = mother.trail(1.5 + 0.75 * place);
        double far = spot.squaredDistanceTo(getPos());
        if (far > 1.1 && age % 4 == 0) getNavigation().startMovingTo(spot.x, spot.y, spot.z, far > 16 ? 1.7 : far > 5 ? 1.35 : 1.05);
        else if (far <= 1.1 && getNavigation().isIdle()) {
            if (--wander <= 0) { // клює щось своє
                wander = 40 + random.nextInt(90);
                if (random.nextInt(3) == 0) {
                    peep(0.4f, 1.7f);
                    if (isOnGround()) setVelocity(getVelocity().add(0, 0.24, 0));
                } else {
                    Vec3d to = spot.add((random.nextDouble() - 0.5) * 2.6, 0, (random.nextDouble() - 0.5) * 2.6);
                    getNavigation().startMovingTo(to.x, to.y, to.z, 0.8);
                }
            }
        }
        if (far > 24 * 24) refreshPositionAndAngles(spot.x, spot.y, spot.z, getYaw(), 0);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (state() == LOST && !p.hasPassengers()) {
            state(CARRIED);
            startRiding(p, true);
            p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.EntityPassengersSetS2CPacket(p)); // собі гра про своїх пасажирів сама не каже
            peep(1, 1.6f);
            ShadowLogic.say(p, "chick_taken");
            return ActionResult.SUCCESS;
        }
        if (state() == WALKS && mother != null) {
            if (mother.knows(p)) {
                peep(0.8f, 1.7f);
                if (isOnGround()) setVelocity(getVelocity().add(0, 0.3, 0));
                p.playSoundToPlayer(SoundEvents.ENTITY_CHICKEN_AMBIENT, net.minecraft.sound.SoundCategory.NEUTRAL, 0.6f, 1.8f);
            } else mother.touched(p, this, false);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (state() == TUCKED || state() == CARRIED) return false;
        scared = 140;
        peep(1.4f, 2);
        if (source.getAttacker() instanceof ServerPlayerEntity p && mother != null) mother.touched(p, this, true);
        else if (source.getAttacker() instanceof MobEntity m && mother != null) mother.guards(m);
        return false;
    }

    @Override
    public double getEyeY() {
        return getY() + 0.36;
    }

    @Override
    public boolean isPushable() {
        return state() != TUCKED && state() != CARRIED;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ENTITY_CHICKEN_STEP, 0.1f, 1.8f);
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    // ---- Вигляд ----

    private final float[] mood = new float[4], lastMood = new float[4];

    /** Пищить, на руках, налякане, підскік. */
    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        float[] to = {peeps() ? 1 : 0, state() == CARRIED ? 1 : 0, state() == SCARED || state() == LOST ? 0.6f : 0, isOnGround() || hasVehicle() ? 0 : 0.6f};
        for (int i = 0; i < 4; i++) mood[i] += (to[i] - mood[i]) * 0.3f;
    }
}
