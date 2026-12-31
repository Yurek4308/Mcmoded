package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * Зграя гончих: полює разом. Нишпорить низкою, почує здобич - ватажок завиє; далі підкрадаються, поки на них не дивляться,
 * беруть у коло й кусають зі спини, а той, хто попереду, лише лякає. Без ватажка зграя сиплеться.
 */
final class Hunt {
    enum Mode {ROAM, HOWL, STALK, RING, HUNT, BREAK, LURK}

    final List<AbyssHound> all = new ArrayList<>();
    Mode mode = Mode.ROAM;
    int time;
    LivingEntity prey;
    /** Друга здобич: коли вас кілька, зграя ділиться. */
    private LivingEntity other;
    private int relay;
    Herd herd;
    Vec3d goal;
    /** Кут, від якого зграя рахує свої місця в колі, і в який бік кружляє. */
    double turn;
    int way = 1, swap = 90, next = 40, last = -1;
    private long thought = -1;
    private int bored, lost;
    boolean headless;

    void add(AbyssHound h) {
        all.add(h);
        h.pack = this;
    }

    AbyssHound alpha() {
        for (AbyssHound h : all) if (h.alpha()) return h;
        return all.isEmpty() ? null : all.get(0);
    }

    private void turn(Mode m) {
        mode = m;
        time = 0;
    }

    /** Кого пильнує саме цей пес. */
    LivingEntity prey(AbyssHound h) {
        return other != null && other != prey && mode == Mode.RING && all.indexOf(h) % 2 == 1 ? other : prey;
    }

    /** Кожні кілька секунд роздивляється: кого поранено, того й гнати, а решті - відвертати очі. */
    private void split(AbyssHound a) {
        if (!(prey instanceof ServerPlayerEntity) || Wits.level(a) == 0) {
            other = null;
            return;
        }
        List<ServerPlayerEntity> near = Wits.party(a, 30);
        near.removeIf(p -> !a.home(p.getPos(), 5));
        if (near.size() < 2 || all.size() < 3) {
            other = null;
            return;
        }
        ServerPlayerEntity weak = near.stream().min(java.util.Comparator.comparingDouble(p -> p.getHealth() / p.getMaxHealth() + (p == prey ? -0.1 : 0))).get();
        prey = weak;
        near.remove(weak);
        other = near.contains(other) ? other : near.get(0);
    }

    /** Одна вкусила - друга вже летить: доки ти відбиваєшся від першої. */
    void bitten(AbyssHound by) {
        if (relay > 0 || mode != Mode.RING || by.getRandom().nextFloat() > Wits.eager(by, by.alpha() ? 0.15f : 0)) return;
        relay = Wits.level(by);
        next = 7;
        AbyssHound a = alpha();
        a.mind.opens(relay);
    }

    Vec3d middle() {
        Vec3d m = Vec3d.ZERO;
        for (AbyssHound d : all) m = m.add(d.getPos());
        return m.multiply(1.0 / Math.max(1, all.size()));
    }

