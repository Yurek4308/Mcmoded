package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.ShadowWell;

import java.util.HashMap;
import java.util.Map;

/** Жива поверхня криниці: сама дихає, морщиться від кроків поруч і тягнеться до того, хто нахилився. */
public final class WellRenderer implements BlockEntityRenderer<ShadowWell.Entity> {
    /** Калюжа рахується на радіусі 1.25 блока, а в чаші її лишається чверть. */
    private static final float WIDE = 1.25f, SCALE = 0.34f, LEVEL = 0.6f;

    private static final class State {
        final Pool pool = new Pool();
        long seen;
        float near;
        double lastX, lastZ;
    }

    private static final Map<BlockPos, State> ALL = new HashMap<>();

    public WellRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    static void clear() {
        ALL.clear();
    }

    static void splash(BlockPos pos) {
        State s = ALL.get(pos);
        if (s != null) s.pool.touch(0, 0, -0.2f, 0.4f);
    }

    static void tick(ClientWorld world) {
        long now = world.getTime();
        ALL.values().removeIf(s -> Math.abs(now - s.seen) > 100);
        PlayerEntity p = MinecraftClient.getInstance().player;
        ALL.forEach((pos, s) -> {
            float time = now % 100000 + pos.asLong() % 97;
            for (int i = 0; i < 3; i++) s.pool.touch(0.6f * MathHelper.sin(time * 0.043f + i * 2.1f), 0.6f * MathHelper.cos(time * 0.037f + i * 2.1f), 0.005f * MathHelper.sin(time * 0.31f + i), 0.2f);
            if (now % 37 == Math.floorMod(pos.asLong(), 37)) s.pool.touch(0.5f * MathHelper.sin(time), 0.5f * MathHelper.cos(time * 1.7f), -0.06f, 0.13f);
            if (p != null) {
                double dx = p.getX() - pos.getX() - 0.5, dz = p.getZ() - pos.getZ() - 0.5, far = Math.sqrt(dx * dx + dz * dz);
                s.near += ((far < 3 ? 1 : 0) - s.near) * 0.08f;
                if (far < 3 && far > 0.01) {
                    float x = (float) (dx / far) * 0.7f, z = (float) (dz / far) * 0.7f;
                    s.pool.touch(x, z, 0.012f * (1 - (float) far / 3), 0.35f); // поверхня горнеться до гостя
                    double moved = Math.abs(p.getX() - s.lastX) + Math.abs(p.getZ() - s.lastZ);
                    if (moved > 0.08 && now % 6 == 0) s.pool.touch(x, z, -0.035f, 0.15f);
                }
                s.lastX = p.getX();
                s.lastZ = p.getZ();
            }
            s.pool.dome = 0.05f * s.near;
            s.pool.tick(time, 0, 0.01f, WIDE);
        });
    }

    @Override
    public void render(ShadowWell.Entity e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay) {
        if (e.getWorld() == null) return;
        State s = ALL.computeIfAbsent(e.getPos(), k -> new State());
        s.seen = e.getWorld().getTime();
        m.push();
        m.translate(0.5, LEVEL, 0.5);
        m.scale(SCALE, SCALE * 1.4f, SCALE);
        float time = s.seen % 100000 + delta;
        Liquid.draw(m, buffers, light, time, 0.75f + 0.2f * s.near, Liquid.VIOLET, 1, q -> q.pool(s.pool, 0, time, delta, 0.97f));
        m.pop();
    }
}
