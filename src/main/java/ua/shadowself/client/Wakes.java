package ua.shadowself.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ShadowBolt;

/** Сліди снарядів: за стрілою лишається суцільна тонка струмина, яка висихає з хвоста, навіть коли сама стріла вже влучила. */
final class Wakes {
    private static final int LASTS = 8, MOST = 160;

    private static final class Wake {
        final ArrayDeque<Vec3d> points = new ArrayDeque<>();
        final ArrayDeque<Integer> born = new ArrayDeque<>();
        final int color;
        final float wide, seed;
        Entity head;

        Wake(int color, float wide, float seed) {
            this.color = color;
            this.wide = wide;
            this.seed = seed;
        }
    }

    private static final Map<Integer, Wake> LIST = new HashMap<>();
    private static int clock;

    private Wakes() {
    }

    static void clear() {
        LIST.clear();
    }

    private static Vec3d middle(Vec3d feet) {
        return feet.add(0, 0.17, 0);
    }

    static void tick(ClientWorld w) {
        clock++;
        Entity eye = MinecraftClient.getInstance().getCameraEntity();
        for (Entity e : w.getEntities()) {
            if (!(e instanceof ShadowBolt b) || b.isSkull() || b.isStuck()) continue;
            Wake k = LIST.get(b.getId());
            if (k == null) {
                // Власна стріла вилітає просто з-під очей: струмина починається трохи далі, щоб не заважати цілитись
                if (LIST.size() >= MOST || b.getOwner() == eye && eye != null && b.squaredDistanceTo(eye) < 16) continue;
                k = new Wake(BoltRenderer.color(b), b.isHeavy() ? 0.085f : b.isLump() ? 0.15f : 0.042f, b.getId() * 1.7f);
                k.points.addFirst(middle(new Vec3d(b.prevX, b.prevY, b.prevZ)));
                k.born.addFirst(clock - 1);
                LIST.put(b.getId(), k);
            }
            k.head = b;
            k.points.addFirst(middle(b.getPos()));
            k.born.addFirst(clock);
        }
        for (Iterator<Wake> it = LIST.values().iterator(); it.hasNext(); ) {
            Wake k = it.next();
            if (k.head != null && (k.head.isRemoved() || ((ShadowBolt) k.head).isStuck())) {
                // Клієнт дізнається про влучання на крок пізніше: струмина має дотягтися до цілі
                if (k.head.isRemoved()) {
                    k.points.addFirst(middle(k.head.getPos().add(k.head.getVelocity().multiply(0.8))));
                    k.born.addFirst(clock);
                }
                k.head = null;
            }
            while (!k.born.isEmpty() && clock - k.born.peekLast() > LASTS) {
                k.born.pollLast();
                k.points.pollLast();
            }
            if (k.points.isEmpty()) it.remove();
        }
    }

    static void render(ClientWorld world, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float delta) {
        for (Wake k : LIST.values()) {
            // Голова ще в польоті: струмина тягнеться точно до неї, а не до минулого тіку
            Vec3d[] at = new Vec3d[k.points.size() + 1];
            float[] old = new float[at.length];
            int n = 0;
            if (k.head != null) {
                at[n] = middle(k.head.getLerpedPos(delta));
                n++;
            }
            Iterator<Integer> born = k.born.iterator();
            boolean skip = k.head != null;
            for (Vec3d p : k.points) {
                float age = clock - born.next() + delta;
                if (skip) { // найсвіжіша точка - це місце, куди голова ще тільки летить
                    skip = false;
                    continue;
                }
                if (age >= LASTS) break;
                at[n] = p;
                old[n++] = age / LASTS;
            }
            if (n < 2) continue;
            Vec3d base = at[0];
            if (base.squaredDistanceTo(cam) > 96 * 96) continue;
            Vec3d way = at[0].subtract(at[n - 1]);
            if (way.lengthSquared() < 0.01) continue;
            way = way.normalize();
            Vec3d side = way.crossProduct(Math.abs(way.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize(), up = way.crossProduct(side);
            int steps = Math.min(24, (n - 1) * 3), last = n;
            float time = clock + delta;
            Vector3f[][] line = new Vector3f[2][steps + 1];
            float[][] thick = new float[2][steps + 1];
            for (int i = 0; i <= steps; i++) {
                float t = i * (last - 1f) / steps;
                int j = Math.min(last - 2, (int) t);
                Vec3d p = at[j].lerp(at[j + 1], t - j).subtract(base);
                float dry = MathHelper.lerp(t - j, old[j], old[j + 1]), left = 1 - dry;
                for (int s = 0; s < 2; s++) { // дві пасма звиваються одне довкола одного й розходяться, висихаючи
                    float w = (float) p.length() * 0.7f + time * 0.12f + k.seed + s * MathHelper.PI, out = k.wide * (0.35f + 2.2f * dry);
                    line[s][i] = new Vector3f((float) (p.x + side.x * MathHelper.cos(w) * out + up.x * MathHelper.sin(w) * out),
                            (float) (p.y + side.y * MathHelper.cos(w) * out + up.y * MathHelper.sin(w) * out),
                            (float) (p.z + side.z * MathHelper.cos(w) * out + up.z * MathHelper.sin(w) * out));
                    thick[s][i] = Math.max(0.0015f, k.wide * left * (s == 0 ? 1 : 0.55f) * Math.min(1, 0.35f + i * 0.25f));
                }
            }
            BlockPos spot = BlockPos.ofFloored(base);
            BlockState state = world.getBlockState(spot);
            int light = state.isOpaque() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : WorldRenderer.getLightmapCoordinates(world, spot);
            m.push();
            m.translate(base.x - cam.x, base.y - cam.y, base.z - cam.z);
            Liquid.draw(m, buffers, light, time, 1, k.color, 1, q -> {
                q.tube(line[0], thick[0], 5, 0.95f, 0.6f, 0.2f);
                q.tube(line[1], thick[1], 4, 0.9f, 0.5f, 0.2f);
            });
            m.pop();
        }
    }
}