    void think(ServerWorld w) {
        if (thought == w.getTime()) return;
        thought = w.getTime();
        boolean had = all.stream().anyMatch(AbyssHound::alpha);
        all.removeIf(h -> h.isRemoved() || !h.isAlive());
        if (all.isEmpty()) return;
        AbyssHound a = alpha();
        Random r = a.getRandom();
        time++;
        if (had && !headless && !a.alpha()) { // ватажка немає: врозтіч
            headless = true;
            for (AbyssHound h : all) h.scare(70 + r.nextInt(40), prey);
            turn(Mode.BREAK);
            ShadowLogic.sound(a, ModSounds.HOUND, 1.5f);
            return;
        }
        if (prey != null && (!prey.isAlive() || prey.isRemoved() || prey.getWorld() != w || prey instanceof PlayerEntity p && (p.isCreative() || p.isSpectator()) || prey.squaredDistanceTo(middle()) > 34 * 34 || !a.home(prey.getPos(), 9) && ++lost > 60)) {
            prey = other != null && other.isAlive() && other.getWorld() == w && other != prey ? other : null;
            other = null;
            lost = 0;
            if (prey == null) turn(Mode.ROAM);
        }
        if (prey == null && mode != Mode.HUNT && mode != Mode.HOWL && time % 7 == 0) seek(w, a);
        switch (mode) {
            case ROAM -> {
                if (goal == null || time % 260 == 0 || a.getPos().subtract(goal).horizontalLength() < 1.5) goal = a.somewhere(w, 6, 20);
                if (time % 20 == 0 && --bored < 0) hunt(w, a);
            }
            case HOWL -> {
                if (time > 46) turn(prey != null ? Mode.STALK : herd != null ? Mode.HUNT : Mode.ROAM);
            }
            case STALK -> {
                double near = 99;
                for (AbyssHound h : all) near = Math.min(near, h.distanceTo(prey));
                if (time > 170 || near < 4.6) ring();
            }
            case RING -> {
                if (time % 60 == 5) split(a);
                if (Wits.level(a) > 0) {
                    if (time % 5 == 0) for (AbyssHound h : all) if (h.ready() && Sense.aimed(h, prey)) h.dodge(prey);
                    high = a.mind.perched(prey) ? high + 1 : Math.max(0, high - 3);
                    if (high > 90) { // виліз, куди не дострибнути: відходять, лягають у траву й чекають, поки злізеш
                        high = 0;
                        turn(Mode.LURK);
                        ShadowLogic.sound(a, ModSounds.WHINE, 0.9f);
                        return;
                    }
                }
                turn += way * 0.036;
                if (--swap < 0) { // усі разом міняють бік: збиває з ліку
                    way = -way;
                    swap = 70 + r.nextInt(90);
                }
                if (--next < 0) send(r);
            }
            case LURK -> {
                double near = 99;
                for (AbyssHound h : all) near = Math.min(near, h.distanceTo(prey));
                boolean down = time > 30 && prey.isOnGround() && !a.mind.perched(prey);
                if (down || near < 5 || time > 700) {
                    turn(Mode.RING);
                    next = down ? 3 : 24;
                    if (down) {
                        a.howl();
                        relay = Wits.level(a);
                        a.mind.opens(relay);
                    }
                }
            }
            case HUNT -> {
                if (herd == null || herd.all.isEmpty() || time > 360) {
                    herd = null;
                    bored = 40 + r.nextInt(40);
                    turn(Mode.ROAM);
                } else if (time % 30 == 1) herd.bolt(w, a);
            }
            case BREAK -> {
                if (all.size() <= 1) { // останній не вертається
                    if (time > 60) {
                        if (prey instanceof net.minecraft.server.network.ServerPlayerEntity p && p.isAlive()) Kennel.orphan(p, all.get(0).home());
                        all.get(0).slink();
                    }
                } else if (time > 110) {
                    next = 30;
                    turn(prey == null ? Mode.ROAM : Mode.RING);
                }
            }
        }
    }

    /** Хтось ударив: ховатися вже нема чого. */
    void ring() {
        if (mode == Mode.RING || mode == Mode.BREAK) return;
        turn(Mode.RING);
        next = 24;
        if (prey != null) {
            Vec3d to = alpha().getPos().subtract(prey.getPos());
            turn = Math.atan2(to.z, to.x);
        }
    }

    void provoke(LivingEntity e) {
        if (prey == null) prey = e;
        if (mode == Mode.ROAM || mode == Mode.HOWL || mode == Mode.HUNT || mode == Mode.STALK || mode == Mode.LURK) ring();
    }

