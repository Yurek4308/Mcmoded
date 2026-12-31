package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Duet;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Спільні удари на екрані: струна, карусель, чорне сонце, двоголовий велетень, хрест, вогонь на клинках, смерч і ковадло. */
public final class Together {
    private static final class One {
        final Net.Fx d;
        float age;
        double low;
        final List<Vec3d> path = new ArrayList<>();

        One(Net.Fx d) {
            this.d = d;
            low = d.y();
        }
    }

    private static final List<One> ALL = new ArrayList<>();
    /** Чиї клинки горять і доки. */
    private static final Map<Integer, float[]> BURNS = new HashMap<>();
    private static int clock;

    private Together() {
    }

    static void clear() {
        ALL.clear();
        BURNS.clear();
        OFFERS.clear();
        title = null;
    }

    static void add(Net.Fx m) {
        if (m.kind() == Net.FX_STRING) ALL.removeIf(o -> o.d.kind() == Net.FX_STRING && o.d.entity() == m.entity());
        if (m.ticks() <= 0) return;
        if (m.kind() == Net.FX_FLAMES) BURNS.put(m.entity(), new float[]{clock, m.ticks()});
        ALL.add(new One(m));
    }

    /** Що зараз видно, для перевірки. */
    public static int count(int kind) {
        int n = 0;
        for (One o : ALL) if (o.d.kind() == kind) n++;
        return n;
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.isPaused()) return;
        clock++;
        Likeness.tick(clock);
        for (Iterator<One> i = ALL.iterator(); i.hasNext(); ) {
            One o = i.next();
            if (++o.age >= o.d.ticks()) {
                i.remove();
                continue;
            }
            if (o.d.kind() == Net.FX_SWING && mc.world.getEntityById((int) o.d.a()) instanceof Entity e) {
                o.path.add(0, e.getPos().add(0, e.getHeight() * 0.5, 0));
                if (o.path.size() > 9) o.path.remove(9);
            }
            if (o.d.kind() == Net.FX_STORM) {
                Vec3d at = storm(o, 0);
                o.low += (ground(mc.world, at.x, o.low, at.z) - o.low) * 0.3;
            }
        }
        BURNS.values().removeIf(b -> clock - b[0] > b[1]);
        OFFERS.removeIf(o -> --o.left <= 0);
        if (title != null && ++titleAge > 50) title = null;
        hint = MathHelper.clamp(hint + (OFFERS.isEmpty() ? -0.2f : 0.25f), 0, 1);
    }

    private static double ground(ClientWorld w, double x, double y, double z) {
        BlockPos.Mutable at = new BlockPos.Mutable(MathHelper.floor(x), MathHelper.floor(y + 2), MathHelper.floor(z));
        for (int i = 0; i < 9; i++) {
            if (!w.getBlockState(at).getCollisionShape(w, at).isEmpty()) return at.getY() + 1;
            at.move(0, -1, 0);
        }
        return y;
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float sin(float a) {
        return MathHelper.sin(a);
    }

    private static float cos(float a) {
        return MathHelper.cos(a);
    }

    private static float rnd(int i) {
        return MathHelper.fractionalPart(sin(i * 12.9898f) * 43758.547f);
    }

    private static Vec3d middle(Entity e, float delta, double high) {
        return e.getLerpedPos(delta).add(0, e.getHeight() * high, 0);
    }

    // ---- У світі ----

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || mc.world == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        VertexConsumerProvider buffers = ctx.consumers();
        for (One o : ALL) {
            float age = o.age + delta, left = o.d.ticks() - age;
            Vec3d at = switch (o.d.kind()) {
                case Net.FX_STORM -> storm(o, delta);
                default -> new Vec3d(o.d.x(), o.d.y(), o.d.z());
            };
            MatrixStack m = new MatrixStack();
            switch (o.d.kind()) {
                case Net.FX_STRING -> string(mc, o, age, left, time, delta, m, buffers, cam);
                case Net.FX_SWING -> swing(mc, o, age, left, time, delta, m, buffers, cam);
                case Net.FX_FLAMES -> hands(mc, o, age, left, time, delta, m, buffers, cam);
                default -> {
                    m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
                    int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(at.x, at.y + 0.6, at.z));
                    switch (o.d.kind()) {
                        case Net.FX_SUN -> sun(age, left, time, m, buffers, ctx);
                        case Net.FX_GIANT -> giant(mc, o, at, age, left, time, delta, m, buffers, cam, light);
                        case Net.FX_CROSS -> cross(o, age, left, time, m, buffers, light);
                        case Net.FX_STORM -> tornado(o, age, left, time, m, buffers, light);
                        case Net.FX_ANVIL -> anvil(o, age, left, time, m, buffers, light);
                        default -> {
                        }
                    }
                }
            }
        }
    }

    /** Туга струна від грудей до грудей: дрижить, а вздовж неї біжать зубці. */
    private static void string(MinecraftClient mc, One o, float age, float left, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        Entity a = mc.world.getEntityById(o.d.entity()), b = mc.world.getEntityById((int) o.d.a());
        if (a == null || b == null) return;
        Vec3d from = grip(mc, a, b, delta), to = grip(mc, b, a, delta), way = to.subtract(from);
        double far = way.length();
        if (far < 0.4) return;
        m.translate(from.x - cam.x, from.y - cam.y, from.z - cam.z);
        float grown = ease(age / 7), cut = ease(1 - left / 9), hue = o.d.b();
        Vector3f d = way.toVector3f(), side = new Vector3f(-d.z, 0, d.x).normalize(), up = new Vector3f(side).cross(new Vector3f(d).normalize());
        int n = 41;
        Vector3f[] p = new Vector3f[n];
        float[][] c = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), k = sin(t * MathHelper.PI), hum = 0.055f * sin(time * 2.3f) * sin(t * 9.42f) + 0.03f * sin(time * 1.7f + t * 25), sag = cut * k * 1.1f * (1 + 0.4f * sin(t * 9 + time * 0.4f));
            p[i] = new Vector3f(d).mul(t).add(new Vector3f(up).mul(k * hum)).add(new Vector3f(side).mul(k * 0.04f * sin(time * 1.9f + t * 14)));
            p[i].y -= sag;
            c[i] = new float[]{p[i].x, p[i].y, p[i].z};
        }
        int seen = Math.max(2, Math.round(n * grown));
        Vector3f[] shown = java.util.Arrays.copyOf(p, seen);
        float[] r = new float[seen];
        for (int i = 0; i < seen; i++) r[i] = (0.034f + 0.012f * sin(i * 1.3f - time * 0.9f)) * (1 - cut);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, hue > 0 ? Forge.skin(2).glow() : Liquid.VIOLET, 1, q -> {
            q.tube(shown, r, 6, 0.98f, 0.98f, 0.25f);
            int teeth = Math.min(60, (int) (far / 0.32));
            for (int i = 0; i < teeth; i++) { // зубці повільно обертаються довкола струни
                float t = MathHelper.fractionalPart((i + 0.5f) / teeth + time * 0.004f);
                if (t > grown) continue;
                Vector3f at = p[Math.min(n - 1, Math.round(t * (n - 1)))];
                float w = i * 2.4f + time * 0.35f, l = 0.17f * (1 - cut) * Math.min(1, Math.min(t, 1 - t) * 9);
                Vector3f out = new Vector3f(side).mul(cos(w)).add(new Vector3f(up).mul(sin(w)));
                q.tube(new Vector3f[]{new Vector3f(at), new Vector3f(out).mul(l * 0.55f).add(at), new Vector3f(out).mul(l).add(at)}, new float[]{0.032f, 0.02f, 0.001f}, 4, 0.98f, 0.95f, 0.05f);
            }
        });
        int hot = hue > 0 ? Forge.skin(2).edge() : Forge.skin(0).edge();
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            for (int i = 1; i < seen; i++) q.beam(c[i - 1], c[i], 0.05f * (1 - cut), hot, 0.75f * (1 - cut));
            for (int i = 0; i < 3; i++) { // світло бігає від одного до другого
                float t = 0.5f + 0.5f * sin(time * 0.16f + i * 2.1f);
                if (t < grown) q.spot(c[Math.round(t * (n - 1))], 0.34f * (1 - cut), hot, 0.9f);
            }
        });
    }

    /** Звідки тримає: рука, простягнута до другого. */
    private static Vec3d grip(MinecraftClient mc, Entity e, Entity other, float delta) {
        if (e == mc.player && mc.options.getPerspective().isFirstPerson()) return e.getCameraPosVec(delta).add(e.getRotationVec(delta).multiply(0.55)).add(Vec3d.fromPolar(0, e.getYaw(delta) + 90).multiply(0.3)).add(0, -0.42, 0);
        Vec3d at = middle(e, delta, 0.56), to = middle(other, delta, 0.56).subtract(at);
        return to.lengthSquared() < 0.01 ? at : at.add(to.normalize().multiply(0.42));
    }

    /** Карусель: справжній ланцюг від руки до пояса того, хто летить, а за ним у повітрі лишається чорна стрічка. */
    private static void swing(MinecraftClient mc, One o, float age, float left, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        Entity a = mc.world.getEntityById(o.d.entity()), b = mc.world.getEntityById((int) o.d.a());
        if (a == null || b == null) return;
        boolean own = a == mc.player && mc.options.getPerspective().isFirstPerson();
        Vec3d to = middle(b, delta, 0.5), from = own ? grip(mc, a, b, delta) : a.getLerpedPos(delta).add(0, a.getHeight() * 0.88, 0).add(to.subtract(a.getPos()).multiply(1, 0, 1).normalize().multiply(0.55));
        float grown = ease(age / 4), gone = ease(1 - left / 6);
        m.translate(from.x - cam.x, from.y - cam.y, from.z - cam.z);
        Vector3f d = to.subtract(from).toVector3f();
        int n = 14;
        float[][] path = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), k = sin(t * MathHelper.PI);
            path[i] = new float[]{d.x * t * grown, d.y * t * grown - k * (0.25f + 0.9f * gone), d.z * t * grown};
        }
        if (gone < 0.95f) Metal.draw(m, buffers, WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(from)), 1, q -> Forge.links(q, 2, new Forge.State(time, 1 - gone, 0, 0, 0, 0, 0, 0, 0, true, null), path, 2.1f * (1 - gone) + 0.1f));
        List<Vector3f> raw = new ArrayList<>();
        raw.add(d);
        for (Vec3d v : o.path) raw.add(v.subtract(from).toVector3f());
        if (raw.size() < 4) return;
        List<Vector3f> trail = round(raw, 4);
        int bits = trail.size();
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.1f, 1, q -> {
            q.sheet(3, 24, 2.4f, 0.7f, 0.06f, (s, t, out) -> {
                float x = t * (bits - 1.001f);
                int i = (int) x;
                float f = x - i, tall = 1.5f * (1 - t) * (1 - t * 0.35f);
                Vector3f u = trail.get(i), v = trail.get(Math.min(bits - 1, i + 1));
                out.set(u.x + (v.x - u.x) * f, u.y + (v.y - u.y) * f + (s - 0.5f) * tall + 0.08f * sin(t * 16 - time * 0.8f) * t, u.z + (v.z - u.z) * f);
            }, (s, t) -> (1 - t) * 0.85f * (1 - Math.abs(s - 0.5f) * 0.9f));
            for (int j = 0; j < 5; j++) {
                Vector3f[] p = new Vector3f[bits];
                float[] r = new float[bits];
                for (int i = 0; i < bits; i++) {
                    float t = i / (bits - 1f);
                    p[i] = new Vector3f(trail.get(i)).add(0.1f * sin(i * 0.25f + j * 2.2f), (j - 2) * 0.3f * (1 - 0.4f * t) + 0.12f * sin(i * 0.22f + time * 0.4f + j), 0.1f * cos(i * 0.25f + j * 1.7f));
                    r[i] = 0.05f * (1 - t) + 0.002f;
                }
                q.tube(p, r, 5, 0.97f, 0.3f, 0.2f);
            }
        });
    }

    /** Між місцями, де був щотік, - плавна крива, а не ламана. */
    private static List<Vector3f> round(List<Vector3f> p, int times) {
        List<Vector3f> all = new ArrayList<>();
        for (int i = 0; i + 1 < p.size(); i++) {
            Vector3f a = p.get(Math.max(0, i - 1)), b = p.get(i), c = p.get(i + 1), e = p.get(Math.min(p.size() - 1, i + 2));
            for (int k = 0; k < times; k++) {
                float t = k / (float) times, t2 = t * t, t3 = t2 * t;
                all.add(new Vector3f(a).mul(-0.5f * t3 + t2 - 0.5f * t).add(new Vector3f(b).mul(1.5f * t3 - 2.5f * t2 + 1)).add(new Vector3f(c).mul(-1.5f * t3 + 2 * t2 + 0.5f * t)).add(new Vector3f(e).mul(0.5f * t3 - 0.5f * t2)));
            }
        }
        all.add(p.get(p.size() - 1));
        return all;
    }

    /** У кого в руках не наша зброя, у того горять самі кулаки. */
    private static void hands(MinecraftClient mc, One o, float age, float left, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        if (!(mc.world.getEntityById(o.d.entity()) instanceof LivingEntity e) || !e.isAlive()) return;
        float k = ease(age / 8) * ease(left / 14);
        boolean own = e == mc.player && mc.options.getPerspective().isFirstPerson();
        if (!(e.getMainHandStack().getItem() instanceof ShadowWeaponItem) && !own) {
            float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw);
            Vec3d right = Vec3d.fromPolar(0, body + 90), ahead = Vec3d.fromPolar(0, body);
            for (int i = -1; i <= 1; i += 2) {
                Vec3d at = e.getLerpedPos(delta).add(right.multiply(0.42 * i)).add(ahead.multiply(0.1)).add(0, e.getHeight() * 0.4, 0);
                m.push();
                m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
                int seed = i;
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> Forge.blaze(q, new Forge.State(time + seed * 31, k, 0, 0, 0, 0, 0, 0, 0, true, null), 0.24f, 0.55f, 1));
                m.pop();
            }
        }
        if (own) return;
        Vec3d at = e.getLerpedPos(delta);
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        Forge.Skin s = Forge.skin(2);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            for (int i = 0; i < 12; i++) { // жарини здіймаються довкола
                float life = MathHelper.fractionalPart(time * 0.018f * (1 + rnd(i)) + rnd(i * 3)), w = i * 2.4f + life * 2, r = 0.5f + 0.3f * life;
                float[] p = {cos(w) * r, 0.2f + 2 * life, sin(w) * r};
                q.spot(p, 0.1f * k * (1 - life), s.glow(), k);
                q.spot(p, 0.035f * k, s.core(), k * (1 - life));
            }
        });
    }

    /** Чи горить зброя в його руках: 0..1. */
    static float burning(int entity, float delta) {
        float[] b = BURNS.get(entity);
        if (b == null) return 0;
        float age = clock - b[0] + delta;
        return ease(age / 8) * ease((b[1] - age) / 14);
    }

    /** Чорне сонце: темна куля, з-за якої б'є корона, і струмені, що стікаються до неї звідусіль. */
    private static void sun(float age, float left, float time, MatrixStack m, VertexConsumerProvider buffers, WorldRenderContext ctx) {
        float grow = ease(age / 16) * (left < 8 ? 0.25f + 0.75f * ease(left / 8) : 1), size = 1.55f * grow * (1 + 0.04f * sin(time * 0.5f)), wild = left < 14 ? 1.7f : 1;
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 0.35f, Forge.skin(2).glow(), 1, q -> {
            q.sheet(12, 20, 2, 1.6f, 0.02f, (s, t, o) -> {
                float v = s * MathHelper.PI, w = t * MathHelper.TAU + time * 0.02f, r = size * (1 + 0.03f * sin(w * 4 + time * 0.3f) * sin(v) + 0.025f * sin(v * 7 - time * 0.24f));
                o.set(sin(v) * cos(w) * r, cos(v) * r, sin(v) * sin(w) * r);
            }, (s, t) -> 1);
            for (int j = 0; j < 16; j++) { // усе довкола тягне досередини
                float life = MathHelper.fractionalPart(time * 0.022f * wild + rnd(j)), w = j * 2.4f, y = -1.6f + 2.6f * rnd(j * 7), out = 8.5f * (1 - life) * (1 - life) + size * 0.8f;
                int n = 9;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), f = out + t * 1.7f, a = w - 6 / (f + 1) + time * 0.012f;
                    p[i] = new Vector3f(cos(a) * f, y * Math.min(1, f / 5) - (f > 5 ? 0.12f * (f - 5) : 0), sin(a) * f);
                    r[i] = 0.075f * sin(0.2f + t * 2.7f) * grow * Math.min(1, (1 - life) * 6);
                }
                q.tube(p, r, 5, 0.95f, 0.4f, -0.1f);
            }
        });
        m.push();
        m.multiply(ctx.camera().getRotation());
        Forge.Skin s = Forge.skin(2);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            q.spot(new float[]{0, 0, 0}, size * 3.1f, s.glow(), 0.75f * grow);
            q.spot(new float[]{0, 0, 0}, size * 2.1f, s.edge(), 0.8f * grow);
            for (int i = 0; i < 34; i++) { // язики корони
                float w = i * MathHelper.TAU / 34 + 0.06f * sin(time * 0.09f + i), k = 0.5f + 0.5f * sin(time * 0.17f + i * 2.4f), r0 = size * 0.98f, r1 = size * (1.12f + 0.42f * k * wild);
                q.beam(new float[]{cos(w) * r0, sin(w) * r0, -0.02f}, new float[]{cos(w + 0.12f) * r1, sin(w + 0.12f) * r1, -0.02f}, 0.16f * grow, i % 3 == 0 ? s.core() : s.edge(), 0.8f * grow);
            }
        });
        m.pop();
    }

    /** Двоголовий: дві тіні по пояс зрослися в одному стовбурі й гупають навперемін. */
    private static void giant(MinecraftClient mc, One o, Vec3d at, float age, float left, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light) {
        float rise = ease(age / 20) * ease(left / 12), big = 2.75f, yaw = o.d.a(), hip = 1.35f * rise;
        if (rise < 0.03f) return;
        float a = (float) Math.toRadians(yaw);
        Vector3f right = new Vector3f(-cos(a), 0, -sin(a));
        AbstractClientPlayerEntity[] who = {mc.world.getEntityById(o.d.entity()) instanceof AbstractClientPlayerEntity p ? p : null, mc.world.getEntityById((int) o.d.b()) instanceof AbstractClientPlayerEntity q ? q : null};
        float first = blow(age, Duet.BLOWS[0]), second = blow(age, Duet.BLOWS[1]), last = blow(age, Duet.BLOWS[2]);
        Liquid.draw(m, buffers, light, time, 0.8f, 1, q -> {
            q.puddle(0, 0.03f, 0, 2.6f * rise, 0.95f);
            for (int j = 0; j < 11; j++) { // стовбур, з якого обидві ростуть
                float w = j * MathHelper.TAU / 11 + 0.2f * sin(time * 0.05f + j), wide = 1.35f + 0.25f * sin(j * 2.1f);
                int n = 9;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), f = wide * (1 - t) * (1 - t) + 0.62f * (1 - 0.35f * t), x = w + t * 0.9f + 0.1f * sin(time * 0.12f + t * 5 + j);
                    p[i] = new Vector3f(cos(x) * f * (1 + 0.5f * t * Math.abs(cos(x - a))), t * (hip + 0.75f) + 0.02f, sin(x) * f * (1 + 0.5f * t * Math.abs(sin(x - a))));
                    r[i] = (0.42f - 0.12f * t + 0.05f * sin(t * 8 - time * 0.3f + j)) * rise;
                }
                q.tube(p, r, 7, 0.98f, 0.98f, 0.06f);
            }
        });
        for (int i = 0; i < 2; i++) {
            if (who[i] == null) continue;
            float s = i == 0 ? 1 : -1;
            Likeness l = Likeness.of("giant" + i + who[i].getId(), mc.world, who[i].getGameProfile());
            l.sit = l.wave = l.alert = 0;
            l.right = i == 0 ? pick(first, last) : 0.75f * last;
            l.left = i == 1 ? pick(second, last) : 0.75f * last;
            m.push();
            m.translate(right.x * 0.62 * s, hip, right.z * 0.62 * s);
            m.multiply(RotationAxis.of(new Vector3f(-sin(a), 0, cos(a))).rotationDegrees(9 * s * -1));
            m.scale(big * rise, big * rise, big * rise);
            m.translate(0, -0.7, 0);
            l.stand(at.add(right.x * 0.62 * s, 0, right.z * 0.62 * s), yaw, yaw - 7 * s, 14 + 22 * Math.max(0, Math.max(l.right, l.left)));
            l.draw(m, buffers, cam, light, time, delta, 1, 0.75f, 0x4A3A74, 0xFFE2A8);
            m.pop();
        }
    }

    private static float pick(float a, float b) {
        return Math.abs(a) > Math.abs(b) ? a : b;
    }

    /** Замах і удар: -1 - кулак угорі, 1 - на землі. */
    private static float blow(float age, int at) {
        float t = age - at;
        if (t < -12 || t > 15) return 0;
        if (t < -3) return -ease((t + 12) / 8);
        if (t < 0.5f) return -1 + 2 * ease((t + 3) / 3.5f);
        return t < 6 ? 1 : 1 - ease((t - 6) / 9);
    }

    /** Двоє розминулись, і повітря між ними розійшлося навхрест. */
    private static void cross(One o, float age, float left, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float yaw = (float) Math.toRadians(o.d.a()), len = o.d.b(), out = ease((left) / 13);
        Vector3f dir = new Vector3f(-sin(yaw), 0, cos(yaw)), side = new Vector3f(cos(yaw), 0, sin(yaw));
        for (int k = 0; k < 2; k++) {
            float s = k == 0 ? 1 : -1, open = ease((age - k * 1.5f) / 3.2f);
            if (open <= 0) continue;
            int n = 19;
            Vector3f[] c = new Vector3f[n], up = new Vector3f[n];
            float[] wide = new float[n], thick = new float[n];
            float[][] line = new float[n][];
            for (int i = 0; i < n; i++) {
                float t = (i / (n - 1f) - 0.5f) * 2 * open, arch = 1 - t * t;
                c[i] = new Vector3f(dir).mul(t * len * 0.72f).add(new Vector3f(side).mul(t * s * len * 0.3f)).add(0, s * t * 1.15f + 0.35f * arch, 0);
                up[i] = new Vector3f(side).mul(0.75f * s).add(0, 0.66f, 0).normalize();
                wide[i] = (0.42f * arch * (0.35f + 0.65f * out) + 0.004f) * out;
                thick[i] = 0.07f * arch * out + 0.002f;
                line[i] = new float[]{c[i].x, c[i].y, c[i].z};
            }
            Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.3f, 1, q -> {
                q.blade(c, up, wide, thick, 0.98f, 0.12f);
                for (int j = 0; j < 9; j++) { // з рани капає
                    int i = 2 + j * 2 % (n - 4);
                    float f = MathHelper.clamp((age - 3 - j * 0.6f) / 14, 0, 1);
                    if (f > 0 && f < 1) q.drop(c[i].x + 0.1f * sin(j * 3), c[i].y - 0.2f - 2.1f * f * f, c[i].z + 0.1f * cos(j * 5), 0.09f * (1 - f) + 0.02f, 0.97f);
                }
            });
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
                for (int i = 1; i < n; i++) q.beam(line[i - 1], line[i], 0.3f * wide[i] / 0.42f + 0.02f, i % 2 == 0 ? Forge.skin(0).core() : Forge.skin(0).edge(), out);
            });
        }
        if (age < 9) Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> q.spot(new float[]{0, 0.35f, 0}, 3.2f * ease(age / 3) * (1 - age / 9), Forge.skin(0).core(), 1 - age / 9));
    }

    private static Vec3d storm(One o, float delta) {
        float a = (float) Math.toRadians(o.d.a());
        double run = (o.age + delta) * Duet.STORM_PACE;
        return new Vec3d(o.d.x() - Math.sin(a) * run, o.low, o.d.z() + Math.cos(a) * run);
    }

    /** Смерч удвох: чорні пасма, а в них кружляють уламки клинків. */
    private static void tornado(One o, float age, float left, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float grow = ease(age / 14) * ease(left / 9), high = 6.4f;
        boolean fire = o.d.b() > 0;
        Liquid.draw(m, buffers, light, time, 1, fire ? Forge.skin(2).glow() : Liquid.VIOLET, 1, q -> {
            q.puddle(0, 0.04f, 0, 2.3f * grow, 0.95f);
            for (int j = 0; j < 11; j++) {
                int n = 30;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), w = j * 0.571f - t * 8.6f + time * 0.46f + 0.35f * sin(time * 0.11f + t * 5); // закрут сталий, крутиться все разом
                    float wide = (0.42f + 2.5f * t * t + 0.16f * sin(time * 0.23f + t * 7 + j)) * grow, lean = 0.5f * sin(time * 0.06f + t * 2.6f) * t;
                    p[i] = new Vector3f(cos(w) * wide + lean, t * high * grow * (1 - 0.12f * (j % 3)), sin(w) * wide + 0.4f * cos(time * 0.05f + t * 2) * t);
                    r[i] = (0.17f * sin(0.35f + t * 2.6f) + 0.03f) * grow * (j % 2 == 0 ? 1 : 0.6f);
                }
                q.tube(p, r, 6, 0.97f, 0.5f, 0.12f);
            }
            for (int j = 0; j < 16; j++) { // уламки лез летять за годинниковою, кожен на своїй висоті
                float t = rnd(j * 5), w = j * 2.4f + time * (0.5f - 0.18f * t), f = (0.9f + 2.5f * t * t) * grow, y = (0.4f + t * high * 0.9f + 0.25f * sin(time * 0.1f + j)) * grow, spin = time * 0.3f + j;
                Vector3f at = new Vector3f(cos(w) * f, y, sin(w) * f), run = new Vector3f(-sin(w), 0.35f * sin(spin), cos(w)).normalize(), up = new Vector3f(cos(w) * sin(spin), cos(spin), sin(w) * sin(spin)).normalize();
                float l = 0.55f * grow;
                q.blade(new Vector3f[]{new Vector3f(run).mul(-l).add(at), new Vector3f(run).mul(-l * 0.2f).add(at), new Vector3f(run).mul(l).add(at)}, new Vector3f[]{up, up, up}, new float[]{0.03f, 0.13f * grow, 0.002f}, new float[]{0.012f, 0.03f, 0.002f}, 0.99f, 0.1f);
            }
        });
        Forge.Skin s = Forge.skin(fire ? 2 : 0);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            for (int j = 0; j < 14; j++) {
                float t = MathHelper.fractionalPart(rnd(j) + time * 0.012f), w = j * 2.4f + time * 0.45f, f = (0.6f + 2.6f * t * t) * grow;
                float[] a = {cos(w) * f, t * high * grow, sin(w) * f}, b = {cos(w - 0.35f) * f, t * high * grow - 0.12f, sin(w - 0.35f) * f};
                q.beam(a, b, 0.07f, s.edge(), 0.9f * grow * (1 - t));
                q.spot(a, 0.16f, s.core(), 0.8f * grow * (1 - t));
            }
        });
        if (fire) Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> Forge.blaze(q, new Forge.State(time, grow, 0, 0, 0, 0, 0, 0, 0, true, null), 2.1f, 3.4f, 1));
    }

    /** Земля стає дибки там, де зійшлися дві хвилі. */
    private static void anvil(One o, float age, float left, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        boolean fire = o.d.b() > 0;
        float up = ease(age / 4.5f) * (1 - ease((age - 9) / 22));
        Liquid.draw(m, buffers, light, time, 1, fire ? Forge.skin(2).glow() : Liquid.VIOLET, 1, q -> {
            q.puddle(0, 0.04f, 0, 3.4f * ease(age / 6) * ease(left / 12), 0.95f);
            for (int j = 0; j < 14; j++) {
                float ring = j == 0 ? 0 : j < 5 ? 0.75f : 1.75f, w = j * 2.4f, tall = (j == 0 ? 6.4f : j < 5 ? 4.3f : 2.4f) * up * (0.85f + 0.3f * rnd(j)), fall = ease((age - 9) / 20);
                int n = 10;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), f = ring * (1 + 0.55f * t * t) + fall * t * 1.3f;
                    p[i] = new Vector3f(cos(w) * f + 0.08f * sin(time * 0.4f + t * 6 + j), t * tall, sin(w) * f + 0.08f * cos(time * 0.37f + t * 5 + j));
                    r[i] = (j == 0 ? 0.55f : 0.3f) * (1 - 0.75f * t) * Math.min(1, up * 3) * (1 + 0.15f * sin(t * 9 - time * 0.6f + j)) + 0.004f;
                }
                q.tube(p, r, 7, 0.98f, 0.9f, 0.18f);
            }
            for (int j = 0; j < 22; j++) { // бризки
                float t = MathHelper.clamp(age / (16 + 9 * rnd(j)), 0, 1), w = j * 2.4f, f = (1 + 4 * rnd(j * 3)) * t, y = (5 + 4 * rnd(j * 7)) * t - 8.5f * t * t;
                if (t < 1 && y > 0) q.drop(cos(w) * f, y, sin(w) * f, 0.16f * (1 - 0.6f * t), 0.97f);
            }
        });
        if (age < 11) Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            float k = 1 - age / 11;
            Forge.Skin s = Forge.skin(fire ? 2 : 0);
            q.spot(new float[]{0, 1.2f, 0}, 6 * k, s.glow(), k);
            for (int i = 0; i < 12; i++) {
                float w = i * MathHelper.TAU / 12, f = 0.8f + age * 0.5f;
                q.beam(new float[]{cos(w) * f, 0.15f, sin(w) * f}, new float[]{cos(w) * (f + 1.4f), 0.15f, sin(w) * (f + 1.4f)}, 0.16f * k, s.edge(), k);
            }
        });
        if (fire) Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> Forge.blaze(q, new Forge.State(time, up, 0, 0, 0, 0, 0, 0, 0, true, null), 1.9f, 4.6f * up, 1));
    }

    // ---- На екрані ----

    private static final class Offer {
        final int who;
        final Skill skill;
        int left;
        final int total;

        Offer(int who, Skill skill, int left) {
            this.who = who;
            this.skill = skill;
            this.left = total = left;
        }
    }

    private static final List<Offer> OFFERS = new ArrayList<>();
    private static Offer lastOffer;
    private static float hint;
    private static Duet.Kind title;
    private static boolean perfect;
    private static int titleAge;

    /** Для перевірки: чи висить підказка й котрий удар щойно вийшов. */
    public static boolean offered() {
        return !OFFERS.isEmpty();
    }

    public static Duet.Kind shown() {
        return title;
    }

    static void receive(Net.Duo m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (m.kind() == Net.Duo.OFFER) {
            if (m.what() < 0 || m.what() >= Skill.values().length) return;
            OFFERS.removeIf(o -> o.who == m.who());
            OFFERS.add(lastOffer = new Offer(m.who(), Skill.values()[m.what()], m.left()));
            if (mc.player != null) mc.player.playSound(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 0.35f, 1.6f);
        } else {
            OFFERS.clear();
            if (mc.player == null || m.who() != mc.player.getId() && m.with() != mc.player.getId()) return;
            title = Duet.Kind.values()[Math.floorMod(m.what(), Duet.Kind.values().length)];
            perfect = m.left() == 1;
            titleAge = 0;
        }
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float time = mc.player.age + delta;
        if (title != null) title(ctx, w, h, titleAge + delta, time);
        if (hint <= 0.02f || lastOffer == null) return;
        Offer o = OFFERS.isEmpty() ? lastOffer : OFFERS.get(OFFERS.size() - 1);
        if (!(mc.world.getEntityById(o.who) instanceof PlayerEntity p)) return;
        List<int[]> can = new ArrayList<>(); // {кнопка, що вийде}
        for (int i = 0; i < SkillBar.SLOTS; i++) {
            Skill s = SkillBar.ready(i);
            Duet.Kind k = s == null ? null : Duet.Kind.of(o.skill, s);
            if (k != null) can.add(new int[]{i, k.ordinal()});
        }
        if (can.isEmpty()) return;
        float in = ease(hint), x = w / 2f + 22 + 10 * (1 - in), y = h / 2f - 12 - can.size() * 6, part = MathHelper.clamp((o.left - delta) / o.total, 0, 1);
        int alpha = (int) (255 * in) << 24;
        String who = p.getName().getString() + ": " + I18n.translate("skill.shadowself." + o.skill.id());
        float wide = Math.max(74, Type.BODY.width(who, 8.5f) + 34);
        for (int[] c : can) wide = Math.max(wide, Type.BODY.width(I18n.translate("duet.shadowself." + Duet.Kind.values()[c[1]].id()), 10) + 42);
        Shapes.pane(ctx, x, y, wide, 21 + can.size() * 13, time);
        ctx.draw();
        Shapes.ring(ctx, x + 12, y + 11, 4.5f, 6.5f, alpha | 0x2A1848);
        Shapes.arc(ctx, x + 12, y + 11, 4.5f, 6.5f, part, alpha | (part > 1 - Duet.PERFECT / (float) o.total ? 0xFFD98A : 0xB58AFF));
        Type.BODY.draw(ctx, who, x + 23, y + 14, 8.5f, alpha | 0xCDBBEE);
        for (int i = 0; i < can.size(); i++) {
            int[] c = can.get(i);
            float row = y + 27 + i * 13;
            String key = SkillBar.key(c[0]).getString();
            float kw = Math.max(9, Type.HEAD.width(key, 8) + 6);
            Shapes.ring(ctx, x + 12, row - 3, 0, 6, alpha | 0x3B2566);
            Shapes.ring(ctx, x + 12, row - 3, 5.2f, 6, alpha | 0xE9DBFF);
            Type.HEAD.centered(ctx, Type.HEAD.width(key, 8) > 10 ? key.substring(0, 1) : key, x + 12, row, 8, alpha | 0xFFFFFF);
            Type.BODY.draw(ctx, I18n.translate("duet.shadowself." + Duet.Kind.values()[c[1]].id()), x + 23, row, 10, alpha | 0xFFF0E4);
        }
    }

    /** Назва удару: виступає з чорнила, а в ідеальну мить золота. */
    private static void title(DrawContext ctx, int w, int h, float t, float time) {
        float in = ease(t / 5), out = ease((50 - t) / 12), a = in * out, size = 21 + 7 * (1 - in), y = h * 0.29f;
        if (a < 0.02f) return;
        String s = I18n.translate("duet.shadowself." + title.id());
        float half = Type.HEAD.width(s, size) / 2;
        int alpha = MathHelper.clamp((int) (255 * a), 4, 255) << 24;
        Shapes.stream(ctx, w / 2f - (half + 26) * in, y + 6, w / 2f + (half + 26) * in, y + 6, 3, 1.7f, perfect ? 0xFFB84A : 0x9A5CFF, time, a);
        Type.HEAD.shaded(ctx, s, w / 2f - half, y, size, alpha | (perfect ? 0xFFE0A0 : 0xF0E4FF));
        String under = I18n.translate(perfect ? "duet.shadowself.perfect" : "duet.shadowself.together");
        Type.BODY.centered(ctx, under, w / 2f, y + 19, 9.5f, alpha | (perfect ? 0xFFD98A : 0xBFA8EC));
    }
}
