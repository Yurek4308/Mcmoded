package ua.shadowself.client;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CandleBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import ua.shadowself.FairStall;
import ua.shadowself.ShadowSelf;

/** Ятка: чотири жердини, латаний навіс, що дихає, килим під крамом, ліхтар і всякі речі верхнього світу довкола. */
public class StallRenderer extends EntityRenderer<FairStall> {
    private static final Identifier[] CLOTH = new Identifier[8];
    private static final Identifier POLE = ShadowSelf.id("textures/entity/fair/pole.png");
    private static final float SIDE = 2.0f, BACK = -1.5f, FRONT = 0.95f, HIGH = 3.1f, LOW = 2.5f;
    /** Чия тканина на котрій ятці: кухарка й іграшковик прийшли останніми. */
    private static final int[] WHOSE = {6, 0, 1, 2, 3, 4, 5, 7};
    /** Що намальовано на вивісці. */
    private static final net.minecraft.item.Item[] SIGN = {ua.shadowself.Curios.HONEY_APPLE, ua.shadowself.Curios.MASK, ua.shadowself.Curios.LANTERN, net.minecraft.item.Items.CLOCK, ua.shadowself.Curios.SHELL, ua.shadowself.Curios.BELL, ua.shadowself.ModItems.PAGE, ua.shadowself.Toy.ITEMS[1]};

    /** Речі довкола продавця: що, де (убік, до озера), вгору, як повернуто, який розмір. */
    private record Thing(BlockState what, float x, float z, float y, float turn, float size) {
    }

    private static final Thing[][] THINGS = {
            {new Thing(Blocks.SMOKER.getDefaultState().with(net.minecraft.block.SmokerBlock.LIT, true), -1.35f, -1.05f, 0, 160, 0.8f), new Thing(Blocks.CAULDRON.getDefaultState(), 1.3f, -1, 0, 0, 0.72f), new Thing(Blocks.CAKE.getDefaultState(), -1.6f, 0.62f, 0.95f, 10, 0.5f),
                    new Thing(Blocks.BARREL.getDefaultState(), 0.75f, -1.3f, 0, 20, 0.6f), new Thing(Blocks.PUMPKIN.getDefaultState(), -0.75f, -1.3f, 0, 30, 0.42f), new Thing(Blocks.MELON.getDefaultState(), -0.5f, -1.25f, 0.4f, 10, 0.3f), new Thing(candle(3), 1.62f, 0.62f, 0.95f, 0, 0.8f)},
            {new Thing(Blocks.LOOM.getDefaultState(), -1.15f, -0.95f, 0, 20, 0.62f), new Thing(Blocks.PURPLE_WOOL.getDefaultState(), 1.2f, -1, 0, 12, 0.5f), new Thing(Blocks.GRAY_WOOL.getDefaultState(), 1.05f, -0.85f, 0.5f, -20, 0.36f), new Thing(Blocks.BLACK_WOOL.getDefaultState(), 1.35f, -0.4f, 0, 40, 0.34f)},
            {new Thing(candle(3), -1.2f, -0.6f, 0, 0, 0.9f), new Thing(candle(4), 1.25f, -0.9f, 0.42f, 60, 0.9f), new Thing(Blocks.POLISHED_BLACKSTONE.getDefaultState(), 1.25f, -0.9f, 0, 10, 0.42f), new Thing(Blocks.SOUL_LANTERN.getDefaultState(), -1.05f, -1.1f, 0, 30, 0.8f)},
            {new Thing(Blocks.LIGHTNING_ROD.getDefaultState(), -1.3f, -0.9f, 0, 0, 0.7f), new Thing(Blocks.WAXED_EXPOSED_CUT_COPPER.getDefaultState(), 1.15f, -1, 0, 24, 0.55f), new Thing(Blocks.AMETHYST_CLUSTER.getDefaultState(), 1.15f, -1, 0.55f, 0, 0.7f), new Thing(Blocks.DAYLIGHT_DETECTOR.getDefaultState(), -1.0f, -1.05f, 0, 18, 0.6f)},
            {new Thing(Blocks.BARREL.getDefaultState(), 1.2f, -0.95f, 0, 15, 0.66f), new Thing(Blocks.TUBE_CORAL_BLOCK.getDefaultState(), -1.2f, -1, 0, 30, 0.42f), new Thing(Blocks.SEA_PICKLE.getDefaultState(), 1.2f, -0.95f, 0.66f, 0, 0.7f), new Thing(Blocks.DRIED_KELP_BLOCK.getDefaultState(), -1.35f, -0.4f, 0, -10, 0.38f)},
            {new Thing(Blocks.CAKE.getDefaultState(), 1.2f, -0.8f, 0.4f, 0, 0.6f), new Thing(Blocks.NOTE_BLOCK.getDefaultState(), 1.2f, -0.8f, 0, 20, 0.4f), new Thing(Blocks.PINK_WOOL.getDefaultState(), -1.2f, -0.95f, 0, 33, 0.36f), new Thing(Blocks.YELLOW_WOOL.getDefaultState(), -1.02f, -0.75f, 0, -14, 0.24f), new Thing(Blocks.SCAFFOLDING.getDefaultState(), -1.3f, -1.15f, 0, 5, 0.5f)},
            {new Thing(Blocks.BOOKSHELF.getDefaultState(), -1.2f, -1, 0, 12, 0.62f), new Thing(Blocks.CHISELED_BOOKSHELF.getDefaultState(), 1.2f, -1.05f, 0, -16, 0.62f), new Thing(candle(2), -1.2f, -1, 0.62f, 0, 0.8f), new Thing(Blocks.LECTERN.getDefaultState(), 1.35f, -0.3f, 0, -30, 0.5f)},
            {new Thing(Blocks.PINK_WOOL.getDefaultState(), -1.35f, -1.1f, 0, 14, 0.6f), new Thing(Blocks.LIGHT_BLUE_WOOL.getDefaultState(), -1.25f, -1.05f, 0.6f, 40, 0.42f), new Thing(Blocks.NOTE_BLOCK.getDefaultState(), 1.35f, -1.05f, 0, -12, 0.62f), new Thing(Blocks.YELLOW_WOOL.getDefaultState(), 1.3f, -1.05f, 0.62f, 20, 0.34f),
                    new Thing(candle(4), 1.68f, 0.62f, 0.95f, 0, 0.8f), new Thing(Blocks.POTTED_PINK_TULIP.getDefaultState(), -1.68f, 0.62f, 0.95f, 0, 0.7f)}};

