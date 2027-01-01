package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ноша. Уночі впало серце розлому, і до світанку його треба донести туди, де воно приживеться. Хто несе, той не б'ється:
 * руки зайняті, і всі вони хочуть саме його. Хто береже, той б'ється за двох. Серце важчає, тож його кидають одне одному.
 */
public final class Burden {
    /** Женуться ззаду; стоять на дорозі; темно, і дорогу бачить лише друг; серце важчає вдвічі швидше; вростає в землю. */
    public static final int CHASE = 0, WALL = 1, DARK = 2, WEIGHT = 3, BED = 4;
    public static final int LEGS = 5;
    static final int WAITS = 20 * 180, ROOTS = 20 * 32;
    /** З якої відстані друг ловить і як далеко летить. */
    private static final double CATCH = 2.3, FAR = 18;
    private static final Identifier SLOW = ShadowSelf.id("burden");
    private static AttachmentType<Long> last;
    private static final List<Burden> ALL = new ArrayList<>();

    /** Порожня колиска: покладеш її вночі, і серце впаде просто сюди. */
    public static final Item CRADLE = Curios.item("empty_cradle", new Item.Settings().maxCount(4).rarity(Rarity.RARE), 60, (p, s) -> {
        ServerWorld w = p.getServerWorld();
        String no = w.getRegistryKey() != World.OVERWORLD || !w.isSkyVisible(p.getBlockPos().up()) ? "burden_sky" : !dark(w) ? "burden_late" : w.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL ? "burden_peace" : of(p) != null || mate(p) == null ? "burden_two" : null;
        Vec3d at = no == null ? spot(w, p.getPos(), Vec3d.fromPolar(0, p.getYaw()), 7, 40) : null;
        if (no == null && at == null) no = "burden_sky";
        if (no != null) {
            ShadowLogic.say(p, no);
            return false;
        }
        begin(p, mate(p), at);
        s.decrementUnlessCreative(1, p);
        return true;
    });
    /** Пів серця: віддаєш своє життя тому, кому воно зараз потрібніше. */
    public static final Item HALF = Curios.item("half_heart", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 20 * 10, (p, s) -> give(p));

    private final ServerWorld w;
    private final FallenHeart heart;
    private final List<UUID> team = new ArrayList<>();
    private final List<RiftShade> foes = new ArrayList<>();
    private final List<Integer> order = new ArrayList<>();
    private final Set<UUID> told = new HashSet<>();
    private final int level, total;
    /** Котрий відрізок, скільки ще чекати хвилі, скільки несе теперішній, скільки разів перекинули. */
    private int leg = -1, clock, next = 60, heavy, passes, pushed = -100, thrown, caught = -200, lies, alone, roots, over = -1, sent;
    private float health = 100;
    private UUID bearer, before;
    private Vec3d stop, from, to, was, heading = Vec3d.ZERO;
    private int flight, flies;
    private boolean won;

    private Burden(ServerWorld w, Vec3d at, int level, List<ServerPlayerEntity> all) {
        this.w = w;
        this.level = level;
        total = Math.max(1, left(w));
        heart = FallenHeart.fall(w, at);
        heart.run = this;
        for (ServerPlayerEntity p : all) team.add(p.getUuid());
        List<Integer> mid = new ArrayList<>(List.of(WALL, DARK, WEIGHT));
        Collections.shuffle(mid, new java.util.Random(w.random.nextLong()));
        order.add(CHASE);
        order.addAll(mid);
        order.add(BED);
    }

