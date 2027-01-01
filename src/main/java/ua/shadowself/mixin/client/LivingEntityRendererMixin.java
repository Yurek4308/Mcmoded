package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Wounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.client.render.entity.model.EntityModel;
import ua.shadowself.client.SteedRide;
import ua.shadowself.client.Stumps;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.ShadowGearFeature;

/** Чистий силует: у формі тіні не малюємо броню, плащ і предмети, лише рідину самої тіні. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    /** Хто позичив свою тінь, той до світанку без неї. */
    @Inject(method = "getShadowRadius(Lnet/minecraft/entity/LivingEntity;)F", at = @At("RETURN"), cancellable = true)
    private void shadowself$lent(LivingEntity e, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        if (e instanceof PlayerEntity && (Net.flags(e) & ShadowData.LENT) != 0) cir.setReturnValue(0f);
    }

    /** Поранений хитається туди, куди його штовхнуло лезо. */
    @Inject(method = "setupTransforms(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V", at = @At("HEAD"))
    private void shadowself$sway(LivingEntity e, MatrixStack matrices, float age, float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        if (e instanceof PlayerEntity) SteedRide.carry(e, matrices, tickDelta);
        Wounds.sway(e, matrices, tickDelta);
        ua.shadowself.client.Moods.shake(e, matrices, tickDelta);
    }

    @Inject(method = "setupTransforms(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V", at = @At("TAIL"))
    private void shadowself$stagger(LivingEntity e, MatrixStack matrices, float age, float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        Stumps.stagger(e, matrices, tickDelta);
    }

    /** Поки малюється поранений, кожна частина моделі знає, чого йому бракує. */
    @ModifyVariable(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("HEAD"), argsOnly = true)
    private VertexConsumerProvider shadowself$wounded(VertexConsumerProvider buffers, LivingEntity e) {
        return Stumps.begin(e, buffers);
    }

    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("RETURN"))
    private void shadowself$done(LivingEntity e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        Stumps.end();
    }

    @WrapOperation(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/entity/Entity;FFFFF)V"))
    private void shadowself$crawl(EntityModel<?> model, Entity e, float limb, float speed, float age, float headYaw, float headPitch, Operation<Void> original) {
        float[] look = e instanceof PlayerEntity p ? SteedRide.head(p, MathHelper.clamp(age - e.age, 0, 1)) : null;
        if (model.riding && ua.shadowself.client.Travelers.stands(e)) model.riding = false;
        original.call(model, e, limb, speed, age, look == null ? headYaw : look[0], look == null ? headPitch : look[1]);
        ua.shadowself.client.Travelers.pose(model, e, MathHelper.clamp(age - e.age, 0, 1));
        if (e instanceof LivingEntity l) {
            Stumps.pose(model, l, limb, speed);
            ua.shadowself.client.Moods.pose(model, l, age);
        }
    }

    @WrapWithCondition(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/feature/FeatureRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/entity/Entity;FFFFFF)V"))
    private boolean shadowself$hideGear(FeatureRenderer<?, ?> feature, MatrixStack matrices, VertexConsumerProvider buffers, int light, Entity entity,
                                        float a, float b, float c, float d, float e, float f) {
        return feature instanceof ShadowGearFeature || feature instanceof HeldItemFeatureRenderer && entity instanceof PlayerEntity p && p.getMainHandStack().getItem() instanceof ShadowWeaponItem || !(entity instanceof PlayerEntity) || (Net.flags(entity) & ShadowData.FORM) == 0;
    }
}
