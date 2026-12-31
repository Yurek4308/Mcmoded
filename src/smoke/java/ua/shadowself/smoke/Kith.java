package ua.shadowself.smoke;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.RaycastContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Avenger;
import ua.shadowself.Beast;
import ua.shadowself.Brood;
import ua.shadowself.Chick;
import ua.shadowself.Feud;
import ua.shadowself.ModItems;
import ua.shadowself.Path;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Siege;
import ua.shadowself.Skill;
import ua.shadowself.Tracker;
import ua.shadowself.Tracks;
import ua.shadowself.Wits;
import ua.shadowself.Wonder;
import ua.shadowself.client.Bestiary;
import ua.shadowself.client.Kindred;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.Treads;

import java.util.List;

/** 4.2.0: Кровник, Слідопит, Квочка, Облога й розсудливіші вороги. */
public class Kith extends Cunning {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    volatile Avenger him;
    volatile Tracker nose;
    volatile Brood hen;
    volatile Chick lostOne;
    volatile Vec3d was = Vec3d.ZERO;
    volatile float wound;
    volatile int tally;

    void kith() {
        field("kith", 30);
        feud();
        tracker();
        brood();
        siege();
        sense();
        pages();
        step("the kin are gone").ticks(10).server(p -> {
            Feud.forget(p);
            Siege.stop();
            clean(p, 80);
            soil(p, Blocks.GRASS_BLOCK);
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            wits(p, 100);
        });
    }

    static void soil(ServerPlayerEntity p, Block b) {
        for (BlockPos at : BlockPos.iterate((int) FX - 22, GROUND - 1, (int) FZ - 22, (int) FX + 22, GROUND - 1, (int) FZ + 22)) p.getServerWorld().setBlockState(at, b.getDefaultState(), 2);
    }

    static void use(ServerPlayerEntity p, net.minecraft.item.Item i) {
        ItemStack s = new ItemStack(i);
        p.setStackInHand(Hand.MAIN_HAND, s);
        p.getItemCooldownManager().remove(i);
        s.use(p.getServerWorld(), p, Hand.MAIN_HAND);
    }

