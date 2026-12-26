package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Знахідки розвідника крізь стіни (45 секунд): жила світиться одним контуром, а не купою окремих кубиків. */
public class MarkRenderer {
    private static final int LIFE = 20 * 45, LIMIT = 3000;

    private static class Glow {
        final int color;
        int time = LIFE, wait;
        /** По біту на сторону, за якою така сама знахідка: між ними межі немає. */
        int joined;

        Glow(int color, int wait) {
            this.color = color;
            this.wait = wait;
        }
    }

    private static final Map<BlockPos, Glow> MARKS = new HashMap<>();
    private static final Direction[] SIDES = Direction.values();
    private static boolean changed;

    public static void add(List<Net.Mark> list) {
        PlayerEntity p = MinecraftClient.getInstance().player;
        for (Net.Mark m : list) {
            if (MARKS.size() >= LIMIT) break;
            Glow old = MARKS.get(m.pos());
            if (old != null && old.color == m.color()) old.time = LIFE - 12; // знайдене вдруге лише світить довше
            else MARKS.put(m.pos(), new Glow(m.color(), p == null ? 0 : Math.min(14, (int) (Math.sqrt(p.squaredDistanceTo(Vec3d.ofCenter(m.pos()))) * 0.35))));
        }
        changed = true;
    }

    public static int count() {
        return MARKS.size();
    }

    public static void clear() {
        MARKS.clear();
    }

    public static void tick(ClientWorld world) {
        changed |= MARKS.entrySet().removeIf(e -> {
            Glow g = e.getValue();
            if (g.wait > 0) {
                g.wait--;
                return false;
            }
            return --g.time <= 0 || g.time % 10 == 0 && world.isAir(e.getKey());
        });
    }

    public static void render(WorldRenderContext ctx) {
        MatrixStack matrices = ctx.matrixStack();
        if (MARKS.isEmpty() || matrices == null) return;
        if (changed) {
            changed = false;
            MARKS.forEach((pos, g) -> {
                g.joined = 0;
                for (Direction d : SIDES) {
                    Glow o = MARKS.get(pos.offset(d));
                    if (o != null && o.color == g.color) g.joined |= 1 << d.getId();
                }
            });
        }
        Vec3d cam = ctx.camera().getPos();
        Matrix4f m = matrices.peek().getPositionMatrix();
        float delta = ctx.tickCounter().getTickDelta(false);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        MARKS.forEach((pos, g) -> {
            if (g.wait <= 0) mark(buf, m, cam, pos, g, delta);
        });
        BuiltBuffer done = buf.endNullable();
        if (done != null) BufferRenderer.drawWithGlobalProgram(done);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void mark(BufferBuilder buf, Matrix4f m, Vec3d cam, BlockPos pos, Glow g, float delta) {
        float age = LIFE - g.time + delta, in = Math.min(1, age / 7), size = in >= 1 ? 1 : 1 - (1 - in) * (1 - in) * (1 - 2.2f * in); // виринає з середини блока
        float beat = 0.82f + 0.18f * MathHelper.sin(age * 0.1f + (pos.getX() + pos.getZ()) * 0.6f + pos.getY() * 0.9f), fade = Math.min(1, g.time / 60f), flash = Math.max(0, 1 - age / 14);
        float cx = (float) (pos.getX() + 0.5 - cam.x), cy = (float) (pos.getY() + 0.5 - cam.y), cz = (float) (pos.getZ() + 0.5 - cam.z), half = 0.503f * size;
        for (Direction d : SIDES) {
            if ((g.joined >> d.getId() & 1) != 0) continue;
            float nx = d.getOffsetX(), ny = d.getOffsetY(), nz = d.getOffsetZ();
            boolean front = (cx + nx * half) * nx + (cy + ny * half) * ny + (cz + nz * half) * nz < 0;
            float k = fade * beat * (front ? 1 : 0.3f);
            face(buf, m, cx, cy, cz, d, half, -1, 1, null, g.color, 0.1f * k + 0.5f * flash, 0.1f * k + 0.5f * flash);
            for (Direction e : SIDES) {
                if (e.getAxis() == d.getAxis() || (g.joined >> e.getId() & 1) != 0) continue;
                face(buf, m, cx, cy, cz, d, half, 0.42f, 1, e, g.color, 0, 0.42f * k);
                face(buf, m, cx, cy, cz, d, half, 0.93f, 1, e, g.color, 0.95f * k, 0.95f * k);
            }
        }
    }

    /** Смуга грані d уздовж краю e: від from до to частки половини; без e - уся грань. */
    private static void face(BufferBuilder buf, Matrix4f m, float cx, float cy, float cz, Direction d, float half, float from, float to, Direction e, int color, float inner, float outer) {
        Direction u = e != null ? e : d.getAxis() == Direction.Axis.Y ? Direction.EAST : Direction.UP;
        float vx = d.getOffsetY() * u.getOffsetZ() - d.getOffsetZ() * u.getOffsetY(), vy = d.getOffsetZ() * u.getOffsetX() - d.getOffsetX() * u.getOffsetZ(), vz = d.getOffsetX() * u.getOffsetY() - d.getOffsetY() * u.getOffsetX();
        for (int c = 0; c < 4; c++) {
            float a = c == 0 || c == 3 ? from : to, b = c < 2 ? -1 : 1;
            int alpha = MathHelper.clamp((int) (255 * (a == from ? inner : outer)), 0, 255);
            buf.vertex(m, cx + half * (d.getOffsetX() + u.getOffsetX() * a + vx * b), cy + half * (d.getOffsetY() + u.getOffsetY() * a + vy * b), cz + half * (d.getOffsetZ() + u.getOffsetZ() * a + vz * b))
                    .color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha);
        }
    }
}