    // ---- Звідки береться ----

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("burden_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        ServerTickEvents.END_SERVER_TICK.register(s -> ALL.removeIf(b -> !b.tick()));
        AttackEntityCallback.EVENT.register((p, world, hand, e, hit) -> carries(p) ? ActionResult.FAIL : ActionResult.PASS);
        UseItemCallback.EVENT.register((p, world, hand) -> carries(p) ? TypedActionResult.fail(p.getStackInHand(hand)) : TypedActionResult.pass(p.getStackInHand(hand)));
        UseBlockCallback.EVENT.register((p, world, hand, hit) -> carries(p) ? ActionResult.FAIL : ActionResult.PASS);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(e instanceof ServerPlayerEntity p) || taken <= 0) return;
            Burden b = of(p);
            if (b != null && p.getUuid().equals(b.bearer)) b.aches(Math.min(18, taken * 2.1f));
        });
    }

    static void clear() {
        ALL.clear();
    }

    private static boolean dark(ServerWorld w) {
        long t = w.getTimeOfDay() % 24000;
        return t > 12700 && t < 19500;
    }

    /** Скільки тіків лишилось до світанку. */
    private static int left(ServerWorld w) {
        return (int) MathHelper.clamp(23300 - w.getTimeOfDay() % 24000, 1, 11000);
    }

    private static boolean fits(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.isSleeping() && !d.has(ShadowData.LENT | ShadowData.SPIRIT) && !d.has(ShadowData.INSIDE) && !d.fighting() && !d.dueling();
    }

    private static ServerPlayerEntity mate(ServerPlayerEntity p) {
        ServerPlayerEntity best = null;
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o != p && fits(o) && of(o) == null && o.squaredDistanceTo(p) < 28 * 28 && (best == null || o.squaredDistanceTo(p) < best.squaredDistanceTo(p))) best = o;
        return best;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 53 || Wonder.off || d.level < 5 || !fits(p) || p.hasVehicle()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL || w.getRegistryKey() != World.OVERWORLD || !dark(w) || w.getTimeOfDay() % 24000 > 17000 || p.getAttachedOrElse(last, -9L) + 4 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(8) != 0 || of(p) != null || Siege.now() != null) return;
        ServerPlayerEntity mate = mate(p);
        if (mate == null || ShadowData.get(mate).level < 5) return;
        Vec3d at = spot(w, p.getPos(), Vec3d.fromPolar(0, p.getYaw()), 16, 70);
        if (at == null) return;
        p.setAttached(last, day);
        mate.setAttached(last, day);
        begin(p, mate, at);
    }

    /** Серце падає сюди. */
    public static Burden begin(ServerPlayerEntity p, ServerPlayerEntity mate, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        List<ServerPlayerEntity> all = new ArrayList<>(List.of(p));
        if (mate != null) all.add(mate);
        for (ServerPlayerEntity o : w.getPlayers()) if (!all.contains(o) && all.size() < 4 && fits(o) && of(o) == null && o.squaredDistanceTo(p) < 28 * 28) all.add(o);
        int level = 0;
        for (ServerPlayerEntity o : all) level += ShadowData.get(o).level;
        Burden b = new Burden(w, at, level / all.size(), all);
        ALL.add(b);
        ShadowLogic.fx(b.heart, Net.Fx.at(Net.FX_BURST, at, 3, 0, 24));
        for (int i = 0; i < 3; i++) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, 0.3f, 7 - i, 0, 180, 18 + i * 6, 0x2CE8B4));
        w.playSound(null, at.x, at.y, at.z, ModSounds.RIFT, SoundCategory.AMBIENT, 1.6f, 0.7f);
        for (ServerPlayerEntity o : all) {
            ShadowLogic.say(o, "burden_fell");
            Lore.open(o, Lore.Page.BURDEN);
            Lore.say(o, Lore.Line.BURDEN);
        }
        return b;
    }

    public static Burden of(PlayerEntity p) {
        for (Burden b : ALL) if (b.over < 0 && b.team.contains(p.getUuid())) return b;
        return null;
    }

    /** Чи зайняті руки серцем. Екран питає про це в самого серця. */
    public static boolean carries(PlayerEntity p) {
        if (!p.getWorld().isClient) {
            Burden b = ALL.isEmpty() ? null : of(p);
            return b != null && p.getUuid().equals(b.bearer);
        }
        return held.test(p);
    }

    public static java.util.function.Predicate<PlayerEntity> held = p -> false;

    /** На скільки блоків ближчим здається ворогам той, хто несе. */
    static double lures(ServerPlayerEntity p) {
        return carries(p) ? 11 : 0;
    }

    // ---- Для перевірки ----

    public int leg() {
        return leg;
    }

    public int kind() {
        return leg < 0 || leg >= order.size() ? -1 : order.get(leg);
    }

    public FallenHeart heart() {
        return heart;
    }

    public Vec3d stop() {
        return stop;
    }

    public float health() {
        return health;
    }

    public int heavy() {
        return heavy;
    }

    public int passes() {
        return passes;
    }

    public int foes() {
        foes.removeIf(f -> f.isRemoved() || !f.isAlive());
        return foes.size();
    }

    public UUID bearer() {
        return bearer;
    }

    public void order(int... kinds) {
        order.clear();
        for (int k : kinds) order.add(k);
    }

    public void hurry(int ticks) {
        roots = Math.max(roots, ROOTS - ticks);
    }

    /** Хай біда приходить негайно. */
    public void rush() {
        next = 1;
    }

    public void still() {
        next = 20 * 600;
        foes.forEach(RiftShade::vanish);
        foes.clear();
    }

    /** Перенести того, хто несе, не впустивши серця. */
    public void lead(ServerPlayerEntity p, Vec3d at) {
        was = at;
        p.requestTeleport(at.x, at.y, at.z);
    }

    public void weaken(float v) {
        health = v;
    }

    public String plot() {
        return "state " + heart.state() + " leg " + leg + " kind " + kind() + " health " + Math.round(health) + " heavy " + heavy + " foes " + foes() + " passes " + passes + " roots " + roots + " over " + over + " stop " + stop;
    }

    // ---- Хід ----

    private List<ServerPlayerEntity> here() {
        List<ServerPlayerEntity> all = new ArrayList<>();
        for (UUID id : team) if (w.getPlayerByUuid(id) instanceof ServerPlayerEntity p && p.isAlive() && !p.isSpectator() && p.squaredDistanceTo(heart) < 90 * 90) all.add(p);
        return all;
    }

    private ServerPlayerEntity bearer(List<ServerPlayerEntity> all) {
        for (ServerPlayerEntity p : all) if (p.getUuid().equals(bearer)) return p;
        return null;
    }

    private boolean tick() {
        if (heart.isRemoved() && over < 0) {
            ends(false, null);
            return false;
        }
        if (over >= 0) {
            if (++over == 1) foes.forEach(RiftShade::vanish);
            if (over < (won ? 90 : 34)) return true;
            heart.discard();
            return false;
        }
        clock++;
        List<ServerPlayerEntity> all = here();
        boolean began = leg >= 0;
        alone = all.size() < (began ? 2 : 1) ? alone + 1 : 0;
        if (!began && clock > WAITS) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "burden_sank");
            ends(false, null);
            return true;
        }
        if (began && (alone > 20 * 40 || lies > 20 * 50)) {
            ends(false, "burden_lost");
            return true;
        }
        if (w.isDay() && w.getTimeOfDay() % 24000 < 12000) {
            ends(false, began ? "burden_dawn" : null);
            return true;
        }
        foes.removeIf(f -> f.isRemoved() || !f.isAlive());
        switch (heart.state()) {
            case FallenHeart.LIES -> lies(all, began);
            case FallenHeart.CARRIED -> carried(all);
            case FallenHeart.FLIES -> flying(all);
            case FallenHeart.BEDDED -> bedded(all);
            default -> {
            }
        }
        if (over >= 0) return true;
        if (began && !all.isEmpty()) comes(all);
        heart.health(health / 100);
        if (clock % 10 == 0) show(all);
        if (health <= 0) ends(false, "burden_burst");
        return true;
    }

    /** Лежить: хто торкнеться, той і понесе. Сам-один його не підняти. */
    private void lies(List<ServerPlayerEntity> all, boolean began) {
        if (began) {
            lies++;
            health -= 0.06f;
        }
        for (ServerPlayerEntity p : all) {
            if (p.squaredDistanceTo(heart.getPos()) > 1.7 * 1.7 || !fits(p) || p.getUuid().equals(before) && clock - thrown < 24) continue;
            if (all.size() < 2) {
                if (clock % 40 == 0) ShadowLogic.say(p, "burden_two");
                continue;
            }
            take(p, false);
            return;
        }
    }

    private void take(ServerPlayerEntity p, boolean flew) {
        bearer = p.getUuid();
        heavy = lies = 0;
        was = p.getPos();
        p.stopRiding();
        ShadowData d = ShadowData.get(p);
        for (int f : new int[]{ShadowData.FORM, ShadowData.WINGS, ShadowData.PUDDLE, ShadowData.MEDITATE}) if (d.has(f)) d.set(f, false);
        p.stopUsingItem();
        heart.state(FallenHeart.CARRIED, p);
        heart.setPosition(p.getPos());
        ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.7f);
        if (flew) {
            passes++;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 50, 1, false, false));
            if (clock - caught > 90) health = Math.min(100, health + 3);
            caught = clock;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 2.2f, 4, 12));
            ShadowLogic.sound(p, ModSounds.ABSORB, 1.2f);
            if (passes >= 3) for (ServerPlayerEntity o : here()) Path.done(o, Path.BURDEN_PASS);
        }
        if (told.add(p.getUuid())) ShadowLogic.say(p, "burden_hands_full");
        if (leg < 0) step();
    }

    /** Наступний відрізок: нова зупинка й нова біда. */
    private void step() {
        leg++;
        next = 50;
        sent = 0;
        int kind = kind();
        if (kind == BED) {
            plants();
            return;
        }
        Vec3d from = heart.getPos();
        if (heading == Vec3d.ZERO) heading = Vec3d.fromPolar(0, w.random.nextInt(360));
        stop = spot(w, from, heading, 50, 70);
        if (stop == null) stop = spot(w, from, heading.multiply(-1), 34, 180);
        if (stop == null) stop = Skills.ground(w, from.add(heading.multiply(12)).add(0, 3, 0));
        heading = stop.subtract(from).multiply(1, 0, 1).normalize();
        for (ServerPlayerEntity p : here()) {
            ShadowLogic.say(p, kind == DARK && !p.getUuid().equals(bearer) ? "burden_leg_2b" : "burden_leg_" + kind);
            p.playSoundToPlayer(ModSounds.CHIME, SoundCategory.AMBIENT, 0.8f, 0.8f + 0.12f * leg);
        }
        show(here());
    }

    /** Остання зупинка: серце вростає в землю, і поки росте, його не можна лишати. */
    private void plants() {
        Vec3d at = stop == null ? heart.getPos() : stop;
        stop = at;
        free();
        bearer = null;
        heart.state(FallenHeart.BEDDED, null);
        heart.setPosition(at);
        roots = 0;
        ShadowLogic.fx(heart, Net.Fx.at(Net.FX_PUDDLE, at, 3, 2, 60));
        ShadowLogic.sound(heart, ModSounds.BIND, 0.7f);
        for (ServerPlayerEntity p : here()) ShadowLogic.say(p, "burden_leg_4");
        show(here());
    }

    private void carried(List<ServerPlayerEntity> all) {
        ServerPlayerEntity p = bearer(all);
        if (p == null || !fits(p) || was != null && p.getPos().squaredDistanceTo(was) > 12 * 12) { // упав, вийшов чи стрибнув крізь простір: серце лишається там, де було
            falls(was == null ? heart.getPos() : was);
            return;
        }
        was = p.getPos();
        if (p.hasVehicle()) p.stopRiding();
        heart.setPosition(p.getPos());
        heavy += kind() == WEIGHT ? 3 : 1;
        float load = Math.min(1, heavy / 700f);
        heart.heavy(load);
        if (clock % 5 == 0) weigh(p, load);
        if (p.getAbilities().flying) p.getAbilities().flying = false;
        ServerPlayerEntity guard = null;
        for (ServerPlayerEntity o : all) if (o != p && (guard == null || o.squaredDistanceTo(p) < guard.squaredDistanceTo(p))) guard = o;
        if (clock % 20 == 0) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 30, 0, false, false));
            if (kind() == DARK) p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false));
            // Серце чує своїх: ворогів видно крізь камінь
            for (RiftShade f : foes) if (f.squaredDistanceTo(p) < 28 * 28 && !p.canSee(f)) f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 30, 0, false, false));
            if (guard != null && guard.squaredDistanceTo(p) < 10 * 10) { // удвох легше
                guard.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 40, 0, false, false));
                guard.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 40, 0, false, false));
                if (clock % 60 == 0) p.heal(1);
                Wits.bond(w, p, guard, 0x2CE8B4, 24);
            }
            if (load >= 1 && clock % 80 == 0) ShadowLogic.say(p, "burden_heavy");
        }
        if (guard == null || guard.squaredDistanceTo(p) > 26 * 26) { // друг далеко, і серце сумує
            health -= 0.05f;
            if (clock % 100 == 0) ShadowLogic.say(p, "burden_far");
        }
        if (stop != null && p.getPos().subtract(stop).horizontalLength() < 3.4 && Math.abs(p.getY() - stop.y) < 6) {
            health = Math.min(100, health + 14);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, stop, 5, 4, 18));
            ShadowLogic.sound(p, ModSounds.AWAKEN, 1.2f);
            foes.stream().filter(f -> f.squaredDistanceTo(p) > 20 * 20).forEach(RiftShade::vanish);
            heavy = 0;
            step();
        }
    }

    private void weigh(ServerPlayerEntity p, float load) {
        EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (a == null) return;
        a.removeModifier(SLOW);
        a.addTemporaryModifier(new EntityAttributeModifier(SLOW, -0.12 - 0.3 * load, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Руки знову вільні. */
    private void free() {
        for (UUID id : team) if (w.getServer().getPlayerManager().getPlayer(id) instanceof ServerPlayerEntity p) {
            EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            if (a != null) a.removeModifier(SLOW);
        }
    }

    private void falls(Vec3d at) {
        before = bearer;
        bearer = null;
        thrown = clock;
        free();
        Vec3d g = Skills.ground(w, at.add(0, 0.5, 0));
        heart.state(FallenHeart.LIES, null);
        heart.heavy(0);
        heart.setPosition(g);
        health -= 6;
        ShadowLogic.sound(heart, ModSounds.SPLAT, 0.6f);
        for (ServerPlayerEntity o : here()) ShadowLogic.say(o, "burden_dropped");
    }

    /** Кидає серце другові. Коли друг далеко чи не там, воно просто впаде. */
    static void toss(ServerPlayerEntity p) {
        Burden b = of(p);
        if (b == null || !p.getUuid().equals(b.bearer) || b.heart.state() != FallenHeart.CARRIED) return;
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1);
        ServerPlayerEntity best = null;
        double most = 0.55;
        for (ServerPlayerEntity o : b.here()) {
            if (o == p || o.squaredDistanceTo(p) > FAR * FAR) continue;
            double k = o.getPos().add(0, 1, 0).subtract(eye).normalize().dotProduct(look);
            if (k > most) {
                most = k;
                best = o;
            }
        }
        Vec3d end = best != null ? Blows.ahead(best, 8).add(0, 0.9, 0) : Skills.ground(b.w, p.getPos().add(look.multiply(1, 0, 1).normalize().multiply(6)).add(0, 2, 0));
        b.before = p.getUuid();
        b.bearer = null;
        b.free();
        b.from = p.getPos().add(0, 1.1, 0);
        b.to = end;
        b.flight = 0;
        b.flies = MathHelper.clamp((int) (b.from.distanceTo(end) * 1.3), 7, 20);
        b.thrown = b.clock;
        b.heart.state(FallenHeart.FLIES, null);
        b.heart.heavy(0);
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        ShadowLogic.sound(p, ModSounds.WHOOSH, 0.9f);
    }

    private void flying(List<ServerPlayerEntity> all) {
        flight++;
        float t = flight / (float) flies;
        Vec3d at = from.lerp(to, t).add(0, 4 * t * (1 - t) * (0.8 + from.distanceTo(to) * 0.12), 0);
        heart.setPosition(at.add(0, -1.05, 0));
        if (t > 0.3f) for (ServerPlayerEntity p : all) if (!p.getUuid().equals(before) && fits(p) && p.getPos().add(0, 1, 0).squaredDistanceTo(at) < CATCH * CATCH) {
            take(p, true);
            return;
        }
        if (t < 1) return;
        health -= 4;
        heart.state(FallenHeart.LIES, null);
        heart.setPosition(Skills.ground(w, at.add(0, 0.4, 0)));
        ShadowLogic.sound(heart, ModSounds.SPLAT, 0.7f);
    }

    /** Поштовх серцем: усе довкола відлітає, але серце за це платить. */
    static void push(ServerPlayerEntity p) {
        Burden b = of(p);
        if (b == null || !p.getUuid().equals(b.bearer) || b.clock - b.pushed < 64) return;
        b.pushed = b.clock;
        b.health -= 4;
        b.heart.health(b.health / 100);
        Vec3d at = p.getPos();
        for (int i = 0; i < 2; i++) Hush.send(b.w, new Net.Ripple(at.x, at.y, at.z, 0.4f, 6 - i * 1.4f, 0, 180, 11 + 3 * i, 0x2CE8B4));
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, at.add(0, 1, 0), 1.6f, 4, 14));
        ShadowLogic.sound(p, ModSounds.BURST, 1.1f);
        ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.6f);
        for (LivingEntity e : ShadowLogic.enemies(p, at, 6)) {
            e.takeKnockback(1.25, at.x - e.getX(), at.z - e.getZ());
            if (e instanceof RiftShade s) s.stagger(30);
            else e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 3), p);
        }
    }

    private void bedded(List<ServerPlayerEntity> all) {
        // Тримає той, хто стоїть поруч: доки стоїть, руки на серці
        ServerPlayerEntity by = null;
        for (ServerPlayerEntity p : all) if (fits(p) && p.getPos().subtract(stop).horizontalLength() < 2.7 && Math.abs(p.getY() - stop.y) < 3 && (by == null || p.getUuid().equals(bearer))) by = p;
        UUID now = by == null ? null : by.getUuid();
        if (now == null ? bearer != null : !now.equals(bearer)) {
            bearer = now;
            heart.state(FallenHeart.BEDDED, by);
        }
        if (by != null) roots++;
        else if (clock % 80 == 0) for (ServerPlayerEntity p : all) ShadowLogic.say(p, "burden_hold");
        if (clock % 20 == 0) {
            if (by != null) by.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 30, 0, false, false));
            for (ServerPlayerEntity o : all) if (o != by) o.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 40, 0, false, false));
            if (by != null) for (RiftShade f : foes) if (f.squaredDistanceTo(heart) < 28 * 28 && !by.canSee(f)) f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 30, 0, false, false));
        }
        if (clock % 8 == 0) for (RiftShade f : foes) if (by == null && f.squaredDistanceTo(heart) < 9) health -= 0.9f; // ніхто не тримає, то вони його гризуть
        if (roots >= ROOTS) ends(true, null);
    }

    private void aches(float by) {
        health -= by;
        heart.health(health / 100);
        ShadowLogic.sound(heart, ModSounds.HEARTBEAT, 1.5f);
    }

    // ---- Хто йде на серце ----

    private void comes(List<ServerPlayerEntity> all) {
        if (--next > 0 || heart.state() == FallenHeart.DONE) return;
        int kind = kind(), n = all.size(), most = kind == BED ? 3 + n : 2 + n;
        if (foes.size() >= most) {
            next = 30;
            return;
        }
        Vec3d at = heart.getPos(), ahead = heading;
        switch (kind) {
            case CHASE -> {
                for (int i = 0; i < n - 1; i++) send(RiftShade.Kind.STALKER, at.add(ahead.multiply(-13)), 4);
                next = 120;
            }
            case WALL -> {
                if (sent == 0) {
                    send(RiftShade.Kind.BRUTE, at.add(ahead.multiply(20)), 3);
                    for (int i = 0; i < n - 1; i++) send(RiftShade.Kind.ARCHER, at.add(ahead.multiply(25)), 6);
                } else send(w.random.nextBoolean() ? RiftShade.Kind.STALKER : RiftShade.Kind.ARCHER, at.add(ahead.multiply(16)), 6);
                next = 190;
            }
            case DARK -> {
                send(RiftShade.Kind.STALKER, at.add(Vec3d.fromPolar(0, w.random.nextInt(360)).multiply(12)), 4);
                next = 130;
            }
            case WEIGHT -> {
                send(sent == 0 ? RiftShade.Kind.BRUTE : RiftShade.Kind.STALKER, at.add(ahead.multiply(-12)), 5);
                next = 150;
            }
            default -> {
                boolean heavy = level >= 14 && sent == 3;
                send(heavy ? RiftShade.Kind.GUARDIAN : sent % 3 == 2 ? RiftShade.Kind.BRUTE : sent % 3 == 1 ? RiftShade.Kind.ARCHER : RiftShade.Kind.STALKER, at.add(Vec3d.fromPolar(0, w.random.nextInt(360)).multiply(14)), 4);
                next = Math.max(60, 130 - 14 * n);
            }
        }
        sent++;
    }

    private void send(RiftShade.Kind k, Vec3d near, int wide) {
        for (int i = 0; i < 12; i++) {
            double x = near.x + (w.random.nextDouble() - 0.5) * 2 * wide, z = near.z + (w.random.nextDouble() - 0.5) * 2 * wide;
            if (!w.isChunkLoaded(MathHelper.floor(x) >> 4, MathHelper.floor(z) >> 4)) continue;
            Vec3d at = new Vec3d(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z)), z);
            if (Math.abs(at.y - heart.getY()) > 12 || !Sense.safe(w, at) || at.squaredDistanceTo(heart.getPos()) < 36) continue;
            RiftShade e = RiftShade.create(w, k, Math.max(1, Math.round(level * 0.85f)), at);
            e.poor();
            w.spawnEntity(e);
            ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, at, 1.4f, 2, 30));
            ShadowLogic.sound(e, ModSounds.FLOW_OUT, 0.8f);
            foes.add(e);
            return;
        }
    }

    /** Суха рівна місцина приблизно на такій відстані в такий бік. */
    static Vec3d spot(ServerWorld w, Vec3d from, Vec3d way, double far, float wide) {
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        Vec3d best = null;
        double least = 1e9;
        for (int i = 0; i < 40; i++) {
            Vec3d at = from.add(Vec3d.fromPolar(0, yaw + (w.random.nextFloat() - 0.5f) * 2 * wide * (i < 24 ? 0.6f : 1)).multiply(far * (0.85 + 0.3 * w.random.nextDouble())));
            int x = MathHelper.floor(at.x), z = MathHelper.floor(at.z);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            BlockPos b = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!w.getFluidState(b.down()).isEmpty() || !w.getFluidState(b).isEmpty() || !w.getBlockState(b.down()).isSolidBlock(w, b.down())) continue;
            double d = Math.abs(b.getY() - from.y);
            if (d > 16 || d >= least) continue;
            least = d;
            best = Vec3d.ofBottomCenter(b);
            if (d < 3 && i > 8) break;
        }
        return best;
    }

    // ---- Кінець ----

    private void show(List<ServerPlayerEntity> all) {
        for (ServerPlayerEntity p : all) {
            if (!ServerPlayNetworking.canSend(p, Net.Quest.ID)) continue;
            boolean bed = kind() == BED, blind = kind() == DARK && p.getUuid().equals(bearer), lost = heart.state() == FallenHeart.LIES;
            Vec3d at = lost ? heart.getPos() : stop;
            ServerPlayNetworking.send(p, new Net.Quest(bed ? Net.Quest.ROOTS : leg < 0 ? Net.Quest.FELL : Net.Quest.BURDEN, bed ? Math.max(1, ROOTS - roots) : left(w), bed ? ROOTS : total, Math.max(0, leg), LEGS - 1, heart.getId(), at == null || blind ? 0 : at.x, at == null || blind ? 0 : at.y, at == null || blind ? 0 : at.z));
        }
    }

    private void ends(boolean good, String why) {
        over = 0;
        won = good;
        bearer = null;
        free();
        List<ServerPlayerEntity> all = new ArrayList<>();
        for (UUID id : team) if (w.getServer().getPlayerManager().getPlayer(id) instanceof ServerPlayerEntity p) all.add(p);
        for (ServerPlayerEntity p : all) {
            ServerPlayNetworking.send(p, Net.Quest.NONE);
            if (why != null) ShadowLogic.say(p, why);
        }
        if (heart.isRemoved()) return;
        heart.state(good ? FallenHeart.DONE : FallenHeart.BURST, null);
        Vec3d at = heart.getPos();
        if (!good) {
            ShadowLogic.fx(heart, Net.Fx.at(Net.FX_BURST, at, 3, 0, 20));
            ShadowLogic.sound(heart, ModSounds.SPLAT, 0.5f);
            if (leg > 0) net.minecraft.util.ItemScatterer.spawn(w, at.x, at.y + 0.4, at.z, new ItemStack(ModItems.ESSENCE, 2 * leg));
            return;
        }
        for (int i = 0; i < 5; i++) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, 0.4f, 16 - 2.4f * i, 0, 180, 24 + 7 * i, i % 2 == 0 ? 0x2CE8B4 : 0xD0FFF0));
        ShadowLogic.sound(heart, ModSounds.AWAKEN, 0.8f);
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.AMBIENT, 1.6f, 0.7f);
        for (ServerPlayerEntity p : all) {
            if (p.getWorld() != w || p.squaredDistanceTo(at) > 90 * 90) continue;
            ShadowLogic.say(p, "burden_done");
            Path.done(p, Path.BURDEN);
            ShadowLogic.task(p, "burden", 0.4f);
            for (ItemStack s : List.of(new ItemStack(HALF), new ItemStack(ModItems.HEART), new ItemStack(ModItems.CORE), new ItemStack(ModItems.ESSENCE, 8 + passes))) p.getInventory().offerOrDrop(s);
        }
    }

    // ---- Пів серця ----

    private static boolean give(ServerPlayerEntity p) {
        LivingEntity best = null;
        float need = 0.995f;
        for (LivingEntity e : p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(20, 10, 20), e -> e != p && e.isAlive() && (e instanceof ServerPlayerEntity o && !o.isSpectator() || e instanceof TameableEntity t && p.getUuid().equals(t.getOwnerUuid()) || e instanceof MobEntity m && Pals.ours(m)))) {
            float k = e.getHealth() / e.getMaxHealth() - (e instanceof PlayerEntity ? 0.3f : 0);
            if (e.getHealth() < e.getMaxHealth() && k < need) {
                need = k;
                best = e;
            }
        }
        float mine = Math.min(8, p.getHealth() - 2);
        if (best == null || mine < 1) {
            ShadowLogic.say(p, best == null ? "half_none" : "half_weak");
            return false;
        }
        p.setHealth(p.getHealth() - mine);
        best.heal(mine * 1.5f);
        best.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0), p);
        Wits.bond(p.getServerWorld(), p, best, 0xFF5A7A, 30);
        ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.9f);
        ShadowLogic.sound(best, ModSounds.HEARTBEAT, 1.2f);
        ShadowLogic.puff(best, 8);
        ShadowLogic.say(p, "half_gave", best.getDisplayName());
        if (best instanceof ServerPlayerEntity o) ShadowLogic.say(o, "half_got", p.getDisplayName());
        return true;
    }
}
