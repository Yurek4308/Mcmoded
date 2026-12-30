package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Розваги ярмарку: перегони, силомір, стаканчики, тир, ворожка, танець, хода з паперовим китом і феєрверк. */
public final class FairGames {
    /** Один такт музики в тіках. */
    public static final double BEAT = 10;
    /** Скільки коштує спробувати: стільки есенцій. */
    public static final int FEE = 1;
    /** Коло подій: раз на стільки тіків усе повторюється. */
    private static final int ROUND = 4200, MARCH = 1300, FIRE = 2900, FIRE_LONG = 330;

    static final double STRIKER = Math.toRadians(167.4), STRIKER_R = 15.6, CUPS = Math.toRadians(201.4), CUPS_R = 14.9, SEER = Math.toRadians(48.5), SEER_R = 15.4, BOOKIE = Math.toRadians(113), BOOKIE_R = 10.2, CHESS = Math.toRadians(270), CHESS_R = 17.4;

    private static FairPiece striker, cups, gallery, race, whale;
    private static final AbyssEcho[] KEEPERS = new AbyssEcho[5];
    private static final Lore.Line[] TALK = {Lore.Line.STRONGMAN, Lore.Line.THIMBLE, Lore.Line.SHOOTER, Lore.Line.BOOKIE, Lore.Line.SEER};
    private static final FairSpot[] RUN = new FairSpot[FairPlan.RUNNERS], CUP = new FairSpot[3];
    private static FairSpot thimble;
    private static final List<AbyssEcho> BEARERS = new ArrayList<>();
    private static long opened = -1, marched = -1;

    // Силомір: хто б'є, відколи бігає повзунок, коли вдарив
    private static UUID hitter;
    private static long swingAt, struckAt;
    // Стаканчики: хто грає, котре поспіль коло, коли почалося, що обрав
    private static UUID picker;
    private static int streak, cupSeed, picked = -1;
    private static long cupAt, pickedAt;
    // Тир: хто стріляє, відколи, скільки очок, які мішені збито
    private static UUID shooter;
    private static long aimAt;
    private static int score, down;
    private static final long[] DOWN = new long[FairPlan.TARGETS];
    // Перегони: зерно, коли старт, хто на кого поставив
    private static int raceSeed;
    private static long raceAt;
    private static boolean raceDone;
    private static final Map<UUID, Integer> BETS = new HashMap<>();
    // Танець: скільки разів поспіль влучив у такт
    private static final Map<UUID, int[]> STEPS = new HashMap<>();
    private static long clapUntil;
    private static final Map<UUID, Long> READ = new HashMap<>();

    private FairGames() {
    }

    static void clear() {
        striker = cups = gallery = race = whale = null;
        java.util.Arrays.fill(KEEPERS, null);
        java.util.Arrays.fill(RUN, null);
        java.util.Arrays.fill(CUP, null);
        thimble = null;
        BEARERS.clear();
        BETS.clear();
        STEPS.clear();
        hitter = picker = shooter = null;
        opened = marched = -1;
        clapUntil = 0;
    }

    // ---- Розставити ----

