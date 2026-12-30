package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.CocoaBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.NetherWartBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Нічна зміна: тіні зі зграї, що пораються біля {@link HouseCandle}. Руду беруть справжню, ту, що лежить у землі під домом,
 * а на її місці лишають камінь, тож ні ям, ні дармових скарбів немає. Проспав ніч - вранці все вже зроблено.
 */
public final class Chores {
    /** Скільки довкола свічки поля, на скільки вглиб і як далеко скрині. */
    private static final int WIDE = 16, FIELD_UP = 6, CHEST = 9;

    private enum Kind {CROP, ORE, SHEEP, LOOT}

    private record Task(Kind kind, BlockPos pos, int entity) {
    }

    private static final class Hand {
        AbyssEcho who;
        Task task;
        final List<ItemStack> bag = new ArrayList<>();
        BlockPos chest;
        int phase, time;
    }

    /** Зміна однієї свічки: хто працює, що ще робити й що вже зроблено. */
    static final class Shift {
        private final List<Hand> hands = new ArrayList<>();
        private final Deque<Task> todo = new ArrayDeque<>();
        private final Set<Long> busy = new HashSet<>();
        private final List<ItemStack> done = new ArrayList<>();
        private int lost;
        private long before = -1, looked = -1000;
        private boolean slept, full;
        private List<BlockPos> chests;
        private long counted;

        void dismiss() {
            for (Hand h : hands) if (h.who != null) h.who.fade();
            hands.clear();
            todo.clear();
            busy.clear();
        }
    }

    /** Біля якої свічки зараз порається зграя кожного: двом одразу не вгодиш, тож десять свічок не дадуть удесятеро більше. */
    private static final Map<UUID, long[]> LIT = new HashMap<>();

    private Chores() {
    }

    static void clear() {
        LIT.clear();
    }

    /** Чи вже горить десь інша його свічка. */
    static boolean elsewhere(ServerWorld w, BlockPos pos, UUID owner) {
        long[] a = LIT.get(owner);
        return a != null && a[0] != pos.asLong() && w.getServer().getTicks() - a[1] < 60;
    }

    /** Скільки помічників у цій зміні. */
    static int crew(int level) {
        return level < ShadowData.LV_GUARD ? 0 : Math.min(5, 1 + (level - ShadowData.LV_GUARD) / 8);
    }

    /** Скільки руди за ніч. */
    public static int ores(int level) {
        return level < ShadowData.LV_GUARD ? 0 : 3 + level / 4;
    }

    // ---- Щотіка кожної свічки ----

    static void tick(ServerWorld w, BlockPos pos, BlockState state, HouseCandle.Entity c) {
        Shift s = c.shift;
        long now = w.getTimeOfDay();
        ServerPlayerEntity p = c.owner == null ? null : w.getServer().getPlayerManager().getPlayer(c.owner);
        int job = state.get(HouseCandle.JOB), level = p == null ? 0 : ShadowData.get(p).level;
        boolean night = w.getRegistryKey() == World.OVERWORLD && Rifts.night(w);
        if (p == null || job == 3 || crew(level) == 0 || p.getWorld() != w || p.squaredDistanceTo(Vec3d.ofCenter(pos)) > 80 * 80) {
            if (!s.hands.isEmpty()) s.dismiss();
            s.before = now;
            return;
        }
        if (elsewhere(w, pos, c.owner)) {
            if (!s.hands.isEmpty()) s.dismiss();
            s.before = now;
            return;
        }
        LIT.put(c.owner, new long[]{pos.asLong(), w.getServer().getTicks()});
        long day = (now + 2000) / 24000;
        if (night && c.night != day) { // нова ніч, нова норма
            c.night = day;
            c.dug = 0;
            c.markDirty();
        }
        if (p.isSleeping() || Dreams.dozing(p)) s.slept = true;
        if (s.before >= 0 && now - s.before > 1500 && s.slept && s.before % 24000 > 12000) finish(w, pos, c, p, job, level); // ніч проспали: робота зроблена
        if (!p.isSleeping() && !Dreams.dozing(p)) s.slept = false;
        s.before = now;
        if (!night) {
            if (!s.hands.isEmpty() && w.getTime() % 20 == 0) {
                for (Hand h : s.hands) for (ItemStack k : h.bag) store(w, pos, s, k);
                s.dismiss();
                report(p, s);
            }
            return;
        }
        if (w.getTime() - s.looked > 160 && s.todo.size() < 3) {
            s.looked = w.getTime();
            look(w, pos, c, job, level);
            if (s.todo.isEmpty()) s.looked += 500; // усе зроблено: заглядати рідше
        }
        int crew = crew(level);
        if (s.hands.size() < crew && !s.todo.isEmpty() && w.getTime() % 24 == 0) {
            Hand h = new Hand();
            Vec3d at = Vec3d.ofBottomCenter(pos).add(Vec3d.fromPolar(0, w.random.nextFloat() * 360).multiply(1.2));
            h.who = AbyssEcho.come(w, AbyssEcho.Who.HELPER, AbyssEcho.Pose.STAND, at, w.random.nextFloat() * 360);
            ShadowLogic.puddle(h.who, 0.8f, 26);
            s.hands.add(h);
        }
        s.hands.removeIf(h -> h.who.isRemoved());
        for (Hand h : s.hands) work(w, pos, c, s, h, p);
    }

