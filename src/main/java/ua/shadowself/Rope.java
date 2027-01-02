package ua.shadowself;

import net.minecraft.block.BlockState;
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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Кінець каната, прив'язаний до блока. Їх завжди двоє; взявся за один, і їдеш до другого, хоч через прірву, хоч через річку. */
public class Rope extends Entity {
    public static final double LONG = 64;
    private static final TrackedData<Float> X = DataTracker.registerData(Rope.class, TrackedDataHandlerRegistry.FLOAT), Y = DataTracker.registerData(Rope.class, TrackedDataHandlerRegistry.FLOAT), Z = DataTracker.registerData(Rope.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Boolean> MAIN = DataTracker.registerData(Rope.class, TrackedDataHandlerRegistry.BOOLEAN);

    public static final Item ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("chasm_rope"), new Coil(new Item.Settings().maxCount(8).rarity(Rarity.RARE)));
    private static final Map<UUID, Tied> FIRST = new HashMap<>();

    private record Tied(World world, BlockPos block, Vec3d at) {
    }

    private BlockPos block = BlockPos.ORIGIN;
    private UUID partner;
    private int lost;

    public Rope(EntityType<? extends Rope> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    /** Предмет має з'явитися разом із модом, а не коли хтось уперше візьметься за канат. */
    static void init() {
    }

    static void clear() {
        FIRST.clear();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(X, 0f);
        b.add(Y, 0f);
        b.add(Z, 0f);
        b.add(MAIN, false);
    }

    public Vec3d other() {
        return new Vec3d(dataTracker.get(X), dataTracker.get(Y), dataTracker.get(Z));
    }

    /** Малює канат лише один із двох кінців. */
    public boolean main() {
        return dataTracker.get(MAIN);
    }

    /** Точка на канаті: від a до b, посередині провисає. */
    public static Vec3d along(Vec3d a, Vec3d b, double t) {
        double sag = Math.min(4, a.distanceTo(b) * 0.05);
        return a.lerp(b, t).add(0, -sag * 4 * t * (1 - t), 0);
    }

    private static Rope end(ServerWorld w, Tied me, Tied other, boolean main) {
        Rope r = new Rope(ModEntities.ROPE, w);
        r.block = me.block;
        r.refreshPositionAndAngles(me.at.x, me.at.y, me.at.z, 0, 0);
        r.dataTracker.set(X, (float) other.at.x);
        r.dataTracker.set(Y, (float) other.at.y);
        r.dataTracker.set(Z, (float) other.at.z);
        r.dataTracker.set(MAIN, main);
        return r;
    }

    private static final class Coil extends Item {
        Coil(Settings s) {
            super(s);
        }

        @Override
        public ActionResult useOnBlock(ItemUsageContext c) {
            if (!(c.getPlayer() instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
            ServerWorld w = p.getServerWorld();
            Vec3d n = Vec3d.of(c.getSide().getVector());
            Tied now = new Tied(w, c.getBlockPos(), Vec3d.ofCenter(c.getBlockPos()).add(n.multiply(0.6))), was = FIRST.get(p.getUuid());
            if (was == null || was.world != w || was.at.distanceTo(now.at) > LONG + 20) {
                FIRST.put(p.getUuid(), now);
                w.playSound(null, now.block, SoundEvents.ENTITY_LEASH_KNOT_PLACE, SoundCategory.PLAYERS, 1, 0.8f);
                ShadowLogic.say(p, "rope_first");
                return ActionResult.SUCCESS;
            }
            double far = was.at.distanceTo(now.at);
            if (far < 4 || far > LONG) {
                ShadowLogic.say(p, far < 4 ? "rope_short" : "rope_long");
                if (far < 4) FIRST.remove(p.getUuid());
                return ActionResult.FAIL;
            }
            FIRST.remove(p.getUuid());
            tie(w, was, now);
            w.playSound(null, now.block, SoundEvents.ENTITY_LEASH_KNOT_PLACE, SoundCategory.PLAYERS, 1, 0.6f);
            c.getStack().decrementUnlessCreative(1, p);
            ShadowLogic.say(p, "rope_tied");
            Path.done(p, Path.ROPE);
            return ActionResult.SUCCESS;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "chasm_rope");
        }
    }

    private static Rope tie(ServerWorld w, Tied a, Tied b) {
        Rope one = end(w, a, b, true), two = end(w, b, a, false);
        one.partner = two.getUuid();
        two.partner = one.getUuid();
        w.spawnEntity(one);
        w.spawnEntity(two);
        return one;
    }

    /** Натягнути без рук: для перевірки. */
    public static Rope tie(ServerWorld w, BlockPos a, BlockPos b) {
        return tie(w, new Tied(w, a, Vec3d.ofCenter(a).add(0, 0.6, 0)), new Tied(w, b, Vec3d.ofCenter(b).add(0, 0.6, 0)));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld w) || age % 20 != 7) return;
        if (partner == null) {
            discard();
            return;
        }
        BlockState s = w.getBlockState(block);
        if (s.isAir() || s.isReplaceable()) {
            falls(w, null);
            return;
        }
        if (w.getEntity(partner) == null && w.isChunkLoaded(ChunkPos.toLong(BlockPos.ofFloored(other())))) {
            if (++lost > 6) falls(w, null);
        } else lost = 0;
    }

