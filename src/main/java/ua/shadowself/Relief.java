package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Жива мапа: тінь розтікається по землі й здіймається рельєфом усього, що довкола. Північ на ній там, де й справжня.
 * Перше натискання - земля, друге - печери. Глянь на точку мапи й тисни праву кнопку - місце позначиться; крок крізь тіні веде просто туди.
 */
public final class Relief {
    /** Де лежить мапа, що на ній посередині, скільки блоків до краю, найнижча висота й на скільки стиснуто догори. */
    public record Spot(int owner, Vec3d at, BlockPos mid, int radius, int base, float tall, boolean deep) {
        public float scale() {
            return HALF / radius;
        }

        /** Місце на мапі для точки світу: зсув від її середини. */
        public Vec3d put(double x, double y, double z) {
            return new Vec3d((x - mid.getX() - 0.5) * scale(), LIFT + (y - base) * tall, (z - mid.getZ() - 0.5) * scale());
        }
    }

    public interface Ground {
        /** Висота поверхні стовпчика; {@link #NONE} - там нічого немає. */
        int at(int x, int z);
    }

    /** Півширини мапи в блоках і наскільки вона над землею. */
    public static final float HALF = 1.45f, LIFT = 0.07f;
    public static final int NONE = Integer.MIN_VALUE, LV_CAVES = 15, LV_STEP = 14;
    private static final int UP = 12, DOWN = 14;

    private static final class Open {
        Spot spot;
        boolean first;
        ServerWorld world;
    }

    private static final Map<UUID, Open> ALL = new HashMap<>();

    private Relief() {
    }

    static void clear() {
        ALL.clear();
    }

    public static int radius(int level) {
        return MathHelper.clamp(20 + level * 9 / 10, 20, 64);
    }

    // ---- Земля й печери ----

    public static int floor(World w, BlockPos.Mutable b, int x, int z, boolean deep, int y) {
        if (!deep) {
            int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
            return top <= w.getBottomY() + 1 ? NONE : top;
        }
        // Найближча до цього рівня підлога, над якою є чим дихати
        for (int k = 0; k <= Math.max(UP, DOWN); k++) for (int side = 0; side < (k == 0 ? 1 : 2); side++) {
            int h = side == 0 ? y - k : y + k;
            if (side == 0 && k > DOWN || side == 1 && k > UP) continue;
            if (open(w, b.set(x, h, z)) && !open(w, b.set(x, h - 1, z))) return h;
        }
        return NONE;
    }

    private static boolean open(World w, BlockPos b) {
        return w.getBlockState(b).getCollisionShape(w, b).isEmpty() && w.getFluidState(b).isEmpty();
    }

