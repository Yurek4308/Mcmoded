package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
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
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Тінь гравця: проходить крізь стіни, розвідує, повертається, охороняє або слухає прямого керування. */
public class ShadowEntity extends MobEntity {
    public enum Mode {SCOUT, RETURN, GUARD, DECOY, /** Служить комусь іншому: див. {@link Lent}. */ LENT}

    private static final TrackedData<Optional<UUID>> OWNER =
            DataTracker.registerData(ShadowEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    /** Скільки тіків тінь виростає з калюжі, перш ніж рушити. */
    public static final int RISE = 14;

    public Mode mode = Mode.SCOUT;
    private Vec3d center = Vec3d.ZERO, target = Vec3d.ZERO;
    /** Скільки тіків лишилось тимчасовій тіні, -1 - без обмеження. */
    private int limit = -1;
    private int life, steerTicks, returnTicks, attackCooldown;
    private int ores, chests, mobs, dangers, xpGiven;
    private BlockPos lastScan;
    private final Set<Long> seen = new HashSet<>();
    private final Set<Integer> seenMobs = new HashSet<>();

    public ShadowEntity(EntityType<? extends ShadowEntity> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER, Optional.empty());
    }

    public UUID ownerId() {
        return dataTracker.get(OWNER).orElse(null);
    }

