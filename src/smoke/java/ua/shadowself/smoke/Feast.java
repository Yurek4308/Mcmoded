package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.AbyssCrane;
import ua.shadowself.AbyssDeer;
import ua.shadowself.AbyssEcho;
import ua.shadowself.AbyssEel;
import ua.shadowself.AbyssFox;
import ua.shadowself.AbyssHound;
import ua.shadowself.AbyssLand;
import ua.shadowself.Curios;
import ua.shadowself.Fair;
import ua.shadowself.FairGames;
import ua.shadowself.FairPiece;
import ua.shadowself.FairPlan;
import ua.shadowself.FairSeat;
import ua.shadowself.FairSpot;
import ua.shadowself.Fauna;
import ua.shadowself.Kennel;
import ua.shadowself.Lore;
import ua.shadowself.ModItems;
import ua.shadowself.Path;
import ua.shadowself.Saga;
import ua.shadowself.Toy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 3.3.0: як рухаються й бʼються мешканці Безодні, і чи все на ярмарку крутиться, грає й віддає жетони. */
public class Feast extends Novel {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    static final double Y = AbyssLand.DOCK + 1;
    AbyssLand.Isle isle;
    final Set<String> seen = new TreeSet<>();
    List<Entity> flock = new ArrayList<>();
    float least;
    double high;
    int tokens, count;
    Vec3d was = Vec3d.ZERO;

    /** Просторий дикий острів без зарослого верху. */
    static AbyssLand.Isle wild(float r) {
        AbyssLand.Isle best = null;
        for (int d = 220; d < 1100; d += 30) for (int k = 0; k < 24; k++) {
            int x = (int) (Math.cos(k * 0.26) * d), z = (int) (Math.sin(k * 0.26) * d);
            for (AbyssLand.Isle s : AbyssLand.near(x, z, 30)) if (s.wild() && s.r() > r && !Fauna.herds(s) && !Fauna.dens(s) && !Fauna.coils(s) && (best == null || Math.hypot(s.x(), s.z()) < Math.hypot(best.x(), best.z()))) best = s;
        }
        return best;
    }

    Vec3d mid(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        int y = isle.top() + 14;
        while (y > isle.top() - 6 && w.getBlockState(new BlockPos(isle.x(), y - 1, isle.z())).getCollisionShape(w, new BlockPos(isle.x(), y - 1, isle.z())).isEmpty()) y--;
        return new Vec3d(isle.x() + 0.5, y, isle.z() + 0.5);
    }

    /** Знімок посеред кроку. */
    void snap(String name) {
        ScreenshotRecorder.saveScreenshot(mc.runDirectory, String.format("%03d-%s.png", index, name), mc.getFramebuffer(), t -> {
        });
    }

    void calm(ServerPlayerEntity p) {
        for (Entity e : flock) if (!e.isRemoved()) e.discard();
        flock.clear();
        seen.clear();
        p.setHealth(p.getMaxHealth());
        p.clearStatusEffects();
        least = p.getHealth();
    }

    void tough(ServerPlayerEntity p) {
        p.changeGameMode(GameMode.SURVIVAL);
        p.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        p.setHealth(400);
        least = 400;
    }

    void heed(ServerPlayerEntity p) {
        least = Math.min(least, p.getHealth());
        if (p.getHealth() < 120) p.setHealth(400);
        for (Entity e : flock) {
            if (e instanceof AbyssDeer d) seen.add("d" + d.state());
            else if (e instanceof AbyssFox f) seen.add("f" + f.state());
            else if (e instanceof AbyssCrane c) seen.add("c" + c.state());
            else if (e instanceof AbyssHound h && !h.isRemoved()) {
                seen.add("h" + h.state());
                seen.add(h.mood().split(" ")[0]);
            } else if (e instanceof AbyssEel l) seen.add("e" + l.state());
        }
    }

    boolean saw(String... all) {
        LOG.info("SMOKE seen {}", seen);
        for (String s : all) if (!seen.contains(s)) return false;
        return true;
    }

    /** Чи ніхто не впав з острова. */
    boolean ashore() {
        for (Entity e : flock) {
            double far = Math.hypot(e.getX() - isle.x(), e.getZ() - isle.z());
            if (e.isRemoved() || far > isle.r() + 1.5 || e.getY() < isle.top() - 5) {
                LOG.info("SMOKE lost {} at {} of {}", e, e.getPos(), isle);
                return false;
            }
        }
        return !flock.isEmpty();
    }

    /** Камера збоку: гравець-глядач. */
    void watch(ServerPlayerEntity p, double back, double up) {
        p.changeGameMode(GameMode.SPECTATOR);
        Vec3d m = mid(p);
        go(p, m.x, m.y + up, m.z + back, 180, 20);
    }

    /** Знімок здалеку: глядач сам шукає, звідки видно. */
    void portrait(String name, double back, double up, Class<? extends Entity> who, double high) {
        step(name).ticks(16).server(p -> spy(p, amid(high), back, up)).client(() -> mc.options.hudHidden = true).check(p -> true).photo();
    }

    private volatile BlockPos pillar;

    void feast() {
        beings();
        predators();
        grounds();
    }

    // ---- Звірі ----

