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
import ua.shadowself.client.Spine;
import ua.shadowself.client.Stumps;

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
    private float[] shadowself$mesh, shadowself$rows;
    @Unique
    private Spine shadowself$spine;
    @Unique
    private boolean shadowself$arched;
    @Unique
    private int shadowself$limb;

    /** Самі частини своїх назв не знають, знає лише той, до кого вони приєднані. */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void shadowself$name(List<ModelPart.Cuboid> cuboids, Map<String, ModelPart> children, CallbackInfo ci) {
        children.forEach((name, part) -> ((Bones.Limb) (Object) part).shadowself$limb(Stumps.limb(name)));
    }

    @Override
    public void shadowself$limb(int bit) {
        shadowself$limb = bit;
    }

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

    @Override
    public Spine shadowself$spine() {
        return shadowself$arched ? shadowself$spine : null;
    }

    @Override
    public void shadowself$spine(float x, float y, float z) {
        shadowself$arched = x != 0 || y != 0 || z != 0;
        if (!shadowself$arched) return;
        if (shadowself$spine == null) shadowself$spine = new Spine();
        shadowself$spine.set(x, y, z);
    }

    @Inject(method = "copyTransform", at = @At("TAIL"))
    private void shadowself$copy(ModelPart from, CallbackInfo ci) {
        Bones.Limb l = (Bones.Limb) (Object) from;
        shadowself$bend(l.shadowself$bend(), l.shadowself$joint());
        Spine s = l.shadowself$spine();
        shadowself$spine(s == null ? 0 : s.x(), s == null ? 0 : s.y(), s == null ? 0 : s.z());
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V", at = @At("HEAD"), cancellable = true)
    private void shadowself$fold(MatrixStack matrices, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if ((shadowself$limb & Stumps.mask) != 0) { // цієї кінцівки вже немає
            if (visible && !hidden) {
                if (shadowself$mesh == null) shadowself$mesh = Bones.mesh(cuboids);
                Stumps.cut((ModelPart) (Object) this, shadowself$limb, children.isEmpty(), shadowself$mesh, matrices, out, light, overlay, color);
            }
            ci.cancel();
            return;
        }
        if (Stumps.mask != 0 && visible && !children.isEmpty()) {
            // Поранений малюється по-ванільному, частина за частиною: Sodium обходить дерево моделі сам і кукс не помітив би
            matrices.push();
            ((ModelPart) (Object) this).rotate(matrices);
            if (!hidden) for (ModelPart.Cuboid c : cuboids) c.renderCuboid(matrices.peek(), out, light, overlay, color);
            for (ModelPart child : children.values()) child.render(matrices, out, light, overlay, color);
            matrices.pop();
            ci.cancel();
            return;
        }
        if (shadowself$angle == 0 && !shadowself$arched || !visible || hidden || cuboids.isEmpty() || !children.isEmpty()) return;
        if (shadowself$mesh == null) shadowself$mesh = Bones.mesh(cuboids);
        matrices.push();
        ((ModelPart) (Object) this).rotate(matrices);
        if (shadowself$arched) {
            if (shadowself$rows == null) shadowself$rows = Bones.rows(shadowself$mesh);
            Bones.arch(shadowself$rows, shadowself$spine, matrices.peek(), out, light, overlay, color);
        } else Bones.draw(shadowself$mesh, shadowself$angle, shadowself$at, matrices.peek(), out, light, overlay, color);
        matrices.pop();
        ci.cancel();
    }
}
