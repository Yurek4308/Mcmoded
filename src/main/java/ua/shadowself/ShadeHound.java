package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Приручена гонча. Спершу сирота, що визирає з-за каменя й не йде до рук, потім цуценя, підліток і доросла.
 * Хто вона й чого навчена, памʼятає {@link Kennel}, а тут - тіло: що робить цієї миті.
 */
public class ShadeHound extends PathAwareEntity implements Calm {
    public static final int STAND = 0, SIT = 1, LIE = 2, NAP = 3, PET = 4, EAT = 5, SNIFF = 6, DIG = 7, HOWL = 8, SNARL = 9, COIL = 10, LUNGE = 11, BOW = 12, GREET = 13, ROLL = 14, SPEAK = 15, WARY = 16, SPIN = 17, SHAKE = 18;
    /** Скільки тривають дії, що минають самі; 0 - стан, а не дія. */
    private static final int[] LASTS = {0, 0, 0, 0, 34, 34, 26, 44, 46, 0, 0, 0, 30, 40, 60, 14, 0, 36, 22};
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> CARE = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SCARF = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> MODE = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<ItemStack> MOUTH = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(ShadeHound.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    private int inState, cool, howled, warned, nose, whim = 60, idle, stuck, joy;
    private boolean following, touched;
    private Vec3d stoodAt = Vec3d.ZERO;
    private LivingEntity bitten;
    // Палиця
    private ItemEntity stick;
    private int chase;
    // Слід
    private Scent scent;
    private BlockPos trail;
    private Entity beast;
    private int trailing;
    private Vec3d dug;
    // Що несе показати
    private boolean gift;
    private Vec3d goal;

    public ShadeHound(EntityType<? extends ShadeHound> type, World world) {
        super(type, world);
        setPersistent();
        setPathfindingPenalty(PathNodeType.WATER, 6);
        setPathfindingPenalty(PathNodeType.WATER_BORDER, 3);
        setPathfindingPenalty(PathNodeType.DANGER_FIRE, 0);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 12).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.29).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_SCALE, 1).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 100);
    }

    /** Виринає з тіні біля господаря. */
    static ShadeHound come(ServerWorld w, ServerPlayerEntity p, Vec3d at) {
        ShadeHound h = put(w, p, at);
        Kennel.Data d = Kennel.get(p);
        h.dataTracker.set(CARE, d.care);
        h.dataTracker.set(SCARF, d.scarf);
        h.dataTracker.set(MODE, d.mode.ordinal());
        h.setCustomName(d.title());
        h.fit(d.care);
        h.setHealth(h.getMaxHealth());
        w.spawnEntity(h);
        ShadowLogic.puddle(h, 0.7f + 0.5f * h.getScale(), 26);
        ShadowLogic.sound(h, ModSounds.FLOW_OUT, 1.5f);
        return h;
    }

    /** Сирота, що ще нікому не вірить. */
    static ShadeHound lost(ServerWorld w, ServerPlayerEntity p, Vec3d at) {
        ShadeHound h = put(w, p, at);
        h.dataTracker.set(CARE, -1);
        h.goal = at;
        h.fit(0);
        h.dataTracker.set(STATE, NAP);
        w.spawnEntity(h);
        return h;
    }

    private static ShadeHound put(ServerWorld w, ServerPlayerEntity p, Vec3d at) {
        ShadeHound h = new ShadeHound(ModEntities.PAL, w);
        h.dataTracker.set(OWNER, Optional.of(p.getUuid()));
        float yaw = Fauna.bearing(p.getX() - at.x, p.getZ() - at.z);
        h.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        h.bodyYaw = h.headYaw = yaw;
        return h;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(CARE, 0);
        b.add(SCARF, -1);
        b.add(MODE, 0);
        b.add(MOUTH, ItemStack.EMPTY);
        b.add(OWNER, Optional.empty());
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
    }

    // ---- Хто вона ----

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        if (state() == s) return;
        inState = 0;
        dataTracker.set(STATE, s);
    }

    /** Скільки турботи вона знала; -1 - ще нічия. */
    public int care() {
        return dataTracker.get(CARE);
    }

    public boolean tame() {
        return care() >= 0;
    }

    public int stage() {
        return Kennel.stage(care());
    }

    public int scarf() {
        return dataTracker.get(SCARF);
    }

    public Kennel.Mode mode() {
        return Kennel.Mode.values()[dataTracker.get(MODE) % 3];
    }

    public ItemStack mouth() {
        return dataTracker.get(MOUTH);
    }

    public boolean of(PlayerEntity p) {
        return dataTracker.get(OWNER).filter(p.getUuid()::equals).isPresent();
    }

    /** Наскільки ще дитина: 1 - щойно знайдена, 0 - доросла. */
    public static float young(int care) {
        return care < Kennel.YOUNG ? 1 - 0.3f * Math.max(0, care) / Kennel.YOUNG : 0.7f * Math.max(0, 1 - (care - Kennel.YOUNG) / (float) (Kennel.GROWN - Kennel.YOUNG));
    }

    public static float size(int care) {
        float old = MathHelper.clamp((care - Kennel.GROWN) / (float) (Kennel.OLD - Kennel.GROWN), 0, 1);
        return 1 - 0.42f * young(care) + 0.16f * old;
    }

    private void fit(int care) {
        int stage = Kennel.stage(care);
        float s = size(care);
        if (Math.abs(getAttributeBaseValue(EntityAttributes.GENERIC_SCALE) - s) > 0.004) getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(s);
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(new int[]{12, 18, 30, 40}[stage]);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(new double[]{1, 3, 5, 7}[stage]);
    }

    private ServerPlayerEntity owner() {
        return dataTracker.get(OWNER).map(u -> getWorld().getPlayerByUuid(u) instanceof ServerPlayerEntity p ? p : null).orElse(null);
    }

    // ---- Накази псарні ----

    boolean busy() {
        int s = state();
        return s == EAT || s == HOWL || s == COIL || s == LUNGE || s == DIG || stick != null || scent != null && trail != null;
    }

    boolean playful() {
        return stick == null && mouth().isEmpty() && state() != COIL && state() != LUNGE && state() != EAT;
    }

    void act(int s) {
        getNavigation().stop();
        inState = 0;
        state(s);
        if (s == HOWL) getWorld().playSound(null, getX(), getY(), getZ(), ModSounds.HOWL, SoundCategory.NEUTRAL, 1.1f, 1.75f - 0.55f * getScale() + 0.1f * random.nextFloat());
        if (s == GREET || s == BOW || s == SPEAK) bark(s == SPEAK ? 2 : 1);
        if (s == GREET || s == ROLL) joy = 60;
    }

    void glad(int ticks) {
        joy = Math.max(joy, ticks);
    }

    void bark(int times) {
        for (int i = 0; i < times; i++) {
            int at = i * 6;
            ShadowTasks.run(t -> {
                if (t < at) return true;
                if (!isRemoved()) voice(ModSounds.BARK, 0.8f);
                return false;
            });
        }
    }

    private void voice(SoundEvent s, float loud) {
        getWorld().playSound(null, getX(), getY(), getZ(), s, SoundCategory.NEUTRAL, loud, getSoundPitch());
    }

    void stroke(PlayerEntity p) {
        if (state() == EAT || state() == COIL || state() == LUNGE) return;
        boolean belly = state() == PET && inState > 8 || state() == LIE && random.nextInt(2) == 0;
        act(belly ? ROLL : PET);
        joy = 50;
        Fauna.glad(this);
        voice(ModSounds.PANT, 0.8f);
        getLookControl().lookAt(p, 40, 40);
        heal(1);
    }

    void eat(ServerPlayerEntity p, ItemStack s) {
        act(EAT);
        dataTracker.set(MOUTH, s);
        heal(8);
        turnTo(p.getPos(), 90);
    }

    void fetch(ItemEntity e) {
        stick = e;
        chase = 0;
        state(STAND);
        bark(1);
    }

    /** Дали понюхати річ: шукає, де ще так пахне. */
    void smell(ServerPlayerEntity p, ItemStack s) {
        if (busy()) return;
        Scent k = Scent.of(s);
        act(SNIFF);
        if (k == null) {
            ShadowLogic.say(p, "pup_nothing", s.getName());
            return;
        }
        if (nose > 0) {
            ShadowLogic.say(p, "pup_tired", Kennel.get(p).title(), (nose + 19) / 20);
            return;
        }
        scent = k;
        trail = null;
        beast = null;
        trailing = 0;
    }

    private Entity host;
    private int visit;

    /** Підійти до того, хто кличе. */
    void visit(Entity e) {
        host = e;
        visit = 8;
    }

    private int bombed;
    private Vec3d away;

    /** Чужі йдуть звідти. */
    void alarm(Vec3d from) {
        scent = null;
        if (state() != SNARL) state(SNARL);
        turnTo(from, 12);
        if (age % 14 == 0) voice(ModSounds.BARK, 1.4f);
        else if (age % 14 == 7) voice(ModSounds.HOUND, 0.9f);
    }

    /** Розтектися й зникнути; що несла в зубах, лишається господареві. */
    void slip() {
        ServerPlayerEntity p = owner();
        if (p != null && !mouth().isEmpty() && state() != EAT) p.getInventory().offerOrDrop(mouth());
        dataTracker.set(MOUTH, ItemStack.EMPTY);
        ShadowLogic.puddle(this, 0.7f + 0.5f * getScale(), 24);
        ShadowLogic.puff(this, 9);
        ShadowLogic.sound(this, ModSounds.FLOW_IN, 1.5f);
        discard();
    }

    // ---- Щотіка на сервері ----

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        inState++;
        if (cool > 0) cool--;
        if (howled > 0) howled--;
        if (warned > 0) warned--;
        if (nose > 0) nose--;
        if (joy > 0) joy--;
        ServerPlayerEntity p = owner();
        Kennel.Data d = p == null ? null : Kennel.get(p);
        if (p == null || d.body != this && age > 3) {
            discard();
            return;
        }
        if (!tame()) {
            wild(w, p, d);
            return;
        }
        if (dataTracker.get(CARE) != d.care) {
            dataTracker.set(CARE, d.care);
            fit(d.care);
        }
        // Бирку ванільна гра чіпляє сама, лишається почути нове імʼя
        if (hasCustomName() && !d.name.isEmpty() && !getCustomName().getString().equals(d.name)) Kennel.call(p, getCustomName().getString());
        dataTracker.set(SCARF, d.scarf);
        dataTracker.set(MODE, d.mode.ordinal());
        if (age % 60 == 0) heal(1);
        // Відстала, зірвалась чи господар здійнявся в небо: наздожене тінню
        double far = distanceTo(p);
        boolean abroad = getWorld().getRegistryKey() == Abyss.WORLD;
        if (abroad && isTouchingWater() || getY() < w.getBottomY() + 2 || d.mode == Kennel.Mode.WITH && !p.isSpectator() && (far > 24 || stuck > 6 && far > 9) || Memories.of(p) != null || Depths.inside(p)) {
            slip();
            return;
        }
        if (d.mode == Kennel.Mode.GUARD && (d.home == null || !d.home.pos().isWithinDistance(getPos(), 40))) {
            slip();
            return;
        }
        if (state() == LUNGE) {
            fly(w, p);
            return;
        }
        if (age % 2 == 0 || bombed > 0) { // чує, що зараз вибухне: гавкає й відбігає
            net.minecraft.entity.mob.CreeperEntity bomb = null;
            for (net.minecraft.entity.mob.CreeperEntity c : w.getEntitiesByClass(net.minecraft.entity.mob.CreeperEntity.class, getBoundingBox().expand(7, 4, 7), c -> c.isAlive() && (c.getFuseSpeed() > 0 || c.isIgnited()))) bomb = c;
            if (bomb != null) {
                if (bombed == 0) voice(ModSounds.BARK, 1.5f);
                bombed = 24;
                away = bomb.getPos();
            }
        }
        if (bombed > 0 && away != null) {
            bombed--;
            Vec3d off = getPos().subtract(away).multiply(1, 0, 1);
            state(STAND);
            go(away.add((off.lengthSquared() < 0.01 ? Vec3d.fromPolar(0, getYaw()) : off.normalize()).multiply(9)), 1.9);
            return;
        }
        LivingEntity foe = foe(w, p, d);
        if (foe != null && state() != EAT) {
            fight(w, p, d, foe);
            return;
        }
        if (state() == COIL || state() == SNARL && inState > 30 && (d.now == null || d.now.time >= 70)) state(STAND);
        if (d.now != null && d.now.time < 70) return;
        int lasts = LASTS[state()];
        if (lasts > 0) {
            during(w, p);
            if (inState < lasts) return;
            ended(w, p, d);
        }
        if (stick != null || !mouth().isEmpty()) {
            carry(w, p, far);
            return;
        }
        if (scent != null) {
            track(w, p, d, far);
            return;
        }
        if (visit > 0) {
            visit--;
            state(STAND);
            go(host.getPos(), 1.1);
            return;
        }
        if (radar(w, p)) return;
        switch (d.mode) {
            case WITH -> with(w, p, far);
            case SIT -> sit(p, far);
            case GUARD -> guard(w, p, d, far);
        }
    }

    /** Поки триває дія. */
    private void during(ServerWorld w, ServerPlayerEntity p) {
        switch (state()) {
            case EAT -> {
                if (inState % 7 == 4 && !mouth().isEmpty()) {
                    Vec3d m = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.62 * getScale())).add(0, 0.25 * getScale(), 0);
                    w.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, mouth()), m.x, m.y, m.z, 5, 0.06, 0.03, 0.06, 0.04);
                    w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.NEUTRAL, 0.5f, 1.3f);
                }
            }
            case DIG -> {
                BlockPos under = getBlockPos().down();
                if (inState % 4 == 1 && !w.getBlockState(under).isAir()) {
                    Vec3d f = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.45 * getScale()));
                    w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, w.getBlockState(under)), f.x, f.y + 0.08, f.z, 6, 0.15, 0.03, 0.15, 0.1);
                    w.playSound(null, getX(), getY(), getZ(), w.getBlockState(under).getSoundGroup().getHitSound(), SoundCategory.NEUTRAL, 0.5f, 0.9f + 0.2f * random.nextFloat());
                }
            }
            case SPIN -> setYaw(getYaw() + (getId() % 2 == 0 ? 23 : -23));
            case GREET -> {
                turnTo(p.getPos(), 30);
                if (inState % 10 == 3 && isOnGround()) setVelocity(getVelocity().add(0, 0.27 + 0.06 * random.nextFloat(), 0));
                getLookControl().lookAt(p, 60, 60);
            }
            case HOWL, ROLL, PET -> {
            }
            case BOW, SPEAK -> {
                turnTo(p.getPos(), 14);
                getLookControl().lookAt(p, 60, 60);
            }
            default -> {
            }
        }
    }

    private void ended(ServerWorld w, ServerPlayerEntity p, Kennel.Data d) {
        int s = state();
        state(STAND);
        idle = 0;
        whim = 50 + random.nextInt(80);
        if (s == EAT) {
            dataTracker.set(MOUTH, ItemStack.EMPTY);
            Fauna.glad(this);
            joy = 60;
            if (random.nextInt(3) == 0) act(SPIN);
        } else if (s == DIG && dug != null) {
            dug = null;
        } else if (s == GREET && gift) {
            gift = false;
            ItemStack found = mouth();
            dataTracker.set(MOUTH, ItemStack.EMPTY);
            give(p, found);
            ShadowLogic.say(p, "pup_gift", d.title(), found.getName());
        }
    }

    private void give(ServerPlayerEntity p, ItemStack s) {
        if (s.isEmpty()) return;
        Vec3d m = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.5)).add(0, 0.4 * getScale(), 0), to = p.getPos().subtract(m).multiply(1, 0, 1);
        ItemEntity e = new ItemEntity(getWorld(), m.x, m.y, m.z, s);
        e.setVelocity(to.normalize().multiply(Math.min(0.2, to.length() * 0.09)).add(0, 0.16, 0));
        e.setPickupDelay(12);
        getWorld().spawnEntity(e);
        ShadowLogic.sound(this, SoundEvents.ENTITY_ITEM_PICKUP, 0.8f);
    }

    // ---- Поруч ----

    private boolean go(Vec3d to, double speed) {
        if (age % 6 != 0 && !getNavigation().isIdle()) return true;
        boolean ok = getNavigation().startMovingTo(to.x, to.y, to.z, speed);
        stuck = ok ? Math.max(0, stuck - 1) : stuck + 1;
        return ok;
    }

    private void turnTo(Vec3d at, float most) {
        float by = MathHelper.wrapDegrees(Fauna.bearing(at.x - getX(), at.z - getZ()) - getYaw());
        setYaw(getYaw() + MathHelper.clamp(by, -most, most));
        bodyYaw = getYaw();
    }

    private void with(ServerWorld w, ServerPlayerEntity p, double far) {
        if (p.isSpectator()) { // господар лише дивиться: чекає й бавиться сама
            if (state() == STAND || goal != null) rest(w, p, getPos(), 6);
            return;
        }
        boolean calm = p.isSleeping() || ShadowData.get(p).has(ShadowData.MEDITATE);
        if (p.getPos().squaredDistanceTo(stoodAt) > 0.6) {
            stoodAt = p.getPos();
            idle = 0;
        } else idle++;
        if (far > 5.5) following = true;
        if (following) {
            if (far < 2.7) {
                following = false;
                getNavigation().stop();
                stuck = 0;
                return;
            }
            state(STAND);
            go(p.getPos(), far > 13 ? 1.75 : far > 7.5 ? 1.45 : 1.08);
            return;
        }
        if (calm) { // господар завмер надовго: лягає під боком
            if (far > 1.9 && idle < 400) {
                state(STAND);
                go(p.getPos(), 0.9);
                return;
            }
            getNavigation().stop();
            state(idle > 160 ? NAP : LIE);
            return;
        }
        rest(w, p, p.getPos(), 7);
    }

    private void sit(ServerPlayerEntity p, double far) {
        getNavigation().stop();
        idle++;
        state(idle > 900 ? NAP : idle > 360 ? LIE : SIT);
        if (far < 9 && state() != NAP) getLookControl().lookAt(p, 20, 30);
    }

    /** Вільна хвилина: у кожної гончої вистачає власних справ. */
    private void rest(ServerWorld w, ServerPlayerEntity p, Vec3d middle, double range) {
        boolean near = squaredDistanceTo(p) < 7 * 7, watched = near && p.getRotationVec(1).dotProduct(getPos().add(0, 0.4, 0).subtract(p.getEyePos()).normalize()) > 0.94;
        if (goal != null) { // чимчикує до свого
            if (getNavigation().isIdle() || squaredDistanceTo(goal) < 1.2) {
                goal = null;
                getNavigation().stop();
                if (random.nextInt(2) == 0) act(SNIFF);
            }
            return;
        }
        if (near && (watched || age / 40 % 3 == 0)) getLookControl().lookAt(p, 20, 30);
        if (watched) joy = Math.max(joy, 8);
        if (--whim > 0) return;
        whim = 70 + random.nextInt(110);
        int stage = stage(), r = random.nextInt(100);
        int s = state();
        if (s == SIT || s == LIE || s == NAP) {
            if (r < 45) {
                state(s == SIT ? LIE : idle > 300 && s == LIE ? NAP : s);
                return;
            }
            act(SHAKE);
            return;
        }
        ShadeCat cat = stage < 3 && r < 14 ? w.getEntitiesByClass(ShadeCat.class, getBoundingBox().expand(9, 3, 9), c -> true).stream().findFirst().orElse(null) : null;
        if (cat != null) {
            goal = cat.getPos();
            getNavigation().startMovingTo(cat, 1);
        } else if (r < 34) {
            for (int i = 0; i < 8 && goal == null; i++) {
                double a = random.nextDouble() * Math.PI * 2, far = 2 + random.nextDouble() * (range - 2), x = middle.x + Math.cos(a) * far, z = middle.z + Math.sin(a) * far, y = Fauna.floor(w, x, getY(), z, 3);
                if (!Double.isNaN(y)) goal = new Vec3d(x, y, z);
            }
            if (goal != null && !getNavigation().startMovingTo(goal.x, goal.y, goal.z, 0.8)) goal = null;
        } else if (r < 46 && stage < 2) act(SPIN);
        else if (r < 58 && watched) act(BOW);
        else if (r < 66 && stage < 3) act(ROLL);
        else if (r < 90) state(idle > 200 ? LIE : SIT);
        else act(SNIFF);
    }

    // ---- Стереже ----

    private void guard(ServerWorld w, ServerPlayerEntity p, Kennel.Data d, double far) {
        Vec3d home = Vec3d.ofBottomCenter(d.home.pos());
        if (d.away > 20 * 40 && far < 26) { // повернувся!
            d.away = 0;
            ItemStack found = Kennel.found(p);
            gift = !found.isEmpty();
            dataTracker.set(MOUTH, found);
            following = true;
        }
        if (following) {
            state(STAND);
            if (far < 2.2) {
                following = false;
                act(GREET);
            } else if (far > 30) following = false;
            else go(p.getPos(), 1.6);
            return;
        }
        idle = far < 4 ? 0 : idle + 1;
        if (goal == null && getPos().squaredDistanceTo(home) > 13 * 13) {
            state(STAND);
            go(home, 1.1);
            return;
        }
        if (idle > 500 && goal == null) { // усе тихо: на лежанку
            if (getPos().squaredDistanceTo(home) > 0.7) {
                state(STAND);
                go(home, 0.8);
            } else {
                getNavigation().stop();
                state(idle % 2400 < 1300 ? LIE : NAP);
                if (idle % 2400 > 2000) idle = 0;
            }
            return;
        }
        rest(w, p, home, 10);
    }

    // ---- Палиця ----

    private void carry(ServerWorld w, ServerPlayerEntity p, double far) {
        chase++;
        if (stick != null) {
            if (stick.isRemoved() || chase > 240 || stick.getY() < getY() - 12) { // пропала: у прірві чи в чужій кишені
                stick = null;
                getNavigation().stop();
                voice(ModSounds.WHINE, 0.8f);
                return;
            }
            state(STAND);
            getLookControl().lookAt(stick, 40, 40);
            if (squaredDistanceTo(stick) < 1.9 && stick.isOnGround() || squaredDistanceTo(stick) < 1.2) {
                ItemStack s = stick.getStack().copyWithCount(1);
                stick.getStack().decrement(1);
                if (stick.getStack().isEmpty()) stick.discard();
                stick = null;
                dataTracker.set(MOUTH, s);
                ShadowLogic.sound(this, SoundEvents.ENTITY_ITEM_PICKUP, 0.9f);
                getNavigation().stop();
                chase = 0;
                return;
            }
            // Не бачить дороги - стрибне по пряму
            if (!go(stick.getPos(), 1.7) && chase % 30 == 29) getMoveControl().moveTo(stick.getX(), stick.getY(), stick.getZ(), 1.4);
            if (chase > 20 && getY() + 0.4 < stick.getY() && horizontal(stick) < 1.6 && isOnGround()) getJumpControl().setActive();
            return;
        }
        state(STAND);
        joy = 20;
        if (far < 1.9 || chase > 260) {
            getNavigation().stop();
            if (gift) {
                following = false;
                act(GREET);
                return;
            }
            boolean mine = mouth().isOf(Items.STICK);
            ItemStack s = mouth();
            dataTracker.set(MOUTH, ItemStack.EMPTY);
            give(p, s);
            act(BOW);
            if (mine) {
                Kennel.earn(p, Kennel.FETCH);
                Lore.say(p, Lore.Line.FETCH);
            }
            return;
        }
        go(p.getPos(), 1.35);
    }

    private double horizontal(Entity e) {
        return Math.hypot(e.getX() - getX(), e.getZ() - getZ());
    }

    // ---- Слід ----

    private void track(ServerWorld w, ServerPlayerEntity p, Kennel.Data d, double far) {
        trailing++;
        if (trail == null && beast == null) {
            int reach = 16 + 5 * stage();
            trail = scent.find(w, getBlockPos(), reach, 12 + 5 * stage());
            beast = scent.find(w, this, reach * 1.6);
            if (trail == null && beast == null) {
                ShadowLogic.say(p, "pup_nowhere", d.title(), scent.name);
                voice(ModSounds.WHINE, 0.7f);
                scent = null;
                nose = 20 * 6;
                return;
            }
            nose = 20 * 25;
            ShadowLogic.say(p, "pup_trail", d.title(), scent.name);
            bark(2);
            trailing = 0;
        }
        if (beast != null && beast.isRemoved() || trailing > 20 * 75) {
            scent = null;
            return;
        }
        Vec3d to = beast != null ? beast.getPos() : trail.toCenterPos();
        double left = Math.hypot(to.x - getX(), to.z - getZ());
        if (beast != null ? left < 5 && canSee(beast) : left < 2.2 || trailing > 60 && getNavigation().isIdle() && stuck > 3) {
            arrive(w, p, d, to);
            return;
        }
        if (far > 8.5) { // озирається: ти йдеш?
            getNavigation().stop();
            getLookControl().lookAt(p, 50, 40);
            if (trailing % 40 == 0) act(SPEAK);
            else state(STAND);
            return;
        }
        state(trailing % 60 == 30 ? SNIFF : STAND); // раз на раз припадає носом до землі
        // Руда під ногами чи над головою: веде туди, де можна стати
        double y = beast != null ? to.y : Fauna.floor(w, to.x, getY(), to.z, 9);
        if (Double.isNaN(y)) y = to.y;
        go(new Vec3d(to.x, y, to.z), 1.12);
    }

    private void arrive(ServerWorld w, ServerPlayerEntity p, Kennel.Data d, Vec3d to) {
        getNavigation().stop();
        turnTo(to, 180);
        stuck = 0;
        if (beast instanceof LivingEntity b) {
            b.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 12, 0, false, false), this);
            act(b instanceof net.minecraft.entity.mob.Monster ? SPEAK : BOW);
        } else {
            List<Net.Mark> marks = new ArrayList<>();
            List<BlockPos> vein = scent.vein(w, trail);
            for (BlockPos b : vein) marks.add(new Net.Mark(b, scent.color(w.getBlockState(b))));
            ServerPlayNetworking.send(p, new Net.Marks(marks));
            dug = to;
            act(DIG);
            int deep = getBlockY() - trail.getY();
            ShadowLogic.say(p, deep > 2 ? "pup_down" : deep < -3 ? "pup_up" : "pup_here", d.title(), scent.name, Math.abs(deep));
        }
        bark(2);
        joy = 60;
        scent = null;
        Kennel.earn(p, Kennel.NOSE);
        Path.done(p, Path.NOSE);
        Lore.say(p, Lore.Line.NOSE);
    }

    // ---- Небезпека ----

    /** Гарчить на того, кого господар ще не бачить. */
    private boolean radar(ServerWorld w, ServerPlayerEntity p) {
        if (state() == SNARL) return inState < 30;
        if (warned > 0 || age % 15 != 0) return false;
        for (LivingEntity e : ShadowLogic.enemies(p, getPos(), 13)) {
            boolean seen = p.canSee(e) && p.getRotationVec(1).dotProduct(e.getEyePos().subtract(p.getEyePos()).normalize()) > 0.4;
            if (seen || !(e instanceof MobEntity m) || Math.abs(e.getY() - getY()) > 7) continue;
            warned = 20 * 14;
            getNavigation().stop();
            state(SNARL);
            turnTo(m.getPos(), 180);
            voice(ModSounds.HOUND, 1);
            Lore.say(p, Lore.Line.GROWL);
            return true;
        }
        return false;
    }

    private LivingEntity foe(ServerWorld w, ServerPlayerEntity p, Kennel.Data d) {
        if (d.mode == Kennel.Mode.SIT || getHealth() < getMaxHealth() * 0.25f || p.isCreative() && p.getAttacking() == null) return null;
        if (bitten != null && fits(bitten, p, 15)) return bitten;
        bitten = null;
        for (LivingEntity e : new LivingEntity[]{p.getAttacking(), p.getAttacker()}) {
            if (e == null || !fits(e, p, 18)) continue;
            int ago = p.age - (e == p.getAttacking() ? p.getLastAttackTime() : p.getLastAttackedTime());
            if (ago < 160) return bitten = e;
        }
        if (age % 10 == 0) for (LivingEntity e : ShadowLogic.enemies(p, d.mode == Kennel.Mode.GUARD ? Vec3d.ofCenter(d.home.pos()) : p.getPos(), d.mode == Kennel.Mode.GUARD ? 16 : 9)) {
            if (fits(e, p, 18) && (d.mode == Kennel.Mode.GUARD || e instanceof MobEntity m && m.getTarget() == p) && canSee(e)) return bitten = e;
        }
        return null;
    }

    private boolean fits(LivingEntity e, ServerPlayerEntity p, double far) {
        return e.isAlive() && !e.isRemoved() && e != p && e.getWorld() == getWorld() && e.squaredDistanceTo(this) < far * far && !(e instanceof Calm) && !(e instanceof ShadowEntity) && !(e instanceof ShadowSteed)
                && !(e instanceof PlayerEntity) && !(e instanceof MerchantEntity) && !(e instanceof IronGolemEntity) && !(e instanceof Tameable t && t.getOwnerUuid() != null) && !(e instanceof RebelShadow) && !(e instanceof FirstLight);
    }

    private void fight(ServerWorld w, ServerPlayerEntity p, Kennel.Data d, LivingEntity foe) {
        double far = distanceTo(foe);
        joy = 0;
        goal = null;
        scent = null;
        if (d.stage() == 0) { // малу ще зарано: ховається за ногами й гарчить звідти
            Vec3d back = p.getPos().subtract(foe.getPos()).multiply(1, 0, 1).normalize().multiply(1.6).add(p.getPos());
            if (squaredDistanceTo(back) > 2.2) {
                state(STAND);
                go(back, 1.5);
            } else {
                getNavigation().stop();
                state(SNARL);
                turnTo(foe.getPos(), 20);
                if (inState % 40 == 5) voice(ModSounds.HOUND, 0.7f);
            }
            return;
        }
        getLookControl().lookAt(foe, 50, 40);
        if (state() == HOWL && inState < LASTS[HOWL]) return;
        if (d.stage() >= 2 && howled == 0 && ShadowLogic.enemies(p, getPos(), 11).size() >= 2) {
            howled = 20 * 40;
            act(HOWL);
            ShadowTasks.run(t -> {
                if (t < 16) return true;
                if (!isRemoved()) for (LivingEntity e : ShadowLogic.enemies(p, getPos(), 11)) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 90, 1, false, false), this);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 90, 0, false, false), this);
                }
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 8, 1, 20));
                return false;
            });
            return;
        }
        if (state() == COIL) {
            getNavigation().stop();
            turnTo(foe.getPos(), 25);
            if (inState < 9) return;
            Vec3d aim = Blows.ahead(foe, 4).subtract(getPos()).multiply(1, 0, 1);
            double speed = MathHelper.clamp((aim.length() + 0.5) / 8.5, 0.35, 0.8);
            aim = aim.normalize();
            setVelocity(aim.x * speed * 1.5, 0.34 + MathHelper.clamp(foe.getY() + foe.getHeight() * 0.3 - getY(), 0, 2.5) * 0.13, aim.z * speed * 1.5);
            velocityDirty = true;
            touched = false;
            state(LUNGE);
            voice(ModSounds.HOUND, 0.9f);
            ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 0.8f, 2, 11));
            return;
        }
        state(STAND);
        if (cool > 0 && far < 5) { // між стрибками обходить збоку
            Vec3d side = getPos().subtract(foe.getPos()).multiply(1, 0, 1).normalize().rotateY(getId() % 2 == 0 ? 0.9f : -0.9f).multiply(3.4).add(foe.getPos());
            go(side, 1.25);
            return;
        }
        if (far < 4.6 + foe.getWidth() && isOnGround() && cool == 0 && canSee(foe)) {
            getNavigation().stop();
            state(COIL);
        } else go(foe.getPos(), 1.6);
    }

    private void fly(ServerWorld w, ServerPlayerEntity p) {
        LivingEntity t = bitten;
        if (!touched && t != null && t.isAlive() && getBoundingBox().expand(0.55).intersects(t.getBoundingBox())) {
            touched = true;
            t.timeUntilRegen = 0;
            float hit = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) + ShadowData.get(p).level * 0.06f;
            if (t.damage(getDamageSources().mobAttack(this), hit)) {
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, t.getPos().add(0, t.getHeight() * 0.5, 0), 0.7f, 2, 9));
                ShadowLogic.sound(this, ModSounds.CUT, 0.9f);
                if (stage() >= 2 && random.nextInt(4) == 0) t.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, 24), this);
            }
            setVelocity(getVelocity().multiply(-0.25, 0.7, -0.25));
            if (!t.isAlive()) {
                Kennel.earn(p, Kennel.FIGHT);
                joy = 50;
                bitten = null;
            }
        }
        if (inState > 4 && isOnGround() || inState > 28) {
            cool = 16 + random.nextInt(14) + (stage() == 1 ? 12 : 0);
            state(STAND);
        }
    }

    // ---- Сирота ----

    /** Не вірить: від високого відходить, а перед тим, хто присів із гостинцем, стоїть. */
    private void wild(ServerWorld w, ServerPlayerEntity p, Kennel.Data d) {
        double far = distanceTo(p);
        if (d.wait == null || far > 64 || isTouchingWater() || getY() < w.getBottomY() + 2) {
            discard();
            return;
        }
        Vec3d spot = Vec3d.ofBottomCenter(d.wait);
        if (state() == EAT) {
            during(w, p);
            if (inState < LASTS[EAT]) return;
            dataTracker.set(MOUTH, ItemStack.EMPTY);
            state(SIT);
            Fauna.glad(this);
            d.trust++;
            joy = 40;
            cool = 30;
            if (d.trust >= 3) {
                dataTracker.set(CARE, 0);
                Kennel.adopt(p, this);
                setCustomName(null);
                act(GREET);
            } else ShadowLogic.say(p, "pup_trust." + d.trust);
            return;
        }
        ItemEntity meal = null;
        for (ItemEntity e : w.getEntitiesByClass(ItemEntity.class, getBoundingBox().expand(8, 3, 8), e -> Kennel.food(e.getStack()))) if (meal == null || squaredDistanceTo(e) < squaredDistanceTo(meal)) meal = e;
        boolean meek = p.isSneaking() || p.isSpectator(), treat = Kennel.food(p.getMainHandStack()) || Kennel.food(p.getOffHandStack());
        if (far < 14) getLookControl().lookAt(p, 30, 30);
        if (meal != null && cool == 0) {
            state(STAND);
            if (squaredDistanceTo(meal) < 1.4) {
                getNavigation().stop();
                dataTracker.set(MOUTH, meal.getStack().copyWithCount(1));
                meal.getStack().decrement(1);
                if (meal.getStack().isEmpty()) meal.discard();
                act(EAT);
            } else go(meal.getPos(), 0.85);
            return;
        }
        if (far > 11) {
            if (getPos().squaredDistanceTo(spot) > 4 && far > 14) {
                state(STAND);
                go(spot, 0.9);
            } else {
                getNavigation().stop();
                state(far > 22 ? NAP : LIE);
            }
            if (age % 130 == 60) voice(ModSounds.WHINE, 1.3f);
            return;
        }
        if (inState > 15 && age % 110 == 20) voice(ModSounds.WHINE, 0.8f);
        double shy = 5.2 - 1.3 * d.trust;
        if (!meek && far < shy) {
            state(WARY);
            if (getNavigation().isIdle() || age % 12 == 0) {
                Vec3d away = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
                float yaw = Fauna.way(w, getX(), getY(), getZ(), Fauna.bearing(away.x, away.z), getYaw(), 2.2, false);
                Vec3d to = Float.isNaN(yaw) ? spot : getPos().add(Vec3d.fromPolar(0, yaw).multiply(3));
                if (to.squaredDistanceTo(spot) > 8 * 8) to = spot;
                getNavigation().startMovingTo(to.x, to.y, to.z, 1.15);
            }
            return;
        }
        if (cool == 0 && treat && (meek || d.trust > 0) && far > 1.7) { // тягнеться носом
            state(SNIFF);
            inState = Math.min(inState, 10);
            go(p.getPos(), 0.55 + 0.1 * d.trust);
            return;
        }
        getNavigation().stop();
        turnTo(p.getPos(), 5);
        state(treat || meek || d.trust > 0 ? SIT : WARY);
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || player.isSpectator()) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        ItemStack s = p.getStackInHand(hand);
        if (tame()) return Kennel.touch(p, this, s);
        if (!of(p)) return ActionResult.CONSUME;
        if (Kennel.food(s) && state() != EAT && cool == 0) {
            eat(p, s.copyWithCount(1));
            s.decrementUnlessCreative(1, p);
        } else if (state() != EAT) {
            state(WARY);
            voice(ModSounds.WHINE, 0.9f);
            if (!Kennel.food(s)) ShadowLogic.say(p, "pup_shy");
        }
        return ActionResult.CONSUME;
    }

    // ---- Не вмирає ----

    boolean sic(LivingEntity t) {
        if (owner() == null || !fits(t, owner(), 30)) return false;
        bitten = t;
        bark(1);
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!(getWorld() instanceof ServerWorld)) return false;
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        Entity by = source.getAttacker();
        if (!tame() || by instanceof PlayerEntity || by instanceof ShadowEntity || source.isIn(DamageTypeTags.IS_FALL) || source.isIn(DamageTypeTags.IS_DROWNING)) return false;
        ServerPlayerEntity p = owner();
        if (p == null || timeUntilRegen > 10) return false;
        if (amount >= getHealth()) {
            Kennel.fell(p, this);
            return true;
        }
        boolean ok = super.damage(source, amount);
        if (ok) {
            voice(ModSounds.WHINE, 0.9f);
            if (by instanceof LivingEntity e && bitten == null && fits(e, p, 18)) bitten = e;
        }
        return ok;
    }

    /** Для плівок і перевірки. */
    public void test(int what) {
        if (what == COIL || LASTS[what] == 0) state(what);
        else act(what);
    }

    public void calm() {
        nose = cool = howled = 0;
    }

    public String mind() {
        return "s" + state() + " " + mode() + " care " + care() + " hp " + getHealth() + (stick != null ? " stick" : "") + (scent != null ? " scent " + trail : "") + (mouth().isEmpty() ? "" : " mouth " + mouth()) + (bitten != null ? " foe" : "") + " stuck " + stuck;
    }

    // ---- Вигляд ----

    public static final int RUN = 0, LOW = 1, HOWLS = 2, SNARLS = 3, SNIFFS = 4, AIR = 5, SHAKES = 6, SPINS = 7, BANK = 8, COILS = 9, COWER = 10, SITS = 11, LIES = 12, ROLLS = 13, BOWS = 14, WAG = 15, DIGS = 16, EATS = 17, NAPS = 18;
    private final float[] mood = new float[19], was = new float[19];
    private int seen;

    private void lean(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, was[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, was, 0, mood.length);
        int s = state();
        inState = s == seen ? inState + 1 : 0;
        seen = s;
        float moving = limbAnimator.getSpeed(), up = (float) (getY() - prevY);
        boolean still = moving < 0.2f;
        lean(RUN, moving > 0.8f ? 1 : 0, 0.2f);
        lean(LOW, s == COIL ? 1.2f : s == WARY ? 0.75f : s == SNIFF && !tame() ? 0.6f : 0, 0.2f);
        lean(HOWLS, s == HOWL && inState > 4 && inState < 40 ? 1 : 0, 0.14f);
        lean(SNARLS, s == COIL || s == SNARL || s == LUNGE ? 1 : 0, 0.3f);
        lean(SNIFFS, s == SNIFF ? 1 : 0, 0.16f);
        lean(AIR, s == LUNGE ? MathHelper.clamp(up * 3 + 0.15f, -1, 1) : s == GREET ? MathHelper.clamp(up * 2.2f, -0.6f, 0.7f) : 0, 0.45f);
        lean(SHAKES, s == SHAKE ? 1 : 0, 0.3f);
        lean(SPINS, s == SPIN ? 1 : 0, 0.25f);
        lean(BANK, MathHelper.clamp(MathHelper.wrapDegrees(getYaw() - prevYaw) * 0.045f, -0.5f, 0.5f) * Math.min(1, moving), 0.22f);
        lean(COILS, s == COIL ? 1 : 0, 0.3f);
        lean(COWER, s == WARY ? 1 : 0, 0.18f);
        lean(SITS, s == SIT || s == PET && still ? 1 : 0, 0.17f);
        lean(LIES, (s == LIE || s == NAP) && still ? 1 : 0, 0.12f);
        lean(ROLLS, s == ROLL && inState < 50 ? 1 : 0, 0.15f);
        lean(BOWS, s == BOW ? 1 : 0, 0.2f);
        lean(WAG, s == PET || s == BOW || s == GREET || s == ROLL || s == SPIN || !mouth().isEmpty() ? 1 : tame() && s == SIT ? 0.45f : s == NAP || s == WARY || s == SNARL || s == COIL || s == LUNGE ? 0 : tame() ? 0.28f : 0, 0.18f);
        lean(DIGS, s == DIG ? 1 : 0, 0.22f);
        lean(EATS, s == EAT ? 1 : 0, 0.2f);
        lean(NAPS, s == NAP ? 1 : 0, 0.06f);
        if (s == NAP && age % 26 == 0) getWorld().addParticle(ModParticles.RISE, getX(), getY() + 0.4 * getScale(), getZ(), 0.004, 0.02, 0);
        else if (random.nextInt(14) == 0) getWorld().addParticle(ModParticles.RISE, getParticleX(0.5), getRandomBodyY(), getParticleZ(0.5), 0, 0.012, 0);
    }

    @Override
    public float getSoundPitch() {
        return 1.95f - 0.85f * getScale() + random.nextFloat() * 0.1f;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (!tame()) return null;
        int s = state();
        return s == NAP || s == LIE ? null : random.nextInt(3) == 0 ? ModSounds.BARK : random.nextInt(2) == 0 ? ModSounds.PANT : null;
    }

    @Override
    public int getMinAmbientSoundDelay() {
        return 260;
    }

    @Override
    protected float getSoundVolume() {
        return 0.55f;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.WHINE;
    }

    @Override
    protected void pushAway(Entity e) {
        if (!(e instanceof PlayerEntity)) super.pushAway(e);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected Text getDefaultName() {
        return Text.translatable("pup.shadowself.nameless");
    }
}
