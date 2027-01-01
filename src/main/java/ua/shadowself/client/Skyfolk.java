package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import ua.shadowself.Curator;
import ua.shadowself.Rope;
import ua.shadowself.Squall;
import ua.shadowself.Tug;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Грозова медуза, Колекціонер зі своєю шафкою, канат і те, що тягне його з того боку. */
public final class Skyfolk {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Скільки голів стояло на полиці останнього разу: для перевірки. */
    public static int shown;

    private Skyfolk() {
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m, float k) {
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(k * (1 + 0.6f * gone), k * (1 - gone * gone), k * (1 + 0.6f * gone));
    }

    /** Стає у власні осі частини моделі: f - рядками, як у Brush. */
    private static void frame(MatrixStack m, float[] f) {
        m.peek().getPositionMatrix().mul(new Matrix4f(f[0], f[4], f[8], 0, f[1], f[5], f[9], 0, f[2], f[6], f[10], 0, f[3], f[7], f[11], 1));
        m.peek().getNormalMatrix().mul(new Matrix3f(f[0], f[4], f[8], f[1], f[5], f[9], f[2], f[6], f[10]));
    }

    // ---- Грозова медуза ----

    static final class OfSquall extends PreyRenderer.Of<Squall> {
        OfSquall(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(Squall e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 150 * 150; // дзвін угорі, а щупальця перед очима
        }

        @Override
        public void render(Squall e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra, page = e.getId() < 0;
            float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), a = body * MathHelper.RADIANS_PER_DEGREE, sin = MathHelper.sin(a), cos = MathHelper.cos(a);
            Bell s = new Bell(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.near = page || dispatcher.camera == null || e.squaredDistanceTo(dispatcher.camera.getPos()) < 46 * 46;
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.rage = e.mood(2, delta);
            s.meek = e.mood(3, delta);
            s.carry = e.mood(4, delta);
            s.room = page ? 7 : e.room();
            s.run = MathHelper.lerp(delta, e.lastRun, e.run);
            Vec3d v = e.getVelocity();
            s.drag = (float) Math.min(1.6, v.horizontalLength() * 2.4);
            if (!page && !umbra) {
                Vec3d eye = dispatcher.camera.getPos().subtract(e.getLerpedPos(delta));
                s.yaw = (float) Math.atan2(eye.x * cos + eye.z * sin, -eye.x * sin + eye.z * cos);
            }
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            if (page) m.translate(0, 1.7, 0);
            turn(e, delta, m, Bell.BIG * (page ? 0.24f : 1));
            float flash = s.run < 1 ? 1 - s.run : 0;
            int lit = LightmapTextureManager.pack(Math.max(LightmapTextureManager.getBlockLightCoordinates(light), Math.round(5 + 10 * flash)), LightmapTextureManager.getSkyLightCoordinates(light));
            Coat.of("bell", Hide.STORM, Bell.Skin::new, e.getWorld().getTime()).boxes(BOXES, m, buffers, lit, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra && e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                o.spot(s.core, 0.9f + 1.1f * s.wind + 0.8f * flash, 0x9FD8FF, 0.22f + 0.4f * Math.max(s.wind, flash));
                for (int i = 0; i < 12; i++) {
                    float k = s.run > 0.75f && s.run < 1.5f ? 1 - Math.abs(s.run - 1.1f) * 2.4f : 0;
                    if (k > 0) o.spot(s.tips[i], 0.5f * k, 0xC8ECFF, 0.8f * k);
                    if (s.wind > 0.15f && (e.age / 2 + i) % 5 == 0) arc(o, s.roots[i], s.roots[(i + 1) % 12], s.seed + i + e.age / 2, 0xBFE8FF, 0.7f * s.wind);
                    if (k > 0.2f && i % 2 == 0) arc(o, s.tips[i], s.tips[(i + 2) % 12], s.seed + i + e.age, 0xBFE8FF, 0.6f * k);
                }
            });
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }

        /** Ламана іскра між двома точками, щоразу інша. */
        private static void arc(Forge.Out o, float[] a, float[] b, int seed, int color, float power) {
            float[] from = a;
            for (int i = 1; i <= 5; i++) {
                float t = i / 5f, w = i == 5 ? 0 : 0.2f;
                float[] to = new float[3];
                for (int j = 0; j < 3; j++) to[j] = a[j] + (b[j] - a[j]) * t + w * (Brush.hash(i, j, seed) - 0.5f);
                o.beam(from, to, 0.018f, color, power);
                from = to;
            }
        }
    }

    // ---- Колекціонер ----

    static final class OfCurator extends PreyRenderer.Of<Curator> {
        OfCurator(EntityRendererFactory.Context ctx) {
            super(ctx, 0.8f);
        }

