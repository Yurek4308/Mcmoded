package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Chess;
import ua.shadowself.ChessTable;
import ua.shadowself.Morph;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ua.shadowself.client.Props.v;

/** Стіл із живими фігурками: кожна - зменшений рідкий моб, що дихає, ходить полями й розтікається, коли його беруть. */
public class ChessRenderer extends EntityRenderer<ChessTable> {
    private static final int STEP = 10, MELT = 12;
    private static final float[] TALL = {0, 0.185f, 0.225f, 0.255f, 0.235f, 0.325f, 0.345f}, WIDE = {0, 0.15f, 0.19f, 0.17f, 0.19f, 0.19f, 0.19f};
    /** Безликі краплі: радіуси точених фігур знизу догори. */
    private static final float[][] TURNED = {{}, {0.06f, 0.055f, 0.03f, 0.024f, 0.03f, 0.044f, 0.046f, 0.03f, 0.004f}, {0.064f, 0.056f, 0.034f, 0.036f, 0.05f, 0.056f, 0.04f, 0.022f, 0.004f}, {0.064f, 0.054f, 0.03f, 0.024f, 0.026f, 0.044f, 0.04f, 0.022f, 0.003f},
            {0.068f, 0.06f, 0.044f, 0.04f, 0.04f, 0.044f, 0.058f, 0.056f, 0.02f}, {0.07f, 0.058f, 0.032f, 0.026f, 0.028f, 0.046f, 0.06f, 0.036f, 0.01f}, {0.072f, 0.06f, 0.036f, 0.03f, 0.032f, 0.05f, 0.056f, 0.044f, 0.012f}};
    private static final Map<String, LivingEntity> BODIES = new HashMap<>();
    /** Скільки фігурок намальовано востаннє: для перевірки. */
    public static int drawn;

