package ua.shadowself;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PaneBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.enums.WallShape;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.World;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Щілини: крізь що протікає калюжа. Двері, ґрати й паркани, усе, що вужче за свій блок, потріскана цегла й решітки. */
public final class Seep {
    /** 0 - суцільне, 1 - протікає з усіх боків, 2 - збоку протікає, а згори тримає. */
    private static final Map<BlockState, Integer> KNOWN = new ConcurrentHashMap<>();

    private Seep() {
    }

    public static int kind(BlockState s) {
        return KNOWN.computeIfAbsent(s, Seep::look);
    }

    private static int look(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof DoorBlock || b instanceof TrapdoorBlock || b instanceof FenceGateBlock || b instanceof FenceBlock || b instanceof LeavesBlock || b == Blocks.IRON_BARS || b == Blocks.MANGROVE_ROOTS) return 1;
        if (b instanceof PaneBlock) return joined(s) > 1 ? 0 : 2; // суцільне вікно щілин не має, а окрема шибка має
        if (b instanceof WallBlock) return walled(s) > 1 ? 0 : 2;
        String id = Registries.BLOCK.getId(b).getPath();
        if (id.contains("cracked") || id.contains("grate")) return 2;
        VoxelShape shape;
        try {
            shape = s.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
        } catch (RuntimeException e) { // чужий блок хоче знати, де він стоїть
            return 0;
        }
        if (shape.isEmpty()) return 0;
        Box box = shape.getBoundingBox();
        return box.minX > 0.01 || box.maxX < 0.99 || box.minZ > 0.01 || box.maxZ < 0.99 ? 2 : 0;
    }

    private static int joined(BlockState s) {
        return (s.get(Properties.NORTH) ? 1 : 0) + (s.get(Properties.SOUTH) ? 1 : 0) + (s.get(Properties.EAST) ? 1 : 0) + (s.get(Properties.WEST) ? 1 : 0);
    }

    private static int walled(BlockState s) {
        return (s.get(Properties.NORTH_WALL_SHAPE) != WallShape.NONE ? 1 : 0) + (s.get(Properties.SOUTH_WALL_SHAPE) != WallShape.NONE ? 1 : 0)
                + (s.get(Properties.EAST_WALL_SHAPE) != WallShape.NONE ? 1 : 0) + (s.get(Properties.WEST_WALL_SHAPE) != WallShape.NONE ? 1 : 0);
    }

    /** Чи пропускає цей блок калюжу, що зараз на висоті feet. */
    public static boolean passes(BlockState s, BlockPos pos, double feet) {
        int k = kind(s);
        return k == 1 || k == 2 && feet < pos.getY() + s.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).getMax(net.minecraft.util.math.Direction.Axis.Y) - 0.02;
    }

    /** У якій щілині зараз калюжа; null - на волі. */
    public static BlockState inside(PlayerEntity p) {
        World w = p.getWorld();
        BlockPos b = BlockPos.ofFloored(p.getX(), p.getY() + 0.06, p.getZ());
        BlockState s = w.getBlockState(b);
        if (kind(s) == 0) return null;
        VoxelShape shape = s.getCollisionShape((BlockView) w, b);
        return !shape.isEmpty() && shape.getMax(net.minecraft.util.math.Direction.Axis.Y) + b.getY() > p.getY() + 0.1 ? s : null;
    }
}
