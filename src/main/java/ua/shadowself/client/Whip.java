package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.ModParticles;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.mixin.client.GameRendererAccessor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ланцюг у світі: де зараз рука, що вона робить і куди через це летить вантаж. Сам шлях рахує {@link Lash},
 * ланки кує {@link Forge}. Малюється окремо від руки, тож лягає на землю й обвиває ворогів.
 */
final class Whip {
    /** Де на руків'ї серпа кільце, з якого тече ланцюг. */
    private static final float RING = -0.585f;

    private static final class Holder {
        final Lash lash = new Lash();
        Vec3d hand;
        /** Кисть від першого лиця, в осях камери. */
        Vector3f local;
        int seen = -99, own = -99;
        Moves act;
        int begun = -1;
        Lash.Drive drive;
        float reach = 5.2f, since;
        boolean struck;
    }

    /** Ланцюг, що тримає когось на кінці. from - звідки, якщо не з руки. */
    private static final class Cast {
        final int owner, target;
        final Vec3d from;
        final float back;
        final int ticks;
        Vec3d to;
        int age;

        Cast(Net.Fx m) {
            owner = m.entity();
            target = Math.round(m.a());
            from = to = new Vec3d(m.x(), m.y(), m.z());
            back = m.b();
            ticks = m.ticks();
        }
    }

    private static final Map<Integer, Holder> HOLDERS = new HashMap<>();
    private static final List<Cast> CASTS = new ArrayList<>();
    /** Чи малюється зараз сам світ, а не постать в інвентарі. */
    private static boolean world;
    private static int clock;

    private Whip() {
    }

    static void clear() {
        HOLDERS.clear();
        CASTS.clear();
    }

    static void begin(WorldRenderContext ctx) {
        world = true;
    }

    static void add(Net.Fx m) {
        if (CASTS.size() < 60) CASTS.add(new Cast(m));
    }

    /** Скільки ланцюгів зараз когось тримають; для перевірки в грі. */
    static int casts() {
        return CASTS.size();
    }

    static Vec3d tip(int entity) {
        Holder h = HOLDERS.get(entity);
        double[] t = h == null || h.hand == null ? null : h.lash.tip();
        return t == null ? null : new Vec3d(t[0], t[1], t[2]);
    }

    /** Серп щойно намальовано: запамʼятати, де його кільце. Матриця - осі кузні. */
    static void grip(LivingEntity e, MatrixStack matrices, boolean first) {
        if (!first && !world) return;
        Holder h = HOLDERS.computeIfAbsent(e.getId(), k -> new Holder());
        Vector3f v = matrices.peek().getPositionMatrix().transformPosition(RING, 0, 0, new Vector3f());
        Camera cam = MinecraftClient.getInstance().gameRenderer.getCamera();
        if (first) {
            h.local = cam.getRotation().conjugate(new Quaternionf()).transform(v);
            h.own = clock;
        } else {
            h.hand = cam.getPos().add(v.x, v.y, v.z);
            h.seen = clock;
        }
    }

    private static boolean first(LivingEntity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return e == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson();
    }

    /** Поки постать не малюють, рука десь праворуч від пояса. */
    private static Vec3d guess(LivingEntity e, float delta) {
        float a = MathHelper.lerp(delta, e.prevBodyYaw, e.bodyYaw) * MathHelper.RADIANS_PER_DEGREE, big = e.getHeight() / 1.8f;
        return e.getLerpedPos(delta).add(-MathHelper.cos(a) * 0.38 * big, 0.85 * big, -MathHelper.sin(a) * 0.38 * big);
    }

