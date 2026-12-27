package ua.shadowself.mixin;

import com.mojang.serialization.Lifecycle;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionOptionsRegistryHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.ShadowSelf;

/** Без цього гра щоразу лякала б «експериментальними налаштуваннями» лише тому, що у світі є ще один вимір. */
@Mixin(DimensionOptionsRegistryHolder.class)
public class DimensionOptionsRegistryHolderMixin {
    @Inject(method = "getLifecycle(Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/world/dimension/DimensionOptions;)Lcom/mojang/serialization/Lifecycle;", at = @At("HEAD"), cancellable = true)
    private static void shadowself$calm(RegistryKey<DimensionOptions> key, DimensionOptions options, CallbackInfoReturnable<Lifecycle> ci) {
        if (key.getValue().getNamespace().equals(ShadowSelf.ID)) ci.setReturnValue(Lifecycle.stable());
    }
}
