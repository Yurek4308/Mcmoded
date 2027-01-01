package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Beast;
import ua.shadowself.Bout;
import ua.shadowself.Fighter;
import ua.shadowself.Hush;
import ua.shadowself.Path;
import ua.shadowself.ShadowLogic;
import ua.shadowself.client.Bestiary;
import ua.shadowself.client.BoutScreen;
import ua.shadowself.client.Kindred;
import ua.shadowself.client.Muffle;
import ua.shadowself.client.Ring;
import ua.shadowself.client.Ripples;
import ua.shadowself.client.ShadowScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 4.3.0: Німота й бій бестіаріїв із власною тінню. */
public class Silent extends Kith {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile int rings;
    private final List<HuskEntity> herd = new ArrayList<>();
    private final List<Bout> trials = new ArrayList<>();
    private final List<int[]> pairs = new ArrayList<>();

    Hush mum() {
        return (Hush) foe;
    }

    void mute() {
        field("mute", 30);
        quiet();
        bouts();
        step("their new pages").ticks(16).server(p -> Beast.all(p, true)).client(() -> {
            hold();
            Bestiary.choose(Beast.HUSH.ordinal());
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_9, 0, 0);
        }).clientCheck(() -> Bestiary.broken() == 0).photo();
        step("closed the book").ticks(4).client(() -> mc.setScreen(null));
        step("new pages have pictures").ticks(2).clientCheck(() -> {
            boolean all = true;
            for (ua.shadowself.Lore.Page q : ua.shadowself.Lore.Page.values()) if (mc.getResourceManager().getResource(net.minecraft.util.Identifier.of("shadowself", "textures/gui/lore/" + q.id() + ".png")).isEmpty()) {
                LOG.info("SMOKE no picture for {}", q);
                all = false;
            }
            return all;
        });
        step("new gifts").ticks(20).server(p -> {
            p.getInventory().clear();
            p.getInventory().insertStack(Hush.gather(70));
            for (net.minecraft.item.Item i : new net.minecraft.item.Item[]{ua.shadowself.Burden.CRADLE, ua.shadowself.Burden.HALF}) p.getInventory().insertStack(new ItemStack(i));
        }).client(() -> mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player))).photo();
        step("the bag is shut").ticks(4).client(() -> mc.setScreen(null)).server(p -> {
            p.getInventory().clear();
            clean(p, 80);
            p.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
        });
    }

    // ---- Німота ----

    Hush hush(ServerPlayerEntity p, double x, double z) {
        Hush h = Hush.create(p.getServerWorld(), new Vec3d(FX + x, GROUND, FZ + z), 30);
        foe = h;
        return h;
    }

    private void quiet() {
        scene("the sounds are gone", 30, 18000, p -> wits(p, 100));
        step("she is near").ticks(50).server(p -> {
            sturdy(p);
            hush(p, 0, 7).still(4000);
        }).each(this::bleed, () -> eye(foe, 1)).check(p -> ShadowLogic.said.equals("hush_near")).clientCheck(() -> {
            LOG.info("SMOKE hush: heard {} drawn {}", Muffle.heard(), Kindred.mute);
            return Muffle.heard() < 0.02f && Kindred.mute == 0;
        }).photo();
        step("only rings on the ground").ticks(300).server(p -> {
            sturdy(p);
            mum().still(0);
            rings = 0;
        }).each(p -> {
            bleed(p);
            number = Math.max(number, 0);
        }, () -> {
            eye(foe, 0);
            if (Ripples.drawn > 0) rings++;
        }).until(p -> rings > 40).check(p -> {
            LOG.info("SMOKE rings for {} frames, {}", rings, mum().plot());
            return rings > 40;
        }).photo();
        String[] names = {"clap", "wave", "snatch", "spit"};
        double[] far = {2.4, 4, 6, 8};
        for (int t = 0; t < 4; t++) {
            int k = t;
            scene("the mute: " + names[t], 24, 18000, p -> p.setHealth(20));
            step("she does " + names[t]).ticks(130).server(p -> {
                sturdy(p);
                hush(p, 0, far[k]);
                if (k == 3) mum().feed(70);
                mum().wish(k);
            }).each(p -> {
                bleed(p);
                flag |= k == 2 ? mum().held() == p : lost > 0;
            }, () -> eye(foe, 0.2)).until(p -> flag).check(p -> {
                LOG.info("SMOKE mute {}: hurt {} {}", names[k], lost, mum().plot());
                return flag;
            }).photo();
        }
        scene("her hand over my mouth", 24, 18000, p -> p.setHealth(20));
        step("caught").ticks(80).server(p -> {
            sturdy(p);
            hush(p, 0, 5).wish(Hush.SNATCH);
        }).each(this::bleed, () -> eye(foe, 1)).until(p -> mum().held() == p).check(p -> mum().held() == p && p.getVehicle() == foe);
        step("I make a noise").ticks(60).each(p -> {
            bleed(p);
            if (beatsOf(p) % 12 == 5) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 2);
            }
        }, () -> {
        }).at(8, () -> {
        }).until(p -> !p.hasVehicle()).check(p -> {
            LOG.info("SMOKE out of her hands: {} {}", mum().plot(), ShadowLogic.said);
            return !p.hasVehicle() && ShadowLogic.said.equals("hush_free");
        }).photo();
        scene("one that came back with the world", 24, 18000, p -> p.setHealth(20));
        step("she still swallows").ticks(40).server(p -> {
            sturdy(p);
            Hush h = new Hush(ua.shadowself.ModEntities.HUSH, p.getServerWorld());
            h.refreshPositionAndAngles(FX, GROUND, FZ + 6, 180, 0);
            p.getServerWorld().spawnEntity(h);
            h.still(4000);
            foe = h;
        }).each(this::bleed, () -> eye(foe, 1)).at(15, () -> remote(p -> p.getServerWorld().emitGameEvent(p, net.minecraft.world.event.GameEvent.EXPLODE, p.getPos()))).check(p -> {
            LOG.info("SMOKE the one that came back: {}", mum().plot());
            return mum().full() > 0.03f;
        });
        scene("a bell in the silence", 24, 18000, p -> {
            p.setHealth(20);
            data(p).path &= ~(1L << 0);
            p.getServerWorld().setBlockState(new BlockPos((int) FX + 2, GROUND, (int) FZ + 2), Blocks.BELL.getDefaultState());
        });
        step("ring it").ticks(170).server(p -> {
            sturdy(p);
            hush(p, 0, 6).still(4000);
            number = Muffle.returned;
        }).each(p -> {
            bleed(p);
            if (beatsOf(p) > 50 && beatsOf(p) % 30 == 0 && mum().choked() == 0) ((net.minecraft.block.BellBlock) Blocks.BELL).ring(p, p.getServerWorld(), new BlockPos((int) FX + 2, GROUND, (int) FZ + 2), Direction.SOUTH);
            flag |= mum().choked() > 0;
        }, () -> eye(foe, 1.2)).until(p -> mum().choked() > 0 && mum().choked() < 70).check(p -> {
            LOG.info("SMOKE choked: {} stolen {} returned {}", mum().plot(), Muffle.stolen, Muffle.returned);
            return flag && did(p, Path.HUSH_BURST);
        }).clientCheck(() -> {
            LOG.info("SMOKE she is seen: {} heard {}", Kindred.mute, Muffle.heard());
            return Kindred.mute > 0 && Muffle.heard() > 0.9f && Muffle.returned > number;
        }).photo();
        step("she swallows from my hand").ticks(20).server(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Hush.THROAT))).at(4, () -> remote(p -> p.getServerWorld().emitGameEvent(p, net.minecraft.world.event.GameEvent.EXPLODE, p.getPos()))).check(p -> {
            LOG.info("SMOKE gathered: {}", Hush.gathered(p.getMainHandStack()));
            return Hush.gathered(p.getMainHandStack()) > 20;
        });
        step("she falls").ticks(30).server(p -> {
            p.getInventory().clear();
            for (int i = 0; i < 30 && foe.isAlive(); i++) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 300);
            }
        }).check(p -> did(p, Path.HUSH) && !p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(20), i -> i.getStack().isOf(Hush.THROAT)).isEmpty()).photo();
        scene("the shriek", 24, 18000, p -> {
            p.setHealth(20);
            herd.clear();
            for (int i = 0; i < 6; i++) herd.add(husk(p, FX - 4 + i * 1.6, FZ + 4));
            p.setStackInHand(Hand.MAIN_HAND, Hush.gather(90));
        });
        step("all at once").ticks(20).client(() -> click(1)).at(7, () -> {
        }).check(p -> {
            int n = 0;
            for (HuskEntity h : herd) if (h.getHealth() < h.getMaxHealth()) n++;
            LOG.info("SMOKE shriek hurt {} left {}", n, Hush.gathered(p.getMainHandStack()));
            return n == 6 && Hush.gathered(p.getMainHandStack()) < 30;
        }).photo();
        scene("she hunts on her own", 24, 18000, p -> p.setHealth(20));
        step("a whole fight with her").ticks(900).server(p -> {
            sturdy(p);
            hush(p, 4, 9);
        }).client(() -> hold()).each(p -> {
            bleed(p);
            if (beatsOf(p) % 25 == 0 && p.hasVehicle()) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 1);
            }
        }, () -> eye(foe, 0.4)).until(p -> lost > 40).check(p -> {
            LOG.info("SMOKE her fight: hurt {} {}", lost, mum().plot());
            return lost > 8;
        }).photo();
    }

    // ---- Бій бестіаріїв ----

    private void bouts() {
        scene("a ring for two beasts", 30, 6000, p -> {
            p.setHealth(20);
            Beast.all(p, true);
            Beast.beaten(p, 3);
        });
        step("two buttons").ticks(16).client(() -> {
            Bestiary.choose(0);
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_9, 0, 0);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("whom shall I send").ticks(40).client(() -> {
            mc.setScreen(null);
            Ring.send(1);
        }).until(p -> beatsOf(p) > 30).check(p -> Bout.of(p) != null && Bout.of(p).stage() == Bout.DRAFT).clientCheck(() -> mc.currentScreen instanceof BoutScreen).photo();
        step("my team").ticks(20).at(2, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.HUSH.ordinal())).at(4, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.LORD.ordinal()))
                .at(6, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.HOLLOW.ordinal())).at(8, () -> ((BoutScreen) mc.currentScreen).toggle(Fighter.SWARM.ordinal())).clientCheck(() -> mc.currentScreen instanceof BoutScreen).photo();
        step("into the ring").ticks(60).client(() -> ((BoutScreen) mc.currentScreen).ready()).until(p -> Bout.of(p) != null && Bout.of(p).stage() == Bout.FIGHT && Bout.of(p).clock() > 30).check(p -> {
            LOG.info("SMOKE bout: {}", Bout.of(p).plot());
            return Bout.of(p).stage() == Bout.FIGHT && Bout.of(p).body(0) != null && Bout.of(p).body(1) != null;
        }).clientCheck(() -> mc.currentScreen == null && Ring.drawn > 0 && Ring.coaching()).photo();
        step("an order").ticks(40).server(p -> Bout.of(p).fill(0, 10, 100)).each(p -> {
        }, () -> eye(Bout.of(mc.getServer().getPlayerManager().getPlayerList().get(0)) == null ? null : Bout.of(mc.getServer().getPlayerManager().getPlayerList().get(0)).body(0), 1)).at(6, () -> Ring.send(3, Bout.GUARD)).at(24, () -> Ring.send(3, Bout.SWAP)).check(p -> {
            LOG.info("SMOKE ordered {}: {}", Bout.of(p).count(0, "asked"), Bout.of(p).plot());
            return Bout.of(p).count(0, "asked") == 2;
        }).photo();
        step("to the end").ticks(3100).server(p -> p.getServer().getTickManager().setTickRate(200)).each(p -> {
            Bout b = Bout.of(p);
            if (b != null) {
                flag |= b.count(0, "landed") + b.count(1, "landed") > 5;
                if (beatsOf(p) % 90 == 0) b.fill(0, 10, 100);
                if (beatsOf(p) % 90 == 30) Bout.order(p, beatsOf(p) % 180 == 30 ? Bout.CROWN : Bout.STRIKE);
                tally = b.clock();
            }
        }, () -> {
        }).until(p -> Bout.of(p) == null).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            LOG.info("SMOKE bout over after {}: said {}", tally, ShadowLogic.said);
            return flag && Bout.of(p) == null && did(p, Path.BOUT);
        }).photo();
        scene("a peaceful ring", 10, 6000, Bout::leave);
        step("they stay on peaceful").ticks(50).server(p -> {
            p.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
            Bout.begin(p, null);
            Bout.of(p).team(0, Fighter.HUSH);
            Bout.of(p).team(1, Fighter.LORD);
        }).check(p -> {
            Bout b = Bout.of(p);
            boolean ok = b != null && b.body(0) != null && !b.body(0).isRemoved() && b.body(1) != null && !b.body(1).isRemoved() && b.body(0).getCommandTags().contains("shadowself_eaten");
            p.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            return ok;
        });
        for (Fighter f : Fighter.values()) for (int b : new int[]{0, f.blows() - 1}) {
            scene(f.id() + " in the ring " + b, 10, 6000, p -> {
                p.setHealth(20);
                Bout.leave(p);
            });
            step(f.id() + " strikes " + b).ticks(260).server(p -> {
                Bout.begin(p, null);
                Bout.of(p).team(1, Fighter.SHADE);
                Bout.of(p).team(0, f);
                flag = false;
                number = 26;
            }).each(p -> {
                Bout x = Bout.of(p);
                if (x == null) return;
                if (x.stage() == Bout.FIGHT && x.clock() >= number) { // відскочив чи відбив: ще раз
                    number = x.clock() + 46;
                    x.calm(600);
                    x.wish(0, b);
                }
                flag |= x.count(0, "landed") > 0 || x.count(1, "dodged") > 0;
            }, () -> {
                ServerPlayerEntity q = mc.getServer().getPlayerManager().getPlayerList().get(0);
                Bout x = Bout.of(q);
                if (x != null) look(x.center().add(0, 1, 0));
            }).until(p -> flag).check(p -> {
                LOG.info("SMOKE {} {}: {}", f, b, Bout.of(p) == null ? null : Bout.of(p).plot());
                return flag;
            }).photo();
        }
        // Хто сильніший: кожен проти кожного, без наказів людини
        step("everyone against everyone").ticks(3300).server(p -> {
            Bout.leave(p);
            p.getServer().getTickManager().setTickRate(400);
            trials.clear();
            pairs.clear();
            Fighter[] all = Fighter.values();
            int n = 0;
            for (int i = 0; i < all.length; i++) for (int j = i + 1; j < all.length; j++) {
                trials.add(Bout.trial(p.getServerWorld(), new Vec3d(FX, GROUND, FZ), List.of(all[i]), List.of(all[j])));
                pairs.add(new int[]{i, j});
            }
        }).each(p -> tally = (int) trials.stream().filter(t -> t.stage() != Bout.OVER).count(), () -> {
        }).until(p -> trials.stream().allMatch(t -> t.stage() == Bout.OVER)).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Map<String, String> sum = new TreeMap<>();
            Fighter[] all = Fighter.values();
            int[] won = new int[all.length], played = new int[all.length];
            for (int i = 0; i < trials.size(); i++) {
                int w = trials.get(i).won(), a = pairs.get(i)[0], c = pairs.get(i)[1];
                played[a]++;
                played[c]++;
                if (w == 0) won[a]++;
                if (w == 1) won[c]++;
            }
            for (int i = 0; i < all.length; i++) sum.put(all[i].cost + " " + all[i].id(), won[i] + "/" + played[i]);
            LOG.info("SMOKE balance: {} left {}", sum, tally);
            return tally == 0;
        });
        Fighter[][] teams = {{Fighter.LORD, Fighter.HOLLOW}, {Fighter.FIRST, Fighter.SWARM}, {Fighter.BLIND, Fighter.HUSH}, {Fighter.STALKER, Fighter.VEILED}, {Fighter.REBEL, Fighter.TRACKER}, {Fighter.HUSH, Fighter.VEILED, Fighter.SHADE}, {Fighter.TRACKER, Fighter.AVENGER, Fighter.HOUND}, {Fighter.AVENGER, Fighter.HOLLOW, Fighter.SWARM}, {Fighter.HUSH, Fighter.LURE, Fighter.CHANGELING}, {Fighter.LORD, Fighter.SHADE, Fighter.HOUND}};
        step("team against team").ticks(3300).server(p -> {
            p.getServer().getTickManager().setTickRate(400);
            trials.clear();
            pairs.clear();
            for (int k = 0; k < 3; k++) for (int i = 0; i < teams.length; i++) for (int j = i + 1; j < teams.length; j++) {
                trials.add(Bout.trial(p.getServerWorld(), new Vec3d(FX, GROUND, FZ), List.of(teams[i]), List.of(teams[j])));
                pairs.add(new int[]{i, j});
            }
        }).each(p -> tally = (int) trials.stream().filter(t -> t.stage() != Bout.OVER).count(), () -> {
        }).until(p -> trials.stream().allMatch(t -> t.stage() == Bout.OVER)).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            int[] won = new int[teams.length], played = new int[teams.length];
            for (int i = 0; i < trials.size(); i++) {
                int w = trials.get(i).won(), a = pairs.get(i)[0], c = pairs.get(i)[1];
                played[a]++;
                played[c]++;
                if (w == 0) won[a]++;
                if (w == 1) won[c]++;
            }
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < teams.length; i++) s.append(java.util.Arrays.toString(teams[i])).append(' ').append(won[i]).append('/').append(played[i]).append("; ");
            LOG.info("SMOKE teams: {} left {}", s, tally);
            return tally == 0;
        });
    }

    void look(Vec3d at) {
        Vec3d to = at.subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
    }

    void muteFilms() {
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fm-quiet", 360, new double[]{-5, 4.5, -3, 0.5, 0.2, 2.6, -4.2, 3.9, -2.8, 0.6, 0.2, 2.6, 62}, 18000, p -> {
            glim(p, 8);
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            hush(p, 5, 9);
        }, () -> {
            gaze(foe, 0.2, 0.12f);
            remote(this::spared);
        }).at(132, () -> remote(p -> beside(p, 0.4, 2.7, Hush.CLAP))).at(186, () -> remote(p -> beside(p, -0.6, 4.4, Hush.WAVE))).at(262, () -> remote(p -> {
            beside(p, 2.5, 7.5, -1);
            mum().feed(66);
            mum().wish(Hush.SPIT);
        }));
        film("fm-bell", 250, new double[]{5.8, 2.6, -1.6, 0.4, 1.1, 3, 4.4, 2, 0.4, 0, 1.2, 4, 60}, 18000, p -> {
            glim(p, 8);
            firm(p);
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 2, GROUND, (int) FZ + 1), Blocks.BELL.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            hush(p, 0, 5).still(4000);
        }, () -> {
            gaze(foe, 1.2, 0.3f);
            remote(p -> {
                spared(p);
                int t = beatsOf(p);
                if (t % 27 == 20 && t < 120 && mum().choked() == 0) {
                    p.swingHand(Hand.MAIN_HAND, true);
                    ((net.minecraft.block.BellBlock) Blocks.BELL).ring(p, p.getServerWorld(), new BlockPos((int) FX - 2, GROUND, (int) FZ + 1), Direction.SOUTH);
                }
                if (mum().choked() > 0 && mum().choked() < 80 && t % 13 == 0) {
                    if (p.squaredDistanceTo(foe) > 9) p.requestTeleport(FX, GROUND, FZ + 2.8);
                    p.swingHand(Hand.MAIN_HAND, true);
                    foe.damage(p.getDamageSources().playerAttack(p), 9);
                }
            });
        });
        film("fm-hands", 150, new double[]{4.8, 2, -0.4, 0, 1, 2.2, 4.2, 1.7, 0.4, 0, 1, 2.4, 56}, 18000, p -> {
            glim(p, 8);
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            hush(p, 0, 6).still(400);
        }, () -> {
            gaze(foe, 1.2, 0.3f);
            remote(p -> {
                spared(p);
                if (p.hasVehicle() && beatsOf(p) > 76 && beatsOf(p) % 9 == 0) {
                    p.swingHand(Hand.MAIN_HAND, true);
                    foe.timeUntilRegen = 0;
                    foe.damage(p.getDamageSources().playerAttack(p), 4);
                }
            });
        }).at(12, () -> remote(p -> mum().wish(Hush.SNATCH)));
        film("fm-throat", 110, new double[]{-6, 5.6, -5, 0, 0.4, 0.4, -5, 5, -4.4, 0, 0.4, 0.5, 62}, 18000, p -> {
            glim(p, 8);
            firm(p);
            herd.clear();
            for (int i = 0; i < 7; i++) herd.add(husk(p, FX + 4.4 * Math.sin(i * 0.9), FZ + 4.4 * Math.cos(i * 0.9)));
            p.setStackInHand(Hand.MAIN_HAND, Hush.gather(95));
        }, () -> {
        }).at(30, () -> click(1));
        for (int i = 0; i < 3; i++) {
            Fighter[][] duel = {{Fighter.HUSH, Fighter.BLIND}, {Fighter.STALKER, Fighter.LORD}, {Fighter.VEILED, Fighter.REBEL}};
            int k = i;
            film("fm-bout" + i, 300, new double[]{7.2, 3.6, 5.6, 0, 1, 10.5, 5.6, 2.6, 4.6, 0, 1.1, 10.5, 64}, i == 2 ? 18000 : 10300, p -> {
                if (k == 2) glim(p, 9);
                firm(p);
                Bout.leave(p);
                Beast.beaten(p, 3);
                Bout.begin(p, null);
                Bout.of(p).team(0, duel[k][0]);
                Bout.of(p).team(1, duel[k][1]);
            }, () -> {
                if (mc.currentScreen != null) mc.setScreen(null);
                remote(p -> {
                    Bout b = Bout.of(p);
                    if (b == null) return;
                    if (beatsOf(p) % 70 == 0) b.fill(0, 10, 100);
                    if (beatsOf(p) % 70 == 35) Bout.order(p, beatsOf(p) % 140 == 35 ? Bout.CROWN : Bout.STRIKE);
                    if (beatsOf(p) == 200) b.fill(1, 10, 100);
                });
            });
        }
    }

    private void spared(ServerPlayerEntity p) {
        bleed(p);
        p.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS);
    }

    /** Поставити її сюди й замовити удар. */
    private void beside(ServerPlayerEntity p, double x, double z, int trick) {
        if (p.hasVehicle()) p.stopRiding();
        p.requestTeleport(FX, GROUND, FZ);
        foe.refreshPositionAndAngles(FX + x, GROUND, FZ + z, 180, 0);
        mum().still(300);
        if (trick >= 0) mum().wish(trick);
    }
}
