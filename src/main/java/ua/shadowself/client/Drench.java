package ua.shadowself.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.mixin.client.AnimalModelAccessor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Перетворює будь-якого моба на рідку тінь: записує все, що малює його власний рендер, і виливає це наново темною рідиною,
 * яка хвилюється, виростає з калюжі й стікає назад. Очі світяться там, де в моделі справді голова.
 */
final class Drench implements VertexConsumerProvider {
    static final int STEP = 9;

    static final class Sheet implements VertexConsumer {
        RenderLayer layer;
        float[] v = new float[STEP * 512], spare = new float[STEP * 512];
        int n;

        private void room(int more) {
            if (n + more > v.length) v = Arrays.copyOf(v, Math.max(v.length * 2, n + more));
        }

        /**
         * Рідина не знає прозорих клаптів чужої шкури: криси відьомського капелюха чи гриви стали б суцільними дошками.
         * Тож кожен прямокутник ріжеться по пікселях: повні лишаються, порожні зникають, мішані йдуть смужками.
         */
        void cut(Pelt m) {
            if (m == null || m.full) return;
            boolean any = false;
            for (int k = 0; k + 4 * STEP <= n && !any; k += 4 * STEP) any = m.share(v[k + 3], v[k + 4], v[k + 2 * STEP + 3], v[k + 2 * STEP + 4], v[k + STEP + 3], v[k + STEP + 4]) < 1;
            if (!any) return;
            float[] from = v;
            int all = n;
            v = spare;
            spare = from;
            n = 0;
            for (int k = 0; k + 4 * STEP <= all; k += 4 * STEP) {
                float share = m.share(from[k + 3], from[k + 4], from[k + 2 * STEP + 3], from[k + 2 * STEP + 4], from[k + STEP + 3], from[k + STEP + 4]);
                if (share <= 0) continue;
                if (share >= 1) {
                    room(4 * STEP);
                    System.arraycopy(from, k, v, n, 4 * STEP);
                    n += 4 * STEP;
                    continue;
                }
                // Уздовж першого ребра - a, уздовж другого - b; які з них u, а які v, у різних граней по-різному
                float au = from[k + STEP + 3] - from[k + 3], av = from[k + STEP + 4] - from[k + 4], bu = from[k + 3 * STEP + 3] - from[k + 3], bv = from[k + 3 * STEP + 4] - from[k + 4];
                int wa = MathHelper.clamp(Math.round(Math.max(Math.abs(au) * m.w, Math.abs(av) * m.h)), 1, 40), wb = MathHelper.clamp(Math.round(Math.max(Math.abs(bu) * m.w, Math.abs(bv) * m.h)), 1, 40);
                for (int j = 0; j < wb; j++) for (int i = 0; i < wa; ) {
                    if (!m.solid(from[k + 3] + au * (i + 0.5f) / wa + bu * (j + 0.5f) / wb, from[k + 4] + av * (i + 0.5f) / wa + bv * (j + 0.5f) / wb)) {
                        i++;
                        continue;
                    }
                    int end = i + 1;
                    while (end < wa && m.solid(from[k + 3] + au * (end + 0.5f) / wa + bu * (j + 0.5f) / wb, from[k + 4] + av * (end + 0.5f) / wa + bv * (j + 0.5f) / wb)) end++;
                    room(4 * STEP);
                    corner(from, k, i / (float) wa, j / (float) wb);
                    corner(from, k, end / (float) wa, j / (float) wb);
                    corner(from, k, end / (float) wa, (j + 1) / (float) wb);
                    corner(from, k, i / (float) wa, (j + 1) / (float) wb);
                    i = end;
                }
            }
        }

        private void corner(float[] f, int k, float a, float b) {
            for (int q = 0; q < STEP - 1; q++) v[n + q] = (f[k + q] * (1 - a) + f[k + STEP + q] * a) * (1 - b) + (f[k + 3 * STEP + q] * (1 - a) + f[k + 2 * STEP + q] * a) * b;
            v[n + STEP - 1] = f[k + STEP - 1];
            n += STEP;
        }

