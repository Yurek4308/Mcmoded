package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssLand;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;

import java.util.ArrayList;
import java.util.List;

/**
 * Дрібна й далека живність, яку рахує сам клієнт: нічниці біля світла, вужі, що дугою виринають із моря, журавлиний ключ у небі
 * й капляки - краплі з очима, які ховаються в землю. Вужі й ключ залежать лише від часу світу, тож усі бачать їх однаково.
 */
public final class Wild {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();

    private Wild() {
    }

    static void clear() {
        SWARMS.clear();
        BLOTS.clear();
        still = 0;
        danger = false;
    }

    // ---- Нічниці ----

    private static final class Swarm {
        final Vec3d at;
        final int seed, count;
        float there;
        boolean gone;

        Swarm(Vec3d at, int seed) {
            this.at = at;
            this.seed = seed;
            count = 3 + seed % 3;
        }
    }

    private static final List<Swarm> SWARMS = new ArrayList<>();
    /** Скільки тіків гравець стоїть нерухомо: нічниці злітаються на того, хто не ворушиться. */
    private static float still, lastStill;

    /** Поруч полюють: нічниці розлітаються, а вона не стає перед очима. */
    static boolean danger;

    public static int moths() {
        int n = 0;
        for (Swarm s : SWARMS) n += s.count;
        return n;
    }

