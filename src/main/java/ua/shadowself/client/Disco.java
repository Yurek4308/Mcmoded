package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.ShadeHound;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Танці на екрані. Поруч із програвачем тінь виходить із-під ніг і танцює: {@link Tempo} слухає саму платівку, {@link Groove} знає рухи.
 * Тіні зграї й гонча підхоплюють, а гравець пристає, коли двічі присяде в такт.
 */
public final class Disco {
    private static final Map<Identifier, Tempo.Beats> HEARD = new ConcurrentHashMap<>();
    private static final java.util.Set<Identifier> LISTENING = ConcurrentHashMap.newKeySet();
    private static final Map<Integer, Partner> PARTNERS = new HashMap<>();
    /** Наскільки хто розтанцювався: було й стало. */
    private static final Map<Integer, float[]> INTO = new HashMap<>();

    private static BlockPos at;
    private static String id = "";
    private static Identifier sound;
    private static int clock, since;
    private static boolean sneaked;
    private static int inTime;
    private static float lastTap = -9;

    /** Рух на замовлення: котрий, з якого такту й доки. */
    private record Solo(Groove.Song song, int from, int until, float base) {
    }

    private static final Map<Integer, Solo> SOLOS = new HashMap<>();
    private static float list, lastList;

    static void receive(Net.Jig m) {
        SOLOS.put(m.entity(), new Solo(Groove.solo(m.move()), clock, clock + m.ticks(), plays() ? Math.round(beat(0)) : 0));
    }

    private static Solo solo(LivingEntity e) {
        Solo s = SOLOS.get(e instanceof Partner p ? p.whose.getId() : e.getId());
        return s == null || clock >= s.until ? null : s;
    }

    /** Поки танцюєш, цифри обирають рух, а не предмет. */
    static void digits(MinecraftClient mc) {
        if ((Net.flags(mc.player) & ShadowData.DANCE) == 0) return;
        for (int i = 0; i < mc.options.hotbarKeys.length; i++) {
            boolean hit = false;
            while (mc.options.hotbarKeys[i].wasPressed()) hit = true;
            if (hit) ShadowSelfClient.send(Net.JIG + Groove.MEMES[i % Groove.MEMES.length].ordinal());
        }
    }

    /** Чи танцює хтось саме цей рух просто зараз: для перевірки. */
    public static String doing(LivingEntity e) {
        Solo s = solo(e);
        return s != null ? s.song.moves()[0].name() : plays() ? Groove.at(Groove.song(id), beat(0), new float[2]).name() : "";
    }

    public static int moves() {
        return Groove.Move.values().length;
    }

