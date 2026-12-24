package ua.shadowself.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.Limbs;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;

/**
 * Відсічені кінцівки. Поки малюється поранений, кожна частина моделі сама знає, чи вона ще на місці: замість відсіченої
 * лишається кукса до площини зрізу, а решту разом із бронею й усіма накладками в мить удару підхоплює {@link Piece}.
 */
public final class Stumps {
    private static final int LIFE = 120, MELT = 34;

    /** Чого бракує тому, кого малюють саме зараз; 0 - нікого або цілий. */
    public static int mask;

    private static class Body {
        int mask, fresh, freshAt, gone;
        final Slice[] cuts = new Slice[9];
        final int[] born = new int[9];
        final Vec3d[] at = new Vec3d[9];
        int weapon = 1, stage;
        float yaw;
        boolean sized;
    }

    /** Кукса в цьому кадрі: матриця частини моделі відносно камери. */
    private record View(Matrix4f at, Slice cut, int seed, int born, int stage) {
    }

    /** Шматок однієї текстури: x, y, z, u, v, нормаль на вершину, відносно середини, в осях світу. */
    private static class Chunk {
        final RenderLayer layer;
        final int color;
        float[] v = new float[8 * 24];
        int size;

        Chunk(RenderLayer layer, int color) {
            this.layer = layer;
            this.color = color;
        }

        void add(float x, float y, float z, float u, float w, float nx, float ny, float nz) {
            if (size + 8 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            v[size++] = x;
            v[size++] = y;
            v[size++] = z;
            v[size++] = u;
            v[size++] = w;
            v[size++] = nx;
            v[size++] = ny;
            v[size++] = nz;
        }
    }

    private static class Piece {
        final List<Chunk> chunks = new ArrayList<>();
        final List<Vec3d> path = new ArrayList<>();
        final Quaternionf turn = new Quaternionf(), lastTurn = new Quaternionf();
        final Vector3f spin = new Vector3f(), axis = new Vector3f();
        /** Від осей частини моделі до осей шматка: щоб туш текла саме зі зрізу. */
        Matrix4f base;
        Slice cut;
        Vec3d pos, last, vel;
        int born, stage, seed;
        boolean lies;
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static final List<View> VIEWS = new ArrayList<>();
    private static final List<Piece> PIECES = new ArrayList<>();
    private static int clock;

    private static LivingEntity owner;
    private static Body body;
    private static int seen;
    private static RenderLayer layer;
    private static final Piece[] CAUGHT = new Piece[9];

    private Stumps() {
    }

    static void clear() {
        BODIES.clear();
        PIECES.clear();
        VIEWS.clear();
        Limbs.CLIENT.clear();
    }

    /** Скільки шматків летить і лежить. */
    public static int pieces() {
        return PIECES.size();
    }

    /** Скільки кукс намальовано в останньому кадрі. */
    public static int stumps;

    // ---- Назви частин ----

    /** Яку частину тіла означає назва в моделі; 0 - таку не відсікають. */
    public static int limb(String name) {
        return switch (name) {
            case "head", "hat" -> Limbs.HEAD;
            case "right_arm", "right_sleeve", "right_front_leg" -> Limbs.RIGHT_ARM;
            case "left_arm", "left_sleeve", "left_front_leg" -> Limbs.LEFT_ARM;
            case "right_leg", "right_pants", "right_hind_leg" -> Limbs.RIGHT_LEG;
            case "left_leg", "left_pants", "left_hind_leg" -> Limbs.LEFT_LEG;
            case "right_middle_hind_leg" -> 32;
            case "left_middle_hind_leg" -> 64;
            case "right_middle_front_leg" -> 128;
            case "left_middle_front_leg" -> 256;
            case "arms" -> Limbs.ARMS; // схрещені на грудях
            default -> 0;
        };
    }

    // ---- Звістка з сервера ----