    private static void seek(ClientWorld w, Vec3d me) {
        for (Swarm s : SWARMS) if (s.at.squaredDistanceTo(me) > 34 * 34 || !lit(w.getBlockState(BlockPos.ofFloored(s.at)))) s.gone = true;
        BlockPos mid = BlockPos.ofFloored(me);
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int i = 0; i < 260 && SWARMS.size() < 7; i++) {
            at.set(mid.getX() + w.random.nextInt(41) - 20, mid.getY() + w.random.nextInt(15) - 5, mid.getZ() + w.random.nextInt(41) - 20);
            // Навмання: за кілька секунд знайде все, що світить поруч, і нічого не коштує
            for (int y = 0; y < 3; y++) {
                if (!lit(w.getBlockState(at.move(0, 1, 0)))) continue;
                Vec3d c = Vec3d.ofCenter(at);
                boolean close = false;
                for (Swarm s : SWARMS) close |= s.at.squaredDistanceTo(c) < 36;
                if (!close) SWARMS.add(new Swarm(c, Math.abs(at.hashCode()) % 997));
                break;
            }
        }
    }

    private static boolean lit(BlockState s) {
        return s.isOf(AbyssBlocks.BLOOM) || s.isOf(AbyssBlocks.LAMP) || s.isOf(AbyssBlocks.FIRST_LAMP);
    }

    private static void moths(Vec3d me, float yaw, float time, float delta, ClientWorld w, MatrixStack m, VertexConsumerProvider buffers) {
        if (SWARMS.isEmpty() || !Options.moths()) return;
        BOXES.clear();
        Moth pen = new Moth(BOXES);
        float calm = MathHelper.clamp((MathHelper.lerp(delta, lastStill, still) - 60) / 60, 0, 1);
        calm = calm * calm * (3 - 2 * calm);
        int perch = 0;
        double wide = MinecraftClient.getInstance().options.getPerspective().isFirstPerson() ? 2.3 : 1.2;
        for (Swarm s : SWARMS) {
            float near = (float) Math.max(0, 1 - s.at.distanceTo(me) / 9) > 0 ? calm : 0;
            for (int i = 0; i < s.count; i++) {
                float a = s.seed + i * 2.1f, size = (0.42f + 0.22f * Hide.hash(i, s.seed, 1)) * s.there;
                Vec3d p = fly(s, a, i, time), q = fly(s, a, i, time + 1.2f);
                float land = 0;
                if (near > 0) { // сідають на плечі, голову й кружляють довкола
                    int n = perch++;
                    float side = n % 2 == 0 ? 0.32f : -0.32f, turn = -yaw * MathHelper.RADIANS_PER_DEGREE;
                    Vec3d spot = n < 3 && wide > 2 ? me.add(1.7 * Math.cos(time * 0.03 + n * 2), 2.1 + 0.3 * Math.sin(time * 0.05 + n), 1.7 * Math.sin(time * 0.03 + n * 2)) : n == 0 ? me.add(0, 1.88, 0) : n < 3 ? me.add(side * MathHelper.cos(turn), 1.46, -side * MathHelper.sin(turn)) : me.add(wide * Math.cos(time * 0.05 + n), 1.3 + 0.4 * Math.sin(time * 0.07 + n * 2), wide * Math.sin(time * 0.05 + n));
                    p = p.lerp(spot, near);
                    q = q.lerp(spot.add(n < 3 ? new Vec3d(Math.sin(turn + n), 0, Math.cos(turn + n)).multiply(0.1) : new Vec3d(-Math.sin(time * 0.05 + n), 0, Math.cos(time * 0.05 + n)).multiply(0.1)), near);
                    if (n < 3) land = MathHelper.clamp((near - 0.9f) * 10, 0, 1);
                }
                Vec3d way = q.subtract(p);
                float beat = MathHelper.sin(time * 0.95f + a * 3), rest = 1.05f + 0.3f * MathHelper.sin(time * 0.06f + a);
                pen.one((float) (p.x - s.at.x), (float) (p.y - s.at.y), (float) (p.z - s.at.z), (float) Math.atan2(way.x, way.z), -0.35f * (1 - land), size, MathHelper.lerp(land, 0.25f + 0.85f * beat, rest));
            }
            m.push();
            m.translate(s.at.x, s.at.y, s.at.z);
            Coat.of("moth", Hide.FOX, Moth.Skin::new, 0).boxes(BOXES, m, buffers, WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(s.at)), OverlayTexture.DEFAULT_UV, 0.9f);
            m.pop();
            BOXES.clear();
        }
    }

    private static Vec3d fly(Swarm s, float a, int i, float t) {
        float r = 0.75f + 0.55f * MathHelper.sin(t * 0.031f + a * 5), w = t * (0.045f + 0.012f * i) * (i % 2 == 0 ? 1 : -1) + a * 7;
        return s.at.add(r * MathHelper.cos(w) + 0.16f * MathHelper.sin(t * 0.23f + a), 0.25f + 0.55f * MathHelper.sin(t * 0.052f + a * 3) + 0.12f * MathHelper.sin(t * 0.31f + a * 9), r * MathHelper.sin(w) + 0.16f * MathHelper.cos(t * 0.19f + a));
    }

    // ---- Вужі ----

    private static final int CELL = 150, EVERY = 1700, LASTS = 190;
    private static final float REACH = 25, HIGH = 19;

    /** Один стрибок: де, куди, коли почався. */
    private record Leap(double x, double z, float dir, double start) {
        /** Точка тіла за s блоків позаду голови; t - тіки від початку. */
        float[] at(float s, float t) {
            float w = (t * 0.62f - s) / (0.5f * (REACH + HIGH)), c = MathHelper.cos(dir), k = MathHelper.sin(dir);
            float along, up;
            if (w < 0) { // ще під водою: піднімається просто вгору
                along = -REACH;
                up = w * HIGH;
            } else if (w > MathHelper.PI) {
                along = REACH;
                up = -(w - MathHelper.PI) * HIGH;
            } else {
                along = -REACH * MathHelper.cos(w);
                up = HIGH * MathHelper.sin(w);
            }
            float sway = 0.8f * MathHelper.sin(s * 0.25f - t * 0.12f) * Math.min(1, Math.max(0, up) / 5);
            return new float[]{(float) x + c * along - k * sway, AbyssLand.SEA + 0.4f + up, (float) z + k * along + c * sway};
        }
    }

    private static Leap leap(int cx, int cz, long slot) {
        if (AbyssLand.FAR < Math.abs(cx * CELL) + CELL) return null;
        int seed = (int) slot;
        if (Hide.hash(cx + seed * 13, cz, 41) > 0.62f) return null;
        for (int i = 0; i < 5; i++) { // чисте море без островів і стежок
            float x = (cx + Hide.hash(cx * 3 + i, cz, seed)) * CELL, z = (cz + Hide.hash(cx, cz * 3 + i, seed + 7)) * CELL, dir = Hide.hash(cx + i, cz - i, seed + 3) * MathHelper.TAU;
            if (Math.hypot(x, z) < 62) continue;
            boolean clear = true;
            for (AbyssLand.Isle s : AbyssLand.near((int) x, (int) z, REACH + 12)) clear &= Math.hypot(x - s.x(), z - s.z()) > s.r() + REACH + 5 || s.top() - s.depth() > AbyssLand.SEA + HIGH + 8;
            if (clear) return new Leap(x, z, dir, slot * (double) EVERY + Hide.hash(cx, cz, seed + 9) * (EVERY - LASTS));
        }
        return null;
    }

    private static List<Leap> leaps(Vec3d me, double now) {
        List<Leap> list = new ArrayList<>();
        int cx = MathHelper.floor(me.x / CELL), cz = MathHelper.floor(me.z / CELL);
        long slot = (long) (now / EVERY);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Leap l = leap(cx + i, cz + j, slot);
            if (l != null && now >= l.start && now < l.start + LASTS && Math.hypot(l.x - me.x, l.z - me.z) < 130) list.add(l);
        }
        return list;
    }

    /** Коли й де наступний стрибок поруч: для перевірки в грі. Повертає {x, z, скільки тіків чекати}. */
    public static double[] next(Vec3d me, double now) {
        int cx = MathHelper.floor(me.x / CELL), cz = MathHelper.floor(me.z / CELL);
        double[] best = null;
        for (long slot = (long) (now / EVERY); slot < now / EVERY + 3; slot++) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Leap l = leap(cx + i, cz + j, slot);
            if (l != null && l.start > now && (best == null || l.start - now < best[2])) best = new double[]{l.x, l.z, l.start - now};
        }
        return best;
    }

    private static void splash(ClientWorld w, Leap l, float t) {
        float lead = 0.5f * (REACH + HIGH) * MathHelper.PI / 0.62f;
        boolean out = Math.abs(t - 1) < 1, in = Math.abs(t - lead) < 1;
        if (!out && !in) {
            boolean wet = t < 0.8f * lead ? t > 4 && t < Serpent.length() / 0.62f : t > lead && t < lead + Serpent.length() / 0.62f;
            if (!wet) return;
        }
        double k = out || t < 0.8f * lead ? -REACH : REACH, x = l.x + Math.cos(l.dir) * k, z = l.z + Math.sin(l.dir) * k;
        int n = out || in ? 60 : 5;
        for (int i = 0; i < n; i++) {
            double a = w.random.nextDouble() * Math.PI * 2, r = 1 + w.random.nextDouble() * 2.5;
            w.addParticle(ModParticles.DROP, x + Math.cos(a) * r, AbyssLand.SEA + 1.1, z + Math.sin(a) * r, Math.cos(a) * 0.16, (n > 5 ? 0.45 : 0.2) * w.random.nextDouble(), Math.sin(a) * 0.16);
        }
        if (out) w.playSound(x, AbyssLand.SEA + 2, z, ModSounds.SERPENT, SoundCategory.AMBIENT, 6, 0.9f + 0.2f * Hide.hash((int) l.x, (int) l.z, 2), false);
        if (in) w.playSound(x, AbyssLand.SEA + 2, z, ModSounds.SPLAT, SoundCategory.AMBIENT, 4, 0.5f, false);
    }

    // ---- Ключ ----

    private static void flock(float time, Vec3d cam, MatrixStack m, VertexConsumerProvider buffers) {
        for (int f = 0; f < 2; f++) {
            float wide = f == 0 ? 118 : 172, w = (time * 0.32f / wide) * (f == 0 ? 1 : -1) + f * 2, high = f == 0 ? 112 : 134;
            double x = Math.cos(w) * wide, z = Math.sin(w) * wide * 0.8;
            if (Math.hypot(x - cam.x, z - cam.z) > 190) continue;
            for (int i = 0; i < 7; i++) {
                int row = (i + 1) / 2, side = i % 2 == 0 ? 1 : -1;
                float lag = row * 3.4f / wide * (f == 0 ? 1 : -1), a = w - lag, r = wide + side * row * 2.6f, by = 0.6f * MathHelper.sin(time * 0.03f + i);
                double bx = Math.cos(a) * r, bz = Math.sin(a) * r * 0.8, nx = Math.cos(a + 0.01 * (f == 0 ? 1 : -1)) * r - bx, nz = Math.sin(a + 0.01 * (f == 0 ? 1 : -1)) * r * 0.8 - bz;
                BOXES.clear();
                DROPS.clear();
                Crane c = new Crane(time + i * 20);
                c.fly = 1;
                c.seed = i;
                float glide = MathHelper.clamp(MathHelper.sin(time * 0.012f + i * 0.4f) * 3, 0, 1);
                c.flap = MathHelper.lerp(glide, time * 0.24f + i * 0.7f, 0.35f);
                c.draw(BOXES, DROPS);
                m.push();
                m.translate(bx, high + by, bz);
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(nx, nz)));
                m.scale(1.3f, 1.3f, 1.3f);
                Coat.of("rhyme_crane", Hide.CRANE, Crane.Skin::new, MinecraftClient.getInstance().world.getTime() / 2 * 2).boxes(BOXES, m, buffers, LightmapTextureManager.pack(9, 0), OverlayTexture.DEFAULT_UV, 1);
                m.pop();
            }
        }
    }

    // ---- Капляки ----

    private static final int MOST = 6;

    private static final class Blot {
        Vec3d at, from, to;
        float yaw, there, last;
        int time, wait;
        boolean hiding;
        final float size;

        Blot(Vec3d at, float size) {
            this.at = from = to = at;
            this.size = size;
        }
    }

    private static final List<Blot> BLOTS = new ArrayList<>();

    public static int blots() {
        return BLOTS.size();
    }

    private static Vec3d ground(ClientWorld w, double x, double y, double z) {
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int k = 3; k >= -5; k--) {
            at.set(MathHelper.floor(x), MathHelper.floor(y) + k, MathHelper.floor(z));
            if (!w.getBlockState(at).isSolidBlock(w, at)) continue;
            BlockPos up = at.up();
            return w.getBlockState(up).getCollisionShape(w, up).isEmpty() && w.getFluidState(up).isEmpty() ? new Vec3d(x, at.getY() + 1, z) : null;
        }
        return null;
    }

    private static void blots(ClientWorld w, Vec3d me) {
        BLOTS.removeIf(b -> b.at.squaredDistanceTo(me) > 34 * 34 || b.hiding && b.there <= 0);
        if (BLOTS.size() < MOST && w.random.nextInt(24) == 0) {
            double a = w.random.nextDouble() * Math.PI * 2, r = 8 + w.random.nextDouble() * 15;
            Vec3d at = ground(w, me.x + Math.cos(a) * r, me.y, me.z + Math.sin(a) * r);
            if (at != null) BLOTS.add(new Blot(at, 0.13f + 0.12f * w.random.nextFloat()));
        }
        for (Blot b : BLOTS) {
            b.last = b.there;
            b.there = MathHelper.clamp(b.there + (b.hiding ? -0.09f : 0.06f), 0, 1);
            double far = b.at.distanceTo(me);
            if (!b.hiding && far < 2.6) { // пірнає в землю; виринає вже інша й деінде
                b.hiding = true;
                w.playSound(b.at.x, b.at.y, b.at.z, ModSounds.SPLAT, SoundCategory.AMBIENT, 0.25f, 1.9f, false);
                for (int i = 0; i < 5; i++) w.addParticle(ModParticles.DROP, b.at.x, b.at.y + 0.1, b.at.z, (w.random.nextDouble() - 0.5) * 0.12, 0.12, (w.random.nextDouble() - 0.5) * 0.12);
            }
            if (b.time > 0) {
                b.time--;
                float t = 1 - b.time / 7f;
                b.at = b.from.lerp(b.to, t).add(0, 1.5 * t * (1 - t), 0);
                continue;
            }
            if (--b.wait > 0 || b.hiding) continue;
            b.wait = 5 + w.random.nextInt(b.wait < -1 ? 60 : 34);
            // Тягнуться одна до одної й роздивляються гостя, але близько не підходять
            double a = far < 9 && w.random.nextInt(3) == 0 ? Math.atan2(me.z - b.at.z, me.x - b.at.x) + (far < 5 ? Math.PI : 0) : w.random.nextDouble() * Math.PI * 2;
            Vec3d to = ground(w, b.at.x + Math.cos(a) * 0.8, b.at.y + 0.2, b.at.z + Math.sin(a) * 0.8);
            if (to == null || Math.abs(to.y - b.at.y) > 1.1) continue;
            b.from = b.at;
            b.to = to;
            b.time = 7;
            b.yaw = (float) Math.atan2(to.x - b.at.x, to.z - b.at.z);
        }
    }

    private static void blots(ClientWorld w, float time, float delta, MatrixStack m, VertexConsumerProvider buffers) {
        for (Blot b : BLOTS) {
            float there = MathHelper.lerp(delta, b.last, b.there);
            if (there <= 0.02f) continue;
            float t = b.time > 0 ? 1 - (b.time - delta) / 7f : 1, hop = b.time > 0 ? MathHelper.sin(t * MathHelper.PI) : 0;
            Vec3d at = b.time > 0 ? b.from.lerp(b.to, Math.min(1, t)).add(0, 1.5 * t * (1 - t), 0) : b.at;
            float tall = (1 + 0.35f * hop + 0.07f * MathHelper.sin(time * 0.14f + b.size * 90)) * there, wide = (1 - 0.14f * hop) * (0.6f + 0.4f * there), r = b.size;
            int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(at.x, at.y + 0.5, at.z));
            m.push();
            m.translate(at.x, at.y, at.z);
            Liquid.draw(m, buffers, light, time + b.size * 100, 0.5f, Liquid.VIOLET, 1, q -> q.puddle(0, 0.015f, 0, r * 1.5f, 0.8f));
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(b.yaw));
            m.scale(wide, tall, wide);
            Liquid.draw(m, buffers, light, time + b.size * 100, 0.7f, Liquid.VIOLET, 1, q -> q.orb(0, r * 0.95f, 0, r, 1));
            if (time % (70 + b.size * 300) > 5) { // очі: дві світні краплі, іноді кліпають
                DROPS.clear();
                for (int side = -1; side <= 1; side += 2) eye(side * r * 0.42f, r * 1.2f, r * 0.86f, r * 0.24f);
                Coat.of("fish", Hide.WHALE, WhaleSkin::new, 0).drops(DROPS, m, buffers, light);
            }
            m.pop();
        }
    }

    private static void eye(float x, float y, float z, float size) {
        int i = Brush.Drops.SIZE * DROPS.count++;
        float[] v = DROPS.v;
        v[i] = x;
        v[i + 1] = y;
        v[i + 2] = z;
        v[i + 3] = v[i + 4] = v[i + 5] = 0;
        v[i + 6] = size;
        v[i + 7] = 1;
    }

    // ---- Усе разом ----

    static void tick(MinecraftClient client) {
        if (!AbyssSea.here(client.world) || client.player == null || Depth.here()) {
            clear();
            return;
        }
        ClientWorld w = client.world;
        Vec3d me = client.player.getPos();
        lastStill = still;
        boolean quiet = client.player.getVelocity().horizontalLengthSquared() < 1e-4 && client.player.isOnGround() && client.player.hurtTime == 0 && !client.player.handSwinging && !danger;
        still = MathHelper.clamp(still + (quiet ? 1 : -9), 0, 200);
        if (w.getTime() % 8 == 0) danger = !w.getEntitiesByClass(net.minecraft.entity.Entity.class, client.player.getBoundingBox().expand(26), e -> e instanceof ua.shadowself.AbyssHound || e instanceof ua.shadowself.AbyssEel || e instanceof ua.shadowself.RiftShade).isEmpty();
        if (w.getTime() % 20 == 0) seek(w, me);
        SWARMS.removeIf(s -> {
            s.there = MathHelper.clamp(s.there + (s.gone ? -0.04f : 0.04f), 0, 1);
            return s.gone && s.there <= 0;
        });
        blots(w, me);
        double now = w.getTime();
        for (Leap l : leaps(me, now)) splash(w, l, (float) (now - l.start));
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!AbyssSea.here(ctx.world()) || ctx.matrixStack() == null || ctx.consumers() == null || mc.player == null || Depth.here()) return;
        MatrixStack m = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        float delta = ctx.tickCounter().getTickDelta(false), time = ctx.world().getTime() % 720000 + delta;
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        moths(mc.player.getLerpedPos(delta), mc.player.bodyYaw, time, delta, ctx.world(), m, ctx.consumers());
        blots(ctx.world(), time, delta, m, ctx.consumers());
        flock(time, cam, m, ctx.consumers());
        m.pop();
        double now = ctx.world().getTime() + delta;
        for (Leap l : leaps(cam, now)) {
            float t = (float) (now - l.start);
            BOXES.clear();
            DROPS.clear();
            // Координати - від місця стрибка: далеко від нуля світу дрібним числам бракує точності
            Leap near = new Leap(0, 0, l.dir, l.start);
            Serpent s = new Serpent(k -> near.at(k, t), time);
            s.gape = MathHelper.clamp(MathHelper.sin(t * 0.05f) * 1.4f, 0, 1);
            s.draw(BOXES, DROPS);
            m.push();
            m.translate(l.x - cam.x, -cam.y, l.z - cam.z);
            Coat.of("serpent", Hide.SERPENT, Serpent.Skin::new, ctx.world().getTime()).boxes(BOXES, m, ctx.consumers(), LightmapTextureManager.pack(8, 0), OverlayTexture.DEFAULT_UV, 1);
            m.pop();
        }
    }
}