    /** Стрічка з рухами над хотбаром. */
    static void hud(net.minecraft.client.gui.DrawContext ctx, float delta) {
        float a = MathHelper.lerp(delta, lastList, list);
        if (a < 0.03f || MinecraftClient.getInstance().options.hudHidden) return;
        a = Moves.ease(a);
        int size = 42, n = Groove.MEMES.length, veil = (int) (255 * a) << 24;
        float w = n * size + 10, k = Math.min(1, (ctx.getScaledWindowWidth() - 8) / w), x = ctx.getScaledWindowWidth() / 2f - w * k / 2, y = ctx.getScaledWindowHeight() - 88 + 6 * (1 - a);
        MinecraftClient mc = MinecraftClient.getInstance();
        Solo s = mc.player == null ? null : solo(mc.player);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 120);
        ctx.getMatrices().scale(k, k, 1);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, w, 25, clock + delta);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        for (int i = 0; i < n; i++) {
            boolean on = s != null && s.song.moves()[0] == Groove.MEMES[i];
            int cx = 5 + i * size;
            if (on) ctx.fill(cx, 4, cx + size - 2, 21, (int) (190 * a) << 24 | 0x5A34A8);
            Type.HEAD.draw(ctx, String.valueOf(i + 1), cx + 3, 13, 9, veil | 0xFFE9C4);
            String name = net.minecraft.client.resource.language.I18n.translate("jig.shadowself." + Groove.MEMES[i].name().toLowerCase(java.util.Locale.ROOT));
            Type.BODY.centered(ctx, name, cx + size / 2f - 1, 19, Type.BODY.fit(name, 7.6f, size - 3), veil | (on ? 0xFFFFFF : 0xC8B4E8));
        }
        ctx.draw();
        ctx.getMatrices().pop();
    }

    private Disco() {
    }

    static void clear() {
        PARTNERS.clear();
        INTO.clear();
        SOLOS.clear();
        list = lastList = 0;
        id = "";
        at = null;
    }

    static void receive(Net.Song m) {
        if (m.id().isEmpty()) {
            id = "";
            return;
        }
        if (!m.id().equals(id) || !m.at().equals(at)) inTime = 0;
        id = m.id();
        at = m.at();
        sound = m.sound();
        since = clock - m.ticks();
        listen(sound);
    }

    // ---- Слух ----

    /** Послухати платівку на самоті, не чіпаючи гри: весь запис розбирається за пів секунди. */
    static void listen(Identifier what) {
        if (HEARD.containsKey(what) || !LISTENING.add(what)) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        WeightedSoundSet set = mc.getSoundManager().get(what);
        if (set == null) return;
        Identifier file = set.getSound(net.minecraft.util.math.random.Random.create(1)).getLocation();
        Util.getMainWorkerExecutor().execute(() -> {
            try (AudioStream s = new OggAudioStream(mc.getResourceManager().getResourceOrThrow(file).getInputStream())) {
                int wide = s.getFormat().getChannels();
                Tempo t = new Tempo(s.getFormat().getSampleRate());
                while (true) {
                    ByteBuffer b = s.read(1 << 16);
                    if (b == null || b.remaining() < 2 * wide) break;
                    ShortBuffer q = b.order(ByteOrder.nativeOrder()).asShortBuffer();
                    while (q.remaining() >= wide) {
                        float v = 0;
                        for (int i = 0; i < wide; i++) v += q.get();
                        t.feed(v / wide / 32768f);
                    }
                }
                HEARD.put(what, t.finish());
            } catch (Exception | LinkageError ex) { // не почули - танцюємо рівно
                HEARD.put(what, Tempo.steady(105));
                org.slf4j.LoggerFactory.getLogger("shadowself").warn("Cannot hear {}", file, ex);
            }
        });
    }

    /** Скільки долей на хвилину почуто: для перевірки в грі. 0 - ще слухає. */
    public static float bpm(Identifier what) {
        listen(what);
        Tempo.Beats b = HEARD.get(what);
        return b == null ? 0 : b.at.length < 2 ? -b.bpm : b.bpm;
    }

    public static boolean plays() {
        return !id.isEmpty();
    }

    public static float beat(float delta) {
        if (id.isEmpty() || sound == null) return 0;
        Tempo.Beats b = HEARD.get(sound);
        float sec = (clock - since + delta) / 20f;
        return b == null ? sec * 105 / 60 : b.phase(sec);
    }

    private static float loud(float delta) {
        Tempo.Beats b = sound == null ? null : HEARD.get(sound);
        return b == null ? 0.7f : b.loud((clock - since + delta) / 20f);
    }

    /** Чи видно танцюристку гравця: для перевірки. */
    public static float partner(int player) {
        Partner p = PARTNERS.get(player);
        return p == null ? 0 : p.grown;
    }

    public static Vec3d where(int player) {
        Partner p = PARTNERS.get(player);
        return p == null ? null : p.getPos();
    }

    // ---- Хто танцює ----

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        clock++;
        ClientWorld w = mc.world;
        if (w == null || mc.player == null) {
            clear();
            return;
        }
        if (at != null && at.getSquaredDistance(mc.player.getPos()) > 40 * 40) id = "";
        boolean plays = plays();
        lastList = list;
        list = MathHelper.clamp(list + ((Net.flags(mc.player) & ShadowData.DANCE) != 0 ? 0.1f : -0.1f), 0, 1);
        SOLOS.values().removeIf(s -> clock > s.until + 5);
        for (AbstractClientPlayerEntity p : w.getPlayers()) {
            if (!plays && solo(p) == null) continue;
            if (PARTNERS.containsKey(p.getId()) || !welcome(p)) continue;
            Partner n = new Partner(w, p);
            if (n.arrive()) PARTNERS.put(p.getId(), n);
        }
        for (Iterator<Partner> i = PARTNERS.values().iterator(); i.hasNext(); ) if (!i.next().step(plays)) i.remove();
        INTO.values().removeIf(v -> {
            v[0] = v[1];
            v[2]++;
            return v[2] > 40;
        });
        for (var e : w.getEntities()) {
            if (!(e instanceof LivingEntity l) || !(e instanceof ShadowEntity || e instanceof ShadeHound || e instanceof AbstractClientPlayerEntity)) continue;
            boolean dances = (plays && near(l) || solo(l) != null) && (l instanceof AbstractClientPlayerEntity ? (Net.flags(l) & ShadowData.DANCE) != 0 : calm(l));
            float[] v = INTO.get(l.getId());
            if (v == null) {
                if (!dances) continue;
                INTO.put(l.getId(), v = new float[3]);
            }
            v[1] = MathHelper.clamp(v[1] + (dances ? 0.06f : -0.12f), 0, 1);
            v[2] = v[1] > 0 ? 0 : v[2];
        }
        taps(mc.player);
        if (clock % 9 == 0 && (plays && at != null || !SOLOS.isEmpty())) for (Partner p : PARTNERS.values()) if (p.grown > 0.9f && p.getRandom().nextInt(3) == 0) w.addParticle(ParticleTypes.NOTE, p.getX() + (p.getRandom().nextFloat() - 0.5) * 0.8, p.getY() + 2.1, p.getZ() + (p.getRandom().nextFloat() - 0.5) * 0.8, p.getRandom().nextFloat(), 0, 0);
    }

    private static boolean near(LivingEntity e) {
        return at != null && e.squaredDistanceTo(Vec3d.ofCenter(at)) < 17 * 17;
    }

    private static boolean calm(LivingEntity e) {
        double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
        return dx * dx + dz * dz < 0.004 && e.hurtTime == 0 && !e.handSwinging && (!(e instanceof ShadeHound h) || h.tame() && (h.state() == ShadeHound.STAND || h.state() == ShadeHound.SIT || h.state() == ShadeHound.LIE || h.state() == ShadeHound.NAP));
    }

    private static boolean welcome(AbstractClientPlayerEntity p) {
        int f = Net.flags(p);
        return Options.dance() && (near(p) || solo(p) != null) && p.isOnGround() && !p.isSpectator() && !p.isInvisible() && !p.hasVehicle() && !AbyssSea.here((ClientWorld) p.getWorld()) && Net.CLIENT.containsKey(p.getId())
                && (f & (ShadowData.PUDDLE | ShadowData.FORM | ShadowData.SPIRIT | ShadowData.INSIDE | ShadowData.MEDITATE)) == 0;
    }

    /** Присідання в такт: двічі поспіль - і танцюєш сам; далі кожне влучне додає сили. */
    private static void taps(ClientPlayerEntity p) {
        boolean s = p.isSneaking(), tap = s && !sneaked;
        sneaked = s;
        if (!tap || !plays() || !near(p) || !p.isOnGround()) return;
        float b = beat(0), off = Math.abs(b - Math.round(b));
        boolean good = off < 0.24f;
        boolean flows = b - lastTap < 5;
        lastTap = b;
        inTime = good ? flows ? inTime + 1 : 1 : 0;
        if (!good) return;
        p.getWorld().addParticle(ParticleTypes.NOTE, p.getX(), p.getY() + 2.2, p.getZ(), (inTime * 0.13) % 1, 0, 0);
        if ((Net.flags(p) & ShadowData.DANCE) != 0) ClientPlayNetworking.send(new Net.Action(Net.RHYTHM));
        else if (inTime >= 2) {
            ClientPlayNetworking.send(new Net.Action(Net.DANCE));
            p.getWorld().playSound(p, p.getBlockPos(), ModSounds.CHIME, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, 1.4f);
        }
    }

    // ---- Поза ----

    private static float into(LivingEntity e, float delta) {
        if (e instanceof Partner p) return Moves.ease(MathHelper.lerp(delta, p.lastGrown, p.grown));
        float[] v = INTO.get(e.getId());
        return v == null ? 0 : Moves.ease(MathHelper.lerp(delta, v[0], v[1]));
    }

    private static final float[] ROOT = new float[6];

    /** Чи танцює він зараз; якщо так - поза вже танцювальна. */
    static boolean pose(LivingEntity e, float[] p, float delta) {
        if (e instanceof GuestRenderer.Self g) {
            GuestRenderer.pose(g, p, delta);
            return true;
        }
        if (e instanceof Likeness l) {
            Likeness.pose(l, p, delta);
            return true;
        }
        float w = into(e, delta);
        if (w <= 0.001f || id.isEmpty() && solo(e) == null && !(e instanceof Partner)) return e instanceof Partner;
        step(e, p, delta, w);
        return true;
    }

    /** Один кадр танцю: спільний під платівку, а поверх нього рух на замовлення, якщо він є. */
    private static float[] step(LivingEntity e, float[] p, float delta, float w) {
        Solo s = solo(e);
        float own = s == null ? 0 : Moves.ease(MathHelper.clamp(Math.min((clock - s.from + delta) / 7, (s.until - clock - delta) / 7), 0, 1));
        float[] a = p.clone(), r = plays() ? Groove.dance(a, Groove.song(id), beat(delta) + shift(e), loud(delta), w, e.getId() % 7) : new float[6];
        if (own > 0) {
            float[] b = p.clone(), q = Groove.dance(b, s.song, solo(s, delta), loud(delta), w, e.getId() % 7);
            for (int i = 0; i < p.length; i++) a[i] += (b[i] - a[i]) * own;
            for (int i = 0; i < 6; i++) r[i] += (q[i] - r[i]) * own;
        }
        System.arraycopy(a, 0, p, 0, p.length);
        return r;
    }

    /** Доля для руху на замовлення: під музику вона та сама, а без неї тінь лічить сама. */
    private static float solo(Solo s, float delta) {
        return plays() ? Math.max(0, beat(delta) - s.base) : (clock - s.from + delta) * 112 / 1200f;
    }

    /** Поруч танцюють різне: тіні зграї йдуть на фразу чи дві позаду. */
    private static float shift(LivingEntity e) {
        return e instanceof ShadowEntity ? 8 * (e.getId() % 4) : 0;
    }

    static void root(LivingEntity e, MatrixStack m, float delta) {
        float w = into(e, delta);
        if (w <= 0.001f || id.isEmpty() && solo(e) == null) return;
        float[] r = step(e, new float[Moves.SIZE], delta, w);
        m.translate(r[0], r[1], r[2]);
        m.multiply(RotationAxis.POSITIVE_Y.rotation(r[3]));
        if (r[4] != 0) m.multiply(RotationAxis.POSITIVE_X.rotation(r[4]));
        m.multiply(RotationAxis.POSITIVE_Z.rotation(r[5]));
    }

    /** Для чужої шкури: лише підстрибує в такт. */
    static float hop(LivingEntity e, float delta) {
        return id.isEmpty() ? 0 : into(e, delta) * Math.abs(MathHelper.sin(beat(delta) * MathHelper.PI));
    }

    static float[] hound(ShadeHound e, float delta) {
        return new float[]{id.isEmpty() ? 0 : into(e, delta), beat(delta)};
    }

    static void render(WorldRenderContext ctx) {
        if (PARTNERS.isEmpty() || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        for (Partner p : PARTNERS.values()) {
            float k = MathHelper.lerp(delta, p.lastGrown, p.grown);
            if (k <= 0.01f) continue;
            int light = WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(p.getPos().add(0, 1.2, 0)));
            Guise.pour(p, p.getLerpedPos(delta), delta, ctx.matrixStack(), ctx.consumers(), cam, light, p.age + delta, k, 0.8f + 0.6f * loud(delta) * Math.max(0, MathHelper.cos(beat(delta) * MathHelper.TAU)), 0x5A4680, 0xFFE2A8);
            pall(p, k, delta, ctx, cam, light);
        }
    }

    /** Проводи: з калюжі встають іще троє таких самих, і на плечах у них труна. Урочисто й не надто сумно. */
    private static void pall(Partner p, float grown, float delta, WorldRenderContext ctx, Vec3d cam, int light) {
        Solo s = solo(p);
        if (s == null && !plays()) return;
        float[] sure = new float[2];
        Groove.Song song = s == null ? Groove.song(id) : s.song;
        if (Groove.at(song, s == null ? beat(delta) : solo(s, delta), sure) != Groove.Move.PALL) return;
        float k = sure[0] * grown * (s == null ? 1 : MathHelper.clamp((s.until - clock - delta) / 7, 0, 1)), yaw = MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw);
        if (k <= 0.02f) return;
        Vec3d at = p.getLerpedPos(delta), back = Vec3d.fromPolar(0, yaw + 180), side = Vec3d.fromPolar(0, yaw + 90); // ношу тримають на правому плечі
        for (Vec3d o : new Vec3d[]{side.multiply(0.95), back.multiply(1.35), side.multiply(0.95).add(back.multiply(1.35))}) Guise.pour(p, at.add(o), delta, ctx.matrixStack(), ctx.consumers(), cam, light, p.age + delta + 40, k, 0.9f, 0x5A4680, 0xFFE2A8);
        Vec3d mid = at.add(side.multiply(0.47)).add(back.multiply(0.68)).subtract(cam);
        MatrixStack m = ctx.matrixStack();
        m.push();
        m.translate(mid.x, mid.y, mid.z);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        float sway = 0.16f * MathHelper.sin(MathHelper.PI * sure[1]), y = 1.62f * k - Groove.dip(sure[1], song.time()) / 16;
        m.translate(-sway, y, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotation(0.05f * MathHelper.sin(MathHelper.PI * sure[1])));
        m.scale(k, k, k);
        Slabs.draw(m, ctx.consumers(), light, p.age + delta, 0.7f, 0xB58AFF, cam, at.y - 20, b -> {
            b.box(-0.27, 0, -0.92, 0.27, 0.3, 0.92);
            b.box(-0.31, 0.3, -0.97, 0.31, 0.36, 0.97);
            b.box(-0.2, 0.36, -0.8, 0.2, 0.41, 0.8);
            b.both(0.27, 0.12, -0.5, 0.31, 0.16, 0.5);
        });
        Liquid.draw(m, ctx.consumers(), light, p.age + delta, 1.4f, 0xFF9AC8, 1, q -> { // квітка на віку
            for (int i = 0; i < 5; i++) q.drop(0.07f * MathHelper.cos(i * 1.2566f), 0.45f, 0.35f + 0.07f * MathHelper.sin(i * 1.2566f), 0.05f, 0.95f);
            q.drop(0, 0.48f, 0.35f, 0.04f, 0.95f);
        });
        m.pop();
    }

    /** Тінь гравця, що вийшла потанцювати. Живе лише на екрані. */
    static final class Partner extends OtherClientPlayerEntity {
        private final AbstractClientPlayerEntity whose;
        private float grown, lastGrown;
        private boolean leaving;

        Partner(ClientWorld w, AbstractClientPlayerEntity p) {
            super(w, p.getGameProfile());
            whose = p;
            setId(-771_000 - p.getId());
            dataTracker.set(PLAYER_MODEL_PARTS, p.getDataTracker().get(PLAYER_MODEL_PARTS));
            for (EquipmentSlot s : EquipmentSlot.values()) if (s.isArmorSlot()) equipStack(s, p.getEquippedStack(s).copy());
        }

        /** Стає збоку від гравця, ближче до програвача, та не впритул. */
        boolean arrive() {
            Vec3d to = at == null || !plays() ? Vec3d.fromPolar(0, whose.getYaw()) : Vec3d.ofCenter(at).subtract(whose.getPos()).multiply(1, 0, 1);
            float base = to.length() < 0.5 ? whose.getYaw() : (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            for (float side : new float[]{55, -55, 90, -90, 20, 135, -135, 180}) {
                Vec3d s = floor(whose.getPos().add(Vec3d.fromPolar(0, base + side).multiply(2.4)));
                if (s == null || at != null && s.squaredDistanceTo(Vec3d.ofBottomCenter(at)) < 1.6 * 1.6) continue;
                setPosition(s);
                bodyYaw = headYaw = facing();
                setYaw(bodyYaw);
                resetPosition();
                prevBodyYaw = prevHeadYaw = prevYaw = bodyYaw;
                getWorld().playSoundFromEntity(MinecraftClient.getInstance().player, this, ModSounds.FLOW_OUT, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, 1);
                return true;
            }
            return false;
        }

        private float facing() {
            return (float) Math.toDegrees(Math.atan2(-(whose.getX() - getX()), whose.getZ() - getZ()));
        }

        private Vec3d floor(Vec3d p) {
            BlockHitResult h = getWorld().raycast(new RaycastContext(p.add(0, 1.3, 0), p.add(0, -2.2, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, whose));
            if (h.getType() == HitResult.Type.MISS || h.isInsideBlock()) return null;
            return getWorld().isSpaceEmpty(whose, getDimensions(net.minecraft.entity.EntityPose.STANDING).getBoxAt(h.getPos().add(0, 0.02, 0)).expand(0.25, 0, 0.25)) ? h.getPos() : null;
        }

        boolean step(boolean plays) {
            resetPosition();
            prevBodyYaw = bodyYaw;
            prevHeadYaw = headYaw;
            prevYaw = getYaw();
            lastGrown = grown;
            age++;
            leaving |= !plays && solo(whose) == null || whose.isRemoved() || !welcome(whose) && whose.isOnGround() || squaredDistanceTo(whose) > 6.5 * 6.5 || getWorld() != MinecraftClient.getInstance().world;
            grown = MathHelper.clamp(grown + (leaving ? -0.08f : 0.05f), 0, 1);
            bodyYaw += MathHelper.clamp(MathHelper.wrapDegrees(facing() - bodyYaw) * 0.08f, -4, 4);
            headYaw = bodyYaw;
            setYaw(bodyYaw);
            if (grown > 0 && grown < 1) for (int i = 0; i < 2; i++) getWorld().addParticle(ModParticles.RISE, getX() + (random.nextFloat() - 0.5) * 0.7, getY() + random.nextFloat() * 1.8 * grown, getZ() + (random.nextFloat() - 0.5) * 0.7, 0, 0.03, 0);
            return !leaving || grown > 0;
        }

        /** Імені над нею немає: воно ж твоє. */
        @Override
        public boolean hasPassengers() {
            return true;
        }
    }
}
