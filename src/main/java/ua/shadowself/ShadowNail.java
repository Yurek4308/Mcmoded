package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Цвях у тінь: кинджал, кинутий не в моба, а в його тінь на землі. Доки він стирчить, той не відійде далі, ніж сягає його власна тінь.
 * Надвечір тіні довгі: влучити легше, зате й повід довший.
 */
public class ShadowNail extends Entity {
    /** Летить, стирчить у порожній землі, тримає чиюсь тінь, вертається до руки. */
    public static final int FLIES = 0, IDLE = 1, HOLDS = 2, BACK = 3;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ShadowNail.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> HOST = DataTracker.registerData(ShadowNail.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(ShadowNail.class, TrackedDataHandlerRegistry.INTEGER);
    /** Яку частку тіні прибито: 0 - коло самих ніг, 1 - маківка. */
    private static final TrackedData<Float> PART = DataTracker.registerData(ShadowNail.class, TrackedDataHandlerRegistry.FLOAT);
    private static final double SPEED = 1.7;
    private static final List<ShadowNail> ALL = new ArrayList<>();

    private Vec3d from = Vec3d.ZERO, to = Vec3d.ZERO;
    private int flown, left, blind, tugs;
    private Vec3d safe;
    /** Для екрана: наскільки натягнута тінь і коли влучив. */
    public float taut, lastTaut;
    public int stuckAt = -1;

    public ShadowNail(EntityType<? extends ShadowNail> type, World world) {
        super(type, world);
        ignoreCameraFrustum = true;
        setNoGravity(true);
        noClip = true;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STATE, FLIES);
        b.add(HOST, 0);
        b.add(OWNER, 0);
        b.add(PART, 0.5f);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    public float part() {
        return dataTracker.get(PART);
    }

    public LivingEntity host() {
        return getWorld().getEntityById(dataTracker.get(HOST)) instanceof LivingEntity l ? l : null;
    }

    public PlayerEntity owner() {
        return getWorld().getEntityById(dataTracker.get(OWNER)) instanceof PlayerEntity p ? p : null;
    }

    // ---- Кинути ----

    static int most(ShadowData d) {
        return 1 + (d.level >= 20 ? 1 : 0) + (d.level >= 40 ? 1 : 0);
    }

    static List<ShadowNail> of(ServerPlayerEntity p) {
        ALL.removeIf(Entity::isRemoved);
        List<ShadowNail> mine = new ArrayList<>();
        for (ShadowNail n : ALL) if (n.owner() == p && n.state() != BACK) mine.add(n);
        return mine;
    }

    /** Цвях, що тримає саме цього. */
    public static ShadowNail on(LivingEntity e) {
        for (ShadowNail n : ALL) if (!n.isRemoved() && n.state() == HOLDS && n.host() == e) return n;
        return null;
    }

    static void clear() {
        ALL.clear();
    }

    /** Чию тінь зачепить удар у цю точку: найближчий до гравця. */
    static LivingEntity shadowAt(ServerWorld w, Entity by, Vec3d at, double spare) {
        LivingEntity best = null;
        double near = 1e9;
        for (MobEntity e : w.getEntitiesByClass(MobEntity.class, net.minecraft.util.math.Box.of(at, 28, 18, 28), e -> may(e, by))) {
            if (Slant.along(e, at, spare) < 0) continue;
            double far = e.squaredDistanceTo(at);
            if (far < near) {
                near = far;
                best = e;
            }
        }
        return best;
    }

    private static boolean may(MobEntity e, Entity by) {
        return e.isAlive() && !(e instanceof ShadowEntity) && !(e instanceof Calm) && !e.isInvisible() && by.getVehicle() != e
                && !(e instanceof net.minecraft.entity.Tameable t && by.getUuid().equals(t.getOwnerUuid()));
    }

    private static BlockHitResult ground(ServerPlayerEntity p, double far) {
        Vec3d eye = p.getEyePos();
        return p.getWorld().raycast(new RaycastContext(eye, eye.add(p.getRotationVector().multiply(far)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
    }

    /**
     * Права кнопка кинджала. Дивишся на прибитого чи на сам цвях - висмикнеш; дивишся на чиюсь тінь - кинеш.
     * false - це звичайна мітка, не наша справа.
     */
    static boolean use(ServerPlayerEntity p, ShadowData d) {
        BlockHitResult hit = ground(p, 26);
        Vec3d at = hit.getPos();
        List<ShadowNail> mine = of(p);
        LivingEntity seen = ShadowLogic.lookTarget(p, p, 26);
        for (ShadowNail n : mine) if (n.state() == HOLDS && (seen != null && n.host() == seen || hit.getType() != HitResult.Type.MISS && n.squaredDistanceTo(at) < 1.1)) {
            n.tear(p, d);
            Special.rest(p, d, ShadowWeapon.DAGGER, 16);
            return true;
        }
        if (hit.getType() == HitResult.Type.MISS || hit.getSide().getOffsetY() <= 0) return false;
        // Дивиться просто на моба - це мітка, хоч під ним і лежить його тінь
        if (seen != null && seen.getBoundingBox().expand(0.1).raycast(p.getEyePos(), at).isPresent()) return false;
        LivingEntity e = shadowAt(p.getServerWorld(), p, at, 0.45);
        if (e == null) return false;
        if (!d.spend(8)) {
            ShadowLogic.say(p, "no_energy");
            return true;
        }
        if (mine.size() >= most(d)) mine.get(0).back(); // найстаріший вертається сам
        toss(p, at);
        Special.rest(p, d, ShadowWeapon.DAGGER, 14);
        return true;
    }

    static ShadowNail toss(ServerPlayerEntity p, Vec3d at) {
        ShadowNail n = new ShadowNail(ModEntities.NAIL, p.getServerWorld());
        n.dataTracker.set(OWNER, p.getId());
        n.from = p.getEyePos().add(p.getRotationVector().multiply(0.5)).add(Vec3d.fromPolar(0, p.getYaw() + 90).multiply(0.3)).subtract(0, 0.25, 0);
        n.to = at;
        n.refreshPositionAndAngles(n.from.x, n.from.y, n.from.z, p.getYaw(), p.getPitch());
        p.getServerWorld().spawnEntity(n);
        ALL.add(n);
        ShadowLogic.act(p, Act.THROW);
        ShadowLogic.sound(p, ModSounds.SWING, 1.6f);
        return n;
    }

    // ---- Щотіка ----

    /** Скільки ще тіків летіти від місця до місця. */
    private static int flight(Vec3d a, Vec3d b) {
        return Math.max(2, (int) Math.ceil(a.distanceTo(b) / SPEED));
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            lastTaut = taut;
            if (state() == HOLDS && stuckAt < 0 || state() == IDLE && stuckAt < 0) stuckAt = age;
            LivingEntity h = host();
            float want = 0;
            if (h != null && state() == HOLDS) {
                double far = Math.hypot(h.getX() - getX(), h.getZ() - getZ()), len = Slant.reach(h, Slant.of(getWorld(), h.getPos(), 1));
                want = (float) MathHelper.clamp((far / len - 0.7) / 0.3, 0, 1);
            }
            taut += (want - taut) * 0.3f;
            return;
        }
        if (!(owner() instanceof ServerPlayerEntity p) || !p.isAlive() || p.getWorld() != getWorld() || p.squaredDistanceTo(this) > 72 * 72) {
            discard();
            return;
        }
        ShadowData d = ShadowData.get(p);
        switch (state()) {
            case FLIES -> fly(p, d);
            case IDLE -> {
                if (--left <= 0) back();
            }
            case HOLDS -> hold(p, d);
            default -> {
                Vec3d hand = p.getPos().add(0, 1.1, 0), way = hand.subtract(getPos());
                if (way.length() < 1.9 || ++flown > 40) discard();
                else setPosition(getPos().add(way.normalize().multiply(1.8)));
            }
        }
    }

    private void fly(ServerPlayerEntity p, ShadowData d) {
        int all = flight(from, to);
        float t = Math.min(1, ++flown / (float) all);
        Vec3d at = from.lerp(to, t).add(0, MathHelper.sin(t * MathHelper.PI) * from.distanceTo(to) * 0.05, 0);
        setPosition(at);
        if (flown < all) return;
        ServerWorld w = p.getServerWorld();
        LivingEntity e = shadowAt(w, p, to, 0.35);
        ShadowLogic.sound(this, net.minecraft.sound.SoundEvents.ITEM_TRIDENT_HIT_GROUND, 1.7f);
        if (e == null) { // тінь утекла раніше, ніж кинджал долетів
            dataTracker.set(STATE, IDLE);
            left = 34;
            ShadowLogic.say(p, "nail_miss");
            return;
        }
        ShadowNail old = on(e);
        if (old != null && old != this) old.back();
        dataTracker.set(HOST, e.getId());
        dataTracker.set(PART, Math.max(0.12f, Slant.along(e, to, 0.4)));
        dataTracker.set(STATE, HOLDS);
        left = 200 + d.level * 6 + d.rank(ShadowWeapon.DAGGER) * 50;
        if (e.getMaxHealth() >= 100) left /= 3;
        safe = e.getPos();
        if (e.hasVehicle()) e.stopRiding();
        ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, to, 0.7f, 0, 24));
        ShadowLogic.sound(this, ModSounds.BIND, 1.25f);
        w.spawnParticles(ModParticles.DROP, to.x, to.y + 0.1, to.z, 10, 0.12, 0.1, 0.12, 0.12);
        ShadowLogic.say(p, "nailed", e.getDisplayName());
        Path.done(p, Path.NAIL);
        Lore.open(p, Lore.Page.NAIL);
        Lore.say(p, Lore.Line.NAIL);
        Seam.nailed(p, e);
        if (e instanceof Hollow h) h.strike(p, 4 + d.level * 0.2f, part() > 0.5f && part() < 0.82f, to);
    }

    private void hold(ServerPlayerEntity p, ShadowData d) {
        LivingEntity e = host();
        if (e == null || !e.isAlive() || --left <= 0) {
            back();
            return;
        }
        float[] way = Slant.of(getWorld(), e.getPos(), 1);
        if (way == null) { // світла більше нема, тож і прибивати нічого
            if (++blind > 50) {
                ShadowLogic.say(p, "nail_dark");
                back();
                return;
            }
        } else blind = 0;
        double len = way == null ? Slant.reach(e, new float[]{0, 1}) : Slant.reach(e, way);
        Vec3d off = e.getPos().subtract(getPos());
        double up = Math.max(0, Math.abs(off.y) - 1.4), far = Math.sqrt(off.x * off.x + off.z * off.z + up * up);
        if (far <= len) {
            safe = e.getPos();
            return;
        }
        if (far > len + 5) { // телепортувався: тінь лишилась тут, тож і він нікуди не подівся
            e.requestTeleport(safe.x, safe.y, safe.z);
            ShadowLogic.puff(e, 12);
        } else {
            Vec3d over = new Vec3d(off.x, off.y > 1.4 ? up : off.y < -1.4 ? -up : 0, off.z).multiply((len - far) / far);
            e.move(MovementType.SELF, over);
            Vec3d v = e.getVelocity(), out = new Vec3d(off.x, 0, off.z).normalize();
            double run = v.dotProduct(out);
            if (run > 0) v = v.subtract(out.multiply(run * 1.25));
            if (off.y > 1.4 && v.y > 0) v = new Vec3d(v.x, -0.08, v.z);
            e.setVelocity(v);
            e.velocityModified = true;
        }
        if (tugs-- <= 0) { // смикнувся на повідку
            tugs = 14;
            ShadowLogic.sound(this, ModSounds.HOOK, 0.6f + getWorld().random.nextFloat() * 0.15f);
            ((ServerWorld) getWorld()).spawnParticles(ModParticles.DROP, getX(), getY() + 0.1, getZ(), 3, 0.08, 0.05, 0.08, 0.06);
        }
    }

    /** Висмикнути: тінь рветься до цвяха, а за нею й той, хто її відкидає. */
    void tear(ServerPlayerEntity p, ShadowData d) {
        LivingEntity e = host();
        if (e != null && e.isAlive()) {
            Vec3d way = getPos().subtract(e.getPos()).multiply(1, 0, 1);
            double far = way.length();
            float pain = 6 + d.level * 0.24f + d.rank(ShadowWeapon.DAGGER) * 2;
            if (e instanceof Hollow h) h.strike(p, pain, false, getPos());
            else Skills.hit(p, e, pain);
            if (e.isAlive()) {
                double heavy = e.getMaxHealth() >= 100 ? 0.35 : 1;
                Vec3d v = far < 0.3 ? Vec3d.ZERO : way.multiply(Math.min(1.25, 0.35 + far * 0.16) / far * heavy);
                e.setVelocity(v.x, 0.26 * heavy, v.z);
                e.velocityModified = true;
                e.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, e.getMaxHealth() >= 100 ? 8 : 26, 0, false, false, false), p);
            }
            ShadowLogic.fx(e, Net.Fx.at(Net.FX_BURST, getPos().add(0, 0.2, 0), 1.4f, 0, 9));
            ShadowLogic.sound(this, ModSounds.SPLAT, 1.15f);
            Path.done(p, Path.NAIL_TEAR);
        }
        ShadowLogic.act(p, Act.HAUL);
        back();
    }

    void back() {
        if (state() == BACK) return;
        dataTracker.set(STATE, BACK);
        dataTracker.set(HOST, 0);
        flown = 0;
    }

    /** Для перевірки: скільки ще триматиме. */
    public int left() {
        return left;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 64 * 64;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
