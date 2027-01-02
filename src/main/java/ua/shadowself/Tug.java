package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Канат через прірву, на двох. Земля розчахнулася, з темряви стирчить канат, і з того боку тягне щось важче за вас обох. Тягти разом, у такт;
 * коли воно смикає, присісти обом. Витягнете, і побачите, що тримало його в зубах.
 */
public class Tug extends Entity {
    /** Лежить і чекає рук; тягнуть; витягли; не втримали. */
    public static final int WAITS = 0, PULLS = 1, WON = 2, LOST = 3;
    /** Скільки блоків від рук до провалля. */
    public static final double FAR = 11;
    private static final int GOLD = 0xFFD27A, RED = 0xFF5A4A;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER), BEAT = DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER), KIND = DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> PART = DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.FLOAT);
    @SuppressWarnings("unchecked")
    private static final TrackedData<Integer>[] HANDS = new TrackedData[]{DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER), DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER), DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER), DataTracker.registerData(Tug.class, TrackedDataHandlerRegistry.INTEGER)};
    private static AttachmentType<Long> last;
    /** Для перевірки: досить і одного. */
    public static boolean alone;

    private final List<UUID> crew = new ArrayList<>();
    private final Map<UUID, Long> heaved = new HashMap<>();
    private final Map<UUID, Boolean> swung = new HashMap<>();
    private final Map<UUID, Integer> tries = new HashMap<>();
    private int next = 40, inState, good, beats;

    public Tug(EntityType<? extends Tug> type, World world) {
        super(type, world);
        ignoreCameraFrustum = true;
        setNoGravity(true);
        noClip = true;
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("tug_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 41 || !Brute.time(p, d, 8, 12300, 20000, 6, last, 22)) return;
        ServerPlayerEntity friend = null;
        for (ServerPlayerEntity q : p.getServerWorld().getPlayers()) if (q != p && q.isAlive() && !q.isSpectator() && q.squaredDistanceTo(p) < 12 * 12 && ShadowData.get(q).level >= 4) friend = q;
        if (friend == null) return;
        for (int i = 0; i < 12; i++) {
            float yaw = p.getRandom().nextInt(360);
            Vec3d at = p.getPos().lerp(friend.getPos(), 0.5).add(Vec3d.fromPolar(0, yaw).multiply(4));
            if (!flat(p.getServerWorld(), at, yaw)) continue;
            long day = p.getServerWorld().getServer().getOverworld().getTimeOfDay() / 24000;
            p.setAttached(last, day);
            friend.setAttached(last, day);
            create(p.getServerWorld(), at, yaw);
            ShadowLogic.say(p, "tug_near");
            ShadowLogic.say(friend, "tug_near");
            return;
        }
    }

    private static boolean flat(ServerWorld w, Vec3d at, float yaw) {
        Vec3d dir = Vec3d.fromPolar(0, yaw);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(at.x), MathHelper.floor(at.z));
        for (int i = 0; i <= 15; i += 3) for (int s = -2; s <= 2; s += 2) {
            double x = at.x + dir.x * i - dir.z * s, z = at.z + dir.z * i + dir.x * s;
            int q = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
            if (Math.abs(q - y) > 1 || !w.getFluidState(new net.minecraft.util.math.BlockPos(MathHelper.floor(x), q - 1, MathHelper.floor(z))).isEmpty()) return false;
        }
        return true;
    }

    /** at - де лежить кінець каната; yaw - у який бік провалля. */
    public static Tug create(ServerWorld w, Vec3d at, float yaw) {
        Tug t = new Tug(ModEntities.TUG, w);
        double y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(at.x), MathHelper.floor(at.z));
        t.refreshPositionAndAngles(at.x, y, at.z, yaw, 0);
        w.spawnEntity(t);
        w.playSound(null, at.x, y, at.z, SoundEvents.ENTITY_WARDEN_EMERGE, SoundCategory.HOSTILE, 1.4f, 0.6f);
        return t;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STATE, 0);
        b.add(BEAT, 0);
        b.add(KIND, 0);
        b.add(PART, 0.45f);
        for (TrackedData<Integer> h : HANDS) b.add(h, -1);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        inState = 0;
        dataTracker.set(STATE, s);
    }

    /** Наскільки витягли: 1 - воно вже надворі, 0 - ви вже там. */
    public float part() {
        return dataTracker.get(PART);
    }

    public int beat() {
        return dataTracker.get(BEAT);
    }

    /** 0 - тягнути, 1 - присісти. */
    public int kind() {
        return dataTracker.get(KIND);
    }

    public int hand(int i) {
        return dataTracker.get(HANDS[i]);
    }

    public Vec3d pit() {
        return getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(FAR));
    }

    public String plot() {
        return "state " + state() + " part " + part() + " crew " + crew.size() + " beats " + beats + " good " + good + " kind " + kind();
    }

    public void part(float v) {
        dataTracker.set(PART, MathHelper.clamp(v, 0, 1));
    }

    private List<ServerPlayerEntity> crew(ServerWorld w) {
        List<ServerPlayerEntity> l = new ArrayList<>();
        for (UUID u : crew) if (w.getPlayerByUuid(u) instanceof ServerPlayerEntity p && p.isAlive()) l.add(p);
        return l;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || state() > PULLS) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) {
            if (crew.contains(p.getUuid())) heave(p);
            else if (crew.size() < 4) {
                crew.add(p.getUuid());
                hands();
                getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_LEASH_KNOT_PLACE, SoundCategory.PLAYERS, 1, 0.6f);
                if (crew.size() < 2 && !alone) ShadowLogic.say(p, "tug_alone");
                else if (state() == WAITS) {
                    state(PULLS);
                    next = 60;
                    for (ServerPlayerEntity q : crew((ServerWorld) getWorld())) {
                        ShadowLogic.say(q, "tug_start");
                        Lore.open(q, Lore.Page.TUG);
                        Lore.say(q, Lore.Line.TUG);
                    }
                }
            }
        }
        return ActionResult.success(getWorld().isClient);
    }

    private void hands() {
        ServerWorld w = (ServerWorld) getWorld();
        List<ServerPlayerEntity> all = crew(w);
        for (int i = 0; i < 4; i++) dataTracker.set(HANDS[i], i < all.size() ? all.get(i).getId() : -1);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            looks();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        List<ServerPlayerEntity> all = crew(w);
        if (all.size() != crew.size()) {
            crew.removeIf(u -> !(w.getPlayerByUuid(u) instanceof ServerPlayerEntity p && p.isAlive()));
            hands();
        }
        switch (state()) {
            case WAITS -> {
                if (inState > 20 * 75) ends("tug_gone");
                holds(w, all);
            }
            case PULLS -> pulls(w, all);
            default -> {
                if (inState > 90) discard();
            }
        }
    }

    /** Тримають канат: далеко від нього не відійти, а відійшов, отже, відпустив. */
    private void holds(ServerWorld w, List<ServerPlayerEntity> all) {
        for (ServerPlayerEntity p : all) {
            Vec3d off = getPos().subtract(p.getPos()).multiply(1, 0, 1);
            double far = off.length();
            if (far > 7 || p.getWorld() != w) {
                crew.remove(p.getUuid());
                hands();
                ShadowLogic.say(p, "tug_let");
                continue;
            }
            if (far > 2.6) {
                Vec3d v = off.normalize().multiply((far - 2.6) * 0.16);
                p.addVelocity(v.x, 0, v.z);
                p.velocityModified = true;
            }
            boolean now = p.handSwinging;
            if (now && !swung.getOrDefault(p.getUuid(), false)) heave(p);
            swung.put(p.getUuid(), now);
        }
    }

    /** Один ривок. Хто смикає без ладу, той лише рве долоні: за одне коло зараховують не більше двох. */
    private void heave(ServerPlayerEntity p) {
        long now = getWorld().getTime(), was = heaved.getOrDefault(p.getUuid(), -99L);
        if (now - was < 4) return;
        heaved.put(p.getUuid(), now);
        tries.merge(p.getUuid(), 1, Integer::sum);
    }

    private boolean pulled(ServerPlayerEntity p, long now) {
        return now - heaved.getOrDefault(p.getUuid(), -99L) <= 12 && tries.getOrDefault(p.getUuid(), 0) <= 2 && !p.isSneaking();
    }

    /** Скільки тіків лишилося колу до рук: для перевірки. */
    public int next() {
        return next;
    }

    private int every() {
        return part() > 0.78f ? 30 : 38;
    }

    private void pulls(ServerWorld w, List<ServerPlayerEntity> all) {
        holds(w, all);
        if (crew.size() < 2 && !alone || crew.isEmpty()) {
            if (++good < -900 || age % 20 == 0) part(part() - 0.03f);
            if (part() <= 0.02f) loses(w, all);
            return;
        }
        next--;
        if (next == 22) { // коло біжить до рук: дійде, тягни
            dataTracker.set(KIND, beats > 1 && random.nextInt(3) == 0 ? 1 : 0);
            dataTracker.set(BEAT, beat() + 1);
            int hue = kind() == 0 ? GOLD : RED;
            for (int i = 0; i < 2; i++) Hush.send(w, new Net.Ripple(getX(), getY() + 0.05, getZ(), 4.6f + 0.25f * i, 0.25f * i, 0, 180, 22, hue));
            w.playSound(null, getX(), getY(), getZ(), kind() == 0 ? SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value() : SoundEvents.ENTITY_WARDEN_TENDRIL_CLICKS, SoundCategory.HOSTILE, 1.6f, kind() == 0 ? 0.8f : 0.6f);
            if (kind() == 1 || beats < 3) for (ServerPlayerEntity p : all) ShadowLogic.say(p, kind() == 1 ? "tug_brace" : "tug_pull");
        }
        if (next > -6) return;
        long now = w.getTime();
        int ok = 0;
        for (ServerPlayerEntity p : all) if (kind() == 0 ? pulled(p, now) : p.isSneaking()) ok++;
        float f = ok / (float) all.size();
        beats++;
        tries.clear();
        if (kind() == 0) {
            part(part() + MathHelper.lerp(f, -0.05f, 0.095f));
            if (f == 1) {
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 1.4f, 0.7f);
                Vec3d back = Vec3d.fromPolar(0, getYaw() + 180).multiply(0.12);
                for (ServerPlayerEntity p : all) {
                    p.addVelocity(back.x, 0, back.z);
                    p.velocityModified = true;
                }
                if (all.size() > 1 && ++good == 5) for (ServerPlayerEntity p : all) Path.done(p, Path.TUG_BEAT);
            } else good = 0;
        } else if (f < 1) { // смикнуло
            part(part() - 0.15f * (1 - f));
            Vec3d in = Vec3d.fromPolar(0, getYaw());
            for (ServerPlayerEntity p : all) if (!p.isSneaking()) {
                p.addVelocity(in.x * 0.7, 0.2, in.z * 0.7);
                p.velocityModified = true;
                p.damage(w.getDamageSources().magic(), 2);
            }
            w.playSound(null, pit().x, getY(), pit().z, SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, SoundCategory.HOSTILE, 1.6f, 0.5f);
            dataTracker.set(KIND, 2);
        } else w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1, 0.6f);
        next = every();
        if (part() >= 0.995f) wins(w, all);
        else if (part() <= 0.02f) loses(w, all);
    }

    private void wins(ServerWorld w, List<ServerPlayerEntity> all) {
        state(WON);
        part(1);
        Vec3d at = pit();
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_WARDEN_DEATH, SoundCategory.HOSTILE, 2, 0.5f);
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.HOSTILE, 2, 0.5f);
        List<ItemStack> gifts = new ArrayList<>(List.of(new ItemStack(Rope.ITEM, 2), new ItemStack(Items.BONE_BLOCK, 2), new ItemStack(Items.DIAMOND, 1 + random.nextInt(2)), new ItemStack(ModItems.DARK_MATTER, 2), new ItemStack(Items.ENDER_PEARL, 2 + random.nextInt(3))));
        for (ServerPlayerEntity p : all) {
            Path.done(p, Path.TUG);
            ShadowLogic.task(p, "tug", 0.3f);
            ShadowLogic.say(p, "tug_won");
            gifts.add(new ItemStack(ModItems.ESSENCE, 5));
            gifts.add(new ItemStack(Items.EXPERIENCE_BOTTLE, 4));
        }
        for (ItemStack s : gifts) {
            Vec3d v = getPos().subtract(at).multiply(0.055).add((random.nextDouble() - 0.5) * 0.18, 0.45 + random.nextDouble() * 0.15, (random.nextDouble() - 0.5) * 0.18);
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(w, at.x, at.y + 1.4, at.z, s, v.x, v.y, v.z);
            e.setPickupDelay(16);
            w.spawnEntity(e);
        }
    }

    private void loses(ServerWorld w, List<ServerPlayerEntity> all) {
        state(LOST);
        part(0);
        Vec3d at = pit();
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 2, 0.5f);
        for (ServerPlayerEntity p : all) {
            Vec3d in = at.subtract(p.getPos()).multiply(1, 0, 1).normalize();
            p.setVelocity(in.x * 1.3, 0.6, in.z * 1.3);
            p.velocityModified = true;
            p.damage(w.getDamageSources().magic(), 5);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 90, 0, false, false));
            ShadowLogic.say(p, "tug_lost");
        }
    }

    private void ends(String key) {
        for (ServerPlayerEntity p : ((ServerWorld) getWorld()).getPlayers()) if (p.squaredDistanceTo(this) < 30 * 30) ShadowLogic.say(p, key);
        discard();
    }

    @Override
    public boolean canHit() {
        return state() <= PULLS;
    }

    /** Ударити по канату - теж потягти: рука сама шукає, за що взятись. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.getAttacker() instanceof ServerPlayerEntity p && crew.contains(p.getUuid())) heave(p);
        else if (!getWorld().isClient && source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) discard();
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    // ---- Екран ----

    /** Наскільки воно вилізло; ривок; скільки вже триває кінець. */
    public float out = 0.45f, lastOut = 0.45f, jerk, lastJerk, over, lastOver;
    private int heard;
    /** Хто зараз тягне: номер гравця й мить, коли це бачили. */
    private static final Map<Integer, long[]> HAULERS = new HashMap<>();

    /** Наскільки відхилився, від нуля до одиниці; -1 - не тягне. */
    public static float hauls(PlayerEntity p) {
        long[] v = HAULERS.get(p.getId());
        return v == null || p.getWorld().getTime() - v[0] > 3 || p.getWorld().getTime() < v[0] ? -1 : Math.max(0, 1 - (p.getWorld().getTime() - v[1]) / 12f);
    }

    private void looks() {
        lastOut = out;
        lastJerk = jerk;
        lastOver = over;
        out += (part() - out) * 0.12f;
        jerk *= 0.86f;
        if (beat() != heard) heard = beat();
        if (kind() == 2) jerk = Math.max(jerk, 0.7f);
        for (int i = 0; i < 4; i++) if (state() == PULLS && hand(i) >= 0) {
            long now = getWorld().getTime();
            long[] v = HAULERS.computeIfAbsent(hand(i), k -> new long[]{now, now - 99});
            v[0] = now;
            if (getWorld().getEntityById(hand(i)) instanceof PlayerEntity p && p.handSwinging) v[1] = now;
        }
        over = state() >= WON ? Math.min(1, over + 0.022f) : 0;
    }
}
