package ua.shadowself.client;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import ua.shadowself.ShadowSelf;

/** Чорнило: напівпрозорий шар, який плавно сходить нанівець, не пише глибину й не обрізає тонкі краї, як це роблять звичайні. */
abstract class Layers extends RenderLayer {
    static final RenderLayer SMOKE = ink("smoke"), INK = ink("ink");

    private Layers() {
        super("", VertexFormats.POSITION, VertexFormat.DrawMode.QUADS, 0, false, false, () -> {
        }, () -> {
        });
    }

    private static RenderLayer ink(String name) {
        Identifier id = ShadowSelf.id("textures/entity/" + name + ".png");
        return RenderLayer.of("shadowself_" + name, VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS, 1536, false, true, RenderLayer.MultiPhaseParameters.builder()
                .program(new ShaderProgram(GameRenderer::getPositionTexColorProgram)).texture(new Texture(id, false, false)).transparency(TRANSLUCENT_TRANSPARENCY).writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).build(false));
    }
}
