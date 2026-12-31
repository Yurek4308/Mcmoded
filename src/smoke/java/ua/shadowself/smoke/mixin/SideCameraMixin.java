package ua.shadowself.smoke.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.smoke.Motion;

/** Оператор збоку: лише для зйомки рухів у перевірці. */
@Mixin(value = Camera.class, priority = 2000)
public abstract class SideCameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void smoke$aside(BlockView area, Entity focused, boolean thirdPerson, boolean inverse, float tickDelta, CallbackInfo ci) {
        double[] d = Motion.dolly;
        if (d != null && thirdPerson) {
            double k = Math.min(1, Math.max(0, (focused.age + tickDelta - Motion.dollyFrom) / Motion.dollyTicks)), t = k * k * (3 - 2 * k);
            double[] v = new double[6];
            for (int i = 0; i < 6; i++) v[i] = d[i] + ((d.length > 11 ? d[i + 6] : d[i]) - d[i]) * t;
            Entity who = Motion.track == null ? null : area instanceof net.minecraft.world.World w ? w.getEntityById(Motion.track.getId()) : null;
            if (who != null) { // оператор веде за тим, кого знімає
                Vec3d to = who.getLerpedPos(tickDelta);
                double[] at = {to.x, to.y + Motion.trackUp, to.z};
                if (Motion.tracked == null) Motion.tracked = at;
                for (int i = 0; i < 3; i++) v[3 + i] = Motion.tracked[i] += (at[i] - Motion.tracked[i]) * 0.12;
            }
            double x = v[3] - v[0], y = v[4] - v[1], z = v[5] - v[2];
            setRotation((float) Math.toDegrees(Math.atan2(-x, z)), (float) -Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z))));
            setPos(v[0], v[1], v[2]);
            return;
        }
        float[] c = Motion.camera;
        if (c == null || !thirdPerson) return;
        Vec3d at = focused.getLerpedPos(tickDelta).add(0, c[3], c.length > 4 ? c[4] : 0), back = Vec3d.fromPolar(c[1], c[0]).multiply(-c[2]);
        setRotation(c[0], c[1]);
        setPos(at.x + back.x, at.y + back.y, at.z + back.z);
    }
}