    // ---- Що треба зробити ----

    private static void look(ServerWorld w, BlockPos pos, HouseCandle.Entity c, int job, int level) {
        Shift s = c.shift;
        List<Task> found = new ArrayList<>();
        if (job != 2) {
            for (BlockPos at : BlockPos.iterate(pos.add(-WIDE, -FIELD_UP, -WIDE), pos.add(WIDE, FIELD_UP, WIDE))) if (ripe(w, at, w.getBlockState(at)) && !s.busy.contains(at.asLong())) found.add(new Task(Kind.CROP, at.toImmutable(), 0));
            Box near = new Box(pos).expand(WIDE, FIELD_UP, WIDE);
            for (SheepEntity e : w.getEntitiesByClass(SheepEntity.class, near, SheepEntity::isShearable)) if (!s.busy.contains(~(long) e.getId())) found.add(new Task(Kind.SHEEP, e.getBlockPos(), e.getId()));
            for (ItemEntity e : w.getEntitiesByClass(ItemEntity.class, near, e -> e.age > 100 && !e.cannotPickup())) if (!s.busy.contains(~(long) e.getId())) found.add(new Task(Kind.LOOT, e.getBlockPos(), e.getId()));
        }
        found.sort(Comparator.comparingDouble(t -> t.pos.getSquaredDistance(pos)));
        if (job != 1 && c.dug + count(s) < ores(level)) {
            List<Task> ore = new ArrayList<>();
            int deep = 14 + level / 2;
            for (BlockPos at : BlockPos.iterate(pos.add(-WIDE, -deep, -WIDE), pos.add(WIDE, 2, WIDE))) if (ore(w.getBlockState(at), level) && !s.busy.contains(at.asLong())) ore.add(new Task(Kind.ORE, at.toImmutable(), 0));
            ore.sort(Comparator.comparingDouble(t -> t.pos.getSquaredDistance(pos)));
            int k = 0;
            for (Task t : ore.subList(0, Math.min(ore.size(), ores(level) - c.dug - count(s)))) found.add(Math.min(found.size(), k++ * 3 + 1 > found.size() ? found.size() : k * 3 - 2), t); // руда й жнива впереміш
        }
        for (Task t : found) {
            if (s.todo.size() >= 90) break;
            s.todo.add(t);
            s.busy.add(t.kind == Kind.SHEEP || t.kind == Kind.LOOT ? ~(long) t.entity : t.pos.asLong());
        }
    }

    private static int count(Shift s) {
        int n = 0;
        for (Task t : s.todo) if (t.kind == Kind.ORE) n++;
        for (Hand h : s.hands) if (h.task != null && h.task.kind == Kind.ORE && h.phase < 2) n++;
        return n;
    }

