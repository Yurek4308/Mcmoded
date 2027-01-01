package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Назирець. Іде точно твоїм слідом, крок у крок, і рухається лише тоді, коли на нього не дивляться. Він пам'ятає, слухає й говорить.
 * Ступати вміє тільки у твої сліди, і на цьому його можна спіймати: пройди коло, замкни його, і йому нікуди буде поставити ногу.
 */
public class Stalker extends HostileEntity {
    public static final int WATCHES = 0, CAUGHT = 1, COVERS = 2;
    private static final TrackedData<org.joml.Vector3f> TILT = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.INTEGER), POSTURE = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.INTEGER),
            TARGET = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.INTEGER);
    /** Посмішка, відкритий рот і нахил голови. */
    private static final TrackedData<Float> SMILE = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.FLOAT), GAPE = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.FLOAT), ROLL = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.FLOAT);
    /** Чи носить обличчя того, за ким ходить; чи визирнув. */
    private static final TrackedData<Boolean> WEARS = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.BOOLEAN), OUT = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.BOOLEAN), LURKS = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Куди верх опори, за яку тримається, і в який бік визирає. */
    private static final TrackedData<Direction> NORMAL = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.FACING), TOWARD = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.FACING);
    /** Женеться: тоді рука вже не проходить крізь нього. */
    private static final TrackedData<Boolean> RAGES = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Скільки тіків летітиме: екран має знати, де в стрибку він зараз. */
    private static final TrackedData<Integer> AIR = DataTracker.registerData(Stalker.class, TrackedDataHandlerRegistry.INTEGER);
    /** На повен зріст, пригнувшись, рачки, навпочіпки, визирає лежачи, визирає стоячи, летить, стиснувся перед стрибком. Ті самі номери, що й у ході на екрані. */
    public static final int WALK = 0, STOOP = 1, CRAWL = 2, SIT = 3, PEEK = 4, LEAN = 5, LEAP = 6, COIL = 7;
    /** Прискорення падіння. */
    private static final double FALL = 0.1;

    /** Що він про тебе пам'ятає: скільки ночей ходив, скільки разів спіймав, яке коло вже знає, коли приходив востаннє. */
    public record Known(int nights, int caught, int beaten, int circle, long last) {
        static final Codec<Known> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("nights").forGetter(Known::nights), Codec.INT.fieldOf("caught").forGetter(Known::caught), Codec.INT.fieldOf("beaten").forGetter(Known::beaten),
                Codec.INT.fieldOf("circle").forGetter(Known::circle), Codec.LONG.fieldOf("last").forGetter(Known::last)).apply(i, Known::new));
    }

    /** Одне полювання. */
    private static final class Hunt {
        ServerPlayerEntity p;
        final List<Vec3d> trail = new ArrayList<>();
        final Map<String, Integer> said = new HashMap<>();
        /** Де він на сліді: номер відбитка, дробовий. */
        double at;
        Stalker s;
        /** Спершу дивиться, тоді чути зайві кроки, тоді йде слідом. */
        int phase = WATCH, watched, spotted, gazed;
        /** Наскільки ним захоплений: на одиниці починає полювати. */
        float obsession;
        boolean charged;
        int t, omens, walked, still, seen, unseen, looks, caught, talk = 200, bored = 60, lamps, knock, slips, away, cover = -1, blink, waits, trap, near;
        boolean over, early;
        /** Злість: на одиниці падає на чотири й женеться. */
        float wrath;
        /** Скільки ще гнатиметься, скільки ще падає на руки, скільки разів укусив, скільки спроб не знайшов дороги. */
        int rage, drop, bites, lost, slams, hidden, spoke, door;
        /** Скільки ще стрибків поспіль після промаху; скільки вже тягне самого гравця. */
        int again, snatch;
        /** Кого жене замість тебе; чи вже в зубах; чи вже хтось був цієї ночі. */
        LivingEntity quarry;
        boolean carries, fed, last;
        /** Скільки болю дістав за цю гонитву й куди біжить той, за ким женеться. */
        float pain;
        Vec3d drift = Vec3d.ZERO;
        Vec3d lastAt;
        List<Vec3d> loop = List.of();
    }

    private static final int WATCH = 0, STEPS = 1, FOLLOW = 2;
    /** Відстань між сусідніми відбитками. */
    static final double STEP = 0.6;
    /** Найменше коло, у яке він ще ступить уперше. */
    public static final int CIRCLE = 9;
    private static final int HUE = 0xD8C7B0, LIFE = 20 * 60 * 6, HELD = 320;

    /** Зайвий крок: хто тебе ловить, піде за твоїми кроками туди, де тебе вже нема. */
    public static final Item EXTRA = Curios.item("extra_step", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 20 * 45, (p, s) -> {
        Curios.hide(p, 20 * 6);
        Vec3d at = p.getPos();
        ServerWorld w = p.getServerWorld();
        List<MobEntity> all = w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(28, 10, 28), m -> m.isAlive() && m.getTarget() == p && m.getMaxHealth() < 100);
        BlockSoundGroup g = w.getBlockState(p.getBlockPos().down()).getSoundGroup();
        Vec3d way = Vec3d.fromPolar(0, p.getYaw() + 180);
        ShadowTasks.run(t -> {
            Vec3d here = at.add(way.multiply(t * 0.09));
            if (t % 7 == 0) {
                w.playSound(null, here.x, here.y, here.z, g.getStepSound(), SoundCategory.PLAYERS, 0.9f, 0.85f);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PRINT, here, p.getYaw() + 180, t % 14 == 0 ? 1 : -1, 120));
                for (MobEntity m : all) if (m.isAlive()) {
                    m.setTarget(null);
                    Echoes.walk(m, here, 0.8);
                }
            }
            return t < 120;
        });
        ShadowLogic.say(p, all.isEmpty() ? "extra_none" : "extra_some", all.size());
        return true;
    });

    private static AttachmentType<Known> known;
    private static AttachmentType<List<String>> words;
    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();

    private Hunt hunt;
    private int bite, charge;
    private Vec3d goal;

    public Stalker(EntityType<? extends Stalker> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 60;
        ignoreCameraFrustum = true;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 90)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.2);
    }

    static void init() {
        known = AttachmentRegistry.create(ShadowSelf.id("stalker"), b -> b.persistent(Known.CODEC).copyOnDeath());
        words = AttachmentRegistry.create(ShadowSelf.id("stalker_words"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> hears(sender, message.getSignedContent()));
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            for (Iterator<Hunt> i = HUNTS.values().iterator(); i.hasNext(); ) {
                Hunt h = i.next();
                if (!h.over && step(h)) continue;
                i.remove();
                if (h.s != null && !h.s.isRemoved() && h.s.isAlive()) h.s.vanish();
            }
            if (!SWITCH.isEmpty()) switches();
        });
    }

    static void clear() {
        HUNTS.clear();
        SWITCH.clear();
    }

    /** Усе, що сказано вголос, він колись поверне. */
    static void hears(ServerPlayerEntity p, String text) {
        String t = text.strip();
        if (t.length() < 3 || t.length() > 60 || t.startsWith("/")) return;
        List<String> all = new ArrayList<>(p.getAttachedOrElse(words, List.of()));
        all.remove(t);
        all.add(t);
        while (all.size() > 8) all.remove(0);
        p.setAttached(words, List.copyOf(all));
    }

    static Known known(ServerPlayerEntity p) {
        return p.getAttachedOrElse(known, new Known(0, 0, 0, CIRCLE, -9));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, WATCHES);
        b.add(POSTURE, WALK);
        b.add(TARGET, 0);
        b.add(WINDUP, 0);
        b.add(SMILE, 0f);
        b.add(GAPE, 0f);
        b.add(ROLL, 0f);
        b.add(WEARS, false);
        b.add(OUT, false);
        b.add(RAGES, false);
        b.add(AIR, 0);
        b.add(LURKS, false);
        b.add(NORMAL, Direction.UP);
        b.add(TILT, new org.joml.Vector3f());
        b.add(TOWARD, Direction.NORTH);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    /** Куди верх просто зараз, на повороті між двома поверхнями; нуль - як каже {@link #normal}. */
    public org.joml.Vector3f tilt() {
        return dataTracker.get(TILT);
    }

    public boolean rages() {
        return dataTracker.get(RAGES);
    }

    /** Скільки тіків триває стрибок. */
    public int air() {
        return dataTracker.get(AIR);
    }

    public int posture() {
        return dataTracker.get(POSTURE);
    }

    public float gape() {
        return dataTracker.get(GAPE);
    }

    public float roll() {
        return dataTracker.get(ROLL);
    }

    public boolean out() {
        return dataTracker.get(OUT);
    }

    public Direction normal() {
        return dataTracker.get(NORMAL);
    }

    public Direction toward() {
        return dataTracker.get(TOWARD);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public float smile() {
        return dataTracker.get(SMILE);
    }

    /** Ще лише спостерігає з укриття, а не йде слідом. */
    public boolean hides() {
        return dataTracker.get(LURKS);
    }

    public boolean wears() {
        return dataTracker.get(WEARS);
    }

    /** На кого дивиться. */
    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int posture, int left, int air, Entity at) {
        dataTracker.set(STATE, WATCHES);
        dataTracker.set(AIR, air);
        dataTracker.set(POSTURE, posture);
        dataTracker.set(WINDUP, left);
        dataTracker.set(TARGET, at == null ? 0 : at.getId());
        dataTracker.set(SMILE, 1f);
        dataTracker.set(GAPE, left > 0 ? 1f : 0.3f);
        dataTracker.set(OUT, true);
    }

    public LivingEntity prey() {
        return getWorld().getEntityById(dataTracker.get(TARGET)) instanceof LivingEntity p ? p : null;
    }

    // ---- Коли приходить ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h != null) {
            record(h);
            return;
        }
        if (p.age % 100 != 83 || Wonder.off || d.level < 8 || !fits(p, d) || !Wonder.may(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        Known k = known(p);
        if (k.last + (k.beaten > 0 ? 7 : 4) > day || p.getRandom().nextInt(12) != 0) return;
        boolean sky = w.isSkyVisible(p.getBlockPos().up());
        if (!Nerve.bold(p, 64) || Nerve.of(p) < 100 && k.last + 9 > day) return;
        if (w.getRegistryKey() != World.OVERWORLD || (sky ? !w.isNight() : w.getLightLevel(p.getBlockPos()) > 8 && !w.isNight())) return;
        for (ServerPlayerEntity o : w.getPlayers()) if (o != p && HUNTS.containsKey(o.getUuid()) && o.squaredDistanceTo(p) < 90 * 90) return; // один на всіх: кого обрати, він вирішить дорогою
        begin(p);
    }

    /** Гравець сказав, що не хоче: іде негайно. */
    static void calm(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h != null) h.over = true;
    }

    private static boolean fits(ServerPlayerEntity p, ShadowData d) {
        return !p.isCreative() && !p.isSpectator() && p.isAlive() && !p.hasVehicle() && !p.isSleeping() && !d.has(ShadowData.LENT | ShadowData.SPIRIT) && !d.has(ShadowData.INSIDE) && !d.fighting() && !d.dueling() && !Abyss.within(p);
    }

    public static void begin(ServerPlayerEntity p) {
        Hunt h = new Hunt();
        h.p = p;
        h.lastAt = p.getPos();
        HUNTS.put(p.getUuid(), h);
        Known k = known(p);
        h.obsession = Math.min(0.55f, 0.2f * k.nights);
        p.setAttached(known, new Known(k.nights + 1, k.caught, k.beaten, k.circle, p.getServer().getOverworld().getTimeOfDay() / 24000));
    }

    // ---- Спостерігає ----

    /** Сховок: де тримається, як, у який бік визирає. */
    private record Perch(BlockPos at, Direction normal, int posture, Direction toward, boolean hides, double score) {
    }

    private Perch perch, wish;
    private List<Vec3d> way = List.of();
    private List<Direction> grips = List.of();
    private double along;
    private int dwell, tries, seenFor, hush, settle, other, crouch, flight, flightAll;
    /** З якої клітинки дороги відштовхнеться з розбігу; -1 - стрибати не збирається. */
    private int takeoff = -1;
    private Vec3d leapFrom, leapTo;
    private Direction leapUp = Direction.UP;
    private int leapAt, tried = -1, flinch, tired;
    private double leapHigh;
    /** Стрибає не на камінь, а на когось. */
    private boolean pounce;

    private static final int DWELL = 230;

    /** Поки що лише дивиться: з-за рогу, зі стелі, з даху, у вікно. Кожен його крок - із одного сховку в інший. */
    private static boolean watches(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        if (h.s != null && (h.s.isRemoved() || !h.s.isAlive())) return false;
        if (h.t > 20 * 60 * 14 || h.t % 40 == 0 && w.isDay() && w.isSkyVisible(p.getBlockPos().up())) return false;
        h.obsession += 1f / (20 * 170);
        if (h.t % 100 == 0) curious(h, w);
        if (h.s == null) {
            h.s = spawn(h, w);
            h.s.setPosition(p.getPos().add(0, -300, 0)); // ще ніде
        }
        Stalker s = h.s;
        if (!s.isRemoved() && s.age == 0 && s.perch == null) {
            Perch f = s.search(h, w, 14, 26);
            if (f == null) return true;
            s.perch = f;
            s.setPosition(f.at.getX() + 0.5, f.at.getY(), f.at.getZ() + 0.5);
            s.settles(f, w);
            w.spawnEntity(s);
            return true;
        }
        if (Nerve.of(p) < 100 && h.t > 20 * 60 * 5) return false; // м'який рівень: подивився здалеку й пішов
        if (h.obsession >= 1 && !s.exposed(w) && s.flight == 0 && Nerve.of(p) == 100) { // досить дивитися
            s.discard();
            h.s = null;
            h.phase = STEPS;
            h.t = 0;
            h.walked = 0;
            return true;
        }
        s.lurks(h, w);
        return true;
    }

    /** Хто цікавіший: самотній, у темряві, поранений, той, хто помітив. А до того самого звикає. */
    private static void curious(Hunt h, ServerWorld w) {
        ServerPlayerEntity best = h.p;
        double top = lure(h.p, w) + 0.35 - Math.min(0.6, h.watched / 2400.0);
        h.watched += 100;
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o == h.p || HUNTS.containsKey(o.getUuid()) || o.squaredDistanceTo(h.p) > 72 * 72 || !fits(o, ShadowData.get(o)) || ShadowData.get(o).level < 5) continue;
            double k = lure(o, w);
            if (k > top) {
                top = k;
                best = o;
            }
        }
        if (best == h.p) return;
        ServerPlayerEntity was = h.p;
        if (h.s != null) h.s.whisper(was, "other", best.getName());
        SWITCH.put(was.getUuid(), best);
        h.watched = 0;
    }

    private static final Map<UUID, ServerPlayerEntity> SWITCH = new HashMap<>();

    /** Перейти на іншого: вся памʼять цього полювання йде з ним. */
    private static void switches() {
        SWITCH.forEach((was, now) -> {
            Hunt h = HUNTS.remove(was);
            if (h == null || HUNTS.containsKey(now.getUuid())) return;
            h.p = now;
            h.trail.clear();
            h.lastAt = now.getPos();
            h.spotted = 0;
            h.obsession *= 0.6f;
            if (h.s != null) {
                h.s.dataTracker.set(TARGET, now.getId());
                h.s.leaves();
            }
            HUNTS.put(now.getUuid(), h);
        });
        SWITCH.clear();
    }

    private static double lure(ServerPlayerEntity p, ServerWorld w) {
        double k = 0.2 * p.getRandom().nextDouble();
        boolean alone = true;
        for (ServerPlayerEntity o : w.getPlayers()) alone &= o == p || o.squaredDistanceTo(p) > 14 * 14;
        if (alone) k += 0.35;
        if (w.getLightLevel(p.getBlockPos()) < 6) k += 0.2;
        k += 0.35 * (1 - p.getHealth() / p.getMaxHealth());
        if (p.isSprinting()) k += 0.1;
        return k;
    }

    private void whisper(ServerPlayerEntity p, String key, Object... args) {
        ShadowLogic.speak(p, "stalker." + key, HUE, args);
        p.playSoundToPlayer(ModSounds.WHISPER, SoundCategory.HOSTILE, 1, 0.62f);
    }

    /** Чи бачить його зараз хоч хтось. */
    private boolean exposed(ServerWorld w) {
        for (ServerPlayerEntity o : w.getPlayers()) if (!o.isSpectator() && o.squaredDistanceTo(this) < 64 * 64 && sees(o, getPos(), tall())) return true;
        return false;
    }

    private double tall() {
        return switch (posture()) {
            case WALK, LEAN -> 2.8;
            case STOOP -> 1.9;
            case SIT -> 1.6;
            default -> 0.9;
        };
    }

    private static boolean clear(ServerPlayerEntity p, double x, double y, double z) {
        return p.getWorld().raycast(new RaycastContext(p.getEyePos(), new Vec3d(x, y, z), RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** Кілька спроб за тік, а найкраще знайдене памʼятає, доки не досить. */
    private Perch search(Hunt h, ServerWorld w, double min, double max) {
        ServerPlayerEntity p = h.p;
        for (int n = 0; n < 14; n++) {
            double a = random.nextDouble() * MathHelper.TAU, r = min + random.nextDouble() * (max - min);
            BlockPos b = BlockPos.ofFloored(p.getX() + Math.cos(a) * r, p.getY() - 2 + random.nextInt(11), p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(b)) continue;
            for (int i = 0; i < 7 && !(Climb.open(w, b) && Climb.grips(w, b)); i++) b = b.down();
            if (!Climb.open(w, b) || random.nextInt(3) == 0 && !Climb.solid(w, b.up())) {
                BlockPos u = b; // або навпаки, шукає стелю
                for (int i = 0; i < 6 && !(Climb.open(w, u) && Climb.solid(w, u.up())); i++) u = u.up();
                if (Climb.open(w, u) && Climb.solid(w, u.up())) b = u;
            }
            if (!Climb.open(w, b)) continue;
            Direction hold = Climb.hold(w, b, null);
            if (hold == null) continue;
            if (hold == Direction.UP && Climb.solid(w, b.up()) == false && Climb.room(w, b) < 2 && !Climb.solid(w, b.down())) continue;
            Perch f = judge(h, w, b.toImmutable(), hold, min, max);
            if (f != null && (wish == null || f.score > wish.score)) wish = f;
        }
        if (++tries < 10 || wish == null) {
            if (tries > 160) tries = 0;
            return null;
        }
        Perch f = wish;
        wish = null;
        tries = 0;
        return f;
    }

    private Perch judge(Hunt h, ServerWorld w, BlockPos b, Direction hold, double min, double max) {
        ServerPlayerEntity p = h.p;
        double x = b.getX() + 0.5, y = b.getY() + 0.5, z = b.getZ() + 0.5, far = Math.sqrt(p.squaredDistanceTo(x, y, z));
        if (far < min - 2 || far > max + 4) return null;
        double dark = 0.06 * (15 - w.getLightLevel(b)), base = dark + random.nextDouble() * 0.9 - 0.12 * Math.abs(far - MathHelper.lerp(h.obsession, 19, 9));
        boolean plain = clear(p, x, y, z);
        if (!plain) {
            // Тіло сховане, а сусідня клітинка вже на видноті: звідти й визиратиме
            for (Direction d : Direction.values()) {
                if (d == hold || d == hold.getOpposite()) continue;
                BlockPos n = b.offset(d);
                if (!Climb.open(w, n)) continue;
                int room = hold == Direction.UP && d.getAxis() != Direction.Axis.Y ? Math.min(Climb.room(w, b), Climb.room(w, n)) : 0;
                if (room > 2 && random.nextInt(3) != 0 && !clear(p, x, y + 1.6, z) && clear(p, n.getX() + 0.5, y + 1.9, n.getZ() + 0.5)) return new Perch(b, hold, LEAN, d, true, base + 3.4 - same(LEAN));
                if (clear(p, n.getX() + 0.5, n.getY() + 0.5, n.getZ() + 0.5)) return new Perch(b, hold, PEEK, d, true, base + (hold == Direction.UP ? y > p.getY() + 2.5 ? 3.6 : 2.9 : 3.5) - same(PEEK));
            }
            return null;
        }
        Vec3d to = new Vec3d(x, y, z).subtract(p.getEyePos()).normalize();
        boolean ahead = to.dotProduct(p.getRotationVec(1)) > 0.5;
        if (hold == Direction.DOWN && y > p.getEyeY() + 1.2 && w.getLightLevel(net.minecraft.world.LightType.BLOCK, b) < 7) return new Perch(b, hold, CRAWL, Direction.NORTH, false, base + (ahead ? 1.4 : 3.6) - same(CRAWL));
        if (hold == Direction.UP && y > p.getY() + 3 && Climb.room(w, b) > 1) for (Direction d : Direction.Type.HORIZONTAL) if (Climb.open(w, b.offset(d)) && Climb.open(w, b.offset(d).down())) return new Perch(b, hold, SIT, d, false, base + (ahead ? 1.8 : 3.5) - same(SIT));
        if (hold == Direction.UP && far > 20 && w.getLightLevel(b) < 5 && Climb.room(w, b) > 2) return new Perch(b, hold, WALK, Direction.NORTH, false, base + (ahead ? 0.8 : 2.2) - same(WALK));
        return null;
    }

    private double same(int posture) {
        return perch != null && perch.posture == posture ? 1.1 : 0;
    }

    private void settles(Perch f, ServerWorld w) {
        dataTracker.set(NORMAL, f.normal);
        dataTracker.set(POSTURE, f.posture);
        dataTracker.set(TOWARD, f.toward);
        dataTracker.set(OUT, false);
        dataTracker.set(GAPE, 0f);
        dataTracker.set(ROLL, random.nextInt(3) == 0 ? (random.nextFloat() - 0.5f) * 1.6f : 0);
        dwell = DWELL + random.nextInt(200);
        settle = 16;
        seenFor = 0;
        hush = 0;
    }

    /** Кинути цей сховок: поки шукає новий, ховається. */
    private void leaves() {
        perch = null;
        wish = null;
        tries = 0;
        dataTracker.set(OUT, false);
    }

    private void lurks(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        setVelocity(Vec3d.ZERO);
        fallDistance = 0;
        if (flight > 0) {
            fly(w);
            return;
        }
        if (way.isEmpty() && tilt().lengthSquared() > 0) dataTracker.set(TILT, new org.joml.Vector3f());
        if (!way.isEmpty()) {
            walks(h, w);
            return;
        }
        double far = distanceTo(p);
        if (perch == null) {
            Perch f = search(h, w, MathHelper.lerp(h.obsession, 12, 6), MathHelper.lerp(h.obsession, 28, 16));
            if (f != null) goes(h, w, f);
            return;
        }
        if (settle > 0) settle--;
        if (age % 20 == 0 && (!Climb.open(w, perch.at) || Climb.hold(w, perch.at, perch.normal) == null)) {
            leaves();
            return;
        }
        // Іноді його цікавить не сам гравець, а хтось біля нього
        if (other > 0 && --other == 0) dataTracker.set(TARGET, p.getId());
        if (other == 0 && age % 80 == 0 && random.nextInt(6) == 0) for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(9, 4, 9), e -> e instanceof net.minecraft.entity.passive.VillagerEntity || e instanceof Tameable t && p.getUuid().equals(t.getOwnerUuid()))) {
            dataTracker.set(TARGET, e.getId());
            other = 70 + random.nextInt(60);
            break;
        }
        Vec3d head = headAt();
        Vec3d to = head.subtract(p.getEyePos());
        double dist = to.length();
        boolean look = dist < 60 && to.normalize().dotProduct(p.getRotationVec(1)) > (dist < 10 ? 0.9 : 0.965), seen = look && (out() || !perch.hides) && clear(p, head.x, head.y, head.z);
        if (seen) {
            if (seenFor++ == 0) {
                h.gazed++;
                if (h.gazed == 1) {
                    Lore.open(p, Lore.Page.STALKER);
                    Path.done(p, Path.STALKER);
                }
            }
            dataTracker.set(TARGET, p.getId());
            other = 0;
            hush = 0;
        }
        // Помітили. Дає роздивитися, чи не здалося, і поволі ховається
        int enough = h.gazed < 3 ? 30 : 14;
        if (seenFor > enough || far < 4.6) {
            h.spotted++;
            h.obsession += 0.05f;
            seenFor = 0;
            if (h.spotted == 1) p.playSoundToPlayer(SoundEvents.AMBIENT_CAVE.value(), SoundCategory.HOSTILE, 0.9f, 0.55f);
            if (h.spotted == 2) Lore.say(p, Lore.Line.STALKER);
            dataTracker.set(OUT, false);
            if (perch.hides && far > 4.6) {
                hush = 1;
                dwell = 24;
            } else flees(h, w);
            return;
        }
        if (hush == 0 && settle == 0 && !out()) dataTracker.set(OUT, true);
        dataTracker.set(SMILE, MathHelper.clamp(h.obsession * 0.8f + (seen ? 0.25f : 0), 0, 1));
        if (--dwell > 0) return;
        if (!exposed(w) || hush > 0) { // пересідає ближче, доки не дивляться
            leaves();
        } else dwell = 40;
    }

    /** Де зараз його голова. */
    private Vec3d headAt() {
        Vec3d c = getPos().add(0, 0.5, 0);
        Vec3d n = Vec3d.of(normal().getVector()), t = Vec3d.of(toward().getVector());
        return switch (posture()) {
            case PEEK -> c.add(t.multiply(1.15)).add(n.multiply(0.25));
            case LEAN -> c.add(0, 1.9, 0).add(t.multiply(0.85));
            case WALK -> c.add(0, 2.1, 0);
            case STOOP -> c.add(0, 1.3, 0);
            case SIT -> c.add(0, 0.9, 0);
            default -> c.add(n.multiply(0.2));
        };
    }

    /** Помітили там, де сховатися ніяк: зривається з місця просто на очах. */
    private void flees(Hunt h, ServerWorld w) {
        playSound(SoundEvents.ENTITY_FOX_SCREECH, 0.7f, 0.5f);
        leaves();
        for (int i = 0; i < 26 && perch == null; i++) {
            Perch f = search(h, w, 8, 26);
            if (f != null && f.hides) {
                goes(h, w, f);
                hurry = true;
            }
        }
    }

    private boolean hurry;

    private void goes(Hunt h, ServerWorld w, Perch f) {
        ServerPlayerEntity p = h.p;
        hurry = false;
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1);
        Map<BlockPos, Double> known = new HashMap<>();
        List<BlockPos> path = Climb.path(w, getBlockPos(), f.at, 1500, b -> known.computeIfAbsent(b, k -> {
            Vec3d to = Vec3d.ofCenter(k).subtract(eye);
            double far = to.length(), cost = far < 5 ? 9 : 0;
            if (far < 48 && to.dotProduct(look) > far * 0.35 && clear(p, k.getX() + 0.5, k.getY() + 0.5, k.getZ() + 0.5)) cost += 7; // де видно, там не ходить
            return cost;
        }), null, false);
        perch = f;
        if (path == null || path.size() > 90) {
            if (!exposed(w) && !clear(p, f.at.getX() + 0.5, f.at.getY() + 0.5, f.at.getZ() + 0.5)) { // іншої дороги нема: просто вже там
                setPosition(f.at.getX() + 0.5, f.at.getY(), f.at.getZ() + 0.5);
                settles(f, w);
            } else perch = null;
            return;
        }
        path = Climb.stairs(w, path);
        List<Vec3d> all = new ArrayList<>();
        List<Direction> up = new ArrayList<>();
        Direction was = normal();
        for (BlockPos b : path) {
            all.add(new Vec3d(b.getX() + 0.5, b.getY(), b.getZ() + 0.5));
            Direction hold = Climb.hold(w, b, was);
            if (hold != null) was = hold;
            up.add(hold);
        }
        Climb.Way straight = Climb.straight(w, all, up, b -> known.getOrDefault(b, 0.0));
        way = straight.at();
        grips = straight.hold();
        along = 0;
        dataTracker.set(OUT, false);
    }

    /** Іде прокладеною дорогою. Повільно й на повен зріст, коли певен, що не бачать; рачки, коли поруч; щодуху, коли помітили. */
    private void walks(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        int i = (int) along, end = way.size() - 1;
        if (i >= end) {
            Vec3d at = way.get(end);
            setPosition(at.x, at.y, at.z);
            way = List.of();
            if (perch != null) settles(perch, w);
            return;
        }
        if (crouch > 0) {
            if (--crouch == 0) {
                launch(0.13);
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 0.7f, 0.6f);
            }
            return;
        }
        boolean seen = exposed(w);
        double far = distanceTo(p);
        if (seen) hurry = true;
        double speed = hurry ? 0.38 : far < 13 ? 0.1 : 0.13;
        Direction hold = grips.get(i), next = grips.get(i + 1);
        // Нема за що взятися далі або можна зрізати: стрибок
        int jump = -1;
        if (next == null) {
            jump = i + 1;
            while (jump < end && grips.get(jump) == null) jump++;
            if (grips.get(jump) == null) {
                leaves();
                way = List.of();
                return;
            }
        } else if ((hurry ? random.nextInt(9) == 0 : hold == Direction.UP) && along - i < speed && end - i > 4) {
            for (int j = Math.min(end, i + 9); j > i + 3; j--) if (grips.get(j) != null && way.get(j).distanceTo(way.get(i)) > 2.6 && way.get(j).distanceTo(way.get(i)) < 7.5 && (hurry || grips.get(j) == Direction.UP && round(i, j) > 1.45) && gap(w, way.get(i), way.get(j))) {
                jump = j;
                break;
            }
        }
        if (jump > 0) {
            leapFrom = getPos();
            leapTo = way.get(jump);
            leapUp = grips.get(jump);
            leapAt = jump;
            crouch = hurry ? 4 : 9; // присів і націлився
            dataTracker.set(POSTURE, COIL);
            face(leapTo);
            return;
        }
        if (hold != null) dataTracker.set(NORMAL, hold);
        Vec3d a = way.get(i), b = way.get(i + 1);
        boolean step = hold == Direction.UP && Math.abs(a.y - b.y) > 0.5;
        along += (step && speed < 0.2 ? speed * 0.6 : speed) / Math.max(0.5, a.distanceTo(b));
        int j = Math.min((int) along, end - 1);
        // Кути дороги заокруглено, і тіло перехиляється зі стіни на стелю поступово, а не клацає
        Vec3d at = Climb.point(way, Math.min(along, end)), dir = Climb.point(way, Math.min(along + 0.35, end)).subtract(at);
        setPosition(at.x, at.y, at.z);
        dataTracker.set(TILT, Climb.tilt(way, grips, Math.min(along, end)).toVector3f());
        if (dir.horizontalLengthSquared() > 1e-4) face((float) Math.toDegrees(MathHelper.atan2(-dir.x, dir.z)));
        int room = hold == Direction.UP ? Math.min(Climb.room(w, BlockPos.ofFloored(a)), Climb.room(w, BlockPos.ofFloored(b))) : 0;
        dataTracker.set(POSTURE, hurry || hold != Direction.UP || far < 13 || room < 2 ? CRAWL : room > 2 ? WALK : STOOP);
    }

    /** У скільки разів дорога довша за стрибок. Без потреби не скаче: лише через яму чи провалля. */
    private double round(int i, int j) {
        double s = 0;
        for (int k = i; k < j; k++) s += way.get(k).distanceTo(way.get(k + 1));
        return s / way.get(i).distanceTo(way.get(j));
    }

    private boolean gap(ServerWorld w, Vec3d a, Vec3d b) {
        Vec3d mid = a.lerp(b, 0.5).add(0, 0.5 + 0.13 * a.distanceTo(b), 0), p = a.add(0, 0.5, 0), q = b.add(0, 0.5, 0);
        return w.raycast(new RaycastContext(p, mid, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS
                && w.raycast(new RaycastContext(mid, q, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Відривається від землі. У повітрі рівно стільки, скільки падав би будь-хто з такої дуги: ні пливе, ні летить кулею. */
    private void launch(double least) {
        leapFrom = getPos();
        leapHigh = Math.max(leapHigh, least * leapFrom.distanceTo(leapTo));
        flight = flightAll = MathHelper.clamp((int) Math.round(aloft(leapHigh)), 5, 26);
        dataTracker.set(AIR, flightAll);
        dataTracker.set(POSTURE, LEAP);
    }

    /** Скільки тіків триває дуга, що посередині на high вища за пряму. */
    private static double aloft(double high) {
        return Math.sqrt(8 * high / FALL);
    }

    /** Та сама дуга з іншого боку: підстрибнути на over вище за вищий із кінців і впасти на dy вище чи нижче. */
    private static double rise(double dy, double over) {
        double top = Math.max(0, dy) + over, t = Math.sqrt(2 * top / FALL) + Math.sqrt(2 * (top - dy) / FALL);
        return FALL * t * t / 8;
    }

    private void fly(ServerWorld w) {
        flight--;
        double k = 1 - flight / (double) flightAll, high = leapHigh * 4 * k * (1 - k);
        Vec3d at = leapFrom.lerp(leapTo, k).add(0, high, 0), dir = leapTo.subtract(leapFrom);
        setPosition(at.x, at.y, at.z);
        if (dir.horizontalLengthSquared() > 1e-3) face((float) Math.toDegrees(MathHelper.atan2(-dir.x, dir.z)));
        if (k > 0.45) dataTracker.set(NORMAL, leapUp);
        if (flight > 0) return;
        dataTracker.set(POSTURE, CRAWL);
        dataTracker.set(TILT, Vec3d.of(leapUp.getVector()).toVector3f());
        leapHigh = 0;
        along = leapAt;
        playSound(w.getBlockState(BlockPos.ofFloored(getX(), getY() - 0.3, getZ())).getSoundGroup().getHitSound(), 0.8f, 0.7f);
    }

    /** Поза на слідах: за тим, скільки місця над головою. */
    private void upright(double speed) {
        int room = Climb.room((ServerWorld) getWorld(), getBlockPos());
        dataTracker.set(NORMAL, Direction.UP);
        dataTracker.set(POSTURE, room < 2 ? CRAWL : room < 3 ? STOOP : WALK);
    }

    // ---- Слід ----

    private static void record(Hunt h) {
        ServerPlayerEntity p = h.p;
        Vec3d now = p.getPos();
        double went = now.subtract(h.lastAt).horizontalLength();
        h.drift = now.subtract(h.lastAt);
        h.lastAt = now;
        boolean moves = went > 0.05 && went < 3;
        if (moves && p.isOnGround()) h.walked++;
        h.still = moves ? 0 : h.still + 1;
        if (!p.isOnGround() || h.trap > 0) return;
        Vec3d last = h.trail.isEmpty() ? null : h.trail.get(h.trail.size() - 1);
        if (last != null && last.squaredDistanceTo(now) < STEP * STEP) return;
        if (last != null && last.distanceTo(now) > STEP * 1.6 && last.distanceTo(now) < 6) { // біг і стрибки: слід усе одно без дірок
            int n = (int) (last.distanceTo(now) / STEP);
            for (int i = 1; i < n; i++) h.trail.add(last.lerp(now, i / (double) n));
        }
        h.trail.add(now);
        int size = h.trail.size();
        if (h.s != null && size % 4 == 0) { // босі відбитки поверх твоїх
            int i = (int) h.at;
            if (i > 1 && i < size) print(h, i);
        }
        while (h.trail.size() > 420) {
            h.trail.remove(0);
            h.at = Math.max(0, h.at - 1);
        }
        close(h);
    }

    private static void print(Hunt h, int i) {
        Vec3d a = h.trail.get(i - 1), b = h.trail.get(i), way = b.subtract(a);
        float yaw = (float) Math.toDegrees(MathHelper.atan2(-way.x, way.z));
        ShadowLogic.fx(h.p, Net.Fx.at(Net.FX_PRINT, b, yaw, i % 2 == 0 ? 1 : -1, 260));
    }

    /** Чи замкнулося коло, і чи він усередині. */
    private static void close(Hunt h) {
        if (h.s == null || h.trap > 0 || h.cover >= 0 || h.quarry != null || h.s.flight > 0) return;
        int n = h.trail.size() - 1;
        Vec3d now = h.trail.get(n);
        int least = known(h.p).circle;
        for (int j = n - (int) (CIRCLE / STEP); j >= Math.max(0, n - 130); j--) {
            Vec3d a = h.trail.get(j);
            if (Math.abs(a.y - now.y) > 1.3 || a.subtract(now).horizontalLength() > 0.95) continue;
            List<Vec3d> loop = new ArrayList<>(h.trail.subList(j, n + 1));
            double long_ = (n - j) * STEP;
            if (area(loop) < 4.5) continue; // просто вернувся власним слідом
            if (h.rage > 0 && !inside(loop, h.s.getX(), h.s.getZ())) return; // розлючений слідом не йде: його треба саме обігнути
            if (h.at < j - 1 && !h.s.within(loop)) {
                if (!h.early) ShadowLogic.say(h.p, "stalker_early");
                h.early = true;
                return;
            }
            if (long_ < least - 0.5) {
                talk(h, "circle", least);
                return;
            }
            h.loop = loop;
            h.s.caught(h);
            return;
        }
    }

    /** Стоїть у колі або просто на ньому. */
    private boolean within(List<Vec3d> loop) {
        if (Math.abs(loop.get(0).y - getY()) > 2) return false;
        if (inside(loop, getX(), getZ())) return true;
        for (Vec3d v : loop) if (v.squaredDistanceTo(getPos()) < 1.2) return true;
        return false;
    }

    static double area(List<Vec3d> p) {
        double s = 0;
        for (int i = 0; i < p.size(); i++) {
            Vec3d a = p.get(i), b = p.get((i + 1) % p.size());
            s += a.x * b.z - b.x * a.z;
        }
        return Math.abs(s) / 2;
    }

    static boolean inside(List<Vec3d> p, double x, double z) {
        boolean in = false;
        for (int i = 0, j = p.size() - 1; i < p.size(); j = i++) {
            Vec3d a = p.get(i), b = p.get(j);
            if (a.z > z != b.z > z && x < (b.x - a.x) * (z - a.z) / (b.z - a.z) + a.x) in = !in;
        }
        return in;
    }

    // ---- Полювання ----

    private static boolean step(Hunt h) {
        ServerPlayerEntity p = h.p;
        if (p.isDisconnected() || p.isRemoved() || !p.isAlive() || p.isCreative() || p.isSpectator() || h.s != null && h.s.getWorld() != p.getWorld()) return false;
        ShadowData d = ShadowData.get(p);
        if (p.isSleeping() || Abyss.within(p) || d.has(ShadowData.INSIDE)) return false;
        h.t++;
        ServerWorld w = p.getServerWorld();
        if (h.phase == WATCH) return watches(h, w);
        if (h.s == null) return omen(h, w);
        if (h.s.isRemoved() || !h.s.isAlive()) return false;
        if (h.trap > 0) return h.s.struggles(h, w);
        if (h.t % 40 == 0 && h.rage == 0 && h.quarry == null && (h.t > LIFE || w.isDay() && w.isSkyVisible(p.getBlockPos().up()))) {
            talk(h, w.isDay() ? "dawn" : "bored");
            return false;
        }
        h.s.follows(h, w);
        return !h.over;
    }

    /** Поки його не видно, лише чути: ти вже став, а кроки ще ні. */
    private static boolean omen(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        if (h.t > 20 * 60 * 5) return false;
        int more = h.omens >= 2 ? 2 : 1;
        if (h.walked > 26 && h.still >= 7) {
            for (int i = 0; i < more; i++) if (h.still == 7 + i * 8) {
                extra(h, w, 3.4 - i * 0.7);
                if (i == more - 1) {
                    h.omens++;
                    h.walked = 0;
                    if (h.omens == 2) Lore.say(p, Lore.Line.STEPS);
                }
            }
        }
        if (h.omens < 3 && h.t < 20 * 80 || h.trail.size() < 26) return true;
        // Стає на слід там, куди гравець зараз не дивиться
        int i = Math.max(1, h.trail.size() - 1 - (int) (22 / STEP));
        if (sees(p, h.trail.get(i), 3) || h.t % 10 != 0) return true;
        Stalker s = spawn(h, w);
        h.at = i;
        h.s = s;
        h.phase = FOLLOW;
        s.put(h);
        w.spawnEntity(s);
        return true;
    }

    private static Stalker spawn(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        Stalker s = new Stalker(ModEntities.STALKER, w);
        Known k = known(p);
        s.hunt = h;
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(56 + ShadowData.get(p).level * 2.6);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + ShadowData.get(p).level * 0.15);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        s.setNoGravity(true);
        s.dataTracker.set(TARGET, p.getId());
        s.dataTracker.set(LURKS, h.phase == WATCH);
        s.dataTracker.set(WEARS, k.beaten > 0 || k.nights > 2);
        return s;
    }

    private static void extra(Hunt h, ServerWorld w, double far) {
        int i = MathHelper.clamp(h.trail.size() - 1 - (int) (far / STEP), 0, h.trail.size() - 1);
        if (h.trail.isEmpty()) return;
        Vec3d at = h.trail.get(i);
        BlockSoundGroup g = w.getBlockState(BlockPos.ofFloored(at.x, at.y - 0.3, at.z)).getSoundGroup();
        h.p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket(net.minecraft.registry.Registries.SOUND_EVENT.getEntry(g.getStepSound()), SoundCategory.HOSTILE, at.x, at.y, at.z, 0.6f, 0.82f, w.random.nextLong()));
        if (h.omens > 0) print(h, Math.max(1, i));
    }

    /** Чи потрапляє це місце гравцеві на очі. */
    static boolean sees(ServerPlayerEntity p, Vec3d feet, double tall) {
        if (p.currentScreenHandler != p.playerScreenHandler) return false; // дивиться у скриню
        for (double up : new double[]{tall * 0.88, tall * 0.5}) {
            Vec3d at = feet.add(0, up, 0), to = at.subtract(p.getEyePos());
            double far = to.length();
            if (far > 64) return false;
            if (far > 0.6 && to.multiply(1 / far).dotProduct(p.getRotationVec(1)) < 0.6) continue;
            if (p.getWorld().raycast(new RaycastContext(p.getEyePos(), at, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    private void put(Hunt h) {
        int i = MathHelper.clamp((int) h.at, 0, h.trail.size() - 1), j = Math.min(i + 1, h.trail.size() - 1);
        Vec3d a = h.trail.get(i), b = h.trail.get(j), at = a.squaredDistanceTo(b) > 9 ? a : a.lerp(b, h.at - i), way = b.subtract(a);
        if (i > 0 && j + 1 < h.trail.size() && h.trail.get(i - 1).squaredDistanceTo(a) < 4 && h.trail.get(j + 1).squaredDistanceTo(b) < 4) at = Climb.point(h.trail, h.at); // рівніше, ніж ішов ти сам
        setPosition(at.x, at.y, at.z);
        if (way.horizontalLengthSquared() > 1e-4) face((float) Math.toDegrees(MathHelper.atan2(-way.x, way.z)));
    }

    private void face(float yaw) {
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
    }

    private void face(Vec3d to) {
        face((float) Math.toDegrees(MathHelper.atan2(-(to.x - getX()), to.z - getZ())));
    }

    private void follows(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        setVelocity(Vec3d.ZERO);
        if (h.blink > 0) h.blink--;
        if (h.rage > 0 || h.quarry != null) {
            rages(h, w);
            return;
        }
        if (h.away > 0) h.away--;
        boolean seen = h.blink == 0 && sees(p, getPos(), tall());
        for (ServerPlayerEntity o : w.getPlayers()) if (o != p && !o.isSpectator() && sees(o, getPos(), tall())) seen = true;
        double far = distanceTo(p);
        if (--h.talk <= 0 && far < 30) {
            h.talk = 330 + random.nextInt(260);
            if (random.nextInt(3) == 0) voice(h, new String[]{"look", "warm", "now", "behind", "hear"}[random.nextInt(5)]);
            else talk(h, null);
        }
        if (h.cover >= 0) {
            covers(h, w, seen, far);
            return;
        }
        if (charge > 0) {
            charge--;
            dataTracker.set(POSTURE, CRAWL);
            h.at = Math.min(h.trail.size() - 1, h.at + 0.46 / STEP);
            put(h);
            if (far < 3.4 || h.at >= h.trail.size() - 1 - 3 / STEP || charge == 0) {
                charge = 0;
                blink(h);
                p.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_NEARBY_CLOSEST, SoundCategory.HOSTILE, 1.4f, 1.2f);
                dataTracker.set(GAPE, 0f);
                h.at = Math.max(1, h.at - 18 / STEP);
                h.away = 80;
                h.unseen = 9;
                h.seen = 0;
                put(h);
            }
            return;
        }
        if (seen) {
            if (h.seen++ == 0 && h.unseen > 5) appears(h, far);
            h.unseen = 0;
            if (h.seen > h.bored && h.blink == 0) {
                h.bored = 70 + random.nextInt(60);
                h.seen = 1;
                trick(h, w, far);
            }
            return;
        }
        h.seen = 0;
        h.unseen++;
        if (h.unseen < 3) return;
        // Іде у твоєму ритмі: ти ступив, і він ступив
        double top = h.trail.size() - 1, left = (top - h.at) * STEP, speed = h.still > 12 ? 0.075 : p.isSprinting() ? 0.3 : 0.24;
        if (left > 26) speed *= 1.7;
        if (door(h, w)) return;
        double was = h.at;
        if (left > 0.7) h.at = Math.min(top, h.at + speed / STEP);
        // Де сліди перетнулися, там і зрізає: не ходить за тобою зайві кола
        if (age % 5 == 0) for (int k = (int) top; k > h.at + 6; k--) if (h.trail.get(k).squaredDistanceTo(getPos()) < 0.5) {
            h.at = k;
            break;
        }
        put(h);
        upright(speed / 1.2);
        if ((int) was / 4 != (int) h.at / 4) {
            BlockSoundGroup g = w.getBlockState(BlockPos.ofFloored(getX(), getY() - 0.3, getZ())).getSoundGroup();
            w.playSound(null, getX(), getY(), getZ(), g.getStepSound(), SoundCategory.HOSTILE, 0.22f, 0.8f);
        }
        if (age % 24 == 0 && h.lamps < 7 && far < 16) snuff(h, w, getPos(), 4);
        if (far < 2.1 && h.unseen > 6 && h.away == 0 && (h.still > 5 || h.unseen > 160)) { // доки йдеш, не торкнеться
            h.cover = 0;
            dataTracker.set(STATE, COVERS);
            dataTracker.set(SMILE, 1f);
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_HANDS, p, 0, 0, 34));
            p.playSoundToPlayer(ModSounds.WHISPER, SoundCategory.HOSTILE, 1.4f, 0.6f);
        } else if (left <= 1.4 && Math.abs(p.getY() - getY()) > 2.2 && p.getPos().subtract(getPos()).horizontalLength() < 3) {
            face(p.getPos());
            if (h.waits++ == 60) talk(h, "pillar");
        }
    }

    /** Озирнувся, а він стоїть. І стоїть не так, як минулого разу. */
    private void appears(Hunt h, double far) {
        ServerPlayerEntity p = h.p;
        h.looks++;
        int tall = Climb.room((ServerWorld) getWorld(), getBlockPos()), next = tall < 2 ? CRAWL : h.looks < 2 ? tall > 2 ? WALK : STOOP : far < 14 && random.nextInt(3) == 0 ? CRAWL : random.nextInt(4) == 0 ? SIT : tall > 2 ? WALK : STOOP;
        dataTracker.set(POSTURE, next);
        dataTracker.set(SMILE, h.looks == 1 ? 0 : (float) MathHelper.clamp(1.25 - far / 18, 0, 1));
        dataTracker.set(ROLL, h.looks == 1 ? 0 : new float[]{0, 0.5f, -0.5f, 1.5f, -1.5f, 2.6f}[random.nextInt(6)]);
        dataTracker.set(GAPE, h.looks > 3 && far < 9 && random.nextInt(3) == 0 ? 1f : 0f);
        face(p.getPos());
        if (h.looks == 1) {
            p.playSoundToPlayer(SoundEvents.AMBIENT_CAVE.value(), SoundCategory.HOSTILE, 1, 0.55f);
            ShadowLogic.say(p, "stalker_first");
            Lore.open(p, Lore.Page.STALKER);
            Lore.say(p, Lore.Line.STALKER);
            Path.done(p, Path.STALKER);
        } else if (far < 9 && h.near < h.looks) {
            h.near = h.looks + 1;
            p.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_NEARBY_CLOSEST, SoundCategory.HOSTILE, 0.9f, 0.6f);
        }
    }

    /** На нього дивляться задовго. Тоді він робить так, щоб відвернулися. */
    private void trick(Hunt h, ServerWorld w, double far) {
        ServerPlayerEntity p = h.p;
        anger(h, 0.12f);
        if (h.rage > 0) return;
        if (!h.fed && far > 7 && far < 34 && random.nextInt(3) == 0 && hungry(h, w)) return;
        int r = random.nextInt(h.charged || far < 9 || far > 30 ? 3 : 4);
        if (r == 3) { // кинувся просто на тебе. Не добіжить, та хто ж це знає
            h.charged = true;
            charge = 60;
            dataTracker.set(GAPE, 1f);
            dataTracker.set(SMILE, 1f);
            p.playSoundToPlayer(SoundEvents.ENTITY_FOX_SCREECH, SoundCategory.HOSTILE, 2, 0.45f);
        } else if (r == 0) { // кліпнув
            blink(h);
            h.at = Math.max(1, Math.min(h.trail.size() - 1 - 3 / STEP, h.at + Math.min(6, far * 0.4) / STEP));
            put(h);
            h.unseen = 9;
        } else if (r == 1) { // звук з іншого боку
            Vec3d back = p.getPos().subtract(p.getRotationVec(1).multiply(4));
            SoundEvent s = new SoundEvent[]{SoundEvents.ENTITY_CREEPER_PRIMED, SoundEvents.BLOCK_WOODEN_DOOR_OPEN, SoundEvents.BLOCK_CHEST_OPEN, SoundEvents.BLOCK_GRAVEL_STEP}[random.nextInt(4)];
            w.playSound(null, back.x, p.getY(), back.z, s, SoundCategory.HOSTILE, 0.8f, 0.9f);
        } else if (!snuff(h, w, p.getPos(), 9)) blink(h);
    }

    private static void blink(Hunt h) {
        h.blink = 6;
        ShadowLogic.fx(h.p, Net.Fx.on(Net.FX_BLINK, h.p, 0, 0, 9));
    }

    /** Одна за одною. */
    private boolean snuff(Hunt h, ServerWorld w, Vec3d by, int wide) {
        if (!w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING) || h.lamps >= 7) return false;
        BlockPos c = BlockPos.ofFloored(by), best = null;
        for (BlockPos b : BlockPos.iterate(c.add(-wide, -2, -wide), c.add(wide, 4, wide))) if (Hollow.lamp(w.getBlockState(b)) && (best == null || b.getSquaredDistance(getPos()) < best.getSquaredDistance(getPos()))) best = b.toImmutable();
        if (best == null) return false;
        h.lamps++;
        BlockState s = w.getBlockState(best);
        if (s.getBlock() instanceof TorchBlock || s.getBlock() instanceof LanternBlock) w.breakBlock(best, true, this);
        else w.setBlockState(best, s.with(Properties.LIT, false));
        w.playSound(null, best, SoundEvents.BLOCK_CANDLE_EXTINGUISH, SoundCategory.HOSTILE, 1.3f, 0.6f);
        w.spawnParticles(ModParticles.WISP, best.getX() + 0.5, best.getY() + 0.6, best.getZ() + 0.5, 8, 0.1, 0.2, 0.1, 0.01);
        return true;
    }

    /** У зачинені двері не проходить: стукає. Тричі. А тоді все ж відчиняє. */
    private boolean door(Hunt h, ServerWorld w) {
        int i = (int) h.at;
        for (int j = i; j <= Math.min(i + 2, h.trail.size() - 1); j++) {
            BlockPos b = BlockPos.ofFloored(h.trail.get(j).add(0, 0.2, 0));
            BlockState s = w.getBlockState(b);
            if (!(s.getBlock() instanceof DoorBlock d) || s.get(DoorBlock.OPEN)) continue;
            h.knock++;
            boolean iron = s.isOf(net.minecraft.block.Blocks.IRON_DOOR);
            int k = h.knock % 90;
            if (h.knock < 280 && (k == 20 || k == 32 || k == 44)) w.playSound(null, b, iron ? SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR : SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, SoundCategory.HOSTILE, 0.55f, 0.55f);
            if (h.knock == 60) {
                talk(h, iron ? "iron" : "door");
                if (!iron) voice(h, "open");
            }
            if (h.knock > 290 && !iron) {
                d.setOpen(this, w, s, b, true);
                h.knock = 0;
                h.at = Math.min(h.trail.size() - 1, j);
                put(h);
                dataTracker.set(ROLL, 0.8f);
            }
            return true;
        }
        h.knock = 0;
        return false;
    }

    /** Долоні вже перед очима. Озирнешся вчасно, і він завмре. */
    private void covers(Hunt h, ServerWorld w, boolean seen, double far) {
        ServerPlayerEntity p = h.p;
        h.cover++;
        if (h.cover < 13) {
            Vec3d back = p.getPos().subtract(Vec3d.fromPolar(0, p.getYaw()).multiply(1.15));
            if (!seen && w.isSpaceEmpty(new Box(back.x - 0.3, p.getY() + 0.1, back.z - 0.3, back.x + 0.3, p.getY() + 1.8, back.z + 0.3))) setPosition(back.x, p.getY(), back.z);
            face(p.getPos());
            if (seen && h.cover > 2) { // встиг
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_HANDS, p, 1, 0, 8));
                p.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_NEARBY_CLOSEST, SoundCategory.HOSTILE, 1.4f, 1.3f);
                ShadowLogic.say(p, "stalker_turned");
                dataTracker.set(STATE, WATCHES);
                h.cover = -1;
                h.away = 130;
                h.at = Math.max(1, h.at - 5 / STEP);
                h.unseen = 0;
                h.seen = 2;
                h.bored = 36;
                anger(h, 0.3f);
            }
            return;
        }
        if (h.cover == 13) {
            p.timeUntilRegen = 0;
            p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 130, 0, false, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 70, 1, false, false));
            h.caught++;
            Known k = known(p);
            p.setAttached(known, new Known(k.nights, k.caught + 1, k.beaten, k.circle, k.last));
            voice(h, "guess");
            h.talk = 300;
        }
        if (h.cover < 30) return;
        h.cover = -1;
        dataTracker.set(STATE, WATCHES);
        h.at = Math.max(1, h.at - 24 / STEP);
        h.away = 160;
        put(h);
        if (h.caught >= 2) h.over = true;
    }

    // ---- Лють ----

    private static final int RAGE = 20 * 17, DROP = 34, CROUCH = 5;

    /** Злість збирається потроху: від удару повз, від погляду, від того, що ти озирнувся вчасно. */
    private static void anger(Hunt h, float by) {
        if (Nerve.of(h.p) < 100 || h.rage > 0 || h.trap > 0 || h.quarry != null || h.s == null || h.phase != FOLLOW) return;
        h.wrath += by;
        if (h.wrath >= 1) h.s.snaps(h);
    }

    /** Стоїть на повен зріст, нахиляє голову, і падає на руки. */
    private void snaps(Hunt h) {
        ServerPlayerEntity p = h.p;
        calms(h);
        h.wrath = 0;
        h.cover = -1;
        charge = 0;
        h.rage = RAGE;
        h.drop = DROP;
        h.bites = h.lost = h.slams = h.hidden = h.snatch = 0;
        h.again = Wits.level(this);
        h.pain = 0;
        if (distanceTo(p) < 7) { // ближче не можна: має лишитися час утекти
            blink(h);
            for (int i = 1; i < 60 && h.at > 1 && h.trail.get((int) h.at).squaredDistanceTo(p.getPos()) < 100; i++) h.at--;
            put(h);
        }
        dataTracker.set(STATE, WATCHES);
        dataTracker.set(POSTURE, Climb.room((ServerWorld) getWorld(), getBlockPos()) > 2 ? WALK : CRAWL);
        dataTracker.set(NORMAL, Direction.UP);
        dataTracker.set(SMILE, 1f);
        dataTracker.set(ROLL, 1.2f);
        dataTracker.set(TARGET, p.getId());
        face(p.getPos());
        playSound(SoundEvents.ENTITY_WARDEN_AGITATED, 1.6f, 0.55f);
    }

    /** Кинути все, що робив у люті. */
    private void calms(Hunt h) {
        h.rage = h.drop = h.snatch = 0;
        dataTracker.set(RAGES, false);
        h.quarry = null;
        h.carries = false;
        way = List.of();
        grips = List.of();
        flight = crouch = flinch = tired = 0;
        leapHigh = 0;
        pounce = false;
        tried = -1;
        dataTracker.set(WINDUP, 0);
        dataTracker.set(TILT, new org.joml.Vector3f());
        dataTracker.set(NORMAL, Direction.UP);
    }

    /** Вистиг: знову десь далеко позаду, на сліді. */
    private void cools(Hunt h) {
        ShadowLogic.puff(this, 12);
        blink(h);
        calms(h);
        h.wrath = -0.5f;
        dataTracker.set(TARGET, h.p.getId());
        dataTracker.set(GAPE, 0f);
        dataTracker.set(ROLL, 0f);
        dataTracker.set(POSTURE, WALK);
        h.at = Math.max(1, h.trail.size() - 1 - 32 / STEP);
        h.away = 300;
        h.unseen = 9;
        h.seen = 0;
        if (h.last) h.over = true;
        else put(h);
    }

    private void rages(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        if (h.drop > 0) {
            h.drop--;
            face(p.getPos());
            if (h.drop == 24) dataTracker.set(GAPE, 1f);
            if (h.drop == 18) {
                dataTracker.set(RAGES, true);
                dataTracker.set(POSTURE, CRAWL);
                dataTracker.set(ROLL, 0f);
                voice(h, "run");
                ShadowLogic.say(p, "stalker_rage");
            }
            if (h.drop == 14) { // долоні об землю
                playSound(ModSounds.SLAM, 0.8f, 0.8f);
                playSound(SoundEvents.ENTITY_SKELETON_STEP, 1.4f, 0.5f);
            }
            return;
        }
        if (h.quarry == null && --h.rage <= 0) {
            cools(h);
            return;
        }
        LivingEntity t = h.quarry != null ? h.quarry : p;
        double far = distanceTo(t);
        if (h.quarry == null && age % (far < 9 ? 11 : 18) == 0) p.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 0.9f, far < 9 ? 1.25f : 1);
        if (h.carries) {
            drags(h, w);
            return;
        }
        if (h.snatch > 0) {
            snatches(h, w);
            return;
        }
        if (h.quarry != null && (!t.isAlive() || t.isRemoved() || --h.hidden < 0)) {
            sated(h, false);
            return;
        }
        if (flinch > 0) {
            flinch--;
            return;
        }
        if (tired > 0) tired--;
        if (h.door > 0) h.door--;
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            face(t.getPos());
            if (left == 0) bites(h, w, t, 2.6);
            return;
        }
        if (flight > 0) {
            fly(w);
            if (flight == 0 && pounce) {
                pounce = false;
                way = List.of();
                playSound(ModSounds.SLAM, 0.5f, 1.1f);
                if (distanceTo(t) < 1.9) {
                    bites(h, w, t, 1.9);
                    tired = 45;
                } else if (h.quarry == null && h.again > 0) { // повз, але він уже розвертається: другий стрибок коротший
                    h.again--;
                    flinch = 3;
                    tired = 0;
                    charge = 1;
                } else {
                    flinch = Wits.level(this) > 0 ? 22 : 13; // не вцілив: пальці ковзають по каменю
                    tired = 60;
                    h.again = Wits.level(this);
                }
            }
            return;
        }
        if (crouch > 0) {
            crouch--;
            Vec3d back = getPos().subtract(leapTo).multiply(1, 0, 1);
            if (pounce) {
                leapTo = landing(w, h, t);
                face(leapTo);
            }
            if (leapUp == Direction.UP && normal() == Direction.UP && back.lengthSquared() > 0.01) { // відходить назад, а долоні ще тримаються
                Vec3d to = getPos().add(back.normalize().multiply(0.05));
                if (Climb.open(w, BlockPos.ofFloored(to.x, to.y + 0.5, to.z))) setPosition(to.x, to.y - 0.022, to.z);
            }
            if (crouch == 0) {
                launch(0.13);
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 0.8f, 0.55f);
            }
            return;
        }
        boolean clear = w.raycast(new RaycastContext(getPos().add(0, 0.5, 0), t.getPos().add(0, t.getHeight() * 0.6, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS;
        if (far < 1.95 && clear) {
            dataTracker.set(WINDUP, 7);
            playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.1f, 0.6f);
            return;
        }
        if (clear && tired == 0 && Climb.open(w, BlockPos.ofFloored(t.getPos().add(0, 0.2, 0))) && far > 3 && far < 6.8 && normal() == Direction.UP && Math.abs(t.getY() - getY()) < 2.2 && arc(w, getPos(), landing(w, h, t), 0.15 * far)) {
            leapTo = landing(w, h, t);
            leapUp = Direction.UP;
            leapAt = 0;
            leapHigh = 0.15 * far;
            pounce = true;
            dataTracker.set(POSTURE, COIL);
            crouch = h.quarry == null && charge != 1 ? 9 : 5;
            charge = 0;
            face(t.getPos());
            playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.3f, 0.45f);
            return;
        }
        if (way.isEmpty()) takeoff = -1;
        if (takeoff < 0) if (way.isEmpty() && age % (h.lost > 3 ? 10 : 4) == 0 || !way.isEmpty() && h.lost < 2 && age % 7 == 0 || age % 25 == 0) {
            List<Vec3d> kept = way;
            List<Direction> keptGrips = grips;
            double keptAlong = along;
            boolean there = seeks(w, t);
            if (!there && h.door > 0 && !kept.isEmpty()) { // уже йде до дверей: не збивати його з дороги
                way = kept;
                grips = keptGrips;
                along = keptAlong;
            }
            if (h.quarry == null) {
                h.lost = there ? Math.max(0, h.lost - 1) : h.lost + (way.isEmpty() ? 1 : 2);
                if (there) h.slams = 0;
                if (h.lost > 7 && !breaches(h, w)) { // не дістати: у воді, за залізом, у глухій кімнаті
                    h.lost = 3;
                    if (!hungry(h, w)) voice(h, p.isTouchingWater() ? "hear" : "open");
                }
            } else if (!there) h.hidden -= 10;
        }
        if (way.isEmpty() && h.lost > 1 && h.slams == 0 && age % 26 == 0 && !(h.quarry == null && toDoor(h, w, t))) { // не дістати: никає берегом чи попід стіною
            for (int i = 0; i < 5 && way.isEmpty(); i++) {
                BlockPos b = BlockPos.ofFloored(getX() + (random.nextFloat() - 0.5f) * 11, getY() + 2, getZ() + (random.nextFloat() - 0.5f) * 11);
                for (int j = 0; j < 5 && !(Climb.open(w, b) && Climb.solid(w, b.down())); j++) b = b.down();
                if (Climb.open(w, b) && Climb.solid(w, b.down()) && b.getSquaredDistance(t.getPos()) < (far + 2) * (far + 2)) seeks(w, b, 300);
            }
        }
        if (way.isEmpty()) {
            face(t.getPos());
            return;
        }
        races(h, w);
    }

    /** Замкнувся в хаті: він обходить її не навмання, а знаходить двері й стає перед ними. */
    private boolean toDoor(Hunt h, ServerWorld w, LivingEntity t) {
        BlockPos c = t.getBlockPos(), best = null;
        for (BlockPos b : BlockPos.iterate(c.add(-7, -3, -7), c.add(7, 3, 7))) {
            BlockState s = w.getBlockState(b);
            if (!(s.getBlock() instanceof DoorBlock) || s.isOf(net.minecraft.block.Blocks.IRON_DOOR) || s.get(DoorBlock.OPEN) || s.get(DoorBlock.HALF) != net.minecraft.block.enums.DoubleBlockHalf.LOWER) continue;
            if (best == null || b.getSquaredDistance(getPos()) < best.getSquaredDistance(getPos())) best = b.toImmutable();
        }
        if (best == null) return false;
        if (best.isWithinDistance(getPos(), 1.9)) { // уже перед ними: далі грюкає
            h.lost = 8;
            return true;
        }
        Direction d = w.getBlockState(best).get(DoorBlock.FACING);
        for (BlockPos b : new BlockPos[]{best.offset(d), best.offset(d.getOpposite())}) if (Climb.open(w, b) && seeks(w, b, 700) && whole) {
            h.door = 70;
            return true;
        }
        way = List.of();
        return false;
    }

    /** Куди стрибати, щоб упасти просто на нього: трохи наперед, але не в стіну. */
    private Vec3d landing(ServerWorld w, Hunt h, LivingEntity t) {
        Vec3d go = t == h.p ? h.drift : t.getVelocity(), at = t.getPos().add(go.multiply(go.horizontalLength() > 1 ? 0 : 7, 0, go.horizontalLength() > 1 ? 0 : 7));
        BlockPos b = BlockPos.ofFloored(at.x, t.getY() + 0.3, at.z);
        if (!Climb.open(w, b)) return t.getPos();
        for (int i = 0; i < 3 && Climb.open(w, b.down()); i++) b = b.down();
        Vec3d way = at.subtract(getPos()).multiply(1, 0, 1);
        if (way.length() > 2.6) at = at.subtract(way.normalize().multiply(1.6)); // падає перед ним, а не на нього
        return new Vec3d(at.x, b.getY(), at.z);
    }

    private void bites(Hunt h, ServerWorld w, LivingEntity t, double reach) {
        playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.6f);
        if (distanceTo(t) > reach + 0.2) {
            flinch = 5;
            return;
        }
        if (t == h.quarry) {
            h.carries = true;
            h.hidden = 110;
            t.damage(getDamageSources().mobAttack(this), 0.5f);
            playSound(SoundEvents.ENTITY_PHANTOM_BITE, 1.4f, 0.6f);
            dataTracker.set(TARGET, h.p.getId()); // тягне, а дивиться на тебе
            way = List.of();
            tried = -1;
            return;
        }
        Vec3d to = t.getPos().subtract(getPos());
        t.timeUntilRegen = 0;
        if (!t.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE))) {
            flinch = 14; // у щит
            return;
        }
        t.takeKnockback(0.6, -to.x, -to.z);
        playSound(SoundEvents.ENTITY_PHANTOM_BITE, 1.4f, 0.6f);
        flinch = 14;
        if (++h.bites == 1 && t == h.p && Wits.level(this) > 0 && Wits.party(this, 34).size() > 1) { // свої поруч: тягне геть, поки не відіб'ють
            voice(h, "mine");
            h.snatch = 92;
            flinch = 0;
            way = List.of();
            tried = -1;
            for (ServerPlayerEntity q : Wits.party(this, 40)) ShadowLogic.say(q, q == h.p ? "stalker_taken" : "stalker_takes", h.p.getName());
        } else if (h.bites == 1) {
            voice(h, "mine");
            h.p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 26, 0, false, false));
        } else {
            h.p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 90, 0, false, false));
            Known k = known(h.p);
            h.p.setAttached(known, new Known(k.nights, k.caught + 1, k.beaten, k.circle, k.last));
            h.caught++;
            cools(h);
        }
    }

    // ---- Дорога в люті ----

    /** Скільки коштує шукати дорогу: для перевірки. */
    public static long spent, dearest, plans;
    /** Чи прокладена дорога доводить аж до самої цілі, а не лише до стіни перед нею. */
    private boolean whole;

    /** Прокласти дорогу до нього просто з місця. Чи вона справді туди доводить. */
    private boolean seeks(ServerWorld w, LivingEntity t) {
        BlockPos to = BlockPos.ofFloored(t.getX(), t.getY() + 0.4, t.getZ());
        for (int i = 0; i < 6 && !(Climb.open(w, to) && Climb.grips(w, to)); i++) to = Climb.open(w, to) ? to.down() : to.up();
        return seeks(w, to, 900) && whole;
    }

    private boolean seeks(ServerWorld w, BlockPos to, int limit) {
        Vec3d here = getPos(), next = way.size() > 1 ? way.get(Math.min((int) along + 1, way.size() - 1)) : null;
        BlockPos from = next == null ? BlockPos.ofFloored(here.x, here.y + 0.5, here.z) : BlockPos.ofFloored(next.x, next.y + 0.5, next.z);
        if (!Climb.open(w, from)) {
            from = BlockPos.ofFloored(here.x, here.y + 0.5, here.z);
            next = null;
        }
        long began = System.nanoTime();
        List<BlockPos> path = Climb.path(w, from, to, limit, b -> Climb.solid(w, b.down()) ? 0 : 0.7, null, true); // стіною лише там, де землею довше
        dearest = Math.max(dearest, System.nanoTime() - began);
        spent += System.nanoTime() - began;
        plans++;
        if (path == null || path.size() < 2 && next == null) {
            way = List.of();
            return false;
        }
        whole = path.get(path.size() - 1).equals(to);
        path = Climb.stairs(w, path);
        List<Vec3d> all = new ArrayList<>();
        List<Direction> up = new ArrayList<>();
        Direction was = normal();
        for (BlockPos b : path) {
            all.add(new Vec3d(b.getX() + 0.5, b.getY(), b.getZ() + 0.5));
            Direction hold = Climb.hold(w, b, was);
            if (hold != null) was = hold;
            up.add(hold);
        }
        Climb.Way straight = Climb.straight(w, all, up, b -> 0);
        List<Vec3d> at = new ArrayList<>(straight.at());
        List<Direction> hold = new ArrayList<>(straight.hold());
        if (at.get(0).squaredDistanceTo(here) > 0.01) { // далі просто звідси, без ривка до середини клітинки
            at.add(0, here);
            hold.add(0, normal());
            if (at.size() > 2 && at.get(2).distanceTo(here) < at.get(2).distanceTo(at.get(1)) && at.get(1).distanceTo(here) < 0.75 && Math.abs(at.get(1).y - here.y) < 0.05 && Math.abs(at.get(2).y - here.y) < 0.05) {
                at.remove(1); // уже за нею: не вертатися
                hold.remove(1);
            }
        }
        way = at;
        grips = hold;
        along = 0;
        tried = takeoff = -1;
        return true;
    }

    /** Отвір в один блок: стеля просто над спиною і стіни з обох боків. */
    private static boolean tight(ServerWorld w, Vec3d at) {
        BlockPos b = BlockPos.ofFloored(at.x, at.y + 0.5, at.z);
        return Climb.solid(w, b.up()) && (Climb.solid(w, b.west()) && Climb.solid(w, b.east()) || Climb.solid(w, b.north()) && Climb.solid(w, b.south()));
    }

    /** Блоків за тік: у щілині повзе, по стіні повільніше, ніж землею. */
    private double pace(ServerWorld w, Vec3d at, Direction hold) {
        return hold == Direction.UP ? tight(w, at) ? 0.14 : 0.315 : 0.25;
    }

    /** Біжить прокладеним: лапа за лапою по землі, стіні й через блоки, а де швидше, там стрибає. */
    private void races(Hunt h, ServerWorld w) {
        int end = way.size() - 1, i = (int) along;
        if (i >= end) {
            way = List.of();
            return;
        }
        if (takeoff >= 0 && along >= takeoff - 1e-3) { // з розбігу, не спиняючись
            takeoff = -1;
            launch(0.09);
            playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 0.8f, 0.55f);
            return;
        }
        if (i != tried && takeoff < 0) {
            tried = i;
            int s = i;
            while (s < end - 1 && s < i + 4 && even(w, s)) s++;
            if (s > i + 1 && leaps(w, s, end)) takeoff = s;
            else if (leaps(w, i, end)) { // розбігатися ніде: лише стиснувся й уже летить
                crouch = grips.get(i) == Direction.UP ? 3 : CROUCH;
                dataTracker.set(POSTURE, COIL);
                face(leapTo);
                return;
            }
        }
        Direction hold = grips.get(i);
        if (grips.get(i + 1) == null && hold != null || hold == null) { // далі нема за що триматися
            for (int j = i + 1; j <= end; j++) if (grips.get(j) != null) {
                gathers(j, 0);
                return;
            }
            way = List.of();
            return;
        }
        Vec3d a = way.get(i), b = way.get(i + 1);
        boolean narrow = hold == Direction.UP && (tight(w, a) || tight(w, b));
        along += (narrow ? 0.14 : pace(w, a, hold)) / Math.max(0.3, a.distanceTo(b));
        if (takeoff >= 0) along = Math.min(along, takeoff);
        Vec3d at = Climb.point(way, Math.min(along, end)), dir = Climb.point(way, Math.min(along + 0.35, end)).subtract(at);
        setPosition(at.x, at.y, at.z);
        dataTracker.set(NORMAL, hold);
        dataTracker.set(TILT, Climb.tilt(way, grips, Math.min(along, end)).toVector3f());
        dataTracker.set(POSTURE, takeoff >= 0 && along > takeoff - 1.1 ? COIL : CRAWL); // останній крок довший і нижчий
        if (dir.horizontalLengthSquared() > 1e-4) face((float) Math.toDegrees(MathHelper.atan2(-dir.x, dir.z)));
        if (narrow && h.rage > 0 && distanceTo(h.p) < 14) voice(h, "hole");
    }

    /** Рівна вільна земля до сусідньої клітинки: можна розганятись. */
    private boolean even(ServerWorld w, int i) {
        return grips.get(i) == Direction.UP && grips.get(i + 1) == Direction.UP && Math.abs(way.get(i).y - way.get(i + 1).y) < 0.1 && !tight(w, way.get(i + 1));
    }

    /** Чи не швидше перестрибнути: яму, паркан, блок на дорозі, злізти з даху одним махом. */
    private boolean leaps(ServerWorld w, int i, int end) {
        Vec3d a = way.get(i);
        if (grips.get(i) == null || tight(w, a)) return false;
        double walk = 0, gain = -1, high = 0; // стрибати він любить: хай навіть трохи довше, ніж лізти
        boolean rough = false, eager = random.nextInt(3) == 0;
        int best = -1;
        for (int j = i + 1; j <= Math.min(end, i + 18); j++) {
            Vec3d b = way.get(j);
            Direction hold = grips.get(j);
            walk += way.get(j - 1).distanceTo(b) / pace(w, b, hold == null ? Direction.NORTH : hold);
            rough |= Math.abs(b.y - a.y) > 0.6 || hold != Direction.UP;
            double far = a.distanceTo(b);
            if (hold != Direction.UP && grips.get(i) == Direction.UP) continue; // із землі на землю, а на стіну вилазить
            if (whole && j < end && b.distanceTo(way.get(end)) < 1.6 || whole && j == end) continue; // не на саму голову
            if (hold == null || !rough || far < 2.2 || far > 8.5 || b.y - a.y > 3.2 || tight(w, b)) continue;
            // Найнижча дуга, якою встигне долетіти, не розігнавшись понад міру; зачепить щось, то вище
            double least = Math.max(0.35, FALL * far * far / (8 * 0.85 * 0.85));
            for (double k : new double[]{1, 1.6, 2.5, 3.5, 5}) {
                double up = rise(b.y - a.y, k * least), save = walk - aloft(up) + (eager ? 5 : 0) - 3 * Math.max(0, far - 5.5);
                if (save <= gain) break;
                if (!arc(w, a, b, up)) continue;
                best = j;
                gain = save;
                high = up;
                break;
            }
        }
        if (best < 0) return false;
        leapTo = way.get(best);
        leapUp = grips.get(best);
        leapAt = best;
        leapHigh = high;
        pounce = false;
        return true;
    }

    private void gathers(int to, double high) {
        leapTo = way.get(to);
        leapUp = grips.get(to);
        leapAt = to;
        leapHigh = high;
        pounce = false;
        crouch = CROUCH;
        dataTracker.set(POSTURE, COIL);
        face(leapTo);
    }

    /** Чи пролетить тілом цією дугою, не зачепивши нічого. */
    private boolean arc(ServerWorld w, Vec3d a, Vec3d b, double high) {
        int n = Math.max(8, (int) (a.distanceTo(b) * 2.5));
        for (int i = 1; i < n; i++) {
            double k = i / (double) n;
            Vec3d p = a.lerp(b, k).add(0, 4 * high * k * (1 - k), 0);
            double wide = k < 0.12 || k > 0.88 ? 0.12 : 0.32, low = k < 0.25 || k > 0.75 ? 0.15 : 0.02; // посередині й підібгані ноги мають пролетіти
            if (!w.isSpaceEmpty(this, new Box(p.x - wide, p.y + low, p.z - wide, p.x + wide, p.y + 0.85, p.z + wide))) return false;
        }
        return true;
    }

    /** Двері на дорозі: грюкає в них усім тілом, доки не відчиняться. Залізні не бере. */
    private boolean breaches(Hunt h, ServerWorld w) {
        BlockPos c = BlockPos.ofFloored(getX(), getY() + 0.5, getZ());
        for (BlockPos b : BlockPos.iterate(c.add(-2, -1, -2), c.add(2, 1, 2))) {
            BlockState s = w.getBlockState(b);
            if (!(s.getBlock() instanceof DoorBlock d) || s.get(DoorBlock.OPEN) || s.isOf(net.minecraft.block.Blocks.IRON_DOOR)) continue;
            face(Vec3d.ofCenter(b));
            h.lost = 7;
            w.playSound(null, b, SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, SoundCategory.HOSTILE, 1.6f, 0.55f);
            if (h.slams++ == 1) voice(h, "open");
            if (h.slams > 4) {
                d.setOpen(this, w, s, b, true);
                h.slams = h.lost = 0;
            }
            return true;
        }
        h.slams = 0;
        return false;
    }

    // ---- Хтось інший ----

    /** Не дістав тебе, то візьме когось поруч. Лише диких і лише одного за ніч. */
    private boolean hungry(Hunt h, ServerWorld w) {
        if (h.fed || Nerve.of(h.p) < 100) return false;
        LivingEntity best = null;
        double least = 1e9;
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(20, 8, 20), Stalker::prey)) {
            double far = m.squaredDistanceTo(this) * (m instanceof net.minecraft.entity.mob.Monster ? 0.4 : 1);
            if (m.squaredDistanceTo(h.p) > 30 * 30 || far >= least) continue;
            least = far;
            best = m;
        }
        if (best == null) return false;
        calmly(h, best);
        return true;
    }

    private static boolean prey(MobEntity m) {
        return m.isAlive() && !m.hasCustomName() && !m.isLeashed() && !m.hasVehicle() && !m.hasPassengers() && !m.isBaby() && m.getMaxHealth() <= 40 && !m.isTouchingWater()
                && !(m instanceof Tameable t && t.getOwnerUuid() != null) && !(m instanceof net.minecraft.entity.passive.MerchantEntity) && (m instanceof AnimalEntity || m instanceof net.minecraft.entity.mob.Monster)
                && net.minecraft.registry.Registries.ENTITY_TYPE.getId(m.getType()).getNamespace().equals("minecraft") && !(m instanceof net.minecraft.entity.mob.FlyingEntity);
    }

    private void calmly(Hunt h, LivingEntity m) {
        h.fed = true;
        h.quarry = m;
        h.carries = false;
        h.hidden = 20 * 12;
        way = List.of();
        tried = -1;
        charge = 0;
        dataTracker.set(TARGET, m.getId());
        dataTracker.set(GAPE, 1f);
        dataTracker.set(ROLL, 0f);
        dataTracker.set(POSTURE, CRAWL);
        playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.4f, 0.5f);
    }

    /** Тягне в темряву, де тобі не видно, і дивиться на тебе весь час. */
    private void drags(Hunt h, ServerWorld w) {
        LivingEntity m = h.quarry;
        if (!m.isAlive() || m.isRemoved()) {
            sated(h, true);
            return;
        }
        if (way.isEmpty() && flight == 0 && crouch == 0) {
            if (h.hidden < 100 && !exposed(w) || h.hidden < 20) {
                sated(h, true);
                return;
            }
            Vec3d away = getPos().subtract(h.p.getPos()).multiply(1, 0, 1).normalize();
            for (int i = 0; i < 6 && way.isEmpty(); i++) {
                Vec3d to = getPos().add(away.rotateY((random.nextFloat() - 0.5f) * 1.8f).multiply(9 + random.nextInt(8)));
                BlockPos b = BlockPos.ofFloored(to.x, getY() + 3, to.z);
                if (!w.isChunkLoaded(b)) continue;
                for (int j = 0; j < 9 && !(Climb.open(w, b) && Climb.solid(w, b.down())); j++) b = b.down();
                if (Climb.open(w, b) && Climb.solid(w, b.down())) seeks(w, b, 700);
            }
        }
        if (--h.hidden < 0) {
            sated(h, true);
            return;
        }
        if (flight > 0) fly(w);
        else if (crouch > 0) {
            if (--crouch == 0) launch(0.13);
        } else if (!way.isEmpty()) races(h, w);
        Vec3d look = Vec3d.fromPolar(0, getYaw()), at = getPos().add(look.multiply(0.95));
        m.stopRiding();
        m.setVelocity(Vec3d.ZERO);
        m.fallDistance = 0;
        m.refreshPositionAndAngles(at.x, at.y + 0.12, at.z, getYaw() + 90, 40);
        m.setBodyYaw(getYaw() + 90);
        if (m instanceof MobEntity o) {
            o.setTarget(null);
            o.getNavigation().stop();
        }
        if (age % 9 == 0) w.spawnParticles(ModParticles.WISP, at.x, at.y + 0.3, at.z, 2, 0.2, 0.1, 0.2, 0.01);
    }

    /** Тягне тебе самого від своїх. Вирватись не вийде: хай хтось ударить його. */
    private void snatches(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        if (--h.snatch <= 0 || !p.isAlive() || distanceTo(p) > 5 || ShadowData.get(p).has(ShadowData.PUDDLE)) {
            h.snatch = 0;
            flinch = 26;
            return;
        }
        if (way.isEmpty() && flight == 0 && crouch == 0) {
            Vec3d from = Vec3d.ZERO;
            for (ServerPlayerEntity q : Wits.party(this, 40)) if (q != p) from = from.add(getPos().subtract(q.getPos()).multiply(1, 0, 1).normalize());
            Vec3d off = from.lengthSquared() < 0.01 ? Vec3d.fromPolar(0, getYaw()) : from.normalize();
            for (int i = 0; i < 6 && way.isEmpty(); i++) {
                Vec3d to = getPos().add(off.rotateY((random.nextFloat() - 0.5f) * 1.6f).multiply(7 + random.nextInt(7)));
                BlockPos b = BlockPos.ofFloored(to.x, getY() + 3, to.z);
                if (!w.isChunkLoaded(b)) continue;
                for (int j = 0; j < 9 && !(Climb.open(w, b) && Climb.solid(w, b.down())); j++) b = b.down();
                if (Climb.open(w, b) && Climb.solid(w, b.down())) seeks(w, b, 500);
            }
        }
        if (flight > 0) fly(w);
        else if (crouch > 0) {
            if (--crouch == 0) launch(0.13);
        } else if (!way.isEmpty() && age % 2 == 0) races(h, w); // з ношею вдвічі повільніше: наздогнати його можна
        Vec3d at = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(1.05)), go = at.subtract(p.getPos());
        p.setVelocity(go.x * 0.55, MathHelper.clamp(go.y * 0.4, -0.4, 0.4), go.z * 0.55);
        p.velocityModified = true;
        p.fallDistance = 0;
        if (h.snatch % 24 == 0) {
            p.timeUntilRegen = 0;
            p.damage(getDamageSources().mobAttack(this), 1.5f);
        }
        if (age % 9 == 0) w.spawnParticles(ModParticles.WISP, at.x, at.y + 0.3, at.z, 2, 0.2, 0.1, 0.2, 0.01);
    }

    private void sated(Hunt h, boolean took) {
        LivingEntity m = h.quarry;
        if (took && m != null && m.isAlive()) {
            m.timeUntilRegen = 0;
            m.damage(getDamageSources().mobAttack(this), 1000);
        }
        if (took) {
            playSound(SoundEvents.ENTITY_WITHER_SKELETON_DEATH, 0.8f, 0.5f);
            voice(h, "mob");
        }
        cools(h);
    }

    // ---- Слова ----

    /** Уголос. Кожне слово він колись десь почув і тепер складає докупи чужим ротом. */
    private void voice(Hunt h, String key) {
        if (Nerve.of(h.p) < 100 || h.said.merge("v." + key, 1, Integer::sum) > (key.equals("run") || key.equals("mine") ? 3 : 1)) return;
        if (h.t - h.spoke < 50 && h.spoke > 0) {
            h.said.remove("v." + key);
            return;
        }
        h.spoke = h.t;
        SoundEvent s = ModSounds.VOICE.get(key);
        if (s != null) getWorld().playSound(null, getX(), getEyeY(), getZ(), s, SoundCategory.HOSTILE, 1.9f, 0.96f + random.nextFloat() * 0.06f);
        ShadowLogic.speak(h.p, "stalker.v." + key, HUE);
        if (h.rage == 0 && h.quarry == null) dataTracker.set(GAPE, 0.5f);
    }

    private static void talk(Hunt h, String key, Object... args) {
        ServerPlayerEntity p = h.p;
        if (key != null) {
            if (Nerve.of(p) < 100 || h.said.merge(key, 1, Integer::sum) > 1) return;
            ShadowLogic.speak(p, "stalker." + key, HUE, args);
            whisper(h);
            return;
        }
        // Щоразу інше, і щоразу правда
        List<Runnable> all = new ArrayList<>();
        int deaths = p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.DEATHS)), jumps = p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.JUMP));
        List<String> chat = p.getAttachedOrElse(words, List.of());
        if (deaths > 0) all.add(() -> talk(h, "deaths", deaths));
        if (jumps > 40) all.add(() -> talk(h, "jumps", jumps));
        if (h.looks > 2) all.add(() -> talk(h, "turns", h.looks));
        BlockPos bed = p.getSpawnPointPosition();
        if (bed != null && p.getSpawnPointDimension() == p.getWorld().getRegistryKey()) all.add(() -> talk(h, "bed", (int) Math.sqrt(bed.getSquaredDistance(p.getPos()))));
        if (!chat.isEmpty()) all.add(() -> talk(h, "chat", chat.get(p.getRandom().nextInt(chat.size()))));
        for (AnimalEntity e : p.getServerWorld().getEntitiesByClass(AnimalEntity.class, p.getBoundingBox().expand(60), e -> e instanceof Tameable t && p.getUuid().equals(t.getOwnerUuid()))) {
            all.add(() -> talk(h, "pet", e.getName()));
            break;
        }
        if (!p.getMainHandStack().isEmpty()) all.add(() -> talk(h, "hand", p.getMainHandStack().getName()));
        if (p.getHealth() < p.getMaxHealth() * 0.5f) all.add(() -> talk(h, "hurt", Math.round(p.getHealth())));
        Known k = known(p);
        if (k.beaten > 0) all.add(() -> talk(h, "again"));
        if (!Pals.all(p).isEmpty()) all.add(() -> talk(h, "pal", Pals.all(p).get(0).title()));
        all.add(() -> talk(h, "shadow"));
        all.add(() -> talk(h, "steps", h.trail.size()));
        all.add(() -> talk(h, "alone"));
        for (int i = 0; i < 8; i++) {
            int was = h.said.size();
            all.get(p.getRandom().nextInt(all.size())).run();
            if (h.said.size() != was) return;
        }
    }

    private static void whisper(Hunt h) {
        if (h.s != null) h.p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket(net.minecraft.registry.Registries.SOUND_EVENT.getEntry(ModSounds.WHISPER), SoundCategory.HOSTILE, h.s.getX(), h.s.getY() + 2, h.s.getZ(), 1.6f, 0.62f, h.p.getRandom().nextLong()));
    }

    // ---- Коло ----

    private void caught(Hunt h) {
        ServerPlayerEntity p = h.p;
        h.trap = HELD;
        calms(h);
        dataTracker.set(STATE, CAUGHT);
        dataTracker.set(POSTURE, CRAWL);
        dataTracker.set(NORMAL, Direction.UP);
        dataTracker.set(ROLL, 0f);
        dataTracker.set(GAPE, 1f);
        dataTracker.set(TARGET, p.getId());
        dataTracker.set(SMILE, 1f);
        Vec3d mid = Vec3d.ZERO;
        for (Vec3d v : h.loop) mid = mid.add(v.multiply(1.0 / h.loop.size()));
        if (inside(h.loop, mid.x, mid.z) && getWorld().isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(mid).contract(0.05))) setPosition(mid);
        goal = null;
        bite = 30;
        for (int i = 0; i + 1 <= h.loop.size(); i++) {
            Vec3d a = h.loop.get(i), b = h.loop.get((i + 1) % h.loop.size());
            ShadowLogic.fx(this, new Net.Fx(Net.FX_LOOP, 0, a.x, Math.max(a.y, b.y), a.z, (float) (b.x - a.x), (float) (b.z - a.z), HELD));
        }
        p.playSoundToPlayer(ModSounds.AWAKEN, SoundCategory.PLAYERS, 1, 0.8f);
        playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.6f, 0.5f);
        ShadowLogic.say(p, "stalker_caught");
        talk(h, "trapped");
    }

    /** false - вирвався або все скінчено. */
    private boolean struggles(Hunt h, ServerWorld w) {
        ServerPlayerEntity p = h.p;
        if (--h.trap <= 0) {
            Known k = known(p);
            p.setAttached(known, new Known(k.nights, k.caught, k.beaten, Math.min(30, k.circle + 6), k.last));
            ShadowLogic.say(p, "stalker_broke");
            h.said.remove("learnt");
            talk(h, "learnt");
            if (Nerve.of(p) == 100 && p.isAlive()) { // перегриз власні сліди й такий злий, що вже не ховається
                h.last = true;
                dataTracker.set(STATE, WATCHES);
                snaps(h);
                return true;
            }
            blink(h);
            return false;
        }
        LivingEntity t = null;
        for (ServerPlayerEntity o : w.getPlayers()) if (o.isAlive() && !o.isSpectator() && !o.isCreative() && o.squaredDistanceTo(this) < 20 * 20 && (t == null || o.squaredDistanceTo(this) < t.squaredDistanceTo(this))) t = o;
        if (t == null) t = p;
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            face(t.getPos());
            if (left == 0) {
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.6f);
                Vec3d look = Vec3d.fromPolar(0, getYaw());
                for (PlayerEntity o : w.getPlayers()) {
                    Vec3d to = o.getPos().subtract(getPos());
                    if (to.length() > 3.1 || to.horizontalLength() > 0.8 && to.multiply(1, 0, 1).normalize().dotProduct(look) < 0.3 || o.isSpectator() || !o.isAlive()) continue;
                    if (o.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE))) o.takeKnockback(0.7, -to.x, -to.z);
                }
            }
            return true;
        }
        if (bite > 0) bite--;
        if (squaredDistanceTo(t) < 2.7 * 2.7 && bite == 0) {
            bite = 34;
            dataTracker.set(WINDUP, 12);
            playSound(SoundEvents.ENTITY_FOX_SCREECH, 1, 0.7f);
            return true;
        }
        // Гасає рачки від краю до краю й щоразу бʼється об власний слід
        if (flight > 0) {
            fly(w);
            if (flight == 0) {
                dataTracker.set(WINDUP, 5);
                bite = 30;
            }
            return true;
        }
        if (bite == 0 && inside(h.loop, t.getX(), t.getZ()) && squaredDistanceTo(t) < 49 && squaredDistanceTo(t) > 9 && Math.abs(t.getY() - getY()) < 1.5) { // стрибає на того, хто зайшов у коло
            leapTo = t.getPos();
            leapUp = Direction.UP;
            leapAt = 0;
            launch(0.15);
            bite = 60;
            playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.2f, 0.8f);
            return true;
        }
        dataTracker.set(POSTURE, CRAWL);
        if (goal == null || goal.squaredDistanceTo(getX(), goal.y, getZ()) < 0.4) {
            Vec3d a = h.loop.get(random.nextInt(h.loop.size())), b = h.loop.get(random.nextInt(h.loop.size()));
            goal = random.nextInt(4) == 0 ? t.getPos() : a.lerp(b, random.nextInt(3) == 0 ? 0 : random.nextDouble());
        }
        Vec3d dir = goal.subtract(getPos()).multiply(1, 0, 1), v = dir.lengthSquared() < 1e-3 ? Vec3d.ZERO : dir.normalize().multiply(0.3), next = getPos().add(v), edge = getPos().add(v.multiply(2));
        BlockPos b = BlockPos.ofFloored(next);
        double y = Climb.open(w, b) ? Climb.solid(w, b.down()) ? b.getY() : Climb.solid(w, b.down(2)) ? b.getY() - 1 : -999 : Climb.open(w, b.up()) ? b.getY() + 1 : -999;
        if (!inside(h.loop, edge.x, edge.z) || y < -900) {
            if (age % 5 == 0) {
                w.spawnParticles(ModParticles.SPARK, edge.x, getY() + 0.7, edge.z, 12, 0.1, 0.5, 0.1, 0.1);
                playSound(ModSounds.PARRY, 0.6f, 0.7f);
            }
            goal = null;
        } else setPosition(next.x, MathHelper.lerp(0.5, getY(), y), next.z);
        if (v.lengthSquared() > 1e-3) face(getPos().add(v));
        if (age % 50 == 0) playSound(SoundEvents.ENTITY_FOX_SCREECH, 0.9f, 0.45f + random.nextFloat() * 0.2f);
        return true;
    }

    /** Рука проходить наскрізь: стояв тут, а вже ні. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (state() == CAUGHT) return !source.isIn(DamageTypeTags.IS_FALL) && super.damage(source, amount);
        if (hunt != null && hunt.rage > 0) { // розлючений він справжній: рука вже не проходить наскрізь
            if (hunt.drop > 0 || source.isIn(DamageTypeTags.IS_FALL)) return false;
            float left = getHealth() - getMaxHealth() * 0.3f, hit = Math.min(amount * 0.6f, left);
            if (left > 0 && !super.damage(source, hit)) return false;
            hunt.pain += amount * 0.6f;
            if (hunt.snatch > 0 && source.getAttacker() instanceof ServerPlayerEntity q && q != hunt.p) { // відбили
                hunt.snatch = 0;
                way = List.of();
                flinch = 34;
                playSound(SoundEvents.ENTITY_FOX_SCREECH, 1.3f, 0.6f);
                ShadowLogic.say(hunt.p, "stalker_saved", q.getName());
                ShadowLogic.say(q, "stalker_saves", hunt.p.getName());
                return true;
            }
            if (flight == 0 && windup() == 0) flinch = 5;
            if (hunt.pain > getMaxHealth() * 0.24f) {
                ShadowLogic.say(hunt.p, "stalker_fled");
                cools(hunt);
            }
            return true;
        }
        if (hunt != null && hunt.quarry != null) return false;
        if (hunt != null && source.getAttacker() == hunt.p && hunt.cover < 0 && hunt.blink == 0) {
            ShadowLogic.puff(this, 10);
            blink(hunt);
            if (hunt.phase == WATCH) {
                way = List.of();
                flight = crouch = 0;
                hunt.slips++;
                hunt.obsession += 0.1f;
                hunt.s = null;
                discard(); // стояв тут, а вже ні
                return false;
            }
            hunt.at = Math.max(1, hunt.at - Math.max(3, 13 - 3 * hunt.slips++) / STEP);
            hunt.unseen = 9;
            hunt.seen = 0;
            hunt.away = 60;
            put(hunt);
            if (hunt.slips == 1) ShadowLogic.say(hunt.p, "stalker_miss");
            anger(hunt, 0.27f);
        }
        return false;
    }

    private void vanish() {
        ShadowLogic.puff(this, 14);
        discard();
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (hunt == null || getWorld().isClient) return;
        ServerPlayerEntity p = hunt.p;
        Known k = known(p);
        p.setAttached(known, new Known(k.nights, k.caught, k.beaten + 1, Math.min(24, k.circle + 3), k.last));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.8f, 0, 70));
        ShadowLogic.say(p, "stalker_dead");
        ShadowLogic.task(p, "stalker", 0.35f);
        Lore.open(p, Lore.Page.STALKER);
        Lore.say(p, Lore.Line.STALKER_DEAD);
        Path.done(p, Path.STALKER_DEAD);
        dropStack(new ItemStack(EXTRA));
        dropStack(new ItemStack(ModItems.ESSENCE, 6 + random.nextInt(4)));
        dropStack(new ItemStack(ModItems.CORE));
    }

    @Override
    protected void initGoals() {
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (hunt == null) discard(); // лишився без свого: такому нема куди ступити
        else if (posture() == COIL && crouch == 0 && flight == 0) dataTracker.set(POSTURE, CRAWL); // передумав стрибати
    }

    /** Ходить не фізикою: куди став, там і стоїть. */
    @Override
    public void travel(Vec3d input) {
    }

    @Override
    public void move(MovementType type, Vec3d by) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return false;
    }

    @Override
    public boolean isInsideWall() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_FOX_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_FOX_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.45f + random.nextFloat() * 0.1f;
    }

    // ---- Вигляд ----

    private float shut, lastShut;

    public float strike(float delta) {
        return MathHelper.lerp(delta, lastShut, shut);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastShut = shut;
        shut = MathHelper.clamp(shut + (state() == COVERS ? 0.14f : windup() > 0 ? -0.1f : -0.2f), 0, 1);
        if (windup() == 1) shut = 1;
    }

    /** Уже йде слідом: нехай ніщо інше не лізе між ними. */
    static boolean near(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h != null && h.phase != WATCH;
    }

    // ---- Для перевірки ----

    public static Stalker of(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? null : h.s;
    }

    /** Одразу на слід, без передвістя. behind - за скільки блоків. */
    public static Stalker hurry(ServerPlayerEntity p, double behind) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null) return null;
        if (h.phase == WATCH) {
            if (h.s != null) h.s.discard();
            h.s = null;
            h.phase = STEPS;
            h.t = 0;
        }
        h.omens = 3;
        if (h.s != null) {
            h.at = Math.max(1, h.trail.size() - 1 - behind / STEP);
            h.s.put(h);
        }
        return h.s;
    }

    public static String info(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? "none" : "phase=" + h.phase + " obsession=" + Math.round(h.obsession * 100) + " spotted=" + h.spotted + " posture=" + (h.s == null ? "-" : h.s.posture() + "/" + h.s.normal() + "/" + h.s.toward() + "/" + h.s.out() + " way=" + h.s.way.size() + " at=" + h.s.getBlockPos().toShortString()) + " t=" + h.t + " omens=" + h.omens + " trail=" + h.trail.size() + " at=" + Math.round(h.at) + " looks=" + h.looks + " seen=" + h.seen + " unseen=" + h.unseen + " caught=" + h.caught + " trap=" + h.trap + " cover=" + h.cover + " said=" + h.said.keySet() + " lamps=" + h.lamps;
    }

    /** Одразу в такий-то сховок, без пошуку: для показу. */
    public static Stalker post(ServerPlayerEntity p, BlockPos at, Direction normal, int posture, Direction toward) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null) return null;
        ServerWorld w = p.getServerWorld();
        if (h.s != null) h.s.discard();
        h.phase = WATCH;
        Stalker s = h.s = spawn(h, w);
        s.perch = new Perch(at, normal, posture, toward, posture == PEEK || posture == LEAN, 0);
        s.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        s.settles(s.perch, w);
        w.spawnEntity(s);
        return s;
    }

    /** Послати його в інший сховок дорогою, яку сам знайде. */
    public static int send(ServerPlayerEntity p, BlockPos at, Direction normal, int posture, Direction toward, boolean fast) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null || h.s == null) return -1;
        h.s.goes(h, p.getServerWorld(), new Perch(at, normal, posture, toward, posture == PEEK || posture == LEAN, 0));
        h.s.hurry = fast;
        return h.s.way.size();
    }

    public static float obsession(ServerPlayerEntity p, float set) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null) return -1;
        if (set >= 0) h.obsession = set;
        return h.obsession;
    }

    /** До цього вже звик: хай придивиться до інших. */
    public static void bore(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h != null) h.watched = 2400;
    }

    public static int phase(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? -1 : h.phase;
    }

    public static int omens(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? 0 : h.omens;
    }

    /** Розлютити просто зараз. */
    public static boolean rage(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null || h.s == null || h.phase != FOLLOW) return false;
        h.s.snaps(h);
        return true;
    }

    /** Випустити розлюченого там-то: для показу. */
    public static Stalker loose(ServerPlayerEntity p, BlockPos at, int drop) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null) return null;
        if (h.s != null) h.s.discard();
        Vec3d from = new Vec3d(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        h.phase = FOLLOW;
        h.omens = 3;
        h.trail.clear();
        h.trail.add(from);
        h.trail.add(p.getPos());
        h.at = 0;
        Stalker s = h.s = spawn(h, p.getServerWorld());
        s.setPosition(from);
        p.getServerWorld().spawnEntity(s);
        s.snaps(h);
        s.setPosition(from);
        h.drop = Math.max(1, drop);
        return s;
    }

    /** Нацькувати на когось. */
    public static boolean feed(ServerPlayerEntity p, LivingEntity m) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null || h.s == null || h.phase != FOLLOW) return false;
        h.s.calms(h);
        h.s.calmly(h, m);
        return true;
    }

    /** Скільки лишилося люті; що в нього з дорогою. */
    public static int raging(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? -1 : h.rage;
    }

    public static float wrath(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        return h == null ? -1 : h.wrath;
    }

    public static String chase(ServerPlayerEntity p) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null || h.s == null) return "none";
        Stalker s = h.s;
        return "rage=" + h.rage + " drop=" + h.drop + " way=" + s.way.size() + "/" + (int) s.along + " crouch=" + s.crouch + " flight=" + s.flight + (s.pounce ? "!" : "") + " flinch=" + s.flinch + " bites=" + h.bites + " lost=" + h.lost + " slams=" + h.slams
                + " far=" + Math.round(s.distanceTo(p) * 10) / 10f + (h.quarry == null ? "" : " quarry=" + h.quarry.getType().getUntranslatedName() + (h.carries ? " carried" : ""));
    }

    /** Нехай скаже оце. */
    public static void say(ServerPlayerEntity p, String key, Object... args) {
        Hunt h = HUNTS.get(p.getUuid());
        if (h == null) return;
        h.said.remove(key == null ? "" : key);
        talk(h, key, args);
    }

    public static void forget(ServerPlayerEntity p) {
        Hunt h = HUNTS.remove(p.getUuid());
        if (h != null && h.s != null) h.s.discard();
        p.removeAttached(known);
        p.removeAttached(words);
    }
}