    void beings() {
        vigil();
        descend("feast");
        step("a wild isle for the herd").ticks(120).server(p -> {
            isle = wild(15);
            LOG.info("SMOKE isle {}", isle);
            p.changeGameMode(GameMode.SPECTATOR);
            go(p, isle.x() + 0.5, isle.top() + 9, isle.z() + 9.5, 180, 34);
        }).check(p -> isle != null);
        step("a day of the herd").ticks(700).server(p -> {
            calm(p);
            flock = Fauna.graze(p.getServerWorld(), isle, 6);
            watch(p, 9, 6);
        }).each(this::heed, () -> follow(AbyssDeer.class, 0.8)).check(p -> saw("d1", "d2") && ashore() && flock.size() >= 5);
        portrait("the herd at rest", 7, 3, AbyssDeer.class, 0.7);
        step("two stags").ticks(150).server(p -> {
            seen.clear();
            for (Entity e : flock) if (e instanceof AbyssDeer d && d.looks() == AbyssDeer.STAG) {
                d.test(AbyssDeer.SPAR);
                break;
            }
        }).each(this::heed, () -> follow(AbyssDeer.class, 0.8)).at(100, () -> remote(p -> spy(p, flock.stream().filter(e -> ((AbyssDeer) e).looks() == AbyssDeer.STAG).findFirst().get().getPos().add(0, 0.9, 0), 5, 1.6))).client(() -> mc.options.hudHidden = true).check(p -> saw("d7") && ashore()).photo();
        step("the herd lies down").ticks(160).server(p -> {
            seen.clear();
            ((AbyssDeer) flock.get(0)).test(AbyssDeer.REST);
        }).each(this::heed, () -> follow(AbyssDeer.class, 0.6)).at(130, () -> remote(p -> spy(p, amid(0.5), 6, 2.4))).check(p -> saw("d3", "d2")).photo();
        step("the herd bolts").ticks(110).server(p -> {
            seen.clear();
            p.changeGameMode(GameMode.SURVIVAL);
            tough(p);
            Vec3d m = flock.get(1).getPos();
            was = m;
            go(p, m.x + 2, m.y + 0.2, m.z, 90, 0);
        }).each(this::heed, () -> follow(AbyssDeer.class, 0.8)).check(p -> {
            double far = 0;
            for (Entity e : flock) far += e.getPos().distanceTo(was) / flock.size();
            LOG.info("SMOKE bolt: {} blocks on average", far);
            return saw("d4") && far > 5 && ashore();
        }).at(60, () -> snap("running"));
        step("a stag for a fawn").ticks(130).server(p -> {
            tough(p);
            seen.clear();
            Entity f = flock.stream().filter(e -> ((AbyssDeer) e).looks() == AbyssDeer.FAWN).findFirst().orElse(flock.get(0));
            go(p, f.getX() + 1.5, f.getY() + 0.1, f.getZ(), 90, 10);
            f.damage(p.getDamageSources().playerAttack(p), 4);
        }).each(this::heed, () -> follow(AbyssDeer.class, 0.8)).check(p -> {
            LOG.info("SMOKE stag: least health {}", least);
            return saw("d5", "d6") && ashore();
        }).photo();
        step("a fox hunts").ticks(190).server(p -> {
            calm(p);
            watch(p, 5, 2);
            AbyssFox f = (AbyssFox) Fauna.place(p.getServerWorld(), Fauna.Species.FOX, mid(p), 12);
            flock.add(f);
            f.test(AbyssFox.POUNCE);
        }).each(this::heed, () -> follow(AbyssFox.class, 0.3)).at(20, () -> remote(p -> spy(p, amid(0.4), 3.4, 1.2))).at(60, () -> snap("fox-1")).at(75, () -> snap("fox-2")).at(90, () -> snap("fox-3")).check(p -> saw("f5", "f6", "f7", "f8", "f9") && ashore()).photo();
        step("a pair of cranes").ticks(700).server(p -> {
            calm(p);
            watch(p, 9, 5);
            high = 0;
            for (int i = 0; i < 2; i++) flock.add(Fauna.place(p.getServerWorld(), Fauna.Species.CRANE, mid(p).add(i * 2 - 1, 0, i), 13));
        }).at(20, () -> remote(p -> ((AbyssCrane) flock.get(0)).test(AbyssCrane.FLY))).each(p -> {
            heed(p);
            if (((AbyssCrane) flock.get(0)).state() == AbyssCrane.FLY && ((AbyssCrane) flock.get(1)).state() == AbyssCrane.FLY) seen.add("both");
            high = Math.max(high, flock.get(0).getY() - isle.top());
        }, () -> follow(AbyssCrane.class, 0.8)).until(p -> seen.contains("both") && ((AbyssCrane) flock.get(0)).state() != AbyssCrane.FLY && ((AbyssCrane) flock.get(1)).state() != AbyssCrane.FLY && ((AbyssCrane) flock.get(1)).state() != AbyssCrane.RUNUP).check(p -> {
            LOG.info("SMOKE flight: up to {} blocks, landed {} and {}", high, flock.get(0).getPos(), flock.get(1).getPos());
            return saw("c9", "c5", "both") && high > 5 && ashore();
        }).at(110, () -> snap("flight-1")).at(170, () -> snap("flight-2"));
        step("wings wide open").ticks(60).server(p -> {
            seen.clear();
            Vec3d c = flock.get(0).getPos();
            tough(p);
            go(p, c.x + 2.4, c.y + 1, c.z + 1.4, 120, 10);
            ((AbyssCrane) flock.get(0)).test(AbyssCrane.DISPLAY);
        }).each(this::heed, () -> follow(AbyssCrane.class, 0.8)).check(p -> saw("c8")).photo();
        step("they dance together").ticks(60).server(p -> {
            for (Entity e : flock) if (e instanceof AbyssCrane c) {
                Vec3d m = mid(p);
                c.refreshPositionAndAngles(m.x + (e == flock.get(0) ? 1.3 : -1.3), m.y, m.z, 0, 0);
                c.test(AbyssCrane.DANCE);
            }
            watch(p, 6, 2);
        }).each(p -> {
        }, () -> follow(AbyssCrane.class, 0.8)).check(p -> true).photo();
    }

    // ---- Хижаки ----

