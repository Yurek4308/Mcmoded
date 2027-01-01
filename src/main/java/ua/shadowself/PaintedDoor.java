package ua.shadowself;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Намальовані двері. Лежать просто на стіні, пласкі, мов крейда, але відчиняються. За одними завжди другі: що ввійде тут, вийде там.
 * Змиває їх лише вода. Нема стіни - нема й дверей.
 */
public class PaintedDoor extends Entity {
    private static final TrackedData<Integer> AJAR = DataTracker.registerData(PaintedDoor.class, TrackedDataHandlerRegistry.INTEGER), HUE = DataTracker.registerData(PaintedDoor.class, TrackedDataHandlerRegistry.INTEGER), WET = DataTracker.registerData(PaintedDoor.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> TWIN = DataTracker.registerData(PaintedDoor.class, TrackedDataHandlerRegistry.BOOLEAN);
    public static final int WIDE = 16;
    /** Кого щойно випустили: щоб не затягло назад. */
    private static final Map<UUID, Integer> THROUGH = new HashMap<>();

    private Direction side = Direction.NORTH;
    private UUID twin, owner;
    private BlockPos twinAt;
    private Direction twinSide = Direction.NORTH;
    private int life = -1;

    public PaintedDoor(EntityType<? extends PaintedDoor> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static void clear() {
        THROUGH.clear();
    }

    /** foot - порожня клітинка перед стіною, side - куди дивляться двері (від стіни). life - скільки тіків житиме; -1 - поки не змиють. */
    static PaintedDoor paint(ServerWorld w, BlockPos foot, Direction side, UUID owner, int hue, int life) {
        PaintedDoor d = new PaintedDoor(ModEntities.PAINTED_DOOR, w);
        d.side = side;
        d.owner = owner;
        d.life = life;
        d.dataTracker.set(HUE, hue);
        Vec3d at = Vec3d.ofBottomCenter(foot).subtract(Vec3d.of(side.getVector()).multiply(0.47));
        d.refreshPositionAndAngles(at.x, foot.getY() + floor(w, foot), at.z, side.asRotation(), 0);
        w.spawnEntity(d);
        w.playSound(null, at.x, at.y + 1, at.z, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundCategory.BLOCKS, 1, 0.8f);
        return d;
    }

    private static double floor(ServerWorld w, BlockPos foot) {
        double y = w.getBlockState(foot).getCollisionShape(w, foot).getMax(Direction.Axis.Y);
        return Double.isInfinite(y) || y < 0 ? 0 : Math.min(0.5, y);
    }

    /** Чи стане тут двері: рівна стіна на два блоки й місце перед нею. */
    static boolean fits(ServerWorld w, BlockPos foot, Direction side) {
        for (int i = 0; i < 2; i++) {
            BlockPos at = foot.up(i), back = at.offset(side.getOpposite());
            if (!w.getBlockState(back).isSideSolidFullSquare(w, back, side) || !w.getFluidState(at).isEmpty()) return false;
            if (!w.getBlockState(at).getCollisionShape(w, at).isEmpty() && !(i == 0 && w.getBlockState(at).getCollisionShape(w, at).getMax(Direction.Axis.Y) < 0.6)) return false;
        }
        BlockPos under = foot.down();
        if (w.getBlockState(under).getCollisionShape(w, under).isEmpty()) return false;
        return w.getEntitiesByClass(PaintedDoor.class, new Box(foot).stretch(0, 1, 0).contract(0.1), e -> true).isEmpty();
    }

    void link(PaintedDoor o) {
        twin = o.getUuid();
        twinAt = o.getBlockPos();
        twinSide = o.side;
        dataTracker.set(TWIN, true);
        o.twin = getUuid();
        o.twinAt = getBlockPos();
        o.twinSide = side;
        o.dataTracker.set(TWIN, true);
    }

    public Direction side() {
        return getWorld().isClient ? Direction.fromRotation(getYaw()) : side;
    }

    UUID owner() {
        return owner;
    }

    /** Скільки ще стоятимуть прочинені. */
    public int ajar() {
        return dataTracker.get(AJAR);
    }

    public int hue() {
        return dataTracker.get(HUE);
    }

    /** Наскільки вже змиті: від 0 до 20. */
    public int wet() {
        return dataTracker.get(WET);
    }

    public boolean linked() {
        return dataTracker.get(TWIN);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(AJAR, 0);
        b.add(HUE, 0xE8D8FF);
        b.add(WET, 0);
        b.add(TWIN, false);
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound n) {
        n.putInt("side", side.getId());
        n.putInt("hue", hue());
        n.putInt("life", life);
        if (owner != null) n.putUuid("owner", owner);
        if (twin == null) return;
        n.putUuid("twin", twin);
        n.putLong("twinAt", twinAt.asLong());
        n.putInt("twinSide", twinSide.getId());
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound n) {
        side = Direction.byId(n.getInt("side"));
        dataTracker.set(HUE, n.getInt("hue"));
        life = n.contains("life") ? n.getInt("life") : -1;
        if (n.containsUuid("owner")) owner = n.getUuid("owner");
        if (!n.containsUuid("twin")) return;
        twin = n.getUuid("twin");
        twinAt = BlockPos.fromLong(n.getLong("twinAt"));
        twinSide = Direction.byId(n.getInt("twinSide"));
        dataTracker.set(TWIN, true);
    }

    void swing() {
        if (ajar() <= 0) getWorld().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.BLOCKS, 1, 0.7f);
        dataTracker.set(AJAR, 34);
    }

    /** Змити. Фарба стікає стіною. */
    void wash() {
        if (wet() > 0) return;
        dataTracker.set(WET, 1);
        getWorld().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.BLOCKS, 0.6f, 1.2f);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            lastOpen = open;
            open += ((ajar() > 0 ? 1 : 0) - open) * (ajar() > 0 ? 0.24f : 0.16f);
            lastDrawn = drawn;
            drawn = Math.min(1, drawn + 0.05f);
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        if (life > 0 && --life == 0) wash();
        if (wet() > 0) {
            dataTracker.set(WET, wet() + 1);
            if (wet() > 24) discard();
            return;
        }
        BlockPos foot = getBlockPos();
        if (age % 10 == 0) {
            BlockPos back = foot.offset(side.getOpposite());
            if (!w.getBlockState(back).isSideSolidFullSquare(w, back, side) || !w.getBlockState(back.up()).isSideSolidFullSquare(w, back.up(), side)) {
                wash();
                return;
            }
            if (w.getFluidState(foot).isIn(FluidTags.WATER) || w.getFluidState(foot.up()).isIn(FluidTags.WATER) || w.hasRain(foot.up()) && random.nextInt(30) == 0 || w.getBlockState(foot).isOf(Blocks.POWDER_SNOW)) {
                wash();
                return;
            }
            for (net.minecraft.entity.projectile.thrown.PotionEntity b : w.getEntitiesByClass(net.minecraft.entity.projectile.thrown.PotionEntity.class, getBoundingBox().expand(1.5), e -> true)) if (b.isOnGround() || b.age > 2) wash();
        }
        if (ajar() <= 0) return;
        dataTracker.set(AJAR, ajar() - 1);
        if (ajar() == 0) w.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 0.8f, 0.7f);
        if (twin == null || ajar() > 30) return;
        int now = w.getServer().getTicks();
        for (Entity e : w.getOtherEntities(this, getBoundingBox().expand(0.14), e -> e.isAlive() && !(e instanceof PaintedDoor) && !e.hasVehicle() && !e.hasPassengers() && !e.isSpectator())) {
            if (THROUGH.getOrDefault(e.getUuid(), -99) + 26 > now) continue;
            Vec3d in = Vec3d.of(side.getOpposite().getVector());
            double go = e.getVelocity().dotProduct(in);
            if (e instanceof ServerPlayerEntity p ? ShadowData.get(p).drift.dotProduct(in) < 0.02 : go < 0.01 && !(e instanceof Limner)) continue; // треба справді йти в двері
            pass(w, e, now);
        }
    }

    /** Провести крізь двері: вийде з інших, обличчям від стіни. */
    boolean pass(ServerWorld w, Entity e, int now) {
        if (twinAt == null) return false;
        w.getChunkManager().addTicket(ChunkTicketType.PORTAL, new ChunkPos(twinAt), 2, twinAt);
        w.getChunk(twinAt);
        PaintedDoor o = w.getEntity(twin) instanceof PaintedDoor d ? d : null;
        if (o == null && w.getChunkManager().isChunkLoaded(twinAt.getX() >> 4, twinAt.getZ() >> 4) && w.isChunkLoaded(ChunkPos.toLong(twinAt)) && w.getPlayers().stream().anyMatch(p -> p.getBlockPos().isWithinDistance(twinAt, 40))) { // другі вже змиті
            twin = null;
            twinAt = null;
            dataTracker.set(TWIN, false);
            return false;
        }
        Direction out = o == null ? twinSide : o.side;
        Vec3d to = Vec3d.ofBottomCenter(twinAt).add(Vec3d.of(out.getVector()).multiply(0.35));
        if (o != null) {
            to = new Vec3d(to.x, o.getY(), to.z);
            o.swing();
        }
        THROUGH.put(e.getUuid(), now);
        float yaw = out.asRotation() + MathHelper.wrapDegrees(e.getYaw() - side.getOpposite().asRotation());
        Vec3d from = e.getPos();
        w.playSound(null, from.x, from.y, from.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.NEUTRAL, 0.5f, 1.5f);
        if (e instanceof ServerPlayerEntity p) {
            p.teleport(w, to.x, to.y, to.z, yaw, p.getPitch());
            Path.done(p, Path.LIMNER_DOOR);
        } else {
            e.refreshPositionAndAngles(to.x, to.y, to.z, yaw, e.getPitch());
            if (e instanceof LivingEntity l) l.bodyYaw = l.headYaw = yaw;
            e.setVelocity(Vec3d.of(out.getVector()).multiply(0.2));
        }
        w.playSound(null, to.x, to.y, to.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.NEUTRAL, 0.5f, 1.5f);
        return true;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        ItemStack s = player.getStackInHand(hand);
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (s.isOf(Items.WATER_BUCKET) || s.isOf(Items.WET_SPONGE)) {
            wash();
            if (s.isOf(Items.WATER_BUCKET) && !p.isCreative()) p.setStackInHand(hand, new ItemStack(Items.BUCKET));
            return ActionResult.SUCCESS;
        }
        if (wet() > 0) return ActionResult.PASS;
        if (!linked()) {
            ShadowLogic.say(p, "door_blind");
            getWorld().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BLOCK_CHEST_LOCKED, SoundCategory.BLOCKS, 0.7f, 0.8f);
            return ActionResult.SUCCESS;
        }
        swing();
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) discard();
        return false;
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public boolean isInvulnerable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public net.minecraft.block.piston.PistonBehavior getPistonBehavior() {
        return net.minecraft.block.piston.PistonBehavior.IGNORE;
    }

    // ---- Вигляд ----

    /** Наскільки прочинені; скільки вже домальовано. */
    public float open, lastOpen, drawn, lastDrawn;
}
