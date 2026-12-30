package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Дорога по всьому, за що можна вхопитися: по підлозі, стіні, стелі й через край блока. */
final class Climb {
    private record Node(BlockPos at, double cost, double all) {
    }

    private static final Direction[] ORDER = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP};

    private Climb() {
    }

    static boolean open(ServerWorld w, BlockPos b) {
        BlockState s = w.getBlockState(b);
        return s.getCollisionShape(w, b).isEmpty() && s.getFluidState().isEmpty() && !s.isOf(net.minecraft.block.Blocks.FIRE);
    }

    static boolean solid(ServerWorld w, BlockPos b) {
        return !w.getBlockState(b).getCollisionShape(w, b).isEmpty();
    }

    /** Куди верх, якщо триматися в цій клітинці. was - як тримався щойно. null - нема за що. */
    static Direction hold(ServerWorld w, BlockPos b, Direction was) {
        if (was != null && was != Direction.UP && solid(w, b.offset(was.getOpposite())) && !solid(w, b.down())) return was;
        for (Direction d : ORDER) if (solid(w, b.offset(d))) return d.getOpposite();
        // Лише ребро: перебирається через край
        for (Direction a : ORDER) for (Direction c : ORDER) if (a.getAxis() != c.getAxis() && solid(w, b.offset(a).offset(c))) return was != null ? was : a.getOpposite();
        return null;
    }

    static boolean grips(ServerWorld w, BlockPos b) {
        return hold(w, b, null) != null;
    }

    /** Скільки порожніх клітинок угору, рахуючи й цю, до трьох. */
    static int room(ServerWorld w, BlockPos b) {
        int n = 0;
        while (n < 3 && open(w, b.up(n))) n++;
        return n;
    }

    /** Найдешевша дорога. price - ціна клітинки понад звичайну. Не дійшов - повертає шлях до найближчого місця, якщо partly, або null. */
    static List<BlockPos> path(ServerWorld w, BlockPos from, BlockPos to, int limit, ToDoubleFunction<BlockPos> price, Predicate<BlockPos> bans, boolean partly) {
        Map<BlockPos, BlockPos> back = new HashMap<>();
        Map<BlockPos, Double> best = new HashMap<>();
        PriorityQueue<Node> next = new PriorityQueue<>((a, b) -> Double.compare(a.all, b.all));
        next.add(new Node(from, 0, 0));
        best.put(from, 0.0);
        BlockPos close = from;
        double near = far(from, to);
        for (int n = 0; n < limit && !next.isEmpty(); n++) {
            Node c = next.poll();
            if (c.cost > best.getOrDefault(c.at, 1e9) + 1e-6) continue;
            double left = far(c.at, to);
            if (left < near) {
                near = left;
                close = c.at;
            }
            if (c.at.equals(to)) return walk(back, to);
            boolean flies = !grips(w, c.at);
            for (Direction d : ORDER) {
                if (flies && d != Direction.DOWN) continue; // падає
                BlockPos b = c.at.offset(d);
                if (bans != null && bans.test(b) || !open(w, b)) continue;
                boolean held = grips(w, b);
                if (!held && d != Direction.DOWN && d.getAxis() == Direction.Axis.Y) continue;
                if (!held && c.at.getY() - 12 > to.getY() + 24) continue;
                double cost = c.cost + 1 + price.applyAsDouble(b) + (held ? 0 : 0.4) + (solid(w, b.down()) ? 0 : 0.12);
                if (cost >= best.getOrDefault(b, 1e9)) continue;
                best.put(b, cost);
                back.put(b, c.at);
                next.add(new Node(b, cost, cost + far(b, to)));
            }
        }
        return partly && !close.equals(from) && grips(w, close) ? walk(back, close) : null;
    }

    private static double far(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }

    private static List<BlockPos> walk(Map<BlockPos, BlockPos> back, BlockPos to) {
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos b = to; b != null; b = back.get(b)) all.add(0, b);
        return all;
    }

    /** Сходинка - це один крок навскоси, а не підйом по стіні: проміжну клітинку прибрати. */
    static List<BlockPos> stairs(ServerWorld w, List<BlockPos> way) {
        List<BlockPos> all = new ArrayList<>(way);
        for (int i = 1; i + 1 < all.size(); i++) {
            BlockPos a = all.get(i - 1), b = all.get(i), c = all.get(i + 1);
            if (Math.abs(a.getY() - c.getY()) != 1 || a.getX() == c.getX() && a.getZ() == c.getZ()) continue;
            if (Math.abs(a.getX() - c.getX()) + Math.abs(a.getZ() - c.getZ()) != 1) continue;
            if (solid(w, a.down()) && solid(w, c.down()) && !solid(w, b.down())) all.remove(i--);
        }
        return all;
    }
}
