package ua.shadowself;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockView;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Острів на хмарі, якого нема на жодній мапі. Є, поки на ньому хтось є: далі розвіюється, і неба ніхто не зіпсував. */
public final class Islet {
    public static final int WIDE = 15, TOP = 222;
    public static final Block CLOUD = Registry.register(Registries.BLOCK, ShadowSelf.id("cloud"), new Cloud(soft(), false)), STEP = Registry.register(Registries.BLOCK, ShadowSelf.id("cloud_step"), new Cloud(soft(), true));
    /** Хмаринка в слоїку: випусти під ноги, хоч би й у повітрі, і дванадцять секунд стоїш на ній. */
    public static final Item JAR = Curios.item("cloud_jar", new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON), 20, (p, s) -> {
        ServerWorld w = p.getServerWorld();
        BlockPos c = BlockPos.ofFloored(p.getX(), p.getY() - 0.6, p.getZ());
        int n = 0;
        for (BlockPos b : BlockPos.iterate(c.add(-1, 0, -1), c.add(1, 0, 1))) if (w.getBlockState(b).isReplaceable() && w.getFluidState(b).isEmpty() && w.setBlockState(b, STEP.getDefaultState())) n++;
        if (n == 0) return false;
        s.decrementUnlessCreative(1, p);
        p.fallDistance = 0;
        p.setVelocity(p.getVelocity().x, Math.max(0, p.getVelocity().y), p.getVelocity().z);
        p.velocityModified = true;
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.PLAYERS, 1, 1.4f);
        if (!p.isOnGround()) Path.done(p, Path.BALLOON_CLOUD);
        return true;
    });
    private static final Item[] GOODS = {Items.GOLDEN_APPLE, Items.SPYGLASS, Items.MUSIC_DISC_WAIT, Items.MUSIC_DISC_OTHERSIDE, Items.NAME_TAG, Items.EXPERIENCE_BOTTLE, Items.DIAMOND, Items.PHANTOM_MEMBRANE, Items.HONEY_BOTTLE, Items.AMETHYST_SHARD, Items.GOLDEN_CARROT, Items.FIREWORK_ROCKET};

    private Islet() {
    }

    static void init() {
    }

    private static AbstractBlock.Settings soft() {
        return AbstractBlock.Settings.create().mapColor(MapColor.WHITE).strength(0.25f).sounds(BlockSoundGroup.WOOL).dropsNothing().allowsSpawning((s, w, p, t) -> false);
    }

    /** Хмара: падати на неї не боляче, а тимчасова сама розвіюється. */
    private static final class Cloud extends Block {
        private final boolean brief;

        Cloud(Settings s, boolean brief) {
            super(s);
            this.brief = brief;
        }

        @Override
        public void onLandedUpon(World world, BlockState state, BlockPos pos, Entity e, float fallDistance) {
        }

        @Override
        public void onEntityLand(BlockView world, Entity e) {
            double y = e.getVelocity().y;
            e.setVelocity(e.getVelocity().multiply(1, 0, 1).add(0, y < -0.35 && !e.isSneaking() ? -y * 0.45 : 0, 0));
        }

        @Override
        protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState old, boolean notify) {
            if (brief && !world.isClient) world.scheduleBlockTick(pos, this, 210 + world.random.nextInt(60));
        }

        @Override
        protected void scheduledTick(BlockState state, ServerWorld w, BlockPos pos, Random random) {
            if (!brief) return;
            for (ServerPlayerEntity p : w.getPlayers()) if (p.isOnGround() && p.getBlockPos().down().isWithinDistance(pos, 1.6)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 60, 0, false, false)); // тане й сама ж опускає
            w.removeBlock(pos, false);
            w.spawnParticles(net.minecraft.particle.ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0.01);
        }
    }

    // ---- Пам'ять: щоб перезапуск не лишив у небі чужого острова ----

    private static final class Kept extends PersistentState {
        final List<Long> all = new ArrayList<>();

        static Kept read(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            Kept k = new Kept();
            for (long l : n.getLongArray("isles")) k.all.add(l);
            return k;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            n.putLongArray("isles", all);
            return n;
        }
    }

    private static Kept kept(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(new PersistentState.Type<>(Kept::new, Kept::read, null), "shadowself_isles");
    }

    static void open(MinecraftServer server) {
        for (long l : List.copyOf(kept(server).all)) clear(server.getOverworld(), BlockPos.fromLong(l));
    }

    /** Хто лишився в небі сам, коли острова вже нема, той падає пір'їною. */
    static void join(ServerPlayerEntity p) {
        if (p.getWorld().getRegistryKey() == World.OVERWORLD && p.getY() > TOP - 30 && !p.isOnGround() && p.getWorld().isAir(p.getBlockPos().down())) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 90, 0, false, false));
    }

    // ---- Будова ----

    /** Чи порожнє там небо. */
    static boolean free(ServerWorld w, BlockPos c) {
        for (int x = -WIDE; x <= WIDE; x += 5) for (int z = -WIDE; z <= WIDE; z += 5) for (int y = -8; y <= 12; y += 4) if (!w.getBlockState(c.add(x, y, z)).isAir()) return false;
        return true;
    }

    private static double rim(double a, int seed) {
        return 10.8 + 1.5 * Math.sin(a * 3 + seed) + 0.9 * Math.sin(a * 5 - seed * 1.7);
    }

    private static void put(ServerWorld w, BlockPos b, BlockState s) {
        w.setBlockState(b, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }

    /** dock - куди дивиться причал. Повертає, де на ньому стати. */
    public static Vec3d build(ServerWorld w, BlockPos c, Direction dock, int kind, Random r) {
        Kept k = kept(w.getServer());
        k.all.add(c.asLong());
        k.markDirty();
        int seed = r.nextInt(100);
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) {
            double d = Math.sqrt(x * x + z * z), a = Math.atan2(z, x), edge = rim(a, seed);
            if (d > edge + 0.4) continue;
            double t = d / edge, puff = 0.8 * Math.sin(x * 0.9 + seed) * Math.cos(z * 0.8 - seed), deep = (1 - t * t) * 5.2 + 1 + puff;
            boolean green = d < edge * 0.66 + 0.6 * puff;
            for (int y = 0; y > -deep; y--) put(w, b.set(c, x, y, z), y == 0 && green ? Blocks.GRASS_BLOCK.getDefaultState() : y == -1 && green ? Blocks.DIRT.getDefaultState() : CLOUD.getDefaultState());
            if (!green && t > 0.8 && puff > 0.34) put(w, b.set(c, x, 1, z), CLOUD.getDefaultState());
            if (green && r.nextInt(7) == 0) put(w, b.set(c, x, 1, z), (switch (r.nextInt(6)) {
                case 0 -> Blocks.AZURE_BLUET;
                case 1 -> Blocks.OXEYE_DAISY;
                case 2 -> Blocks.BLUE_ORCHID;
                case 3 -> Blocks.PINK_TULIP;
                default -> Blocks.SHORT_GRASS;
            }).getDefaultState());
        }
        Direction side = dock.rotateYClockwise();
        // Причал
        for (int i = 8; i <= 13; i++) for (int j = -1; j <= 1; j++) {
            BlockPos at = c.offset(dock, i).offset(side, j);
            put(w, at, Blocks.SPRUCE_PLANKS.getDefaultState());
            put(w, at.up(), Blocks.AIR.getDefaultState());
            put(w, at.up(2), Blocks.AIR.getDefaultState());
        }
        for (int j = -1; j <= 1; j += 2) {
            BlockPos at = c.offset(dock, 13).offset(side, j).up();
            put(w, at, Blocks.SPRUCE_FENCE.getDefaultState());
            put(w, at.up(), j < 0 ? Blocks.LANTERN.getDefaultState() : Blocks.SPRUCE_FENCE.getDefaultState());
            if (j > 0) put(w, at.up(2), Blocks.LANTERN.getDefaultState());
        }
        switch (kind) {
            case 0 -> garden(w, c, dock, side, r);
            case 1 -> library(w, c, dock, side);
            default -> ruin(w, c, dock, side);
        }
        BlockPos box = c.offset(dock.getOpposite(), 5).offset(side, kind == 1 ? 3 : -3).up();
        put(w, box, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, dock));
        if (w.getBlockEntity(box) instanceof ChestBlockEntity e) fill(e, r);
        for (int i = 0; i < 2; i++) { // вівці, самі як хмарки
            SheepEntity s = EntityType.SHEEP.create(w);
            if (s == null) break;
            s.refreshPositionAndAngles(c.getX() + 0.5 + side.getOffsetX() * (i == 0 ? 2 : -2), c.getY() + 1, c.getZ() + 0.5 + side.getOffsetZ() * (i == 0 ? 2 : -2), r.nextInt(360), 0);
            s.setPersistent();
            s.addCommandTag("shadowself_isle");
            w.spawnEntity(s);
        }
        return Vec3d.ofBottomCenter(c.offset(dock, 10).up());
    }

    private static void fill(ChestBlockEntity e, Random r) {
        List<ItemStack> all = new ArrayList<>(List.of(new ItemStack(JAR, 2 + r.nextInt(2)), new ItemStack(ModItems.ESSENCE, 4 + r.nextInt(4)), new ItemStack(ModItems.DARK_MATTER, 1 + r.nextInt(2))));
        for (int i = 0; i < 4; i++) {
            Item g = GOODS[r.nextInt(GOODS.length)];
            all.add(new ItemStack(g, g == Items.EXPERIENCE_BOTTLE || g == Items.FIREWORK_ROCKET || g == Items.AMETHYST_SHARD ? 4 + r.nextInt(5) : 1));
        }
        for (ItemStack s : all) {
            int slot = r.nextInt(27);
            while (!e.getStack(slot).isEmpty()) slot = (slot + 1) % 27;
            e.setStack(slot, s);
        }
    }

    private static void tree(ServerWorld w, BlockPos at, Block log, Block leaf, int tall) {
        for (int i = 0; i < tall; i++) put(w, at.up(i), log.getDefaultState());
        for (BlockPos b : BlockPos.iterate(at.add(-3, tall - 2, -3), at.add(3, tall + 2, 3))) {
            double d = Math.sqrt(b.getSquaredDistance(at.up(tall))), y = b.getY() - at.getY() - tall;
            if (d < 3.1 - Math.abs(y) * 0.25 + 0.5 * Math.sin(b.getX() * 2.1 + b.getZ() * 1.3) && w.getBlockState(b).isAir()) put(w, b.toImmutable(), leaf.getDefaultState().with(LeavesBlock.PERSISTENT, true));
        }
    }

    private static void garden(ServerWorld w, BlockPos c, Direction dock, Direction side, Random r) {
        tree(w, c.offset(side, 4).offset(dock.getOpposite()).up(), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 4);
        for (BlockPos b : BlockPos.iterate(c.offset(side, -3).offset(dock, 1).add(-1, 0, -1), c.offset(side, -3).offset(dock, 1).add(1, 0, 1))) {
            put(w, b.toImmutable(), Blocks.WATER.getDefaultState());
            put(w, b.up(), Blocks.AIR.getDefaultState());
            put(w, b.down(), Blocks.CLAY.getDefaultState());
        }
        put(w, c.offset(side, -3).offset(dock, 1).up(), Blocks.LILY_PAD.getDefaultState());
        for (int i = 0; i < 2; i++) put(w, c.offset(side, 1 + i).offset(dock.getOpposite(), 3).up(), Blocks.CHERRY_STAIRS.getDefaultState().with(StairsBlock.FACING, dock.getOpposite()));
        put(w, c.offset(side, 3).offset(dock.getOpposite(), 3).up(), Blocks.SPRUCE_FENCE.getDefaultState());
        put(w, c.offset(side, 3).offset(dock.getOpposite(), 3).up(2), Blocks.LANTERN.getDefaultState());
        for (int i = 0; i < 14; i++) {
            BlockPos at = c.add(r.nextInt(11) - 5, 1, r.nextInt(11) - 5);
            if (w.getBlockState(at).isAir() && w.getBlockState(at.down()).isOf(Blocks.GRASS_BLOCK)) put(w, at, Blocks.PINK_PETALS.getDefaultState());
        }
    }

    /** Кімната без стін: полиці, крісло, стіл і книжка, розгорнута на тій самій сторінці. */
    private static void library(ServerWorld w, BlockPos c, Direction dock, Direction side) {
        Direction back = dock.getOpposite();
        for (int j = -3; j <= 1; j++) for (int y = 1; y <= 3 - (j == -3 || j == 1 ? 1 : 0); y++) put(w, c.offset(back, 4).offset(side, j).up(y), Blocks.BOOKSHELF.getDefaultState());
        for (int i = 1; i <= 3; i++) put(w, c.offset(back, 4 - i).offset(side, -4).up(), Blocks.BOOKSHELF.getDefaultState());
        for (int i = 0; i < 3; i++) for (int j = -2; j <= 0; j++) put(w, c.offset(back, 1 + i).offset(side, j).up(), Blocks.LIGHT_BLUE_CARPET.getDefaultState());
        put(w, c.offset(back, 2).offset(side, -1).up(), Blocks.LECTERN.getDefaultState().with(Properties.HORIZONTAL_FACING, back));
        put(w, c.offset(back, 1).offset(side, -1).up(), Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, dock));
        put(w, c.offset(back, 4).offset(side, -3).up(3), Blocks.LANTERN.getDefaultState());
        tree(w, c.offset(side, 5).offset(dock, 2).up(), Blocks.BIRCH_LOG, Blocks.AZALEA_LEAVES, 4);
    }

    /** Чиясь обсерваторія: коло колон, посередині дзвін. */
    private static void ruin(ServerWorld w, BlockPos c, Direction dock, Direction side) {
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + 0.2;
            BlockPos at = c.add((int) Math.round(Math.cos(a) * 5), 1, (int) Math.round(Math.sin(a) * 5));
            int tall = 1 + Math.floorMod(i * 5, 4);
            for (int y = 0; y < tall; y++) put(w, at.up(y), (y == tall - 1 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR).getDefaultState());
            if (tall == 4) put(w, at.up(4), Blocks.LANTERN.getDefaultState());
        }
        for (BlockPos b : BlockPos.iterate(c.add(-2, 0, -2), c.add(2, 0, 2))) if (Math.abs(b.getX() - c.getX()) + Math.abs(b.getZ() - c.getZ()) < 4) {
            put(w, b.toImmutable(), ((b.getX() + b.getZ()) % 2 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.CALCITE).getDefaultState());
            put(w, b.up(), Blocks.AIR.getDefaultState());
        }
        put(w, c.up(), Blocks.BELL.getDefaultState());
        tree(w, c.offset(side, 6).offset(dock.getOpposite(), 3).up(), Blocks.OAK_LOG, Blocks.FLOWERING_AZALEA_LEAVES, 3);
    }

    /** Розвіяти. */
    public static void clear(ServerWorld w, BlockPos c) {
        Kept k = kept(w.getServer());
        k.all.remove(c.asLong());
        k.markDirty();
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(Vec3d.ofCenter(c)) < 30 * 30) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 90, 0, false, false));
        for (SheepEntity s : w.getEntitiesByClass(SheepEntity.class, new net.minecraft.util.math.Box(c).expand(24), s -> s.getCommandTags().contains("shadowself_isle"))) s.discard();
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int y = 12; y >= -9; y--) for (int x = -WIDE - 1; x <= WIDE + 1; x++) for (int z = -WIDE - 1; z <= WIDE + 1; z++) {
            b.set(c, x, y, z);
            if (w.getBlockState(b).isAir()) continue;
            if (w.getBlockEntity(b) instanceof net.minecraft.inventory.Inventory i) i.clear();
            put(w, b, Blocks.AIR.getDefaultState());
            if (w.random.nextInt(9) == 0) w.spawnParticles(net.minecraft.particle.ParticleTypes.CLOUD, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 2, 0.4, 0.4, 0.4, 0.01);
        }
    }

    static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
