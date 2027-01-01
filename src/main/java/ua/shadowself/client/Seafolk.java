package ua.shadowself.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Diver;
import ua.shadowself.HoseLink;
import ua.shadowself.Isle;
import ua.shadowself.IsleFish;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ті, хто з моря: Водолаз зі своїм шлангом і Риба-острів, яка тоне разом із хатою. */
public final class Seafolk {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Скільки блоків острова намальовано на плаву: для перевірки. */
    public static int afloat;

    private Seafolk() {
    }

    private static Coat copper(long time) {
        return Coat.of("copper", Hide.COPPER, Copper.Skin::new, time);
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m, float k) {
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(k * (1 + 0.6f * gone), k * (1 - gone * gone), k * (1 + 0.6f * gone));
    }

    /** Шолом Водолаза на голові в гравця. */
    static void worn(MatrixStack m, VertexConsumerProvider buffers, LivingEntity e, int light, BipedEntityModel<?> body) {
        m.push();
        body.head.rotate(m);
        m.scale(1, -1, -1);
        BOXES.clear();
        new Copper(e.age + MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false)).worn(BOXES);
        copper(e.getWorld().getTime()).boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.9f);
        m.pop();
    }

    // ---- Водолаз ----

    static final class OfDiver extends PreyRenderer.Of<Diver> {
        private static final float K = 1.12f;

        OfDiver(EntityRendererFactory.Context ctx) {
            super(ctx, 0.7f);
        }

        @Override
        public boolean shouldRender(Diver e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 110 * 110; // сам за спиною, а шланг перед очима
        }

        @Override
        public void render(Diver e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            Copper s = new Copper(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.gasp = e.mood(2, delta);
            s.blow = e.mood(3, delta);
            s.empty = e.mood(4, delta);
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.7f);
            s.step = e.limbAnimator.getPos(delta) * 0.62f;
            float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
            s.yaw = -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -55, 55) * MathHelper.RADIANS_PER_DEGREE;
            s.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.6f * MathHelper.RADIANS_PER_DEGREE;
            Vec3d here = e.getLerpedPos(delta);
            if (e.cast() > 0 && e.getId() > 0) { // якір: летить, лежить, вертається
                float t = Diver.FLY - e.cast() + delta, k = t < 11 ? t / 11 : t < 19 ? 1 : Math.max(0, 1 - (t - 19) / 15);
                Vec3d to = e.aim().subtract(here), hand = new Vec3d(0, 1.3, 0).add(Vec3d.fromPolar(0, body).multiply(1.2)), at = hand.lerp(to, k).add(0, t < 11 ? MathHelper.sin(k * MathHelper.PI) * 1.9f : 0, 0);
                float a = body * MathHelper.RADIANS_PER_DEGREE, sin = MathHelper.sin(a), cos = MathHelper.cos(a);
                s.hook = new float[]{(float) (at.x * cos + at.z * sin) / K, (float) at.y / K, (float) (-at.x * sin + at.z * cos) / K};
            }
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m, K);
            Coat coat = copper(e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    float k = (0.75f + 0.25f * MathHelper.sin(s.time * 0.11f)) * (1 - 0.55f * s.gasp);
                    o.spot(s.port, 0.95f + 0.5f * s.wind, 0x4FD89A, 0.4f * k);
                    o.spot(s.port, 0.42f, 0xD8FFE8, 0.3f * k);
                });
            }
            m.pop();
            if (!umbra && e.getId() > 0 && e.deathTime == 0) hose(e, delta, here, m, buffers, coat);
            super.render(e, yaw, delta, m, buffers, light);
        }

        /** Шланг від моря до спини: гладка лінія крізь усі петлі, кожен шматок зі своїм світлом. */
        private static void hose(Diver e, float delta, Vec3d here, MatrixStack m, VertexConsumerProvider buffers, Coat coat) {
            HoseLink[] all = new HoseLink[7];
            for (HoseLink l : e.getWorld().getEntitiesByClass(HoseLink.class, e.getBoundingBox().expand(44, 20, 44), l -> l.of(e))) if (l.index() < 7) all[l.index()] = l;
            List<Vec3d> way = new ArrayList<>();
            List<Float> shakes = new ArrayList<>();
            way.add(e.deep().add(0, -0.4, 0));
            shakes.add(0f);
            int n = 0;
            for (HoseLink l : all) if (l != null) {
                way.add(l.getLerpedPos(delta).add(0, 0.14, 0));
                shakes.add(MathHelper.lerp(delta, l.lastShake, l.shake));
                n++;
            }
            float time = e.age + delta;
            if (e.cut() >= 7) {
                way.add(e.valve(delta));
                shakes.add(0f);
            }
            line(e, way, shakes, here, time, m, buffers, coat, 0);
            if (e.cut() >= 7) return;
            // Обірваний кінець за спиною: теліпається, а поки свистить, то б'ється, мов вуж
            Vec3d at = e.valve(delta), back = Vec3d.fromPolar(0, MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw) + 180);
            List<Vec3d> end = new ArrayList<>(List.of(at));
            float mad = e.mood(3, delta);
            for (int i = 1; i < 5; i++) {
                double w = MathHelper.sin(time * (0.1f + 0.9f * mad) - i) * (0.1 + 0.3 * mad) * i;
                at = at.add(back.multiply(0.16 + 0.14 * mad)).add(back.z * w * 0.3, -0.24 * (1 - mad) + MathHelper.cos(time * 1.3f - i) * 0.16 * mad, -back.x * w * 0.3);
                end.add(at);
            }
            line(e, end, List.of(0f, 0f, 0f, 0f, 0f), here, time, m, buffers, coat, 3);
        }

        private static void line(Diver e, List<Vec3d> way, List<Float> shakes, Vec3d here, float time, MatrixStack m, VertexConsumerProvider buffers, Coat coat, int row) {
            if (way.size() < 2) return;
            float[][] points = new float[way.size()][];
            for (int i = 0; i < points.length; i++) {
                Vec3d p = way.get(i).subtract(here);
                float s = shakes.get(i);
                points[i] = new float[]{(float) p.x + 0.16f * s * MathHelper.sin(time * 2.3f + i), (float) p.y + 0.9f * s * Math.abs(MathHelper.sin(time * 0.9f + i)), (float) p.z + 0.16f * s * MathHelper.cos(time * 2.1f + i)};
            }
            int per = way.size() == 5 ? 3 : 14;
            float[][] all = Brush.spline(points, per);
            Copper brush = new Copper(time);
            for (int i = 0; i + 1 < points.length; i++) {
                float[][] part = Arrays.copyOfRange(all, i * per, (i + 1) * per + 1);
                Vec3d mid = way.get(i).lerp(way.get(i + 1), 0.5);
                int light = WorldRenderer.getLightmapCoordinates(e.getWorld(), BlockPos.ofFloored(mid.x, mid.y + 0.4, mid.z));
                BOXES.clear();
                brush.tube(BOXES, part, 1 + 0.12f * MathHelper.sin(time * 0.16f - i * 1.1f), row + i * per); // повітря біжить поштовхами
                coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.5f);
            }
        }
    }

    // ---- Риба-острів ----

    /** Знятий з моря острів: готові чотирикутники, щоб не складати їх щокадру. */
    private static final class Raft implements VertexConsumer {
        private float[] v = new float[12 * 4096];
        private int n;
        private int blocks;
        private final List<BlockState> odd = new ArrayList<>();
        private final List<BlockPos> where = new ArrayList<>();

        @Override
        public void vertex(float x, float y, float z, int color, float u, float w, int overlay, int light, float nx, float ny, float nz) {
            if (n * 7 + 7 > v.length) v = Arrays.copyOf(v, v.length * 2);
            int i = n++ * 7;
            v[i] = x;
            v[i + 1] = y;
            v[i + 2] = z;
            v[i + 3] = Float.intBitsToFloat(color);
            v[i + 4] = u;
            v[i + 5] = w;
            v[i + 6] = Float.intBitsToFloat(light);
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float w) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        void draw(MatrixStack m, VertexConsumerProvider buffers, int sky) {
            VertexConsumer out = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE));
            Matrix4f at = m.peek().getPositionMatrix();
            Vector3f p = new Vector3f(), up = m.peek().getNormalMatrix().transform(new Vector3f(0, 1, 0));
            for (int i = 0; i < n * 7; i += 7) {
                at.transformPosition(v[i], v[i + 1], v[i + 2], p);
                int l = Float.floatToRawIntBits(v[i + 6]);
                out.vertex(p.x, p.y, p.z, Float.floatToRawIntBits(v[i + 3]), v[i + 4], v[i + 5], OverlayTexture.DEFAULT_UV, LightmapTextureManager.pack(LightmapTextureManager.getBlockLightCoordinates(l), Math.min(LightmapTextureManager.getSkyLightCoordinates(l), sky)), up.x, up.y, up.z);
            }
            BlockRenderManager brush = MinecraftClient.getInstance().getBlockRenderManager();
            for (int i = 0; i < odd.size(); i++) {
                BlockPos b = where.get(i);
                m.push();
                m.translate(b.getX(), b.getY(), b.getZ());
                brush.renderBlockAsEntity(odd.get(i), m, buffers, LightmapTextureManager.pack(0, sky), OverlayTexture.DEFAULT_UV);
                m.pop();
            }
        }
    }

    /** Світ, у якому є лише цей острів. */
    private record Alone(ClientWorld world, BlockPos c, BlockState[] all) implements BlockRenderView {
        @Override
        public float getBrightness(Direction d, boolean shaded) {
            return world.getBrightness(d, shaded);
        }

        @Override
        public LightingProvider getLightingProvider() {
            return world.getLightingProvider();
        }

        @Override
        public int getColor(BlockPos pos, ColorResolver r) {
            return world.getColor(c, r);
        }

        @Override
        public int getLightLevel(LightType type, BlockPos pos) {
            return type == LightType.SKY ? 15 : 0;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            int x = pos.getX() - c.getX() + Isle.R, y = pos.getY() - c.getY() + Isle.DOWN, z = pos.getZ() - c.getZ() + Isle.R, i = (y * Isle.W + z) * Isle.W + x;
            return x < 0 || z < 0 || y < 0 || x >= Isle.W || z >= Isle.W || i >= all.length || all[i] == null ? Blocks.AIR.getDefaultState() : all[i];
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.getDefaultState();
        }

        @Override
        public int getHeight() {
            return world.getHeight();
        }

        @Override
        public int getBottomY() {
            return world.getBottomY();
        }
    }

    private static final Map<Integer, Raft> RAFTS = new HashMap<>();

    static void receive(Net.Cargo g) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || !(mc.world.getEntityById(g.fish()) instanceof IsleFish f)) return;
        BlockPos c = BlockPos.ofFloored(f.middle());
        BlockState[] all = new BlockState[Isle.W * Isle.W * (Isle.DOWN + Isle.UP + 1)];
        for (int i = 0; i < g.cells().length; i++) all[g.cells()[i]] = Block.getStateFromRawId(g.states()[g.ids()[i]]);
        Alone view = new Alone(mc.world, c, all);
        Raft r = new Raft();
        MatrixStack m = new MatrixStack();
        Random random = Random.create();
        for (int cell : g.cells()) {
            BlockState s = all[cell];
            BlockPos at = Isle.spot(c, cell), rel = Isle.spot(BlockPos.ORIGIN, cell);
            if (s.getRenderType() == BlockRenderType.ENTITYBLOCK_ANIMATED) {
                r.odd.add(s);
                r.where.add(rel);
            }
            if (s.getRenderType() != BlockRenderType.MODEL) continue;
            m.push();
            m.translate(rel.getX(), rel.getY(), rel.getZ());
            mc.getBlockRenderManager().renderBlock(s, at, view, m, r, true, random);
            m.pop();
            r.blocks++;
        }
        if (RAFTS.size() > 2) RAFTS.clear();
        RAFTS.put(g.fish(), r);
    }

    static final class OfIsle extends PreyRenderer.Of<IsleFish> {
        OfIsle(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(IsleFish e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 160 * 160;
        }

        @Override
        public void render(IsleFish e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (buffers instanceof Umbra) return;
            boolean page = e.getId() < 0;
            Bream s = new Bream(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.open = page ? 0.7f : MathHelper.lerp(delta, e.lastOpen, e.open);
            s.shake = MathHelper.lerp(delta, e.lastShake, e.shake);
            s.chew = MathHelper.lerp(delta, e.lastChew, e.chew);
            float deep = e.deep(delta), tilt = e.tilt(delta), turn = e.getYaw(delta);
            s.deep = Math.min(1, deep / 8);
            Vec3d eye = dispatcher.camera.getPos().subtract(e.getLerpedPos(delta));
            s.look = -MathHelper.wrapDegrees((float) (MathHelper.atan2(-eye.x, eye.z) * MathHelper.DEGREES_PER_RADIAN) - turn) * MathHelper.RADIANS_PER_DEGREE;
            s.peek = (float) Math.max(-0.5, Math.min(0.5, MathHelper.atan2(eye.y - 2, eye.horizontalLength())));
            if (page) s.look = 0.5f;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            if (page) {
                m.scale(0.1f, 0.1f, 0.1f);
                m.translate(0, 14, 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-turn));
            } else {
                Vec3d mid = e.middle().subtract(e.getLerpedPos(delta));
                m.translate(mid.x, mid.y - deep, mid.z);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-turn));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(tilt));
                m.translate(0.3f * s.shake * MathHelper.sin(s.time * 1.9f) * 0.12f, 0, 0);
            }
            int sky = LightmapTextureManager.getSkyLightCoordinates(light), low = page ? light : LightmapTextureManager.pack(Math.max(2, LightmapTextureManager.getBlockLightCoordinates(light)), Math.max(6, sky - (int) (deep * 0.3f)));
            m.push();
            m.scale(Bream.BIG, Bream.BIG, Bream.BIG);
            Coat.of("bream", Hide.BREAM, Bream.Skin::new, e.getWorld().getTime()).boxes(BOXES, m, buffers, low, OverlayTexture.DEFAULT_UV, 0.9f);
            m.pop();
            Raft r = RAFTS.get(e.getId());
            boolean moves = e.state() == IsleFish.DIVES || e.state() == IsleFish.RISES;
            if (r != null && (moves || e.since < 8)) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn));
                m.translate(-0.5, -0.5 - 0.4, -0.5); // середина стоїть на пів блока вище низу клітинки
                r.draw(m, buffers, Math.max(3, 15 - (int) Math.max(0, deep - 4) / 2));
                m.pop();
                afloat = r.blocks;
            }
            m.pop();
        }
    }
}
