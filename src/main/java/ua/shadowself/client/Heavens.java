package ua.shadowself.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Brolly;
import ua.shadowself.Lune;
import ua.shadowself.Net;
import ua.shadowself.Omen;
import ua.shadowself.ShadowData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Небо з норовом: місяць, що розплющив око, місячні промені, дощ, який летить угору, а ще ніжки під речами, що йдуть на свист. */
public final class Heavens {
    private static final class Beam {
        final Net.Moonbeam m;
        int age;

        Beam(Net.Moonbeam m) {
            this.m = m;
        }
    }

    private static final List<Beam> BEAMS = new ArrayList<>();
    /** Речі на ніжках: скільки ще їх малювати й наскільки вже встали. */
    private static final Map<Integer, float[]> LEGS = new HashMap<>();
    private static float seen, lastSeen, gazeX, gazeZ, lastX, lastZ;
    /** Скільки ніжок, дощових смуг і променів у останньому кадрі; чи намальовано око: для перевірки. */
    public static int legs, streaks, beams;
    public static boolean eye;

    private Heavens() {
    }

    static void clear() {
        BEAMS.clear();
        LEGS.clear();
        Omen.forget();
        seen = lastSeen = 0;
    }

    static void receive(Net.Omened m) {
        Omen.see(m.which(), m.start());
    }

    static void receive(Net.Moonbeam m) {
        if (BEAMS.size() < 60) BEAMS.add(new Beam(m));
    }

    static void receive(Net.Legs m) {
        for (int id : m.ids()) LEGS.computeIfAbsent(id, k -> new float[3])[2] = 14;
    }

