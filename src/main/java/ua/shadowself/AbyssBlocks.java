package ua.shadowself;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.Entity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

import java.util.ArrayList;
import java.util.List;

/** З чого зроблена Безодня. Усе, крім плівки, озер і вікна, можна забрати додому. */
public final class AbyssBlocks {
    public static final List<Item> ITEMS = new ArrayList<>();

    public static final Block STONE = add("abyss_stone", new Block(rock(1.6f)));
    public static final Block SOIL = add("abyss_soil", new Block(AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(0.6f).sounds(BlockSoundGroup.SOUL_SOIL)));
    public static final Block TURF = add("abyss_turf", new Block(AbstractBlock.Settings.create().mapColor(MapColor.PURPLE).strength(0.7f).sounds(BlockSoundGroup.MOSS_BLOCK)));
    public static final Block VEIN = add("abyss_vein", new Block(rock(1.6f).luminance(s -> 7)));
    public static final Block TILE = add("abyss_tile", new Block(rock(1.8f)));
    public static final Block BRICK = add("abyss_brick", new Block(rock(1.8f)));
    public static final Block PILLAR = add("abyss_pillar", new PillarBlock(rock(1.8f)));
    public static final Block STAIRS = add("abyss_stairs", new StairsBlock(BRICK.getDefaultState(), rock(1.8f)));
    public static final Block SLAB = add("abyss_slab", new SlabBlock(rock(1.8f)));
    public static final Block WALL = add("abyss_wall", new WallBlock(rock(1.8f).solid()));
    public static final Block MIRROR = add("abyss_mirror", new Block(rock(2.2f).sounds(BlockSoundGroup.GLASS)));
    public static final Block EMBER = add("abyss_ember", new Block(rock(1.6f).luminance(s -> 9)));
    /** Тонке місце: під молотом Глода тріскає. */
    public static final Block THIN = add("abyss_thin", new Block(rock(1.2f).luminance(s -> 8)));
    public static final Block LOG = add("ink_log", new PillarBlock(AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(1.6f).sounds(BlockSoundGroup.NETHER_STEM)));
    public static final Block LEAF = add("ink_leaf", new Leaf(leaf(MapColor.PURPLE)));
    public static final Block LEAF_PALE = add("ink_leaf_pale", new Leaf(leaf(MapColor.LIGHT_BLUE_GRAY)));
    public static final Block LEAF_EMBER = add("ink_leaf_ember", new Leaf(leaf(MapColor.DARK_RED)));
    public static final Block GRASS = add("ink_grass", new Plant(plant().replaceable()));
    public static final Block BLOOM = add("star_bloom", new Plant(plant().luminance(s -> 8)));
    /** Кожен край має й свою рослину: крижаний уламок, рожеву завісу, жарину. */
    public static final Block SHARD = add("frost_shard", new Plant(plant().luminance(s -> 6).sounds(BlockSoundGroup.AMETHYST_CLUSTER)));
    public static final Block VEIL = add("rose_veil", new Plant(plant().luminance(s -> 3)));
    public static final Block BUD = add("cinder_bud", new Plant(plant().luminance(s -> 9)));
    public static final Block STRAND = add("ink_strand", new Hanging(plant().luminance(s -> 2), true));
    public static final Block FIRST_LAMP = add("first_lamp", new Hanging(AbstractBlock.Settings.create().mapColor(MapColor.OFF_WHITE).strength(0.3f).sounds(BlockSoundGroup.AMETHYST_CLUSTER).luminance(s -> 15).nonOpaque().noCollision(), false));
    public static final Block LAMP = add("drop_lamp", new Hanging(AbstractBlock.Settings.create().mapColor(MapColor.ORANGE).strength(0.3f).sounds(BlockSoundGroup.SLIME).luminance(s -> 14).nonOpaque().noCollision(), false));
    public static final Block FILM = only("abyss_film", new Film(AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(-1, 3600000).dropsNothing().sounds(BlockSoundGroup.SLIME).luminance(s -> 2).nonOpaque().allowsSpawning((s, w, p, t) -> false).pistonBehavior(PistonBehavior.BLOCK)));
    /** Озерце: крізь нього йдуть. */
    public static final Block POOL = only("abyss_pool", new Pool(AbstractBlock.Settings.create().mapColor(MapColor.PURPLE).strength(-1, 3600000).dropsNothing().sounds(BlockSoundGroup.SLIME).luminance(s -> 9).noCollision().nonOpaque().pistonBehavior(PistonBehavior.BLOCK)));
    /** Сходинка з чужої тіні: стікає сама. */
    public static final Block STEP = only("shade_step", new ShadeStep(AbstractBlock.Settings.create().mapColor(MapColor.BLACK).strength(0.2f, 0).dropsNothing().sounds(BlockSoundGroup.SLIME).luminance(s -> 3).nonOpaque().ticksRandomly().allowsSpawning((s, w, p, t) -> false).pistonBehavior(PistonBehavior.DESTROY)));
    /** Вікно дому Зорі: то світиться, то ні. */
    public static final Block WINDOW = only("memory_window", new Window(AbstractBlock.Settings.create().mapColor(MapColor.YELLOW).strength(0.4f).dropsNothing().sounds(BlockSoundGroup.GLASS).luminance(s -> s.get(Window.LIT) ? 14 : 0)));