    static void tick(ClientWorld w) {
        clock++;
        CASTS.removeIf(c -> {
            Entity t = w.getEntityById(c.target);
            if (t instanceof LivingEntity l && l.isAlive()) c.to = l.getPos().add(0, l.getHeight() * 0.55, 0);
            return ++c.age >= c.ticks || t == null && c.age > 3 && c.age < c.back;
        });
        HOLDERS.keySet().removeIf(id -> !(w.getEntityById(id) instanceof LivingEntity e) || !armed(e));
        for (Entity entity : w.getEntities()) {
            if (!(entity instanceof LivingEntity e) || !armed(e)) continue;
            Holder h = HOLDERS.computeIfAbsent(e.getId(), k -> new Holder());
            if (h.hand == null || clock - Math.max(h.seen, h.own) > 3) h.hand = guess(e, 1);
            h.lash.size = big(e);
            float t = aim(e, h, 1);
            h.lash.lead(h.drive, t);
            double[] body = {e.getX(), e.getZ(), first(e) ? -999 : e.getY() + e.getHeight() * 0.95};
            h.lash.tick(new double[]{h.hand.x, h.hand.y, h.hand.z}, yaw(e, 1), t, ground(e), body);
            land(w, e, h, t);
        }
    }

    private static boolean armed(LivingEntity e) {
        return e.isAlive() && e.getMainHandStack().getItem() instanceof ShadowWeaponItem i && i.weapon == ShadowWeapon.CHAIN;
    }

    /** Володар розломів удвічі більший, тож і ланки в нього такі. */
    private static float big(LivingEntity e) {
        return Math.max(1, e.getScale() * 0.85f);
    }

    private static double ground(LivingEntity e) {
        return e.isOnGround() ? e.getY() : e.getY() - 4;
    }