    private void seek(ServerWorld w, AbyssHound a) {
        ServerPlayerEntity best = null;
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive() || !a.home(p.getPos(), 5) || Curios.quiet(p)) continue;
            double far = p.distanceTo(a), hear = p.isSneaking() ? 9 : p.isSprinting() ? 26 : 19;
            if (far < hear && (best == null || far < best.distanceTo(a))) best = p;
        }
        if (best == null) return;
        prey = best;
        lost = 0;
        turn(Mode.HOWL);
        a.howl();
        Lore.say(best, Lore.Line.HOUNDS);
    }

    /** Сарни неподалік: погнати їх. */
    private void hunt(ServerWorld w, AbyssHound a) {
        bored = 25 + a.getRandom().nextInt(40);
        for (AbyssDeer d : w.getEntitiesByClass(AbyssDeer.class, a.getBoundingBox().expand(30, 9, 30), k -> k.herd != null && !k.kept())) {
            herd = d.herd;
            turn(Mode.HOWL);
            a.howl();
            return;
        }
    }

    /** Кого послати цього разу: того, хто за спиною. Той, хто перед очима, водночас удає напад. */
    private void send(Random r) {
        next = 26 + r.nextInt(22) + (headless ? 22 : 0) - Math.min(8, all.size() * 2);
        int busy = 0;
        for (AbyssHound h : all) if (h.striking()) busy++;
        AbyssHound a = alpha();
        if (relay <= 0) next = Wits.rest(a, next);
        if (prey == null || relay <= 0 && busy >= (all.size() > 3 ? 2 : 1) + (other != null ? 1 : 0)) return;
        Vec3d look = Vec3d.fromPolar(0, prey.getHeadYaw());
        AbyssHound back = null, front = null;
        double low = 9, high = -9;
        for (AbyssHound h : all) {
            if (!h.ready()) continue;
            LivingEntity mine = prey(h);
            Vec3d to = h.getPos().subtract(mine.getPos()).multiply(1, 0, 1).normalize();
            double dot = to.dotProduct(mine == prey ? look : Vec3d.fromPolar(0, mine.getHeadYaw())) + (h.getId() == last ? 0.7 : 0) + r.nextDouble() * 0.5;
            if (dot < low) {
                low = dot;
                back = h;
            }
            if (dot > high) {
                high = dot;
                front = h;
            }
        }
        if (back == null) return;
        last = back.getId();
        if (relay > 0) {
            relay--;
            next = relay > 0 ? 9 : 34;
            a.mind.next();
            if (relay == 0) a.mind.tires(Wits.BREATH);
        }
        boolean both = front != back && Wits.level(a) > 0 && busy == 0 && r.nextInt(5 - Wits.level(a)) == 0; // кліщі: один по ногах, другий на горло
        if (both) front.strike(AbyssHound.RUSH);
        else if (front != back && high > 0.2) front.feint();
        back.strike(!both && front != back && r.nextInt(3) == 0 ? AbyssHound.RUSH : AbyssHound.COIL);
    }

    /** Місце цього пса в колі. */
    Vec3d slot(AbyssHound h, double wide) {
        int i = Math.max(0, all.indexOf(h));
        double a = turn + i * MathHelper.TAU / Math.max(1, all.size()) + 0.22 * Math.sin(h.age * 0.05 + i), r = wide + 0.7 * Math.sin(h.age * 0.071 + i * 2);
        return prey(h).getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    private int high;

    /** Засідка: кожна лягає подалі, так, щоб перекрити дорогу. */
    Vec3d lurk(AbyssHound h) {
        int i = Math.max(0, all.indexOf(h));
        double a = turn + i * MathHelper.TAU / Math.max(1, all.size());
        return prey.getPos().add(Math.cos(a) * 11, 0, Math.sin(a) * 11);
    }

    /** Під час скрадання - півколом, щораз ближче. */
    Vec3d arc(AbyssHound h) {
        int i = Math.max(0, all.indexOf(h)), n = Math.max(1, all.size() - 1);
        Vec3d from = middle().subtract(prey.getPos());
        double a = Math.atan2(from.z, from.x) + (i / (double) n - 0.5) * 2.3, r = Math.max(4, 10.5 - time * 0.045);
        return prey.getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    static Entity nearest(List<? extends Entity> list, Vec3d at) {
        Entity best = null;
        for (Entity e : list) if (best == null || e.squaredDistanceTo(at) < best.squaredDistanceTo(at)) best = e;
        return best;
    }
}
