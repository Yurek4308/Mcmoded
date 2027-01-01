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

    /** Серце; s - пів ширини. */
    static void heart(DrawContext ctx, float x, float y, float s, int color) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        for (int side = -1; side <= 1; side += 2) { // дві половинки, кожна від середини до краю
            BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            for (int i = 0; i <= 20; i++) {
                float t = i * MathHelper.PI / 20, k = MathHelper.sin(t), px = k * k * k * s, py = -(13 * MathHelper.cos(t) - 5 * MathHelper.cos(2 * t) - 2 * MathHelper.cos(3 * t) - MathHelper.cos(4 * t)) / 16 * s;
                buf.vertex(m, x + side * px, y + py, 0).color(color);
                buf.vertex(m, x, y + Math.max(py, -5 / 16f * s), 0).color(color);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
        }
        RenderSystem.enableCull();
    }

    /** Темна крапля-табличка: ліворуч світна цівка, праворуч край плавно хлюпає. */
    static void pane(DrawContext ctx, float x, float y, float w, float h, float time) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        int n = 40;
        float[][] at = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = 0.5f - 0.5f * MathHelper.cos(i * MathHelper.PI / n), v = Math.abs(2 * t - 1), near = 5 / h * 2; // закруглені роги
            float round = v > 1 - near ? 5 * (1 - MathHelper.sqrt(Math.max(0, 1 - MathHelper.square((v - 1 + near) / near)))) : 0;
            float wave = 1.3f * MathHelper.sin(time * 0.08f + t * h * 0.21f) + 0.9f * MathHelper.sin(time * 0.05f - t * h * 0.13f);
            at[i] = new float[]{x + round, x + w + wave - round, y + t * h, 0.5f + 0.5f * MathHelper.sin(time * 0.11f + t * h * 0.2f)};
        }
        // Тіло, мокрий край праворуч, цівка ліворуч: {звідки, куди, кольори}
        for (int part = 0; part < 3; part++) {
            BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            for (float[] p : at) {
                float a = part == 1 ? p[1] - 2.2f : p[0], b = part == 2 ? p[0] + 2.4f : p[1] + (part == 1 ? 0.6f : 0);
                int left = part == 0 ? 0xD0120A22 : part == 1 ? 0x006A3FB0 : mix(0xFF6A35B8, 0xFFCFA8FF, p[3]), right = part == 0 ? 0xB0090512 : part == 1 ? 0xC07A4CC8 : mix(0x606A35B8, 0xA0CFA8FF, p[3]);
                buf.vertex(m, a, p[2], 0).color(left);
                buf.vertex(m, b, p[2], 0).color(right);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
        }
        RenderSystem.enableCull();
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 0; i < 32; i += 8) r |= Math.round(MathHelper.lerp(t, a >>> i & 255, b >>> i & 255)) << i;
        return r;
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
