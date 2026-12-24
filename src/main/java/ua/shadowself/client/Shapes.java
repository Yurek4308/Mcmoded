package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

/** Кільця на екрані. */
class Shapes {
    static void ring(DrawContext ctx, float x, float y, float r0, float r1, int color) {
        ring(ctx, x, y, r0, r1, color, color);
    }

    /** Дуга від верхівки за годинниковою стрілкою; part від 0 до 1. */
    static void arc(DrawContext ctx, float x, float y, float r0, float r1, float part, int color) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        int n = Math.max(1, Math.round(48 * part));
        for (int i = 0; i <= n; i++) {
            float a = i * MathHelper.TAU * part / n - MathHelper.HALF_PI, c = MathHelper.cos(a), s = MathHelper.sin(a);
            buf.vertex(m, x + c * r1, y + s * r1, 0).color(color);
            buf.vertex(m, x + c * r0, y + s * r0, 0).color(color);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }

    static void ring(DrawContext ctx, float x, float y, float r0, float r1, int inside, int outside) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        for (int i = 0; i <= 72; i++) {
            float a = i * MathHelper.TAU / 72, c = MathHelper.cos(a), s = MathHelper.sin(a);
            buf.vertex(m, x + c * r1, y + s * r1, 0).color(outside);
            buf.vertex(m, x + c * r0, y + s * r0, 0).color(inside);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }
}
