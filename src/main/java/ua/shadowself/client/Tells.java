package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Impostor;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** «Хто з нас не справжній» на екрані: тіні всіх у грі лежать на землі, і чиясь із них часом робить не те. */
public final class Tells {
    private static final class Slip {
        final int what, ticks;
        int age;
        Vec3d stuck;

        Slip(int what, int ticks) {
            this.what = what;
            this.ticks = ticks;
        }

        float on(float delta) {
            float t = age + delta;
            return Moves.ease(MathHelper.clamp(Math.min(t / 7, (ticks - t) / 7), 0, 1));
        }
    }

    private static final Set<Integer> CIRCLE = new HashSet<>();
    private static final Map<Integer, Slip> SLIPS = new HashMap<>();
    private static boolean fake;
    private static int soon, soonTotal;
    /** Чию тінь просто зараз кладуть на землю; 0 - нічию, малюють саме тіло. */
    static int casting;
    private static float delta;

    private Tells() {
    }

    static void clear() {
        CIRCLE.clear();
        SLIPS.clear();
        fake = false;
        soon = 0;
    }

    static void receive(Net.Circle m) {
        clear();
        CIRCLE.addAll(m.all());
        fake = m.fake();
    }

    static void receive(Net.Tell m) {
        if (m.soon() > 0) {
            soon = soonTotal = m.soon();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) mc.player.playSound(ua.shadowself.ModSounds.HEARTBEAT, 0.8f, 0.8f);
            return;
        }
        SLIPS.put(m.who(), new Slip(m.what(), m.ticks()));
    }

    /** Для перевірки: чия тінь зараз хибить і чи знаю, що підмінений саме я. */
    public static int slips() {
        return SLIPS.size();
    }

    public static boolean mine() {
        return fake;
    }

    public static boolean plays() {
        return !CIRCLE.isEmpty();
    }

    static Set<Integer> circle() {
        return CIRCLE;
    }

    static void tick(MinecraftClient mc) {
        Gait.quiet = plays();
        if (soon > 0) soon--;
        SLIPS.values().removeIf(s -> ++s.age >= s.ticks);
    }

    // ---- Тінь ----

    /** Де лежить тінь: відстала - там, де була. */
    static Vec3d place(int id, Vec3d at) {
        Slip s = SLIPS.get(id);
        if (s == null || s.what != Impostor.STUCK) return at;
        if (s.stuck == null) s.stuck = at;
        float back = MathHelper.clamp((s.ticks - s.age) / 8f, 0, 1);
        return at.lerp(s.stuck, Math.min(1, back * back * (3 - 2 * back)));
    }

    static float[] way(int id, float[] way, float d) {
        delta = d;
        Slip s = SLIPS.get(id);
        if (s == null || s.what != Impostor.FLIP) return way;
        // Обертається довкола ніг, як стрілка, поки не ляже назустріч світлу
        float a = s.on(d) * MathHelper.PI, c = MathHelper.cos(a), q = MathHelper.sin(a);
        return new float[]{way[0] * c - way[1] * q, way[0] * q + way[1] * c};
    }

    static float size(int id, float d) {
        Slip s = SLIPS.get(id);
        return s == null || s.what != Impostor.SWELL ? 1 : 1 + 0.85f * s.on(d) * (1 + 0.04f * MathHelper.sin((s.age + d) * 0.9f));
    }

    static void pose(LivingEntity e, float[] p, float d) {
        if (casting == 0 || casting != e.getId()) return;
        Slip s = SLIPS.get(casting);
        if (s == null) return;
        float w = s.on(d), t = s.age + d;
        if (s.what == Impostor.WAVE) Moves.arm(p, Moves.LEFT_ARM, w, -0.1f, 0, -2.45f + 0.5f * MathHelper.sin(t * 0.6f), 0.2f);
        else if (s.what == Impostor.REACH) for (int i = 0; i < 2; i++)
            Moves.arm(p, i == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM, w, -0.1f, 0, (i == 0 ? 1 : -1) * (1.85f + 0.16f * MathHelper.sin(t * 0.23f + i * 2.2f)), 0.1f);
    }

    /** Щоб помах було видно, хай звідки світить: така тінь лягає грудьми до сонця, хоч тіло стоїть боком. */
    static float turn(LivingEntity body, float[] way, float d) {
        Slip s = casting == 0 ? null : SLIPS.get(casting);
        if (s == null || s.what != Impostor.WAVE && s.what != Impostor.REACH) return 0;
        float off = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-way[0], way[1])) - MathHelper.lerpAngleDegrees(d, body.prevBodyYaw, body.bodyYaw));
        if (Math.abs(off) > 90) off -= Math.signum(off) * 180;
        return -off * s.on(d);
    }

    /** Очі, що розплющились у чужій тіні. */
    static void eyes(ClientWorld w, Entity e, Vec3d at, float[] way, float d, VertexConsumerProvider buffers, Vec3d cam) {
        Slip s = SLIPS.get(e.getId());
        if (s == null || s.what != Impostor.EYES) return;
        float on = s.on(d), blink = (s.age % 23) < 3 ? 0.15f : 1, high = e.getHeight() * 0.86f, l = (float) Math.sqrt(way[0] * way[0] + way[1] * way[1]) + 1e-4f;
        MatrixStack m = new MatrixStack();
        m.translate(at.x + way[0] * high - cam.x, at.y + 0.1 - cam.y, at.z + way[1] * high - cam.z);
        float sx = -way[1] / l * 0.13f, sz = way[0] / l * 0.13f;
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int i = -1; i <= 1; i += 2) {
                float[] p = {sx * i, 0, sz * i};
                o.spot(p, 0.34f * on, 0xFF5A6E, 0.8f * on);
                o.spot(p, 0.13f * on * blink, 0xFFE6D8, on);
            }
        });
    }

    // ---- На екрані ----

    /** Підміненому тінь шепоче наперед: ховайся. */
    static void hud(DrawContext ctx, float d) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || !fake) return;
        Slip own = SLIPS.get(mc.player.getId());
        float a = soon > 0 ? MathHelper.clamp(Math.min((soon - d) / 6, (soonTotal - soon + d) / 6), 0, 1) : own != null ? own.on(d) : 0;
        if (a <= 0.02f) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), edge = h / 4;
        float beat = 0.7f + 0.3f * MathHelper.sin((mc.player.age + d) * 0.6f);
        int c = MathHelper.clamp((int) (150 * a * beat), 0, 200) << 24 | 0x5A0618;
        ctx.fillGradient(0, h - edge, w, h, 0x005A0618, c);
        ctx.fillGradient(0, 0, w, edge / 2, c, 0x005A0618);
        String s = I18n.translate(soon > 0 ? "impostor.shadowself.soon" : "impostor.shadowself.now");
        Type.HEAD.centered(ctx, s, w / 2f, h * 0.7f, 14, (int) (255 * a) << 24 | 0xFFB4BC);
        if (soon > 0) {
            ctx.draw();
            Shapes.ring(ctx, w / 2f, h * 0.7f + 14, 5, 7.5f, 0xFF3A0C18);
            Shapes.arc(ctx, w / 2f, h * 0.7f + 14, 5, 7.5f, (soon - d) / soonTotal, 0xFFFF7F8E);
        }
    }
}
