package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Calm;
import ua.shadowself.Hollow;
import ua.shadowself.Net;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowNail;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Slant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Справжні тіні мобів: тіло, яким воно є цієї миті, складене на землю за сонцем чи за ліхтарем. Видно їх, коли в руці кинджал,
 * а прибиті й зшиті - завжди. Тут же нитки між тінями й тінь, позичена селянинові.
 */
public final class Umbra implements VertexConsumerProvider {
    /** Одна тінь: наскільки проступила, куди лежить і наскільки жива в ній рідина. */
    private static final class Look {
        float shown, lastShown, wet, lastWet;
        float[] way, lastWay;
        boolean wanted;
    }

    private static final class Pulse {
        final int from, to, ticks;
        final float size;
        int age;

        Pulse(int from, int to, float size, int ticks) {
            this.from = from;
            this.to = to;
            this.size = size;
            this.ticks = ticks;
        }
    }

    private static final Map<Integer, Look> LOOKS = new HashMap<>();
    private static final Map<Integer, Net.Thread> THREADS = new HashMap<>();
    private static final Map<Integer, Integer> SEWN = new HashMap<>();
    private static final Map<Integer, Net.Loan> LOANS = new HashMap<>();
    private static final Map<Integer, Integer> LOAN_AT = new HashMap<>();
    private static final List<Pulse> PULSES = new ArrayList<>();
    private static Net.Whispers whispers;
    private static int whispered;
    private static final int MANY = 26;
    private static int clock;
    /** Скільки тіней було на землі в останньому кадрі: для перевірки. */
    public static int drawn;

    private static final Umbra ONE = new Umbra();
    private static final List<Drench.Sheet> POOL = new ArrayList<>();
    private static final Drench.Sheet NOWHERE = new Drench.Sheet();
    private int used;

    private Umbra() {
    }

    static void clear() {
        LOOKS.clear();
        THREADS.clear();
        SEWN.clear();
        LOANS.clear();
        LOAN_AT.clear();
        PULSES.clear();
        whispers = null;
    }

    // ---- Звістки ----

    static void receive(Net.Thread m) {
        if (m.ticks() <= 0 || m.all().isEmpty()) {
            THREADS.remove(m.owner());
            return;
        }
        Net.Thread was = THREADS.put(m.owner(), m);
        if (was == null || was.all().size() != m.all().size()) SEWN.put(m.owner(), clock);
    }

    static void receive(Net.Whispers m) {
        whispers = m.ticks() <= 0 ? null : m;
        whispered = clock;
    }

    /** Нахилити тінь до сусідової: стрічаються посередині, а коли шепочуть, то підпливають і відпливають. */
    private static void lean(LivingEntity e, LivingEntity o, Look l, int turn) {
        double dx = o.getX() - e.getX(), dz = o.getZ() - e.getZ(), far = Math.sqrt(dx * dx + dz * dz);
        if (far < 0.2) return;
        float tall = Math.max(0.5f, e.getHeight()), say = 0.1f * MathHelper.sin(clock * 0.23f + turn * 2.4f), len = (float) (far * (0.56 + say * 0.5)) / tall, side = 0.09f * MathHelper.sin(clock * 0.31f + turn);
        float[] to = {(float) (dx / far) * len - (float) (dz / far) * side, (float) (dz / far) * len + (float) (dx / far) * side};
        l.way = new float[]{l.way[0] + (to[0] - l.way[0]) * 0.55f, l.way[1] + (to[1] - l.way[1]) * 0.55f};
    }

    static void receive(Net.Loan m) {
        if (m.ticks() <= 0) LOANS.remove(m.owner());
        else {
            LOANS.put(m.owner(), m);
            LOAN_AT.put(m.owner(), clock);
        }
    }

    static void pulse(Net.Fx m) {
        if (PULSES.size() < 40) PULSES.add(new Pulse(m.entity(), Math.round(m.a()), m.b(), Math.max(1, m.ticks())));
    }

    /** Чия тінь зараз не з ним. */
    static Net.Loan loan(int owner) {
        return LOANS.get(owner);
    }

    /** Скільки ще тіків до світанку. */
    static int left(Net.Loan m) {
        return m.ticks() - (clock - LOAN_AT.getOrDefault(m.owner(), clock));
    }

    // ---- Кому показати тінь ----

