package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** Плавні зсуви камери: калюжу видно з боку вільного простору, а на стінах світ трохи нахиляється. */
public class ShadowCamera {
    private static Vec3d offset = Vec3d.ZERO, lastOffset = Vec3d.ZERO;
    private static float pitch, lastPitch, roll, lastRoll;

    static void clear() {
        offset = lastOffset = Vec3d.ZERO;
        pitch = lastPitch = roll = lastRoll = 0;
        spin = 0;
    }

    static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        lastOffset = offset;
        lastPitch = pitch;
        lastRoll = roll;
        Vec3d want = Vec3d.ZERO;
        float wantPitch = 0, wantRoll = 0;
        Direction d = PuddleCrawl.surface();
        if ((Net.flags(p) & ShadowData.PUDDLE) != 0 && mc.getCameraEntity() == p) {
            boolean first = mc.options.getPerspective().isFirstPerson();
            Vec3d away = d == null ? Vec3d.ZERO : Vec3d.of(d.getVector()).multiply(-1);
            want = first ? d == Direction.UP ? new Vec3d(0, -0.16, 0) : away.multiply(d == Direction.DOWN ? 0.06 : 0.05) : away.multiply(d != null && d.getAxis().isHorizontal() ? 1.1 : 1.9);
            if (!first && d != null) wantPitch = d == Direction.DOWN ? 24 : d == Direction.UP ? -30 : 0;
            if (d != null && d.getAxis().isHorizontal()) {
                // Стіна ліворуч чи праворуч нахиляє погляд у свій бік
                wantRoll = (float) Vec3d.fromPolar(0, p.getYaw() + 90).dotProduct(Vec3d.of(d.getVector())) * 11;
            }
        }
        offset = offset.lerp(want, 0.28);
        pitch = MathHelper.lerp(0.28f, pitch, wantPitch);
        roll = MathHelper.lerp(0.22f, roll, wantRoll + (mc.options.getPerspective().isFirstPerson() ? Movement.tilt() * mc.options.getDistortionEffectScale().getValue().floatValue() : 0));
        if (spin > 0) spin--;
        if (offset.lengthSquared() < 1e-5) offset = Vec3d.ZERO;
    }

    /** Зсув із перевіркою, щоб камера не опинилася в блоці. */
    public static Vec3d offset(Vec3d from, float tickDelta) {
        Vec3d o = lastOffset.lerp(offset, tickDelta).multiply(Options.shake());
        if (o.lengthSquared() < 1e-5) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        HitResult hit = mc.world.raycast(new RaycastContext(from, from.add(o), RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? o : hit.getPos().subtract(from).multiply(0.8);
    }

    private static int spin, spinTicks = 1, spinSide;

    /** Перекат очима гравця: погляд пірнає до землі й хилиться туди, куди котиться тіло. */
    static void roll(int side, int ticks) {
        spin = spinTicks = ticks;
        spinSide = side;
    }

    /** {нахил уперед, крен, на скільки блоків нижче} або null. */
    public static float[] dive(float tickDelta) {
        if (spin <= 0) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        float t = MathHelper.clamp(1 - (spin - tickDelta) / spinTicks, 0, 1), k = MathHelper.sin(t * MathHelper.PI), whole = mc.options.getDistortionEffectScale().getValue().floatValue() * Options.shake();
        float ease = t * t * (3 - 2 * t);
        // Повний оберт уперед чи назад робить лише той, хто не вимкнув ефекти спотворення
        return new float[]{(spinSide == 0 ? 26 : spinSide == 1 ? -18 : 9) * k * whole, (spinSide == 2 ? -34 : spinSide == 3 ? 34 : 0) * k * whole + (spinSide < 2 ? 5 * MathHelper.sin(ease * MathHelper.TAU) * whole : 0), 0.72f * k};
    }

    /** Погляд веде за ударом: {поворот, нахил, крен} або null. */
    public static float[] strike(float tickDelta) {
        float[] s = ShadowFeel.strike(MinecraftClient.getInstance().player, tickDelta);
        if (s != null && Options.shake() < 1) for (int i = 0; i < s.length; i++) s[i] *= Options.shake();
        return s;
    }

    public static float pitch(float tickDelta) {
        return MathHelper.lerp(tickDelta, lastPitch, pitch) * Options.shake();
    }

    public static float roll(float tickDelta) {
        return MathHelper.lerp(tickDelta, lastRoll, roll) * Options.shake();
    }
}