        @Override
        public void vertex(float x, float y, float z, int color, float u, float w, int overlay, int light, float nx, float ny, float nz) {
            room(STEP);
            float[] to = v;
            to[n] = x;
            to[n + 1] = y;
            to[n + 2] = z;
            to[n + 3] = u;
            to[n + 4] = w;
            to[n + 5] = nx;
            to[n + 6] = ny;
            to[n + 7] = nz;
            to[n + 8] = Float.intBitsToFloat(color);
            n += STEP;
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

    private static final List<Sheet> POOL = new ArrayList<>();
    private static final Drench ONE = new Drench();
    private static final Sheet NOWHERE = new Sheet();
    private int used;
    private boolean whole;
    /** Для фігурок на шахівниці: наскільки менше живого зросту те, що зараз виливається. */
    static float small = 1;
    private VertexConsumerProvider real;

    /** Хто просто зараз малюється крізь рідину; його очі: чотири числа на кожне. */
    static LivingEntity current;
    private static final float[] EYES = new float[8];
    private static int eyes;

    private Drench() {
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        Pelt.Kind kind = Pelt.kind(layer);
        if (layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL || kind.eyes()) return real.getBuffer(layer);
        if (kind.atlas()) { // річ у руці лишається справжньою, але з калюжі не стирчить
            NOWHERE.n = 0;
            return whole ? real.getBuffer(layer) : NOWHERE;
        }
        if (used == POOL.size()) POOL.add(new Sheet());
        Sheet s = POOL.get(used++);
        s.layer = layer;
        s.n = 0;
        return s;
    }

    /**
     * draw малює моба у звичайні шари, а тут усе це стає рідиною. at - ноги моба відносно ока, rise: 0 - пласка калюжа, 1 - стоїть,
     * glow - наскільки ясні жили, iris - колір очей, tint - чим притемнити шкуру.
     */
    static void pour(LivingEntity who, VertexConsumerProvider buffers, Vec3d at, Vec3d cam, int light, float time, float rise, float glow, int tint, int iris, Consumer<VertexConsumerProvider> draw) {
        ONE.real = buffers;
        ONE.used = 0;
        ONE.whole = rise > 0.97f;
        eyes = 0;
        current = who;
        try {
            draw.accept(ONE);
        } finally {
            current = null;
        }
        for (int i = 0; i < ONE.used; i++) POOL.get(i).cut(Pelt.of(POOL.get(i).layer));
        if (eyes == 0) face(who, (float) at.y);
        float fx = (float) at.x, fy = (float) at.y, fz = (float) at.z, up = rise * rise * (3 - 2 * rise), wide = 1 + 0.75f * (1 - up), shake = (0.014f + 0.10f * (1 - up)) * small;
        double floor = at.y + cam.y;
        for (int i = 0; i < ONE.used; i++) {
            Sheet s = POOL.get(i);
            for (int k = 0; k < s.n; k += STEP) { // тіло хлюпає, а виростаючи з калюжі, ще й розтікається
                float h = s.v[k + 1] - fy, w = h * 5.5f / small - time * 0.17f;
                s.v[k] = fx + (s.v[k] - fx) * wide + shake * MathHelper.sin(w + fx + s.v[k + 2] * 2);
                s.v[k + 2] = fz + (s.v[k + 2] - fz) * wide + shake * MathHelper.cos(w * 0.83f + fz);
                s.v[k + 1] = fy + h * Math.max(0.03f, up) + 0.01f * small;
            }
            VertexConsumer skin = buffers.getBuffer(s.layer);
            int hue = Pelt.kind(s.layer).armor() ? pale(tint) : tint; // обладунок упізнають за кольором
            for (int k = 0; k < s.n; k += STEP) skin.vertex(s.v[k], s.v[k + 1], s.v[k + 2], mul(Float.floatToRawIntBits(s.v[k + 8]), hue), s.v[k + 3], s.v[k + 4], OverlayTexture.DEFAULT_UV, light, s.v[k + 5], s.v[k + 6], s.v[k + 7]);
            for (int pass = Quality.light() ? 1 : 0; pass < 2; pass++) {
                VertexConsumer wet = Liquid.soak(buffers, pass == 1, light, time, glow, Liquid.VIOLET, cam, pass == 0 ? 0.5f : 0.85f, floor);
                for (int k = 0; k < s.n; k += STEP) wet.vertex(s.v[k], s.v[k + 1], s.v[k + 2], -1, 0, 0, 0, 0, s.v[k + 5], s.v[k + 6], s.v[k + 7]);
            }
        }
        float open = MathHelper.clamp((up - 0.6f) / 0.4f, 0, 1) * ((time + who.getId() * 17) % 110 < 4 ? 0.1f : 1);
        if (eyes > 0 && open > 0.02f) {
            int n = eyes;
            Metal.draw(new MatrixStack(), buffers, Liquid.BRIGHT, 1, o -> {
                for (int i = 0; i < n; i++) {
                    float[] p = {EYES[i * 4], fy + (EYES[i * 4 + 1] - fy) * up, EYES[i * 4 + 2]};
                    float size = EYES[i * 4 + 3];
                    o.spot(p, size * 5, iris, 0.5f * open);
                    o.spot(p, size * 1.9f, iris, open);
                    o.spot(p, size * 1.1f, 0xFFFFFF, open);
                }
            });
        }
        while (POOL.size() > 40) POOL.remove(POOL.size() - 1);
    }

    private static int pale(int c) {
        int out = 0;
        for (int k = 0; k <= 16; k += 8) out |= ((c >> k & 255) * 2 + 255 * 3) / 5 << k;
        return out;
    }

    private static int mul(int c, int tint) {
        int out = c & 0xFF000000;
        for (int k = 0; k <= 16; k += 8) out |= (c >> k & 255) * (tint >> k & 255) / 255 << k;
        return out;
    }

    private static final ModelPart.Cuboid[] BIG = new ModelPart.Cuboid[1];
    private static final MatrixStack.Entry[] PLACE = new MatrixStack.Entry[1];
    private static boolean named;

    /** Запамʼятати, де на передній грані голови мають бути очі. strict - голова захована десь у моделі, шукати за назвою. */
    static void eyes(MatrixStack m, ModelPart head) {
        eyes(m, head, false);
    }

    private static void eyes(MatrixStack m, ModelPart head, boolean strict) {
        BIG[0] = null;
        named = false;
        head.forEachCuboid(m, (at, path, i, c) -> {
            boolean own = path.endsWith("head"); // у коня голова сидить на шиї, а шия більша
            if (strict && !own || named && !own) return;
            if (BIG[0] != null && own == named && size(c) <= size(BIG[0]) * 1.01f) return;
            named = own;
            BIG[0] = c;
            PLACE[0] = at.copy();
        });
        ModelPart.Cuboid c = BIG[0];
        if (c == null || eyes > 0) return;
        float wide = c.maxX - c.minX, tall = c.maxY - c.minY, deep = c.maxZ - c.minZ, eye = MathHelper.clamp(wide * 0.13f, 0.45f, 1.1f);
        for (int side = -1; side <= 1; side += 2) {
            float x = (c.minX + c.maxX) / 2 + side * wide * 0.27f, y = c.minY + tall * 0.46f, z = c.minZ - 0.12f;
            if (deep > tall * 3.1f) { // довга пласка морда: очі згори
                y = c.minY - 0.12f;
                z = c.minZ + deep * 0.62f;
                x = (c.minX + c.maxX) / 2 + side * wide * 0.36f;
            }
            Vector3f p = new Vector3f(), q = new Vector3f();
            PLACE[0].getPositionMatrix().transformPosition(x / 16, y / 16, z / 16, p);
            PLACE[0].getPositionMatrix().transformPosition((x + eye) / 16, y / 16, z / 16, q);
            eye(p, p.distance(q));
        }
    }

    private static void eye(Vector3f p, float size) {
        EYES[eyes * 4] = p.x;
        EYES[eyes * 4 + 1] = p.y;
        EYES[eyes * 4 + 2] = p.z;
        EYES[eyes * 4 + 3] = size;
        eyes++;
    }

    /** Модель голови не назвала: очі стають на ту грань, що найдалі попереду на висоті очей. */
    private static void face(LivingEntity who, float floor) {
        float yaw = who.headYaw * MathHelper.RADIANS_PER_DEGREE, fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw), level = floor + who.getStandingEyeHeight(), best = -1e9f, wide = who.getWidth() * 0.3f;
        int from = -1;
        Sheet sheet = null;
        for (int i = 0; i < ONE.used; i++) {
            Sheet s = POOL.get(i);
            for (int k = 0; k + 4 * STEP <= s.n; k += 4 * STEP) {
                if (s.v[k + 5] * fx + s.v[k + 7] * fz < 0.6f) continue;
                float low = 1e9f, high = -1e9f, l = 1e9f, r = -1e9f, far = 0;
                for (int q = k; q < k + 4 * STEP; q += STEP) {
                    low = Math.min(low, s.v[q + 1]);
                    high = Math.max(high, s.v[q + 1]);
                    float side = s.v[q] * fz - s.v[q + 2] * fx;
                    l = Math.min(l, side);
                    r = Math.max(r, side);
                    far += (s.v[q] * fx + s.v[q + 2] * fz) / 4;
                }
                if (r - l < wide || high - low < wide * 0.4f) continue;
                float off = Math.max(0, Math.max(low - level, level - high)), worth = far - off * 3;
                if (worth <= best) continue;
                best = worth;
                from = k;
                sheet = s;
            }
        }
        if (sheet == null) return;
        Vector3f mid = new Vector3f(), across = new Vector3f();
        float low = 1e9f, high = -1e9f, l = 1e9f, r = -1e9f;
        for (int q = from; q < from + 4 * STEP; q += STEP) {
            mid.add(sheet.v[q] / 4, sheet.v[q + 1] / 4, sheet.v[q + 2] / 4);
            low = Math.min(low, sheet.v[q + 1]);
            high = Math.max(high, sheet.v[q + 1]);
            float side = sheet.v[q] * fz - sheet.v[q + 2] * fx;
            l = Math.min(l, side);
            r = Math.max(r, side);
        }
        float w = r - l;
        mid.y = MathHelper.clamp(level, low + (high - low) * 0.35f, high - (high - low) * 0.25f);
        across.set(fz, 0, -fx);
        for (int side = -1; side <= 1; side += 2) eye(new Vector3f(mid).add(across.x * side * w * 0.27f + fx * 0.012f, 0, across.z * side * w * 0.27f + fz * 0.012f), MathHelper.clamp(w * 0.13f, 0.028f, 0.09f));
    }

