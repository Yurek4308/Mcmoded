package ua.shadowself.smoke;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.Beast;
import ua.shadowself.Bonfire;
import ua.shadowself.Changeling;
import ua.shadowself.Commune;
import ua.shadowself.Duet;
import ua.shadowself.HallLand;
import ua.shadowself.HomeShade;
import ua.shadowself.Impostor;
import ua.shadowself.Keeper;
import ua.shadowself.LairLand;
import ua.shadowself.ModItems;
import ua.shadowself.Nerve;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.Plea;
import ua.shadowself.ShadowData;
import ua.shadowself.Skill;
import ua.shadowself.Stalker;
import ua.shadowself.Swing;
import ua.shadowself.Words;
import ua.shadowself.client.Bestiary;
import ua.shadowself.client.Quality;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.Tells;
import ua.shadowself.client.Together;

import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Перевірки на двох: другий гравець - справжня окрема гра, {@link Second}. */
public class Company extends Kith {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    static final int ENTER = GLFW.GLFW_KEY_ENTER, BACK = GLFW.GLFW_KEY_BACKSPACE;
    private final List<HuskEntity> crowd = new ArrayList<>();
    private volatile float felt;
    private volatile int since;
    private volatile boolean told;
    private volatile UUID guest;
    private volatile Vec3d from = Vec3d.ZERO;

    /** Сказати другій грі, що робити. */
    static void tell(String... lines) {
        try {
            Files.write(Second.HERE.resolve("say"), List.of(lines), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Другий гравець на сервері, або null. */
    static ServerPlayerEntity other(ServerPlayerEntity p) {
        for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList()) if (o != p) return o;
        return null;
    }

    /** Відчинити двері й дочекатися другого. */
    void doors() {
        step("the doors are open").ticks(20 * 240).server(p -> {
            p.getServer().setOnlineMode(false);
            boolean open = p.getServer().openToLan(GameMode.SURVIVAL, true, Second.PORT);
            LOG.info("SMOKE open to LAN: {}", open);
            try {
                Files.createDirectories(Second.HERE);
                Files.writeString(Second.HERE.resolve("say"), "");
                Files.writeString(Second.HERE.resolve("open"), "yes");
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }).until(p -> other(p) != null && other(p).age > 60).check(p -> {
            LOG.info("SMOKE second player: {}", other(p));
            return other(p) != null;
        });
    }

    private static void strong(ServerPlayerEntity p, int level) {
        ShadowData d = data(p);
        d.level = level;
        d.tamed = level > 25;
        d.weapon = -1;
        d.flags = 0;
        d.energy = d.maxEnergy();
        java.util.Arrays.fill(d.readyAt, 0);
        d.riftDay = p.getServer().getOverworld().getTimeOfDay() / 24000;
        p.setHealth(p.getMaxHealth());
        p.clearStatusEffects();
        p.extinguish();
        if (p.hasVehicle()) p.stopRiding();
        p.changeGameMode(GameMode.SURVIVAL);
        p.getAbilities().flying = false;
        p.sendAbilitiesUpdate();
    }

    private static void wipe(ServerPlayerEntity p, double r) {
        for (var e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(r), e -> e instanceof MobEntity || e instanceof net.minecraft.entity.ItemEntity)) e.discard();
    }

    /** Обоє на полі: перший дивиться на другого, між ними far блоків. */
    private Step pair(String name, double far, java.util.function.Consumer<ServerPlayerEntity> more) {
        return step(name).ticks(24).server(p -> {
            ServerPlayerEntity o = other(p);
            p.getServer().getTickManager().setTickRate(20);
            wipe(p, 70);
            crowd.clear();
            strong(p, 50);
            strong(o, 50);
            go(p, FX, GROUND, FZ, 0, 4);
            o.teleport(p.getServerWorld(), FX, GROUND, FZ + far, 180, 4);
            p.getServerWorld().setTimeOfDay(6000);
            Duet.fresh();
            more.accept(p);
            tell("stare", "look 180 4");
        }).client(() -> {
            own();
            hold();
            aim = null;
        });
    }

    private void crowd(ServerPlayerEntity p, double z, int n, double r) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            crowd.add(husk(p, FX + Math.cos(a) * r, z + Math.sin(a) * r));
        }
    }

    private float hurt() {
        float all = 0;
        for (HuskEntity h : crowd) all += h.getMaxHealth() - h.getHealth();
        return all;
    }

