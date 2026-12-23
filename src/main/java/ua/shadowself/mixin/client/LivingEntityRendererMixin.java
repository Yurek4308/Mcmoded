package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.ShadowGearFeature;

/** Чистий силует: у формі тіні не малюємо броню, плащ і предмети, лише рідину самої тіні. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @WrapWithCondition(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/feature/FeatureRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/entity/Entity;FFFFFF)V"))
    private boolean shadowself$hideGear(FeatureRenderer<?, ?> feature, MatrixStack matrices, VertexConsumerProvider buffers, int light, Entity entity,
                                        float a, float b, float c, float d, float e, float f) {
        return feature instanceof ShadowGearFeature || feature instanceof HeldItemFeatureRenderer && entity instanceof PlayerEntity p && p.getMainHandStack().getItem() instanceof ShadowWeaponItem || !(entity instanceof PlayerEntity) || (Net.flags(entity) & ShadowData.FORM) == 0;
    }
}
