package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Порожня повітряна куля. Сідає на поле сама, кошик теплий, а людей нема. Сядеш, і понесе до острова на хмарі. */
public class Balloon extends Entity {
    /** Сідає; чекає на полі; несе вгору; стоїть біля острова; везе назад; летить геть. */
    public static final int COMES = 0, STANDS = 1, RISES = 2, HOLDS = 3, BACK = 4, LEAVES = 5;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Balloon.class, TrackedDataHandlerRegistry.INTEGER), SEED = DataTracker.registerData(Balloon.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    private Vec3d home = Vec3d.ZERO, dock = Vec3d.ZERO, step = Vec3d.ZERO, pace = Vec3d.ZERO;
    private BlockPos isle;
    private int since, empty;
    private boolean built, visited;
    private List<ServerPlayerEntity> aboard = List.of();
    /** Для екрана: наскільки горить пальник і куди хилить вітром. */
    public float fire, lastFire, tilt, lastTilt;

    public Balloon(EntityType<? extends Balloon> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("balloon_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    /** at - де сяде. */
    public static Balloon create(ServerWorld w, Vec3d at, double high) {
        Balloon b = new Balloon(ModEntities.BALLOON, w);
        b.home = at;
        b.dataTracker.set(SEED, w.random.nextInt(1000));
        b.refreshPositionAndAngles(at.x + 9, at.y + high, at.z + 5, w.random.nextInt(360), 0);
        w.spawnEntity(b);
        return b;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STATE, 0);
        b.add(SEED, 0);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        since = 0;
        dataTracker.set(STATE, s);
    }

    public int seed() {
        return dataTracker.get(SEED);
    }

    public BlockPos isle() {
        return isle;
    }

    public Vec3d dock() {
        return step;
    }

    /** Для перевірки: не чекати. */
    public void hurry() {
        since += 9999;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 200 != 117 || Wonder.off || d.level < 5 || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000, tod = w.getTimeOfDay() % 24000;
        if (w.getRegistryKey() != World.OVERWORLD || tod < 800 || tod > 9500 || w.isRaining() || !w.isSkyVisible(p.getBlockPos().up()) || p.getAttachedOrElse(last, -9L) + 9 > day || !Wonder.may(p) || p.getRandom().nextInt(38) != 0) return;
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(p.getYaw() + p.getRandom().nextInt(120) - 60), r = 20 + p.getRandom().nextInt(18);
            BlockPos at = BlockPos.ofFloored(p.getX() - Math.sin(a) * r, 0, p.getZ() + Math.cos(a) * r);
            at = at.withY(w.getTopY(Heightmap.Type.MOTION_BLOCKING, at.getX(), at.getZ()));
            if (Math.abs(at.getY() - p.getY()) > 12 || !meadow(w, at)) continue;
            p.setAttached(last, day);
            create(w, Vec3d.ofBottomCenter(at), 46);
            ShadowLogic.say(p, "balloon");
            return;
        }
    }

    /** Рівна галявина просто неба. */
    private static boolean meadow(ServerWorld w, BlockPos at) {
        for (int x = -3; x <= 3; x += 1) for (int z = -3; z <= 3; z += 1) {
            int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING, at.getX() + x, at.getZ() + z);
            if (Math.abs(y - at.getY()) > (Math.abs(x) + Math.abs(z) < 3 ? 0 : 1) || !w.getFluidState(new BlockPos(at.getX() + x, y - 1, at.getZ() + z)).isEmpty()) return false;
        }
        return w.getBlockState(at.down()).isSolidBlock(w, at.down());
    }

    // ---- Політ ----

    /** До цілі рівно, з розгоном і м'яким гальмуванням. Повертає true, коли на місці. */
    private boolean flies(Vec3d to, double most) {
        Vec3d go = to.subtract(getPos());
        double far = go.length(), want = Math.min(most, 0.03 + far * 0.035);
        if (far < 0.06) {
            setPosition(to);
            pace = Vec3d.ZERO;
            return true;
        }
        pace = pace.add(go.normalize().multiply(want).subtract(pace).multiply(0.06));
        if (pace.length() > far) pace = go;
        setPosition(getPos().add(pace));
        return false;
    }

    private List<ServerPlayerEntity> riders() {
        List<ServerPlayerEntity> all = new ArrayList<>();
        for (Entity e : getPassengerList()) if (e instanceof ServerPlayerEntity p) all.add(p);
        return all;
    }

    private List<ServerPlayerEntity> guests(ServerWorld w) {
        List<ServerPlayerEntity> all = new ArrayList<>();
        if (isle != null) for (ServerPlayerEntity p : w.getPlayers()) if (!p.isSpectator() && p.isAlive() && p.getPos().subtract(Vec3d.ofCenter(isle)).horizontalLength() < 24 && p.getY() > isle.getY() - 12) all.add(p);
        return all;
    }

    @Override
    public void tick() {
        super.tick();
        since++;
        if (getWorld().isClient) {
            lastFire = fire;
            lastTilt = tilt;
            boolean burns = state() == RISES || state() == LEAVES || state() == BACK && age % 60 < 20 || age % 130 < 16;
            fire += ((burns ? 1 : 0) - fire) * 0.16f;
            tilt += (MathHelper.clamp((float) new Vec3d(getX() - prevX, 0, getZ() - prevZ).length() * 0.5f, 0, 0.2f) - tilt) * 0.05f;
            if (burns && age % 9 == 0) getWorld().playSound(getX(), getY() + 3, getZ(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.NEUTRAL, 0.35f, 0.5f, false);
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        List<ServerPlayerEntity> now = riders();
        for (ServerPlayerEntity p : aboard) if (!now.contains(p) && !p.isRemoved() && p.getY() - w.getTopY(Heightmap.Type.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) > 6) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 60, 0, false, false)); // випав: донесе пір'їною
        aboard = now;
        for (ServerPlayerEntity p : now) p.fallDistance = 0;
        switch (state()) {
            case COMES -> {
                if (flies(home, 0.34)) {
                    state(STANDS);
                    w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BAMBOO_WOOD_PLACE, SoundCategory.NEUTRAL, 1.4f, 0.6f);
                    for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(this) < 48 * 48) ShadowLogic.say(p, "balloon_down");
                }
            }
            case STANDS -> {
                if (now.isEmpty()) {
                    boolean waited = visited && !guests(w).isEmpty();
                    if (since > (waited ? 100 : visited ? 20 * 20 : 20 * 210)) {
                        if (waited) {
                            state(RISES);
                            return;
                        }
                        ends(w);
                        state(LEAVES);
                    }
                    empty = 0;
                    return;
                }
                if (++empty < 60) return;
                empty = 0;
                if (!visited && !plans(w)) {
                    for (ServerPlayerEntity p : now) ShadowLogic.say(p, "balloon_sky");
                    removeAllPassengers();
                    state(LEAVES);
                    return;
                }
                for (ServerPlayerEntity p : now) ShadowLogic.say(p, "balloon_up");
                state(RISES);
            }
            case RISES -> {
                boolean low = getY() < home.y + 15 && since < 400;
                if (!built && getY() > Islet.TOP - 90) raises(w);
                if (since % 20 == 0) w.getChunkManager().addTicket(ChunkTicketType.PORTAL, new ChunkPos(isle), 3, isle);
                if (!flies(low ? new Vec3d(home.x, home.y + 16, home.z) : dock, low ? 0.3 : 0.85) || low) return;
                if (!built) raises(w);
                state(HOLDS);
                visited = true;
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BELL_USE, SoundCategory.NEUTRAL, 1.2f, 1.3f);
                for (ServerPlayerEntity p : now) {
                    p.stopRiding();
                    p.teleport(w, step.x, step.y, step.z, p.getYaw(), p.getPitch());
                    ShadowLogic.say(p, "balloon_isle");
                    Path.done(p, Path.BALLOON);
                    Lore.open(p, Lore.Page.BALLOON);
                    Lore.say(p, Lore.Line.BALLOON);
                }
                aboard = List.of();
            }
            case HOLDS -> {
                flies(dock, 0.1);
                List<ServerPlayerEntity> there = guests(w);
                if (now.isEmpty()) {
                    empty = there.isEmpty() ? empty + 1 : 0;
                    if (empty > 120) {
                        ends(w);
                        state(LEAVES);
                    } else if (since == 20 * 60 * 11) for (ServerPlayerEntity p : there) ShadowLogic.say(p, "balloon_melts");
                    else if (since > 20 * 60 * 13) {
                        ends(w);
                        state(LEAVES);
                    }
                    return;
                }
                boolean all = now.size() >= there.size();
                if (++empty < (all ? 50 : 200)) return;
                empty = 0;
                for (ServerPlayerEntity p : now) ShadowLogic.say(p, "balloon_back");
                state(BACK);
            }
            case BACK -> {
                Vec3d above = new Vec3d(home.x, home.y + 16, home.z);
                boolean high = getY() > home.y + 17 || getPos().subtract(home).horizontalLength() > 1;
                if (!flies(high ? above : home, high ? 0.85 : 0.24) || high) return;
                state(STANDS);
                empty = 0;
                removeAllPassengers();
                aboard = List.of();
                for (ServerPlayerEntity p : now) ShadowLogic.say(p, "balloon_home");
            }
            default -> {
                pace = pace.add(new Vec3d(0.05, 0.3, 0.03).subtract(pace).multiply(0.03));
                setPosition(getPos().add(pace));
                if (since > 400 || getY() > 330) discard();
            }
        }
    }

    /** Де буде острів: угорі, трохи збоку. */
    private boolean plans(ServerWorld w) {
        for (int i = 0; i < 14; i++) {
            double a = random.nextDouble() * MathHelper.TAU, r = 46 + random.nextInt(20);
            BlockPos c = BlockPos.ofFloored(home.x + Math.cos(a) * r, Islet.TOP + random.nextInt(14), home.z + Math.sin(a) * r);
            w.getChunk(c);
            if (!Islet.free(w, c)) continue;
            isle = c;
            side = Direction.getFacing(home.x - c.getX(), 0, home.z - c.getZ());
            if (side.getAxis().isVertical()) side = Direction.NORTH;
            dock = Vec3d.ofBottomCenter(c.offset(side, 16)).add(0, 0.4, 0);
            step = Vec3d.ofBottomCenter(c.offset(side, 10).up());
            return true;
        }
        return false;
    }

    private Direction side = Direction.NORTH;

    private void raises(ServerWorld w) {
        built = true;
        step = Islet.build(w, isle, side, random.nextInt(3), random);
    }

    private void ends(ServerWorld w) {
        if (built && isle != null) Islet.clear(w, isle);
        built = false;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient && reason.shouldDestroy()) ends((ServerWorld) getWorld());
        super.remove(reason);
    }

    // ---- Кошик ----

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (state() != STANDS && state() != HOLDS || player.hasVehicle() || player.isSneaking()) return ActionResult.PASS;
        if (!getWorld().isClient) player.startRiding(this);
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengerList().size() < 4 && passenger instanceof LivingEntity;
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        int i = getPassengerList().indexOf(passenger), n = getPassengerList().size();
        double a = n < 2 ? 0 : i * MathHelper.TAU / n, r = n < 2 ? 0 : 0.42;
        updater.accept(passenger, getX() + Math.cos(a) * r, getY() + 0.22, getZ() + Math.sin(a) * r);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        if (state() == HOLDS) return step;
        Vec3d at = getPos().add(Vec3d.fromPolar(0, passenger.getYaw()).multiply(1.5));
        return getWorld().getBlockState(BlockPos.ofFloored(at)).isOf(Blocks.AIR) ? at : getPos().add(0, 0.5, 0);
    }

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 240 * 240;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) discard();
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
