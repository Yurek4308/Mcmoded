package ua.shadowself;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Люд на ярмарку: у кожного своя справа. Одні їдять і балакають, інші танцюють, катаються, ганяють наввипередки чи просто роззираються. */
final class FairCrowd {
    /** Столи: кут, відстань. */
    static final double[][] TABLES = {{139, 15.5}, {117, 18.2}, {135.5, 18.7}, {116, 22}};
    private static final AbyssEcho.Who[] MEN = {AbyssEcho.Who.GUEST_A, AbyssEcho.Who.GUEST_B, AbyssEcho.Who.GUEST_C, AbyssEcho.Who.GUEST_E, AbyssEcho.Who.GUEST_F, AbyssEcho.Who.GUEST_H};
    private static final AbyssEcho.Who[] KIDS = {AbyssEcho.Who.GUEST_D, AbyssEcho.Who.GUEST_G};
    private static final double LOW = 9.35, HIGH = 10.9;
    private static int turn, refill;

    private FairCrowd() {
    }

    private static AbyssEcho.Who man() {
        return MEN[turn++ % MEN.length];
    }

    private static AbyssEcho.Who kid() {
        return KIDS[turn++ % KIDS.length];
    }

    private static Fair.Guest guest(ServerWorld w, AbyssEcho.Who who, Fair.Job job, AbyssEcho.Pose pose, Vec3d at, float yaw) {
        Fair.Guest g = new Fair.Guest();
        g.job = job;
        g.rest = pose;
        g.at = at;
        g.yaw = yaw;
        g.who = AbyssEcho.come(w, who, pose, at, yaw);
        Fair.GUESTS.add(g);
        return g;
    }

    private static float toward(Vec3d from, Vec3d to) {
        return Fauna.bearing(to.x - from.x, to.z - from.z);
    }

    static void unfold(ServerWorld w) {
        turn = 0;
        refill = 0;
        for (int i = 0; i < 9; i++) stroller(w, i);
        for (int i = 0; i < TABLES.length; i++) { // навпроти одне одного, з кухлями
            double a = Math.toRadians(TABLES[i][0]);
            for (int k = 0; k < (i == 1 ? 3 : 2); k++) {
                Vec3d at = Fair.near(a, TABLES[i][1], k == 2 ? 0.45 : k == 0 ? -0.35 : 0.25, k == 1 ? 0.95 : -0.95, 0.5);
                Fair.Guest g = guest(w, k == 2 ? kid() : man(), Fair.Job.TABLE, AbyssEcho.Pose.EAT, at, toward(at, Fair.at(a, TABLES[i][1])));
                g.who.gear(k == 2 ? AbyssEcho.CANDY : AbyssEcho.MUG);
                g.number = i * 3 + k;
            }
        }
        for (int i = 0; i < 7; i++) {
            Fair.Guest g = guest(w, i == 3 ? kid() : man(), Fair.Job.DANCE, AbyssEcho.Pose.DANCE, new Vec3d(FairPlan.DANCE_X, Fair.GROUND, FairPlan.DANCE_Z), 0);
            g.number = i;
        }
        for (int i = 0; i < 3; i++) {
            Vec3d at = Fair.near(Fair.BAND, Fair.BAND_R, (i - 1) * 1.15, 0.1 + (i == 1 ? -0.35 : 0), 0.62);
            guest(w, i == 0 ? AbyssEcho.Who.DRUMMER : i == 1 ? AbyssEcho.Who.LUTIST : AbyssEcho.Who.PIPER, Fair.Job.MUSIC, i == 0 ? AbyssEcho.Pose.DRUM : i == 1 ? AbyssEcho.Pose.LUTE : AbyssEcho.Pose.PIPE, at, toward(at, new Vec3d(FairPlan.DANCE_X, 0, FairPlan.DANCE_Z)));
        }
        for (int i = 0; i < 3; i++) {
            Fair.Guest g = guest(w, kid(), Fair.Job.TAG, AbyssEcho.Pose.STAND, Fair.at(Math.toRadians(300 + i * 14), 15.4), 0);
            g.angle = Math.toRadians(300 - i * 9);
            g.number = i;
        }
        Vec3d jug = Fair.at(Math.toRadians(-29), 16.3);
        guest(w, AbyssEcho.Who.GUEST_E, Fair.Job.JUGGLE, AbyssEcho.Pose.JUGGLE, jug, FairPlan.inward(Math.toRadians(-29)));
        for (int i = 0; i < 3; i++) {
            Vec3d at = Fair.near(Math.toRadians(-29), 16.3, (i - 1) * 1.5, 2.3 - (i == 1 ? 0 : 0.35), 0);
            guest(w, i == 1 ? kid() : man(), Fair.Job.WATCH, AbyssEcho.Pose.CLAP, at, toward(at, jug));
        }
    }

