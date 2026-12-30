package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Calm;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.Relief;
import ua.shadowself.ShadowEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Жива мапа на землі: тінь повторює рельєф довкілля. Гладка рідка поверхня в кольорах справжніх блоків, рівні висоти світяться лініями,
 * краї стікають у калюжу, а моби бігають краплями там, де вони є насправді.
 */
public final class Terrain {
    private static final int MOST = 64;

    private static final class Chart {
        Relief.Spot spot;
        int n, step, row;
        /** Висоти й кольори клітин; кого не дістати ногами з місця, де стоїш, - тьмяніше. */
        int[] high;
        int[] tone;
        boolean[] near;
        /** Готова поверхня: по вісім чисел на вершину - x, y, z, відстань від середини, колір, нормаль. */
        float[] skin = new float[0], lines = new float[0];
        int skins, line;
        float open, lastOpen;
        boolean going;

        int at(int i, int j) {
            return i < 0 || j < 0 || i >= n || j >= n ? Relief.NONE : high[i * n + j];
        }

        /** Висота для погляду на мапу: у світових координатах. */
        int world(int x, int z) {
            return at(Math.floorDiv(x - spot.mid().getX() + spot.radius(), step), Math.floorDiv(z - spot.mid().getZ() + spot.radius(), step));
        }
    }

    private static final Map<Integer, Chart> ALL = new HashMap<>();
    private static Vec3d aim;
    private static LivingEntity who;
    /** Скільки клітин і скільки крапель було на мапі: для перевірки. */
    public static int cells, dots;

    private Terrain() {
    }

    static void clear() {
        ALL.clear();
        aim = null;
        who = null;
    }

    static void receive(MinecraftClient mc, Net.Chart m) {
        Chart old = ALL.get(m.spot().owner());
        if (!m.on()) {
            if (old != null) old.going = true;
            return;
        }
        Chart now = new Chart();
        now.spot = m.spot();
        now.step = Math.max(1, (int) Math.ceil(m.spot().radius() * 2 / (float) MOST));
        now.n = m.spot().radius() * 2 / now.step + 1;
        now.high = new int[now.n * now.n];
        now.tone = new int[now.n * now.n];
        now.near = new boolean[now.n * now.n];
        if (old != null && old.spot.at().equals(m.spot().at())) now.open = now.lastOpen = Math.min(0.35f, old.open); // перегорнули інший бік
        ALL.put(m.spot().owner(), now);
        if (mc.world == null) return;
        for (int i = 0; i < now.n; i++) sample(mc.world, now, i);
        build(now);
    }

    /** Чи дивиться гравець на мапу просто зараз. */
    static boolean aims() {
        return aim != null;
    }

    // ---- Зняти рельєф ----