        private static void head(Curator e, ItemStack s, float size, MatrixStack m, VertexConsumerProvider buffers, int light) {
            m.scale(size, size, size);
            m.translate(0, 0.25, 0); // голова в грі лежить у нижній половині блока
            MinecraftClient.getInstance().getItemRenderer().renderItem(s, ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
        }

        @Override
        public void render(Curator e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            int worn = e.worn();
            if (e.getId() < 0 && worn < 0 && e.shelf() == 0) worn = Curator.BONE;
            int shelf = e.getId() < 0 ? 0b111111 : e.shelf();
            Cabinet s = new Cabinet(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.topped = worn >= 0;
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.swap = e.mood(2, delta);
            s.bare = e.getId() < 0 ? 0 : e.mood(3, delta);
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.6f);
            s.step = e.limbAnimator.getPos(delta) * 0.58f;
            float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), turn = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
            s.yaw = -MathHelper.clamp(MathHelper.wrapDegrees(turn - body), -60, 60) * MathHelper.RADIANS_PER_DEGREE;
            s.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.7f * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m, Cabinet.BIG);
            Coat.of("cabinet", Hide.VELVET, Cabinet.Skin::new, e.getWorld().getTime()).boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra) {
                int n = 0;
                for (int i = 0; i < Curator.HEADS.length; i++) {
                    if ((shelf >> i & 1) == 0 || i == worn) continue;
                    float[] at = s.slots[i], f = s.rack.clone();
                    f[3] = at[0];
                    f[7] = at[1];
                    f[11] = at[2];
                    m.push();
                    frame(m, f);
                    m.multiply(RotationAxis.POSITIVE_Y.rotation(0.22f * MathHelper.sin(s.time * 0.03f + i * 2.1f)));
                    head(e, e.head(i), i == Curator.BREATH ? 0.52f : 0.62f, m, buffers, LightmapTextureManager.pack(Math.max(8, LightmapTextureManager.getBlockLightCoordinates(light)), LightmapTextureManager.getSkyLightCoordinates(light)));
                    m.pop();
                    n++;
                }
                shown = n;
                if (worn >= 0) { // на шиї, а поки міняє, то в руках
                    float k = Brush.smooth(Math.min(1, s.swap * 1.25f));
                    float[] f = s.neckFrame.clone();
                    for (int j = 0; j < 3; j++) f[j * 4 + 3] = s.crown[j] + (s.palms[j] - s.crown[j]) * k;
                    f[7] -= 0.12f * k;
                    m.push();
                    frame(m, f);
                    if (s.swap > 0) m.multiply(RotationAxis.POSITIVE_Y.rotation(0.5f * k * MathHelper.sin(s.time * 0.25f)));
                    float gape = s.kind == worn ? s.wind : 0;
                    head(e, e.head(worn), (worn == Curator.BREATH ? 0.95f : 1.16f) * (1 + 0.09f * gape * MathHelper.sin(s.time * 1.7f) + (worn == Curator.FUSE ? 0.3f * gape : 0)), m, buffers, light);
                    m.pop();
                }
                if (e.deathTime == 0) plate(e, s, m, buffers, light);
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }

