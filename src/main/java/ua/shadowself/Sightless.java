package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.block.BellBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Сліпий. Велетень, що живе там, куди ніколи не доходило світло, і бачити йому нічим. Зате він чує: крок, удар кайлом, тятиву, скриню.
 * Він б'є не гравця, а місце, звідки почув. Тож від нього можна відійти навшпиньки, його можна обдурити чужим голосом або оглушити.
 */
public class Sightless extends HostileEntity {
    /** Сидить брилою, прислухається, йде на звук, мацає довкола, оглух, тримає когось біля вуха. */
    public static final int SITS = 0, LISTENS = 1, HUNTS = 2, FEELS = 3, DEAF = 4, HOLDS = 5;

    /** warn - скільки видно замах, rest - перепочинок потім. */
    public enum Trick {
        SLAM(20, 34, 1), SWEEP(15, 26, 0.75f), GRAB(13, 18, 0), ROCK(28, 60, 0.9f), CLICK(18, 14, 0), PELT(26, 46, 0.7f), RAKE(23, 42, 0.85f);

        public final int warn;
        final int rest;
        final float power;

        Trick(int warn, int rest, float power) {
            this.warn = warn;
            this.rest = rest;
            this.power = power;
        }
    }

    /** Зв'язки: почув раз - б'є кілька разів, і щоразу туди, звідки чути тепер. */
    private static final Trick[][] COMBOS = {{Trick.SLAM, Trick.SLAM, Trick.SWEEP}, {Trick.SWEEP, Trick.SLAM}, {Trick.SLAM, Trick.PELT}, {Trick.SWEEP, Trick.GRAB}, {Trick.PELT, Trick.SLAM, Trick.SWEEP}, {Trick.RAKE, Trick.SLAM}};
    /** Скільки блоків іде хвиля від цокання і за скільки тіків. */
    public static final float RING = 15;
    public static final int RING_TICKS = 18;
    /** Гучніше цього він глухне. */
    private static final float BOOM = 60;
    /** Скільки треба провисіти біля вуха, щоб він повірив, що там нікого. */
    public static final int STILL = 46;
    private static final int GRACE = 14;

    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Sightless.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Sightless.class, TrackedDataHandlerRegistry.INTEGER),
            TRICK = DataTracker.registerData(Sightless.class, TrackedDataHandlerRegistry.INTEGER);
    /** Наскільки насторожений і з якого боку чує. */
    private static final TrackedData<Float> ALERT = DataTracker.registerData(Sightless.class, TrackedDataHandlerRegistry.FLOAT), SIDE = DataTracker.registerData(Sightless.class, TrackedDataHandlerRegistry.FLOAT);

    /** Його вухо: приклав до каменю, цокнув язиком, і все живе довкола відгукнулося. */
    public static final Item EAR = Registry.register(Registries.ITEM, ShadowSelf.id("blind_ear"), new EarItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));

    private static AttachmentType<Long> last;
    private static final Set<Sightless> ALL = new HashSet<>();
    /** Хвилі від вуха в руках гравця. */
    private static final List<Wave> WAVES = new ArrayList<>();

    /** Для перевірки: сам не цокає. */
    public static boolean mute;

    private Trick trick = Trick.SLAM, wish;
    private Entity spared;
    private int spareTill, rest = 20, quiet, stuck, deaf, lured, hold, open, feel, clickIn = 140, roam = 60, idle, ringAt = -1;
    private Vec3d heard, home, ring, near;
    private ServerPlayerEntity held, marked;
    private boolean struggle, felt;
    private final Map<String, Integer> tricked = new HashMap<>();
    /** Хто скільки пробув поруч непоміченим і коли востаннє ворухнувся. */
    private final Map<UUID, Integer> past = new HashMap<>();
    private final Map<UUID, double[]> trail = new HashMap<>();
    private final Set<UUID> told = new HashSet<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private boolean winded;
    private long pelted = -9999;
    /** Кроки, які він чув останніми. */
    private final java.util.Deque<Object[]> steps = new java.util.ArrayDeque<>();

    public Sightless(EntityType<? extends Sightless> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 40;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 90)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 9)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.2);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("blind_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> noise(sender.getWorld(), sender.getPos(), 18, sender)); // хто балакає, того чути
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (!ALL.isEmpty() && s.getTicks() % 20 == 0) ALL.removeIf(Entity::isRemoved);
            WAVES.removeIf(w -> !w.tick());
        });
    }

    static void clear() {
        ALL.clear();
        WAVES.clear();
    }

    public static Sightless create(ServerWorld w, Vec3d at, float yaw, int level) {
        Sightless s = new Sightless(ModEntities.SIGHTLESS, w);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60 + level * 3.2);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + level * 0.16);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        s.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        s.setBodyYaw(yaw);
        s.setHeadYaw(yaw);
        s.home = at;
        w.spawnEntity(s);
        ALL.add(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, SITS);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(ALERT, 0f);
        b.add(SIDE, 0f);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public Trick trick() {
        return Trick.values()[MathHelper.clamp(dataTracker.get(TRICK), 0, Trick.values().length - 1)];
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left, Vec3d at) {
        dataTracker.set(STAGE, HUNTS);
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
        alert(1);
        side(at);
    }

    public float alert() {
        return dataTracker.get(ALERT);
    }

    private void alert(float v) {
        v = MathHelper.clamp(v, 0, 1);
        if (Math.abs(v - alert()) > 0.015f || v == 0 || v == 1) dataTracker.set(ALERT, v);
    }

    private void stage(int s) {
        if (s == stage()) return;
        dataTracker.set(STAGE, s);
        stuck = 0;
    }

    // ---- Де живе ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 47 || Wonder.off || d.level < 10 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (p.getAttachedOrElse(last, -9L) + 3 > day || w.isSkyVisible(p.getBlockPos().up()) || w.getDimension().hasSkyLight() && p.getY() > w.getSeaLevel() - 14 || !Wonder.may(p) || p.getRandom().nextInt(8) != 0) return;
        for (Sightless s : ALL) if (s.isAlive() && s.getWorld() == w && s.squaredDistanceTo(p) < 80 * 80) return;
        Vec3d at = place(p, w);
        if (at == null) return;
        p.setAttached(last, day);
        create(w, at, p.getRandom().nextInt(360), d.level);
    }

    /** Простора печера неподалік, але не на очах: спершу його чути. */
    private static Vec3d place(ServerPlayerEntity p, ServerWorld w) {
        for (int i = 0; i < 60; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 17 + p.getRandom().nextInt(12);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = p.getBlockY() + 5; y >= p.getBlockY() - 9; y--) {
                BlockPos b = new BlockPos(x, y, z);
                if (!w.getBlockState(b.down()).isSolidBlock(w, b.down()) || !w.getFluidState(b).isEmpty() || w.isSkyVisible(b.up(3))) continue;
                Vec3d at = Vec3d.ofBottomCenter(b);
                if (!w.isSpaceEmpty(new Box(at.x - 1.1, y + 0.05, at.z - 1.1, at.x + 1.1, y + 3.3, at.z + 1.1))) continue;
                int wide = 0;
                for (Direction q : Direction.Type.HORIZONTAL) if (w.isSpaceEmpty(new Box(at.x - 0.6, y + 1.1, at.z - 0.6, at.x + 0.6, y + 2.9, at.z + 0.6).offset(q.getOffsetX() * 3, 0, q.getOffsetZ() * 3))) wide++;
                if (wide < 2) continue;
                if (w.raycast(new RaycastContext(p.getEyePos(), at.add(0, 1.6, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS) continue;
                return at;
            }
        }
        return null;
    }

    // ---- Слух ----

    /** Усе, що в грі чує відлуння, чує і він, лише інакше: одне голосніше, інше тихше. */
    public static void event(ServerWorld w, RegistryEntry<GameEvent> e, Vec3d at, GameEvent.Emitter from) {
        Entity by = from.sourceEntity();
        if (ALL.isEmpty() && Hush.none() && !(by instanceof ServerPlayerEntity)) return;
        if (by != null && (by.isSpectator() || by.occludeVibrationSignals()) || by instanceof Sightless) return;
        BlockState on = from.affectedState();
        boolean soft = on != null && on.isIn(BlockTags.DAMPENS_VIBRATIONS);
        float loud = 0;
        if (e == GameEvent.STEP) loud = by == null || by.isSneaking() || soft || by instanceof PlayerEntity p && (Net.flags(p) & ShadowData.PUDDLE) != 0 ? 0 : by.isSprinting() ? 22 : 14;
        else if (e == GameEvent.HIT_GROUND) loud = by == null || by.isSneaking() && by.fallDistance < 3 || soft ? 0 : 17;
        else if (e == GameEvent.SWIM || e == GameEvent.SPLASH || e == GameEvent.FLAP) loud = 15;
        else if (e == GameEvent.BLOCK_DESTROY) loud = soft ? 0 : 27;
        else if (e == GameEvent.BLOCK_PLACE) loud = soft ? 0 : 18;
        else if (e == GameEvent.BLOCK_CHANGE) loud = w.getBlockState(BlockPos.ofFloored(at)).getBlock() instanceof BellBlock ? 70 : by == null ? 0 : 15; // сніг, що тане, і трава, що росте, не шумлять
        else if (e == GameEvent.EXPLODE || e == GameEvent.LIGHTNING_STRIKE || e == GameEvent.INSTRUMENT_PLAY) loud = 70;
        else if (e == GameEvent.NOTE_BLOCK_PLAY || e == GameEvent.JUKEBOX_PLAY) loud = 34;
        else if (e == GameEvent.PROJECTILE_SHOOT) loud = 20;
        else if (e == GameEvent.PROJECTILE_LAND) loud = 24;
        else if (e == GameEvent.CONTAINER_OPEN || e == GameEvent.CONTAINER_CLOSE || e == GameEvent.BLOCK_OPEN || e == GameEvent.BLOCK_CLOSE || e == GameEvent.BLOCK_ACTIVATE || e == GameEvent.BLOCK_DEACTIVATE) loud = 18;
        else if (e == GameEvent.ENTITY_DAMAGE || e == GameEvent.ENTITY_DIE || e == GameEvent.ENTITY_ACTION) loud = 18;
        else if (e == GameEvent.EAT || e == GameEvent.DRINK || e == GameEvent.EQUIP || e == GameEvent.ITEM_INTERACT_FINISH) loud = 9;
        else if (e == GameEvent.PRIME_FUSE) loud = 24;
        if (loud <= 0) return;
        what = e;
        noise(w, at, loud, by);
    }

    private static RegistryEntry<GameEvent> what;
    private final List<String> ear = new ArrayList<>();

    /** Останнє, що він почув: для перевірки в грі. */
    public String ear() {
        return String.join(", ", ear);
    }

    /** Пролунало. loud - за скільки блоків це ще чути. */
    public static void noise(World w, Vec3d at, float loud, Entity by) {
        if (w.isClient) return;
        Hush.noise(w, at, loud, by);
        if (ALL.isEmpty()) return;
        for (Sightless s : new ArrayList<>(ALL)) if (s.getWorld() == w && s.isAlive() && s != by) s.hear(at, loud, by);
    }

    /** Чи є він десь тут, живий і не сплячий. */
    static boolean near(PlayerEntity p) {
        for (Sightless s : ALL) if (s.getWorld() == p.getWorld() && s.isAlive() && s.stage() != SITS && s.squaredDistanceTo(p) < 34 * 34) return true;
        return false;
    }

    private void hear(Vec3d at, float loud, Entity by) {
        if (by != null && by == spared && age < spareTill && loud < 26) return; // щойно сам поставив його на землю
        if (by instanceof PlayerEntity p && p.isCreative() && loud < BOOM) return;
        if (stage() == HOLDS) {
            if (by == held) {
                if (hold > GRACE) struggle = true;
                return;
            }
            if (loud < 30) return;
        }
        double far = at.distanceTo(getPos());
        float keen = stage() == SITS ? 0.62f : getNavigation().isIdle() ? 1 : 0.72f; // поки йде сам, за власними кроками чує гірше
        if (by != null && !(by instanceof PlayerEntity)) keen *= 0.45f;
        float reach = loud * keen;
        if (far > reach) return;
        if (loud >= BOOM && far < 28) {
            deafen(at, by);
            return;
        }
        if (stage() == DEAF || lured > 0 && loud < BOOM) return; // пішов на голос, і дрібне шарудіння його вже не обходить
        float k = (float) (1 - far / reach), more = MathHelper.clamp(0.14f + 0.055f * loud * k, 0.12f, 1);
        alert(alert() + more);
        ear.add((what == null ? "skill" : what.getIdAsString()) + "/" + (by == null ? "-" : by.getType().getUntranslatedName()) + "@" + age);
        if (ear.size() > 8) ear.removeFirst();
        what = null;
        quiet = 0;
        double miss = (1 - k) * 2.2;
        heard = at.add((random.nextDouble() - 0.5) * miss, 0, (random.nextDouble() - 0.5) * miss);
        near = null;
        side(at);
        if (by instanceof PlayerEntity && (steps.isEmpty() || ((Vec3d) steps.getLast()[0]).squaredDistanceTo(at) > 1.2)) {
            steps.add(new Object[]{at, age});
            if (steps.size() > 6) steps.poll();
        }
        if (by instanceof ServerPlayerEntity p) past.put(p.getUuid(), Math.min(0, past.getOrDefault(p.getUuid(), 0)));
        if (windup() == 0 && stage() != HOLDS && stage() != SITS && alert() > 0.6f) hunt(by);
    }

    private void side(Vec3d at) {
        dataTracker.set(SIDE, MathHelper.wrapDegrees((float) Math.toDegrees(MathHelper.atan2(-(at.x - getX()), at.z - getZ()))));
    }

    /** Звідки чує, градусами світу. */
    public float side() {
        return dataTracker.get(SIDE);
    }

    private void hunt(Entity by) {
        if (stage() == HUNTS) return;
        if (stage() == HOLDS) drop(false);
        stage(HUNTS);
        feel = 0;
        playSound(SoundEvents.ENTITY_WARDEN_LISTENING_ANGRY, 2, 0.62f);
        if (by instanceof ServerPlayerEntity p) ShadowLogic.say(p, "blind_heard");
    }

    private void deafen(Vec3d at, Entity by) {
        if (stage() == HOLDS) drop(false);
        plan.clear();
        winded = false;
        mind.breaks();
        side(at);
        stage(DEAF);
        deaf = 130;
        lured = 0;
        dataTracker.set(WINDUP, 0);
        getNavigation().stop();
        alert(1);
        playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.6f, 0.55f);
        for (PlayerEntity p : getWorld().getPlayers()) if (p instanceof ServerPlayerEntity s && s.squaredDistanceTo(this) < 32 * 32) ShadowLogic.say(s, "blind_deaf");
    }

    /** Чужий голос. Двічі той самий він ще поважає, а втретє вже знає, хто це. */
    static int voice(ServerPlayerEntity p, Echoes.Voice v, Vec3d at) {
        Hush.noise(p.getWorld(), at, v == Echoes.Voice.WARDEN || v == Echoes.Voice.GHAST ? 62 : 34, p);
        int n = 0;
        for (Sightless s : new ArrayList<>(ALL)) {
            if (!s.isAlive() || s.getWorld() != p.getWorld() || s.squaredDistanceTo(at) > 44 * 44 || s.stage() == DEAF) continue;
            n++;
            if (v == Echoes.Voice.WARDEN || v == Echoes.Voice.GHAST) {
                s.deafen(at, p);
                continue;
            }
            if (s.tricked.merge(v.name(), 1, Integer::sum) > 2) {
                n--;
                ShadowLogic.say(p, "blind_knows");
                continue;
            }
            if (s.stage() == HOLDS) s.drop(false);
            s.dataTracker.set(WINDUP, 0);
            s.plan.clear();
            s.winded = false;
            s.mind.breaks();
            s.alert(1);
            s.heard = at;
            s.near = null;
            s.quiet = 0;
            s.lured = 260;
            s.feel = 0;
            s.side(at);
            s.stage(HUNTS);
            s.playSound(SoundEvents.ENTITY_WARDEN_LISTENING, 2, 0.6f);
            Lore.open(p, Lore.Page.BLIND);
            ua.shadowself.Path.done(p, ua.shadowself.Path.BLIND_FOOL);
        }
        return n;
    }

    // ---- Розум ----

    /** Замовити прийом: для перевірки. */
    public void wish(Trick t, Vec3d at) {
        wish = t;
        heard = at;
        rest = 0;
        if (stage() != HUNTS) stage(HUNTS);
        alert(1);
        quiet = 0;
    }

    public void wake() {
        if (stage() == SITS) rise();
    }

    public Vec3d heard() {
        return heard;
    }

    private void rise() {
        stage(LISTENS);
        rest = 26;
        roam = 80;
        playSound(SoundEvents.ENTITY_RAVAGER_AMBIENT, 1.8f, 0.5f);
        dust(getPos(), 26, 0.9);
    }

    private void dust(Vec3d at, int n, double wide) {
        ServerWorld w = (ServerWorld) getWorld();
        BlockState s = w.getBlockState(BlockPos.ofFloored(at.x, at.y - 0.3, at.z));
        if (!s.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), at.x, at.y + 0.15, at.z, n, wide, 0.1, wide, 0.12);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        ALL.add(this);
        if (home == null) home = getPos();
        PlayerEntity close = w.getClosestPlayer(getX(), getY(), getZ(), 64, e -> e instanceof PlayerEntity p && !p.isSpectator() && p.isAlive());
        idle = close == null ? idle + 1 : 0;
        if (idle > 20 * 50) {
            discard();
            return;
        }
        watch(w);
        if (ringAt >= 0) wave(w);
        if (lured > 0) lured--;
        if (open > 0) open--;
        if (rest > 0) rest--;
        mind.tick();
        quiet++;
        if (quiet > 26 && stage() != DEAF && stage() != HOLDS) alert(alert() - (lured > 0 ? 0 : 0.0065f));
        if (age % 74 == 0 && stage() != DEAF && stage() != HOLDS) playSound(SoundEvents.ENTITY_RAVAGER_AMBIENT, stage() == SITS ? 0.9f : 1.3f, 0.45f + random.nextFloat() * 0.08f);
        if (stage() == HOLDS) {
            holding(w);
            return;
        }
        if (stage() == DEAF) {
            getNavigation().stop();
            if (deaf % 22 == 0) playSound(SoundEvents.ENTITY_RAVAGER_STUNNED, 1.2f, 0.6f);
            if (--deaf <= 0) {
                alert(0.35f);
                stage(LISTENS);
                heard = null;
                rest = 20;
            }
            return;
        }
        if (windup() > 0) {
            windup(w);
            return;
        }
        if (!plan.isEmpty()) {
            getNavigation().stop();
            if (heard != null && quiet < 24) turn(heard, 22); // чує тебе й посеред зв'язки: стій тихо, і наступний удар піде повз
            if (rest > 0) return;
            begin(plan.poll());
            dataTracker.set(WINDUP, Math.max(10, Math.round(trick.warn * 0.72f)));
            return;
        }
        if (winded) {
            winded = false;
            mind.tires(Wits.BREATH + 14);
            rest = Math.max(rest, 46);
            open = Math.max(open, 46);
            playSound(SoundEvents.ENTITY_RAVAGER_STUNNED, 1.1f, 0.5f);
        }
        touch(w);
        switch (stage()) {
            case SITS -> {
                getNavigation().stop();
                if (alert() > 0.5f || heard != null && quiet == 0 && alert() > 0.42f) rise();
            }
            case LISTENS -> listens(w);
            case HUNTS -> hunts(w);
            case FEELS -> feels(w);
        }
    }

    private void listens(ServerWorld w) {
        if (heard != null && quiet < 60) {
            getNavigation().stop();
            getLookControl().lookAt(heard.x, heard.y + 1, heard.z, 7, 10);
            if (quiet > 6) turn(heard, 3.2f);
            if (alert() > 0.6f && rest <= 0) {
                hunt(null);
                return;
            }
        }
        if (rest > 0) return;
        if (--clickIn <= 0) {
            clickIn = 200 + random.nextInt(110);
            boolean any = false;
            for (PlayerEntity p : w.getPlayers()) any |= p.squaredDistanceTo(this) < 20 * 20 && !p.isSpectator();
            if (any && !mute) {
                begin(Trick.CLICK);
                return;
            }
        }
        if (quiet < 60) return;
        if (quiet > 20 * 75 && squaredDistanceTo(home) < 6) {
            stage(SITS);
            alert(0);
            heard = null;
            tricked.clear();
            return;
        }
        if (--roam <= 0) { // поволі бродить довкола лігва й часто стає послухати
            roam = 90 + random.nextInt(110);
            Vec3d to = quiet > 20 * 55 || squaredDistanceTo(home) > 16 * 16 ? home : home.add((random.nextDouble() - 0.5) * 18, 0, (random.nextDouble() - 0.5) * 18);
            getNavigation().startMovingTo(to.x, to.y, to.z, 0.62);
        }
    }

    private void hunts(ServerWorld w) {
        if (heard == null) {
            stage(LISTENS);
            return;
        }
        double dx = heard.x - getX(), dz = heard.z - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        getLookControl().lookAt(heard.x, heard.y + 0.6, heard.z, 20, 20);
        boolean level = Math.abs(heard.y - getY()) < 2.6;
        if (flat < (wish == Trick.ROCK || wish == Trick.RAKE ? 14 : 2.9) && level || flat < 1.2) {
            getNavigation().stop();
            if (turn(heard, 16) > 22 || rest > 0) return;
            Trick t = wish != null ? wish : lured > 0 ? null : quiet > 34 || flat < 1.5 && random.nextInt(4) == 0 ? Trick.GRAB : random.nextInt(3) == 0 ? Trick.SWEEP : Trick.SLAM;
            boolean asked = wish != null;
            wish = null;
            if (t == Trick.SLAM && !asked && Wits.level(this) > 0 && steps.size() > 2 && w.getTime() - pelted > 340 && random.nextInt(3) == 0) t = Trick.PELT;
            else if (t == Trick.SLAM && !asked && Wits.level(this) > 0 && random.nextInt(4) == 0) t = Trick.RAKE;
            if (t == null) { // на чужий голос іде не бити, а шукати
                stage(FEELS);
                feel = Math.max(90, lured);
            } else {
                begin(t);
                if (!asked) combo(t);
            }
            return;
        }
        if (Wits.level(this) > 0 && flat > 5 && flat < 16 && rest <= 0 && lured == 0 && steps.size() > 2 && quiet < 10 && w.getTime() - pelted > 260 && random.nextInt(30) == 0) { // тікаєш гучно: твої ж кроки й обваляться
            begin(Trick.PELT);
            return;
        }
        if (Wits.level(this) > 0 && level && flat > 3.4 && flat < 10 && rest <= 0 && lured == 0 && quiet < 24 && turn(heard, 4) < 12 && random.nextInt(34) == 0) { // ще не дійшов, але вже чує, де ти
            begin(Trick.RAKE);
            return;
        }
        if (age % 7 == 0 || getNavigation().isIdle()) {
            Path way = getNavigation().findPathTo(heard.x, heard.y, heard.z, 1);
            boolean go = way != null && getNavigation().startMovingAlong(way, lured > 0 ? 1.0 : 1.18);
            boolean reach = way != null && way.reachesTarget();
            stuck = go && reach || getVelocity().horizontalLengthSquared() > 0.002 ? 0 : stuck + 7;
        }
        if (stuck > 40) { // туди йому не пролізти: або кидає камінь, або лише нюхає повітря
            stuck = 0;
            if (flat > 4 && flat < 24 && lured == 0 && clear(heard)) begin(Trick.ROCK);
            else {
                stage(FEELS);
                feel = 60;
            }
            return;
        }
        if (quiet > 240) stage(LISTENS);
    }

    private boolean clear(Vec3d to) {
        return getWorld().raycast(new RaycastContext(getPos().add(0, 2.6, 0), to.add(0, 0.7, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Мацає там, де щойно було чути. Навшпиньки ще можна вислизнути. */
    private void feels(ServerWorld w) {
        if (--feel <= 0) {
            stage(LISTENS);
            alert(Math.min(alert(), 0.3f));
            if (lured > 0) lured = 0;
            roam = 70;
            clickIn = Math.min(clickIn, 60);
            return;
        }
        if (lured == 0 && quiet == 1 && alert() > 0.6f && rest <= 0) {
            stage(HUNTS);
            return;
        }
        if (heard != null && feel % 26 == 0) {
            near = heard.add((random.nextDouble() - 0.5) * 3.4, 0, (random.nextDouble() - 0.5) * 3.4);
            getNavigation().startMovingTo(near.x, near.y, near.z, 0.5);
        }
        if (near != null) turn(near, 4);
        if (feel % 9 == 0) playSound(SoundEvents.BLOCK_GRAVEL_HIT, 0.8f, 0.6f);
        if (feel % 8 != 0 || rest > 0) return;
        LivingEntity t = under(w, 1.5);
        if (t == null) return;
        heard = t.getPos();
        if (t instanceof PlayerEntity) begin(Trick.GRAB);
        else begin(Trick.SLAM);
    }

    /** Хто просто під руками. */
    private LivingEntity under(ServerWorld w, double wide) {
        Vec3d at = front(1.7);
        LivingEntity best = null;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, Box.of(at.add(0, 0.9, 0), wide * 2, 2.4, wide * 2), e -> prey(e) && e.squaredDistanceTo(at.x, e.getY(), at.z) < wide * wide)) if (best == null || e instanceof PlayerEntity) best = e;
        return best;
    }

    private boolean prey(LivingEntity e) {
        return e != this && e.isAlive() && !e.isSpectator() && !(e instanceof Sightless) && !(e instanceof PlayerEntity p && p.isCreative());
    }

    private Vec3d front(double far) {
        return getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(far));
    }

    /** Хто сам у нього врізався, того й чути не треба. */
    private void touch(ServerWorld w) {
        if (age % 4 != 0 || lured > 0) return;
        for (PlayerEntity p : w.getPlayers()) {
            if (!prey(p) || !p.getBoundingBox().intersects(getBoundingBox().expand(0.12))) continue;
            alert(1);
            heard = p.getPos();
            quiet = 0;
            side(heard);
            if (stage() == SITS) rise();
            else hunt(p);
            return;
        }
    }

    /** Довертає тулуб; повертає, скільки градусів ще лишилось. */
    private float turn(Vec3d to, float speed) {
        float want = (float) Math.toDegrees(MathHelper.atan2(-(to.x - getX()), to.z - getZ())), off = MathHelper.wrapDegrees(want - bodyYaw);
        if (to.squaredDistanceTo(getX(), to.y, getZ()) < 0.2) return 0;
        float yaw = bodyYaw + MathHelper.clamp(off, -speed, speed);
        setYaw(yaw);
        setBodyYaw(yaw);
        return Math.max(0, Math.abs(off) - speed);
    }

    private void combo(Trick first) {
        if (random.nextFloat() > Wits.eager(this, 0)) return;
        List<Trick[]> can = new ArrayList<>();
        for (Trick[] c : COMBOS) if (c[0] == first) can.add(c);
        if (!can.isEmpty()) plays(can.get(random.nextInt(can.size())));
    }

    private void plays(Trick[] c) {
        plan.clear();
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        winded = true;
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i, Vec3d at) {
        heard = at;
        alert(1);
        stage(HUNTS);
        Trick[] c = COMBOS[i % COMBOS.length];
        begin(c[0]);
        plays(c);
    }

    public boolean gasps() {
        return mind.spent();
    }

    /** Стеля сиплеться на кожен крок, який він чув, і на той, що мав би бути наступним. */
    private void pelt(ServerWorld w) {
        pelted = w.getTime();
        List<Vec3d> spots = new ArrayList<>();
        Vec3d a = null, b = null;
        for (Object[] s : steps) {
            if (age - (int) s[1] > 130) continue;
            a = b;
            b = (Vec3d) s[0];
            spots.add(b);
        }
        if (a != null) spots.add(b.add(b.subtract(a).multiply(1, 0, 1)));
        if (spots.isEmpty() && heard != null) spots.add(heard);
        steps.clear();
        Vec3d at = front(2.1);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at.add(0, 0.05, 0), 5.5f, 0, 16));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_SHAKE, at, 0.7f, 0, 16));
        playSound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.8f, 0.5f);
        float power = power();
        for (int i = 0; i < spots.size(); i++) {
            Vec3d on = Skills.ground(w, spots.get(i));
            int when = 8 + i * 5;
            ShadowTasks.run(t -> {
                if (isRemoved()) return false;
                if (t == Math.max(0, when - 8)) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, on, 1.5f, 0, 26));
                if (t < when) {
                    if (t % 4 == 0) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.FALLING_DUST, net.minecraft.block.Blocks.DEEPSLATE.getDefaultState()), on.x, on.y + 3.2, on.z, 4, 0.5, 0.2, 0.5, 0);
                    return true;
                }
                Boulder.fall(this, on, power);
                return false;
            });
        }
    }

    private void begin(Trick t) {
        trick = t;
        dataTracker.set(TRICK, t.ordinal());
        dataTracker.set(WINDUP, t.warn);
        getNavigation().stop();
        playSound(t == Trick.CLICK ? SoundEvents.ENTITY_WARDEN_LISTENING : SoundEvents.ENTITY_RAVAGER_ROAR, t == Trick.CLICK ? 1.6f : 0.9f, t == Trick.CLICK ? 0.8f : 0.7f);
    }

    private void windup(ServerWorld w) {
        getNavigation().stop();
        int left = windup() - 1;
        if (trick != Trick.CLICK && heard != null && left > 7) turn(heard, trick == Trick.ROCK ? 14 : 5);
        if (trick == Trick.ROCK && left == 18) {
            dust(front(1.6), 18, 0.4);
            playSound(SoundEvents.BLOCK_DEEPSLATE_BREAK, 1.6f, 0.6f);
        }
        dataTracker.set(WINDUP, left);
        if (left == 0) act(w);
    }

    private float power() {
        return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * trick.power;
    }

    private void act(ServerWorld w) {
        rest = Wits.rest(this, trick.rest);
        mind.next();
        if (!plan.isEmpty()) rest = trick == Trick.SLAM ? 12 : 6;
        boolean hit = false;
        switch (trick) {
            case SLAM -> {
                Vec3d at = front(2.1);
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, Box.of(at.add(0, 1, 0), 6, 4, 6), this::prey)) {
                    double far = Math.sqrt(e.squaredDistanceTo(at.x, e.getY(), at.z));
                    if (far > 2.5 || Math.abs(e.getY() - at.y) > 1.9 || !e.isOnGround() && e.getY() - at.y > 1.1) continue; // від хвилі можна підстрибнути
                    hit |= strike(e, power() * (far < 1.4 ? 1 : 0.6f), e.getPos().subtract(at), 0.9);
                }
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at.add(0, 0.05, 0), 2.7f, 0, 12));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SHAKE, at, 0.5f, 0, 10));
                dust(at, 46, 0.9);
                playSound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.8f, 0.6f);
                open = 22; // кулаки ще в камені
            }
            case SWEEP -> {
                Vec3d look = Vec3d.fromPolar(0, bodyYaw), way = look.rotateY(MathHelper.HALF_PI);
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(3.6, 0.6, 3.6), this::prey)) {
                    Vec3d to = e.getPos().subtract(getPos()).multiply(1, 0, 1);
                    if (to.length() > 3.9 || to.length() > 0.8 && to.normalize().dotProduct(look) < 0.12) continue;
                    hit |= strike(e, power(), way.add(look.multiply(0.4)), 1.3);
                }
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.5f);
            }
            case GRAB -> {
                LivingEntity t = under(w, 1.75);
                if (t instanceof ServerPlayerEntity p && take(p)) return;
                if (t != null && !(t instanceof PlayerEntity)) hit = strike(t, power() + 4, t.getPos().subtract(getPos()), 0.8);
                playSound(SoundEvents.BLOCK_GRAVEL_BREAK, 1.2f, 0.6f);
            }
            case PELT -> pelt(w);
            case RAKE -> { // обидва кулаки в підлогу, і тріщини біжать віялом. Між ними можна стояти
                Vec3d at = front(1.4);
                float power = power();
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at.add(0, 0.05, 0), 2.7f, 0, 12));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SHAKE, at, 0.6f, 0, 12));
                dust(at, 46, 0.9);
                playSound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.8f, 0.55f);
                Blows.rake(this, at, bodyYaw, 5, 27, 8, 0, e -> strike(e, power, e.getPos().subtract(at), 0.8));
                open = 22;
            }
            case ROCK -> {
                if (heard != null) Boulder.hurl(this, handAt(true), heard, power());
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.6f, 0.5f);
            }
            case CLICK -> {
                ring = getPos().add(0, 0.1, 0);
                ringAt = 0;
                felt = false;
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, ring, RING, 4, RING_TICKS));
                playSound(SoundEvents.BLOCK_SCULK_SENSOR_CLICKING, 3, 0.55f);
                return;
            }
        }
        stage(FEELS);
        feel = hit ? 34 : 66;
        near = heard;
    }

    private boolean strike(LivingEntity e, float amount, Vec3d away, double push) {
        if (!e.damage(getDamageSources().mobAttack(this), amount)) return false;
        Vec3d v = away.multiply(1, 0, 1).lengthSquared() < 0.01 ? Vec3d.fromPolar(0, bodyYaw) : away.multiply(1, 0, 1).normalize();
        e.addVelocity(v.x * push * 0.6, 0.32, v.z * push * 0.6);
        e.velocityModified = true;
        return true;
    }

    // ---- Цокання ----

    /** Де зараз край хвилі. Той самий закон, що й у малюнка. */
    public static float ringAt(float ticks, float size, int all) {
        float k = MathHelper.clamp(ticks / all, 0, 1);
        return 0.4f + size * (1 - (1 - k) * (1 - k));
    }

    private void watch(ServerWorld w) {
        for (PlayerEntity p : w.getPlayers()) {
            if (p.squaredDistanceTo(this) > 28 * 28) {
                trail.remove(p.getUuid());
                continue;
            }
            double[] t = trail.computeIfAbsent(p.getUuid(), k -> new double[]{p.getX(), p.getY(), p.getZ(), -100});
            if (Math.abs(p.getX() - t[0]) + Math.abs(p.getY() - t[1]) + Math.abs(p.getZ() - t[2]) > 0.02) t[3] = age;
            t[0] = p.getX();
            t[1] = p.getY();
            t[2] = p.getZ();
            if (!(p instanceof ServerPlayerEntity s) || !prey(s)) continue;
            boolean up = stage() != SITS && stage() != DEAF && stage() != HOLDS;
            if (up && s.squaredDistanceTo(this) < 14 * 14 && told.add(s.getUuid())) { // перша зустріч
                Lore.open(s, Lore.Page.BLIND);
                Lore.say(s, Lore.Line.BLIND);
                ShadowLogic.say(s, "blind_near");
            }
            if (stage() == SITS && age % 20 == 0 && s.squaredDistanceTo(this) < 12 * 12 && told.add(new UUID(s.getUuid().getMostSignificantBits(), 7))) ShadowLogic.say(s, "blind_sleeps");
            if (up && age % 10 == 0 && s.getHealth() < s.getMaxHealth() * 0.35f && s.squaredDistanceTo(this) < 9 && lured == 0) hear(s.getPos(), 16, s); // серце калатає надто голосно
            // Проскочити під самим носом
            if (up && s.squaredDistanceTo(this) < 64 && !(stage() == HUNTS && lured == 0)) {
                int n = past.merge(s.getUuid(), 1, Integer::sum);
                if (n == 110) {
                    ShadowLogic.say(s, "blind_past");
                    ShadowLogic.task(s, "blind_past", 0.12f);
                    ua.shadowself.Path.done(s, ua.shadowself.Path.BLIND);
                    Lore.open(s, Lore.Page.BLIND);
                }
            }
        }
    }

    private boolean moved(PlayerEntity p) {
        double[] t = trail.get(p.getUuid());
        return t != null && age - t[3] <= 3;
    }

    private void wave(ServerWorld w) {
        float from = ringAt(ringAt, RING, RING_TICKS), to = ringAt(++ringAt, RING, RING_TICKS);
        for (PlayerEntity p : w.getPlayers()) {
            if (!prey(p) || !(p instanceof ServerPlayerEntity s)) continue;
            double far = Math.sqrt(p.squaredDistanceTo(ring.x, p.getY(), ring.z));
            if (far < from || far >= to || Math.abs(p.getY() - ring.y) > 7 || (Net.flags(p) & ShadowData.PUDDLE) != 0) continue;
            if (w.raycast(new RaycastContext(getEyePos(), p.getEyePos(), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() != HitResult.Type.MISS) continue; // за рогом тихо
            if (moved(p)) {
                felt = true;
                alert(1);
                heard = p.getPos();
                quiet = 0;
                side(heard);
                ShadowLogic.say(s, "blind_felt");
                playSound(SoundEvents.ENTITY_WARDEN_LISTENING_ANGRY, 2, 0.62f);
                stage(HUNTS);
                rest = 0;
            } else ShadowLogic.say(s, "blind_still");
        }
        if (ringAt >= RING_TICKS) ringAt = -1;
    }

    // ---- Біля вуха ----

    public Entity held() {
        return getFirstPassenger();
    }

    private boolean take(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (d.has(ShadowData.PUDDLE | ShadowData.SPIRIT) || Abyss.within(p)) { // рідину не втримаєш
            ShadowLogic.say(p, "blind_slip");
            return false;
        }
        p.stopRiding();
        if (!p.startRiding(this, true)) return false;
        held = p;
        marked = null;
        hold = 0;
        struggle = false;
        stage(HOLDS);
        p.damage(getDamageSources().mobAttack(this), 2);
        playSound(SoundEvents.ENTITY_RAVAGER_ATTACK, 1.4f, 0.6f);
        return true;
    }

    private void holding(ServerWorld w) {
        getNavigation().stop();
        ServerPlayerEntity p = held;
        if (p == null || p.getVehicle() != this || !p.isAlive() || p.isDisconnected()) {
            held = null;
            stage(FEELS);
            feel = 50;
            return;
        }
        hold++;
        if (Wits.level(this) > 0 && hold > 10 && hold < GRACE + STILL) { // хтось із своїх поворухнувся поруч: оце тобі відповідь
            if (marked == null) for (ServerPlayerEntity o : Wits.party(this, 14)) {
                if (o == p || o.squaredDistanceTo(this) < 6 || !moved(o) || o.isSneaking() || !clear(o.getPos())) continue;
                marked = o;
                hold = Math.min(hold, GRACE + STILL - 20);
                playSound(SoundEvents.ENTITY_WARDEN_LISTENING_ANGRY, 1.6f, 0.7f);
                break;
            }
            if (marked != null && (!marked.isAlive() || marked.getWorld() != w || marked.squaredDistanceTo(this) > 20 * 20)) marked = null;
            if (marked != null && turn(marked.getPos(), 13) < 8) {
                fling(w, p, marked);
                return;
            }
        }
        if (hold == 4) ShadowLogic.say(p, "blind_freeze"); // гра щойно підказувала, як злізти
        alert(0.55f + 0.3f * MathHelper.sin(hold * 0.35f));
        if (hold % 12 == 0) playSound(SoundEvents.ENTITY_WARDEN_LISTENING, 1.2f, 0.7f);
        if (ShadowData.get(p).has(ShadowData.PUDDLE)) {
            drop(false);
            ShadowLogic.say(p, "blind_slip");
            return;
        }
        if (hold > GRACE) struggle |= p.forwardSpeed != 0 || p.sidewaysSpeed != 0 || p.handSwinging || p.isUsingItem();
        if (struggle) {
            Vec3d way = Vec3d.fromPolar(0, bodyYaw);
            drop(false);
            trick = Trick.SLAM;
            p.timeUntilRegen = 0;
            p.damage(getDamageSources().mobAttack(this), power() * 1.35f);
            p.setVelocity(way.x * 1.15, 0.55, way.z * 1.15);
            p.velocityModified = true;
            playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.6f, 0.6f);
            ShadowLogic.say(p, "blind_crush");
            rest = 40;
            return;
        }
        if (hold >= GRACE + STILL) { // нікого. Ставить на землю й іде далі
            drop(true);
            ShadowLogic.say(p, "blind_put");
            ShadowLogic.task(p, "blind_past", 0.12f);
            ua.shadowself.Path.done(p, ua.shadowself.Path.BLIND);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, 3, false, false));
        }
    }

    /** Кидає того, кого тримав, у того, кого почув. */
    private void fling(ServerWorld w, ServerPlayerEntity p, ServerPlayerEntity at) {
        drop(false);
        trick = Trick.ROCK;
        playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.6f, 0.7f);
        ShadowLogic.say(p, "blind_flung");
        rest = 40;
        Blows.toss(this, p, at, power() * 0.8f);
    }

    private void drop(boolean gently) {
        ServerPlayerEntity p = held;
        held = null;
        if (p != null && p.getVehicle() == this) {
            p.stopRiding();
            Vec3d at = front(1.9);
            if (getWorld().isSpaceEmpty(p, p.getDimensions(p.getPose()).getBoxAt(at))) p.requestTeleport(at.x, at.y, at.z);
        }
        if (gently) {
            spared = p;
            spareTill = age + 50;
            stage(LISTENS);
            alert(0);
            heard = null;
            quiet = 300;
            roam = 6;
            rest = 50;
            clickIn = 260;
            home = home == null ? getPos() : home;
        } else {
            stage(FEELS);
            feel = 40;
        }
    }

    /** Де його кулак: right - той, що тримає й кидає. */
    public Vec3d handAt(boolean right) {
        Vec3d f = Vec3d.fromPolar(0, bodyYaw), left = f.rotateY(MathHelper.HALF_PI);
        return getPos().add(f.multiply(1.5)).add(left.multiply(right ? -1.45 : 1.45)).add(0, 2.45, 0);
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        Vec3d at = handAt(true);
        updater.accept(passenger, at.x, at.y - 1.25, at.z);
        if (passenger instanceof LivingEntity l && getWorld().isClient) l.bodyYaw = bodyYaw + 150;
    }

    @Override
    public boolean shouldDismountUnderwater() {
        return false;
    }

    // ---- Біль ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isIn(DamageTypeTags.IS_FALL)) return false;
        ServerPlayerEntity p = source.getAttacker() instanceof ServerPlayerEntity s ? s : null;
        boolean unaware = p != null && (stage() == SITS || stage() == LISTENS && alert() < 0.3f && windup() == 0 || lured > 0 && stage() == FEELS);
        float k = unaware ? 2.6f : stage() == DEAF ? 1.7f : open > 0 ? 1.15f : 0.55f;
        boolean done = super.damage(source, mind.hurts(amount * k));
        if (!done) return false;
        ServerWorld w = (ServerWorld) getWorld();
        Vec3d at = getPos().add(0, 1.7, 0);
        if (k < 1) {
            w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, net.minecraft.block.Blocks.DEEPSLATE.getDefaultState()), at.x, at.y, at.z, 9, 0.6, 0.6, 0.6, 0.08);
            playSound(SoundEvents.BLOCK_DEEPSLATE_BREAK, 0.9f, 0.75f);
        } else w.spawnParticles(ModParticles.DROP, at.x, at.y, at.z, unaware ? 30 : 14, 0.6, 0.6, 0.6, 0.16);
        if (p == null || !isAlive()) return true;
        if (unaware) {
            ShadowLogic.say(p, "blind_ear");
            ShadowLogic.sound(this, ModSounds.BURST, 0.8f);
        } else if (k < 1 && told.add(new UUID(p.getUuid().getMostSignificantBits(), 9))) ShadowLogic.say(p, "blind_crust");
        if (held == p) struggle = true;
        else if (stage() != DEAF) {
            lured = 0;
            alert(1);
            quiet = 0;
            boolean hand = source.getSource() == p;
            Vec3d to = p.getPos().subtract(getPos());
            heard = hand || to.length() < 9 ? p.getPos() : getPos().add(to.multiply(0.6));
            side(p.getPos());
            if (stage() == SITS) rise();
            if (windup() == 0) stage(HUNTS);
        }
        return true;
    }

    @Override
    public void onDeath(DamageSource source) {
        if (held != null) drop(false);
        super.onDeath(source);
        if (!(getWorld() instanceof ServerWorld)) return;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 2.4f, 0, 60));
        dust(getPos(), 60, 1.2);
        playSound(SoundEvents.ENTITY_RAVAGER_DEATH, 1.6f, 0.5f);
        if (!(source.getAttacker() instanceof ServerPlayerEntity p)) return;
        ShadowLogic.say(p, "blind_dead");
        ShadowLogic.task(p, "blind", 0.3f);
        Lore.open(p, Lore.Page.BLIND);
        ua.shadowself.Path.done(p, ua.shadowself.Path.BLIND);
    }

    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        if (!causedByPlayer) return;
        dropStack(new ItemStack(ModItems.ESSENCE, 6 + random.nextInt(5)));
        dropStack(new ItemStack(ModItems.DARK_MATTER, 1 + random.nextInt(2)));
        dropStack(new ItemStack(EAR));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_RAVAGER_HURT;
    }

    @Override
    public float getSoundPitch() {
        return 0.55f + random.nextFloat() * 0.1f;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_RAVAGER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ENTITY_RAVAGER_STEP, stage() == HUNTS ? 1.7f : 1, 0.6f + random.nextFloat() * 0.1f);
        if (stage() == HUNTS) dust(getPos(), 6, 0.5);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return effect.getEffectType() == ModEffects.BOUND || effect.getEffectType() == StatusEffects.GLOWING;
    }

    /** Ззаду він не дивиться, та й спереду теж: ніхто йому не ціль. */
    @Override
    public boolean canTarget(LivingEntity target) {
        return false;
    }

    // ---- Вигляд ----

    private final float[] mood = new float[11], was = new float[11];
    /** Скільки тіків минуло від удару. */
    public int since = 100;

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, was[i], mood[i]);
    }

    private void lean(int i, float to, float k) {
        mood[i] += (to - mood[i]) * k;
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, was, 0, mood.length);
        int s = stage(), left = windup();
        Trick t = trick();
        since = left > 0 ? 0 : since + 1;
        float off = MathHelper.wrapDegrees(side() - bodyYaw), keen = 0.35f + 0.65f * alert();
        lean(0, s == SITS ? 1 : 0, 0.1f);
        // Те вухо, що ближче до звуку, розгортається ширше
        lean(1, s == DEAF ? 0 : MathHelper.clamp(keen * (off > 25 ? 0.25f : off < -25 ? 1.1f : 0.85f), 0, 1), 0.22f);
        lean(2, s == DEAF ? 0 : MathHelper.clamp(keen * (off < -25 ? 0.25f : off > 25 ? 1.1f : 0.85f), 0, 1), 0.22f);
        lean(3, s == DEAF ? 0 : alert(), 0.25f);
        lean(4, s == HUNTS && limbAnimator.getSpeed() > 0.55f ? 1 : 0, 0.15f);
        lean(5, s == FEELS && left == 0 && since > 14 ? 1 : 0, 0.12f);
        lean(6, s == DEAF ? 1 : 0, 0.2f);
        lean(7, s == HOLDS ? 1 : 0, 0.25f);
        boolean mouth = left > 0 && (t == Trick.CLICK ? left < 13 : t != Trick.GRAB) || t == Trick.CLICK && since < 5 || s == DEAF;
        lean(8, mouth ? 1 : 0, 0.3f);
        lean(9, left > 0 && t != Trick.CLICK ? 1 : 0, 0.25f);
        lean(10, s == LISTENS || s == HUNTS ? MathHelper.clamp(off, -65, 65) : 0, 0.14f);
        if (s == DEAF && age % 3 == 0) getWorld().addParticle(ModParticles.DROP, getParticleX(0.5), getY() + 2.3, getParticleZ(0.5), 0, 0.05, 0);
    }

    // ---- Вухо ----

    /** Хвиля від вуха в руках: кого торкнулася, той на кілька секунд видний крізь камінь. */
    private static final class Wave {
        final ServerPlayerEntity p;
        final Vec3d at;
        final Set<UUID> done = new HashSet<>();
        int t;

        Wave(ServerPlayerEntity p) {
            this.p = p;
            at = p.getPos();
        }

        boolean tick() {
            float to = ringAt(++t, EarItem.FAR, EarItem.TICKS);
            for (LivingEntity e : p.getServerWorld().getEntitiesByClass(LivingEntity.class, Box.of(at, to * 2, 24, to * 2), e -> e != p && e.isAlive() && !(e instanceof ShadowEntity) && e.squaredDistanceTo(at.x, e.getY(), at.z) <= to * to)) {
                if (!done.add(e.getUuid())) continue;
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 160, 0, false, false), p);
                p.getServerWorld().playSound(null, e.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.5f, e instanceof net.minecraft.entity.mob.Monster ? 0.6f : 1.3f);
            }
            if (t < EarItem.TICKS) return true;
            ShadowLogic.say(p, done.isEmpty() ? "ear_none" : "ear_some", done.size());
            return false;
        }
    }

    private static final class EarItem extends Item {
        static final float FAR = 26;
        static final int TICKS = 26;

        EarItem(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            if (user instanceof ServerPlayerEntity p) {
                p.getItemCooldownManager().set(this, 20 * 25);
                WAVES.add(new Wave(p));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos().add(0, 0.1, 0), FAR, 4, TICKS));
                world.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_SCULK_SENSOR_CLICKING, SoundCategory.PLAYERS, 1.6f, 0.7f);
                noise(world, p.getPos(), 26, p); // інший Сліпий це теж почує
            }
            return TypedActionResult.success(user.getStackInHand(hand), world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.translatable("tooltip.shadowself.blind_ear").formatted(Formatting.GRAY));
            ModItems.lore(tooltip, "blind_ear");
        }
    }
}
