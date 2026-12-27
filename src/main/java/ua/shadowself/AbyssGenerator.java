package ua.shadowself;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.Attachment;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.inventory.LootableInventory;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.Blender;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.VerticalBlockSample;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Перекладає {@link AbyssLand} і {@link AbyssWorks} на блоки гри. */
public class AbyssGenerator extends ChunkGenerator {
    public static final MapCodec<AbyssGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)).apply(i, AbyssGenerator::new));
    public static final RegistryKey<LootTable> RELIC = RegistryKey.of(RegistryKeys.LOOT_TABLE, ShadowSelf.id("chests/relic"));
    private static final BlockState[] STATES = new BlockState[AbyssMat.ALL.length];

    public AbyssGenerator(BiomeSource biomes) {
        super(biomes);
    }

    public static BlockState state(AbyssMat m) {
        BlockState s = STATES[m.ordinal()];
        if (s == null) STATES[m.ordinal()] = s = make(m);
        return s;
    }

    private static BlockState turned(Block b, Direction.Axis axis) {
        return b.getDefaultState().with(PillarBlock.AXIS, axis);
    }

    private static BlockState make(AbyssMat m) {
        return switch (m) {
            case AIR -> Blocks.AIR.getDefaultState();
            case SEA -> Blocks.WATER.getDefaultState();
            case FILM -> AbyssBlocks.FILM.getDefaultState();
            case STONE -> AbyssBlocks.STONE.getDefaultState();
            case TURF -> AbyssBlocks.TURF.getDefaultState();
            case SOIL -> AbyssBlocks.SOIL.getDefaultState();
            case VEIN -> AbyssBlocks.VEIN.getDefaultState();
            case TILE -> AbyssBlocks.TILE.getDefaultState();
            case MIRROR -> AbyssBlocks.MIRROR.getDefaultState();
            case BRICK -> AbyssBlocks.BRICK.getDefaultState();
            case LOG -> AbyssBlocks.LOG.getDefaultState();
            case LOG_X -> turned(AbyssBlocks.LOG, Direction.Axis.X);
            case LOG_Z -> turned(AbyssBlocks.LOG, Direction.Axis.Z);
            case LEAF -> AbyssBlocks.LEAF.getDefaultState();
            case LEAF_PALE -> AbyssBlocks.LEAF_PALE.getDefaultState();
            case LEAF_EMBER -> AbyssBlocks.LEAF_EMBER.getDefaultState();
            case GRASS -> AbyssBlocks.GRASS.getDefaultState();
            case BLOOM -> AbyssBlocks.BLOOM.getDefaultState();
            case STRAND -> AbyssBlocks.STRAND.getDefaultState();
            case LAMP -> AbyssBlocks.LAMP.getDefaultState();
            case WELL -> ModBlocks.WELL.getDefaultState();
            case POOL -> AbyssBlocks.POOL.getDefaultState();
            case PILLAR -> AbyssBlocks.PILLAR.getDefaultState();
            case PILLAR_X -> turned(AbyssBlocks.PILLAR, Direction.Axis.X);
            case PILLAR_Z -> turned(AbyssBlocks.PILLAR, Direction.Axis.Z);
            case SLAB -> AbyssBlocks.SLAB.getDefaultState();
            case WALL -> AbyssBlocks.WALL.getDefaultState();
            case CANDLE -> Blocks.CANDLE.getDefaultState().with(CandleBlock.LIT, true);
            case PLANK -> Blocks.DARK_OAK_PLANKS.getDefaultState();
            case BEAM -> Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState();
            case BEAM_X -> turned(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X);
            case BEAM_Z -> turned(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z);
            case WINDOW -> AbyssBlocks.WINDOW.getDefaultState();
            case BED_HEAD -> Blocks.PURPLE_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.HEAD);
            case BED_FOOT -> Blocks.PURPLE_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.FOOT);
            case TABLE -> Blocks.DARK_OAK_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP);
            case BENCH -> Blocks.DARK_OAK_SLAB.getDefaultState();
            case DOOR_LOW -> Blocks.DARK_OAK_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH);
            case DOOR_TOP -> Blocks.DARK_OAK_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH).with(DoorBlock.HALF, DoubleBlockHalf.UPPER);
            case ROOF_N -> Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH);
            case ROOF_S -> Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH);
            case ROOF_W -> Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST);
            case ROOF_E -> Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.WEST);
            case RIDGE -> Blocks.DARK_OAK_SLAB.getDefaultState();
            case FENCE -> Blocks.DARK_OAK_FENCE.getDefaultState();
            case HAY -> Blocks.HAY_BLOCK.getDefaultState();
            case PUMPKIN -> Blocks.PUMPKIN.getDefaultState();
            case IRON, ANVIL -> Blocks.POLISHED_BLACKSTONE.getDefaultState();
            case COAL -> AbyssBlocks.EMBER.getDefaultState();
            case THIN -> AbyssBlocks.THIN.getDefaultState();
            case CHAIN -> Blocks.CHAIN.getDefaultState();
            case BELL -> Blocks.BELL.getDefaultState().with(BellBlock.ATTACHMENT, Attachment.CEILING);
            case BANNER -> Blocks.PURPLE_WOOL.getDefaultState();
            case GATE, SAND -> AbyssBlocks.BRICK.getDefaultState();
            case CHEST -> Blocks.CHEST.getDefaultState();
            case BOOKS -> Blocks.BOOKSHELF.getDefaultState();
            case CARPET -> Blocks.RED_CARPET.getDefaultState();
            case POT -> Blocks.POTTED_ALLIUM.getDefaultState();
            case SHARD -> AbyssBlocks.SHARD.getDefaultState();
            case VEIL -> AbyssBlocks.VEIL.getDefaultState();
            case BUD -> AbyssBlocks.BUD.getDefaultState();
        };
    }

    /** Цим сусіди потрібні, щоб зʼєднатися: гра доведе їх сама, коли чанк оживе. */
    private static boolean joins(AbyssMat m) {
        return m == AbyssMat.FENCE || m == AbyssMat.WALL;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> getCodec() {
        return CODEC;
    }

    @Override
    public CompletableFuture<Chunk> populateNoise(Blender blender, NoiseConfig noise, StructureAccessor structures, Chunk chunk) {
        Heightmap floor = chunk.getHeightmap(Heightmap.Type.OCEAN_FLOOR_WG), surface = chunk.getHeightmap(Heightmap.Type.WORLD_SURFACE_WG);
        AbyssMat[] c = new AbyssMat[AbyssLand.HEIGHT];
        BlockPos.Mutable at = new BlockPos.Mutable();
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            AbyssLand.column(x0 + x, z0 + z, c);
            for (int y = 0; y < AbyssLand.HEIGHT; y++) {
                if (c[y] == AbyssMat.AIR) continue;
                BlockState s = state(c[y]);
                chunk.setBlockState(at.set(x, y, z), s, false);
                floor.trackUpdate(x, y, z, s);
                surface.trackUpdate(x, y, z, s);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void generateFeatures(StructureWorldAccess world, Chunk chunk, StructureAccessor structures) {
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        BlockPos.Mutable at = new BlockPos.Mutable();
        Random random = Random.create(cx * 341873128712L + cz * 132897987541L);
        AbyssWorks.Canvas out = (x, y, z, m) -> {
            at.set(x, y, z);
            if (soft(m) && !world.getBlockState(at).isAir()) return; // листя й трава не пробивають каменю
            world.setBlockState(at, state(m), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            if (joins(m)) chunk.markBlockForPostProcessing(at.toImmutable());
            if (m == AbyssMat.CHEST) LootableInventory.setLootTable(world, random, at.toImmutable(), RELIC);
        };
        AbyssWorks.grow(cx, cz, out);
        AbyssWorks.build(cx, cz, out);
    }

    private static boolean soft(AbyssMat m) {
        return switch (m) {
            case GRASS, BLOOM, SHARD, VEIL, BUD, STRAND, LAMP, LEAF, LEAF_PALE, LEAF_EMBER -> true;
            default -> false;
        };
    }

    @Override
    public void carve(ChunkRegion region, long seed, NoiseConfig noise, BiomeAccess biomes, StructureAccessor structures, Chunk chunk, GenerationStep.Carver step) {
    }

    @Override
    public void buildSurface(ChunkRegion region, StructureAccessor structures, NoiseConfig noise, Chunk chunk) {
    }

    @Override
    public void populateEntities(ChunkRegion region) {
    }

    @Override
    public int getWorldHeight() {
        return AbyssLand.HEIGHT;
    }

    @Override
    public int getSeaLevel() {
        return AbyssLand.SEA;
    }

    @Override
    public int getMinimumY() {
        return 0;
    }

    @Override
    public int getHeight(int x, int z, Heightmap.Type type, HeightLimitView world, NoiseConfig noise) {
        AbyssMat[] c = new AbyssMat[AbyssLand.HEIGHT];
        AbyssLand.column(x, z, c);
        for (int y = AbyssLand.HEIGHT - 1; y >= 0; y--) if (c[y] != AbyssMat.AIR && type.getBlockPredicate().test(state(c[y]))) return y + 1;
        return 0;
    }

    @Override
    public VerticalBlockSample getColumnSample(int x, int z, HeightLimitView world, NoiseConfig noise) {
        AbyssMat[] c = new AbyssMat[AbyssLand.HEIGHT];
        AbyssLand.column(x, z, c);
        BlockState[] s = new BlockState[c.length];
        for (int y = 0; y < s.length; y++) s[y] = state(c[y]);
        return new VerticalBlockSample(0, s);
    }

    @Override
    public void getDebugHudText(List<String> text, NoiseConfig noise, BlockPos pos) {
    }
}
