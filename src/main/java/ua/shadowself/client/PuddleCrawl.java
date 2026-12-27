package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/**
 * Калюжа тече по будь-якій поверхні: підлога, стіни, стеля. Напрям руху обертається разом із поверхнею,
 * тож затиснута «вперед» веде зі стіни на стелю без перерви. Рахує клієнт, як і весь рух гравця.
 */
public class PuddleCrawl {
    /** До чого притиснута калюжа: DOWN - підлога, UP - стеля, null - у повітрі. */
    private static Direction surface;
    /** Перетворює бажаний рух по підлозі на рух по поточній поверхні. */
    private static final Matrix3f FRAME = new Matrix3f();
    private static Vec3d velocity = Vec3d.ZERO;
    private static float turnYaw;
    private static int free;
    private static int sent = -1;

    public static Direction surface() {
        return surface;
    }

    static void reset() {
        surface = null;
        velocity = Vec3d.ZERO;
        free = 0;
        sent = -1;
    }

    /** true - рух уже виконано, звичайна фізика не потрібна. */
    public static boolean travel(ClientPlayerEntity p) {
        boolean puddle = (Net.flags(p) & ShadowData.PUDDLE) != 0;
        if (!puddle || p.isTouchingWater() || p.isInLava() || p.getAbilities().flying || p.hasVehicle() || p.isSpectator()) {
            attach(null);
            return false;
        }
        // Відкинуло ударом або щойно відштовхнувся: політ за звичайною фізикою
        if (p.getVelocity().length() > 0.5 && surface != null && surface != Direction.DOWN) {
            attach(null);
            free = 5;
        }
        if (free > 0) {
            free--;
            return false;
        }
        boolean jump = MinecraftClient.getInstance().options.jumpKey.isPressed() && MinecraftClient.getInstance().currentScreen == null;
        Vec3d wish = wish(p);
        boolean moving = wish.lengthSquared() > 0.0025;

        if (surface == null || !touches(p, surface, 0.12)) {
            Direction found = find(p, wish);
            if (found == null) {
                attach(null);
                return false;
            }
            attach(found);
            canonical();
        }
        if (jump) {
            if (surface != Direction.DOWN) {
                Vec3d push = Vec3d.of(surface.getVector()).multiply(-0.34).add(p.getRotationVector().multiply(0.3)).add(0, surface == Direction.UP ? 0 : 0.22, 0);
                p.setVelocity(push);
            }
            attach(null);
            free = 6;
            return false;
        }
        if (!moving || Math.abs(MathHelper.wrapDegrees(p.getYaw() - turnYaw)) > 80) canonical();

        Vec3d normal = Vec3d.of(surface.getVector()).multiply(-1), into = normal.multiply(-1);
        Vector3f t = FRAME.transform(new Vector3f((float) wish.x, (float) wish.y, (float) wish.z));
        Vec3d along = new Vec3d(t.x, t.y, t.z);
        along = along.subtract(normal.multiply(along.dotProduct(normal)));
        Net.Sync s = Net.CLIENT.get(p.getId());
        double speed = 0.21 + (s == null ? 1 : s.level()) * 0.0016;
        // Рідина не зупиняється миттєво
        velocity = velocity.subtract(normal.multiply(velocity.dotProduct(normal))).lerp(along.multiply(speed), 0.42);

        Vec3d before = p.getPos();
        p.move(MovementType.SELF, velocity.add(into.multiply(0.07)));
        Vec3d moved = p.getPos().subtract(before);
        p.fallDistance = 0;
        p.setVelocity(Vec3d.ZERO);

        if (moving && innerCorner(p, along, moved, speed)) return true;
        if (!touches(p, surface, 0.12)) outerCorner(p, into);
        return true;
    }

    private static Vec3d wish(ClientPlayerEntity p) {
        float f = Math.signum(p.input.movementForward), l = Math.signum(p.input.movementSideways);
        if (f == 0 && l == 0) return Vec3d.ZERO;
        return Vec3d.fromPolar(0, p.getYaw()).multiply(f).add(Vec3d.fromPolar(0, p.getYaw() - 90).multiply(l)).normalize();
    }

    /** Уперлась у нову площину: перетікає на неї. */
    private static boolean innerCorner(ClientPlayerEntity p, Vec3d along, Vec3d moved, double speed) {
        for (Direction d : Direction.values()) {
            if (d.getAxis() == surface.getAxis()) continue;
            Vec3d v = Vec3d.of(d.getVector());
            double push = along.dotProduct(v);
            if (push < (surface == Direction.DOWN ? 0.6 : 0.45)) continue;
            if (moved.dotProduct(v) > push * speed * 0.35 || !touches(p, d, 0.1)) continue;
            turn(d, p.getYaw());
            velocity = Vec3d.ZERO;
            return true;
        }
        return false;
    }

    /** Поверхня скінчилась: огинає край. */
    private static void outerCorner(ClientPlayerEntity p, Vec3d into) {
        if (velocity.lengthSquared() < 1e-4) {
            attach(null);
            return;
        }
        Direction going = Direction.getFacing(velocity.x, velocity.y, velocity.z);
        if (going.getAxis() == surface.getAxis()) {
            attach(null);
            return;
        }
        Direction back = going.getOpposite();
        p.move(MovementType.SELF, into.multiply(surface.getAxis().isVertical() ? 0.42 : 0.72));
        if (touches(p, surface, 0.12)) return; // лише сходинка
        if (!touches(p, back, 0.45)) {
            attach(null);
            return;
        }
        p.move(MovementType.SELF, Vec3d.of(back.getVector()).multiply(0.45));
        turn(back, p.getYaw());
        velocity = Vec3d.ZERO;
    }

    private static void turn(Direction to, float yaw) {
        Vector3f a = normal(surface), b = normal(to);
        FRAME.set(new Matrix3f().rotation(new Quaternionf().rotationTo(a, b)).mul(FRAME));
        turnYaw = yaw;
        attach(to);
    }

    /** Звичне керування: на стіні «вперед» до неї означає вгору, на стелі рух за поглядом. */
    private static void canonical() {
        if (surface == null || surface.getAxis().isVertical()) FRAME.identity();
        else FRAME.rotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), normal(surface)));
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) turnYaw = mc.player.getYaw();
    }

    private static Vector3f normal(Direction d) {
        return new Vector3f(-d.getOffsetX(), -d.getOffsetY(), -d.getOffsetZ());
    }

    private static Direction find(ClientPlayerEntity p, Vec3d wish) {
        if (touches(p, Direction.DOWN, 0.12)) return Direction.DOWN;
        Direction best = null;
        double score = -2;
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN || !touches(p, d, 0.16)) continue;
            double k = d == Direction.UP ? 0 : wish.dotProduct(Vec3d.of(d.getVector()));
            if (k > score) {
                score = k;
                best = d;
            }
        }
        return best;
    }

    private static boolean touches(ClientPlayerEntity p, Direction d, double distance) {
        return !p.getWorld().isSpaceEmpty(p, p.getBoundingBox().contract(0.02).offset(Vec3d.of(d.getVector()).multiply(distance + 0.02)));
    }

    private static void attach(Direction d) {
        surface = d;
        if (d == null) velocity = Vec3d.ZERO;
        int code = d == null ? 0 : d.getId() + 1;
        if (code == sent) return;
        sent = code;
        if (ClientPlayNetworking.canSend(Net.Surface.ID)) ClientPlayNetworking.send(new Net.Surface(code));
    }
}
