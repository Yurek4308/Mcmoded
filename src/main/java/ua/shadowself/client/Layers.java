package ua.shadowself.client;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import ua.shadowself.ShadowSelf;

/** Чорнило: напівпрозорий шар, який плавно сходить нанівець, не пише глибину й не обрізає тонкі краї, як це роблять звичайні. */
abstract class Layers extends RenderLayer {
    private static final java.util.Map<Identifier, RenderLayer> DECALS = new java.util.HashMap<>();

    /** Те саме, але з мʼякими краями й будь-якою картинкою: силуети на землі, промені, мітки. */
    static RenderLayer decal(String name) {
        return DECALS.computeIfAbsent(ShadowSelf.id("textures/entity/odd/" + name + ".png"), id -> RenderLayer.of("shadowself_decal", VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS, 1536, false, true, RenderLayer.MultiPhaseParameters.builder()
                .program(new ShaderProgram(GameRenderer::getPositionTexColorProgram)).texture(new Texture(id, true, false)).transparency(TRANSLUCENT_TRANSPARENCY).writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).build(false)));
    }

    /** Справжні тіні на землі: пишуть глибину, тож там, де тіло накладається саме на себе, вдвічі темніше не стає. */
    static final RenderLayer UMBRA = RenderLayer.of("shadowself_umbra", VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS, 1536, false, false, RenderLayer.MultiPhaseParameters.builder()
            .program(new ShaderProgram(GameRenderer::getPositionColorProgram)).transparency(TRANSLUCENT_TRANSPARENCY).writeMaskState(ALL_MASK).cull(DISABLE_CULLING).build(false));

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

    /** М'який туман: звичайний шар відкидає все майже прозоре, і в клуба з'являється різкий край; цей не відкидає нічого. */
    static final RenderLayer MIST = RenderLayer.of("shadowself_mist", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 1536, false, true, RenderLayer.MultiPhaseParameters.builder()
            .program(ENTITY_SHADOW_PROGRAM).texture(new Texture(ShadowSelf.id("textures/entity/smoke.png"), false, false)).transparency(TRANSLUCENT_TRANSPARENCY).writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).build(false));
}
