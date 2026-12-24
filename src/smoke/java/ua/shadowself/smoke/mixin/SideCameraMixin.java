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
        float[] c = Motion.camera;
        if (c == null || !thirdPerson) return;
        Vec3d at = focused.getLerpedPos(tickDelta).add(0, c[3], c.length > 4 ? c[4] : 0), back = Vec3d.fromPolar(c[1], c[0]).multiply(-c[2]);
        setRotation(c[0], c[1]);
        setPos(at.x + back.x, at.y + back.y, at.z + back.z);
    }
}
