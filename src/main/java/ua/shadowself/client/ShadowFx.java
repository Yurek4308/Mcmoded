package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ефекти у світі: калюжі, щупальця на скованих мобах, хвилі від удару, помах коси. */
public class ShadowFx {
    private static class Fx {
        final Net.Fx data;
        int age;
        /** Шлях сутності для сліду. */
        final List<Vec3d> path = new ArrayList<>();
        /** Поверхня калюжі цього ефекту. */
        Pool pool;

        Fx(Net.Fx data) {
            this.data = data;
        }
    }

    private static final List<Fx> LIST = new ArrayList<>();
    /** Останній заблокований удар кожного гравця: {час, напрям}. */
    private static final Map<Integer, float[]> BLOCKS = new HashMap<>();
    private static int clock;

    /** Те, що має статися, коли лезо долетить. */
    private record Late(float due, Runnable what) {
    }

    private static final List<Late> LATE = new ArrayList<>();

    /** ticks рахується від початку цього тіка. */
    static void later(float ticks, Runnable what) {
        LATE.add(new Late(clock + ticks, what));
    }

    /** Кожен кадр: мітка лягає рівно тоді, коли лезо проходить крізь ворога, а не з наступним тіком. */
    private static void arrive(float now) {
        if (LATE.isEmpty()) return;
        List<Late> ready = LATE.stream().filter(l -> l.due <= now).toList();
        LATE.removeAll(ready);
        ready.forEach(l -> l.what.run());
    }

    private static float shake, lastShake;

