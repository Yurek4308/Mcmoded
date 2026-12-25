package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowSteed;

/** Вершник: сидить на справжній спині скакуна, хилиться разом із ним на стінах і бачить світ із сідла. */
public final class SteedRide {
    private static int sent = -1, steed;
    private static float roll, lastRoll;

    private SteedRide() {
    }

    static void clear() {
        sent = -1;
        roll = lastRoll = 0;
    }

    public static ShadowSteed under(LivingEntity e) {
        return e.getVehicle() instanceof ShadowSteed s ? s : null;
    }

    /** Скільки разів копита торкнулись землі: для перевірки в грі. */
    public static int steps() {
        return SteedLife.steps;
    }

    /** Найвища хвиля в калюжі: для перевірки в грі. */
    public static float wave() {
        return SteedLife.wave;
    }

    static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        lastRoll = roll;
        ShadowSteed s = under(p);
        float want = 0;
        if (s == null) sent = -1;
        else {
            if (s.getId() != steed) sent = -1;
            steed = s.getId();
            int code = s.riderState(p.isSprinting());
            if (code != sent && ClientPlayNetworking.canSend(Net.Ride.ID)) {
                sent = code;
                ClientPlayNetworking.send(new Net.Ride(code));
            }
            if (s.wall() != null) want = (float) Vec3d.fromPolar(0, p.getYaw() + 90).dotProduct(Vec3d.of(s.wall().getVector())) * 22;
        }
        roll = MathHelper.lerp(0.2f, roll, want);
        if (Math.abs(roll) < 0.05f && want == 0) roll = 0;
    }

    /** Крен погляду від першої особи, коли скакун мчить уздовж стіни. */
    public static float roll(float delta) {
        return MathHelper.lerp(delta, lastRoll, roll) * MinecraftClient.getInstance().options.getDistortionEffectScale().getValue().floatValue();
    }

    /** На скільки спина підкидає вершника цієї миті: {угору, вперед уздовж курсу}. */
    public static Vec3d bob(LivingEntity e, float delta) {
        ShadowSteed s = under(e);
        if (s == null) return Vec3d.ZERO;
        float[] seat = new Steed(SteedLife.of(s.getId()).pose(delta)).saddle();
        Vector3f v = SteedLife.turn(s, delta).transform(new Vector3f(0, seat[0], seat[1]));
        return new Vec3d(v.x, v.y, v.z).multiply(s.grown(delta) * ShadowSteed.SIZE);
    }

    /** Поза вершника; right, left - наскільки руки вільні тримати повід. */
    static boolean sit(float[] pose, LivingEntity e, float delta, float right, float left) {
        ShadowSteed s = under(e);
        if (s == null) return false;
        Gait.ride(pose, new Steed(SteedLife.of(s.getId()).pose(delta)).seat(s.duck(delta)), right, left);
        return true;
    }

    /** Садить модель вершника на спину. Матриця - біля його ніг, осі світу. */
    public static void carry(LivingEntity e, MatrixStack m, float delta) {
        ShadowSteed s = under(e);
        if (s == null) return;
        SteedLife life = SteedLife.of(s.getId());
        Steed.Pose p = life.pose(delta);
        float[] seat = new Steed(p).saddle();
        float g = s.grown(delta) * ShadowSteed.SIZE, size = e.getScale(), yaw = MathHelper.lerpAngleDegrees(delta, s.prevYaw, s.getYaw());
        Quaternionf tilt = s.tilt(delta);
        Vector3f up = tilt.transform(new Vector3f(0, 1, 0));
        // Гра ставить ноги рівно під очі; на стіні тіло повертається довкола голови
        float eye = 1.62f;
        m.translate(-up.x * eye, (1 - up.y) * eye, -up.z * eye);
        m.multiply(tilt);
        m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(yaw));
        m.translate(0, seat[0] * g / size, seat[1] * g / size);
        m.translate(0, 0.6f, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotation(-p.lean * 0.7f));
        // Дибки вершник подається вперед; решту робить поза, див. Gait.ride
        m.multiply(RotationAxis.POSITIVE_X.rotation(-seat[2] * 0.62f * s.grown(delta)));
        m.translate(0, -0.6f, 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
    }

    /** На стіні голова дивиться туди ж, куди й очі, хоч тіло й лежить боком: {поворот, нахил} або null. */
    public static float[] head(LivingEntity e, float delta) {
        ShadowSteed s = under(e);
        if (s == null) return null;
        Quaternionf tilt = s.tilt(delta);
        if (Math.abs(tilt.w) > 0.9995f) return null;
        Vec3d look = Vec3d.fromPolar(e.getPitch(delta), MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw));
        Vector3f v = tilt.conjugate().transform(new Vector3f((float) look.x, (float) look.y, (float) look.z));
        float yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z)), pitch = (float) Math.toDegrees(-Math.asin(MathHelper.clamp(v.y, -1, 1)));
        return new float[]{MathHelper.clamp(MathHelper.wrapDegrees(yaw - s.getYaw()), -80, 80), MathHelper.clamp(pitch, -75, 60)};
    }
}
