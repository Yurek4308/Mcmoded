package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.ShadowWeaponItem;

/** Вага зброї в руках: відстає від погляду, хитається після стрибка, лягає на бігу. Кожна вісь - пружина. */
final class ShadowFeel {
    private static final int YAW = 0, PITCH = 1, ROLL = 2, X = 3, Y = 4, Z = 5, RUN = 6, AXES = 7;
    private static final float[] now = new float[AXES], last = new float[AXES], speed = new float[AXES];
    /** Куди дивились останні миті: за цим шляхом летять уламки. */
    private static final float[] yaws = new float[8], pitches = new float[8];
    private static boolean ground = true;
    private static float fall;

    private ShadowFeel() {
    }

    static void clear() {
        java.util.Arrays.fill(now, 0);
        java.util.Arrays.fill(last, 0);
        java.util.Arrays.fill(speed, 0);
        ground = true;
        fall = 0;
    }

    static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        System.arraycopy(now, 0, last, 0, AXES);
        System.arraycopy(yaws, 0, yaws, 1, yaws.length - 1);
        System.arraycopy(pitches, 0, pitches, 1, pitches.length - 1);
        yaws[0] = p.getYaw();
        pitches[0] = p.getPitch();
        float dyaw = MathHelper.wrapDegrees(p.getYaw() - p.prevYaw), dpitch = p.getPitch() - p.prevPitch;
        double dx = p.getX() - p.prevX, dy = p.getY() - p.prevY, dz = p.getZ() - p.prevZ;
        if (dx * dx + dy * dy + dz * dz > 9) dx = dy = dz = 0; // телепорт
        float a = p.getYaw() * MathHelper.RADIANS_PER_DEGREE, side = (float) (-dx * MathHelper.cos(a) - dz * MathHelper.sin(a)), up = (float) MathHelper.clamp(dy, -1.2, 1);
        boolean busy = !ShadowPose.settled(p.getId()) || p.isUsingItem();
        float[] want = new float[AXES];
        want[YAW] = MathHelper.clamp(dyaw * 0.38f, -11, 11);
        want[PITCH] = MathHelper.clamp(dpitch * 0.34f, -9, 9) + (p.isOnGround() ? 0 : MathHelper.clamp(up * 14, -9, 7));
        want[ROLL] = MathHelper.clamp(-side * 26, -7, 7) + MathHelper.clamp(dyaw * 0.14f, -5, 5);
        want[X] = MathHelper.clamp(-side * 0.16f, -0.05f, 0.05f);
        want[Y] = (p.isOnGround() ? 0 : MathHelper.clamp(-up * 0.12f, -0.06f, 0.09f)) + (p.isSneaking() ? 0.015f : 0);
        want[Z] = p.isSneaking() ? 0.05f : 0;
        want[RUN] = p.isSprinting() && !busy && !p.isTouchingWater() ? 1 : 0;
        if (p.isOnGround() && !ground) { // приземлення: зброя йде вниз і відскакує
            speed[Y] -= Math.min(0.055f, 0.02f + fall * 0.045f);
            speed[PITCH] -= Math.min(6, 2 + fall * 5);
        }
        if (!p.isOnGround()) fall = Math.max(0, -up);
        ground = p.isOnGround();
        for (int i = 0; i < AXES; i++) {
            float stiff = i == RUN ? 0.12f : 0.3f, damp = i == RUN ? 0.5f : 0.6f;
            speed[i] = (speed[i] + (want[i] - now[i]) * stiff) * damp;
            now[i] += speed[i];
        }
    }

    /** Зсув і поворот усього, що в руках; осі камери. side: 1 - головна рука права. */
    static float[] matrix(ClientPlayerEntity p, float side, float tickDelta) {
        float[] v = new float[AXES];
        for (int i = 0; i < AXES; i++) v[i] = MathHelper.lerp(tickDelta, last[i], now[i]);
        Moves act = ShadowPose.current(p.getId());
        // Поки рука б'є, біг її не опускає: інакше лезо між ударами тікало б за край екрана
        float free = act == null || !act.cuts() ? 1 : 1 - act.viewWeight(ShadowPose.time(p.getId(), tickDelta));
        float run = MathHelper.clamp(v[RUN], 0, 1.1f) * free, step = (p.age + tickDelta) * 0.62f;
        float px = 0.5f * side, py = -0.6f, pz = -0.55f;
        float sway = run * MathHelper.sin(step), bounce = run * Math.abs(MathHelper.cos(step));
        return Rig.mul(Rig.move(px + v[X] - (0.05f * run + 0.02f * sway) * side, py + v[Y] - 0.07f * run + 0.03f * bounce, pz + v[Z]),
                Rig.rotY(v[YAW] + (20 * run + 3 * sway) * side), Rig.rotX(v[PITCH] - 13 * run + 3 * bounce), Rig.rotZ(v[ROLL] + (12 * run + 2 * sway) * side), Rig.move(-px, -py, -pz));
    }

    /**
     * Де були б уламки lag тіків тому, якби світ не чекав на руку: матриця в осях світу з початком в оці.
     * Повертає лише частку справжнього шляху, інакше різкий погляд розкидав би їх за край екрана.
     */
    static Matrix4f behind(ClientPlayerEntity p, float lag, float tickDelta) {
        float yaw = MathHelper.clamp(MathHelper.wrapDegrees(sample(yaws, lag - tickDelta) - p.getYaw(tickDelta)) * 0.32f, -13, 13), pitch = MathHelper.clamp((sample(pitches, lag - tickDelta) - p.getPitch(tickDelta)) * 0.32f, -9, 9);
        double k = Math.min(1, 0.35f * lag);
        float vx = (float) MathHelper.clamp((p.prevX - p.getX()) * k * 0.35, -0.12, 0.12), vy = (float) MathHelper.clamp((p.prevY - p.getY()) * k * 0.35, -0.12, 0.12), vz = (float) MathHelper.clamp((p.prevZ - p.getZ()) * k * 0.35, -0.12, 0.12);
        float a = p.getYaw(tickDelta) * MathHelper.RADIANS_PER_DEGREE;
        return new Matrix4f().translate(vx, vy, vz).rotateY(-yaw * MathHelper.RADIANS_PER_DEGREE).rotate(-pitch * MathHelper.RADIANS_PER_DEGREE, new Vector3f(-MathHelper.cos(a), 0, -MathHelper.sin(a)));
    }

    private static float sample(float[] v, float back) {
        back = MathHelper.clamp(back, 0, v.length - 1.001f);
        int i = (int) back;
        return v[i] + MathHelper.wrapDegrees(v[i + 1] - v[i]) * (back - i);
    }

    /** Камеру трохи веде за ударом: {поворот, нахил уперед, крен} у градусах. */
    static float[] strike(ClientPlayerEntity p, float tickDelta) {
        Moves act = ShadowPose.current(p.getId());
        if (act == null || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem)) return null;
        float t = ShadowPose.time(p.getId(), tickDelta), w = act.weight(t) * MinecraftClient.getInstance().options.getDistortionEffectScale().getValue().floatValue();
        if (w < 0.01f) return null;
        float[] k = act.sample(t);
        float side = p.getMainArm() == net.minecraft.util.Arm.LEFT ? -1 : 1;
        return new float[]{MathHelper.clamp(k[Moves.YAW], -45, 45) * 0.028f * w * side, MathHelper.clamp(k[Moves.PITCH], -20, 40) * 0.05f * w, MathHelper.clamp(k[Moves.YAW], -45, 45) * 0.062f * w * side};
    }
}
