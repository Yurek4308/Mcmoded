package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSteed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Життя скакуна на екрані: хода з його справжньої швидкості, грива з власною вагою, сліди копит і бризки. */
final class SteedLife {
    private static final Map<Integer, SteedLife> ALL = new HashMap<>();
    private static final List<Print> PRINTS = new ArrayList<>();

    /** Слід копита: калюжка на будь-якій поверхні. */
    private static final class Print {
        final Vec3d at;
        final Quaternionf tilt;
        final float size;
        final int color;
        final boolean wet;
        int age;

        Print(Vec3d at, Quaternionf tilt, float size, int color, boolean wet) {
            this.wet = wet;
            this.at = at;
            this.tilt = tilt;
            this.size = size;
            this.color = color;
        }
    }

    private static final int LASTS = 16;

    private Steed.Pose last = new Steed.Pose(), now = new Steed.Pose();
    final Strands mane = Steed.mane(), tail = Steed.tail();
    private final boolean[] down = {true, true, true, true};
    private float fall, melt, lastMelt, rush, lastRush, yaw;
    private int births = -1;
    /** Скільки разів копита торкнулись землі й найбільша ширина гриви: для перевірки в грі. */
    static int steps;

    static SteedLife of(int id) {
        return ALL.computeIfAbsent(id, k -> new SteedLife());
    }

    static void clear() {
        ALL.clear();
        PRINTS.clear();
    }

    static void tick(ClientWorld world) {
        PRINTS.removeIf(p -> ++p.age > LASTS);
        ALL.keySet().removeIf(id -> !(world.getEntityById(id) instanceof ShadowSteed));
        for (Entity e : world.getEntities()) if (e instanceof ShadowSteed s) of(s.getId()).tick(world, s);
    }

