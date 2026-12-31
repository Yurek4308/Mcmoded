package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

/**
 * Куди падає тінь. Надворі це вирішує сонце або місяць, під дахом - найближче світло, а в цілковитій темряві тіні немає взагалі.
 * Те саме рахують і сервер, і екран, тому видно рівно ту тінь, у яку можна влучити.
 */
public final class Slant {
    /** Найдовша тінь: стільки блоків на кожен блок зросту. */
    private static final float MOST = 4.2f;
    private static final int[][] WAYS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    private Slant() {
    }

    /** {x, z}: на скільки тінь відходить убік із кожним блоком висоти; null - світла нема, то й тіні нема. */
    public static float[] of(World w, Vec3d at, float delta) {
        BlockPos b = BlockPos.ofFloored(at.x, at.y + 0.6, at.z);
        if (w.getDimension().hasSkyLight() && !w.getDimension().hasFixedTime() && w.getLightLevel(LightType.SKY, b) >= 10) return sky(w.getSkyAngleRadians(delta));
        int here = w.getLightLevel(LightType.BLOCK, b);
        if (w.getDimension().hasFixedTime()) here = Math.max(here, 4); // у Незері й Енді темряви не буває: жевріє все
        if (here <= 0) return null;
        float gx = 0, gz = 0;
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int[] way : WAYS) for (int far = 1; far <= 3; far++) {
            q.set(b.getX() + way[0] * far, b.getY(), b.getZ() + way[1] * far);
            if (w.getBlockState(q).isOpaque()) break; // за стіною світла не видно
            float more = (w.getLightLevel(LightType.BLOCK, q) - here) / (far * (way[0] != 0 && way[1] != 0 ? 1.41f : 1));
            gx += way[0] * more;
            gz += way[1] * more;
        }
        float len = MathHelper.sqrt(gx * gx + gz * gz);
        if (len < 0.8f) return new float[]{0.12f, 0.45f};
        float far = Math.min(3, 0.55f + (15 - here) * 0.22f);
        return new float[]{-gx / len * far, -gz / len * far};
    }

    /** Опівдні коротка, надвечір довга; уночі так само, лише від місяця. */
    static float[] sky(float sun) {
        float c = Math.abs(MathHelper.cos(sun)), x = MathHelper.clamp(MathHelper.sin(sun) / Math.max(0.04f, c) * (MathHelper.cos(sun) >= 0 ? 1 : -1), -MOST, MOST);
        return new float[]{x, 0.55f};
    }

    public static float length(float[] way) {
        return way == null ? 0 : MathHelper.sqrt(way[0] * way[0] + way[1] * way[1]);
    }

    /** Де тінь починається: під ногами, а в того, хто летить, - осторонь на землі. null - землі під ним не видно. */
    public static Vec3d foot(World w, Vec3d feet, float[] way) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        double y = top(w, b, MathHelper.floor(feet.x), MathHelper.floor(feet.y + 0.01), MathHelper.floor(feet.z), 0, 16);
        if (Double.isNaN(y)) return null;
        double up = Math.max(0, feet.y - y);
        if (up < 0.6 || way == null) return new Vec3d(feet.x, Math.min(y, feet.y + 0.6), feet.z);
        double x = feet.x + way[0] * up, z = feet.z + way[1] * up, there = top(w, b, MathHelper.floor(x), MathHelper.floor(y + 0.01), MathHelper.floor(z), 2, 6);
        return new Vec3d(x, Double.isNaN(there) ? y : there, z);
    }

    /** Поверхня цього стовпчика: шукати від y + above до y - below; NaN - стіна або прірва. */
    public static double top(World w, BlockPos.Mutable b, int x, int y, int z, int above, int below) {
        for (int i = above; i >= -below; i--) {
            BlockState s = w.getBlockState(b.set(x, y + i, z));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(w, b);
            if (shape.isEmpty()) {
                if (!s.getFluidState().isEmpty()) return y + i + s.getFluidState().getHeight(w, b);
                continue;
            }
            if (i == above && above > 0) return Double.NaN;
            return y + i + shape.getMax(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    /** Наскільки далеко точка вздовж тіні: 0 - ноги, 1 - маківка; -1 - повз. Слабше прицілювання додає spare блоків з кожного боку. */
    public static float along(LivingEntity e, Vec3d at, double spare) {
        float[] way = of(e.getWorld(), e.getPos(), 1);
        if (way == null) return -1;
        Vec3d foot = foot(e.getWorld(), e instanceof Hollow h ? h.feet() : e.getPos(), way);
        if (foot == null || Math.abs(foot.y - at.y) > 2.2) return -1;
        double tall = e.getHeight(), len = length(way), half = e.getWidth() * 0.5 + spare, dx = at.x - foot.x, dz = at.z - foot.z;
        double t = (dx * way[0] + dz * way[1]) / Math.max(1e-4, len), off = Math.abs(dx * way[1] - dz * way[0]) / Math.max(1e-4, len);
        if (t < -half || t > tall * len + spare || off > half) return -1;
        return (float) MathHelper.clamp(t / Math.max(0.1, tall * len), 0, 1);
    }

    /** Довжина тіні цієї істоти в блоках. */
    public static double reach(Entity e, float[] way) {
        return Math.max(1.1, length(way) * e.getHeight() + e.getWidth() * 0.5);
    }
}
