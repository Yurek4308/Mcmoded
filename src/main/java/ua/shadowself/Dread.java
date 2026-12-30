package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Мобам теж страшно. Коли за кілька секунд полягло троє, четвертий інколи не витримує: кидає зброю й тікає,
 * а загнаний у кут затуляється руками. Хто втік, той уже не нападає, але може й запам'ятати: {@link Grudge}.
 */
public final class Dread {
    private static final int WINDOW = 20 * 12, REST = 20 * 150, RUNS = 20 * 18;
    private static final float OFTEN = 0.35f;

    private static final class Coward {
        MobEntity m;
        ServerPlayerEntity p;
        Vec3d last;
        int t, stuck;
        /** Чи кидає зброю й чи завмирає спершу: хто відступає поранений, той просто біжить. */
        boolean drops, cornered;
    }

    private static final Map<UUID, Deque<Long>> KILLS = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Map<UUID, Coward> ON = new HashMap<>();
    /** Кому вже досить: ці більше не нападають, доки їх не зачепити. */
    private static final Set<UUID> MEEK = new HashSet<>();

    private Dread() {
    }

    static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            Coward c = ON.remove(e.getUuid());
            MEEK.remove(e.getUuid());
            if (!(source.getAttacker() instanceof ServerPlayerEntity p) || !(e instanceof Monster)) return;
            if (c != null && c.drops) Lore.say(p, Lore.Line.MERCY);
            if (!Wonder.off) killed(p, e);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (source.getAttacker() instanceof ServerPlayerEntity && !ON.containsKey(e.getUuid())) MEEK.remove(e.getUuid());
        });
        EntityTrackingEvents.START_TRACKING.register((entity, watcher) -> {
            if (!(entity instanceof MobEntity m)) return;
            Net.Temper t = Grudge.temper(m, mood(m));
            if (t != null) ServerPlayNetworking.send(watcher, t);
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            for (Iterator<Coward> i = ON.values().iterator(); i.hasNext(); ) if (!run(i.next())) i.remove();
        });
    }

    static void clear() {
        KILLS.clear();
        NEXT.clear();
        ON.clear();
        MEEK.clear();
    }

    /** Звичайний ворог, не бос і не з нашої тіні: такий може і злякатися, і затаїти образу. */
    static boolean plain(LivingEntity e) {
        return e instanceof Monster && e instanceof PathAwareEntity && e.getMaxHealth() < 60 && e.getMaxHealth() > 9
                && !Registries.ENTITY_TYPE.getId(e.getType()).getNamespace().equals(ShadowSelf.ID);
    }

    /** 0 - спокійний, 1 - біжить, 2 - затулився. */
    static int mood(MobEntity m) {
        Coward c = ON.get(m.getUuid());
        return c == null ? 0 : c.cornered ? 2 : 1;
    }

    public static boolean scared(MobEntity m, ServerPlayerEntity p) {
        return ON.containsKey(m.getUuid()) || Grudge.peace(m) || !MEEK.isEmpty() && MEEK.contains(m.getUuid());
    }

    public static boolean runs(MobEntity m) {
        return ON.containsKey(m.getUuid());
    }

    static void tell(MobEntity m) {
        Net.Temper t = Grudge.temper(m, mood(m));
        if (t == null) t = new Net.Temper(m.getId(), 0, 0, 0);
        for (ServerPlayerEntity near : PlayerLookup.tracking(m)) ServerPlayNetworking.send(near, t);
    }

    private static void killed(ServerPlayerEntity p, LivingEntity e) {
        long now = p.getWorld().getTime();
        Deque<Long> all = KILLS.computeIfAbsent(p.getUuid(), k -> new ArrayDeque<>());
        all.add(now);
        while (!all.isEmpty() && (now - all.peek() > WINDOW || now < all.peek())) all.poll();
        if (all.size() < 3 || now < NEXT.getOrDefault(p.getUuid(), 0L) || !Wonder.may(p)) return;
        all.clear();
        if (p.getRandom().nextFloat() < OFTEN) frighten(p, e.getPos());
    }

    /** Найближчий із тих, хто це бачив, не витримує. */
    public static boolean frighten(ServerPlayerEntity p, Vec3d where) {
        List<MobEntity> near = new ArrayList<>(p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(16, 6, 16), m -> m.isAlive() && plain(m) && !ON.containsKey(m.getUuid()) && !Grudge.back(m) && !Pals.ours(m) && !m.hasVehicle() && (m.getTarget() == p || m.canSee(p))));
        if (near.isEmpty()) return false;
        near.sort(Comparator.comparingDouble(m -> m.squaredDistanceTo(where)));
        MobEntity m = near.get(0);
        begin(m, p, true);
        NEXT.put(p.getUuid(), p.getWorld().getTime() + REST);
        for (MobEntity o : near) if (o != m) { // решта теж на мить згубила запал
            o.setTarget(null);
            o.getNavigation().stop();
        }
        ShadowLogic.say(p, "dread", m.getDisplayName());
        Path.done(p, Path.DREAD);
        Lore.open(p, Lore.Page.DREAD);
        Lore.say(p, Lore.Line.DREAD);
        return true;
    }

    static void begin(MobEntity m, ServerPlayerEntity p, boolean drops) {
        Coward c = new Coward();
        c.m = m;
        c.p = p;
        c.drops = drops;
        c.last = m.getPos();
        c.t = drops ? 0 : 16;
        ON.put(m.getUuid(), c);
        tell(m);
        ShadowLogic.sound(m, SoundEvents.ENTITY_VILLAGER_NO, 0.6f);
    }

    private static boolean run(Coward c) {
        MobEntity m = c.m;
        ServerPlayerEntity p = c.p;
        if (m.isRemoved() || !m.isAlive()) return false;
        if (p.isDisconnected() || p.getWorld() != m.getWorld() || !p.isAlive()) return end(c);
        c.t++;
        ((ua.shadowself.mixin.MobEntityAccessor) m).shadowself$goals().disableControl(net.minecraft.entity.ai.goal.Goal.Control.MOVE); // з переляку не гуляють; гра сама повертає це за кілька тіків, як страх мине
        m.setTarget(null);
        m.setAttacking(false);
        if (m instanceof CreeperEntity k) k.setFuseSpeed(-1);
        ServerWorld w = (ServerWorld) m.getWorld();
        if (c.t < 16) { // дивиться на тебе, на руки, на те, що від товаришів лишилося
            m.getNavigation().stop();
            m.setVelocity(0, Math.min(0, m.getVelocity().y), 0);
            m.getLookControl().lookAt(p, 30, 30);
            if (c.t == 8) drop(m);
            return true;
        }
        double far = m.distanceTo(p);
        if (c.t > RUNS || far > 30 || far > 18 && c.t > 100 && !p.canSee(m)) return end(c);
        if ((c.t % 8 == 0 || c.t % 3 == 0 && m.getNavigation().isIdle()) && m instanceof PathAwareEntity a && !c.cornered) {
            Vec3d to = NoPenaltyTargeting.findFrom(a, 15, 6, p.getPos());
            if (to != null && to.squaredDistanceTo(p.getPos()) > far * far) m.getNavigation().startMovingTo(to.x, to.y, to.z, m instanceof net.minecraft.entity.mob.ZombieEntity ? 1.55 : 1.35);
            if (past(m, p, far)) m.getNavigation().stop(); // повз тебе не наважиться: краще вже в куток
        }
        if (c.t % 20 == 0) {
            c.stuck = m.getPos().squaredDistanceTo(c.last) < 2.6 ? c.stuck + 1 : 0;
            c.last = m.getPos();
            boolean cornered = far < 6.5 && (c.cornered || c.stuck >= 2 && c.t > 60);
            if (cornered != c.cornered) {
                c.cornered = cornered;
                tell(m);
                if (cornered) {
                    m.getNavigation().stop();
                    ShadowLogic.sound(m, SoundEvents.ENTITY_FOX_SCREECH, 0.7f);
                }
            }
        }
        if (c.cornered) {
            m.getNavigation().stop();
            if (far > 9) {
                c.cornered = false;
                c.stuck = 0;
                tell(m);
            }
        }
        return true;
    }

    /** Чи веде стежка просто повз того, від кого він тікає. */
    private static boolean past(MobEntity m, ServerPlayerEntity p, double far) {
        net.minecraft.entity.ai.pathing.Path way = m.getNavigation().getCurrentPath();
        if (way == null) return false;
        double close = Math.min(far - 0.9, 2.4);
        for (int i = way.getCurrentNodeIndex(); i < way.getLength(); i++) if (way.getNodePos(i).toCenterPos().subtract(p.getPos()).horizontalLength() < close) return true;
        return false;
    }

    private static void drop(MobEntity m) {
        ItemStack held = m.getMainHandStack();
        if (held.isEmpty()) return;
        if (m.getWorld().getGameRules().getBoolean(GameRules.DO_MOB_LOOT)) {
            ItemStack fall = held.copy();
            if (fall.isDamageable()) fall.setDamage(Math.max(fall.getDamage(), (int) (fall.getMaxDamage() * (0.35 + 0.45 * m.getRandom().nextDouble()))));
            m.dropStack(fall, 0.9f);
        }
        m.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        m.setCanPickUpLoot(false);
        m.playSound(SoundEvents.ENTITY_ITEM_BREAK, 0.6f, 0.7f);
    }

    /** Утік. Далі або забуде, або ні. */
    private static boolean end(Coward c) {
        MobEntity m = c.m;
        if (!c.p.isDisconnected() && c.p.getWorld() == m.getWorld()) Grudge.escaped(m, c.p, !c.drops);
        if (m.isRemoved()) return false;
        MEEK.add(m.getUuid());
        Net.Temper t = Grudge.temper(m, 0);
        for (ServerPlayerEntity near : PlayerLookup.tracking(m)) ServerPlayNetworking.send(near, t == null ? new Net.Temper(m.getId(), 0, 0, 0) : t);
        return false;
    }

    /** Для перевірки: без перепочинку. */
    public static void test(ServerPlayerEntity p) {
        NEXT.remove(p.getUuid());
        KILLS.remove(p.getUuid());
    }

    /** Для перевірки. */
    public static String state(MobEntity m) {
        Coward c = ON.get(m.getUuid());
        return c == null ? MEEK.contains(m.getUuid()) ? "meek" : "none" : c.t < 16 ? "freezes" : c.cornered ? "cornered" : "runs";
    }
}
