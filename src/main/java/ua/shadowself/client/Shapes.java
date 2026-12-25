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

/** Кільця й струмки на екрані. */
class Shapes {
    /** Струмок від точки до точки: краї хвилясті, а всередині біжать світлі згустки. bow - вигин убік. */
    static void stream(DrawContext ctx, float x0, float y0, float x1, float y1, float bow, float half, int color, float time, float alive) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        float dx = x1 - x0, dy = y1 - y0, len = Math.max(0.01f, MathHelper.sqrt(dx * dx + dy * dy)), nx = -dy / len, ny = dx / len;
        for (int i = 0; i <= 18; i++) {
            float t = i / 18f, arch = MathHelper.sin(t * MathHelper.PI), wide = half * (0.85f + 0.22f * MathHelper.sin(t * 9 - time * 0.12f));
            float x = x0 + dx * t + bow * arch, y = y0 + dy * t, glow = alive * Math.max(0, MathHelper.sin(t * 5 - time * 0.16f));
            int c = 0xFF000000;
            for (int k = 0; k <= 16; k += 8) c |= Math.min(255, Math.round((color >> k & 255) * (1 + 0.55f * glow))) << k;
            buf.vertex(m, x + nx * wide, y + ny * wide, 0).color(c);
            buf.vertex(m, x - nx * wide, y - ny * wide, 0).color(c);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }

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
