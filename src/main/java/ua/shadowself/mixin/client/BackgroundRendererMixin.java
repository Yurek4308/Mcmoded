package ua.shadowself.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Abyss;

/** У Безодні далеч тане поволі: край завантаженого світу не має різати море рівною лінією. */
@Mixin(BackgroundRenderer.class)
public class BackgroundRendererMixin {
    @Shadow
    private static float red;
    @Shadow
    private static float green;
    @Shadow
    private static float blue;

    /** Під чорним сонцем далеч темно-фіалкова, а не біла. */
    @Inject(method = "render", at = @At("TAIL"))
    private static void shadowself$eclipse(Camera camera, float delta, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfo ci) {
        float murk = ua.shadowself.client.Murk.depth(delta);
        if (murk > 0.02f) {
            red = net.minecraft.util.math.MathHelper.lerp(murk, red, 0.045f);
            green = net.minecraft.util.math.MathHelper.lerp(murk, green, 0.025f);
            blue = net.minecraft.util.math.MathHelper.lerp(murk, blue, 0.1f);
            RenderSystem.clearColor(red, green, blue, 0);
        }
        float k = ua.shadowself.Eclipse.depth(world, delta);
        if (camera.getSubmersionType() != CameraSubmersionType.NONE || k <= 0 && !ua.shadowself.Omen.RAIN.on(world) && !ua.shadowself.Omen.MOON.on(world) && !ua.shadowself.Omen.NAMES.on(world)) return;
        net.minecraft.util.math.Vec3d c = ua.shadowself.client.Heavens.tone(world, ua.shadowself.client.EclipseSky.dim(new net.minecraft.util.math.Vec3d(red, green, blue), k, 0x43254F), delta, 2);
        red = (float) c.x;
        green = (float) c.y;
        blue = (float) c.z;
        RenderSystem.clearColor(red, green, blue, 0);
    }

    @Inject(method = "applyFog", at = @At("RETURN"))
    private static void shadowself$abyss(Camera camera, BackgroundRenderer.FogType type, float viewDistance, boolean thick, float delta, CallbackInfo ci) {
        if (type == BackgroundRenderer.FogType.FOG_TERRAIN && camera.getSubmersionType() == CameraSubmersionType.NONE) ua.shadowself.client.Murk.fog(delta);
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null || w.getRegistryKey() != Abyss.WORLD || type != BackgroundRenderer.FogType.FOG_TERRAIN || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        float sight = ua.shadowself.client.Depth.sight();
        if (sight > 0) {
            RenderSystem.setShaderFogStart(sight * 0.2f);
            RenderSystem.setShaderFogEnd(sight);
            return;
        }
        RenderSystem.setShaderFogStart(viewDistance * 0.35f);
        RenderSystem.setShaderFogEnd(viewDistance * 0.94f);
    }
}