    private AbyssBlocks() {
    }

    static void init() {
    }

    private static AbstractBlock.Settings rock(float strength) {
        return AbstractBlock.Settings.create().mapColor(MapColor.DEEPSLATE_GRAY).strength(strength, 6).requiresTool().sounds(BlockSoundGroup.DEEPSLATE);
    }

    private static AbstractBlock.Settings leaf(MapColor color) {
        return AbstractBlock.Settings.create().mapColor(color).strength(0.2f).sounds(BlockSoundGroup.AZALEA_LEAVES).nonOpaque().suffocates((s, w, p) -> false).blockVision((s, w, p) -> false).allowsSpawning((s, w, p, t) -> false);
    }

    private static AbstractBlock.Settings plant() {
        return AbstractBlock.Settings.create().mapColor(MapColor.PURPLE).noCollision().breakInstantly().sounds(BlockSoundGroup.ROOTS).pistonBehavior(PistonBehavior.DESTROY);
    }

    private static Block add(String name, Block b) {
        only(name, b);
        ITEMS.add(Registry.register(Registries.ITEM, ShadowSelf.id(name), new BlockItem(b, new Item.Settings())));
        return b;
    }

    private static Block only(String name, Block b) {
        return Registry.register(Registries.BLOCK, ShadowSelf.id(name), b);
    }

    private static class Leaf extends Block {
        Leaf(Settings s) {
            super(s);
        }

        @Override
        protected int getOpacity(BlockState state, BlockView world, BlockPos pos) {
            return 1;
        }
    }

    private static class Plant extends PlantBlock {
        private static final MapCodec<Plant> CODEC = createCodec(Plant::new);
        private static final VoxelShape SHAPE = createCuboidShape(2, 0, 2, 14, 12, 14);

        Plant(Settings s) {
            super(s);
        }

        @Override
        protected MapCodec<? extends PlantBlock> getCodec() {
            return CODEC;
        }

        @Override
        protected boolean canPlantOnTop(BlockState floor, BlockView world, BlockPos pos) {
            return floor.isOf(TURF) || floor.isOf(SOIL) || floor.isOf(EMBER) || floor.isIn(BlockTags.DIRT);
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
            return SHAPE;
        }
    }

    /** Те, що висить: пасмо й крапля на його кінці. */
    private static class Hanging extends Block {
        private static final VoxelShape STRAND_SHAPE = createCuboidShape(3, 0, 3, 13, 16, 13), DROP = createCuboidShape(4, 2, 4, 12, 16, 12);
        private final boolean strand;