    private static void stroller(ServerWorld w, int i) {
        double a = Math.toRadians(150 + w.random.nextInt(240));
        Fair.Guest g = guest(w, i % 4 == 2 ? kid() : man(), Fair.Job.STROLL, AbyssEcho.Pose.STAND, Fair.at(a, FairPlan.WALK), w.random.nextFloat() * 360);
        g.angle = g.to = a;
        g.number = i;
        g.lane = LOW + (i % 3) * 0.5;
        g.wait = w.random.nextInt(120);
        g.who.gear(i == 0 ? AbyssEcho.BALLOONS : i == 1 ? AbyssEcho.STILTS : i == 4 ? AbyssEcho.LAMP : i % 4 == 2 ? AbyssEcho.BALLOON : i % 4 == 3 ? AbyssEcho.CANDY : 0);
        if (g.who.gear() == AbyssEcho.STILTS) g.lane = HIGH;
    }

    /** Порожні сідла й гойдалки не стоять довго. */
    private static void board(ServerWorld w) {
        List<FairSeat> free = new ArrayList<>();
        int taken = 0;
        for (net.minecraft.entity.Entity e : Fair.THINGS) if (e instanceof FairSeat s) {
            if (s.hasPassengers()) taken++;
            else if (s.kind() == FairSeat.MOUNT ? s.number() % 8 != 0 : s.getY() < Fair.GROUND + 2.6 && s.number() % 3 != 0) free.add(s);
        }
        if (free.isEmpty() || taken > 11) return;
        FairSeat s = free.get(w.random.nextInt(free.size()));
        Fair.Guest g = guest(w, w.random.nextInt(3) == 0 ? man() : kid(), Fair.Job.RIDE, AbyssEcho.Pose.RIDE, s.getPos(), s.getYaw());
        g.who.startRiding(s, true);
        g.wait = 700 + w.random.nextInt(900);
    }

