package ua.shadowself.mixin.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Bones;

/** Рука й нога вміють згинатися посередині. Раніше за інші моди, що малюють частини по-своєму. */
@Mixin(value = ModelPart.class, priority = 500)
public abstract class ModelPartMixin implements Bones.Limb {
    @Shadow
    public boolean visible;
    @Shadow
    public boolean hidden;
    @Shadow
    @Final
    private List<ModelPart.Cuboid> cuboids;
    @Shadow
    @Final
    private Map<String, ModelPart> children;

    @Unique
    private float shadowself$angle, shadowself$at;
    @Unique
    private float[] shadowself$mesh;

    @Override
    public float shadowself$bend() {
        return shadowself$angle;
    }

    @Override
    public float shadowself$joint() {
        return shadowself$at;
    }

    @Override
    public void shadowself$bend(float angle, float at) {
        shadowself$angle = angle;
        shadowself$at = at;
    }

    @Inject(method = "copyTransform", at = @At("TAIL"))
    private void shadowself$copy(ModelPart from, CallbackInfo ci) {
        Bones.Limb l = (Bones.Limb) (Object) from;
        shadowself$bend(l.shadowself$bend(), l.shadowself$joint());
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V", at = @At("HEAD"), cancellable = true)
    private void shadowself$fold(MatrixStack matrices, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (shadowself$angle == 0 || !visible || hidden || cuboids.isEmpty() || !children.isEmpty()) return;
        if (shadowself$mesh == null) shadowself$mesh = Bones.mesh(cuboids);
        matrices.push();
        ((ModelPart) (Object) this).rotate(matrices);
        Bones.draw(shadowself$mesh, shadowself$angle, shadowself$at, matrices.peek(), out, light, overlay, color);
        matrices.pop();
        ci.cancel();
    }
}