    private static float ease(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private void tick(ClientWorld world, ShadowSteed e) {
        Steed.Pose p = now, old = last;
        last = p;
        now = p = copy(p, old);
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d moved = new Vec3d(e.getX() - e.prevX, e.getY() - e.prevY, e.getZ() - e.prevZ);
        if (moved.lengthSquared() > 9) moved = Vec3d.ZERO; // крок крізь тінь - не чвал
        boolean wall = e.wall() != null, footed = e.footed();
        float speed = (float) (wall ? moved.length() : moved.horizontalLength()), was = p.speed;
        p.time = e.age;
        p.stage = ShadowData.stage(e.level());
        p.far = (float) Math.sqrt(e.squaredDistanceTo(mc.gameRenderer.getCamera().getPos()));
        p.near = p.far < 16;
        p.speed = ease(p.speed, speed, speed > p.speed ? 0.42f : 0.3f);
        p.phase += p.speed / (Steed.stride(p.speed) * ShadowSteed.SIZE);
        p.air = ease(p.air, footed ? 0 : 1, footed ? 0.55f : 0.42f);
        p.rise = ease(p.rise, MathHelper.clamp((float) moved.y * 2.3f, -1, 1), 0.36f);
        if (!footed) fall = (float) Math.min(fall, moved.y);
        else {
            if (fall < -0.24f) land(world, e, Math.min(1, -fall * 1.1f));
            fall = 0;
        }
        p.land = p.land < 0.02f ? 0 : p.land * 0.76f;
        if (footed && was > 0.42f && speed < was - 0.16f) p.brake = Math.min(1, p.brake + 0.6f);
        p.brake = p.brake < 0.02f ? 0 : p.brake * 0.84f;
        boolean born = e.grown(0) < 1;
        p.rear = ease(p.rear, e.rears() ? 1 : born ? 0.62f : 0, e.rears() ? 0.3f : 0.2f);
        if (p.rear < 0.01f) p.rear = 0;
        float charge = mc.player != null && mc.player.getVehicle() == e ? mc.player.getMountJumpStrength() : 0;
        p.crouch = ease(p.crouch, footed ? charge : 0, 0.4f);
        float turned = MathHelper.wrapDegrees(e.getYaw() - yaw);
        yaw = e.getYaw();
        p.lean = ease(p.lean, MathHelper.clamp(-turned * 0.05f * Math.min(1, p.speed * 2), -0.45f, 0.45f), 0.25f);
        float look = 0, nod = 0;
        if (e.getFirstPassenger() instanceof LivingEntity r && !wall) {
            look = MathHelper.clamp(-MathHelper.wrapDegrees(r.getHeadYaw() - e.getYaw()), -55, 55) * MathHelper.RADIANS_PER_DEGREE * 0.6f;
            nod = MathHelper.clamp(r.getPitch(), -25, 40) * MathHelper.RADIANS_PER_DEGREE * 0.35f;
        }
        p.yaw = ease(p.yaw, look, 0.16f);
        p.nod = ease(p.nod, nod, 0.14f);
        lastRush = rush;
        rush = ease(rush, e.charges() ? 1 : 0, 0.3f);
        lastMelt = melt;
        melt = e.melting() ? Math.min(1, melt + 1f / ShadowSteed.MELT) : 0;

        Steed s = new Steed(p);
        Quaternionf turn = turn(e, 1);
        Vec3d at = e.getPos().add(e.shift(1));
        Strands.Frame frame = v -> {
            Vector3f q = turn.transform(new Vector3f(v[0], v[1], v[2]).mul(ShadowSteed.SIZE));
            return new double[]{at.x + q.x, at.y + q.y, at.z + q.z};
        };
        mane.tick(s.maneRest(), frame, p.time, p.speed);
        tail.tick(s.tailRest(), frame, p.time, p.speed);
        for (int i = 0; i < 4; i++) {
            if (s.down[i] && !down[i] && footed && !e.melting()) step(world, e, frame.at(s.hooves[i]), i, p);
            down[i] = s.down[i];
        }
        if (p.speed > 0.45f && world.random.nextInt(2) == 0) {
            double[] q = frame.at(new float[]{(world.random.nextFloat() - 0.5f) * 0.5f, 0.5f + world.random.nextFloat() * 0.8f, -0.8f});
            world.addParticle(ModParticles.WISP, q[0], q[1], q[2], -moved.x * 0.1, 0.01, -moved.z * 0.1);
        }
    }

    private static Steed.Pose copy(Steed.Pose a, Steed.Pose to) {
        return between(a, a, 0, to);
    }

    private static Steed.Pose between(Steed.Pose a, Steed.Pose b, float d, Steed.Pose to) {
        to.time = ease(a.time, b.time, d);
        to.phase = ease(a.phase, b.phase, d);
        to.speed = ease(a.speed, b.speed, d);
        to.air = ease(a.air, b.air, d);
        to.rise = ease(a.rise, b.rise, d);
        to.rear = ease(a.rear, b.rear, d);
        to.crouch = ease(a.crouch, b.crouch, d);
        to.lean = ease(a.lean, b.lean, d);
        to.land = ease(a.land, b.land, d);
        to.brake = ease(a.brake, b.brake, d);
        to.yaw = ease(a.yaw, b.yaw, d);
        to.nod = ease(a.nod, b.nod, d);
        to.stage = b.stage;
        to.near = b.near;
        to.far = b.far;
        return to;
    }

    Steed.Pose pose(float delta) {
        return between(last, now, delta, new Steed.Pose());
    }

    /** Навальний ривок: 0..1. */
    float rush(float delta) {
        return ease(lastRush, rush, delta);
    }

    float melt(float delta) {
        return ease(lastMelt, melt, delta);
    }

    /** Повний поворот скакуна: спершу за курсом, потім разом із поверхнею. */
    static Quaternionf turn(ShadowSteed e, float delta) {
        return e.tilt(delta).rotateY(-MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw()) * MathHelper.RADIANS_PER_DEGREE);
    }

    private static int color(Steed.Pose p) {
        return p.stage == 1 ? RebelRenderer.RED : p.stage == 2 ? WeaponRenderer.COLORS[2] : Liquid.VIOLET;
    }

    private void step(ClientWorld w, ShadowSteed e, double[] at, int leg, Steed.Pose p) {
        steps++;
        boolean run = p.speed > 0.36f, wet = e.onFluid();
        Vec3d where = new Vec3d(at[0], at[1], at[2]);
        if (PRINTS.size() < 200) PRINTS.add(new Print(where, new Quaternionf(e.tilt(1)), run ? 0.36f : 0.25f, color(p), wet));
        if (wet) {
            boolean lava = e.isInLava() || !w.getFluidState(BlockPos.ofFloored(at[0], at[1] - 0.4, at[2])).isIn(net.minecraft.registry.tag.FluidTags.WATER);
            for (int i = 0; i < (run ? 7 : 3); i++) w.addParticle(lava ? ParticleTypes.LAVA : ParticleTypes.SPLASH, at[0] + (w.random.nextFloat() - 0.5) * 0.35, at[1] + 0.08, at[2] + (w.random.nextFloat() - 0.5) * 0.35, 0, 0.12, 0);
        } else if (run) w.addParticle(ModParticles.DROP, at[0], at[1] + 0.05, at[2], (w.random.nextFloat() - 0.5) * 0.1, 0.1, (w.random.nextFloat() - 0.5) * 0.1);
        SoundEvent sound = wet ? SoundEvents.ENTITY_SKELETON_HORSE_STEP_WATER : run ? SoundEvents.ENTITY_HORSE_GALLOP : SoundEvents.ENTITY_HORSE_STEP;
        // На чвалі звучить лише кожна друга нога: вухо все одно чує цокіт чотирьох
        if (!run || leg % 2 == 0) {
            w.playSound(at[0], at[1], at[2], sound, SoundCategory.PLAYERS, run ? 0.28f : 0.2f, 0.72f + w.random.nextFloat() * 0.12f, false);
            w.playSound(at[0], at[1], at[2], ModSounds.SPLAT, SoundCategory.PLAYERS, run ? 0.1f : 0.05f, 1.5f + w.random.nextFloat() * 0.3f, false);
        }
    }