    static void tick(ServerWorld w) {
        long now = w.getTime();
        boolean sky = FairGames.sky(w), march = FairGames.marching();
        Fair.GUESTS.removeIf(g -> g.who.isRemoved());
        if (now % 34 == 0) board(w);
        if (++refill % 200 == 0) { // замість тих, хто пішов
            long walk = Fair.GUESTS.stream().filter(g -> g.job == Fair.Job.STROLL).count();
            if (walk < 9) stroller(w, 5 + (int) walk % 3);
        }
        for (Fair.Guest g : List.copyOf(Fair.GUESTS)) switch (g.job) {
            case STROLL -> stroll(w, g, sky, march);
            case DANCE -> dance(w, g, now);
            case TAG -> tag(w, g, now, sky);
            case RIDE -> {
                if (!g.who.hasVehicle()) {
                    g.who.fade();
                    Fair.GUESTS.remove(g);
                } else if (--g.wait < 0 && g.who.getVehicle() instanceof FairSeat s && (s.kind() == FairSeat.MOUNT || s.getY() < Fair.GROUND + 2)) { // накатався: сходить і йде гуляти
                    g.who.stopRiding();
                    g.job = Fair.Job.STROLL;
                    g.who.pose(AbyssEcho.Pose.STAND);
                    g.lane = LOW;
                    g.angle = g.to = Math.atan2(g.who.getZ() - 0.5, g.who.getX() - 0.5);
                    if (s.kind() == FairSeat.CABIN) {
                        g.who.fade();
                        Fair.GUESTS.remove(g);
                    }
                }
            }
            case TABLE -> {
                if (now % 40 != g.number * 3 % 40) break;
                int r = w.random.nextInt(9);
                g.who.pose(sky ? AbyssEcho.Pose.SKY : r < 4 ? AbyssEcho.Pose.EAT : r < 7 ? AbyssEcho.Pose.CHAT : AbyssEcho.Pose.LAUGH);
                g.who.look(g.yaw, 1);
            }
            case WATCH -> {
                if (now % 50 == g.who.getId() % 50) g.who.pose(sky ? AbyssEcho.Pose.SKY : w.random.nextInt(3) == 0 ? AbyssEcho.Pose.CHEER : AbyssEcho.Pose.CLAP);
            }
            default -> {
            }
        }
    }

