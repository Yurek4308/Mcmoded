package ua.shadowself.mixin.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Erase;

/** У ніч без імен над головами порожньо. */
@Mixin(EntityRenderer.class)
public abstract class EntityLabelMixin {
    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    private void shadowself$nameless(Entity e, Text text, MatrixStack matrices, VertexConsumerProvider buffers, int light, float delta, CallbackInfo ci) {
        if (Erase.hides(e)) ci.cancel();
    }
}