    private static BlockState candle(int n) {
        return Blocks.PURPLE_CANDLE.getDefaultState().with(CandleBlock.CANDLES, n).with(CandleBlock.LIT, true);
    }

    static {
        for (int i = 0; i < 8; i++) CLOTH[i] = ShadowSelf.id("textures/entity/fair/cloth_" + i + ".png");
    }

    public StallRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public Identifier getTexture(FairStall e) {
        return CLOTH[WHOSE[Math.floorMod(e.whose(), 8)]];
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void render(FairStall e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int around) {
        float time = e.age + delta + e.whose() * 41, up = ease((e.shown + delta) / 24) * (1 - ease((e.fading + delta - 0.5f) / 24));
        if (e.fading == 0) up = ease((e.shown + delta) / 24);
        if (up <= 0.01f) return;
        int stall = Math.floorMod(e.whose(), 8), who = WHOSE[stall], light = LightmapTextureManager.pack(Math.max(12, LightmapTextureManager.getBlockLightCoordinates(around)), LightmapTextureManager.getSkyLightCoordinates(around));
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        m.scale(1, up, 1);
        VertexConsumer wood = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE));
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? -SIDE : SIDE, z = i < 2 ? BACK : FRONT, high = i < 2 ? HIGH + 0.12f : LOW + 0.14f;
            pole(m, wood, x, 0, z, x * 0.985f, high, z + 0.03f, 0.065f, light);
        }
        pole(m, wood, -SIDE, LOW, FRONT + 0.03f, SIDE, LOW, FRONT + 0.03f, 0.045f, light);
        pole(m, wood, -SIDE, HIGH - 0.35f, BACK + 0.05f, SIDE, HIGH - 0.35f, BACK + 0.05f, 0.04f, light);
        VertexConsumer c = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(e)));
        rug(m, c, light);
        roof(m, c, light, time);
        skirt(m, c, light, time);
        Props p = new Props(m, buffers, light);
        p.of(Props.PLANK); // прилавок, поличка позаду й вивіска
        p.box(-1.78, 0.86, 0.34, 1.78, 0.95, 0.94, Props.WHITE);
        p.box(-1.7, 0, 0.42, 1.7, 0.86, 0.5, 0xC8A888);
        p.box(-1.7, 1.45, BACK - 0.02, 1.7, 1.51, BACK + 0.34, 0xE0C8A8);
        p.box(-0.42, LOW + 0.42, FRONT + 0.16, 0.42, LOW + 1.16, FRONT + 0.22, 0xF0DCC0);
        pole(m, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE)), -0.3f, LOW, FRONT + 0.1f, -0.3f, LOW + 0.5f, FRONT + 0.19f, 0.025f, light);
        pole(m, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE)), 0.3f, LOW, FRONT + 0.1f, 0.3f, LOW + 0.5f, FRONT + 0.19f, 0.025f, light);
        p.of(Props.GILT);
        p.box(-0.46, LOW + 1.14, FRONT + 0.14, 0.46, LOW + 1.2, FRONT + 0.24, Props.WHITE);
        p.box(-0.46, LOW + 0.38, FRONT + 0.14, 0.46, LOW + 0.44, FRONT + 0.24, Props.WHITE);
        MinecraftClient client = MinecraftClient.getInstance();
        for (Thing t : THINGS[stall]) {
            m.push();
            m.translate(t.x, t.y, t.z);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t.turn));
            m.scale(t.size, t.size, t.size);
            m.translate(-0.5, 0, -0.5);
            client.getBlockRenderManager().renderBlockAsEntity(t.what, m, buffers, light, OverlayTexture.DEFAULT_UV);
            m.pop();
        }
        hang(p, stall, time);
        m.push();
        m.translate(0, LOW + 0.79, FRONT + 0.25);
        m.scale(0.56f, 0.56f, 0.56f);
        client.getItemRenderer().renderItem(new net.minecraft.item.ItemStack(SIGN[stall]), net.minecraft.client.render.model.json.ModelTransformationMode.GUI, LightmapTextureManager.pack(14, 15), OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), 0);
        m.pop();
        boolean soul = who == 1 || who == 3;
        for (int s = -1; s <= 1; s += 2) PieceRenderer.lantern(p, s * (SIDE - 0.3f), LOW - 0.02, FRONT + 0.05, 0.72f, time + s * 20, soul);
        float shine = up * (0.5f + 0.06f * MathHelper.sin(time * 0.21f) + 0.04f * MathHelper.sin(time * 0.53f));
        int hue = soul ? 0x7FE8F0 : 0xFFB45E;
        Metal.draw(m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> o.spot(new float[]{0, 1.7f, 0}, 3.4f, hue, 0.26f * shine));
        m.pop();
    }

    /** Те, що звисає з жердини позаду: пучки, стрічки, риба, книжки, дзвіночки, кульки. */
    private static void hang(Props p, int stall, float time) {
        for (int i = 0; i < 7; i++) {
            double x = -1.55 + i * 0.52, y = HIGH - 0.38, z = BACK + 0.08, swing = 0.05 * MathHelper.sin(time * 0.05f + i * 1.3f);
            float[] a = Props.v(x, y, z), b = Props.v(x + swing, y - 0.28 - 0.1 * (i % 3), z + 0.05);
            p.of(Props.PLANK).bar(a, b, 0.012f, 0x8A7060);
            switch (stall) {
                case 0 -> p.of(Props.LINEN).ball(b[0], b[1] - 0.1, b[2], 0.07 + 0.02 * (i % 2), 0.13, 4, 6, i % 2 == 0 ? 0xD84838 : 0xE8D8B0); // перець і часник
                case 1 -> {
                    p.of(Props.LINEN);
                    int c = i % 3 == 0 ? Props.RUBY : i % 3 == 1 ? Props.PLUM : Props.GOLD;
                    for (int k = 0; k < 2; k++) p.quad(Props.v(b[0] - 0.09, b[1], b[2]), Props.v(b[0] + 0.09, b[1], b[2]), Props.v(b[0] + 0.07 + swing * (2 + k), b[1] - 0.55 - k * 0.12, b[2] + 0.02), Props.v(b[0] - 0.11 + swing * (2 + k), b[1] - 0.55 - k * 0.12, b[2] + 0.02), 0, 0, 0.18f, 0.6f, c);
                }
                case 2 -> {
                    int c = i % 2 == 0 ? 0xFFD090 : 0xA0F0E0;
                    p.glow(true, p.light).of(Props.PAPER).ball(b[0], b[1] - 0.13, b[2], 0.1, 0.14, 5, 8, c);
                    p.glow(false, LightmapTextureManager.pack(12, 15));
                    PieceRenderer.spot(p, b[0], b[1] - 0.13, b[2], 0.7f, i % 2 == 0 ? 0xFFB45E : 0x7FE8F0, 0.5f);
                }
                case 3 -> {
                    p.m.push();
                    p.m.translate(b[0], 0, b[2]);
                    p.of(Props.GILT).cone(b[1] - 0.2, 0.09, b[1] - 0.02, 0.03, 8, 0, Props.WHITE);
                    p.m.pop();
                    p.bar(b, Props.v(b[0] + 0.16 * MathHelper.sin(time * 0.16f + i), b[1] - 0.42, b[2]), 0.012f, Props.WHITE);
                }
                case 4 -> {
                    int c = i % 2 == 0 ? 0x86B8D8 : 0xE09A70;
                    p.of(Props.LINEN).ball(b[0], b[1] - 0.17, b[2], 0.07, 0.17, 4, 6, c);
                    p.quad(Props.v(b[0] - 0.09, b[1] - 0.42, b[2]), Props.v(b[0] + 0.09, b[1] - 0.42, b[2]), Props.v(b[0] + 0.01, b[1] - 0.3, b[2]), Props.v(b[0] - 0.01, b[1] - 0.3, b[2]), 0, 0, 0.1f, 0.1f, c);
                }
                case 5 -> {
                    p.m.push();
                    p.m.translate(b[0], 0, b[2]);
                    p.of(Props.GILT).cone(b[1] - 0.17, 0.1, b[1], 0.03, 8, 0, i % 2 == 0 ? Props.WHITE : 0xF0C0C8);
                    p.m.pop();
                    p.ball(b[0], b[1] - 0.19, b[2], 0.03, 0.03, 3, 5, Props.WHITE);
                }
                case 6 -> {
                    int c = new int[]{Props.RUBY, Props.TEAL, Props.PLUM, Props.MOSS}[i % 4];
                    p.of(Props.LINEN).box(b[0] - 0.1, b[1] - 0.28, b[2] - 0.04, b[0] + 0.1, b[1], b[2] + 0.04, c);
                    p.of(Props.PAPER).box(b[0] - 0.08, b[1] - 0.27, b[2] - 0.03, b[0] + 0.105, b[1] - 0.01, b[2] + 0.03, 0xFFF4E0);
                }
                default -> p.of(Props.LINEN).ball(b[0], b[1] - 0.12, b[2], 0.12, 0.14, 5, 8, new int[]{Props.RUBY, Props.GOLD, Props.TEAL, Props.ROSE, Props.NAVY}[i % 5]);
            }
        }
    }

    /** Тканина на прилавку спереду. */
    private static void skirt(MatrixStack m, VertexConsumer out, int light, float time) {
        MatrixStack.Entry at = m.peek();
        int n = 12;
        for (int i = 0; i < n; i++) for (int c = 0; c < 4; c++) {
            int a = i + (c == 1 || c == 2 ? 1 : 0);
            float u = a / (float) n, low = c >= 2 ? 1 : 0, fold = 0.035f * MathHelper.sin(u * 26) * (0.3f + low);
            put(at, out, (u - 0.5f) * 3.6f, 0.955f - low * 0.86f, 0.955f + fold + low * 0.05f, u, low * 0.5f, light, 0, 0.1f, 1, 245);
        }
    }

    private static void put(MatrixStack.Entry at, VertexConsumer out, float x, float y, float z, float u, float v, int light, float nx, float ny, float nz, int tone) {
        out.vertex(at.getPositionMatrix(), x, y, z).color(tone, tone, tone, 255).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(at, nx, ny, nz);
    }

    /** Чотиригранна жердина між двома точками. */
    private static void pole(MatrixStack m, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, float r, int light) {
        MatrixStack.Entry at = m.peek();
        Vector3f d = new Vector3f(x1 - x0, y1 - y0, z1 - z0);
        float len = d.length();
        d.normalize();
        Vector3f a = Math.abs(d.y) > 0.7f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), b = new Vector3f(d).cross(a).normalize();
        a = new Vector3f(b).cross(d).normalize();
        for (int f = 0; f < 4; f++) {
            float s0 = f == 0 || f == 3 ? -1 : 1, t0 = f < 2 ? -1 : 1, s1 = f == 0 || f == 1 ? 1 : -1, t1 = f == 1 || f == 2 ? 1 : -1;
            Vector3f n = new Vector3f(a).mul(s0 + s1).add(new Vector3f(b).mul(t0 + t1)).normalize(), p = new Vector3f(a).mul(s0 * r).add(new Vector3f(b).mul(t0 * r)), q = new Vector3f(a).mul(s1 * r).add(new Vector3f(b).mul(t1 * r));
            put(at, out, x0 + p.x, y0 + p.y, z0 + p.z, f * 0.25f, len, light, n.x, n.y, n.z, 255);
            put(at, out, x0 + q.x, y0 + q.y, z0 + q.z, f * 0.25f + 0.25f, len, light, n.x, n.y, n.z, 255);
            put(at, out, x1 + q.x, y1 + q.y, z1 + q.z, f * 0.25f + 0.25f, 0, light, n.x, n.y, n.z, 255);
            put(at, out, x1 + p.x, y1 + p.y, z1 + p.z, f * 0.25f, 0, light, n.x, n.y, n.z, 255);
        }
    }

    private static void rug(MatrixStack m, VertexConsumer out, int light) {
        MatrixStack.Entry at = m.peek();
        int n = 8;
        for (int i = 0; i < n; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 4; k++) {
            float u = (i + (k == 1 || k == 2 ? 1 : 0)) / (float) n, v = (j + (k >= 2 ? 1 : 0)) / 3f;
            put(at, out, (u - 0.5f) * 4.2f, 0.014f + 0.012f * MathHelper.sin(u * 17 + v * 5) + 0.012f, 2.15f - v * 3.2f, u, 0.625f + v * 0.375f, light, 0, 1, 0, 255);
        }
    }

    /** Навіс провисає, дихає й має зубчастий край, що тріпоче. */
    private static void roof(MatrixStack m, VertexConsumer out, int light, float time) {
        MatrixStack.Entry at = m.peek();
        int n = 12, k = 6;
        float[][][] g = new float[n + 1][k + 1][];
        for (int i = 0; i <= n; i++) for (int j = 0; j <= k; j++) {
            float u = i / (float) n, v = j / (float) k, sag = 0.2f * 4 * u * (1 - u) * (0.35f + 0.65f * 4 * v * (1 - v)), wave = 0.028f * MathHelper.sin(u * 7 + v * 4 - time * 0.07f) * (4 * u * (1 - u) + 0.15f);
            g[i][j] = new float[]{(u - 0.5f) * 2 * (SIDE + 0.12f), MathHelper.lerp(v, HIGH, LOW) - sag + wave + 0.03f, MathHelper.lerp(v, BACK - 0.12f, FRONT + 0.16f)};
        }
        for (int i = 0; i < n; i++) for (int j = 0; j < k; j++) {
            float[] p = g[i][j], q = g[i + 1][j], r = g[i][j + 1];
            Vector3f nn = new Vector3f(r[0] - p[0], r[1] - p[1], r[2] - p[2]).cross(q[0] - p[0], q[1] - p[1], q[2] - p[2]).normalize();
            for (int c = 0; c < 4; c++) {
                int a = i + (c == 1 || c == 2 ? 1 : 0), b = j + (c >= 2 ? 1 : 0);
                put(at, out, g[a][b][0], g[a][b][1], g[a][b][2], a / (float) n, b / (float) k * 0.5f, light, nn.x, nn.y, nn.z, 255);
            }
        }
        for (int i = 0; i < n; i++) for (int c = 0; c < 4; c++) { // край
            int a = i + (c == 1 || c == 2 ? 1 : 0);
            float low = c >= 2 ? 1 : 0, u = a / (float) n, blow = low * (0.05f + 0.045f * MathHelper.sin(u * 9 - time * 0.09f));
            put(at, out, g[a][k][0], g[a][k][1] - low * 0.4f, g[a][k][2] + blow, u, 0.5f + low * 0.125f, light, 0, 0.2f, 1, 235);
        }
    }
}
