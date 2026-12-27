package ua.shadowself.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.FairPiece;
import ua.shadowself.FairPlan;

import static ua.shadowself.client.Props.v;

/** Усе велике на ярмарку. Рух рахується з часу світу за {@link FairPlan}, тож карусель крутиться рівно, а тіні сидять точно в сідлах. */
public final class PieceRenderer extends EntityRenderer<FairPiece> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    private static final int[] BULBS = {0xFFC070, 0xFF8A6A, 0xFFE0A0, 0xC79CFF, 0x8FE8D8};
    private static final int[] FLAGS = {Props.RUBY, Props.IVORY, Props.TEAL, Props.GOLD, Props.PLUM};

    public PieceRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public Identifier getTexture(FairPiece e) {
        return Props.LINEN;
    }

    @Override
    public boolean shouldRender(FairPiece e, net.minecraft.client.render.Frustum f, double x, double y, double z) {
        double r = switch (e.kind()) {
            case WHEEL -> 13;
            case CAROUSEL, RACE, WHALE -> 14;
            case GALLERY -> 15;
            case LIGHTS -> 60;
            default -> 5;
        };
        return e.shouldRender(x, y, z) && f.isVisible(new net.minecraft.util.math.Box(e.getX() - r, e.getY() - 6, e.getZ() - r, e.getX() + r, e.getY() + 24, e.getZ() + r));
    }

    static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    @Override
    public void render(FairPiece e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int around) {
        // Великі речі зʼявляються не всі разом: спершу карусель, потім хвилею до країв
        float wait = Math.min(26, (float) Math.hypot(e.getX(), e.getZ()) * 0.9f), up = ease((e.shown + delta - wait) / 26) * (1 - ease((e.fading + delta - 0.5f) / 26));
        if (e.fading == 0) up = ease((e.shown + delta - wait) / 26);
        if (up <= 0.01f) return;
        int light = LightmapTextureManager.pack(Math.max(11, LightmapTextureManager.getBlockLightCoordinates(around)), LightmapTextureManager.getSkyLightCoordinates(around));
        double time = e.getWorld().getTime() + (double) delta - 1;
        float slow = (float) (time % 72000);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        if (e.kind() != FairPiece.Kind.LIGHTS && e.kind() != FairPiece.Kind.WHALE) m.scale(1, up, 1);
        Props p = new Props(m, buffers, light);
        switch (e.kind()) {
            case CAROUSEL -> carousel(p, time, slow, up);
            case WHEEL -> wheel(p, time, slow, up);
            case BAND -> band(p, slow, up);
            case GALLERY -> gallery(p, e, time, slow, up);
            case STRIKER -> striker(p, e, time, slow, up);
            case CUPS -> cups(p, e, time, slow, up);
            case RACE -> race(p, e, time, slow, up);
            case GATE -> gate(p, e.number(), slow, up);
            case TABLE -> table(p, e.number(), slow);
            case BOAT -> boat(p, e.number(), slow, up);
            case HEAP -> heap(p, e.number(), slow, up);
            case DANCE -> dance(p, slow, up);
            case SEER -> seer(p, slow, up);
            case WHALE -> whale(p, e, time, slow, up);
            case LIGHTS -> lights(p, slow, up);
        }
        m.pop();
    }

    // ---- Дрібне приладдя ----

    static void block(Props p, BlockState s, double x, double y, double z, float turn, float size, boolean bright) {
        p.m.push();
        p.m.translate(x, y, z);
        p.m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn));
        p.m.scale(size, size, size);
        p.m.translate(-0.5, 0, -0.5);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(s, p.m, p.buffers, bright ? Props.FULL : p.light, OverlayTexture.DEFAULT_UV);
        p.m.pop();
    }

    static void block(Props p, Block b, double x, double y, double z, float turn, float size) {
        block(p, b.getDefaultState(), x, y, z, turn, size, false);
    }

    private static BlockState candle(Block b, int n) {
        return b.getDefaultState().with(CandleBlock.CANDLES, n).with(CandleBlock.LIT, true);
    }

    /** Ліхтар на гачку: гойдається й світить. */
    static void lantern(Props p, double x, double y, double z, float size, float time, boolean soul) {
        p.m.push();
        p.m.translate(x, y, z);
        float swing = 7 * MathHelper.sin(time * 0.045f + (float) (x * 3 + z));
        p.m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(swing));
        p.m.scale(size, size, size);
        p.m.translate(-0.5, -1, -0.5);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity((soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).getDefaultState().with(LanternBlock.HANGING, true), p.m, p.buffers, Props.FULL, OverlayTexture.DEFAULT_UV);
        p.m.pop();
        spot(p, x, y - 0.55 * size, z, 2.1f * size, soul ? 0x7FE8F0 : 0xFFB45E, 0.42f);
    }

    static void spot(Props p, double x, double y, double z, float size, int color, float power) {
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            o.spot(v(x, y, z), size, color, power);
            o.spot(v(x, y, z), size * 0.34f, color, Math.min(1, power * 1.6f));
        });
    }

    /** Звірина в ярмаркових барвах. */
    static void beast(Props p, int kind, int hue, float time, java.util.function.Consumer<Brush> pose) {
        Brush b = switch (kind) {
            case 0 -> new Deer(time);
            case 1 -> new Whale(time);
            case 2 -> new Fox(time);
            case 3 -> new Crane(time);
            case 5 -> new Jelly(time);
            default -> new Hound(time);
        };
        pose.accept(b);
        BOXES.clear();
        DROPS.clear();
        String name = switch (kind) {
            case 0 -> "deer";
            case 1 -> "whale";
            case 2 -> "fox";
            case 3 -> "crane";
            case 5 -> "jelly";
            default -> "hound";
        };
        switch (kind) {
            case 0 -> ((Deer) b).draw(BOXES, DROPS);
            case 1 -> ((Whale) b).draw(BOXES, DROPS);
            case 2 -> ((Fox) b).draw(BOXES, DROPS);
            case 3 -> ((Crane) b).draw(BOXES, DROPS);
            case 5 -> ((Jelly) b).draw(BOXES, DROPS);
            default -> ((Hound) b).draw(BOXES, DROPS);
        }
        Coat c = Coat.of("fair_" + name + "_" + hue, hue, () -> switch (kind) { // фарба не тече, тож і перемальовувати нічого
            case 0 -> new Deer.Skin(hue);
            case 1 -> new WhaleSkin(hue);
            case 2 -> new Fox.Skin(hue);
            case 3 -> new Crane.Skin(hue);
            case 5 -> new Jelly.Skin(hue);
            default -> new Hound.Skin(hue);
        }, 0);
        c.boxes(BOXES, p.m, p.buffers, p.light, OverlayTexture.DEFAULT_UV, 0.8f);
    }

    /** Кит, що пливе рівно, без дороги. */
    static float[] straight(float z, float beat, float bend) {
        float k = Math.max(0, 3 - z) / 13;
        return new float[]{0, (0.16f + 1.5f * k * k) * MathHelper.sin(beat + z * 0.23f) * bend, z};
    }

    // ---- Карусель ----

    /** Хто на котрому місці, якої масті й якого зросту. */
    private static final int[][] MOUNTS = {{0, Hide.GILT}, {1, Hide.MINT}, {2, Hide.ROSE}, {3, Hide.GILT}, {4, Hide.MINT}, {0, Hide.ROSE}, {2, Hide.GILT}, {1, Hide.ROSE}};
    private static final float[] SIZE = {0.98f, 0.21f, 1.3f, 1.0f, 1.12f, 0.98f, 1.3f, 0.21f};

    private static void carousel(Props p, double time, float slow, float up) {
        double turn = FairPlan.carousel(time);
        float r = 6.35f, roof = 4.9f;
        p.of(Props.LINEN);
        p.cone(roof, r, roof + 1.5, 2.2, 24, turn, Props.RUBY, Props.IVORY);
        p.cone(roof + 1.5, 2.2, roof + 3.1, 0.12, 24, turn, Props.RUBY, Props.IVORY);
        p.cone(roof, 0.9, roof - 0.02, r, 24, turn, Props.NAVY, Props.PLUM);
        p.valance(roof - 0.34, r + 0.05, 0.62, 24, turn, slow, Props.IVORY, Props.RUBY);
        for (int i = 0; i < 12; i++) { // стовп посередині: барвисті панелі
            double a = turn * -0.6 + i * Math.PI / 6, b = a + Math.PI / 6;
            int c = i % 3 == 0 ? Props.RUBY : i % 3 == 1 ? Props.IVORY : Props.TEAL;
            p.quad(v(Math.cos(a) * 1.05, 4.5, Math.sin(a) * 1.05), v(Math.cos(b) * 1.05, 4.5, Math.sin(b) * 1.05), v(Math.cos(b) * 0.86, 0.9, Math.sin(b) * 0.86), v(Math.cos(a) * 0.86, 0.9, Math.sin(a) * 0.86), 0, 0, 0.5f, 3.6f, c);
        }
        p.of(Props.GILT);
        p.cone(roof - 0.36, r + 0.09, roof + 0.02, r + 0.12, 24, turn, Props.WHITE);
        p.cone(0.72, 1.3, 0.95, 0.92, 12, turn * -0.6, Props.WHITE);
        p.cone(0.5, 0.4, 0.72, 1.3, 12, turn * -0.6, Props.WHITE);
        p.cone(4.5, 1.08, roof, 1.6, 12, turn * -0.6, Props.WHITE);
        p.cone(2.6, 1.02, 2.78, 1.05, 12, turn * -0.6, Props.WHITE);
        for (int i = 0; i < 24; i += 2) { // щитки над підзором
            double a = turn + (i + 0.5) * Math.PI / 12;
            p.m.push();
            p.m.translate(Math.cos(a) * (r + 0.14), roof - 0.1, Math.sin(a) * (r + 0.14));
            p.m.multiply(RotationAxis.POSITIVE_Y.rotation((float) (-a + Math.PI / 2)));
            p.box(-0.42, -0.26, -0.04, 0.42, 0.42, 0.05, Props.WHITE);
            p.m.pop();
        }
        float[][] at = new float[FairPlan.MOUNTS][];
        for (int i = 0; i < FairPlan.MOUNTS; i++) {
            double[] q = FairPlan.mount(i, time);
            at[i] = v(q[0] - 0.5, q[1], q[2] - 0.5);
            double lead = Math.toRadians(q[3]), px = at[i][0] - Math.sin(lead) * 0.5, pz = at[i][2] + Math.cos(lead) * 0.5; // перед сідлом, щоб було за що триматися
            p.bar(v(px, roof, pz), v(px, Math.max(0.12, q[1] - 0.55), pz), 0.03f, 0.03f, 6, Props.WHITE);
        }
        for (int i = 0; i < FairPlan.MOUNTS; i++) {
            double[] q = FairPlan.mount(i, time);
            int kind = MOUNTS[i][0];
            float rise = (float) Math.cos(time * 0.085 + i * 2.4), step = slow * 0.17f + i;
            p.m.push();
            p.m.translate(at[i][0], at[i][1] - (kind == 1 ? -0.05 : kind == 3 ? 0.95 : kind == 0 ? 0.85 : 0.6), at[i][2]);
            p.m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) -q[3]));
            p.m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-7 * rise));
            p.m.scale(SIZE[i], SIZE[i], SIZE[i]);
            beast(p, kind, MOUNTS[i][1], slow, b -> {
                if (b instanceof Deer d) {
                    d.run = 1;
                    d.stride = 1;
                    d.step = step;
                    d.watch = 0.6f;
                } else if (b instanceof Fox f) {
                    f.run = f.stride = 1;
                    f.step = step;
                } else if (b instanceof Hound h) {
                    h.run = h.stride = 1;
                    h.step = step;
                } else if (b instanceof Crane c) {
                    c.fly = 0.85f;
                    c.flap = slow * 0.12f;
                }
            });
            p.m.pop();
        }
        // Сідла: оксамит із китицями
        p.of(Props.LINEN);
        for (int i = 0; i < FairPlan.MOUNTS; i++) {
            double[] q = FairPlan.mount(i, time);
            p.m.push();
            p.m.translate(at[i][0], at[i][1], at[i][2]);
            p.m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) -q[3]));
            double top = new double[]{0.12, -0.04, 0.14, 0.02, 0.18, 0.12, 0.14, -0.04}[i], w = MOUNTS[i][0] == 1 ? 0.24 : 0.27;
            p.box(-w, top, -0.3, w, top + 0.07, 0.26, Props.RUBY);
            p.box(-w - 0.02, top - 0.26, -0.22, -w, top + 0.07, 0.18, Props.PLUM);
            p.box(w, top - 0.26, -0.22, w + 0.02, top + 0.07, 0.18, Props.PLUM);
            p.box(-w * 0.8, top + 0.07, -0.34, w * 0.8, top + 0.22, -0.26, Props.RUBY);
            p.m.pop();
        }
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 0; i < 48; i++) { // вогники біжать по краю
                double a = turn + i * Math.PI / 24;
                float on = 0.45f + 0.55f * Math.max(0, sin(slow * 0.22f - i * 0.785f));
                int c = i % 2 == 0 ? 0xFFD080 : 0xFFF0C8;
                float[] s = v(Math.cos(a) * (r + 0.2), roof - 0.38, Math.sin(a) * (r + 0.2));
                o.spot(s, 0.5f, c, 0.55f * on * up);
                o.spot(s, 0.16f, 0xFFFFFF, on * up);
            }
            for (int i = 0; i < 12; i++) {
                double a = turn + i * Math.PI / 6 + 0.13;
                for (int k = 0; k < 3; k++) o.spot(v(Math.cos(a) * (2 + k * 1.6), roof - 0.08, Math.sin(a) * (2 + k * 1.6)), 0.34f, 0xFFE0A0, (0.5f + 0.4f * sin(slow * 0.1f + i * 2 + k * 3)) * up);
            }
            o.spot(v(0, roof - 0.9, 0), 7, 0xFFB45E, 0.22f * up);
        });
        // Золота крапля, що світить усьому ярмаркові
        float beat = 1 + 0.05f * MathHelper.sin(slow * 0.09f);
        p.m.push();
        p.m.translate(0, roof + 4.05 + 0.12 * MathHelper.sin(slow * 0.03f), 0);
        p.m.scale(up / beat, up * beat, up / beat);
        Liquid.draw(p.m, p.buffers, Props.FULL, slow, 1.2f, Liquid.GOLD, 1, q -> q.orb(0, 0, 0, 0.66f, 1));
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            o.spot(v(0, 0, 0), 8, 0xFFB45E, 0.34f * up);
            o.spot(v(0, 0, 0), 2.6f, 0xFFD9A0, 0.5f * up);
        });
        p.m.pop();
    }

    // ---- Колесо ----

    private static void wheel(Props p, double time, float slow, float up) {
        double turn = FairPlan.wheel(time);
        float R = (float) FairPlan.WHEEL_R, y = (float) FairPlan.AXLE;
        p.of(Props.PLANK);
        for (int s = -1; s <= 1; s += 2) { // ноги літерою А з поперечинами
            float z = s * 1.75f;
            p.bar(v(0, y + 0.3, s * 1.15), v(3.6, 0, z), 0.17f, Props.WHITE);
            p.bar(v(0, y + 0.3, s * 1.15), v(-3.6, 0, z), 0.17f, Props.WHITE);
            p.bar(v(-2.35, y * 0.36, s * 1.54), v(2.35, y * 0.36, s * 1.54), 0.1f, Props.WHITE);
            p.bar(v(-1.2, y * 0.68, s * 1.35), v(1.2, y * 0.68, s * 1.35), 0.09f, Props.WHITE);
        }
        p.of(Props.GILT);
        p.bar(v(0, y, -1.3), v(0, y, 1.3), 0.2f, 0.2f, 8, Props.WHITE);
        int n = 40;
        for (int s = -1; s <= 1; s += 2) {
            float z = s * 0.62f;
            for (int i = 0; i < n; i++) {
                double a = turn + i * Math.PI * 2 / n, b = turn + (i + 1) * Math.PI * 2 / n;
                p.bar(v(cos(a) * R, y + sin(a) * R, z), v(cos(b) * R, y + sin(b) * R, z), 0.075f, i / 4 % 2 == 0 ? 0xFFD0D0 : Props.WHITE);
                if (i % 2 == 0) {
                    double c = turn + (i + 2) * Math.PI * 2 / n;
                    p.bar(v(cos(a) * R * 0.62, y + sin(a) * R * 0.62, z), v(cos(c) * R * 0.62, y + sin(c) * R * 0.62, z), 0.045f, Props.WHITE);
                }
            }
            for (int j = 0; j < FairPlan.CABINS; j++) {
                double a = turn + j * Math.PI * 2 / FairPlan.CABINS;
                p.bar(v(0, y, z), v(cos(a) * R, y + sin(a) * R, z), 0.055f, Props.WHITE);
            }
        }
        for (int j = 0; j < FairPlan.CABINS; j++) {
            double a = turn + j * Math.PI * 2 / FairPlan.CABINS;
            p.bar(v(cos(a) * R, y + sin(a) * R, -0.66), v(cos(a) * R, y + sin(a) * R, 0.66), 0.06f, Props.WHITE);
        }
        double cx = 0, cz = 0;
        int[] colors = {Props.RUBY, Props.TEAL, Props.GOLD, Props.PLUM, Props.ROSE};
        for (int j = 0; j < FairPlan.CABINS; j++) {
            double a = turn + j * Math.PI * 2 / FairPlan.CABINS;
            int c = colors[j % 5];
            double[] q = FairPlan.cabin(j, time);
            p.m.push();
            p.m.translate(cos(a) * R + cx, y + sin(a) * R, cz);
            p.m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) q[3]));
            p.of(Props.GILT);
            p.bar(v(0, 0, 0), v(0.6, -0.42, 0), 0.03f, Props.WHITE);
            p.bar(v(0, 0, 0), v(-0.6, -0.42, 0), 0.03f, Props.WHITE);
            for (int s = -1; s <= 1; s += 2) for (int k = -1; k <= 1; k += 2) p.bar(v(s * 0.62, -0.4, k * 0.4), v(s * 0.6, -2.2, k * 0.38), 0.026f, Props.WHITE);
            p.of(Props.LINEN); // дашок, лавка й бортик
            p.cone(-0.46, 0.92, -0.02, 0.05, 10, 0, c, Props.IVORY);
            p.valance(-0.44, 0.92, 0.2, 10, 0, slow, Props.IVORY, c);
            p.box(-0.64, -1.95, -0.42, 0.64, -1.86, 0.34, Props.mix(c, 0, 0.25f));
            p.of(Props.PLANK);
            p.box(-0.66, -2.42, -0.46, 0.66, -2.34, 0.5, Props.WHITE);
            p.box(-0.66, -2.36, -0.5, 0.66, -1.55, -0.44, Props.mix(c, 0xFFFFFF, 0.35f));
            p.box(-0.7, -2.36, -0.46, -0.64, -1.82, 0.5, Props.mix(c, 0xFFFFFF, 0.35f));
            p.box(0.64, -2.36, -0.46, 0.7, -1.82, 0.5, Props.mix(c, 0xFFFFFF, 0.35f));
            p.box(-0.66, -2.36, 0.44, 0.66, -2.08, 0.5, c);
            spot(p, 0, -0.56, 0.1, 1.3f, BULBS[j % 5], 0.5f * up);
            p.m.pop();
        }
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 0; i < 80; i++) { // три хвилі світла біжать по ободу
                double a = turn + i * Math.PI / 40;
                float on = 0.3f + 0.7f * (float) Math.pow(0.5 + 0.5 * sin(slow * 0.13f - i * 0.236f), 2);
                float[] s = v(cos(a) * (R + 0.02), y + sin(a) * (R + 0.02), i % 2 == 0 ? 0.74 : -0.74);
                o.spot(s, 0.72f, BULBS[i / 8 % 5], 0.6f * on * up);
                o.spot(s, 0.2f, 0xFFFFFF, on * up);
            }
            for (int j = 0; j < FairPlan.CABINS; j++) for (int k = 1; k < 6; k++) {
                double a = turn + j * Math.PI * 2 / FairPlan.CABINS;
                float d = R * k / 6.2f, on = 0.35f + 0.65f * Math.max(0, sin(slow * 0.16f - k * 0.9f + j % 2 * 3));
                o.spot(v(cos(a) * d, y + sin(a) * d, 0.7), 0.44f, 0xFFD9A0, 0.7f * on * up);
            }
            float b = 0.8f + 0.2f * sin(slow * 0.08f);
            o.spot(v(0, y, 0.9), 3.4f, 0xFFB45E, 0.6f * b * up);
            o.spot(v(0, y, 0.9), 1.1f, 0xFFF0D0, b * up);
        });
    }

    // ---- Музики ----

    private static void band(Props p, float slow, float up) {
        p.of(Props.PLANK);
        p.box(-2.3, 0.42, -1.2, 2.3, 0.6, 1.2, Props.WHITE);
        for (int i = -2; i <= 2; i++) p.box(i * 1.1 - 0.06, 0, -1.1, i * 1.1 + 0.06, 0.42, 1.1, 0xC8B090);
        for (int s = -1; s <= 1; s += 2) for (int k = -1; k <= 1; k += 2) { // колеса: це віз, з якого зняли борти
            float x = s * 1.7f, z = k * 1.3f;
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5, b = a + Math.PI / 5;
                p.bar(v(x + cos(a) * 0.5, 0.5 + sin(a) * 0.5, z), v(x + cos(b) * 0.5, 0.5 + sin(b) * 0.5, z), 0.055f, 0xD8A878);
                if (i % 2 == 0) p.bar(v(x, 0.5, z), v(x + cos(a) * 0.5, 0.5 + sin(a) * 0.5, z), 0.035f, 0xD8A878);
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            p.bar(v(s * 2.15, 0.5, -1.05), v(s * 2.15, 3.5, -1.05), 0.07f, Props.WHITE);
            p.bar(v(s * 2.15, 0.5, 1.05), v(s * 2.15, 3.1, 1.05), 0.07f, Props.WHITE);
        }
        p.of(Props.NIGHT).glow(true, p.light);
        int n = 14;
        float[][][] g = new float[n + 1][5][];
        for (int i = 0; i <= n; i++) for (int j = 0; j <= 4; j++) { // завіса зі зорями позаду
            float x = -2.15f + 4.3f * i / n;
            g[i][j] = v(x, 3.4 - j * 0.72, -1.05 + 0.09 * sin(i * 1.5f + slow * 0.03f) * (0.3f + j * 0.2f));
        }
        p.cloth(g, 0.3f, Props.WHITE);
        p.glow(false, LightmapTextureManager.pack(12, 15)).of(Props.LINEN);
        float[][][] r = new float[13][4][];
        for (int i = 0; i <= 12; i++) for (int j = 0; j <= 3; j++) {
            float u = i / 12f, w = j / 3f;
            r[i][j] = v(-2.35 + 4.7 * u, 3.5 - 0.42 * w - 0.22 * 4 * u * (1 - u) * (0.4 + w) + 0.03 * sin(u * 8 + slow * 0.06f), -1.2 + 2.5 * w);
        }
        p.cloth(r, 0.4f, Props.PLUM, Props.GOLD);
        for (int i = 0; i < 12; i++) p.quad(r[i][3], r[i + 1][3], v((r[i][3][0] + r[i + 1][3][0]) / 2 + 0.06, r[i][3][1] - 0.42, 1.34 + 0.05 * sin(slow * 0.09f + i)), v((r[i][3][0] + r[i + 1][3][0]) / 2 - 0.06, r[i][3][1] - 0.42, 1.34 + 0.05 * sin(slow * 0.09f + i)), 0, 0, 0.4f, 0.4f, i % 2 == 0 ? Props.PLUM : Props.GOLD);
        lantern(p, -1.8, 2.95, 1.1, 0.7f, slow, false);
        lantern(p, 1.8, 2.95, 1.1, 0.7f, slow + 30, true);
        spot(p, 0, 2.4, 0, 4.5f, 0xFFB45E, 0.2f * up);
        for (int i = 0; i < 5; i++) { // ноти, що злітають, - просто світні краплі
            float t = (slow * 0.012f + i * 0.2f) % 1;
            spot(p, -1.4 + i * 0.7 + 0.3 * sin(t * 7 + i), 1.9 + 2.2 * t, 0.7, 0.3f, BULBS[i], 0.9f * sin(t * Math.PI) * up);
        }
    }

    // ---- Тир ----

    private static void gallery(Props p, FairPiece e, double time, float slow, float up) {
        p.of(Props.PLANK); // прилавок
        p.box(-2.6, 0, -0.35, 2.6, 0.9, -0.25, 0xE0C8A8);
        p.box(-2.75, 0.9, -0.5, 2.75, 1.0, 0.18, Props.WHITE);
        for (int s = -1; s <= 1; s += 2) {
            p.bar(v(s * 2.65, 0, -0.3), v(s * 2.65, 3, -0.3), 0.075f, Props.WHITE);
            p.box(s * 2.6 - 0.05, 0, -0.35, s * 2.6 + 0.05, 0.9, 0.1, 0xE0C8A8);
        }
        p.of(Props.LINEN);
        float[][][] r = new float[13][3][];
        for (int i = 0; i <= 12; i++) for (int j = 0; j <= 2; j++) r[i][j] = v(-2.85 + 5.7 * i / 12, 3.2 - 0.25 * j - 0.18 * sin(i / 12f * Math.PI), -0.75 + 0.62 * j);
        p.cloth(r, 0.45f, Props.TEAL, Props.IVORY);
        for (int i = 0; i < 12; i++) p.quad(r[i][2], r[i + 1][2], v(r[i + 1][2][0] - 0.12, r[i][2][1] - 0.36, 0.52 + 0.04 * sin(slow * 0.08f + i)), v(r[i][2][0] + 0.12, r[i][2][1] - 0.36, 0.52 + 0.04 * sin(slow * 0.08f + i)), 0, 0, 0.45f, 0.36f, i % 2 == 0 ? Props.TEAL : Props.IVORY);
        for (int i = 0; i < 9; i++) spot(p, -1.6 + i * 0.4 + 0.1 * sin(i * 7), 1.08 + 0.04 * (i % 3), -0.2 + 0.09 * cos(i * 5), 0.24f, BULBS[i % 5], 0.95f * up); // краплі, якими кидають
        lantern(p, -2.35, 2.72, 0.2, 0.65f, slow, true);
        lantern(p, 2.35, 2.72, 0.2, 0.65f, slow + 20, true);
        // Далеке полотно: нічне море з хвилями на палях
        double deep = -(FairPlan.AIM_FAR - FairPlan.AIM_NEAR);
        p.m.push();
        p.m.translate(0, 0, deep);
        p.of(Props.PLANK);
        for (int s = -1; s <= 1; s += 2) p.bar(v(s * 5.5, 0, 0), v(s * 5.5, 5.3, 0), 0.13f, Props.WHITE);
        p.bar(v(-5.7, 5.2, 0), v(5.7, 5.2, 0), 0.11f, Props.WHITE);
        p.glow(true, 0).of(Props.NIGHT);
        float[][][] g = new float[23][8][];
        for (int i = 0; i <= 22; i++) for (int j = 0; j <= 7; j++) g[i][j] = v(-5.45 + 10.9 * i / 22, 5.1 - 4.9 * j / 7, 0.03 * sin(i + slow * 0.04f));
        p.cloth(g, 0.5f, Props.WHITE);
        // Місяць із паперу
        p.of(Props.PAPER);
        p.ball(3.4, 4.1, 0.1, 0.55, 0.55, 6, 12, 0xFFF2D0);
        int down = e.b();
        p.of(Props.TARGETS);
        for (int i = 0; i < FairPlan.TARGETS; i++) {
            double[] t = FairPlan.target(i, time);
            boolean hit = (down >> i & 1) != 0;
            float s = (float) t[2] * 1.45f, flip = hit ? 0.12f : 1, tilt = 0.16f * sin(time * 0.07 + i), z = i < 5 ? 0.62f : i < 9 ? 0.52f : 0.58f;
            int kind = i < 5 ? 0 : i < 9 ? 1 : 2;
            float c = cos(tilt) * s, k = sin(tilt) * s, w = kind == 1 ? -1 : 1, x = (float) t[0], y = (float) t[1] - (hit ? 0.3f : 0), u = kind * 0.25f, beat = kind == 2 ? 0.55f + 0.45f * Math.abs(sin(time * 0.6 + i)) : 1;
            p.quad(v(x - c * w * beat - k * flip, y + c * flip - k * w, z), v(x + c * w * beat - k * flip, y + c * flip + k * w, z), v(x + c * w * beat + k * flip, y - c * flip + k * w, z), v(x - c * w * beat + k * flip, y - c * flip - k * w, z), u, 0, u + 0.25f, 1, hit ? 0x9088A0 : Props.WHITE);
        }
        p.glow(false, LightmapTextureManager.pack(13, 15)).of(Props.LINEN);
        int[] sea = {0x2A3C7C, 0x24548C, 0x2F7A98};
        for (int row = 0; row < 3; row++) { // дощані хвилі ходять туди-сюди
            float z = 0.25f + row * 0.28f, off = 0.55f * sin(slow * 0.035f + row * 2), high = 1.25f - row * 0.32f;
            for (int i = 0; i < 33; i++) {
                float x0 = -5.4f + i * 10.8f / 33, x1 = x0 + 10.8f / 33, a = high + 0.2f * Math.abs(sin((x0 + off) * 1.6)), b = high + 0.2f * Math.abs(sin((x1 + off) * 1.6));
                p.quad(v(x0, a, z), v(x1, b, z), v(x1, 0.02, z), v(x0, 0.02, z), 0, 0, 0.33f, 1, sea[row]);
            }
        }
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 5; i++) { // завіса обабіч
            double x = s * (5.35 - i * 0.24), x1 = s * (5.35 - (i + 1) * 0.24), z = 1.1 + 0.06 * sin(i * 2 + slow * 0.03f);
            p.quad(v(x, 5.2, z), v(x1, 5.2, z + 0.05), v(x1 + s * 0.1 * i, 0, z + 0.05), v(x + s * 0.1 * i, 0, z), 0, 0, 0.24f, 5, i % 2 == 0 ? Props.RUBY : 0x94283A);
        }
        for (int i = 0; i < 14; i++) {
            float x0 = -5.6f + i * 0.8f, x1 = x0 + 0.8f;
            p.quad(v(x0, 5.4, 1.15), v(x1, 5.4, 1.15), v(x1 - 0.14, 4.75 - 0.1 * sin(slow * 0.05f + i), 1.2), v(x0 + 0.14, 4.75 - 0.1 * sin(slow * 0.05f + i), 1.2), 0, 0, 0.8f, 0.6f, i % 2 == 0 ? Props.RUBY : Props.GOLD);
        }
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 0; i < 26; i++) {
                float on = 0.5f + 0.5f * sin(slow * 0.2f + i * 1.57f);
                o.spot(v(-5.5 + i * 0.44, 5.42, 1.22), 0.4f, i % 2 == 0 ? 0xFFC070 : 0x8FE8D8, (0.35f + 0.65f * on) * up);
            }
            o.spot(v(3.4, 4.1, 0.5), 2.6f, 0xFFE8B0, 0.35f * up);
            for (int i = 0; i < 18; i++) o.spot(v(-5 + i * 0.61, 3 + 1.8 * sin(i * 7.7), 0.12), 0.18f, 0xE0E8FF, (0.4f + 0.4f * sin(slow * 0.06f + i * 2)) * up);
        });
        p.m.pop();
    }

    // ---- Силомір ----

    private static void striker(Props p, FairPiece e, double time, float slow, float up) {
        double t = time - e.since();
        p.of(Props.PLANK);
        p.box(-0.62, 0, -0.32, 0.62, 0.22, 0.5, 0xD8B890);
        p.box(-0.42, 0.2, -0.16, 0.42, 6.1, 0.02, Props.WHITE);
        p.of(Props.LINEN); // шкала: знизу мʼятна, вгорі червона
        int[] scale = {Props.TEAL, Props.TEAL, Props.MOSS, Props.MOSS, Props.GOLD, Props.GOLD, 0xE08040, 0xE08040, Props.RUBY, Props.RUBY};
        for (int i = 0; i < 10; i++) p.box(-0.3, 0.5 + i * 0.5, 0.02, 0.3, 0.94 + i * 0.5, 0.06, scale[i]);
        p.of(Props.GILT);
        for (int s = -1; s <= 1; s += 2) p.bar(v(s * 0.42, 0.2, 0.04), v(s * 0.42, 6.1, 0.04), 0.05f, Props.WHITE);
        p.cone(6.45, 0.34, 6.75, 0.24, 12, 0, Props.WHITE); // дзвін
        p.cone(6.38, 0.42, 6.45, 0.34, 12, 0, Props.WHITE);
        p.cone(6.75, 0.24, 6.92, 0.04, 12, 0, Props.WHITE);
        p.box(-0.06, 6, -0.12, 0.06, 7, -0.04, Props.WHITE);
        // Ковадло, по якому бʼють
        float pressed = e.a() == 2 ? 0.1f * (float) Math.exp(-t * 0.25) : 0;
        p.of(Props.PLANK);
        p.box(-0.4, 0, 0.6, 0.4, 0.2, 1.3, 0xB89878);
        p.of(Props.LINEN);
        p.box(-0.34, 0.2, 0.64, 0.34, 0.34 - pressed, 1.26, Props.RUBY);
        p.of(Props.GILT);
        p.box(-0.42, 0.17, 0.57, 0.42, 0.23, 1.33, Props.WHITE);
        float power = e.b() / 1000f, high = e.a() != 2 ? 0 : t < 26 * power ? power * (float) (1 - Math.pow(1 - t / (26 * power + 0.01), 2)) : power * Math.max(0, 1 - (float) Math.pow(Math.max(0, t - 26 * power - 5) / 22, 2));
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 0; i < 10; i++) { // лампи запалюються одна за одною
                float on = high * 10 > i ? 1 : 0.22f + 0.1f * sin(slow * 0.12f + i);
                for (int s = -1; s <= 1; s += 2) o.spot(v(s * 0.42, 0.72 + i * 0.5, 0.14), 0.62f, i < 4 ? 0x60E8C0 : i < 8 ? 0xFFC860 : 0xFF6A50, on * up);
            }
            o.spot(v(0, 0.6 + 5.4 * high, 0.2), 1.1f, 0xFFE8B0, 0.9f * up);
            o.spot(v(0, 0.6 + 5.4 * high, 0.2), 0.36f, 0xFFFFFF, up);
            if (e.a() == 2 && power >= 0.93f && t > 26 * power) o.spot(v(0, 6.6, 0.2), 4 * (float) Math.exp(-(t - 26 * power) * 0.08), 0xFFE0A0, 0.9f);
        });
        if (e.a() == 1) { // повзунок, що бігає збоку: влучити, коли він угорі
            double g = FairPlan.gauge(t);
            p.of(Props.PLANK);
            p.box(0.72, 0.4, 0.5, 0.92, 2.5, 0.58, 0x9A7858);
            p.of(Props.LINEN);
            p.box(0.76, 2.24, 0.58, 0.88, 2.42, 0.6, Props.RUBY);
            p.box(0.76, 1.86, 0.58, 0.88, 2.24, 0.6, Props.GOLD);
            spot(p, 0.82, 0.5 + 1.9 * g, 0.66, 0.75f, g > 0.93 ? 0xFF6A50 : g > 0.72 ? 0xFFC860 : 0x60E8C0, 1);
        }
        lantern(p, -0.75, 3.6, 0.1, 0.6f, slow, false);
    }

    // ---- Стаканчики ----

    private static final double SHOW = 38;

    private static void cups(Props p, FairPiece e, double time, float slow, float up) {
        p.of(Props.PLANK);
        for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 2; k++) p.bar(v(s * 0.85, 0, -0.2 + k * 0.6), v(s * 0.8, 0.84, -0.2 + k * 0.6), 0.05f, Props.WHITE);
        p.box(-1.05, 0.84, -0.4, 1.05, 0.9, 0.55, Props.WHITE);
        p.of(Props.LINEN);
        p.box(-1.07, 0.9, -0.42, 1.07, 0.92, 0.57, Props.PLUM);
        for (int i = 0; i < 10; i++) {
            double x = -1.07 + i * 0.214;
            p.quad(v(x, 0.92, 0.575), v(x + 0.214, 0.92, 0.575), v(x + 0.15, 0.62 - 0.02 * sin(slow * 0.07f + i), 0.6), v(x + 0.064, 0.62 - 0.02 * sin(slow * 0.07f + i), 0.6), 0, 0, 0.21f, 0.3f, i % 2 == 0 ? Props.PLUM : Props.GOLD);
        }
        int streak = Math.max(0, e.a() - 1), seed = e.b(), picked = e.c() - 1, hid = FairPlan.hidden(seed);
        double t = time - e.since();
        boolean on = e.a() > 0;
        for (int i = 0; i < 3; i++) {
            double[] c = on ? FairPlan.cup(seed, streak, i, t - SHOW) : new double[]{(i - 1) * 0.52, 0};
            boolean moth = on && i == hid;
            // Підняті, поки показує нічницю; а потім той, що обрали, - і той, де вона була
            double lift = !on ? moth ? 0 : 0.0 : t < SHOW ? (i == hid ? 0.42 * ease((float) (Math.min(t / 9, (SHOW - t) / 9))) : 0) : 0;
            int place = on ? FairPlan.place(seed, streak, i) : i;
            if (picked >= 0 && (place == picked || moth)) lift = 0.42;
            if (moth && lift > 0.05) spot(p, c[0], 1.02 + 0.05 * sin(slow * 0.4f), 0.12 + c[1], 0.55f, 0xFFC060, 0.95f * up);
            p.m.push();
            p.m.translate(c[0], 0.92 + lift, 0.12 + c[1]);
            p.m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (-lift * 60)));
            p.of(Props.GILT);
            p.cone(0, 0.19, 0.05, 0.19, 12, 0, Props.WHITE);
            p.cone(0.3, 0.125, 0.34, 0.125, 12, 0, Props.WHITE);
            p.of(Props.LINEN);
            p.cone(0.05, 0.18, 0.3, 0.13, 12, 0, 0x3A8E92, Props.IVORY);
            p.cone(0.34, 0.12, 0.36, 0, 12, 0, 0x3A8E92, Props.IVORY);
            p.m.pop();
        }
        block(p, candle(Blocks.PURPLE_CANDLE, 3), -0.86, 0.92, -0.1, 0, 0.7f, true);
        spot(p, -0.86, 1.4, -0.1, 1.3f, 0xFFB45E, 0.4f * up);
    }

    // ---- Перегони ----

    /** Масть кожного бігуна: колір стрічки на шиї. */
    static final int[] RIBBON = {Props.GOLD, 0xE8703C, 0x8FD0F0, Props.TEAL, 0x8A7CE0};

    private static void race(Props p, FairPiece e, double time, float slow, float up) {
        double t = time - e.since(), start = FairPlan.START;
        int seed = e.a();
        // Ворота старту: дві жердини зі стрічкою, а довкола озера - ланцюжок вогників
        double in = FairPlan.TRACK - 0.55, out = FairPlan.TRACK + FairPlan.RUNNERS * FairPlan.LANE + 0.25;
        float[] a = v(cos(start) * in, 0, sin(start) * in), b = v(cos(start) * out, 0, sin(start) * out);
        p.of(Props.GILT);
        p.bar(a, v(a[0], 2.5, a[2]), 0.05f, Props.WHITE);
        p.bar(b, v(b[0], 2.5, b[2]), 0.05f, Props.WHITE);
        p.of(Props.LINEN);
        for (int i = 0; i < 10; i++) { // шахова дошка вгорі й унизу
            float u = i / 10f, w = (i + 1) / 10f;
            for (int k = 0; k < 2; k++) p.quad(v(MathHelper.lerp(u, a[0], b[0]), 2.5 - k * 0.22, MathHelper.lerp(u, a[2], b[2])), v(MathHelper.lerp(w, a[0], b[0]), 2.5 - k * 0.22, MathHelper.lerp(w, a[2], b[2])), v(MathHelper.lerp(w, a[0], b[0]), 2.28 - k * 0.22, MathHelper.lerp(w, a[2], b[2])), v(MathHelper.lerp(u, a[0], b[0]), 2.28 - k * 0.22, MathHelper.lerp(u, a[2], b[2])), 0, 0, 0.2f, 0.2f, (i + k) % 2 == 0 ? 0x2A2438 : Props.IVORY);
            double r0 = in + (out - in) * u, r1 = in + (out - in) * w;
            for (int k = 0; k < 2; k++) {
                double g = start - 0.03 + k * 0.03, h = g + 0.03;
                p.quad(v(cos(g) * r0, 0.02, sin(g) * r0), v(cos(g) * r1, 0.02, sin(g) * r1), v(cos(h) * r1, 0.02, sin(h) * r1), v(cos(h) * r0, 0.02, sin(h) * r0), 0, 0, 0.2f, 0.2f, (i + k) % 2 == 0 ? 0x2A2438 : Props.IVORY);
            }
        }
        boolean running = t > 0 && t < FairPlan.RACE_LONG + 40;
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 0; i < 44; i++) {
                double g = i * Math.PI / 22, far = out + 0.05;
                float on = running ? 0.4f + 0.6f * Math.max(0, sin(slow * 0.3f - i * 0.6f)) : 0.4f + 0.15f * sin(slow * 0.07f + i);
                o.spot(v(cos(g) * far, 0.1, sin(g) * far), 0.34f, 0xFFC070, on * 0.75f * up);
            }
            if (t > -62 && t < 0) { // три, два, один
                int left = (int) Math.ceil(-t / 20);
                for (int i = 0; i < left && i < 3; i++) o.spot(v(MathHelper.lerp(0.3f + i * 0.2f, a[0], b[0]), 2.85, MathHelper.lerp(0.3f + i * 0.2f, a[2], b[2])), 0.8f, 0xFF7050, 1);
            }
        });
        for (int i = 0; i < FairPlan.RUNNERS; i++) runner(p, i, seed, t, slow, (e.b() >> i & 1) != 0, up);
    }

    /** Мале сарнятко, лисеня, журавлик, медузка й китеня: кожне біжить по-своєму. */
    private static void runner(Props p, int i, int seed, double t, float slow, boolean chosen, float up) {
        float k = FairPlan.run(seed, i, (float) t), speed = t > 0 ? (FairPlan.run(seed, i, (float) t + 1) - k) / 0.00245f : 0;
        double[] q = FairPlan.lane(i, k);
        boolean idle = FairPlan.idles(seed, i, (float) t);
        float go = MathHelper.clamp(speed, 0, 1.4f), step = k * 330 + i;
        float hop = switch (i) {
            case 0 -> go > 0.2f ? 0.16f * Math.abs(sin(step * 0.5)) : 0.05f * Math.max(0, sin(slow * 0.3f)); // перед стартом тупцює
            case 2 -> go > 0.2f ? 0.34f * Math.max(0, sin(step * 0.12)) : 0;
            case 3 -> 0.12f + 0.1f * AbyssJellyPulse(t);
            case 4 -> 0.34f + 0.08f * sin(slow * 0.09f);
            default -> go > 0.2f ? 0.07f * Math.abs(sin(step * 0.6)) : 0;
        };
        p.m.push();
        p.m.translate(q[0] - 0.5, hop, q[1] - 0.5);
        p.m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) -q[2] + (idle && i == 1 ? slow * 24 : 0)));
        float s = new float[]{0.42f, 0.5f, 0.4f, 0.36f, 0.075f}[i] * up;
        p.m.scale(s, s, s);
        if (i == 4) p.m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(t > 0 && k < 1 && t % 160 > 128 ? (float) ((t % 160 - 128) * 11.25) : 4 * sin(slow * 0.06f))); // з радощів крутить бочку
        p.light = LightmapTextureManager.pack(13, 15);
        int kind = new int[]{0, 2, 3, 5, 1}[i];
        BOXES.clear();
        DROPS.clear();
        float time = slow + i * 37;
        switch (kind) {
            case 0 -> {
                Deer d = new Deer(time);
                d.horn = 0;
                d.stride = Math.min(1, go * 1.4f);
                d.run = MathHelper.clamp(go * 1.6f - 0.4f, 0, 1);
                d.step = step * 0.5f;
                d.watch = 1 - d.run;
                d.draw(BOXES, DROPS);
                Coat.of("ink_deer", Hide.DEER, Deer.Skin::new, (long) slow).boxes(BOXES, p.m, p.buffers, p.light, OverlayTexture.DEFAULT_UV, 1);
            }
            case 2 -> {
                Fox f = new Fox(time);
                f.stride = Math.min(1, go * 1.4f);
                f.run = MathHelper.clamp(go * 1.6f - 0.4f, 0, 1);
                f.step = step * 0.6f;
                f.wiggle = t < 0 && t > -60 ? 1 : 0;
                f.stalk = f.wiggle;
                f.draw(BOXES, DROPS);
                Coat.of("dusk_fox", Hide.FOX, Fox.Skin::new, (long) slow).boxes(BOXES, p.m, p.buffers, p.light, OverlayTexture.DEFAULT_UV, 1);
            }
            case 3 -> {
                Crane c = new Crane(time);
                c.fly = MathHelper.clamp(hop * 3, 0, 0.8f);
                c.flap = slow * 0.5f;
                c.stride = Math.min(1, go * 1.4f);
                c.step = step * 0.5f;
                c.preen = idle ? 1 : 0;
                c.draw(BOXES, DROPS);
                Coat.of("rhyme_crane", Hide.CRANE, Crane.Skin::new, (long) slow).boxes(BOXES, p.m, p.buffers, p.light, OverlayTexture.DEFAULT_UV, 1);
            }
            case 5 -> {
                Jelly j = new Jelly(time);
                j.squash = go > 0.2f ? 0.5f - (float) AbyssJellyPulse(t) : 0;
                j.draw(BOXES, DROPS);
                Coat.of("sky_jelly", Hide.JELLY, Jelly.Skin::new, (long) slow).boxes(BOXES, p.m, p.buffers, Props.FULL, OverlayTexture.DEFAULT_UV, 1);
            }
            default -> {
                float beat = time * 0.13f;
                new Whale(time) {
                    @Override
                    float[] spine(float z) {
                        return straight(z, beat, 1);
                    }
                }.draw(BOXES, DROPS);
                Coat.of("whale", Hide.WHALE, WhaleSkin::new, (long) slow).boxes(BOXES, p.m, p.buffers, p.light, OverlayTexture.DEFAULT_UV, 1);
            }
        }
        p.m.pop();
        // Стрічка свого кольору, а над тим, на кого поставили, - ще й зірка
        spot(p, q[0] - 0.5, hop + (i == 4 ? 0.35 : 0.78) + (chosen ? 0.1 * sin(slow * 0.2f) : 0), q[1] - 0.5, chosen ? 0.75f : 0.3f, RIBBON[i], (chosen ? 1 : 0.7f) * up);
    }

    private static float AbyssJellyPulse(double t) {
        return ua.shadowself.AbyssJelly.push((float) Math.max(0, t) * 3, 0);
    }

    // ---- Арка ----

    private static void gate(Props p, int i, float slow, float up) {
        int[] pair = {FLAGS[i % 5], FLAGS[(i + 1) % 5]};
        p.light = LightmapTextureManager.pack(12, 15);
        p.of(Props.LINEN);
        for (int side = -1; side <= 1; side += 2) { // довгі полотнища на стовпах, підхоплені посередині
            for (int face = -1; face <= 1; face += 2) {
                float[][][] g = new float[5][9][];
                for (int a = 0; a <= 4; a++) for (int j = 0; j <= 8; j++) {
                    double u = a / 4.0 - 0.5, h = j / 8.0, tight = 1 - 0.45 * Math.exp(-Math.pow((h - 0.55) / 0.12, 2));
                    g[a][j] = v(side * 3.2 + u * 0.95 * tight + 0.04 * sin(slow * 0.05f + j), 6 - 4.6 * h, face * (0.62 + 0.10 * sin(h * 6 + slow * 0.04f + side)));
                }
                p.cloth(g, 0.3f, pair[0], pair[1]);
            }
        }
        for (int face = -1; face <= 1; face += 2) {
            float[] last = null;
            for (int k = 0; k <= 16; k++) { // хвилі тканини під перекладиною
                double u = k / 16.0, x = -3 + 6 * u, dip = 0.55 * Math.abs(Math.sin(u * Math.PI * 3));
                float[] now = v(x, 6.55 - dip - 0.15, face * 0.6);
                if (last != null) p.quad(v(last[0], 6.95, face * 0.58), v(now[0], 6.95, face * 0.58), now, last, 0, 0, 0.37f, 0.8f, pair[k / 2 % 2]);
                last = now;
            }
        }
        lantern(p, -1.6, 5.95, 0, 0.95f, slow, i % 2 == 0);
        lantern(p, 1.6, 5.95, 0, 0.95f, slow + 40, i % 2 == 0);
        lantern(p, 0, 5.7, 0, 1.2f, slow + 20, i % 2 == 1);
        spot(p, 0, 7.9, 0, 2.2f, BULBS[i], 0.6f * up);
    }

    // ---- Столи, човни, купи ----

    private static void table(Props p, int i, float slow) {
        p.of(Props.PLANK);
        p.bar(v(0, 0, 0), v(0, 0.8, 0), 0.14f, 0.1f, 8, 0xD0A880);
        p.cone(0.8, 0.86, 0.88, 0.86, 14, 0.2, Props.WHITE);
        p.of(Props.LINEN);
        p.cone(0.885, 0.88, 0.89, 0, 14, 0.2, i % 2 == 0 ? Props.IVORY : Props.ROSE, i % 2 == 0 ? 0xE0C8A8 : Props.IVORY);
        p.valance(0.885, 0.88, 0.24, 14, 0.2, slow, i % 2 == 0 ? Props.RUBY : Props.TEAL, Props.IVORY);
        // Ослінчики
        double[][] seats = {{-0.35, -0.95}, {0.25, 0.95}, {0.45, -0.95}};
        for (int k = 0; k < (i == 1 ? 3 : 2); k++) block(p, Blocks.STRIPPED_DARK_OAK_LOG, seats[k][0], 0, seats[k][1], k * 31, 0.48f);
        block(p, candle(i % 2 == 0 ? Blocks.ORANGE_CANDLE : Blocks.PURPLE_CANDLE, 2 + i % 2), 0.02, 0.89, 0.02, 0, 0.7f, true);
        spot(p, 0.02, 1.36, 0.02, 1.5f, 0xFFB45E, 0.42f);
        if (i % 2 == 0) block(p, Blocks.CAKE, 0.42, 0.89, 0.26, 20, 0.36f);
        else block(p, Blocks.FLOWER_POT, -0.44, 0.89, 0.3, 0, 0.5f);
        p.of(Props.GILT);
        for (int k = 0; k < 3; k++) { // тарелі й кухлі
            double a = k * 2.1 + i, x = Math.cos(a) * 0.52, z = Math.sin(a) * 0.52;
            p.cone(0.89, 0.13, 0.91, 0.17, 10, 0, Props.WHITE);
            p.m.push();
            p.m.translate(x, 0, z);
            p.cone(0.89, 0.1, 0.905, 0.17, 10, 0, Props.WHITE);
            p.m.pop();
        }
    }

    private static void boat(Props p, int i, float slow, float up) {
        int c = FLAGS[i % 5];
        p.m.push();
        p.m.translate(0, 0.16 * sin(slow * 0.03f + i * 1.7f), 0);
        p.m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(2.6f * sin(slow * 0.027f + i)));
        p.m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(3.4f * sin(slow * 0.021f + i * 2)));
        p.of(Props.PLANK);
        int n = 10, k = 5;
        float[][][] g = new float[n + 1][k * 2 + 1][];
        for (int a = 0; a <= n; a++) for (int j = 0; j <= k * 2; j++) { // корпус: кермо й ніс задерті
            float u = a / (float) n * 2 - 1, w = j / (float) k - 1, wide = 0.95f * (float) Math.pow(1 - Math.pow(Math.abs(u), 2.4), 0.6), rim = 0.72f + 0.62f * u * u;
            double t = w * Math.PI / 2;
            g[a][j] = v(Math.sin(t) * wide, rim - Math.cos(t) * (0.85 + 0.1 * (1 - u * u)) * (1 - 0.35 * u * u), u * 2.5);
        }
        p.cloth(g, 0.45f, Props.WHITE, 0xE8D0B0);
        p.of(Props.LINEN);
        for (int a = 0; a < n; a++) for (int s = 0; s < 2; s++) { // мальований бортик
            float[] x = g[a][s * k * 2], y = g[a + 1][s * k * 2];
            p.quad(v(x[0] * 1.03, x[1] + 0.05, x[2]), v(y[0] * 1.03, y[1] + 0.05, y[2]), v(y[0] * 1.04, y[1] - 0.16, y[2]), v(x[0] * 1.04, x[1] - 0.16, x[2]), 0, 0, 0.5f, 0.2f, a % 2 == 0 ? c : Props.IVORY);
        }
        p.of(Props.PLANK);
        p.box(-0.85, 0.42, -0.9, 0.85, 0.49, -0.55, Props.WHITE);
        p.box(-0.85, 0.42, 0.6, 0.85, 0.49, 0.95, Props.WHITE);
        if (i % 3 != 2) {
            p.bar(v(0, 0, 0.1), v(0, 3.6, 0.05), 0.07f, 0.045f, 6, Props.WHITE);
            p.bar(v(-1.15, 3.1, 0.12), v(1.15, 3.1, 0.12), 0.04f, Props.WHITE);
            p.of(Props.LINEN);
            float[][][] w = new float[9][5][];
            for (int a = 0; a <= 8; a++) for (int j = 0; j <= 4; j++) {
                double u = a / 8.0 * 2 - 1, h = j / 4.0;
                w[a][j] = v(u * (1.1 - 0.1 * h), 3.08 - 1.9 * h, 0.14 + (0.42 + 0.06 * sin(slow * 0.06f + i)) * Math.sin(h * Math.PI) * (1 - 0.4 * u * u));
            }
            p.cloth(w, 0.28f, c, Props.IVORY);
        } else { // вантажний: діжки й гарбузи
            block(p, Blocks.BARREL, 0.1, 0.12, -0.1, 14, 0.62f);
            block(p, Blocks.JACK_O_LANTERN.getDefaultState(), -0.32, 0.5, 0.75, 160, 0.5f, true);
            block(p, Blocks.HAY_BLOCK, 0.2, 0.12, 0.45, 40, 0.46f);
        }
        p.of(Props.GILT);
        float[] nose = v(0, 1.95, 2.72);
        p.bar(v(0, 1.2, 2.42), nose, 0.045f, Props.WHITE);
        p.of(Props.PAPER).glow(true, p.light);
        p.ball(0, 1.62, 2.78, 0.2, 0.27, 6, 10, i % 2 == 0 ? 0xFFD090 : 0xA0F0E0);
        spot(p, 0, 1.62, 2.78, 2.2f, i % 2 == 0 ? 0xFFB45E : 0x7FE8F0, 0.6f * up);
        p.m.pop();
    }

    /** Купи всячини: сіно, діжки, гарбузи-ліхтарі, квіти, дрова. */
    private static void heap(Props p, int i, float slow, float up) {
        switch (i % 5) {
            case 0 -> {
                block(p, Blocks.HAY_BLOCK, -0.55, 0, 0, 12, 0.95f);
                block(p, Blocks.HAY_BLOCK, 0.5, 0, -0.15, 80, 0.9f);
                block(p, Blocks.HAY_BLOCK, 0, 0.92, -0.05, 40, 0.8f);
                block(p, Blocks.JACK_O_LANTERN.getDefaultState(), 0.75, 0, 0.85, 200, 0.6f, true);
                block(p, Blocks.PUMPKIN, -0.3, 0, 0.9, 30, 0.45f);
                spot(p, 0.75, 0.35, 1.1, 1.8f, 0xFFA040, 0.45f * up);
            }
            case 1 -> {
                block(p, Blocks.BARREL, -0.5, 0, 0, 20, 0.85f);
                block(p, Blocks.BARREL, 0.42, 0, 0.1, -14, 0.85f);
                block(p, Blocks.BARREL, 0, 0.85, 0, 50, 0.75f);
                block(p, candle(Blocks.WHITE_CANDLE, 3), -0.62, 0.85, 0.2, 0, 0.7f, true);
                spot(p, -0.62, 1.32, 0.2, 1.3f, 0xFFB45E, 0.45f * up);
            }
            case 2 -> { // дерево з ліхтариками в діжці
                block(p, Blocks.BARREL, 0, 0, 0, 0, 0.7f);
                p.of(Props.PLANK);
                p.bar(v(0, 0.6, 0), v(0.1, 3, 0), 0.09f, 0.05f, 6, 0x8A7098);
                for (int k = 0; k < 7; k++) {
                    double a = k * 2.4, h = 1.6 + k * 0.24, r = 1.15 - k * 0.1;
                    float[] end = v(Math.cos(a) * r, h + 0.45, Math.sin(a) * r);
                    p.of(Props.PLANK).bar(v(0.05, h, 0), end, 0.035f, 0x8A7098);
                    p.of(Props.PAPER).ball(end[0], end[1] - 0.22 + 0.03 * sin(slow * 0.05f + k), end[2], 0.13, 0.17, 5, 8, Props.mix(BULBS[k % 5], 0xFFFFFF, 0.35f));
                    spot(p, end[0], end[1] - 0.22, end[2], 0.95f, BULBS[k % 5], 0.6f * up);
                }
            }
            case 3 -> {
                block(p, Blocks.JACK_O_LANTERN.getDefaultState(), -0.4, 0, 0.1, 170, 0.75f, true);
                block(p, Blocks.JACK_O_LANTERN.getDefaultState(), 0.45, 0, 0.3, 200, 0.5f, true);
                block(p, Blocks.PUMPKIN, 0.35, 0, -0.45, 20, 0.7f);
                block(p, Blocks.JACK_O_LANTERN.getDefaultState(), 0.3, 0.7, -0.45, 185, 0.42f, true);
                spot(p, -0.4, 0.4, 0.5, 2.2f, 0xFFA040, 0.5f * up);
            }
            default -> {
                block(p, Blocks.FLOWERING_AZALEA, -0.4, 0, 0, 0, 0.8f);
                block(p, Blocks.STRIPPED_CHERRY_LOG, 0.5, 0, -0.1, 30, 0.6f);
                block(p, Blocks.POTTED_AZURE_BLUET, 0.5, 0.6, -0.1, 0, 0.9f);
                block(p, candle(Blocks.PINK_CANDLE, 4), 0.35, 0, 0.55, 0, 0.9f, true);
                spot(p, 0.35, 0.5, 0.55, 1.4f, 0xFFB0A0, 0.45f * up);
            }
        }
    }

    // ---- Танцювальне коло ----

    private static void dance(Props p, float slow, float up) {
        float beat = 1 - slow % 10 / 10f;
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int r = 0; r < 3; r++) {
                float far = 1.1f + r * 0.95f + 0.1f * beat;
                int n = 14 + r * 12;
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n + (r % 2 == 0 ? 1 : -1) * slow * 0.006f;
                    float on = (0.25f + 0.6f * beat * (r == (int) (slow / 10) % 3 ? 1 : 0.35f)) * up;
                    o.spot(v(cos(a) * far, 0.05, sin(a) * far), 0.42f, BULBS[(i + r) % 5], on);
                }
            }
        });
    }

    // ---- Намет ворожки ----

    private static void seer(Props p, float slow, float up) {
        p.of(Props.NIGHT);
        int n = 10;
        for (int i = 0; i < n; i++) { // відкритий спереду
            double a = Math.PI / 2 + (i + 0.5) * Math.PI * 2 / n, b = a + Math.PI * 2 / n;
            if (i == 0 || i == n - 1 || i == n - 2 && false) continue;
            double w = 0.06 * sin(slow * 0.04f + i);
            p.quad(v(cos(a) * 1.25, 2.15, sin(a) * 1.25), v(cos(b) * 1.25, 2.15, sin(b) * 1.25), v(cos(b) * (1.62 + w), 0, sin(b) * (1.62 + w)), v(cos(a) * (1.62 + w), 0, sin(a) * (1.62 + w)), 0, 0, 0.9f, 2.1f, 0xB090E0);
        }
        p.cone(2.1, 1.5, 3.7, 0.05, n, Math.PI / 2 + Math.PI / n, 0xC0A0F0, 0x8868C0);
        p.of(Props.LINEN);
        p.valance(2.14, 1.5, 0.34, n, Math.PI / 2 + Math.PI / n, slow, Props.GOLD, Props.PLUM);
        p.of(Props.PLANK);
        p.bar(v(0, 0, 0.1), v(0, 0.55, 0.1), 0.16f, 0.12f, 8, Props.WHITE);
        p.of(Props.LINEN);
        p.cone(0.58, 0.52, 0.6, 0, 12, 0, Props.PLUM);
        p.valance(0.59, 0.52, 0.42, 12, 0, slow, Props.PLUM, 0x4A2468);
        float beat = 1 + 0.04f * sin(slow * 0.08f);
        p.m.push(); // жива крапля замість кришталевої кулі
        p.m.translate(0, 0.86 + 0.03 * sin(slow * 0.05f), 0.1);
        p.m.scale(beat, 1 / beat, beat);
        Liquid.draw(p.m, p.buffers, Props.FULL, slow, 1.4f, 0xA06CFF, 1, q -> q.orb(0, 0, 0, 0.2f, 1));
        p.m.pop();
        spot(p, 0, 0.88, 0.1, 1.9f, 0xB080FF, (0.5f + 0.12f * sin(slow * 0.11f)) * up);
        for (int i = 0; i < 6; i++) spot(p, 0.75 * cos(slow * 0.02f + i * 1.05), 1.5 + 0.2 * sin(slow * 0.03f + i * 2), 0.6 * sin(slow * 0.02f + i * 1.05), 0.24f, 0xE0C8FF, 0.8f * up);
        lantern(p, 0.9, 2.05, 1.25, 0.6f, slow, true);
    }

    // ---- Паперовий кит ----

    private static void whale(Props p, FairPiece e, double time, float slow, float up) {
        double t = time - e.since(), head = FairPlan.parade(t);
        float grow = up * ease((float) t / 50) * ease((float) (FairPlan.PARADE_LONG - t) / 40);
        if (grow < 0.02f) return;
        double mid = head - 0.76;
        float beat = slow * 0.07f, high = 3.75f + 0.1f * sin(slow * 0.12f);
        BOXES.clear();
        DROPS.clear();
        Whale w = new Whale(slow) {
            @Override
            float[] spine(float z) { // лежить уздовж кола, яким іде хода
                double a = mid + z / FairPlan.PARADE_R;
                float[] s = straight(z, beat, 0.55f);
                return v(Math.cos(a) * FairPlan.PARADE_R, high * grow + s[1], Math.sin(a) * FairPlan.PARADE_R);
            }
        };
        w.draw(BOXES, DROPS);
        Coat.of("paper_whale", Hide.PAPER, () -> new WhaleSkin(Hide.PAPER), (long) slow).boxes(BOXES, p.m, p.buffers, Props.FULL, OverlayTexture.DEFAULT_UV, 0.9f);
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = -6; i <= 6; i++) {
                double a = mid + i / FairPlan.PARADE_R;
                o.spot(v(Math.cos(a) * FairPlan.PARADE_R, high * grow, Math.sin(a) * FairPlan.PARADE_R), 3.6f, 0xFFA848, 0.2f * grow);
            }
        });
    }

    // ---- Гірлянди, прапорці й небесні ліхтарики ----

    private static void lights(Props p, float slow, float up) {
        if (up < 0.3f) return;
        float on = (up - 0.3f) / 0.7f;
        int back = p.light;
        p.light = LightmapTextureManager.pack(12, 15);
        float[] top = v(0, 8.0, 0);
        float[][] tent = new float[FairPlan.STALLS][];
        for (int i = 0; i < FairPlan.STALLS; i++) {
            double a = FairPlan.angle(i);
            tent[i] = v(Math.cos(a) * (FairPlan.RING + 1.4), 3.3, Math.sin(a) * (FairPlan.RING + 1.4));
        }
        float[][] arch = new float[5][], post = new float[AbyssWorks.POOLS][];
        for (int i = 0; i < 5; i++) {
            int[] a = AbyssWorks.arch(i);
            arch[i] = v(a[0], 7.3, a[1]);
        }
        p.of(Props.PLANK);
        for (int i = 0; i < post.length; i++) { // жердини позаду озерець
            int[] q = AbyssWorks.pool(i);
            double l = Math.hypot(q[0], q[1]), k = (l + 3.6) / l;
            post[i] = v(q[0] * k, 5.4, q[1] * k);
            p.bar(v(q[0] * k, 0, q[1] * k), post[i], 0.09f, 0.06f, 6, Props.WHITE);
        }
        p.of(Props.LINEN);
        for (int i = 0; i < post.length; i++) { // прапорці: стовп - стовп - арка
            float[] next = i % 2 == 0 ? post[i + 1] : arch[(i / 2 + 1) % 5], from = i % 2 == 0 ? arch[i / 2] : null;
            p.flags(post[i], next, 0.9f, 14, slow, FLAGS);
            if (from != null) p.flags(from, post[i], 0.9f, 12, slow, FLAGS);
        }
        for (int i = 0; i < FairPlan.STALLS; i++) {
            garland(p, tent[i], top, 1.9f, 14, slow + i * 50, on);
            if (i + 1 < FairPlan.STALLS) garland(p, tent[i], tent[i + 1], 0.7f, 8, slow + i * 31, on);
        }
        for (int i = 0; i < post.length; i++) garland(p, post[i], tent[nearest(post[i], tent)], 1.1f, 9, slow + i * 17, on);
        // Небесні ліхтарики: відпускають один за одним, і вони пливуть угору
        for (int i = 0; i < 22; i++) {
            float t = (slow * 0.0011f + Hide.hash(i, 3, 9)) % 1, a = Hide.hash(i, 1, 4) * MathHelper.TAU, r = 9 + 19 * Hide.hash(i, 2, 5), size = 0.24f + 0.14f * Hide.hash(i, 4, 6), fade = Math.min(1, Math.min(t * 12, (1 - t) * 5)) * on;
            if (fade < 0.05f) continue;
            double x = cos(a) * r + 2.2 * sin(t * 9 + i), y = 1.5 + 46 * t, z = sin(a) * r + 2.2 * cos(t * 7 + i * 2);
            p.of(Props.PAPER).glow(true, 0);
            p.ball(x, y, z, size * fade, size * 1.35 * fade, 5, 8, Props.mix(BULBS[i % 5], 0xFFF0D0, 0.55f));
            spot(p, x, y - size * 0.4, z, size * 5, 0xFFB45E, 0.5f * fade);
        }
        p.light = back;
    }

    private static int nearest(float[] at, float[][] all) {
        int best = 0;
        double low = 1e9;
        for (int i = 0; i < all.length; i++) {
            double d = Math.hypot(all[i][0] - at[0], all[i][2] - at[2]);
            if (d < low) {
                low = d;
                best = i;
            }
        }
        return best;
    }

    static void garland(Props p, float[] a, float[] b, float sag, int lamps, float time, float on) {
        int parts = lamps * 2;
        float[][] at = new float[parts + 1][];
        for (int i = 0; i <= parts; i++) {
            float t = i / (float) parts, bow = 4 * t * (1 - t), sway = 0.06f * MathHelper.sin(time * 0.05f + t * 5) * bow;
            at[i] = new float[]{a[0] + (b[0] - a[0]) * t + sway, a[1] + (b[1] - a[1]) * t - sag * bow, a[2] + (b[2] - a[2]) * t + sway * 0.7f};
        }
        p.of(Props.PLANK);
        for (int i = 0; i < parts; i++) p.bar(at[i], at[i + 1], 0.012f, 0.012f, 3, 0x605070);
        Metal.draw(p.m, p.buffers, Props.FULL, 1, o -> {
            for (int i = 1; i < parts; i += 2) {
                float shine = on * (0.82f + 0.18f * MathHelper.sin(time * 0.13f + i * 1.9f));
                float[] s = {at[i][0], at[i][1] - 0.09f, at[i][2]};
                int c = BULBS[(i / 2) % BULBS.length];
                o.spot(s, 0.8f, c, 0.5f * shine);
                o.spot(s, 0.28f, c, shine);
                o.spot(s, 0.13f, 0xFFFFFF, shine);
            }
        });
    }
}