    private static boolean ripe(ServerWorld w, BlockPos at, BlockState k) {
        Block b = k.getBlock();
        if (b instanceof CropBlock crop) return crop.isMature(k);
        if (b instanceof NetherWartBlock) return k.get(NetherWartBlock.AGE) == 3;
        if (b instanceof CocoaBlock) return k.get(CocoaBlock.AGE) == 2;
        if (b instanceof SweetBerryBushBlock) return k.get(SweetBerryBushBlock.AGE) == 3;
        if (k.isOf(Blocks.SUGAR_CANE)) return w.getBlockState(at.down()).isOf(Blocks.SUGAR_CANE) && !w.getBlockState(at.down(2)).isOf(Blocks.SUGAR_CANE);
        if (k.isOf(Blocks.MELON) || k.isOf(Blocks.PUMPKIN)) for (Direction d : Direction.Type.HORIZONTAL) { // лише ті, що тримаються стебла
            BlockState stem = w.getBlockState(at.offset(d));
            if ((stem.isOf(Blocks.ATTACHED_MELON_STEM) || stem.isOf(Blocks.ATTACHED_PUMPKIN_STEM)) && stem.get(net.minecraft.state.property.Properties.HORIZONTAL_FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    /** До якої руди вже доросла тінь. */
    private static boolean ore(BlockState k, int level) {
        if (k.isIn(BlockTags.DIAMOND_ORES) || k.isIn(BlockTags.EMERALD_ORES)) return level >= 35;
        if (k.isIn(BlockTags.GOLD_ORES) || k.isIn(BlockTags.REDSTONE_ORES)) return level >= 20 && !k.isOf(Blocks.NETHER_GOLD_ORE);
        return k.isIn(BlockTags.COAL_ORES) || k.isIn(BlockTags.IRON_ORES) || k.isIn(BlockTags.COPPER_ORES) || k.isIn(BlockTags.LAPIS_ORES);
    }

    // ---- Робота ----

    /** Етапи: 0 - шукає справу, 1 - іде до неї, 2 - робить, 3 - несе до скрині, 4 - кладе. */
    private static void work(ServerWorld w, BlockPos pos, HouseCandle.Entity c, Shift s, Hand h, ServerPlayerEntity p) {
        h.time++;
        AbyssEcho e = h.who;
        switch (h.phase) {
            case 0 -> {
                h.task = s.todo.poll();
                if (h.task == null) { // роботи нема: стоїть біля свічки
                    if (h.time % 60 == 0) e.pose(AbyssEcho.Pose.STAND);
                    if (e.squaredDistanceTo(Vec3d.ofBottomCenter(pos)) > 6 * 6) glide(w, e, Vec3d.ofBottomCenter(pos), 0.16);
                    if (h.time > 20 * 40) e.fade();
                    return;
                }
                e.equipStack(EquipmentSlot.MAINHAND, new ItemStack(h.task.kind == Kind.ORE ? Items.IRON_PICKAXE : h.task.kind == Kind.SHEEP ? Items.SHEARS : h.task.kind == Kind.CROP ? Items.IRON_HOE : Items.AIR));
                next(h, 1, AbyssEcho.Pose.STAND);
            }
            case 1 -> {
                Vec3d to = place(w, h.task);
                if (to == null) {
                    next(h, 0, AbyssEcho.Pose.STAND);
                    return;
                }
                if (!glide(w, e, to, 0.2) && h.time < 20 * 25) return;
                next(h, 2, h.task.kind == Kind.ORE ? AbyssEcho.Pose.DIG : AbyssEcho.Pose.HOE);
                if (h.task.kind == Kind.ORE) ShadowLogic.puddle(e, 0.9f, 60);
            }
            case 2 -> {
                boolean dig = h.task.kind == Kind.ORE;
                if (h.time % 9 == 5) w.playSound(null, e.getX(), e.getY(), e.getZ(), dig ? SoundEvents.BLOCK_DEEPSLATE_HIT : SoundEvents.BLOCK_CROP_BREAK, SoundCategory.NEUTRAL, 0.35f, 0.7f + w.random.nextFloat() * 0.3f);
                if (h.time < (dig ? 52 : 16)) return;
                h.bag.addAll(reap(w, h.task, p, c));
                if (h.bag.isEmpty()) {
                    next(h, 0, AbyssEcho.Pose.STAND);
                    return;
                }
                // Поле жнуть оберемком: шість кущів поспіль, а тоді вже до скрині
                if (h.task.kind == Kind.CROP && h.bag.size() < 10 && s.todo.peek() != null && s.todo.peek().kind == Kind.CROP) {
                    next(h, 0, AbyssEcho.Pose.STAND);
                    return;
                }
                h.chest = where(w, pos, s, h.bag.get(0));
                if (h.chest == null) {
                    s.full = true;
                    for (ItemStack k : h.bag) Block.dropStack(w, pos.up(), k);
                    h.bag.clear();
                    next(h, 0, AbyssEcho.Pose.STAND);
                    return;
                }
                e.equipStack(EquipmentSlot.MAINHAND, h.bag.get(0).copyWithCount(1));
                next(h, 3, AbyssEcho.Pose.CARRY);
            }
            case 3 -> {
                Vec3d to = beside(w, h.chest, e.getPos());
                if (!glide(w, e, to, 0.17) && h.time < 20 * 25) return;
                next(h, 4, AbyssEcho.Pose.HOE);
                w.addSyncedBlockEvent(h.chest, w.getBlockState(h.chest).getBlock(), 1, 1);
                if (w.getBlockState(h.chest).getBlock() instanceof ChestBlock) w.playSound(null, h.chest, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.25f, 1.2f);
            }
            default -> {
                if (h.time == 9) {
                    for (ItemStack k : h.bag) store(w, pos, s, k);
                    h.bag.clear();
                    e.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                }
                if (h.time < 18) return;
                w.addSyncedBlockEvent(h.chest, w.getBlockState(h.chest).getBlock(), 1, 0);
                next(h, 0, AbyssEcho.Pose.STAND);
            }
        }
    }

    private static void next(Hand h, int phase, AbyssEcho.Pose pose) {
        h.phase = phase;
        h.time = 0;
        h.who.pose(pose);
    }

    /** Де стати, щоб зробити справу; null - справи вже нема. Руду копають, стоячи просто над нею. */
    private static Vec3d place(ServerWorld w, Task t) {
        if (t.kind == Kind.SHEEP || t.kind == Kind.LOOT) {
            net.minecraft.entity.Entity e = w.getEntityById(t.entity);
            return e == null || e.isRemoved() ? null : e.getPos();
        }
        if (t.kind == Kind.CROP) return ripe(w, t.pos, w.getBlockState(t.pos)) ? Vec3d.ofBottomCenter(t.pos) : null;
        int top = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, t.pos.getX(), t.pos.getZ());
        return new Vec3d(t.pos.getX() + 0.5, top, t.pos.getZ() + 0.5);
    }

    /** Пливе просто до мети; угору й униз плавно, крізь паркани й стіни, як і належить тіні. */
    private static boolean glide(ServerWorld w, AbyssEcho e, Vec3d to, double pace) {
        Vec3d d = to.subtract(e.getPos());
        double flat = d.horizontalLength();
        if (flat < 0.75 && Math.abs(d.y) < 1.2) return true;
        double k = Math.min(1, pace / Math.max(0.01, flat)), x = e.getX() + d.x * k, z = e.getZ() + d.z * k;
        double y = flat > 2 ? Fauna.floor(w, x, e.getY() + 0.3, z, 1.6) : to.y;
        if (Double.isNaN(y)) y = MathHelper.lerp(k, e.getY(), to.y);
        e.walk(x, MathHelper.lerp(0.35, e.getY(), y), z);
        return false;
    }

    /** Зробити справу по-справжньому: повертає здобуте. */
    private static List<ItemStack> reap(ServerWorld w, Task t, ServerPlayerEntity p, HouseCandle.Entity c) {
        List<ItemStack> out = new ArrayList<>();
        BlockState k = w.getBlockState(t.pos);
        switch (t.kind) {
            case ORE -> {
                if (!ore(k, ShadowData.MAX_LEVEL) || !w.canPlayerModifyAt(p, t.pos)) return out;
                out.addAll(Block.getDroppedStacks(k, w, t.pos, null, p, new ItemStack(Items.DIAMOND_PICKAXE)));
                boolean deep = net.minecraft.registry.Registries.BLOCK.getId(k.getBlock()).getPath().startsWith("deepslate");
                w.setBlockState(t.pos, (deep ? Blocks.DEEPSLATE : Blocks.STONE).getDefaultState());
                c.dug++;
                c.markDirty();
            }
            case CROP -> {
                if (!ripe(w, t.pos, k) || !w.canPlayerModifyAt(p, t.pos)) return out;
                out.addAll(Block.getDroppedStacks(k, w, t.pos, null, p, new ItemStack(Items.IRON_HOE)));
                Block b = k.getBlock();
                ItemStack seed = b.getPickStack(w, t.pos, k);
                BlockState young = b instanceof CropBlock crop ? crop.withAge(0) : b instanceof NetherWartBlock ? k.with(NetherWartBlock.AGE, 0) : b instanceof CocoaBlock ? k.with(CocoaBlock.AGE, 0) : null;
                if (young != null) { // одна насінина вертається в землю
                    for (ItemStack o : out) if (o.isOf(seed.getItem())) {
                        o.decrement(1);
                        break;
                    }
                    w.setBlockState(t.pos, young, Block.NOTIFY_ALL);
                } else if (b instanceof SweetBerryBushBlock) {
                    out.clear();
                    out.add(new ItemStack(Items.SWEET_BERRIES, 2 + w.random.nextInt(2)));
                    w.setBlockState(t.pos, k.with(SweetBerryBushBlock.AGE, 1), Block.NOTIFY_ALL);
                } else w.setBlockState(t.pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
                w.spawnParticles(ModParticles.RISE, t.pos.getX() + 0.5, t.pos.getY() + 0.3, t.pos.getZ() + 0.5, 3, 0.2, 0.1, 0.2, 0.01);
            }
            case SHEEP -> {
                if (w.getEntityById(t.entity) instanceof SheepEntity e && e.isShearable()) {
                    e.setSheared(true);
                    w.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ENTITY_SHEEP_SHEAR, SoundCategory.NEUTRAL, 0.6f, 1);
                    out.add(new ItemStack(net.minecraft.registry.Registries.ITEM.get(net.minecraft.util.Identifier.ofVanilla(e.getColor().getName() + "_wool")), 1 + w.random.nextInt(3)));
                }
            }
            case LOOT -> {
                if (w.getEntityById(t.entity) instanceof ItemEntity e && !e.isRemoved()) {
                    out.add(e.getStack().copy());
                    e.discard();
                }
            }
        }
        out.removeIf(ItemStack::isEmpty);
        return out;
    }

    // ---- Скрині ----

    static List<BlockPos> chests(ServerWorld w, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos at : BlockPos.iterate(pos.add(-CHEST, -4, -CHEST), pos.add(CHEST, 5, CHEST))) if (inside(w, at) != null) out.add(at.toImmutable());
        out.sort(Comparator.comparingDouble(b -> b.getSquaredDistance(pos)));
        return out;
    }

    private static Inventory inside(ServerWorld w, BlockPos at) {
        BlockEntity b = w.getBlockEntity(at);
        if (!(b instanceof ChestBlockEntity || b instanceof BarrelBlockEntity) || b instanceof LootableContainerBlockEntity l && l.getLootTable() != null) return null;
        BlockState k = w.getBlockState(at);
        return k.getBlock() instanceof ChestBlock c ? ChestBlock.getInventory(c, k, w, at, true) : (Inventory) b;
    }

    /** Спершу скриня, де таке вже лежить, а тоді будь-яка вільна. */
    private static BlockPos where(ServerWorld w, BlockPos pos, Shift s, ItemStack k) {
        BlockPos free = null;
        if (s.chests == null || Math.abs(w.getTime() - s.counted) > 60) { // вранці речей сотні, а обшукувати все довкола досить раз
            s.chests = chests(w, pos);
            s.counted = w.getTime();
        }
        for (BlockPos at : s.chests) {
            Inventory in = inside(w, at);
            if (in == null) continue;
            boolean same = false, room = false;
            for (int i = 0; i < in.size(); i++) {
                ItemStack o = in.getStack(i);
                if (o.isEmpty()) room = true;
                else if (ItemStack.areItemsAndComponentsEqual(o, k)) {
                    same = true;
                    room |= o.getCount() < o.getMaxCount();
                }
            }
            if (same && room) return at;
            if (room && free == null) free = at;
        }
        return free;
    }

    private static void store(ServerWorld w, BlockPos pos, Shift s, ItemStack k) {
        ItemStack left = k.copy();
        for (int guard = 0; guard < 6 && !left.isEmpty(); guard++) {
            BlockPos at = where(w, pos, s, left);
            if (at == null) break;
            Inventory in = inside(w, at);
            for (int pass = 0; pass < 2; pass++) for (int i = 0; i < in.size() && !left.isEmpty(); i++) {
                ItemStack o = in.getStack(i);
                if (pass == 0 && !o.isEmpty() && ItemStack.areItemsAndComponentsEqual(o, left)) {
                    int n = Math.min(left.getCount(), o.getMaxCount() - o.getCount());
                    o.increment(n);
                    left.decrement(n);
                } else if (pass == 1 && o.isEmpty()) {
                    in.setStack(i, left.copy());
                    left.setCount(0);
                }
            }
            in.markDirty();
        }
        int put = k.getCount() - left.getCount();
        if (put > 0) note(s, k.copyWithCount(put));
        if (!left.isEmpty()) {
            s.full = true;
            s.lost += left.getCount();
            Block.dropStack(w, pos.up(), left);
        }
    }

    private static void note(Shift s, ItemStack k) {
        for (ItemStack o : s.done) if (o.isOf(k.getItem())) {
            o.setCount(o.getCount() + k.getCount());
            return;
        }
        s.done.add(k);
    }

    private static Vec3d beside(ServerWorld w, BlockPos chest, Vec3d from) {
        Vec3d c = Vec3d.ofBottomCenter(chest), d = from.subtract(c).multiply(1, 0, 1);
        if (w.getBlockState(chest).contains(net.minecraft.state.property.Properties.HORIZONTAL_FACING)) d = Vec3d.of(w.getBlockState(chest).get(net.minecraft.state.property.Properties.HORIZONTAL_FACING).getVector());
        return c.add(d.lengthSquared() < 0.01 ? new Vec3d(1, 0, 0) : d.normalize());
    }

    // ---- Ранок ----

    /** Ніч проспали: усе, що встигла б зграя, зроблено разом. */
    private static void finish(ServerWorld w, BlockPos pos, HouseCandle.Entity c, ServerPlayerEntity p, int job, int level) {
        Shift s = c.shift;
        for (Hand h : s.hands) {
            if (h.phase == 1 || h.phase == 2 && h.task != null) h.bag.addAll(reap(w, h.task, p, c));
            for (ItemStack k : h.bag) store(w, pos, s, k);
        }
        int room = 60 * crew(level); // більше рук - більше й устигнуть
        for (int turn = 0; turn < 4 && room > 0; turn++) {
            if (s.todo.isEmpty()) look(w, pos, c, job, level);
            if (s.todo.isEmpty()) break;
            while (!s.todo.isEmpty() && room-- > 0) for (ItemStack k : reap(w, s.todo.poll(), p, c)) store(w, pos, s, k);
        }
        s.dismiss();
        ShadowTasks.run(t -> {
            if (t < 25) return true;
            report(p, s);
            return false;
        });
    }

    private static void report(ServerPlayerEntity p, Shift s) {
        if (s.done.isEmpty()) {
            if (s.full) ShadowLogic.say(p, "candle_full");
            s.full = false;
            s.lost = 0;
            return;
        }
        s.done.sort(Comparator.comparingInt(k -> -k.getCount()));
        List<ItemStack> list = new ArrayList<>();
        for (ItemStack k : s.done.subList(0, Math.min(12, s.done.size()))) list.add(k.copy());
        List<Integer> many = new ArrayList<>();
        for (ItemStack k : list) many.add(k.getCount());
        list.replaceAll(k -> k.copyWithCount(1)); // стіс у пакеті не буває більшим за дозволений, тож кількість їде окремо
        ServerPlayNetworking.send(p, new Net.Tally(list, many, s.lost));
        s.done.clear();
        s.lost = 0;
        s.full = false;
        Lore.say(p, Lore.Line.CHORES);
        Lore.open(p, Lore.Page.CHORES);
        Path.done(p, Path.CANDLE);
        ShadowLogic.task(p, "chores", 0.04f);
        Saga.write(p, Saga.Deed.CHORES, list.get(0).getName(), null);
    }
}
