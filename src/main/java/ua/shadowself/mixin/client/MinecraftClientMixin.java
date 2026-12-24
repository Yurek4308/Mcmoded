package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.client.Blow;
import ua.shadowself.client.Movement;
import ua.shadowself.client.ShadowSelfClient;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    protected int attackCooldown;

    /** Клік починає замах. Удар у стрибку, у падінні чи з перекату обирає тіло. */
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void shadowself$strike(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient mc = (MinecraftClient) (Object) this;
        ClientPlayerEntity p = mc.player;
        if (p == null || ShadowSelfClient.controlling() || p.isRiding()) return;
        if (Blow.wields(p) && (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK)) {
            attackCooldown = 0;
            if (Blow.refuses(p)) {
                cir.setReturnValue(false);
                return;
            }
        }
        Movement.attack(p);
    }

    /** Саме влучання чекає, поки долетить лезо. */
    @WrapOperation(method = "doAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;attackEntity(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/entity/Entity;)V"))
    private void shadowself$later(ClientPlayerInteractionManager manager, PlayerEntity player, Entity target, Operation<Void> original) {
        if (player instanceof ClientPlayerEntity p && Blow.wields(p)) Blow.aim(target);
        else original.call(manager, player, target);
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void shadowself$handsAway(CallbackInfo ci) {
        if (ShadowSelfClient.controlling()) ci.cancel();
    }
}