    private void land(ClientWorld w, ShadowSteed e, float force) {
        now.land = Math.max(now.land, force);
        ShadowFx.puddle(e.getPos(), 1 + 0.9f * force, 22, now.stage);
        for (int i = 0; i < 6 + 10 * force; i++) w.addParticle(e.onFluid() ? ParticleTypes.SPLASH : ModParticles.DROP, e.getX() + (w.random.nextFloat() - 0.5) * 1.2, e.getY() + 0.1, e.getZ() + (w.random.nextFloat() - 0.5) * 1.6, (w.random.nextFloat() - 0.5) * 0.25, 0.16, (w.random.nextFloat() - 0.5) * 0.25);
        w.playSound(e.getX(), e.getY(), e.getZ(), SoundEvents.ENTITY_HORSE_LAND, SoundCategory.PLAYERS, 0.35f + 0.3f * force, 0.7f, false);
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p != null && p.getVehicle() == e) ShadowFx.kick(0, 1.2f + 2.4f * force);
    }

    static void prints(ClientWorld w, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float time, float delta) {
        for (Print p : PRINTS) {
            float t = (p.age + delta) / LASTS, grow = 1 - (1 - Math.min(1, t * 2.4f)) * (1 - Math.min(1, t * 2.4f)), fade = 1 - t * t;
            int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(p.at.x, p.at.y + 0.3, p.at.z));
            m.push();
            m.translate(p.at.x - cam.x, p.at.y - cam.y, p.at.z - cam.z);
            m.multiply(p.tilt);
            Liquid.draw(m, buffers, light, time, 0.9f * fade, p.color, 1, q -> {
                q.puddle(0, 0.02f, 0, p.size * (0.35f + 0.65f * grow) * (0.55f + 0.45f * fade), 0.92f * fade);
                if (p.wet) q.sheet(2, 16, 3, 0.3f, 0.03f, (s, a, o) -> { // хвилька, що розбігається водою
                    float w1 = a * MathHelper.TAU, r = p.size * (0.5f + 1.1f * grow) + s * 0.09f;
                    o.set(MathHelper.cos(w1) * r, 0.02f + 0.05f * fade * MathHelper.sin(s * MathHelper.PI), MathHelper.sin(w1) * r);
                }, (s, a) -> 0.4f * fade * fade * MathHelper.sin(s * MathHelper.PI));
            });
            m.pop();
        }
    }

    /** Ланцюжки гриви в просторі самого скакуна; корені - рівно на тілі цього кадру. */
    float[][][] local(Strands g, float[][][] rest, ShadowSteed e, float delta) {
        Quaternionf back = turn(e, delta).conjugate();
        Vec3d at = e.getLerpedPos(delta).add(e.shift(delta));
        float[][][] r = new float[g.count][g.nodes][];
        double[] t = new double[3];
        Vector3f v = new Vector3f();
        for (int i = 0; i < g.count; i++) for (int j = 0; j < g.nodes; j++) {
            g.at(i, j, delta, t);
            back.transform(v.set((float) (t[0] - at.x), (float) (t[1] - at.y), (float) (t[2] - at.z))).div(ShadowSteed.SIZE);
            r[i][j] = new float[]{v.x, v.y, v.z};
            if (j == 0) continue;
            float hold = 1 - j / (g.nodes - 1f);
            for (int k = 0; k < 3; k++) r[i][j][k] += (rest[i][0][k] - r[i][0][k]) * hold;
        }
        for (int i = 0; i < g.count; i++) r[i][0] = rest[i][0];
        return r;
    }

    static int color(int stage) {
        return stage == 1 ? RebelRenderer.RED : stage == 2 ? WeaponRenderer.COLORS[2] : Liquid.VIOLET;
    }
}