    static void unfold(ServerWorld w) {
        clear();
        long now = w.getTime();
        opened = now;
        Vec3d mid = new Vec3d(0.5, Fair.GROUND, 0.5);
        Fair.piece(w, FairPiece.Kind.CAROUSEL, 0, mid, 0);
        Fair.piece(w, FairPiece.Kind.LIGHTS, 0, mid, 0);
        Fair.piece(w, FairPiece.Kind.WHEEL, 0, Fair.at(FairPlan.WHEEL_ANGLE, FairPlan.WHEEL_FAR), FairPlan.inward(FairPlan.WHEEL_ANGLE));
        Fair.piece(w, FairPiece.Kind.DANCE, 0, new Vec3d(FairPlan.DANCE_X, Fair.GROUND, FairPlan.DANCE_Z), 0);
        Vec3d band = Fair.at(Fair.BAND, Fair.BAND_R);
        Fair.piece(w, FairPiece.Kind.BAND, 0, band, Fauna.bearing(FairPlan.DANCE_X - band.x, FairPlan.DANCE_Z - band.z));
        striker = Fair.piece(w, FairPiece.Kind.STRIKER, 0, Fair.at(STRIKER, STRIKER_R), FairPlan.inward(STRIKER));
        cups = Fair.piece(w, FairPiece.Kind.CUPS, 0, Fair.at(CUPS, CUPS_R), FairPlan.inward(CUPS));
        gallery = Fair.piece(w, FairPiece.Kind.GALLERY, 0, Fair.at(FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR), FairPlan.inward(FairPlan.AIM_ANGLE));
        race = Fair.piece(w, FairPiece.Kind.RACE, 0, mid, 0);
        Fair.piece(w, FairPiece.Kind.SEER, 0, Fair.at(SEER, SEER_R), FairPlan.inward(SEER));
        for (int i = 0; i < 5; i++) {
            int[] a = AbyssWorks.arch(i);
            Fair.piece(w, FairPiece.Kind.GATE, i, new Vec3d(a[0] + 0.5, Fair.GROUND, a[1] + 0.5), FairPlan.inward(AbyssLand.angle(i)));
        }
        for (int i = 0; i < FairCrowd.TABLES.length; i++) {
            double a = Math.toRadians(FairCrowd.TABLES[i][0]);
            Fair.piece(w, FairPiece.Kind.TABLE, i, Fair.at(a, FairCrowd.TABLES[i][1]), FairPlan.inward(a));
        }
        int[] boats = {-26, 0, 28, 38, 72, 108, 143, 162, 181, 216, 252, 289};
        for (int i = 0; i < boats.length; i++) {
            double a = Math.toRadians(boats[i]);
            Fair.piece(w, FairPiece.Kind.BOAT, i, Fair.at(a, 32.2).add(0, -1.1, 0), FairPlan.inward(a) + (i % 2 == 0 ? 80 : -95));
        }
        double[][] heaps = {{-7, 16.4}, {259, 17}, {282, 17.2}, {66, 18.4}, {150, 16}, {327, 24.6}, {171, 25.4}, {205, 24}, {99, 24.8}, {81, 25}};
        for (int i = 0; i < heaps.length; i++) Fair.piece(w, FairPiece.Kind.HEAP, i, Fair.at(Math.toRadians(heaps[i][0]), heaps[i][1]), FairPlan.inward(Math.toRadians(heaps[i][0])));
        // Шахи: за одним столом чекають на гравця, за другим двоє вже грають
        ChessTable.open(w, ChessTable.FAIR, Fair.at(CHESS, CHESS_R), FairPlan.inward(CHESS) + 90);
        ChessTable.open(w, ChessTable.SHOW, Fair.at(CHESS - 0.02, CHESS_R + 4.3), FairPlan.inward(CHESS) + 90);
        // Сідла й гойдалки
        for (int i = 0; i < FairPlan.MOUNTS; i++) seat(w, FairSeat.MOUNT, i);
        for (int i = 0; i < FairPlan.CABINS; i++) seat(w, FairSeat.CABIN, i);
        // Хто всім цим заправляє
        KEEPERS[0] = keep(w, AbyssEcho.Who.STRONGMAN, Fair.near(STRIKER, STRIKER_R, 1.9, 0.3, 0), FairPlan.inward(STRIKER));
        KEEPERS[1] = keep(w, AbyssEcho.Who.THIMBLE, Fair.near(CUPS, CUPS_R, 0, -0.85, 0), FairPlan.inward(CUPS));
        KEEPERS[2] = keep(w, AbyssEcho.Who.SHOOTER, Fair.near(FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR, 2.3, -0.7, 0), FairPlan.inward(FairPlan.AIM_ANGLE));
        KEEPERS[3] = keep(w, AbyssEcho.Who.BOOKIE, Fair.at(BOOKIE, BOOKIE_R), FairPlan.inward(BOOKIE));
        KEEPERS[4] = keep(w, AbyssEcho.Who.SEER, Fair.near(SEER, SEER_R, 0, -0.75, 0), FairPlan.inward(SEER));
        // Чого можна торкнутися
        for (int i = 0; i < RUN.length; i++) {
            double[] p = FairPlan.lane(i, 0);
            RUN[i] = spot(w, FairSpot.What.RUNNER, i, new Vec3d(p[0], Fair.GROUND, p[1]));
        }
        for (int i = 0; i < 3; i++) CUP[i] = spot(w, FairSpot.What.CUP, i, Fair.near(CUPS, CUPS_R, (i - 1) * 0.52, 0.12, 0.92));
        thimble = spot(w, FairSpot.What.THIMBLE, 0, Fair.near(CUPS, CUPS_R, 0, 0.12, 0.75));
        spot(w, FairSpot.What.STRIKER, 0, Fair.near(STRIKER, STRIKER_R, 0, 0.95, 0));
        spot(w, FairSpot.What.GALLERY, 0, Fair.near(FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR, 0, 0, 0.6));
        spot(w, FairSpot.What.SEER, 0, Fair.near(SEER, SEER_R, 0, 0.1, 0.55));
        next(w, now + 500);
        cupsIdle();
    }

    private static void seat(ServerWorld w, int kind, int i) {
        FairSeat s = new FairSeat(ModEntities.SEAT, w).of(kind, i);
        s.place();
        w.spawnEntity(s);
        Fair.THINGS.add(s);
    }

    private static AbyssEcho keep(ServerWorld w, AbyssEcho.Who who, Vec3d at, float yaw) {
        AbyssEcho e = AbyssEcho.come(w, who, AbyssEcho.Pose.STAND, at, yaw);
        Fair.THINGS.add(e);
        return e;
    }

