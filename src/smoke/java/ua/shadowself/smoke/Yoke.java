package ua.shadowself.smoke;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Beast;
import ua.shadowself.Bout;
import ua.shadowself.Burden;
import ua.shadowself.FallenHeart;
import ua.shadowself.Fighter;
import ua.shadowself.Path;
import ua.shadowself.Plea;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowLogic;
import ua.shadowself.client.Beam;
import ua.shadowself.client.Bearer;
import ua.shadowself.client.BoutScreen;
import ua.shadowself.client.Ring;

/** 4.3.0 на двох: Ноша й бій бестіаріїв. Другий гравець - справжня окрема гра, {@link Second}. */
public class Yoke extends Company {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile Burden load;
    private volatile RiftShade near;

    void yoke() {
        doors();
        carried();
        dueled();
        step("he leaves the yoke").ticks(60).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private void dead(ServerPlayerEntity p) {
        ache(p);
    }

    private void carried() {
        pair("a heart falls", 6, p -> p.getServerWorld().setTimeOfDay(13500));
        step("it lies there").ticks(50).server(p -> {
            brace(p);
            load = Burden.begin(p, other(p), new Vec3d(FX, GROUND, FZ + 3));
            load.order(Burden.CHASE, Burden.WALL, Burden.DARK, Burden.WEIGHT, Burden.BED);
        }).check(p -> {
            LOG.info("SMOKE heart: {} said {}", load.plot(), ShadowLogic.said);
            return Burden.of(p) == load && load.heart().state() == FallenHeart.LIES;
        }).clientCheck(() -> {
            LOG.info("SMOKE heart drawn {} quest {}", Bearer.drawn, Beam.kind());
            return Bearer.drawn > 0 && Beam.kind() == 19;
        }).photo();
        step("in my hands").ticks(30).server(p -> p.requestTeleport(FX, GROUND, FZ + 2.4)).each(this::dead, () -> {
        }).at(20, () -> tell("shot bearer")).check(p -> {
            LOG.info("SMOKE carried: {} speed {}", load.plot(), p.getMovementSpeed());
            return Burden.carries(p) && load.leg() == 0 && p.getMovementSpeed() < 0.095f;
        }).clientCheck(() -> Bearer.carrying() && Beam.kind() == 17).photo();
        step("my hands are full").ticks(20).server(p -> {
            load.still();
            near = RiftShade.create(p.getServerWorld(), RiftShade.Kind.STALKER, 20, new Vec3d(FX, GROUND, FZ + 4.6));
            near.will = null;
            p.getServerWorld().spawnEntity(near);
            number = near.getZ();
        }).at(6, () -> click(0)).each(this::dead, () -> eye(near, 1)).check(p -> {
            LOG.info("SMOKE pushed: from {} to {}, health {} of {}, heart {}", number, near.getZ(), near.getHealth(), near.getMaxHealth(), load.health());
            return near.getHealth() == near.getMaxHealth() && near.squaredDistanceTo(p) > 9 && load.health() < 100;
        }).photo();
        step("catch").ticks(60).server(p -> {
            near.discard();
            tell("stare", "look 180 0");
        }).client(() -> look(new Vec3d(FX, GROUND + 1, FZ + 6))).at(6, () -> click(1)).each(this::dead, () -> look(new Vec3d(FX, GROUND + 1, FZ + 6))).until(p -> other(p).getUuid().equals(load.bearer())).at(9, () -> tell("shot flies")).check(p -> {
            LOG.info("SMOKE thrown: {}", load.plot());
            return other(p).getUuid().equals(load.bearer()) && load.passes() == 1;
        }).photo();
        step("and back again").ticks(80).server(p -> tell("act " + ua.shadowself.Net.BURDEN_THROW)).each(p -> {
            ache(p);
            if (beatsOf(p) % 30 == 29 && !p.getUuid().equals(load.bearer())) tell("act " + ua.shadowself.Net.BURDEN_THROW);
        }, () -> {
        }).until(p -> p.getUuid().equals(load.bearer())).check(p -> p.getUuid().equals(load.bearer()) && load.passes() == 2).photo();
        for (int leg = 1; leg <= 4; leg++) {
            int k = leg;
            step("to the pillar " + leg).ticks(120).server(p -> {
                load.still();
                if (!p.getUuid().equals(load.bearer())) LOG.info("SMOKE somebody else carries it: {}", load.plot());
                Vec3d at = load.stop();
                other(p).requestTeleport(at.x + 3, at.y, at.z + 3);
                load.lead(p, at.add(1, 0.1, 0));
            }).each(this::dead, () -> {
            }).until(p -> load.leg() >= k).check(p -> {
                LOG.info("SMOKE leg {}: {} said {}", k, load.plot(), ShadowLogic.said);
                return load.leg() == k;
            });
            if (leg == 4) break;
            step("trouble " + leg).ticks(140).server(p -> load.rush()).each(this::dead, () -> {
            }).until(p -> load.foes() >= 1 && load.heavy() > 55).at(50, () -> tell("shot leg" + k)).check(p -> {
                LOG.info("SMOKE trouble {}: {} dark {}", k, load.plot(), p.hasStatusEffect(StatusEffects.DARKNESS));
                return load.foes() >= 1 && (k != 2 || p.hasStatusEffect(StatusEffects.DARKNESS) || !p.getUuid().equals(load.bearer()));
            }).photo();
            step("nobody in the way " + leg).ticks(4).server(p -> load.still());
        }
        step("it takes root").ticks(60).server(p -> {
            Vec3d at = load.heart().getPos();
            p.requestTeleport(at.x + 1.2, at.y, at.z);
            other(p).requestTeleport(at.x - 3, at.y, at.z + 3);
            load.still();
        }).each(this::dead, () -> eye(load.heart(), 0.5)).at(40, () -> tell("shot roots")).check(p -> {
            LOG.info("SMOKE roots: {}", load.plot());
            return load.heart().state() == FallenHeart.BEDDED && p.getUuid().equals(load.bearer());
        }).clientCheck(() -> Beam.kind() == 18).photo();
        step("it is home").ticks(60).server(p -> load.hurry(20)).each(this::dead, () -> eye(load.heart(), 1)).until(p -> load.heart().state() == FallenHeart.DONE).check(p -> {
            LOG.info("SMOKE home: {} said {}", load.plot(), ShadowLogic.said);
            return did(p, Path.BURDEN) && did(other(p), Path.BURDEN) && holds(p, Burden.HALF) && holds(other(p), Burden.HALF);
        });
        step("light over it").ticks(34).each(p -> {
        }, () -> eye(load.heart(), 2)).photo().check(p -> true);
        step("half of mine").ticks(20).server(p -> {
            load = null;
            p.requestTeleport(FX, GROUND, FZ);
            other(p).requestTeleport(FX, GROUND, FZ + 4);
            other(p).setHealth(30);
            p.setHealth(100);
        }).at(8, () -> remote(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Burden.HALF));
            p.getItemCooldownManager().remove(Burden.HALF);
            number = other(p).getHealth();
            p.getMainHandStack().use(p.getServerWorld(), p, Hand.MAIN_HAND);
        })).check(p -> {
            LOG.info("SMOKE half: mine {} his {} was {}", p.getHealth(), other(p).getHealth(), number);
            return other(p).getHealth() > number + 8 && ShadowLogic.said.startsWith("half_");
        }).photo();
        pair("a heart can break", 6, p -> p.getServerWorld().setTimeOfDay(13500));
        step("it bursts").ticks(50).server(p -> {
            brace(p);
            load = Burden.begin(p, other(p), new Vec3d(FX, GROUND, FZ + 1));
            load.still();
        }).each(p -> {
            ache(p);
            if (beatsOf(p) >= 20) load.weaken(0);
        }, () -> {
        }).until(p -> ShadowLogic.said.equals("burden_burst")).check(p -> Burden.of(p) == null && !Burden.carries(p));
    }

    private void dueled() {
        pair("shall we", 6, p -> {
            p.getServerWorld().setTimeOfDay(6000);
            Beast.beaten(p, 2);
            Beast.beaten(other(p), 2);
            Plea.forget();
        });
        step("I call him out").ticks(30).client(() -> Ring.send(0)).at(24, () -> tell("shot asked")).check(p -> {
            LOG.info("SMOKE asked: {} {}", Plea.pending(other(p)), ShadowLogic.said);
            return Plea.pending(other(p)) == Plea.Kind.BOUT;
        }).photo();
        step("he agrees").ticks(60).server(p -> tell("press " + ENTER)).until(p -> Bout.of(p) != null).check(p -> Bout.of(p) != null && Bout.of(p) == Bout.of(other(p)) && Bout.of(p).stage() == Bout.DRAFT);
        step("both choose").ticks(30).at(4, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.VEILED.ordinal())).at(6, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.BLIND.ordinal())).at(8, () -> tell("shot draft")).clientCheck(() -> mc.currentScreen instanceof BoutScreen).photo();
        step("here they come").ticks(70).server(p -> Bout.of(p).team(1, Fighter.STALKER, Fighter.TRACKER)).client(() -> ((BoutScreen) mc.currentScreen).ready()).until(p -> Bout.of(p).stage() == Bout.FIGHT && Bout.of(p).clock() > 30).check(p -> {
            LOG.info("SMOKE duel: {}", Bout.of(p).plot());
            return Bout.of(p).now(0) == Fighter.VEILED && Bout.of(p).now(1) == Fighter.STALKER;
        }).clientCheck(() -> Ring.coaching() && mc.currentScreen == null).photo();
        step("blow by blow").ticks(400).each(p -> {
            Bout b = Bout.of(p);
            if (beatsOf(p) % 60 == 0) b.fill(0, 10, 100);
            if (beatsOf(p) == 125) Bout.order(other(p), Bout.GUARD);
            flag |= b.count(0, "landed") > 1 && b.count(1, "landed") > 1;
        }, () -> {
            Bout b = Bout.of(mc.getServer().getPlayerManager().getPlayerList().get(0));
            if (b != null) look(b.center().add(0, 0.8, 0));
        }).at(64, () -> Ring.send(3, Bout.STRIKE)).at(120, () -> tell("shot duel")).until(p -> flag).check(p -> {
            LOG.info("SMOKE blows: {}", Bout.of(p).plot());
            return flag;
        }).photo();
        step("mine wins").ticks(900).each(p -> {
            Bout b = Bout.of(p);
            if (b != null && beatsOf(p) > 20) {
                b.wound(1, 0.02f);
                b.wound(0, 1);
            }
        }, () -> {
        }).until(p -> Bout.of(p) == null).check(p -> {
            LOG.info("SMOKE duel over: {} {}", ShadowLogic.said, did(p, Path.BOUT_WIN));
            return Bout.of(p) == null && did(p, Path.BOUT_WIN) && !did(other(p), Path.BOUT_WIN) && did(other(p), Path.BOUT);
        }).photo();
    }

    void yokeFilms() {
        doors();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fm-heart", 200, new double[]{-4.2, 2, 6.2, 0.3, 0.9, 2.6, -2.9, 1.6, 5.9, 0.5, 1, 3.2, 58}, 13600, p -> {
            ready(p, 0, 0, 2, 6.4);
            load = Burden.begin(p, other(p), new Vec3d(FX, GROUND, FZ + 3.6));
            load.still();
            tell("look 160 10");
        }, () -> hold(now() > 60 && !Bearer.carrying() ? "w" : "")).at(104, () -> tell("hold w")).at(116, () -> tell("hold"));
        film("fm-carry", 330, new double[]{8.2, 4.2, 1.2, -0.4, 0.8, 4.2, 7, 3.6, 2.4, -0.4, 0.8, 4.6, 64}, 14500, p -> {
            glim(p, 9);
            ready(p, 0, 0, 0.6, 8);
            load = Burden.begin(p, other(p), new Vec3d(FX, GROUND, FZ + 0.4));
            load.still();
            for (ServerPlayerEntity q : java.util.List.of(p, other(p))) q.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            other(p).setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
            tell("stare", "look 180 0");
        }, () -> {
            look(new Vec3d(FX + 0.6, GROUND + 1, FZ + 8));
            remote(p -> {
                ache(p);
                int t = beatsOf(p);
                load.weaken(Math.max(55, 100 - 0.13f * t));
                if (t == 34 || t == 35) for (int i = 0; i < 3 && near(p) < 3; i++) shade(p, -1.8 + 1.8 * i, 3.4);
                if (t > 210 && t % 15 == 0) for (RiftShade s : p.getServerWorld().getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(3.4), net.minecraft.entity.LivingEntity::isAlive)) {
                    p.swingHand(Hand.MAIN_HAND, true);
                    s.timeUntilRegen = 0;
                    s.damage(p.getDamageSources().playerAttack(p), 14);
                    break;
                }
            });
        }).at(74, () -> click(0)).at(128, () -> click(1)).at(150, () -> remote(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
            p.requestTeleport(FX, GROUND, FZ + 2);
        })).at(262, () -> tell("act " + ua.shadowself.Net.BURDEN_PUSH));
        film("fm-roots", 260, new double[]{5.6, 3, -1.4, 0, 1.2, 3, 4.8, 2.4, -0.2, 0, 1.7, 3, 62}, 18000, p -> {
            glim(p, 8);
            ready(p, 0, 1.6, -2.4, 4.4);
            load = Burden.begin(p, other(p), new Vec3d(FX, GROUND, FZ + 1.6));
            load.order(Burden.BED);
            load.still();
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            other(p).setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
            tell("look -90 0");
        }, () -> {
            eye(load.heart(), 0.3);
            remote(p -> {
                ache(p);
                load.weaken(Math.max(60, 100 - 0.12f * beatsOf(p)));
                if (beatsOf(p) > 20 && beatsOf(p) < 24 && load.heart().state() == FallenHeart.BEDDED) load.hurry(150);
                if (beatsOf(p) % 40 == 30 && beatsOf(p) < 130) shade(p, -6, 4.4);
            });
            if (now() % 11 == 0) tell("click 0");
        }).at(8, () -> remote(p -> p.requestTeleport(FX - 0.7, GROUND, FZ + 0.5)));
        film("fm-duel", 330, new double[]{9, 4.8, 0.4, 0, 0.5, 5, 10, 4.4, 5, 0, 0.5, 5, 62}, 10300, p -> {
            ready(p, 0, -5.6, 0, 15.6);
            Bout.leave(p);
            Beast.beaten(p, 3);
            Beast.beaten(other(p), 3);
            Bout.begin(p, other(p));
            Bout.of(p).team(0, Fighter.TRACKER, Fighter.HOLLOW);
            Bout.of(p).team(1, Fighter.FIRST);
            tell("look 180 0");
        }, () -> {
            if (mc.currentScreen != null) mc.setScreen(null);
            look(new Vec3d(FX, GROUND + 1, FZ + 5));
            remote(p -> {
                Bout b = Bout.of(p);
                if (b == null) return;
                if (beatsOf(p) % 60 == 0) {
                    b.fill(0, 10, 100);
                    b.fill(1, 10, 100);
                }
                if (beatsOf(p) % 60 == 30) Bout.order(p, beatsOf(p) % 120 == 30 ? Bout.CROWN : Bout.STRIKE);
                if (beatsOf(p) % 60 == 52) Bout.order(other(p), beatsOf(p) % 120 == 52 ? Bout.GUARD : Bout.CROWN);
            });
        });
        step("he goes home").ticks(60).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private void ready(ServerPlayerEntity p, double x, double z, double ox, double oz) {
        brace(p);
        Burden b = Burden.of(p);
        if (b != null) b.weaken(0);
        for (ServerPlayerEntity q : java.util.List.of(p, other(p))) q.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
        go(p, FX + x, GROUND, FZ + z, 0, 0);
        other(p).teleport(p.getServerWorld(), FX + ox, GROUND, FZ + oz, 180, 0);
        tell("hold");
    }

    private int near(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(30), s -> s.isAlive()).size();
    }

    private void shade(ServerPlayerEntity p, double x, double z) {
        RiftShade s = RiftShade.create(p.getServerWorld(), RiftShade.Kind.STALKER, 30, new Vec3d(FX + x, GROUND, FZ + z));
        p.getServerWorld().spawnEntity(s);
    }
}
