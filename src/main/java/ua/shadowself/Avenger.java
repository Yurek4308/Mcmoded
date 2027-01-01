package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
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
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Кровник у бою. Б'є тінню твоєї ж зброї, вставляє прийоми, підгледжені в тебе, і ще один зі свого колишнього життя.
 * Зброю, яка його ранила, він знає напам'ять: ловить її на клинок, доки не візьмеш іншу.
 */
public class Avenger extends HostileEntity {
    /** Прийоми: поза, замах, перепочинок, з якої відстані. */
    private enum Trick {
        CUT(Skill.WHIRL, 13, 26, 0, 3.4), CROSS(Skill.BLADE_WAVE, 17, 34, 3, 13), LUNGE(Skill.LUNGE, 14, 32, 2.6, 9), SLAM(Skill.SLAM, 21, 42, 0, 5.5), THROW(Skill.THROW, 15, 30, 5, 20), FURROW(Skill.REAPER, 19, 40, 3, 14),
        PULL(Skill.SOUL_PULL, 19, 24, 4, 13), LEAP(Skill.DIVE, 12, 30, 4, 11), STONE(Skill.THROW, 21, 40, 6, 20), FLASH(Skill.GLOOM, 24, 30, 0, 9), SINK(Skill.STEP, 9, 8, 3, 18), GUARD(Skill.HARDEN, 5, 10, 0, 7);

        final Skill pose;
        final int warn, rest;
        final double near, far;

        Trick(Skill pose, int warn, int rest, double near, double far) {
            this.pose = pose;
            this.warn = warn;
            this.rest = rest;
            this.near = near;
            this.far = far;
        }
    }

    private static final Trick[] OWN = {Trick.SINK, Trick.GUARD, Trick.LEAP, Trick.STONE, Trick.FLASH, Trick.PULL};
    private static final Trick[][] BASE = {{Trick.CUT, Trick.CUT, Trick.CROSS, Trick.LUNGE}, {Trick.LUNGE, Trick.LUNGE, Trick.THROW, Trick.CUT}, {Trick.SLAM, Trick.CUT, Trick.FURROW}, {Trick.FURROW, Trick.CROSS, Trick.CUT}};

