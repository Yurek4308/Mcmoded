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
    private static final int STEP = 9;

    private static final class Sheet implements VertexConsumer {
        RenderLayer layer;
        float[] v = new float[STEP * 512];
        int n;

        @Override
        public void vertex(float x, float y, float z, int color, float u, float w, int overlay, int light, float nx, float ny, float nz) {
            if (n + STEP > v.length) v = Arrays.copyOf(v, v.length * 2);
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
    private int used;
    private VertexConsumerProvider real;

    /** Хто просто зараз малюється крізь рідину; його очі: чотири числа на кожне. */
    static LivingEntity current;
    private static final float[] EYES = new float[8];
    private static int eyes;

    private Drench() {
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        if (layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL || layer.toString().contains("eyes")) return real.getBuffer(layer);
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
        eyes = 0;
        current = who;
        try {
            draw.accept(ONE);
        } finally {
            current = null;
        }
        float fx = (float) at.x, fy = (float) at.y, fz = (float) at.z, up = rise * rise * (3 - 2 * rise), wide = 1 + 0.75f * (1 - up), shake = 0.014f + 0.10f * (1 - up);
        double floor = at.y + cam.y;
        for (int i = 0; i < ONE.used; i++) {
            Sheet s = POOL.get(i);
            for (int k = 0; k < s.n; k += STEP) { // тіло хлюпає, а виростаючи з калюжі, ще й розтікається
                float h = s.v[k + 1] - fy, w = h * 5.5f - time * 0.17f;
                s.v[k] = fx + (s.v[k] - fx) * wide + shake * MathHelper.sin(w + fx + s.v[k + 2] * 2);
                s.v[k + 2] = fz + (s.v[k + 2] - fz) * wide + shake * MathHelper.cos(w * 0.83f + fz);
                s.v[k + 1] = fy + h * Math.max(0.03f, up) + 0.01f;
            }
            VertexConsumer skin = buffers.getBuffer(s.layer);
            for (int k = 0; k < s.n; k += STEP) skin.vertex(s.v[k], s.v[k + 1], s.v[k + 2], mul(Float.floatToRawIntBits(s.v[k + 8]), tint), s.v[k + 3], s.v[k + 4], OverlayTexture.DEFAULT_UV, light, s.v[k + 5], s.v[k + 6], s.v[k + 7]);
            for (int pass = 0; pass < 2; pass++) {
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

    private static int mul(int c, int tint) {
        int out = c & 0xFF000000;
        for (int k = 0; k <= 16; k += 8) out |= (c >> k & 255) * (tint >> k & 255) / 255 << k;
        return out;
    }

    private static final ModelPart.Cuboid[] BIG = new ModelPart.Cuboid[1];
    private static final MatrixStack.Entry[] PLACE = new MatrixStack.Entry[1];

    /** Запамʼятати, де на передній грані голови мають бути очі. */
    static void eyes(MatrixStack m, ModelPart head) {
        BIG[0] = null;
        head.forEachCuboid(m, (at, path, i, c) -> {
            if (BIG[0] != null && size(c) <= size(BIG[0]) * 1.01f) return;
            BIG[0] = c;
            PLACE[0] = at.copy();
        });
        ModelPart.Cuboid c = BIG[0];
        if (c == null || eyes > 0) return;
        Vector3f p = new Vector3f(), q = new Vector3f();
        float wide = c.maxX - c.minX, tall = c.maxY - c.minY, eye = MathHelper.clamp(wide * 0.13f, 0.45f, 1.1f);
        for (int side = -1; side <= 1; side += 2) {
            float x = (c.minX + c.maxX) / 2 + side * wide * 0.27f, y = c.minY + tall * 0.46f;
            PLACE[0].getPositionMatrix().transformPosition(x / 16, y / 16, (c.minZ - 0.12f) / 16, p);
            PLACE[0].getPositionMatrix().transformPosition((x + eye) / 16, y / 16, (c.minZ - 0.12f) / 16, q);
            EYES[eyes * 4] = p.x;
            EYES[eyes * 4 + 1] = p.y;
            EYES[eyes * 4 + 2] = p.z;
            EYES[eyes * 4 + 3] = p.distance(q);
            eyes++;
        }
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
            if (e != current) return;
            M model = getContextModel();
            ModelPart head = head(model);
            if (head == null || !head.visible) return;
            m.push();
            if (model instanceof AnimalModel<?> a && model.child) {
                AnimalModelAccessor k = (AnimalModelAccessor) a;
                if (k.shadowself$scaled()) {
                    float s = 1.5f / k.shadowself$small();
                    m.scale(s, s, s);
                }
                m.translate(0, k.shadowself$up() / 16, k.shadowself$ahead() / 16);
            }
            eyes(m, head);
            m.pop();
        }

        private static ModelPart head(EntityModel<?> model) {
            if (model instanceof ModelWithHead h) return h.getHead();
            if (model instanceof AnimalModel<?> a) {
                Iterator<ModelPart> i = ((AnimalModelAccessor) a).shadowself$head().iterator();
                return i.hasNext() ? i.next() : null;
            }
            if (model instanceof SinglePartEntityModel<?> s) return s.getChild("head").orElse(null);
            return null;
        }
    }
}