    static void receive(MinecraftClient mc, Net.Limb m) {
        float delta = mc.getRenderTickCounter().getTickDelta(false), wait = m.lost() == 0 ? 0 : ShadowPose.untilContact(m.by(), delta);
        if (wait > 0) ShadowFx.later(delta + wait, () -> take(mc, m));
        else take(mc, m);
    }

    private static void take(MinecraftClient mc, Net.Limb m) {
        Limbs.CLIENT.put(m.entity(), m.mask());
        Body b = BODIES.computeIfAbsent(m.entity(), k -> new Body());
        for (int i = 0; i < 9; i++) if ((m.mask() & ~b.mask & 1 << i) != 0) b.born[i] = m.lost() == 0 ? clock - 1000 : clock;
        b.mask = m.mask();
        b.sized = false;
        if (m.lost() == 0 || mc.world == null) return;
        b.fresh |= m.lost();
        b.freshAt = clock;
        b.weapon = m.how() % 10;
        b.stage = MathHelper.clamp(m.how() / 10, 0, 2);
        b.yaw = m.yaw();
        boolean head = m.lost() == Limbs.HEAD;
        ShadowPose.freeze(m.by(), head ? 4 : 3, mc.getRenderTickCounter().getTickDelta(false));
        if (mc.player != null && m.by() == mc.player.getId()) ShadowFx.kick(mc.world.random.nextBoolean() ? 1.6f : -1.6f, head ? 1.8f : 1.1f);
        Entity e = mc.world.getEntityById(m.entity());
        if (e != null) mc.world.playSound(e.getX(), e.getY() + e.getHeight() * 0.6, e.getZ(), ModSounds.SEVER, SoundCategory.PLAYERS, head ? 1 : 0.85f, (head ? 0.82f : 1) + mc.world.random.nextFloat() * 0.14f, false);
    }

    // ---- Поки малюється тіло ----

    /** Перед тілом; повертає, куди малювати далі. */
    public static VertexConsumerProvider begin(LivingEntity e, VertexConsumerProvider buffers) {
        mask = 0;
        Body b = BODIES.isEmpty() ? null : BODIES.get(e.getId());
        if (b == null || b.mask == 0) return buffers;
        mask = b.mask;
        owner = e;
        body = b;
        seen = 0;
        if (b.fresh == 0) return buffers;
        layer = null;
        // Щоб відлетіла й броня, треба знати, якою текстурою малюють кожну частину
        return l -> {
            layer = l;
            return buffers.getBuffer(l);
        };
    }

    public static void end() {
        if (mask == 0) return;
        mask = 0;
        if (body.fresh != 0) {
            for (int i = 0; i < 9; i++) if (CAUGHT[i] != null) {
                launch(CAUGHT[i], i);
                CAUGHT[i] = null;
            }
            body.fresh = 0;
        }
        owner = null;
        body = null;
    }