        Hanging(Settings s, boolean strand) {
            super(s);
            this.strand = strand;
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
            return strand ? STRAND_SHAPE : DROP;
        }

        @Override
        protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
            if (!strand && world.getBlockState(pos.down()).isSideSolidFullSquare(world, pos.down(), Direction.UP)) return true; // крапля може й лежати
            BlockState up = world.getBlockState(pos.up());
            return up.isOf(STRAND) || up.getBlock() instanceof Leaf || up.isSideSolidFullSquare(world, pos.up(), Direction.DOWN) || !strand && world.getBlockState(pos.down()).isIn(BlockTags.WALLS);
        }

        @Override
        protected BlockState getStateForNeighborUpdate(BlockState state, Direction side, BlockState other, WorldAccess world, BlockPos pos, BlockPos otherPos) {
            return side.getAxis().isVertical() && !state.canPlaceAt(world, pos) ? Blocks.AIR.getDefaultState() : super.getStateForNeighborUpdate(state, side, other, world, pos, otherPos);
        }

        @Override
        protected net.minecraft.util.ActionResult onUse(BlockState state, World world, BlockPos pos, net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.hit.BlockHitResult hit) {
            if (!state.isOf(LAMP)) return super.onUse(state, world, pos, player, hit);
            if (world instanceof net.minecraft.server.world.ServerWorld w) Chimes.ring(w, pos, player);
            return net.minecraft.util.ActionResult.success(world.isClient);
        }

        @Override
        protected void onProjectileHit(World world, BlockState state, net.minecraft.util.hit.BlockHitResult hit, net.minecraft.entity.projectile.ProjectileEntity shot) {
            if (state.isOf(LAMP) && world instanceof net.minecraft.server.world.ServerWorld w) Chimes.ring(w, hit.getBlockPos(), shot.getOwner());
        }

        @Override
        public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
            if (!strand && random.nextInt(9) == 0) world.addParticle(ModParticles.RISE, pos.getX() + 0.35 + random.nextDouble() * 0.3, pos.getY() + 0.1, pos.getZ() + 0.35 + random.nextDouble() * 0.3, 0, 0.02, 0);
        }
    }

    private static class Film extends Block {
        Film(Settings s) {
            super(s);
        }

        @Override
        protected boolean isSideInvisible(BlockState state, BlockState other, Direction side) {
            return other.isOf(this) || super.isSideInvisible(state, other, side);
        }

        /** Час призначають лише мосту з дзвонів: як біля нього нікого не лишилось, він тане сам, коли сюди знову прийдуть. */
        @Override
        protected void scheduledTick(BlockState state, net.minecraft.server.world.ServerWorld w, BlockPos pos, net.minecraft.util.math.random.Random random) {
            if (Memories.busy(AbyssLand.VILHA)) w.scheduleBlockTick(pos, this, 20 * 40); // мостом саме йдуть
            else w.setBlockState(pos, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
        }

        @Override
        protected VoxelShape getCameraCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
            return VoxelShapes.empty();
        }
    }

    private static class Pool extends Block {
        private static final VoxelShape SHAPE = createCuboidShape(0, 0, 0, 16, 13, 16);

        Pool(Settings s) {
            super(s);
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
            return SHAPE;
        }

        @Override
        protected boolean isSideInvisible(BlockState state, BlockState other, Direction side) {
            return other.isOf(this) || super.isSideInvisible(state, other, side);
        }

        @Override
        protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
            if (entity instanceof ServerPlayerEntity p) Abyss.wade(p, pos);
        }
    }

    public static class Window extends Block {
        public static final BooleanProperty LIT = Properties.LIT;

        Window(Settings s) {
            super(s);
            setDefaultState(getDefaultState().with(LIT, true));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
            b.add(LIT);
        }
    }
}
