package ua.shadowself.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.client.ShadowFx;

/** На калюжу дивимось згори, інакше видно лише її край; важкі удари трусять камеру. */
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

    @Inject(method = "update", at = @At("TAIL"))
    private void shadowself$lookDown(BlockView area, Entity focused, boolean thirdPerson, boolean inverse, float tickDelta, CallbackInfo ci) {
        float[] shake = ShadowFx.shake(tickDelta);
        if (shake != null) setRotation(getYaw() + shake[0], getPitch() + shake[1]);
        if (!thirdPerson || !(focused instanceof PlayerEntity) || (Net.flags(focused) & ShadowData.PUDDLE) == 0) return;
        Vec3d at = getPos(), up = at.add(0, 1.9, 0);
        // Під низькою стелею камера лишається внизу
        if (!focused.getWorld().getBlockState(net.minecraft.util.math.BlockPos.ofFloored(up)).isAir()) return;
        setPos(up.x, up.y, up.z);
        setRotation(getYaw(), Math.min(89, getPitch() + 24));
    }
}
