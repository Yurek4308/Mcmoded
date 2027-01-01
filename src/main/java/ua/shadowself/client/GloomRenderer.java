package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Changeling;
import ua.shadowself.FalseLight;
import ua.shadowself.HutSnail;
import ua.shadowself.Swarm;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Нові мешканці темряви й один равлик. */
final class GloomRenderer {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Скільки метеликів намальовано в останньому кадрі: для перевірки. */
    static int moths;

    private GloomRenderer() {
    }

    static void clear() {
        OfChangeling.BODIES.clear();
        OfSwarm.FLOCKS.clear();
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float gone(LivingEntity e, float delta) {
        return e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m) {
        float gone = gone(e, delta);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(1 + 0.6f * gone, 1 - gone * gone, 1 + 0.6f * gone);
    }

    // ---- Вудильник ----

    static final class OfLight extends PreyRenderer.Of<FalseLight> {
        OfLight(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public void render(FalseLight e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Angler a = new Angler(e.age + delta);
            a.seed = e.getId() % 90;
            a.rise = ease(e.mood(0, delta));
            a.gape = e.mood(1, delta);
            a.wriggle = e.mood(2, delta);
            a.dead = MathHelper.clamp(e.mood(3, delta) * 1.1f, 0, 1);
            a.slam = e.mood(4, delta);
            BOXES.clear();
            DROPS.clear();
            a.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = Coat.of("false_light", Hide.LURE, Angler.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 1);
            coat.drops(DROPS, m, buffers, light);
            if (a.dead < 0.6f && !(buffers instanceof Umbra)) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // тепле коло, на яке так хочеться вийти
                float k = (1 - a.dead / 0.6f) * (0.92f + 0.08f * MathHelper.sin((e.age + delta) * 0.31f));
                o.spot(a.lamp, 0.55f, 0xFFE2A0, 0.9f * k);
                o.spot(a.lamp, 1.9f, 0xFF9A3C, 0.42f * k);
                o.spot(a.lamp, 4.2f, 0xC0541A, 0.16f * k);
            });
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    // ---- Підмінок ----

    static final class OfChangeling extends PreyRenderer.Of<Changeling> {
        private static final Map<Integer, Beast> BODIES = new HashMap<>();

        private static final class Beast {
            LivingEntity body;
            int age = -1;
            long seen;
        }

        OfChangeling(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        private static LivingEntity body(Changeling e) {
            long now = e.getWorld().getTime();
            Beast b = BODIES.computeIfAbsent(e.getId(), k -> new Beast());
            if (BODIES.size() > 8) BODIES.values().removeIf(o -> now - o.seen > 200);
            b.seen = now;
            if (b.body == null || b.body.getWorld() != e.getWorld() || b.body.getType() != e.shape()) {
                b.body = e.shape().create(e.getWorld());
                b.age = e.age - 1;
            }
            LivingEntity g = b.body;
            if (g == null) return null;
            if (e.age - b.age > 6) b.age = e.age - 1;
            boolean limp = e.turned(1) > 0.3f;
            while (b.age < e.age) {
                b.age++;
                float went = (float) Math.hypot(e.getX() - e.prevX, e.getZ() - e.prevZ);
                g.limbAnimator.updateLimbs(limp ? 0.12f : Math.min(1, went * 4), 0.4f);
            }
            g.age = e.age;
            g.setId(e.getId());
            g.prevBodyYaw = e.prevBodyYaw;
            g.bodyYaw = e.bodyYaw;
            float loll = limp ? 40 * MathHelper.sin(e.age * 0.21f) : 0;
            g.prevHeadYaw = limp ? e.prevBodyYaw + 40 * MathHelper.sin((e.age - 1) * 0.21f) : e.prevHeadYaw;
            g.headYaw = limp ? e.bodyYaw + loll : e.headYaw;
            g.prevPitch = limp ? 55 : e.prevPitch;
            g.setPitch(limp ? 55 : e.getPitch());
            g.hurtTime = e.hurtTime;
            g.setPos(e.getX(), e.getY(), e.getZ());
            g.prevX = e.prevX;
            g.prevY = e.prevY;
            g.prevZ = e.prevZ;
            return g;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(Changeling e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            LivingEntity g = body(e);
            if (g == null) return;
            // На землі лежить те, чим він є насправді
            float k = buffers instanceof Umbra ? 1 : ease(e.turned(delta)), body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw) + (e.turn > 0 ? MathHelper.lerp(delta, e.lastTurn, e.turn) : 0), gone = gone(e, delta);
            float shiver = k > 0 && k < 1 ? 0.05f * MathHelper.sin((e.age + delta) * 3.1f) : 0;
            m.push();
            if (gone > 0) m.scale(1 + 0.4f * gone, 1 - gone * gone, 1 + 0.4f * gone);
            m.push();
            float tall = e.shape().getHeight(), up = k * (0.72f + tall) + 0.25f * MathHelper.sin(k * MathHelper.PI);
            m.translate(shiver, up, 0);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180 * k));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(body));
            ((EntityRenderer<LivingEntity>) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(g)).render(g, g.getYaw(delta), delta, m, buffers, light);
            m.pop();
            if (k > 0.02f) {
                Spindle s = new Spindle(e.age + delta);
                s.seed = e.getId() % 90;
                s.grow = k;
                s.step = e.limbAnimator.getPos(delta) * 0.75f + (e.stage() == Changeling.HIDES ? (e.age + delta) * 0.05f : 0);
                s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.7f + (e.stage() == Changeling.HIDES ? 0.25f : 0));
                s.stab = e.stab(delta);
                s.air = e.isOnGround() || e.stage() != Changeling.FIGHTS ? 0 : 0.8f;
                BOXES.clear();
                DROPS.clear();
                s.draw(BOXES, DROPS);
                m.push();
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
                Coat coat = Coat.of("spindle", Hide.REBEL, Spindle.Skin::new, e.getWorld().getTime());
                coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.9f);
                if (!(buffers instanceof Umbra)) coat.drops(DROPS, m, buffers, light);
                m.pop();
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    // ---- Рій ----

    static final class OfSwarm extends PreyRenderer.Of<Swarm> {
        static final int MANY = 150;
        private static final Map<Integer, Flock> FLOCKS = new HashMap<>();
        /** Обличчя 11 на 13: де крилець немає, там очі й рот. */
        private static final String[] FACE = {
                "...#####...",
                ".#########.",
                ".#########.",
                "#...###...#",
                "#...###...#",
                "#..#####..#",
                "#####.#####",
                "####...####",
                ".#########.",
                ".#.......#.",
                ".##.....##.",
                "..#######..",
                "...#####..."};
        /** Долоня згори: п'ять пальців і зап'ясток. */
        private static final String[] HAND = {
                "......#......",
                "...#..#..#...",
                "...##.#..#...",
                "....#.#.##.#.",
                "....#.#.#..#.",
                "....#####.##.",
                "#...#######..",
                "##..#######..",
                ".##.######...",
                "..########...",
                "....#####....",
                ".....###.....",
                ".....###....."};
        private static final float[][] SPOTS, PALM;

        static {
            java.util.List<float[]> hand = new java.util.ArrayList<>();
            for (int y = 0; y < HAND.length; y++) for (int x = 0; x < 13; x++) if (HAND[y].charAt(x) == '#') hand.add(new float[]{(x - 6) * 0.2f, (6 - y) * 0.2f});
            PALM = hand.toArray(new float[0][]);
            java.util.List<float[]> all = new java.util.ArrayList<>();
            for (int y = 0; y < FACE.length; y++) for (int x = 0; x < 11; x++) if (FACE[y].charAt(x) == '#') all.add(new float[]{(x - 5) * 0.17f, (6 - y) * 0.17f});
            SPOTS = all.toArray(new float[0][]);
        }

        private static final class Flock {
            final double[][] at = new double[MANY][3], last = new double[MANY][3];
            final float[][] v = new float[MANY][3];
            final Random r = new Random(7);
            int age = -1;
            long seen;
            /** Площина обличчя й те, наскільки воно вже склалося. */
            Vec3d side = new Vec3d(1, 0, 0), up = new Vec3d(0, 1, 0), look = new Vec3d(0, 0, 1);
            float face, lastFace;
            boolean palm;
            float tilt;
            Vec3d ahead = new Vec3d(0, 0, 1);
            /** Скільки тіків уже стоїть кільцем. */
            int round;
        }

        OfSwarm(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        private static void flat(float k, float x, float y, float z, float[] head, float[] tail, float[] fw, float size) {
            float[] at = {x, y, z};
            for (int j = 0; j < 3; j++) {
                head[j] = MathHelper.lerp(k, head[j], at[j] + fw[j] * size);
                tail[j] = MathHelper.lerp(k, tail[j], at[j] - fw[j] * size * 0.9f);
            }
        }

        private static void tick(Swarm e, Flock f) {
            Vec3d c = e.getPos().add(0, 0.8, 0);
            Entity p = e.prey();
            Vec3d to = p == null ? new Vec3d(0, 0, 1) : p.getEyePos().subtract(c), look = to.lengthSquared() < 1e-3 ? new Vec3d(0, 0, 1) : to.normalize(), side = look.crossProduct(new Vec3d(0, 1, 0)).normalize(), up = side.crossProduct(look);
            Vec3d go = new Vec3d(e.getX() - e.prevX, e.getY() - e.prevY, e.getZ() - e.prevZ);
            int form = e.form();
            float t = e.age;
            f.lastFace = f.face;
            boolean shaped = form == Swarm.FACE || form == Swarm.HAND;
            f.round = form == Swarm.RING ? f.round + 1 : 0;
            f.face += ((shaped ? 1 : 0) - f.face) * (shaped ? 0.2f : 0.45f);
            if (form == Swarm.HAND) { // лягає долонею донизу, пальцями від себе
                if (!f.palm) {
                    Vec3d flat = look.multiply(1, 0, 1);
                    f.ahead = flat.lengthSquared() < 0.01 ? new Vec3d(0, 0, 1) : flat.normalize();
                    f.side = f.ahead.crossProduct(new Vec3d(0, 1, 0)).normalize();
                    f.face = Math.min(f.face, 0.3f);
                    f.tilt = 0.6f;
                }
                f.palm = true;
                f.tilt += ((go.y < -0.2 ? 0 : 0.95f) - f.tilt) * (go.y < -0.2 ? 0.55f : 0.1f); // заноситься, як для ляпаса, а падає пласко
                double cs = Math.cos(f.tilt), sn = Math.sin(f.tilt);
                f.up = f.ahead.multiply(cs).add(0, sn, 0);
                f.look = f.ahead.multiply(sn).add(0, -cs, 0);
            } else if (form == Swarm.FACE || f.face < 0.05f) {
                f.palm = false;
                f.side = side;
                f.up = up;
                f.look = look;
            }
            for (int i = 0; i < MANY; i++) {
                double[] a = f.at[i];
                System.arraycopy(a, 0, f.last[i], 0, 3);
                float h = (i * 0.618f) % 1, w = t * (0.09f + 0.07f * h) * (i % 2 == 0 ? 1 : -1) + i * 2.4f;
                double x, y, z;
                float pull = 0.10f, wild = 0.05f;
                if (form == Swarm.FACE) {
                    float[] s = SPOTS[i % SPOTS.length];
                    double open = i % SPOTS.length > 60 ? -0.10 * Math.max(0, MathHelper.sin(t * 0.35f)) : 0; // рот ворушиться
                    x = c.x + side.x * s[0] * 1.35 + up.x * (s[1] * 1.35 + open);
                    y = c.y + side.y * s[0] * 1.35 + up.y * (s[1] * 1.35 + open);
                    z = c.z + side.z * s[0] * 1.35 + up.z * (s[1] * 1.35 + open);
                    pull = 0.26f;
                    wild = 0.012f;
                } else if (form == Swarm.HAND) {
                    float[] s = PALM[i % PALM.length];
                    double curl = s[1] > 0.3 ? -0.22 * (s[1] - 0.3) * (1 + MathHelper.sin(t * 0.22f)) : 0, k = 1.5;
                    x = c.x + f.side.x * s[0] * k + f.up.x * s[1] * k - f.look.x * curl * k;
                    y = c.y + f.up.y * s[1] * k - f.look.y * curl * k + 0.05 * (i % 3);
                    z = c.z + f.side.z * s[0] * k + f.up.z * s[1] * k - f.look.z * curl * k;
                    pull = 0.34f;
                    wild = 0.012f;
                } else if (form == Swarm.RING) { // усі по колу, а там, де розрив, нікого
                    double a0 = Math.toRadians(e.getYaw() + Swarm.GAP + (360 - 2 * Swarm.GAP) * h) + 0.05 * MathHelper.sin(t * 0.3f + i), r = Swarm.WIDE * MathHelper.clamp(1 - (f.round - Swarm.HOLDS) / (float) Swarm.CLOSES, 0.02f, 1) + 0.16 * MathHelper.sin(i * 1.7f);
                    x = e.getX() - Math.sin(a0) * r;
                    z = e.getZ() + Math.cos(a0) * r;
                    y = e.getY() + 0.25 + 0.9 * ((i * 0.377f) % 1) + 0.15 * MathHelper.sin(t * 0.25f + i * 0.9f);
                    pull = 0.3f;
                    wild = 0.02f;
                } else if (form == Swarm.RUSH) {
                    double back = -h * 3.2, r = 0.28 + 0.3 * h;
                    x = c.x + go.x / 0.56 * (1 + back) + Math.cos(w * 2) * r;
                    y = c.y + go.y / 0.56 * (1 + back) + Math.sin(w * 2) * r;
                    z = c.z + go.z / 0.56 * (1 + back) + Math.sin(w * 1.7) * r;
                    pull = 0.3f;
                } else {
                    double r = form == Swarm.LIGHT ? 0.35 + 0.7 * h : 0.7 + 0.75 * h, tilt = Math.sin(i * 1.3) * 0.9;
                    x = c.x + Math.cos(w) * r;
                    z = c.z + Math.sin(w) * r;
                    y = c.y + Math.sin(w * 0.8 + i) * 0.55 + tilt * 0.6;
                    pull = form == Swarm.LIGHT ? 0.16f : 0.10f;
                }
                double[] want = {x, y, z};
                if (f.age < 0 || Math.abs(a[0] - x) + Math.abs(a[1] - y) + Math.abs(a[2] - z) > 14) {
                    System.arraycopy(want, 0, a, 0, 3);
                    System.arraycopy(want, 0, f.last[i], 0, 3);
                }
                for (int j = 0; j < 3; j++) {
                    f.v[i][j] = f.v[i][j] * 0.76f + (float) (want[j] - a[j]) * pull + (f.r.nextFloat() - 0.5f) * wild;
                    a[j] += f.v[i][j];
                }
            }
        }

        @Override
        public void render(Swarm e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Flock f = FLOCKS.computeIfAbsent(e.getId(), k -> new Flock());
            long now = e.getWorld().getTime();
            if (FLOCKS.size() > 6) FLOCKS.values().removeIf(o -> now - o.seen > 200);
            f.seen = now;
            if (e.age - f.age > 10) {
                f.age = -1;
                tick(e, f);
                f.age = e.age;
            }
            while (f.age < e.age) {
                tick(e, f);
                f.age++;
            }
            Vec3d o = e.getLerpedPos(delta);
            float left = e.deathTime > 0 ? 1 - gone(e, delta) : 0.35f + 0.65f * e.getHealth() / e.getMaxHealth(), time = e.age + delta, face = MathHelper.lerp(delta, f.lastFace, f.face);
            float[] su = {(float) f.side.x, (float) f.side.y, (float) f.side.z, (float) f.up.x, (float) f.up.y, (float) f.up.z, (float) f.look.x, (float) f.look.y, (float) f.look.z};
            int n = Math.round(MANY * left);
            boolean burns = e.isOnFire() || e.form() == Swarm.LIGHT && e.hurtTime > 0;
            moths = n;
            Metal.draw(m, buffers, light, 1, q -> {
                for (int i = 0; i < n; i++) {
                    float x = (float) (MathHelper.lerp(delta, f.last[i][0], f.at[i][0]) - o.x), y = (float) (MathHelper.lerp(delta, f.last[i][1], f.at[i][1]) - o.y), z = (float) (MathHelper.lerp(delta, f.last[i][2], f.at[i][2]) - o.z);
                    float vx = f.v[i][0], vz = f.v[i][2], l = MathHelper.sqrt(vx * vx + vz * vz) + 1e-4f, dx = vx / l, dz = vz / l, size = 0.075f + 0.035f * ((i * 0.37f) % 1);
                    size *= 1 + 0.45f * face;
                    float flap = MathHelper.sin(time * (1.5f + 0.3f * ((i * 0.71f) % 1)) + i * 1.9f) * (1 - 0.55f * face), rise = size * 1.1f * flap, wide = size * (1.25f - 0.35f * Math.abs(flap));
                    int c = burns && i % 3 == 0 ? 0xFFB4481A : i % 5 == 0 ? 0xFF3C2466 : i % 2 == 0 ? 0xFF120A1E : 0xFF1C1230;
                    float[] head = {x + dx * size, y, z + dz * size}, tail = {x - dx * size * 0.9f, y, z - dz * size * 0.9f};
                    float lean = 0.9f * MathHelper.sin(i * 2.7f), cl = MathHelper.cos(lean), sl = MathHelper.sin(lean);
                    float[] fw = {su[3] * cl + su[0] * sl, su[4] * cl + su[1] * sl, su[5] * cl + su[2] * sl}, sd = {su[0] * cl - su[3] * sl, su[1] * cl - su[4] * sl, su[2] * cl - su[5] * sl};
                    if (face > 0.02f) flat(face, x, y, z, head, tail, fw, size);
                    for (int s = -1; s <= 1; s += 2) {
                        float[] a = {x - dz * wide * s + dx * size * 0.55f, y + rise, z + dx * wide * s + dz * size * 0.55f}, b = {x - dz * wide * s * 0.8f - dx * size * 0.8f, y + rise * 0.8f, z + dx * wide * s * 0.8f - dz * size * 0.8f};
                        if (face > 0.02f) { // розпластались: крила лягають в одну площину, і з них видно лице
                            for (int j = 0; j < 3; j++) {
                                float at = j == 0 ? x : j == 1 ? y : z;
                                a[j] = MathHelper.lerp(face, a[j], at + sd[j] * wide * s + fw[j] * size * 0.55f + su[6 + j] * rise * 0.5f);
                                b[j] = MathHelper.lerp(face, b[j], at + sd[j] * wide * s * 0.8f - fw[j] * size * 0.8f + su[6 + j] * rise * 0.4f);
                            }
                        }
                        q.face(head, a, b, tail, c, burns ? 0.8f : 0.12f);
                        q.face(tail, b, a, head, c, burns ? 0.8f : 0.12f);
                    }
                    if (i % 9 == 0) q.spot(head, 0.07f, burns ? 0xFFB050 : 0xB98CFF, 0.8f * (1 - 0.7f * face));
                }
                if (face > 0.3f && !f.palm && e.deathTime == 0) for (int s = -1; s <= 1; s += 2) { // дивиться
                    float k = (face - 0.3f) / 0.7f, u = 0.40f + 0.02f * MathHelper.sin(time * 0.4f), w = 0.69f * s;
                    float[] eye = {su[0] * w + su[3] * u + su[6] * 0.06f, 0.8f + su[1] * w + su[4] * u + su[7] * 0.06f, su[2] * w + su[5] * u + su[8] * 0.06f};
                    q.spot(eye, 0.34f, 0x8A5CFF, 0.35f * k);
                    q.spot(eye, 0.13f, 0xF4ECFF, k);
                }
            });
        }
    }

    // ---- Равлик ----

    static final class OfSnail extends PreyRenderer.Of<HutSnail> {
        private static Snail.Skin skin;

        OfSnail(EntityRendererFactory.Context ctx) {
            super(ctx, 0.6f);
        }

        @Override
        public void render(HutSnail e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
            Snail s = new Snail(time);
            s.seed = e.getId() % 90;
            s.hide = e.in(delta);
            s.door = e.door(delta);
            s.happy = e.joy(delta);
            s.step = e.limbAnimator.getPos(delta) * 1.6f + time * 0.02f;
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 6);
            s.yaw = -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -50, 50) * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = Coat.of("hut_snail", Hide.SNAIL, () -> skin = new Snail.Skin(), e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 1);
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
