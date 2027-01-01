package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Підлідник. Пливе під замерзлим озером, і крізь кригу видно лише велику тінь. Чує кроки. Б'є знизу, і лід тріскає колом.
 * Схибить - застрягне в кризі головою нагору: отоді його й бити. А клює він, як усі: на вудку в ополонці.
 */
public class Rime extends HostileEntity {
    /** Кружляє; тріщить під тобою; вилітає; лежить, застрягши; сповзає назад; вирізає коло; ріже плавцем; стрибає дугою; плює скалками; тягне під лід; іде на поплавець; витягнутий на кригу; пливе геть. */
    public static final int PROWL = 0, CRACK = 1, BREACH = 2, STUCK = 3, SINK = 4, ISLE = 5, SAW = 6, ARCH = 7, SPIT = 8, DRAG = 9, BAIT = 10, HAULED = 11, GONE = 12;
    /** Прийоми, з яких складаються зв'язки: удар знизу, крижина, плавець, дуга, скалки, троє тріщин, з яких справжня одна. */
    public static final int HIT = 0, FLOE = 1, FIN = 2, LEAP = 3, SHARDS = 4, FEINT = 5;
    /** Що саме тріщить: те саме число, що й у client/Frost. */
    public static final int SPOT = 0, LINE = 1, BREAK = 2, LIGHT = 3, FALSE = 4, LOOP = 5, KNOCK = 6;
    public static final double LONG = 7.4, FLOE_R = 3.3;
    public static final int HUE = 0xA9E6FF;
    private static final int[][] COMBOS = {{HIT, HIT}, {FIN, HIT}, {LEAP, FIN}, {SHARDS, LEAP}, {HIT, LEAP, HIT}, {FIN, FIN, FLOE}, {FEINT, LEAP}};
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Rime.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    /** Ополонка в кишені: постав під ворога, і з неї вдарить він. */
    public static final Item HOLE = Registry.register(Registries.ITEM, ShadowSelf.id("pocket_hole"), new Pocket(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));

    /** Де щойно була голова, свіжі точки спочатку: тіло йде тією самою дорогою. Свій слід веде і сервер, і екран. */
    public final List<Vec3d> trail = new ArrayList<>();
    private final List<EelLink> links = new ArrayList<>();
    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.rime"), BossBar.Color.BLUE, BossBar.Style.PROGRESS);
    private final Wits.Mind mind = new Wits.Mind(this);
    private final Deque<Integer> plan = new ArrayDeque<>();
    private final Set<UUID> fought = new HashSet<>();
    private final Set<String> told = new HashSet<>();
    private final Set<LivingEntity> touched = new HashSet<>();
    private final BlockPos.Mutable b = new BlockPos.Mutable();
    private double sea, pace = 0.15, reach;
    private float yaw, pitch;
    private int inState, rest = 150, trick = -1, warn, quiet, bored, turn = 1, idle, sub, lie, hold, rattle;
    private boolean winded, landed, big;
    private Vec3d spot = Vec3d.ZERO, from = Vec3d.ZERO, course = new Vec3d(0, 0, 1), heard;
    private ServerPlayerEntity prey, held, angler;
    private FishingBobberEntity hook;
    /** Чий він, коли вистрибує з кишенькової ополонки. */
    private ServerPlayerEntity master;
    private float harm;

    public Rime(EntityType<? extends Rime> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        noClip = true;
        ignoreCameraFrustum = true;
        experiencePoints = 40;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 90).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("rime_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
        Ice.init();
    }