    void duo() {
        doors();
        step("face to face").ticks(60).server(p -> {
            go(p, FX, GROUND, FZ, 0, 0);
            go(other(p), FX, GROUND, FZ + 4, 180, 0);
            guest = other(p).getUuid();
            tell("look 180 0", "view 0");
        }).check(p -> p.distanceTo(other(p)) < 6 && other(p).isAlive()).photo();
        strikes();
        commune();
        fakes();
        keeper();
        rest();
        step("he goes").ticks(60).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    // ---- Вороги проти двох ----

    private volatile float his, hisLast;

    /** Обоє міцні, і рахуємо біль кожного. */
    private void brace(ServerPlayerEntity p) {
        sturdy(p);
        ServerPlayerEntity o = other(p);
        o.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(200);
        o.setHealth(200);
        his = 0;
        hisLast = 200;
    }

    private void ache(ServerPlayerEntity p) {
        bleed(p);
        ServerPlayerEntity o = other(p);
        if (o.getHealth() < hisLast) his += hisLast - o.getHealth();
        if (o.getHealth() < 60) o.setHealth(200);
        hisLast = o.getHealth();
        said.add(ua.shadowself.ShadowLogic.said);
    }

    private final java.util.Set<String> said = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Step fight(String name, int ticks, java.util.function.Consumer<ServerPlayerEntity> begin) {
        return step(name).ticks(ticks).server(p -> {
            brace(p);
            said.clear();
            begin.accept(p);
        }).each(this::ache, this::eyes);
    }

    private <T extends LivingEntity> T strong(T e) {
        e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(600);
        e.setHealth(600);
        foe = e;
        return e;
    }

    private void bandLord() {
        pair("the lord and two", 6, p -> p.getServerWorld().setTimeOfDay(18000));
        step("he comes for one").ticks(80).server(ua.shadowself.Rifts::summon).check(p -> data(p).lord != null && data(p).dueling());
        fight("one chain for two", 90, p -> {
            foe = data(p).lord;
            foe.refreshPositionAndAngles(FX + 9, GROUND, FZ + 3, 90, 0);
            data(p).lord.wish("BOND");
        }).until(p -> said.contains("lord_bond")).check(p -> said.contains("lord_bond")).photo();
        fight("walk apart", 46, p -> other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 13, 180, 0)).check(p -> {
            LOG.info("SMOKE bond: hurt {} and {}, now {} apart, ties {}", lost, his, p.distanceTo(other(p)), ua.shadowself.client.Beads.ties());
            return lost > 0 && his > 0 && p.distanceTo(other(p)) < 12.5;
        }).clientCheck(() -> ua.shadowself.client.Beads.ties() == 1).photo();
        step("a moment").ticks(8).server(p -> {
            go(p, FX, GROUND, FZ + 5, 0, 0);
            other(p).teleport(p.getServerWorld(), FX + 1, GROUND, FZ + 5.6, 180, 0);
        });
        fight("stand together", 130, p -> other(p).teleport(p.getServerWorld(), p.getX() + 1, GROUND, p.getZ() + 0.6, 180, 0)).each(p -> {
            ache(p);
            if (beatsOf(p) % 20 == 19 && p.distanceTo(other(p)) > 2.4) other(p).teleport(p.getServerWorld(), p.getX() + 1, GROUND, p.getZ() + 0.6, 180, 0); // удари розкидають, а вони сходяться знову
        }, this::eyes).until(p -> said.contains("lord_bond_broken")).check(p -> said.contains("lord_bond_broken") && ((ua.shadowself.RiftLord) foe).gasps()).photo();
        fight("he strikes both", 150, p -> {
            go(p, FX - 1, GROUND, FZ, 0, 0);
            other(p).teleport(p.getServerWorld(), FX + 1, GROUND, FZ, 0, 0);
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 6, 180, 0);
            foe.setHealth(foe.getMaxHealth());
            data(p).lord.wish("SWEEP");
        }).until(p -> lost > 0 && his > 0).check(p -> {
            LOG.info("SMOKE both: {} and {}", lost, his);
            return lost > 0 && his > 0;
        }).photo();
        step("he goes on without me").ticks(60).server(p -> {
            p.changeGameMode(GameMode.SPECTATOR);
        }).check(p -> data(p).lord != null && data(p).lord.isAlive() && data(p).lord.getTarget() == other(p) || data(p).lord != null && !data(p).lord.isRemoved());
        step("the lord is gone").ticks(10).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            wipe(p, 90);
        });
    }

    void band() {
        doors();
        bandLord();
        pair("the rebel and two", 5, p -> {
        });
        fight("a friend's face", 120, p -> {
            ua.shadowself.RebelShadow r = ua.shadowself.RebelShadow.rise(p, new Vec3d(FX + 5, GROUND, FZ + 2), false);
            foe = r;
            r.wish("FACES");
        }).until(p -> said.contains("rebel_faces")).check(p -> {
            List<ua.shadowself.RebelShadow> all = p.getServerWorld().getEntitiesByClass(ua.shadowself.RebelShadow.class, p.getBoundingBox().expand(40), ua.shadowself.RebelShadow::isClone);
            LOG.info("SMOKE faces: {}", all.stream().map(ua.shadowself.RebelShadow::face).toList());
            return all.size() == 2 && all.stream().allMatch(ua.shadowself.RebelShadow::mimic) && all.stream().map(ua.shadowself.RebelShadow::face).distinct().count() == 2;
        });
        step("they come").ticks(16).each(this::ache, () -> {
        }).check(p -> true).photo();
        step("the mask falls").ticks(12).server(p -> {
            for (var c : p.getServerWorld().getEntitiesByClass(ua.shadowself.RebelShadow.class, p.getBoundingBox().expand(40), ua.shadowself.RebelShadow::isClone)) c.damage(p.getDamageSources().playerAttack(p), 1);
        }).each(this::ache, () -> {
        }).check(p -> p.getServerWorld().getEntitiesByClass(ua.shadowself.RebelShadow.class, p.getBoundingBox().expand(40), ua.shadowself.RebelShadow::mimic).isEmpty()).photo();
        pair("the armor and two", 8, p -> p.getServerWorld().setTimeOfDay(18000));
        fight("one fights the armor, one the shadow", 360, p -> {
            for (int[] b : new int[][]{{-3, 2}, {3, 6}}) p.getServerWorld().setBlockState(new BlockPos((int) FX + b[0], GROUND, (int) FZ + b[1]), Blocks.LANTERN.getDefaultState());
            ua.shadowself.Hollow h = strong(ua.shadowself.Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 3), 180, 1, 40));
            h.rouse(p);
        }).each(p -> {
            ache(p);
            ua.shadowself.Hollow h = (ua.shadowself.Hollow) foe;
            if (beatsOf(p) >= 40 && spins == 0) {
                spins = 1;
                h.wish(ua.shadowself.Hollow.Trick.SHADE);
            }
            flag |= h.loose() && h.hunted() != null && h.getTarget() != h.hunted() && h.feet().distanceTo(h.hunted().getPos()) < 1.5;
        }, this::eyes).until(p -> flag && his > 0 && lost > 0).check(p -> {
            LOG.info("SMOKE split: shadow reached him {}, hurt {} and {}, said {}", flag, lost, his, said);
            return flag && said.contains("hollow_split");
        }).photo();
        pair("the blind one and two", 7, p -> {
            ua.shadowself.Sightless.mute = true;
            ua.shadowself.Sightless s = strong(ua.shadowself.Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.6), 180, 40));
            s.wake();
        });
        fight("he holds me", 90, p -> ((ua.shadowself.Sightless) foe).wish(ua.shadowself.Sightless.Trick.GRAB, p.getPos())).until(p -> p.getVehicle() == foe).check(p -> p.getVehicle() == foe).photo();
        fight("a friend takes a step", 90, p -> tell("hold a")).at(9, () -> tell("hold")).until(p -> said.contains("blind_flung_at")).check(p -> {
            LOG.info("SMOKE flung: hurt {} and {}, said {}, {} apart", lost, his, said, p.distanceTo(other(p)));
            return said.contains("blind_flung") && p.getVehicle() == null && lost > 0;
        }).photo();
        pair("the light and two", 9, p -> {
            tell("hold");
            strong(ua.shadowself.FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 1), 180, 40));
        });
        fight("two lights", 120, p -> {
        }).until(p -> said.contains("lure_twins")).check(p -> {
            int n = p.getServerWorld().getEntitiesByClass(ua.shadowself.FalseLight.class, p.getBoundingBox().expand(40), LivingEntity::isAlive).size();
            LOG.info("SMOKE lights: {}", n);
            return n == 2;
        }).photo();
        step("one goes out with the other").ticks(12).server(p -> foe.discard()).check(p -> p.getServerWorld().getEntitiesByClass(ua.shadowself.FalseLight.class, p.getBoundingBox().expand(40), LivingEntity::isAlive).isEmpty());
        pair("the changeling and two", 6, p -> foe = Changeling.create(p.getServerWorld(), new Vec3d(FX + 3, GROUND, FZ + 3), 180, 0, 40));
        step("he breaks").ticks(40).server(p -> ((Changeling) foe).reveal());
        fight("too many cows", 60, p -> foe.setHealth(foe.getMaxHealth() * 0.4f)).check(p -> ((Changeling) foe).husks().size() == 4 && ((Changeling) foe).stage() == Changeling.HIDES).photo();
        pair("moths and two", 9, p -> {
            p.getServerWorld().setTimeOfDay(18000);
            foe = ua.shadowself.Swarm.create(p.getServerWorld(), new Vec3d(FX + 5, GROUND + 3, FZ + 4), 40);
        });
        fight("each in turn", 260, p -> ((ua.shadowself.Swarm) foe).rush(4)).until(p -> lost > 0 && his > 0).check(p -> {
            LOG.info("SMOKE moths: hurt {} and {}", lost, his);
            return lost > 0 && his > 0;
        });
        pair("the warden and two", 6, p -> {
        });
        fight("one into the other", 200, p -> {
            ua.shadowself.RiftShade s = strong(ua.shadowself.RiftShade.create(p.getServerWorld(), ua.shadowself.RiftShade.Kind.GUARDIAN, 40, new Vec3d(FX + 1, GROUND, FZ - 6)));
            p.getServerWorld().spawnEntity(s);
            s.wish("GRASP");
        }).until(p -> said.contains("blind_flung_at")).check(p -> {
            LOG.info("SMOKE warden: hurt {} and {}, said {}", lost, his, said);
            return said.contains("blind_flung");
        }).photo();
        pair("the follower and two", 7, p -> {
            p.getServerWorld().setTimeOfDay(18000);
            Nerve.set(p, 100);
            Stalker.forget(p);
            Stalker.begin(p);
        });
        fight("he takes one", 300, p -> {
            it = Stalker.loose(p, BlockPos.ofFloored(FX, GROUND, FZ - 9), 6);
            foe = it;
        }).until(p -> said.contains("stalker_takes") || said.contains("stalker_taken")).check(p -> said.contains("stalker_takes") || said.contains("stalker_taken"));
        step("he drags me").ticks(34).server(p -> from = p.getPos()).each(this::ache, () -> {
        }).check(p -> {
            LOG.info("SMOKE dragged: {} blocks, {} from him", p.getPos().distanceTo(from), p.distanceTo(it));
            return p.distanceTo(it) < 3 && p.getPos().distanceTo(from) > 1.5;
        }).photo();
        step("a friend hits him").ticks(12).server(p -> it.damage(p.getDamageSources().playerAttack(other(p)), 4)).each(this::ache, () -> {
        }).check(p -> said.contains("stalker_saves") || said.contains("stalker_saved"));
        step("he goes").ticks(60).server(p -> {
            Stalker.forget(p);
            wipe(p, 90);
            tell("quit");
        }).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    // ---- Один бачить, інший б'є; облога на двох ----

    private ua.shadowself.Veiled veil() {
        return (ua.shadowself.Veiled) foe;
    }

    /** Хай бачить саме цей. */
    private void seer(ServerPlayerEntity p, ServerPlayerEntity who) {
        for (int i = 0; i < 40 && !who.getUuid().equals(veil().seer()); i++) veil().swap(p.getServerWorld(), List.of(p, other(p)));
    }

    void pairs() {
        doors();
        veiled();
        besieged();
        step("he goes").ticks(60).server(p -> {
            ua.shadowself.Siege.stop();
            wipe(p, 90);
            tell("quit");
        }).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private void veiled() {
        pair("someone is here", 7, p -> {
            p.getServerWorld().setTimeOfDay(18000);
            glim(p, 9);
        });
        step("one of us sees him").ticks(30).server(p -> {
            brace(p);
            foe = ua.shadowself.Veiled.create(p.getServerWorld(), new Vec3d(FX + 3.4, GROUND, FZ + 3.4), 40);
            veil().still(4000);
        }).check(p -> {
            LOG.info("SMOKE veiled: {}", veil().plot());
            return veil().seer() != null;
        });
        step("it is me").ticks(24).server(p -> {
            seer(p, p);
            tell("stare", "look -120 6");
        }).each(p -> veil().still(4000), () -> eye(foe, 1)).check(p -> p.getUuid().equals(veil().seer())).clientCheck(() -> {
            LOG.info("SMOKE veiled on my screen: {}", ua.shadowself.client.Kindred.veiled);
            return ua.shadowself.client.Kindred.veiled > 0;
        }).photo().at(20, () -> tell("shot unseen"));
        step("my sword goes through").ticks(6).server(p -> {
            foe.timeUntilRegen = 0;
            wound = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 20);
        }).check(p -> foe.getHealth() == wound && ua.shadowself.ShadowLogic.said.equals("veiled_through"));
        step("his does not").ticks(6).server(p -> {
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(other(p)), 20);
        }).check(p -> foe.getHealth() < wound);
        step("my shadow points at him").ticks(200).server(p -> data(p).path &= ~(1L << ua.shadowself.Path.VEILED_SHOW.ordinal())).each(p -> {
            ache(p);
            veil().still(400);
            flag |= veil().held() > 0.3f;
        }, () -> eye(foe, 0.05)).until(p -> veil().caught() > 0).check(p -> {
            LOG.info("SMOKE pinned: {} said {}", veil().plot(), said);
            return veil().caught() > 0 && did(p, ua.shadowself.Path.VEILED_SHOW);
        }).clientCheck(() -> {
            LOG.info("SMOKE fingers: {}", ua.shadowself.client.Treads.fingers);
            return ua.shadowself.client.Treads.fingers > 0;
        }).photo();
        step("now everyone sees him").ticks(20).server(p -> {
            foe.timeUntilRegen = 0;
            wound = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 10);
        }).at(4, () -> tell("shot caught")).check(p -> foe.getHealth() < wound).photo();
        for (int t : new int[]{ua.shadowself.Veiled.SWEEP, ua.shadowself.Veiled.CHOP, ua.shadowself.Veiled.THRUST}) {
            pair("his blade " + t, 5, p -> {
                p.getServerWorld().setTimeOfDay(18000);
                foe = ua.shadowself.Veiled.create(p.getServerWorld(), new Vec3d(FX + 2.2, GROUND, FZ + 2.5), 40);
                veil().still(4000);
            });
            step("blow " + t).ticks(120).server(p -> {
                brace(p);
                veil().wish(t);
            }).each(this::ache, () -> eye(foe, 1)).until(p -> lost > 0 || his > 0).check(p -> {
                LOG.info("SMOKE veiled {}: hurt {} and {}", t, lost, his);
                return lost > 0 || his > 0;
            }).photo();
        }
        step("then the other one sees").ticks(20).server(p -> {
            seer(p, p);
            veil().still(4000);
            foe.setHealth(foe.getMaxHealth() * 0.6f);
        }).check(p -> {
            LOG.info("SMOKE swapped: {}", veil().plot());
            return veil().phase() == 1 && other(p).getUuid().equals(veil().seer());
        });
        step("two halves").ticks(30).server(p -> {
            for (int i = 0; i < 20 && foe.isAlive(); i++) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 400);
            }
        }).check(p -> did(p, ua.shadowself.Path.VEILED) && did(other(p), ua.shadowself.Path.VEILED) && holds(p, ua.shadowself.Veiled.HALF) && holds(other(p), ua.shadowself.Veiled.HALF)).photo();
        step("where is my friend").ticks(40).server(p -> {
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(ua.shadowself.Veiled.HALF)) {
                p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, p.getInventory().getStack(i).copy());
                break;
            }
            other(p).teleport(p.getServerWorld(), FX - 9, GROUND, FZ + 9, 180, 0);
        }).client(() -> {
            mc.player.setYaw(30);
            mc.player.setPitch(40);
        }).clientCheck(() -> {
            LOG.info("SMOKE half: {}", ua.shadowself.client.Treads.fingers);
            return ua.shadowself.client.Treads.fingers > 0;
        }).photo();
    }

    private void besieged() {
        pair("a village for two", 5, p -> {
            p.getServerWorld().setTimeOfDay(13500);
            for (ServerPlayerEntity q : List.of(p, other(p))) data(q).path &= ~(1L << ua.shadowself.Path.SIEGE_CLEAN.ordinal() | 1L << ua.shadowself.Path.SIEGE.ordinal());
            folk(p);
        });
        step("two sides").ticks(20).server(p -> {
            brace(p);
            use(p, ua.shadowself.Siege.HORN);
        }).check(p -> ua.shadowself.Siege.now() != null && ua.shadowself.Siege.now().sides().size() == 2).photo();
        step("each takes his own").ticks(70).server(p -> {
            Vec3d a = ua.shadowself.Siege.now().sides().get(0).at(), b = ua.shadowself.Siege.now().sides().get(1).at();
            p.teleport(p.getServerWorld(), a.x + 1.5, a.y, a.z, 90, 0);
            other(p).teleport(p.getServerWorld(), b.x + 1.5, b.y, b.z, 90, 0);
        }).check(p -> {
            LOG.info("SMOKE two sides: {}", ua.shadowself.Siege.now().plot());
            return p.getUuid().equals(ua.shadowself.Siege.now().sides().get(0).owner()) && other(p).getUuid().equals(ua.shadowself.Siege.now().sides().get(1).owner());
        }).photo();
        step("nobody waits").ticks(500).each(this::ache, () -> {
        }).until(p -> ua.shadowself.Siege.now().stage() == ua.shadowself.Siege.WAVE && lost > 0 && his > 0).check(p -> {
            LOG.info("SMOKE first wave for two: {} hurt {} and {}", ua.shadowself.Siege.now().plot(), lost, his);
            return ua.shadowself.Siege.now().wave() == 1 && lost + his > 0;
        }).photo();
        step("three waves").ticks(1200).each(p -> {
            ache(p);
            ua.shadowself.Siege s = ua.shadowself.Siege.now();
            if (beatsOf(p) % 20 == 0 && s != null && s.stage() != ua.shadowself.Siege.LORD) {
                s.skip();
                s.clean();
            }
        }, () -> {
        }).until(p -> ua.shadowself.Siege.now() != null && ua.shadowself.Siege.now().stage() == ua.shadowself.Siege.LORD).check(p -> ua.shadowself.Siege.now().stage() == ua.shadowself.Siege.LORD);
        step("he comes down").ticks(300).server(this::brace).each(p -> {
            ache(p);
            foe = ua.shadowself.Siege.now().lord();
            if (beatsOf(p) == 1) p.teleport(p.getServerWorld(), foe.getX() + 5, GROUND, foe.getZ(), 90, 0);
        }, () -> eye(foe, 2)).until(p -> lost + his > 0 && beatsOf(p) > 80).check(p -> lost + his > 0).photo();
        step("the lord yields to two").ticks(60).server(p -> {
            foe = ua.shadowself.Siege.now().lord();
            for (int i = 0; i < 60 && !foe.isRemoved(); i++) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(i % 2 == 0 ? p : other(p)), 60);
            }
        }).check(p -> {
            LOG.info("SMOKE two won: {} {} said {}", ua.shadowself.Siege.now(), did(p, ua.shadowself.Path.SIEGE), ua.shadowself.ShadowLogic.said);
            return ua.shadowself.Siege.now() == null && did(p, ua.shadowself.Path.SIEGE) && did(other(p), ua.shadowself.Path.SIEGE);
        }).photo();
    }

    void pairFilms() {
        doors();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fk-veil", 330, new double[]{-5.4, 3.3, -2.4, 1.2, 0.9, 3, -4.4, 2.6, -1.6, 1.4, 0.9, 3, 58}, 18000, p -> {
            rooted(p);
            wipe(p, 60);
            glim(p, 8);
            go(p, FX, GROUND, FZ, 0, 0);
            other(p).teleport(p.getServerWorld(), FX + 3.4, GROUND, FZ + 6.6, 180, 0);
            other(p).setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
            tell("stare", "look 120 6");
            foe = ua.shadowself.Veiled.create(p.getServerWorld(), new Vec3d(FX + 2.6, GROUND, FZ + 3.2), 40);
            veil().still(90);
        }, () -> {
            gaze(foe, now() > 120 ? 0.05 : 1.2, now() > 120 ? 0.4f : 0.16f);
            remote(p -> {
                ache(p);
                if (beatsOf(p) < 24) seer(p, p);
                if (beatsOf(p) > 60 && veil().caught() > 0 && !flag) { // спійманий: друг підбігає й б'є
                    flag = true;
                    Vec3d at = foe.getPos().add(1.5, 0, 1.4);
                    float yaw = (float) Math.toDegrees(Math.atan2(1.5, -1.4));
                    other(p).teleport(p.getServerWorld(), at.x, GROUND, at.z, yaw, 0);
                    tell("look " + yaw + " 0");
                }
            });
            if (flag && now() % 11 == 0) tell("click 0");
        }).at(26, () -> remote(p -> veil().wish(ua.shadowself.Veiled.SWEEP))).at(64, () -> remote(p -> veil().still(400)));
        film("fk-siege", 420, new double[]{9, 6, 9, 0, 1, 0, 9, 6, 9, 0, 1, 0, 66}, 13300, p -> {
            ua.shadowself.Siege.stop();
            rooted(p);
            wipe(p, 90);
            cottage(p.getServerWorld(), new BlockPos((int) FX + 6, GROUND, (int) FZ + 5));
            cottage(p.getServerWorld(), new BlockPos((int) FX + 1, GROUND, (int) FZ - 2));
            folk(p);
            use(p, ua.shadowself.Siege.HORN);
            for (ServerPlayerEntity q : List.of(p, other(p))) q.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
            Vec3d at = side().at(), in = new Vec3d(FX, GROUND, FZ).subtract(at).multiply(1, 0, 1).normalize(), aside = new Vec3d(-in.z, 0, in.x);
            float yaw = (float) Math.toDegrees(Math.atan2(in.x, -in.z));
            go(p, at.x + in.x + aside.x, at.y, at.z + in.z + aside.z, yaw, 0);
            other(p).teleport(p.getServerWorld(), at.x + in.x - aside.x * 1.2, at.y, at.z + in.z - aside.z * 1.2, yaw, 0);
            tell("look " + yaw + " 0");
        }, () -> {
            if (ua.shadowself.Siege.now() == null) return;
            Vec3d at = side().at(), in = new Vec3d(FX, GROUND, FZ).subtract(at).multiply(1, 0, 1).normalize(), aside = new Vec3d(-in.z, 0, in.x);
            double k = Math.min(1, now() / 420.0);
            Vec3d eye = at.subtract(in.multiply(6.6 - 1.4 * k)).add(aside.multiply(4.6 - 2.4 * k)).add(0, 2.6 + 1.4 * k, 0), look = at.add(in.multiply(2)).add(0, 1.7, 0);
            dolly = new double[]{eye.x, eye.y, eye.z, look.x, look.y, look.z};
            remote(p -> {
                ache(p);
                if (beatsOf(p) % 26 == 3 && beatsOf(p) > 150) for (LivingEntity e : p.getServerWorld().getEntitiesByClass(ua.shadowself.RiftShade.class, p.getBoundingBox().expand(3.4), LivingEntity::isAlive)) {
                    p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
                    e.damage(p.getDamageSources().playerAttack(p), 14);
                    break;
                }
            });
        }).at(96, () -> remote(p -> ua.shadowself.Siege.now().skip()));
        step("he goes").ticks(60).server(p -> {
            ua.shadowself.Siege.stop();
            tell("quit");
        }).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private ua.shadowself.Siege.Side side() {
        return ua.shadowself.Siege.now().sides().get(0);
    }

    private void rooted(ServerPlayerEntity p) {
        brace(p);
        for (ServerPlayerEntity q : List.of(p, other(p))) q.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
    }

    void bandFilms() {
        doors();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(0.8)).check(p -> true);
        film("fw-bond", 270, new double[]{9.4, 4.2, 0.6, -1, 0.8, 3, 8.2, 3.6, 1.2, -1, 0.9, 3, 62}, 18000, p -> {
            rooted(p);
            ServerPlayerEntity o = other(p);
            go(p, FX, GROUND, FZ, 0, 0);
            o.teleport(p.getServerWorld(), FX - 1, GROUND, FZ + 5, 180, 0);
            tell("look 180 0");
            ua.shadowself.Rifts.summon(p);
        }, () -> hold(now() > 205 && now() < 217 ? "w" : now() > 120 && now() < 150 ? "s" : "")).at(74, () -> remote(p -> {
            if (data(p).lord == null) return;
            data(p).lord.refreshPositionAndAngles(FX - 7.5, GROUND, FZ + 3, -90, 0);
            data(p).lord.wish("BOND");
        })).at(206, () -> tell("hold w")).at(216, () -> tell("hold"));
        film("fw-split", 220, new double[]{8.4, 4.4, 1.2, 0, 0.3, 4.2, 7.4, 3.8, 1.8, 0, 0.3, 4.4, 66}, 18000, p -> {
            rooted(p);
            wipe(p, 60);
            go(p, FX, GROUND, FZ, 0, 0);
            other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 9, 180, 0);
            for (int[] b : new int[][]{{-3, 3}, {-3, 8}}) p.getServerWorld().setBlockState(new BlockPos((int) FX + b[0], GROUND, (int) FZ + b[1]), Blocks.LANTERN.getDefaultState());
            ua.shadowself.Hollow h = strong(ua.shadowself.Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 3), 180, 1, 40));
            h.rouse(p);
        }, () -> {
        }).at(12, () -> remote(p -> ((ua.shadowself.Hollow) foe).wish(ua.shadowself.Hollow.Trick.SHADE)));
        film("fw-toss", 190, new double[]{7.6, 3.2, -1.6, 0, 1.2, 4, 6.8, 2.8, -0.6, 0, 1.1, 5, 64}, 18000, p -> {
            rooted(p);
            for (ServerPlayerEntity q : List.of(p, other(p))) q.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(0);
            wipe(p, 60);
            glim(p, 9);
            go(p, FX, GROUND, FZ, 0, 0);
            other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 10, 180, 0);
            tell("look 180 0");
            ua.shadowself.Sightless.mute = true;
            ua.shadowself.Sightless s = strong(ua.shadowself.Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.6), 180, 40));
            s.wake();
        }, this::hold).at(2, () -> remote(p -> ((ua.shadowself.Sightless) foe).wish(ua.shadowself.Sightless.Trick.GRAB, p.getPos()))).at(70, () -> tell("hold a")).at(76, () -> tell("hold"));
        film("fw-faces", 200, new double[]{7.2, 3, -1.2, 0, 1, 3, 6.2, 2.4, -0.4, 0, 1, 3, 62}, DUSK, p -> {
            rooted(p);
            wipe(p, 60);
            go(p, FX, GROUND, FZ, 0, 0);
            other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 6, 180, 0);
            tell("look 180 0");
            foe = ua.shadowself.RebelShadow.rise(p, new Vec3d(FX - 9, GROUND, FZ + 3), false);
        }, this::hold).at(1, () -> remote(p -> ((ua.shadowself.RebelShadow) foe).wish("FACES")));
        step("he goes").ticks(60).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    // ---- Спільний удар ----

    private void strikes() {
        pair("alone it is only a skill", 40, p -> {
        }).check(p -> true);
        step("too far to join").ticks(20).server(p -> {
            Duet.press(p, Skill.SLAM);
            Duet.press(other(p), Skill.SLAM);
        }).check(p -> Duet.lastKind == null);
        pair("the offer", 7, p -> {
        });
        step("he calls and I see it").ticks(8).server(p -> Duet.press(other(p), Skill.BIND)).clientCheck(Together::offered).photo();
        step("too late to answer").ticks(40).check(p -> {
            Duet.press(p, Skill.SLAM);
            return Duet.lastKind == null;
        });
        pair("real keys, real wires", 6, p -> crowd(p, FZ + 3, 4, 2));
        step("fear and fear").ticks(110).server(p -> {
            since = 0;
            told = false;
            tell("skill " + Skill.GUARD.ordinal());
        }).each(p -> {
            if (Duet.lastKind != null) since++;
            if (beatsOf(p) % 20 == 0) LOG.info("SMOKE fear: his last {} at {}, energy {}, offered {}, kind {}", data(other(p)).lastSkill, data(other(p)).lastSkillAt, data(other(p)).energy, Together.offered(), Duet.lastKind);
            if (Together.offered() && Duet.lastKind == null) use(p, Skill.GUARD); // побачив його заклик і відповів
        }, () -> told |= Together.shown() == Duet.Kind.GIANT).until(p -> since > 24).check(p -> Duet.lastKind == Duet.Kind.GIANT && did(p, Path.DUET) && did(other(p), Path.DUET)).clientCheck(() -> told).photo();
        strike(Duet.Kind.GIANT, Skill.FEAR, Skill.WHIRL, 5, 3, 32, 80);
        strike(Duet.Kind.CAROUSEL, Skill.BIND, Skill.SLAM, 4, 0, 20, 90);
        strike(Duet.Kind.FLAMES, Skill.BURST, Skill.WHIRL, 5, 2.5, 14, 30);
        strike(Duet.Kind.CROSS, Skill.DASH, Skill.WHIRL, 9, 4.5, 9, 30);
        strike(Duet.Kind.HAMMER, Skill.SLAM, Skill.STOMP, 9, 4.5, 14, 30);
        strike(Duet.Kind.STORM, Skill.GUST, Skill.WHIRL, 5, 6, 40, 90);
        strike(Duet.Kind.STRING, Skill.BIND, Skill.FEAR, 9, 4.5, 30, 80);
        strike(Duet.Kind.SUN, Skill.BURST, Skill.METEOR, 8, 4, 40, 50);
        step("all eight").ticks(4).check(p -> did(p, Path.DUET_ALL) && did(other(p), Path.DUET_ALL));
        pair("after a quarrel", 4, p -> {
            other(p).damage(p.getDamageSources().playerAttack(p), 1);
        });
        step("they do not strike together").ticks(10).server(p -> {
            Duet.press(p, Skill.SLAM);
            Duet.press(other(p), Skill.SLAM);
        }).check(p -> {
            LOG.info("SMOKE after a quarrel: {}", Duet.lastKind);
            return Duet.lastKind == null;
        });
    }

    /** Один удар: обоє натиснули, посеред удару знімок, а в кінці юрбі має бути зле. */
    private void strike(Duet.Kind kind, Skill a, Skill b, double far, double crowdAt, int half, int more) {
        String n = kind.id();
        pair("ready " + n, far, p -> crowd(p, FZ + crowdAt, 5, kind == Duet.Kind.CAROUSEL ? 4.3 : 1.7));
        step("strike " + n).ticks(half).server(p -> {
            from = other(p).getPos();
            Duet.press(p, a);
            Duet.press(other(p), b);
        }).client(() -> {
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            mc.player.setPitch(16);
        }).check(p -> {
            LOG.info("SMOKE duet {}: got {}, perfect {}, hurt {}, vehicle {}", n, Duet.lastKind, Duet.lastPerfect, hurt(), other(p).getVehicle());
            return Duet.lastKind == kind && Duet.lastPerfect && (kind != Duet.Kind.CAROUSEL || other(p).getVehicle() instanceof Swing);
        }).photo();
        step("after " + n).ticks(more).each(p -> {
            if (kind == Duet.Kind.FLAMES && beatsOf(p) == 4 && !crowd.isEmpty()) p.attack(crowd.get(0));
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE duet {}: hurt {}, second went {}, alive {}, vehicle {}", n, hurt(), from.distanceTo(other(p).getPos()), other(p).isAlive(), other(p).getVehicle());
            boolean moved = kind != Duet.Kind.CROSS && kind != Duet.Kind.CAROUSEL || from.distanceTo(other(p).getPos()) > 3;
            return hurt() > 30 && moved && other(p).isAlive() && p.isAlive() && !other(p).hasVehicle();
        }).photo();
    }

    // ---- Спільне Лігво ----

    private static void offer(ServerPlayerEntity p) {
        ItemStack s = new ItemStack(Commune.EMBER);
        s.useOnEntity(p, other(p), Hand.MAIN_HAND);
    }

    /** Згода, спуск до вогнища, прапор і всі п'ять поколінь. */
    private void settle() {
        step("asked once more").ticks(16).server(p -> {
            Plea.forget();
            offer(p);
        }).check(p -> Plea.pending(other(p)) == Plea.Kind.JOIN);
        step("he says yes").ticks(260).server(p -> tell("press " + ENTER)).each(p -> {
            if (beatsOf(p) % 50 == 49 && Commune.of(p) == null) tell("press " + ENTER);
        }, () -> {
        }).until(p -> Commune.of(p) != null).check(p -> Commune.same(p, other(p)) && Commune.of(p).members.size() == 2 && did(p, Path.COMMUNE) && did(other(p), Path.COMMUNE)).photo();
        step("down to the common fire").ticks(160).server(p -> {
            strong(p, 50);
            strong(other(p), 50);
            Abyss.descend(p);
            Abyss.descend(other(p));
        }).until(p -> Abyss.within(p) && Abyss.within(other(p)) && p.isOnGround()).check(p -> Abyss.within(p) && Abyss.within(other(p)));
        step("both at the fire").ticks(120).server(p -> {
            Commune.enter(p);
            Commune.enter(other(p));
        }).until(p -> Commune.home(p) && Commune.home(other(p))).check(p -> Commune.home(p) && Commune.home(other(p)) && did(p, Path.HALL));
        step("the land is drawn").ticks(900).until(p -> mc.currentScreen == null && beatsOf(p) > 60).check(p -> mc.currentScreen == null);
        seen("the young fire", 9.5, 2.6, 11.5, 0, 1.5, 0).check(p -> fire(p) != null && fire(p).stage() == 1);
        step("warm words").ticks(20).server(p -> Commune.of(p).name = "").check(p -> Commune.name(p, "Дві тіні") && Commune.of(other(p)).name.equals("Дві тіні"));
        step("a banner").ticks(20).server(p -> {
            ItemStack s = new ItemStack(Items.PURPLE_BANNER);
            var all = p.getServerWorld().getRegistryManager().get(net.minecraft.registry.RegistryKeys.BANNER_PATTERN);
            var layers = new net.minecraft.component.type.BannerPatternsComponent.Builder().add(all.getEntry(net.minecraft.block.entity.BannerPatterns.GRADIENT_UP).orElseThrow(), net.minecraft.util.DyeColor.BLACK)
                    .add(all.getEntry(net.minecraft.block.entity.BannerPatterns.RHOMBUS).orElseThrow(), net.minecraft.util.DyeColor.YELLOW).add(all.getEntry(net.minecraft.block.entity.BannerPatterns.SKULL).orElseThrow(), net.minecraft.util.DyeColor.BLACK);
            s.set(net.minecraft.component.DataComponentTypes.BANNER_PATTERNS, layers.build());
            p.setStackInHand(Hand.MAIN_HAND, s);
            p.interact(fire(p), Hand.MAIN_HAND);
        }).check(p -> !Commune.of(p).banner.isEmpty() && p.getMainHandStack().isEmpty() && did(p, Path.BANNER));
        seen("the banner", 5, 4.4, 4, 0, 8.6, -9).check(p -> true);
        for (int i = 2; i <= HallLand.STAGES; i++) {
            int stage = i;
            step("it grows to " + i).ticks(400).server(p -> Commune.heat(p, Commune.HEAT[stage - 1])).until(p -> Commune.of(p).stage == stage && beatsOf(p) > 30).check(p -> Commune.of(p).stage == stage);
            seen("the fire at " + i, 15 + 3 * i, 7 + 2 * i, 18 + 3 * i, 0, 2, -3).check(p -> fire(p) != null && fire(p).stage() == stage);
        }
    }

    private void commune() {
        pair("two and an ember", 3, p -> {
            p.getInventory().clear();
            p.getInventory().setStack(0, new ItemStack(Commune.EMBER));
        });
        step("he is asked").ticks(20).server(Company::offer).check(p -> Plea.pending(other(p)) == Plea.Kind.JOIN && Commune.of(p) == null && Commune.of(other(p)) == null);
        step("what he sees").ticks(14).server(p -> tell("shot asked")).check(p -> true);
        step("he says no").ticks(30).server(p -> tell("press " + BACK)).check(p -> Plea.pending(other(p)) == null && Commune.of(p) == null && Commune.of(other(p)) == null);
        step("no means no for a while").ticks(10).server(Company::offer).check(p -> Plea.pending(other(p)) == null);
        step("silence is no too").ticks(10).server(p -> {
            Plea.forget();
            offer(p);
        }).check(p -> Plea.pending(other(p)) == Plea.Kind.JOIN);
        step("he never answered").ticks(10).server(p -> Plea.forget()).check(p -> Plea.pending(other(p)) == null && Commune.of(p) == null);
        settle();
        step("they are done").ticks(4).check(p -> did(p, Path.COMMUNE_FULL) && did(other(p), Path.COMMUNE_FULL));
        step("it shares").ticks(140).check(p -> p.getInventory().count(ModItems.ESSENCE) + other(p).getInventory().count(ModItems.ESSENCE) > 0 || !p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, new Box(p.getBlockPos()).expand(60), e -> true).isEmpty());
        step("a seat by the fire").ticks(20).server(p -> {
            double[] s = HallLand.seat(2);
            int[] o = LairLand.origin(Commune.of(p).plot);
            BlockPos at = BlockPos.ofFloored(o[0] + 0.5 + s[0], HallLand.TOP + 1, o[1] + 0.5 + s[1]);
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), at.getX() + 0.5, HallLand.TOP + 2, at.getZ() + 0.5, 0, 0);
            p.getInventory().clear();
            p.interactionManager.interactBlock(p, p.getWorld(), ItemStack.EMPTY, Hand.MAIN_HAND, new net.minecraft.util.hit.BlockHitResult(Vec3d.ofCenter(at), net.minecraft.util.math.Direction.UP, at, false));
        }).check(p -> p.hasVehicle());
        step("off the seat").ticks(6).server(p -> p.stopRiding()).check(p -> !p.hasVehicle());
        step("death waits outside").ticks(20).server(p -> {
            strong(p, 50);
            other(p).requestTeleport(p.getX() + 2, p.getY(), p.getZ());
        });
        step("friends hold him").ticks(10).server(p -> p.damage(p.getDamageSources().generic(), 1000)).check(p -> {
            LOG.info("SMOKE saved: {} health, alive {}", p.getHealth(), p.isAlive());
            return p.isAlive() && p.getHealth() > 5 && Commune.home(p);
        }).photo();
        step("he leaves the game").ticks(60).server(p -> tell("leave 60")).until(p -> other(p) == null).check(p -> other(p) == null);
        step("his shadow sits here").ticks(30).check(p -> {
            LOG.info("SMOKE seated: {}", Commune.seated(Commune.of(p)));
            return Commune.seated(Commune.of(p)) == 1 && Keeper.of(p.getServer(), guest) == null;
        });
        seen("the seat is not empty", 1.5, 1.7, -1.5, 5.9, 1.2, 3.4).check(p -> true);
        step("he is back").ticks(20 * 60).until(p -> other(p) != null && other(p).age > 40).check(p -> other(p) != null && Commune.same(p, other(p)));
        step("both up").ticks(40).server(p -> {
            strong(p, 50);
            strong(other(p), 50);
            ServerWorld w = p.getServer().getOverworld();
            p.teleport(w, FX, GROUND, FZ, 0, 0);
            other(p).teleport(w, FX, GROUND, FZ + 90, 180, 0);
        }).check(p -> p.getWorld() == other(p).getWorld() && p.distanceTo(other(p)) > 80);
        step("come to me").ticks(20).server(p -> {
            Plea.forget();
            Commune.call(p);
        }).check(p -> Plea.pending(other(p)) == Plea.Kind.CALL && p.distanceTo(other(p)) > 80);
        step("he agrees to come").ticks(80).server(p -> tell("press " + ENTER)).until(p -> p.distanceTo(other(p)) < 5).check(p -> p.distanceTo(other(p)) < 5);
        step("he may leave any time").ticks(20).server(p -> tell("command commune leave yes")).check(p -> Commune.of(other(p)) == null && Commune.of(p) != null && Commune.of(p).members.size() == 1);
        step("a stranger on the island").ticks(30).server(p -> {
            int[] o = LairLand.origin(Commune.of(p).plot);
            ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
            other(p).teleport(w, o[0] + 5.5, HallLand.TOP + 1, o[1] + 0.5, 0, 0);
        }).check(p -> true);
        step("cannot break it").ticks(10).server(p -> {
            ServerPlayerEntity o = other(p);
            BlockPos b = o.getBlockPos().down();
            o.interactionManager.tryBreakBlock(b);
            felt = o.getWorld().getBlockState(b).isAir() ? 1 : 0;
        }).check(p -> felt == 0);
        step("back to the field").ticks(30).server(p -> other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 4, 180, 0)).check(p -> other(p).getWorld() == p.getWorld());
    }

    private static Bonfire fire(ServerPlayerEntity p) {
        List<Bonfire> all = p.getServerWorld().getEntitiesByClass(Bonfire.class, p.getBoundingBox().expand(90), e -> true);
        return all.isEmpty() ? null : all.get(0);
    }

    /** Знімок острова: звідки й куди дивитись, від вогню. */
    private Step seen(String name, double x, double y, double z, double tx, double ty, double tz) {
        return step(name).ticks(34).server(p -> {
            int[] o = LairLand.origin(Commune.of(p).plot);
            Vec3d a = new Vec3d(o[0] + 0.5 + x, HallLand.TOP + y, o[1] + 0.5 + z), b = new Vec3d(o[0] + 0.5 + tx, HallLand.TOP + 1 + ty, o[1] + 0.5 + tz), d = b.subtract(a);
            p.getAbilities().allowFlying = true;
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), a.x, a.y, a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y - 1.62 + 1, d.horizontalLength())));
        }).photo();
    }

    // ---- Хто з нас не справжній ----

    private void fakes() {
        pair("which of us", 4, p -> {
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            Plea.forget();
            p.getServerWorld().setTimeOfDay(3200);
        });
        step("asked to play").ticks(16).server(p -> Words.hear(p, "Хто з нас не справжній?")).check(p -> Plea.pending(other(p)) == Plea.Kind.GAME && Impostor.game() == null);
        step("he agrees to play").ticks(30).server(p -> tell("press " + ENTER)).until(p -> Impostor.game() != null).check(p -> Impostor.game() != null && Impostor.game().need() == 1);
        step("nobody is fake").ticks(20).server(p -> Impostor.begin(List.of(p, other(p)), null, Impostor.LASTS)).clientCheck(() -> Tells.plays() && !Tells.mine());
        step("a wrong word costs").ticks(16).server(p -> {
            float before = data(p).energy;
            Impostor.point(p, other(p));
            felt = data(p).energy / before;
            LOG.info("SMOKE wrong word: {} of {} left", data(p).energy, before);
        }).check(p -> felt < 0.3 && Impostor.game() != null);
        String[] what = {"wave", "flip", "stuck", "swell", "reach", "eyes"};
        step("he is the fake one").ticks(30).server(p -> {
            Impostor.begin(List.of(p, other(p)), other(p), Impostor.LASTS);
            Impostor.hurry(p.getServer(), 1 << 20, 0);
        }).client(() -> {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
            mc.player.setPitch(24);
        }).clientCheck(() -> Tells.plays() && !Tells.mine()).photo();
        for (int i = 0; i < Impostor.TELLS; i++) {
            int k = i;
            step("his shadow slips " + what[i]).ticks(26).server(p -> {
                if (k == Impostor.STUCK) tell("hold a");
                Impostor.show(List.of(p, other(p)), other(p), k);
            }).each(p -> {
            }, this::feet).clientCheck(() -> Tells.slips() == 1).photo();
            step("quiet after " + what[i]).ticks(46).server(p -> tell("hold")).clientCheck(() -> Tells.slips() == 0);
        }
        step("he is warned").ticks(30).server(p -> {
            other(p).teleport(p.getServerWorld(), FX, GROUND, FZ + 4, 180, 24);
            Impostor.hurry(p.getServer(), 60, 0);
            tell("look 180 24");
        });
        step("what he sees then").ticks(20).server(p -> tell("shot fake")).check(p -> true);
        step("it slips by itself").ticks(40).check(p -> Impostor.game() != null && Impostor.game().tells > 0);
        step("I name him").ticks(60).server(p -> {
            strong(p, 50);
            p.getInventory().clear();
            Impostor.point(p, other(p));
        }).check(p -> Impostor.game() == null && did(p, Path.EXPOSE) && !p.getServerWorld().getEntitiesByClass(Changeling.class, p.getBoundingBox().expand(30), Changeling::isAlive).isEmpty()).clientCheck(() -> !Tells.plays()).photo();
        step("and it is stronger for two").ticks(4).check(p -> {
            Changeling c = p.getServerWorld().getEntitiesByClass(Changeling.class, p.getBoundingBox().expand(30), Changeling::isAlive).get(0);
            LOG.info("SMOKE for two: {} of health", c.getMaxHealth());
            return c.getMaxHealth() > (28 + 53 * 1.7) * 1.5;
        });
        step("he fools me").ticks(60).server(p -> {
            wipe(p, 60);
            Impostor.begin(List.of(p, other(p)), other(p), Impostor.LASTS);
            Impostor.hurry(p.getServer(), 9000, 20);
        }).until(p -> Impostor.game() == null).check(p -> Impostor.game() == null && did(other(p), Path.OUTWIT) && !did(p, Path.OUTWIT));
    }

    // ---- Тінь лишається вдома ----

    private void keeper() {
        pair("before he goes", 4, p -> other(p).setSpawnPoint(null, null, 0, false, false));
        step("he leaves a word").ticks(30).server(p -> tell("chat тінь, передай: буду ввечері, не чекайте")).check(p -> true);
        step("he goes away").ticks(60).server(p -> tell("leave 1400")).until(p -> other(p) == null).check(p -> other(p) == null);
        step("his shadow stays").ticks(80).until(p -> shade(p) != null && beatsOf(p) > 50).check(p -> {
            Keeper.Watch w = Keeper.of(p.getServer(), guest);
            LOG.info("SMOKE keeper: {} word «{}» log {}", w, w == null ? "" : w.word, w == null ? "" : w.log);
            return shade(p) != null && w.word.equals("буду ввечері, не чекайте") && w.log.containsKey("came:" + p.getGameProfile().getName()) && shade(p).waves() > 0 && shade(p).sits();
        }).photo();
        step("a gift and an answer").ticks(20).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.CAKE));
            p.setSneaking(true);
            shade(p).interact(p, Hand.MAIN_HAND);
            p.setSneaking(false);
            Words.hear(p, "Передай: я заходив!");
        }).check(p -> Keeper.of(p.getServer(), guest).gifts.size() == 1 && Keeper.of(p.getServer(), guest).answers.size() == 1 && p.getMainHandStack().isEmpty());
        step("a zombie comes").ticks(260).server(p -> {
            p.changeGameMode(GameMode.CREATIVE);
            p.getServerWorld().setTimeOfDay(18000);
            var z = mob(p, EntityType.ZOMBIE, FX + 5, FZ + 8);
            z.setAiDisabled(false);
        }).until(p -> Keeper.of(p.getServer(), guest).drove > 0).check(p -> Keeper.of(p.getServer(), guest).drove == 1).photo();
        step("it sits down again").ticks(160).until(p -> shade(p) != null && shade(p).sits() && beatsOf(p) > 30).check(p -> shade(p).sits() && shade(p).getPos().distanceTo(Keeper.of(p.getServer(), guest).pos) < 1.3).photo();
        step("he comes home").ticks(20 * 100).until(p -> other(p) != null && other(p).age > 110).check(p -> {
            ServerPlayerEntity o = other(p);
            LOG.info("SMOKE home: watch {}, cake {}, step {}", Keeper.of(p.getServer(), guest), o == null ? -1 : o.getInventory().count(Items.CAKE), o != null && did(o, Path.KEEPER));
            return o != null && Keeper.of(p.getServer(), guest) == null && o.getInventory().count(Items.CAKE) == 1 && did(o, Path.KEEPER) && shade(p) == null;
        });
        step("what he reads").ticks(16).server(p -> tell("shot home")).check(p -> true);
    }

    /** Дивитися іншому під ноги: там його тінь. */
    private void feet() {
        for (var o : mc.world.getPlayers()) if (o != mc.player) look(o.getX(), o.getY() + 0.3, o.getZ());
    }

    private static HomeShade shade(ServerPlayerEntity p) {
        List<HomeShade> all = p.getServerWorld().getEntitiesByClass(HomeShade.class, p.getBoundingBox().expand(60), LivingEntity::isAlive);
        return all.isEmpty() ? null : all.get(0);
    }

    // ---- Решта 4.0.0 ----

    private long frames, spent, began, points;

    private void rest() {
        pair("do not scare him", 6, p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            Stalker.begin(other(p));
        });
        step("he asked for quiet").ticks(10).server(p -> Nerve.set(other(p), 0)).check(p -> {
            LOG.info("SMOKE nerve {}, hunt {}", Nerve.of(other(p)), Stalker.info(other(p)));
            return Nerve.of(other(p)) == 0 && Nerve.of(p) == 100 && Stalker.info(other(p)).equals("none");
        });
        step("the bestiary").ticks(30).server(p -> Beast.all(p, true)).client(() -> {
            Bestiary.choose(0);
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_9, 0, 0);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen && Bestiary.open() == Beast.values().length).photo();
        for (int i = 1; i < Beast.values().length; i++) {
            int k = i;
            step("beast " + Beast.values()[i].id()).ticks(8).client(() -> Bestiary.choose(k)).clientCheck(() -> {
                LOG.info("SMOKE beast {}: {}", Beast.values()[k], java.util.Arrays.toString(Bestiary.size(k)));
                return Bestiary.broken() == 0;
            }).photo();
        }
        step("nobody known yet").ticks(14).server(p -> Beast.all(p, false)).client(() -> Bestiary.choose(7)).clientCheck(() -> Bestiary.open() == 0).photo();
        step("the options").ticks(14).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_0, 0, 0)).photo();
        step("options for real").ticks(14).client(() -> {
            ua.shadowself.client.Options.mine(9, 40);
            ua.shadowself.client.Options.mine(10, 50);
        }).photo();
        step("options as they were").ticks(4).client(() -> {
            ua.shadowself.client.Options.mine(9, 100);
            ua.shadowself.client.Options.mine(10, 100);
        });
        step("close it").ticks(10).client(() -> mc.setScreen(null));
        pair("an army", 6, p -> {
            for (int i = 0; i < 8; i++) use(p, Skill.GUARD);
            act(p, Net.ARMOR);
        });
        step("it stands").ticks(80);
        for (int q : new int[]{100, 70, 40}) {
            step("frames at " + q).ticks(60).client(() -> {
                mc.setScreen(null);
                meter();
                ua.shadowself.client.Options.mine(9, q);
                frames = spent = 0;
                points = Quality.drawn;
            }).clientCheck(() -> {
                LOG.info("SMOKE quality {}: {} ms of world a frame, {} liquid points a frame, {} frames", q, spent / Math.max(1, frames) / 1e6, (Quality.drawn - points) / Math.max(1, frames), frames);
                return frames > 10;
            }).photo();
        }
        step("quality is back").ticks(4).client(() -> ua.shadowself.client.Options.mine(9, 100)).server(p -> act(p, Net.RECALL));
    }

    private boolean metered;

    private void meter() {
        if (metered) return;
        metered = true;
        WorldRenderEvents.START.register(c -> began = System.nanoTime());
        WorldRenderEvents.END.register(c -> {
            spent += System.nanoTime() - began;
            frames++;
        });
    }

    /** Удар удвох на плівці: юрба посередині, камера збоку. */
    private double aside;

    private void both(String clip, int ticks, Skill a, Skill b, double far, double crowdAt, double r, double[] way) {
        film(clip, ticks, way, 6000, p -> {
            ServerPlayerEntity o = other(p);
            crowd.clear();
            strong(p, 50);
            strong(o, 50);
            go(p, FX, GROUND, FZ, 0, 4);
            o.teleport(p.getServerWorld(), FX, GROUND, FZ + far, 180, 4);
            for (int i = 0; i < 6; i++) crowd.add(husk(p, FX + aside + Math.cos(i * Math.PI / 3) * r, FZ + crowdAt + Math.sin(i * Math.PI / 3) * r));
            Duet.fresh();
            tell("stare", "hold", "look 180 4");
        }, () -> {
        }).at(8, () -> remote(p -> {
            ServerPlayerEntity o = other(p);
            LOG.info("SMOKE film {}: he is at {} alive {} health {} mode {} vehicle {}", clip, o.getPos(), o.isAlive(), o.getHealth(), o.interactionManager.getGameMode(), o.getVehicle());
            if (o.squaredDistanceTo(FX, GROUND, FZ + far) > 1) {
                o.setVelocity(Vec3d.ZERO);
                o.teleport(p.getServerWorld(), FX, GROUND, FZ + far, 180, 4);
            }
        })).at(30, () -> remote(p -> {
            LOG.info("SMOKE film {}: then at {} alive {}", clip, other(p).getPos(), other(p).isAlive());
            data(p).energy = data(p).maxEnergy();
            Duet.press(p, a);
            Duet.press(other(p), b);
        }));
    }

    void duoFilms() {
        doors();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(0.6)).check(p -> true);
        both("fh-carousel", 150, Skill.BIND, Skill.SLAM, 4, 0, 4.3, new double[]{9.5, 4.2, -5, 0, 1.2, 1, 9.5, 3.4, 5, 0, 1.2, 1, 62});
        aside = 4;
        both("fh-giant", 130, Skill.FEAR, Skill.WHIRL, 5, 2.5, 1.7, new double[]{11, 2.6, -3, 0, 2.6, 2.5, 11.5, 2, 6, 0, 2.8, 2.5, 62});
        aside = 0;
        both("fh-storm", 140, Skill.GUST, Skill.WHIRL, 5, 6, 1.9, new double[]{9.5, 2.6, 0, 0, 2.8, 5, 9.5, 2.2, 7, 0, 2.8, 9, 64});
        both("fh-string", 120, Skill.BIND, Skill.FEAR, 9, 4.5, 1.7, new double[]{8.5, 3.2, 1, 0, 1, 4.5, 8, 2.4, 7.5, 0, 1, 4.5, 62});
        both("fh-sun", 120, Skill.BURST, Skill.METEOR, 8, 4, 2.2, new double[]{10, 2.6, 0, 0, 2.6, 4, 11, 2.4, 6, 0, 2.8, 4, 64});
        both("fh-hammer", 90, Skill.SLAM, Skill.STOMP, 9, 4.5, 1.8, new double[]{10, 3, 1, 0, 1, 4.5, 9, 2.4, 7, 0, 1, 4.5, 60});
        both("fh-cross", 90, Skill.DASH, Skill.WHIRL, 9, 4.5, 1.8, new double[]{10, 3, 1, 0, 1, 4.5, 9, 2.4, 7, 0, 1, 4.5, 60});
        film("fh-fake", 190, new double[]{0.6, 4.4, 8.8, -0.8, 0.4, 4.5, -0.2, 4, 8.4, -0.8, 0.4, 4.5, 40}, 3200, p -> {
            ServerPlayerEntity o = other(p);
            strong(p, 50);
            strong(o, 50);
            go(p, FX + 1, GROUND, FZ + 12, 180, 10);
            o.teleport(p.getServerWorld(), FX, GROUND, FZ + 4, 180, 10);
            Impostor.begin(List.of(p, o), o, Impostor.LASTS);
            Impostor.hurry(p.getServer(), 9000, 9000);
            tell("stare", "look 180 10");
        }, () -> {
        }).at(24, () -> remote(p -> Impostor.show(List.of(p, other(p)), other(p), Impostor.WAVE))).at(84, () -> remote(p -> Impostor.show(List.of(p, other(p)), other(p), Impostor.REACH))).at(140, () -> remote(p -> Impostor.show(List.of(p, other(p)), other(p), Impostor.EYES)));
        pair("two and an ember", 3, p -> {
            if (Impostor.game() != null) Impostor.stop(p.getServer());
            p.getInventory().clear();
            p.getInventory().setStack(0, new ItemStack(Commune.EMBER));
        });
        settle();
        double[] any = {0, 9, 0, 0, 0, 0, 66};
        step("stay on the island").ticks(4).server(p -> stay = true);
        film("fh-hall", 300, any, 6000, p -> {
            ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
            int[] o = LairLand.origin(Commune.of(p).plot);
            double[] a = HallLand.seat(1), b = HallLand.seat(3);
            strong(p, 50);
            strong(other(p), 50);
            p.teleport(w, o[0] + 0.5 + a[0], HallLand.TOP + 2, o[1] + 0.5 + a[1], 0, 0);
            other(p).teleport(w, o[0] + 0.5 + b[0], HallLand.TOP + 2, o[1] + 0.5 + b[1], 0, 0);
            middle = new Vec3d(o[0] + 0.5, HallLand.TOP + 1, o[1] + 0.5);
        }, () -> {
            if (now() < 3) dolly = new double[]{middle.x, middle.y + 15, middle.z + 38, middle.x, middle.y + 3, middle.z - 4, middle.x + 0.6, middle.y + 2.7, middle.z + 9.4, middle.x, middle.y + 1.7, middle.z};
        });
        step("back up").ticks(60).server(p -> {
            stay = false;
            ServerWorld w = p.getServer().getOverworld();
            p.teleport(w, FX, GROUND, FZ, 0, 0);
            other(p).teleport(w, FX, GROUND, FZ + 5, 180, 0);
        }).check(p -> true);
        pair("before he goes", 5, p -> other(p).setSpawnPoint(null, null, 0, false, false));
        step("he goes away").ticks(100).server(p -> tell("chat тінь, передай: буду ввечері, не чекайте")).at(60, () -> remote(p -> tell("command commune leave yes"))).check(p -> true);
        step("he is gone").ticks(200).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
        film("fh-keeper", 330, any, 18000, p -> {
            HomeShade s = shade(p);
            LOG.info("SMOKE home shade: {}", s);
            middle = s != null ? s.getPos() : new Vec3d(FX, GROUND, FZ + 5);
            go(p, middle.x - 2.4, middle.y, middle.z - 10, -12, 4);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 900, 0, false, false));
        }, () -> {
            hold(now() > 6 && now() < 34 ? "w" : "");
            if (now() < 3) dolly = new double[]{middle.x - 5.6, middle.y + 2, middle.z - 1.2, middle.x, middle.y + 0.8, middle.z, middle.x - 5, middle.y + 1.8, middle.z - 0.4, middle.x, middle.y + 0.9, middle.z + 0.6};
        }).at(120, () -> remote(p -> {
            var z = mob(p, EntityType.ZOMBIE, middle.x + 0.6, middle.z + 7.5);
            z.setAiDisabled(false);
        }));
    }

    private volatile Vec3d middle = Vec3d.ZERO;
}