    /** Чи бачить око саме мене. */
    private static boolean bare(MinecraftClient mc) {
        return mc.world.isSkyVisible(BlockPos.ofFloored(mc.player.getEyePos())) && !Brolly.open(mc.player) && (Net.flags(mc.player) & (ShadowData.PUDDLE | ShadowData.SPIRIT)) == 0;
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) return;
        BEAMS.removeIf(b -> ++b.age > b.m.warn() + b.m.life());
        LEGS.values().removeIf(a -> {
            a[0] = a[1];
            a[1] = MathHelper.clamp(a[1] + (--a[2] > 0 ? 0.14f : -0.2f), 0, 1);
            return a[2] <= 0 && a[1] <= 0;
        });
        lastSeen = seen;
        boolean on = Omen.MOON.on(mc.world);
        seen += ((on && Lune.looks(mc.world) && bare(mc) ? 1 : 0) - seen) * 0.14f;
        lastX = gazeX;
        lastZ = gazeZ;
        if (on) { // зіниця нишпорить, а тоді впирається просто в тебе
            float t = mc.world.getTime(), k = 1 - seen;
            float x = k * (0.34f * MathHelper.sin(t * 0.021f) + 0.2f * Math.signum(MathHelper.sin(t * 0.09f)) * MathHelper.sin(t * 0.013f)), z = k * 0.16f * MathHelper.sin(t * 0.034f + 1);
            gazeX += (x - gazeX) * 0.3f;
            gazeZ += (z - gazeZ) * 0.3f;
        }
        float rain = Omen.RAIN.depth(mc.world, 0);
        if (rain <= 0.02f) return;
        net.minecraft.util.math.random.Random r = mc.world.random;
        if (mc.player.age % 9 == 0) { // той самий дощ, тільки вищим голосом і просто з-під ніг
            double x = mc.player.getX() + r.nextInt(13) - 6, z = mc.player.getZ() + r.nextInt(13) - 6;
            int y = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
            boolean roof = y > mc.player.getEyeY() + 1;
            mc.world.playSound(x, y, z, roof ? SoundEvents.WEATHER_RAIN_ABOVE : SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, (roof ? 0.07f : 0.16f) * rain, 1.55f + 0.2f * r.nextFloat(), false);
        }
    }

    // ---- Колір неба ----

    /** Як міняється колір неба, хмар і далечі: дощ навпаки робить усе бірюзовим, а око - фіалковим. */
    public static Vec3d tone(ClientWorld w, Vec3d c, float delta, int kind) {
        float k = Omen.RAIN.depth(w, delta);
        if (k > 0) c = EclipseSky.dim(c, k * 0.62f, kind == 1 ? 0xA9CFCB : kind == 2 ? 0x7FA9A8 : 0x4F8C94);
        k = Omen.MOON.depth(w, delta) * (0.45f + 0.3f * Lune.lid(w, delta));
        if (k > 0) c = EclipseSky.dim(c, k, kind == 1 ? 0x4A3A78 : kind == 2 ? 0x2A1C48 : 0x1C1040);
        k = Omen.NAMES.depth(w, delta) * 0.6f; // ніч без імен вицвіла, мов стерта гумкою
        return k > 0 ? EclipseSky.dim(c, k, kind == 1 ? 0x5A5E70 : kind == 2 ? 0x2C2F3C : 0x23263A) : c;
    }

    // ---- Око ----

    private static final float FAR = 99;

    private static void put(BufferBuilder b, Matrix4f m, float x, float z, int c, float a) {
        b.vertex(m, x, -FAR, z).color(c >> 16 & 255, c >> 8 & 255, c & 255, MathHelper.clamp((int) (255 * a), 0, 255));
    }

    private static BufferBuilder begin() {
        return Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
    }

    private static void end(BufferBuilder b) {
        BuiltBuffer done = b.endNullable();
        if (done != null) BufferRenderer.drawWithGlobalProgram(done);
    }

    private static float noise(float x, float z) {
        int i = MathHelper.floor(x), k = MathHelper.floor(z);
        float u = x - i, v = z - k;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return MathHelper.lerp(v, MathHelper.lerp(u, Hide.hash(i, k, 5), Hide.hash(i + 1, k, 5)), MathHelper.lerp(u, Hide.hash(i, k + 1, 5), Hide.hash(i + 1, k + 1, 5)));
    }

    /** Поверхня місяця: моря, кратери й темніший край. q - відстань від центра у частках радіуса. */
    private static int ground(float x, float z) {
        float q = MathHelper.sqrt(x * x + z * z), n = 0.6f * noise(x * 3.1f + 9, z * 3.1f + 4) + 0.4f * noise(x * 7 + 2, z * 7 + 17), sea = MathHelper.clamp((n - 0.42f) * 4, 0, 1);
        int c = Brush.mixed(0xF2ECDC, 0xB9B2C6, sea);
        for (int i = 0; i < 7; i++) {
            float cx = (Hide.hash(i, 1, 31) - 0.5f) * 1.5f, cz = (Hide.hash(i, 2, 31) - 0.5f) * 1.5f, r = 0.07f + 0.1f * Hide.hash(i, 3, 31), d = MathHelper.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz)) / r;
            if (d < 1.25f) c = Brush.mixed(c, d > 0.85f ? 0xFFFBF0 : 0x948CA8, d > 0.85f ? 0.5f * (1 - Math.abs(d - 1.05f) * 5) : 0.4f);
        }
        return Brush.mixed(c, 0x6A5C92, MathHelper.clamp((q - 0.72f) * 2, 0, 0.55f));
    }

    public static void sky(Matrix4f view, float delta) {
        eye = false;
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        float k = Omen.MOON.depth(w, delta) * (1 - w.getRainGradient(delta));
        if (k <= 0.01f) return;
        eye = true;
        float time = w.getTime() % 720000 + delta, lid = Lune.lid(w, delta), hate = MathHelper.lerp(delta, lastSeen, seen), R = 5 + 13 * k * k * (3 - 2 * k) + 0.25f * MathHelper.sin(time * 0.04f);
        Matrix4f m = new Matrix4f(view).rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-90)).rotate(RotationAxis.POSITIVE_X.rotationDegrees(w.getSkyAngle(delta) * 360));
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        BufferBuilder b = begin();
        int halo = Brush.mixed(0x8A7AE0, 0xFF4A5A, hate), n = 72;
        for (int i = 0; i < n; i++) { // сяйво довкола: коли око відкрите, воно ширше й б'ється, мов серце
            float p = i * MathHelper.TAU / n, q = (i + 1) * MathHelper.TAU / n, far = R * (2.2f + 1.3f * lid + 0.18f * MathHelper.sin(time * (0.08f + 0.2f * hate)));
            ring(b, m, p, q, R * 0.96f, R * 1.25f, halo, 0.5f * k, 0.3f * k);
            ring(b, m, p, q, R * 1.25f, far, halo, 0.3f * k, 0);
        }
        end(b);
        RenderSystem.defaultBlendFunc();
        b = begin();
        int rows = 22, cols = 56;
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) for (int c = 0; c < 4; c++) { // сам місяць, більший, ніж мав би бути
            float r = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) rows, a = (j + (c >= 2 ? 1 : 0)) * MathHelper.TAU / cols, x = MathHelper.cos(a) * r, z = MathHelper.sin(a) * r;
            put(b, m, x * R, z * R, ground(x, z), k);
        }
        end(b);
        iris(m, R, lid, k, time, MathHelper.lerp(delta, lastX, gazeX), MathHelper.lerp(delta, lastZ, gazeZ), hate);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static void ring(BufferBuilder b, Matrix4f m, float p, float q, float r0, float r1, int c, float a0, float a1) {
        float cp = MathHelper.cos(p), sp = MathHelper.sin(p), cq = MathHelper.cos(q), sq = MathHelper.sin(q);
        put(b, m, cp * r0, sp * r0, c, a0);
        put(b, m, cp * r1, sp * r1, c, a1);
        put(b, m, cq * r1, sq * r1, c, a1);
        put(b, m, cq * r0, sq * r0, c, a0);
    }

    /** Розріз повік: x від -1 до 1, вертикальна половина розрізу. */
    private static float slit(float x) {
        return (float) Math.pow(Math.max(0, 1 - x * x), 0.8);
    }

    private static void iris(Matrix4f m, float R, float lid, float k, float time, float gx, float gz, float hate) {
        float wide = 0.78f * R, tall = 0.5f * R * lid, ease = lid * lid * (3 - 2 * lid);
        BufferBuilder b = begin();
        int cols = 64, rows = 30;
        if (lid > 0.01f) for (int i = 0; i < cols; i++) for (int j = 0; j < rows; j++) for (int c = 0; c < 4; c++) {
            float x = (i + (c >= 2 ? 1 : 0)) / (float) cols * 2 - 1, v = (j + (c == 1 || c == 2 ? 1 : 0)) / (float) rows * 2 - 1, z = v * slit(x) * tall;
            put(b, m, x * wide, z, white(x * wide / R, z / R, v, gx, gz, hate, time), k);
        }
        // Повіки: край розрізу товстий, темний, зверху складка, а на ньому вії
        for (int i = 0; i < cols; i++) {
            float x0 = i / (float) cols * 2 - 1, x1 = (i + 1f) / cols * 2 - 1;
            for (int s = -1; s <= 1; s += 2) {
                float z0 = s * slit(x0) * tall, z1 = s * slit(x1) * tall, t0 = (0.035f + 0.05f * slit(x0)) * R * s, t1 = (0.035f + 0.05f * slit(x1)) * R * s;
                strip(b, m, x0 * wide, z0 - t0 * 0.2f, x1 * wide, z1 - t1 * 0.2f, x1 * wide, z1 + t1, x0 * wide, z0 + t0, 0x140A22, 0.95f * k, 0x3A2A58, 0);
                strip(b, m, x0 * wide, z0 + t0 * 2.6f, x1 * wide, z1 + t1 * 2.6f, x1 * wide, z1 + t1 * 3.8f, x0 * wide, z0 + t0 * 3.8f, 0x5A4A78, 0.55f * k * ease, 0x5A4A78, 0);
            }
        }
        for (int i = 0; i < 17; i++) for (int s = -1; s <= 1; s += 2) {
            float x = (i + 0.5f) / 17 * 2 - 1, z = s * slit(x) * tall, len = R * (0.1f + 0.08f * (i % 2)) * (s > 0 ? 1.2f : 0.7f), lean = x * 0.5f, w = 0.022f * R, tip = 0.3f + 0.7f * ease;
            strip(b, m, x * wide - w, z, x * wide + w, z, x * wide + lean * len * 1.02f, z + s * len * tip, x * wide + lean * len, z + s * len * tip, 0x140A22, 0.9f * k, 0x140A22, 0.2f * k);
        }
        end(b);
        if (hate < 0.02f) return;
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        b = begin();
        for (int i = 0; i < 40; i++) ring(b, m, i * MathHelper.TAU / 40, (i + 1) * MathHelper.TAU / 40, 0, R * 0.9f, 0xFF3A4A, 0.5f * hate * lid * k, 0);
        end(b);
    }

    private static void strip(BufferBuilder b, Matrix4f m, float ax, float az, float bx, float bz, float cx, float cz, float dx, float dz, int in, float a0, int out, float a1) {
        put(b, m, ax, az, in, a0);
        put(b, m, bx, bz, in, a0);
        put(b, m, cx, cz, out, a1);
        put(b, m, dx, dz, out, a1);
    }

    /** Білок із судинами, райдужка з променями, вузька зіниця й відблиск. */
    private static int white(float x, float z, float v, float gx, float gz, float hate, float time) {
        float dx = x - gx, dz = z - gz, d = MathHelper.sqrt(dx * dx + dz * dz), a = (float) Math.atan2(dz, dx);
        int c = Brush.mixed(0xF6F0FF, 0xB7A4D8, MathHelper.clamp(Math.abs(v) * 1.1f - 0.35f + 0.5f * x * x, 0, 1));
        float vein = MathHelper.sin(a * 11 + 3 * MathHelper.sin(d * 14)) * MathHelper.clamp((d - 0.36f) * 4, 0, 1);
        c = Brush.mixed(c, 0xD0405A, MathHelper.clamp((vein - 0.7f) * (1.2f + 2 * hate), 0, 0.8f));
        float iris = 0.3f;
        if (d < iris * 1.08f) {
            float t = d / iris, ray = 0.5f + 0.5f * MathHelper.sin(a * 23 + 2 * MathHelper.sin(a * 7));
            int in = Brush.mixed(Brush.mixed(0xFFE9A8, 0x8A4DFF, t), 0xFF5A3A, 0.65f * hate), ring = 0x24104A;
            c = t > 0.94f ? Brush.mixed(ring, c, MathHelper.clamp((t - 0.94f) * 7, 0, 1)) : Brush.mixed(Brush.mixed(in, 0x3A1A80, 0.55f * ray * t), ring, MathHelper.clamp((t - 0.72f) * 4, 0, 1));
            float slit = 0.055f + 0.05f * (1 - hate) + 0.012f * MathHelper.sin(time * 0.15f), q = (dx / slit) * (dx / slit) + (dz / (iris * 0.84f)) * (dz / (iris * 0.84f));
            if (q < 1.3f) c = Brush.mixed(0x05030C, c, MathHelper.clamp((q - 0.8f) * 2, 0, 1));
        }
        float lx = dx + 0.1f, lz = dz - 0.12f;
        return Brush.mixed(0xFFFFFF, c, MathHelper.clamp((lx * lx + lz * lz) * 300 - 0.3f, 0, 1));
    }

    // ---- Дощ угору ----

    private static final RenderLayer RAIN = RenderLayer.getEntityTranslucent(Identifier.ofVanilla("textures/environment/rain.png"));

    /** Та сама завіса, що й у звичайного дощу, тільки візерунок повзе від землі до хмар. */
    static void rain(WorldRenderContext ctx) {
        streaks = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = ctx.tickCounter().getTickDelta(false), k = Omen.RAIN.depth(mc.world, delta);
        if (k <= 0.02f || mc.world == null || ctx.matrixStack() == null) return;
        Vec3d cam = ctx.camera().getPos();
        int cx = MathHelper.floor(cam.x), cy = MathHelper.floor(cam.y), cz = MathHelper.floor(cam.z), far = Quality.light() ? 5 : 10;
        var own = mc.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer out = own.getBuffer(RAIN);
        MatrixStack.Entry e = ctx.matrixStack().peek();
        Matrix4f m = e.getPositionMatrix();
        BlockPos.Mutable b = new BlockPos.Mutable();
        float time = mc.world.getTime() % 48000 + delta;
        for (int z = cz - far; z <= cz + far; z++) for (int x = cx - far; x <= cx + far; x++) {
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z), low = Math.max(cy - far, top), high = Math.max(cy + far, top);
            if (low >= high) continue;
            float dx = x + 0.5f - (float) cam.x, dz = z + 0.5f - (float) cam.z, d = MathHelper.sqrt(dx * dx + dz * dz), show = (1 - d * d / (far * far)) * 0.55f * k;
            if (show <= 0.01f || d < 0.05f) continue;
            float sx = -dz / d * 0.5f, sz = dx / d * 0.5f, rnd = Hide.hash(x, z, 3), h = (time + 31 * rnd) / 32 * (2.1f + rnd), u = rnd > 0.5f ? 0.5f : 0;
            int light = WorldRenderer.getLightmapCoordinates(mc.world, b.set(x, MathHelper.clamp(cy, low, high), z)), c = (int) (255 * Math.min(1, show)) << 24 | 0xCFF4F2;
            float y0 = (float) (low - cam.y), y1 = (float) (high - cam.y), v0 = low * 0.25f % 64 + h, v1 = v0 + (high - low) * 0.25f;
            rain(out, m, e, dx - sx, y0, dz - sz, c, u, v0, light);
            rain(out, m, e, dx + sx, y0, dz + sz, c, u + 0.5f, v0, light);
            rain(out, m, e, dx + sx, y1, dz + sz, c & 0xFFFFFF | (int) (110 * Math.min(1, show)) << 24, u + 0.5f, v1, light);
            rain(out, m, e, dx - sx, y1, dz - sz, c & 0xFFFFFF | (int) (110 * Math.min(1, show)) << 24, u, v1, light);
            streaks++;
        }
        own.draw(RAIN);
        float show = Math.min(1, k);
        ctx.matrixStack().push();
        Metal.draw(ctx.matrixStack(), own, Liquid.BRIGHT, 1, o -> { // краплі зблизька: відриваються від землі, світлі, хвостиком донизу
            for (int i = 0; i < Quality.cut(110, 24); i++) {
                float t = time * (0.011f + 0.007f * Hide.hash(i, 4, 21)) + Hide.hash(i, 5, 21), run = MathHelper.fractionalPart(t);
                int turn = (int) Math.floor(t);
                double x = Math.floor(cam.x / 16) * 16 + 16 * Hide.hash(i, turn, 22), z = Math.floor(cam.z / 16) * 16 + 16 * Hide.hash(i, turn, 23);
                x += 16 * Math.round((cam.x - x) / 16); // найближча з однакових, тож дощ іде з тобою
                z += 16 * Math.round((cam.z - z) / 16);
                int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
                double y = top + run * run * 15;
                if (Math.abs(top - cam.y) > 24) continue;
                float px = (float) (x - cam.x), py = (float) (y - cam.y), pz = (float) (z - cam.z), a = show * MathHelper.clamp(run * 12, 0, 1) * (1 - run);
                o.beam(new float[]{px, py - 0.1f - 0.5f * run, pz}, new float[]{px, py, pz}, 0.035f, 0x8FD8D4, 0.6f * a);
                o.spot(new float[]{px, py, pz}, 0.1f, 0xE4FFFC, 0.9f * a);
            }
        });
        ctx.matrixStack().pop();
        own.draw();
    }

    private static void rain(VertexConsumer out, Matrix4f m, MatrixStack.Entry e, float x, float y, float z, int c, float u, float v, int light) {
        out.vertex(m, x, y, z).color(c).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, 0, 1, 0);
    }

    // ---- Промені й ніжки ----

    static void render(WorldRenderContext ctx) {
        legs = beams = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (BEAMS.isEmpty() && LEGS.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        float delta = ctx.tickCounter().getTickDelta(false);
        for (Beam b : BEAMS) {
            if (cam.squaredDistanceTo(b.m.x(), b.m.y(), b.m.z()) > 72 * 72) continue;
            beams++;
            m.push();
            m.translate(b.m.x() - cam.x, b.m.y() - cam.y, b.m.z() - cam.z);
            beam(b, b.age + delta, m, ctx);
            m.pop();
        }
        for (Map.Entry<Integer, float[]> a : LEGS.entrySet()) {
            Entity e = mc.world.getEntityById(a.getKey());
            if (!(e instanceof ItemEntity i) || i.squaredDistanceTo(cam) > 48 * 48) continue;
            legs++;
            Vec3d at = i.getLerpedPos(delta);
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            feet(i, MathHelper.lerp(delta, a.getValue()[0], a.getValue()[1]), i.age + delta, m, ctx, WorldRenderer.getLightmapCoordinates(mc.world, i.getBlockPos()));
            m.pop();
        }
    }

    /** Спершу земля світлішає, тоді падає стовп. Розбита сльоза лишає озерце місячного світла. */
    private static void beam(Beam b, float age, MatrixStack m, WorldRenderContext ctx) {
        float r = b.m.r(), warn = b.m.warn(), life = b.m.life(), t = (age - warn) / life;
        boolean pool = life > 60;
        float near = MathHelper.clamp(age / Math.max(1, warn), 0, 1), fade = t < 0 ? 1 : pool ? MathHelper.clamp((1 - t) * 8, 0, 1) : 1 - t;
        Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, ctx.world(), new BlockPos.Mutable(), new Vec3d(b.m.x(), b.m.y(), b.m.z()), ctx.camera().getPos(), r, 0, 180, 0xEAF2FF, (t < 0 ? 0.35f + 0.65f * near : 1) * fade, 0.16f);
        if (!pool && t < 0) Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, ctx.world(), new BlockPos.Mutable(), new Vec3d(b.m.x(), b.m.y(), b.m.z()), ctx.camera().getPos(), r * (0.15f + 0.85f * near), 0, 180, 0xBFD0FF, 0.8f, 0.1f);
        if (pool) for (int i = 1; i <= 7; i++) Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, ctx.world(), new BlockPos.Mutable(), new Vec3d(b.m.x(), b.m.y(), b.m.z()), ctx.camera().getPos(), r * (i - 0.5f) / 7 * near, 0, 180, 0x9DB4F0, fade * (0.3f + 0.08f * MathHelper.sin(age * 0.11f - i)), 1.9f * r / 7); // озерце суцільного світла лежить на землі
        Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
            if (pool) {
                float breath = 0.85f + 0.15f * MathHelper.sin(age * 0.09f);
                for (int i = 0; i < 26; i++) {
                    float q = MathHelper.fractionalPart(age * 0.011f + Hide.hash(i, 1, 9)), a = Hide.hash(i, 2, 9) * MathHelper.TAU, d = r * 0.95f * MathHelper.sqrt(Hide.hash(i, 3, 9));
                    o.spot(new float[]{MathHelper.cos(a) * d, 2.4f * q, MathHelper.sin(a) * d}, 0.07f + 0.08f * Hide.hash(i, 4, 9), i % 3 == 0 ? 0xFFF6DA : 0xCFE0FF, 0.8f * fade * MathHelper.sin(q * MathHelper.PI));
                }
                for (int i = 0; i < 9; i++) { // тонкі струни світла по колу, а не суцільна стіна
                    float a = i * MathHelper.TAU / 9 + age * 0.006f, d = r * (0.35f + 0.6f * Hide.hash(i, 5, 9));
                    o.beam(new float[]{MathHelper.cos(a) * d, 0, MathHelper.sin(a) * d}, new float[]{MathHelper.cos(a) * d, 5 + 4 * Hide.hash(i, 6, 9), MathHelper.sin(a) * d}, 0.5f, 0xB8CCFF, 0.16f * fade * near * breath);
                }
                return;
            }
            float[] low = {0, 0, 0}, high = {0, 46, 0};
            if (t < 0) {
                o.beam(low, high, 0.14f + 0.2f * near, 0xCFE0FF, 0.15f + 0.3f * near);
                o.spot(new float[]{0, 0.1f, 0}, r * 1.6f * near, 0xCFE0FF, 0.35f * near);
                return;
            }
            float w = r * 2.1f * (1 - 0.55f * t);
            o.beam(low, high, w, 0xBFD2FF, 0.95f * fade);
            o.beam(low, high, w * 0.45f, 0xFFFFFF, fade);
            for (int i = 0; i < 7; i++) {
                float a = i * MathHelper.TAU / 7 + age * 0.05f, d = r * 0.8f;
                o.beam(new float[]{MathHelper.cos(a) * d, 0, MathHelper.sin(a) * d}, new float[]{MathHelper.cos(a) * d, 22 - 2 * i, MathHelper.sin(a) * d}, 0.22f * fade, 0xE4ECFF, 0.6f * fade);
            }
            o.spot(new float[]{0, 0.3f, 0}, r * 3.2f, 0xDCE6FF, fade);
        });
    }

    /** Дві куці ніжки в черевичках, дві ручки й очі попереду: річ поспішає додому. */
    private static void feet(ItemEntity i, float up, float time, MatrixStack m, WorldRenderContext ctx, int light) {
        if (up < 0.02f) return;
        Vec3d v = i.getVelocity();
        float speed = (float) Math.min(1, v.horizontalLength() * 6), yaw = (float) Math.atan2(v.x, v.z), step = time * 0.95f + i.getId();
        if (v.horizontalLengthSquared() < 1e-4) yaw = i.getId();
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
        m.scale(up, up, up);
        Liquid.draw(m, ctx.consumers(), light, time, 0.7f, 1, q -> {
            for (int s = -1; s <= 1; s += 2) {
                float a = MathHelper.sin(step + (s > 0 ? MathHelper.PI : 0)) * speed, lift = Math.max(0, MathHelper.cos(step + (s > 0 ? MathHelper.PI : 0))) * speed * 0.08f;
                Vector3f hip = new Vector3f(s * 0.07f, 0.24f, 0), knee = new Vector3f(s * 0.085f, 0.13f + lift, 0.05f + 0.05f * a), foot = new Vector3f(s * 0.08f, 0.03f + lift, 0.12f * a);
                q.tube(new Vector3f[]{hip, knee, foot}, new float[]{0.022f, 0.02f, 0.022f}, 6, 1, 1, 0.1f);
                q.orb(foot.x, foot.y + 0.005f, foot.z + 0.035f, 0.036f, 1);
                float b = MathHelper.sin(step * 1.1f + (s > 0 ? 0 : MathHelper.PI));
                q.tube(new Vector3f[]{new Vector3f(s * 0.14f, 0.36f, 0), new Vector3f(s * 0.23f, 0.36f + 0.05f * b, 0.02f), new Vector3f(s * 0.25f, 0.45f + 0.06f * b, 0.05f)}, new float[]{0.015f, 0.014f, 0.022f}, 6, 1, 1, 0.1f);
            }
        });
        boolean blink = (time + i.getId() * 7) % 64 < 4;
        Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
            for (int s = -1; s <= 1; s += 2) o.spot(new float[]{s * 0.06f, 0.44f, 0.15f}, blink ? 0.03f : 0.1f, 0xFFE2A0, 1);
        });
        m.pop();
    }

    // ---- На екрані ----

    /** Око вгорі екрана: показує, коли гляне, скільки ще дивитиметься і чи бачить тебе просто зараз. */
    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || mc.options.hudHidden) return;
        float k = Omen.MOON.depth(mc.world, delta);
        if (k <= 0.02f) return;
        float lid = Lune.lid(mc.world, delta), hate = MathHelper.lerp(delta, lastSeen, seen), x = ctx.getScaledWindowWidth() / 2f, y = 26 - 40 * (1 - k), w = 17, time = mc.player.age + delta;
        int next = Lune.next(mc.world);
        boolean safe = !bare(mc), soon = next > 0 && next < 30;
        int hue = hate > 0.3f ? 0xFF5A6A : safe ? 0x9CF0C8 : 0xD8CCFF;
        ctx.draw();
        Shapes.ring(ctx, x, y, 0, 27, 0xB0100820, 0x00100820);
        Shapes.ring(ctx, x, y, 20, 22.4f, 0xFF1C1034);
        float part = next > 0 ? MathHelper.clamp((next - delta) / 138f, 0, 1) : MathHelper.clamp((-next - delta) / 96f, 0, 1);
        Shapes.arc(ctx, x, y, 20, 22.4f, part, soon && mc.player.age % 8 < 4 ? 0xFFFFFFFF : 0xFF000000 | (next < 0 ? 0xFF5A6A : hue));
        int cols = 34;
        for (int i = 0; i < cols; i++) { // саме око колонками: повіка опускається, райдужка лишається на місці
            float u = (i + 0.5f) / cols * 2 - 1, h = slit(u) * (0.9f + 9.4f * lid), px = x + u * w, off = (u * w - 2 * MathHelper.lerp(delta, lastX, gazeX)) / 6.6f;
            fill(ctx, px, y, h + 1.5f, w * 2 / cols, 0xFF0C0618);
            fill(ctx, px, y, h, w * 2 / cols, Brush.mixed(0xF4EEFF, 0xB09CD0, Math.abs(u)) | 0xFF000000);
            if (Math.abs(off) < 1) {
                float r = 6.6f * MathHelper.sqrt(1 - off * off);
                fill(ctx, px, y, Math.min(h, r), w * 2 / cols, 0xFF000000 | Brush.mixed(hate > 0.3f ? 0xFF6A4A : 0xA06CFF, 0x24104A, off * off));
                if (Math.abs(off) < 0.24f) fill(ctx, px, y, Math.min(h, r * 0.86f), w * 2 / cols, 0xFF07040E);
            }
        }
        ctx.draw();
        if (hate > 0.05f) Shapes.ring(ctx, x, y, 22, 30 + 2 * MathHelper.sin(time * 0.6f), (int) (150 * hate) << 24 | 0xFF3A4A, 0x00FF3A4A);
    }

    private static void fill(DrawContext ctx, float x, float y, float half, float wide, int color) {
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(x - wide / 2, y - half, 0);
        m.scale(wide + 0.05f, half * 2, 1);
        ctx.fill(0, 0, 1, 1, color);
        m.pop();
    }

    /** Намистина Лічильника: золота кулька з діркою, котиться. */
    static void bead(MatrixStack m, net.minecraft.client.render.VertexConsumerProvider buffers, Vector3f dir, float time, int light) {
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(dir.x, dir.z)));
        m.multiply(RotationAxis.POSITIVE_X.rotation(time * 1.15f));
        Metal.draw(m, buffers, light, 1, o -> {
            int rows = 8, cols = 14;
            float r = 0.25f;
            for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
                float a0 = (0.1f + 0.8f * i / rows) * MathHelper.PI, a1 = (0.1f + 0.8f * (i + 1) / rows) * MathHelper.PI, w0 = j * MathHelper.TAU / cols, w1 = (j + 1) * MathHelper.TAU / cols;
                int c = j % 7 == 0 ? 0x8C5A1A : i == 0 || i == rows - 1 ? 0xFFF0B8 : 0xE8A83A;
                o.face(ball(r, a0, w0), ball(r, a0, w1), ball(r, a1, w1), ball(r, a1, w0), c, c, c, c, 0.3f, 0, Forge.STEEL, null);
            }
            o.spot(new float[]{0, 0, 0}, 1.05f, 0xFFC94A, 0.6f);
        });
        m.pop();
    }

    private static float[] ball(float r, float a, float w) { // вісь отвору лежить упоперек руху
        return new float[]{MathHelper.cos(a) * r * 0.82f, MathHelper.sin(a) * MathHelper.cos(w) * r, MathHelper.sin(a) * MathHelper.sin(w) * r};
    }
}
