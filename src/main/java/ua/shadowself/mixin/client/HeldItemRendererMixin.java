package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.item.ItemStack;
import ua.shadowself.client.WeaponRenderer;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.ShadowArms;
import ua.shadowself.client.ShadowPose;

/** Очима тіні власних рук не видно, а у воді замість них рідкі руки. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Shadow
    private ItemStack mainHand;
    @Shadow
    private float equipProgressMainHand;
    @Shadow
    private float prevEquipProgressMainHand;

    /** Гра ще кілька тіків показує попередній предмет, опускаючи руку. Зброя з тіні міняється сама, тож чекати нічого. */
    @Inject(method = "updateHeldItems", at = @At("HEAD"))
    private void shadowself$change(CallbackInfo ci) {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null) return;
        ItemStack now = p.getMainHandStack();
        boolean ours = now.getItem() instanceof ShadowWeaponItem;
        if (now.getItem() == mainHand.getItem() || !ours && !(mainHand.getItem() instanceof ShadowWeaponItem)) return;
        mainHand = now;
        equipProgressMainHand = prevEquipProgressMainHand = ours ? 1 : 0;
    }

    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shadowself$hands(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate buffers, ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (MinecraftClient.getInstance().getCameraEntity() instanceof ShadowEntity || (Net.flags(player) & ShadowData.PUDDLE) != 0 || ua.shadowself.client.Bearer.carrying()) {
            ci.cancel();
        } else if (ShadowArms.render(tickDelta, matrices, buffers, player, light)) {
            buffers.draw();
            ci.cancel();
        }
    }

    /** Рука, у якій зброя з тіні, рухається за власними правилами: без ванільного помаху й опускання після удару. */
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float shadowself$noSwing(float swing, AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand) {
        return hand == Hand.MAIN_HAND && player.getMainHandStack().getItem() instanceof ShadowWeaponItem ? 0 : swing;
    }

    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float shadowself$noDip(float equip, AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand) {
        return hand == Hand.MAIN_HAND && player.getMainHandStack().getItem() instanceof ShadowWeaponItem ? 0 : equip;
    }

    /** Ланцюг розкручується рухом тіла, а не ванільною рукою, що завмирає, поки предметом користуються. */
    @ModifyExpressionValue(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;isUsingItem()Z"))
    private boolean shadowself$whirl(boolean using, AbstractClientPlayerEntity player) {
        return using && !(player.getActiveItem().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.CHAIN);
    }

    /** Лук тінь підносить до ока сама, а не так, як тримають звичайний. */
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void shadowself$bow(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swing, ItemStack stack, float equip, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (stack.isEmpty() && (ua.shadowself.Net.flags(player) & ua.shadowself.ShadowData.MORPH) != 0) { // лапи не мають людських рук
            ci.cancel();
            return;
        }
        if (hand != Hand.MAIN_HAND || player.isUsingSpyglass() || !(stack.getItem() instanceof ShadowWeaponItem w) || w.weapon != ShadowWeapon.BOW) return;
        WeaponRenderer.bow(player, stack, player.getMainArm(), matrices, buffers, light, tickDelta);
        ci.cancel();
    }

    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true)
    private void shadowself$swing(MatrixStack matrices, Arm arm, float swing, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || arm != p.getMainArm() || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) || w.weapon == ShadowWeapon.BOW) return;
        // Гра вже відсунула кисть на звичне місце; повертаємось до осей камери
        matrices.translate(arm == Arm.RIGHT ? -0.56f : 0.56f, 0.52f, 0.72f);
        ShadowPose.firstPerson(p, w.weapon, arm, matrices, mc.getBufferBuilders().getEntityVertexConsumers(), mc.getEntityRenderDispatcher().getLight(p, mc.getRenderTickCounter().getTickDelta(false)), mc.getRenderTickCounter().getTickDelta(false));
        WeaponRenderer.hold(p);
        ci.cancel();
    }
}