    public static void add(Net.Fx m) {
        if (m.kind() == Net.FX_BLOCK) {
            BLOCKS.put(m.entity(), new float[]{clock, m.a()});
            return;
        }
        switch (m.kind()) { // ці живуть окремо
            case Net.FX_PULSE -> Umbra.pulse(m);
            case Net.FX_GULP -> Maw.bite(m);
            case Net.FX_FLARE -> Maw.flare(m);
            case Net.FX_SHAKE -> Canopy.shake(m);
            case Net.FX_PLUCK -> Cords.pluck(m);
            case Net.FX_STRIKE -> Skies.strike(m);
            case Net.FX_STRING, Net.FX_SWING, Net.FX_SUN, Net.FX_GIANT, Net.FX_CROSS, Net.FX_FLAMES, Net.FX_STORM, Net.FX_ANVIL -> Together.add(m);
            case Net.FX_PRINT, Net.FX_BLINK, Net.FX_HANDS, Net.FX_LOOP -> Gaze.add(m);
            default -> {
            }
        }
        if (m.kind() >= Net.FX_PULSE) return;
        if (m.kind() == Net.FX_CHAIN) {
            Whip.add(m);
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (m.kind() == Net.FX_TETHER || m.kind() == Net.FX_MARK) { // у кожного лише одна линва й одна мітка
            LIST.removeIf(f -> f.data.kind() == m.kind() && f.data.a() == m.a());
            if (m.ticks() <= 0) return;
        }
        if (m.kind() == Net.FX_HIT) {
            float delta = mc.getRenderTickCounter().getTickDelta(false), wait = ShadowPose.untilContact(m.ticks(), delta);
            if (wait > 0) later(delta + wait, () -> hit(mc, m)); // звістка випередила лезо
            else hit(mc, m);
            return;
        }
        if (m.kind() == Net.FX_PACK) { // кільце вже є: лише живе далі
            for (int i = 0; i < LIST.size(); i++) {
                Fx f = LIST.get(i);
                if (f.data.kind() != Net.FX_PACK || f.data.entity() != m.entity()) continue;
                Fx longer = new Fx(new Net.Fx(m.kind(), m.entity(), m.x(), m.y(), m.z(), m.a(), m.b(), f.age + m.ticks()));
                longer.age = f.age;
                LIST.set(i, longer);
                return;
            }
        }
        if (m.kind() == Net.FX_ESSENCE) {
            int mode = Math.round(m.b()) % 10;
            // Слід на ворогові один, а не десять; удари, що сиплються градом, теж не накладаються
            if (mode == Essence.LINGER) LIST.removeIf(f -> f.data.kind() == Net.FX_ESSENCE && f.data.entity() == m.entity() && Math.round(f.data.b()) % 10 == Essence.LINGER);
            else if (mode == Essence.STRIKE && LIST.stream().filter(f -> f.data.kind() == Net.FX_ESSENCE).count() > 14) return;
        }
        if (m.kind() == Net.FX_BLAZE) LIST.removeIf(f -> f.data.kind() == Net.FX_BLAZE && f.data.entity() == m.entity());
        if (m.kind() == Net.FX_BIND) LIST.removeIf(f -> f.data.kind() == Net.FX_BIND && f.data.entity() == m.entity());
        if (LIST.size() < 160) LIST.add(new Fx(m));
        // Важкі удари поруч злегка трусять камеру
        float weight = m.kind() == Net.FX_RING ? 0.9f : m.kind() == Net.FX_BURST && m.a() > 2 ? 0.8f : m.kind() == Net.FX_SPIKES ? 0.55f : m.kind() == Net.FX_PARRY ? 0.6f : m.kind() == Net.FX_SHOT ? 0.5f : m.kind() == Net.FX_PUNCH ? 0.5f + 0.05f * (m.b() % 100) : 0;
        if (weight > 0 && mc.player != null) {
            float near = 1 - (float) mc.player.getPos().distanceTo(new Vec3d(m.x(), m.y(), m.z())) / 14;
            if (near > 0) shake = Math.max(shake, weight * near);
        }
    }

    /** Лезо зустріло тіло: удар завмирає, ворог хитається, на ньому лишається розріз. */
    /** Скільки міток лягло і де в цю мить було лезо: для перевірки в грі. */
    public static int marks;
    public static float reached;

    private static void hit(MinecraftClient mc, Net.Fx m) {
        marks++;
        reached = ShadowPose.reached(m.ticks(), mc.getRenderTickCounter().getTickDelta(false));
        int whole = Math.round(m.b()), from = whole / 1000, code = whole % 1000, attacker = m.ticks();
        boolean heavy = code / 100 % 2 == 1, trip = code >= 200;
        int which = code % 10, stage = MathHelper.clamp(code % 100 / 10 - 1, 0, 3), seed = mc.world == null ? 0 : mc.world.random.nextInt(800), kind = Impact.CUT, tilt = from > 0 ? 3 + from : which & 3;
        if (mc.world == null) return;
        float delta = mc.getRenderTickCounter().getTickDelta(false);
        Entity by = mc.world.getEntityById(attacker);
        ShadowWeapon w = by instanceof LivingEntity l && l.getMainHandStack().getItem() instanceof ShadowWeaponItem i ? i.weapon : null;
        if (w != null) ShadowPose.freeze(attacker, (w == ShadowWeapon.SCYTHE ? 2 : 1) + (heavy ? 1 : 0), delta);
        if (w != null) kind = Impact.kind(w.ordinal(), seed);
        if (mc.world.getEntityById(m.entity()) instanceof LivingEntity target && target != mc.player) Wounds.hit(target, m.a(), kind, stage, seed, TILTS[tilt], from == 3 || from == 4 || from == 7, heavy, trip);
        if (LIST.size() < 160) LIST.add(new Fx(new Net.Fx(Net.FX_HIT, m.entity(), m.x(), m.y() - (trip ? 0.45 : 0), m.z(), m.a(), kind + 10 * stage + (heavy ? 100 : 0) + 1000 * tilt + 20000 * seed, heavy ? 11 : 8)));
        if (struck == clock) return; // широкий удар дістає багатьох, але поштовх і звук один
        struck = clock;
        if (mc.player != null && attacker == mc.player.getId()) {
            // Камеру штовхає туди, куди йде лезо
            float[] sides = {-1, 1, -0.2f, 1.1f};
            kick(sides[which & 3] * (heavy ? 1.7f : 0.8f), heavy ? 1.5f : 0.55f);
        }
        if (heavy) mc.world.playSound(m.x(), m.y(), m.z(), ModSounds.CUT, SoundCategory.PLAYERS, 0.7f, 0.85f + mc.world.random.nextFloat() * 0.2f, false);
        else mc.world.playSound(m.x(), m.y(), m.z(), ModSounds.CUT, SoundCategory.PLAYERS, 0.4f, 1.15f + mc.world.random.nextFloat() * 0.25f, false);
    }

    /** Нахил сліду: чотири удари серії, а далі - стрибок, падіння, присід, лежачи, розгін, перекат, підкат, ривок. */
    private static final float[] TILTS = {0.08f, 0.44f, -0.52f, 1.45f, 1.25f, 1.52f, 0.04f, -0.1f, 0.18f, -0.7f, 0.02f, 0.1f};

    private static int struck = -1;
    private static float kickX, kickY, lastKickX, lastKickY;

    /** Короткий поштовх камери: вбік і вниз, у градусах. */
    static void kick(float side, float down) {
        kickX += side;
        kickY += down;
    }

    private static final int SMALL = 9;

    /** Спалах там, де щойно відсікли кінцівку. */
    static void flash(Vec3d at, float yaw, int weapon, int stage, int seed) {
        seed = Math.floorMod(seed, 800);
        add(new Net.Fx(Net.FX_FINISH, 0, at.x, at.y, at.z, yaw, weapon + 10 * stage + 100 * seed, SMALL));
    }

    public static void puddle(Vec3d pos, float radius, int ticks) {
        add(new Net.Fx(Net.FX_PUDDLE, 0, pos.x, pos.y, pos.z, radius, 0, ticks));
    }

    static void puddle(Vec3d pos, float radius, int ticks, int stage) {
        add(new Net.Fx(Net.FX_PUDDLE, 0, pos.x, pos.y, pos.z, radius, stage == 2 ? 3 : stage, ticks));
    }

    public static void clear() {
        LIST.clear();
        shake = lastShake = 0;
        kickX = kickY = lastKickX = lastKickY = 0;
        LATE.clear();
        Wounds.clear();
        Stumps.clear();
        WrathFx.clear();
        Wakes.clear();
        BLOCKS.clear();
    }

    public static void tick(ClientWorld world) {
        clock++;
        lastShake = shake;
        shake = shake < 0.02f ? 0 : shake * 0.8f;
        lastKickX = kickX;
        lastKickY = kickY;
        kickX *= 0.55f;
        kickY *= 0.55f;
        arrive(clock);
        Wounds.tick(world);
        Stumps.tick(world);
        Wakes.tick(world);
        for (Entity e : world.getEntities()) {
            // Кожен удар зброєю з тіні лишає в повітрі мазок рідини
            if (e instanceof LivingEntity l && l.handSwinging && l.handSwingTicks == 0 && l.getMainHandStack().getItem() instanceof ShadowWeaponItem w) {
                int chain = ShadowPose.swing(l, w.weapon);
                if (chain < 0) continue;
                world.playSound(l.getX(), l.getY() + 1, l.getZ(), ModSounds.SWING, SoundCategory.PLAYERS, 0.45f, (w.weapon == ShadowWeapon.SCYTHE ? 0.7f : w.weapon == ShadowWeapon.DAGGER ? 1.3f : 1) + chain * 0.05f, false);
            }
        }
        waters(world);
        for (Fx f : LIST) {
            if (f.data.kind() != Net.FX_TRAIL) continue;
            Entity e = world.getEntityById(f.data.entity());
            if (e != null && f.age < f.data.ticks()) f.path.add(e.getPos());
            else if (!f.path.isEmpty()) f.path.remove(0);
        }
        LIST.removeIf(f -> f.data.kind() == Net.FX_MARK && f.data.entity() != 0 && (world.getEntityById(f.data.entity()) == null || !world.getEntityById(f.data.entity()).isAlive()) || ++f.age > f.data.ticks() + (f.data.kind() == Net.FX_TRAIL ? 9 : 0) || f.data.kind() == Net.FX_BIND && (world.getEntityById(f.data.entity()) == null || !world.getEntityById(f.data.entity()).isAlive()));
    }

    /** Справжні хвилі мають лише найближчі калюжі: решті досить малюнка. */
    private static final int WATERS = 9;

    private static void waters(ClientWorld world) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int living = 0;
        for (Fx f : LIST) if (f.pool != null) living++;
        for (Fx f : LIST) {
            int kind = f.data.kind();
            if (kind != Net.FX_PUDDLE && kind != Net.FX_BIND && kind != Net.FX_SPIKES && kind != Net.FX_TORNADO && kind != Net.FX_JAWS) continue;
            if (f.pool == null) {
                if (f.age > 1 || living >= WATERS || mc.player == null || mc.player.squaredDistanceTo(f.data.x(), f.data.y(), f.data.z()) > 900) continue;
                living++;
                f.pool = new Pool();
                if (kind == Net.FX_PUDDLE) f.pool.tiles = Math.max(1, f.data.a() / 2);
                f.pool.touch(0, 0, -0.075f, 0.3f); // щось вирвалось чи впало: перше коло
            }
            float w = f.age * 0.9f + (float) (f.data.x() * 3 + f.data.z() * 7);
            if (kind == Net.FX_TORNADO) f.pool.touch(0.6f * MathHelper.cos(w), 0.6f * MathHelper.sin(w), 0.02f, 0.2f);
            else if (kind == Net.FX_JAWS && f.age % 4 == 0) f.pool.touch(0, 0, f.age < 14 ? 0.05f : -0.04f, 0.35f);
            else if (f.age % 6 == 3) f.pool.touch(0.65f * MathHelper.cos(w * 2.3f), 0.65f * MathHelper.sin(w * 2.3f), kind == Net.FX_SPIKES ? 0.045f : -0.028f, 0.14f);
            f.pool.tick(f.age, 0, kind == Net.FX_TORNADO ? 0.16f : 0, 1);
        }
    }