        /** Табличка під порожнім місцем: на ній твоє ім'я, хоч би хто дивився. */
        private void plate(Curator e, Cabinet s, MatrixStack m, VertexConsumerProvider buffers, int light) {
            var p = MinecraftClient.getInstance().player;
            if (p == null || e.getId() > 0 && e.squaredDistanceTo(dispatcher.camera.getPos()) > 24 * 24) return;
            TextRenderer t = getTextRenderer();
            String name = p.getName().getString();
            float k = Math.min(0.49f / Math.max(1, t.getWidth(name)), 0.0125f);
            m.push();
            frame(m, s.plate);
            m.translate(0, -0.055, 0.004);
            m.scale(k, -k, k);
            t.draw(name, -t.getWidth(name) / 2f, -4, 0xFF2A1418, false, m.peek().getPositionMatrix(), buffers, TextRenderer.TextLayerType.POLYGON_OFFSET, 0, light);
            m.pop();
        }
    }

    // ---- Канат ----

    private static Coat hemp(World w) {
        return Coat.of("gullet", Hide.GULLET, Gullet.Skin::new, w.getTime());
    }

    private static int lit(World w, Vec3d at) {
        return WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(at));
    }

    private static float[] rel(Vec3d p, Vec3d here) {
        return new float[]{(float) (p.x - here.x), (float) (p.y - here.y), (float) (p.z - here.z)};
    }

    /** Канат крізь точки світу, шматками, щоб кожен мав своє світло. */
    private static void rope(World w, float[][] line, Vec3d here, float fat, float time, MatrixStack m, VertexConsumerProvider buffers) {
        Coat coat = hemp(w);
        Gullet brush = new Gullet(time);
        for (int i = 0; i + 1 < line.length; i += 6) {
            int end = Math.min(line.length, i + 7);
            float[] mid = line[(i + end - 1) / 2];
            BOXES.clear();
            brush.hawser(BOXES, Arrays.copyOfRange(line, i, end), fat, i);
            coat.boxes(BOXES, m, buffers, lit(w, here.add(mid[0], mid[1] + 0.2, mid[2])), OverlayTexture.DEFAULT_UV, 0);
        }
    }

    static final class OfRope extends PreyRenderer.Of<Rope> {
        OfRope(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(Rope e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.main() || super.shouldRender(e, frustum, x, y, z);
        }

        @Override
        public void render(Rope e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (buffers instanceof Umbra) return;
            Vec3d here = e.getLerpedPos(delta), a = e.getPos(), b = e.other();
            float time = e.age + delta;
            BOXES.clear();
            new Gullet(time).knot(BOXES, (float) Math.atan2(b.x - a.x, b.z - a.z));
            hemp(e.getWorld()).boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0);
            if (!e.main()) return;
            Rope.Sling rider = null; // де хтось їде, там канат просідає
            for (Rope.Sling s : e.getWorld().getEntitiesByClass(Rope.Sling.class, new net.minecraft.util.math.Box(a, b).expand(4), q -> true)) rider = s;
            double far = a.distanceTo(b), at = rider == null ? 0 : rider.getLerpedPos(delta).subtract(a).multiply(1, 0, 1).length() / Math.max(0.1, b.subtract(a).horizontalLength());
            int n = Math.max(4, Math.min(72, (int) (far / 0.9)));
            float[][] line = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                Vec3d p = Rope.along(a, b, t);
                if (rider != null && at > 0.01 && at < 0.99) p = p.add(0, -0.28 * (t < at ? t / at : (1 - t) / (1 - at)) + 0.28 * 0.25, 0);
                line[i] = rel(p.add(0, 0.02 * MathHelper.sin(time * 0.09f + i * 0.6f) * Math.min(1, Math.min(i, n - i) / 3f), 0), here);
            }
            rope(e.getWorld(), line, here, 0.95f, time, m, buffers);
        }
    }

    static final class OfSling extends PreyRenderer.Of<Rope.Sling> {
        OfSling(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public void render(Rope.Sling e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (buffers instanceof Umbra) return;
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
            m.translate(0, Rope.Sling.HANG, 0);
            BOXES.clear();
            new Gullet(e.age + delta).sling(BOXES);
            hemp(e.getWorld()).boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0);
            m.pop();
        }
    }

    static final class OfTug extends PreyRenderer.Of<Tug> {
        OfTug(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(Tug e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 120 * 120;
        }

        @Override
        public void render(Tug e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (buffers instanceof Umbra) return;
            Vec3d here = e.getLerpedPos(delta), pit = e.pit();
            float back = e.getYaw() + 180, a = back * MathHelper.RADIANS_PER_DEGREE, sin = MathHelper.sin(a), cos = MathHelper.cos(a), over = MathHelper.lerp(delta, e.lastOver, e.over);
            Gullet s = new Gullet(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.out = MathHelper.lerp(delta, e.lastOut, e.out);
            s.jerk = MathHelper.lerp(delta, e.lastJerk, e.jerk);
            s.won = e.state() == Tug.WON ? over : 0;
            s.lost = e.state() == Tug.LOST ? over : 0;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            m.translate(pit.x - here.x, pit.y - here.y, pit.z - here.z);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-back));
            m.scale(Gullet.BIG, Gullet.BIG, Gullet.BIG);
            Coat coat = hemp(e.getWorld());
            int dim = lit(e.getWorld(), pit.add(0, 1, 0));
            coat.boxes(BOXES, m, buffers, dim, OverlayTexture.DEFAULT_UV, 0.95f);
            coat.drops(DROPS, m, buffers, dim);
            if (over < 0.8f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                for (float[] q : s.eyes) if (q[1] > 0.02f) o.spot(q, 0.2f + 0.14f * s.jerk, 0xFFE24A, 0.45f);
            });
            m.pop();
            if (s.lost > 0.5f) return;
            List<Vec3d> way = new ArrayList<>();
            Vec3d bite = pit.add((s.bite[0] * cos - s.bite[2] * sin) * Gullet.BIG, Math.max(0.1, s.bite[1] * Gullet.BIG), (s.bite[0] * sin + s.bite[2] * cos) * Gullet.BIG), low = here.add(0, 0.12, 0);
            way.add(bite);
            List<Entity> crew = new ArrayList<>();
            for (int i = 0; i < 4; i++) if (e.hand(i) >= 0 && e.getWorld().getEntityById(e.hand(i)) instanceof Entity q) crew.add(q);
            crew.sort(Comparator.comparingDouble(q -> q.squaredDistanceTo(pit)));
            boolean tight = e.state() == Tug.PULLS || e.state() == Tug.WAITS && !crew.isEmpty();
            if (crew.isEmpty() || e.state() >= Tug.WON) {
                way.add(bite.lerp(low, 0.45).add(0, 0.15 - 0.4 * Math.max(0, bite.y - low.y), 0));
                way.add(low);
                way.add(low.add(Vec3d.fromPolar(0, back + 30).multiply(1.4)));
            } else {
                Vec3d first = grip(crew.get(0), delta);
                way.add(bite.lerp(first, 0.5).add(0, tight ? -0.12 + 0.05 * MathHelper.sin(s.time * 1.7f) * (0.3 + s.jerk) : -0.6, 0));
                for (Entity q : crew) way.add(grip(q, delta));
                Vec3d end = way.get(way.size() - 1);
                way.add(new Vec3d(end.x, low.y, end.z).add(Vec3d.fromPolar(0, back).multiply(1)));
                way.add(new Vec3d(end.x, low.y, end.z).add(Vec3d.fromPolar(0, back + 25).multiply(2)));
            }
            float[][] points = new float[way.size()][];
            for (int i = 0; i < points.length; i++) points[i] = rel(way.get(i), here);
            rope(e.getWorld(), Brush.spline(points, 9), here, 1.5f, s.time, m, buffers);
            // Червона шматина на канаті: що ближче до рук, то ближче й воно
            Vec3d hand = way.get(crew.isEmpty() ? way.size() - 2 : 2), rag = bite.lerp(hand, MathHelper.clamp(s.out * 0.9f + 0.05f, 0, 0.96f));
            m.push();
            m.translate(rag.x - here.x, rag.y - here.y - (crew.isEmpty() ? 0.1 : 0.08), rag.z - here.z);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-back));
            BOXES.clear();
            new Gullet(s.time).rag(BOXES);
            coat.boxes(BOXES, m, buffers, lit(e.getWorld(), rag), OverlayTexture.DEFAULT_UV, 0);
            m.pop();
        }

        private static Vec3d grip(Entity p, float delta) {
            float body = p instanceof LivingEntity l ? MathHelper.lerpAngleDegrees(delta, l.prevBodyYaw, l.bodyYaw) : p.getYaw(delta);
            boolean me = p == MinecraftClient.getInstance().player && MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
            return p.getLerpedPos(delta).add(0, p.isSneaking() ? 0.8 : 1.02, 0).add(Vec3d.fromPolar(0, me ? p.getYaw(delta) : body).multiply(0.62));
        }
    }

    // ---- Як тримається гравець ----

    /** На канаті руки вгорі; коли тягне, то обидві попереду, а сам відхилився назад. */
    static void pose(EntityModel<?> model, Entity e, float delta) {
        if (!(e instanceof PlayerEntity p) || !(model instanceof BipedEntityModel<?> b)) return;
        boolean rides = p.getVehicle() instanceof Rope.Sling;
        float pull = rides ? 0 : Tug.hauls(p);
        if (!rides && pull < 0) return;
        float t = p.age + delta;
        Bones.straighten(b.rightArm, b.leftArm, b.rightLeg, b.leftLeg);
        if (rides) {
            b.rightArm.pitch = b.leftArm.pitch = -MathHelper.PI + 0.06f;
            b.rightArm.yaw = b.leftArm.yaw = 0;
            b.rightArm.roll = -0.16f;
            b.leftArm.roll = 0.16f;
            b.rightLeg.pitch = 0.35f + 0.16f * MathHelper.sin(t * 0.21f);
            b.leftLeg.pitch = 0.2f + 0.16f * MathHelper.sin(t * 0.21f + 1.4f);
        } else {
            float lean = 0.1f + 0.3f * pull;
            b.rightArm.pitch = -1.25f + 0.25f * pull;
            b.leftArm.pitch = -1.38f + 0.3f * pull;
            b.rightArm.yaw = -0.28f;
            b.leftArm.yaw = 0.42f;
            b.rightArm.roll = b.leftArm.roll = 0;
            b.rightLeg.pitch = -0.5f - lean;
            b.leftLeg.pitch = 0.42f;
        }
        b.rightLeg.yaw = b.leftLeg.yaw = b.rightLeg.roll = b.leftLeg.roll = 0;
        if (model instanceof PlayerEntityModel<?> q) {
            q.rightSleeve.copyTransform(b.rightArm);
            q.leftSleeve.copyTransform(b.leftArm);
            q.rightPants.copyTransform(b.rightLeg);
            q.leftPants.copyTransform(b.leftLeg);
        }
    }
}