    private static FairSpot spot(ServerWorld w, FairSpot.What what, int i, Vec3d at) {
        FairSpot s = new FairSpot(ModEntities.SPOT, w).of(what, i);
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        w.spawnEntity(s);
        Fair.THINGS.add(s);
        return s;
    }

    static void fold() {
        for (AbyssEcho e : BEARERS) e.fade();
        clear();
    }

    // ---- Щотіка ----

    static void tick(ServerWorld w) {
        long now = w.getTime();
        for (int i = 0; i < KEEPERS.length; i++) {
            AbyssEcho e = KEEPERS[i];
            if (e == null || e.isRemoved()) continue;
            ServerPlayerEntity p = (ServerPlayerEntity) w.getClosestPlayer(e, 6);
            if (p != null) {
                e.look(p);
                if (now % 20 == i && p.squaredDistanceTo(e) < 16 && w.random.nextInt(6) == 0) Lore.say(p, TALK[i]);
            }
            if (now % 40 == i * 5) e.pose(sky(w) ? AbyssEcho.Pose.SKY : p != null ? AbyssEcho.Pose.OFFER : i % 2 == 0 ? AbyssEcho.Pose.STAND : AbyssEcho.Pose.CHAT);
        }
        long t = Math.floorMod(now - opened, (long) ROUND);
        if (t == MARCH) march(w);
        if (marched >= 0) walk(w, now);
        if (t >= FIRE && t < FIRE + FIRE_LONG) fireworks(w, (int) (t - FIRE));
        hits(w, now);
        shells(w, now);
        shots(w, now);
        races(w, now);
        steps(w, now);
    }

    /** Усі задерли голови: у небі феєрверк. */
    static boolean sky(ServerWorld w) {
        if (opened < 0) return false;
        long t = Math.floorMod(w.getTime() - opened, (long) ROUND);
        return t > FIRE + 20 && t < FIRE + FIRE_LONG + 40;
    }

    static boolean applause(long now) {
        return now < clapUntil;
    }

    private static ServerPlayerEntity player(ServerWorld w, UUID id) {
        return id == null ? null : (ServerPlayerEntity) w.getPlayerByUuid(id);
    }

    private static void sound(ServerWorld w, Vec3d at, SoundEvent s, float volume, float pitch) {
        w.playSound(null, at.x, at.y, at.z, s, SoundCategory.NEUTRAL, volume, pitch);
    }

    /** Хто саме грає в стаканчики чи стріляє: йому не заважають балачками. */
    static boolean playing(ServerPlayerEntity p) {
        long now = p.getServerWorld().getTime();
        return p.getUuid().equals(shooter) && now - aimAt > 1 || p.getUuid().equals(picker) && now - cupAt > 1;
    }

