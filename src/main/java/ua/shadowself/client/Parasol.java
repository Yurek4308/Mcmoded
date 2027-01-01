package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Brolly;

import java.util.HashMap;
import java.util.Map;

/** Парасоля з ночі: зверху темне полотно, а зісподу справжнє нічне небо із зорями. Розкривається сама, щойно в руці, і тримає, коли падаєш. */
public final class Parasol {
    private static final int RIBS = 8, ROWS = 6, SEGS = 4;
    private static final int SILK = 0x1A1338, FOLD = 0x35286B, EDGE = 0xC9A6FF, WOOD = 0x6B4A8C, DEEP = 0x070A26, GLOW = 0x2C2F86, GOLD = 0xFFD98A;
    /** Наскільки розкрита, наскільки її відносить назад: було й стало. */
    private static final Map<Integer, float[]> OPEN = new HashMap<>();
    /** Скільки парасоль намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Parasol() {
    }

    static void clear() {
        OPEN.clear();
    }

    private static float spread(int id, float delta) {
        float[] a = OPEN.get(id);
        return a == null ? 0 : MathHelper.lerp(delta, a[0], a[1]);
    }

    private static float drag(int id, float delta) {
        float[] a = OPEN.get(id);
        return a == null ? 0 : MathHelper.lerp(delta, a[2], a[3]);
    }

    /** Чи розкрита зараз у самого гравця: для перевірки. */
    public static float mine() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        return p == null ? 0 : spread(p.getId(), 1);
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null) return;
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            boolean open = Brolly.open(p);
            if (!open && !OPEN.containsKey(p.getId())) continue;
            float[] a = OPEN.computeIfAbsent(p.getId(), k -> new float[5]);
            a[0] = a[1];
            a[2] = a[3];
            a[4] += ((open ? 1 : 0) - a[1]) * 0.22f - a[4] * 0.42f; // ривком, з легким перехльостом
            a[1] = MathHelper.clamp(a[1] + a[4], 0, 1.12f);
            a[3] += ((float) Math.min(1, new Vec3d(p.getX() - p.prevX, 0, p.getZ() - p.prevZ).length() * 3.2) - a[3]) * 0.2f;
            if (open && a[0] == 0 && a[1] > 0) p.playSound(SoundEvents.ENTITY_PHANTOM_FLAP, 0.5f, 1.5f);
            if (!open && a[1] < 0.01f) OPEN.remove(p.getId());
        }
        if (mc.player != null) glide(mc.player);
    }

    /** Тримає в повітрі: падає поволі, а несе туди, куди дивишся. Над вогнем підіймає. */
    private static void glide(ClientPlayerEntity p) {
        if (!Brolly.open(p) || p.isOnGround() || p.isTouchingWater() || p.isClimbing() || p.hasVehicle() || p.getAbilities().flying) return;
        Vec3d v = p.getVelocity();
        double y = v.y, sink = p.isSneaking() ? -0.36 : -0.115;
        boolean warm = hot(p);
        if (warm) y += (0.44 - y) * 0.36;
        else if (y < sink) y += (sink - y) * 0.85;
        else if (y > 0) return;
        Vec3d go = Vec3d.fromPolar(0, p.getYaw()).multiply(p.input.movementForward > 0 ? 0.03 : warm || p.input.movementForward < 0 ? 0 : 0.014); // над вогнем саме не зносить: можна стояти в теплі
        p.setVelocity(v.x + go.x, y, v.z + go.z);
        p.fallDistance = 0;
    }

    private static boolean hot(ClientPlayerEntity p) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int i = 0; i < 12; i++) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                BlockState s = p.getWorld().getBlockState(b.set(p.getBlockX() + x, p.getBlockY() - i, p.getBlockZ() + z));
                if (CampfireBlock.isLitCampfire(s) || s.isOf(Blocks.FIRE) || s.isOf(Blocks.SOUL_FIRE) || s.isOf(Blocks.LAVA)) return true;
            }
            if (p.getWorld().getBlockState(b.set(p.getBlockX(), p.getBlockY() - i, p.getBlockZ())).isOpaque()) return false;
        }
        return false;
    }

    // ---- Руки ----

    private static boolean left(PlayerEntity p) {
        boolean main = p.getMainHandStack().isOf(Brolly.ITEM);
        return main == (p.getMainArm() == Arm.LEFT);
    }

    /** Передпліччя вгору, лікоть при боці; на льоту рука випростана. */
    static void pose(LivingEntity e, float[] pose, float delta) {
        if (OPEN.isEmpty() || !(e instanceof PlayerEntity p)) return;
        float w = Math.min(1, spread(e.getId(), delta));
        if (w < 0.02f) return;
        float up = Brolly.glides(p) ? 1 : 0;
        boolean left = left(p);
        int arm = left ? Moves.LEFT_ARM : Moves.RIGHT_ARM;
        Moves.arm(pose, arm, w, MathHelper.lerp(up, -0.5f, -2.95f), (left ? 1 : -1) * 0.12f, (left ? -1 : 1) * 0.06f, MathHelper.lerp(up, 2.05f, 0.12f));
    }

    // ---- Малюнок ----

    private interface Skin {
        float[] at(float s, float a, float off);
    }

    /** Початок - де тримає рука, вісь угору. open: 0 - згорнута, 1 - розкрита. */
    static void draw(Forge.Out o, float time, float open, float lean, int seed, boolean sky) {
        float k = MathHelper.clamp(open, 0, 1.12f), top = 1.16f, R = 0.085f + 1.12f * k, drop = MathHelper.lerp(Math.min(1, k), 0.95f, 0.4f);
        Skin skin = (s, a, off) -> {
            float seg = a * RIBS, t = seg - (float) Math.floor(seg), sag = 4 * t * (1 - t), w = a * MathHelper.TAU, arc = s * MathHelper.HALF_PI * 0.98f;
            float r = R * MathHelper.sin(arc) * (1 - 0.075f * sag * s * k - 0.4f * sag * s * (1 - Math.min(1, k))), flap = 0.022f * k * s * s * (1 + 1.6f * lean) * MathHelper.sin(time * 0.21f + w * 3 + s * 3);
            float y = top - drop * (1 - MathHelper.cos(arc)) + 0.085f * sag * s * s * k + flap;
            return new float[]{MathHelper.cos(w) * (r - off * s), y - off, MathHelper.sin(w) * (r - off * s)};
        };
        int n = RIBS * SEGS;
        for (int i = 0; i < ROWS; i++) for (int j = 0; j < n; j++) {
            float s0 = i / (float) ROWS, s1 = (i + 1f) / ROWS, a0 = j / (float) n, a1 = (j + 1f) / n;
            int c00 = cloth(s0, j), c01 = cloth(s0, j + 1), c10 = cloth(s1, j), c11 = cloth(s1, j + 1);
            o.face(skin.at(s0, a0, 0), skin.at(s0, a1, 0), skin.at(s1, a1, 0), skin.at(s1, a0, 0), c00, c01, c11, c10, 0.05f, 0, Forge.HIDE, null);
            int in = Brush.mixed(DEEP, GLOW, s0 * s0 * 0.8f), out = Brush.mixed(DEEP, GLOW, s1 * s1 * 0.8f);
            o.face(skin.at(s0, a1, 0.014f), skin.at(s0, a0, 0.014f), skin.at(s1, a0, 0.014f), skin.at(s1, a1, 0.014f), in, in, out, out, 0.75f, 0, Forge.HIDE, null);
        }
        for (int j = 0; j < n; j++) { // облямівка
            float[] a = skin.at(1, j / (float) n, 0), b = skin.at(1, (j + 1f) / n, 0);
            o.beam(a, b, 0.035f, EDGE, 0.55f);
        }
        for (int i = 0; i < RIBS; i++) { // спиці
            float[] last = skin.at(0.04f, i / (float) RIBS, 0.024f);
            for (int r = 1; r <= 4; r++) {
                float[] next = skin.at(r / 4f, i / (float) RIBS, 0.024f);
                rod(o, last, next, 0.011f, 0x8E78C8);
                last = next;
            }
            float[] tip = skin.at(1, i / (float) RIBS, 0);
            o.spot(tip, 0.09f, GOLD, 0.8f);
        }
        float[] base = {0, -0.16f, 0}, up = {0, top + 0.1f, 0};
        rod(o, base, up, 0.021f, WOOD);
        float[] last = base;
        for (int i = 1; i <= 6; i++) { // гачок
            float a = i / 6f * 3.3f;
            float[] next = {0, -0.16f - 0.075f * MathHelper.sin(a), 0.075f * (1 - MathHelper.cos(a))};
            rod(o, last, next, 0.025f, 0x8A66B4);
            last = next;
        }
        o.spot(up, 0.14f, GOLD, 0.8f);
        if (!sky || k < 0.3f) return;
        for (int i = 0; i < 30; i++) { // зорі зісподу
            float s = MathHelper.sqrt(h(i, 1)) * 0.93f, a = h(i, 2), beat = 0.55f + 0.45f * MathHelper.sin(time * (0.06f + 0.1f * h(i, 3)) + i * 2);
            o.spot(skin.at(s, a, 0.05f), (0.035f + 0.07f * h(i, 4)) * k, i % 5 == 0 ? GOLD : i % 3 == 0 ? 0xBFD4FF : 0xFFFFFF, beat * k);
        }
        float[] prev = null;
        for (int i = 0; i <= 8; i++) { // серп місяця
            float a = -1.25f + i * 0.3125f, r = 0.16f;
            float[] p = skin.at(0.52f, 0.1f, 0.05f), q = {p[0] + r * MathHelper.cos(a) * 0.9f, p[1] - 0.02f, p[2] + r * MathHelper.sin(a)};
            if (prev != null) o.beam(prev, q, 0.09f * MathHelper.sin(i / 8f * MathHelper.PI) + 0.02f, 0xFFF2CF, 0.9f * k);
            prev = q;
        }
        float fly = MathHelper.fractionalPart(time * 0.004f + seed * 0.13f) * 9; // зірка падає
        if (fly < 1) {
            float[] a = skin.at(0.3f + 0.6f * fly, 0.55f + 0.1f * fly, 0.06f), b = skin.at(Math.max(0.1f, 0.14f + 0.6f * fly), 0.53f + 0.1f * fly, 0.06f);
            o.beam(b, a, 0.05f, 0xFFFFFF, MathHelper.sin(fly * MathHelper.PI));
        }
    }

    private static int cloth(float s, int j) {
        int t = Math.floorMod(j, SEGS);
        return Brush.mixed(SILK, FOLD, (t == 0 ? 0.85f : t == 2 ? 0.1f : 0.4f) * (0.5f + 0.5f * s));
    }

    private static void rod(Forge.Out o, float[] a, float[] b, float r, int color) {
        float[] d = Forge.sub(b, a), u = Forge.cross(d, Math.abs(d[1]) > 0.9f * (Math.abs(d[0]) + Math.abs(d[2])) ? new float[]{1, 0, 0} : new float[]{0, 1, 0});
        Forge.norm(u);
        float[] v = Forge.cross(d, u);
        Forge.norm(v);
        for (int i = 0; i < 5; i++) {
            float w = i * MathHelper.TAU / 5, e = (i + 1) * MathHelper.TAU / 5;
            float[] p = {(u[0] * MathHelper.cos(w) + v[0] * MathHelper.sin(w)) * r, (u[1] * MathHelper.cos(w) + v[1] * MathHelper.sin(w)) * r, (u[2] * MathHelper.cos(w) + v[2] * MathHelper.sin(w)) * r};
            float[] q = {(u[0] * MathHelper.cos(e) + v[0] * MathHelper.sin(e)) * r, (u[1] * MathHelper.cos(e) + v[1] * MathHelper.sin(e)) * r, (u[2] * MathHelper.cos(e) + v[2] * MathHelper.sin(e)) * r};
            o.face(new float[]{a[0] + p[0], a[1] + p[1], a[2] + p[2]}, new float[]{a[0] + q[0], a[1] + q[1], a[2] + q[2]}, new float[]{b[0] + q[0], b[1] + q[1], b[2] + q[2]}, new float[]{b[0] + p[0], b[1] + p[1], b[2] + p[2]}, color, 0.05f);
        }
    }

    private static float h(int a, int b) {
        return Hide.hash(a, b, 77);
    }

    /** У руці гравця, збоку: стоїть рівно, хоч як повернута рука. */
    static void worn(BipedEntityModel<?> model, MatrixStack m, VertexConsumerProvider buffers, int light, AbstractClientPlayerEntity p, float delta) {
        if (!Brolly.holds(p)) return;
        float open = spread(p.getId(), delta), drag = drag(p.getId(), delta), glide = Brolly.glides(p) ? 1 : 0;
        boolean left = left(p);
        ModelPart arm = left ? model.leftArm : model.rightArm;
        Matrix4f base = new Matrix4f(m.peek().getPositionMatrix());
        m.push();
        Bones.follow(arm, m);
        Vector3f hand = m.peek().getPositionMatrix().transformPosition(new Vector3f(left ? 0.0625f : -0.0625f, 0.6f, -0.06f));
        m.pop();
        base.invert().transformPosition(hand);
        m.push();
        m.translate(hand.x, hand.y, hand.z);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180)); // у моделі вісь Y дивиться вниз
        m.multiply(RotationAxis.POSITIVE_Z.rotation((left ? -1 : 1) * 0.16f * (1 - glide)));
        m.multiply(RotationAxis.POSITIVE_X.rotation(open < 0.1f ? 0.5f : (0.1f + 0.2f * drag) * (1 - 2.2f * glide * drag)));
        drawn++;
        Metal.draw(m, buffers, light, 1, o -> draw(o, p.age + delta, open, drag, p.getId(), !(buffers instanceof Umbra)));
        m.pop();
    }

    static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(Brolly.ITEM, (stack, mode, m, buffers, light, overlay) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            float delta = mc.getRenderTickCounter().getTickDelta(false), time = mc.player == null ? 0 : mc.player.age + delta;
            if (mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) return; // там її малює worn
            m.push();
            m.translate(0.5, 0.5, 0.5);
            if (mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND || mode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND) {
                int side = mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND ? -1 : 1;
                float open = mc.player == null ? 1 : spread(mc.player.getId(), delta), drag = mc.player == null ? 0 : drag(mc.player.getId(), delta);
                m.translate(-0.16 * side, 0.06, 0.02);
                m.multiply(RotationAxis.POSITIVE_Z.rotation(side * (0.3f - 0.14f * open)));
                m.multiply(RotationAxis.POSITIVE_X.rotation(0.1f + 0.1f * drag + 0.02f * MathHelper.sin(time * 0.07f)));
                Metal.draw(m, buffers, light, 1, o -> draw(o, time, open, drag, 3, true));
            } else {
                m.translate(0, -0.52, 0);
                Metal.draw(m, buffers, light, 1, o -> draw(o, mode == ModelTransformationMode.GUI ? 20 : time, mode == ModelTransformationMode.GROUND ? 0.12f : 0.86f, 0, 3, true));
            }
            m.pop();
        });
    }

    /** Під нею й на землі лежить коло ночі, а з полотна сіється зоряний пил. */
    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (OPEN.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            float k = Math.min(1, spread(p.getId(), delta));
            if (k < 0.05f || p.isSpectator() || p.squaredDistanceTo(cam) > 48 * 48) continue;
            Vec3d at = p.getLerpedPos(delta);
            float time = p.age + delta, day = mc.world.getSkyBrightness(delta);
            double floor = ua.shadowself.Slant.top(mc.world, new BlockPos.Mutable(), MathHelper.floor(at.x), MathHelper.floor(at.y + 0.4), MathHelper.floor(at.z), 1, 4);
            if (!Double.isNaN(floor) && at.y - floor < 3 && day > 0.3f) {
                float deep = 0.62f * k * day * (float) Math.max(0, 1 - (at.y - floor) / 3);
                Frost.later(new Vec3d(at.x, floor + 0.02, at.z), (s, b) -> Frost.dark(s, b, 0xF000F0, 5, 24, (u, t, out) -> {
                    float a = t * MathHelper.TAU, r = 1.35f * u * (1 + 0.04f * MathHelper.sin(a * 4 + time * 0.07f));
                    out.set(MathHelper.cos(a) * r, 0, MathHelper.sin(a) * r);
                }, (u, t) -> deep * MathHelper.clamp((1 - u) * 2.2f, 0, 1)));
            }
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
                for (int i = 0; i < 14; i++) {
                    float t = MathHelper.fractionalPart(time * 0.008f + h(i, 5)), a = h(i, 6) * MathHelper.TAU + time * 0.006f, r = 1.05f * MathHelper.sqrt(h(i, 7));
                    o.spot(new float[]{MathHelper.cos(a) * r, 2.3f - 2.2f * t, MathHelper.sin(a) * r}, 0.03f + 0.03f * h(i, 8), i % 4 == 0 ? GOLD : 0xD8CCFF, 0.7f * k * MathHelper.sin(t * MathHelper.PI));
                }
            });
            m.pop();
        }
    }
}