    public ChessRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.9f;
    }

    static void clear() {
        BODIES.clear();
    }

    private static LivingEntity body(String id) {
        if (id.isEmpty()) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        LivingEntity e = BODIES.computeIfAbsent(id, k -> Mask.make(Morph.type("minecraft:" + k)));
        if (e != null && e.getWorld() != mc.world) {
            BODIES.clear();
            return body(id);
        }
        return e;
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void render(ChessTable e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float up = ease(e.shown), time = e.age + delta;
        Vec3d cam = dispatcher.camera.getPos(), at = e.getLerpedPos(delta);
        double far = at.distanceTo(cam);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        m.scale(1, up, 1);
        Props p = new Props(m, buffers, light);
        p.of(Props.PLANK);
        p.bar(v(0, 0, 0), v(0, 0.76, 0), 0.17f, 0.11f, 8, 0x8E6AA8);
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + Math.PI / 4;
            p.bar(v(0, 0.1, 0), v(Math.cos(a) * 0.52, 0.015, Math.sin(a) * 0.52), 0.07f, 0.045f, 6, 0x7C5A96);
        }
        double h = ChessTable.HALF;
        p.box(-h - 0.07, 0.77, -h - 0.07, h + 0.07, ChessTable.TOP - 0.012, h + 0.07, 0x6E5088);
        p.of(Props.GILT);
        for (int s = -1; s <= 1; s += 2) {
            p.box(-h - 0.085, 0.8, s * (h + 0.06) - 0.02, h + 0.085, ChessTable.TOP + 0.012, s * (h + 0.06) + 0.02, Props.WHITE);
            p.box(s * (h + 0.06) - 0.02, 0.8, -h - 0.085, s * (h + 0.06) + 0.02, ChessTable.TOP + 0.012, h + 0.085, Props.WHITE);
        }
        m.pop();
        if (up < 0.9f) return;
        m.push();
        board(e, m, buffers, time);
        m.pop();
        drawn = 0;
        if (far > 40) return;
        Chess c = e.board();
        int last = e.last(), move = last < 0 ? -1 : last & 0xFFFF, taken = e.taken();
        float since = time - e.moved, end = e.overAt < 0 ? 0 : time - e.overAt;
        for (int sq = 0; sq < 64; sq++) {
            int piece = c.at[sq];
            if (piece == 0) continue;
            Vec3d on = e.cell(sq).subtract(at);
            float hop = 0, rise = 1, walk = 0;
            if (move >= 0 && Chess.to(move) == sq && since < STEP) { // іде зі свого поля; кінь перестрибує
                float k = ease(since / STEP);
                Vec3d from = e.cell(Chess.from(move)).subtract(at);
                on = from.lerp(on, k);
                hop = MathHelper.sin(k * MathHelper.PI) * (Math.abs(piece) == Chess.KNIGHT ? 0.2f : taken != 0 ? 0.09f : 0.02f);
                walk = 1;
            }
            boolean loser = e.result() == Chess.WHITE && piece < 0 || e.result() == Chess.BLACK && piece > 0;
            if (loser && Math.abs(piece) == Chess.KING) rise = 1 - ease((end - 14) / 26);
            else if (loser) hop = 0;
            else if (e.result() == Chess.WHITE || e.result() == Chess.BLACK) hop += 0.07f * Math.abs(MathHelper.sin(end * 0.28f + sq * 0.7f)) * Math.min(1, end / 10);
            boolean fear = Math.abs(piece) == Chess.KING && e.result() == Chess.GOES && c.check(piece > 0 ? 1 : -1);
            figure(e, piece, on, hop, rise, walk, fear, sq, time, delta, m, buffers, cam, light, far);
        }
        if (move >= 0 && taken != 0 && since < STEP * 0.6f + MELT) { // кого взяли, той розтікається під тим, хто став на його місце
            int spot = e.victimAt();
            figure(e, taken, e.cell(spot).subtract(at), 0, 1 - ease((since - STEP * 0.6f) / MELT), 0, false, spot, time, delta, m, buffers, cam, light, far);
        }
    }

    private static void board(ChessTable e, MatrixStack m, VertexConsumerProvider buffers, float time) {
        VertexConsumer out = buffers.getBuffer(Layers.UMBRA);
        Matrix4f p = m.peek().getPositionMatrix();
        ChessHand.Marks marks = ChessHand.marks(e);
        int last = e.last(), move = last < 0 ? -1 : last & 0xFFFF;
        Chess c = e.board();
        int king = e.result() == Chess.GOES && c.check(c.side) ? c.king(c.side) : -1;
        for (int sq = 0; sq < 64; sq++) {
            boolean pale = ((sq >> 3) + (sq & 7)) % 2 == 1;
            float wave = 0.5f + 0.5f * MathHelper.sin(time * 0.05f + (sq & 7) * 0.7f + (sq >> 3) * 0.9f);
            int color = mix(pale ? 0x9484C6 : 0x2B1B48, pale ? 0xB4A2E2 : 0x3B2661, wave);
            if (move >= 0 && (Chess.from(move) == sq || Chess.to(move) == sq)) color = mix(color, 0xE0B050, 0.42f);
            if (sq == king) color = mix(color, 0xFF3A56, 0.45f + 0.3f * MathHelper.sin(time * 0.35f));
            if (marks != null) {
                if (sq == marks.chosen()) color = mix(color, 0xFFE08A, 0.65f);
                else if (sq == marks.hover()) color = mix(color, 0xFFFFFF, 0.35f);
            }
            quad(e, out, p, sq, 0.5f, 0.0005f, 0xFF000000 | color);
        }
        if (marks == null) return;
        VertexConsumerProvider b = buffers;
        for (int to : marks.moves()) {
            Vec3d on = e.cell(Chess.to(to)).subtract(e.getPos());
            boolean takes = c.victim(to) >= 0;
            float r = takes ? 0.085f : 0.03f, beat = 0.75f + 0.25f * MathHelper.sin(time * 0.2f + to);
            Metal.draw(m, b, Liquid.BRIGHT, 1, o -> {
                if (!takes) o.spot(new float[]{(float) on.x, (float) on.y + 0.02f, (float) on.z}, 0.13f, 0xFFE9A8, beat);
                else for (int i = 0; i < 14; i++) {
                    float a = i * MathHelper.TAU / 14, z = a + MathHelper.TAU / 14;
                    o.beam(new float[]{(float) on.x + MathHelper.cos(a) * r, (float) on.y + 0.014f, (float) on.z + MathHelper.sin(a) * r}, new float[]{(float) on.x + MathHelper.cos(z) * r, (float) on.y + 0.014f, (float) on.z + MathHelper.sin(z) * r}, 0.02f, 0xFF6A7E, beat);
                }
            });
        }
    }

    private static void quad(ChessTable e, VertexConsumer out, Matrix4f p, int sq, float half, float up, int color) {
        double x = (sq & 7) - 3.5, z = (sq >> 3) - 3.5;
        for (int k = 0; k < 4; k++) {
            Vec3d q = e.turned(new Vec3d((x + (k == 1 || k == 2 ? half : -half)) * ChessTable.CELL, ChessTable.TOP + up, (z + (k >= 2 ? half : -half)) * ChessTable.CELL));
            out.vertex(p, (float) q.x, (float) q.y, (float) q.z).color(color);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 0; i < 24; i += 8) r |= Math.round(MathHelper.lerp(MathHelper.clamp(t, 0, 1), a >> i & 255, b >> i & 255)) << i;
        return r;
    }

    /** Одна фігурка. on - відносно стола. */
    private void figure(ChessTable e, int piece, Vec3d on, float hop, float rise, float walk, boolean fear, int sq, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light, double far) {
        if (rise <= 0.02f) return;
        drawn++;
        int k = Math.abs(piece);
        boolean pale = piece > 0;
        LivingEntity body = body(e.actor(piece));
        float shiver = fear ? 0.008f * MathHelper.sin(time * 2.6f) : 0;
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        own.translate(on.x + shiver, on.y + hop, on.z);
        Props under = new Props(own, buffers, Math.max(light, 0x600060)); // біле військо на слонових підставках, темне на темних
        under.of(Props.PAPER);
        under.bar(v(0, 0, 0), v(0, 0.022, 0), 0.062f, 0.055f, 12, pale ? 0xFFF2DC : 0x2A1C48);
        under.bar(v(0, 0.022, 0), v(0, 0.0225, 0), 0.055f, 0.001f, 12, pale ? 0xFFF8EA : 0x35245A);
        if (body == null && pale) {
            float[] r = TURNED[k];
            int parts = r.length * 3;
            float[] was = null;
            float wasR = 0;
            for (int i = 0; i <= parts; i++) { // виточені з кістки
                float t = i / (float) parts * (r.length - 1), f = t - MathHelper.floor(t);
                int a = Math.min(r.length - 1, MathHelper.floor(t)), b = Math.min(r.length - 1, a + 1);
                float[] now = v(0, 0.02 + TALL[k] * (t / (r.length - 1)) * rise, 0);
                float w = (r[a] + (r[b] - r[a]) * (f * f * (3 - 2 * f))) * (1 + 0.7f * (1 - rise));
                if (was != null) under.bar(was, now, wasR, w, 12, i % 3 == 0 ? 0xF4E6CE : 0xFFF6E6);
                was = now;
                wasR = w;
            }
            float top = 0.02f + TALL[k] * rise;
            under.ball(0, top, 0, 0.02f * rise + (k == Chess.PAWN ? 0.012f : 0), 0.02f * rise + (k == Chess.PAWN ? 0.012f : 0), 5, 10, 0xFFF8EC);
            if (k == Chess.KING) {
                under.box(-0.008, top + 0.012, -0.008, 0.008, top + 0.075, 0.008, 0xFFE3A0);
                under.box(-0.028, top + 0.04, -0.007, 0.028, top + 0.054, 0.007, 0xFFE3A0);
            }
            if (k == Chess.QUEEN) for (int i = 0; i < 6; i++) under.ball(MathHelper.cos(i * 1.047f) * 0.045f, top, MathHelper.sin(i * 1.047f) * 0.045f, 0.013f, 0.013f, 4, 8, 0xFFE3A0);
            if (k == Chess.KNIGHT) {
                under.bar(v(0, TALL[k] * 0.72 * rise, 0), v(0.05, TALL[k] * 0.95 * rise, 0), 0.04f, 0.034f, 10, 0xFFF6E6);
                under.bar(v(0.05, TALL[k] * 0.95 * rise, 0), v(0.115, TALL[k] * 0.74 * rise, 0), 0.034f, 0.018f, 10, 0xFFF6E6);
            }
            return;
        }
        if (body == null) {
            float[] r = TURNED[k];
            Liquid.draw(own, buffers, Math.max(light, 0x600060), time, 0.6f, 0x8A54E0, 1, q -> {
                Vector3f[] c = new Vector3f[r.length];
                float[] w = new float[r.length];
                for (int i = 0; i < r.length; i++) {
                    float t = i / (r.length - 1f);
                    c[i] = new Vector3f(0.004f * MathHelper.sin(time * 0.1f + sq + t * 3), TALL[k] * t * rise, 0);
                    w[i] = r[i] * (1 + 0.7f * (1 - rise));
                }
                q.tube(c, w, 9, 0.98f, 0.98f, 0.02f);
                if (k == Chess.KING) q.drop(0, (TALL[k] + 0.035f) * rise, 0, 0.022f * rise, 0.98f);
                if (k == Chess.QUEEN) for (int i = 0; i < 5; i++) q.drop(MathHelper.cos(i * 1.257f) * 0.05f, TALL[k] * rise, MathHelper.sin(i * 1.257f) * 0.05f, 0.015f * rise, 0.98f);
                if (k == Chess.KNIGHT) q.tube(new Vector3f[]{new Vector3f(0, TALL[k] * 0.78f * rise, 0), new Vector3f(0.05f, TALL[k] * 0.86f * rise, 0), new Vector3f(0.09f, TALL[k] * 0.7f * rise, 0)}, new float[]{0.034f, 0.028f, 0.012f}, 6, 0.98f, 0.98f, 0);
            });
            return;
        }
        float high = Math.max(0.3f, body.getHeight()), wide = Math.max(0.3f, body.getWidth()), size = Math.min(TALL[k] / high, WIDE[k] / wide);
        // Дивляться на ворога, а вряди-годи роззираються
        float face = e.getYaw() + (pale ? 0 : 180), glance = 26 * MathHelper.sin(time * 0.013f + sq * 1.9f) * MathHelper.sin(time * 0.031f + sq);
        body.setYaw(face);
        body.prevYaw = body.bodyYaw = body.prevBodyYaw = face;
        body.headYaw = body.prevHeadYaw = face + glance;
        body.setPitch(8);
        body.prevPitch = 8;
        body.age = (int) time + sq * 13;
        body.setOnGround(true);
        body.limbAnimator.setSpeed(walk * 0.9f);
        own.scale(size, size, size);
        Vector3f o = own.peek().getPositionMatrix().transformPosition(0, 0, 0, new Vector3f());
        EntityRenderer<? super LivingEntity> r = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(body);
        Drench.small = size;
        try {
            // Здалеку досить самої шкури в потрібному кольорі
            Drench.pour(body, buffers, new Vec3d(o.x, o.y, o.z), cam, Math.max(light, 0x700070), time + sq * 7, rise, fear ? 1.8f : pale ? 0.42f : 0.7f, pale ? 0xE6DAFF : 0x5A4488, pale ? 0xFFE7A8 : 0xFF6F86, out -> r.render(body, face, delta, own, out, Math.max(light, 0x700070)));
        } catch (RuntimeException ex) {
            BODIES.put(e.actor(piece), null);
        } finally {
            Drench.small = 1;
        }
    }

    @Override
    public Identifier getTexture(ChessTable e) {
        return Props.PLANK;
    }

    /** Хто саме стоїть на цьому полі: для підпису. */
    static List<String> name(ChessTable e, int sq) {
        int piece = e.board().at[sq];
        if (piece == 0) return List.of();
        String role = net.minecraft.client.resource.language.I18n.translate("chess.shadowself.piece." + Math.abs(piece)), id = e.actor(piece);
        if (id.isEmpty()) return List.of(role);
        net.minecraft.entity.EntityType<?> t = Morph.type("minecraft:" + id);
        return t == null ? List.of(role) : List.of(role, t.getName().getString());
    }
}