    private static float size(ModelPart.Cuboid c) {
        return (c.maxX - c.minX) * (c.maxY - c.minY) * (c.maxZ - c.minZ);
    }

    /** Додається до кожного живого рендеру, та працює лише для того, хто саме зараз тече: запамʼятовує, де в нього очі. */
    static final class Sight<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {
        Sight(FeatureRendererContext<T, M> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, VertexConsumerProvider buffers, int light, T e, float limb, float speed, float delta, float age, float yaw, float pitch) {
            if (e != current || e instanceof net.minecraft.entity.passive.SnifferEntity) return; // у нюхача перед очима дзьоб: очі знайде сама морда
            M model = getContextModel();
            ModelPart head = head(model);
            if (head == null || !head.visible) return;
            boolean whole = !(model instanceof ModelWithHead) && model instanceof SinglePartEntityModel<?>;
            m.push();
            if (model instanceof AnimalModel<?> a && model.child) {
                AnimalModelAccessor k = (AnimalModelAccessor) a;
                if (k.shadowself$scaled()) {
                    float s = 1.5f / k.shadowself$small();
                    m.scale(s, s, s);
                }
                m.translate(0, k.shadowself$up() / 16, k.shadowself$ahead() / 16);
            }
            eyes(m, head, whole);
            m.pop();
        }

        static ModelPart head(EntityModel<?> model) {
            if (model instanceof ModelWithHead h) return h.getHead();
            if (model instanceof AnimalModel<?> a) {
                Iterator<ModelPart> i = ((AnimalModelAccessor) a).shadowself$head().iterator();
                return i.hasNext() ? i.next() : null;
            }
            if (model instanceof SinglePartEntityModel<?> s) return s.getPart(); // голова може сидіти глибоко: шукаємо від самого кореня
            return null;
        }
    }
}