    private static float yaw(LivingEntity e, float delta) {
        return e instanceof net.minecraft.entity.player.PlayerEntity ? e.getYaw(delta) : MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw);
    }

    /** Яким рухом зараз веде ланцюг; повертає час цього руху. */
    private static float aim(LivingEntity e, Holder h, float delta) {
        Cast hooked = null;
        for (Cast c : CASTS) if (c.owner == e.getId() && (hooked == null || c.age < hooked.age)) hooked = c;
        if (hooked != null) {
            Vec3d to = hooked.to.subtract(h.hand);
            float a = yaw(e, delta) * MathHelper.RADIANS_PER_DEGREE, s = MathHelper.sin(a), c = MathHelper.cos(a);
            float[] local = {(float) (-c * to.x - s * to.z), (float) to.y, (float) (-s * to.x + c * to.z)};
            h.drive = Lash.cast(local, fly(to.length()), hooked.back);
            h.act = null;
            return hooked.age + delta;
        }
        Moves act = ShadowPose.current(e.getId());
        int begun = ShadowPose.begun(e.getId());
        float t = act == null ? 0 : ShadowPose.time(e.getId(), delta);
        if (act == Moves.CHAIN_SPIN) {
            float charge = e.isUsingItem() ? MathHelper.clamp((e.getItemUseTime() + delta) / ShadowWeaponItem.CHARGE, 0, 1) : 1.8f;
            if (h.act != act) h.since = clock;
            h.act = act;
            h.drive = Lash.mill(1.7f + 1.4f * charge, first(e) ? 0.25f : 0.85f, 0.62f + 0.25f * Math.min(1, charge));
            return clock - h.since + delta;
        }
        int which = act != null && act.cutTo < 50 && t > act.cutTo + 5 ? -1 : which(act); // удар завершився: вантаж знову кружляє
        if (which >= 0) {
            if (h.act != act || h.begun != begun) {
                h.act = act;
                h.begun = begun;
                h.struck = false;
                h.reach = reach(e, which);
                h.drive = Lash.swing(which, h.reach, e.getPitch());
                h.lash.restart();
            }
            // Рухи різні, а вантаж мусить пройти перед тілом рівно в мить удару
            return act.contact <= 0 ? t : t <= act.contact ? t * Lash.HIT / act.contact : t - act.contact + Lash.HIT;
        }
        h.act = act;
        h.begun = begun;
        boolean ready = ShadowPose.guard(e.getId(), delta) > 0.45f && ShadowPose.settled(e.getId());
        if (!ready) h.drive = null;
        else if (h.drive == null || h.since < 0) {
            h.drive = Lash.twirl(0.8f * big(e));
            h.since = clock;
        }
        return clock - h.since + delta;
    }

    static float fly(double far) {
        return 3 + Math.round(far / 4.5);
    }

    private static int which(Moves act) {
        if (act == null) return -1;
        return switch (act) {
            case CHAIN_1, ROLL_SCYTHE -> 0;
            case CHAIN_2, CROUCH_SCYTHE, PRONE_SCYTHE, SLIDE_SCYTHE -> 1;
            case CHAIN_3, FALL_SCYTHE, RUN_SCYTHE -> 2;
            case CHAIN_4, DASH_SCYTHE -> 3;
            case JUMP_SCYTHE -> 4;
            default -> -1;
        };
    }

    /** Вантаж зупиняється на ворогові чи на стіні, а не пролітає крізь них. */
    private static float reach(LivingEntity e, int which) {
        if (big(e) > 1.3f) return which == 2 ? 10.5f : 9;
        if (which == 3) return 5;
        Vec3d eye = e.getEyePos(), look = Vec3d.fromPolar(e.getPitch(), yaw(e, 1));
        double far = 5.7;
        HitResult wall = e.getWorld().raycast(new RaycastContext(eye, eye.add(look.multiply(6.5)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e));
        if (wall.getType() != HitResult.Type.MISS && !(which == 2 && ((BlockHitResult) wall).getSide().getAxis().isVertical())) far = Math.min(far, wall.getPos().distanceTo(eye));
        if (which == 0 || which == 2) for (LivingEntity t : e.getWorld().getEntitiesByClass(LivingEntity.class, e.getBoundingBox().expand(6.5), t -> t != e && t.isAlive())) {
            Vec3d to = t.getPos().add(0, t.getHeight() * 0.5, 0).subtract(eye);
            double d = to.length();
            if (d < far && to.normalize().dotProduct(look) > 0.93) far = Math.max(2, d);
        }
        return (float) far;
    }

    /** Молот упав: калюжа, бризки. */
    private static void land(ClientWorld w, LivingEntity e, Holder h, float t) {
        if (h.struck || which(h.act) != 2 || t < Lash.HIT + 0.4f || t > 9) return;
        h.struck = true;
        double[] tip = h.lash.tip();
        if (!e.isOnGround() || tip[1] > e.getY() + 0.5) return;
        ShadowFx.puddle(new Vec3d(tip[0], e.getY(), tip[2]), 1.1f * big(e), 18, ShadowWeaponItem.stage(e.getMainHandStack()));
        for (int i = 0; i < 14; i++) {
            float a = i * 0.45f, k = 0.08f + 0.1f * w.random.nextFloat();
            w.addParticle(ModParticles.DROP, tip[0], e.getY() + 0.1, tip[2], MathHelper.cos(a) * k, 0.16 + 0.14 * w.random.nextFloat(), MathHelper.sin(a) * k);
        }
    }

    // ---- Малювання ----

    static void render(WorldRenderContext ctx) {
        world = false;
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider buffers = ctx.consumers();
        if (m == null || buffers == null || HOLDERS.isEmpty() && CASTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = ctx.tickCounter().getTickDelta(false), time = clock + delta;
        Vec3d cam = ctx.camera().getPos();
        List<Cast> drawn = new ArrayList<>();
        for (Map.Entry<Integer, Holder> en : HOLDERS.entrySet()) {
            if (!(mc.world.getEntityById(en.getKey()) instanceof LivingEntity e) || e.isInvisible()) continue;
            Holder h = en.getValue();
            boolean first = first(e);
            if (first ? clock - h.own > 2 || mc.options.hudHidden && h.local == null : clock - h.seen > 2) continue;
            if (first) h.hand = cam.add(eye(ctx, h.local, delta));
            ItemStack stack = e.getMainHandStack();
            float grow = WeaponRenderer.formed(e.getId(), delta), t = aim(e, h, delta);
            Cast hooked = null;
            for (Cast c : CASTS) if (c.owner == e.getId() && (hooked == null || c.age < hooked.age)) hooked = c;
            if (hooked != null) drawn.add(hooked);
            draw(m, buffers, cam, mc.world, e, h, stack, t, time, delta, grow, hooked);
        }
        for (Cast c : CASTS) if (!drawn.contains(c)) lone(m, buffers, cam, mc.world, c, time, delta);
    }

    /** Точка руки в осях камери, але вже для кута огляду світу. */
    private static Vec3d eye(WorldRenderContext ctx, Vector3f local, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Camera camera = ctx.camera();
        double fov = ((GameRendererAccessor) mc.gameRenderer).shadowself$fov(camera, delta, true), near = ((GameRendererAccessor) mc.gameRenderer).shadowself$fov(camera, delta, false);
        // Хитання ходи гра накладає і на руку, і на світ: одне з двох знімаємо
        Matrix4f sway = mc.gameRenderer.getBasicProjectionMatrix(fov).invert(new Matrix4f()).mul(ctx.projectionMatrix());
        Vector3f v = new Vector3f(local);
        if (sway.isFinite()) sway.invert(new Matrix4f()).transformPosition(v);
        float k = (float) (Math.tan(Math.toRadians(fov / 2)) / Math.tan(Math.toRadians(near / 2)));
        v.mul(k, k, 1);
        camera.getRotation().transform(v);
        return new Vec3d(v.x, v.y, v.z);
    }

    private static void draw(MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, ClientWorld w, LivingEntity e, Holder h, ItemStack stack, float t, float time, float delta, float grow, Cast hooked) {
        if (grow < 0.05f) return;
        int stage = ShadowWeaponItem.stage(stack);
        double[] hand = {h.hand.x, h.hand.y, h.hand.z}, eye = {cam.x, cam.y, cam.z};
        float yaw = yaw(e, delta);
        double ground = ground(e), far = h.hand.distanceTo(cam);
        float[][] path = h.lash.path(hand, yaw, t, delta, ground, eye, 0);
        if (grow < 1) for (int i = path.length - 1; i > 0; i--) path[i] = Forge.lerp(path[0], path[i], grow);
        int which = which(h.act);
        boolean cuts = which >= 0 && t > 1.6f && t < (which == 3 ? 16 : 11);
        float fast = cuts ? MathHelper.clamp(Math.min(t - 1.6f, (which == 3 ? 15 : 9) - t) / 2, 0, 1) : hooked != null ? 0.8f : 0;
        Forge.State s = new Forge.State(time, 1, fast, 0, 0, 0, 0, 0, 0, far < Metal.RICH + 6 * (big(e) - 1), null);
        int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(h.hand));
        float size = big(e);
        float[][] line = hooked == null ? path : coil(w, hooked, path, cam, delta);
        Metal.draw(m, buffers, light, 1, o -> {
            float[][] end = Forge.links(o, stage, s, line, size);
            head(o, stage, s, end, size);
            if (!cuts || far > 40) return;
            int n = 24;
            float lasts = Math.min(3.6f, t - 1.4f);
            float[][] in = new float[n][], out = new float[n][];
            float[] fresh = new float[n];
            for (int i = 0; i < n; i++) {
                float back = lasts * (n - 1 - i) / (n - 1f);
                float[][] was = back == 0 ? path : h.lash.path(hand, yaw, t, delta, ground, eye, back);
                float[] a = was[Lash.N - 1], b = was[Lash.N - 7];
                out[i] = Forge.lerp(b, a, 1.3f);
                in[i] = Forge.lerp(b, a, 0.1f);
                fresh[i] = 1 - back / 3.6f;
            }
            BladeTrail.draw(o, time, Forge.skin(stage), 1, in, out, fresh, false, which == 3);
        });
    }

    /** Ланцюги з землі та зайві петлі, які не вміщаються в одну руку. */
    private static void lone(MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, ClientWorld w, Cast c, float time, float delta) {
        Holder h = HOLDERS.get(c.owner);
        if (c.owner != 0 && (h == null || h.hand == null)) return;
        Vec3d from = c.owner == 0 ? c.from : h.hand, to = target(w, c, delta).subtract(from);
        int stage = c.owner != 0 && w.getEntityById(c.owner) instanceof LivingEntity e ? ShadowWeaponItem.stage(e.getMainHandStack()) : near(w, c);
        Lash.Drive d = Lash.cast(new float[]{(float) to.x, (float) to.y, (float) to.z}, fly(to.length()), c.back);
        float[][] path = new float[Lash.N][];
        for (int i = 0; i < Lash.N; i++) {
            float[] v = d.at(i / (Lash.N - 1f), c.age + delta);
            path[i] = new float[]{(float) (from.x - cam.x) + v[0], (float) (from.y - cam.y) + v[1], (float) (from.z - cam.z) + v[2]};
        }
        Forge.State s = new Forge.State(time, 1, 0.5f, 0, 0, 0, 0, 0, 0, from.distanceTo(cam) < Metal.RICH, null);
        int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(from.add(0, 0.5, 0)));
        float[][] line = coil(w, c, path, cam, delta);
        Metal.draw(m, buffers, light, 1, o -> head(o, stage, s, Forge.links(o, stage, s, line, 1), 1));
    }

    /** Чиї ланцюги тримає земля: найближчого власника. */
    private static int near(ClientWorld w, Cast c) {
        int stage = 0;
        double best = 1e9;
        for (int id : HOLDERS.keySet()) if (w.getEntityById(id) instanceof LivingEntity e && e.squaredDistanceTo(c.from) < best) {
            best = e.squaredDistanceTo(c.from);
            stage = ShadowWeaponItem.stage(e.getMainHandStack());
        }
        return stage;
    }

    private static Vec3d target(ClientWorld w, Cast c, float delta) {
        return w.getEntityById(c.target) instanceof LivingEntity t ? t.getLerpedPos(delta).add(0, t.getHeight() * 0.55, 0) : c.to;
    }

    /** Долетів - обвивається довкола тіла. */
    private static float[][] coil(ClientWorld w, Cast c, float[][] path, Vec3d cam, float delta) {
        if (!(w.getEntityById(c.target) instanceof LivingEntity t)) return path;
        float[] end = path[path.length - 1];
        float age = c.age + delta - fly(c.owner == 0 ? c.from.distanceTo(c.to) : Forge.len(Forge.sub(end, path[0]))), k = Math.min(1, age / 5) * Math.min(1, (c.back - c.age - delta) / 3);
        if (k <= 0.02f) return path;
        Vec3d mid = t.getLerpedPos(delta).add(0, t.getHeight() * 0.55, 0).subtract(cam);
        float r = t.getWidth() * 0.62f + 0.06f, high = t.getHeight() * 0.16f, a0 = (float) Math.atan2(path[path.length - 3][2] - mid.z, path[path.length - 3][0] - mid.x);
        int n = Math.max(2, Math.round(30 * k)), keep = path.length - 2;
        float[][] all = new float[keep + n][];
        for (int i = 0; i < keep; i++) { // останні ланки підходять до тіла збоку, а не крізь нього
            float f = Math.max(0, (i - keep + 6) / 6f);
            all[i] = Forge.lerp(path[i], new float[]{(float) mid.x + MathHelper.cos(a0) * r, (float) mid.y, (float) mid.z + MathHelper.sin(a0) * r}, f * f);
        }
        for (int i = 0; i < n; i++) {
            float u = (i + 1) / 30f, a = a0 + u * 4.4f * MathHelper.PI / 2 * 2;
            all[keep + i] = new float[]{(float) mid.x + MathHelper.cos(a) * r, (float) mid.y + high * (u * 2 - 0.4f), (float) mid.z + MathHelper.sin(a) * r};
        }
        return all;
    }

    private static void head(Forge.Out o, int stage, Forge.State s, float[][] end, float size) {
        float[] x = end[1], at = end[0], side = Math.abs(x[1]) < 0.95f ? Forge.cross(new float[]{0, 1, 0}, x) : new float[]{1, 0, 0};
        Forge.norm(side);
        float[] z = Forge.cross(x, side);
        Forge.weight(new Grip.Placed(o, new float[]{x[0] * size, side[0] * size, z[0] * size, at[0], x[1] * size, side[1] * size, z[1] * size, at[1], x[2] * size, side[2] * size, z[2] * size, at[2], 0, 0, 0, 1}), stage, s);
    }
}