    /** radius - уже з урахуванням того, наскільки калюжа розлилась. */
    private static void water(Fx f, MatrixStack m, VertexConsumerProvider buffers, int light, float time, float glow, int color, float radius, float alpha, float delta) {
        if (radius < 0.02f) return;
        if (f.pool == null) {
            Liquid.draw(m, buffers, light, time, glow, color, 1, q -> q.puddle(0, 0.02f, 0, radius, alpha));
            return;
        }
        float tall = MathHelper.clamp(radius, 0.5f, 1.4f);
        m.push();
        m.scale(radius, tall, radius);
        Liquid.draw(m, buffers, light, time, glow, color, 1, q -> q.pool(f.pool, 0.008f / tall, f.age + delta, delta, alpha));
        m.pop();
    }

    /** Відхилення камери в градусах: {вбік, вгору}. */
    public static float[] shake(float tickDelta) {
        float power = MathHelper.lerp(tickDelta, lastShake, shake) * 1.7f, t = clock + tickDelta;
        float x = MathHelper.lerp(tickDelta, lastKickX, kickX), y = MathHelper.lerp(tickDelta, lastKickY, kickY);
        if (power < 0.01f) power = 0;
        return power == 0 && Math.abs(x) + Math.abs(y) < 0.02f ? null : new float[]{MathHelper.sin(t * 2.3f) * power + x, MathHelper.cos(t * 2.9f) * power + y};
    }

    /** {сила 0..1, скільки тіків минуло, напрям} або null. */
    public static float[] block(int entity, float tickDelta) {
        float[] b = BLOCKS.get(entity);
        if (b == null) return null;
        float t = clock + tickDelta - b[0];
        return t > 18 ? null : new float[]{1 - t / 18, t, b[1]};
    }

