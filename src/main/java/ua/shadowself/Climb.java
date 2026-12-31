package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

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
        return (ajar(s) || s.getCollisionShape(w, b).isEmpty()) && s.getFluidState().isEmpty() && !s.isOf(net.minecraft.block.Blocks.FIRE);
    }

    static boolean solid(ServerWorld w, BlockPos b) {
        BlockState s = w.getBlockState(b);
        return !ajar(s) && !s.getCollisionShape(w, b).isEmpty();
    }

    /** Відчинені двері: полотно збоку, а прохід вільний. */
    private static boolean ajar(BlockState s) {
        return s.getBlock() instanceof net.minecraft.block.DoorBlock && s.get(net.minecraft.block.DoorBlock.OPEN);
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
        Map<BlockPos, Boolean> gripped = new HashMap<>();
        BlockPos close = from;
        double near = far(from, to);
        for (int n = 0; n < limit && !next.isEmpty(); n++) {
            Node c = next.poll();
            if (c.cost > best.getOrDefault(c.at, 1e9) + 1e-6) continue;
            double left = far(c.at, to);
            if (left < near && (c.at.equals(from) || gripped.computeIfAbsent(c.at, k -> grips(w, k)))) {
                near = left;
                close = c.at;
            }
            if (c.at.equals(to)) return walk(back, to);
            boolean flies = !gripped.computeIfAbsent(c.at, k -> grips(w, k));
            for (Direction d : ORDER) {
                if (flies && d != Direction.DOWN) continue; // падає
                BlockPos b = c.at.offset(d);
                if (bans != null && bans.test(b) || !open(w, b)) continue;
                boolean held = gripped.computeIfAbsent(b, k -> grips(w, k));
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
            if (solid(w, a.up()) || solid(w, c.up())) continue; // в отвір заходить рівно, а не навскоси крізь його край
            if (solid(w, a.down()) && solid(w, c.down()) && !solid(w, b.down())) all.remove(i--);
        }
        return all;
    }

    /** Дорога точками й за що в кожній триматися. */
    record Way(List<Vec3d> at, List<Direction> hold) {
    }

    /** По одній площині іде навпростець, а не клітинками, як тура. Крізь дорогі клітинки (де його видно) не зрізає. */
    static Way straight(ServerWorld w, List<Vec3d> at, List<Direction> hold, ToDoubleFunction<BlockPos> price) {
        List<Vec3d> all = new ArrayList<>();
        List<Direction> up = new ArrayList<>();
        int i = 0, end = at.size() - 1;
        while (i < end) {
            Direction g = hold.get(i);
            int far = i + 1;
            if (g != null) {
                double worst = 0;
                int room = 3;
                for (int j = i; j <= end && j <= i + 20 && hold.get(j) == g && flat(at.get(i), at.get(j), g); j++) {
                    BlockPos b = BlockPos.ofFloored(at.get(j).add(0, 0.5, 0));
                    worst = Math.max(worst, price.applyAsDouble(b));
                    if (g == Direction.UP) room = Math.min(room, room(w, b));
                    if (j > i + 1 && clear(w, at.get(i), at.get(j), g, price, worst, room)) far = j;
                }
            }
            Vec3d a = at.get(i), b = at.get(far);
            int n = far == i + 1 ? 1 : Math.max(1, (int) Math.round(a.distanceTo(b)));
            for (int k = 0; k < n; k++) {
                all.add(a.lerp(b, k / (double) n));
                up.add(g);
            }
            i = far;
        }
        all.add(at.get(end));
        up.add(hold.get(end));
        return new Way(all, up);
    }

    private static boolean flat(Vec3d a, Vec3d b, Direction g) {
        return Math.abs(a.getComponentAlongAxis(g.getAxis()) - b.getComponentAlongAxis(g.getAxis())) < 0.01;
    }

    private static boolean clear(ServerWorld w, Vec3d a, Vec3d b, Direction g, ToDoubleFunction<BlockPos> price, double worst, int room) {
        Vec3d d = b.subtract(a), side = d.normalize().crossProduct(Vec3d.of(g.getVector())).multiply(0.34);
        int n = (int) Math.ceil(d.length() / 0.25);
        for (int i = 0; i <= n; i++) for (int s = -1; s <= 1; s++) {
            BlockPos q = BlockPos.ofFloored(a.lerp(b, i / (double) n).add(side.multiply(s)).add(0, 0.5, 0));
            if (!open(w, q) || !solid(w, q.offset(g.getOpposite())) || g == Direction.UP && room(w, q) < room) return false;
            if (s == 0 && price.applyAsDouble(q) > worst + 0.5) return false;
        }
        return true;
    }

    /** Місце на дорозі: кути між відрізками заокруглено. */
    static Vec3d point(List<Vec3d> way, double along) {
        int end = way.size() - 1, j = Math.max(0, Math.min(end, (int) Math.floor(along + 0.5)));
        double s = Math.max(0, Math.min(1, along - j + 0.5));
        Vec3d at = way.get(j);
        if (end == 0) return at;
        if (j == 0) return at.lerp(at.lerp(way.get(1), 0.5), Math.max(0, s * 2 - 1));
        Vec3d in = way.get(j - 1).lerp(at, 0.5);
        if (j == end) return in.lerp(at, Math.min(1, s * 2));
        Vec3d out = at.lerp(way.get(j + 1), 0.5);
        return in.multiply((1 - s) * (1 - s)).add(at.multiply(2 * s * (1 - s))).add(out.multiply(s * s));
    }

    /** Куди верх у кутку: просто між тими двома поверхнями, з однієї на другу. */
    private static Vec3d normal(List<Vec3d> way, List<Direction> hold, int i) {
        Direction g = hold.get(i), next = i + 1 < hold.size() ? hold.get(i + 1) : g, was = i > 0 ? hold.get(i - 1) : g;
        if (g == null) return was != null ? Vec3d.of(was.getVector()) : Vec3d.of(Direction.UP.getVector());
        Vec3d n = Vec3d.of(g.getVector());
        boolean turns = i > 0 && i + 1 < way.size() && way.get(i).subtract(way.get(i - 1)).normalize().dotProduct(way.get(i + 1).subtract(way.get(i)).normalize()) < 0.6;
        if (!turns) return n;
        if (next != null && next != g && next != g.getOpposite()) return n.add(Vec3d.of(next.getVector())).normalize();
        if (was != null && was != g && was != g.getOpposite()) return n.add(Vec3d.of(was.getVector())).normalize();
        return n;
    }

    static Vec3d tilt(List<Vec3d> way, List<Direction> hold, double along) {
        int i = Math.max(0, Math.min(way.size() - 1, (int) along)), j = Math.min(way.size() - 1, i + 1);
        double k = Math.max(0, Math.min(1, along - i));
        Vec3d v = normal(way, hold, i).multiply(1 - k).add(normal(way, hold, j).multiply(k));
        return v.lengthSquared() < 0.01 ? normal(way, hold, j) : v.normalize();
    }
}