    void predators() {
        step("a pack comes").ticks(700).server(p -> {
            calm(p);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            data(p).path &= ~(1L << Path.HOUNDS.ordinal());
            flock = Fauna.hunt(p.getServerWorld(), isle, p.getPos(), 26, false);
        }).each(p -> {
            heed(p);
            p.setYaw(p.age * 0.7f % 360);
        }, () -> follow(AbyssHound.class, 0.5)).until(p -> seen.contains("h6") && seen.contains("h9") && least < 380).check(p -> {
            LOG.info("SMOKE pack: {} hounds, least health {}", flock.size(), least);
            return flock.size() >= 4 && saw("HOWL", "STALK", "RING", "h5", "h6") && least < 400;
        }).photo();
        portrait("the pack from aside", 9, 4, AbyssHound.class, 0.7);
        step("still a fight").ticks(360).server(p -> {
            Vec3d m = mid(p);
            tough(p);
            go(p, m.x, m.y, m.z, 0, 0);
        }).client(() -> mc.options.hudHidden = false).at(200, () -> snap("fight-1")).at(280, () -> snap("fight-2")).each(this::heed, () -> follow(AbyssHound.class, 0.5)).check(p -> {
            long alive = flock.stream().filter(e -> !e.isRemoved()).count();
            LOG.info("SMOKE pack later: {} alive, least {}", alive, least);
            return alive == flock.size() && saw("h6");
        }).photo();
        step("up on a pillar").ticks(420).server(p -> {
            tough(p);
            seen.clear();
            pillar = p.getBlockPos();
            for (BlockPos b : BlockPos.iterate(pillar.add(-1, 0, -1), pillar.add(1, 5, 1))) p.getServerWorld().setBlockState(b, net.minecraft.block.Blocks.DEEPSLATE_BRICKS.getDefaultState());
            go(p, pillar.getX() + 0.5, pillar.getY() + 6, pillar.getZ() + 0.5, 0, 30);
        }).each(this::heed, () -> follow(AbyssHound.class, 0.5)).until(p -> seen.contains("LURK")).check(p -> {
            LOG.info("SMOKE pillar: {}, I am {} above the ground, the eldest {}", seen, p.getY() - pillar.getY(), ((AbyssHound) flock.get(0)).mood());
            return saw("LURK");
        });
        step("they lie in wait").ticks(90).each(this::heed, () -> follow(AbyssHound.class, 0.5)).check(p -> true).photo();
        step("down again").ticks(120).server(p -> {
            seen.clear();
            for (BlockPos b : BlockPos.iterate(pillar.add(-1, 0, -1), pillar.add(1, 5, 1))) p.getServerWorld().setBlockState(b, net.minecraft.block.Blocks.AIR.getDefaultState());
            go(p, pillar.getX() + 0.5, pillar.getY(), pillar.getZ() + 0.5, 0, 0);
        }).each(this::heed, () -> follow(AbyssHound.class, 0.5)).until(p -> seen.contains("RING")).check(p -> saw("RING"));
        step("without the eldest").ticks(60).server(p -> {
            seen.clear();
            flock.get(0).damage(p.getDamageSources().playerAttack(p), 9999);
        }).each(this::heed, () -> follow(AbyssHound.class, 0.5)).check(p -> saw("BREAK", "h12")).photo();
        step("the pack is gone").ticks(40).server(p -> {
            for (Entity e : flock) if (e instanceof AbyssHound h && h.isAlive()) h.damage(p.getDamageSources().playerAttack(p), 9999);
        }).check(p -> {
            LOG.info("SMOKE after the pack: path {}, page {}", Path.HOUNDS.in(data(p).path), Lore.Page.HOUNDS.in(Lore.get(p).open));
            LOG.info("SMOKE after the pack: a pup waits at {}, the body {}", Kennel.get(p).wait, Kennel.get(p).body);
            return Path.HOUNDS.in(data(p).path) && Lore.Page.HOUNDS.in(Lore.get(p).open) && (Kennel.get(p).have || Kennel.get(p).wait != null);
        });
        step("something long").ticks(120).server(p -> {
            calm(p);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            flock = Fauna.hunt(p.getServerWorld(), isle, p.getPos(), 24, true);
        }).each(this::heed, () -> follow(AbyssEel.class, 0.5)).check(p -> flock.get(0) instanceof AbyssEel e && e.isAlive()).photo();
        int[][] ways = {{AbyssEel.STARE, AbyssEel.STRIKE}, {AbyssEel.AIM, AbyssEel.STRIKE}, {AbyssEel.SWEEP, AbyssEel.SWEEP}, {AbyssEel.RING, AbyssEel.RING}, {AbyssEel.SPIT, AbyssEel.SPIT}, {AbyssEel.PLUNGE, AbyssEel.BREACH}};
        for (int[] k : ways) step("the eel does " + k[0]).ticks(330).server(p -> {
            seen.clear();
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            ((AbyssEel) flock.get(0)).wish(k[0]);
        }).each(this::heed, () -> follow(AbyssEel.class, 0.5)).at(60, () -> snap("eel-" + k[0] + "-1")).at(100, () -> snap("eel-" + k[0] + "-2")).at(140, () -> snap("eel-" + k[0] + "-3")).until(p -> seen.contains("e" + k[0]) && seen.contains("e" + k[1]) && least < 400 && ((AbyssEel) flock.get(0)).state() == AbyssEel.CRUISE).check(p -> {
            LOG.info("SMOKE eel {}: {} least {}, at {}", k[0], ((AbyssEel) flock.get(0)).mood(), least, flock.get(0).getPos());
            return saw("e" + k[0], "e" + k[1]) && least < 400;
        });
        for (int i = 0; i < 6; i++) {
            int at = i;
            step("the eel in a row " + i).ticks(700).server(p -> {
                seen.clear();
                tough(p);
                Vec3d m = mid(p);
                go(p, m.x, m.y, m.z, 0, 0);
                ((AbyssEel) flock.get(0)).combo(at);
            }).each(p -> {
                heed(p);
                if (((AbyssEel) flock.get(0)).gasps()) seen.add("gasp");
            }, () -> follow(AbyssEel.class, 0.5)).until(p -> seen.contains("gasp")).check(p -> {
                LOG.info("SMOKE eel in a row {}: {}, least {}", at, seen, least);
                return (seen.contains("gasp") || seen.contains("e10")) && least < 400; // врізалась у берег посеред зв'язки: теж кінець
            }).photo();
        }
        step("the eel is stunned").ticks(24).server(p -> {
            seen.clear();
            AbyssEel e = (AbyssEel) flock.get(0);
            e.damage(p.getDamageSources().playerAttack(p), e.getMaxHealth() * 0.3f);
        }).each(this::heed, () -> follow(AbyssEel.class, 0.3)).check(p -> saw("e10")).photo();
        step("the eel sleeps").ticks(40).server(p -> flock.get(0).damage(p.getDamageSources().playerAttack(p), 99999)).check(p -> {
            LOG.info("SMOKE after the eel: path {}, page {}, saga {}", Path.EEL.in(data(p).path), Lore.Page.EEL.in(Lore.get(p).open), Saga.get(p).has(Saga.Deed.EEL));
            return Path.EEL.in(data(p).path) && Lore.Page.EEL.in(Lore.get(p).open) && count(p, ua.shadowself.EelLink.class, 80) == 0;
        });
        // Чи приходять вони самі, коли гість ступив на їхній острів
        for (boolean eel : new boolean[]{false, true}) step(eel ? "an isle with an eel" : "an isle with a den").ticks(900).server(p -> {
            calm(p);
            tough(p);
            AbyssLand.Isle best = null;
            for (int d = 160; d < 1500 && best == null; d += 20) for (int k = 0; k < 40; k++) for (AbyssLand.Isle s : AbyssLand.near((int) (Math.cos(k * 0.157) * d), (int) (Math.sin(k * 0.157) * d), 20))
                if (best == null && (eel ? Fauna.coils(s) : Fauna.dens(s))) best = s;
            isle = best;
            LOG.info("SMOKE {} at {}", eel ? "eel" : "den", best);
            go(p, best.x() + 0.5, best.top() + 6, best.z() + 0.5, 0, 0);
        }).until(p -> count(p, eel ? AbyssEel.class : AbyssHound.class, 60) > 0).check(p -> {
            LOG.info("SMOKE came by themselves: {}", count(p, eel ? AbyssEel.class : AbyssHound.class, 60));
            return count(p, eel ? AbyssEel.class : AbyssHound.class, 60) > 0;
        });
        step("back to the dock").ticks(60).server(p -> {
            calm(p);
            p.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            go(p, 0.5, Y, 13.5, 180, 0);
        }).check(p -> true);
    }

    // ---- Ярмарок ----

    int have(ServerPlayerEntity p, Item i) {
        return p.getInventory().count(i);
    }

    void poke(ServerPlayerEntity p, FairSpot.What what, int i) {
        Entity e = FairGames.spot(what, i);
        if (e != null) p.interact(e, Hand.MAIN_HAND);
    }

    /** Стати так, щоб місце під кутом angle було просто перед очима. */
    void stand(ServerPlayerEntity p, double angle, double far, double back) {
        double[] at = FairPlan.polar(angle, far - back), to = FairPlan.polar(angle, far);
        go(p, at[0], Y, at[1], (float) Math.toDegrees(Math.atan2(-(to[0] - at[0]), to[1] - at[1])), 6);
    }