    private void falls(ServerWorld w, ServerPlayerEntity p) {
        Entity e = w.getEntity(partner);
        if (e != null) e.discard();
        for (Sling s : w.getEntitiesByClass(Sling.class, new Box(getPos(), other()).expand(3), q -> q.rope(this))) {
            s.removeAllPassengers();
            s.discard();
        }
        if (p == null || !p.isCreative()) dropStack(new ItemStack(ITEM));
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_LEASH_KNOT_BREAK, SoundCategory.BLOCKS, 1, 0.7f);
        discard();
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p && !p.hasVehicle()) {
            Sling s = new Sling(ModEntities.SLING, p.getServerWorld());
            s.starts(getPos(), other());
            p.getServerWorld().spawnEntity(s);
            p.startRiding(s, true);
            p.getServerWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 1, 0.9f);
        }
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!(getWorld() instanceof ServerWorld w) || isRemoved()) return false;
        if (source.getAttacker() instanceof ServerPlayerEntity p) falls(w, p);
        else if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) discard();
        return true;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 150 * 150;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound n) {
        block = BlockPos.fromLong(n.getLong("block"));
        if (n.containsUuid("partner")) partner = n.getUuid("partner");
        dataTracker.set(X, n.getFloat("ox"));
        dataTracker.set(Y, n.getFloat("oy"));
        dataTracker.set(Z, n.getFloat("oz"));
        dataTracker.set(MAIN, n.getBoolean("main"));
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound n) {
        n.putLong("block", block.asLong());
        if (partner != null) n.putUuid("partner", partner);
        Vec3d o = other();
        n.putFloat("ox", (float) o.x);
        n.putFloat("oy", (float) o.y);
        n.putFloat("oz", (float) o.z);
        n.putBoolean("main", main());
    }

    // ---- Їде ----

    /** Петля, за яку тримаєшся. Вниз розганяється, вгору тягнеться сама, тільки повільніше. */
    public static class Sling extends Entity {
        public static final double HANG = 2.15;
        private Vec3d a = Vec3d.ZERO, b = Vec3d.ZERO;
        private double t, speed = 0.25, far = 1;

        public Sling(EntityType<? extends Sling> type, World world) {
            super(type, world);
            noClip = true;
            setNoGravity(true);
        }

        void starts(Vec3d from, Vec3d to) {
            a = from;
            b = to;
            far = Math.max(1, from.distanceTo(to));
            t = Math.min(0.08, 0.9 / far);
            Vec3d at = along(a, b, t);
            refreshPositionAndAngles(at.x, at.y - HANG, at.z, Fauna.bearing(b.x - a.x, b.z - a.z), 0);
        }

        boolean rope(Rope r) {
            return a.squaredDistanceTo(r.getPos()) < 1 || b.squaredDistanceTo(r.getPos()) < 1;
        }

        @Override
        protected void initDataTracker(DataTracker.Builder b) {
        }

        @Override
        public void tick() {
            super.tick();
            if (getWorld().isClient) return;
            if (!(getFirstPassenger() instanceof LivingEntity p)) {
                discard();
                return;
            }
            Vec3d now = along(a, b, t), then = along(a, b, Math.min(1, t + 0.02));
            double slope = (now.y - then.y) / Math.max(0.01, now.distanceTo(then));
            speed = MathHelper.clamp(speed + slope * 0.035 + (speed < 0.34 ? 0.02 : -0.004), 0.26, 1.15);
            t += speed / far;
            p.fallDistance = 0;
            if (age % 5 == 0) getWorld().playSound(null, getX(), getY() + 2, getZ(), SoundEvents.ENTITY_LEASH_KNOT_PLACE, SoundCategory.PLAYERS, 0.35f, (float) (0.9 + speed));
            if (t >= 1 - 0.7 / far) {
                if (p instanceof ServerPlayerEntity q) Path.done(q, Path.ROPE_RIDE);
                Vec3d end = b.subtract(a).multiply(1, 0, 1).normalize();
                p.stopRiding();
                lands(p, b, end);
                discard();
                return;
            }
            Vec3d at = along(a, b, t);
            setPosition(at.x, at.y - HANG, at.z);
            setVelocity(at.subtract(now));
        }

        /** Ставить на край: на блок, якщо є куди, а ні, то просто відпускає вперед. */
        private static void lands(LivingEntity p, Vec3d b, Vec3d way) {
            for (double f : new double[]{0.9, 0.3, 1.5, -0.6}) for (double y : new double[]{0.4, 0, -0.6, -1.2, 1}) {
                Vec3d at = new Vec3d(b.x + way.x * f, Math.floor(b.y + y), b.z + way.z * f);
                if (!p.getWorld().isSpaceEmpty(p, p.getDimensions(p.getPose()).getBoxAt(at)) || p.getWorld().isSpaceEmpty(p, p.getDimensions(p.getPose()).getBoxAt(at.add(0, -0.6, 0)))) continue;
                p.requestTeleport(at.x, at.y, at.z);
                return;
            }
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 60, 0, false, false));
        }

        @Override
        protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
            updater.accept(passenger, getX(), getY(), getZ());
        }

        @Override
        public Vec3d updatePassengerForDismount(LivingEntity passenger) {
            return getPos();
        }

        @Override
        protected void removePassenger(Entity passenger) {
            super.removePassenger(passenger);
            if (!getWorld().isClient && passenger instanceof LivingEntity e && !e.isOnGround()) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 40, 0, false, false));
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
}
