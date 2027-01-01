package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Квочка. Велика тінь водить луками своїх малих і нікого не чіпає. Візьмеш чуже мале чи вдариш його, і вона стане стіною:
 * дзьобає, б'є крилами, налітає згори. А хто приніс їй загублене, того вона пам'ятає й прибіжить на перо.
 */
public class Brood extends PathAwareEntity implements Calm {
    public static final int ROAMS = 0, BROODS = 1, WARNS = 2, RAGES = 3, THANKS = 4;
    /** Дзьобає, б'є крилами, мчить, падає згори. */
    public static final int PECK = 1, BUFFET = 2, RUSH = 3, DROP = 4, FEATHERS = 5;
    private static final int[] WARN = {0, 9, 15, 20, 12, 18};
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Brood.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Brood.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Brood.class, TrackedDataHandlerRegistry.INTEGER), UNDER = DataTracker.registerData(Brood.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;
    private static AttachmentType<Integer> kind;

    /** Перо Квочки: махнеш, і вона прибіжить битися поруч. */
    public static final Item FEATHER = Curios.item("brood_feather", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 20 * 60 * 8, (p, s) -> {
        Brood b = call(p);
        ShadowLogic.say(p, b == null ? "brood_far" : "brood_called");
        return b != null;
    });

    final List<Chick> chicks = new ArrayList<>();
    private final Deque<Vec3d> path = new ArrayDeque<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private final Map<UUID, Integer> anger = new HashMap<>();
    private ServerPlayerEntity foe, ward;
    private LivingEntity prey;
    private int rest = 20, warns, calm, rush, air, still, idle, sits = 400, chain, helps, thanks;
    private boolean winded;
    private Vec3d course = Vec3d.ZERO;

    public Brood(EntityType<? extends Brood> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 20;
        Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 90)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.24)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.85)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("brood_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        kind = AttachmentRegistry.create(ShadowSelf.id("brood_kind"), b -> b.persistent(Codec.INT).copyOnDeath());
    }

    public static Brood create(ServerWorld w, Vec3d at, float yaw, int many, int level) {
        Brood b = new Brood(ModEntities.BROOD, w);
        b.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60 + level * 2.6);
        b.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.5 + level * 0.12);
        b.setHealth(b.getMaxHealth());
        b.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        b.bodyYaw = b.headYaw = yaw;
        w.spawnEntity(b);
        Vec3d back = Vec3d.fromPolar(0, yaw + 180);
        for (int i = 0; i < many; i++) b.chicks.add(Chick.create(w, Skills.ground(w, at.add(back.multiply(1.5 + 0.75 * i)).add(0, 0.5, 0)), b, i));
        return b;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, ROAMS);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(UNDER, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    private void stage(int s) {
        if (stage() != s) dataTracker.set(STAGE, s);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    /** Скільки малих зараз під крилами. */
    public int under() {
        return dataTracker.get(UNDER);
    }

    public List<Chick> chicks() {
        return chicks;
    }

    public String plot() {
        return "stage " + stage() + " trick " + trick() + " warn " + windup() + " rest " + rest + " calm " + calm + " chicks " + chicks.size() + " under " + under() + " foe " + foe;
    }

    boolean knows(ServerPlayerEntity p) {
        return p.getAttachedOrElse(kind, 0) > 0;
    }

    public static int kindness(ServerPlayerEntity p) {
        return p.getAttachedOrElse(kind, 0);
    }

    public static void remember(ServerPlayerEntity p, int n) {
        p.setAttached(kind, n);
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (Wonder.off || p.age % 100 != 43 || p.isSpectator() || p.hasVehicle() || d.level < 4 || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || !w.isDay() || p.getAttachedOrElse(last, -9L) + 3 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(12) != 0) return;
        Vec3d at = spot(p, w, 18, 32);
        if (at == null) return;
        p.setAttached(last, day);
        Brood b = create(w, at, p.getRandom().nextInt(360), 3 + p.getRandom().nextInt(2), d.level);
        Vec3d far = spot(p, w, 12, 26);
        if (far != null) b.loses(far); // одне відбилось і пищить десь у траві
    }

    static Vec3d spot(ServerPlayerEntity p, ServerWorld w, int least, int most) {
        for (int i = 0; i < 24; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = least + p.getRandom().nextInt(most - least);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            BlockPos b = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!w.getBlockState(b.down()).isIn(BlockTags.DIRT) || Math.abs(b.getY() - p.getBlockY()) > 9 || Stalker.sees(p, Vec3d.ofBottomCenter(b), 1.6)) continue;
            return Vec3d.ofBottomCenter(b);
        }
        return null;
    }

    /** Одне мале губиться. */
    public Chick loses(Vec3d at) {
        Chick c = Chick.create((ServerWorld) getWorld(), at, this, chicks.size());
        chicks.add(c);
        c.state(Chick.LOST);
        return c;
    }

    /** Прибігла на перо: із-за спини, з розгону. */
    public static Brood call(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d at = null;
        for (int i = 0; i < 16 && at == null; i++) {
            Vec3d to = Skills.ground(w, p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180 + (i % 2 == 0 ? 12 : -12) * i).multiply(9 - i * 0.3)).add(0, 2, 0));
            if (Math.abs(to.y - p.getY()) < 5 && w.isSpaceEmpty(new net.minecraft.util.math.Box(to.x - 0.7, to.y + 0.1, to.z - 0.7, to.x + 0.7, to.y + 2.3, to.z + 0.7))) at = to;
        }
        if (at == null) return null;
        Brood b = create(w, at, p.getYaw(), 0, ShadowData.get(p).level);
        b.ward = p;
        b.helps = 20 * 40;
        b.stage(RAGES);
        ShadowLogic.fx(b, Net.Fx.at(Net.FX_PUDDLE, at, 1.8f, 0, 30));
        b.playSound(SoundEvents.ENTITY_CHICKEN_HURT, 2, 0.5f);
        Path.done(p, Path.BROOD_CALL);
        return b;
    }

    /** Місце за нею на стільки-то кроків: там ітиме мале. */
    Vec3d trail(double back) {
        Vec3d at = getPos();
        double left = back;
        for (Vec3d p : path) {
            double d = p.distanceTo(at);
            if (d >= left) return at.lerp(p, left / d);
            left -= d;
            at = p;
        }
        return at.add(Vec3d.fromPolar(0, bodyYaw + 180).multiply(left));
    }

    // ---- Розум ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        if (path.isEmpty() || path.peekFirst().squaredDistanceTo(getPos()) > 0.2) {
            path.addFirst(getPos());
            if (path.size() > 40) path.removeLast();
        }
        chicks.removeIf(net.minecraft.entity.Entity::isRemoved);
        int hid = 0;
        for (Chick c : chicks) if (c.state() == Chick.TUCKED) hid++;
        if (hid != under()) dataTracker.set(UNDER, hid);
        mind.tick();
        if (age % 40 == 0 && stage() != RAGES) heal(1);
        PlayerEntity near = w.getClosestPlayer(this, 64);
        idle = near == null ? idle + 1 : 0;
        if (idle > 20 * 60 || age > 20 * 60 * 20 && stage() == ROAMS && (near == null || near.squaredDistanceTo(this) > 34 * 34)) {
            leaves();
            return;
        }
        if (ward != null) {
            helps(w);
            return;
        }
        if (thanks > 0) {
            getNavigation().stop();
            if (foe == null && near != null) getLookControl().lookAt(near, 30, 40);
            if (--thanks == 0) stage(ROAMS);
            return;
        }
        if (stage() == RAGES) {
            rages(w);
            return;
        }
        if (stage() == WARNS) {
            warned(w);
            return;
        }
        // Чужі близько: малі під крило, а сама розпушується
        if (age % 10 == 0) for (MobEntity m : w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(11, 4, 11), m -> m instanceof Monster && !(m instanceof Calm) && m.isAlive())) {
            guards(m);
            break;
        }
        if (stage() == BROODS) {
            getNavigation().stop();
            if (age % 20 == 0) {
                for (Chick c : chicks) if (c.state() == Chick.WALKS || c.state() == Chick.SCARED) c.scared = 40;
                for (ServerPlayerEntity p : w.getPlayers()) if (knows(p) && p.isSneaking() && p.squaredDistanceTo(this) < 3.2 * 3.2) { // своїм під крилом теж є місце
                    Curios.hide(p, 60);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0, true, false));
                }
            }
            if (--sits <= 0) {
                stage(ROAMS);
                sits = 700 + random.nextInt(600);
                for (Chick c : chicks) {
                    c.scared = 0;
                    if (c.state() == Chick.TUCKED) c.state(Chick.WALKS);
                }
            }
            return;
        }
        for (Chick c : chicks) if (c.state() == Chick.TUCKED && c.scared-- <= 0) c.state(Chick.WALKS);
        if (--sits <= 0 || w.isNight() || w.isRaining()) {
            sits = w.isNight() || w.isRaining() ? 200 : 300 + random.nextInt(200);
            stage(BROODS);
            playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, 1, 0.55f);
            return;
        }
        // Хтось біжить просто на малих
        for (ServerPlayerEntity p : w.getPlayers()) if (!p.isSpectator() && !p.isCreative() && p.isSprinting() && !knows(p) && p.squaredDistanceTo(this) < 100) for (Chick c : chicks) if (c.state() == Chick.WALKS && c.squaredDistanceTo(p) < 1.5) {
            touched(p, c, false);
            return;
        }
        if (getNavigation().isIdle() && random.nextInt(34) == 0) {
            Vec3d to = null;
            for (Chick c : chicks) if (c.state() == Chick.LOST && random.nextInt(3) == 0) to = getPos().lerp(c.getPos(), 0.2).add((random.nextDouble() - 0.5) * 8, 0, (random.nextDouble() - 0.5) * 8); // шукає приблизно там
            if (to == null) to = getPos().add((random.nextDouble() - 0.5) * 14, 0, (random.nextDouble() - 0.5) * 14);
            getNavigation().startMovingTo(to.x, to.y, to.z, 0.85);
        }
        if (age % 110 == 0) {
            boolean misses = false;
            for (Chick c : chicks) misses |= c.state() == Chick.LOST;
            playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, misses ? 1.6f : 0.8f, misses ? 0.45f : 0.6f);
            if (misses && near instanceof ServerPlayerEntity p && p.squaredDistanceTo(this) < 20 * 20) ShadowLogic.say(p, "brood_misses");
        }
        if (near instanceof ServerPlayerEntity p && p.squaredDistanceTo(this) < 12 * 12) {
            getLookControl().lookAt(p, 20, 30);
            Lore.open(p, Lore.Page.BROOD);
            Lore.say(p, Lore.Line.BROOD);
        }
    }

    /** Малого торкнулися. Першого разу лише попередить, а за удар відповість одразу. */
    void touched(ServerPlayerEntity p, Chick c, boolean hurt) {
        if (p.isCreative() || p.isSpectator() || stage() == RAGES && foe == p) return;
        for (Chick o : chicks) if (o.state() == Chick.WALKS || o.state() == Chick.SCARED) o.scared = 200;
        int times = anger.merge(p.getUuid(), hurt ? 2 : 1, Integer::sum);
        foe = p;
        if (times < 2) {
            stage(WARNS);
            warns = 60;
            playSound(SoundEvents.ENTITY_CHICKEN_HURT, 1.6f, 0.45f);
            ShadowLogic.say(p, "brood_warns");
            return;
        }
        if (hurt && knows(p)) remember(p, 0);
        stage(RAGES);
        calm = 0;
        rest = 12;
        playSound(SoundEvents.ENTITY_CHICKEN_HURT, 2.2f, 0.4f);
        ShadowLogic.say(p, "brood_rages");
    }

    /** На малих посунув чужий. */
    void guards(MobEntity m) {
        prey = m;
        for (Chick c : chicks) if (c.state() == Chick.WALKS || c.state() == Chick.SCARED) c.scared = 100;
        if (stage() != RAGES) {
            foe = null;
            stage(RAGES);
            calm = 0;
            playSound(SoundEvents.ENTITY_CHICKEN_HURT, 1.8f, 0.5f);
        }
    }

    private void warned(ServerWorld w) {
        getNavigation().stop();
        if (foe == null || !foe.isAlive() || foe.getWorld() != w) {
            stage(ROAMS);
            return;
        }
        face(foe.getPos(), 14);
        if (--warns <= 0) {
            stage(foe.squaredDistanceTo(this) < 5 * 5 && !foe.isSneaking() ? RAGES : ROAMS);
            calm = 0;
            if (stage() == ROAMS) foe = null;
        }
    }

    private LivingEntity target(ServerWorld w) {
        if (prey != null && prey.isAlive() && prey.getWorld() == w && prey.squaredDistanceTo(this) < 26 * 26) return prey;
        prey = null;
        return foe != null && foe.isAlive() && foe.getWorld() == w && !foe.isSpectator() && !foe.isCreative() ? foe : null;
    }

    private void rages(ServerWorld w) {
        LivingEntity t = target(w);
        if (t == foe && t != null) { // присів, опустив руки й не б'є: нема з ким воювати
            boolean meek = foe.isSneaking() && !foe.handSwinging && age - getLastAttackedTime() > 60;
            still = meek ? still + 1 : 0;
            calm = foe.squaredDistanceTo(this) > 24 * 24 ? calm + 3 : calm + 1;
            if (still > 50 || calm > 20 * 45) {
                if (still > 50) {
                    ShadowLogic.say(foe, "brood_calms");
                    Path.done(foe, Path.BROOD_CALM);
                }
                rested();
                return;
            }
        }
        if (t == null) {
            rested();
            return;
        }
        fight(w, t);
    }

    private void rested() {
        stage(ROAMS);
        foe = null;
        prey = null;
        still = calm = chain = rush = air = 0;
        dataTracker.set(WINDUP, 0);
        mind.breaks();
        winded = false;
        for (Chick c : chicks) c.scared = Math.min(c.scared, 30);
        playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, 1, 0.5f);
    }

    private void helps(ServerWorld w) {
        if (--helps <= 0 || !ward.isAlive() || ward.getWorld() != w) {
            leaves();
            return;
        }
        if (prey == null || !prey.isAlive() || prey.squaredDistanceTo(ward) > 24 * 24) {
            prey = null;
            double best = 20 * 20;
            for (MobEntity m : w.getEntitiesByClass(MobEntity.class, ward.getBoundingBox().expand(18, 8, 18), m -> m instanceof Monster && !(m instanceof Calm) && m.isAlive())) {
                double d = m.squaredDistanceTo(ward) - (m.getTarget() == ward ? 60 : 0);
                if (d < best) {
                    best = d;
                    prey = m;
                }
            }
        }
        if (prey == null) {
            chain = 0;
            if (helps < 20 * 34 && squaredDistanceTo(ward) < 25) helps = Math.min(helps, 60);
            if (age % 6 == 0 && squaredDistanceTo(ward) > 9) getNavigation().startMovingTo(ward, 1.5);
            return;
        }
        fight(w, prey);
    }

    private void leaves() {
        ShadowLogic.puff(this, 18);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.6f, 0, 30));
        for (Chick c : chicks) c.discard();
        discard();
    }

    // ---- Бій ----

    private void face(Vec3d at, float most) {
        Vec3d to = at.subtract(getPos());
        if (to.horizontalLengthSquared() < 0.05) return;
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    public void wish(int t) {
        LivingEntity e = foe != null ? foe : prey;
        chain = 0;
        winded = false;
        rest = 0;
        if (e != null) start(t, e, 1);
    }

    /** Розлютити негайно: для перевірки. */
    public void rage(ServerPlayerEntity p) {
        foe = p;
        anger.put(p.getUuid(), 5);
        stage(RAGES);
        calm = 0;
        rest = 400;
    }

    private void start(int t, LivingEntity e, float part) {
        mind.eyes(e);
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(6, Math.round(WARN[t] * part)));
        getNavigation().stop();
        if (t == RUSH || t == DROP) playSound(SoundEvents.ENTITY_CHICKEN_HURT, 1.8f, 0.42f);
    }

    private void fight(ServerWorld w, LivingEntity t) {
        getLookControl().lookAt(t, 40, 40);
        if (air > 0) {
            fallDistance = 0;
            if (--air > 0 && (air > 34 || !isOnGround())) {
                if (getVelocity().y < 0) setVelocity(getVelocity().multiply(1, 1.12, 1));
                return;
            }
            air = 0;
            rest = Wits.rest(this, 34);
            sweep(w, getPos(), 3, -1, 1.2f, 0.9);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 4, 0, 12));
            ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
            return;
        }
        if (rush > 0) {
            rush--;
            setVelocity(course.x * 0.6, getVelocity().y, course.z * 0.6);
            velocityModified = true;
            sweep(w, getPos().add(course.multiply(0.8)), 1.6, -1, 0.9f, 1.1);
            if (horizontalCollision || !Sense.safe(getWorld(), getPos().add(course.multiply(1.6)))) rush = 0;
            if (rush == 0) rest = Wits.rest(this, 26);
            return;
        }
        double far = distanceTo(t);
        if (windup() > 0) {
            getNavigation().stop();
            int left = windup() - 1;
            face(t.getPos(), left > 2 ? 26 : 4);
            dataTracker.set(WINDUP, left);
            if (left > 0) return;
            mind.next();
            strike(w, t);
            mind.learns();
            if (chain > 0) chain--;
            return;
        }
        if (rest > 0) rest--;
        if (rest <= 0 && chain > 0) {
            start(far > 5 ? RUSH : far > 3 ? BUFFET : PECK, t, 0.75f);
            return;
        }
        if (winded && chain == 0) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 36);
        }
        if (rest <= 0 && far < 13 && canSee(t)) {
            List<Integer> can = new ArrayList<>();
            if (far < 3) can.add(PECK);
            if (far < 4) can.add(BUFFET);
            if (far > 4) can.add(RUSH);
            if (far > 3.5) can.add(FEATHERS);
            if (far > 3 && far < 9 && w.isSpaceEmpty(this, getBoundingBox().stretch(0, 2.4, 0))) can.add(DROP);
            if (!can.isEmpty()) {
                int k = Sense.taste(mind, can, random);
                if (k == PECK || random.nextFloat() < Wits.eager(this, 0.1f)) {
                    chain = 2;
                    winded = true;
                    mind.opens(3);
                }
                start(k, t, 1);
                return;
            }
        }
        if (age % 5 == 0) getNavigation().startMovingTo(t, far > 6 ? 1.75 : 1.4);
    }

    private void strike(ServerWorld w, LivingEntity t) {
        rest = Wits.rest(this, chain > 0 ? 5 : 26);
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        switch (trick()) {
            case PECK -> {
                sweep(w, getPos().add(look.multiply(1.9)), 1.35, -1, 0.75f, 0.2);
                playSound(SoundEvents.ENTITY_CHICKEN_HURT, 1, 0.7f);
            }
            case BUFFET -> {
                sweep(w, getPos(), 4, -0.1, 0.8f, 1.3);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 4, 0, 10));
                playSound(SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1, 1.2f);
            }
            case FEATHERS -> { // пір'я віялом, двічі, і друге віяло лягає в проміжки першого
                float yaw = Fauna.bearing(t.getX() - getX(), t.getZ() - getZ());
                float by = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 0.45f;
                ShadowTasks.run(k -> {
                    if (isRemoved() || !isAlive()) return false;
                    if (k % 9 != 0) return true;
                    int n = 5 - k / 9;
                    for (int i = 0; i < n; i++) {
                        ShadowBolt b = new ShadowBolt(this, w, by, 0);
                        b.setItem(new ItemStack(net.minecraft.item.Items.FEATHER));
                        b.setPosition(getX(), getY() + 1.1, getZ());
                        b.setVelocity(Vec3d.fromPolar(-3, yaw + (i - (n - 1) / 2f) * 19).multiply(0.95));
                        w.spawnEntity(b);
                    }
                    playSound(SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1, 1.5f);
                    return k < 9;
                });
            }
            case RUSH -> {
                course = mind.aim(t, 9).subtract(getPos()).multiply(1, 0, 1).normalize();
                rush = 15;
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.7f);
            }
            default -> {
                Vec3d to = mind.aim(t, 14).subtract(getPos()).multiply(1, 0, 1);
                double k = Math.min(0.8, to.length() * 0.055);
                to = to.lengthSquared() < 0.01 ? look : to.normalize();
                setVelocity(to.x * k, 0.86, to.z * k);
                velocityModified = true;
                air = 44;
                playSound(SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1, 1);
            }
        }
    }

    private void sweep(ServerWorld w, Vec3d at, double r, double dot, float part, double knock) {
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        float by = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, net.minecraft.util.math.Box.of(at.add(0, 1, 0), r * 2 + 1, 4, r * 2 + 1), e -> e != this && !(e instanceof Chick) && e.isAlive())) {
            if (ward != null || foe == null ? !(e instanceof Monster) || e instanceof Calm : !(e instanceof ServerPlayerEntity p && !p.isCreative() && !p.isSpectator()) && e != prey) continue;
            Vec3d to = e.getPos().subtract(at).multiply(1, 0, 1);
            if (to.length() > r + e.getWidth() / 2 || dot > -1 && to.lengthSquared() > 0.4 && to.normalize().dotProduct(look) < dot) continue;
            if (e.damage(ward != null ? getDamageSources().mobAttack(this) : getDamageSources().mobAttack(this), by * (e instanceof ServerPlayerEntity ? 1 : 1.6f))) e.takeKnockback(knock, getX() - e.getX(), getZ() - e.getZ());
        }
    }

    // ---- Добро ----

    /** Мале знайшлося. p - хто приніс, null - саме дійшло. */
    void reunion(ServerPlayerEntity p, Chick c) {
        c.stopRiding();
        c.state(Chick.WALKS);
        c.scared = 0;
        c.refreshPositionAndAngles(getX(), getY() + 0.4, getZ() + 0.8, getYaw(), 0);
        c.peep(1.2f, 1.7f);
        if (p != null) p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.EntityPassengersSetS2CPacket(p));
        if (stage() == RAGES && target((ServerWorld) getWorld()) != null && foe != p) return;
        rested();
        stage(THANKS);
        thanks = 70;
        playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, 1.4f, 0.55f);
        if (p == null) return;
        int n = p.getAttachedOrElse(kind, 0);
        p.setAttached(kind, n + 1);
        anger.remove(p.getUuid());
        face(p.getPos(), 180);
        ShadowTasks.run(t -> {
            if (isRemoved()) return false;
            if (t < 30) return true;
            Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.4)).add(0, 1, 0);
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(getWorld(), at.x, at.y, at.z, new ItemStack(n % 3 == 0 ? FEATHER : ModItems.ESSENCE, n % 3 == 0 ? 1 : 3));
            Vec3d to = p.getPos().subtract(at).multiply(0.09);
            e.setVelocity(to.x, 0.2, to.z);
            getWorld().spawnEntity(e);
            return false;
        });
        ShadowLogic.say(p, "brood_thanks");
        ShadowLogic.task(p, "brood", 0.09f);
        Path.done(p, Path.BROOD);
        Lore.open(p, Lore.Page.BROOD);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (knows(p) && stage() != RAGES) {
            stage(THANKS);
            thanks = 40;
            playSound(SoundEvents.ENTITY_CHICKEN_AMBIENT, 1.2f, 0.6f);
            ShadowLogic.say(p, "brood_friend");
        } else if (stage() != RAGES) ShadowLogic.say(p, "brood_stranger");
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient) {
            if (source.getAttacker() instanceof ServerPlayerEntity p) {
                if (ward == p) return false;
                if (stage() != RAGES || foe != p) touched(p, null, true);
                still = 0;
            } else if (source.getAttacker() instanceof MobEntity m && stage() != RAGES && ward == null) guards(m);
            amount = mind.hurts(amount);
        }
        return super.damage(source, amount);
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (ward != null) return;
        dropStack(new ItemStack(net.minecraft.item.Items.FEATHER, 3 + random.nextInt(4)));
        dropStack(new ItemStack(ModItems.ESSENCE, 2));
    }

    @Override
    protected net.minecraft.sound.SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_CHICKEN_HURT;
    }

    @Override
    protected net.minecraft.sound.SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_CHICKEN_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.5f;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(state.getSoundGroup().getStepSound(), 0.3f, 0.75f);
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

    /** Сидить, крила розведено, дзьобає, люта, махає, у повітрі, схилила голову, гребе. */
    private final float[] mood = new float[8], lastMood = new float[8];
    private int was, pecks;

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int s = stage(), left = windup(), t = trick();
        if (was > 0 && left == 0 && t == PECK) pecks = 5;
        else if (pecks > 0) pecks--;
        boolean beats = was > 0 && left == 0 && (t == BUFFET || t == FEATHERS);
        was = left;
        boolean up = !isOnGround();
        ease(0, s == BROODS ? 1 : s != RAGES && under() > 0 ? 1 : 0, 0.14f);
        ease(1, s == BROODS || under() > 0 || s == WARNS || left > 0 && (t == BUFFET || t == FEATHERS) ? 1 : 0, 0.2f);
        ease(2, pecks > 0 ? 1 : left > 0 && t == PECK ? -0.25f : s == ROAMS && age % 170 < 34 && age % 12 < 6 ? 0.9f : 0, pecks > 0 ? 0.8f : 0.3f);
        ease(3, s == RAGES || s == WARNS ? 1 : 0, 0.18f);
        ease(4, beats ? 3 : up || left > 0 && (t == BUFFET || t == RUSH || t == FEATHERS) ? 1 : 0, beats ? 1 : 0.2f);
        ease(5, up ? 1 : 0, 0.25f);
        ease(6, s == THANKS ? 1 : 0, 0.12f);
        ease(7, s == ROAMS && age % 230 > 190 ? 1 : 0, 0.2f);
    }

    private void ease(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }
}