    /** Чи під землею: над головою не небо, а товща. */
    private static boolean under(ServerPlayerEntity p) {
        return p.getWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) > p.getBlockY() + 5;
    }

    // ---- Розкласти й згорнути ----

    public static Spot of(ServerPlayerEntity p) {
        Open o = ALL.get(p.getUuid());
        return o == null ? null : o.spot;
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        Open o = ALL.get(p.getUuid());
        boolean caves = d.level >= LV_CAVES || under(p);
        if (o != null) {
            if (o.first || !caves) { // друге натискання - інший бік мапи
                close(p);
                return false;
            }
            o.first = true;
            lay(p, d, o, !o.spot.deep);
            return true;
        }
        if (!p.isOnGround()) return false;
        Vec3d to = Skills.ground(p.getServerWorld(), p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(2.1)).add(0, 0.6, 0));
        if (Math.abs(to.y - p.getY()) > 1.3) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        o = new Open();
        o.world = p.getServerWorld();
        ALL.put(p.getUuid(), o);
        o.spot = new Spot(p.getId(), to, p.getBlockPos(), radius(d.level), 0, 1, false);
        lay(p, d, o, under(p));
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.75f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, to, HALF * 1.12f, 0, 30));
        Path.done(p, Path.RELIEF);
        Lore.open(p, Lore.Page.RELIEF);
        Lore.say(p, Lore.Line.RELIEF);
        return true;
    }

    private static void lay(ServerPlayerEntity p, ShadowData d, Open o, boolean deep) {
        Spot s = o.spot;
        BlockPos.Mutable b = new BlockPos.Mutable();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, step = Math.max(1, s.radius / 16);
        for (int x = -s.radius; x <= s.radius; x += step) for (int z = -s.radius; z <= s.radius; z += step) {
            if (x * x + z * z > s.radius * s.radius) continue;
            int h = floor(o.world, b, s.mid.getX() + x, s.mid.getZ() + z, deep, s.mid.getY());
            if (h == NONE) continue;
            low = Math.min(low, h);
            high = Math.max(high, h);
        }
        if (low > high) low = high = s.mid.getY();
        // Високі гори не мають затуляти обличчя
        float tall = Math.min(s.scale(), 1.05f / Math.max(6, high - low));
        o.spot = new Spot(p.getId(), s.at, s.mid, s.radius, low, tall, deep);
        ShadowLogic.say(p, deep ? "relief_deep" : "relief");
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.9f);
        send(p, new Net.Chart(o.spot, true));
    }

    public static void close(ServerPlayerEntity p) {
        Open o = ALL.remove(p.getUuid());
        if (o == null) return;
        send(p, new Net.Chart(o.spot, false));
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 1.2f);
    }

    private static void send(ServerPlayerEntity p, Net.Chart m) {
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Open o = ALL.get(p.getUuid());
        if (o == null) return;
        if (o.world != p.getWorld() || p.squaredDistanceTo(o.spot.at) > 5.2 * 5.2 || !d.spend(0.09f)) close(p);
    }

    // ---- Дотягнутись до точки ----

    /** Куди на мапі падає погляд: точка справжнього світу або null. */
    public static Vec3d aim(Spot s, Ground g, Vec3d eye, Vec3d look) {
        for (float t = 0.2f; t < 6.5f; t += 0.02f) {
            double x = eye.x + look.x * t - s.at.x, y = eye.y + look.y * t - s.at.y, z = eye.z + look.z * t - s.at.z;
            if (y < 0) return null;
            if (x * x + z * z > HALF * HALF) continue;
            double wx = x / s.scale() + s.mid.getX() + 0.5, wz = z / s.scale() + s.mid.getZ() + 0.5;
            int h = g.at(MathHelper.floor(wx), MathHelper.floor(wz));
            if (h != NONE && y <= LIFT + (h - s.base) * s.tall) return new Vec3d(MathHelper.floor(wx) + 0.5, h, MathHelper.floor(wz) + 0.5);
        }
        return null;
    }

    static Vec3d aim(ServerPlayerEntity p) {
        Spot s = of(p);
        if (s == null) return null;
        BlockPos.Mutable b = new BlockPos.Mutable();
        return aim(s, (x, z) -> floor(p.getWorld(), b, x, z, s.deep, s.mid.getY()), p.getEyePos(), p.getRotationVector());
    }

    static void ping(ServerPlayerEntity p) {
        Vec3d to = aim(p);
        if (to == null) return;
        Net.Marks m = new Net.Marks(List.of(new Net.Mark(BlockPos.ofFloored(to.x, to.y - 1, to.z), 0xFFC04A)));
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o != p && o.squaredDistanceTo(p) < 64 * 64) ServerPlayNetworking.send(o, m);
        ShadowLogic.sound(p, net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f);
        p.sendMessage(Text.translatable("msg.shadowself.relief_mark", (int) Math.round(to.subtract(p.getPos()).horizontalLength()), Words.side(p, to)).withColor(ShadowSelf.VIOLET), true);
    }

    /** Крок у саму мапу. */
    static boolean step(ServerPlayerEntity p, ShadowData d, Vec3d to) {
        if (d.level < LV_STEP) {
            ShadowLogic.say(p, "locked", LV_STEP);
            return false;
        }
        Vec3d found = null;
        for (double up = 0; up <= 2 && found == null; up += 0.5) if (Skills.fits(p, to.add(0, up, 0))) found = to.add(0, up, 0);
        if (found == null) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        if (!d.spend((float) (found.distanceTo(p.getPos()) * 0.35))) {
            ShadowLogic.say(p, "no_energy");
            return false;
        }
        Spot s = of(p);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, s.at, HALF, 0, 20));
        close(p);
        ShadowLogic.puddle(p, 1.1f, 28);
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
        Skills.move(p, found);
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
        ShadowLogic.puddle(p, 1.1f, 28);
        ShadowLogic.sound(p, ModSounds.STEP, 0.9f);
        Path.done(p, Path.RELIEF_STEP);
        return true;
    }
}
