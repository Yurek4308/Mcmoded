package ua.shadowself;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Снаряд тіні: стріла лука або кинуте копйо. */
public class ShadowBolt extends ThrownItemEntity {
    private static final TrackedData<Integer> KIND = DataTracker.registerData(ShadowBolt.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> HOST = DataTracker.registerData(ShadowBolt.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Vector3f> FACING = DataTracker.registerData(ShadowBolt.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final int SOUL = 1, HEAVY = 2, STUCK = 4, SKULL = 8, LUMP = 16, FLASK = 32, CROW = 64, BLADE = 128, BEAD = 256, JUNK = 512 << 4;
    /** Скільки застрягле копйо чекає на господаря. */
    private static final int WAITS = 170;
    private float damage = 4;
    private final Mastery.Cast cast = Mastery.now;
    private int bindTicks;
    /** Радіус і сила вибуху, павутина, вогонь, блискавка, самонаведення. */
    public float boom, boomDamage, web;
    public boolean fire, thunder;
    public LivingEntity homing;
    /** Душа з коси: летить крізь стіни до своєї цілі й лікує господаря. */
    private boolean soul;
    public float heal;
    /** Скількох ворогів стріла пройде наскрізь. */
    public int pierce;
    private boolean through;
    private final Set<Entity> pierced = new HashSet<>();
    /** Копйо, що лишається там, куди влучило. */
    public boolean anchor;
    private int waited;

    public ShadowBolt(EntityType<? extends ShadowBolt> type, World world) {
        super(type, world);
    }

    public ShadowBolt(LivingEntity owner, World world, float damage, int bindTicks) {
        super(ModEntities.BOLT, owner, world);
        this.damage = Mastery.hard(damage) * (owner instanceof ServerPlayerEntity p ? Skills.power(p) * (Abyss.get(p).has(AbyssLand.VILHA) ? 1.15f : 1) : 1);
        this.bindTicks = bindTicks;
        // Снаряд того ж кольору, що й зброя господаря
        if (owner instanceof ServerPlayerEntity p) setItem(ShadowWeaponItem.tinted(new ItemStack(ModItems.BOLT), ShadowData.stage(ShadowData.get(p).level)));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(KIND, 0);
        b.add(HOST, 0);
        b.add(FACING, new Vector3f(0, 0, 1));
    }

    private void kind(int flag) {
        dataTracker.set(KIND, dataTracker.get(KIND) | flag);
    }

    public boolean isSoul() {
        return (dataTracker.get(KIND) & SOUL) != 0;
    }

    public boolean isHeavy() {
        return (dataTracker.get(KIND) & HEAVY) != 0;
    }

    public boolean isStuck() {
        return (dataTracker.get(KIND) & STUCK) != 0;
    }

    public boolean isSkull() {
        return (dataTracker.get(KIND) & SKULL) != 0;
    }

    /** Череп Візера: летить рівно, а де лусне, там усе вʼяне. */
    void skull() {
        kind(SKULL);
        setNoGravity(true);
    }

    public boolean isLump() {
        return (dataTracker.get(KIND) & LUMP) != 0;
    }

    /** Брила рідини: летить дугою й сама нікого не ранить, бʼє місце, куди вона впаде. */
    void becomeLump() {
        kind(LUMP);
        through = true;
    }

    /** Намистина з рахівниці: котиться землею, куди її ведуть. */
    public boolean isBead() {
        return (dataTracker.get(KIND) & BEAD) != 0;
    }

    void becomeBead() {
        kind(BEAD);
        through = true;
        setNoGravity(true);
    }

    /** Чужий клинок, що летить і крутиться млином. */
    public boolean isBlade() {
        return (dataTracker.get(KIND) & BLADE) != 0;
    }

    void becomeBlade(ItemStack s) {
        kind(BLADE);
        through = true;
        setItem(s.copy());
        setNoGravity(true);
    }

    /** Мотлох із мішка Ходульника: справжня річ, що летить і перекидається. */
    public boolean isJunk() {
        return (dataTracker.get(KIND) & JUNK) != 0;
    }

    void becomeJunk(ItemStack s) {
        kind(JUNK);
        through = true;
        setItem(s);
    }

    public boolean isCrow() {
        return (dataTracker.get(KIND) & CROW) != 0;
    }

    /** Ворона з рукава Опудала: летить, куди її поведуть. */
    void becomeCrow() {
        kind(CROW);
        setNoGravity(true);
    }

    public boolean isFlask() {
        return (dataTracker.get(KIND) & FLASK) != 0;
    }

    /** Що в пляшці. */
    public Brew.Potion brew() {
        return Brew.Potion.values()[(dataTracker.get(KIND) >> 8 & 15) % Brew.Potion.values().length];
    }

    /** Зілля відьми: летить дугою й розбивається. */
    void becomeFlask(Brew.Potion what) {
        kind(FLASK | what.ordinal() << 8);
    }

    /** Ця тінь уже не стріла, а душа. */
    void becomeSoul(float heal) {
        soul = true;
        this.heal = heal;
        kind(SOUL);
    }

    public void setHeavy(boolean heavy) {
        if (heavy) kind(HEAVY);
    }

    /** Куди дивиться вістря. */
    public Vec3d facing() {
        if (isStuck() || getVelocity().lengthSquared() < 1e-4) return new Vec3d(dataTracker.get(FACING));
        return getVelocity().normalize();
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.BOLT;
    }

    @Override
    protected double getGravity() {
        return isLump() || isFlask() ? 0.05 : 0.015;
    }

    @Override
    public void tick() {
        if (isStuck()) {
            waiting();
            return;
        }
        if (!getWorld().isClient) {
            if (pierce > 0) through = true;
            if (through && !isLump()) sweep();
            if (isRemoved()) return;
        }
        super.tick();
        if (getWorld().isClient) return; // слід малює client/Wakes
        if (getWorld() instanceof ServerWorld w && !w.shouldTickEntity(getBlockPos())) { // за краєм живого світу висіла б там довіку
            discard();
            return;
        }
        if (age > (anchor ? 60 : 200)) {
            discard();
        } else if (homing != null && age > (soul ? 7 : 12)) {
            if (!homing.isAlive()) homing = null;
            else setVelocity(getVelocity().multiply(0.82).add(homing.getPos().add(0, homing.getHeight() * 0.6, 0).subtract(getPos()).normalize().multiply(soul ? 0.34 : 0.42)));
        }
    }

    /** Копйо стримить у стіні чи у ворогові й чекає, поки господар перенесеться. */
    private void waiting() {
        baseTick();
        setVelocity(Vec3d.ZERO);
        Entity host = dataTracker.get(HOST) == 0 ? null : getWorld().getEntityById(dataTracker.get(HOST) - 1);
        if (host != null && host.isAlive()) {
            Vec3d at = host.getPos().add(0, host.getHeight() * 0.6, 0).subtract(facing().multiply(host.getWidth() * 0.35));
            setPosition(at);
        }
        if (getWorld().isClient) {
            if (age % 4 == 0) getWorld().addParticle(ModParticles.WISP, getX(), getY() + 0.15, getZ(), 0, 0.02, 0);
        } else if (++waited > WAITS || !(getOwner() instanceof ServerPlayerEntity p) || !p.isAlive() || p.getWorld() != getWorld()) discard();
    }

    private void stick(Vec3d at, Entity host) {
        Vec3d dir = facing();
        dataTracker.set(FACING, dir.toVector3f());
        dataTracker.set(HOST, host == null ? 0 : host.getId() + 1);
        kind(STUCK);
        setNoGravity(true);
        setVelocity(Vec3d.ZERO);
        setPosition(at.subtract(dir.multiply(0.25)));
        velocityDirty = velocityModified = true;
        ShadowLogic.sound(this, ModSounds.SPIKES, 1.3f);
        if (getOwner() instanceof ServerPlayerEntity p) {
            ShadowLogic.say(p, "stuck");
            // Пробуджене копйо сковує всіх, хто стоїть поруч
            if (ShadowData.get(p).rank(ShadowWeapon.JAVELIN) >= 2) for (LivingEntity e : ShadowLogic.enemies(p, at, 3)) Skills.hold(p, e, 40);
        }
    }

    /** Стріла, що пробиває: за тік вона минає кількох, тому перевіряється весь її шлях. */
    private void sweep() {
        Vec3d from = getPos(), to = from.add(getVelocity());
        HitResult wall = getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        Vec3d end = wall.getType() == HitResult.Type.MISS ? to : wall.getPos();
        List<LivingEntity> list = getWorld().getEntitiesByClass(LivingEntity.class, new Box(from, end).expand(1), e -> !pierced.contains(e) && reaches(e));
        list.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(from)));
        for (LivingEntity e : list) {
            Box box = e.getBoundingBox().expand(0.35);
            if (!box.contains(from) && box.raycast(from, end).isEmpty()) continue;
            pierced.add(e);
            onEntityHit(new EntityHitResult(e));
            if (getOwner() instanceof ServerPlayerEntity p) ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, e.getPos().add(0, e.getHeight() * 0.6, 0), isHeavy() ? 1.3f : 0.8f, 0, 8));
            if (pierce-- <= 0) {
                discard();
                return;
            }
        }
    }

    @Override
    protected boolean canHit(Entity e) {
        if (through || soul && e != homing && homing != null) return false;
        return reaches(e);
    }

    /** Свої не заважають: крізь тіні пролітає наскрізь, а бунтівна тінь і тіні розлому не ранять одна одну. */
    private boolean reaches(Entity e) {
        Entity owner = getOwner();
        return super.canHit(e) && e != owner && !(e instanceof ShadowBolt) && !(owner instanceof RebelShadow && e instanceof RebelShadow) && !(owner instanceof RiftShade && e instanceof RiftLord) && !(owner instanceof RiftShade && e instanceof RiftShade)
                && !(owner instanceof ServerPlayerEntity p && e instanceof ShadowEntity s && p.getUuid().equals(s.ownerId()));
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (isFlask()) return; // усе робить саме зілля
        if (getWorld().isClient) return;
        if (hit.getEntity() instanceof LivingEntity e) e.timeUntilRegen = 0; // щоб віяло влучало всіма снарядами
        float was = hit.getEntity() instanceof LivingEntity e ? e.getHealth() : 0;
        hit.getEntity().damage(getDamageSources().thrown(this, getOwner()), damage);
        if (hit.getEntity() instanceof LivingEntity e && getOwner() instanceof ServerPlayerEntity p && was > e.getHealth()) Mastery.with(cast, () -> Mastery.landed(p, e, damage));
        if (hit.getEntity() instanceof LivingEntity e && getOwner() instanceof ServerPlayerEntity p && p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) {
            Limbs.strike(p, ShadowData.get(p), e, w.weapon, isHeavy(), Agile.NONE, isSoul() ? 0.4f : 1);
            if (!isSoul() && !isSkull()) Wrath.struck(p, ShadowData.get(p), e, w.weapon, isHeavy());
        }
        if (fire) hit.getEntity().setOnFireFor(5);
        if (heal > 0 && getOwner() instanceof ServerPlayerEntity p) p.heal(heal);
        if (bindTicks > 0 && hit.getEntity() instanceof LivingEntity target) {
            target.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, bindTicks));
        }
    }

    @Override
    protected void onCollision(HitResult hit) {
        if (soul && hit instanceof BlockHitResult) return; // душі стіни не тримають
        super.onCollision(hit);
        if (getWorld().isClient) return;
        if (isFlask()) {
            if (getOwner() instanceof ServerPlayerEntity p) Brew.burst(p, hit.getPos(), hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity l ? l : null, brew());
            discard();
            return;
        }
        if (anchor) {
            stick(hit.getPos(), hit instanceof EntityHitResult e && e.getEntity().isAlive() ? e.getEntity() : null);
            return;
        }
        if (getOwner() instanceof ServerPlayerEntity p) {
            Vec3d at = hit.getPos();
            if (hit instanceof BlockHitResult) Hollow.point(p, at, damage);
            Mastery.with(cast, () -> {
                if (boom > 0) Skills.burst(p, at, boom, boomDamage);
                if (isSkull()) for (LivingEntity e : ShadowLogic.enemies(p, at, boom)) e.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.WITHER, 100, 1), p);
            });
            if (thunder) Skills.lightning(p.getServerWorld(), at);
            if (web > 0) Mastery.with(cast, () -> {
                for (LivingEntity e : ShadowLogic.enemies(p, at, web)) Skills.hold(p, e, 90);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, web * 0.8f, 0, 60));
            });
        }
        discard();
    }
}
