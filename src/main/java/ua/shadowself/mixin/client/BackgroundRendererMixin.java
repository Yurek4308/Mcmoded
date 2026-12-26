package ua.shadowself.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Abyss;

/** У Безодні далеч тане поволі: край завантаженого світу не має різати море рівною лінією. */
@Mixin(BackgroundRenderer.class)
public class BackgroundRendererMixin {
    @Inject(method = "applyFog", at = @At("RETURN"))
    private static void shadowself$abyss(Camera camera, BackgroundRenderer.FogType type, float viewDistance, boolean thick, float delta, CallbackInfo ci) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null || w.getRegistryKey() != Abyss.WORLD || type != BackgroundRenderer.FogType.FOG_TERRAIN || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        RenderSystem.setShaderFogStart(viewDistance * 0.35f);
        RenderSystem.setShaderFogEnd(viewDistance * 0.94f);
    }
}
