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

    private Disco() {
    }

    static void clear() {
        PARTNERS.clear();
        INTO.clear();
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
        if (plays) for (AbstractClientPlayerEntity p : w.getPlayers()) {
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
            boolean dances = plays && near(l) && (l instanceof AbstractClientPlayerEntity ? (Net.flags(l) & ShadowData.DANCE) != 0 : calm(l));
            float[] v = INTO.get(l.getId());
            if (v == null) {
                if (!dances) continue;
                INTO.put(l.getId(), v = new float[3]);
            }
            v[1] = MathHelper.clamp(v[1] + (dances ? 0.06f : -0.12f), 0, 1);
            v[2] = v[1] > 0 ? 0 : v[2];
        }
        taps(mc.player);
        if (plays && clock % 9 == 0 && at != null) for (Partner p : PARTNERS.values()) if (p.grown > 0.9f && p.getRandom().nextInt(3) == 0) w.addParticle(ParticleTypes.NOTE, p.getX() + (p.getRandom().nextFloat() - 0.5) * 0.8, p.getY() + 2.1, p.getZ() + (p.getRandom().nextFloat() - 0.5) * 0.8, p.getRandom().nextFloat(), 0, 0);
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
        return Options.dance() && near(p) && p.isOnGround() && !p.isSpectator() && !p.isInvisible() && !p.hasVehicle() && !AbyssSea.here((ClientWorld) p.getWorld()) && Net.CLIENT.containsKey(p.getId())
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
        float w = into(e, delta);
        if (w <= 0.001f || id.isEmpty() && !(e instanceof Partner)) return e instanceof Partner;
        float b = beat(delta) + shift(e);
        Groove.dance(p, Groove.song(id), b, loud(delta), w, e.getId() % 7);
        return true;
    }

    /** Поруч танцюють різне: тіні зграї йдуть на фразу чи дві позаду. */
    private static float shift(LivingEntity e) {
        return e instanceof ShadowEntity ? 8 * (e.getId() % 4) : 0;
    }

    static void root(LivingEntity e, MatrixStack m, float delta) {
        float w = into(e, delta);
        if (w <= 0.001f || id.isEmpty()) return;
        float[] r = Groove.dance(new float[Moves.SIZE], Groove.song(id), beat(delta) + shift(e), loud(delta), w, e.getId() % 7);
        m.translate(r[0], r[1], r[2]);
        m.multiply(RotationAxis.POSITIVE_Y.rotation(r[3]));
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
        }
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
            Vec3d to = Vec3d.ofCenter(at).subtract(whose.getPos()).multiply(1, 0, 1);
            float base = to.length() < 0.5 ? whose.getYaw() : (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            for (float side : new float[]{55, -55, 90, -90, 20, 135, -135, 180}) {
                Vec3d s = floor(whose.getPos().add(Vec3d.fromPolar(0, base + side).multiply(2.4)));
                if (s == null || s.squaredDistanceTo(Vec3d.ofBottomCenter(at)) < 1.6 * 1.6) continue;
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
            leaving |= !plays || whose.isRemoved() || !welcome(whose) && whose.isOnGround() || squaredDistanceTo(whose) > 6.5 * 6.5 || getWorld() != MinecraftClient.getInstance().world;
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
