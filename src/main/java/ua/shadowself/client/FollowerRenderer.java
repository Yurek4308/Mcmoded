package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import ua.shadowself.Stalker;

import java.util.HashMap;
import java.util.Map;

/** Назирець у грі: ноги шукають справжні блоки, а голова завжди обернена до того, на кого він дивиться. */
final class FollowerRenderer extends PreyRenderer.Of<Stalker> {
    static final float SIZE = 0.8f;
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static Follower.Skin skin;
    /** Скільки разів намальовано й скільки кроків ступлено: для перевірки. */
    static int drawn, taps;

    private static final class Body {
        final Prowl prowl = new Prowl();
        /** Як намальовано востаннє й відносно чого: звідси лікті й коліна знають, де камінь. */
        Follower drawn;
        double[] from;
        Prowl.Ground ground;
        int age = -1;
        /** Скільки тіків летить і скільки має летіти; екран відстає від сервера на {@link #LAG}. */
        int flown = -1, all;
        /** Чи вже стояв на чомусь після останнього стрибка. */
        boolean hung = true;
        float level, lastLevel, roll, lastRoll, smile, lastSmile, gape, lastGape, cover, lastCover, strike, lastStrike;
        Vec3d look = Vec3d.ZERO, lastLook = Vec3d.ZERO;
        long seen;
    }

    FollowerRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, 0);
    }

    static void clear() {
        BODIES.clear();
    }

    private static Vec3d eyes(Stalker e, float delta) {
        LivingEntity p = e.prey();
        if (p == null) return e.getPos().add(Vec3d.fromPolar(0, e.getYaw()).multiply(6)).add(0, 1.6, 0);
        if (p == MinecraftClient.getInstance().player && MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) return p.getClientCameraPosVec(delta);
        return p.getLerpedPos(delta).add(0, p.getStandingEyeHeight(), 0);
    }

    /** На стільки тіків намальоване місце відстає від справжнього. */
    private static final int LAG = 2;

    private static void tick(Stalker e, Body b) {
        World w = e.getWorld();
        Vec3d eye = eyes(e, 1), at = e.getPos();
        Direction n = e.normal();
        int posture = e.posture();
        if (posture == Stalker.LEAP && (b.flown < 0 || b.flown >= b.all && b.hung)) {
            b.flown = 0;
            b.all = Math.max(1, e.air());
        }
        b.hung = posture != Stalker.LEAP;
        if (b.flown >= 0 && ++b.flown > b.all + LAG) b.flown = -1;
        if (b.flown >= 0) posture = Stalker.LEAP; // сервер уже приземлився, а на екрані ще летить
        b.prowl.hop = b.flown < 0 ? -1 : MathHelper.clamp((b.flown - LAG) / (float) b.all, 0, 1);
        b.prowl.coils = posture == Stalker.COIL;
        if (posture == Stalker.COIL) posture = Stalker.CRAWL;
        double[] c = {at.x, at.y + 0.5, at.z};
        if (posture == Stalker.PEEK && !e.out()) { // сховався: відсунувся від краю
            c[0] -= 0.3 * e.toward().getOffsetX();
            c[1] -= 0.3 * e.toward().getOffsetY();
            c[2] -= 0.3 * e.toward().getOffsetZ();
        }
        org.joml.Vector3f tilt = e.tilt();
        float[] up = posture != Stalker.LEAP && posture != Stalker.PEEK && tilt.lengthSquared() > 0.1f ? new float[]{tilt.x, tilt.y, tilt.z} : new float[]{n.getOffsetX(), n.getOffsetY(), n.getOffsetZ()}, look;
        if (posture == Stalker.PEEK) look = new float[]{e.toward().getOffsetX(), e.toward().getOffsetY(), e.toward().getOffsetZ()};
        else if (posture == Stalker.SIT && e.toward().getAxis() != Direction.Axis.Y) look = new float[]{(float) (eye.x - at.x) * 0.1f + e.toward().getOffsetX(), 0, (float) (eye.z - at.z) * 0.1f + e.toward().getOffsetZ()};
        else look = new float[]{(float) (eye.x - at.x), (float) (eye.y - at.y), (float) (eye.z - at.z)};
        Prowl.Ground ground = (x, y, z, dx, dy, dz) -> {
            BlockHitResult hit = w.raycast(new RaycastContext(new Vec3d(x, y, z), new Vec3d(x + dx, y + dy, z + dz), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e));
            if (hit.getType() == HitResult.Type.MISS || hit.isInsideBlock()) return null;
            Vec3d p = hit.getPos();
            Direction s = hit.getSide();
            return new double[]{p.x, p.y, p.z, s.getOffsetX(), s.getOffsetY(), s.getOffsetZ()};
        };
        b.ground = ground;
        b.prowl.fit(ground, b.drawn, b.from, SIZE);
        b.prowl.tick(ground, c, up, look, posture, e.out() ? 1 : 0);
        for (Prowl.Limb l : b.prowl.limbs) if (l.tapped && !e.isSilent()) { // долоня по каменю
            taps++;
            BlockPos on = BlockPos.ofFloored(l.at[0] - l.n[0] * 0.2, l.at[1] - l.n[1] * 0.2, l.at[2] - l.n[2] * 0.2);
            boolean fast = b.prowl.speed > 0.2f;
            w.playSound(l.at[0], l.at[1], l.at[2], w.getBlockState(on).getSoundGroup().getStepSound(), SoundCategory.HOSTILE, fast ? 0.34f : 0.13f, 1.35f + 0.2f * w.random.nextFloat(), false);
        }
        b.lastLook = b.look;
        b.look = b.age < 0 ? eye : b.look.lerp(eye, 0.45);
        b.lastLevel = b.level;
        // На стелі спершу висить як є, а тоді голова поволі провертається
        b.level = n == Direction.UP ? 1 : MathHelper.clamp(b.level + (b.prowl.speed < 0.02f ? 0.012f : -0.06f), n == Direction.DOWN ? 0 : 0.55f, 1);
        b.lastRoll = b.roll;
        b.roll += (e.roll() - b.roll) * 0.05f;
        b.lastSmile = b.smile;
        b.smile += (e.smile() - b.smile) * 0.05f;
        b.lastGape = b.gape;
        b.gape += ((e.deathTime > 0 ? 1 : e.gape()) - b.gape) * 0.2f;
        b.lastCover = b.cover;
        b.cover = MathHelper.clamp(b.cover + (e.state() == Stalker.COVERS ? 0.09f : -0.2f), 0, 1);
        b.lastStrike = b.strike;
        b.strike += ((e.windup() > 0 ? e.windup() < 4 ? 1 : -0.25f : 0) - b.strike) * 0.45f;
    }

    @Override
    public void render(Stalker e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Body b = BODIES.computeIfAbsent(e.getId(), k -> new Body());
        long now = e.getWorld().getTime();
        if (BODIES.size() > 6) BODIES.values().removeIf(o -> now - o.seen > 200);
        b.seen = now;
        if (b.age < 0 || e.age - b.age > 12) b.age = e.age - 1;
        while (b.age < e.age) {
            tick(e, b);
            b.age++;
        }
        float time = e.age + delta, gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        Vec3d o = e.getLerpedPos(delta), eye = b.lastLook.lerp(b.look, delta);
        Follower f = new Follower(time);
        f.seed = e.getId() % 90;
        b.prowl.pose(f, delta, new double[]{o.x, o.y, o.z}, SIZE);
        f.eye = new float[]{(float) (eye.x - o.x) / SIZE, (float) (eye.y - o.y) / SIZE, (float) (eye.z - o.z) / SIZE};
        if (e.posture() == Stalker.LEAN) {
            float[] l = Prowl.left(f.up, f.fwd);
            f.side = l[0] * e.toward().getOffsetX() + l[2] * e.toward().getOffsetZ() >= 0 ? 1 : -1;
        }
        f.level = MathHelper.lerp(delta, b.lastLevel, b.level);
        f.roll = MathHelper.lerp(delta, b.lastRoll, b.roll);
        f.smile = MathHelper.lerp(delta, b.lastSmile, b.smile);
        f.gape = MathHelper.clamp(MathHelper.lerp(delta, b.lastGape, b.gape), 0, 1);
        f.cover = MathHelper.lerp(delta, b.lastCover, b.cover);
        f.strike = MathHelper.clamp(MathHelper.lerp(delta, b.lastStrike, b.strike), 0, 1);
        f.fury = e.state() == Stalker.CAUGHT ? 0.35f : e.hurtTime > 0 ? 0.8f : 0;
        f.wears = e.wears() && e.prey() instanceof AbstractClientPlayerEntity;
        f.stone = b.ground;
        f.stoneAt = new double[]{o.x, o.y, o.z};
        f.stoneSize = SIZE;
        BOXES.clear();
        DROPS.clear();
        f.draw(BOXES, DROPS);
        b.drawn = f;
        b.from = new double[]{o.x, o.y, o.z};
        drawn++;
        m.push();
        m.scale(SIZE * (1 + 0.5f * gone), SIZE * (1 - gone * gone), SIZE * (1 + 0.5f * gone));
        if (skin != null) skin.smile = f.smile;
        Coat coat = Coat.of("follower", Hide.STALK, () -> skin = new Follower.Skin(), e.getWorld().getTime());
        int overlay = LivingEntityRenderer.getOverlay(e, 0);
        coat.boxes(BOXES, m, buffers, light, overlay, 0.75f);
        if (f.wears) mask((AbstractClientPlayerEntity) e.prey(), f, m, buffers, light, overlay);
        m.pop();
    }

    /** Твоє власне обличчя, натягнуте на чуже. */
    private static void mask(AbstractClientPlayerEntity p, Follower f, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay) {
        VertexConsumer out = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(p.getSkinTextures().texture()));
        Matrix4f at = m.peek().getPositionMatrix();
        for (int layer = 0; layer < 2; layer++) {
            float u0 = (layer == 0 ? 8 : 40) / 64f, u1 = u0 + 8 / 64f, z = 2.05f + 0.12f * layer;
            quad(out, at, f.face, -7.5f, 6, 7.5f, 19.6f, z, u0, u1, 8 / 64f, 13.5f / 64f, light, overlay);
            quad(out, at, f.jaw, -7.5f, -5.6f, 7.5f, 0, z, u0, u1, 13.5f / 64f, 16 / 64f, light, overlay);
        }
    }

    private static void quad(VertexConsumer out, Matrix4f at, float[] m, float x0, float y0, float x1, float y1, float z, float u0, float u1, float v0, float v1, int light, int overlay) {
        float[][] p = {{x0, y1, u0, v0}, {x0, y0, u0, v1}, {x1, y0, u1, v1}, {x1, y1, u1, v0}};
        for (float[] q : p) {
            float[] w = Brush.at(m, q[0] / 16, q[1] / 16, z / 16);
            out.vertex(at, w[0], w[1], w[2]).color(-1).texture(q[2], q[3]).overlay(overlay).light(light).normal(0, 1, 0);
        }
    }
}
