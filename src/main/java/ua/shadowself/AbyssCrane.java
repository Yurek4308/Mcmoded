package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Білий журавель із лічилки Зорі. Живе в парі: разом здіймаються, летять крилом до крила, танцюють одне перед одним.
 * Вклонися йому двічі - вклониться у відповідь. Від галасу здіймається, а кривдника зустріне розкритими крилами.
 */
public class AbyssCrane extends AbyssBeast {
    public static final int STAND = 0, WALK = 1, PECK = 2, BOW = 3, DANCE = 4, FLY = 5, PREEN = 6, SLEEP = 7, DISPLAY = 8, RUNUP = 9, FISH = 10;
    private static final int DANCING = 170;

    private Vec3d goal;
    private int lasts = 60, bows, sinceBow, cool;
    private boolean low, thanks;
    private ServerPlayerEntity partner;
    private Entity foe;
    /** Дорога польоту: точки, крізь які йде крива, і скільки вже пролетів. */
    private List<Vec3d> route = List.of();
    private double flown;
    private float bent;
    /** За ким летить крилом до крила. */
    private AbyssCrane lead;
    private int wing = 1;

    public AbyssCrane(EntityType<? extends AbyssCrane> type, World world) {
        super(type, world);
        byHand();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld w) || isRemoved() || hopping()) return;
        if (cool > 0) cool--;
        if (state() == FLY) {
            fly(w);
            return;
        }
        if (state() == RUNUP) { // розбіг: кілька широких кроків, крила вже працюють
            Vec3d to = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(3));
            boolean stuck = run(w, to, 0.27, 6) < 0;
            ahead(0.4f);
            if (inState > 13 || stuck) launch(w);
            return;
        }
        PlayerEntity p = close(8.5);
        sinceBow++;
        if (p instanceof ServerPlayerEntity s && (state() < BOW || state() == PREEN || state() == FISH)) greet(s);
        else low = false;
        if (state() != DANCE && state() != DISPLAY && p instanceof ServerPlayerEntity s && s.isSprinting() && !Fauna.friend(s, species()) && !kept() && s.squaredDistanceTo(this) < 30) {
            soar(w);
            return;
        }
        if (age % 8 == 0 && state() != DISPLAY && cool == 0) {
            Entity h = AbyssHound.near(w, getPos(), 9);
            if (h != null) display(h);
        }
        switch (state()) {
            case STAND -> {
                halt();
                if (p != null && p.squaredDistanceTo(this) < 49) gaze(p, 0.12f);
                else { // роздивляється: шия рушає ривками, як у птаха
                    double a = Math.toRadians(getYaw()) + 1.1 * Math.sin(Math.floor(age / 23.0) * 2.4 + getId());
                    gaze(getX() - Math.sin(a) * 6, getEyeY(), getZ() + Math.cos(a) * 6, 0.3f);
                }
                if (inState > lasts) next(w);
            }
            case WALK -> {
                ahead(0.2f);
                // Ступає з паузами: крок, завмер, крок
                double top = (inState + getId() * 7) % 44 < 31 ? 0.095 : 0.012, left = goal == null ? 0 : run(w, goal, top, 6);
                if (inState > 220 || left < 0.5) rest();
            }
            case PECK, PREEN, FISH -> {
                halt();
                ahead(0.2f);
                if (state() == FISH && inState % 47 == 38) w.spawnParticles(ModParticles.DROP, beak(0.9).x, getY() + 0.1, beak(0.9).z, 6, 0.08, 0.03, 0.08, 0.06);
                if (inState > lasts) rest();
            }
            case SLEEP -> {
                halt();
                if (p != null && !p.isSneaking() && p.squaredDistanceTo(this) < 25 || inState > 900) rest();
            }
            case DISPLAY -> threaten(w);
            case BOW -> {
                halt();
                if (partner != null) {
                    turnTo(partner.getX(), partner.getZ(), 12);
                    gaze(partner, 0.3f);
                }
                if (inState > 34) {
                    if (thanks) {
                        state(DANCE);
                        call(1.15f);
                        for (AbyssCrane c : w.getEntitiesByClass(AbyssCrane.class, getBoundingBox().expand(12), c -> c != this && c.state() < BOW)) c.state(DANCE);
                        if (partner != null) {
                            Fauna.befriend(partner, species());
                            Lore.say(partner, Lore.Line.CRANE);
                        }
                    } else rest();
                }
            }
            default -> dance(w);
        }
    }

    private Vec3d beak(double far) {
        return getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(far));
    }

    /** Для плівок: просто зараз затанцювати чи здійнятися. */
    public void test(int what) {
        if (what == FLY && getWorld() instanceof ServerWorld w) soar(w);
        else if (what == DISPLAY) display(close(30));
        else {
            state(what);
            lasts = 300;
        }
    }

    // ---- Танок ----

    /** Пара кружляє одне навпроти одного: підскік, розкриті крила, уклін, і в повітря летить травинка. */
    private void dance(ServerWorld w) {
        AbyssCrane mate = mate(w, 9);
        if (inState % 22 == 11) w.spawnParticles(ModParticles.SPARK, getX(), getY() + 1.4, getZ(), 3, 0.6, 0.5, 0.6, 0.02);
        if (inState % 74 == 40) call(1.25f);
        if (mate != null && mate.state() == DANCE) {
            Vec3d mid = getPos().lerp(mate.getPos(), 0.5), off = getPos().subtract(mid).multiply(1, 0, 1);
            double far = off.length(), a = Math.atan2(off.z, off.x) + 0.035, r = far + (1.35 + 0.45 * Math.sin(inState * 0.07) - far) * 0.06;
            double x = mid.x + Math.cos(a) * r, z = mid.z + Math.sin(a) * r, y = Fauna.floor(w, x, getY(), z, 1.3);
            if (!Double.isNaN(y)) setPosition(x, MathHelper.lerp(0.5, getY(), y), z);
            turnTo(mate.getX(), mate.getZ(), 14);
            gaze(mate, 0.3f);
        } else {
            setYaw(getYaw() + 5 * MathHelper.sin(inState * 0.14f));
            bodyYaw = headYaw = getYaw();
        }
        if (inState > DANCING) rest();
    }

    private AbyssCrane mate(ServerWorld w, double range) {
        AbyssCrane best = null;
        for (AbyssCrane c : w.getEntitiesByClass(AbyssCrane.class, getBoundingBox().expand(range), c -> c != this)) if (best == null || c.squaredDistanceTo(this) < best.squaredDistanceTo(this)) best = c;
        return best;
    }

    /** Рахує уклони: присів і підвівся - раз. */
    private void greet(ServerPlayerEntity p) {
        if (sinceBow > 50) bows = 0;
        boolean down = p.isSneaking();
        if (down && !low) {
            bows++;
            sinceBow = 0;
            face(p.getX(), p.getZ(), 0.6f);
        }
        low = down;
        if (bows < 2 || down) return;
        bows = 0;
        partner = p;
        thanks = true;
        state(BOW);
        ShadowLogic.sound(this, ModSounds.WHOOSH, 1.4f);
    }

    // ---- Крила розкриті: не підходь ----

    /** Лис бавиться чи хтось свій надто близько: сердитий випад, та й усе. */
    void tease(Entity e) {
        if (state() == FLY || state() == RUNUP || state() == SLEEP) return;
        display(e);
    }

    private void display(Entity e) {
        if (e == null || state() == FLY || state() == RUNUP) return;
        foe = e;
        cool = 260;
        state(DISPLAY);
        call(0.8f);
    }

    private void threaten(ServerWorld w) {
        if (foe == null || foe.isRemoved() || inState > 74) {
            foe = null;
            if (kept()) rest();
            else soar(w);
            return;
        }
        halt();
        turnTo(foe.getX(), foe.getZ(), 16);
        gaze(foe, 0.4f);
        if (inState % 24 != 18) return;
        ShadowLogic.sound(this, ModSounds.WHOOSH, 0.9f);
        if (foe instanceof AbyssFox || foe.squaredDistanceTo(this) > 3.2 * 3.2) return;
        // Помах крила відкидає, але майже не ранить
        Vec3d go = foe.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
        if (foe instanceof LivingEntity l && !(foe instanceof ServerPlayerEntity p && (p.isCreative() || p.isSpectator()))) l.damage(getDamageSources().mobAttack(this), foe instanceof ServerPlayerEntity ? 1 : 3);
        foe.setVelocity(go.x * 0.75, 0.34, go.z * 0.75);
        foe.velocityModified = true;
    }

    @Override
    protected void struck(Entity by) {
        if (state() == FLY || !(getWorld() instanceof ServerWorld)) return;
        if (by.squaredDistanceTo(this) < 25 && cool == 0) display(by);
        else soar((ServerWorld) getWorld());
    }

    // ---- На землі ----

    private void rest() {
        state(STAND);
        thanks = false;
        lasts = 50 + random.nextInt(150);
    }

    private void next(ServerWorld w) {
        int r = random.nextInt(20);
        if (r < 4) {
            state(PECK);
            lasts = 40 + random.nextInt(50);
        } else if (r < 7) {
            state(FISH); // стоїть, як статуя, і раптом бʼє дзьобом
            lasts = 90 + random.nextInt(110);
        } else if (r < 10) {
            state(PREEN);
            lasts = 60 + random.nextInt(70);
        } else if (r < 17) {
            AbyssCrane m = mate(w, 24);
            Vec3d near = m != null && m.squaredDistanceTo(this) > 49 ? m.getPos() : getPos();
            goal = somewhere(w, near, 2, 6);
            if (goal == null) rest();
            else state(WALK);
        } else if (r == 17 && close(16) == null) state(SLEEP);
        else if (r == 18) {
            AbyssCrane m = mate(w, 8);
            if (m == null || m.state() > PECK) rest();
            else { // разом веселіше
                state(DANCE);
                m.state(DANCE);
                call(1.1f);
            }
        } else if (!kept() && random.nextInt(3) == 0) soar(w);
        else {
            rest();
            call(1);
        }
    }

    // ---- Небо ----

    /** Здійнятися: розбіг, коло над островом і сісти деінде. Пара летить слідом. */
    private void soar(ServerWorld w) {
        if (state() == FLY || state() == RUNUP) return;
        goal = null;
        for (int i = 0; i < 24 && goal == null; i++) {
            Vec3d to = somewhere(w, home, 0, getPositionTargetRange());
            if (to != null && to.subtract(getPos()).horizontalLength() > 7) goal = to;
        }
        if (goal == null) {
            rest();
            return;
        }
        lead = null;
        state(RUNUP);
        call(1.1f);
        AbyssCrane m = mate(w, 16);
        if (m != null && m.lead == null && m.state() != FLY && m.state() != RUNUP && m.state() != SLEEP) {
            Vec3d by = somewhere(w, goal, 1.6, 4);
            m.goal = by == null ? goal : by;
            m.lead = this;
            m.wing = random.nextBoolean() ? 1 : -1;
            ShadowTasks.run(t -> {
                if (m.isRemoved()) return false;
                if (t < 9) return true;
                if (m.state() != FLY) m.state(RUNUP);
                return false;
            });
        }
    }

    private void launch(ServerWorld w) {
        Vec3d at = getPos(), f = Vec3d.fromPolar(0, getYaw());
        List<Vec3d> r = new ArrayList<>();
        r.add(at.subtract(f.multiply(2)));
        r.add(at);
        r.add(at.add(f.multiply(5)).add(0, 2.6, 0));
        double wide = Math.max(9, getPositionTargetRange() * 0.9), a = Math.atan2(at.z + f.z * 9 - home.z, at.x + f.x * 9 - home.x), high = home.y + 8 + random.nextInt(5);
        Vec3d to = at.subtract(home);
        double way = to.x * f.z - to.z * f.x > 0 ? -1 : 1; // куди вже повернутий, туди й коло
        int turns = 4 + random.nextInt(5);
        for (int i = 1; i <= turns; i++) {
            double b = a + way * i * 0.85;
            r.add(new Vec3d(home.x + Math.cos(b) * wide, high + 2.2 * Math.sin(i * 1.3), home.z + Math.sin(b) * wide));
        }
        over(w, r);
        Vec3d last = r.get(r.size() - 1), in = goal.subtract(last).multiply(1, 0, 1).normalize();
        r.add(goal.subtract(in.multiply(8)).add(0, 3.2, 0));
        r.add(goal.subtract(in.multiply(2.4)).add(0, 0.7, 0));
        r.add(goal);
        r.add(goal.add(in));
        route = r;
        flown = 1;
        pace = 0.27;
        bent = getYaw();
        state(FLY);
        ShadowLogic.sound(this, net.minecraft.sound.SoundEvents.ENTITY_PARROT_FLY, 0.6f);
    }

    /** Коло йде понад кронами, а не крізь них. */
    private void over(ServerWorld w, List<Vec3d> r) {
        double most = home.y + 24;
        for (int i = 3; i < r.size(); i++) {
            Vec3d p = r.get(i);
            int top = 0;
            for (int k = 0; k < 5; k++) top = Math.max(top, w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(p.x + (k == 1 ? 2 : k == 2 ? -2 : 0)), MathHelper.floor(p.z + (k == 3 ? 2 : k == 4 ? -2 : 0))));
            r.set(i, new Vec3d(p.x, Math.min(most, Math.max(p.y, top + 2.4)), p.z));
        }
        for (int again = 0; again < 4; again++) for (int i = 3; i + 1 < r.size(); i++) {
            var hit = w.raycast(new net.minecraft.world.RaycastContext(r.get(i), r.get(i + 1), net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, this));
            if (hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS) continue;
            for (int k = i; k < i + 2; k++) if (r.get(k).y < most) r.set(k, r.get(k).add(0, 3, 0));
        }
    }

    /** Крива крізь усі точки: без жодного зламу. */
    private Vec3d curve(double t) {
        int i = MathHelper.clamp((int) t, 1, route.size() - 3);
        double k = t - i, q = k * k, c = q * k;
        Vec3d a = route.get(i - 1), b = route.get(i), d = route.get(i + 1), e = route.get(i + 2);
        return a.multiply(-0.5 * c + q - 0.5 * k).add(b.multiply(1.5 * c - 2.5 * q + 1)).add(d.multiply(-1.5 * c + 2 * q + 0.5 * k)).add(e.multiply(0.5 * c - 0.5 * q));
    }

    private void fly(ServerWorld w) {
        double end = route.size() - 2, left = end - flown;
        if (route.size() < 5 || left <= 0.001) {
            land();
            return;
        }
        // Угору працює крилами й летить повільніше, униз розганяється, перед землею гальмує
        double slope = curve(Math.min(end, flown + 0.05)).y - curve(flown).y;
        double want = left < 1.6 ? 0.13 + 0.2 * left : slope > 0.05 ? 0.36 : slope < -0.05 ? 0.52 : 0.45;
        if (lead != null && !lead.isRemoved() && lead.state() == FLY && left > 2.5 && flown > 2.5) { // крилом до крила: трохи позаду й збоку
            Vec3d slot = lead.getPos().add(Vec3d.fromPolar(0, lead.bent).multiply(-2.7)).add(Vec3d.fromPolar(0, lead.bent + 90).multiply(2.5 * wing)).add(0, -0.25, 0), by = slot.subtract(getPos());
            if (lead.flown < lead.route.size() - 4) {
                Vec3d at = getPos().add(by.multiply(Math.min(0.16, 0.7 / Math.max(0.7, by.length()))));
                aim(at.subtract(getPos()), 0.25f);
                setPosition(at);
                beat();
                // Дорога лишається своя: коли ватажок піде на посадку, продовжить із цього місця
                route.set(MathHelper.clamp((int) flown, 1, route.size() - 3), at);
                return;
            }
            lead = null;
            Vec3d in = goal.subtract(getPos()).multiply(1, 0, 1).normalize(), f = Vec3d.fromPolar(0, bent);
            route = new ArrayList<>(List.of(getPos().subtract(f.multiply(4)), getPos(), getPos().add(f.multiply(5)).lerp(goal.subtract(in.multiply(8)).add(0, 3, 0), 0.4), goal.subtract(in.multiply(6)).add(0, 2.6, 0),
                    goal.subtract(in.multiply(2)).add(0, 0.6, 0), goal, goal.add(in)));
            flown = 1;
            return;
        }
        pace += (want - pace) * 0.08;
        Vec3d now = curve(flown);
        double step = 0.02;
        for (int i = 0; i < 40 && curve(Math.min(end, flown + step)).distanceTo(now) < pace; i++) step += 0.02;
        flown = Math.min(end, flown + step);
        Vec3d at = curve(flown);
        aim(at.subtract(getPos()), 0.35f);
        setPosition(at);
        beat();
    }

    private void aim(Vec3d go, float k) {
        if (go.horizontalLengthSquared() < 1e-4) return;
        bent += MathHelper.wrapDegrees(Fauna.bearing(go.x, go.z) - bent) * k;
        setYaw(bent);
        bodyYaw = headYaw = bent;
    }

    private void beat() {
        if (inState % 11 == 0) ShadowLogic.sound(this, net.minecraft.sound.SoundEvents.ENTITY_PARROT_FLY, 0.7f);
        if (inState % 90 == 50) call(1.05f);
    }

    /** Торкнувся землі: ще кілька кроків добігає. */
    private void land() {
        lead = null;
        rest();
        pace = 0.16;
        lasts = 80 + random.nextInt(80);
    }

    @Override
    protected void feel() {
        int s = state();
        lean(0, s == FLY ? 1 : s == RUNUP ? 0.55f : 0, 0.14f);
        lean(1, s == BOW ? 1 : 0, 0.16f);
        lean(2, s == DANCE ? 1 : 0, 0.12f);
        lean(3, s == PECK ? 1 : 0, 0.12f);
        lean(4, s == STAND && getId() % 3 != 0 || s == SLEEP ? 1 : 0, 0.08f);
        // Змах частіший, коли набирає висоту; униз - пливе на розкритих крилах
        turn(5, s == RUNUP ? 0.5f : 0.12f + 0.34f * MathHelper.clamp(0.5f + (float) (getY() - prevY) * 6, 0, 1));
        lean(6, MathHelper.clamp(MathHelper.wrapDegrees(getYaw() - prevYaw) * 0.09f, -0.6f, 0.6f), 0.15f);
        lean(7, s == PREEN ? 1 : 0, 0.1f);
        lean(8, s == SLEEP ? 1 : 0, 0.06f);
        lean(9, s == DISPLAY ? 1 : 0, 0.2f);
        lean(10, s == FISH ? 1 : 0, 0.12f);
        // Сідаючи, бере повітря крилами й виставляє ноги
        lean(11, s == FLY && getY() - prevY < -0.02 && getWorld().getBlockState(getBlockPos().down(2)).isSolid() ? 1 : 0, 0.12f);
    }

    private void call(float pitch) {
        getWorld().playSound(null, getX(), getY() + 1, getZ(), ModSounds.CRANE, net.minecraft.sound.SoundCategory.NEUTRAL, 1.2f, pitch + (random.nextFloat() - 0.5f) * 0.08f);
    }

    @Override
    public Fauna.Species species() {
        return Fauna.Species.CRANE;
    }

    /** Друг простягнув руку: журавель торкається її дзьобом і йде в танок. */
    @Override
    protected net.minecraft.util.ActionResult interactMob(PlayerEntity player, net.minecraft.util.Hand hand) {
        if (!player.getStackInHand(hand).isEmpty()) return net.minecraft.util.ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return net.minecraft.util.ActionResult.SUCCESS;
        if (!Fauna.friend(p, species()) || state() == FLY || state() == RUNUP || state() == DANCE) return net.minecraft.util.ActionResult.PASS;
        partner = p;
        thanks = false;
        Fauna.glad(this);
        call(1.2f);
        state(DANCE);
        return net.minecraft.util.ActionResult.CONSUME;
    }
}
