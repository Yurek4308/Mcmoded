package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Gloam;
import ua.shadowself.ModParticles;
import ua.shadowself.ShadowSelf;

/** Розлита темрява: як вона тече, як у ній видно і як темніють краї екрана, коли тебе ніхто не бачить. */
public final class Murk {
    /** Наскільки очі під нею й наскільки в ній саме тіло. */
    private static float eyes, lastEyes, body, lastBody;

    private Murk() {
    }

    static void init() {
        FluidRenderHandlerRegistry.INSTANCE.register(Gloam.STILL, Gloam.FLOWING, new SimpleFluidRenderHandler(ShadowSelf.id("block/gloam_still"), ShadowSelf.id("block/gloam_flow")));
        BlockRenderLayerMap.INSTANCE.putFluids(RenderLayer.getTranslucent(), Gloam.STILL, Gloam.FLOWING);
    }

    static void clear() {
        eyes = lastEyes = body = lastBody = 0;
    }

    /** Для перевірки: наскільки екран уже знає, що ми в темряві. */
    public static float body() {
        return body;
    }

    static void tick(MinecraftClient mc) {
        lastEyes = eyes;
        lastBody = body;
        boolean in = false, under = false;
        if (mc.world != null && mc.player != null) {
            in = Gloam.in(mc.player) && !mc.player.isSpectator();
            Vec3d eye = mc.gameRenderer.getCamera().getPos();
            BlockPos at = BlockPos.ofFloored(eye);
            FluidState f = mc.world.getFluidState(at);
            under = Gloam.is(f) && at.getY() + f.getHeight(mc.world, at) > eye.y;
            if (in && mc.player.age % 3 == 0 && !mc.isPaused()) mc.world.addParticle(ModParticles.WISP, mc.player.getX() + (mc.world.random.nextDouble() - 0.5) * 1.2, mc.player.getY() + 0.2 + mc.world.random.nextDouble() * 0.5, mc.player.getZ() + (mc.world.random.nextDouble() - 0.5) * 1.2, 0, 0.02, 0);
        }
        eyes += ((under ? 1 : 0) - eyes) * 0.3f;
        body += ((in ? 1 : 0) - body) * 0.15f;
    }

    public static float depth(float delta) {
        return MathHelper.lerp(delta, lastEyes, eyes);
    }

    /** Зсередини видно недалеко, але видно: темрява своя. */
    public static void fog(float delta) {
        float k = depth(delta);
        if (k < 0.02f) return;
        RenderSystem.setShaderFogStart(MathHelper.lerp(k, RenderSystem.getShaderFogStart(), 1.5f));
        RenderSystem.setShaderFogEnd(MathHelper.lerp(k, RenderSystem.getShaderFogEnd(), 15));
    }

    static void hud(DrawContext ctx, float delta) {
        float k = MathHelper.lerp(delta, lastBody, body);
        if (k > 0.03f) ShadowHud.edges(ctx, 0.75f * k);
    }
}
