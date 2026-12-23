package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V";

    /** Чистий силует: у формі тіні не малюємо броню, плащ і предмети. */
    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;isSpectator()Z"))
    private boolean shadowself$hideGear(boolean spectator, @Local(argsOnly = true) LivingEntity entity) {
        return spectator || entity instanceof PlayerEntity && (Net.flags(entity) & ShadowData.FORM) != 0;
    }

    /** Медитація: гравець сидить і ледь парить над землею. */
    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;hasVehicle()Z"))
    private boolean shadowself$sit(boolean riding, @Local(argsOnly = true) LivingEntity entity) {
        return riding || entity instanceof PlayerEntity && (Net.flags(entity) & ShadowData.MEDITATE) != 0;
    }
}