    void eye(Entity e, double up) {
        if (e == null) return;
        Entity own = mc.world.getEntityById(e.getId());
        if (own == null) return;
        Vec3d to = own.getPos().add(0, up, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
    }

    // ---- Кровник ----

    Avenger comes(ServerPlayerEntity p, int from, int rank, int cut, String weapon, List<String> learned, double z) {
        Feud.forget(p);
        Feud.Foe f = Feud.make(p, from, cut, weapon, learned, false);
        for (int i = 1; i < rank; i++) f = Feud.older(p);
        him = Feud.arrive(p, f, new Vec3d(FX, GROUND, FZ + z));
        him.ready();
        foe = him;
        return him;
    }

    private void feud() {
        scene("a foe that ran away", 30, 18000, p -> {
            wits(p, 100);
            Feud.forget(p);
            Wonder.off = false;
        });
        step("he does not forget").ticks(20).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            for (int i = 0; i < 40 && Feud.of(p) == null; i++) {
                RiftShade s = RiftShade.create(p.getServerWorld(), RiftShade.Kind.BRUTE, 20, new Vec3d(FX, GROUND, FZ + 3));
                p.getServerWorld().spawnEntity(s);
                s.damage(p.getDamageSources().playerAttack(p), s.getMaxHealth() * 0.6f);
                s.discard();
                Feud.settle(p);
            }
            Wonder.off = true;
        }).check(p -> {
            LOG.info("SMOKE feud: {}", Feud.of(p));
            Feud.Foe f = Feud.of(p);
            return f != null && f.from() == Feud.SHADE && f.cut() == Feud.HEAVY && f.weapon().equals("minecraft:iron_axe") && ShadowLogic.said.equals("feud_born");
        });
        step("he comes for me").ticks(60).server(p -> {
            sturdy(p);
            him = Feud.come(p, Feud.of(p));
            foe = him;
        }).client(() -> hold()).each(p -> {
        }, () -> eye(him, 1.4)).check(p -> {
            LOG.info("SMOKE he came: {} blocks away, said {}, spoke {}", him == null ? -1 : him.distanceTo(p), ShadowLogic.said, ShadowLogic.spoke);
            return him != null && him.isAlive() && him.shard().isOf(Items.IRON_AXE) && ShadowLogic.spoke.equals("feud_hello");
        }).photo();
        // Кожен прийом
        for (String t : Avenger.tricks()) {
            scene("the avenger: " + t.toLowerCase(), 30, 18000, p -> {
                Feud.forget(p);
                p.setHealth(20);
            });
            double far = switch (t) {
                case "CUT", "GUARD", "SLAM" -> 2.6;
                case "LEAP", "LUNGE", "FURROW" -> 6;
                default -> 8;
            };
            step("he does " + t).ticks(260).server(p -> {
                sturdy(p);
                comes(p, List.of("SINK", "GUARD", "LEAP", "STONE", "FLASH", "PULL").indexOf(t) < 0 ? 0 : List.of("SINK", "GUARD", "LEAP", "STONE", "FLASH", "PULL").indexOf(t), 3, tally++ % 4, "minecraft:diamond_sword", List.of(), far);
                him.wish(t);
            }).client(() -> hold()).each(p -> {
                bleed(p);
                if (t.equals("GUARD")) {
                    if (him.mood() == Avenger.GUARDS && beatsOf(p) % 8 == 0) {
                        float had = him.getHealth();
                        him.timeUntilRegen = 0;
                        him.damage(p.getDamageSources().playerAttack(p), 6);
                        flag |= him.getHealth() == had;
                    }
                } else if (t.equals("SINK")) flag |= him.mood() == Avenger.SUNK;
                else if (t.equals("FLASH")) flag |= p.hasStatusEffect(StatusEffects.BLINDNESS);
                else flag = true;
            }, () -> eye(him, 1.4)).until(p -> flag && lost > 0).check(p -> {
                LOG.info("SMOKE avenger {}: hurt {}, saw {}, {}", t, lost, flag, him.plot());
                return flag && lost > 0;
            }).photo();
        }
        scene("he learned from me", 40, 18000, p -> Feud.forget(p));
        step("your own skill").ticks(500).server(p -> {
            sturdy(p);
            comes(p, Feud.BEAST, 3, Feud.SKILL, "minecraft:iron_sword", List.of(Skill.SLAM.name(), Skill.BLADE_WAVE.name()), 5);
        }).each(p -> {
            bleed(p);
            flag |= ShadowLogic.said.equals("feud_yours");
        }, () -> eye(him, 1.4)).until(p -> flag).check(p -> {
            LOG.info("SMOKE learned: {}", him.plot());
            return flag;
        });
        scene("he knows this sword", 30, 18000, p -> Feud.forget(p));
        step("the old way does not work").ticks(300).server(p -> {
            sturdy(p);
            comes(p, Feud.ARMOR, 3, Feud.BLADE, "minecraft:iron_sword", List.of(), 2.6);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        }).each(p -> {
            bleed(p);
            if (beatsOf(p) % 12 == 0) {
                him.setHealth(him.getMaxHealth());
                him.timeUntilRegen = 0;
                him.damage(p.getDamageSources().playerAttack(p), 4);
            }
            flag |= ShadowLogic.said.equals("feud_knows");
        }, () -> eye(him, 1.4)).until(p -> flag).check(p -> flag).photo();
        scene("he runs", 30, 18000, p -> Feud.forget(p));
        step("a trail to him").ticks(160).server(p -> {
            sturdy(p);
            comes(p, Feud.STONE, 1, Feud.BLADE, "minecraft:iron_sword", List.of(), 2.6);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
            him.timeUntilRegen = 0;
            him.setHealth(him.getMaxHealth() * 0.4f);
            him.damage(p.getDamageSources().playerAttack(p), him.getMaxHealth() * 0.2f);
            flag = him.mood() == Avenger.FLEES || ShadowLogic.said.equals("feud_chase");
            was = him.getPos();
        }).each(p -> {
            bleed(p);
            if (him.isAlive() && !him.isRemoved()) number = him.getPos().distanceTo(was);
        }, () -> eye(him, 1.2)).until(p -> him.isRemoved()).at(24, () -> {
        }).check(p -> {
            Feud.Foe f = Feud.of(p);
            LOG.info("SMOKE ran: flag {}, {} blocks, now {}", flag, number, f);
            boolean oath = !p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(60), e -> e.getStack().isOf(Feud.OATH)).isEmpty();
            return flag && him.isRemoved() && number > 8 && f != null && f.rank() == 2 && f.cut() == Feud.HEAVY && f.weapon().equals("minecraft:diamond_axe") && oath;
        }).photo();
        step("the oath calls him back").ticks(30).server(p -> use(p, Feud.OATH)).check(p -> {
            him = Feud.who(p);
            foe = him;
            return him != null && him.rank() == 2 && p.getMainHandStack().isEmpty();
        }).photo();
        scene("caught on the run", 30, 18000, p -> Feud.forget(p));
        step("he will not run twice").ticks(60).server(p -> {
            sturdy(p);
            comes(p, Feud.LAMP, 2, Feud.POINT, "minecraft:trident", List.of(), 2.6);
            him.timeUntilRegen = 0;
            him.setHealth(him.getMaxHealth() * 0.4f);
            him.damage(p.getDamageSources().playerAttack(p), him.getMaxHealth() * 0.2f);
        }).at(20, () -> remote(p -> {
            him.timeUntilRegen = 0;
            him.damage(p.getDamageSources().playerAttack(p), him.getMaxHealth() * 0.08f);
        })).each(this::bleed, () -> eye(him, 1.4)).check(p -> {
            LOG.info("SMOKE caught: spoke {}, mood {}", ShadowLogic.spoke, him.mood());
            return him.isAlive() && him.mood() != Avenger.FLEES && ShadowLogic.spoke.equals("feud_caught");
        });
        step("the end of the feud").ticks(30).server(p -> {
            him.timeUntilRegen = 0;
            p.teleport(p.getServerWorld(), him.getX(), GROUND, him.getZ() - 2, 0, 0);
            him.setHealth(1);
            him.damage(p.getDamageSources().playerAttack(p), 400);
        }).check(p -> did(p, Path.FEUD) && Feud.of(p) == null && holds(p, ModItems.ESSENCE)).photo();
        scene("he won", 30, 18000, p -> Feud.forget(p));
        step("death to him is a trophy").ticks(20).server(p -> {
            comes(p, Feud.CHAIN, 2, Feud.HEAVY, "minecraft:mace", List.of(), 3);
            him.setTarget(p);
            p.setHealth(1);
            p.getInventory().insertStack(new ItemStack(Items.EMERALD, 9));
            p.damage(p.getDamageSources().mobAttack(him), 50);
        }).check(p -> {
            Feud.Foe f = Feud.of(p);
            LOG.info("SMOKE he won: {} spoke {}", f, ShadowLogic.spoke);
            return f != null && f.won() && f.rank() == 2 && f.taken().isOf(Items.EMERALD) && him.isRemoved();
        });
        again();
        // Усі шестеро поруч
        scene("all of them", 30, 18000, p -> {
            Feud.forget(p);
            glim(p, 10);
            String[] shards = {"minecraft:iron_sword", "minecraft:trident", "minecraft:mace", "minecraft:diamond_axe", "minecraft:golden_sword", "shadowself:shadow_scythe"};
            for (int i = 0; i < 6; i++) {
                Avenger a = new Avenger(ua.shadowself.ModEntities.AVENGER, p.getServerWorld());
                a.refreshPositionAndAngles(FX - 5 + 2 * i, GROUND, FZ + 5.4, 180, 0);
                a.bodyYaw = a.headYaw = 180;
                a.setAiDisabled(true);
                a.dress(i, 1 + i % 5, i % 4, 1 + i % 5, new ItemStack(net.minecraft.registry.Registries.ITEM.get(net.minecraft.util.Identifier.of(shards[i]))));
                p.getServerWorld().spawnEntity(a);
            }
        }).photo();
    }

    void again() {
        step("back to life").ticks(90).client(() -> {
            hold();
            mc.player.requestRespawn();
            mc.setScreen(null);
        }).check(ServerPlayerEntity::isAlive);
    }

    // ---- Слідопит ----

    private Tracker sniffer(ServerPlayerEntity p, double z, float yaw, boolean still) {
        nose = Tracker.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), yaw, 30);
        nose.setAiDisabled(still);
        foe = nose;
        return nose;
    }

    private void line(ServerPlayerEntity p, double from, double to, float yaw, int ago) {
        double dir = Math.signum(to - from);
        int n = (int) (Math.abs(to - from) / 0.75);
        for (int i = 0; i <= n; i++) Tracks.fake(p, new Vec3d(FX + (i % 2 == 0 ? 0.13 : -0.13), GROUND, FZ + from + dir * i * 0.75), yaw, ago + (n - i) * 4);
    }

    private void tracker() {
        scene("sand", 30, 18000, p -> {
            soil(p, Blocks.SAND);
            glim(p, 9);
            sniffer(p, 16, 180, true);
        });
        step("my tracks").ticks(46).server(this::sturdy).client(() -> hold("w")).at(36, this::hold).check(p -> {
            LOG.info("SMOKE tracks: {}", Tracks.of(p.getServerWorld()).size());
            return Tracks.of(p.getServerWorld()).size() > 6;
        }).clientCheck(() -> {
            LOG.info("SMOKE tracks on the screen: {} drawn {}", Treads.count(), Treads.drawn);
            return Treads.count() > 6;
        });
        step("look back").ticks(8).client(() -> {
            mc.player.setYaw(180);
            mc.player.setPitch(34);
        }).clientCheck(() -> Treads.drawn > 3).photo();
        step("he follows them to me").ticks(420).server(p -> {
            sturdy(p);
            nose.refreshPositionAndAngles(FX, GROUND, FZ - 1.6, 0, 0);
            nose.setAiDisabled(false);
        }).each(p -> {
            bleed(p);
            if (nose.stage() == Tracker.TRAILS) flag = true;
        }, () -> eye(nose, 1)).until(p -> flag && lost > 0).check(p -> {
            LOG.info("SMOKE tracker: trailed {}, hurt {}, {}", flag, lost, nose.plot());
            return flag && lost > 0;
        }).photo();
        int[] all = {Tracker.RAKE, Tracker.POUNCE, Tracker.RIP};
        for (int t : all) {
            scene("the tracker strikes " + t, 30, 18000, p -> {
                soil(p, Blocks.SAND);
                sniffer(p, t == Tracker.RAKE ? 2.4 : 5.5, 180, true);
            });
            step("blow " + t).ticks(120).server(p -> {
                sturdy(p);
                nose.setAiDisabled(false);
                nose.wish(t, p.getPos());
            }).each(this::bleed, () -> eye(nose, 1)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE tracker {}: hurt {}", t, lost);
                return lost > 0;
            }).photo();
        }
        scene("a stream", 30, 18000, p -> {
            soil(p, Blocks.SAND);
            data(p).path &= ~(1L << Path.TRACKER_LOST.ordinal());
            for (int x = -22; x <= 22; x++) for (int z = 6; z <= 8; z++) {
                p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND - 2, (int) FZ + z), Blocks.SAND.getDefaultState(), 2);
                p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND - 1, (int) FZ + z), Blocks.WATER.getDefaultState(), 2);
            }
            p.teleport(p.getServerWorld(), FX + 13, GROUND - 1, FZ + 7.5, 90, 0);
        });
        step("water leaves no tracks").ticks(700).server(p -> {
            sturdy(p);
            sniffer(p, -7, 0, false);
            line(p, -6, 5, 0, 60);
        }).each(this::bleed, () -> eye(nose, 1)).until(p -> did(p, Path.TRACKER_LOST)).check(p -> {
            LOG.info("SMOKE stream: {} hurt {} at {}", nose.plot(), lost, nose.getPos());
            return did(p, Path.TRACKER_LOST) && lost == 0 && nose.getZ() > FZ;
        }).photo();
        scene("walking backwards", 30, 18000, p -> {
            soil(p, Blocks.SAND);
            p.teleport(p.getServerWorld(), FX, GROUND, FZ + 19, 180, 10);
        });
        step("he goes the wrong way").ticks(260).server(p -> {
            sturdy(p);
            sniffer(p, 5, 0, false);
            for (int i = 0; i < 25; i++) Tracks.fake(p, new Vec3d(FX + (i % 2 == 0 ? 0.13 : -0.13), GROUND, FZ - 7 + i * 0.75), 180, 60 + (24 - i) * 4); // ішов уперед, а носки дивляться назад
            was = nose.getPos();
        }).each(this::bleed, () -> eye(nose, 1)).until(p -> nose.getZ() < was.z - 6).check(p -> {
            LOG.info("SMOKE backwards: from {} to {}", was.z, nose.getZ());
            return nose.getZ() < was.z - 4 && lost == 0;
        });
        scene("gunpowder", 30, 18000, p -> {
            data(p).path &= ~(1L << Path.TRACKER_FOOL.ordinal());
            soil(p, Blocks.SAND);
            sniffer(p, 6, 180, false);
        });
        step("he sneezes").ticks(30).server(p -> {
            net.minecraft.entity.ItemEntity e = p.dropItem(new ItemStack(Items.GUNPOWDER), false, true);
            e.setPosition(nose.nose());
            e.setVelocity(Vec3d.ZERO);
        }).each(p -> flag |= nose.stage() == Tracker.STUNNED, () -> eye(nose, 1)).check(p -> flag && did(p, Path.TRACKER_FOOL)).photo();
        step("right on the nose").ticks(40).server(p -> {
            nose.discard();
            sniffer(p, 2.8, 180, true);
            flag = false;
        }).client(this::hold).each(p -> {
            if (beatsOf(p) > 18 && !flag) {
                Vec3d to = nose.nose().subtract(p.getEyePos());
                p.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                p.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
                p.setHeadYaw(p.getYaw());
                nose.damage(p.getDamageSources().playerAttack(p), 3);
                flag = nose.stage() == Tracker.STUNNED;
                LOG.info("SMOKE nose at {}, eyes {}, look {}, {}", nose.nose(), p.getEyePos(), p.getRotationVec(1), nose.plot());
            }
        }, () -> {
        }).check(p -> flag);
        step("his tail").ticks(20).server(p -> {
            nose.timeUntilRegen = 0;
            nose.damage(p.getDamageSources().playerAttack(p), 4000);
        }).check(p -> did(p, Path.TRACKER) && holds(p, Tracker.TAIL));
        scene("sweeping behind", 30, 18000, p -> {
            soil(p, Blocks.SAND);
            Tracks.of(p.getServerWorld()).clear();
            Tracks.fake(p, new Vec3d(FX, GROUND, FZ - 2), 0, 0);
            sniffer(p, 20, 180, true);
        });
        step("the tail sweeps").ticks(40).server(p -> use(p, Tracker.TAIL)).client(() -> hold("w")).at(30, this::hold).check(p -> {
            LOG.info("SMOKE after the tail: {} {}, me {} holding {}", Tracks.of(p.getServerWorld()).size(), Tracks.of(p.getServerWorld()).stream().map(x -> x.prey() + " " + x.at()).toList(), p.getPos(), p.getMainHandStack());
            return Tracks.of(p.getServerWorld()).stream().noneMatch(Tracks.Print::prey) && ShadowLogic.said.startsWith("tail_");
        }).clientCheck(() -> Treads.count() < 4).photo();
    }

    // ---- Квочка ----

    private void brood() {
        scene("a hen on the meadow", 30, 3000, p -> {
            soil(p, Blocks.GRASS_BLOCK);
            Brood.remember(p, 0);
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX + 5, GROUND, FZ + 6), 90, 4, 30);
            foe = hen;
        });
        step("the row walks behind her").ticks(120).each(p -> {
        }, () -> eye(hen, 1)).check(p -> {
            LOG.info("SMOKE hen: {}", hen.plot());
            return hen.chicks().size() == 4 && hen.chicks().stream().allMatch(c -> c.distanceTo(hen) < 7) && hen.stage() == Brood.ROAMS;
        }).photo();
        step("a zombie comes").ticks(300).server(p -> {
            husk = husk(p, hen.getX() - 6, hen.getZ());
            wound = husk.getHealth();
        }).each(p -> flag |= hen.under() > 1, () -> eye(hen, 1)).until(p -> husk.getHealth() < wound && flag).check(p -> {
            LOG.info("SMOKE hen against a husk: {} of {}, hid {}", husk.getHealth(), wound, flag);
            return husk.getHealth() < wound && flag;
        }).photo();
        scene("one is lost", 30, 3000, p -> {
            data(p).path &= ~(1L << Path.BROOD.ordinal());
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX + 2, GROUND, FZ + 17), 90, 3, 30);
            lostOne = hen.loses(new Vec3d(FX, GROUND, FZ + 2.2));
            foe = hen;
        });
        step("it peeps in the grass").ticks(20).each(p -> {
        }, () -> eye(lostOne, 0.3)).check(p -> lostOne.state() == Chick.LOST).photo();
        step("onto my head").ticks(14).client(() -> mc.interactionManager.interactEntity(mc.player, mc.world.getEntityById(lostOne.getId()), Hand.MAIN_HAND)).check(p -> lostOne.state() == Chick.CARRIED && p.hasPassenger(lostOne)).clientCheck(() -> {
            LOG.info("SMOKE on my head: {}", mc.player.getPassengerList());
            return mc.player.hasPassengers();
        });
        step("how it looks").ticks(10).client(() -> view(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT)).photo();
        step("home again").ticks(70).server(p -> {
            Vec3d at = hen.getPos().add(0, 0, -4);
            p.teleport(p.getServerWorld(), at.x, GROUND, at.z, 0, 0);
        }).client(this::own).each(p -> {
        }, () -> eye(hen, 1)).check(p -> {
            LOG.info("SMOKE reunion: kindness {}, chick {}, said {}", Brood.kindness(p), lostOne.state(), ShadowLogic.said);
            return Brood.kindness(p) == 1 && did(p, Path.BROOD) && !p.hasPassengers() && holds(p, Brood.FEATHER);
        }).photo();
        scene("a stranger", 30, 3000, p -> {
            Brood.remember(p, 0);
            data(p).path &= ~(1L << Path.BROOD_CALM.ordinal());
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 5), 90, 3, 30);
            foe = hen;
        });
        step("do not touch").ticks(10).server(p -> {
            sturdy(p);
            hen.chicks().get(0).interact(p, Hand.MAIN_HAND);
        }).each(this::bleed, () -> eye(hen, 1)).check(p -> hen.stage() == Brood.WARNS && ShadowLogic.said.equals("brood_warns")).photo();
        step("I said do not touch").ticks(20).server(p -> hen.damage(p.getDamageSources().playerAttack(p), 1)).each(this::bleed, () -> eye(hen, 1)).check(p -> hen.stage() == Brood.RAGES && hen.chicks().get(0).isAlive());
        int[] all = {Brood.PECK, Brood.BUFFET, Brood.RUSH, Brood.DROP};
        double[] far = {2.2, 3, 7, 6};
        for (int i = 0; i < 4; i++) {
            int k = i;
            scene("the hen strikes " + all[i], 30, 3000, p -> {
                hen = Brood.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + far[k]), 180, 0, 30);
                hen.rage(p);
                foe = hen;
            });
            step("her blow " + all[i]).ticks(120).server(p -> {
                sturdy(p);
                hen.rage(p);
                hen.wish(all[k]);
            }).each(this::bleed, () -> eye(hen, 1)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE hen {}: hurt {} {}", all[k], lost, hen.plot());
                return lost > 0;
            }).photo();
        }
        scene("sit still", 30, 3000, p -> {
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 6), 180, 2, 30);
            foe = hen;
        });
        step("she sees I am no enemy").ticks(400).server(p -> {
            sturdy(p);
            hen.rage(p);
        }).client(() -> hold("c")).each(this::bleed, () -> eye(hen, 1)).until(p -> did(p, Path.BROOD_CALM)).check(p -> did(p, Path.BROOD_CALM) && hen.stage() != Brood.RAGES).photo();
        scene("night under a wing", 30, 14000, p -> {
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 5), 150, 4, 30);
            foe = hen;
            glim(p, 9);
        });
        step("they sleep").ticks(120).each(p -> {
        }, () -> eye(hen, 1)).check(p -> {
            LOG.info("SMOKE brooding: {}", hen.plot());
            return hen.stage() == Brood.BROODS && hen.under() >= 3;
        }).photo();
        scene("a feather", 30, 3000, p -> {
            data(p).path &= ~(1L << Path.BROOD_CALL.ordinal());
            husk = husk(p, FX, FZ + 7);
            wound = husk.getHealth();
        });
        step("she comes to help").ticks(260).server(p -> use(p, Brood.FEATHER)).each(p -> {
        }, () -> eye(husk, 1)).until(p -> husk.getHealth() < wound - 10).check(p -> {
            LOG.info("SMOKE feather: husk {} of {}", husk.getHealth(), wound);
            return did(p, Path.BROOD_CALL) && husk.getHealth() < wound;
        }).photo();
    }

    // ---- Облога ----

    static void folk(ServerPlayerEntity p) {
        for (int i = 0; i < 6; i++) villager(p, FX + 4 * Math.cos(i), FZ + 4 * Math.sin(i), i % 2 == 0 ? VillagerProfession.FARMER : VillagerProfession.LIBRARIAN, i == 5);
    }

    private Siege.Side near(int i) {
        return Siege.now().sides().get(i);
    }

    private void siege() {
        scene("a village", 30, 13500, p -> {
            Siege.stop();
            data(p).path &= ~(1L << Path.SIEGE.ordinal());
            folk(p);
        });
        step("the horn").ticks(20).server(p -> {
            sturdy(p);
            use(p, Siege.HORN);
        }).check(p -> {
            LOG.info("SMOKE siege: {}", Siege.now() == null ? "none, said " + ShadowLogic.said : Siege.now().plot());
            return Siege.now() != null && Siege.now().sides().size() == 2 && Siege.now().stage() == Siege.PREPARE;
        }).photo();
        step("this side is mine").ticks(60).server(p -> {
            Vec3d at = near(0).at();
            p.teleport(p.getServerWorld(), at.x + 1.6, at.y, at.z, 90, 0);
        }).check(p -> p.getUuid().equals(near(0).owner())).clientCheck(() -> {
            LOG.info("SMOKE flags drawn: {}", Kindred.flags);
            return Kindred.flags > 0;
        });
        step("my standard").ticks(8).client(() -> {
            mc.player.setYaw(90);
            mc.player.setPitch(-12);
        }).photo();
        step("he watches from afar").ticks(60).check(p -> Siege.now().lord() != null && Siege.now().lord().isAlive());
        step("the first wave").ticks(130).server(p -> Siege.now().skip()).each(this::bleed, () -> {
        }).check(p -> {
            LOG.info("SMOKE wave: {}", Siege.now().plot());
            return Siege.now().stage() == Siege.WAVE && Siege.now().sides().stream().allMatch(s -> s.foes() > 1);
        }).photo();
        step("nobody holds the other side").ticks(1500).server(p -> {
            Vec3d at = near(0).at();
            for (RiftShade s : p.getServerWorld().getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(16), e -> true)) s.discard();
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
        }).until(p -> near(1).fallen()).check(p -> {
            LOG.info("SMOKE gnawed: {}", Siege.now().plot());
            return near(1).fallen();
        });
        step("they go for the people").ticks(900).until(p -> Siege.now().robbed() > 0).check(p -> {
            LOG.info("SMOKE robbed: {}", Siege.now().plot());
            return Siege.now().robbed() > 0;
        });
        step("raise it again").ticks(90).server(p -> {
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            sturdy(p);
            Siege.now().clean();
            Vec3d at = near(1).at();
            p.teleport(p.getServerWorld(), at.x + 1.4, at.y, at.z, 90, 0);
        }).check(p -> {
            LOG.info("SMOKE raised: {} said {}", Siege.now().plot(), ShadowLogic.said);
            return near(1).hold() >= 0.45f && p.getUuid().equals(near(1).owner());
        }).photo();
        step("wave after wave").ticks(900).each(p -> {
            bleed(p);
            if (beatsOf(p) % 20 == 0 && Siege.now() != null && Siege.now().stage() != Siege.LORD) {
                Siege.now().skip();
                Siege.now().clean();
            }
        }, () -> {
        }).until(p -> Siege.now() != null && Siege.now().stage() == Siege.LORD).check(p -> {
            LOG.info("SMOKE lord comes down: {}", Siege.now() == null ? null : Siege.now().plot());
            return Siege.now() != null && Siege.now().stage() == Siege.LORD && Siege.now().wave() == 3;
        });
        step("he fights himself").ticks(260).server(p -> {
            sturdy(p);
            foe = Siege.now().lord();
            Vec3d at = foe.getPos();
            p.teleport(p.getServerWorld(), at.x + 6, at.y, at.z, 90, 0);
        }).each(this::bleed, () -> eye(foe, 2)).until(p -> lost > 0).check(p -> lost > 0).photo();
        step("enough for him").ticks(40).server(p -> {
            for (int i = 0; i < 40 && foe.isAlive() && !foe.isRemoved(); i++) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 60);
            }
        }).check(p -> {
            LOG.info("SMOKE siege over: {} said {}", Siege.now(), ShadowLogic.said);
            return Siege.now() == null && did(p, Path.SIEGE) && p.hasStatusEffect(StatusEffects.HERO_OF_THE_VILLAGE) && holds(p, ModItems.CORE);
        }).photo();
    }

    // ---- Розсуд ----

    private RiftShade shade(ServerPlayerEntity p, RiftShade.Kind k, double x, double z) {
        RiftShade s = RiftShade.create(p.getServerWorld(), k, 30, new Vec3d(FX + x, GROUND, FZ + z));
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        s.setHealth(400);
        p.getServerWorld().spawnEntity(s);
        return s;
    }

    private static void wall(ServerPlayerEntity p, int x0, int x1, int z, int high) {
        for (int x = x0; x <= x1; x++) for (int y = 0; y < high; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + y, (int) FZ + z), Blocks.STONE_BRICKS.getDefaultState());
    }

    private static boolean sees(ServerPlayerEntity p, LivingEntity e) {
        return p.getServerWorld().raycast(new RaycastContext(p.getEyePos(), e.getEyePos(), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private volatile RiftShade one, two;

    private void sense() {
        scene("a wall to hide behind", 30, 18000, p -> {
            soil(p, Blocks.GRASS_BLOCK);
            wits(p, 200);
            wall(p, -4, 4, 10, 3);
        });
        step("the wounded one hides").ticks(500).server(p -> {
            sturdy(p);
            one = shade(p, RiftShade.Kind.STALKER, 0, 8);
            two = shade(p, RiftShade.Kind.BRUTE, 4, 7);
            one.setHealth(100);
            foe = one;
            number = 99;
            tally = 0;
        }).each(p -> {
            bleed(p);
            if (!one.hiding()) return;
            if (!sees(p, one)) {
                flag = true;
                if (one.getHealth() > 101) tally++;
            }
            Vec3d a = one.getPos(), in = p.getPos().subtract(a).multiply(1, 0, 1);
            number = Math.min(number, two.getPos().distanceTo(a.add(in.normalize().multiply(3))));
        }, () -> eye(one, 1)).until(p -> flag && tally > 0).check(p -> {
            LOG.info("SMOKE hides: {}, healed to {}, the brute {} from the way", flag, one.getHealth(), number);
            return flag && tally > 0;
        }).photo();
        scene("on a pillar", 30, 18000, p -> {
            for (BlockPos b : BlockPos.iterate((int) FX - 2, GROUND, (int) FZ - 2, (int) FX + 1, GROUND + 4, (int) FZ + 1)) p.getServerWorld().setBlockState(b, Blocks.STONE_BRICKS.getDefaultState());
            p.teleport(p.getServerWorld(), FX, GROUND + 5, FZ, 0, 30);
        });
        step("a stalker rises beside me").ticks(400).server(p -> {
            sturdy(p);
            foe = one = shade(p, RiftShade.Kind.STALKER, 0, 7);
        }).each(this::bleed, () -> eye(one, 1)).until(p -> one.getY() > GROUND + 3).check(p -> {
            LOG.info("SMOKE pillar: the stalker at {}", one.getPos());
            return one.getY() > GROUND + 3;
        }).photo();
        step("a brute throws a rock").ticks(500).server(p -> {
            one.discard();
            p.teleport(p.getServerWorld(), FX, GROUND + 5, FZ, 0, 30);
            sturdy(p);
            foe = one = shade(p, RiftShade.Kind.BRUTE, 0, 9);
        }).each(this::bleed, () -> eye(one, 1)).until(p -> lost > 0).check(p -> {
            LOG.info("SMOKE pillar: hurt {} by a brute at {}", lost, one.getPos());
            return lost > 0;
        }).photo();
        scene("a drawn bow", 30, 18000, p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BOW)));
        step("he does not stand under it").ticks(300).server(p -> {
            sturdy(p);
            foe = one = shade(p, RiftShade.Kind.STALKER, 0, 11);
            was = one.getPos();
            tally = 0;
        }).each(p -> {
            bleed(p);
            if (!p.isUsingItem()) p.setCurrentHand(Hand.MAIN_HAND);
            Vec3d in = p.getPos().subtract(was).multiply(1, 0, 1).normalize(), went = one.getPos().subtract(was);
            if (Math.abs(went.x * -in.z + went.z * in.x) > 1.5 || went.length() > 2.5) tally++;
            was = one.getPos();
        }, () -> eye(one, 1)).until(p -> one.distanceTo(p) < 5).check(p -> {
            LOG.info("SMOKE bow: jumped {} times, now {} blocks", tally, one.distanceTo(p));
            return tally > 0;
        });
        scene("he learns", 30, 18000, p -> {
        });
        step("what works he repeats").ticks(700).server(p -> {
            sturdy(p);
            foe = one = shade(p, RiftShade.Kind.BRUTE, 0, 4);
        }).each(this::bleed, () -> eye(one, 1)).until(p -> Wits.fond(one) > 2).check(p -> {
            LOG.info("SMOKE learned in the fight: {}", Wits.fond(one));
            return Wits.fond(one) > 1.3f;
        });
        scene("where did he go", 30, 18000, p -> wall(p, -6, 6, 5, 4));
        step("they search").ticks(200).server(p -> {
            p.teleport(p.getServerWorld(), FX, GROUND, FZ + 9, 0, 0);
            sturdy(p);
            foe = one = shade(p, RiftShade.Kind.STALKER, 0, 17);
            was = p.getPos();
            number = 99;
        }).at(50, () -> remote(p -> {
            p.teleport(p.getServerWorld(), FX, GROUND, FZ - 9, 180, 0);
            was = new Vec3d(FX, GROUND, FZ + 9);
            tally = beatsOf(p);
        })).each(p -> {
            bleed(p);
            if (beatsOf(p) > 60) number = Math.min(number, one.getPos().distanceTo(was));
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE search: came within {} of the last place", number);
            return number < 7;
        });
        scene("a heart on the floor", 30, 18000, p -> {
            wits(p, 200);
            dark(p, 10, 6);
            for (int[] b : new int[][]{{-4, -3}, {4, 9}}) p.getServerWorld().setBlockState(new BlockPos((int) FX + b[0], GROUND, (int) FZ + b[1]), Blocks.SEA_LANTERN.getDefaultState());
        });
        step("it turns the heart away").ticks(500).server(p -> {
            sturdy(p);
            ua.shadowself.Hollow h = ua.shadowself.Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 3), 180, 1, 30);
            h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
            h.setHealth(400);
            h.rouse(p);
            foe = h;
            tally = 0;
            number = 0;
        }).each(p -> {
            bleed(p);
            ua.shadowself.Hollow h = (ua.shadowself.Hollow) foe;
            float[] way = ua.shadowself.Slant.of(p.getServerWorld(), h.getPos(), 1);
            if (beatsOf(p) < 40 || way == null || h.loose()) return;
            Vec3d lies = new Vec3d(way[0], 0, way[1]), to = p.getPos().subtract(h.getPos()).multiply(1, 0, 1);
            if (lies.lengthSquared() < 0.05 || to.lengthSquared() < 0.1) return;
            tally++;
            if (lies.normalize().dotProduct(to.normalize()) < 0.1) number++;
        }, () -> eye(foe, 1)).check(p -> {
            LOG.info("SMOKE heart away: {} of {}", number, tally);
            return tally > 100 && number / tally > 0.5;
        }).photo();
        scene("a fuse", 30, 18000, p -> {
            data(p).shadows.forEach(Entity::discard);
            data(p).shadows.clear();
            for (int i = 0; i < 4; i++) ShadowEntity.release(p, data(p), ShadowEntity.Mode.GUARD, p.getPos());
        });
        step("they line up").ticks(40);
        step("the guards step back").ticks(26).server(p -> {
            sturdy(p);
            CreeperEntity c = mob(p, EntityType.CREEPER, FX, FZ + 2.4);
            c.setAiDisabled(false);
            c.ignite();
            foe = c;
        }).check(p -> {
            double least = 99;
            for (ShadowEntity s : guards(p)) least = Math.min(least, s.distanceTo(foe));
            LOG.info("SMOKE fuse: {} guards, the nearest {} away, spoke {}", guards(p).size(), least, ShadowLogic.spoke);
            return guards(p).size() == 4 && least > 4 && ShadowLogic.spoke.equals("pack_bomb");
        }).photo();
        scene("I am wounded", 30, 18000, p -> {
        });
        step("two stand before me").ticks(80).server(p -> {
            for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(30), e -> e instanceof CreeperEntity)) e.discard();
            data(p).shadows.forEach(Entity::discard);
            data(p).shadows.clear();
            for (int i = 0; i < 4; i++) ShadowEntity.release(p, data(p), ShadowEntity.Mode.GUARD, p.getPos());
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(5);
            husk = husk(p, FX, FZ + 6);
            p.setAttacker(husk);
            data(p).pack.shields = 0;
        }).each(p -> {
            p.setHealth(5);
            p.setAttacker(husk);
        }, () -> eye(husk, 1)).check(p -> {
            LOG.info("SMOKE shielded for {} ticks", data(p).pack.shields);
            return data(p).pack.shields > 20;
        }).photo();
        step("the guards go").ticks(6).server(p -> {
            data(p).shadows.forEach(Entity::discard);
            data(p).shadows.clear();
            p.setHealth(20);
        });
    }

    // ---- Сторінки ----

    private void pages() {
        step("their pages").ticks(16).server(p -> Beast.all(p, true)).client(() -> {
            hold();
            Bestiary.choose(0);
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_9, 0, 0);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen);
        for (Beast b : new Beast[]{Beast.AVENGER, Beast.TRACKER, Beast.VEILED, Beast.BROOD}) step("page of " + b.id()).ticks(14).client(() -> Bestiary.choose(b.ordinal())).clientCheck(() -> {
            LOG.info("SMOKE page {}: {}", b, java.util.Arrays.toString(Bestiary.size(b.ordinal())));
            return Bestiary.broken() == 0;
        }).photo();
        step("closed").ticks(4).client(() -> mc.setScreen(null));
        step("every page has a picture").ticks(2).clientCheck(() -> {
            boolean all = true;
            for (ua.shadowself.Lore.Page q : ua.shadowself.Lore.Page.values()) if (mc.getResourceManager().getResource(net.minecraft.util.Identifier.of("shadowself", "textures/gui/lore/" + q.id() + ".png")).isEmpty()) {
                LOG.info("SMOKE no picture for {}", q);
                all = false;
            }
            return all;
        });
        step("read about them").ticks(16).server(p -> {
            for (ua.shadowself.Lore.Page q : new ua.shadowself.Lore.Page[]{ua.shadowself.Lore.Page.FEUD, ua.shadowself.Lore.Page.TRACKER, ua.shadowself.Lore.Page.BROOD, ua.shadowself.Lore.Page.VEILED, ua.shadowself.Lore.Page.SIEGE}) ua.shadowself.Lore.open(p, q);
        });
        step("their gifts").ticks(20).server(p -> {
            p.getInventory().clear();
            for (net.minecraft.item.Item i : new net.minecraft.item.Item[]{Feud.OATH, Tracker.TAIL, Brood.FEATHER, ua.shadowself.Veiled.HALF, Siege.HORN}) p.getInventory().insertStack(new ItemStack(i));
        }).client(() -> mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player))).photo();
        step("closed again").ticks(4).client(() -> mc.setScreen(null)).server(p -> p.getInventory().clear());
    }

    // ---- Плівки ----

    /** Міцний і не відлітає: видно бій, а не порожнє поле. */
    void firm(ServerPlayerEntity p) {
        sturdy(p);
        p.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
    }

    private void keep(ServerPlayerEntity p) {
        bleed(p);
        p.removeStatusEffect(StatusEffects.BLINDNESS);
    }

    /** Повести погляд за кимось плавно. */
    void gaze(Entity e, double up, float k) {
        Entity own = e == null ? null : mc.world.getEntityById(e.getId());
        if (own == null) return;
        Vec3d to = own.getPos().add(0, up, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw(net.minecraft.util.math.MathHelper.lerpAngleDegrees(k, mc.player.getYaw(), (float) Math.toDegrees(Math.atan2(-to.x, to.z))));
        mc.player.setPitch(net.minecraft.util.math.MathHelper.lerp(k, mc.player.getPitch(), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength()))));
    }

    void kithFilms() {
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fk-feud", 300, new double[]{6.6, 2.7, -1.6, -0.5, 1.1, 2, 5.4, 2.2, -1.4, -0.5, 1.1, 1.3, 58}, DUSK, p -> {
            glim(p, 7);
            firm(p);
            comes(p, Feud.ARMOR, 4, Feud.BLADE, "minecraft:diamond_axe", List.of(Skill.SLAM.name()), 8.5);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        }, () -> {
            gaze(him, 1.4, 0.3f);
            remote(this::keep);
        }).at(24, () -> remote(p -> him.wish("LUNGE"))).at(82, () -> remote(p -> {
            him.refreshPositionAndAngles(FX - 0.6, GROUND, FZ + 2.5, 180, 0);
            him.wish("GUARD");
        })).at(112, () -> remote(p -> parry(p))).at(124, () -> remote(p -> parry(p))).at(136, () -> remote(p -> parry(p)))
                .at(172, () -> remote(p -> {
            him.refreshPositionAndAngles(FX - 0.8, GROUND, FZ + 3.2, 180, 0);
            him.wish("SLAM");
        })).at(232, () -> remote(p -> {
            him.refreshPositionAndAngles(FX - 1.6, GROUND, FZ + 5, 180, 0);
            him.wish("SINK");
        }));
        film("fk-run", 190, new double[]{6.4, 3, 1, 0, 0.9, 3, 6.4, 3, 25, 0, 0.8, 26, 62}, DUSK, p -> {
            glim(p, 7);
            firm(p);
            comes(p, Feud.STONE, 2, Feud.BLADE, "minecraft:iron_sword", List.of(), 3);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        }, () -> {
            gaze(him, 1.2, 0.3f);
            remote(this::keep);
            hold(now() > 40 && now() < 150 ? "wr" : "");
            if (now() == 18) click(0);
            if (him != null && !him.isRemoved()) track = him;
        }).at(20, () -> remote(p -> {
            him.timeUntilRegen = 0;
            him.setHealth(him.getMaxHealth() * 0.4f);
            him.damage(p.getDamageSources().playerAttack(p), him.getMaxHealth() * 0.2f);
        }));
        film("fk-track", 340, new double[]{5.8, 3.4, 0.4, 0, 0.2, 3.4, 4.8, 2.6, 5.6, 0, 0.5, 7.4, 60}, 13400, p -> {
            soil(p, Blocks.SAND);
            glim(p, 8);
            firm(p);
            sniffer(p, -13, 0, true);
        }, () -> {
            int t = now();
            hold(t > 6 && t < 48 ? "w" : "");
            if (t > 60) gaze(nose, 1, 0.12f);
            remote(this::keep);
        }).at(58, () -> remote(p -> {
            nose.refreshPositionAndAngles(FX, GROUND, FZ - 3.4, 0, 0);
            nose.setAiDisabled(false);
        }));
        film("fk-chick", 330, new double[]{6.4, 2.6, -1, 0, 0.7, 2.6, 6.6, 2.7, 8, 0.4, 1, 10.4, 56}, 2600, p -> {
            soil(p, Blocks.GRASS_BLOCK);
            firm(p);
            Brood.remember(p, 0);
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX + 1, GROUND, FZ + 13), 180, 3, 30);
            hen.setAiDisabled(true);
            lostOne = hen.loses(new Vec3d(FX, GROUND, FZ + 2.6));
        }, () -> {
            int t = now();
            if (t < 44) gaze(lostOne, 0.3, 0.2f);
            else gaze(hen, 1, 0.12f);
            hold(t > 74 && t < 124 ? "w" : "");
        }).at(42, () -> mc.interactionManager.interactEntity(mc.player, mc.world.getEntityById(lostOne.getId()), Hand.MAIN_HAND)).at(60, () -> remote(p -> hen.setAiDisabled(false)));
        film("fk-hen", 300, new double[]{7.2, 3, 0.4, 0, 1, 3.6, 6.2, 2.4, -0.4, 0, 1.1, 2.6, 60}, 2600, p -> {
            firm(p);
            Brood.remember(p, 0);
            hen = Brood.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 6.4), 90, 4, 30);
            foe = hen;
        }, () -> {
            gaze(hen, 1, 0.3f);
            remote(this::keep);
        }).at(30, () -> remote(p -> hen.chicks().get(0).interact(p, Hand.MAIN_HAND))).at(84, () -> remote(p -> hen.damage(p.getDamageSources().playerAttack(p), 1))).at(110, () -> remote(p -> hen.wish(Brood.RUSH)))
                .at(180, () -> remote(p -> hen.wish(Brood.BUFFET))).at(230, () -> remote(p -> hen.wish(Brood.DROP)));
        film("fk-nook", 280, new double[]{9.4, 5.2, 3.6, 0, 0.8, 6.4, 8.8, 4.8, 5.2, 0, 0.8, 8.2, 62}, DUSK, p -> {
            wits(p, 200);
            glim(p, 7);
            firm(p);
            wall(p, -3, 3, 10, 3);
            one = shade(p, RiftShade.Kind.STALKER, 0, 7);
            two = shade(p, RiftShade.Kind.BRUTE, 3.4, 6);
            foe = one;
        }, () -> {
            gaze(one, 1, 0.2f);
            remote(this::keep);
        }).at(30, () -> remote(p -> {
            one.refreshPositionAndAngles(FX - 0.6, GROUND, FZ + 5.4, 180, 0);
            two.refreshPositionAndAngles(FX + 2.6, GROUND, FZ + 4.4, 180, 0);
            one.setHealth(90);
        }));
        step("wits as they were").ticks(2).server(p -> wits(p, 100));
    }

    private void parry(ServerPlayerEntity p) {
        p.swingHand(Hand.MAIN_HAND, true);
        him.timeUntilRegen = 0;
        him.damage(p.getDamageSources().playerAttack(p), 4);
    }
}
