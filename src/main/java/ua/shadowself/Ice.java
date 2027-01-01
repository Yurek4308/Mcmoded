package ua.shadowself;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Крига над водою: де вона лежить, як її проломити колом чи борозною і як ополонка потім сама затягується від країв до середини. */
public final class Ice {
    private record Lost(BlockState ice, BlockState snow, long until) {
    }

    private static final Map<ServerWorld, Map<BlockPos, Lost>> HOLES = new HashMap<>();

    private Ice() {
    }

    static void init() {
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            if (!HOLES.isEmpty() && w.getTime() % 5 == 0) heal(w, false);
        });
        // Світ зберігається вже з цілою кригою
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            for (ServerWorld w : new ArrayList<>(HOLES.keySet())) heal(w, true);
            HOLES.clear();
        });
    }

    public static boolean is(BlockState s) {
        return s.isOf(Blocks.ICE) || s.isOf(Blocks.PACKED_ICE) || s.isOf(Blocks.BLUE_ICE) || s.isOf(Blocks.FROSTED_ICE);
    }

    private static boolean water(World w, BlockPos b) {
        return w.getFluidState(b).isIn(FluidTags.WATER) && w.getBlockState(b).getCollisionShape(w, b).isEmpty();
    }

    /** Стеля води в цьому стовпчику: низ криги або сама гладінь. NaN - тут не поплаваєш. */
    public static double lid(World w, BlockPos.Mutable b, double x, double z, double sea) {
        int from = MathHelper.floor(sea);
        b.set(MathHelper.floor(x), from + 2, MathHelper.floor(z));
        for (int i = 0; i < 7; i++) {
            BlockState s = w.getBlockState(b);
            if (water(w, b)) {
                int y = b.getY() + 1;
                return is(w.getBlockState(b.move(0, 1, 0))) ? y : y - 0.12;
            }
            if (!is(s) && !s.isOf(Blocks.SNOW) && !s.getCollisionShape(w, b).isEmpty()) return Double.NaN;
            b.move(0, -1, 0);
        }
        return Double.NaN;
    }

    /** Поверхня, на якій стоять: верх криги або гладінь ополонки. */
    public static double top(World w, BlockPos.Mutable b, double x, double z, double sea) {
        double lid = lid(w, b, x, z, sea);
        if (Double.isNaN(lid)) return lid;
        b.set(MathHelper.floor(x), MathHelper.floor(lid + 0.01), MathHelper.floor(z));
        double y = lid;
        for (int i = 0; i < 5 && is(w.getBlockState(b)); i++) {
            y = b.getY() + 1;
            b.move(0, 1, 0);
        }
        return y;
    }

    /** Чи тут уже ополонка, а не крига: top - те, що повернув {@link #top}. */
    public static boolean hole(World w, BlockPos.Mutable b, double x, double z, double top) {
        b.set(MathHelper.floor(x), MathHelper.floor(top - 0.02), MathHelper.floor(z));
        return !is(w.getBlockState(b));
    }

    /** Скільки блоків води під стелею, не більше за восьмеро. */
    static int deep(World w, BlockPos.Mutable b, double x, double z, double lid) {
        b.set(MathHelper.floor(x), MathHelper.ceil(lid) - 1, MathHelper.floor(z));
        int n = 0;
        while (n < 8 && water(w, b)) {
            n++;
            b.move(0, -1, 0);
        }
        return n;
    }

    /** Яка частка довкола - справжня крига, під якою є де розвернутися. */
    static float cover(World w, Vec3d at, int r) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        int all = 0, good = 0;
        for (int x = -r; x <= r; x += 2) for (int z = -r; z <= r; z += 2) {
            if (x * x + z * z > r * r) continue;
            all++;
            double lid = lid(w, b, at.x + x, at.z + z, at.y);
            if (Double.isNaN(lid) || deep(w, b, at.x + x, at.z + z, lid) < 2) continue;
            b.set(MathHelper.floor(at.x + x), MathHelper.floor(lid + 0.01), MathHelper.floor(at.z + z));
            if (is(w.getBlockState(b))) good++;
        }
        return good / (float) Math.max(1, all);
    }

    static boolean under(World w, Vec3d feet) {
        BlockPos b = BlockPos.ofFloored(feet.x, feet.y - 0.2, feet.z);
        return is(w.getBlockState(b)) || w.getBlockState(b).isOf(Blocks.SNOW) && is(w.getBlockState(b.down()));
    }

    /** Ламає кригу колом. Скільки стовпчиків відкрилося. Кожен згодом замерзне знову: крайні раніше, середина наостанок. */
    public static int shatter(ServerWorld w, Vec3d at, double r, int ticks) {
        if (!w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) return 0;
        Map<BlockPos, Lost> lost = HOLES.computeIfAbsent(w, k -> new HashMap<>());
        BlockPos.Mutable b = new BlockPos.Mutable();
        int n = 0, far = MathHelper.ceil(r + 1);
        for (int dx = -far; dx <= far; dx++) for (int dz = -far; dz <= far; dz++) {
            int x = MathHelper.floor(at.x) + dx, z = MathHelper.floor(at.z) + dz;
            double d = Math.hypot(x + 0.5 - at.x, z + 0.5 - at.z);
            if (d > r) continue;
            double lid = lid(w, b, x + 0.5, z + 0.5, at.y);
            if (Double.isNaN(lid)) continue;
            BlockPos low = new BlockPos(x, MathHelper.floor(lid + 0.01), z);
            long until = w.getTime() + ticks + Math.round((r - d) * 26) + w.random.nextInt(22);
            boolean any = false;
            for (int i = 0; i < 4; i++) {
                BlockPos p = low.up(i);
                BlockState s = w.getBlockState(p);
                if (!is(s)) break;
                BlockState over = w.getBlockState(p.up());
                boolean snow = over.isOf(Blocks.SNOW);
                if (snow) w.setBlockState(p.up(), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                w.setBlockState(p, i == 0 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                lost.put(p, new Lost(s.isOf(Blocks.FROSTED_ICE) ? Blocks.ICE.getDefaultState() : s, snow ? over : null, until));
                any = true;
            }
            if (any) n++;
        }
        return n;
    }

    /** Чи є під цією точкою свіжа ополонка. */
    static boolean open(World w, Vec3d at) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        double lid = lid(w, b, at.x, at.z, at.y);
        if (Double.isNaN(lid)) return false;
        b.set(MathHelper.floor(at.x), MathHelper.floor(lid + 0.3), MathHelper.floor(at.z));
        return !is(w.getBlockState(b)) && !is(w.getBlockState(b.up()));
    }

    /** Найближча ополонка: туди й випливати. */
    static Vec3d hole(ServerWorld w, Vec3d at, double r) {
        Vec3d best = null;
        double least = r * r;
        for (BlockPos p : HOLES.getOrDefault(w, Map.of()).keySet()) {
            double d = p.getSquaredDistance(at);
            if (d < least) {
                least = d;
                best = Vec3d.ofBottomCenter(p).add(0, 0.9, 0);
            }
        }
        return best;
    }

    private static void heal(ServerWorld w, boolean now) {
        Map<BlockPos, Lost> lost = HOLES.get(w);
        if (lost == null) return;
        long time = w.getTime();
        int n = 0;
        List<BlockPos> wait = new ArrayList<>();
        BlockPos last = null;
        for (Iterator<Map.Entry<BlockPos, Lost>> it = lost.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BlockPos, Lost> e = it.next();
            BlockPos p = e.getKey();
            Lost l = e.getValue();
            if (!now && (l.until > time || !w.isChunkLoaded(p))) continue;
            BlockState s = w.getBlockState(p);
            if (!s.isOf(Blocks.WATER) && !s.isAir()) { // хтось уже поставив тут своє
                it.remove();
                continue;
            }
            if (!now && !w.getEntitiesByClass(LivingEntity.class, new Box(p).expand(0.5, 1.2, 0.5), q -> q.isAlive() && !q.isSpectator()).isEmpty()) {
                wait.add(p);
                continue;
            }
            w.setBlockState(p, l.ice, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            if (l.snow != null && w.getBlockState(p.up()).isAir()) w.setBlockState(p.up(), l.snow, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            it.remove();
            last = p;
            n++;
        }
        for (BlockPos p : wait) lost.computeIfPresent(p, (k, l) -> new Lost(l.ice, l.snow, time + 30));
        if (lost.isEmpty()) HOLES.remove(w);
        if (n > 0 && !now) w.playSound(null, last, SoundEvents.BLOCK_POWDER_SNOW_PLACE, SoundCategory.BLOCKS, 0.7f, 1.5f);
    }

    /** Скільки блоків криги зараз розбито: для перевірки. */
    public static int broken(ServerWorld w) {
        return HOLES.getOrDefault(w, Map.of()).size();
    }
}