    /** Одна з частин, яких бракує: малює те, що лишилось, а щойно відсічене підхоплює. */
    public static void cut(ModelPart part, int limb, boolean bare, float[] mesh, MatrixStack matrices, VertexConsumer out, int light, int overlay, int color) {
        int bit = limb & mask;
        if (Integer.bitCount(limb) != 1) return;
        int i = Integer.numberOfTrailingZeros(bit);
        matrices.push();
        part.rotate(matrices);
        Matrix4f m = matrices.peek().getPositionMatrix();
        Matrix3f n = matrices.peek().getNormalMatrix();
        Slice s = body.cuts[i];
        int seed = owner.getId() * 31 + i * 7;
        if (s == null && mesh.length > 0) s = body.cuts[i] = new Slice(mesh, seed, bit == Limbs.HEAD || !bare, body.weapon == ShadowWeapon.GAUNTLETS.ordinal());
        if (s == null) {
            matrices.pop();
            return;
        }
        if (!s.whole) s.emit(mesh, false, (x, y, z, u, v, a, b, c) -> out.vertex(x(m, x, y, z), y(m, x, y, z), z(m, x, y, z), color, u, v, overlay, light, nx(n, a, b, c), ny(n, a, b, c), nz(n, a, b, c)));
        if ((seen & bit) == 0) {
            seen |= bit;
            if (m.m30() * m.m30() + m.m31() * m.m31() + m.m32() * m.m32() < 40 * 40 && !owner.isInvisible()) {
                VIEWS.add(new View(new Matrix4f(m), s, seed, body.born[i], body.stage));
                Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
                float[] c = s.center;
                body.at[i] = new Vec3d(cam.x + x(m, c[0], c[1], c[2]), cam.y + y(m, c[0], c[1], c[2]), cam.z + z(m, c[0], c[1], c[2]));
            }
            if ((body.fresh & bit) != 0) {
                Piece p = CAUGHT[i] = new Piece();
                p.cut = s;
                p.base = new Matrix4f(m);
                p.stage = body.stage;
                p.seed = seed + 3;
            }
        }
        if (CAUGHT[i] != null && layer != null) {
            Chunk c = new Chunk(layer, color);
            if (s.whole) {
                // Голова летить з усім, що на ній: вухами, рогами, шоломом
                int was = mask;
                mask = 0;
                matrices.pop();
                part.render(matrices, new Pen(c), light, overlay, color);
                matrices.push();
                mask = was;
            } else s.emit(mesh, true, (x, y, z, u, v, a, b, d) -> c.add(x(m, x, y, z), y(m, x, y, z), z(m, x, y, z), u, v, nx(n, a, b, d), ny(n, a, b, d), nz(n, a, b, d)));
            if (c.size > 0) CAUGHT[i].chunks.add(c);
        }
        matrices.pop();
    }

    private static float x(Matrix4f m, float x, float y, float z) {
        return m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
    }

    private static float y(Matrix4f m, float x, float y, float z) {
        return m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
    }

    private static float z(Matrix4f m, float x, float y, float z) {
        return m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
    }

    private static float nx(Matrix3f n, float a, float b, float c) {
        return n.m00() * a + n.m10() * b + n.m20() * c;
    }

    private static float ny(Matrix3f n, float a, float b, float c) {
        return n.m01() * a + n.m11() * b + n.m21() * c;
    }

    private static float nz(Matrix3f n, float a, float b, float c) {
        return n.m02() * a + n.m12() * b + n.m22() * c;
    }

    /** Записує вершини, замість того щоб малювати їх. */
    private record Pen(Chunk to) implements VertexConsumer {
        @Override
        public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            to.add(x, y, z, u, v, nx, ny, nz);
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
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }

    // ---- Шматок летить ----

    private static void launch(Piece p, int index) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (p.chunks.isEmpty() || mc.world == null || PIECES.size() >= 40) return;
        Vec3d cam = mc.gameRenderer.getCamera().getPos();
        float[] c = p.cut.middle, a = p.cut.along;
        float cx = x(p.base, c[0], c[1], c[2]), cy = y(p.base, c[0], c[1], c[2]), cz = z(p.base, c[0], c[1], c[2]);
        p.pos = p.last = new Vec3d(cam.x + cx, cam.y + cy, cam.z + cz);
        p.axis.set(p.base.m00() * a[0] + p.base.m10() * a[1] + p.base.m20() * a[2], p.base.m01() * a[0] + p.base.m11() * a[1] + p.base.m21() * a[2], p.base.m02() * a[0] + p.base.m12() * a[1] + p.base.m22() * a[2]).normalize();
        for (Chunk k : p.chunks) for (int i = 0; i < k.size; i += 8) {
            k.v[i] -= cx;
            k.v[i + 1] -= cy;
            k.v[i + 2] -= cz;
        }
        p.base.translateLocal(-cx, -cy, -cz);
        p.born = clock;
        // Летить геть від удару, у свій бік і вгору
        float yaw = body.yaw * MathHelper.RADIANS_PER_DEGREE, r = mc.world.random.nextFloat();
        Vec3d side = p.pos.subtract(owner.getPos()).multiply(1, 0, 1);
        side = side.lengthSquared() < 0.01 ? Vec3d.ZERO : side.normalize();
        boolean head = 1 << index == Limbs.HEAD;
        double go = head ? 0.1 : 0.13 + 0.06 * r, up = head ? 0.42 : 0.22 + 0.12 * r;
        if (body.weapon == ShadowWeapon.GAUNTLETS.ordinal()) up += 0.12;
        p.vel = new Vec3d(-MathHelper.sin(yaw) * go, up, MathHelper.cos(yaw) * go).add(side.multiply(0.1 + 0.06 * r));
        p.spin.set(mc.world.random.nextFloat() - 0.5f, (mc.world.random.nextFloat() - 0.5f) * 0.6f, mc.world.random.nextFloat() - 0.5f).normalize(0.34f + 0.3f * r);
        PIECES.add(p);
        ShadowFx.flash(new Vec3d(cam.x + x(p.base, 0, 0, 0) + cx, p.pos.y, cam.z + z(p.base, 0, 0, 0) + cz), body.yaw, body.weapon, body.stage, p.seed);
    }