    void grounds() {
        step("the big fair").ticks(260).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            data(p).path &= ~(1L << Path.RIDE.ordinal() | 1L << Path.WINNER.ordinal() | 1L << Path.TOYS.ordinal());
            Fair.call(p.getServer());
            go(p, 0.5, Y, 15.5, 180, -4);
        }).until(p -> Fair.cram().size() == Fair.ALL && Fair.cram().get(0).age > 110).check(p -> {
            int pieces = count(p, FairPiece.class, 70), seats = count(p, FairSeat.class, 70), spots = count(p, FairSpot.class, 70), folk = count(p, AbyssEcho.class, 70);
            LOG.info("SMOKE fair: {} pieces, {} seats, {} spots, {} folk, {}", pieces, seats, spots, folk, FairGames.state());
            return pieces >= 30 && seats == FairPlan.MOUNTS + FairPlan.CABINS && spots == FairPlan.RUNNERS + 7 && folk > 40;
        }).photo();
        Object[][] sights = {{"from above", 0.5, 26.0, 30.0, 0.5, 2.0, 0.0}, {"the carousel", 0.5, 2.6, 11.0, 0.5, 3.2, 0.0}, {"the wheel", 4.5, 5.0, -8.6, 15.4, 9.0, -20.2}, {"the band and the dance", -8.0, 2.6, 17.5, 2.0, 1.2, 13.0}, {"the tables", -5.5, 2.4, 12.0, -11.6, 0.8, 13.6},
                {"the gallery", -8.6, 2.2, -11.6, -14.5, 2.2, -20.0}, {"the striker", -8.0, 2.4, 2.4, -14.7, 3.0, 3.9}, {"the cups", -9.6, 2.0, -3.2, -13.4, 1.0, -4.9}, {"the seer", 7.4, 1.9, 8.0, 10.7, 1.4, 12.0}, {"the start line", -1.4, 2.4, 9.6, -3.6, 0.6, 6.4},
                {"a gate", 0.5, 3.0, -17.0, 0.5, 4.6, -27.0}, {"boats", 20.0, 4.0, 22.0, 27.0, 0.0, 17.0}, {"the juggler", 11.0, 2.0, -5.0, 14.9, 1.4, -7.6}, {"over the lake", -14.0, 9.0, 14.0, 3.0, 2.0, -3.0}};
        for (Object[] s : sights) step("sight " + s[0]).ticks(26).server(p -> {
            p.changeGameMode(GameMode.SPECTATOR);
            Vec3d at = new Vec3d((double) s[1], Y + (double) s[2], (double) s[3]), to = new Vec3d((double) s[4], Y + (double) s[5], (double) s[6]).subtract(at);
            p.teleport(p.getServerWorld(), at.x, at.y - 1.62, at.z, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
        }).check(p -> true).photo();
        for (int i = 0; i < Fair.STALLS; i++) {
            int k = i;
            step("a stall " + i).ticks(24).server(p -> {
                p.changeGameMode(GameMode.SURVIVAL);
                face(p, k, 4.4);
            }).check(p -> p.getHealth() > 0).photo();
        }
        step("on the carousel").ticks(440).client(() -> mc.options.hudHidden = false).server(p -> {
            Entity s = FairGames.seat(FairSeat.MOUNT, 0);
            go(p, s.getX() * 1.35, Y, s.getZ() * 1.35, 0, 0);
            p.interact(s, Hand.MAIN_HAND);
            was = p.getPos();
        }).at(200, () -> snap("riding")).check(p -> {
            LOG.info("SMOKE carousel: riding {}, moved {}, path {}", p.getVehicle(), p.getPos().distanceTo(was), Path.RIDE.in(data(p).path));
            return p.getVehicle() instanceof FairSeat && p.getPos().distanceTo(was) > 1 && Path.RIDE.in(data(p).path);
        });
        step("off the carousel").ticks(24).server(LivingEntity::stopRiding).check(p -> {
            LOG.info("SMOKE ashore at {}", p.getPos());
            return p.isOnGround() && Math.hypot(p.getX() - 0.5, p.getZ() - 0.5) > 6.6;
        });
        step("on the wheel").ticks(700).server(p -> {
            FairSeat low = null;
            for (int i = 0; i < FairPlan.CABINS; i++) if (FairGames.seat(FairSeat.CABIN, i) instanceof FairSeat s && s.getY() < Y + 2.5 && FairPlan.cabin(i, p.getServerWorld().getTime() + 5)[1] <= FairPlan.cabin(i, p.getServerWorld().getTime())[1] + 0.03 && (low == null || s.getY() < low.getY())) low = s;
            if (low == null) for (int i = 0; i < FairPlan.CABINS; i++) if (FairGames.seat(FairSeat.CABIN, i) instanceof FairSeat s && (low == null || s.getY() < low.getY())) low = s;
            go(p, low.getX() - 1, Y, low.getZ() + 1, 0, 0);
            p.interact(low, Hand.MAIN_HAND);
            high = 0;
        }).each(p -> high = Math.max(high, p.getY()), () -> {
            mc.player.setPitch(24);
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(mc.player.getX(), -mc.player.getZ())));
        }).until(p -> high > Y + 16 && Saga.get(p).has(Saga.Deed.WHEEL)).check(p -> {
            LOG.info("SMOKE wheel: up to {} above the dock, saga {}, page {}", high - Y, Saga.get(p).has(Saga.Deed.WHEEL), Lore.Page.CAROUSEL.in(Lore.get(p).open));
            return high > Y + 16 && Lore.Page.CAROUSEL.in(Lore.get(p).open);
        }).photo();
        step("a jump from the top").ticks(150).server(LivingEntity::stopRiding).until(p -> p.isOnGround()).check(p -> p.getHealth() > 15 && p.getY() > Y - 1);
        step("the striker").ticks(260).server(p -> {
            p.getInventory().clear();
            p.getInventory().insertStack(new ItemStack(ModItems.ESSENCE, 32));
            stand(p, Math.toRadians(167.4), 15.6, 3.4);
            tokens = 0;
            poke(p, FairSpot.What.STRIKER, 0);
        }).at(20, () -> snap("gauge")).each(p -> {
            if (p.age % 2 == 0 && FairGames.top(p.getServerWorld())) poke(p, FairSpot.What.STRIKER, 0);
        }, () -> {
        }).until(p -> have(p, Curios.TOKEN) >= 3).check(p -> {
            LOG.info("SMOKE striker: {} tokens, {} essence, {}", have(p, Curios.TOKEN), have(p, ModItems.ESSENCE), FairGames.state());
            return have(p, Curios.TOKEN) == 3 && have(p, ModItems.ESSENCE) == 31 && Path.WINNER.in(data(p).path);
        }).photo();
        step("the cups").ticks(700).server(p -> {
            stand(p, Math.toRadians(201.4), 14.9, 2.3);
            tokens = have(p, Curios.TOKEN);
            poke(p, FairSpot.What.THIMBLE, 0);
        }).at(24, () -> snap("moth")).at(60, () -> snap("shuffle")).each(p -> {
            if (FairGames.answer() >= 0) poke(p, FairSpot.What.CUP, have(p, Curios.TOKEN) - tokens < 3 ? FairGames.answer() : (FairGames.answer() + 1) % 3);
        }, () -> {
        }).until(p -> FairGames.state().contains("cups false")).check(p -> {
            LOG.info("SMOKE cups: +{} tokens, {}", have(p, Curios.TOKEN) - tokens, FairGames.state());
            return have(p, Curios.TOKEN) - tokens == 3;
        });
        step("the shooting gallery").ticks(FairGames.AIM_LONG + 40).server(p -> {
            stand(p, FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR, 1.5);
            tokens = have(p, Curios.TOKEN);
            poke(p, FairSpot.What.GALLERY, 0);
        }).client(() -> count = 0).each(p -> {
        }, () -> {
            count++;
            int i = count / 14 % 5;
            double[] t = FairPlan.target(i, mc.world.getTime() + 5), a = FairPlan.gallery(t[0], Y + t[1], 1), b = FairPlan.gallery(0, 0, 0);
            Vec3d n = new Vec3d(a[0] - b[0], 0, a[2] - b[2]).normalize(), to = new Vec3d(a[0], a[1], a[2]).subtract(n.multiply(0.55)).subtract(mc.player.getEyePos());
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            if (count > 16 && count % 14 == 9) click(0);
        }).at(180, () -> snap("aiming")).until(p -> FairGames.score() >= 12 && FairGames.state().contains("gallery true") && p.age % 7 == 0).check(p -> {
            LOG.info("SMOKE gallery: score {}, {}", FairGames.score(), FairGames.state());
            return FairGames.score() >= 10;
        }).photo();
        step("the gallery pays").ticks(FairGames.AIM_LONG).until(p -> FairGames.state().contains("gallery false")).check(p -> {
            LOG.info("SMOKE gallery pays: +{}", have(p, Curios.TOKEN) - tokens);
            return have(p, Curios.TOKEN) > tokens;
        });
        step("a bet").ticks(1500).server(p -> {
            tokens = have(p, Curios.TOKEN);
            seen.clear();
            stand(p, FairPlan.START, FairPlan.TRACK + 0.8, -2.4);
        }).each(p -> {
            if (seen.isEmpty() && FairGames.spot(FairSpot.What.RUNNER, 0) instanceof FairSpot s && s.open() && p.age % 20 == 0) {
                int essence = have(p, ModItems.ESSENCE);
                poke(p, FairSpot.What.RUNNER, FairGames.winner());
                if (have(p, ModItems.ESSENCE) < essence) seen.add("bet");
            }
        }, () -> {
        }).at(90, () -> snap("before-the-start")).at(260, () -> snap("the-race")).until(p -> seen.contains("bet") && have(p, Curios.TOKEN) >= tokens + 4).check(p -> {
            LOG.info("SMOKE race: +{}, {}", have(p, Curios.TOKEN) - tokens, FairGames.state());
            return have(p, Curios.TOKEN) == tokens + 4;
        }).photo();
        step("in the circle").ticks(420).server(p -> {
            tokens = have(p, Curios.TOKEN);
            go(p, FairPlan.DANCE_X, Y, FairPlan.DANCE_Z, 180, 0);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).each(p -> {
        }, () -> {
            int b = FairGames.beat(mc.getServer().getWorld(ua.shadowself.Abyss.WORLD));
            hold(b == 9 || b < 4 ? "c" : "");
        }).at(90, () -> snap("dancing")).until(p -> have(p, Curios.TOKEN) >= tokens + 2).check(p -> {
            LOG.info("SMOKE dance: +{}", have(p, Curios.TOKEN) - tokens);
            return have(p, Curios.TOKEN) == tokens + 2;
        });
        step("the seer").ticks(20).server(p -> {
            p.clearStatusEffects();
            stand(p, Math.toRadians(48.5), 15.4, 2.4);
            poke(p, FairSpot.What.SEER, 0);
        }).client(() -> {
            hold();
            view(Perspective.FIRST_PERSON);
        }).check(p -> p.hasStatusEffect(StatusEffects.LUCK) || p.hasStatusEffect(StatusEffects.SPEED) || p.hasStatusEffect(StatusEffects.NIGHT_VISION) || p.hasStatusEffect(StatusEffects.REGENERATION)).photo();
        step("a toy for tokens").ticks(24).server(p -> {
            p.getInventory().insertStack(new ItemStack(Curios.TOKEN, 40));
            face(p, Fair.TOYS, 3.4);
            for (int i = 0; i < 3; i++) p.interact(good(Fair.TOYS * 3 + i), Hand.MAIN_HAND);
            p.interact(good(Fair.TOYS * 3 + 3), Hand.MAIN_HAND);
        }).check(p -> {
            int toys = 0;
            for (Item i : Toy.ITEMS) toys += have(p, i);
            LOG.info("SMOKE toys: {}, mask {}, balloon {}", toys, Integer.toBinaryString(Saga.get(p).toys), have(p, Curios.BALLOON));
            return toys == 3 && Integer.bitCount(Saga.get(p).toys) == 3 && have(p, Curios.BALLOON) == 1;
        }).photo();
        step("a shelf of toys").ticks(30).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < Toy.KINDS; i++) w.setBlockState(new BlockPos(2 + i, (int) Y, 21), Toy.BLOCKS[i].getDefaultState().with(Toy.TURN, 0));
            p.getInventory().clear();
            for (int i = 0; i < Toy.KINDS; i++) p.getInventory().setStack(i, new ItemStack(Toy.ITEMS[i]));
            Item[] rest = {Curios.FOG_CANDY, Curios.HONEY_APPLE, Curios.STAR_COOKIE};
            for (int i = 0; i < 3; i++) p.getInventory().setStack(6 + i, new ItemStack(rest[i], 3));
            p.getInventory().selectedSlot = 1;
            go(p, 5, Y, 23.6, 180, 32);
        }).client(() -> mc.player.getInventory().selectedSlot = 1).check(p -> true).photo();
        step("sweets").ticks(10).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < Toy.KINDS; i++) w.setBlockState(new BlockPos(2 + i, (int) Y, 21), Blocks.AIR.getDefaultState());
            p.clearStatusEffects();
            for (Item i : new Item[]{Curios.FOG_CANDY, Curios.HONEY_APPLE, Curios.STAR_COOKIE, Curios.UZVAR}) new ItemStack(i).finishUsing(w, p);
        }).check(p -> p.hasStatusEffect(StatusEffects.JUMP_BOOST) && p.hasStatusEffect(StatusEffects.ABSORPTION) && p.hasStatusEffect(StatusEffects.NIGHT_VISION) && p.hasStatusEffect(StatusEffects.SPEED));
        step("the paper whale").ticks(240).server(p -> {
            p.clearStatusEffects();
            p.changeGameMode(GameMode.SPECTATOR);
            FairGames.test(p.getServerWorld(), "march");
            go(p, 0.5, Y + 3, 17.5, 180, 0);
        }).client(() -> mc.options.hudHidden = true).each(p -> {
        }, () -> {
            for (var e : mc.world.getEntities()) if (e instanceof FairPiece f && f.kind() == FairPiece.Kind.WHALE) {
                double[] at = FairPlan.polar(FairPlan.parade(mc.world.getTime() - f.since()) - 0.76, FairPlan.PARADE_R);
                Vec3d to = new Vec3d(at[0], Y + 3, at[1]).subtract(mc.player.getEyePos());
                mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            }
        }).at(80, () -> snap("whale-near")).check(p -> FairGames.state().contains("march") && !FairGames.state().contains("march -1")).photo();
        step("fireworks").ticks(230).server(p -> {
            FairGames.test(p.getServerWorld(), "fire");
            go(p, 0.5, Y + 2, 26.5, 180, -24);
        }).at(130, () -> snap("fire-1")).at(170, () -> snap("fire-2")).check(p -> true).photo();
        step("everyone goes home").ticks(80).server(p -> {
            Fair.end(p.getServer());
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, 0.5, Y, 13.5, 180, 0);
        }).client(() -> mc.options.hudHidden = false).check(p -> {
            int left = count(p, FairPiece.class, 80) + count(p, FairSeat.class, 80) + count(p, FairSpot.class, 80) + count(p, AbyssEcho.class, 80);
            LOG.info("SMOKE after the fair: {} left", left);
            return left == 0;
        });
        leaveAbyss();
    }

    // ---- Плівки ----

    float turned;

    static boolean clear(ServerWorld w, Vec3d eye, Vec3d to, Entity who) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) if (!w.getBlockState(BlockPos.ofFloored(eye.add(x * 0.6, y * 0.5, z * 0.6))).isAir()) return false;
        return w.raycast(new net.minecraft.world.RaycastContext(eye, to, net.minecraft.world.RaycastContext.ShapeType.OUTLINE, net.minecraft.world.RaycastContext.FluidHandling.NONE, who)).getType() == net.minecraft.util.hit.HitResult.Type.MISS;
    }

    /** Стати глядачем туди, звідки to видно без перешкод. */
    void spy(ServerPlayerEntity p, Vec3d to, double back, double up) {
        p.changeGameMode(GameMode.SPECTATOR);
        ServerWorld w = p.getServerWorld();
        for (double far = back; far > 1.5; far *= 0.8) for (int k = 0; k < 24; k++) {
            double a = k * Math.PI / 12 + 0.4;
            Vec3d eye = to.add(Math.cos(a) * far, up * far / back, Math.sin(a) * far);
            if (!clear(w, eye, to, p)) continue;
            look(p, eye, to);
            return;
        }
        look(p, to.add(0.1, back, 0), to);
    }

    /** Середина гурту. */
    Vec3d amid(double up) {
        Vec3d s = Vec3d.ZERO;
        for (Entity e : flock) s = s.add(e.getPos());
        return s.multiply(1.0 / Math.max(1, flock.size())).add(0, up, 0);
    }

    Vec3d focus, chaser;

    static Vec3d amid(Iterable<? extends Entity> all, java.util.function.Predicate<Entity> who, Vec3d near) {
        Vec3d sum = Vec3d.ZERO;
        int n = 0;
        for (Entity e : all) if (who.test(e) && e.squaredDistanceTo(near) < 900) {
            sum = sum.add(e.getPos());
            n++;
        }
        return n == 0 ? near : sum.multiply(1.0 / n);
    }

    boolean open(Vec3d eye, Vec3d to) {
        for (int y = -1; y <= 1; y++) if (!mc.world.getBlockState(BlockPos.ofFloored(eye.add(0, y * 0.6, 0))).getCollisionShape(mc.world, BlockPos.ofFloored(eye.add(0, y * 0.6, 0))).isEmpty()) return false;
        return mc.world.raycast(new net.minecraft.world.RaycastContext(eye.add(0, -0.4, 0), to, net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player)).getType() == net.minecraft.util.hit.HitResult.Type.MISS;
    }

    /** Чужих сарн і журавлів геть з острова: у кадрі лише свої. */
    void empty(ServerPlayerEntity p) {
        for (Entity e : p.getServerWorld().iterateEntities()) if (e instanceof ua.shadowself.AbyssBeast && !flock.contains(e) && e.squaredDistanceTo(isle.x(), isle.top(), isle.z()) < 60 * 60) e.discard();
    }

    /** Кадр, де камера летить поруч із тими, на кого дивиться. */
    Step chase(String clip, int ticks, java.util.function.Consumer<ServerPlayerEntity> cast, java.util.function.Consumer<ServerPlayerEntity> then, java.util.function.Predicate<Entity> who, double back, double up, double high, float swing) {
        step("cast of " + clip).ticks(70).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SPECTATOR);
            if (cast != null) {
                calm(p);
                cast.accept(p);
            }
            empty(p);
        });
        return shot(clip, ticks, 2, p -> {
            focus = amid(flock, who, mid(p));
            int best = -1;
            for (int k = 0; k < 24; k++) {
                float t = k * MathHelper.TAU / 24;
                int free = 0;
                for (int n = 0; n <= 6; n++) if (clear(p.getServerWorld(), focus.add(Math.cos(t + swing * ticks * n / 6) * back, up, Math.sin(t + swing * ticks * n / 6) * back), focus.add(0, high, 0), p)) free++;
                if (free <= best) continue;
                best = free;
                turned = t;
            }
            LOG.info("SMOKE camera of {}: {} of 7 free", clip, best);
            chaser = focus.add(Math.cos(turned) * back, up, Math.sin(turned) * back);
            look(p, chaser, focus.add(0, high, 0));
        }, then, () -> {
            beat++;
            focus = focus.lerp(amid(mc.world.getEntities(), who, focus), 0.16);
            if (clip.equals("fs-herd")) { // двобій видно лише збоку
                List<Entity> two = new ArrayList<>();
                for (Entity e : mc.world.getEntities()) if (who.test(e) && e.squaredDistanceTo(focus) < 400) two.add(e);
                if (two.size() > 1) {
                    double side = Math.atan2(two.get(1).getZ() - two.get(0).getZ(), two.get(1).getX() - two.get(0).getX()) + Math.PI / 2;
                    double off = Math.IEEEremainder(side - turned, Math.PI);
                    turned += (float) off * (beat < 4 ? 1 : 0.07f);
                }
            }
            float t = turned + swing * beat;
            Vec3d to = focus.add(Math.cos(t) * back, up, Math.sin(t) * back);
            for (int k = 0; k < 9 && !open(to, focus.add(0, high, 0)); k++) to = to.add(0, 0.4, 0); // пагорб заступив - вище
            chaser = chaser.lerp(to, 0.14);
            Vec3d at = focus.add(0, high, 0).subtract(chaser);
            mc.player.setPosition(chaser.x, chaser.y - mc.player.getStandingEyeHeight(), chaser.z);
            mc.player.setVelocity(Vec3d.ZERO);
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-at.x, at.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(at.y, at.horizontalLength())));
        }).client(() -> beat = 0);
    }

    /** Кадр очима гравця, що бʼється. */
    Step ownShot(String clip, int ticks, Class<? extends Entity> who, double up) {
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(80);
        });
        return step("reel " + clip).ticks(ticks).reel(clip, 2).each(p -> {
            if (p.getHealth() < 200) p.setHealth(400);
        }, () -> trail(who, up)).check(p -> true);
    }

    /** Погляд поволі тягнеться за найближчим. */
    void trail(Class<? extends Entity> who, double up) {
        var f = mc.world.getEntitiesByClass(who, mc.player.getBoundingBox().expand(60), e -> true).stream().min(java.util.Comparator.comparingDouble(e -> e.squaredDistanceTo(mc.player))).orElse(null);
        if (f == null) return;
        Vec3d to = f.getPos().add(0, up, 0).subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength()));
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * 0.14f);
        mc.player.setPitch(mc.player.getPitch() + (MathHelper.clamp(pitch, -50, 40) - mc.player.getPitch()) * 0.14f);
    }

    void feastFilms() {
        vigil();
        descend("films");
        step("an isle of the film").ticks(120).server(p -> {
            isle = wild(15);
            p.changeGameMode(GameMode.SPECTATOR);
            go(p, isle.x() + 0.5, isle.top() + 9, isle.z() + 9.5, 180, 34);
            for (Saga.Deed d : Saga.Deed.values()) Saga.write(p, d, null, null); // щоб записи літопису не лізли в кадр
            data(p).path = -1L;
        });
        wildFilms();
        fairFilms();
    }

    void beastFilms() {
        vigil();
        descend("films");
        step("an isle of the film").ticks(120).server(p -> {
            isle = wild(15);
            p.changeGameMode(GameMode.SPECTATOR);
            go(p, isle.x() + 0.5, isle.top() + 9, isle.z() + 9.5, 180, 34);
            for (Saga.Deed d : Saga.Deed.values()) Saga.write(p, d, null, null);
            data(p).path = -1L;
        });
        calmFilms();
        leaveAbyss();
    }

    /** Мирні: двобій, утеча, лис, журавлі. */
    void calmFilms() {
        java.util.function.Predicate<Entity> stag = e -> e instanceof AbyssDeer d && d.looks() == AbyssDeer.STAG, deer = e -> e instanceof AbyssDeer;
        chase("fs-herd", 170, p -> flock = Fauna.graze(p.getServerWorld(), isle, 6), p -> flock.stream().filter(stag).findFirst().ifPresent(e -> ((AbyssDeer) e).test(AbyssDeer.SPAR)), stag, 5.0, 2.3, 0.8, 0);
        chase("fs-bolt", 120, null, p -> ((AbyssDeer) flock.get(0)).test(AbyssDeer.RUN), deer, 7.0, 2.8, 0.7, 0.003f);
        chase("fs-fox", 120, p -> flock.add(Fauna.place(p.getServerWorld(), Fauna.Species.FOX, mid(p), 12)), p -> ((AbyssFox) flock.get(0)).test(AbyssFox.POUNCE), e -> e instanceof AbyssFox, 3.1, 1.1, 0.35, 0.004f);
        chase("fs-cranes", 230, p -> {
            for (int i = 0; i < 2; i++) flock.add(Fauna.place(p.getServerWorld(), Fauna.Species.CRANE, mid(p).add(i * 2 - 1, 0, i), 13));
        }, p -> ((AbyssCrane) flock.get(0)).test(AbyssCrane.FLY), e -> e instanceof AbyssCrane c && (c.state() == AbyssCrane.FLY || c.state() == AbyssCrane.RUNUP), 4.2, 1.2, 0.6, 0.003f);
    }

    void wildFilms() {
        calmFilms();
        // Зграя: з-за плеча того, на кого полюють
        step("a hunt of the film").ticks(900).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            calm(p);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            flock = Fauna.hunt(p.getServerWorld(), isle, p.getPos(), 26, false);
            empty(p);
        }).client(() -> {
            hold();
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.hudHidden = true;
        }).each(this::heed, () -> mc.player.setYaw(mc.player.getYaw() + 2)).until(p -> seen.contains("RING") && flock.stream().mapToDouble(e -> e.distanceTo(p)).min().orElse(99) < 9);
        step("reel fs-pack slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> mc.options.getFov().setValue(80));
        step("reel fs-pack").ticks(260).reel("fs-pack", 2).each(p -> {
            if (p.getHealth() < 200) p.setHealth(400);
        }, () -> {
            mc.player.setYaw(mc.player.getYaw() + 1.1f);
            mc.player.setPitch(16);
        }).check(p -> true);
        step("a long one of the film").ticks(400).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            calm(p);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            flock = Fauna.hunt(p.getServerWorld(), isle, p.getPos(), 24, true);
            ((AbyssEel) flock.get(0)).wish(AbyssEel.STARE);
            empty(p);
        }).client(() -> view(Perspective.FIRST_PERSON)).each(this::heed, () -> trail(AbyssEel.class, 0.4)).until(p -> ((AbyssEel) flock.get(0)).state() == AbyssEel.STARE && flock.get(0).distanceTo(p) < 12);
        ownShot("fs-eel", 190, AbyssEel.class, 0.3);
        step("the long one circles").ticks(400).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            ((AbyssEel) flock.get(0)).wish(AbyssEel.RING);
        }).each(this::heed, () -> trail(AbyssEel.class, 0.4)).until(p -> ((AbyssEel) flock.get(0)).state() == AbyssEel.RING);
        step("reel ft-ring slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> view(Perspective.THIRD_PERSON_BACK));
        step("reel ft-ring").ticks(130).reel("fs-ring", 2).each(p -> {
            if (p.getHealth() < 200) p.setHealth(400);
        }, () -> {
            mc.player.setYaw(mc.player.getYaw() + 1.2f);
            mc.player.setPitch(34);
        }).check(p -> true);
        step("the long one dives").ticks(400).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            ((AbyssEel) flock.get(0)).wish(AbyssEel.PLUNGE);
        }).client(() -> view(Perspective.FIRST_PERSON)).each(this::heed, () -> trail(AbyssEel.class, 0.4)).until(p -> ((AbyssEel) flock.get(0)).state() == AbyssEel.PLUNGE);
        step("reel ft-breach slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> mc.options.getFov().setValue(80));
        step("reel ft-breach").ticks(190).reel("fs-breach", 2).each(p -> {
            heed(p);
        }, () -> {
            trail(AbyssEel.class, 0.4);
            hold(seen.contains("e6") && !seen.contains("e7") ? "s" : ""); // задкує з кола
        }).check(p -> true);
        step("the wild is over").ticks(5).client(this::hold).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            calm(p);
            p.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
        });
    }

    void sit(ServerPlayerEntity p, int kind, int i) {
        p.changeGameMode(GameMode.SURVIVAL);
        Entity s = FairGames.seat(kind, i);
        if (s.getFirstPassenger() != null) s.getFirstPassenger().discard();
        go(p, s.getX(), Math.max(Y, s.getY()), s.getZ(), 0, 0);
        p.startRiding(s, true);
    }

    /** Підготувати й зняти сценку, де грає сам гравець. */
    Step play(String clip, int ticks, java.util.function.Consumer<ServerPlayerEntity> ready, Runnable eyes, java.util.function.Consumer<ServerPlayerEntity> each) {
        step("reel " + clip + " ready").ticks(60).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            if (p.hasVehicle()) p.stopRiding();
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            p.getInventory().selectedSlot = 0;
            p.getInventory().setStack(5, new ItemStack(ModItems.ESSENCE, 32));
            ready.accept(p);
        }).client(() -> {
            hold();
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
            mc.options.getFov().setValue(70);
            beat = 0;
        });
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        return step("reel " + clip).ticks(ticks).reel(clip, 2).client(() -> beat = 0).each(each, () -> {
            beat++;
            eyes.run();
        }).check(p -> true);
    }

    void fairFilms() {
        step("the fair of the film").ticks(300).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.getInventory().clear();
            p.changeGameMode(GameMode.SPECTATOR);
            go(p, 0.5, Y + 4, 17, 180, 0);
            Fair.call(p.getServer());
        });
        shot("fs-fair", 230, 2, p -> look(p, new Vec3d(-15, Y + 10, 24), new Vec3d(0.5, Y + 3, 0)), null, () -> glide(230, new Vec3d(-15, Y + 9, 24), new Vec3d(9, Y + 3.4, 12), new Vec3d(0.5, Y + 3, -2), new Vec3d(-1, Y + 2.4, -4))).client(() -> beat = 0);
        shot("fs-carousel", 130, 2, p -> look(p, new Vec3d(8, Y + 2.2, 6.0), new Vec3d(0.5, Y + 2.6, 0)), null, () -> glide(130, new Vec3d(8, Y + 2.2, 6.0), new Vec3d(-4.4, Y + 1.8, 8.2), new Vec3d(0.5, Y + 2.6, 0), new Vec3d(0.5, Y + 2.6, 0))).client(() -> beat = 0);
        shot("fs-lane", 210, 2, p -> look(p, new Vec3d(-8, Y + 1.9, 5), new Vec3d(-12, Y + 1.6, 1)), null, () -> {
            double t = Math.min(1, beat++ / 210.0), a = Math.toRadians(150 + 205 * t), b = a + 0.62;
            Vec3d eye = new Vec3d(0.5 + Math.cos(a) * 9.1, Y + 2.3, 0.5 + Math.sin(a) * 9.1), at = new Vec3d(0.5 + Math.cos(b) * 13.4, Y + 1.5, 0.5 + Math.sin(b) * 13.4).subtract(eye);
            mc.player.setPosition(eye.x, eye.y - mc.player.getStandingEyeHeight(), eye.z);
            mc.player.setVelocity(Vec3d.ZERO);
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-at.x, at.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(at.y, at.horizontalLength())));
        }).client(() -> beat = 0);
        shot("fs-dance", 150, 2, p -> look(p, new Vec3d(1.6, Y + 2.6, 19.4), new Vec3d(0, Y + 1, 13.6)), null, () -> glide(150, new Vec3d(1.6, Y + 2.6, 19.4), new Vec3d(-7.0, Y + 2.4, 17.0), new Vec3d(0.4, Y + 1.0, 13.4), new Vec3d(1.4, Y + 1.0, 13.4))).client(() -> beat = 0);
        play("fs-ride", 170, p -> sit(p, FairSeat.MOUNT, 0), () -> {
            if (mc.player.getVehicle() == null) return;
            double a = Math.toDegrees(Math.atan2(mc.player.getZ() - 0.5, mc.player.getX() - 0.5)); // вперед по колу, далі погляд назовні
            mc.player.setYaw((float) a - (beat < 80 ? 0 : Math.min(64, (beat - 80) * 1.4f)));
            mc.player.setPitch(8);
        }, p -> {
        });
        play("fs-wheel", 200, p -> {
            FairSeat best = null; // кабіна, що саме підіймається
            long t = p.getServerWorld().getTime();
            for (int i = 0; i < FairPlan.CABINS; i++) if (FairGames.seat(FairSeat.CABIN, i) instanceof FairSeat s && FairPlan.cabin(i, t + 5)[1] > FairPlan.cabin(i, t)[1] && s.getY() > Y + 5 && (best == null || s.getY() < best.getY())) best = s;
            if (best != null) sit(p, FairSeat.CABIN, best.number());
        }, () -> {
            mc.player.setYaw(FairPlan.inward(FairPlan.WHEEL_ANGLE) + 14 * MathHelper.sin(beat * 0.025f));
            mc.player.setPitch(20);
        }, p -> {
        });
        play("fs-striker", 90, p -> {
            stand(p, Math.toRadians(167.4), 15.6, 3.6);
            poke(p, FairSpot.What.STRIKER, 0);
        }, () -> {
        }, p -> {
            if (beat > 14 && FairGames.top(p.getServerWorld())) {
                p.swingHand(Hand.MAIN_HAND, true);
                poke(p, FairSpot.What.STRIKER, 0);
            }
        });
        play("fs-cups", 230, p -> {
            stand(p, Math.toRadians(201.4), 14.9, 2.4);
            poke(p, FairSpot.What.THIMBLE, 0);
        }, () -> mc.player.setPitch(20), p -> {
            if (FairGames.answer() >= 0 && beat % 16 == 0) poke(p, FairSpot.What.CUP, FairGames.answer());
        });
        play("fs-gallery", 220, p -> {
            stand(p, FairPlan.AIM_ANGLE, FairPlan.AIM_NEAR, 1.5);
            poke(p, FairSpot.What.GALLERY, 0);
        }, () -> sight(18), p -> {
        });
        step("the race starts").ticks(70).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            FairGames.test(p.getServerWorld(), "race");
        });
        shot("fs-race", 235, 1, p -> look(p, new Vec3d(-6.8, Y + 2.6, 11.4), new Vec3d(-3.2, Y + 0.4, 6.6)), null, () -> {
            // Камера біжить поруч із гуртом
            for (var e : mc.world.getEntities()) if (e instanceof FairPiece f && f.kind() == FairPiece.Kind.RACE) {
                float t = mc.world.getTime() - f.since();
                float k = 0;
                for (int i = 0; i < FairPlan.RUNNERS; i++) k += FairPlan.run(f.a(), i, t) / FairPlan.RUNNERS;
                double[] at = FairPlan.lane(2, k), from = FairPlan.polar(FairPlan.START + k * Math.PI * 2 + 0.36, 9.9);
                Vec3d eye = new Vec3d(from[0], Y + 1.35, from[1]), to = new Vec3d(at[0], Y + 0.4, at[1]).subtract(eye);
                mc.player.setPosition(eye.x, eye.y - mc.player.getStandingEyeHeight(), eye.z);
                mc.player.setVelocity(Vec3d.ZERO);
                mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            }
        });
        shot("fs-march", 220, 2, p -> look(p, new Vec3d(4.5, Y + 3.2, 15), new Vec3d(-6, Y + 2, 5)), p -> FairGames.test(p.getServerWorld(), "march"), () -> {
            for (var e : mc.world.getEntities()) if (e instanceof FairPiece f && f.kind() == FairPiece.Kind.WHALE) {
                double a = FairPlan.parade(mc.world.getTime() - f.since()) - 0.45, b = a + 1.05;
                double[] at = FairPlan.polar(a, FairPlan.PARADE_R), from = FairPlan.polar(b, FairPlan.PARADE_R - 0.6);
                Vec3d eye = new Vec3d(from[0], Y + 3.1, from[1]), to = new Vec3d(at[0], Y + 2.6, at[1]).subtract(eye);
                mc.player.setPosition(eye.x, eye.y - mc.player.getStandingEyeHeight(), eye.z);
                mc.player.setVelocity(Vec3d.ZERO);
                mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            }
        });
        shot("fs-fire", 260, 2, p -> look(p, new Vec3d(-9, Y + 1.8, 25), new Vec3d(2, Y + 11, -8)), p -> FairGames.test(p.getServerWorld(), "fire"), () -> glide(260, new Vec3d(-10, Y + 2.4, 25), new Vec3d(4, Y + 3, 24), new Vec3d(2, Y + 11, -8), new Vec3d(1, Y + 13, -8))).client(() -> beat = 0);
        step("home from the film").ticks(10).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Fair.end(p.getServer());
        });
        leaveAbyss();
    }

    /** Цілитися в мішені: погляд перебігає від однієї до іншої, постріл щокілька тіків. */
    void sight(int every) {
        int i = beat / every * 4 % FairPlan.TARGETS;
        double[] t = FairPlan.target(i, mc.world.getTime() + 5), a = FairPlan.gallery(t[0], Y + t[1], 1), b = FairPlan.gallery(0, 0, 0);
        Vec3d n = new Vec3d(a[0] - b[0], 0, a[2] - b[2]).normalize(), to = new Vec3d(a[0], a[1], a[2]).subtract(n.multiply(0.55)).subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength()));
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * 0.45f);
        mc.player.setPitch(mc.player.getPitch() + (pitch - mc.player.getPitch()) * 0.45f);
        if (beat > 16 && beat % every == every - 4) click(0);
    }
}