    static boolean pay(ServerPlayerEntity p) {
        if (p.isCreative()) return true;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (!s.isOf(ModItems.ESSENCE)) continue;
            s.decrement(FEE);
            ShadowLogic.sound(p, ModSounds.COIN, 0.9f);
            return true;
        }
        ShadowLogic.say(p, "fair_fee");
        return false;
    }

    /** Виграв: жетони в кишеню, а довкола радіють. */
    static void win(ServerPlayerEntity p, int tokens, Vec3d at, Text what) {
        ItemStack s = new ItemStack(Curios.TOKEN, tokens);
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        ServerWorld w = p.getServerWorld();
        w.spawnParticles(ModParticles.SPARK, at.x, at.y + 1, at.z, 30, 0.6, 0.6, 0.6, 0.08);
        sound(w, at, ModSounds.CHEER, 1.1f, 1);
        clapUntil = w.getTime() + 60;
        for (Fair.Guest g : Fair.GUESTS) if (g.who.squaredDistanceTo(at) < 81 && g.job != Fair.Job.MUSIC && g.job != Fair.Job.RIDE && g.job != Fair.Job.DANCE) g.who.pose(AbyssEcho.Pose.CHEER);
        ShadowLogic.say(p, "fair_won", tokens);
        Path.done(p, Path.WINNER);
        ShadowLogic.task(p, "fair", 0.04f);
        Saga.write(p, Saga.Deed.PRIZE, what, null);
        Saga.get(p).wins++;
    }

    static void touch(ServerPlayerEntity p, FairSpot s) {
        if (!s.open() || p.squaredDistanceTo(s) > 6 * 6) return;
        ServerWorld w = p.getServerWorld();
        long now = w.getTime();
        switch (s.what()) {
            case STRIKER -> strike(w, p, now);
            case THIMBLE -> deal(w, p, now);
            case CUP -> pick(w, p, s.number(), now);
            case GALLERY -> aim(w, p, now);
            case RUNNER -> bet(p, s.number(), now);
            case SEER -> read(w, p, now);
        }
    }

    // ---- Силомір ----

    private static void strike(ServerWorld w, ServerPlayerEntity p, long now) {
        if (hitter != null && !hitter.equals(p.getUuid())) {
            ShadowLogic.say(p, "fair_busy");
            return;
        }
        if (struckAt > 0) return;
        if (hitter == null) {
            if (!pay(p)) return;
            hitter = p.getUuid();
            swingAt = now;
            striker.tell(1, 0, 0, now);
            Lore.say(p, Lore.Line.STRONGMAN);
            return;
        }
        if (now - swingAt < 8) return;
        int power = (int) Math.round(FairPlan.gauge(now - swingAt) * 1000);
        struckAt = now;
        striker.tell(2, power, 0, now);
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        Vec3d at = Fair.near(STRIKER, STRIKER_R, 0, 0.95, 0.2);
        sound(w, at, ModSounds.SLAM, 1, 1.1f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, at, 2.4f, 0, 12));
    }

    private static void hits(ServerWorld w, long now) {
        if (hitter == null) return;
        ServerPlayerEntity p = player(w, hitter);
        Vec3d at = Fair.at(STRIKER, STRIKER_R);
        if (struckAt == 0) {
            if (p == null || p.squaredDistanceTo(at) > 49 || now - swingAt > 400) {
                hitter = null;
                striker.tell(0, 0, 0, now);
            }
            return;
        }
        float power = striker.b() / 1000f;
        int fly = Math.round(26 * power);
        if (now == struckAt + fly) {
            if (power >= 0.93f) {
                sound(w, at.add(0, 6, 0), net.minecraft.sound.SoundEvents.BLOCK_BELL_USE, 2, 1.2f);
                w.spawnParticles(ModParticles.SPARK, at.x, at.y + 6.4, at.z, 40, 0.5, 0.4, 0.5, 0.14);
            }
            if (p != null) {
                if (power >= 0.93f) win(p, 3, at, Text.translatable("fair.shadowself.game.striker"));
                else if (power >= 0.72f) win(p, 1, at, Text.translatable("fair.shadowself.game.striker"));
                else ShadowLogic.say(p, "fair_weak", Math.round(power * 100));
            }
        }
        if (now > struckAt + 70) {
            hitter = null;
            struckAt = 0;
            striker.tell(0, 0, 0, now);
        }
    }

    // ---- Стаканчики ----

    private static void cupsIdle() {
        picker = null;
        picked = -1;
        streak = 0;
        cups.tell(0, 0, 0, 0);
        thimble.open(true);
        for (FairSpot s : CUP) s.open(false);
    }

    /** Показав нічницю, накрив, замішав. */
    private static void deal(ServerWorld w, ServerPlayerEntity p, long now) {
        if (picker != null) {
            ShadowLogic.say(p, "fair_busy");
            return;
        }
        if (!pay(p)) return;
        picker = p.getUuid();
        streak = 0;
        shuffle(w, now);
        Lore.say(p, Lore.Line.THIMBLE);
    }

    static final int SHOW = 38;

    private static void shuffle(ServerWorld w, long now) {
        cupSeed = w.random.nextInt(100000);
        cupAt = now;
        picked = -1;
        cups.tell(1 + streak, cupSeed, 0, now);
        thimble.open(false);
        for (FairSpot s : CUP) s.open(false);
    }

    private static void pick(ServerWorld w, ServerPlayerEntity p, int i, long now) {
        if (picker == null || !picker.equals(p.getUuid()) || picked >= 0) return;
        picked = i;
        pickedAt = now;
        cups.tell(1 + streak, cupSeed, 1 + i, cupAt);
        for (FairSpot s : CUP) s.open(false);
        Vec3d at = CUP[i].getPos();
        if (FairPlan.place(cupSeed, streak, FairPlan.hidden(cupSeed)) == i) win(p, Math.min(4, 1 + streak), at, Text.translatable("fair.shadowself.game.cups"));
        else {
            sound(w, at, ModSounds.FOX, 0.9f, 0.7f);
            ShadowLogic.say(p, "fair_empty");
        }
    }

    private static void shells(ServerWorld w, long now) {
        if (picker == null) return;
        ServerPlayerEntity p = player(w, picker);
        if (p == null || p.squaredDistanceTo(Fair.at(CUPS, CUPS_R)) > 49) {
            cupsIdle();
            return;
        }
        int long_ = SHOW + FairPlan.swaps(streak) * FairPlan.beat(streak);
        long t = now - cupAt;
        if (picked < 0) {
            if (t > SHOW && t < long_ && (t - SHOW) % FairPlan.beat(streak) == 0) sound(w, Fair.near(CUPS, CUPS_R, 0, 0.1, 0.9), net.minecraft.sound.SoundEvents.BLOCK_BARREL_CLOSE, 0.4f, 1.7f);
            if (t == long_ + 2) for (FairSpot s : CUP) s.open(true);
            if (t > long_ + 400) cupsIdle();
            return;
        }
        if (now < pickedAt + 55) return;
        if (FairPlan.place(cupSeed, streak, FairPlan.hidden(cupSeed)) == picked && streak < 4) { // вгадав: далі швидше, а жетонів більше
            streak++;
            shuffle(w, now);
        } else cupsIdle();
    }

    // ---- Тир ----

    public static final int AIM_LONG = 600;

    private static void aim(ServerWorld w, ServerPlayerEntity p, long now) {
        if (shooter != null) {
            if (!shooter.equals(p.getUuid())) ShadowLogic.say(p, "fair_busy");
            return;
        }
        if (!pay(p)) return;
        shooter = p.getUuid();
        aimAt = now;
        score = down = 0;
        java.util.Arrays.fill(DOWN, 0);
        gallery.tell(p.getId(), 0, 0, now);
        Lore.say(p, Lore.Line.SHOOTER);
    }

    /** Кидок: світна крапля летить туди, куди дивиться гравець. */
    static void shoot(ServerPlayerEntity p) {
        if (shooter == null || !shooter.equals(p.getUuid())) return;
        ServerWorld w = p.getServerWorld();
        long now = w.getTime();
        if (now - aimAt < 10) return;
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1);
        double[] a = FairPlan.gallery(0, 0, 0), b = FairPlan.gallery(0, 0, 1);
        Vec3d n = new Vec3d(b[0] - a[0], 0, b[2] - a[2]).normalize(), on = new Vec3d(b[0], Fair.GROUND, b[2]).subtract(n.multiply(0.55));
        double k = look.dotProduct(n);
        sound(w, eye, ModSounds.WHOOSH, 0.5f, 1.7f);
        if (k < 0.2) return;
        double far = on.subtract(eye).dotProduct(n) / k;
        Vec3d hit = eye.add(look.multiply(far));
        int fly = (int) Math.max(2, far / 2.6);
        for (int i = 0; i <= fly; i++) {
            int when = i;
            Vec3d at = eye.add(0, -0.2, 0).lerp(hit, i / (double) fly);
            ShadowTasks.run(t -> {
                if (t < when) return true;
                w.spawnParticles(ModParticles.SPARK, at.x, at.y, at.z, 2, 0.03, 0.03, 0.03, 0);
                return false;
            });
        }
        double side = (hit.x - on.x) * -Math.sin(FairPlan.AIM_ANGLE) + (hit.z - on.z) * Math.cos(FairPlan.AIM_ANGLE), up = hit.y - Fair.GROUND;
        ShadowTasks.run(t -> {
            if (t < fly) return true;
            if (shooter == null || gallery == null) return false;
            long then = w.getTime();
            for (int i = FairPlan.TARGETS - 1; i >= 0; i--) {
                if ((down >> i & 1) != 0) continue;
                double[] m = FairPlan.target(i, then);
                if (Math.hypot(m[0] - side, m[1] - up) > m[2] + 0.14) continue;
                down |= 1 << i;
                DOWN[i] = then;
                score += (int) m[3];
                gallery.tell(gallery.a(), down, score, aimAt);
                w.spawnParticles(ModParticles.SPARK, hit.x, hit.y, hit.z, 16, 0.2, 0.2, 0.2, 0.08);
                w.spawnParticles(ModParticles.DROP, hit.x, hit.y, hit.z, 8, 0.2, 0.2, 0.2, 0.05);
                sound(w, hit, ModSounds.POP, 1.6f, 0.85f + 0.15f * (float) m[3]);
                return false;
            }
            w.spawnParticles(ModParticles.DROP, hit.x, hit.y, hit.z, 4, 0.1, 0.1, 0.1, 0.03);
            return false;
        });
    }

    private static void shots(ServerWorld w, long now) {
        if (shooter == null) return;
        ServerPlayerEntity p = player(w, shooter);
        Vec3d at = Fair.at(FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR);
        for (int i = 0; i < DOWN.length; i++) if ((down >> i & 1) != 0 && now - DOWN[i] > 70) { // збита мішень невдовзі випливає знову
            down &= ~(1 << i);
            gallery.tell(gallery.a(), down, score, aimAt);
        }
        if (p != null && p.squaredDistanceTo(at) < 36 && now - aimAt < AIM_LONG) return;
        if (p != null) {
            int prize = score >= 34 ? 4 : score >= 22 ? 2 : score >= 10 ? 1 : 0;
            if (prize > 0) win(p, prize, at, Text.translatable("fair.shadowself.game.gallery"));
            ShadowLogic.say(p, prize > 0 ? "fair_score" : "fair_miss", score, prize);
        }
        shooter = null;
        down = score = 0;
        gallery.tell(0, 0, 0, now);
    }

    // ---- Перегони ----

    private static void next(ServerWorld w, long when) {
        raceSeed = w.random.nextInt(1000000);
        raceAt = when;
        raceDone = false;
        BETS.clear();
        race.tell(raceSeed, 0, -1, raceAt);
        for (FairSpot s : RUN) s.open(true);
    }

    private static void bet(ServerPlayerEntity p, int i, long now) {
        if (now >= raceAt - 20) return;
        if (BETS.containsKey(p.getUuid())) {
            ShadowLogic.say(p, "fair_bet_once");
            return;
        }
        if (!pay(p)) return;
        BETS.put(p.getUuid(), i);
        ShadowLogic.say(p, "fair_bet", Text.translatable("fair.shadowself.runner." + i));
        Lore.say(p, Lore.Line.RACE);
        if (raceAt - now > 110) { // усі вже чекають: старт за пʼять секунд
            raceAt = now + 110;
            race.tell(raceSeed, 1 << i, i, raceAt);
        } else race.tell(raceSeed, race.b() | 1 << i, i, raceAt);
    }

    private static void races(ServerWorld w, long now) {
        long t = now - raceAt;
        Vec3d line = Fair.at(FairPlan.START, FairPlan.TRACK + 0.9);
        if (t == -60 || t == -40 || t == -20) sound(w, line.add(0, 1, 0), net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 2, 0.8f);
        if (t == -20) for (FairSpot s : RUN) s.open(false);
        if (t == 0) {
            sound(w, line.add(0, 1, 0), net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 2.4f, 1.6f);
            sound(w, line, ModSounds.CHEER, 0.9f, 1.1f);
        }
        if (t > 0 && t < FairPlan.finish(raceSeed) && t % 9 == 0) {
            int i = w.random.nextInt(FairPlan.RUNNERS);
            double[] p = FairPlan.lane(i, FairPlan.run(raceSeed, i, t));
            w.playSound(null, p[0], Fair.GROUND, p[1], net.minecraft.sound.SoundEvents.ENTITY_RABBIT_JUMP, SoundCategory.NEUTRAL, 0.5f, 1.2f);
        }
        if (!raceDone && t >= FairPlan.finish(raceSeed)) {
            raceDone = true;
            int first = FairPlan.winner(raceSeed);
            w.spawnParticles(ModParticles.SPARK, line.x, line.y + 1.2, line.z, 50, 0.9, 0.7, 0.9, 0.12);
            sound(w, line, ModSounds.CHEER, 1.4f, 1);
            clapUntil = now + 60;
            BETS.forEach((id, i) -> {
                ServerPlayerEntity p = player(w, id);
                if (p == null) return;
                if (i == first) win(p, 4, p.getPos(), Text.translatable("fair.shadowself.game.race"));
                else ShadowLogic.say(p, "fair_lost", Text.translatable("fair.shadowself.runner." + first));
            });
            for (ServerPlayerEntity p : w.getPlayers()) if (!BETS.containsKey(p.getUuid()) && p.squaredDistanceTo(0, Fair.GROUND, 0) < 400) ShadowLogic.say(p, "fair_first", Text.translatable("fair.shadowself.runner." + first));
        }
        if (t > FairPlan.RACE_LONG + 40) next(w, now + 900);
    }

    /** Для перевірки: чим скінчиться цей забіг. */
    public static int winner() {
        return FairPlan.winner(raceSeed);
    }

    // ---- Ворожка ----

    private static void read(ServerWorld w, ServerPlayerEntity p, long now) {
        Long last = READ.get(p.getUuid());
        if (last != null && last == Fair.week) {
            ShadowLogic.say(p, "fair_told");
            return;
        }
        if (!pay(p)) return;
        READ.put(p.getUuid(), Fair.week);
        int i = w.random.nextInt(8);
        Lore.say(p, Lore.Line.FORTUNE);
        Vec3d at = Fair.near(SEER, SEER_R, 0, 0.1, 0.9);
        sound(w, at, ModSounds.WHISPER, 1, 1.1f);
        w.spawnParticles(ModParticles.RISE, at.x, at.y, at.z, 24, 0.25, 0.2, 0.25, 0.02);
        var effect = switch (i % 4) { // що напророчила, те потроху й справджується
            case 0 -> StatusEffects.LUCK;
            case 1 -> StatusEffects.SPEED;
            case 2 -> StatusEffects.NIGHT_VISION;
            default -> StatusEffects.REGENERATION;
        };
        p.addStatusEffect(new StatusEffectInstance(effect, i % 4 == 3 ? 20 * 60 : 20 * 60 * 8, 0, true, false, true));
    }

    // ---- Танець ----

    /** У колі присідаєш у такт: дванадцять разів поспіль - і все коло плеще. */
    private static void steps(ServerWorld w, long now) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            boolean in = p.squaredDistanceTo(FairPlan.DANCE_X, Fair.GROUND, FairPlan.DANCE_Z) < 7.6 && !p.isSpectator();
            int[] s = in ? STEPS.computeIfAbsent(p.getUuid(), k -> new int[3]) : STEPS.get(p.getUuid()); // {поспіль, чи вже присів, скільки не присідав}
            if (s == null) continue;
            if (!in) {
                if (s[0] >= 0) s[0] = 0;
                continue;
            }
            boolean low = p.isSneaking();
            s[2]++;
            if (low && s[1] == 0) {
                double off = (now - Fair.tune) / BEAT;
                off = Math.abs(off - Math.round(off)) * BEAT;
                s[0] = off <= 3.1 ? Math.max(0, s[0]) + 1 : 0;
                s[2] = 0;
                Vec3d at = p.getPos();
                if (s[0] > 0) {
                    w.spawnParticles(ModParticles.SPARK, at.x, at.y + 0.1, at.z, 4 + s[0], 0.4, 0.05, 0.4, 0.04);
                    sound(w, at, net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_SNARE.value(), 0.5f, 1 + 0.06f * Math.min(12, s[0]));
                    if (s[0] == 3) Lore.say(p, Lore.Line.DANCE);
                    if (s[0] >= 4 && s[0] < 12) p.sendMessage(Text.translatable("msg.shadowself.fair_dance", s[0], 12).withColor(0xFFD9A0), true);
                }
                if (s[0] == 12) {
                    clapUntil = now + 120;
                    long day = Fair.week;
                    if (Saga.get(p).danced != day) {
                        Saga.get(p).danced = day;
                        win(p, 2, at, Text.translatable("fair.shadowself.game.dance"));
                    } else sound(w, at, ModSounds.CHEER, 1, 1);
                    s[0] = 0;
                }
            }
            s[1] = low ? 1 : 0;
            if (s[2] > 34) s[0] = 0;
        }
    }

    // ---- Хода з паперовим китом ----

    static boolean marching() {
        return marched >= 0;
    }

    /** Чи проходить хода зараз повз цей кут. */
    static boolean passing(double angle) {
        if (whale == null) return false;
        double head = FairPlan.parade(whale.getWorld().getTime() - marched), off = MathHelper.wrapDegrees(Math.toDegrees(head - angle));
        return off > -22 && off < 95;
    }

    private static void march(ServerWorld w) {
        long now = w.getTime();
        marched = now;
        whale = Fair.piece(w, FairPiece.Kind.WHALE, 0, new Vec3d(0.5, Fair.GROUND, 0.5), 0);
        whale.tell(0, 0, 0, now);
        BEARERS.clear();
        for (int i = 0; i < 11; i++) {
            AbyssEcho.Who who = i == 0 ? AbyssEcho.Who.GUEST_H : i < 3 || i > 8 ? i % 2 == 0 ? AbyssEcho.Who.GUEST_D : AbyssEcho.Who.GUEST_G : i % 2 == 0 ? AbyssEcho.Who.GUEST_A : AbyssEcho.Who.GUEST_F;
            Vec3d at = bearer(i, 0);
            AbyssEcho e = AbyssEcho.come(w, who, AbyssEcho.Pose.HOLD, at, 0).gear(i > 2 && i < 9 ? AbyssEcho.POLE : AbyssEcho.LAMP);
            BEARERS.add(e);
        }
        sound(w, new Vec3d(0.5, Fair.GROUND + 2, 0.5), ModSounds.WHALE, 2, 1.3f);
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(0, Fair.GROUND, 0) < 900) Lore.say(p, Lore.Line.PARADE);
    }

    /** Де йде i-й у ході: ліхтарник, двоє малих, шестеро під китом і ще двоє позаду. */
    private static Vec3d bearer(int i, double t) {
        double back = i == 0 ? 0 : i < 3 ? 0.13 : i < 9 ? 0.36 + (i - 3) * 0.145 : 1.36, side = i == 1 || i == 9 ? -0.5 : i == 2 || i == 10 ? 0.5 : 0;
        return Fair.at(FairPlan.parade(t) - back, FairPlan.PARADE_R + side);
    }

    private static void walk(ServerWorld w, long now) {
        double t = now - marched;
        for (int i = 0; i < BEARERS.size(); i++) {
            Vec3d at = bearer(i, t);
            BEARERS.get(i).walk(at.x, at.y, at.z);
        }
        if (t < FairPlan.PARADE_LONG) return;
        for (AbyssEcho e : BEARERS) e.fade();
        BEARERS.clear();
        if (whale != null) {
            whale.fold();
            Fair.THINGS.remove(whale);
        }
        whale = null;
        marched = -1;
    }

    // ---- Феєрверк ----

    private static void fireworks(ServerWorld w, int t) {
        if (t == 0) {
            sound(w, new Vec3d(0.5, Fair.GROUND + 4, 0.5), net.minecraft.sound.SoundEvents.BLOCK_BELL_USE, 2, 0.7f);
            for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(0, Fair.GROUND, 0) < 900) Lore.say(p, Lore.Line.FIREWORK);
        }
        if (t < 40 || t % (t > FIRE_LONG - 60 ? 6 : 14) != 0) return;
        double a = w.random.nextDouble() * MathHelper.TAU, r = 15 + w.random.nextDouble() * 13;
        launch(w, new Vec3d(0.5 + Math.cos(a) * r, Fair.GROUND + 0.5, 0.5 + Math.sin(a) * r), 15 + w.random.nextInt(9), w.random.nextInt(6));
    }

    /** Іскра злітає вгору й розкривається фігурою: коло, куля, верба, кит, журавель чи нічниця. */
    static void launch(ServerWorld w, Vec3d from, double high, int shape) {
        int up = 22;
        w.playSound(null, from.x, from.y, from.z, net.minecraft.sound.SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.AMBIENT, 2.4f, 0.8f + 0.3f * w.random.nextFloat());
        int tint = w.random.nextInt(5);
        ShadowTasks.run(t -> {
            double k = t / (double) up, y = high * (1 - (1 - k) * (1 - k));
            if (t < up) {
                w.spawnParticles(ModParticles.SPARK, from.x + 0.25 * Math.sin(t * 0.9), from.y + y, from.z + 0.25 * Math.cos(t * 0.9), 5, 0.06, 0.25, 0.06, 0.015);
                return true;
            }
            Vec3d at = from.add(0, high, 0);
            Net.Fx fx = new Net.Fx(Net.FX_FIREWORK, 0, at.x, at.y, at.z, shape, tint, 74);
            for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(at) < 100 * 100) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, fx);
            w.playSound(null, at.x, at.y, at.z, net.minecraft.sound.SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.AMBIENT, 3.4f, 0.75f + 0.3f * w.random.nextFloat());
            return false;
        });
    }

    // ---- Катання ----

    static void riding(ServerPlayerEntity p, FairSeat s, int ticks) {
        if (ticks == 60 && s.kind() == FairSeat.MOUNT) Lore.say(p, Lore.Line.CAROUSEL);
        if (s.kind() == FairSeat.CABIN && s.getY() > Fair.GROUND + FairPlan.AXLE + FairPlan.WHEEL_R * 0.75) {
            if (Lore.say(p, Lore.Line.WHEEL)) Saga.write(p, Saga.Deed.WHEEL, null, null);
            Lore.open(p, Lore.Page.CAROUSEL);
        }
        if (ticks == 420) {
            Path.done(p, Path.RIDE);
            Lore.open(p, Lore.Page.CAROUSEL);
        }
    }

    // ---- Для перевірки ----

    public static void test(ServerWorld w, String what) {
        long now = w.getTime();
        switch (what) {
            case "march" -> opened = now - MARCH + 1;
            case "fire" -> opened = now - FIRE + 1;
            case "race" -> {
                raceAt = now + 5;
                race.tell(raceSeed, race.b(), race.c(), raceAt);
            }
            default -> {
            }
        }
    }

    public static String state() {
        return "striker " + (hitter != null) + " " + swingAt + "/" + struckAt + ", cups " + (picker != null) + " x" + streak + " picked " + picked + ", gallery " + (shooter != null) + " " + score + ", race " + raceSeed + " @" + raceAt + " bets " + BETS.size() + ", march " + marched + ", guests " + Fair.GUESTS.size() + ", things " + Fair.THINGS.size();
    }

    /** Яка чашка правильна й чи вже можна брати. */
    public static int answer() {
        return CUP[0] != null && CUP[0].open() ? FairPlan.place(cupSeed, streak, FairPlan.hidden(cupSeed)) : -1;
    }

    /** Через скільки тіків повзунок силоміра буде вгорі. */
    public static boolean top(ServerWorld w) {
        return hitter != null && struckAt == 0 && FairPlan.gauge(w.getTime() - swingAt) > 0.97;
    }

    public static Entity spot(FairSpot.What what, int i) {
        for (Entity e : Fair.THINGS) if (e instanceof FairSpot s && s.what() == what && s.number() == i) return s;
        return null;
    }

    public static Entity seat(int kind, int i) {
        for (Entity e : Fair.THINGS) if (e instanceof FairSeat s && s.kind() == kind && s.number() == i) return s;
        return null;
    }

    /** На котрому тіку такту зараз музика: 0 - самісінький удар. */
    public static int beat(ServerWorld w) {
        return (int) Math.floorMod(w.getTime() - Fair.tune, (long) BEAT);
    }

    public static int score() {
        return score;
    }
}
