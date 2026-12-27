package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.AbyssLand;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;

import java.util.HashMap;
import java.util.Map;

/** Тихі мешканці Безодні: табунці рибок і загублені тіні, що дивляться вгору й тануть, щойно до них підійти. Лише на екрані. */
final class Drift {
    private Drift() {
    }

    // ---- Загублені ----

    private static final int SPOTS = 3;

    private static final class Lost {
        final Vec3d at;
        final float yaw;
        final int pose;
        float there = 1, last = 1;
        int away;

        Lost(Vec3d at, float yaw, int pose) {
            this.at = at;
            this.yaw = yaw;
            this.pose = pose;
        }
    }

    private static final Map<Long, Lost> LOST = new HashMap<>();
    private static PlayerEntityModel<LivingEntity> model;

    static void clear() {
        LOST.clear();
    }

    /** Скільки постатей зараз видно: для перевірки в грі. */
    static int lost() {
        return (int) LOST.values().stream().filter(l -> l.there > 0.5f).count();
    }

    static void tick(MinecraftClient client) {
        if (!AbyssSea.here(client.world) || client.player == null) {
            LOST.clear();
            return;
        }
        Vec3d me = client.player.getPos();
        if (client.world.getTime() % 40 == 0) seek(client.world, me);
        LOST.values().removeIf(l -> l.at.squaredDistanceTo(me) > 110 * 110);
        for (Lost l : LOST.values()) {
            l.last = l.there;
            double far = l.at.distanceTo(me);
            if (l.away == 0 && far < 6.5 && l.there == 1) {
                client.world.playSound(l.at.x, l.at.y + 1.4, l.at.z, ModSounds.WHISPER, SoundCategory.AMBIENT, 0.7f, 0.7f + 0.3f * client.world.random.nextFloat(), false);
                l.away = 1;
            }
            if (l.away > 0) {
                l.there = Math.max(0, l.there - 0.028f);
                if (l.there > 0) for (int i = 0; i < 3; i++) client.world.addParticle(ModParticles.RISE, l.at.x + (client.world.random.nextFloat() - 0.5) * 0.6, l.at.y + 1.8 * l.there * client.world.random.nextFloat(), l.at.z + (client.world.random.nextFloat() - 0.5) * 0.6, 0, 0.03, 0);
                if (++l.away > 20 * 90 && far > 40) l.away = 0;
            } else l.there = Math.min(1, l.there + 0.02f);
        }
    }

    private static void seek(ClientWorld w, Vec3d me) {
        for (AbyssLand.Isle s : AbyssLand.near(MathHelper.floor(me.x), MathHelper.floor(me.z), 60)) {
            if (s.r() < 5) continue;
            for (int i = 0; i < SPOTS; i++) {
                long key = s.seed() * 31L + i + s.x() * 7919L + s.z() * 104729L;
                if (LOST.containsKey(key)) continue;
                float a = Hide.hash(s.seed(), i, 1) * MathHelper.TAU, r = s.r() * (0.45f + 0.4f * Hide.hash(s.seed(), i, 2));
                int x = s.x() + Math.round(MathHelper.cos(a) * r), z = s.z() + Math.round(MathHelper.sin(a) * r);
                if (Math.hypot(x, z) < AbyssLand.DOCK_R + 4 || !w.isChunkLoaded(x >> 4, z >> 4)) continue;
                int top = AbyssLand.top(s, x, z);
                if (top < 0) continue;
                BlockPos at = new BlockPos(x, top + 1, z);
                if (!w.getBlockState(at).getCollisionShape(w, at).isEmpty() || !w.getBlockState(at.up()).getCollisionShape(w, at.up()).isEmpty() || !w.getBlockState(at.down()).isSolidBlock(w, at.down())) continue;
                // Дивляться туди, звідки прийшли: до середини, де криниці, або просто вгору
                float yaw = (float) Math.toDegrees(Math.atan2(x, -z)) + 40 * (Hide.hash(s.seed(), i, 3) - 0.5f);
                LOST.put(key, new Lost(Vec3d.ofBottomCenter(at), yaw, (int) (Hide.hash(s.seed(), i, 4) * 4)));
            }
        }
    }

