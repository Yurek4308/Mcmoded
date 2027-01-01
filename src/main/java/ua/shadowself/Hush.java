package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Німота. Довкола неї не чути нічого, і самої її не видно: лише кола на землі там, куди вона ступає.
 * Кожен звук поруч вона ковтає, і горло в неї не бездонне. Гримни так, щоб вона вдавилась, і всі вкрадені звуки вирвуться разом.
 */
public class Hush extends HostileEntity {
    /** Плескає в долоні, пускає хвилю тиші, хапає, вертає тобі твої ж звуки: ті самі числа, що й у client/Mum. */
    public static final int CLAP = 0, WAVE = 1, SNATCH = 2, SPIT = 3, NOOSE = 4;
    private static final int[] WARN = {18, 25, 19, 23, 22};
    /** Скільки стоїть, вдавившись; далі цього вона вже не глушить. */
    public static final int CHOKE = 108;
    public static final double FAR = 21, NEAR = 11;
    public static final int HUE = 0xCFEBF4;
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(Hush.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Hush.class, TrackedDataHandlerRegistry.INTEGER),
            CHOKED = DataTracker.registerData(Hush.class, TrackedDataHandlerRegistry.INTEGER), FULL = DataTracker.registerData(Hush.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;
    private static final Set<Hush> ALL = new HashSet<>();
    private static final Map<UUID, Integer> SHOUTS = new HashMap<>();

    /** Її горло: ковтає все, чим ти гримиш, а тоді віддає одним криком. */
    public static final Item THROAT = Registry.register(Registries.ITEM, ShadowSelf.id("mute_throat"), new Throat(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Set<UUID> fought = new HashSet<>(), met = new HashSet<>();
    private final Set<LivingEntity> touched = new HashSet<>();
    private final List<UUID> loudest = new ArrayList<>();
    private float full, rattle;
    private int boomed = -99, rest = 70, still, busy, chain, idle, phase, hold, gasp, mimed = 160, lurks;
    private boolean winded, bolt;
    private ServerPlayerEntity prey, held;
    private Vec3d course = Vec3d.ZERO, spot;

    public Hush(EntityType<? extends Hush> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 30;
        if (!world.isClient) Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 90)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.9)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("hush_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (!ALL.isEmpty() && s.getTicks() % 20 == 0) ALL.removeIf(Entity::isRemoved);
        });
        // Крикнути в чат теж можна, і зі знаком оклику гучніше
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> shout(sender, message.getSignedContent()));
    }

    static void clear() {
        ALL.clear();
        SHOUTS.clear();
    }

    public static Hush create(ServerWorld w, Vec3d at, int level) {
        Hush h = new Hush(ModEntities.HUSH, w);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(50 + level * 2.3);
        h.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6 + level * 0.13);
        h.setHealth(h.getMaxHealth());
        Rules.harden(h, w);
        h.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextInt(360), 0);
        w.spawnEntity(h);
        ALL.add(h);
        return h;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(CHOKED, 0);
        b.add(FULL, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left, float full) {
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
        dataTracker.set(FULL, Math.round(100 * full));
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    public int choked() {
        return dataTracker.get(CHOKED);
    }

    /** Наскільки повне горло, від 0 до 1. */
    public float full() {
        return dataTracker.get(FULL) / 100f;
    }

    /** Чи видно її саму, а не лише кола. */
    public boolean shown() {
        return choked() > 0 || deathTime > 0 || getId() < 0 || isAiDisabled();
    }

    public String plot() {
        return "trick " + trick() + " warn " + windup() + " choked " + choked() + " full " + Math.round(full) + " phase " + phase + " rest " + rest + " still " + still + " busy " + busy + " held " + (held != null) + " rattle " + rattle;
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 37 || Wonder.off || d.level < 7 || p.isCreative() || p.isSpectator() || p.isSleeping() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        boolean open = w.isSkyVisible(p.getBlockPos().up());
        if (w.getRegistryKey() != World.OVERWORLD || open && !w.isNight() || !open && p.getY() > 30 || p.getAttachedOrElse(last, -9L) + 3 > day || !Wonder.may(p) || p.getRandom().nextInt(9) != 0) return;
        for (Hush h : ALL) if (h.isAlive() && h.getWorld() == w && h.squaredDistanceTo(p) < 90 * 90) return;
        Vec3d at = Grudge.place(p, ModEntities.HUSH);
        if (at == null) return;
        p.setAttached(last, day);
        create(w, at, d.level);
    }

    // ---- Що вона ковтає ----

    static boolean none() {
        return ALL.isEmpty();
    }

    /** Скільки важить звук такої гучності, коли він просто біля неї. */
    private static float gulp(float loud) {
        return loud >= 60 ? 46 : loud >= 30 ? 11 : loud >= 26 ? 6 : loud >= 20 ? 2.4f : loud >= 17 ? 1.7f : 0.6f;
    }

    /** Пролунало: усе, що поруч, іде їй у горло або в горлянку в чиїйсь руці. */
    static void noise(World world, Vec3d at, float loud, Entity by) {
        if (!(world instanceof ServerWorld w)) return;
        for (Hush h : ALL.isEmpty() ? List.<Hush>of() : new ArrayList<>(ALL)) {
            if (h.getWorld() != w || !h.isAlive() || h == by || h.choked() > 0) continue;
            double far = h.getPos().distanceTo(at), reach = loud >= 60 ? 26 : 17;
            if (far > reach) continue;
            float k = gulp(loud) * (float) (1 - 0.55 * far / reach);
            if (loud >= 60) { // один дзвін раз по раз у горло не лізе
                if (h.age - h.boomed < 24) k *= 0.2f;
                else h.boomed = h.age;
            }
            if (by != null && !(by instanceof PlayerEntity)) k *= 0.25f;
            h.swallow(k, by instanceof ServerPlayerEntity p ? p : null);
        }
        if (by instanceof ServerPlayerEntity p) {
            ItemStack s = throat(p);
            if (s != null && !p.getItemCooldownManager().isCoolingDown(THROAT)) Throat.add(s, gulp(loud) * 0.7f);
        }
    }

    /** Навички голосні: тінь не вміє бити пошепки. */
    static void cast(ServerPlayerEntity p) {
        noise(p.getWorld(), p.getPos(), 20, p);
    }

    private static void shout(ServerPlayerEntity p, String words) {
        int now = p.getServer().getTicks();
        if (now - SHOUTS.getOrDefault(p.getUuid(), -999) < 50 || words.isBlank()) return;
        SHOUTS.put(p.getUuid(), now);
        noise(p.getWorld(), p.getPos(), words.contains("!") || words.length() > 3 && words.equals(words.toUpperCase()) ? 34 : 26, p);
    }

    /** Кроки того, хто тримає горлянку, нікуди не долинають. */
    public static boolean mutes(RegistryEntry<GameEvent> e, GameEvent.Emitter from) {
        return (e == GameEvent.STEP || e == GameEvent.HIT_GROUND || e == GameEvent.SWIM || e == GameEvent.SPLASH) && from.sourceEntity() instanceof ServerPlayerEntity p && throat(p) != null;
    }

    private static ItemStack throat(ServerPlayerEntity p) {
        return p.getMainHandStack().isOf(THROAT) ? p.getMainHandStack() : p.getOffHandStack().isOf(THROAT) ? p.getOffHandStack() : null;
    }

    private void swallow(float k, ServerPlayerEntity by) {
        int n = Math.max(1, Wits.party(this, 34).size());
        full += k / (1 + 0.3f * (n - 1));
        if (held != null) rattle += k;
        if (by != null && k > 1) {
            loudest.remove(by.getUuid());
            loudest.add(by.getUuid());
        }
        dataTracker.set(FULL, MathHelper.clamp(Math.round(full), 0, 100));
        if (full >= 100) burst();
    }

    /** Для перевірки: наче щось гримнуло просто біля неї. */
    public void feed(float k) {
        swallow(k, null);
    }

    /** Вдавилась: усе вкрадене виривається разом, і її нарешті видно. */
    private void burst() {
        ServerWorld w = (ServerWorld) getWorld();
        full = 0;
        drop();
        dataTracker.set(CHOKED, CHOKE);
        dataTracker.set(WINDUP, 0);
        busy = chain = 0;
        winded = false;
        mind.breaks();
        getNavigation().stop();
        for (int i = 0; i < 4; i++) {
            int n = i;
            ShadowTasks.run(t -> {
                if (t < n * 4) return true;
                if (!isRemoved()) ripple(getPos(), 0.4f, 14 - n * 2, 0, 180, 20, HUE);
                return false;
            });
        }
        w.playSound(null, getX(), getY() + 1.5, getZ(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 1.8f, 0.8f);
        w.playSound(null, getX(), getY() + 1.5, getZ(), ModSounds.BURST, SoundCategory.HOSTILE, 1.4f, 0.7f);
        ShadowLogic.puff(this, 26);
        for (ServerPlayerEntity p : Wits.party(this, 34)) {
            ShadowLogic.say(p, "hush_burst");
            if (loudest.contains(p.getUuid())) Path.done(p, Path.HUSH_BURST);
            if (p.squaredDistanceTo(this) < 25) {
                p.takeKnockback(0.7, getX() - p.getX(), getZ() - p.getZ());
                p.velocityModified = true;
            }
        }
        dataTracker.set(FULL, 0);
    }

    // ---- Кола ----

    private void ripple(Vec3d at, float from, float to, float yaw, float arc, int life, int hue) {
        send((ServerWorld) getWorld(), new Net.Ripple(at.x, at.y, at.z, from, to, yaw, arc, life, hue));
    }

    static void send(ServerWorld w, Net.Ripple m) {
        for (ServerPlayerEntity p : PlayerLookup.around(w, new Vec3d(m.x(), m.y(), m.z()), 64)) if (ServerPlayNetworking.canSend(p, Net.Ripple.ID)) ServerPlayNetworking.send(p, m);
    }

    /** Хвиля чи її шмат котиться землею: перестрибнути або відступити вбік. */
    private void roll(Vec3d at, float yaw, float arc, float radius, int ticks, float part) {
        ServerWorld w = (ServerWorld) getWorld();
        ripple(at, 0.4f, radius, yaw, arc, ticks, 0xFFFFFF);
        Set<LivingEntity> done = new HashSet<>();
        ShadowTasks.run(t -> {
            if (isRemoved() || choked() > 0) return false;
            float k = (t + 0.5f) / ticks, r = 0.4f + (radius - 0.4f) * (1 - (1 - k) * (1 - k));
            for (ServerPlayerEntity p : Blows.prey(w, at, radius + 2)) {
                Vec3d to = p.getPos().subtract(at);
                double far = to.horizontalLength(), high = to.y;
                if (done.contains(p) || Math.abs(far - r) > 0.85 || high > 0.45 || high < -1.5) continue;
                if (arc < 180 && Math.abs(MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - yaw)) > arc + 25 / Math.max(1, far)) continue;
                done.add(p);
                hit(p, part, 0.5);
            }
            return t < ticks * 0.85;
        });
    }

    // ---- Розум ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ALL.add(this); // і та, що вернулася разом зі світом, далі ковтає звуки
        ServerWorld w = (ServerWorld) getWorld();
        List<ServerPlayerEntity> all = Wits.party(this, 34);
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 200 || w.isDay() && age > 600 && choked() == 0 && held == null && w.getDimension().hasSkyLight() && w.isSkyVisible(getBlockPos().up())) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "hush_gone");
            drop();
            ripple(getPos(), 2.4f, 0.2f, 0, 180, 20, HUE);
            discard();
            return;
        }
        for (ServerPlayerEntity p : all) {
            fought.add(p.getUuid());
            if (p.squaredDistanceTo(this) < 18 * 18 && met.add(p.getUuid())) {
                ShadowLogic.say(p, "hush_near");
                Lore.open(p, Lore.Page.HUSH);
                Lore.say(p, Lore.Line.HUSH);
            }
        }
        mind.tick();
        if (age % 20 == 0 && full > 0) {
            full = Math.max(0, full - 0.8f);
            dataTracker.set(FULL, MathHelper.clamp(Math.round(full), 0, 100));
        }
        if (choked() > 0) {
            getNavigation().stop();
            dataTracker.set(CHOKED, choked() - 1);
            if (!all.isEmpty()) face(all.get(0).getPos(), 9);
            if (choked() % 22 == 0) w.playSound(null, getX(), getY() + 1.5, getZ(), SoundEvents.ENTITY_WARDEN_TENDRIL_CLICKS, SoundCategory.HOSTILE, 1.4f, 0.6f);
            if (choked() == 0) { // відкашлялась: і знову лише кола
                rest = Wits.rest(this, 46);
                spot = null;
                bolt = true;
                lurks = 0;
            }
            return;
        }
        if (held != null) {
            holding(w);
            return;
        }
        int now = getHealth() < getMaxHealth() * 0.33f ? 2 : getHealth() < getMaxHealth() * 0.68f ? 1 : 0;
        if (now > phase) {
            phase = now;
            mimed = 0;
            rest = Math.max(rest, 24);
        }
        if (busy > 0) {
            lunge(w);
            return;
        }
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.squaredDistanceTo(this) > 38 * 38 || prey.isSpectator() || prey.isCreative() || windup() == 0 && age % 80 == 0) prey = all.size() > 1 && random.nextBoolean() ? Wits.loner(all) : Wits.pick(this, 34, q -> 0);
        if (prey == null) {
            getNavigation().stop();
            return;
        }
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        if (windup() > 0) {
            getNavigation().stop();
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            if (left > 6) face(prey.getPos(), 22);
            if (left > 0) return;
            strike(w);
            mind.learns();
            if (chain > 0) chain--;
            return;
        }
        if (gasp > 0) { // хапає повітря: стоїть, і від подиху розходяться маленькі кола
            gasp--;
            getNavigation().stop();
            if (gasp % 9 == 0) ripple(getPos(), 0.3f, 1.3f, 0, 180, 14, HUE);
            return;
        }
        if (rest > 0) rest--;
        if (mimed > 0) mimed--;
        if (chain == 0 && winded) {
            winded = false;
            gasp = Wits.BREATH;
            mind.tires(Wits.BREATH);
            return;
        }
        if (rest > 0) {
            lurk(w, far);
            return;
        }
        if (mimed == 0 && (phase > 0 || all.size() > 1) && Wits.level(this) > 0 && far > 5) {
            mime(w);
            mimed = 260;
            rest = 26;
            return;
        }
        List<Integer> can = new ArrayList<>();
        boolean clear = canSee(prey);
        if (far < 3.4) can.add(CLAP);
        if (far < 7.5) can.add(WAVE);
        if (far > 3 && far < 8.5 && clear && !ShadowData.get(prey).has(ShadowData.PUDDLE | ShadowData.SPIRIT) && Sense.safe(this, Vec3d.fromPolar(0, yawTo(prey.getPos())), far)) can.add(SNATCH);
        if (far < 14 && clear && full >= 32) can.add(SPIT);
        if (far < 12 && Wits.level(this) > 0) can.add(NOOSE);
        if (can.isEmpty()) {
            getNavigation().startMovingTo(prey, phase == 2 ? 1.3 : 1.08);
            if (++lurks > 160) { // не дістати: відходить і заходить інакше
                lurks = 0;
                rest = 60;
                spot = null;
            }
            return;
        }
        lurks = 0;
        int t = Sense.taste(mind, can, random);
        if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.07f * phase)) {
            chain = 2 + random.nextInt(1 + phase);
            winded = true;
        }
        start(t);
    }

    /** Крадеться колом за спину. Глянеш у її бік, і кола завмирають. */
    private void lurk(ServerWorld w, double far) {
        if (still > 0) {
            still--;
            getNavigation().stop();
            return;
        }
        boolean watched = far < 16 && getPos().add(0, 1.2, 0).subtract(prey.getEyePos()).normalize().dotProduct(prey.getRotationVec(1)) > 0.93;
        if (watched && !bolt && Wits.level(this) > 0 && random.nextInt(7) == 0) {
            still = 16 + random.nextInt(18);
            bolt = true; // а тоді зривається вбік
            spot = null;
            return;
        }
        if (spot != null && !getNavigation().isIdle() && spot.squaredDistanceTo(getPos()) > 2) return;
        if (spot != null) {
            spot = null;
            bolt = false;
            still = 6 + random.nextInt(rest > 30 ? 22 : 8);
            return;
        }
        for (int i = 0; i < 8; i++) {
            double r = (rest > 30 ? 7.5 : 4.6) + random.nextDouble() * 3;
            float a = prey.getYaw() + 180 + (random.nextFloat() - 0.5f) * (i < 5 ? 170 : 340);
            Vec3d at = Skills.ground(w, prey.getPos().add(Vec3d.fromPolar(0, a).multiply(r)).add(0, 1.2, 0));
            if (Math.abs(at.y - prey.getY()) > 5 || !Sense.safe(w, at)) continue;
            if (getNavigation().startMovingTo(at.x, at.y, at.z, bolt ? 1.4 : 0.74)) {
                spot = at;
                return;
            }
        }
        still = 10;
    }

    /** Кидає луну власних кроків: кола йдуть на тебе з одного боку, а сама вона стоїть з іншого. */
    private void mime(ServerWorld w) {
        ServerPlayerEntity p = prey;
        Vec3d in = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
        float turn = (random.nextBoolean() ? 1 : -1) * (100 + random.nextInt(80));
        Vec3d from = p.getPos().add(in.rotateY(turn * MathHelper.RADIANS_PER_DEGREE).multiply(11));
        still = 30;
        ShadowTasks.run(t -> {
            if (isRemoved() || choked() > 0 || !p.isAlive() || p.getWorld() != w) return false;
            if (t % 6 == 0) {
                Vec3d way = p.getPos().subtract(from).multiply(1, 0, 1);
                double k = t / 48.0;
                Vec3d side = new Vec3d(-way.z, 0, way.x).normalize().multiply(t % 12 == 0 ? 0.3 : -0.3);
                ripple(Skills.ground(w, from.add(way.multiply(k * 0.86)).add(side).add(0, 1.5, 0)), 0.15f, 1.5f, 0, 180, 18, 0xA9C6D2);
            }
            return t < 48;
        });
    }

    public void wish(int t) {
        chain = 0;
        winded = false;
        rest = still = gasp = 0;
        if (prey == null) prey = Wits.pick(this, 34, q -> 0);
        start(t);
    }

    public void still(int ticks) {
        rest = still = ticks;
        getNavigation().stop();
    }

    private void start(int t) {
        getNavigation().stop();
        if (prey != null) {
            mind.eyes(prey);
            face(prey.getPos(), 360);
        }
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(13, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
    }

    private float yawTo(Vec3d at) {
        Vec3d to = at.subtract(getPos());
        return (float) Math.toDegrees(Math.atan2(-to.x, to.z));
    }

    private void face(Vec3d at, float most) {
        if (at.subtract(getPos()).horizontalLengthSquared() < 0.05) return;
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, yawTo(at), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 8 : 52);
        still = 4;
        spot = null;
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        switch (trick()) {
            case CLAP -> {
                ripple(getPos(), 0.4f, 4.2f, bodyYaw, 58, 8, 0xFFFFFF);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 4.4)) {
                    Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    if (to.length() > 4 || Math.abs(p.getY() - getY()) > 2.4 || to.lengthSquared() > 0.5 && to.normalize().dotProduct(look) < 0.5) continue;
                    hit(p, 1.05f, 0.9);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 26, 1, false, false));
                }
            }
            case WAVE -> {
                int n = phase > 0 ? 2 : 1;
                Vec3d at = getPos();
                for (int i = 0; i < n; i++) {
                    int wait = i * 13;
                    ShadowTasks.run(t -> {
                        if (t < wait) return true;
                        if (!isRemoved() && choked() == 0) roll(at, 0, 180, 9.5f, 18, 0.9f);
                        return false;
                    });
                }
                still = 8 + 13 * (n - 1);
            }
            case NOOSE -> { // тиша змикається довкола тебе
                if (prey == null) return;
                still = 20;
                Blows.noose(this, Skills.ground(w, prey.getPos().add(0, 0.5, 0)), 7, random.nextInt(360), phase > 1 ? 180 : 146, 10, 26, 0xFFFFFF, e -> {
                    if (e instanceof ServerPlayerEntity p && choked() == 0) hit(p, 0.95f, 0.2);
                });
            }
            case SPIT -> {
                full = Math.max(0, full - 30);
                dataTracker.set(FULL, MathHelper.clamp(Math.round(full), 0, 100));
                float yaw = prey == null ? bodyYaw : yawTo(mind.aim(prey, 10));
                Vec3d at = getPos();
                for (int i = -1; i <= 1; i++) {
                    int n = i;
                    ShadowTasks.run(t -> {
                        if (t < (n + 1) * 5) return true;
                        if (!isRemoved() && choked() == 0) roll(at, yaw + n * 27, 12, 15, 22, 0.8f);
                        return false;
                    });
                }
                still = 14;
            }
            default -> {
                course = (prey == null ? getPos().add(look) : mind.aim(prey, 5)).subtract(getPos()).multiply(1, 0, 1).normalize();
                busy = 11;
                touched.clear();
            }
        }
    }

    private void lunge(ServerWorld w) {
        busy--;
        if (!Sense.safe(this, course, 1)) busy = 0;
        setVelocity(course.x * 0.78, getVelocity().y, course.z * 0.78);
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), 1.9)) {
            if (Math.abs(p.getY() - getY()) > 2 || !touched.add(p)) continue;
            if (!p.isBlocking() && take(p)) return;
            hit(p, 0.8f, 0.8);
            busy = 0;
        }
        if (horizontalCollision || isSubmergedInWater()) busy = 0;
        if (busy == 0) rest = Math.max(rest, 20);
    }

    private void hit(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part)) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    // ---- Затулила рота ----

    public Entity held() {
        return getFirstPassenger();
    }

    private boolean take(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (d.has(ShadowData.PUDDLE | ShadowData.SPIRIT) || Abyss.within(p)) return false;
        p.stopRiding();
        if (!p.startRiding(this, true)) return false;
        held = p;
        hold = 0;
        rattle = 0;
        busy = 0;
        setVelocity(Vec3d.ZERO);
        ShadowLogic.say(p, "hush_held");
        for (ServerPlayerEntity o : Wits.party(this, 34)) if (o != p) ShadowLogic.say(o, "hush_held_friend", p.getDisplayName());
        return true;
    }

    private void holding(ServerWorld w) {
        getNavigation().stop();
        ServerPlayerEntity p = held;
        if (p.getVehicle() != this || !p.isAlive() || p.isDisconnected() || ShadowData.get(p).has(ShadowData.PUDDLE)) {
            drop();
            return;
        }
        hold++;
        if (hold == 4 || hold == 40 && rattle < 3) ShadowLogic.say(p, "hush_held"); // гра щойно підказувала, як злізти
        if (hold % 6 == 0) ripple(getPos(), 1.9f, 0.5f, 0, 180, 10, 0xFF9AA8);
        if (hold % 16 == 0) {
            p.timeUntilRegen = 0;
            p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 0.34f);
        }
        if (rattle >= 11 || hold > 84) {
            boolean free = rattle >= 11;
            drop();
            Vec3d way = Vec3d.fromPolar(0, bodyYaw);
            p.setVelocity(way.x * (free ? 0.5 : 0.95), free ? 0.3 : 0.5, way.z * (free ? 0.5 : 0.95));
            p.velocityModified = true;
            if (free) {
                ShadowLogic.say(p, "hush_free");
                gasp = 30;
                mind.tires(30);
            } else hit(p, 0.7f, 0.2);
        }
    }

    private void drop() {
        ServerPlayerEntity p = held;
        held = null;
        rest = Math.max(rest, 40);
        if (p != null && p.getVehicle() == this) {
            p.stopRiding();
            Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.1)).add(0, 0.1, 0);
            if (getWorld().isSpaceEmpty(p, p.getDimensions(p.getPose()).getBoxAt(at))) p.requestTeleport(at.x, at.y, at.z);
        }
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(0.72)).add(0, 0.5, 0);
        updater.accept(passenger, at.x, at.y, at.z);
        if (passenger instanceof LivingEntity l && getWorld().isClient) l.bodyYaw = bodyYaw;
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
        boolean open = choked() > 0;
        if (source.isIn(DamageTypeTags.IS_EXPLOSION) && !open) amount *= 0.5f; // грім вона ковтає разом з усім іншим
        boolean done = super.damage(source, mind.hurts(amount * (open ? 1.5f : 0.66f)));
        if (!done || !isAlive()) return done;
        ServerPlayerEntity p = source.getAttacker() instanceof ServerPlayerEntity s ? s : null;
        if (!open) {
            ripple(getPos(), 0.2f, 2.2f, 0, 180, 12, 0xFFFFFF); // влучив: її саму видно лише колом
            if (p != null) {
                if (held != null) rattle += 4;
                swallow(4.2f, p);
                still = 0;
                if (rest > 6 && windup() == 0 && held == null && busy == 0 && !bolt) { // вдарили: зривається з місця
                    bolt = true;
                    spot = null;
                }
            }
        }
        return true;
    }

    /** Мовчить, навіть коли болить. */
    @Override
    protected net.minecraft.sound.SoundEvent getHurtSound(DamageSource source) {
        return choked() > 0 ? SoundEvents.ENTITY_WARDEN_HURT : null;
    }

    @Override
    protected net.minecraft.sound.SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_WARDEN_DEATH;
    }

    @Override
    protected void playStepSound(net.minecraft.util.math.BlockPos pos, net.minecraft.block.BlockState state) {
    }

    @Override
    public void onDeath(DamageSource source) {
        drop();
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld) for (int i = 0; i < 3; i++) ripple(getPos(), 0.4f, 16 - 4 * i, 0, 180, 30 + 6 * i, HUE);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient) drop();
        super.remove(reason);
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        List<ServerPlayerEntity> all = Wits.party(this, 40);
        all.removeIf(p -> !fought.contains(p.getUuid()));
        for (ServerPlayerEntity p : all) {
            Path.done(p, Path.HUSH);
            ShadowLogic.task(p, "hush", 0.22f);
            ShadowLogic.say(p, "hush_dead");
        }
        dropStack(new ItemStack(THROAT));
        dropStack(new ItemStack(ModItems.ESSENCE, 4));
        dropStack(new ItemStack(ModItems.DARK_MATTER));
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Куди екран малює кола: сервер туди не зазирає. */
    public static Consumer<Net.Ripple> rings = r -> {
    };

    private final float[] mood = new float[6], lastMood = new float[6];
    private int was, blow, since, foot = 1;
    private double walked;

    /** Замах, удар, давиться, хода, повне горло, тримає. */
    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int left = windup();
        if (was > 0 && left == 0 && choked() == 0) blow = 8;
        else if (blow > 0) blow--;
        since = left > 0 ? since + 1 : 0;
        was = left;
        double moved = Math.hypot(getX() - prevX, getZ() - prevZ);
        float[] to = {left > 0 ? 1 : 0, blow > 0 ? 1 : 0, choked() > 0 ? 1 : 0, (float) Math.min(1, moved * 5), full(), held() != null ? 1 : 0}, k = {0.2f, blow > 0 ? 0.6f : 0.2f, 0.25f, 0.2f, 0.2f, 0.25f};
        for (int i = 0; i < mood.length; i++) mood[i] += (to[i] - mood[i]) * k[i];
        if (shown() || isRemoved()) return;
        walked += moved;
        boolean run = moved > 0.16;
        if (walked > (run ? 1.5 : 1.0) && (isOnGround() || moved > 0.02)) { // ступила
            walked = 0;
            foot = -foot;
            Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw + 90).multiply(0.24 * foot));
            rings.accept(new Net.Ripple(at.x, getY(), at.z, 0.12f, run ? 1.7f : 1.0f, 0, 180, run ? 20 : 17, HUE));
        }
        if (left > 0) {
            Vec3d at = getPos(), dir = Vec3d.fromPolar(0, bodyYaw);
            switch (trick()) {
                case CLAP -> {
                    if (since % 4 == 1) rings.accept(new Net.Ripple(at.x, at.y, at.z, 4f, 0.7f, bodyYaw, 58, 9, 0xFFC9A0));
                }
                case WAVE -> {
                    if (since % 5 == 1) rings.accept(new Net.Ripple(at.x, at.y, at.z, 5f, 0.3f, 0, 180, 12, 0xFFC9A0));
                }
                case SNATCH -> {
                    if (since % 2 == 1) { // біжать у той бік, куди вона зараз кинеться
                        double d = 0.8 + 1.05 * ((since / 2) % 8);
                        rings.accept(new Net.Ripple(at.x + dir.x * d, at.y, at.z + dir.z * d, 0.2f, 0.85f, 0, 180, 11, 0xFF9AA8));
                    }
                }
                default -> {
                    if (since % 4 == 1) for (int i = -1; i <= 1; i++) rings.accept(new Net.Ripple(at.x, at.y, at.z, 0.6f, 3.2f, bodyYaw + 27 * i, 13, 9, 0xFFC9A0));
                }
            }
        }
    }

    // ---- Горлянка ----

    private static final class Throat extends Item {
        Throat(Settings s) {
            super(s);
        }

        static float full(ItemStack s) {
            NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
            return c == null ? 0 : c.copyNbt().getFloat("full");
        }

        static void set(ItemStack s, float k) {
            NbtCompound n = new NbtCompound();
            n.putFloat("full", MathHelper.clamp(k, 0, 100));
            s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        }

        static void add(ItemStack s, float k) {
            float was = full(s);
            if (was < 100) set(s, was + k);
        }

        @Override
        public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack before, ItemStack after) {
            return false; // повнішає тихо: рука не смикається
        }

        @Override
        public boolean isItemBarVisible(ItemStack s) {
            return full(s) > 0.5f;
        }

        @Override
        public int getItemBarStep(ItemStack s) {
            return Math.round(13 * full(s) / 100);
        }

        @Override
        public int getItemBarColor(ItemStack s) {
            return full(s) >= 99 ? 0xFFFFFF : HUE;
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack s = user.getStackInHand(hand);
            float k = full(s);
            if (!(user instanceof ServerPlayerEntity p)) return k < 15 ? TypedActionResult.fail(s) : TypedActionResult.success(s);
            if (k < 15) {
                ShadowLogic.say(p, "throat_empty");
                return TypedActionResult.fail(s);
            }
            set(s, 0);
            p.getItemCooldownManager().set(this, 50);
            shriek(p, k);
            return TypedActionResult.success(s);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "mute_throat");
        }
    }

    /** Скільки гуку в горлянці: для перевірки. */
    public static float gathered(ItemStack s) {
        return Throat.full(s);
    }

    public static ItemStack gather(float k) {
        ItemStack s = new ItemStack(THROAT);
        Throat.set(s, k);
        return s;
    }

    /** Усе, чим гриміло довкола, одним криком: що довше збирав, то ширше й дужче. */
    private static void shriek(ServerPlayerEntity p, float k) {
        ServerWorld w = p.getServerWorld();
        float r = 4 + 0.07f * k, harm = 4 + 0.13f * k + 0.1f * ShadowData.get(p).level;
        Vec3d at = p.getPos();
        for (int i = 0; i < 3; i++) send(w, new Net.Ripple(at.x, at.y, at.z, 0.4f + i * 0.5f, r + 1 - i, 0, 180, 14 + 4 * i, i == 0 ? 0xFFFFFF : HUE));
        w.playSound(null, at.x, at.y + 1, at.z, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.5f + 0.012f * k, 1.25f - 0.004f * k);
        int n = 0;
        for (LivingEntity e : ShadowLogic.enemies(p, at, r + 0.5)) {
            if (!e.damage(p.getDamageSources().indirectMagic(p, p), harm)) continue;
            e.takeKnockback(0.5 + 0.009 * k, at.x - e.getX(), at.z - e.getZ());
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20 + Math.round(0.5f * k), 3), p);
            n++;
        }
        w.emitGameEvent(p, GameEvent.EXPLODE, at); // Сліпий і відлуння чують це здалеку
        ShadowLogic.say(p, "throat_out", n);
    }
}
