package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.client.gl.Framebuffer;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftClient.class)
public interface MinecraftClientInvoker {
    /** Щоб зняти картину, світ на один кадр малюється не на екран, а на окреме полотно. */
    @Mutable
    @Accessor("framebuffer")
    void shadowself$canvas(Framebuffer canvas);

    @Invoker("doAttack")
    boolean shadowself$attack();
}
