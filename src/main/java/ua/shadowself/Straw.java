package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Equipment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Опудало. Одного ранку воно вже стоїть на твоєму полі, а ставив його не ти. Щоранку воно на ряд ближче до хати.
 * Рухається, лише коли ніхто не дивиться. Шостого дня стоїть на порозі, і тієї ж ночі заходить. А може, йому просто холодно: замотай шию вовною, і воно стерегтиме твоє поле.
 */
public class Straw extends HostileEntity {
    /** Стоїть; лежить купою соломи; б'ється; стереже твоє поле. */
    public static final int STANDS = 0, HEAP = 1, FIGHTS = 2, PAL = 3;
    /** Вила на мотузці; крутиться дзиґою; ворони з рукавів; пірнає в землю; п'ятеро однакових: ті самі числа, що й у client/Scare. */
    public static final int FORK = 0, SPIN = 1, CROWS = 2, SINK = 3, CROWD = 4;
    private static final int[] WARN = {17, 17, 20, 15, 18};
    public static final int ROWS = 6, REACH = 22, WHIRL = 54;
    private static final TrackedData<Integer> MODE = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER), ROW = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER),
            TRICK = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER), POSE = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER),
            DIZZY = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SCARF = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> COPY = DataTracker.registerData(Straw.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static AttachmentType<Long> last;
    private static final Map<UUID, Integer> STILL = new HashMap<>();

    /** Його капелюх: убери, завмри, і тебе мають за опудало. */
    public static final Item BRIM = Registry.register(Registries.ITEM, ShadowSelf.id("straw_hat"), new Brim(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Set<UUID> fought = new HashSet<>();
    private final Set<LivingEntity> touched = new HashSet<>();
    private final List<Straw> copies = new ArrayList<>();
    private Straw real;
    private UUID owner;
    private Vec3d home = Vec3d.ZERO, field = Vec3d.ZERO, course = Vec3d.ZERO;
    private long moved = -1, gift = -1;
    private int rest = 40, hop, busy, unseen, chain, idle, creep, leave;
    private boolean winded, told;
    private ServerPlayerEntity prey;

    public Straw(EntityType<? extends Straw> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 25;
        if (!world.isClient) Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 70).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.7).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 60);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("straw_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    static void clear() {
        STILL.clear();
    }

    /** field - де з'явилося, home - поріг, до якого йде. */
    public static Straw create(ServerWorld w, Vec3d field, Vec3d home, int level, UUID owner) {
        Straw s = new Straw(ModEntities.STRAW, w);
        s.field = field;
        s.home = home;
        s.owner = owner;
        s.moved = day(w);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(54 + level * 2.6);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.5 + level * 0.13);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        float yaw = Fauna.bearing(home.x - field.x, home.z - field.z);
        s.refreshPositionAndAngles(field.x, field.y, field.z, yaw, 0);
        s.bodyYaw = s.headYaw = yaw;
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(MODE, 0);
        b.add(ROW, 0);
        b.add(TRICK, 0);
        b.add(WINDUP, 0);
        b.add(POSE, 0);
        b.add(DIZZY, 0);
        b.add(SCARF, -1);
        b.add(COPY, false);
    }

    @Override
    protected void initGoals() {
    }

    public int mode() {
        return dataTracker.get(MODE);
    }

    public int row() {
        return dataTracker.get(ROW);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int pose() {
        return dataTracker.get(POSE);
    }

    public int dizzy() {
        return dataTracker.get(DIZZY);
    }

    /** Колір шарфа; -1 - шия гола. */
    public int scarf() {
        return dataTracker.get(SCARF);
    }

    public boolean copy() {
        return dataTracker.get(COPY);
    }

    public String plot() {
        return "mode " + mode() + " row " + row() + " trick " + trick() + " warn " + windup() + " busy " + busy + " rest " + rest + " dizzy " + dizzy() + " copies " + copies.size() + " hp " + Math.round(getHealth()) + " unseen " + unseen;
    }

    private static long day(ServerWorld w) {
        return w.getTimeOfDay() / 24000;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound n) {
        super.writeCustomDataToNbt(n);
        n.putInt("mode", mode() == FIGHTS ? STANDS : mode());
        n.putInt("row", row());
        n.putInt("scarf", scarf());
        n.putLong("moved", moved);
        n.putLong("gift", gift);
        if (owner != null) n.putUuid("owner", owner);
        for (int i = 0; i < 2; i++) {
            Vec3d v = i == 0 ? home : field;
            String k = i == 0 ? "home" : "field";
            n.putDouble(k + "X", v.x);
            n.putDouble(k + "Y", v.y);
            n.putDouble(k + "Z", v.z);
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        if (!n.contains("homeX")) return;
        dataTracker.set(MODE, n.getInt("mode"));
        dataTracker.set(ROW, n.getInt("row"));
        dataTracker.set(SCARF, n.getInt("scarf"));
        moved = n.getLong("moved");
        gift = n.getLong("gift");
        if (n.containsUuid("owner")) owner = n.getUuid("owner");
        home = new Vec3d(n.getDouble("homeX"), n.getDouble("homeY"), n.getDouble("homeZ"));
        field = new Vec3d(n.getDouble("fieldX"), n.getDouble("fieldY"), n.getDouble("fieldZ"));
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        still(p, d);
        if (p.age % 200 != 77 || Wonder.off || d.level < 4 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE)) return;
        ServerWorld w = p.getServerWorld();
        long tod = w.getTimeOfDay() % 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || tod > 11000 || p.getAttachedOrElse(last, -9L) + 9 > day(w) || !Wonder.may(p) || p.getRandom().nextInt(6) != 0) return;
        Vec3d[] at = plot(w, p);
        if (at == null || !w.getEntitiesByClass(Straw.class, new Box(p.getBlockPos()).expand(90), Entity::isAlive).isEmpty()) return;
        p.setAttached(last, day(w) + 40); // поки воно стоїть, другого не буде
        create(w, at[0], at[1], d.level, p.getUuid());
    }

    /** {де стати на полі, поріг хати}; null - ні поля, ні хати поруч. */
    public static Vec3d[] plot(ServerWorld w, ServerPlayerEntity p) {
        List<BlockPos> soil = new ArrayList<>();
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) for (int y = -3; y <= 3; y++) if (w.getBlockState(b.set(p.getBlockX() + x, p.getBlockY() + y, p.getBlockZ() + z)).isOf(Blocks.FARMLAND)) soil.add(b.toImmutable());
        if (soil.size() < 16) return null;
        BlockPos c = soil.get(soil.size() / 2), door = null;
        double near = 1e9;
        for (int x = -34; x <= 34; x++) for (int z = -34; z <= 34; z++) {
            if (!w.isChunkLoaded(c.getX() + x >> 4, c.getZ() + z >> 4)) continue;
            for (int y = -6; y <= 6; y++) {
                BlockState s = w.getBlockState(b.set(c.getX() + x, c.getY() + y, c.getZ() + z));
                if (!(s.getBlock() instanceof DoorBlock) || s.get(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                double d = b.getSquaredDistance(c);
                if (d < near) {
                    near = d;
                    door = b.toImmutable();
                }
            }
        }
        if (door == null) return null;
        Vec3d sill = Vec3d.ofBottomCenter(door), best = null;
        double far = 0;
        for (BlockPos s : soil) {
            double d = s.getSquaredDistance(door);
            if (d <= far || !w.getBlockState(s.up(2)).getCollisionShape(w, s.up(2)).isEmpty()) continue;
            Vec3d at = Vec3d.ofBottomCenter(s).add(0, 0.94, 0);
            if (at.squaredDistanceTo(p.getPos()) < 36 || seen(p, at)) continue;
            far = d;
            best = at;
        }
        if (best == null || far < 49) return null;
        // Поріг із того боку, звідки воно йде
        Vec3d out = best.subtract(sill).multiply(1, 0, 1).normalize();
        Vec3d step = free(w, sill.add(out.multiply(1.7)), 2);
        return new Vec3d[]{best, step == null ? sill.add(out.multiply(1.7)) : step};
    }

    private static boolean seen(ServerPlayerEntity p, Vec3d at) {
        Vec3d to = at.add(0, 1.3, 0).subtract(p.getEyePos());
        return to.lengthSquared() < 56 * 56 && to.normalize().dotProduct(p.getRotationVec(1)) > 0.3 && Sense.sees(p.getWorld(), p.getEyePos(), at.add(0, 1.3, 0), p);
    }

    /** Найближче до цієї точки місце, де можна стояти. */
    private static Vec3d free(ServerWorld w, Vec3d at, int r) {
        Vec3d best = null;
        double near = 1e9;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = 3; y >= -3; y--) {
            BlockPos q = BlockPos.ofFloored(at.x + x, at.y + y, at.z + z);
            if (w.getBlockState(q.down()).getCollisionShape(w, q.down()).isEmpty() || !w.getBlockState(q).getCollisionShape(w, q).isEmpty() || !w.getBlockState(q.up()).getCollisionShape(w, q.up()).isEmpty() || !w.getFluidState(q).isEmpty()) continue;
            Vec3d v = new Vec3d(q.getX() + 0.5, q.getY() - 1 + w.getBlockState(q.down()).getCollisionShape(w, q.down()).getMax(net.minecraft.util.math.Direction.Axis.Y), q.getZ() + 0.5);
            double d = v.squaredDistanceTo(at) + Math.abs(v.y - at.y);
            if (d < near) {
                near = d;
                best = v;
            }
        }
        return best;
    }

    // ---- Думки ----

    private boolean watched() {
        for (ServerPlayerEntity p : ((ServerWorld) getWorld()).getPlayers()) if (!p.isSpectator() && p.isAlive() && seen(p, getPos())) return true;
        return false;
    }

    private ServerPlayerEntity near(double r) {
        ServerPlayerEntity best = null;
        double least = r * r;
        for (ServerPlayerEntity p : ((ServerWorld) getWorld()).getPlayers()) {
            double d = p.squaredDistanceTo(this);
            if (d < least && p.isAlive() && !p.isSpectator()) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    private void place(Vec3d at) {
        refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
        bodyYaw = headYaw = getYaw();
        setVelocity(Vec3d.ZERO);
    }

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    /** Де воно має стояти цього дня. */
    private Vec3d spot(ServerWorld w, int row) {
        Vec3d at = field.lerp(home, Math.min(1, row / (double) ROWS)), g = free(w, at, 2);
        return g == null ? at : g;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        if (copy()) {
            mimics(w);
            return;
        }
        switch (mode()) {
            case STANDS -> stands(w);
            case HEAP -> heap(w);
            case PAL -> pal(w);
            default -> fights(w);
        }
    }

    private void stands(ServerWorld w) {
        boolean eyes = watched();
        unseen = eyes ? 0 : unseen + 1;
        ServerPlayerEntity p = near(30);
        long tod = w.getTimeOfDay() % 24000, now = day(w);
        boolean night = w.isNight();
        if (eyes && p != null && !told && p.squaredDistanceTo(this) < 20 * 20 && seen(p, getPos())) {
            told = true;
            ShadowLogic.say(p, row() == 0 ? "straw_seen" : row() >= ROWS ? "straw_door" : "straw_closer");
            Lore.open(p, Lore.Page.STRAW);
            Lore.say(p, Lore.Line.STRAW);
        }
        if (unseen < 12) return;
        if (now > moved && tod < 9000) { // новий ранок: на ряд ближче
            moved = now;
            row(w, row() + 1);
            return;
        }
        if (age % 20 == 0 && p != null) { // голова завжди повернута до тебе, хоч ти й не бачив, коли вона повернулась
            headYaw = bodyYaw + MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(p.getX() - getX(), p.getZ() - getZ()) - bodyYaw), -78, 78);
            if (random.nextInt(6) == 0) dataTracker.set(POSE, night ? 1 + random.nextInt(4) : random.nextInt(2));
        }
        if (!night || p == null || p.isCreative()) {
            creep = 0;
            if (!night && getPos().squaredDistanceTo(spot(w, row())) > 9 && age % 40 == 0) place(spot(w, row())); // до світанку вернулося на місце
            return;
        }
        if (row() >= ROWS && p.squaredDistanceTo(this) < 20 * 20) {
            wakes(p, "straw_in");
            return;
        }
        if (row() < 2) return;
        // Поки не дивишся, підходить. Глянеш, і воно знову просто стоїть
        Vec3d to = p.getPos().subtract(getPos());
        double far = to.horizontalLength();
        if (far > 3.1 && far < 28 && Math.abs(to.y) < 5 && w.isSkyVisible(p.getBlockPos().up()) && unseen > 20) {
            Vec3d step = to.multiply(1, 0, 1).normalize().multiply(Math.min(0.24, far - 3)), at = Skills.ground(w, getPos().add(step).add(0, 1.2, 0));
            if (Math.abs(at.y - getY()) < 1.6 && Sense.safe(w, at) && w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at).contract(0.05))) {
                setPosition(at);
                face(p.getPos(), 360);
                if (++creep % 26 == 0) w.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BLOCK_GRASS_STEP, SoundCategory.HOSTILE, 0.8f, 0.6f);
                if (random.nextInt(9) == 0) dataTracker.set(POSE, 1 + random.nextInt(4));
            }
        } else if (far <= 3.3 && unseen > 46) { // стоїть просто за спиною
            unseen = 0;
            w.playSound(null, getX(), getY() + 1.6, getZ(), SoundEvents.ENTITY_VEX_AMBIENT, SoundCategory.HOSTILE, 1, 0.4f);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 50, 0, false, false));
            ShadowLogic.say(p, "straw_back");
            if (row() >= 4) wakes(p, null);
        }
    }

    private void row(ServerWorld w, int row) {
        dataTracker.set(ROW, Math.min(ROWS, row));
        told = false;
        Vec3d at = spot(w, row());
        setYaw(Fauna.bearing(home.x - at.x, home.z - at.z) + (row() >= ROWS ? 0 : random.nextInt(21) - 10));
        place(at);
        dataTracker.set(POSE, random.nextInt(2));
        unseen = 0;
    }

    /** Для перевірки: настав іще один ранок. */
    public void dawn(int rows) {
        ServerWorld w = (ServerWorld) getWorld();
        if (mode() == HEAP) rises();
        moved = day(w);
        row(w, row() + rows);
    }

    private void heap(ServerWorld w) {
        long now = day(w);
        if (now > moved && w.getTimeOfDay() % 24000 < 9000 && !watched()) {
            moved = now;
            rises();
            row(w, row() + 1);
        }
    }

    private void rises() {
        dataTracker.set(MODE, STANDS);
        setHealth(getMaxHealth());
        calculateDimensions();
    }

    public void wakes(ServerPlayerEntity p, String word) {
        dataTracker.set(MODE, FIGHTS);
        prey = p;
        rest = 30;
        hop = 10;
        setHealth(getMaxHealth());
        getWorld().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.ENTITY_WITCH_CELEBRATE, SoundCategory.HOSTILE, 1.5f, 0.45f);
        puff(30);
        if (word != null) for (ServerPlayerEntity q : Wits.party(this, 24)) ShadowLogic.say(q, word);
    }

    private void puff(int n) {
        if (getWorld() instanceof ServerWorld w) w.spawnParticles(ModParticles.RISE, getX(), getY() + 1, getZ(), n / 2, 0.4, 0.7, 0.4, 0.02);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1, 0), 1.3f, 3, 12));
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_GRASS_BREAK, SoundCategory.HOSTILE, 1.2f, 0.7f);
    }

    // ---- Бій ----

    private int phase() {
        return getHealth() < getMaxHealth() * 0.34f ? 2 : getHealth() < getMaxHealth() * 0.7f ? 1 : 0;
    }

    private void fights(ServerWorld w) {
        mind.tick();
        List<ServerPlayerEntity> all = Wits.party(this, 36);
        idle = all.isEmpty() ? idle + 1 : 0;
        for (ServerPlayerEntity p : all) {
            fought.add(p.getUuid());
            Lore.open(p, Lore.Page.STRAW);
        }
        if (idle > 260 || w.isDay() && age % 20 == 0 && windup() == 0 && busy == 0 && ++leave > 12) { // світанок: знову просто стоїть, тільки вже на порозі
            leave = idle = 0;
            dataTracker.set(MODE, STANDS);
            copies.forEach(Entity::discard);
            copies.clear();
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "straw_dawn");
            return;
        }
        if (dizzy() > 0) {
            dataTracker.set(DIZZY, dizzy() - 1);
            return;
        }
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.squaredDistanceTo(this) > 40 * 40 || prey.isCreative() || prey.isSpectator() || age % 90 == 0 && windup() == 0 && busy == 0) prey = Wits.pick(this, 36, q -> 0);
        if (prey == null) return;
        if (isOnFire() && age % 12 == 0) for (ServerPlayerEntity p : Blows.prey(w, getPos(), 1.7)) p.setOnFireFor(3); // горить і кидається на тебе
        if (busy > 0) {
            busy--;
            if (trick() == SPIN) spins(w);
            return;
        }
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            if (left > 5) face(prey.getPos(), 20);
            if (left > 0) return;
            strike(w);
            mind.learns();
            mind.next();
            if (chain > 0) chain--;
            return;
        }
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        face(prey.getPos(), 16);
        hops(w, far);
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, Wits.BREATH);
            return;
        }
        if (rest > 0 || !isOnGround()) return;
        List<Integer> can = new ArrayList<>();
        if (far < 11 && canSee(prey)) can.add(FORK);
        if (far < 7) can.add(SPIN);
        if (far < 22) can.add(CROWS);
        if (far < 16) can.add(SINK);
        if (phase() > 0 && copies.isEmpty() && far < 14) can.add(CROWD);
        if (can.isEmpty()) return;
        int t = Sense.taste(mind, can, random);
        if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.08f * phase())) {
            chain = 2 + random.nextInt(1 + phase());
            winded = true;
            mind.opens(chain);
        }
        start(t);
    }

    /** Ніг у нього нема: скаче на своїй жердині. */
    private void hops(ServerWorld w, double far) {
        if (!isOnGround() || --hop > 0) return;
        Vec3d in = prey.getPos().subtract(getPos()).multiply(1, 0, 1).normalize(), side = new Vec3d(-in.z, 0, in.x).multiply((age / 60) % 2 == 0 ? 1 : -1);
        double want = rest > 14 ? 5.4 : 2.4, go = MathHelper.clamp((far - want) * 0.3, -0.7, 1);
        Vec3d v = in.multiply(go).add(side.multiply(rest > 14 ? 0.62 : 0.25));
        if (v.lengthSquared() > 1) v = v.normalize();
        if (!Sense.safe(this, v.normalize(), 2)) v = v.multiply(-0.6);
        boolean wall = !w.isSpaceEmpty(this, getBoundingBox().offset(v.normalize().multiply(0.9)).contract(0.05));
        setVelocity(v.x * 0.55, wall ? 0.52 : 0.33 + 0.08 * Math.min(1, v.length()), v.z * 0.55);
        velocityDirty = true;
        hop = 5 + random.nextInt(4);
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_WOOD_STEP, SoundCategory.HOSTILE, 1.1f, 0.6f + 0.15f * random.nextFloat());
    }

    public void wish(int t) {
        chain = 0;
        winded = false;
        rest = busy = 0;
        if (mode() != FIGHTS) dataTracker.set(MODE, FIGHTS);
        if (prey == null) prey = Wits.pick(this, 36, q -> 0);
        dataTracker.set(DIZZY, 0);
        start(t);
    }

    public void still(int ticks) {
        rest = hop = ticks;
        chain = 0;
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        face(prey.getPos(), 360);
        setVelocity(0, getVelocity().y, 0);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(12, Math.round(WARN[t] * (chain > 0 && winded ? 0.85f : 1))));
        SoundEvent s = t == CROWS ? SoundEvents.ENTITY_PHANTOM_AMBIENT : t == SPIN ? SoundEvents.ITEM_TRIDENT_RIPTIDE_1.value() : SoundEvents.BLOCK_GRASS_BREAK;
        getWorld().playSound(null, getX(), getY() + 1, getZ(), s, SoundCategory.HOSTILE, 1.2f, t == SPIN ? 0.6f : 0.7f);
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 8 : 40);
        hop = 6;
        switch (trick()) {
            case FORK -> fork(w, this, prey == null ? getPos().add(Vec3d.fromPolar(0, bodyYaw)) : mind.aim(prey, 6));
            case SPIN -> {
                busy = WHIRL;
                touched.clear();
                rest = Wits.rest(this, 30);
            }
            case CROWS -> crows(w);
            case SINK -> dives(w);
            default -> crowd(w);
        }
    }

    /** Рука з вилами витягується на мотузці й вертається: ранить і туди, і назад. */
    private static void fork(ServerWorld w, Straw s, Vec3d to) {
        Vec3d dir = to.subtract(s.getPos()).multiply(1, 0, 1);
        dir = dir.lengthSquared() < 0.1 ? Vec3d.fromPolar(0, s.bodyYaw) : dir.normalize();
        float yaw = Fauna.bearing(dir.x, dir.z);
        s.setYaw(yaw);
        s.bodyYaw = s.headYaw = yaw;
        s.busy = Math.max(s.busy, REACH);
        Vec3d at = s.getPos(), way = dir;
        Set<LivingEntity> out = new HashSet<>(), back = new HashSet<>();
        w.playSound(null, at.x, at.y + 1, at.z, SoundEvents.ITEM_TRIDENT_THROW.value(), SoundCategory.HOSTILE, 1.1f, 0.8f);
        ShadowTasks.run(t -> {
            if (s.isRemoved() || !s.isAlive()) return false;
            double l = reach((t + 1f) / REACH);
            Vec3d tip = at.add(way.multiply(l));
            for (ServerPlayerEntity p : Blows.prey(w, tip, 2.4)) {
                Set<LivingEntity> done = t < REACH / 2 ? out : back;
                if (done.contains(p) || p.getPos().subtract(tip).horizontalLength() > 1.05 || Math.abs(p.getY() - s.getY()) > 1.9) continue;
                done.add(p);
                if (!s.hit(p, t < REACH / 2 ? 1 : 0.7f, 0)) continue;
                Vec3d pull = way.multiply(t < REACH / 2 ? 0.55 : -0.75);
                p.setVelocity(pull.x, 0.22, pull.z);
                p.velocityModified = true;
            }
            return t + 1 < REACH;
        });
    }

    /** Як далеко вила цієї миті: 0 - щойно кинув, 1 - уже повернулись. */
    public static double reach(float t) {
        return 10.5 * Math.pow(MathHelper.sin(MathHelper.clamp(t, 0, 1) * MathHelper.PI), 0.75);
    }

    private void spins(ServerWorld w) {
        if (prey != null) {
            Vec3d in = prey.getPos().subtract(getPos()).multiply(1, 0, 1);
            course = course.multiply(0.86).add(in.lengthSquared() < 0.01 ? Vec3d.ZERO : in.normalize().multiply(0.045 + 0.008 * phase()));
            if (course.lengthSquared() > 0 && !Sense.safe(this, course.normalize(), 1)) course = course.multiply(-0.5);
            setVelocity(course.x, getVelocity().y, course.z);
            velocityDirty = true;
        }
        if (busy % 6 == 0) w.playSound(null, getX(), getY() + 1, getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 0.9f, 0.9f);
        if (busy % 13 == 0) touched.clear();
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), 2.9)) {
            if (p.getPos().subtract(getPos()).horizontalLength() > 2.3 || Math.abs(p.getY() - getY()) > 1.9 || !touched.add(p)) continue;
            if (p.isBlocking() && p.getRotationVec(1).dotProduct(getPos().subtract(p.getPos()).normalize()) > 0.2) { // жердина вдарилась у щит
                hit(p, 0.5f, 0.3);
                p.playSoundToPlayer(SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1, 0.7f);
                reels(54);
                return;
            }
            hit(p, 0.62f, 0.9);
        }
        if (busy == 0) reels(26);
    }

    /** Закрутилось: стоїть, хитається. */
    private void reels(int ticks) {
        busy = 0;
        dataTracker.set(DIZZY, ticks);
        mind.tires(ticks);
        course = Vec3d.ZERO;
        setVelocity(0, getVelocity().y, 0);
    }

    /** З рукавів вилітають ворони, кружляють над головою, а тоді по одній падають туди, де ти будеш. */
    private void crows(ServerWorld w) {
        int n = 3 + phase() + (Wits.many(this) ? 1 : 0);
        List<ServerPlayerEntity> all = Wits.party(this, 30);
        if (all.isEmpty()) return;
        for (int i = 0; i < n; i++) {
            ServerPlayerEntity p = all.get(i % all.size());
            ShadowBolt b = new ShadowBolt(this, w, (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 0.6f, 0);
            b.becomeCrow();
            b.setPosition(getX(), getY() + 1.9, getZ());
            w.spawnEntity(b);
            int wait = 20 + i * 11;
            double a0 = i * MathHelper.TAU / n;
            Vec3d[] mark = new Vec3d[1];
            ShadowTasks.run(t -> {
                if (b.isRemoved()) return false;
                if (!p.isAlive() || p.getWorld() != w || t > wait + 60) {
                    b.discard();
                    return false;
                }
                if (t < wait) {
                    double a = a0 + t * 0.21, r = Math.min(2.6, 0.5 + t * 0.14);
                    Vec3d to = getPos().add(Math.cos(a) * r, 3.4 + 0.35 * Math.sin(t * 0.3 + a0), Math.sin(a) * r).subtract(b.getPos());
                    b.setVelocity(to.multiply(0.34));
                    if (t == wait - 12) {
                        mark[0] = Skills.ground(w, mind.aim(p, 16).add(0, 1, 0));
                        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, mark[0], 0.95f, 0, 24));
                        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_PARROT_IMITATE_PHANTOM, SoundCategory.HOSTILE, 1, 0.8f);
                    }
                    return true;
                }
                if (mark[0] != null) b.setVelocity(mark[0].add(0, 0.5, 0).subtract(b.getPos()).normalize().multiply(0.98));
                mark[0] = null;
                return true;
            });
        }
    }

    /** Угвинчується в землю й вистромлюється просто під тобою. */
    private void dives(ServerWorld w) {
        if (prey == null) return;
        busy = 24;
        Vec3d at = Skills.ground(w, mind.aim(prey, 20).add(0, 1, 0));
        if (!Sense.safe(w, at) || Math.abs(at.y - prey.getY()) > 3) at = prey.getPos();
        Vec3d to = at;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1, 3, 20));
        Blows.burst(this, to, 1.7f, 19, 3, e -> {
            if (e instanceof ServerPlayerEntity p && hit(p, 1.05f, 0.2)) {
                p.setVelocity(p.getVelocity().x, 0.72, p.getVelocity().z);
                p.velocityModified = true;
            }
        });
        ShadowTasks.run(t -> {
            if (isRemoved() || !isAlive()) return false;
            if (t < 19) return true;
            place(to);
            if (prey != null) face(prey.getPos(), 360);
            puff(14);
            return false;
        });
    }

    /** Розсипається, і довкола тебе вже п'ятеро однакових. Повертається за тобою лише справжнє. */
    private void crowd(ServerWorld w) {
        if (prey == null) return;
        puff(20);
        List<Vec3d> spots = new ArrayList<>();
        double turn = random.nextDouble() * MathHelper.TAU;
        for (int i = 0; i < 5; i++) {
            double a = turn + i * MathHelper.TAU / 5;
            Vec3d at = Skills.ground(w, prey.getPos().add(Math.cos(a) * 5.6, 1.5, Math.sin(a) * 5.6));
            if (Math.abs(at.y - prey.getY()) < 3 && Sense.safe(w, at) && w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at).contract(0.1))) spots.add(at);
        }
        if (spots.size() < 3) return;
        place(spots.remove(random.nextInt(spots.size())));
        for (Vec3d at : spots) {
            Straw c = new Straw(ModEntities.STRAW, w);
            c.dataTracker.set(COPY, true);
            c.dataTracker.set(MODE, FIGHTS);
            c.dataTracker.set(SCARF, scarf());
            c.real = this;
            c.rest = 118;
            c.addCommandTag("straw_copy");
            c.refreshPositionAndAngles(at.x, at.y, at.z, Fauna.bearing(prey.getX() - at.x, prey.getZ() - at.z), 0);
            c.bodyYaw = c.headYaw = c.getYaw();
            w.spawnEntity(c);
            copies.add(c);
            ShadowLogic.fx(c, Net.Fx.at(Net.FX_BURST, at.add(0, 1, 0), 1, 3, 10));
        }
        face(prey.getPos(), 360);
        dataTracker.set(POSE, 0);
        busy = 118;
        for (ServerPlayerEntity p : Wits.party(this, 24)) ShadowLogic.say(p, "straw_crowd");
    }

    private void mimics(ServerWorld w) {
        if (real == null || !real.isAlive() || real.isRemoved() || real.mode() != FIGHTS) {
            discard();
            return;
        }
        rest--;
        if (rest == 17) { // не знайшов справжнього: б'ють усі разом
            dataTracker.set(TRICK, FORK);
            dataTracker.set(WINDUP, 17);
        }
        if (windup() > 0) {
            dataTracker.set(WINDUP, windup() - 1);
            if (windup() == 0 && real.prey != null) fork(w, this, real.prey.getPos());
        }
        if (rest < -REACH) {
            real.copies.remove(this);
            ShadowLogic.puff(this, 8);
            discard();
        }
    }

    private boolean hit(ServerPlayerEntity p, float part, double knock) {
        LivingEntity by = real != null ? real : this;
        boolean done = p.damage(getDamageSources().mobAttack(by), (float) by.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part * (copy() ? 0.6f : 1));
        if (done && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        if (done && isOnFire()) p.setOnFireFor(2);
        return done;
    }

    // ---- Біль ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isIn(DamageTypeTags.IS_FALL) || source.isIn(DamageTypeTags.IS_DROWNING) || mode() == PAL || mode() == HEAP) return false;
        ServerPlayerEntity p = source.getAttacker() instanceof ServerPlayerEntity s ? s : null;
        if (copy()) { // солома в очі
            if (p == null) return false;
            puff(16);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 34, 0, false, false));
            if (real != null) real.copies.remove(this);
            discard();
            return true;
        }
        boolean fire = source.isIn(DamageTypeTags.IS_FIRE);
        if (mode() == STANDS) {
            if (p == null && !fire) return false;
            if (getWorld().isNight() && row() >= 2 && p != null) {
                wakes(p, "straw_wakes");
                return super.damage(source, amount * 0.5f);
            }
            if (amount >= getHealth()) { // удень це просто солома. Але ж до ранку
                dataTracker.set(MODE, HEAP);
                extinguish();
                setHealth(1);
                moved = day((ServerWorld) getWorld());
                puff(40);
                calculateDimensions();
                for (ServerPlayerEntity q : Wits.party(this, 20)) ShadowLogic.say(q, "straw_heap");
                return true;
            }
            return super.damage(source, amount);
        }
        boolean done = super.damage(source, mind.hurts(amount * (fire ? 2 : dizzy() > 0 ? 1.35f : 1)));
        if (done && isAlive() && !copies.isEmpty()) { // знайшов справжнє
            copies.forEach(c -> {
                ShadowLogic.puff(c, 10);
                c.discard();
            });
            copies.clear();
            reels(50);
            if (p != null) ShadowLogic.say(p, "straw_found");
        }
        return done;
    }

    @Override
    public boolean isPushable() {
        return mode() == FIGHTS && !copy();
    }

    @Override
    protected net.minecraft.entity.EntityDimensions getBaseDimensions(net.minecraft.entity.EntityPose pose) {
        net.minecraft.entity.EntityDimensions d = super.getBaseDimensions(pose);
        return dataTracker != null && mode() == HEAP ? net.minecraft.entity.EntityDimensions.changing(0.9f, 0.45f) : d;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (MODE.equals(data)) calculateDimensions();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLOCK_GRASS_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_WITCH_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.55f + 0.1f * random.nextFloat();
    }

    @Override
    public boolean shouldSave() {
        return !copy() && super.shouldSave();
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    protected boolean isDisallowedInPeaceful() {
        return mode() == FIGHTS;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient) for (Straw c : new ArrayList<>(copies)) c.discard();
        super.remove(reason);
    }

    private void frees(int wait) {
        if (getWorld().getServer() != null && owner != null && getWorld().getServer().getPlayerManager().getPlayer(owner) instanceof ServerPlayerEntity p) p.setAttached(last, day((ServerWorld) getWorld()) + wait - 9);
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (copy()) return;
        frees(9);
        for (ServerPlayerEntity p : Wits.party(this, 40)) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.STRAW);
            ShadowLogic.task(p, "straw", 0.2f);
            ShadowLogic.say(p, "straw_dead");
        }
        dropStack(new ItemStack(BRIM));
        dropStack(new ItemStack(Items.WHEAT, 6));
        dropStack(new ItemStack(ModItems.ESSENCE, 4));
        dropStack(new ItemStack(ModItems.DARK_MATTER));
    }

    // ---- Помилувати ----

    /** Вовна стає шарфом свого кольору; -1 - цим не зігрієш. */
    private static int warms(ItemStack s) {
        if (!s.isIn(ItemTags.WOOL)) return -1;
        DyeColor c = DyeColor.byName(Registries.ITEM.getId(s.getItem()).getPath().replace("_wool", ""), DyeColor.RED);
        return c.getEntityColor() & 0xFFFFFF;
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!(player instanceof ServerPlayerEntity p) || hand != Hand.MAIN_HAND || copy()) return ActionResult.PASS;
        ItemStack s = p.getStackInHand(hand);
        if (mode() == PAL) {
            if (p.isSneaking() && s.isEmpty()) { // відпустити
                ShadowLogic.say(p, "straw_leave");
                dropStack(new ItemStack(BRIM));
                frees(3);
                puff(30);
                discard();
            } else {
                ShadowLogic.say(p, "straw_pal");
                dataTracker.set(POSE, 5);
                unseen = -40;
            }
            return ActionResult.SUCCESS;
        }
        if (mode() != STANDS) return ActionResult.PASS;
        int scarf = warms(s);
        if (scarf < 0) {
            ShadowLogic.say(p, row() == 0 ? "straw_look" : row() < 4 ? "straw_cold" : "straw_cold2");
            return ActionResult.SUCCESS;
        }
        s.decrementUnlessCreative(1, p);
        dataTracker.set(SCARF, scarf);
        dataTracker.set(MODE, PAL);
        dataTracker.set(POSE, 5);
        setHealth(getMaxHealth());
        unseen = -60;
        gift = day((ServerWorld) getWorld());
        ((ServerWorld) getWorld()).spawnParticles(ModParticles.RISE, getX(), getY() + 2, getZ(), 12, 0.3, 0.3, 0.3, 0.02);
        getWorld().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM, SoundCategory.NEUTRAL, 1, 0.5f);
        ShadowLogic.say(p, "straw_spare");
        Path.done(p, Path.STRAW_SPARE);
        ShadowLogic.task(p, "straw", 0.2f);
        return ActionResult.SUCCESS;
    }

    /** Вертається на поле й стереже його: при ньому росте швидше, чудовиська обходять стороною, а вранці на порозі гостинець. */
    private void pal(ServerWorld w) {
        boolean eyes = watched();
        unseen = eyes ? Math.min(unseen, 0) : unseen + 1;
        if (unseen > 30 && getPos().squaredDistanceTo(field) > 4) {
            Vec3d at = free(w, field, 2);
            if (at != null) {
                dataTracker.set(ROW, 0);
                place(at);
            }
        }
        if (unseen > 30 && age % 60 == 0) {
            dataTracker.set(POSE, random.nextInt(2));
            ServerPlayerEntity p = near(24);
            if (p != null) headYaw = bodyYaw + MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(p.getX() - getX(), p.getZ() - getZ()) - bodyYaw), -70, 70);
        }
        if (age % 30 == 0) {
            BlockPos.Mutable b = new BlockPos.Mutable();
            for (int i = 0; i < 14; i++) {
                b.set(getBlockX() + random.nextInt(19) - 9, getBlockY() + random.nextInt(3) - 1, getBlockZ() + random.nextInt(19) - 9);
                BlockState s = w.getBlockState(b);
                if (s.getBlock() instanceof CropBlock c && !c.isMature(s)) s.randomTick(w, b.toImmutable(), random);
            }
            for (PathAwareEntity m : w.getEntitiesByClass(PathAwareEntity.class, getBoundingBox().expand(11, 4, 11), e -> e instanceof Monster && e.isAlive() && !(e instanceof Straw) && e.getMaxHealth() < 60)) {
                Vec3d off = NoPenaltyTargeting.findFrom(m, 14, 5, getPos());
                m.setTarget(null);
                if (off != null) m.getNavigation().startMovingTo(off.x, off.y, off.z, 1.25);
            }
        }
        long now = day(w);
        ServerPlayerEntity p = near(40);
        if (now > gift && w.getTimeOfDay() % 24000 < 6000 && p != null && !p.isSleeping()) {
            gift = now;
            int k = random.nextInt(12);
            ItemStack s = k == 0 ? new ItemStack(ModItems.ESSENCE, 2) : k == 1 ? new ItemStack(Items.GOLDEN_CARROT, 2) : k == 2 ? new ItemStack(Items.PUMPKIN_PIE, 2) : k < 6 ? new ItemStack(Items.BREAD, 3) : k < 9 ? new ItemStack(Items.APPLE, 4) : new ItemStack(Items.BAKED_POTATO, 5);
            ItemEntity e = new ItemEntity(w, home.x, home.y + 0.2, home.z, s, 0, 0, 0);
            e.setNeverDespawn();
            w.spawnEntity(e);
            ShadowLogic.say(p, "straw_gift");
        }
    }

    // ---- Вигляд ----

    /** Замах, удар, крутиться, руки з вилами, у повітрі, купа, паморочиться, б'ється, пірнає. */
    private final float[] mood = new float[9], lastMood = new float[9];
    private int was, blow = 99;
    public float spin, lastSpin;
    private final float[] stance = {1, 0, 0, 0, 0, 0}, lastStance = {1, 0, 0, 0, 0, 0};

    /** Наскільки воно зараз у цій позі. */
    public float stance(int i, float delta) {
        return MathHelper.lerp(delta, lastStance[i], stance[i]);
    }

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    /** Скільки тіків тому вдарив. */
    public int blow() {
        return blow;
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        System.arraycopy(stance, 0, lastStance, 0, stance.length);
        for (int i = 0; i < stance.length; i++) stance[i] += ((pose() == i ? 1 : 0) - stance[i]) * (mode() == PAL || mode() == FIGHTS ? 0.16f : 0.9f);
        lastSpin = spin;
        int left = windup(), t = trick();
        if (was > 0 && left == 0) blow = 0;
        else if (blow < 99) blow++;
        was = left;
        boolean whirl = t == SPIN && blow < WHIRL && dizzy() == 0 && mode() == FIGHTS;
        float[] to = {left > 0 ? 1 : 0, blow < 7 ? 1 : 0, whirl ? 1 : 0, 0, isOnGround() ? 0 : 1, mode() == HEAP ? 1 : 0, dizzy() > 0 ? 1 : 0, mode() == FIGHTS ? 1 : 0, t == SINK && (left > 0 && left < 7 || blow < 17) ? 1 : 0}, k = {0.2f, blow < 7 ? 0.5f : 0.2f, 0.16f, 0.5f, 0.45f, 0.35f, 0.2f, 0.12f, blow >= 17 ? 0.6f : 0.16f};
        for (int i = 0; i < mood.length; i++) mood[i] += (to[i] - mood[i]) * k[i];
        spin += 46 * mood[2];
        if (mood[2] < 0.02f) spin += MathHelper.wrapDegrees(-spin) * 0.2f;
    }

    // ---- Капелюх ----

    /** Завмер у капелюсі на дві секунди, і чудовиська мають тебе за опудало. */
    private static void still(ServerPlayerEntity p, ShadowData d) {
        if (!p.getEquippedStack(EquipmentSlot.HEAD).isOf(BRIM)) {
            if (!STILL.isEmpty()) STILL.remove(p.getUuid());
            return;
        }
        boolean stands = d.drift.lengthSquared() < 0.0009 && p.isOnGround() && !p.handSwinging && p.hurtTime == 0 && !p.isUsingItem();
        int n = stands ? STILL.merge(p.getUuid(), 1, Integer::sum) : 0;
        if (!stands) STILL.put(p.getUuid(), 0);
        if (n < 40) return;
        if (n == 40) ShadowLogic.say(p, "hat_still");
        if (n % 5 == 0) Curios.hide(p, 8);
    }

    static boolean poses(PlayerEntity p) {
        return STILL.getOrDefault(p.getUuid(), 0) >= 40;
    }

    private static final class Brim extends Item implements Equipment {
        Brim(Settings s) {
            super(s);
        }

        @Override
        public EquipmentSlot getSlotType() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            return equipAndSwap(this, world, user, hand);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "straw_hat");
        }
    }
}
