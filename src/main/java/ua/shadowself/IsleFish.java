package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Сама риба під островом. Сутність стоїть там, де в неї голова: її можна погодувати з руки. Блоки на спині - справа {@link Isle}. */
public class IsleFish extends Entity {
    public static final int CALM = 0, WARNS = 1, DIVES = 2, RISES = 3;
    /** Скільки блоків від середини острова до голови. */
    public static final int AHEAD = 15;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(IsleFish.class, TrackedDataHandlerRegistry.INTEGER), SHUDDER = DataTracker.registerData(IsleFish.class, TrackedDataHandlerRegistry.INTEGER), ATE = DataTracker.registerData(IsleFish.class, TrackedDataHandlerRegistry.INTEGER), SPOUT = DataTracker.registerData(IsleFish.class, TrackedDataHandlerRegistry.INTEGER);

    private Isle.One isle;
    private int spouts = 300;
    /** Для екрана: скільки тіків у цьому стані, дрож, плямкання, фонтан. */
    public int since;
    public float shake, lastShake, chew, lastChew, spout, lastSpout, open, lastOpen;
    private int seen = -1, shook, ate, blew;

    public IsleFish(EntityType<? extends IsleFish> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    static IsleFish create(ServerWorld w, Isle.One o) {
        IsleFish f = new IsleFish(ModEntities.ISLE_FISH, w);
        f.isle = o;
        Vec3d at = o.head();
        f.refreshPositionAndAngles(at.x, at.y, at.z, o.face.asRotation(), 0);
        w.spawnEntity(f);
        return f;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STATE, 0);
        b.add(SHUDDER, 0);
        b.add(ATE, 0);
        b.add(SPOUT, 0);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    void state(int s) {
        dataTracker.set(STATE, s);
    }

    void shudder(int n) {
        dataTracker.set(SHUDDER, dataTracker.get(SHUDDER) + n);
    }

    void eats() {
        dataTracker.set(ATE, dataTracker.get(ATE) + 1);
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.NEUTRAL, 2, 0.4f);
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_DOLPHIN_PLAY, SoundCategory.NEUTRAL, 2, 0.4f);
        ((ServerWorld) getWorld()).spawnParticles(ParticleTypes.HEART, getX(), getY() + 4, getZ(), 6, 1.6, 0.5, 1.6, 0);
    }

    /** Середина острова, на поверхні. */
    public Vec3d middle() {
        Vec3d f = Vec3d.fromPolar(0, getYaw());
        return new Vec3d(getX() - f.x * AHEAD, getY() + 1.6, getZ() - f.z * AHEAD);
    }

    public Direction face() {
        return Direction.fromRotation(getYaw());
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            looks();
            return;
        }
        if (isle == null || isle.fish != this) {
            discard();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        if (age % 340 == 200) w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ELDER_GUARDIAN_AMBIENT, SoundCategory.NEUTRAL, 2, 0.35f + 0.1f * random.nextFloat());
        if (state() == CALM && --spouts <= 0) spouts(w);
    }

    /** Фонтан із дихала: хто на ньому став, летить у небо. */
    public void spouts(ServerWorld w) {
        spouts = 500 + random.nextInt(700);
        BlockPos hole = Isle.hole(isle.at, isle.face);
        dataTracker.set(SPOUT, dataTracker.get(SPOUT) + 1);
        w.playSound(null, hole, SoundEvents.ENTITY_BREEZE_INHALE, SoundCategory.NEUTRAL, 2, 0.5f);
        ShadowTasks.run(t -> {
            if (isRemoved() || state() != CALM) return false;
            if (t < 24) {
                if (t % 4 == 0) w.spawnParticles(ParticleTypes.BUBBLE_POP, hole.getX() + 0.5, hole.getY() + 1.2, hole.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.02);
                return true;
            }
            if (t == 24) w.playSound(null, hole, SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.NEUTRAL, 2.4f, 0.6f);
            w.spawnParticles(ParticleTypes.SPLASH, hole.getX() + 0.5, hole.getY() + 2.5, hole.getZ() + 0.5, 40, 0.3, 1.5, 0.3, 0.5);
            w.spawnParticles(ParticleTypes.CLOUD, hole.getX() + 0.5, hole.getY() + 1.5, hole.getZ() + 0.5, 0, 0, 1, 0, 0.9);
            for (ServerPlayerEntity p : w.getPlayers()) if (p.getPos().subtract(Vec3d.ofBottomCenter(hole)).horizontalLength() < 1.5 && p.getY() > hole.getY() - 2 && p.getY() < hole.getY() + 6 && p.getVelocity().y < 0.9) {
                p.setVelocity(p.getVelocity().x, 1.5, p.getVelocity().z);
                p.velocityModified = true;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 160, 0, false, false));
                Path.done(p, Path.ISLE_SPOUT);
            }
            return t < 50;
        });
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        ItemStack s = player.getStackInHand(hand);
        if (!s.isIn(ItemTags.FISHES)) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p && Isle.feeds(p, isle, s)) s.decrementUnlessCreative(1, p);
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    public boolean canHit() {
        return state() < DIVES;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || isle == null) return false;
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
        if (source.getAttacker() instanceof ServerPlayerEntity p) { // їй наче комар
            shudder(1);
            ShadowLogic.say(p, "isle_mosquito");
        }
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    // ---- Екран ----

    /** Наскільки занурена: 0 - на поверхні, далі в блоках. */
    public float deep(float delta) {
        float t = since + delta;
        if (state() == DIVES) return 30 * (float) Math.pow(MathHelper.clamp(t / Isle.SINK, 0, 1), 1.7);
        if (state() == RISES) return 30 * (float) Math.pow(1 - MathHelper.clamp((t - 6) / (Isle.RISE - 14f), 0, 1), 2.2);
        return 0;
    }

    /** Нахил голови вниз. */
    public float tilt(float delta) {
        float t = since + delta;
        if (state() == DIVES) return 17 * MathHelper.sin(MathHelper.clamp(t / 90, 0, 1) * MathHelper.HALF_PI);
        if (state() == RISES) return -15 * MathHelper.sin(MathHelper.clamp(t / (Isle.RISE - 8f), 0, 1) * MathHelper.PI);
        return 0;
    }

    private void looks() {
        since = seen == state() ? since + 1 : 0;
        seen = state();
        lastShake = shake;
        lastChew = chew;
        lastSpout = spout;
        lastOpen = open;
        if (dataTracker.get(SHUDDER) != shook) {
            shook = dataTracker.get(SHUDDER);
            if (age > 3) shake = 1;
        }
        if (dataTracker.get(ATE) != ate) {
            ate = dataTracker.get(ATE);
            if (age > 3) chew = 1;
        }
        if (dataTracker.get(SPOUT) != blew) {
            blew = dataTracker.get(SPOUT);
            if (age > 3) spout = 1;
        }
        shake *= 0.93f;
        chew = Math.max(0, chew - 0.02f);
        spout = Math.max(0, spout - 0.02f);
        if (state() == WARNS) shake = Math.max(shake, Math.min(0.55f, since / 300f));
        open += ((state() != CALM || chew > 0 || shake > 0.1f ? 1 : 0.3f) - open) * 0.06f;
        if (state() != DIVES && state() != RISES) return;
        Vec3d c = middle();
        float d = deep(0);
        int n = d < 12 ? 26 : 6;
        for (int i = 0; i < n; i++) { // піна по всьому обводу
            double a = random.nextDouble() * MathHelper.TAU, r = (Isle.R + 1) * Math.sqrt(Math.max(0.05, 1 - Math.pow(Math.min(1, d / 14), 2))) * (0.85 + 0.3 * random.nextDouble());
            getWorld().addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, c.x + Math.cos(a) * r, c.y + 0.9, c.z + Math.sin(a) * r, Math.cos(a) * 0.08, 0.1 + random.nextDouble() * 0.2, Math.sin(a) * 0.08);
            if (i % 4 == 0) getWorld().addParticle(ParticleTypes.BUBBLE_COLUMN_UP, c.x + Math.cos(a) * r * random.nextDouble(), c.y - 2 - random.nextInt(8), c.z + Math.sin(a) * r * random.nextDouble(), 0, 0.2, 0);
        }
    }
}