    static void tick(ClientWorld world) {
        clock++;
        for (Iterator<Map.Entry<Integer, Body>> it = BODIES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Body> m = it.next();
            Body b = m.getValue();
            if (!(world.getEntityById(m.getKey()) instanceof LivingEntity e)) {
                if (++b.gone < 60) continue; // звістка могла випередити самого моба
                Limbs.CLIENT.remove(m.getKey());
                it.remove();
                continue;
            }
            b.gone = 0;
            if (!b.sized) {
                b.sized = true;
                e.calculateDimensions();
            }
            if (b.fresh != 0 && clock - b.freshAt > 4) b.fresh = 0; // ніхто не бачив
            for (int i = 0; i < 9; i++) if (b.at[i] != null && world.random.nextInt(clock - b.born[i] < 20 ? 2 : 14) == 0) world.addParticle(ModParticles.DROP, b.at[i].x, b.at[i].y, b.at[i].z, 0, -0.02, 0);
            java.util.Arrays.fill(b.at, null);
        }
        for (Iterator<Piece> it = PIECES.iterator(); it.hasNext(); ) if (!fly(world, it.next())) it.remove();
    }

    private static boolean fly(ClientWorld world, Piece p) {
        int age = clock - p.born;
        p.last = p.pos;
        p.lastTurn.set(p.turn);
        if (age > LIFE) {
            for (int i = 0; i < 6; i++) world.addParticle(ModParticles.DROP, p.pos.x, p.pos.y + 0.05, p.pos.z, (world.random.nextFloat() - 0.5) * 0.08, 0.12 + 0.08 * world.random.nextFloat(), (world.random.nextFloat() - 0.5) * 0.08);
            return false;
        }
        if (age == LIFE - MELT) ShadowFx.puddle(p.pos.subtract(0, 0.1, 0), 0.6f, MELT + 8);
        p.path.add(0, p.pos);
        if (p.path.size() > 8) p.path.remove(8);
        p.vel = p.vel.add(0, -0.045, 0).multiply(0.985);
        Vec3d move = Entity.adjustMovementForCollisions(null, p.vel, Box.of(p.pos, 0.22, 0.22, 0.22), world, List.of());
        p.pos = p.pos.add(move);
        double vx = move.x == p.vel.x ? p.vel.x : -0.4 * p.vel.x, vy = p.vel.y, vz = move.z == p.vel.z ? p.vel.z : -0.4 * p.vel.z;
        boolean floor = move.y != vy && vy < 0;
        if (floor && vy < -0.2) { // підстрибує
            vy *= -0.36;
            vx *= 0.65;
            vz *= 0.65;
            p.spin.mul(0.6f);
            world.playSound(p.pos.x, p.pos.y, p.pos.z, ModSounds.SPLAT, SoundCategory.PLAYERS, 0.22f, 1.5f + 0.2f * world.random.nextFloat(), false);
        } else if (move.y != vy) {
            p.lies |= floor;
            vy = 0;
            vx *= 0.55;
            vz *= 0.55;
            p.spin.mul(0.3f);
        } else p.lies = false;
        p.vel = new Vec3d(vx, vy, vz);
        float speed = p.spin.length();
        if (speed > 0.005f) p.turn.premul(new Quaternionf().rotationAxis(speed, p.spin.x / speed, p.spin.y / speed, p.spin.z / speed));
        if (p.lies) { // лягає на бік
            Vector3f a = p.turn.transform(new Vector3f(p.axis)), flat = new Vector3f(a.x, 0, a.z);
            if (flat.lengthSquared() < 1e-3f) flat.set(1, 0, 0);
            p.turn.premul(new Quaternionf().slerp(new Quaternionf().rotationTo(a, flat.normalize()), 0.4f));
        }
        p.turn.normalize();
        if (!p.lies && age % 2 == 0) world.addParticle(ModParticles.DROP, p.pos.x, p.pos.y, p.pos.z, 0, 0, 0);
        return true;
    }

