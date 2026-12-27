package ua.shadowself;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.inventory.LootableInventory;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Капище Погаслих: пʼять стовпів навколо криниці, по одному на кожного, хто починав. Свічки на них не горять ніколи.
 * Пʼятий стовп завжди повалений: Верес пішов.
 */
public class Shrine extends Feature<DefaultFeatureConfig> {
    public static final RegistryKey<LootTable> LOOT = RegistryKey.of(RegistryKeys.LOOT_TABLE, ShadowSelf.id("chests/shrine"));
    private static final int R = 4;

    public Shrine(Codec<DefaultFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        return ctx.getOrigin().getY() >= ctx.getWorld().getSeaLevel() - 1 && build(ctx.getWorld(), ctx.getOrigin(), ctx.getRandom());
    }

    /** Для перевірки командою: перед гравцем. */
    public static boolean build(ServerPlayerEntity p) {
        BlockPos at = p.getBlockPos().offset(p.getHorizontalFacing(), 8);
        return build(p.getServerWorld(), top(p.getServerWorld(), at), p.getRandom());
    }

    private static BlockPos top(StructureWorldAccess w, BlockPos at) {
        BlockPos.Mutable m = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at).mutableCopy();
        while (m.getY() > w.getBottomY() + 1 && w.getBlockState(m.down()).isIn(BlockTags.LOGS)) m.move(Direction.DOWN); // дерево - не земля
        return m.toImmutable();
    }

    private static boolean build(StructureWorldAccess w, BlockPos center, Random r) {
        int y = center.getY();
        if (y > w.getTopY() - 12) return false;
        for (int i = 0; i < 12; i++) { // рівне сухе місце: на схилі коло порветься, у воді потоне
            double a = i * Math.PI / 6;
            BlockPos at = top(w, center.add((int) Math.round(Math.cos(a) * (R + 1)), 0, (int) Math.round(Math.sin(a) * (R + 1))));
            BlockState under = w.getBlockState(at.down());
            if (Math.abs(at.getY() - y) > 2 || !under.getFluidState().isEmpty() || !under.isSolidBlock(w, at.down())) return false;
        }
        if (!w.getFluidState(center.down()).isEmpty()) return false;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
            double far = Math.sqrt(x * x + z * z);
            if (far > R + 1.3) continue;
            boolean edge = far > R - 0.2;
            for (int up = 0; up <= 7; up++) { // місце над колом чисте
                m.set(center, x, up, z);
                BlockState s = w.getBlockState(m);
                if (!s.isAir() && !s.isOf(Blocks.BEDROCK) && (!edge || up > 0 || s.isReplaceable())) put(w, m, Blocks.AIR.getDefaultState());
            }
            if (edge && r.nextFloat() < 0.55f) continue; // край кола зʼїла земля
            m.set(center, x, -1, z);
            put(w, m, floor(r, far));
            for (int down = 2; down <= 5; down++) {
                m.set(center, x, -down, z);
                if (w.getBlockState(m).isSolidBlock(w, m)) break;
                put(w, m, Blocks.COBBLED_DEEPSLATE.getDefaultState());
            }
        }
        put(w, center.down(), Blocks.CHISELED_DEEPSLATE.getDefaultState());
        put(w, center, ModBlocks.WELL.getDefaultState());
        // По кутах криниці стовпчики зі свічками, що давно не горять, а поміж плит просочилась темрява
        for (int i = 0; i < 4; i++) {
            BlockPos at = center.add(i % 2 * 2 - 1, 0, i / 2 * 2 - 1);
            if (r.nextInt(4) == 0) {
                put(w, at, Blocks.DEEPSLATE_TILE_SLAB.getDefaultState());
                continue;
            }
            put(w, at, Blocks.POLISHED_DEEPSLATE_WALL.getDefaultState());
            if (r.nextInt(3) > 0) put(w, at.up(), Blocks.BLACK_CANDLE.getDefaultState().with(CandleBlock.CANDLES, 1 + r.nextInt(3)));
        }
        for (int i = 0; i < 5; i++) {
            BlockPos at = center.add(r.nextInt(5) - 2, -1, r.nextInt(5) - 2);
            if (!at.equals(center.down())) put(w, at, Blocks.SCULK.getDefaultState());
        }
        double turn = r.nextDouble() * Math.PI * 2;
        int fallen = r.nextInt(5);
        for (int i = 0; i < 5; i++) {
            double a = turn + i * Math.PI * 2 / 5;
            BlockPos foot = center.add((int) Math.round(Math.cos(a) * R), 0, (int) Math.round(Math.sin(a) * R));
            base(w, foot);
            if (i == fallen) lying(w, foot, a, r);
            else pillar(w, foot, 2 + (i + fallen) % 4 + r.nextInt(2), r);
        }
        // Скриня під поваленим стовпом, боком до криниці
        double a = turn + (fallen + 0.5) * Math.PI * 2 / 5;
        BlockPos chest = center.add((int) Math.round(Math.cos(a) * (R - 1)), 0, (int) Math.round(Math.sin(a) * (R - 1)));
        base(w, chest);
        Direction face = Direction.getFacing(center.getX() - chest.getX(), 0, center.getZ() - chest.getZ());
        put(w, chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, face.getAxis().isVertical() ? Direction.NORTH : face));
        LootableInventory.setLootTable(w, r, chest, LOOT);
        for (int i = 0; i < 9; i++) { // час: мох, павутиння, щебінь
            BlockPos at = center.add(r.nextInt(R * 2 + 1) - R, 0, r.nextInt(R * 2 + 1) - R);
            if (!w.getBlockState(at).isAir() || !w.getBlockState(at.down()).isSolidBlock(w, at.down())) continue;
            if (i > 0 && Math.abs(at.getX() - center.getX()) + Math.abs(at.getZ() - center.getZ()) < 3) continue; // до криниці дорога вільна
            put(w, at, (i == 0 ? Blocks.COBWEB : i % 3 == 1 ? Blocks.DEEPSLATE_BRICK_SLAB : i % 3 == 2 ? Blocks.MOSS_CARPET : Blocks.COBBLED_DEEPSLATE_SLAB).getDefaultState());
        }
        return true;
    }

    private static BlockState floor(Random r, double far) {
        float k = r.nextFloat();
        if (far < 1.6) return Blocks.POLISHED_DEEPSLATE.getDefaultState();
        Block b = k < 0.34f ? Blocks.DEEPSLATE_TILES : k < 0.56f ? Blocks.CRACKED_DEEPSLATE_TILES : k < 0.72f ? Blocks.COBBLED_DEEPSLATE : k < 0.84f ? Blocks.MOSS_BLOCK : k < 0.93f ? Blocks.SOUL_SOIL : Blocks.GRAVEL;
        return b.getDefaultState();
    }

    /** Під стовпом має бути опора. */
    private static void base(StructureWorldAccess w, BlockPos foot) {
        for (int down = 1; down <= 5; down++) {
            BlockPos at = foot.down(down);
            if (down > 1 && w.getBlockState(at).isSolidBlock(w, at)) return;
            put(w, at, Blocks.DEEPSLATE_BRICKS.getDefaultState());
        }
    }

    private static void pillar(StructureWorldAccess w, BlockPos foot, int height, Random r) {
        for (int i = 0; i < height; i++) put(w, foot.up(i), i == 0 ? Blocks.CHISELED_DEEPSLATE.getDefaultState() : i == height - 1 && r.nextBoolean() ? Blocks.CRACKED_DEEPSLATE_BRICKS.getDefaultState() : Blocks.POLISHED_BASALT.getDefaultState());
        put(w, foot.up(height), Blocks.BLACK_CANDLE.getDefaultState());
    }

    /** Повалений: лежить назовні від кола. */
    private static void lying(StructureWorldAccess w, BlockPos foot, double a, Random r) {
        put(w, foot, Blocks.CHISELED_DEEPSLATE.getDefaultState());
        Direction out = Direction.getFacing(Math.cos(a), 0, Math.sin(a));
        for (int i = 1; i <= 3; i++) {
            BlockPos at = foot.offset(out, i);
            if (i == 2 && r.nextBoolean() || !w.getBlockState(at).isReplaceable() || !w.getBlockState(at.down()).isSolidBlock(w, at.down())) continue;
            put(w, at, Blocks.POLISHED_BASALT.getDefaultState().with(PillarBlock.AXIS, out.getAxis()));
        }
    }

    private static void put(StructureWorldAccess w, BlockPos at, BlockState s) {
        w.setBlockState(at, s, Block.NOTIFY_LISTENERS);
    }
}
