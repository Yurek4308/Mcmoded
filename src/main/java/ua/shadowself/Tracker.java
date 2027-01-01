package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Слідопит. Очей у нього немає: він бачить лише те, що ти лишаєш позаду. Іде відбиток за відбитком туди, куди показують носки,
 * і б'є там, де слід найсвіжіший. Вода, камінь і лід обривають слід, позадкувавши, його можна обдурити, а жменя пороху в ніс спинить надовго.
 */
public class Tracker extends HostileEntity {
    public static final int ROAMS = 0, TRAILS = 1, LOST = 2, STUNNED = 3;
    /** Прийоми: загрібає лапами, стрибає на слід, рве землю борозною, підриває твої власні сліди, змітає хвостом по колу. */
    public static final int RAKE = 1, POUNCE = 2, RIP = 3, PRINTS = 4, WHISK = 5;
    private static final int[] WARN = {0, 19, 15, 22, 25, 15};
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Tracker.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Tracker.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Tracker.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;
    private static final List<Tracker> ALL = new ArrayList<>();

    /** Хвіст-віник: поки він у руці, за тобою не лишається сліду, а здалеку тебе важко помітити. */
    public static final Item TAIL = Curios.item("tracker_tail", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 20 * 30, (p, s) -> {
        Tracks.wipe(p.getServerWorld(), p.getPos(), 14);
        int n = 0;
        for (net.minecraft.entity.mob.MobEntity m : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, p.getBoundingBox().expand(24, 10, 24), m -> m.getTarget() == p && m.getMaxHealth() < 100 && m.squaredDistanceTo(p) > 16)) {
            m.setTarget(null);
            n++;
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 5, 0, 14));
        ShadowLogic.sound(p, SoundEvents.ITEM_BRUSH_BRUSHING_SAND, 0.8f);
        ShadowLogic.say(p, n > 0 ? "tail_swept" : "tail_clean", n);
        return true;
    });

    private Tracks.Print on;
    /** Найсвіжіший слід, по якому вже йшов. */
    private long newest = -100000, before;
    private int trend;
    private ServerPlayerEntity scent;
    private final Set<Tracks.Print> known = new HashSet<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private int rest = 30, lost, stunned, idle, sniffs, dug, chain, air, stuck, struck;
    private boolean winded;
    private Vec3d aim = Vec3d.ZERO, casts, felt;
    private int feltFor;

    public Tracker(EntityType<? extends Tracker> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 25;
        Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 70)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("tracker_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            ALL.removeIf(net.minecraft.entity.Entity::isRemoved);
            if (ALL.isEmpty()) return;
            List<Tracker> here = new ArrayList<>();
            for (Tracker t : ALL) if (t.getWorld() == w) here.add(t);
            if (!here.isEmpty()) Tracks.tick(w, here);
        });
    }

    static void clear() {
        ALL.clear();
        Tracks.clear();
    }

    public static Tracker create(ServerWorld w, Vec3d at, float yaw, int level) {
        Tracker t = new Tracker(ModEntities.TRACKER, w);
        t.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(42 + level * 2.4);
        t.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + level * 0.14);
        t.setHealth(t.getMaxHealth());
        Rules.harden(t, w);
        t.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        t.bodyYaw = t.headYaw = yaw;
        w.spawnEntity(t);
        ALL.add(t);
        return t;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, ROAMS);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left, boolean stunned) {
        stage(stunned ? STUNNED : TRAILS);
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    private void stage(int s) {
        if (stage() != s) dataTracker.set(STAGE, s);
    }

    public boolean gasps() {
        return mind.spent();
    }

    public String plot() {
        return "stage " + stage() + " trick " + trick() + " warn " + windup() + " rest " + rest + " lost " + lost + " known " + known.size() + " on " + (on == null ? null : on.at) + " chain " + chain;
    }

    /** Чи лишає цей гравець сліди: калюжа не лишає, і хвіст у руці теж. */
    static boolean smells(ServerPlayerEntity p) {
        return !ShadowData.get(p).has(ShadowData.PUDDLE) && !holds(p) && !Curios.quiet(p);
    }

    public static boolean holds(PlayerEntity p) {
        return p.getOffHandStack().isOf(TAIL) || p.getMainHandStack().isOf(TAIL);
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 71 || Wonder.off || d.level < 6 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling() || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || !(w.isNight() || w.isRaining()) || p.getAttachedOrElse(last, -9L) + 3 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(9) != 0) return;
        if (!Tracks.takes(w, p.getPos()) || !ALL.isEmpty()) return;
        for (int i = 0; i < 24; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 24 + p.getRandom().nextInt(14);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            BlockPos b = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            Vec3d at = Vec3d.ofBottomCenter(b);
            if (Math.abs(b.getY() - p.getBlockY()) > 9 || !Tracks.takes(w, at) || Stalker.sees(p, at, 1.4)) continue;
            p.setAttached(last, day);
            Tracker t = create(w, at, p.getRandom().nextInt(360), d.level);
            t.scent = p;
            ShadowLogic.say(p, "tracker_near");
            Lore.say(p, Lore.Line.TRACKER);
            Lore.open(p, Lore.Page.TRACKER);
            return;
        }
    }

    // ---- Розум ----

    /** Кінчик носа над землею. */
    public Vec3d nose() {
        return getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.75)).add(0, 0.2, 0);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        if (!ALL.contains(this)) ALL.add(this);
        ServerPlayerEntity near = w.getClosestPlayer(getX(), getY(), getZ(), 60, e -> e instanceof ServerPlayerEntity s && !s.isCreative() && !s.isSpectator() && s.isAlive()) instanceof ServerPlayerEntity s ? s : null;
        idle = near == null ? idle + 1 : 0;
        if (idle > 20 * 60 || w.isDay() && !w.isRaining() && age > 20 * 60 * 3 && stage() == ROAMS && (near == null || near.squaredDistanceTo(this) > 30 * 30)) {
            discard();
            return;
        }
        mind.tick();
        known.removeIf(p -> w.getTime() - p.when > p.life);
        if (feltFor > 0) feltFor--;
        // Хвіст замітає все, що лишилось позаду
        if (age % 6 == 0 && stage() != STUNNED) for (Tracks.Print p : new ArrayList<>(Tracks.of(w))) if (known.contains(p) && p != on && p.at.squaredDistanceTo(getPos().subtract(Vec3d.fromPolar(0, bodyYaw).multiply(1.6))) < 1.4 * 1.4) {
            Tracks.wipe(w, p.at, 0.5);
            known.remove(p);
        }
        if (stunned > 0) {
            getNavigation().stop();
            if (stunned % 16 == 0) {
                playSound(SoundEvents.ENTITY_PANDA_SNEEZE, 1.4f, 0.6f);
                ShadowLogic.puff(this, 4);
            }
            if (--stunned == 0) stage(LOST);
            return;
        }
        if (powder(w)) return;
        if (air > 0) {
            lands(w);
            return;
        }
        if (windup() > 0) {
            warns(w);
            return;
        }
        if (dug > 0) {
            dug--;
            getNavigation().stop();
            return;
        }
        if (rest > 0) rest--;
        if (chain > 0) {
            getNavigation().stop();
            if (rest > 0) return;
            Tracks.Print f = freshest(w, 9);
            if (f == null) {
                chain = 0;
                mind.breaks();
            } else {
                begin(w, Math.sqrt(f.at.squaredDistanceTo(getPos())) < 3.6 ? RAKE : POUNCE, f, 0.7f);
                return;
            }
        }
        if (winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = 40;
            dug = 30;
            ShadowLogic.sound(this, SoundEvents.ENTITY_PLAYER_BREATH, 0.4f);
            return;
        }
        if (feltFor > 0 && felt != null && rest <= 0 && felt.squaredDistanceTo(getPos()) < 4.2 * 4.2) { // хтось щойно вдарив: б'є на дотик
            aim = felt;
            feltFor = 0;
            start(RAKE, 0.65f);
            return;
        }
        switch (stage()) {
            case TRAILS -> trails(w);
            case LOST -> casts(w);
            default -> roams(w);
        }
    }

    /** Порох чи червоний пил у ніс: чхає й нічого не чує. */
    private boolean powder(ServerWorld w) {
        if (age % 3 != 0) return false;
        for (ItemEntity e : w.getEntitiesByClass(ItemEntity.class, net.minecraft.util.math.Box.of(nose(), 2.6, 2, 2.6), e -> e.getStack().isOf(Items.GUNPOWDER) || e.getStack().isOf(Items.REDSTONE) || e.getStack().isOf(Items.BLAZE_POWDER))) {
            e.getStack().decrement(1);
            if (e.getStack().isEmpty()) e.discard();
            stun(90, e.getOwner() instanceof ServerPlayerEntity p ? p : null);
            return true;
        }
        return false;
    }

    private void stun(int ticks, ServerPlayerEntity by) {
        stunned = ticks;
        stage(STUNNED);
        dataTracker.set(WINDUP, 0);
        chain = dug = 0;
        winded = false;
        mind.breaks();
        on = null;
        getNavigation().stop();
        playSound(SoundEvents.ENTITY_PANDA_SNEEZE, 1.5f, 0.55f);
        if (by != null) {
            ShadowLogic.say(by, "tracker_sneeze");
            Path.done(by, Path.TRACKER_FOOL);
        }
    }

    private void roams(ServerWorld w) {
        Tracks.Print p = sniff(w, 6.5);
        if (p != null) {
            follow(p);
            playSound(SoundEvents.ENTITY_SNIFFER_SCENTING, 1.4f, 0.7f);
            stage(TRAILS);
            return;
        }
        if (!getNavigation().isIdle() || --sniffs > 0) return;
        sniffs = 20 + random.nextInt(50);
        // Нюхом знає лише приблизно, звідки вітер
        Vec3d to = getPos().add((random.nextDouble() - 0.5) * 16, 0, (random.nextDouble() - 0.5) * 16);
        if (scent != null && scent.isAlive() && scent.getWorld() == w && smells(scent) && scent.squaredDistanceTo(this) < 55 * 55) to = to.lerp(scent.getPos().add((random.nextDouble() - 0.5) * 14, 0, (random.nextDouble() - 0.5) * 14), 0.7);
        getNavigation().startMovingTo(to.x, to.y, to.z, 0.9);
    }

    /** Найцікавіший незнайомий слід поблизу носа. */
    private Tracks.Print sniff(ServerWorld w, double r) {
        Tracks.Print best = null;
        double most = -1e9;
        for (Tracks.Print p : Tracks.of(w)) {
            if (known.contains(p)) continue;
            double d = p.at.distanceTo(nose());
            if (d > r * (0.55 + 0.45 * p.depth) || Math.abs(p.at.y - getY()) > 3 || p.when < newest - 30 && p.prey) continue; // старішим слідом назад не вертається
            double v = -d + (p.prey ? 5 : 0) + 3 * (1 - (w.getTime() - p.when) / (double) p.life) + 2 * p.depth;
            if (v > most) {
                most = v;
                best = p;
            }
        }
        return best;
    }

    private void follow(Tracks.Print p) {
        on = p;
        known.add(p);
        if (!p.prey) return;
        trend = MathHelper.clamp(trend + (p.when > before ? 1 : -1), -6, 6); // слід свіжішає: іде правильно
        before = p.when;
        newest = trend > 3 ? p.when : -100000;
        stuck = 0;
    }

    /** Наступний відбиток: той, куди показують носки цього. */
    private Tracks.Print next(ServerWorld w) {
        Tracks.Print best = null;
        double most = -1e9;
        Vec3d toes = on.toes();
        for (Tracks.Print p : Tracks.of(w)) {
            if (known.contains(p)) continue;
            Vec3d to = p.at.subtract(on.at).multiply(1, 0, 1);
            double d = to.length();
            if (d > 2.7 || d < 0.05 || Math.abs(p.at.y - on.at.y) > 1.7) continue;
            double ahead = to.normalize().dotProduct(toes);
            if (ahead < 0.1) continue;
            double v = 2 * ahead - d + (p.who.equals(on.who) ? 0.4 : 0) + 0.9 * random.nextDouble(); // на перехресті може й помилитись
            if (v > most) {
                most = v;
                best = p;
            }
        }
        return best;
    }

    private void trails(ServerWorld w) {
        if (on == null) {
            lose();
            return;
        }
        long age = w.getTime() - on.when;
        double far = on.at.subtract(nose()).horizontalLength();
        Tracks.Print hot = freshest(w, 7);
        if (hot != null && rest <= 0) { // тут стоять просто зараз
            attack(w, hot);
            return;
        }
        getLookControl().lookAt(on.at.x, on.at.y, on.at.z, 30, 60);
        if (this.age % 14 == 0) playSound(SoundEvents.ENTITY_SNIFFER_SNIFFING, 0.9f, 0.8f + random.nextFloat() * 0.2f);
        if (far < 0.95 || on.at.subtract(getPos()).horizontalLength() < 1.1) {
            Tracks.Print n = next(w);
            if (n == null) {
                if (++stuck > 7) lose();
                return;
            }
            follow(n);
        } else if (++stuck > 60) {
            lose();
            return;
        }
        if (this.age % 4 != 0) return;
        double fresh = MathHelper.clamp(1 - age / 500.0, 0, 1), speed = 0.95 + 0.75 * fresh; // що свіжіший слід, то швидше
        getNavigation().startMovingTo(on.at.x, on.at.y, on.at.z, speed);
    }

    /** Слід, по якому ще не вистиг піт: хтось стоїть там зараз. */
    private Tracks.Print freshest(ServerWorld w, double r) {
        Tracks.Print best = null;
        for (Tracks.Print p : Tracks.of(w)) if (p.prey && p.at.squaredDistanceTo(getPos()) < r * r && Math.abs(p.at.y - getY()) < 3 && (best == null || p.when > best.when)) best = p;
        if (best == null) return null;
        long ago = w.getTime() - best.when;
        if (ago < 26) return best;
        PlayerEntity p = w.getPlayerByUuid(best.who); // стоїть на місці: слід під ним теплий
        return p != null && p.isOnGround() && p.getPos().squaredDistanceTo(best.at) < 1 && smells((ServerPlayerEntity) p) ? best : null;
    }

    private void lose() {
        on = null;
        lost = 0;
        casts = getPos();
        stage(LOST);
        getNavigation().stop();
        playSound(SoundEvents.ENTITY_SNIFFER_SEARCHING, 1.3f, 0.6f);
    }

    /** Загубив: описує кола, водить носом і врешті йде геть. */
    private void casts(ServerWorld w) {
        lost++;
        if (lost > 16 && lost % 5 == 0) {
            Tracks.Print p = sniff(w, 4 + lost * 0.02);
            if (p != null) {
                follow(p);
                stage(TRAILS);
                return;
            }
        }
        if (lost == 20 * 7) for (ServerPlayerEntity p : Wits.party(this, 30)) {
            ShadowLogic.say(p, "tracker_lost");
            Path.done(p, Path.TRACKER_LOST);
        }
        if (lost > 20 * 15) {
            stage(ROAMS);
            scent = null;
            newest = -100000;
            trend = 0;
            sniffs = 60;
            return;
        }
        if (lost < 26 || !getNavigation().isIdle()) return;
        double a = lost * 0.09, r = 2.5 + lost * 0.02;
        Vec3d to = (casts == null ? getPos() : casts).add(Math.cos(a) * r, 0, Math.sin(a) * r);
        getNavigation().startMovingTo(to.x, to.y, to.z, 0.85);
    }

    private void attack(ServerWorld w, Tracks.Print p) {
        double far = p.at.subtract(getPos()).horizontalLength();
        List<Integer> can = new ArrayList<>();
        if (far < 3.6) can.add(RAKE);
        if (far > 2.6) can.add(POUNCE);
        if (far > 2.2) can.add(RIP);
        if (far < 3.4 && Wits.level(this) > 0) can.add(WHISK);
        if (far > 2.2 && warm(w, p).size() > 3) can.add(PRINTS);
        if (can.isEmpty()) can.add(RAKE);
        int t = Sense.taste(mind, can, random);
        int n = 1;
        if (random.nextFloat() < Wits.eager(this, 0.1f)) {
            n = 2 + (Wits.level(this) > 1 && random.nextBoolean() ? 1 : 0);
            mind.opens(n);
            winded = true;
        }
        chain = n - 1;
        if (struck++ == 0) for (ServerPlayerEntity q : Wits.party(this, 24)) ShadowLogic.say(q, "tracker_here");
        begin(w, t, p, 1);
    }

    /** Ще теплі сліди того самого, від найстарішого до найсвіжішого. */
    private List<Tracks.Print> warm(ServerWorld w, Tracks.Print p) {
        List<Tracks.Print> all = new ArrayList<>();
        for (Tracks.Print q : Tracks.of(w)) if (q.prey && (p == null || q.who.equals(p.who)) && w.getTime() - q.when < 130 && q.at.squaredDistanceTo(getPos()) < 13 * 13) all.add(q);
        all.sort(java.util.Comparator.comparingLong(q -> q.when));
        return all.size() > 10 ? all.subList(all.size() - 10, all.size()) : all;
    }

    /** Гупає лапами, і сліди вибухають один за одним, від старих до найсвіжішого. Зійди зі своєї стежки. */
    private void prints(ServerWorld w) {
        List<Tracks.Print> all = warm(w, null);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 2.4f, 0, 12));
        ShadowLogic.sound(this, ModSounds.SLAM, 0.7f);
        Set<LivingEntity> done = new HashSet<>();
        for (int i = 0; i < all.size(); i++) Blows.burst(this, all.get(i).at, 0.95f, 12 + i * 4, 0, e -> {
            if (done.add(e)) hit(e, 0.95f, 0.1);
        });
    }

    /** Цілить туди, куди веде слід: ще крок уперед від останнього відбитка. */
    private void begin(ServerWorld w, int t, Tracks.Print p, float part) {
        long ago = w.getTime() - p.when;
        aim = p.at.add(p.toes().multiply(ago < 8 ? 0.9 : 0.15));
        PlayerEntity who = w.getPlayerByUuid(p.who);
        if (who != null) mind.eyes(who);
        start(t, part);
    }

    /** Для перевірки: цей прийом просто сюди. */
    public void wish(int t, Vec3d at) {
        chain = dug = air = 0;
        winded = false;
        stage(TRAILS);
        aim = at;
        start(t, 1);
    }

    private void start(int t, float part) {
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(9, Math.round(WARN[t] * part * (Wits.level(this) > 1 ? 0.85f : 1))));
        getNavigation().stop();
        playSound(SoundEvents.ENTITY_POLAR_BEAR_WARNING, 1, 0.6f);
    }

    private void face(Vec3d at) {
        Vec3d to = at.subtract(getPos());
        if (to.horizontalLengthSquared() < 0.05) return;
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 24);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void warns(ServerWorld w) {
        getNavigation().stop();
        int left = windup() - 1;
        if (left > 5) { // поки заноситься, ще чує нові кроки
            Tracks.Print f = freshest(w, 8);
            if (f != null && w.getTime() - f.when < 4) aim = f.at.add(f.toes().multiply(0.7));
        }
        face(aim);
        dataTracker.set(WINDUP, left);
        if (left > 0) return;
        mind.next();
        chain = Math.max(0, chain - (mind.left() < chain ? 1 : 0));
        rest = Wits.rest(this, chain > 0 ? 7 : 34);
        switch (trick()) {
            case RAKE -> {
                Vec3d mid = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.7));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_CLAWS, mid.add(0, 0.9, 0), 1.6f, 0, 10));
                ShadowLogic.sound(this, ModSounds.SWING, 0.6f);
                strike(w, mid, 2.15, 1.05f, 0.5);
                dug = 9;
            }
            case POUNCE -> {
                Vec3d to = aim.subtract(getPos()).multiply(1, 0, 1);
                double k = Math.min(1.25, to.length() * 0.125);
                to = to.lengthSquared() < 0.01 ? Vec3d.fromPolar(0, bodyYaw) : to.normalize();
                setVelocity(to.x * k, 0.5, to.z * k);
                velocityModified = true;
                air = 30;
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.6f);
            }
            case PRINTS -> {
                prints(w);
                dug = 14;
            }
            case WHISK -> { // хвіст мете низько: перестрибнути
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3.5f, 0, 10));
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.6f);
                playSound(SoundEvents.ITEM_BRUSH_BRUSHING_SAND, 1.6f, 0.6f);
                for (ServerPlayerEntity q : Blows.prey(w, getPos(), 4.4)) if (q.getPos().subtract(getPos()).horizontalLength() < 3.5 && q.getY() - getY() < 0.55 && q.getY() - getY() > -1.6) hit(q, 0.9f, 1.1);
                dug = 8;
            }
            default -> {
                Blows.furrow(this, getPos(), bodyYaw, 7, 1.4, 1.05f, 0, new HashSet<>(), e -> hit(e, 0.9f, 0.5));
                playSound(SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL, 1.4f, 0.6f);
                dug = 16;
            }
        }
        mind.learns();
    }

    private void lands(ServerWorld w) {
        if (--air > 26 || !isOnGround() && air > 0) return;
        air = 0;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 2.6f, 0, 11));
        ShadowLogic.sound(this, ModSounds.SLAM, 0.9f);
        strike(w, getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(0.8)), 2.5, 1.1f, 0.7);
        dug = 12;
    }

    private void strike(ServerWorld w, Vec3d at, double r, float part, double knock) {
        for (ServerPlayerEntity p : Blows.prey(w, at, r + 1)) if (p.getPos().subtract(at).horizontalLength() < r && Math.abs(p.getY() - getY()) < 2.4) hit(p, part, knock);
    }

    private void hit(LivingEntity e, float part, double knock) {
        if (e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part)) e.takeKnockback(knock, getX() - e.getX(), getZ() - e.getZ());
    }

    // ---- Удари по ньому ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && source.getAttacker() instanceof ServerPlayerEntity p) {
            Vec3d eye = p.getEyePos(), to = nose().subtract(eye);
            boolean nose = stage() != STUNNED && windup() == 0 && to.length() < 6 && to.normalize().dotProduct(p.getRotationVec(1)) > 0.965;
            if (stage() == STUNNED) amount *= 1.5f;
            else if (nose) { // просто в ніс
                amount *= 1.6f;
                stun(34, p);
            }
            felt = p.getPos();
            feltFor = 16;
            if (stage() == ROAMS || stage() == LOST) scent = p;
        }
        return super.damage(source, mind.hurts(amount));
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (!byPlayer) return;
        dropStack(new ItemStack(ModItems.ESSENCE, 2 + random.nextInt(3)));
        if (attackingPlayer instanceof ServerPlayerEntity p) {
            if (!Path.TRACKER.in(Path.read(p)) || random.nextInt(3) == 0) dropStack(new ItemStack(TAIL));
            Path.done(p, Path.TRACKER);
            ShadowLogic.task(p, "tracker", 0.1f);
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(state.getSoundGroup().getStepSound(), 0.35f, 0.7f);
    }

    @Override
    protected net.minecraft.sound.SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_POLAR_BEAR_HURT;
    }

    @Override
    protected net.minecraft.sound.SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_POLAR_BEAR_DEATH;
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Нюшить, дибки, лапи, рве землю, у стрибку, розгублений, мете хвостом, хекає. */
    private final float[] mood = new float[8], lastMood = new float[8];

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int s = stage(), left = windup(), t = trick();
        boolean up = left > 0 && t == RAKE, digs = left > 0 && (t == RIP || t == PRINTS);
        ease(0, s == TRAILS || s == ROAMS || s == LOST && age % 90 < 50 ? 1 : 0.25f, 0.14f);
        ease(1, up || strikes > 0 ? 1 : 0, up ? 0.24f : 0.2f);
        if (was > 0 && left == 0 && t == RAKE) strikes = 9;
        else if (strikes > 0) strikes--;
        if (was > 0 && left == 0 && t == WHISK) whirl = 11;
        else if (whirl > 0) whirl--;
        was = left;
        ease(2, strikes > 0 ? 1 : up ? left > 6 ? 0 : -1 : 0, strikes > 0 ? 0.62f : 0.3f);
        ease(3, digs ? 1 : 0, 0.3f);
        ease(4, !isOnGround() && getVelocity().y > -0.9 && t == POUNCE ? getVelocity().y > 0 ? 1 : -1 : left > 0 && t == POUNCE ? -0.12f : 0, 0.35f);
        ease(5, s == LOST || s == STUNNED ? 1 : 0, 0.12f);
        ease(6, left > 0 && t == WHISK || whirl > 0 ? 1.6f : s == TRAILS ? 1 : 0.35f, 0.2f);
        lastTurn = turn;
        turn = whirl > 0 ? turn + 360f / 11 : 0;
        if (turn == 0) lastTurn = 0;
        ease(7, s == STUNNED ? 1 : 0, 0.15f);
    }

    private int was, strikes, whirl;
    /** Скільки вже обкрутився, поки мете хвостом. */
    public float turn, lastTurn;

    private void ease(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }
}