    static void render(ClientWorld world, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float delta) {
        float time = clock + delta;
        stumps = VIEWS.size();
        for (View v : VIEWS) {
            m.push();
            m.multiplyPositionMatrix(v.at);
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> v.cut.ooze(o, 1, time, time - v.born, v.seed, Forge.skin(v.stage), 1));
            m.pop();
        }
        VIEWS.clear();
        for (Piece p : PIECES) {
            Vec3d at = p.last.lerp(p.pos, delta);
            float age = time - p.born, melt = MathHelper.clamp((age - (LIFE - MELT)) / MELT, 0, 1), left = 1 - melt;
            if (p.path.size() > 1 && !p.lies) { // темний слід за шматком
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    float[] last = {(float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z)};
                    for (int i = 1; i < p.path.size(); i++) {
                        Vec3d b = p.path.get(i).subtract(cam);
                        float s = (i - 1f) / p.path.size(), t = (float) i / p.path.size();
                        float[] next = {(float) b.x, (float) b.y, (float) b.z};
                        o.smoke(last, next, 0.17f * (1 - s), 0.17f * (1 - t), Forge.BLACK, 0.75f * (1 - s), 0.75f * (1 - t));
                        o.beam(last, next, 0.016f * (1 - s), Forge.skin(p.stage).edge(), 0.55f * (1 - s));
                        last = next;
                    }
                });
            }
            Quaternionf turn = new Quaternionf(p.lastTurn).slerp(p.turn, delta);
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y - 0.07 * melt, at.z - cam.z);
            m.scale(1 + 0.5f * melt, Math.max(0.03f, left * left), 1 + 0.5f * melt);
            m.multiply(turn);
            Matrix4f pos = m.peek().getPositionMatrix();
            Matrix3f normal = new Matrix3f().set(turn);
            int light = WorldRenderer.getLightmapCoordinates(world, BlockPos.ofFloored(p.pos.x, p.pos.y + 0.1, p.pos.z));
            float dark = 1 - 0.92f * Math.min(1, melt * 2.2f);
            for (Chunk c : p.chunks) {
                VertexConsumer out = buffers.getBuffer(c.layer);
                int color = c.color & 0xFF000000 | (int) ((c.color >> 16 & 255) * dark) << 16 | (int) ((c.color >> 8 & 255) * dark) << 8 | (int) ((c.color & 255) * dark);
                float[] v = c.v;
                for (int i = 0; i < c.size; i += 8) out.vertex(x(pos, v[i], v[i + 1], v[i + 2]), y(pos, v[i], v[i + 1], v[i + 2]), z(pos, v[i], v[i + 1], v[i + 2]), color, v[i + 3], v[i + 4], OverlayTexture.DEFAULT_UV, light,
                        nx(normal, v[i + 5], v[i + 6], v[i + 7]), ny(normal, v[i + 5], v[i + 6], v[i + 7]), nz(normal, v[i + 5], v[i + 6], v[i + 7]));
            }
            m.multiplyPositionMatrix(p.base);
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> p.cut.ooze(o, -1, time, age, p.seed, Forge.skin(p.stage), left));
            m.pop();
        }
    }

    // ---- Як тримається поранений ----

    public static boolean armless(LivingEntity e, Arm arm) {
        int m = Limbs.mask(e);
        return m != 0 && Limbs.upright(e) && (m & (arm == Arm.RIGHT ? Limbs.RIGHT_ARM : Limbs.LEFT_ARM)) != 0;
    }

    private static float since(LivingEntity e, int bits, float delta) {
        Body b = BODIES.get(e.getId());
        if (b == null) return 1000;
        int born = -100000;
        for (int i = 0; i < 9; i++) if ((bits & 1 << i) != 0) born = Math.max(born, b.born[i]);
        return clock - born + delta;
    }

    /** Кульгання, повзання й нахил на той бік, де бракує ноги. В осях тіла: y вгору, обличчям до -z. */
    public static void stagger(LivingEntity e, MatrixStack m, float delta) {
        int lost = Limbs.mask(e) & ~Limbs.HEAD;
        if (lost == 0) return;
        float phase = e.limbAnimator.getPos(delta) * 0.6662f, speed = Math.min(1, e.limbAnimator.getSpeed(delta)), k = MathHelper.clamp(since(e, lost, delta) / 6, 0, 1);
        k = k * k * (3 - 2 * k);
        if (Limbs.upright(e)) {
            int legs = lost & Limbs.LEGS;
            if (legs == 0 || ShadowPose.tracks(e) && legs == Limbs.LEGS) return;
            if (legs == Limbs.LEGS) { // повзе на руках, ривками
                float hip = e instanceof EndermanEntity ? 1.8f : 0.75f, pull = MathHelper.sin(phase) * speed;
                m.translate(0, MathHelper.lerp(k, hip, 0.2f + 0.05f * Math.abs(pull)), -0.12f * k * pull);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-(72 + 5 * pull) * k));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(5 * k * MathHelper.cos(phase * 0.5f) * speed));
                m.translate(0, -hip, 0);
                return;
            }
            float side = legs == Limbs.RIGHT_LEG ? -1 : 1, hop = Math.abs(MathHelper.sin(phase * 0.8f)) * speed;
            m.translate(0, 0.15f * hop * k, 0);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * k * (7 + 6 * hop + 1.5f * MathHelper.sin((e.age + delta) * 0.13f))));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-6 * k * hop));
            return;
        }
        boolean spider = e instanceof SpiderEntity;
        int right = Integer.bitCount(lost & (1 | 4 | 32 | 128)), left = Integer.bitCount(lost & (2 | 8 | 64 | 256)), front = Integer.bitCount(lost & (1 | 2 | 128 | 256)), hind = Integer.bitCount(lost & (4 | 8 | 32 | 64));
        float angle = spider ? 4 : 6, all = spider ? 8 : 4;
        if (right + left == all) m.translate(0, (spider ? -0.45f : e instanceof CreeperEntity ? -0.32f : -0.55f) * k, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(k * angle * (left - right) * (1 + 0.3f * speed * MathHelper.sin(phase))));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-k * angle * (front - hind)));
    }

    /** Після власної пози моделі: хто повзе, той чіпляється руками й тримає голову. */
    public static void pose(EntityModel<?> model, LivingEntity e, float limb, float speed) {
        if (mask == 0 || ShadowPose.tracks(e) || !Limbs.crawls(e)) return;
        float p = MathHelper.sin(limb * 0.6662f) * 0.55f * Math.min(1, speed * 1.5f);
        if (model instanceof ModelWithHead h) h.getHead().pitch -= 1.1f;
        if (!(model instanceof BipedEntityModel<?> b)) return;
        b.hat.copyTransform(b.head);
        reach(b.rightArm, -2.65f + p, 0.22f);
        reach(b.leftArm, -2.65f - p, -0.22f);
    }

    public static void reach(ModelPart arm, float pitch, float roll) {
        arm.pitch = pitch;
        arm.yaw = 0;
        arm.roll = roll;
    }
}
