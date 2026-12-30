package ua.shadowself.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Кут огляду світу й рук різний: ланцюг, що тягнеться з руки у світ, мусить знати обидва. */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Invoker("getFov")
    double shadowself$fov(Camera camera, float tickDelta, boolean changing);

    @Invoker("loadPostProcessor")
    void shadowself$post(net.minecraft.util.Identifier id);
}