    private static final TrackedData<Integer> FROM = DataTracker.registerData(Avenger.class, TrackedDataHandlerRegistry.INTEGER), LOOK = DataTracker.registerData(Avenger.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Avenger.class, TrackedDataHandlerRegistry.INTEGER), MOOD = DataTracker.registerData(Avenger.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<ItemStack> SHARD = DataTracker.registerData(Avenger.class, TrackedDataHandlerRegistry.ITEM_STACK);
    /** Настрій, з якого видно позу: б'ється, затуляється, тікає, під землею. */
    public static final int FIGHTS = 0, GUARDS = 1, FLEES = 2, SUNK = 3;

    private final ServerBossBar bar = new ServerBossBar(Text.empty(), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_6);
    private final Wits.Mind mind = new Wits.Mind(this);
    private final Deque<Trick> plan = new ArrayDeque<>();
    /** Чим навчений: прийом і поза твоєї навички, з якої він узятий. */
    private final List<Trick> taught = new ArrayList<>();
    private final List<Skill> looks = new ArrayList<>();

    Feud.Foe foe;
    ServerPlayerEntity prey;
    /** Що нового побачив цього разу і чим його тепер ранили. */
    final Set<String> seen = new LinkedHashSet<>();
    private final float[] hurts = new float[4];
    private final java.util.Map<net.minecraft.item.Item, Float> by = new java.util.HashMap<>();
    ItemStack marked = ItemStack.EMPTY;
    int cut = -1;

    private Trick trick, wish;
    private Skill shown;
    private int intro = 46, rest = 20, dazed, run, busy, circling = 1, guard, parried, flees = -1, taken, lost, still, sunk;
    private boolean winded, ran, told, knows;
    private Vec3d course = Vec3d.ZERO, out;
    private final Set<LivingEntity> touched = new HashSet<>();

    public Avenger(EntityType<? extends Avenger> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 60;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 80)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.31)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 6)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.5)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SCALE, 1.08);
    }

    static Avenger create(ServerPlayerEntity p, Feud.Foe f, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        Avenger a = new Avenger(ModEntities.AVENGER, w);
        int level = ShadowData.get(p).level;
        a.foe = f;
        a.prey = p;
        a.base(EntityAttributes.GENERIC_MAX_HEALTH, (46 + 3.2 * level) * (1 + 0.24 * (f.rank() - 1)));
        a.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.4 + 0.12 * level + 0.7 * f.rank());
        a.base(EntityAttributes.GENERIC_SCALE, 1.05 + 0.035 * f.rank());
        a.setHealth(a.getMaxHealth());
        Rules.harden(a, w);
        a.dataTracker.set(FROM, f.from());
        a.dataTracker.set(LOOK, f.scars() + 10 * f.cut() + 100 * f.rank());
        a.dataTracker.set(SHARD, f.shard());
        a.bar.setName(f.title());
        a.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(Feud.wields(f), Math.min(2, (f.rank() - 1) / 2), 0));
        a.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        for (String s : f.learned()) try {
            Skill k = Skill.valueOf(s);
            a.taught.add(of(k));
            a.looks.add(k);
        } catch (IllegalArgumentException ignored) {
        }
        Vec3d to = p.getPos().subtract(at);
        a.refreshPositionAndAngles(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0);
        a.bodyYaw = a.headYaw = a.getYaw();
        w.spawnEntity(a);
        ShadowLogic.fx(a, Net.Fx.at(Net.FX_PUDDLE, at, 2, 0, 44));
        ShadowLogic.sound(a, ModSounds.FLOW_OUT, 0.5f);
        ShadowLogic.puff(a, 18);
        return a;
    }

    /** На який удар схожа твоя навичка, якою він її зрозумів. */
    static Trick of(Skill s) {
        return switch (s) {
            case STEP, BACKSTAB, SWAP, LOAN, SHIFT, FORMATION -> Trick.SINK;
            case BLADE_WAVE, GUST, SKY_CLEAVE, HARVEST, VORTEX, BREATH, GALLOWS, MILL, STARS -> Trick.CROSS;
            case SLAM, METEOR, SHADOW_BOOM, BURST, STOMP, HEARTBEAT, DIVE, POWER, THUNDER, TRAMPLE -> Trick.SLAM;
            case KNIVES, RAPID, FAN, THROW, TRIPLE, FEATHERS, SKULLS, VOLLEY, RAIN, HURL -> Trick.THROW;
            case SOUL_PULL, GRAB, LASSO, BIND, ANCHOR, WEB, SEW -> Trick.PULL;
            case LUNGE, DASH, AIR_DASH, RAM, DANCE, UPPERCUT, HUNT -> Trick.LUNGE;
            case FEAR, GLOOM, DECOY -> Trick.FLASH;
            case HARDEN, MIRROR, WILL -> Trick.GUARD;
            case POUNCE, SHADE_LEAP -> Trick.LEAP;
            case WHIRL, REAP, ROT, BARRAGE, CLAW -> Trick.CUT;
            default -> Trick.FURROW;
        };
    }

    private void base(RegistryEntry<EntityAttribute> a, double v) {
        EntityAttributeInstance i = getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(FROM, 0);
        b.add(LOOK, 101);
        b.add(WINDUP, 0);
        b.add(MOOD, 0);
        b.add(SHARD, ItemStack.EMPTY);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    // ---- Вигляд ----

    public int from() {
        return dataTracker.get(FROM);
    }

    public int scars() {
        return dataTracker.get(LOOK) % 10;
    }

    public int cut() {
        return dataTracker.get(LOOK) / 10 % 10;
    }

    public int rank() {
        return dataTracker.get(LOOK) / 100;
    }

    public ItemStack shard() {
        return dataTracker.get(SHARD);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int left, int mood) {
        dataTracker.set(WINDUP, left);
        dataTracker.set(MOOD, mood);
    }

    public int mood() {
        return dataTracker.get(MOOD);
    }

    /** Для бестіарію й перевірки: постать без бою. */
    public void dress(int from, int scars, int cut, int rank, ItemStack shard) {
        dataTracker.set(FROM, from);
        dataTracker.set(LOOK, scars + 10 * cut + 100 * rank);
        dataTracker.set(SHARD, shard);
    }

    public boolean gasps() {
        return mind.spent();
    }

    public String plot() {
        return trick + " warn " + windup() + " mood " + mood() + " rest " + rest + " dazed " + dazed + " plan " + plan + " busy " + busy + " flees " + flees + " taught " + taught;
    }

    public void wish(String name) {
        plan.clear();
        winded = false;
        intro = 0;
        wish = Trick.valueOf(name);
        rest = Math.min(rest, 3);
    }

    public static List<String> tricks() {
        List<String> all = new ArrayList<>();
        for (Trick t : Trick.values()) all.add(t.name());
        return all;
    }

    public void ready() {
        intro = 0;
    }

    // ---- Розум ----

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        bar.setPercent(getHealth() / getMaxHealth());
        if (prey == null || prey.isDisconnected() || prey.getWorld() != w || lost > 20 * 30 || age > 20 * 60 * 8) {
            leave();
            return;
        }
        if (w.getDimension().hasSkyLight() && w.isDay() && age > 600 && w.isSkyVisible(getBlockPos().up()) && squaredDistanceTo(prey) > 64 && flees < 0) {
            speak("feud_dawn");
            leave();
            return;
        }
        mind.tick();
        ServerPlayerEntity p = busy > 0 || windup() > 0 || !plan.isEmpty() ? near() : Wits.pick(this, 48, q -> q == prey ? -1 : 0);
        lost = p == null ? lost + 1 : 0;
        if (flees >= 0) {
            flee(w);
            return;
        }
        if (p == null) {
            getNavigation().stop();
            dataTracker.set(WINDUP, 0);
            return;
        }
        setTarget(p);
        setAttacking(true);
        getLookControl().lookAt(p, 50, 50);
        if (intro > 0) {
            getNavigation().stop();
            face(p);
            if (intro == 30) {
                ShadowLogic.act(this, Act.MARK);
                speak(foe.won() ? foe.rank() > 1 ? "feud_hello_won" : "feud_hello_killed" : foe.rank() >= Feud.TOP ? "feud_hello_last" : foe.rank() > 1 ? "feud_hello_again" : "feud_hello");
            }
            intro--;
            return;
        }
        watch(p);
        if (sunk > 0) {
            under(w, p);
            return;
        }
        if (dazed > 0) {
            dazed--;
            getNavigation().stop();
            return;
        }
        if (busy > 0) {
            busy--;
            rush(w);
            return;
        }
        if (guard > 0 && --guard == 0 && mood() == GUARDS) mood(FIGHTS);
        double far = distanceTo(p);
        int warn = windup();
        if (warn > 0) {
            getNavigation().stop();
            if (warn > 3) face(p);
            dataTracker.set(WINDUP, --warn);
            if (warn == 3) pose(shown);
            if (warn > 0) return;
            mind.next();
            strike(w, p);
            mind.learns();
            return;
        }
        if (rest > 0) rest--;
        if (!plan.isEmpty()) {
            getNavigation().stop();
            face(p);
            if (rest > 6) rest = 6;
            if (rest > 0) return;
            Trick n = plan.poll();
            if (far < n.near - 0.5 || far > n.far + 1.5) n = far > 9 ? Trick.CROSS : far > 3.6 ? Trick.LUNGE : Trick.CUT;
            begin(n, p, 0.72f);
            run++;
            return;
        }
        if (winded) {
            winded = false;
            run = 0;
            mind.tires(Wits.BREATH);
            dazed = 30;
            rest = Math.max(rest, 16);
            ShadowLogic.sound(this, SoundEvents.ENTITY_PLAYER_BREATH, 0.6f);
            return;
        }
        if (rest > 4 && Wits.level(this) > 0 && Wits.eats(p) && far > 2.6 && far < 9 && canSee(p)) {
            Wits.notes(p, "eat");
            begin(Trick.LUNGE, p, 0.9f);
            return;
        }
        if (rest <= 0 && canSee(p) && Math.abs(p.getY() - getY()) < 4) {
            Trick next = pick(far);
            if (next != null) {
                if (wish != null) {
                    wish = null;
                    begin(next, p, 1);
                    return;
                }
                float eager = Wits.eager(this, 0.06f * foe.rank());
                if (random.nextFloat() < eager) {
                    int n = 2 + random.nextInt(1 + Math.min(2, foe.rank() / 2));
                    mind.opens(n);
                    for (int i = 1; i < n; i++) plan.add(pick(i % 2 == 0 ? far : 3));
                    plan.removeIf(java.util.Objects::isNull);
                    winded = true;
                    run = 0;
                }
                begin(next, p, 1);
                return;
            }
        }
        move(p, far);
    }

    private ServerPlayerEntity near() {
        return getTarget() instanceof ServerPlayerEntity p && p.isAlive() && p.getWorld() == getWorld() && !p.isSpectator() && !p.isCreative() ? p : Wits.pick(this, 48, q -> 0);
    }

    /** Кружляє, доки перепочиває, і заходить збоку; коли в нього ціляться, йде зиґзаґом. */
    private void move(ServerPlayerEntity p, double far) {
        if (age % 5 != 0) return;
        Vec3d in = p.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (in.lengthSquared() < 0.01) return;
        in = in.normalize();
        if (random.nextInt(14) == 0 || horizontalCollision) circling = -circling;
        Vec3d side = new Vec3d(-in.z, 0, in.x).multiply(circling);
        if (rest > 6 && far < 7) {
            Vec3d to = getPos().add(side.multiply(2.6)).add(in.multiply(far > 4.6 ? 1.2 : far < 3.2 ? -1.6 : 0));
            if (getNavigation().startMovingTo(to.x, to.y, to.z, 0.85)) return;
            circling = -circling;
        }
        if (far < 2.4) {
            getNavigation().stop();
            return;
        }
        boolean aimed = Sense.aimed(this, p);
        Vec3d to = aimed && far > 5 ? getPos().add(in.multiply(3.5)).add(side.multiply((age / 12) % 2 == 0 ? 3 : -3)) : p.getPos();
        if (!getNavigation().startMovingTo(to.x, to.y, to.z, aimed ? 1.45 : 1.15)) getNavigation().startMovingTo(p, 1.15);
    }

    private Trick pick(double far) {
        if (wish != null) return wish;
        List<Trick> can = new ArrayList<>();
        for (Trick t : BASE[MathHelper.clamp(foe.cut(), 0, 3)]) can.add(t);
        can.add(OWN[MathHelper.clamp(foe.from(), 0, 5)]);
        can.addAll(taught);
        can.removeIf(t -> far < t.near || far > t.far || t == trick && random.nextInt(3) != 0 || t == Trick.GUARD && guard > 0);
        return can.isEmpty() ? null : Sense.taste(mind, can, random);
    }

    private void begin(Trick t, ServerPlayerEntity p, float part) {
        trick = t;
        mind.eyes(p);
        mind.tries(t);
        shown = t.pose;
        int i = taught.indexOf(t);
        if (i >= 0 && random.nextInt(3) != 0) {
            shown = looks.get(i);
            if (!told) {
                told = true;
                ShadowLogic.say(prey, "feud_yours", foe.called(), Text.translatable("skill.shadowself." + shown.id()));
            }
        }
        if (mood() == GUARDS) mood(FIGHTS);
        dataTracker.set(WINDUP, Math.max(7, Math.round(t.warn * part * (foe.rank() > 3 ? 0.9f : 1))));
        getNavigation().stop();
        ShadowLogic.sound(this, ModSounds.CHARGE, 1.1f);
    }

    private void mood(int m) {
        if (mood() != m) dataTracker.set(MOOD, m);
    }

    void face(LivingEntity t) {
        Vec3d to = t.getPos().subtract(getPos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void pose(Skill pose) {
        Net.Cast cast = new Net.Cast(getId(), pose.ordinal());
        for (ServerPlayerEntity q : PlayerLookup.tracking(this)) ServerPlayNetworking.send(q, cast);
        ShadowLogic.sound(this, ModSounds.SWING, 0.75f);
    }

    private float power() {
        return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * (run > 0 ? 0.8f : 1);
    }

    private void hit(LivingEntity t, float part, double knock) {
        if (t.damage(getDamageSources().mobAttack(this), power() * part)) t.takeKnockback(knock, getX() - t.getX(), getZ() - t.getZ());
    }

    private void sweep(double r, double dot, float part, double knock) {
        Vec3d look = Vec3d.fromPolar(0, getYaw());
        for (ServerPlayerEntity q : Blows.prey((ServerWorld) getWorld(), getPos(), r + 0.6)) {
            Vec3d to = q.getPos().subtract(getPos()).multiply(1, 0, 1);
            if (to.length() > r || Math.abs(q.getY() - getY()) > 2.6 || to.lengthSquared() > 0.4 && to.normalize().dotProduct(look) < dot) continue;
            hit(q, part, knock);
        }
    }

    private void strike(ServerWorld w, ServerPlayerEntity p) {
        rest = Wits.rest(this, trick.rest + random.nextInt(10));
        Vec3d look = Vec3d.fromPolar(0, getYaw());
        switch (trick) {
            case CUT -> {
                sweep(3.4, 0.05, 1, 0.4);
                go(look.multiply(0.24));
            }
            case CROSS -> Blows.crescent(this, getPos().add(look), getYaw(), 1.6f, 17, 0, e -> hit(e, 0.85f, 0.4));
            case LUNGE -> {
                course = mind.aim(p, 5).subtract(getPos()).multiply(1, 0, 1).normalize();
                busy = 8;
                touched.clear();
                ShadowLogic.act(this, Act.HIT_DASH);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1, 0, 11));
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.1f);
            }
            case SLAM -> {
                sweep(3, 0.1, 1.15f, 0.3);
                Blows.quake(this, getPos().add(look.multiply(1.4)), 5.6f, 13, 0, e -> hit(e, 0.8f, 0.6));
            }
            case THROW -> {
                int n = 1 + foe.rank() / 2;
                for (int i = 0; i < n; i++) {
                    int k = i;
                    ShadowTasks.run(t -> {
                        if (!isAlive() || p.getWorld() != getWorld()) return false;
                        if (t < 1 + k * 5) return true;
                        if (k > 0) pose(shown);
                        ShadowBolt b = new ShadowBolt(this, w, power() * 0.62f, 0);
                        Vec3d to = mind.aim(p, 6).add(0, 1, 0).subtract(b.getPos());
                        b.setVelocity(to.normalize().multiply(1.45));
                        w.spawnEntity(b);
                        ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.7f);
                        return false;
                    });
                }
            }
            case FURROW -> Blows.furrow(this, getPos(), getYaw(), 8, 1.35, 1.1f, 0, new HashSet<>(), e -> hit(e, 0.9f, 0.4));
            case PULL -> {
                Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                if (to.length() < 14 && to.normalize().dotProduct(look) > 0.9 && canSee(p)) {
                    hit(p, 0.35f, 0);
                    Vec3d in = to.normalize().multiply(-Math.min(1.7, 0.16 * to.length() + 0.2));
                    p.setVelocity(in.x, 0.28, in.z);
                    p.velocityModified = true;
                    ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, p, 1.2f, 0, 12));
                    if (plan.isEmpty()) {
                        plan.add(Trick.CUT);
                        winded = true;
                    }
                    rest = 5;
                }
                ShadowLogic.sound(this, ModSounds.HOOK, 0.8f);
            }
            case LEAP -> {
                Vec3d to = mind.aim(p, 10).subtract(getPos()).multiply(1, 0, 1);
                double k = Math.min(1.1, to.length() * 0.115);
                to = to.normalize();
                setVelocity(to.x * k, 0.52, to.z * k);
                velocityModified = true;
                busy = 26;
                course = null;
                ShadowLogic.act(this, Act.HIT_JUMP);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.3f, 0, 18));
                ShadowLogic.sound(this, SoundEvents.ENTITY_WOLF_GROWL, 0.6f);
            }
            case STONE -> Blows.lump(this, Skills.ground(w, mind.aim(p, 16)), 2.3f, 0, e -> hit(e, 1, 0.7));
            case FLASH -> { // відвернешся вчасно, і спалах минеться
                Vec3d eye = getEyePos();
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.4, 0), 4.5f, 0, 16));
                ShadowLogic.sound(this, ModSounds.BURST, 1.5f);
                for (ServerPlayerEntity q : Blows.prey(w, getPos(), 11)) {
                    if (!q.canSee(this) || eye.subtract(q.getEyePos()).normalize().dotProduct(q.getRotationVec(1)) < 0.35) continue;
                    q.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 46, 0, false, false));
                    ShadowLogic.say(q, "feud_flash");
                }
                if (plan.isEmpty()) {
                    plan.add(Trick.SINK);
                    winded = true;
                }
            }
            case SINK -> {
                Vec3d behind = p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180 + random.nextInt(70) - 35).multiply(2.1));
                out = Skills.ground(w, behind);
                if (Math.abs(out.y - p.getY()) > 2.5 || !w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(out).contract(0.05))) {
                    out = null;
                    rest = 4;
                    return;
                }
                sunk = 15;
                setInvisible(true);
                mood(SUNK);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.3f, 0, 20));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, out, 1.3f, 0, 28)); // калюжа видає місце
                ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.8f);
            }
            case GUARD -> {
                guard = 42 + 4 * foe.rank();
                mood(GUARDS);
                rest = guard - 8;
                ShadowLogic.sound(this, SoundEvents.ITEM_SHIELD_BLOCK, 0.6f);
            }
        }
    }

    private void go(Vec3d v) {
        setVelocity(v.x, getVelocity().y, v.z);
        velocityModified = true;
    }

    /** Прийом триває: випад чи політ. */
    private void rush(ServerWorld w) {
        getNavigation().stop();
        if (course == null) { // летить; упав - і б'є довкола
            if (busy > 22 || !isOnGround() && busy > 0) return;
            busy = 0;
            sweep(2.9, -1, 1.1f, 0.7);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 2.9f, 0, 11));
            ShadowLogic.sound(this, ModSounds.SLAM, 1.2f);
            return;
        }
        go(course.multiply(busy > 3 ? 0.72 : 0.3));
        for (ServerPlayerEntity q : Blows.prey(w, getPos(), 2)) if (touched.add(q) && Math.abs(q.getY() - getY()) < 2) hit(q, 1.05f, 0.7);
        if (horizontalCollision) busy = 0;
    }

    private void under(ServerWorld w, ServerPlayerEntity p) {
        getNavigation().stop();
        setVelocity(0, Math.min(0, getVelocity().y), 0);
        if (--sunk > 0) return;
        if (out != null) refreshPositionAndAngles(out.x, out.y, out.z, getYaw(), 0);
        setInvisible(false);
        mood(FIGHTS);
        face(p);
        ShadowLogic.puff(this, 14);
        ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.9f);
        begin(Trick.CUT, p, 0.75f);
    }

    /** Дивиться, що ти робиш: наступного разу це вмітиме й він. */
    private void watch(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (p == prey && d.lastSkill != null && getWorld().getTime() - d.lastSkillAt < 20) seen.add(d.lastSkill.name());
    }

    // ---- Втеча ----

    private void flee(ServerWorld w) {
        flees++;
        mood(FLEES);
        dataTracker.set(WINDUP, 0);
        if (flees % 7 == 0) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 0.55f, 0, 90)); // кривавий слід веде просто до нього
        if (flees % 8 == 1 || getNavigation().isIdle()) {
            Vec3d away = getPos().subtract(prey.getPos()).multiply(1, 0, 1);
            away = away.lengthSquared() < 0.1 ? Vec3d.fromPolar(0, getYaw()) : away.normalize();
            for (int i = 0; i < 7; i++) {
                Vec3d to = getPos().add(away.rotateY((i % 2 == 0 ? 1 : -1) * 0.35f * ((i + 1) / 2)).multiply(9));
                Vec3d at = Skills.ground(w, to.add(0, 1.5, 0));
                if (getNavigation().startMovingTo(at.x, at.y, at.z, 1.5)) break;
            }
        }
        if (flees < 110 && (flees < 60 || distanceTo(prey) < 22)) return;
        speak("feud_gone");
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.8f, 0, 50));
        ShadowLogic.puff(this, 18);
        dropStack(new ItemStack(Feud.OATH), 0.4f);
        Feud.escaped(prey, this);
        ShadowLogic.say(prey, "feud_fled", foe.called());
        discard();
    }

    /** Переміг: стоїть над тобою, каже своє й іде. */
    void triumph(ServerPlayerEntity p) {
        if (p != prey) return; // чужий його не цікавить
        ShadowLogic.speak(p, "feud_kill", Feud.HUE);
        Feud.triumphed(p, this);
        ShadowLogic.puff(this, 16);
        discard();
    }

    void leave() {
        if (prey != null && foe != null) Feud.left(prey, this);
        ShadowLogic.puff(this, 14);
        discard();
    }

    private void speak(String key) {
        for (ServerPlayerEntity q : Wits.party(this, 40)) ShadowLogic.speak(q, key, Feud.HUE);
    }

    // ---- Удари по ньому ----

    /** Чи це те саме, чим його вже ранили. */
    private boolean knows(ServerPlayerEntity p, DamageSource source) {
        if (Mastery.now != null) {
            Skill s = ShadowData.get(p).lastSkill;
            return s != null && foe.learned().contains(s.name());
        }
        ItemStack held = p.getMainHandStack();
        return held.isOf(foe.shard().getItem());
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || foe == null || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (sunk > 0) return false;
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            boolean open = windup() > 0 || busy > 0 || dazed > 0 || mind.spent() || flees >= 0 || timeUntilRegen > 10;
            Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
            boolean front = to.lengthSquared() < 0.05 || to.normalize().dotProduct(Vec3d.fromPolar(0, bodyYaw)) > 0;
            if (mood() == GUARDS && front && source.getSource() == p) { // стоїть у глухому захисті: обійди або зачекай
                spark(p, to);
                if (++taken >= 3) {
                    taken = 0;
                    guard = 0;
                    mood(FIGHTS);
                    begin(Trick.CUT, p, 0.7f);
                }
                return false;
            }
            if (!open && front && knows(p, source) && parried <= 0 && random.nextFloat() < 0.38f + 0.07f * foe.rank()) {
                parried = 34;
                if (!knows) {
                    knows = true;
                    ShadowLogic.say(p, Mastery.now != null ? "feud_knows_skill" : "feud_knows", foe.called());
                }
                if (source.getSource() instanceof ProjectileEntity || Mastery.now != null) { // від стріли й навички не затулиться, зате відскочить
                    Vec3d in = to.normalize();
                    double k = random.nextBoolean() ? 0.6 : -0.6;
                    setVelocity(-in.z * k, 0.24, in.x * k);
                    velocityModified = true;
                    ShadowLogic.act(this, k > 0 ? Act.DASH_LEFT : Act.DASH_RIGHT);
                    ShadowLogic.sound(this, ModSounds.WHOOSH, 1.4f);
                } else {
                    face(p);
                    spark(p, to);
                    p.takeKnockback(0.45, getX() - p.getX(), getZ() - p.getZ());
                    p.velocityModified = true;
                    if (foe.rank() > 1) begin(Trick.CUT, p, 0.66f);
                }
                return false;
            }
        }
        amount = mind.hurts(amount);
        float was = getHealth();
        if (!super.damage(source, amount)) return false;
        float took = was - getHealth();
        if (source.getAttacker() instanceof ServerPlayerEntity p && p == prey) {
            hurts[Mastery.now != null ? Feud.SKILL : Feud.cut(p.getMainHandStack())] += took;
            if (Mastery.now == null && !p.getMainHandStack().isEmpty()) by.merge(p.getMainHandStack().getItem(), took, Float::sum);
            if (flees > 0) { // наздогнали: більше не побіжить
                still += Math.max(1, Math.round(took));
                if (still > getMaxHealth() * 0.05f && getHealth() > 0) {
                    flees = -1;
                    ran = true;
                    getNavigation().stop();
                    mood(FIGHTS);
                    dazed = 20;
                    speak("feud_caught");
                }
            }
        }
        if (!ran && flees < 0 && foe.rank() < Feud.TOP && isAlive() && getHealth() < getMaxHealth() * 0.26f) {
            learn();
            flees = 0;
            still = 0;
            plan.clear();
            mind.breaks();
            winded = false;
            busy = dazed = 0;
            speak("feud_runs");
            ShadowLogic.say(prey, "feud_chase");
        }
        return true;
    }

    /** Чим його ранили цього разу: такою й буде нова рана. */
    private void learn() {
        int best = 0;
        for (int i = 1; i < 4; i++) if (hurts[i] > hurts[best]) best = i;
        cut = best;
        float most = 0;
        for (var e : by.entrySet()) if (e.getValue() > most) {
            most = e.getValue();
            marked = new ItemStack(e.getKey());
        }
    }

    private void spark(ServerPlayerEntity p, Vec3d to) {
        Vec3d f = to.lengthSquared() < 0.05 ? Vec3d.fromPolar(0, bodyYaw) : to.normalize();
        ShadowLogic.fx(this, new Net.Fx(Net.FX_PARRY, 0, getX() + f.x * 0.8, getEyeY() - 0.25, getZ() + f.z * 0.8, bodyYaw, 0, 10));
        ShadowLogic.act(this, Act.PARRY);
        ShadowLogic.sound(this, ModSounds.PARRY, 0.85f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient && parried > 0) parried--;
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
        if (foe == null || prey == null || !(getWorld() instanceof ServerWorld)) return;
        int n = foe.rank();
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + 2 * n));
        dropStack(new ItemStack(ModItems.DARK_MATTER, (n + 1) / 2));
        if (n > 2) dropStack(new ItemStack(ModItems.CORE, n - 2));
        if (!foe.taken().isEmpty()) dropStack(foe.taken().copy());
        for (ServerPlayerEntity q : Wits.party(this, 40)) {
            ShadowLogic.speak(q, n >= Feud.TOP ? "feud_dies_last" : "feud_dies", Feud.HUE);
            ShadowLogic.task(q, "feud", q == prey ? 0.12f + 0.05f * n : 0.08f);
        }
        ShadowLogic.say(prey, foe.taken().isEmpty() ? "feud_over" : "feud_over_back", foe.called());
        Path.done(prey, Path.FEUD);
        if (n >= Feud.TOP) Path.done(prey, Path.FEUD_LAST);
        Feud.slain(prey);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if (!isAiDisabled()) bar.addPlayer(player);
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