    private static void sample(ClientWorld w, Chart m, int i) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        Relief.Spot s = m.spot;
        int r = s.radius();
        for (int j = 0; j < m.n; j++) {
            int dx = i * m.step - r, dz = j * m.step - r, x = s.mid().getX() + dx, z = s.mid().getZ() + dz, k = i * m.n + j;
            if (dx * dx + dz * dz > r * r || !w.isChunkLoaded(x >> 4, z >> 4)) {
                m.high[k] = Relief.NONE;
                continue;
            }
            int h = Relief.floor(w, b, x, z, s.deep(), s.mid().getY());
            m.high[k] = h;
            if (h == Relief.NONE) continue;
            BlockState state = w.getBlockState(b.set(x, h - 1, z));
            int c = state.getMapColor(w, b).color;
            if (state.getFluidState().isIn(FluidTags.WATER)) c = 0x3E8CC8;
            else if (state.getFluidState().isIn(FluidTags.LAVA)) c = 0xFF7A20;
            m.tone[k] = c == 0 ? 0x5A4A78 : c;
        }
    }

    private static float corner(Chart m, int i, int j) {
        float sum = 0;
        int n = 0;
        for (int a = -1; a <= 0; a++) for (int c = -1; c <= 0; c++) {
            int h = m.at(i + a, j + c);
            if (h == Relief.NONE) continue;
            sum += h;
            n++;
        }
        return n == 0 ? Float.NaN : sum / n;
    }

    private static int tint(int c, float k, boolean lit) {
        int out = 0;
        int[] ink = {0x2A, 0x1C, 0x46};
        for (int q = 0; q < 3; q++) {
            int v = c >> 16 - 8 * q & 255;
            float t = lit ? v : MathHelper.lerp(0.46f, v, ink[q] * 1.7f);
            out = out << 8 | MathHelper.clamp((int) (t * k), 0, 255);
        }
        return out;
    }

    private static void put(Chart m, float x, float y, float z, int color, float nx, float ny, float nz) {
        if (m.skins + 8 > m.skin.length) m.skin = java.util.Arrays.copyOf(m.skin, Math.max(8192, m.skin.length * 2));
        float[] v = m.skin;
        v[m.skins++] = x;
        v[m.skins++] = y;
        v[m.skins++] = z;
        v[m.skins++] = MathHelper.sqrt(x * x + z * z) / Relief.HALF;
        v[m.skins++] = Float.intBitsToFloat(color);
        v[m.skins++] = nx;
        v[m.skins++] = ny;
        v[m.skins++] = nz;
    }

    /** Чим можна дійти з місця, де лежить мапа: для печер. */
    private static void walk(Chart m) {
        java.util.Arrays.fill(m.near, false);
        int c = m.spot.radius() / m.step, start = -1;
        for (int r = 0; r < 4 && start < 0; r++) for (int a = -r; a <= r && start < 0; a++) for (int b = -r; b <= r && start < 0; b++) {
            int h = m.at(c + a, c + b);
            if (h != Relief.NONE && Math.abs(h - m.spot.mid().getY()) <= 2) start = (c + a) * m.n + c + b;
        }
        if (start < 0) return;
        int[] queue = new int[m.n * m.n];
        int from = 0, to = 0;
        queue[to++] = start;
        m.near[start] = true;
        while (from < to) {
            int k = queue[from++], i = k / m.n, j = k % m.n;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int h = m.at(i + d[0], j + d[1]), q = (i + d[0]) * m.n + j + d[1];
                if (h == Relief.NONE || m.near[q] || Math.abs(h - m.high[k]) > 2 * m.step) continue;
                m.near[q] = true;
                queue[to++] = q;
            }
        }
    }

    private static void build(Chart m) {
        Relief.Spot s = m.spot;
        m.skins = m.line = 0;
        if (s.deep()) walk(m);
        float unit = s.scale() * m.step, from = (-s.radius() - 0.5f * m.step) * s.scale();
        float[] tops = new float[(m.n + 1) * (m.n + 1)];
        for (int i = 0; i <= m.n; i++) for (int j = 0; j <= m.n; j++) tops[i * (m.n + 1) + j] = corner(m, i, j);
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, count = 0;
        for (int i = 0; i < m.n; i++) for (int j = 0; j < m.n; j++) {
            int h = m.high[i * m.n + j];
            if (h == Relief.NONE) continue;
            low = Math.min(low, h);
            high = Math.max(high, h);
            count++;
        }
        cells = count;
        if (count == 0) return;
        int gap = high - low > 26 ? 6 : high - low > 11 ? 3 : 2;
        for (int i = 0; i < m.n; i++) for (int j = 0; j < m.n; j++) {
            int k = i * m.n + j;
            if (m.high[k] == Relief.NONE) continue;
            float x0 = from + i * unit, x1 = x0 + unit, z0 = from + j * unit, z1 = z0 + unit;
            float[] h = {tops[i * (m.n + 1) + j], tops[(i + 1) * (m.n + 1) + j], tops[(i + 1) * (m.n + 1) + j + 1], tops[i * (m.n + 1) + j + 1]};
            float[] xs = {x0, x1, x1, x0}, zs = {z0, z0, z1, z1}, ys = new float[4];
            for (int q = 0; q < 4; q++) ys[q] = Relief.LIFT + (h[q] - s.base()) * s.tall();
            float gx = (ys[1] + ys[2] - ys[0] - ys[3]) / (2 * unit), gz = (ys[2] + ys[3] - ys[0] - ys[1]) / (2 * unit), len = MathHelper.sqrt(gx * gx + gz * gz + 1);
            Vector3f nrm = new Vector3f(-gx / len, 1 / len, -gz / len);
            boolean wet = m.tone[k] == 0x3E8CC8, hot = m.tone[k] == 0xFF7A20;
            float light = 0.5f + 0.62f * Math.max(0, nrm.x * 0.42f + nrm.y * 0.8f + nrm.z * 0.36f) + 0.012f * MathHelper.clamp(m.high[k] - s.mid().getY(), -18, 18);
            if (s.deep()) light *= m.near[k] ? 1.12f : 0.5f;
            int color = tint(m.tone[k], hot ? 1.2f : light, wet || hot) | (s.deep() && !m.near[k] ? 0xB4 : 0xF4) << 24;
            // Діагональ уздовж складки: так пагорби гладкі
            for (int q = 0; q < 4; q++) put(m, xs[q], ys[q], zs[q], color, nrm.x, nrm.y, nrm.z);
            for (int side = 0; side < 4; side++) { // край стікає вниз, а в печерах навпаки здіймається стінка
                int a = side == 0 ? i : side == 1 ? i + 1 : side == 2 ? i : i - 1, c = side == 0 ? j - 1 : side == 1 ? j : side == 2 ? j + 1 : j;
                if (m.at(a, c) != Relief.NONE) continue;
                int p = side, o = (side + 1) % 4;
                float out = s.deep() ? 2.6f * s.tall() : 0;
                int dark = tint(m.tone[k], light * 0.42f, false);
                float ya = s.deep() ? ys[p] + out : 0.015f, yb = s.deep() ? ys[o] + out : 0.015f;
                put(m, xs[p], ys[p], zs[p], dark | 0xF0000000, 0, 0.4f, 0);
                put(m, xs[o], ys[o], zs[o], dark | 0xF0000000, 0, 0.4f, 0);
                put(m, xs[o], yb, zs[o], dark | (s.deep() ? 0x18000000 : 0xA0000000), 0, 0.4f, 0);
                put(m, xs[p], ya, zs[p], dark | (s.deep() ? 0x18000000 : 0xA0000000), 0, 0.4f, 0);
            }
            if (!wet) contour(m, xs, ys, zs, h, gap);
        }
    }

    /** Рівні висоти: де поверхня перетинає кожен gap-ий блок. */
    private static void contour(Chart m, float[] xs, float[] ys, float[] zs, float[] h, int gap) {
        float lo = Math.min(Math.min(h[0], h[1]), Math.min(h[2], h[3])), hi = Math.max(Math.max(h[0], h[1]), Math.max(h[2], h[3]));
        for (float level = (float) Math.ceil((lo - 0.5f) / gap) * gap + 0.5f; level < hi; level += gap) {
            float[] p = new float[12];
            int n = 0;
            for (int q = 0; q < 4 && n < 4; q++) {
                int o = (q + 1) % 4;
                if (h[q] < level == h[o] < level) continue;
                float t = (level - h[q]) / (h[o] - h[q]);
                p[n * 3] = xs[q] + (xs[o] - xs[q]) * t;
                p[n * 3 + 1] = ys[q] + (ys[o] - ys[q]) * t;
                p[n * 3 + 2] = zs[q] + (zs[o] - zs[q]) * t;
                n++;
            }
            for (int q = 0; q + 1 < n; q += 2) {
                if (m.line + 6 > m.lines.length) m.lines = java.util.Arrays.copyOf(m.lines, Math.max(4096, m.lines.length * 2));
                System.arraycopy(p, q * 3, m.lines, m.line, 6);
                m.line += 6;
            }
        }
    }

    // ---- Щотіка ----

    static void tick(MinecraftClient mc) {
        aim = null;
        who = null;
        if (mc.world == null || mc.player == null) return;
        ALL.values().removeIf(m -> m.going && m.open <= 0);
        for (Chart m : ALL.values()) {
            m.lastOpen = m.open;
            m.open = MathHelper.clamp(m.open + (m.going ? -0.09f : 0.045f), 0, 1);
            if (m.going) continue;
            int rows = Math.max(1, m.n / 16);
            for (int i = 0; i < rows; i++) sample(mc.world, m, m.row = (m.row + 1) % m.n);
            if (m.row < rows) build(m);
            if (mc.world.getTime() % 34 == 0) mc.world.playSound(m.spot.at().x, m.spot.at().y, m.spot.at().z, ModSounds.HUM, net.minecraft.sound.SoundCategory.PLAYERS, 0.22f, 1.5f, false);
        }
        Chart own = ALL.get(mc.player.getId());
        if (own == null || own.going || own.open < 0.5f || mc.currentScreen != null) return;
        aim = Relief.aim(own.spot, own::world, mc.player.getEyePos(), mc.player.getRotationVec(1));
        if (aim == null) return;
        double best = 0.012;
        Vec3d on = own.spot.put(aim.x, aim.y, aim.z);
        for (LivingEntity e : folk(mc, own)) {
            Vec3d d = place(own, e, 1);
            double far = d.subtract(on).multiply(1, 0.3, 1).lengthSquared();
            if (far < best) {
                best = far;
                who = e;
            }
        }
    }

    private static List<LivingEntity> folk(MinecraftClient mc, Chart m) {
        List<LivingEntity> all = new ArrayList<>();
        Relief.Spot s = m.spot;
        double r = s.radius() * s.radius();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity l) || !l.isAlive() || l.isInvisible() || l instanceof ShadowEntity || l instanceof net.minecraft.entity.decoration.ArmorStandEntity || all.size() > 90) continue;
            double dx = l.getX() - s.mid().getX(), dz = l.getZ() - s.mid().getZ();
            if (dx * dx + dz * dz > r) continue;
            int h = m.world(l.getBlockX(), l.getBlockZ());
            if (h == Relief.NONE || (s.deep() ? Math.abs(l.getY() - h) > 9 : l.getY() < h - 7)) continue;
            all.add(l);
        }
        return all;
    }

    private static Vec3d place(Chart m, LivingEntity e, float delta) {
        Vec3d p = e.getLerpedPos(delta);
        int h = m.world(MathHelper.floor(p.x), MathHelper.floor(p.z));
        return m.spot.put(p.x, Math.max(p.y, h), p.z);
    }

    // ---- Малювання ----

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void render(WorldRenderContext ctx) {
        dots = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || ctx.consumers() == null || mc.world == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        for (Chart m : ALL.values()) draw(mc, m, delta, time, cam, ctx.consumers());
    }

    private static void draw(MinecraftClient mc, Chart m, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        float open = MathHelper.lerp(delta, m.lastOpen, m.open);
        Vec3d at = m.spot.at();
        float ox = (float) (at.x - cam.x), oy = (float) (at.y - cam.y), oz = (float) (at.z - cam.z);
        if (open <= 0.01f) return;
        MatrixStack p = new MatrixStack();
        p.translate(ox, oy, oz);
        Liquid.draw(p, buffers, Liquid.BRIGHT, time, 0.7f, 1, q -> q.puddle(0, 0.012f, 0, (Relief.HALF * 1.13f + 0.02f * MathHelper.sin(time * 0.05f)) * ease(open * 1.7f), 0.96f));
        float front = open * 1.75f;
        VertexConsumer out = buffers.getBuffer(Layers.UMBRA);
        float[] v = m.skin;
        for (int k = 0; k < m.skins; k += 8) {
            float up = ease((front - v[k + 3]) / 0.6f), wave = 0.0035f * MathHelper.sin(time * 0.11f + v[k] * 7 + v[k + 2] * 5) + 0.05f * up * (1 - up) * 4 * 0.6f;
            int c = Float.floatToRawIntBits(v[k + 4]);
            out.vertex(ox + v[k], oy + 0.02f + v[k + 1] * up + wave * up, oz + v[k + 2]).color((int) ((c >>> 24) * ease(up * 1.6f)) << 24 | c & 0xFFFFFF);
        }
        // Поверхнею тече та сама рідина, що й усюди
        VertexConsumer wet = Liquid.soak(buffers, true, Liquid.BRIGHT, time, 0.2f, Liquid.VIOLET, cam, ease(open * 1.4f), at.y - 2);
        for (int k = 0; k < m.skins; k += 8) {
            float up = ease((front - v[k + 3]) / 0.6f), wave = 0.0035f * MathHelper.sin(time * 0.11f + v[k] * 7 + v[k + 2] * 5) + 0.05f * up * (1 - up) * 4 * 0.6f;
            wet.vertex(ox + v[k], oy + 0.0215f + v[k + 1] * up + wave * up, oz + v[k + 2], -1, 0, 0, 0, 0, v[k + 5], v[k + 6], v[k + 7]);
        }
        VertexConsumer rim = buffers.getBuffer(Layers.UMBRA);
        float[] l = m.lines;
        for (int k = 0; k < m.line; k += 6) {
            float r = MathHelper.sqrt(l[k] * l[k] + l[k + 2] * l[k + 2]) / Relief.HALF, up = ease((front - r) / 0.6f);
            if (up < 0.4f) continue;
            float dx = l[k + 3] - l[k], dz = l[k + 5] - l[k + 2], len = MathHelper.sqrt(dx * dx + dz * dz);
            if (len < 1e-4f) continue;
            // Світло біжить лініями від середини назовні
            float beat = 0.45f + 0.55f * Math.max(0, MathHelper.sin(r * 9 - time * 0.09f)), w = 0.0032f, sx = -dz / len * w, sz = dx / len * w, y0 = oy + 0.0265f + l[k + 1] * up, y1 = oy + 0.0265f + l[k + 4] * up;
            int c = (int) (210 * beat * up) << 24 | 0xC9A4FF;
            rim.vertex(ox + l[k] + sx, y0, oz + l[k + 2] + sz).color(c);
            rim.vertex(ox + l[k + 3] + sx, y1, oz + l[k + 5] + sz).color(c);
            rim.vertex(ox + l[k + 3] - sx, y1, oz + l[k + 5] - sz).color(c);
            rim.vertex(ox + l[k] - sx, y0, oz + l[k + 2] - sz).color(c);
        }
        if (open < 0.5f) return;
        boolean mine = mc.player != null && m.spot.owner() == mc.player.getId();
        float shown = ease((open - 0.5f) * 2);
        for (LivingEntity e : folk(mc, m)) {
            dots++;
            Vec3d d = place(m, e, delta);
            boolean self = e.getId() == m.spot.owner();
            int color = self ? 0xFFD98A : e instanceof PlayerEntity ? 0xFFFFFF : e instanceof Monster && !(e instanceof Calm) ? 0xFF5A6E : e instanceof MerchantEntity ? 0x7FF0D0 : 0xE8D8B0;
            float size = shown * MathHelper.clamp(0.02f + 0.013f * e.getHeight(), 0.026f, 0.06f), hop = 0.02f * Math.abs(MathHelper.sin(e.limbAnimator.getPos(delta) * 0.7f)) * Math.min(1, e.limbAnimator.getSpeed(delta) * 2), x = (float) d.x, y = (float) d.y + 0.03f + size + hop, z = (float) d.z;
            boolean over = mine && e == who;
            Liquid.draw(p, buffers, Liquid.BRIGHT, time, over ? 3.4f : 2.1f, color, 1, q -> {
                q.orb(x, y, z, size * (over ? 1.4f : 1), 0.98f);
                if (self) { // куди дивишся
                    float w = (float) Math.toRadians(e.getYaw(delta)), fx = -MathHelper.sin(w), fz = MathHelper.cos(w);
                    q.tube(new Vector3f[]{new Vector3f(x, y, z), new Vector3f(x + fx * 0.05f, y, z + fz * 0.05f), new Vector3f(x + fx * 0.12f, y, z + fz * 0.12f)}, new float[]{0.022f, 0.016f, 0.002f}, 5, 0.98f, 0.98f, 0);
                }
            });
            Metal.draw(p, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{x, y, z}, size * (over ? 7 : 4.5f), color, over ? 0.95f : 0.6f));
        }
        if (mine && aim != null) {
            Vec3d on = m.spot.put(aim.x, aim.y, aim.z);
            float x = (float) on.x, y = (float) on.y + 0.04f, z = (float) on.z;
            Metal.draw(p, buffers, Liquid.BRIGHT, 1, o -> {
                for (int i = 0; i < 18; i++) {
                    float a = i * MathHelper.TAU / 18, b = a + MathHelper.TAU / 18, r = 0.05f + 0.008f * MathHelper.sin(time * 0.3f);
                    o.beam(new float[]{x + MathHelper.cos(a) * r, y, z + MathHelper.sin(a) * r}, new float[]{x + MathHelper.cos(b) * r, y, z + MathHelper.sin(b) * r}, 0.016f, 0xFFE9B0, 1);
                }
                o.beam(new float[]{x, y, z}, new float[]{x, y + 0.34f, z}, 0.022f, 0xFFE9B0, 0.75f);
                o.spot(new float[]{x, y + 0.34f, z}, 0.09f, 0xFFF3D0, 0.9f);
            });
        }
    }

    // ---- Підпис ----

    /** Погляд лежить на мапі, і під прицілом є підпис. */
    static boolean looks() {
        return aim != null;
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (aim == null || mc.player == null || mc.options.hudHidden || mc.currentScreen != null) return;
        int far = (int) Math.round(Math.hypot(aim.x - mc.player.getX(), aim.z - mc.player.getZ())), up = MathHelper.floor(aim.y - mc.player.getY());
        float x = ctx.getScaledWindowWidth() / 2f, y = ctx.getScaledWindowHeight() / 2f + (ctx.getScaledWindowHeight() < 300 ? -50 : 24); // у малому вікні внизу вже стоїть рядок дій
        String line = I18n.translate("relief.shadowself.far", far) + (up == 0 ? "" : ", " + I18n.translate(up > 0 ? "relief.shadowself.up" : "relief.shadowself.down", Math.abs(up)));
        if (who != null) Type.HEAD.centered(ctx, who == mc.player ? I18n.translate("relief.shadowself.you") : who.getDisplayName().getString(), x, y - 1, 12, who instanceof Monster ? 0xFFFFA0AA : 0xFFFFF0D0);
        Type.SLANT.centered(ctx, line, x, y + 11, 10.5f, 0xFFE4D2FF);
        Type.SLANT.centered(ctx, I18n.translate("relief.shadowself.tip", mc.options.useKey.getBoundKeyLocalizedText().getString(), SkillBar.key(2).getString()), x, y + 23, 9, 0xFFA892CC);
    }
}
