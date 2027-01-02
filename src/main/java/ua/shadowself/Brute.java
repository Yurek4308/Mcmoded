package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Спільне для великих ворогів, кожен з яких приходить сам: замах, який видно, удар, перепочинок, зв'язки з кількох ударів, смуга здоров'я
 * й екранні настрої. Хто й чим б'є - справа нащадка.
 */
public abstract class Brute extends HostileEntity {
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Brute.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Brute.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Brute.class, TrackedDataHandlerRegistry.INTEGER);

    protected final Wits.Mind mind = new Wits.Mind(this);
    protected final Set<UUID> fought = new HashSet<>();
    protected ServerPlayerEntity prey;
    protected int inState, rest = 50, chain;
    protected boolean winded;
    private final ServerBossBar bar;
    private int idle;

    /** Замах, удар, далі власні настрої нащадка. */
    protected final float[] mood, lastMood;
    private int was;
    protected int blow = 99;

    protected Brute(EntityType<? extends Brute> type, World world, String name, BossBar.Color color, int moods) {
        super(type, world);
        setPersistent();
        bar = new ServerBossBar(Text.translatable("entity.shadowself." + name), color, BossBar.Style.PROGRESS);
        mood = new float[2 + moods];
        lastMood = new float[2 + moods];
        experiencePoints = 45;
    }

    // ---- Що в кожного своє ----

    /** Скільки тіків триває замах кожного прийому. */
    protected abstract int[] warn();

    /** Чим зараз може вдарити. */
    protected abstract void can(ServerWorld w, List<Integer> can, double far);

    protected abstract void strike(ServerWorld w, int trick, double far);

    /** Найдалі, звідки починає бій. */
    protected double reach() {
        return 16;
    }

    /** Має свій клопіт і зараз не б'ється. */
    protected boolean busy(ServerWorld w, List<ServerPlayerEntity> all) {
        return false;
    }

    protected void winds(ServerWorld w, int left) {
        if (left > 6) face(prey.getPos(), 14);
    }

    protected void walks(ServerWorld w, double far) {
        if (age % 7 != 0) return;
        if (far > 2.2 + getWidth() * 0.5) getNavigation().startMovingTo(prey, far > 9 ? 1.15 : 0.95);
        else getNavigation().stop();
    }

    protected void meets(ServerPlayerEntity p) {
    }

    /** Здолали: що кому за це. */
    protected void falls(ServerPlayerEntity p) {
    }

    protected float took(DamageSource source, float amount) {
        return amount;
    }

    /** До чого тягнеться власний настрій номер i. */
    protected float goal(int i) {
        return 0;
    }

    /** Чи не надто високо чи низько здобич. */
    protected boolean level(ServerPlayerEntity p) {
        return Math.abs(p.getY() - getY()) < 6;
    }

    /** Що показує смуга вгорі: звичайно здоров'я. */
    protected float shown() {
        return getHealth() / getMaxHealth();
    }

    protected void bars(BossBar.Color color) {
        bar.setColor(color);
    }

    protected int hold(int trick) {
        return 8;
    }

    /** Іде геть, щойно розвидниться. */
    protected boolean nocturnal() {
        return true;
    }

    protected String leaves() {
        return null;
    }

    // ---- Поява ----

    protected static <T extends Brute> T place(T b, ServerWorld w, Vec3d at, double life, double power, float yaw) {
        b.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(life);
        b.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(power);
        b.setHealth(b.getMaxHealth());
        Rules.harden(b, w);
        b.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        b.bodyYaw = b.headYaw = yaw;
        w.spawnEntity(b);
        return b;
    }

    /** Чи годиться мить: рівень, надворі, не зайнятий. every - раз на скільки днів. */
    static boolean time(ServerPlayerEntity p, ShadowData d, int level, int from, int to, int every, net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> last, int chance) {
        if (Wonder.off || d.level < level || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return false;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000, tod = w.getTimeOfDay() % 24000;
        return w.getRegistryKey() == World.OVERWORLD && w.getDifficulty() != Difficulty.PEACEFUL && tod >= from && tod <= to && w.isSkyVisible(p.getBlockPos().up()) && p.getAttachedOrElse(last, -9L) + every <= day && Wonder.may(p) && p.getRandom().nextInt(chance) == 0;
    }

    /** Рівне місце на такій відстані. */
    static Vec3d spot(ServerPlayerEntity p, int near, int more, BiPredicate<ServerWorld, net.minecraft.util.math.BlockPos> ok) {
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 14; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = near + p.getRandom().nextInt(more);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(net.minecraft.util.math.ChunkPos.toLong(x >> 4, z >> 4))) continue;
            int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            net.minecraft.util.math.BlockPos b = new net.minecraft.util.math.BlockPos(x, y, z);
            if (Math.abs(y - p.getY()) > 12 || !w.getFluidState(b.down()).isEmpty() || !w.getFluidState(b).isEmpty() || !ok.test(w, b)) continue;
            return Vec3d.ofBottomCenter(b);
        }
        return null;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    protected void state(int s) {
        inState = 0;
        dataTracker.set(STATE, s);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    /** Скільки гравців бачать смужку: для перевірки. */
    public int watched() {
        return bar.getPlayers().size();
    }

    public String plot() {
        return "state " + state() + " t" + inState + " trick " + trick() + " warn " + windup() + " rest " + rest + " hp " + Math.round(getHealth());
    }

    // ---- Бій ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        List<ServerPlayerEntity> all = Wits.party(this, 44);
        if (age % 10 == 0) {
            bar.setPercent(MathHelper.clamp(shown(), 0, 1));
            for (ServerPlayerEntity p : List.copyOf(bar.getPlayers())) if (p.squaredDistanceTo(this) > 50 * 50 || p.getWorld() != w) bar.removePlayer(p);
            for (ServerPlayerEntity p : all) {
                if (distanceTo(p) < 20 && fought.add(p.getUuid())) meets(p);
                if (fought.contains(p.getUuid())) bar.addPlayer(p);
            }
        }
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 400 || nocturnal() && w.isDay() && age > 2400 && state() == 0 && windup() == 0 && age % 20 == 0 && random.nextInt(16) == 0) {
            if (leaves() != null) for (ServerPlayerEntity p : all) ShadowLogic.say(p, leaves());
            ShadowLogic.puff(this, 24);
            discard();
            return;
        }
        mind.tick();
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || distanceTo(prey) > 46 || age % 80 == 0 && windup() == 0) prey = Wits.pick(this, 42, q -> fought.contains(q.getUuid()) ? 0 : 8);
        if (busy(w, all) || prey == null) return;
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        getLookControl().lookAt(prey, 30, 30);
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            winds(w, n);
            if (n == 0) {
                strike(w, trick(), far);
                after();
            }
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 48);
        }
        if (rest <= 0 && far < reach() && fought.contains(prey.getUuid()) && level(prey)) {
            List<Integer> can = new ArrayList<>();
            can(w, can, far);
            if (!can.isEmpty()) {
                int t = Sense.taste(mind, can, random);
                if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.06f)) {
                    chain = 2;
                    winded = true;
                    mind.opens(2);
                }
                start(t);
                return;
            }
        }
        walks(w, far);
    }

    protected void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(warn()[t] * (chain > 0 && winded ? 0.82f : 1))));
    }

    protected void after() {
        rest = Wits.rest(this, chain > 0 ? 10 : 44);
        mind.learns();
        mind.next();
        if (chain > 0) chain--;
    }

    /** Збити замах і зв'язку. */
    protected void breaks() {
        dataTracker.set(WINDUP, 0);
        chain = 0;
        mind.breaks();
    }

    public void wish(int t) {
        chain = 0;
        winded = false;
        rest = 0;
        if (prey == null) prey = Wits.pick(this, 42, q -> 0);
        if (prey != null) fought.add(prey.getUuid());
        start(t);
    }

    public void still(int ticks) {
        rest = ticks;
        chain = 0;
    }

    protected void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    protected Vec3d ahead() {
        return Vec3d.fromPolar(0, bodyYaw);
    }

    protected float power() {
        return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
    }

    protected boolean hurts(LivingEntity p, float part, double knock) {
        boolean hit = p.damage(getDamageSources().mobAttack(this), power() * part);
        if (hit && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        return hit;
    }

    /** Удар по дузі перед собою: wide - півкута в градусах. */
    protected void arc(ServerWorld w, double far, float wide, float part, double knock) {
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), far + 1)) {
            Vec3d t = p.getPos().subtract(getPos());
            double d = t.horizontalLength();
            if (d > far || t.y > getHeight() || t.y < -2 || d > 0.8 && Math.abs(MathHelper.wrapDegrees(Fauna.bearing(t.x, t.z) - bodyYaw)) > wide) continue;
            hurts(p, part, knock);
        }
    }

    protected void fling(ServerPlayerEntity p, Vec3d v) {
        p.setVelocity(v);
        p.velocityModified = true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL) || source.getAttacker() == this && !selfish) return false;
        if (source.getAttacker() instanceof ServerPlayerEntity p) fought.add(p.getUuid());
        return super.damage(source, mind.hurts(took(source, amount)));
    }

    /** Сам себе зараз б'є, і це не помилка. */
    protected boolean selfish;

    // ---- Дрібниці ----

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        for (ServerPlayerEntity p : Wits.party(this, 44)) if (fought.contains(p.getUuid())) falls(p);
        gives();
    }

    /** Що лишає по собі. */
    protected void gives() {
        dropStack(new ItemStack(ModItems.ESSENCE, 4 + random.nextInt(3)));
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
    }

    /** Відійшов, помер або телепортувався далеко: смужка не має залипати на екрані. */
    @Override
    public void onStoppedTrackingBy(net.minecraft.server.network.ServerPlayerEntity p) {
        super.onStoppedTrackingBy(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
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

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int n = windup();
        if (was > 0 && n == 0) blow = 0;
        else if (blow < 99) blow++;
        was = n;
        mood[0] += ((n > 0 ? 1 : 0) - mood[0]) * (n > 0 ? 0.24f : 0.6f);
        boolean on = blow < hold(trick());
        mood[1] += ((on ? 1 : 0) - mood[1]) * (on ? 0.6f : 0.2f);
        for (int i = 2; i < mood.length; i++) mood[i] += (goal(i - 2) - mood[i]) * 0.16f;
    }
}
