package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowWeapon;

/** Ефекти особливих дій: іскри парирування, линва списа, мітка кинджала, удар рукавиць, душі коси, перетікання. */
final class SpecialFx {
    private SpecialFx() {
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

    private static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }

    /** Матриця вже стоїть у точці ефекту. */
    static void render(Net.Fx d, Entity e, float age, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float k = age / d.ticks();
        switch (d.kind()) {
            case Net.FX_PARRY -> parry(d, age, k, m, buffers);
            case Net.FX_MARK -> mark(d, e, age, time, m, buffers);
            case Net.FX_PUNCH -> punch(d, k, time, m, buffers, light);
            case Net.FX_MORPH -> morph(d, e, k, time, m, buffers, light);
            case Net.FX_AWAKEN -> awaken(d, age, k, time, m, buffers, light, e == MinecraftClient.getInstance().getCameraEntity() && MinecraftClient.getInstance().options.getPerspective().isFirstPerson());
            case Net.FX_SHOT -> shot(d, k, m, buffers);
            default -> {
            }
        }
    }

    /** Приціл лучника: тонка струна від ока до того місця, куди полетить стріла. Перед самим пострілом вона натягується й спалахує. */
    static void aim(ClientWorld w, Entity e, float age, float left, float time, float delta, int color, MatrixStack m, VertexConsumerProvider buffers) {
        if (e instanceof RiftShade s && s.windup() <= 0) return; // збили: приціл гасне
        Vec3d base = e.getLerpedPos(delta), eye = base.add(0, e.getStandingEyeHeight() - 0.12, 0), dir = Vec3d.fromPolar(e.getPitch(delta), e.getYaw(delta));
        Vec3d end = w.raycast(new RaycastContext(eye, eye.add(dir.multiply(28)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e)).getPos();
        float grow = ease(age / 8), lock = left < 9 ? 1 - left / 9 : 0, far = (float) end.distanceTo(eye) * grow, shake = (1 - lock) * 0.05f;
        Vec3d side = new Vec3d(-dir.z, 0, dir.x).normalize(), from = eye.subtract(base).add(dir.multiply(0.6));
        int n = 24;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), wave = sin(t * 17 - time * 0.9f) * shake * sin(t * MathHelper.PI), rise = cos(t * 13 - time * 0.7f) * shake * sin(t * MathHelper.PI);
            Vec3d at = from.add(dir.multiply(t * Math.max(0.2f, far - 0.6f))).add(side.multiply(wave));
            p[i] = new Vector3f((float) at.x, (float) at.y + rise, (float) at.z);
            r[i] = (0.011f + 0.02f * lock * lock) * (1 - 0.5f * t);
        }
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f + 1.5f * lock, color, 1, q -> q.tube(p, r, 5, 0.95f, 0.8f, 0.3f));
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int i = 0; i + 1 < n; i++) o.beam(v(p[i].x, p[i].y, p[i].z), v(p[i + 1].x, p[i + 1].y, p[i + 1].z), 0.07f + 0.12f * lock, color, 0.45f + 0.5f * lock);
            o.spot(v(p[n - 1].x, p[n - 1].y, p[n - 1].z), 0.3f + 0.3f * lock, color, 0.8f);
        });
    }

    /** Зірка спалаху й сніп іскор, що відлітають від леза. */
    private static void parry(Net.Fx d, float age, float k, MatrixStack m, VertexConsumerProvider buffers) {
        Forge.Skin s = Forge.skin(Math.round(d.b()));
        float yaw = d.a() * MathHelper.RADIANS_PER_DEGREE, rx = -cos(yaw), rz = -sin(yaw), fx = -sin(yaw), fz = cos(yaw), out = 1 - (1 - k) * (1 - k), fade = 1 - k * k;
        Metal.draw(m, buffers, Liquid.BRIGHT, fade, o -> {
            o.spot(v(0, 0, 0), 1.5f * (1 - k) + 0.2f, s.glow(), 1);
            o.spot(v(0, 0, 0), 0.6f * (1 - k), 0xFFFFFF, 1);
            for (int i = 0; i < 4; i++) { // чотирикутна зірка
                float a = 0.5f + i * MathHelper.HALF_PI, len = (i % 2 == 0 ? 0.95f : 0.5f) * (0.35f + 0.65f * out) * (1 - 0.5f * k), c = cos(a) * len, y = sin(a) * len;
                o.beam(v(0, 0, 0), v(rx * c, y, rz * c), 0.14f * (1 - k), s.core(), 1);
                o.beam(v(0, 0, 0), v(rx * c, y, rz * c), 0.34f * (1 - k), s.glow(), 0.8f);
            }
            float r = 0.15f + 0.95f * out;
            for (int i = 0; i < 24; i++) {
                float a = i * MathHelper.TAU / 24, b = a + MathHelper.TAU / 24;
                o.beam(v(rx * cos(a) * r, sin(a) * r, rz * cos(a) * r), v(rx * cos(b) * r, sin(b) * r, rz * cos(b) * r), 0.09f * (1 - k), s.edge(), 0.9f);
            }
            for (int i = 0; i < 18; i++) { // іскри падають дугами
                float a = i * 2.4f + (float) d.x() * 7, sp = 0.09f + 0.07f * Math.abs(sin(i * 7.7f)), t = age, t1 = Math.max(0, age - 1.1f);
                float side = cos(a) * sp, up = sin(a) * sp + 0.05f, on = 0.05f * sin(i * 3.1f);
                o.beam(v(rx * side * t1 + fx * on * t1, up * t1 - 0.008f * t1 * t1, rz * side * t1 + fz * on * t1), v(rx * side * t + fx * on * t, up * t - 0.008f * t * t, rz * side * t + fz * on * t), 0.035f * (1 - k) + 0.006f, i % 3 == 0 ? 0xFFFFFF : s.edge(), 1);
            }
        });
    }

    /** Знак над ціллю: кільце з трьома лезами, що повільно обертається й пульсує. */
    private static void mark(Net.Fx d, Entity e, float age, float time, MatrixStack m, VertexConsumerProvider buffers) {
        Forge.Skin s = Forge.skin(Math.round(d.b()));
        float in = ease(age / 7), left = Math.min(1, (d.ticks() - age) / 12), r = (e == null ? 0.62f : Math.max(0.5f, e.getWidth() * 0.75f)) * (1.9f - 0.9f * in), beat = 0.75f + 0.25f * sin(time * 0.35f);
        float y = e == null ? 0.06f : e.getHeight() * 0.55f, tall = e == null ? 0 : 0.35f;
        Metal.draw(m, buffers, Liquid.BRIGHT, left * in, o -> {
            int n = 30;
            for (int i = 0; i < n; i++) {
                float a = i * MathHelper.TAU / n + time * 0.05f, b = a + MathHelper.TAU / n;
                if (i % 10 > 6) continue;
                o.beam(v(cos(a) * r, y, sin(a) * r), v(cos(b) * r, y, sin(b) * r), 0.13f, s.glow(), beat);
                o.beam(v(cos(a) * r, y, sin(a) * r), v(cos(b) * r, y, sin(b) * r), 0.035f, s.core(), 1);
            }
            for (int i = 0; i < 3; i++) { // леза навколо
                float a = i * MathHelper.TAU / 3 - time * 0.09f, c = cos(a) * r * 1.12f, z = sin(a) * r * 1.12f, tx = -sin(a) * 0.05f, tz = cos(a) * 0.05f, low = y - 0.1f - tall, high = y + 0.12f + tall * 0.6f;
                o.face(v(c, low, z), v(c + tx, high - 0.08f, z + tz), v(c, high, z), v(c - tx, high - 0.08f, z - tz), s.mid(), 0.5f);
                o.beam(v(c, low, z), v(c, high, z), 0.12f, s.edge(), 0.9f * beat);
            }
            if (e != null) { // знак над головою, щоб ціль було видно здалеку
                float top = e.getHeight() + 0.42f + 0.05f * sin(time * 0.15f);
                o.beam(v(0, top + 0.22f, 0), v(0, top, 0), 0.2f, s.glow(), 1);
                o.spot(v(0, top, 0), 0.42f, s.edge(), beat);
            } else o.beam(v(0, 0, 0), v(0, 2.4f, 0), 0.35f, s.glow(), 0.45f * beat);
        });
    }

    /** Кулак проходить крізь повітря: кільця розлітаються вперед, з місця удару б'ють промені. */
    private static void punch(Net.Fx d, float k, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        int stage = (int) (d.b() / 100);
        float charge = (d.b() - stage * 100) / 10, yaw = d.a() * MathHelper.RADIANS_PER_DEGREE, rx = -cos(yaw), rz = -sin(yaw), fx = -sin(yaw), fz = cos(yaw), out = 1 - (1 - k) * (1 - k), size = 0.5f + 1.3f * charge;
        Forge.Skin s = Forge.skin(stage);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1 - k * k, o -> {
            o.spot(v(0, 0, 0), size * 2 * (1 - k), s.glow(), 1);
            for (int j = 0; j < 3; j++) {
                float r = size * (0.25f + out * (0.95f - 0.25f * j)), far = size * (0.25f + 1.5f * j * out);
                for (int i = 0; i < 26; i++) {
                    float a = i * MathHelper.TAU / 26, b = a + MathHelper.TAU / 26;
                    o.beam(v(fx * far + rx * cos(a) * r, sin(a) * r, fz * far + rz * cos(a) * r), v(fx * far + rx * cos(b) * r, sin(b) * r, fz * far + rz * cos(b) * r), 0.2f * size * (1 - k), s.glow(), 1 - 0.25f * j);
                }
            }
            for (int i = 0; i < 12; i++) {
                float a = i * 2.4f, wide = 0.55f * Math.abs(sin(i * 4.1f)) + 0.15f, l0 = size * out * 1.1f, l1 = size * (out * 2.2f + 0.3f);
                float x = rx * cos(a) * wide + fx, y = sin(a) * wide, z = rz * cos(a) * wide + fz;
                o.beam(v(x * l0, y * l0, z * l0), v(x * l1, y * l1, z * l1), 0.07f * (1 - k), s.edge(), 1);
            }
        });
        if (charge < 0.5f) return;
        Liquid.draw(m, buffers, light, time, 1.4f * (1 - k), WeaponRenderer.COLORS[stage % 4], 1, q -> {
            for (int i = 0; i < 14; i++) {
                float a = i * 2.4f, wide = 0.35f + 0.4f * Math.abs(sin(i * 3.3f)), far = size * out * (1 + 0.6f * Math.abs(sin(i * 9.1f)));
                q.drop((rx * cos(a) * wide + fx) * far, sin(a) * wide * far - 0.7f * k * k, (rz * cos(a) * wide + fz) * far, 0.09f * (1 - k), 0.97f);
            }
        });
    }

    /** Одна форма змивається з руки й закручується навколо тіла, доки з неї виростає інша. */
    private static void morph(Net.Fx d, Entity e, float k, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        int stage = Math.round(d.a());
        Forge.Skin s = Forge.skin(stage);
        float fade = 1 - k * k, out = ease(k * 1.6f), h = e.getHeight();
        Liquid.draw(m, buffers, light, time, 1.4f * fade, WeaponRenderer.COLORS[stage % 4], 1, q -> {
            for (int j = 0; j < 3; j++) {
                int n = 18;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), a = j * 2.09f + t * 4.4f + k * 7, far = 0.55f + 0.85f * out * (0.5f + 0.5f * t);
                    p[i] = new Vector3f(cos(a) * far, h * (0.12f + 0.75f * t) + 0.1f * sin(time * 0.6f + i), sin(a) * far);
                    r[i] = 0.085f * sin(0.15f + t * 2.85f) * fade + 0.002f;
                }
                q.tube(p, r, 6, 0.95f * fade, 0.95f * fade, 0.12f);
            }
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, fade, o -> {
            float r = 0.5f + 1.7f * out, y = h * 0.5f;
            for (int i = 0; i < 28; i++) {
                float a = i * MathHelper.TAU / 28, b = a + MathHelper.TAU / 28;
                o.beam(v(cos(a) * r, y, sin(a) * r), v(cos(b) * r, y, sin(b) * r), 0.14f * (1 - k), s.glow(), 0.9f);
            }
        });
    }

    /** Пробудження: стовп світла, уламки здіймаються з землі, кільця йдуть угору. */
    private static void awaken(Net.Fx d, float age, float k, float time, MatrixStack m, VertexConsumerProvider buffers, int light, boolean inside) {
        int stage = Math.round(d.a());
        Forge.Skin s = Forge.skin(stage);
        float in = ease(age / 8), left = Math.min(1, (d.ticks() - age) / 14);
        Liquid.draw(m, buffers, light, time, 1.1f * left, WeaponRenderer.COLORS[stage % 4], 1, q -> {
            q.puddle(0, 0.02f, 0, 2.2f * in * left, 0.96f);
            q.tendrils(0, 0.02f, 0, 1.5f * in, 2.4f * in * left, 7, 2.6f, 0.07f, 1);
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, left, o -> {
            if (!inside) { // зсередини стовп лише засліпив би
                o.beam(v(0, 0, 0), v(0, 6 * in, 0), 1.5f * (0.8f + 0.2f * sin(time * 0.7f)), s.glow(), 0.75f);
                o.beam(v(0, 0, 0), v(0, 6 * in, 0), 0.4f, s.core(), 0.55f);
            }
            for (int j = 0; j < 3; j++) {
                float t = (k * 2.2f + j * 0.33f) % 1, r = 1.7f - 0.9f * t, y = t * 3.2f;
                for (int i = 0; i < 26; i++) {
                    float a = i * MathHelper.TAU / 26, b = a + MathHelper.TAU / 26;
                    o.beam(v(cos(a) * r, y, sin(a) * r), v(cos(b) * r, y, sin(b) * r), 0.13f * (1 - t), s.edge(), 1 - t);
                }
            }
            for (int i = 0; i < 16; i++) { // уламки
                float t = (k * 1.5f + i * 0.0618f * 7) % 1, a = i * 2.4f + time * 0.03f, r = 0.8f + 0.6f * Math.abs(sin(i * 5f)), y = t * 3, size = 0.09f * (1 - 0.6f * t), tw = time * 0.12f + i, c = cos(a) * r, z = sin(a) * r;
                o.face(v(c, y + size * 1.8f, z), v(c + size * cos(tw), y, z + size * sin(tw)), v(c, y - size * 1.8f, z), v(c - size * cos(tw), y, z - size * sin(tw)), i % 2 == 0 ? s.mid() : s.edge(), 0.35f);
                o.spot(v(c, y, z), 0.3f, s.glow(), 0.6f * (1 - t));
            }
        });
    }

    /** Перетягнута стріла рве повітря. */
    private static void shot(Net.Fx d, float k, MatrixStack m, VertexConsumerProvider buffers) {
        float yaw = d.a() * MathHelper.RADIANS_PER_DEGREE, pitch = d.b() * MathHelper.RADIANS_PER_DEGREE;
        Vector3f f = new Vector3f(-sin(yaw) * cos(pitch), -sin(pitch), cos(yaw) * cos(pitch)), a = f.cross(Math.abs(f.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = f.cross(a, new Vector3f());
        float out = 1 - (1 - k) * (1 - k);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1 - k, o -> {
            for (int j = 0; j < 3; j++) {
                float far = j * 1.3f + out * 0.8f, r = (0.25f + 0.6f * out) * (1 - 0.22f * j);
                for (int i = 0; i < 22; i++) {
                    float w = i * MathHelper.TAU / 22, w1 = w + MathHelper.TAU / 22;
                    Vector3f p = new Vector3f(f).mul(far).add(new Vector3f(a).mul(cos(w) * r)).add(new Vector3f(b).mul(sin(w) * r)), n = new Vector3f(f).mul(far).add(new Vector3f(a).mul(cos(w1) * r)).add(new Vector3f(b).mul(sin(w1) * r));
                    o.beam(v(p.x, p.y, p.z), v(n.x, n.y, n.z), 0.12f * (1 - k), Forge.SKINS[0].edge(), 1);
                }
            }
        });
    }

    // ---- Те, що живе довше за один спалах ----

    /** Линва від руки до вістря, що встромилось у ціль. */
    static void tether(Net.Fx d, ClientWorld world, float age, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        Entity by = world.getEntityById(Math.round(d.a())), target = d.entity() == 0 ? null : world.getEntityById(d.entity());
        if (by == null || d.entity() != 0 && target == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean first = by == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson();
        float yaw = by.getYaw(delta) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-cos(yaw), 0, -sin(yaw)), from = by.getLerpedPos(delta).add(0, by.getHeight() * (first ? 0.74 : 0.62), 0).add(right.multiply(first ? 0.3 : 0.38)).add(by.getRotationVec(delta).multiply(first ? 0.9 : 0.5));
        Vec3d end = target != null ? target.getLerpedPos(delta).add(0, target.getHeight() * 0.5, 0) : new Vec3d(d.x(), d.y(), d.z());
        float fly = Math.min(1, age / 3), left = Math.min(1, (d.ticks() - age) / 3);
        Vec3d tip = from.lerp(end, fly);
        int stage = Math.round(d.b());
        Forge.Skin s = Forge.skin(stage);
        Vector3f a = from.subtract(cam).toVector3f(), b = tip.subtract(cam).toVector3f(), dir = new Vector3f(b).sub(a);
        float len = dir.length();
        if (len < 0.3f) return;
        dir.div(len);
        Vector3f side = dir.cross(Math.abs(dir.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), up = side.cross(dir, new Vector3f());
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.3f * left, WeaponRenderer.COLORS[stage % 4], 1, q -> {
            for (int j = 0; j < 2; j++) {
                int n = 20;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), w = t * len * 2.4f - time * 0.9f + j * MathHelper.PI, off = 0.055f * sin(t * MathHelper.PI) + 0.012f;
                    p[i] = new Vector3f(a).lerp(b, t).add(new Vector3f(side).mul(cos(w) * off)).add(new Vector3f(up).mul(sin(w) * off));
                    r[i] = 0.026f * left;
                }
                q.tube(p, r, 5, 0.97f, 0.97f, 0.2f);
            }
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, left, o -> {
            float[] p = v(b.x, b.y, b.z), base = v(b.x - dir.x * 0.55f, b.y - dir.y * 0.55f, b.z - dir.z * 0.55f);
            float[][] rim = new float[4][];
            for (int i = 0; i < 4; i++) {
                float w = i * MathHelper.HALF_PI, c = cos(w) * 0.11f, z = sin(w) * 0.045f;
                rim[i] = v(b.x - dir.x * 0.42f + side.x * c + up.x * z, b.y - dir.y * 0.42f + side.y * c + up.y * z, b.z - dir.z * 0.42f + side.z * c + up.z * z);
            }
            for (int i = 0; i < 4; i++) {
                o.face(rim[i], rim[(i + 1) % 4], p, p, i % 2 == 0 ? s.mid() : s.dark(), 0.1f);
                o.face(rim[i], rim[(i + 1) % 4], base, base, s.dark(), 0.1f);
                if (i % 2 == 0) o.beam(rim[i], p, 0.07f, s.edge(), 1);
            }
            o.beam(v(a.x, a.y, a.z), p, 0.16f, s.glow(), 0.55f);
            o.spot(p, 0.6f, s.glow(), 0.8f);
        });
    }

    /** Зібрані душі кружляють довкола того, хто тримає косу. */
    static void souls(ClientWorld world, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float time, float delta) {
        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            Net.Sync s = Net.CLIENT.get(p.getId());
            if (s == null || s.souls() == 0 || s.weapon() != ShadowWeapon.SCYTHE.ordinal() || p.isInvisible()) continue;
            Vec3d at = p.getLerpedPos(delta);
            boolean mine = p == MinecraftClient.getInstance().getCameraEntity() && MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
            int n = s.souls(), stage = ua.shadowself.ShadowWeaponItem.stage(p.getMainHandStack());
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            for (int i = 0; i < n; i++) {
                float a = time * 0.06f + i * MathHelper.TAU / n, r = mine ? 1.25f : 0.95f, y = p.getHeight() * (mine ? 0.42f : 0.62f) + 0.14f * sin(time * 0.09f + i * 1.7f);
                Vector3f c = new Vector3f(cos(a) * r, y, sin(a) * r), dir = new Vector3f(-sin(a), 0.1f * cos(time * 0.09f + i * 1.7f), cos(a));
                soul(m, buffers, c, dir, stage, time + i * 9, 0.75f);
            }
            m.pop();
        }
    }

    /** Душа: язик холодного полум'я з двома порожніми очима. */
    static void soul(MatrixStack m, VertexConsumerProvider buffers, Vector3f c, Vector3f dir, int stage, float time, float size) {
        Forge.Skin s = Forge.skin(stage);
        Vector3f d = new Vector3f(dir).normalize(), side = d.cross(new Vector3f(0, 1, 0), new Vector3f());
        if (side.lengthSquared() < 1e-3f) side.set(1, 0, 0);
        side.normalize();
        Vector3f up = side.cross(d, new Vector3f());
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            float[] last = null;
            for (int i = 0; i < 8; i++) {
                float t = i / 7f, w = sin(time * 0.35f - t * 5) * 0.09f * t * size;
                float[] p = v(c.x - d.x * t * 0.62f * size + side.x * w, c.y - d.y * t * 0.62f * size + 0.08f * t * size, c.z - d.z * t * 0.62f * size + side.z * w);
                if (last != null) {
                    o.beam(last, p, 0.3f * size * (1 - t) + 0.02f, s.glow(), 0.85f * (1 - 0.6f * t));
                    o.beam(last, p, 0.13f * size * (1 - t) + 0.01f, s.core(), 0.7f * (1 - t));
                }
                last = p;
            }
            o.spot(v(c.x, c.y, c.z), 0.55f * size, s.glow(), 0.9f);
            o.spot(v(c.x, c.y, c.z), 0.24f * size, s.core(), 1);
            for (int k = -1; k <= 1; k += 2) { // очі
                float ex = c.x + d.x * 0.08f * size + side.x * 0.045f * k * size + up.x * 0.02f, ey = c.y + d.y * 0.08f * size + up.y * 0.02f * size, ez = c.z + d.z * 0.08f * size + side.z * 0.045f * k * size, r = 0.022f * size;
                o.face(v(ex - side.x * r, ey, ez - side.z * r), v(ex + up.x * r * 1.5f, ey + up.y * r * 1.5f, ez + up.z * r * 1.5f), v(ex + side.x * r, ey, ez + side.z * r), v(ex - up.x * r * 1.5f, ey - up.y * r * 1.5f, ez - up.z * r * 1.5f), 0x05020A, 1);
            }
        });
    }
}