    static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null || mc.isPaused()) return;
        clock++;
        PULSES.removeIf(p -> ++p.age > p.ticks + 5);
        LOANS.values().removeIf(l -> left(l) < -60);
        for (Look l : LOOKS.values()) l.wanted = false;
        Set<Integer> held = new HashSet<>();
        PlayerEntity me = mc.player;
        boolean dagger = me.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.DAGGER;
        if (dagger) {
            List<MobEntity> near = mc.world.getEntitiesByClass(MobEntity.class, me.getBoundingBox().expand(24, 12, 24), e -> e.isAlive() && !e.isInvisible() && !(e instanceof Calm) && !(e instanceof ShadowEntity));
            near.sort(java.util.Comparator.comparingDouble(me::squaredDistanceTo));
            for (MobEntity e : near.subList(0, Math.min(Quality.cut(MANY, 8), near.size()))) want(mc.world, e, 0);
        }
        for (Entity e : Near.OURS) if (e instanceof ua.shadowself.Changeling h && h.isAlive() && h.stage() == ua.shadowself.Changeling.HIDES && !h.husk() && h.squaredDistanceTo(me) < 44 * 44) want(mc.world, h, 0.8f); // шкура бреше, а тінь ні
        for (Entity e : Near.OURS) if (e instanceof Hollow h && h.isAlive() && h.squaredDistanceTo(me) < 44 * 44) want(mc.world, h, h.lit() ? 0.9f : 0.4f); // у цих на підлозі саме життя
        for (Entity e : Near.OURS) if (e instanceof ShadowNail n && n.state() == ShadowNail.HOLDS && n.host() != null) {
            Look l = want(mc.world, n.host(), 1);
            held.add(n.host().getId());
            if (l == null || n.host() instanceof Hollow) continue;
            // Прибита тінь лежить не за сонцем, а туди, де стирчить кинджал
            LivingEntity h = n.host();
            double tall = Math.max(0.35, h.getHeight() * n.part());
            float[] pull = {(float) ((n.getX() - h.getX()) / tall), (float) ((n.getZ() - h.getZ()) / tall)};
            float len = Slant.length(pull), most = 6;
            l.way = len > most ? new float[]{pull[0] * most / len, pull[1] * most / len} : pull;
        }
        for (Net.Thread t : THREADS.values()) for (int id : t.all()) if (mc.world.getEntityById(id) instanceof LivingEntity e && e.isAlive() && !held.contains(id)) want(mc.world, e, 0.8f);
        for (Net.Loan m : LOANS.values()) if (mc.world.getEntityById(m.borrower()) instanceof LivingEntity e) want(mc.world, e, 1);
        for (int id : Tells.circle()) if (mc.world.getEntityById(id) instanceof LivingEntity e && e.isAlive() && !e.isSpectator()) want(mc.world, e, 0.55f); // у грі «хто з нас» видно тінь кожного
        if (whispers != null && clock - whispered > whispers.ticks()) whispers = null;
        if (whispers != null && mc.world.getEntityById(whispers.one()) instanceof LivingEntity a && mc.world.getEntityById(whispers.two()) instanceof LivingEntity b) {
            Look x = want(mc.world, a, 0.75f), y = want(mc.world, b, 0.75f);
            if (x != null) lean(a, b, x, 0);
            if (y != null) lean(b, a, y, 1);
        }
        LOOKS.entrySet().removeIf(en -> {
            Look l = en.getValue();
            if (l.wanted) return false;
            l.lastShown = l.shown;
            l.lastWet = l.wet;
            l.lastWay = l.way;
            l.shown -= 0.12f;
            return l.shown <= 0 || mc.world.getEntityById(en.getKey()) == null;
        });
    }

    private static Look want(ClientWorld w, LivingEntity e, float wet) {
        float[] way = Slant.of(w, e.getPos(), 1);
        Look l = LOOKS.computeIfAbsent(e.getId(), k -> new Look());
        if (!l.wanted) {
            l.wanted = true;
            l.lastShown = l.shown;
            l.lastWet = l.wet;
            l.lastWay = l.way;
        }
        l.shown = MathHelper.clamp(l.shown + (way == null && wet < 0.5f ? -0.12f : 0.12f), 0, 1);
        l.wet += (Math.max(wet, 0) - l.wet) * 0.2f;
        if (way == null) way = l.way != null ? l.way : new float[]{0, 0.5f};
        l.way = l.way == null ? way : new float[]{l.way[0] + (way[0] - l.way[0]) * 0.3f, l.way[1] + (way[1] - l.way[1]) * 0.3f};
        if (l.lastWay == null) l.lastWay = l.way;
        return l;
    }

    // ---- Малювання ----

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        drawn = 0;
        if (mc.world == null || LOOKS.isEmpty() && THREADS.isEmpty() && whispers == null && !Tomorrow.any() || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = clock + delta;
        Vec3d cam = ctx.camera().getPos();
        VertexConsumerProvider buffers = ctx.consumers();
        for (Map.Entry<Integer, Look> en : LOOKS.entrySet()) {
            Look l = en.getValue();
            if (!(mc.world.getEntityById(en.getKey()) instanceof LivingEntity e) || l.way == null || l.lastWay == null) continue;
            float shown = MathHelper.lerp(delta, l.lastShown, l.shown), wet = MathHelper.lerp(delta, l.lastWet, l.wet);
            if (shown <= 0.02f) continue;
            float[] way = {MathHelper.lerp(delta, l.lastWay[0], l.way[0]), MathHelper.lerp(delta, l.lastWay[1], l.way[1])};
            LivingEntity body = e;
            float big = 1;
            for (Net.Loan m : LOANS.values()) if (m.borrower() == e.getId() && mc.world.getEntityById(m.owner()) instanceof LivingEntity own) { // під селянином лежить твоя тінь і досі повторює твої рухи
                body = own;
                big = 1.3f;
            }
            Vec3d lies = Tells.place(e.getId(), e.getLerpedPos(delta));
            if (e instanceof Hollow h) lies = lies.add(h.away(delta));
            way = Tells.way(e.getId(), way, delta);
            Tells.casting = e.getId();
            try {
                cast(mc.world, body, lies, way, big * Tells.size(e.getId(), delta), shown, wet, time, delta, buffers, cam);
            } finally {
                Tells.casting = 0;
            }
            Tells.eyes(mc.world, e, lies, way, delta, buffers, cam);
            if (e instanceof Hollow h && h.lit()) soul(mc.world, h, way, shown, time, delta, buffers, cam);
            drawn++;
        }
        Tomorrow.cast(mc.world, time, delta, buffers, cam);
        for (Net.Thread t : THREADS.values()) thread(mc, t, time, delta, buffers, cam);
        if (whispers != null && mc.world.getEntityById(whispers.one()) instanceof LivingEntity a && mc.world.getEntityById(whispers.two()) instanceof LivingEntity b) { // де зійшлися, там калюжа, і з неї вистрибують слівця
            Vec3d mid = a.getLerpedPos(delta).lerp(b.getLerpedPos(delta), 0.5), g = ground(mc.world, mid.x, mid.y, mid.z);
            MatrixStack m = new MatrixStack();
            m.translate(g.x - cam.x, g.y - cam.y, g.z - cam.z);
            float on = MathHelper.clamp((time - whispered) / 20, 0, 1);
            Liquid.draw(m, buffers, Liquid.BRIGHT, time, 0.9f, 1, q -> {
                q.puddle(0, 0.05f, 0, on * (0.42f + 0.05f * MathHelper.sin(time * 0.3f)), 0.95f);
                for (int i = 0; i < 6; i++) {
                    float t = (time * 0.035f + i / 6f) % 1, w = i * 2.4f + time * 0.02f;
                    q.drop(MathHelper.cos(w) * 0.3f * t, 0.08f + 0.75f * t, MathHelper.sin(w) * 0.3f * t, 0.05f * MathHelper.sin(t * MathHelper.PI) * on, 0.95f);
                }
            });
        }
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        Pelt.Kind kind = Pelt.kind(layer);
        NOWHERE.n = 0;
        if (layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL || kind.eyes() || kind.atlas()) return NOWHERE;
        if (used == POOL.size()) POOL.add(new Drench.Sheet());
        Drench.Sheet s = POOL.get(used++);
        s.layer = layer;
        s.n = 0;
        return s;
    }

    private static final Map<Long, Double> TOPS = new HashMap<>();

    /** Те саме для інших: покласти на землю чиюсь тінь саме так. */
    static void lay(ClientWorld w, LivingEntity body, Vec3d at, float[] way, float big, float shown, float wet, float time, float delta, VertexConsumerProvider buffers, Vec3d cam) {
        cast(w, body, at, way, big, shown, wet, time, delta, buffers, cam);
        drawn++;
    }

    /** Скласти тіло на землю. */
    private static void cast(ClientWorld w, LivingEntity body, Vec3d at, float[] way, float big, float shown, float wet, float time, float delta, VertexConsumerProvider buffers, Vec3d cam) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        double floor = Slant.top(w, b, MathHelper.floor(at.x), MathHelper.floor(at.y + 0.01), MathHelper.floor(at.z), 0, 16);
        if (Double.isNaN(floor)) return;
        float up = (float) Math.max(0, at.y - floor);
        ONE.used = 0;
        @SuppressWarnings("unchecked")
        EntityRenderer<LivingEntity> r = (EntityRenderer<LivingEntity>) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(body);
        MatrixStack m = new MatrixStack();
        m.scale(big, big, big);
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(Tells.turn(body, way, delta)));
        try {
            r.render(body, MathHelper.lerpAngleDegrees(delta, body.prevYaw, body.getYaw()), delta, m, ONE, 0xF000F0);
        } catch (RuntimeException ex) {
            return;
        }
        int quads = 0;
        for (int i = 0; i < ONE.used; i++) {
            POOL.get(i).cut(Pelt.of(POOL.get(i).layer));
            quads += POOL.get(i).n / (4 * Drench.STEP);
        }
        if (quads == 0) return;
        TOPS.clear();
        // Кожен наступний клаптик на волосину нижче: де тіло накладається саме на себе, його вже не видно
        float down = Math.min(0.0006f, 0.03f / quads), lift = 0.042f + (float) Math.min(0.05, at.distanceTo(cam) * 0.0012);
        int dark = (int) (255 * MathHelper.clamp((0.5f + 0.32f * wet) * shown, 0, 1)) << 24 | (wet > 0.3f ? 0x0B0518 : 0x07050C);
        int base = MathHelper.floor(floor + 0.01), n = 0;
        VertexConsumer ink = buffers.getBuffer(Layers.UMBRA);
        for (int i = 0; i < ONE.used; i++) {
            Drench.Sheet s = POOL.get(i);
            for (int k = 0; k < s.n; k += Drench.STEP) {
                if (k % (4 * Drench.STEP) == 0) n++;
                float h = Math.max(0, s.v[k + 1] + up);
                double x = at.x + s.v[k] + way[0] * h, z = at.z + s.v[k + 2] + way[1] * h;
                int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
                double y = TOPS.computeIfAbsent((long) bx << 32 ^ bz & 0xFFFFFFFFL, q -> {
                    double t = Slant.top(w, b, bx, base, bz, 2, 5);
                    return Double.isNaN(t) ? floor : t;
                });
                s.v[k] = (float) (x - cam.x);
                s.v[k + 1] = (float) (y - cam.y) + lift - n * down;
                s.v[k + 2] = (float) (z - cam.z);
                ink.vertex(s.v[k], s.v[k + 1], s.v[k + 2]).color(dark);
            }
        }
        if (wet < 0.05f) return;
        VertexConsumer glow = Liquid.soak(buffers, true, Liquid.BRIGHT, time, 0.85f * wet, Liquid.VIOLET, cam, shown, floor - 2);
        for (int i = 0; i < ONE.used; i++) {
            Drench.Sheet s = POOL.get(i);
            for (int k = 0; k < s.n; k += Drench.STEP) glow.vertex(s.v[k], s.v[k + 1] + 0.0002f, s.v[k + 2], -1, 0, 0, 0, 0, 0, 1, 0);
        }
        while (POOL.size() > 40) POOL.remove(POOL.size() - 1);
    }

    /** Те, що живе в тіні порожніх лат: серце, у яке цілять, і двоє очей. */
    private static void soul(ClientWorld w, Hollow h, float[] way, float shown, float time, float delta, VertexConsumerProvider buffers, Vec3d cam) {
        Vec3d at = h.getLerpedPos(delta).add(h.away(delta)); // серце біжить разом із тінню
        float yaw = (float) Math.toRadians(MathHelper.lerpAngleDegrees(delta, h.prevHeadYaw, h.headYaw)), rx = -MathHelper.cos(yaw), rz = -MathHelper.sin(yaw), tall = h.getHeight(), life = h.getHealth() / h.getMaxHealth();
        float t = time * (0.17f + 0.13f * (1 - life)), beat = (float) Math.pow(Math.max(0, MathHelper.sin(t)), 3) + 0.6f * (float) Math.pow(Math.max(0, MathHelper.sin(t - 0.8f)), 3);
        boolean asleep = h.stage() == Hollow.STANDS;
        Vec3d heart = ground(w, at.x + way[0] * tall * 0.66f, at.y, at.z + way[1] * tall * 0.66f).subtract(cam);
        MatrixStack m = new MatrixStack();
        m.translate(heart.x, heart.y, heart.z);
        float r = (0.15f + 0.05f * beat) * shown * (asleep ? 0.6f : 1);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 2.4f, 0xFF4E7A, 1, q -> q.puddle(0, 0.075f, 0, r, 0.95f));
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.12f, 0}, (0.55f + 0.4f * beat) * (asleep ? 0.5f : 1), 0xFF5A86, shown * (0.5f + 0.4f * beat)));
        float blink = MathHelper.sin(time * 0.061f + h.getId()) > 0.985f || asleep ? 0.12f : 1;
        for (int s = -1; s <= 1; s += 2) {
            Vec3d eye = ground(w, at.x + rx * 0.15f * s + way[0] * tall * 0.88f, at.y, at.z + rz * 0.15f * s + way[1] * tall * 0.88f).subtract(cam);
            MatrixStack n = new MatrixStack();
            n.translate(eye.x, eye.y, eye.z);
            Liquid.draw(n, buffers, Liquid.BRIGHT, time, 3, 0xF0E4FF, 1, q -> q.puddle(0, 0.078f, 0, 0.06f * shown * Math.max(0.35f, blink), 0.97f));
            Metal.draw(n, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.1f, 0}, 0.26f, 0xD8C0FF, 0.7f * shown * blink));
        }
    }

    // ---- Нитка ----

    /** Середина тіні на землі. */
    private static Vec3d middle(ClientWorld w, int id, float delta) {
        if (!(w.getEntityById(id) instanceof LivingEntity e)) return null;
        Look l = LOOKS.get(id);
        float[] way = l == null || l.way == null ? new float[]{0, 0.4f} : l.way;
        Vec3d at = e.getLerpedPos(delta), foot = Slant.foot(w, at, way);
        if (foot == null) foot = at;
        float half = e.getHeight() * 0.45f;
        return ground(w, foot.x + way[0] * half, foot.y, foot.z + way[1] * half);
    }

    private static final BlockPos.Mutable SPOT = new BlockPos.Mutable();

    private static Vec3d ground(ClientWorld w, double x, double y, double z) {
        double t = Slant.top(w, SPOT, MathHelper.floor(x), MathHelper.floor(y + 0.01), MathHelper.floor(z), 2, 5);
        return new Vec3d(x, Double.isNaN(t) ? y : t, z);
    }

    private static void thread(MinecraftClient mc, Net.Thread t, float time, float delta, VertexConsumerProvider buffers, Vec3d cam) {
        List<Vec3d> spots = new ArrayList<>();
        for (int id : t.all()) {
            Vec3d p = middle(mc.world, id, delta);
            if (p != null) spots.add(p);
        }
        if (spots.isEmpty()) return;
        float fresh = MathHelper.clamp((time - SEWN.getOrDefault(t.owner(), 0)) / 12, 0, 1);
        MatrixStack m = new MatrixStack();
        Vec3d zero = spots.get(0);
        m.translate(zero.x - cam.x, zero.y - cam.y, zero.z - cam.z);
        if (spots.size() == 1 && t.all().size() == 1) { // голка ще чекає: нитка тягнеться з руки
            if (!(mc.world.getEntityById(t.owner()) instanceof PlayerEntity p)) return;
            boolean own = p == mc.player && mc.options.getPerspective().isFirstPerson();
            float yaw = (float) Math.toRadians(MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw));
            Vec3d hand = own ? p.getCameraPosVec(delta).add(p.getRotationVec(delta).multiply(0.6)).add(Vec3d.fromPolar(0, p.getYaw(delta) + 90).multiply(0.36)).subtract(0, 0.34, 0)
                    : p.getLerpedPos(delta).add(-Math.cos(yaw) * 0.38, 0.8, -Math.sin(yaw) * 0.38);
            Vector3f to = hand.subtract(zero).toVector3f();
            Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.6f, 0xCDB2FF, 1, q -> {
                int n = 22;
                Vector3f[] c = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float k = i / (n - 1f) * fresh, sag = MathHelper.sin(k * MathHelper.PI) * Math.min(1.2f, to.length() * 0.12f);
                    c[i] = new Vector3f(to).mul(k).add(0.05f * MathHelper.sin(time * 0.2f + k * 9), Math.max(-to.y * k + 0.05f, -sag) + 0.03f, 0.05f * MathHelper.cos(time * 0.17f + k * 7));
                    r[i] = 0.014f + 0.004f * MathHelper.sin(k * 30 - time * 0.6f);
                }
                q.tube(c, r, 5, 0.97f, 0.97f, 0.05f);
                needle(q, 0, 0, time);
            });
            return;
        }
        int links = spots.size() < 3 ? spots.size() - 1 : spots.size();
        for (int i = 0; i < links; i++) seam(mc.world, spots.get(i), spots.get((i + 1) % spots.size()), zero, i == links - 1 || spots.size() == 2 ? fresh : 1, time, m, buffers);
        // Біль біжить ниткою
        for (Pulse p : PULSES) {
            int a = t.all().indexOf(p.from), b = t.all().indexOf(p.to);
            if (a < 0 || b < 0 || a >= spots.size() || b >= spots.size()) continue;
            float k = Math.min(1, (p.age + delta) / p.ticks), burst = MathHelper.clamp((p.age + delta - p.ticks) / 5, 0, 1);
            Vec3d at = spots.get(a).lerp(spots.get(b), k), on = ground(mc.world, at.x, at.y, at.z).subtract(zero);
            float size = 0.13f * p.size * (1 - burst);
            if (size > 0.01f) Liquid.draw(m, buffers, Liquid.BRIGHT, time, 3, 0xFF6A8A, 1, q -> q.orb((float) on.x, (float) on.y + 0.08f, (float) on.z, size, 0.97f));
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{(float) on.x, (float) on.y + 0.12f, (float) on.z}, 0.9f * p.size * (0.6f + burst), 0xFF5A7E, (1 - burst) * 0.8f));
        }
    }

    private static void needle(Liquid q, float x, float z, float time) {
        Vector3f[] c = new Vector3f[4];
        float[] r = {0.002f, 0.02f, 0.016f, 0.012f};
        for (int i = 0; i < 4; i++) c[i] = new Vector3f(x + i * 0.05f, 0.02f + i * 0.13f, z + 0.02f * MathHelper.sin(time * 0.3f));
        q.tube(c, r, 5, 0.98f, 0.98f, 0.02f);
    }

    /** Стібки: дужки над землею, а між ними нитка ховається під неї. */
    private static void seam(ClientWorld w, Vec3d a, Vec3d b, Vec3d zero, float grown, float time, MatrixStack m, VertexConsumerProvider buffers) {
        double far = a.distanceTo(b);
        int n = MathHelper.clamp((int) Math.round(far / 0.5), 1, 48);
        Vec3d side = b.subtract(a).normalize().crossProduct(new Vec3d(0, 1, 0)).multiply(0.07);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.7f, 0xCDB2FF, 1, q -> {
            for (int i = 0; i < n; i++) {
                if ((i + 0.6f) / n > grown) break;
                double s = i % 2 == 0 ? 1 : -1;
                Vec3d from = a.lerp(b, (i + 0.12) / n).add(side.multiply(s)), to = a.lerp(b, (i + 0.88) / n).subtract(side.multiply(s));
                Vec3d p = ground(w, from.x, a.y + (b.y - a.y) * i / n, from.z).subtract(zero), o = ground(w, to.x, a.y + (b.y - a.y) * i / n, to.z).subtract(zero);
                Vector3f[] c = new Vector3f[6];
                float[] r = new float[6];
                for (int j = 0; j < 6; j++) {
                    float k = j / 5f, arc = MathHelper.sin(k * MathHelper.PI);
                    c[j] = new Vector3f((float) MathHelper.lerp(k, p.x, o.x), (float) MathHelper.lerp(k, p.y, o.y) + 0.02f + (0.075f + 0.015f * MathHelper.sin(time * 0.23f + i)) * arc, (float) MathHelper.lerp(k, p.z, o.z));
                    r[j] = 0.019f * (0.55f + 0.45f * arc);
                }
                q.tube(c, r, 5, 0.98f, 0.98f, 0.04f);
            }
        });
    }
}