    /** Коло пливе в один бік, на кожен восьмий такт - у другий; хто став посередині, тому плещуть. */
    private static void dance(ServerWorld w, Fair.Guest g, long now) {
        double[] d = ring(now);
        double a = d[0] + g.number * MathHelper.TAU / 7, r = FairPlan.DANCE_R + 0.42 * d[1], x = FairPlan.DANCE_X + Math.cos(a) * r, z = FairPlan.DANCE_Z + Math.sin(a) * r;
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(x, Fair.GROUND, z) < 1.3) { // розступаються перед живим
            double ox = x - p.getX(), oz = z - p.getZ(), l = Math.max(0.1, Math.hypot(ox, oz));
            x += ox / l * 0.5;
            z += oz / l * 0.5;
        }
        g.who.setPosition(x, Fair.GROUND, z);
        g.who.look(Fauna.bearing(FairPlan.DANCE_X - x, FairPlan.DANCE_Z - z), 0.5f);
        AbyssEcho.Pose p = FairGames.sky(w) ? AbyssEcho.Pose.SKY : FairGames.applause(now) ? AbyssEcho.Pose.CLAP : AbyssEcho.Pose.DANCE;
        if (g.who.stance() != p) g.who.pose(p);
    }

    /** {кут кола, наскільки зійшлися до середини}: у такт музиці. */
    static double[] ring(long now) {
        double beat = (now - Fair.tune) / FairGames.BEAT, bar = Math.max(0, beat) / 8, whole = Math.floor(bar), part = bar - whole;
        double a = 0;
        // Туди - вісім тактів, назад - вісім, у середині кожного сходяться
        a += (whole % 2 == 0 ? part : 1 - part) * 1.9;
        return new double[]{a, -Math.pow(Math.max(0, Math.sin(part * Math.PI * 2)), 3) * 2.2};
    }

    /** Малеча ганяє довкола яток: один тікає, двоє наздоганяють, а тоді міняються. */
    private static void tag(ServerWorld w, Fair.Guest g, long now, boolean sky) {
        if (sky) {
            g.who.pose(AbyssEcho.Pose.SKY);
            return;
        }
        double t = now * 0.0115 + g.number * -0.11 - 0.03 * Math.sin(now * 0.03 + g.number * 2), a = 4.9 + t + 0.25 * Math.sin(now * 0.011);
        double r = 15.45 + 0.5 * Math.sin(now * 0.045 + g.number);
        Vec3d at = Fair.at(a, r);
        g.who.pose(now % 220 < 40 && g.number == 0 ? AbyssEcho.Pose.CHEER : AbyssEcho.Pose.STAND);
        g.who.walk(at.x, at.y + 0.22 * Math.abs(Math.sin(now * 0.24 + g.number)), at.z);
    }

    private static Vec3d spot(Fair.Guest g) {
        return Fair.at(g.angle, g.lane);
    }

    /** Ходить від ятки до ятки попід озером: стане, роздивиться, іноді помахає комусь і йде далі. */
    private static void stroll(ServerWorld w, Fair.Guest g, boolean sky, boolean march) {
        if (sky || march && Math.abs(g.lane - FairPlan.PARADE_R) < 1.2 && FairGames.passing(g.angle)) { // пропускають ходу, відступивши до яток
            if (march && !sky) {
                g.lane = Math.min(HIGH + 0.7, g.lane + 0.09);
                Vec3d at = spot(g);
                g.who.setPosition(at.x, at.y, at.z);
                g.who.look(FairPlan.inward(g.angle), 0.2f);
            }
            AbyssEcho.Pose p = sky ? AbyssEcho.Pose.SKY : AbyssEcho.Pose.CHEER;
            if (g.who.stance() != p) g.who.pose(p);
            g.wait = Math.max(g.wait, 20 + g.who.getId() % 20);
            return;
        }
        double off = g.to - g.angle;
        PlayerEntity by = w.getClosestPlayer(g.who, 2.6);
        if (by != null) { // гостеві чемно: обходять і не стоять перед очима
            g.lane = MathHelper.clamp(g.lane + (Math.hypot(by.getX() - 0.5, by.getZ() - 0.5) > FairPlan.WALK ? -0.05 : 0.05), LOW - 0.2, HIGH);
            if (Math.abs(off) <= 0.02 && by.squaredDistanceTo(g.who) < 1.9 * 1.9 && g.wait > 12) g.wait = 12;
        }
        if (Math.abs(off) > 0.02) {
            if (g.who.stance() != AbyssEcho.Pose.STAND) g.who.pose(AbyssEcho.Pose.STAND);
            double step = Math.min(Math.abs(off), (g.who.gear() == AbyssEcho.STILTS ? 0.1 : g.who.who().child() ? 0.085 : 0.062) / g.lane) * Math.signum(off);
            Vec3d next = spot(g);
            for (Fair.Guest o : Fair.GUESTS) if (o != g && o.job == Fair.Job.STROLL && o.who.squaredDistanceTo(next) < 0.7 && Math.abs(o.lane - g.lane) < 0.4) g.lane = MathHelper.clamp(g.lane + (g.lane > FairPlan.WALK ? -0.02 : 0.02), LOW - 0.2, HIGH);
            g.angle += step;
            next = spot(g);
            g.who.walk(next.x, next.y, next.z);
            g.wait = 70 + w.random.nextInt(160);
            return;
        }
        if (g.stall >= 0) {
            Vec3d to = Fair.stall(g.stall).subtract(g.who.getPos());
            g.who.look((float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0.12f);
        }
        if (--g.wait == 40) g.who.pose(switch (w.random.nextInt(5)) {
            case 0 -> AbyssEcho.Pose.WAVE;
            case 1 -> AbyssEcho.Pose.LAUGH;
            case 2 -> AbyssEcho.Pose.CHAT;
            default -> g.who.gear() == AbyssEcho.CANDY ? AbyssEcho.Pose.EAT : AbyssEcho.Pose.STAND;
        });
        if (g.wait > 0) return;
        g.who.pose(AbyssEcho.Pose.STAND);
        int next = w.random.nextInt(Fair.STALLS);
        if (next == g.stall) next = (next + 1) % Fair.STALLS;
        for (ServerPlayerEntity p : w.getPlayers()) if (p.getPos().squaredDistanceTo(Fair.stall(next)) < 5.5 * 5.5) next = (next + 2) % Fair.STALLS; // де торгується жива людина, там не юрмляться
        g.stall = next;
        g.to = FairPlan.angle(next) + (w.random.nextDouble() - 0.5) * 0.34;
    }
}
