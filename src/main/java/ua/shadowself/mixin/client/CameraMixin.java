package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.ShadowCamera;
import ua.shadowself.client.Snap;
import ua.shadowself.client.SteedRide;
import ua.shadowself.client.ShadowFx;

/** Камера калюжі й тремтіння від важких ударів. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    public abstract Vec3d getPos();

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    public abstract float getYaw();

    @Shadow
    public abstract float getPitch();

    @Shadow
    public abstract Quaternionf getRotation();

    @Inject(method = "update", at = @At("TAIL"))
    private void shadowself$adjust(BlockView area, Entity focused, boolean thirdPerson, boolean inverse, float tickDelta, CallbackInfo ci) {
        double[] still = Snap.eye();
        if (still != null) { // знімок до літопису: камера стоїть там, де їй сказано
            setRotation((float) still[3], (float) still[4]);
            setPos(still[0], still[1], still[2]);
            return;
        }
        float[] shake = ShadowFx.shake(tickDelta);
        float yaw = getYaw() + (shake == null ? 0 : shake[0]), pitch = getPitch() + (shake == null ? 0 : shake[1]);
        float roll = 0;
        if (focused == MinecraftClient.getInstance().player) {
            Vec3d at = getPos(), o = ShadowCamera.offset(at, tickDelta);
            if (o != null) setPos(at.x + o.x, at.y + o.y, at.z + o.z);
            // Дзеркальна камера дивиться назустріч, але вгору й вниз - так само
            pitch = MathHelper.clamp(pitch + ShadowCamera.pitch(tickDelta), -89, 89);
            roll = ShadowCamera.roll(tickDelta) * (inverse ? -1 : 1);
            float[] strike = thirdPerson ? null : ShadowCamera.strike(tickDelta);
            if (!thirdPerson && MinecraftClient.getInstance().player.hasVehicle()) { // спина скакуна гойдає й вершника
                Vec3d bob = SteedRide.bob(MinecraftClient.getInstance().player, tickDelta), seat = getPos();
                setPos(seat.x + bob.x * 0.75, seat.y + bob.y * 0.75, seat.z + bob.z * 0.75);
                roll += SteedRide.roll(tickDelta);
            }
            float[] dive = thirdPerson ? null : ShadowCamera.dive(tickDelta);
            if (dive != null) {
                pitch = MathHelper.clamp(pitch + dive[0], -89, 89);
                roll += dive[1];
                Vec3d eye = getPos();
                setPos(eye.x, eye.y - dive[2], eye.z);
            }
            if (strike != null) {
                yaw += strike[0];
                pitch = MathHelper.clamp(pitch + strike[1], -89, 89);
                roll += strike[2];
            }
        }
        if (yaw != getYaw() || pitch != getPitch()) setRotation(yaw, pitch);
        if (Math.abs(roll) > 0.05f) getRotation().rotateZ((float) Math.toRadians(roll));
    }
}