    private static void figure(Lost l, MatrixStack m, VertexConsumerProvider buffers, ClientWorld w, float time, float delta) {
        float there = MathHelper.lerp(delta, l.last, l.there);
        if (there <= 0.01f) return;
        if (model == null) model = new PlayerEntityModel<>(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.PLAYER), false);
        float breath = MathHelper.sin(time * 0.05f + l.yaw), up = l.pose == 3 ? 0.15f : -0.62f;
        model.setVisible(true);
        model.child = false;
        for (var part : new net.minecraft.client.model.ModelPart[]{model.head, model.hat, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) part.resetTransform();
        model.head.pitch = up + 0.04f * breath;
        model.head.yaw = 0.12f * MathHelper.sin(time * 0.017f + l.yaw * 3);
        model.rightArm.roll = 0.06f + 0.02f * breath;
        model.leftArm.roll = -model.rightArm.roll;
        double low = 0;
        if (l.pose == 1) { // сидить, обхопивши коліна
            model.rightLeg.pitch = model.leftLeg.pitch = -1.45f;
            model.rightLeg.yaw = 0.12f;
            model.leftLeg.yaw = -0.12f;
            model.rightArm.pitch = model.leftArm.pitch = -0.95f;
            low = -0.62;
        } else if (l.pose == 2) { // тягне руку до світла
            model.rightArm.pitch = -2.75f + 0.05f * breath;
        } else if (l.pose == 3) model.rightArm.pitch = model.leftArm.pitch = 0.12f;
        model.hat.copyTransform(model.head);
        m.push();
        m.translate(l.at.x, l.at.y + low, l.at.z);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - l.yaw));
        float thin = 1 + 0.7f * (1 - there);
        m.scale(-0.9375f * thin, -0.9375f * there, 0.9375f * thin);
        m.translate(0, -1.501f, 0);
        int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(l.at.x, l.at.y + 1, l.at.z)), color = (int) (235 * Math.min(1, there * 1.6f)) << 24 | 0xFFFFFF;
        var out = buffers.getBuffer(RenderLayer.getEntityTranslucent(ShadowEntityRenderer.SILHOUETTE));
        for (var part : new net.minecraft.client.model.ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) part.render(m, out, light, OverlayTexture.DEFAULT_UV, color);
        m.pop();
    }

    // ---- Рибки ----

    private static final int FISH = 26;
    private static final Brush.Cast BOXES = new Brush.Cast();

    /** Табунець: довкола чого кружляє, як широко, як високо, як швидко. */
    private record School(double x, double y, double z, float wide, float high, float pace, int seed) {
        Vec3d at(float t) {
            float a = t * pace + seed;
            double r = wide * (1 + 0.22 * Math.sin(a * 1.7 + seed));
            return new Vec3d(x + Math.cos(a) * r, y + high * Math.sin(a * 2.3 + seed * 2), z + Math.sin(a) * r);
        }
    }

    private static void fish(School s, MatrixStack m, VertexConsumerProvider buffers, Coat coat, Vec3d cam, Vec3d me, float time) {
        BOXES.clear();
        Vec3d mid = s.at(time);
        if (mid.squaredDistanceTo(cam) > 100 * 100) return;
        Fish pen = new Fish(BOXES);
        for (int i = 0; i < FISH; i++) {
            float lag = 26 * Hide.hash(i, s.seed, 1), t = time - lag;
            Vec3d p = shoal(s, i, t), q = shoal(s, i, t + 1.5f);
            Vec3d off = p.subtract(me);
            double near = off.length();
            if (near < 4.5) { // сполохані розступаються
                Vec3d push = off.normalize().multiply((4.5 - near) * 0.8);
                p = p.add(push);
                q = q.add(push);
            }
            Vec3d way = q.subtract(p);
            float yaw = (float) Math.atan2(way.x, way.z), pitch = (float) Math.atan2(way.y, way.horizontalLength());
            pen.one((float) (p.x - mid.x), (float) (p.y - mid.y), (float) (p.z - mid.z), yaw, pitch, 0.7f + 0.6f * Hide.hash(i, s.seed, 2), time * 0.9f + i * 1.7f, i % 5 == 0);
        }
        m.push();
        m.translate(mid.x - cam.x, mid.y - cam.y, mid.z - cam.z);
        coat.boxes(BOXES, m, buffers, WorldRenderer.getLightmapCoordinates(MinecraftClient.getInstance().world, BlockPos.ofFloored(mid)), OverlayTexture.DEFAULT_UV, 0);
        m.pop();
    }

    private static Vec3d shoal(School s, int i, float t) {
        float a = Hide.hash(i, s.seed, 3) * MathHelper.TAU + t * 0.013f, r = 1.9f * MathHelper.sqrt(Hide.hash(i, s.seed, 4));
        return s.at(t).add(MathHelper.cos(a) * r, (Hide.hash(i, s.seed, 5) - 0.5f) * 2.2f + 0.25f * MathHelper.sin(t * 0.09f + i), MathHelper.sin(a) * r);
    }

    private static final class Fish extends Brush {
        Fish(Cast cast) {
            super(Hide.FUR[Hide.WHALE], Hide.LIGHT[Hide.WHALE], Hide.STEEL[Hide.WHALE], WhaleSkin.SLAB);
            c = cast;
        }

        void one(float x, float y, float z, float yaw, float pitch, float size, float beat, boolean bright) {
            float wag = 0.35f * MathHelper.sin(beat);
            float[] m = mul(place(x, y, z, -pitch, 0, yaw + 0.12f * MathHelper.sin(beat - 1)), new float[]{size, 0, 0, 0, 0, size, 0, 0, 0, 0, size, 0});
            plain(m, -0.75f, -1.5f, -2.5f, 0.75f, 1.5f, 3.5f, bright ? 3 : 1);
            plain(m, -0.8f, -0.25f, -1.5f, 0.8f, 0.25f, 2, Hide.GLOW + (bright ? 1 : 0));
            plain(m, -0.85f, 0.4f, 2.2f, 0.85f, 1, 2.8f, Hide.GLOW + 2);
            plain(mul(m, place(0, 0, -2.5f * P, 0, 0, wag)), -0.25f, -1.6f, -2.6f, 0.25f, 1.6f, 0, bright ? 4 : 2);
        }
    }

    // ---- Усе разом ----

    private static final School[] SCHOOLS;

    static {
        SCHOOLS = new School[9];
        SCHOOLS[0] = new School(0, AbyssLand.DOCK + 8, 0, 21, 3, 0.011f, 1);
        SCHOOLS[1] = new School(0, AbyssLand.DOCK - 4, 0, 41, 6, -0.006f, 4);
        for (int i = 0; i < 5; i++) {
            AbyssLand.Isle s = AbyssLand.memory(i);
            SCHOOLS[2 + i] = new School(s.x(), s.top() + 1, s.z(), s.r() + 9, 6, (i % 2 == 0 ? 1 : -1) * 0.3f / (s.r() + 9), 7 + i * 3);
        }
        SCHOOLS[7] = new School(60, AbyssLand.SEA + 6, 60, 26, 3, 0.009f, 30);
        SCHOOLS[8] = new School(-70, AbyssLand.SEA + 7, -40, 30, 3, -0.008f, 35);
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!AbyssSea.here(ctx.world()) || ctx.matrixStack() == null || ctx.consumers() == null || mc.player == null) return;
        MatrixStack m = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        float delta = ctx.tickCounter().getTickDelta(false), time = ctx.world().getTime() % 720000 + delta;
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        for (Lost l : LOST.values()) figure(l, m, ctx.consumers(), ctx.world(), time, delta);
        m.pop();
        Coat coat = Coat.of("fish", Hide.WHALE, WhaleSkin::new, 0); // рибкам досить суцільних кольорів, тож ця шкура не перемальовується
        Vec3d me = mc.player.getLerpedPos(delta).add(0, 0.9, 0);
        for (School s : SCHOOLS) fish(s, m, ctx.consumers(), coat, cam, me, time);
    }
}
