package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Підсвітка знайдених руд, скринь і небезпек крізь стіни (45 секунд). */
public class MarkRenderer {
    private static final int LIFE = 20 * 45, LIMIT = 3000;

    private static class Glow {
        final int color;
        int time = LIFE;

        Glow(int color) {
            this.color = color;
        }
    }

    private static final Map<BlockPos, Glow> MARKS = new HashMap<>();
    private static final int[][] FACES = {
            {0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
    private static final int[][] EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

    public static void add(List<Net.Mark> list) {
        for (Net.Mark m : list) if (MARKS.size() < LIMIT) MARKS.put(m.pos(), new Glow(m.color()));
    }

    public static int count() {
        return MARKS.size();
    }

    public static void clear() {
        MARKS.clear();
    }

    public static void tick(ClientWorld world) {
        MARKS.entrySet().removeIf(e -> --e.getValue().time <= 0
                || e.getValue().time % 10 == 0 && world.isAir(e.getKey()));
    }

    public static void render(WorldRenderContext ctx) {
        MatrixStack matrices = ctx.matrixStack();
        if (MARKS.isEmpty() || matrices == null) return;
        Vec3d cam = ctx.camera().getPos();
        Matrix4f m = matrices.peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        draw(m, cam, VertexFormat.DrawMode.QUADS, FACES, 45);
        draw(m, cam, VertexFormat.DrawMode.DEBUG_LINES, EDGES, 230);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void draw(Matrix4f m, Vec3d cam, VertexFormat.DrawMode mode, int[][] shape, int alpha) {
        BufferBuilder buf = Tessellator.getInstance().begin(mode, VertexFormats.POSITION_COLOR);
        MARKS.forEach((pos, g) -> {
            float x = (float) (pos.getX() - cam.x), y = (float) (pos.getY() - cam.y), z = (float) (pos.getZ() - cam.z);
            int a = g.time < 60 ? alpha * g.time / 60 : alpha; // плавно згасає
            for (int[] part : shape) {
                for (int c : part) {
                    buf.vertex(m, x + (c & 1), y + (c >> 1 & 1), z + (c >> 2 & 1))
                            .color(g.color >> 16 & 255, g.color >> 8 & 255, g.color & 255, a);
                }
            }
        });
        BufferRenderer.drawWithGlobalProgram(buf.end());
    }
}