    public static void render(WorldRenderContext ctx) {
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider buffers = ctx.consumers();
        if (m == null || buffers == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        arrive(clock + delta);
        Wounds.render(mc.world, m, buffers, cam, delta);
        Stumps.render(mc.world, m, buffers, cam, delta);
        Ghosts.render(m, buffers, cam, delta);
        Wakes.render(mc.world, m, buffers, cam, delta);
        SteedLife.prints(mc.world, m, buffers, cam, clock + delta, delta);
        SpecialFx.souls(mc.world, m, buffers, cam, clock + delta, delta);
        for (Fx f : LIST) {
            Net.Fx d = f.data;
            float age = f.age + delta, left = d.ticks() - age;
            if (d.kind() == Net.FX_TETHER) {
                SpecialFx.tether(d, mc.world, age, clock + delta, delta, m, buffers, cam);
                continue;
            }
            Vec3d pos = new Vec3d(d.x(), d.y(), d.z());
            Entity e = d.entity() == 0 || d.kind() == Net.FX_BEAM ? null : mc.world.getEntityById(d.entity());
            boolean follows = d.kind() == Net.FX_BIND || d.kind() == Net.FX_BLAZE || d.kind() == Net.FX_AIM || d.kind() == Net.FX_SLASH || d.kind() == Net.FX_DOME || d.kind() == Net.FX_COMBO || d.kind() == Net.FX_MORPH || d.kind() == Net.FX_AWAKEN || d.kind() == Net.FX_PACK || d.kind() == Net.FX_MARK && d.entity() != 0 || d.kind() == Net.FX_TORNADO && d.entity() != 0 || d.kind() == Net.FX_ESSENCE && d.entity() != 0;
            if (follows && e == null) continue;
            if (follows) pos = e.getLerpedPos(delta);
            // Зсередини власний купол лише заважав би дивитись
            if (d.kind() == Net.FX_DOME && e == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson()) continue;
            int color = d.kind() == Net.FX_DOME || d.kind() == Net.FX_BEAM ? Liquid.VIOLET : tint(d.kind() == Net.FX_WAVE ? -d.entity() : d.b());
            int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(pos.x, pos.y + 0.5, pos.z));
            float time = clock + delta;
            m.push();
            m.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
            Vec3d base = pos;
            switch (d.kind()) {
                case Net.FX_PUDDLE -> {
                    float k = Math.min(1, age / 6) * Math.min(1, left / 10);
                    water(f, m, buffers, light, time, 0.5f, color, d.a() * ease(k), 0.95f, delta);
                }
                case Net.FX_ESSENCE -> essence(d, e, age, time, delta, m, buffers, light);
                case Net.FX_FIREWORK -> Fireworks.draw(d, age, m, buffers);
                case Net.FX_AIM -> SpecialFx.aim(mc.world, e, age, left, time, delta, color, m, buffers);
                case Net.FX_BOSS -> Apparition.draw(d, mc.world, age, time, m, buffers, cam, light);
                case Net.FX_FANG -> WrathFx.fang(d, e, pos, age, time, delta, m, buffers, light);
                case Net.FX_BITE -> WrathFx.bite(d, e, pos, age, time, delta, m, buffers, light);
                case Net.FX_BLAZE -> WrathFx.blaze(d, e, age, left, time, delta, m, buffers, light);
                case Net.FX_GAZE -> {
                    if (e != null) Apparition.gaze(e.getLerpedPos(delta).add(0, e.getHeight() * 0.55, 0).subtract(pos), age, left, time, m, buffers);
                }
                case Net.FX_BIND -> {
                    float k = ease(Math.min(1, age / 9) * Math.min(1, left / 7));
                    float w = e.getWidth(), h = e.getHeight();
                    water(f, m, buffers, light, time, 0.75f, Liquid.VIOLET, (w * 0.8f + 0.35f) * k, 0.95f, delta);
                    Liquid.draw(m, buffers, light, time, 0.75f, 1, q -> {
                        q.tendrils(0, 0, 0, w * 0.72f + 0.12f, h * 0.95f, 6, 4.2f, 0.075f, k);
                        // Перші миті по землі мчить струмінь від того, хто сковує
                        if (age < 14) stream(q, new Vec3d(d.x(), d.y(), d.z()).subtract(base), age);
                    });
                }
                case Net.FX_RING -> {
                    float k = age / d.ticks(), r = 0.4f + d.a() * (1 - (1 - k) * (1 - k));
                    Liquid.draw(m, buffers, light, time, 1 - k, color, 1, q -> q.sheet(3, 36, 6, 0.5f, 0.02f, (s, t, o) -> {
                        float w = t * MathHelper.TAU, wave = MathHelper.sin(s * MathHelper.PI) * 0.5f * (1 - k) * (1 + 0.3f * MathHelper.sin(w * 9 + time * 0.4f));
                        float dist = r + (s - 0.5f) * 0.7f;
                        o.set(MathHelper.cos(w) * dist, 0.03f + wave, MathHelper.sin(w) * dist);
                    }, (s, t) -> (1 - k) * 0.95f));
                }
                case Net.FX_SLASH -> {
                    // Лезо облітає навколо: той самий слід, що й у звичайного удару, лише ширший
                    float k = Math.min(1, age / (d.ticks() * 0.7f)), head = k * k * (3 - 2 * k) * MathHelper.TAU * 1.12f, rest = Math.max(0, age - d.ticks() * 0.7f) / (d.ticks() * 0.3f + 0.01f);
                    float y = e.getHeight() * 0.5f, reach = 3.1f + 0.25f * k;
                    int n = 40;
                    float[][] in = new float[n][], out = new float[n][];
                    float[] fresh = new float[n];
                    for (int i = 0; i < n; i++) {
                        float back = (1 - i / (n - 1f)) * Math.min(head, 3.6f), w = d.a() + head - back, c = MathHelper.cos(w), z = MathHelper.sin(w);
                        float tilt = 0.32f * MathHelper.sin(w - d.a()), wide = 0.95f;
                        out[i] = new float[]{c * reach, y + tilt * 1.2f, z * reach};
                        in[i] = new float[]{c * (reach - wide), y + tilt * 0.8f + 0.12f, z * (reach - wide)};
                        fresh[i] = (1 - back / 3.6f) * (1 - rest);
                    }
                    if (head > 0.1f) Metal.draw(m, buffers, light, 1, o -> BladeTrail.draw(o, time, skin(color), 1, in, out, fresh, false, true));
                }
                case Net.FX_SPIKES -> {
                    water(f, m, buffers, light, time, 0.8f, color, d.a() * ease(Math.min(1, age / 4) * Math.min(1, left / 8)), 0.9f, delta);
                    Liquid.draw(m, buffers, light, time, 0.8f, color, 1, q -> {
                        int n = 6 + (int) (d.a() * d.a() * 1.6f);
                        for (int i = 0; i < n; i++) {
                            float dist = MathHelper.sqrt((i + 0.5f) / n), w = i * 2.39996f + (float) (d.x() * 7 + d.z() * 3);
                            float grow = ease(Math.min(1, (age - dist * d.a() * 0.7f) / 3) * Math.min(1, left / 7));
                            if (grow <= 0) continue;
                            float h = (1.0f + 0.9f * Math.abs(MathHelper.sin(i * 12.99f))) * (1.15f - 0.4f * dist) * grow, lean = 0.45f * dist;
                            float cx = MathHelper.cos(w), cz = MathHelper.sin(w), at = dist * d.a() * 0.92f;
                            Vector3f[] p = new Vector3f[5];
                            float[] r = new float[5];
                            for (int j = 0; j < 5; j++) {
                                float t = j / 4f;
                                p[j] = new Vector3f(cx * (at + lean * t * t), t * h, cz * (at + lean * t * t));
                                r[j] = 0.15f * (1 - t) * (0.6f + 0.4f * grow) + 0.004f;
                            }
                            q.tube(p, r, 5, 0.98f, 0.98f, 0.03f);
                        }
                    });
                }
                case Net.FX_WAVE -> {
                    float yaw = (float) Math.toRadians(d.a()), size = d.b(), go = age * (float) ua.shadowself.Skills.WAVE_SPEED;
                    float fade = MathHelper.clamp((age - 0.8f) / 2.4f, 0, 1) * Math.min(1, left / 5), fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw);
                    Liquid.draw(m, buffers, light, time, 1.3f * fade, color, 1, q -> {
                        for (int k = -1; k <= 1; k += 2) {
                            int tilt = k;
                            q.sheet(4, 20, 3, 0.7f, 0.05f, (s, t, o) -> {
                                float w = (t - 0.5f) * 2.5f, thin = MathHelper.cos(w * 0.62f);
                                float side = MathHelper.sin(w) * size, ahead = go + MathHelper.cos(w) * size * 0.75f - s * size * 0.55f * thin;
                                o.set(fx * ahead + fz * side, tilt * MathHelper.sin(w) * size * 0.28f + (0.5f - s) * 0.35f * thin, fz * ahead - fx * side);
                            }, (s, t) -> fade * (1 - s * 0.55f));
                        }
                    });
                }
                case Net.FX_BEAM -> {
                    float yaw = (float) Math.toRadians(d.a()), pitch = (float) Math.toRadians(d.b()), len = d.entity();
                    Vector3f dir = new Vector3f(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
                    Vector3f a = dir.cross(new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = dir.cross(a, new Vector3f());
                    float k = Math.min(1, age / 3), thick = ease(Math.min(1, left / 9));
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.5f, 1, q -> {
                        for (int strand = 0; strand < 4; strand++) {
                            int n = 22;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f), w = t * 14 - time * 0.9f + strand * 2.09f, off = strand == 0 ? 0 : 0.34f * thick * Math.min(1, t * 5);
                                p[i] = new Vector3f(dir).mul(0.9f + t * len * k).add(new Vector3f(a).mul(MathHelper.cos(w) * off)).add(new Vector3f(b).mul(MathHelper.sin(w) * off));
                                r[i] = (strand == 0 ? 0.24f : 0.075f) * thick * (1 + 0.25f * MathHelper.sin(t * 30 - time * 1.4f));
                            }
                            q.tube(p, r, 6, 0.98f, 0.9f, 0.25f);
                        }
                    });
                }
                case Net.FX_BURST -> {
                    float k = age / d.ticks(), reach = d.a() * (1 - (1 - k) * (1 - k)), fade = 1 - k * k;
                    Liquid.draw(m, buffers, light, time, 1.3f * fade, color, 1, q -> {
                        for (int i = 0; i < 34; i++) {
                            float y = 1 - 2 * (i + 0.5f) / 34, ring = MathHelper.sqrt(1 - y * y), w = i * 2.39996f;
                            Vector3f dir = new Vector3f(MathHelper.cos(w) * ring, y * 0.8f, MathHelper.sin(w) * ring);
                            Vector3f[] p = new Vector3f[6];
                            float[] r = new float[6];
                            for (int j = 0; j < 6; j++) {
                                float t = j / 5f;
                                p[j] = new Vector3f(dir).mul(reach * (0.35f + 0.65f * t)).add(0, -k * k * t * 0.8f, 0);
                                r[j] = 0.17f * fade * MathHelper.sin(0.25f + t * 2.7f) * (0.7f + 0.3f * MathHelper.sin(i * 5f));
                            }
                            q.tube(p, r, 5, fade, fade, 0.1f);
                        }
                    });
                }
                case Net.FX_TORNADO -> {
                    float grow = ease(Math.min(1, age / 10) * Math.min(1, left / 10)), size = d.a();
                    boolean inside = e != null && e == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson(); // зсередини це пасма довкола, а не колоди перед очима
                    water(f, m, buffers, light, time, 0.9f, Liquid.VIOLET, size * 0.9f * grow, 0.95f, delta);
                    Liquid.draw(m, buffers, light, time, 0.9f, 1, q -> {
                        for (int j = 0; j < 8; j++) {
                            int n = 16;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f), w = j * 0.785f + t * 5.5f + time * 0.32f;
                                float wide = size * (0.18f + 0.62f * t * t + 0.06f * MathHelper.sin(time * 0.2f + t * 7 + j)) * grow + (inside ? 1.5f * grow : 0);
                                p[i] = new Vector3f(MathHelper.cos(w) * wide, t * size * 2.1f * grow, MathHelper.sin(w) * wide);
                                r[i] = size * (inside ? 0.024f : 0.055f) * MathHelper.sin(0.3f + t * 2.6f) * grow;
                            }
                            q.tube(p, r, 5, 0.96f, 0.6f, 0.08f);
                        }
                    });
                }
                case Net.FX_DOME -> {
                    float grow = ease(Math.min(1, age / 7) * Math.min(1, left / 8)), size = d.a();
                    Liquid.draw(m, buffers, light, time, (d.b() == 1 ? 1.6f : 0.8f) * grow, 1, q -> q.sheet(12, 22, 3, 2, 0.012f, (s, t, o) -> {
                        float v = s * MathHelper.PI, w = t * MathHelper.TAU + time * 0.01f;
                        float r = size * grow * (1 + 0.05f * MathHelper.sin(w * 3 + time * 0.15f) * MathHelper.sin(v) + 0.035f * MathHelper.sin(v * 5 - time * 0.2f));
                        o.set(MathHelper.sin(v) * MathHelper.cos(w) * r, e.getHeight() * 0.52f + MathHelper.cos(v) * r * 1.05f, MathHelper.sin(v) * MathHelper.sin(w) * r);
                    }, (s, t) -> grow * (d.b() == 1 ? 0.3f : 0.5f)));
                }
                case Net.FX_TRAIL -> { // шлейф ривка: рвані пасма рідини, що відстають від тіла, звиваються й сходяться на ніщо
                    int n = f.path.size();
                    if (n >= 2) {
                        Vec3d from = pos, run = f.path.get(n - 1).subtract(f.path.get(Math.max(0, n - 4)));
                        double pace = Math.max(0.12, run.length() / Math.min(3, n - 1));
                        Vec3d flat = run.multiply(1, 0, 1), way = flat.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : flat.normalize();
                        float head = age < d.ticks() ? n - 2 + delta : n - 1, size = d.a(), tall = 1.7f * Math.min(1.15f, size), back = (float) Math.min(head, 2.9 * size / pace);
                        Liquid.draw(m, buffers, light, time, 1.0f, color, 1, q -> {
                            for (int j = 0; j < 15; j++) {
                                float a = MathHelper.fractionalPart(j * 0.618f + 0.13f), b = MathHelper.fractionalPart(j * 0.414f + 0.37f), c = MathHelper.fractionalPart(j * 0.755f + 0.61f);
                                float high = 0.08f + 0.86f * a, wide = (b - 0.5f) * 0.66f * size, len = back * (0.3f + 0.7f * c * c), way1 = 5 + 4 * b;
                                int bits = 15;
                                Vector3f[] p = new Vector3f[bits];
                                float[] r = new float[bits];
                                for (int i = 0; i < bits; i++) {
                                    float u = i / (bits - 1f), k = MathHelper.clamp(head - u * len, 0, n - 1), part = k - (int) k; // 0 - біля тіла, 1 - кінчик
                                    Vec3d at = f.path.get((int) k).lerp(f.path.get(Math.min(n - 1, (int) k + 1)), part).subtract(from);
                                    float curl = u * (0.12f + 0.34f * u) * size, w = u * way1 - time * 0.62f + j * 2.4f, side = wide * (1 + 0.5f * u - 0.9f * u * u) + curl * MathHelper.sin(w);
                                    float y = tall * (high + (0.55f - high) * 0.45f * u * u) + curl * 0.85f * MathHelper.cos(w * 0.83f + a * 6) + 0.16f * u * u * size;
                                    p[i] = new Vector3f((float) (at.x - way.z * side), (float) at.y + Math.max(0.03f, y), (float) (at.z + way.x * side));
                                    r[i] = (0.045f + 0.075f * b) * size * Math.min(1, (age < d.ticks() ? 0.3f : 0.02f) + u * 6) * (float) Math.pow(1 - u, 1.25) * (1 + 0.35f * MathHelper.sin(u * 11 - time * 0.8f + j)) + 0.002f;
                                }
                                q.tube(p, r, 5, 0.97f, 0.3f, 0.14f);
                            }
                        });
                    }
                }
                case Net.FX_CLAWS -> {
                    float k = age / d.ticks(), yaw = (float) Math.toRadians(d.a()), size = d.b();
                    Vector3f right = new Vector3f(-MathHelper.cos(yaw), 0, -MathHelper.sin(yaw)), fwd = new Vector3f(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.6f * (1 - k), color, 1, q -> {
                        for (int c = -1; c <= 1; c++) {
                            int n = 12;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            float open = Math.min(1, age / 3);
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f) * open, along = (t - 0.5f) * 2;
                                p[i] = new Vector3f(right).mul((along * 0.65f + c * 0.42f) * size)
                                        .add(new Vector3f(fwd).mul(-0.55f * (1 - along * along) * size)).add(0, -along * 0.85f * size, 0);
                                r[i] = 0.1f * size * MathHelper.sin(i / (n - 1f) * MathHelper.PI) * (1 - k * k) + 0.003f;
                            }
                            q.tube(p, r, 5, 0.98f, 0.98f, 0.1f);
                        }
                    });
                }
                case Net.FX_COMBO -> { // чорна рідина з золотими жилами: корона здіймається й розлітається
                    float k = age / d.ticks(), open = ease(Math.min(1, k * 2.6f)), fade = 1 - k * k * k;
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 2.4f * fade, Liquid.GOLD, 1, q -> {
                        for (int i = 0; i < 10; i++) {
                            float w = i * MathHelper.TAU / 10 + k * 0.7f, c = MathHelper.cos(w), z = MathHelper.sin(w), tall = (i % 2 == 0 ? 1.7f : 1.05f) * open;
                            Vector3f[] p = new Vector3f[8];
                            float[] r = new float[8];
                            for (int j = 0; j < 8; j++) {
                                float t = j / 7f, dist = 0.95f + 0.75f * t * t * open + 0.5f * k;
                                p[j] = new Vector3f(c * dist, 0.03f + tall * t * (1 - 0.35f * k), z * dist);
                                r[j] = 0.13f * (1 - t) * fade * (0.5f + 0.5f * open) + 0.002f;
                            }
                            q.tube(p, r, 6, 0.98f * fade, 0.98f * fade, 0.12f);
                        }
                        int n = 41;
                        Vector3f[] p = new Vector3f[n];
                        float[] r = new float[n];
                        for (int i = 0; i < n; i++) {
                            float w = i * MathHelper.TAU / (n - 1), dist = 0.6f + 1.7f * ease(k);
                            p[i] = new Vector3f(MathHelper.cos(w) * dist, 0.08f + 0.05f * MathHelper.sin(w * 6 + time * 0.5f), MathHelper.sin(w) * dist);
                            r[i] = 0.09f * fade * (1 - 0.6f * k) + 0.002f;
                        }
                        q.tube(p, r, 6, fade, fade, 0.1f);
                        for (int i = 0; i < 12; i++) {
                            float w = i * 2.4f, up = k * (1.2f + 0.8f * MathHelper.sin(i * 5f));
                            q.drop(MathHelper.cos(w) * (1 + k), 0.4f + up, MathHelper.sin(w) * (1 + k), 0.05f * fade, 0.97f);
                        }
                    });
                }
                case Net.FX_HIT -> { // форму спалаху задає зброя, а плоть - її покоління
                    int v = Math.round(d.b()), seed = v / 20000;
                    float tilt = TILTS[MathHelper.clamp(v % 20000 / 1000, 0, TILTS.length - 1)] + 0.22f * MathHelper.sin(seed * 1.7f);
                    m.multiply(net.minecraft.util.math.RotationAxis.NEGATIVE_Y.rotationDegrees(d.a() + 180));
                    m.translate(0, 0, 0.28f);
                    Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> Impact.flash(o, v % 10, v % 100 / 10, seed, Math.min(1, age / d.ticks()), v % 1000 >= 100 ? 1.4f : 1, tilt));
                }
                case Net.FX_FINISH -> {
                    int v = Math.round(d.b());
                    m.multiply(net.minecraft.util.math.RotationAxis.NEGATIVE_Y.rotationDegrees(d.a() + 180));
                    if (d.ticks() == SMALL) m.scale(0.5f, 0.5f, 0.5f);
                    Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> Impact.finish(o, v % 10, v % 100 / 10, v / 100, Math.min(1, age / d.ticks())));
                }
                case Net.FX_DODGE -> { // ухилився в останню мить: повітря стискається там, де щойно стояло тіло
                    float k = Math.min(1, age / d.ticks()), out = 1 - (1 - k) * (1 - k), fade = (1 - k * k) * Math.min(1, k * 7);
                    Forge.Skin skin = Forge.skin(Math.round(d.b()));
                    Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                        for (int ring = 0; ring < 2; ring++) {
                            float[] last = null;
                            for (int i = 0; i <= 28; i++) {
                                float w = i * MathHelper.TAU / 28, r = (ring == 0 ? 1.7f : 1.1f) * out, y = 0.18f * MathHelper.sin(w * 2 + ring * 2 + time * 0.3f);
                                float[] p = {MathHelper.cos(w) * r, y, MathHelper.sin(w) * r};
                                if (last != null) {
                                    o.smoke(last, p, 0.24f * fade, 0.24f * fade, Forge.BLACK, 0.85f * fade, 0.85f * fade);
                                    o.beam(last, p, 0.05f * fade, skin.edge(), fade);
                                }
                                last = p;
                            }
                        }
                        for (int i = 0; i < 14; i++) {
                            float w = i * 2.39996f, y = 1 - 2 * (i + 0.5f) / 14, r = MathHelper.sqrt(1 - y * y), far = 0.4f + 1.5f * out;
                            float[] a = {MathHelper.cos(w) * r * far, y * far, MathHelper.sin(w) * r * far}, b = {a[0] * 0.6f, a[1] * 0.6f, a[2] * 0.6f};
                            o.smoke(a, b, 0.02f, 0.12f * fade, Forge.BLACK, 0, 0.8f * fade);
                        }
                    });
                }
                case Net.FX_PACK -> { // рідке кільце, що стискається довкола здобичі, і язики від тіней до її ніг
                    float grow = ease(Math.min(1, age / 8) * Math.min(1, left / 8)), ring = d.a() * (1.25f - 0.25f * grow);
                    Liquid.draw(m, buffers, light, time, 1.1f * grow, color, 1, q -> {
                        for (int band = 0; band < 2; band++) {
                            int n = 41;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            for (int i = 0; i < n; i++) {
                                float w = i * MathHelper.TAU / (n - 1), way = band == 0 ? 1 : -1, wave = MathHelper.sin(w * 5 + way * time * 0.22f);
                                p[i] = new Vector3f(MathHelper.cos(w) * (ring + 0.07f * wave * way), 0.06f + band * 0.05f + 0.07f * Math.max(0, wave), MathHelper.sin(w) * (ring + 0.07f * wave * way));
                                r[i] = (band == 0 ? 0.085f : 0.045f) * grow * (1 + 0.35f * MathHelper.sin(w * 3 - way * time * 0.3f)) + 0.002f;
                            }
                            q.tube(p, r, 5, 0.96f, 0.96f, 0.06f);
                        }
                        for (int j = 0; j < 8; j++) {
                            float w = j * MathHelper.TAU / 8 + time * 0.008f, reach = 0.5f + 0.5f * MathHelper.sin(time * 0.12f + j * 2.1f);
                            Vector3f[] p = new Vector3f[8];
                            float[] r = new float[8];
                            for (int i = 0; i < 8; i++) {
                                float t = i / 7f, dist = ring * (1 - t * (0.55f + 0.3f * reach)), turn = w + 0.5f * t + 0.12f * MathHelper.sin(t * 7 - time * 0.25f + j);
                                p[i] = new Vector3f(MathHelper.cos(turn) * dist, 0.04f + 0.24f * reach * t * t, MathHelper.sin(turn) * dist);
                                r[i] = 0.055f * (1 - t) * grow + 0.003f;
                            }
                            q.tube(p, r, 4, 0.95f, 0.7f, 0.08f);
                        }
                    });
                }
                case Net.FX_JAWS -> {
                    float rise = ease(Math.min(1, age / 6)), shut = ease(MathHelper.clamp((age - 7) / 6, 0, 1)), sink = ease(MathHelper.clamp((age - 20) / 16, 0, 1));
                    float wide = d.a(), tall = d.b() + 0.75f;
                    water(f, m, buffers, light, time, 1, Liquid.VIOLET, wide * 1.7f * rise * (1 - 0.6f * sink), 0.97f, delta);
                    Liquid.draw(m, buffers, light, time, 1.0f, 1, q -> {
                        for (int i = 0; i < 16; i++) {
                            float w = i * MathHelper.TAU / 16, big = i % 2 == 0 ? 1 : 0.68f, c = MathHelper.cos(w), z = MathHelper.sin(w);
                            Vector3f[] p = new Vector3f[7];
                            float[] r = new float[7];
                            for (int j = 0; j < 7; j++) {
                                float t = j / 6f;
                                // Розкрита паща відхилена назовні, закрита змикається над головою
                                float out = MathHelper.lerp(shut, wide * (1.05f + 0.75f * t * t), wide * 1.1f * (1 - t * t * 0.93f));
                                p[j] = new Vector3f(c * out, t * tall * big * rise * (1 - sink) - 0.05f, z * out);
                                r[j] = 0.17f * wide * (1 - t) * (0.5f + 0.5f * rise) + 0.004f;
                            }
                            q.tube(p, r, 6, 0.98f, 0.98f, 0.02f);
                        }
                    });
                }
                default -> SpecialFx.render(d, e, age, time, m, buffers, light);
            }
            m.pop();
        }
    }

    private record Ink(Liquid q) implements Essence.Pen {
        @Override
        public void tube(float[][] p, float[] r, float a0, float a1) {
            Vector3f[] v = new Vector3f[p.length];
            for (int i = 0; i < v.length; i++) v[i] = new Vector3f(p[i][0], p[i][1], p[i][2]);
            q.tube(v, r, 5, a0, a1, 0.09f);
        }

        @Override
        public void drop(float x, float y, float z, float r, float a) {
            q.drop(x, y, z, r, a);
        }

        @Override
        public void orb(float x, float y, float z, float r, float a) {
            q.orb(x, y, z, r, a);
        }

        @Override
        public void puddle(float x, float y, float z, float r, float a) {
            q.puddle(x, y, z, r, a);
        }
    }

    /** Рисунок сили: своя форма й свій колір жил у кожної стихії та навички. */
    private static void essence(Net.Fx d, Entity e, float age, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        int code = Math.round(d.b()), mode = code % 10, what = code / 10 % 100, more = code / 1000, seed = (int) (d.x() * 7 + d.z() * 13) & 63;
        float k = age / d.ticks(), size = d.a(), R = e == null ? 0.6f : Math.max(0.42f, e.getWidth() * 0.72f), H = e == null ? 1.8f : Math.max(0.6f, e.getHeight());
        if (k >= 1) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inside = e != null && e == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson();
        // Своїми очима видно лише те, що далі від обличчя
        if (inside && (mode == Essence.TURN || mode == Essence.RISE || mode == Essence.STRIKE || mode == Essence.LINGER || mode == Essence.OWN && (what == Essence.SHROUD || what == Essence.TWIN || what == Essence.UNCHAIN || what == Essence.RIFT))) return;
        int color = mode == Essence.OWN && what == Essence.BREW ? ua.shadowself.Brew.Potion.values()[more % ua.shadowself.Brew.Potion.values().length].color : mode == Essence.OWN ? Essence.MINE[Math.min(what, Essence.MINE.length - 1)] : Essence.COLORS[Math.min(what, Essence.COLORS.length - 1)];
        // Тонкі пасма інакше губили б колір: жили в них яскравіші
        float glow = (mode == Essence.OWN || mode == Essence.LAND || mode == Essence.TURN || mode == Essence.RISE ? 1.7f : 3.4f) * (1 - 0.5f * k);
        if (mode == Essence.STRIKE || mode == Essence.BLEND || mode == Essence.CAST && !inside) { // короткий спалах того ж кольору
            float hot = mode == Essence.BLEND ? Essence.clamp(1 - Math.abs(k - 0.45f) * 4) : Essence.clamp(1 - k * 2.6f);
            if (hot > 0.02f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                o.spot(new float[]{0, H * 0.55f, 0}, R * size * (mode == Essence.BLEND ? 3.6f : 2.4f) * (0.6f + 0.4f * hot), color, 0.75f * hot);
                if (mode == Essence.BLEND) o.spot(new float[]{0, H * 0.55f, 0}, R * size * 2.2f, Essence.COLORS[Math.min(more, Essence.COLORS.length - 1)], 0.8f * hot);
            });
        }
        if (mode == Essence.BLEND) {
            for (int side = 0; side < 2; side++) {
                int part = side;
                Liquid.draw(m, buffers, Liquid.BRIGHT, time, glow, Essence.COLORS[Math.min(side == 0 ? what : more, Essence.COLORS.length - 1)], 1, q -> Essence.blend(new Ink(q), part, k, R * size, H, time, seed));
            }
            return;
        }
        float yaw = e == null ? 0 : (float) Math.toRadians(e.getYaw(delta));
        Liquid.draw(m, buffers, light, time, glow, color, 1, q -> {
            Ink ink = new Ink(q);
            switch (mode) {
                case Essence.STRIKE -> Essence.shape(ink, what, k, R * size, H, 1, time, seed);
                case Essence.CAST -> {
                    Vec3d look = e == null ? new Vec3d(0, 0, 1) : e.getRotationVec(delta);
                    if (!inside) Essence.shape(ink, what, k, R * 1.5f * size, H * 1.1f, 1.4f, time, seed);
                    Essence.cast(ink, what, k, Math.max(0.8f, R * 1.4f) * size, H, time, seed, (float) look.x, (float) look.y, (float) look.z);
                }
                case Essence.LINGER -> Essence.linger(ink, what, Essence.ease(age / 6) * Essence.ease((d.ticks() - age) / 12), R, H, time, seed);
                case Essence.LAND -> Essence.land(ink, k, size, time, seed);
                case Essence.TURN -> Essence.turn(ink, k, Math.max(0.6f, R * 1.15f), Math.max(1, H), time, seed);
                case Essence.RISE -> Essence.rise(ink, k, R * 1.2f, H, time, seed);
                case Essence.CALL -> Essence.call(ink, k, size, time, seed);
                case Essence.OWN -> Essence.own(ink, what, k, size, H, time, what == Essence.MASTER ? more : seed, yaw);
                default -> {
                }
            }
        });
    }

    private static int tint(float b) {
        return b == 1 ? RebelRenderer.RED : b == 2 ? ShadeRenderer.TEAL : b == 3 ? WeaponRenderer.COLORS[2] : b == 4 ? WeaponRenderer.COLORS[4] : b == 5 ? 0x86D2F5 : Liquid.VIOLET;
    }

    /** Покоління, до якого належить колір. */
    private static Forge.Skin skin(int color) {
        return Forge.skin(color == RebelRenderer.RED ? 1 : color == WeaponRenderer.COLORS[2] ? 2 : color == ShadeRenderer.TEAL ? 3 : color == WeaponRenderer.COLORS[4] ? 4 : 0);
    }

    private static void stream(Liquid q, Vec3d from, float age) {
        float head = Math.min(1, age / 5), tail = MathHelper.clamp((age - 5) / 9, 0, 1);
        if (tail >= head) return;
        int n = 14;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float k = i / (n - 1f), t = MathHelper.lerp(k, tail, head);
            float side = MathHelper.sin(t * 9 + age) * 0.12f;
            p[i] = new Vector3f((float) from.x * (1 - t) + side, (float) from.y * (1 - t) + 0.04f, (float) from.z * (1 - t) - side);
            r[i] = 0.09f * MathHelper.sin(k * MathHelper.PI) + 0.015f;
        }
        q.tube(p, r, 5, 0.9f, 0.95f, 0.08f);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