    /** Випустити тінь. where - куди летіти на розвідку. */
    public static ShadowEntity release(ServerPlayerEntity p, ShadowData d, Mode mode, Vec3d where) {
        ServerWorld w = p.getServerWorld();
        ShadowEntity s = new ShadowEntity(ModEntities.SHADOW, w);
        s.dataTracker.set(OWNER, Optional.of(p.getUuid()));
        // Виростає перед гравцем, охоронець - одразу на своєму місці збоку
        Vec3d start = mode == Mode.GUARD ? p.getRootVehicle().getPos().add(Pack.spot(Pack.formation(d), guards(d), guards(d) + 1, p.getYaw(), 1, new float[1], 0)) : p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 25).multiply(2.4));
        s.refreshPositionAndAngles(start.x, start.y, start.z, p.getYaw(), 0);
        s.mode = mode;
        s.center = where;
        s.target = where;
        s.life = d.scoutLife();
        if (mode == Mode.GUARD || mode == Mode.LENT) {
            // Охоронець приходить зі зброєю, яку вже знає його власник
            java.util.List<ShadowWeapon> known = new ArrayList<>();
            for (ShadowWeapon k : ShadowWeapon.values()) if (k.level <= d.level && k != ShadowWeapon.BOW && k != ShadowWeapon.GAUNTLETS && k != ShadowWeapon.CHAIN) known.add(k);
            ShadowWeapon k = known.get(d.shadows.size() % known.size());
            s.equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.WEAPONS[k.ordinal()]));
        }
        w.spawnEntity(s);
        d.shadows.add(s);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, start, 1.1f, 0, 34));
        ShadowLogic.puff(s, 8);
        return s;
    }

    private static int guards(ShadowData d) {
        int n = 0;
        for (ShadowEntity s : d.shadows) if (s.mode == Mode.GUARD) n++;
        return n;
    }

    public ShadowEntity temporary(int ticks) {
        limit = ticks;
        return this;
    }

    // ---- Привид: нічого не штовхає і не отримує шкоди ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        return source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.damage(source, amount);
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
    protected void pushAway(Entity entity) {
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public void travel(Vec3d input) {
        if (isLogicalSideForUpdatingMovement()) move(MovementType.SELF, getVelocity());
    }

    // ---- Логіка ----

    @Override
    public void tick() {
        noClip = true;
        tickHandSwing();
        super.tick();
        if (getWorld() instanceof ServerWorld w) {
            serverTick(w);
        } else if (random.nextInt(4) == 0) {
            getWorld().addParticle(ModParticles.WISP, getParticleX(0.5), getY() + random.nextDouble(), getParticleZ(0.5), 0, 0, 0);
        }
    }

    /** Залетіла туди, де світ уже не живе, й застигла: повернути на край живого, і далі вона летить додому сама. */
    void stray(ServerPlayerEntity p) {
        if (mode == Mode.LENT || mode == Mode.DECOY || getWorld() != p.getWorld() || p.getServerWorld().shouldTickEntity(getBlockPos())) return;
        for (int i = 19; i >= 0; i--) {
            Vec3d at = p.getPos().lerp(getPos(), i / 20.0);
            if (i > 0 && !p.getServerWorld().shouldTickEntity(BlockPos.ofFloored(at))) continue;
            refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), getPitch());
            break;
        }
        if (mode == Mode.SCOUT) mode = Mode.RETURN;
    }

    private void serverTick(ServerWorld w) {
        UUID id = ownerId();
        ServerPlayerEntity owner = id == null ? null : w.getServer().getPlayerManager().getPlayer(id);
        if (owner == null || !owner.isAlive() || owner.getWorld() != w) {
            discard();
            return;
        }
        ShadowData d = ShadowData.get(owner);
        double range = d.scoutRange();
        if (limit >= 0 && --limit < 0) {
            if (mode == Mode.DECOY) Skills.burst(owner, getPos(), 4, 6 + d.level * 0.25f);
            vanish();
            return;
        }
        if (age < RISE && steerTicks == 0) {
            setVelocity(Vec3d.ZERO);
            return;
        }

        if (steerTicks > 0) {
            steerTicks--;
            scan(w, owner, d, false);
            return;
        }
        if (d.controlled == this) d.controlled = null;

        switch (mode) {
            case SCOUT -> {
                if (--life <= 0) mode = Mode.RETURN;
                Vec3d to = target.subtract(getPos());
                boolean arrived = to.length() < 1.2;
                if (arrived) {
                    // Долетіла: обшукує околиці точки
                    double r = 8 + d.level / 3.0;
                    Vec3d next = center.add((random.nextDouble() * 2 - 1) * r, (random.nextDouble() * 2 - 1) * r * 0.5, (random.nextDouble() * 2 - 1) * r);
                    Vec3d fromOwner = next.subtract(owner.getPos());
                    if (fromOwner.length() > range) next = owner.getPos().add(fromOwner.normalize().multiply(range));
                    target = new Vec3d(next.x, MathHelper.clamp(next.y, w.getBottomY() + 3, w.getTopY() - 3), next.z);
                    setVelocity(Vec3d.ZERO);
                } else {
                    flyTo(target, d.shadowSpeed());
                }
                scan(w, owner, d, arrived);
            }
            case RETURN -> {
                Vec3d home = owner.getPos();
                if (squaredDistanceTo(home) < 4 || ++returnTicks > 400) {
                    report(owner, d);
                } else {
                    flyTo(home, d.shadowSpeed() * 1.8);
                }
            }
            case GUARD, LENT -> guard(owner);
            case DECOY -> { // стоїть і дражнить усіх довкола
                setVelocity(Vec3d.ZERO);
                if (age % 10 == 0) {
                    for (MobEntity m : w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(18), m -> m instanceof Monster && !(m instanceof RebelShadow))) m.setTarget(this);
                }
            }
        }
    }

    // ---- Охоронець у зграї: куди стати й кого бити, вирішує Pack ----

    private Vec3d spot;
    private int shieldRest, dashing;
    /** Коли тінь знову покаже власний прийом. */
    int featRest = 40;

    /** Без перепочинку: для перевірки в грі. */
    public void eager() {
        featRest = 0;
    }

    private void guard(ServerPlayerEntity owner) {
        if (attackCooldown > 0) attackCooldown--;
        if (shieldRest > 0) shieldRest--;
        if (featRest > 0) featRest--;
        if (dashing > 0 && --dashing == 0) setVelocity(Vec3d.ZERO);
        if (spot == null) return;
        if (mode == Mode.GUARD && squaredDistanceTo(owner) > 56 * 56) leap(spot, owner.getYaw()); // відстала: виринає поруч
    }

    boolean ready() {
        return age >= RISE && steerTicks == 0 && !isRemoved();
    }

    boolean rested() {
        return ready() && attackCooldown == 0;
    }

    void rest(int ticks) {
        attackCooldown = ticks;
    }

    boolean mayShield() {
        return shieldRest == 0;
    }

    void shielded(int ticks) {
        shieldRest = ticks;
    }

    public Vec3d spot() {
        return spot;
    }

    /** Летить сама, не зважаючи на стрій: ривок, стрибок чи мить на місці. */
    void dash(Vec3d velocity, int ticks) {
        dashing = ticks;
        setVelocity(velocity);
    }

    boolean dashing() {
        return dashing > 0;
    }

    /** Іти на місце: розганяється й гальмує плавно, біля самого місця завмирає. */
    void march(Vec3d to, float yaw, double speed) {
        spot = to;
        if (!ready() || dashing > 0) return;
        Vec3d way = to.subtract(getPos());
        double len = way.length();
        Vec3d want = len < 0.04 ? Vec3d.ZERO : way.multiply(Math.min(speed, len * 0.42) / len);
        setVelocity(getVelocity().lerp(want, 0.45));
        // Далеко від місця дивиться, куди мчить, на місці - куди велить стрій
        float look = len > 1.4 ? (float) Math.toDegrees(Math.atan2(-way.x, way.z)) : yaw;
        face(getYaw() + MathHelper.wrapDegrees(look - getYaw()) * 0.34f, 0);
    }

    void gaze(LivingEntity t) {
        Vec3d to = t.getPos().subtract(getPos());
        if (to.horizontalLengthSquared() > 0.01) face((float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0);
    }

    /** Перетекти крізь тінь одразу на місце. */
    void leap(Vec3d to, float yaw) {
        ShadowLogic.puff(this, 6);
        refreshPositionAndAngles(to.x, to.y, to.z, yaw, 0);
        face(yaw, 0);
        setVelocity(Vec3d.ZERO);
        spot = to;
    }

    private void flyTo(Vec3d to, double speed) {
        Vec3d dir = to.subtract(getPos());
        double len = dir.length();
        if (len < 0.01) return;
        setVelocity(dir.multiply(Math.min(speed, len) / len));
        if (dir.horizontalLengthSquared() > 0.01) {
            face((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), 0);
        }
    }

    private void face(float yaw, float pitch) {
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
        setPitch(pitch);
    }

    public void steer(ServerPlayerEntity owner, float yaw, float pitch, int keys) {
        ShadowData d = ShadowData.get(owner);
        d.controlled = this;
        steerTicks = 10;
        if (mode == Mode.SCOUT) center = target = getPos();
        face(yaw, MathHelper.clamp(pitch, -90, 90));
        Vec3d look = Vec3d.fromPolar(pitch, yaw), side = Vec3d.fromPolar(0, yaw - 90), v = Vec3d.ZERO;
        if ((keys & 1) != 0) v = v.add(look);
        if ((keys & 2) != 0) v = v.subtract(look);
        if ((keys & 4) != 0) v = v.add(side);
        if ((keys & 8) != 0) v = v.subtract(side);
        if ((keys & 16) != 0) v = v.add(0, 1, 0);
        if ((keys & 32) != 0) v = v.add(0, -1, 0);
        if (v.y < 0 && getY() < getWorld().getBottomY() + 1 || v.y > 0 && getY() > getWorld().getTopY() + 8) v = v.multiply(1, 0, 1);
        // На межі дальності тінь тягне назад до власника
        Vec3d back = owner.getPos().subtract(getPos());
        if (back.length() > d.scoutRange()) {
            setVelocity(back.normalize().multiply(0.4));
            ShadowLogic.say(owner, "leash", (int) d.scoutRange());
            return;
        }
        setVelocity(v.lengthSquared() < 0.001 ? Vec3d.ZERO : v.normalize().multiply(d.shadowSpeed()));
    }

    // ---- Розвідка ----

    /** now - оглянути негайно: долетівши до точки, тінь не може її проґавити. */
    private void scan(ServerWorld w, ServerPlayerEntity owner, ShadowData d, boolean now) {
        if (!now && age % 10 != 0) return;
        int r = d.scanRadius();
        Scent only = Scent.of(owner.getOffHandStack()); // тримаєш у лівій руці злиток чи скриню - шукає саме таке

        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(r + 5), e -> !(e instanceof ShadowEntity) && (only == null || only.beast == null || e.getType() == only.beast))) {
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 200, 0, false, false), this);
            if (seenMobs.add(m.getId())) {
                if (m instanceof Monster) dangers++;
                else mobs++;
                giveXp(owner, d, 1);
            }
        }

        BlockPos c = getBlockPos();
        if (lastScan != null && lastScan.getSquaredDistance(c) < (now ? 1 : 9)) return;
        if (!w.isRegionLoaded(c.add(-r, -r, -r), c.add(r, r, r))) return;
        lastScan = c;

        List<Net.Mark> marks = new ArrayList<>();
        int lava = 0;
        for (BlockPos pos : BlockPos.iterate(c.add(-r, -r, -r), c.add(r, r, r))) {
            BlockState s = w.getBlockState(pos);
            if (s.isAir()) continue;
            int color;
            int kind;
            if (only != null) {
                if (only.blocks == null || !only.blocks.test(s)) continue;
                kind = only.ore ? 0 : 1;
                color = only.color(s);
            } else if (s.isIn(ConventionalBlockTags.ORES)) {
                kind = 0;
                color = oreColor(s.getBlock());
            } else if (s.getBlock() instanceof AbstractChestBlock<?> || s.getBlock() instanceof BarrelBlock || s.getBlock() instanceof ShulkerBoxBlock) {
                kind = 1;
                color = 0xFFA726;
            } else if (s.isOf(Blocks.SPAWNER) || s.isOf(Blocks.TRIAL_SPAWNER) || s.isOf(Blocks.TNT) || s.isOf(Blocks.SCULK_SHRIEKER)) {
                kind = 2;
                color = 0xFF1744;
            } else if (lava < 12 && s.getFluidState().isIn(FluidTags.LAVA) && w.isAir(pos.up())) {
                kind = 2;
                color = 0xFF5722;
            } else {
                continue;
            }
            if (!seen.add(pos.asLong())) continue;
            if (s.getFluidState().isIn(FluidTags.LAVA)) lava++;
            if (marks.size() >= 400) break;
            marks.add(new Net.Mark(pos.toImmutable(), color));
            if (kind == 0) ores++;
            else if (kind == 1) chests++;
            else dangers++;
            if (kind != 2) giveXp(owner, d, kind == 1 ? 3 : 1);
        }
        if (!marks.isEmpty()) {
            ServerPlayNetworking.send(owner, new Net.Marks(marks));
            Path.done(owner, Path.FIND);
        }
    }

    private void giveXp(ServerPlayerEntity owner, ShadowData d, int amount) {
        if (xpGiven >= 40) return; // стеля досвіду за один вихід
        xpGiven += amount;
        ShadowLogic.addXp(owner, d, amount);
    }

    static int oreColor(Block block) {
        String n = Registries.BLOCK.getId(block).getPath();
        if (n.contains("diamond")) return 0x4AEDD9;
        if (n.contains("debris") || n.contains("netherite")) return 0x9C5B4A;
        if (n.contains("emerald")) return 0x17DD62;
        if (n.contains("gold")) return 0xFCEE4B;
        if (n.contains("lapis")) return 0x345EC3;
        if (n.contains("redstone")) return 0xE53935;
        if (n.contains("copper")) return 0xE0734D;
        if (n.contains("iron")) return 0xD8AF93;
        if (n.contains("coal")) return 0x555555;
        return 0xE0E0E0;
    }

    private void report(ServerPlayerEntity owner, ShadowData d) {
        if (ores + chests + mobs + dangers > 0) {
            owner.sendMessage(Text.translatable("msg.shadowself.report", ores, chests, mobs, dangers).withColor(ShadowSelf.VIOLET), false);
        }
        vanish();
    }

    public void vanish() {
        ShadowLogic.puff(this, 14);
        if (mode != Mode.SCOUT) ShadowLogic.puddle(this, 0.9f, 20);
        discard();
    }
}