    /** sea - висота поверхні, по якій ходять. */
    public static Rime create(ServerWorld w, Vec3d at, double sea, int level) {
        Rime r = new Rime(ModEntities.RIME, w);
        r.sea = sea;
        r.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(62 + level * 3);
        r.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + level * 0.14);
        r.setHealth(r.getMaxHealth());
        Rules.harden(r, w);
        r.yaw = w.random.nextInt(360);
        r.refreshPositionAndAngles(at.x, at.y, at.z, r.yaw, 0);
        w.spawnEntity(r);
        return r;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder t) {
        super.initDataTracker(t);
        t.add(STATE, 0);
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        inState = 0;
        landed = false;
        touched.clear();
        dataTracker.set(STATE, s);
    }

    /** Голова над кригою: лише тоді його й дістанеш. */
    public boolean exposed() {
        int s = state();
        return s == BREACH || s == STUCK || s == SPIT || s == ARCH || s == HAULED || s == DRAG || s == SINK && getY() > sea - 1;
    }

    public String plot() {
        return "state " + state() + " t" + inState + " trick " + trick + " rest " + rest + " quiet " + quiet + " hp " + Math.round(getHealth()) + " y " + Math.round((getY() - sea) * 10) / 10f + " landed " + landed + " plan " + plan + " held " + (held != null);
    }

    public int trick() {
        return trick;
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 40 != 13) return;
        ServerWorld w = p.getServerWorld();
        if (!p.isOnGround() || !Ice.under(w, p.getPos())) {
            d.onIce = Math.max(0, d.onIce - 1);
            return;
        }
        if (++d.onIce < 4 || Wonder.off || d.level < 6 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || p.getAttachedOrElse(last, -9L) + 3 > day || !Wonder.may(p) || p.getRandom().nextInt(5) != 0) return;
        if (Ice.cover(w, p.getPos(), 11) < 0.55f || !w.getEntitiesByClass(Rime.class, p.getBoundingBox().expand(80), Entity::isAlive).isEmpty()) return;
        Vec3d at = place(w, p.getPos(), 13);
        if (at == null) return;
        p.setAttached(last, day);
        create(w, at, p.getY(), d.level);
    }

    /** Глибока вода під кригою десь на такій відстані. */
    public static Vec3d place(ServerWorld w, Vec3d near, double far) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int i = 0; i < 40; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, r = far * (1 - 0.015 * i) + w.random.nextDouble() * 3, x = near.x + Math.cos(a) * r, z = near.z + Math.sin(a) * r, lid = Ice.lid(w, b, x, z, near.y);
            if (!Double.isNaN(lid) && Ice.deep(w, b, x, z, lid) >= 2) return new Vec3d(x, lid - 1.1, z);
        }
        return null;
    }

    // ---- Слід ----

    public Vec3d body(double s) {
        Vec3d a = getPos();
        for (Vec3d p : trail) {
            double d = a.distanceTo(p);
            if (d >= s && d > 1e-6) return a.lerp(p, s / d);
            s -= d;
            a = p;
        }
        return a.subtract(Vec3d.fromPolar(getPitch(), getYaw()).multiply(s));
    }

    /** Відповзає назад: шлях перед головою зникає. */
    private void trim(Vec3d a, double s) {
        while (!trail.isEmpty()) {
            double d = a.distanceTo(trail.get(0));
            if (d > s) break;
            s -= d;
            a = trail.remove(0);
        }
    }

    private void keep() {
        Vec3d was = new Vec3d(prevX, prevY, prevZ);
        if (getWorld().isClient && state() == SINK && !trail.isEmpty()) {
            Vec3d go = getPos().subtract(was), back = body(1).subtract(was);
            if (go.dotProduct(back) > 0) {
                trim(was, go.length());
                return;
            }
        }
        if (trail.isEmpty() || trail.get(0).squaredDistanceTo(was) > 1e-5) trail.add(0, was);
        double sum = 0;
        for (int i = 1; i < trail.size(); i++) {
            sum += trail.get(i).distanceTo(trail.get(i - 1));
            if (sum > LONG + 4 || i > 200) {
                trail.subList(i, trail.size()).clear();
                break;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        keep();
        if (getWorld().isClient) {
            lean();
            return;
        }
        if (isRemoved() || !isAlive()) {
            links.forEach(Entity::discard);
            links.clear();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        setVelocity(Vec3d.ZERO);
        inState++;
        if (master != null) {
            pocket(w);
            return;
        }
        if (isAiDisabled()) return;
        if (links.isEmpty() && age > 2) for (int i = 0; i < 4; i++) {
            EelLink k = new EelLink(ModEntities.EEL_LINK, w).of(this, this::body, 1.6 + i * 1.5);
            k.refreshPositionAndAngles(getX(), getY(), getZ(), 0, 0);
            w.spawnEntity(k);
            links.add(k);
        }
        think(w);
    }

    // ---- Плавання ----

    private boolean swims(double x, double z) {
        double lid = Ice.lid(getWorld(), b, x, z, sea);
        return !Double.isNaN(lid) && Ice.deep(getWorld(), b, x, z, lid) >= 1;
    }

    private boolean swims(float way, double far) {
        Vec3d f = Vec3d.fromPolar(0, way);
        for (double d = 1.2; d <= far; d += 1.1) if (!swims(getX() + f.x * d, getZ() + f.z * d)) return false;
        return true;
    }

    /** На якій висоті пливти тут: на under нижче від криги, але не крізь дно. */
    private double hang(double x, double z, double under) {
        double lid = Ice.lid(getWorld(), b, x, z, sea);
        if (Double.isNaN(lid)) return getY();
        int deep = Ice.deep(getWorld(), b, x, z, lid);
        return lid - Math.min(under, Math.max(0.5, deep - 0.55));
    }

    private void swim(Vec3d to, double top, float agile, double under) {
        Vec3d go = to.subtract(getPos());
        float want = go.horizontalLengthSquared() < 0.05 ? yaw : Fauna.bearing(go.x, go.z);
        if (!swims(want, 3.6)) for (int i = 1; i <= 12; i++) { // берег: шукає, куди повернути
            float a = want + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 28 * turn;
            if (!swims(a, 3)) continue;
            want = a;
            agile *= 1.6f;
            break;
        }
        yaw += MathHelper.clamp(MathHelper.wrapDegrees(want - yaw), -agile, agile);
        pace += (top - pace) * 0.14;
        float wave = 9 * MathHelper.sin(age * 0.2f) * (float) Math.min(1, pace * 3);
        Vec3d f = Vec3d.fromPolar(0, yaw + wave);
        double x = getX() + f.x * pace, z = getZ() + f.z * pace, y = getY() + MathHelper.clamp(hang(x, z, under) - getY(), -0.26, 0.26);
        put(new Vec3d(x, y, z), yaw + wave * 0.5f, 0);
    }

    private void put(Vec3d at, float yaw, float pitch) {
        setPosition(at);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        setPitch(pitch);
        this.pitch = pitch;
    }

    /** Рівно за left тіків має бути там. */
    private void glide(Vec3d to, int left) {
        Vec3d go = to.subtract(getPos()), step = go.multiply(1.0 / Math.max(1, left));
        if (step.length() > 1.5) step = step.normalize().multiply(1.5);
        if (go.horizontalLengthSquared() > 0.3) yaw += MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(go.x, go.z) - yaw), -24, 24);
        put(getPos().add(step), yaw, 0);
    }

    private Vec3d surface(Vec3d at) {
        double y = Ice.top(getWorld(), b, at.x, at.z, sea);
        return new Vec3d(at.x, Double.isNaN(y) ? sea : y, at.z);
    }

    void crack(int kind, Vec3d at, double r, float way, int ticks) {
        Net.Crack m = new Net.Crack(kind, at.x, at.y, at.z, (float) r, way, ticks, random.nextInt(9999));
        for (ServerPlayerEntity p : PlayerLookup.around((ServerWorld) getWorld(), at, 72)) if (ServerPlayNetworking.canSend(p, Net.Crack.ID)) ServerPlayNetworking.send(p, m);
    }

    private void sound(Vec3d at, SoundEvent s, float loud, float pitch) {
        getWorld().playSound(null, at.x, at.y, at.z, s, SoundCategory.HOSTILE, loud, pitch * (0.95f + 0.1f * random.nextFloat()));
    }

    /** Крига справді ламається, летять скалки, і чути це далеко. */
    private void bursts(ServerWorld w, Vec3d at, double r) {
        Ice.shatter(w, at, r, 20 * 15);
        crack(BREAK, at, r, yaw, 26);
        sound(at, SoundEvents.BLOCK_GLASS_BREAK, 1.6f, 0.55f);
        sound(at, ModSounds.SLAM, 1.1f, 0.8f);
        sound(at, SoundEvents.ENTITY_GENERIC_SPLASH, 1.1f, 0.6f);
    }

    private void tell(ServerPlayerEntity p, String key) {
        if (told.add(p.getUuidAsString() + key)) ShadowLogic.say(p, key);
    }

    private void tellAll(String key) {
        for (ServerPlayerEntity p : Wits.party(this, 30)) tell(p, key);
    }

    // ---- Розум ----

    /** До нього дотягнеться хіба що той, хто над водою. */
    private boolean over(ServerPlayerEntity p) {
        return p.getWorld() == getWorld() && p.getY() > sea - 7 && p.getY() < sea + 5 && swims(p.getX(), p.getZ());
    }

    private void listens() {
        if (prey == null) return;
        boolean still = ShadowData.get(prey).drift.horizontalLength() < 0.05 || prey.isSneaking();
        quiet = still && !prey.isTouchingWater() ? quiet + 1 : 0;
        if (quiet < 16 || heard == null) heard = prey.getPos();
        if (quiet == 70) tell(prey, "rime_quiet");
    }

    /** Куди бити. Того, хто завмер, він не чує й тицяє навмання довкола. */
    private Vec3d aim(int ticks) {
        if (quiet > 26 && random.nextFloat() < (Wits.level(this) > 1 ? 0.5f : 0.75f)) {
            double a = random.nextDouble() * MathHelper.TAU, r = 3.1 + random.nextDouble() * 1.6;
            return heard.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
        Vec3d at = mind.aim(prey, ticks);
        return swims(at.x, at.z) ? at : prey.getPos();
    }

    private void think(ServerWorld w) {
        mind.tick();
        List<ServerPlayerEntity> all = Wits.party(this, 40);
        if (age % 10 == 0) {
            bar.setPercent(getHealth() / getMaxHealth());
            for (ServerPlayerEntity p : List.copyOf(bar.getPlayers())) if (p.squaredDistanceTo(this) > 46 * 46 || p.getWorld() != w) bar.removePlayer(p);
            for (ServerPlayerEntity p : all) {
                if (age > 120 || fought.contains(p.getUuid())) bar.addPlayer(p);
                if (age < 30 || p.squaredDistanceTo(this) > 24 * 24) continue;
                if (fought.add(p.getUuid())) {
                    ShadowLogic.say(p, "rime_near");
                    Lore.open(p, Lore.Page.RIME);
                    Lore.say(p, Lore.Line.RIME);
                }
            }
        }
        boolean free = state() == PROWL;
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || prey.squaredDistanceTo(this) > 44 * 44 || free && age % 60 == 0) {
            prey = Wits.pick(this, 40, q -> over(q) ? 0 : 6);
            heard = null;
        }
        listens();
        idle = prey == null || !over(prey) ? idle + 1 : 0;
        if (free && idle > 20 * 32) {
            tellAll("rime_gone");
            state(GONE);
        }
        switch (state()) {
            case PROWL -> prowl(w);
            case CRACK -> cracks(w);
            case BREACH -> breach(w);
            case STUCK -> stuck(w);
            case SINK -> sink(w);
            case ISLE -> isle(w);
            case SAW -> saw(w);
            case ARCH -> arch(w);
            case SPIT -> spit(w);
            case DRAG -> drag(w);
            case BAIT -> bait(w);
            case HAULED -> hauled(w);
            default -> {
                swim(getPos().add(Vec3d.fromPolar(0, yaw).multiply(9)), 0.4, 4, 3);
                if (inState > 110) discard();
            }
        }
    }

    public void wish(int t) {
        plan.clear();
        winded = false;
        drop();
        if (prey == null) prey = Wits.pick(this, 40, q -> 0);
        if (prey == null) return;
        if (heard == null) heard = prey.getPos();
        begin(t);
    }

    public void still(int ticks) {
        rest = ticks;
        plan.clear();
    }

    public void hush(int ticks) {
        quiet = ticks;
    }

    private int phase() {
        return getHealth() < getMaxHealth() * 0.35f ? 2 : getHealth() < getMaxHealth() * 0.7f ? 1 : 0;
    }

    /** Кружляє довкола того місця, де чув кроки, і час від часу пропливає просто під ногами. */
    private void prowl(ServerWorld w) {
        if (prey == null || heard == null) {
            swim(getPos().add(Vec3d.fromPolar(0, yaw + 40 * turn).multiply(6)), 0.16, 5, 1.1);
            return;
        }
        if (inState % 9 == 4 && lines(w)) return;
        double a = Math.atan2(getZ() - heard.z, getX() - heard.x) + 0.5 * turn, r = 6.2 + 2.2 * Math.sin(age * 0.021);
        boolean under = inState % 190 > 120; // просто під ногами
        Vec3d to = under ? heard.add(Vec3d.fromPolar(0, yaw).multiply(4)) : heard.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        swim(to, mind.spent() ? 0.1 : 0.2 + 0.05 * phase(), 7, mind.spent() ? 0.62 : 0.95);
        if (random.nextInt(900) == 0) turn = -turn;
        if (inState % 76 == 40 && getPos().squaredDistanceTo(heard) < 9 * 9) { // стукає знизу, слухає, чи хтось ворухнеться
            crack(KNOCK, surface(getPos()), 1.1, 0, 26);
            sound(getPos().add(0, 1, 0), SoundEvents.BLOCK_BASALT_HIT, 1.5f, 0.5f);
        }
        if (--rest > 0) return;
        for (ServerPlayerEntity p : Wits.party(this, 16)) if (p.isSubmergedInWater() || p.isTouchingWater() && p.getY() < sea - 0.35) { // хтось у воді: це вже його світ
            prey = p;
            heard = p.getPos();
            if (!canDrag(p)) continue;
            trick = DRAG + 10;
            state(DRAG);
            mind.tries(trick);
            return;
        }
        boolean shore = !over(prey);
        List<Integer> can = new ArrayList<>();
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        if (!shore) {
            can.add(HIT);
            if (floats(prey.getPos())) can.add(FLOE);
            if (far < 20) can.add(FIN);
            can.add(LEAP);
            if (phase() > 0 || Wits.many(this)) can.add(FEINT);
        }
        if (far < 20 && Wits.level(this) > 0 || shore) can.add(SHARDS);
        int first = Sense.taste(mind, can, random);
        if (!shore && random.nextFloat() < Wits.eager(this, 0.08f * phase())) {
            List<int[]> sets = new ArrayList<>();
            for (int[] c : COMBOS) if (c[0] == first && (c.length < 3 || phase() > 0 || Wits.level(this) > 1)) sets.add(c);
            if (!sets.isEmpty()) {
                int[] c = sets.get(random.nextInt(sets.size()));
                mind.opens(c.length);
                for (int i = 1; i < c.length; i++) plan.add(c[i]);
                winded = true;
            }
        }
        begin(first);
    }

    private void begin(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        trick = t;
        big = false;
        switch (t) {
            case FLOE -> {
                if (!floats(prey.getPos())) {
                    begin(HIT);
                    return;
                }
                spot = surface(prey.getPos());
                sub = 0;
                turn = random.nextBoolean() ? 1 : -1;
                state(ISLE);
                tellAll("rime_floe");
            }
            case FIN -> {
                sub = 0;
                state(SAW);
            }
            case LEAP -> {
                Vec3d to = surface(aim(30)), in = getPos().subtract(to).multiply(1, 0, 1);
                in = in.lengthSquared() < 0.2 ? Vec3d.fromPolar(0, yaw + 180) : in.normalize();
                from = null;
                for (int i = 0; i < 9 && from == null; i++) { // звідки вилетіти: там теж має бути вода
                    Vec3d a = to.add(in.rotateY((i + 1) / 2 * (i % 2 == 0 ? 0.7f : -0.7f)).multiply(6));
                    if (swims(a.x, a.z)) from = surface(a);
                }
                if (from == null) {
                    begin(HIT);
                    return;
                }
                spot = to;
                warn = 25;
                sub = 0;
                state(ARCH);
                crack(SPOT, from, 1.4, 0, warn);
                crack(SPOT, spot, 2.2, 0, warn + 16);
                sound(from, SoundEvents.BLOCK_GLASS_HIT, 1.5f, 0.5f);
            }
            case SHARDS -> {
                Vec3d in = getPos().subtract(prey.getPos()).multiply(1, 0, 1);
                in = in.lengthSquared() < 0.2 ? Vec3d.fromPolar(0, yaw) : in.normalize();
                spot = surface(getPos());
                for (int i = 0; i < 11; i++) {
                    Vec3d a = prey.getPos().add(in.rotateY((i + 1) / 2 * (i % 2 == 0 ? 0.5f : -0.5f)).multiply(7.5));
                    if (!swims(a.x, a.z)) continue;
                    spot = surface(a);
                    break;
                }
                sub = 0;
                state(SPIT);
                crack(SPOT, spot, 1.3, 0, 20);
            }
            default -> {
                warn = t == FEINT ? 32 : plan.isEmpty() && !winded ? 29 : 24;
                spot = surface(aim(warn - 6));
                reach = 2.5;
                state(CRACK);
                crack(SPOT, spot, reach, 0, warn);
                sound(spot, SoundEvents.BLOCK_GLASS_HIT, 1.6f, 0.5f);
                if (t == FEINT) {
                    Vec3d off = spot.subtract(prey.getPos()).multiply(1, 0, 1);
                    float a = random.nextFloat() * MathHelper.TAU;
                    for (int i = 0; i < 3; i++) {
                        Vec3d q = prey.getPos().add(off).add(Math.cos(a + i * 2.1) * 4.4, 0, Math.sin(a + i * 2.1) * 4.4);
                        if (swims(q.x, q.z)) crack(FALSE, surface(q), 2.3, 0, warn);
                    }
                    tellAll("rime_feint");
                }
            }
        }
    }

    /** Чи можна довкола вирізати коло: усюди під ним вода. */
    private boolean floats(Vec3d c) {
        for (int i = 0; i < 16; i++) {
            double a = i * MathHelper.TAU / 16;
            if (!swims(c.x + Math.cos(a) * FLOE_R, c.z + Math.sin(a) * FLOE_R)) return false;
        }
        return true;
    }

    /** Прийом скінчився: або наступний у зв'язці, або перепочинок. */
    private void calm() {
        mind.learns();
        mind.next();
        if (!plan.isEmpty() && prey != null && over(prey)) {
            int t = plan.poll();
            List<ServerPlayerEntity> all = Wits.party(this, 26);
            all.removeIf(p -> !over(p) || p == prey);
            if (!all.isEmpty()) {
                prey = all.get(random.nextInt(all.size()));
                heard = prey.getPos();
                quiet = 0;
            }
            begin(t);
            return;
        }
        plan.clear();
        winded = false;
        state(PROWL);
        rest = Wits.rest(this, 62 + random.nextInt(34) - 12 * phase());
    }

    // ---- Удар знизу ----

    private void cracks(ServerWorld w) {
        int left = warn - inState;
        glide(new Vec3d(spot.x, spot.y - 2.3, spot.z), Math.max(1, left));
        if (inState % 6 == 2) sound(spot, SoundEvents.BLOCK_GLASS_HIT, 1.1f + inState * 0.02f, 0.5f + inState * 0.02f);
        if (left > 0) return;
        Vec3d to = prey == null ? Vec3d.fromPolar(0, yaw) : prey.getPos().subtract(spot).multiply(1, 0, 1);
        course = to.lengthSquared() < 0.3 ? Vec3d.fromPolar(0, yaw) : to.normalize();
        rises();
    }

    private void rises() {
        state(BREACH);
        from = new Vec3d(spot.x, spot.y - 2.3, spot.z);
        yaw = Fauna.bearing(course.x, course.z);
    }

    /** Голова вилітає стовпом. Нікого не дістав - падає на кригу й застрягає. */
    private void breach(ServerWorld w) {
        int t = inState;
        if (t <= 7) {
            float k = t / 7f;
            k = 1 - (1 - k) * (1 - k);
            put(new Vec3d(spot.x, MathHelper.lerp(k, from.y, spot.y + (big ? 3.1 : 2.5)), spot.z), yaw, -88);
            if (t == 2) {
                bursts(w, spot, reach);
                sound(spot, SoundEvents.ENTITY_ELDER_GUARDIAN_HURT, 1.6f, 0.55f);
                if (!alreadyHit(w, spot, reach + 0.35, big ? 1.25f : 1.05f, 0.86)) landed = false;
            }
            return;
        }
        boolean more = landed || !plan.isEmpty();
        if (more) {
            if (t > 12) {
                state(SINK);
                from = spot;
            }
            return;
        }
        if (t <= 19) {
            float k = (t - 7) / 12f, e = k * k * (3 - 2 * k);
            double out = (reach + 1.5) * e;
            put(new Vec3d(spot.x + course.x * out, spot.y + MathHelper.lerp(k * k, 2.5, 0.34) + 0.5 * MathHelper.sin(k * MathHelper.PI), spot.z + course.z * out), yaw, MathHelper.lerp(e, -88, 12));
            return;
        }
        state(STUCK);
        lie = Math.round((winded ? 84 : 66) / (Wits.level(this) > 1 ? 1.25f : 1));
        mind.tires(lie);
        sound(getPos(), ModSounds.SLAM, 1, 1.1f);
        crack(KNOCK, surface(getPos()), 1.6, 0, 30);
        tellAll("rime_stuck");
    }

    /** Усі, кого накрило тріснуте коло, летять угору. */
    private boolean alreadyHit(ServerWorld w, Vec3d at, double r, float part, double up) {
        boolean any = false;
        for (ServerPlayerEntity p : Blows.prey(w, at, r + 4)) {
            Vec3d to = p.getPos().subtract(at);
            if (to.horizontalLength() > r || to.y > 2.2 || to.y < -3 || touched.contains(p)) continue;
            touched.add(p);
            if (!hit(p, part)) continue;
            any = true;
            Vec3d out = to.multiply(1, 0, 1);
            out = out.lengthSquared() < 0.01 ? course : out.normalize();
            p.setVelocity(out.x * 0.42, up, out.z * 0.42);
            p.velocityModified = true;
            p.fallDistance = 0;
        }
        landed |= any;
        return any;
    }

    private boolean hit(ServerPlayerEntity p, float part) {
        boolean done = p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part);
        if (done) p.setFrozenTicks(Math.min(p.getMinFreezeDamageTicks() - 5, p.getFrozenTicks() + 70));
        return done;
    }

    private void stuck(ServerWorld w) {
        float k = MathHelper.sin(inState * 0.55f) * Math.min(1, inState / 8f);
        put(getPos(), yaw + 13 * k, 8 - 16 * Math.abs(MathHelper.sin(inState * 0.27f)));
        if (inState % 13 == 6) {
            sound(getPos(), SoundEvents.ENTITY_GUARDIAN_FLOP, 1.4f, 0.5f);
            crack(KNOCK, surface(getPos()), 0.9, 0, 16);
        }
        if (inState < lie) return;
        winded = false;
        plan.clear();
        state(SINK);
    }

    /** Сповзає назад тією самою дорогою. */
    private void sink(ServerWorld w) {
        double step = 0.16 + Math.min(0.34, inState * 0.03);
        Vec3d was = getPos(), at = body(step), back = body(step + 0.7).subtract(at);
        trim(was, step);
        float tilt = (float) Math.toDegrees(Math.atan2(back.y, back.horizontalLength()));
        put(at, yaw, MathHelper.lerp(0.4f, getPitch(), MathHelper.clamp(tilt, -88, 60)));
        if (at.y < sea - 1.5 || inState > 46 || trail.size() < 3) {
            pace = 0.1;
            calm();
        }
    }

    // ---- Крижина ----

    /** Пливе колом, плавець ріже кригу: ти лишаєшся на круглій крижині, а тоді він б'є в неї знизу. */
    private void isle(ServerWorld w) {
        double r = FLOE_R;
        if (sub == 0) {
            if (inState == 1) {
                reach = Math.atan2(getZ() - spot.z, getX() - spot.x);
                crack(LOOP, spot, r, (float) Math.toDegrees(reach) + (turn < 0 ? 1000 : 0), 20 + 46);
            }
            Vec3d to = spot.add(Math.cos(reach) * r, 0, Math.sin(reach) * r);
            glide(new Vec3d(to.x, hang(to.x, to.z, 0.55), to.z), 20 - inState);
            if (inState >= 20) {
                sub = 1;
                inState = 0;
            }
            return;
        }
        double a = reach + turn * inState * MathHelper.TAU / 46;
        Vec3d to = spot.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        yaw = Fauna.bearing(-Math.sin(a) * turn, Math.cos(a) * turn);
        put(new Vec3d(to.x, hang(to.x, to.z, 0.55), to.z), yaw, 0);
        Ice.shatter(w, new Vec3d(to.x, spot.y, to.z), 0.72, 20 * 14);
        grinds(w, to, 0.62f);
        if (inState < 47) return;
        big = true;
        warn = 27;
        reach = FLOE_R - 0.1;
        state(CRACK);
        crack(SPOT, spot, reach, 0, warn);
        sound(spot, SoundEvents.BLOCK_GLASS_HIT, 1.8f, 0.4f);
    }

    /** Плавець над кригою ранить усіх, кого зачепить. */
    private void grinds(ServerWorld w, Vec3d at, float part) {
        if (inState % 3 == 0) sound(at, SoundEvents.BLOCK_GRINDSTONE_USE, 0.8f, 0.7f);
        if (inState % 4 == 0) crack(BREAK, surface(at), 0.55, yaw, 16);
        for (ServerPlayerEntity p : Blows.prey(w, at, 4)) {
            Vec3d to = p.getPos().subtract(at);
            if (to.horizontalLength() > 1.15 || Math.abs(p.getY() - sea) > 1.25 || !touched.add(p) || !hit(p, part)) continue;
            Vec3d f = Vec3d.fromPolar(0, yaw), side = new Vec3d(-f.z, 0, f.x);
            double k = to.dotProduct(side) >= 0 ? 0.72 : -0.72;
            p.setVelocity(side.x * k, 0.36, side.z * k);
            p.velocityModified = true;
            landed = true;
        }
    }

    // ---- Плавець ----

    /** Здалеку націлюється, плавець підіймається над кригою, і він мчить просто крізь тебе. Відступи вбік або перестрибни. */
    private void saw(ServerWorld w) {
        if (sub == 0) {
            if (prey == null) {
                calm();
                return;
            }
            double far = getPos().subtract(prey.getPos()).horizontalLength();
            if (inState < 46 && (far < 7.5 || far > 12 || !clear(prey.getPos()))) { // відпливає на розгін
                Vec3d off = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize().rotateY(0.35f * turn);
                swim(prey.getPos().add(off.multiply(9.5)), 0.5, 15, 0.9);
                return;
            }
            sub = 1;
            inState = 0;
            Vec3d to = aim(24).subtract(getPos()).multiply(1, 0, 1);
            course = to.lengthSquared() < 0.3 ? Vec3d.fromPolar(0, yaw) : to.normalize();
            reach = 0;
            for (double d = 1; d < to.length() + 8 && swims(getX() + course.x * d, getZ() + course.z * d); d += 1) reach = d;
            warn = winded ? 17 : 21;
            yaw = Fauna.bearing(course.x, course.z);
            crack(LINE, surface(getPos()), reach, yaw, warn + 4);
            sound(getPos(), SoundEvents.BLOCK_GLASS_HIT, 1.6f, 0.6f);
            return;
        }
        if (sub == 1) {
            double y = hang(getX(), getZ(), 0.5);
            put(getPos().subtract(course.multiply(0.05)).withAxis(net.minecraft.util.math.Direction.Axis.Y, MathHelper.lerp(0.3, getY(), y)), yaw, 0);
            if (inState < warn) return;
            sub = 2;
            inState = 0;
            touched.clear();
            sound(getPos(), ModSounds.WHOOSH, 1.3f, 0.6f);
            return;
        }
        Vec3d at = getPos().add(course.multiply(0.86));
        reach -= 0.86;
        put(new Vec3d(at.x, hang(at.x, at.z, 0.5), at.z), yaw, 0);
        Ice.shatter(w, new Vec3d(at.x, sea, at.z), 0.72, 20 * 12);
        grinds(w, at, 0.92f);
        if (reach > 0 && swims(at.x + course.x * 1.4, at.z + course.z * 1.4)) return;
        pace = 0.5;
        calm();
    }

    private boolean clear(Vec3d to) {
        Vec3d go = to.subtract(getPos()).multiply(1, 0, 1);
        double far = go.length();
        for (double d = 1; d < far; d += 1.2) if (!swims(getX() + go.x / far * d, getZ() + go.z / far * d)) return false;
        return true;
    }

    // ---- Дуга ----

    /** Вилітає з одного боку, перелітає над тобою й пірнає просто там, де ти стояв. */
    private void arch(ServerWorld w) {
        Vec3d way = spot.subtract(from).multiply(1, 0, 1);
        if (sub == 0) {
            glide(new Vec3d(from.x, from.y - 1.9, from.z), Math.max(1, warn - inState));
            if (inState % 6 == 2) sound(from, SoundEvents.BLOCK_GLASS_HIT, 1.2f, 0.55f + 0.02f * inState);
            if (inState < warn) return;
            sub = 1;
            inState = 0;
            course = way.normalize();
            yaw = Fauna.bearing(course.x, course.z);
            return;
        }
        int fly = 20;
        float t = inState / (float) fly;
        Vec3d at = arc(t, way);
        Vec3d next = arc(t + 0.05f, way).subtract(at);
        put(at, yaw, (float) -Math.toDegrees(Math.atan2(next.y, next.horizontalLength())));
        if (inState == 3) {
            bursts(w, from, 1.45);
            sound(from, SoundEvents.ENTITY_ELDER_GUARDIAN_AMBIENT_LAND, 1.5f, 0.7f);
        }
        if (t < 0.8f) for (ServerPlayerEntity p : Blows.prey(w, at, 1.9)) if (touched.add(p) && hit(p, 0.7f)) {
            p.takeKnockback(0.5, -course.x, -course.z);
            landed = true;
        }
        if (inState == 17) {
            bursts(w, spot, 2.2);
            alreadyHit(w, spot, 2.5, 1, 0.7);
        }
        if (inState < fly) return;
        pace = 0.45;
        calm();
    }

    private Vec3d arc(float t, Vec3d way) {
        return new Vec3d(from.x + way.x * t, from.y - 1.9 + (spot.y - from.y) * t + 4.9 * 4 * t * (1 - t) * 0.98, from.z + way.z * t);
    }

    // ---- Скалки ----

    /** Висовує голову з ополонки й плює кригою. Поки плює, до нього можна дістати. */
    private void spit(ServerWorld w) {
        int shots = 4 + phase();
        if (sub == 0) {
            glide(new Vec3d(spot.x, spot.y - 2, spot.z), 20 - inState);
            if (inState < 20) return;
            sub = 1;
            inState = 0;
            bursts(w, spot, 1.3);
            return;
        }
        float k = Math.min(1, inState / 9f);
        if (prey != null) yaw += MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(prey.getX() - getX(), prey.getZ() - getZ()) - yaw), -14, 14);
        put(new Vec3d(spot.x, spot.y - 2 + 3.5 * (1 - (1 - k) * (1 - k)) + 0.1 * MathHelper.sin(inState * 0.3f), spot.z), yaw, MathHelper.lerp(k, -85, -18 + 14 * MathHelper.sin(inState * 0.9f)));
        int n = (inState - 16) / 7;
        if (inState >= 16 && (inState - 16) % 7 == 0 && n < shots && prey != null) {
            List<ServerPlayerEntity> all = Wits.party(this, 24);
            ServerPlayerEntity p = all.isEmpty() ? prey : all.get(n % all.size());
            Vec3d at = n % 2 == 0 ? mind.aim(p, 20) : p.getPos().add((random.nextDouble() - 0.5) * 5, 0, (random.nextDouble() - 0.5) * 5);
            at = Skills.ground(w, at.add(0, 1.5, 0));
            Blows.lump(this, at, 1.9f, 5, e -> {
                if (e instanceof ServerPlayerEntity q && hit(q, 0.72f)) landed = true;
            });
            Vec3d cold = at;
            ShadowTasks.run(t -> {
                if (t < 20) return true;
                if (!isRemoved()) crack(BREAK, cold, 1.1, 0, 20);
                return false;
            });
            sound(getPos(), SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.3f, 0.5f);
        }
        if (inState > 16 + shots * 7 + 22) state(SINK);
    }

    // ---- Під лід ----

    private boolean canDrag(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        return !d.has(ShadowData.PUDDLE | ShadowData.SPIRIT) && !p.hasVehicle() && !Abyss.within(p) && !Curios.quiet(p);
    }

    /** Хто впав у воду, того хапає за ногу й тягне геть від ополонки. Бий, і відпустить. */
    private void drag(ServerWorld w) {
        if (held == null) {
            if (prey == null || inState > 70 || !prey.isTouchingWater() || !canDrag(prey)) {
                calm();
                return;
            }
            Vec3d go = prey.getPos().add(0, -0.2, 0).subtract(getPos());
            double far = go.length();
            yaw += MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(go.x, go.z) - yaw), -20, 20);
            put(getPos().add(go.normalize().multiply(Math.min(far, 0.28 + Math.min(0.3, inState * 0.02)))), yaw, (float) -Math.toDegrees(Math.atan2(go.y, go.horizontalLength())));
            if (far > 1.35) return;
            if (!hit(prey, 0.5f) || !prey.startRiding(this, true)) {
                calm();
                return;
            }
            held = prey;
            hold = rattle = 0;
            landed = true;
            ShadowLogic.say(held, "rime_held");
            for (ServerPlayerEntity o : Wits.party(this, 34)) if (o != held) ShadowLogic.say(o, "rime_held_friend", held.getDisplayName());
            return;
        }
        ServerPlayerEntity p = held;
        if (p.getVehicle() != this || !p.isAlive() || p.isDisconnected() || ShadowData.get(p).has(ShadowData.PUDDLE)) {
            drop();
            calm();
            return;
        }
        hold++;
        if (hold == 4) ShadowLogic.say(p, "rime_held");
        swim(getPos().add(Vec3d.fromPolar(0, yaw + 12 * turn).multiply(8)), 0.3, 7, 2.2);
        if (hold % 15 == 0) {
            p.timeUntilRegen = 0;
            hit(p, 0.24f);
        }
        if (rattle < 3 && hold < 62) return;
        boolean free = rattle >= 3;
        drop();
        ShadowLogic.say(p, free ? "rime_free" : "rime_out");
        Vec3d hole = Ice.hole(w, p.getPos(), 30);
        if (hole != null) crack(LIGHT, hole, 1.2, 0, 20 * 9); // туди й плисти
        if (free) mind.tires(40);
        calm();
        rest = Math.max(rest, 90);
    }

    private void drop() {
        ServerPlayerEntity p = held;
        held = null;
        if (p != null && p.getVehicle() == this) p.stopRiding();
    }

    public Entity held() {
        return getFirstPassenger();
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        Vec3d at = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.9));
        updater.accept(passenger, at.x, at.y - 0.5, at.z);
    }

    @Override
    public boolean shouldDismountUnderwater() {
        return false;
    }

    // ---- Вудка ----

    private boolean lines(ServerWorld w) {
        for (ServerPlayerEntity p : Wits.party(this, 30)) {
            FishingBobberEntity f = p.fishHook;
            if (f == null || f.isRemoved() || !f.isTouchingWater() || !swims(f.getX(), f.getZ()) || f.squaredDistanceTo(this) > 24 * 24) continue;
            hook = f;
            angler = p;
            sub = 0;
            state(BAIT);
            return true;
        }
        return false;
    }

    /** Пливе на поплавець, обнюхує й хапає. Смикнеш саме тоді - витягнеш усього. */
    private void bait(ServerWorld w) {
        boolean pulled = hook.isRemoved() && angler.isAlive() && (angler.getMainHandStack().isOf(Items.FISHING_ROD) || angler.getOffHandStack().isOf(Items.FISHING_ROD));
        if (sub == 0) {
            if (hook.isRemoved() || inState > 200) {
                calm();
                rest = 30;
                return;
            }
            Vec3d at = hook.getPos();
            double far = at.subtract(getPos()).horizontalLength();
            swim(at, far > 5 ? 0.34 : 0.13, 10, far > 5 ? 1.1 : 0.9);
            if (far > 1.1) return;
            sub = 1;
            inState = 0;
            spot = surface(at);
            crack(KNOCK, spot, 1.2, 0, 34);
            ShadowLogic.say(angler, "rime_bite");
            sound(at, SoundEvents.ENTITY_FISHING_BOBBER_SPLASH, 1.4f, 0.6f);
            return;
        }
        if (pulled) {
            haul(w);
            return;
        }
        if (!hook.isRemoved()) hook.setVelocity(0, -0.28, 0);
        put(new Vec3d(spot.x, MathHelper.lerp(0.1, getY(), spot.y - 1.6), spot.z), yaw + 3 * MathHelper.sin(inState), 0);
        if (inState % 8 == 0) sound(spot, SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, 1, 0.5f);
        if (inState < 34 && !hook.isRemoved()) return;
        if (!hook.isRemoved()) { // ґав не лови: вудку смикнув він
            hook.discard();
            Vec3d in = spot.subtract(angler.getPos()).multiply(1, 0, 1);
            if (in.lengthSquared() > 1) {
                in = in.normalize().multiply(Math.min(1.5, 0.35 + 0.13 * in.length()));
                angler.setVelocity(in.x, 0.34, in.z);
                angler.velocityModified = true;
            }
            ShadowLogic.say(angler, "rime_snap");
        }
        calm();
        rest = 24;
    }

    /** Як на поплавку: для перевірки. */
    public void hooks(ServerPlayerEntity p, Vec3d at) {
        angler = p;
        spot = surface(at);
        haul((ServerWorld) getWorld());
    }

    private void haul(ServerWorld w) {
        Vec3d in = angler.getPos().subtract(spot).multiply(1, 0, 1);
        course = in.lengthSquared() < 0.3 ? Vec3d.fromPolar(0, yaw) : in.normalize();
        // Щоб лягти було куди й не на самого рибалку
        for (int i = 0; i < 12; i++) {
            Vec3d c = course.rotateY((i + 1) / 2 * (i % 2 == 0 ? 0.5f : -0.5f)), end = spot.add(c.multiply(5.5));
            BlockPos at = BlockPos.ofFloored(end.x, spot.y + 0.2, end.z);
            if (w.getBlockState(at).getCollisionShape(w, at).isEmpty()) {
                course = c;
                break;
            }
        }
        yaw = Fauna.bearing(course.x, course.z);
        from = new Vec3d(spot.x, spot.y - 1.7, spot.z);
        put(from, yaw, -70);
        plan.clear();
        winded = false;
        state(HAULED);
        bursts(w, spot, 1.7);
        sound(spot, SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, 1.6f, 0.5f);
        mind.tires(130);
        for (ServerPlayerEntity p : Wits.party(this, 30)) ShadowLogic.say(p, p == angler ? "rime_haul" : "rime_haul_friend");
        Path.done(angler, Path.RIME_HAUL);
    }

    /** Лежить на кризі весь, мов риба, і б'ється. Довше йому не влежати. */
    private void hauled(ServerWorld w) {
        int fly = 16;
        double far = LONG + 0.3;
        if (inState <= fly) {
            float t = inState / (float) fly;
            double x = far * t, y = MathHelper.lerp(t, from.y, spot.y + 0.34) + 2.1 * 4 * t * (1 - t);
            double y1 = MathHelper.lerp(t + 0.06, from.y, spot.y + 0.34) + 2.1 * 4 * (t + 0.06) * (1 - t - 0.06);
            put(new Vec3d(spot.x + course.x * x, y, spot.z + course.z * x), yaw, (float) -Math.toDegrees(Math.atan2(y1 - y, far * 0.06)));
            if (inState == fly) {
                sound(getPos(), ModSounds.SLAM, 1.3f, 0.9f);
                crack(KNOCK, surface(getPos()), 2.2, 0, 40);
            }
            return;
        }
        float k = MathHelper.sin(inState * 0.5f);
        put(getPos(), yaw + 16 * k, -14 * Math.abs(MathHelper.sin(inState * 0.25f)));
        if (inState % 12 == 3) sound(getPos(), SoundEvents.ENTITY_GUARDIAN_FLOP, 1.6f, 0.45f);
        if (inState > fly + 112) {
            state(SINK);
            sound(getPos(), SoundEvents.ENTITY_ELDER_GUARDIAN_HURT, 1.2f, 0.6f);
        }
    }

    // ---- Біль ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (master != null || source.isIn(DamageTypeTags.IS_FALL) || source.isIn(DamageTypeTags.IS_DROWNING) || source.isIn(DamageTypeTags.IS_FREEZING)) return false;
        int s = state();
        boolean blast = source.isIn(DamageTypeTags.IS_EXPLOSION);
        if (!exposed()) {
            if (blast && s != GONE && super.damage(source, amount)) { // глушить, як рибу: спливає черевом догори
                if (!isAlive()) return true;
                plan.clear();
                mind.breaks();
                spot = surface(getPos());
                course = Vec3d.fromPolar(0, yaw);
                reach = 1.7;
                big = false;
                winded = true;
                touched.addAll(Wits.party(this, 30));
                rises();
                tellAll("rime_blast");
                return true;
            }
            // Крізь ополонку дістати можна, але вода гасить удар
            return source.getAttacker() instanceof PlayerEntity && super.damage(source, amount * 0.3f);
        }
        boolean open = s == STUCK || s == HAULED;
        boolean done = super.damage(source, mind.hurts(amount * (open ? 1.15f : s == DRAG ? 0.5f : 0.85f)));
        if (done && held != null && source.getAttacker() instanceof ServerPlayerEntity) rattle++;
        return done;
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
    public boolean canBreatheInWater() {
        return true;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public void travel(Vec3d way) {
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_ELDER_GUARDIAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_ELDER_GUARDIAN_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.6f + 0.1f * random.nextFloat();
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity p) {
        super.onStoppedTrackingBy(p);
        bar.removePlayer(p);
    }

    @Override
    public void onDeath(DamageSource source) {
        drop();
        super.onDeath(source);
        bar.clearPlayers();
        if (getWorld() instanceof ServerWorld) crack(BREAK, surface(getPos()), 2.2, yaw, 30);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient) {
            drop();
            bar.clearPlayers();
            links.forEach(Entity::discard);
            links.clear();
        }
        super.remove(reason);
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        ServerPlayerEntity near = null;
        for (ServerPlayerEntity p : Wits.party(this, 44)) {
            if (!fought.contains(p.getUuid())) continue;
            if (near == null) near = p;
            Path.done(p, Path.RIME);
            ShadowLogic.task(p, "rime", 0.24f);
            ShadowLogic.say(p, "rime_dead");
        }
        // Щоб здобич не потонула разом із ним
        Vec3d at = getY() > sea - 0.3 || near == null ? getPos().withAxis(net.minecraft.util.math.Direction.Axis.Y, Math.max(getY(), sea)) : near.getPos();
        for (ItemStack s : List.of(new ItemStack(HOLE), new ItemStack(ModItems.ESSENCE, 5), new ItemStack(ModItems.DARK_MATTER))) {
            net.minecraft.entity.ItemEntity i = new net.minecraft.entity.ItemEntity(getWorld(), at.x, at.y + 0.5, at.z, s, 0, 0.2, 0);
            getWorld().spawnEntity(i);
        }
    }

    // ---- Вигляд ----

    public float gape, lastGape, dim, lastDim, fin, lastFin;
    public int shown;

    private void lean() {
        shown++;
        lastGape = gape;
        lastDim = dim;
        lastFin = fin;
        int s = state();
        float wide = switch (s) {
            case BREACH -> shownIn < 12 ? 1 : 0.5f;
            case STUCK, HAULED -> 0.35f + 0.35f * MathHelper.sin(age * 0.42f);
            case SPIT -> 0.4f + 0.4f * Math.max(0, MathHelper.sin(age * 0.9f));
            case ARCH -> 0.6f;
            case DRAG -> 0.45f;
            case BAIT -> 0.2f;
            default -> 0.06f;
        };
        shownIn = s == lastState ? shownIn + 1 : 0;
        lastState = s;
        gape += (wide - gape) * 0.35f;
        dim += ((s == STUCK || s == HAULED ? 1 : 0) - dim) * 0.15f;
        fin += ((s == ISLE || s == SAW ? 1 : 0.35f) - fin) * 0.2f;
    }

    private int shownIn, lastState;

    /** Скільки тіків триває те, що він зараз робить: для екрана. */
    public int since() {
        return shownIn;
    }

    // ---- Ополонка в кишені ----

    /** Під ворогом темніє крига, хоч би яка там була земля, і звідти вилітає він. */
    static Rime lash(ServerPlayerEntity p, Vec3d at, float harm) {
        ServerWorld w = p.getServerWorld();
        Rime r = new Rime(ModEntities.RIME, w);
        r.master = p;
        r.harm = harm;
        r.sea = at.y;
        r.spot = at;
        r.from = at.add(0, -2.6, 0);
        r.reach = 2.5;
        r.yaw = p.getYaw();
        r.course = Vec3d.fromPolar(0, r.yaw);
        r.setAiDisabled(true);
        r.setInvulnerable(true);
        r.setSilent(true);
        r.refreshPositionAndAngles(r.from.x, r.from.y, r.from.z, r.yaw, -88);
        for (int i = 1; i < 40; i++) r.trail.add(r.from.add(0, -0.25 * i, 0));
        w.spawnEntity(r);
        r.addCommandTag(Skills.EATEN);
        r.crack(SPOT, at, 2.5, 0, 17);
        r.sound(at, SoundEvents.BLOCK_GLASS_HIT, 1.4f, 0.5f);
        return r;
    }

    private void pocket(ServerWorld w) {
        if (state() == PROWL) {
            put(from, yaw, -88);
            if (inState >= 17) state(BREACH);
            return;
        }
        if (state() == BREACH) {
            float k = Math.min(1, inState / 7f);
            k = 1 - (1 - k) * (1 - k);
            put(new Vec3d(spot.x, MathHelper.lerp(k, from.y, spot.y + 2.7), spot.z), yaw, -88);
            if (inState == 2) {
                crack(BREAK, spot, 2.4, yaw, 26);
                sound(spot, SoundEvents.BLOCK_GLASS_BREAK, 1.5f, 0.55f);
                sound(spot, ModSounds.SLAM, 1, 0.8f);
                int n = 0;
                for (LivingEntity e : ShadowLogic.enemies(master, spot, 2.9)) {
                    if (e == this || !e.damage(master.getDamageSources().playerAttack(master), harm)) continue;
                    e.setVelocity(e.getVelocity().x * 0.3, 0.9 * (1 - e.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE)), e.getVelocity().z * 0.3);
                    e.velocityModified = true;
                    e.setFrozenTicks(Math.max(e.getFrozenTicks(), 260));
                    n++;
                }
                ShadowLogic.say(master, "hole_out", n);
            }
            if (inState > 14) state(SINK);
            return;
        }
        Vec3d was = getPos(), at = body(0.34);
        trim(was, 0.34);
        put(at, yaw, -88);
        if (inState > 20) discard();
    }

    private static final class Pocket extends Item {
        Pocket(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack s = user.getStackInHand(hand);
            if (!(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
            Vec3d at = target(p);
            if (at == null) {
                ShadowLogic.say(p, "hole_far");
                return TypedActionResult.fail(s);
            }
            p.getItemCooldownManager().set(this, 20 * 14);
            lash(p, at, 9 + 0.28f * ShadowData.get(p).level);
            return TypedActionResult.success(s);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "pocket_hole");
        }
    }

    /** Ворог, на якого дивишся, або земля, куди дивишся. */
    private static Vec3d target(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1);
        LivingEntity best = null;
        double most = 0.9;
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 20)) {
            double k = e.getBoundingBox().getCenter().subtract(eye).normalize().dotProduct(look);
            if (k > most && p.canSee(e)) {
                most = k;
                best = e;
            }
        }
        Vec3d at;
        if (best != null) at = best.getPos().add(best.getVelocity().multiply(6, 0, 6));
        else {
            net.minecraft.util.hit.HitResult h = p.raycast(18, 1, false);
            if (h.getType() == net.minecraft.util.hit.HitResult.Type.MISS) return null;
            at = h.getPos();
        }
        at = Skills.ground(w, at.add(0, 0.6, 0));
        return at.squaredDistanceTo(p.getPos()) > 24 * 24 ? null : at;
    }
}
