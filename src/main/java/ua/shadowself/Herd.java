package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * Гурт сарн: одна думка на всіх. Поки одні пасуться, хтось стоїть на чатах; помітить чужого - тупне, і всі зведуть голови;
 * підійдуть заблизько - зірвуться разом, дугою, зі стрибками, а далі стануть і озирнуться.
 */
final class Herd {
    enum Mode {GRAZE, DRIFT, REST, ALERT, BOLT, LOOK, COME}

    final List<AbyssDeer> all = new ArrayList<>();
    Mode mode = Mode.GRAZE;
    int time, lasts = 300;
    AbyssDeer guard;
    /** Кого стережуться або до кого йдуть. */
    Entity who;
    Vec3d goal;
    /** До якого часу ходить за тим, хто погладив. */
    long petted;
    private long thought = -1;
    private int sway = 1;

    void add(AbyssDeer d) {
        all.add(d);
        d.herd = this;
    }

    private void turn(Mode m, int lasts) {
        mode = m;
        time = 0;
        this.lasts = lasts;
    }

    private AbyssDeer head() {
        all.removeIf(Entity::isRemoved);
        return all.isEmpty() ? null : all.get(0);
    }

    Vec3d middle() {
        Vec3d m = Vec3d.ZERO;
        for (AbyssDeer d : all) m = m.add(d.getPos());
        return m.multiply(1.0 / Math.max(1, all.size()));
    }

    /** Думає один раз на тік, хто б із гурту не спитав першим. */
    void think(ServerWorld w) {
        if (thought == w.getTime()) return;
        thought = w.getTime();
        AbyssDeer h = head();
        if (h == null) return;
        Random r = h.getRandom();
        time++;
        if (guard == null || guard.isRemoved() || time % 190 == 0) guard = all.get(r.nextInt(all.size()));
        if (time % 5 == 0) watch(w, h);
        switch (mode) {
            case GRAZE -> {
                if (time < lasts) return;
                if (r.nextInt(3) == 0 && w.getClosestPlayer(h, 20) == null) turn(Mode.REST, 500 + r.nextInt(600));
                else drift(w, h, r);
            }
            case DRIFT -> {
                if (goal == null || time > lasts || h.getPos().subtract(goal).horizontalLength() < 1.6) turn(Mode.GRAZE, 500 + r.nextInt(500));
            }
            case REST -> {
                if (time > lasts) turn(Mode.GRAZE, 400 + r.nextInt(300));
            }
            case ALERT -> {
                if (who == null || who.isRemoved() || time > 150 || h.squaredDistanceTo(who) > 19 * 19) turn(Mode.GRAZE, 300 + r.nextInt(300));
            }
            case BOLT -> {
                boolean run = false;
                for (AbyssDeer d : all) run |= d.fleeing();
                if (time > 130 || time > 30 && !run) turn(Mode.LOOK, 70);
            }
            case LOOK -> {
                if (time > lasts) turn(Mode.GRAZE, 200 + r.nextInt(200));
            }
            case COME -> {
                if (!(who instanceof PlayerEntity p) || !AbyssDeer.treat(p) && w.getTime() > petted || p.squaredDistanceTo(h) > 20 * 20) turn(Mode.GRAZE, 200);
            }
        }
    }

    private void drift(ServerWorld w, AbyssDeer h, Random r) {
        goal = h.somewhere(w, h.getPos(), 6, 17);
        turn(goal == null ? Mode.GRAZE : Mode.DRIFT, goal == null ? 200 : 320);
        guard = all.get(all.size() / 2);
    }

    /** Чи є поруч хтось, на кого варто зважати. */
    private void watch(ServerWorld w, AbyssDeer h) {
        if (mode == Mode.BOLT) return;
        Vec3d mid = middle();
        Entity beast = AbyssHound.near(w, mid, 17);
        if (beast != null) {
            who = beast;
            double far = Math.sqrt(beast.squaredDistanceTo(mid));
            if (far < 9) bolt(w, beast);
            else if (mode != Mode.ALERT) alarm(beast);
            return;
        }
        ServerPlayerEntity p = (ServerPlayerEntity) w.getClosestPlayer(mid.x, mid.y, mid.z, 17, e -> e instanceof PlayerEntity k && !k.isSpectator() && k.isAlive());
        if (p == null) return;
        if (AbyssDeer.treat(p) && !p.isSprinting()) {
            if (mode != Mode.COME) {
                who = p;
                turn(Mode.COME, 0);
            }
            return;
        }
        if (h.kept() || Fauna.friend(p, Fauna.Species.DEER)) return;
        double far = Math.sqrt(p.squaredDistanceTo(mid));
        // Біжиш - чують здалеку; крадешся - підпустять майже впритул
        double shy = p.isSprinting() ? 11 : p.isSneaking() ? 2.6 : 4.4;
        if (far < shy + 1.5) bolt(w, p);
        else if (far < shy + 6 && mode != Mode.ALERT && mode != Mode.LOOK && !p.isSneaking()) alarm(p);
    }

    private void alarm(Entity e) {
        who = e;
        AbyssDeer near = all.get(0);
        for (AbyssDeer d : all) if (d.looks() != AbyssDeer.FAWN && d.squaredDistanceTo(e) < near.squaredDistanceTo(e)) near = d;
        guard = near;
        turn(Mode.ALERT, 0);
        near.stamp();
    }

    /** Зриваються всі разом, але кожен за мить після сусіда, ніби хвиля. */
    void bolt(ServerWorld w, Entity e) {
        AbyssDeer h = head();
        if (h == null) return;
        who = e;
        Vec3d mid = middle(), away = mid.subtract(e.getPos()).multiply(1, 0, 1);
        if (away.lengthSquared() < 0.01) away = new Vec3d(1, 0, 0);
        away = away.normalize();
        sway = -sway;
        Vec3d best = null;
        double most = -1e9;
        for (int i = 0; i < 16; i++) { // якнайдалі від чужого, але на землю
            Vec3d to = h.somewhere(w, mid, 9, 22);
            if (to == null) continue;
            Vec3d go = to.subtract(mid).multiply(1, 0, 1);
            double score = go.normalize().dotProduct(away) * 9 + to.distanceTo(e.getPos()) * 0.7;
            if (score > most) {
                most = score;
                best = to;
            }
        }
        goal = best == null ? mid.add(away.multiply(8)) : best;
        turn(Mode.BOLT, 0);
        for (AbyssDeer d : all) d.flee((int) Math.min(11, d.distanceTo(e) * 0.9));
    }

    /** Куди бігти саме цій: гурт тримається купно й вигинається дугою. */
    Vec3d lane(AbyssDeer d, int ran) {
        int i = all.indexOf(d);
        Vec3d go = goal.subtract(d.getPos()).multiply(1, 0, 1);
        double left = go.length();
        if (left < 0.1) return goal;
        Vec3d f = go.normalize(), side = new Vec3d(-f.z, 0, f.x);
        double bow = sway * 4.5 * MathHelper.sin(Math.min(1, ran / 70f) * MathHelper.PI) * Math.min(1, left / 8), own = (i - all.size() / 2.0) * 1.5;
        return goal.add(side.multiply(bow + own));
    }

    /** Кого наслідувати в мандрах: іде слідом за тим, хто попереду. */
    AbyssDeer before(AbyssDeer d) {
        int i = all.indexOf(d);
        return i <= 0 ? null : all.get(i - 1);
    }

    AbyssDeer other(AbyssDeer d, int looks) {
        for (AbyssDeer o : all) if (o != d && o.looks() == looks) return o;
        return null;
    }
}
