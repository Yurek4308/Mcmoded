package ua.shadowself.smoke;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.SkeletonEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Brood;
import ua.shadowself.Changeling;
import ua.shadowself.Dice;
import ua.shadowself.Hollow;
import ua.shadowself.Hush;
import ua.shadowself.Ice;
import ua.shadowself.Path;
import ua.shadowself.RiftShade;
import ua.shadowself.Rime;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Sightless;
import ua.shadowself.Straw;
import ua.shadowself.Swarm;
import ua.shadowself.Tracker;
import ua.shadowself.Tracks;
import ua.shadowself.Veiled;
import ua.shadowself.client.Frost;
import ua.shadowself.client.Roll;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 4.4.0: замерзле озеро й Підлідник, Опудало на полі, Гральні кості. */
public class Winter extends Silent {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    /** Озеро осторонь і вище: під ним має бути де плавати. */
    static final double LX = 860.5, LZ = 0.5;
    static final int TOP = GROUND + 9;
    private final List<HuskEntity> herd = new ArrayList<>();
    private volatile int drawn;
    private volatile double was, best;

    Rime rime() {
        return (Rime) foe;
    }

    Straw straw() {
        return (Straw) foe;
    }

    private static double rim(double a) {
        return 21 + 2.2 * Math.sin(a * 3 + 1) + 1.3 * Math.sin(a * 5);
    }

    static void lake(ServerWorld w) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int x = -48; x <= 48; x++) for (int z = -48; z <= 48; z++) {
            double r = Math.hypot(x, z), a = Math.atan2(z, x), edge = rim(a);
            if (r > 47) continue;
            boolean in = r < edge;
            double h = in ? 9 : r < 34 ? 9 + Math.min(4, (r - edge) * 0.42) + 0.7 * Math.sin(a * 7 + r * 0.4) : (47 - r) * 0.95;
            for (int y = 0; y < h; y++) {
                boolean last = y + 1 >= h;
                BlockState s = in ? y == 8 ? Blocks.ICE.getDefaultState() : y == 0 ? Blocks.GRAVEL.getDefaultState() : Blocks.WATER.getDefaultState() : last ? Blocks.SNOW_BLOCK.getDefaultState() : Blocks.DIRT.getDefaultState();
                w.setBlockState(b.set((int) LX + x, GROUND + y, (int) LZ + z), s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            }
        }
        for (int i = 0; i < 17; i++) { // ялини на березі
            double a = i * 0.37 + 0.2 * Math.sin(i * 7), r = rim(a) + 4 + 3 * Math.abs(Math.sin(i * 3.1));
            int x = (int) (LX + Math.cos(a) * r), z = (int) (LZ + Math.sin(a) * r), y = GROUND + 20;
            while (y > GROUND && w.getBlockState(b.set(x, y - 1, z)).isAir()) y--;
            int tall = 6 + i % 4;
            for (int k = 0; k < tall; k++) w.setBlockState(b.set(x, y + k, z), Blocks.SPRUCE_LOG.getDefaultState(), 2);
            for (int k = 2; k <= tall + 1; k++) {
                int wide = k > tall - 1 ? 0 : k % 2 == 0 ? Math.min(3, (tall + 1 - k) / 2 + 1) : 1;
                for (int dx = -wide; dx <= wide; dx++) for (int dz = -wide; dz <= wide; dz++) if (Math.abs(dx) + Math.abs(dz) <= wide + (wide > 1 ? 1 : 0) && w.getBlockState(b.set(x + dx, y + k, z + dz)).isAir()) w.setBlockState(b, Blocks.SPRUCE_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true), 2);
            }
        }
    }

    static void freeze(ServerWorld w) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int x = -25; x <= 25; x++) for (int z = -25; z <= 25; z++) {
            if (Math.hypot(x, z) >= rim(Math.atan2(z, x))) continue;
            if (!w.getBlockState(b.set((int) LX + x, TOP - 1, (int) LZ + z)).isOf(Blocks.ICE)) w.setBlockState(b, Blocks.ICE.getDefaultState(), 2);
            for (int y = 0; y < 3; y++) if (!w.getBlockState(b.set((int) LX + x, TOP + y, (int) LZ + z)).isAir()) w.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        }
    }

    /** Знову на цілій кризі посеред озера. */
    Step pond(String name, long time, Consumer<ServerPlayerEntity> more) {
        return step(name).ticks(24).server(p -> {
            if (p.hasVehicle()) p.stopRiding();
            if (foe != null) foe.discard();
            clean(p, 80);
            freeze(p.getServerWorld());
            go(p, LX, TOP + 1.3, LZ, 0, 30);
            p.getInventory().clear();
            p.clearStatusEffects();
            p.setHealth(20);
            p.setFrozenTicks(0);
            data(p).level = 30;
            data(p).weapon = -1;
            data(p).flags = 0;
            data(p).energy = data(p).maxEnergy();
            data(p).riftDay = time / 24000;
            if (data(p).rift != null) data(p).rift.discard();
            p.getServerWorld().setTimeOfDay(time);
            p.getServerWorld().setWeather(90000, 0, false, false);
            drawn = 0;
            more.accept(p);
        }).client(() -> {
            own();
            hold();
            aim = null;
        });
    }

    Rime under(ServerPlayerEntity p, double x, double z) {
        Rime r = Rime.create(p.getServerWorld(), new Vec3d(LX + x, TOP - 2.4, LZ + z), TOP, 30);
        foe = r;
        r.still(4000);
        return r;
    }

    void winter() {
        field("winter", 30);
        pages();
        ice();
        straws();
        dice();
        blows();
    }

    // ---- Нові удари старих ворогів ----

    private record Hit(String name, double z, Function<ServerPlayerEntity, LivingEntity> who, Consumer<ServerPlayerEntity> go) {
    }

    private static Vec3d ahead(double z) {
        return new Vec3d(FX, GROUND, FZ + z);
    }

    private RiftShade rift(ServerPlayerEntity p, RiftShade.Kind k, double z) {
        RiftShade s = RiftShade.create(p.getServerWorld(), k, 30, ahead(z));
        p.getServerWorld().spawnEntity(s);
        s.setTarget(p);
        return s;
    }

    private List<Hit> hits() {
        return List.of(
                new Hit("heels", 7, p -> rift(p, RiftShade.Kind.STALKER, 7), p -> ((RiftShade) foe).wish("HEELS")),
                new Hit("rake", 6, p -> rift(p, RiftShade.Kind.BRUTE, 6), p -> ((RiftShade) foe).wish("RAKE")),
                new Hit("cross", 12, p -> rift(p, RiftShade.Kind.ARCHER, 12), p -> ((RiftShade) foe).wish("CROSS")),
                new Hit("noose", 8, p -> rift(p, RiftShade.Kind.GUARDIAN, 8), p -> ((RiftShade) foe).wish("NOOSE")),
                new Hit("prints", 6, p -> Tracker.create(p.getServerWorld(), ahead(6), 180, 30), p -> {
                    for (int i = 0; i < 9; i++) Tracks.fake(p, new Vec3d(FX + (i % 2 == 0 ? 0.13 : -0.13), GROUND, FZ - 6 + i * 0.75), 0, (9 - i) * 5);
                    ((Tracker) foe).wish(Tracker.PRINTS, p.getPos());
                }),
                new Hit("tail", 2.6, p -> Tracker.create(p.getServerWorld(), ahead(2.6), 180, 30), p -> ((Tracker) foe).wish(Tracker.WHISK, p.getPos())),
                new Hit("fan", 6, p -> Veiled.create(p.getServerWorld(), ahead(6), 30), p -> ((Veiled) foe).wish(Veiled.FAN)),
                new Hit("thrice", 6, p -> Veiled.create(p.getServerWorld(), ahead(6), 30), p -> ((Veiled) foe).wish(Veiled.THRICE)),
                new Hit("hush", 7, p -> Hush.create(p.getServerWorld(), ahead(7), 30), p -> ((Hush) foe).wish(Hush.NOOSE)),
                new Hit("feathers", 6, p -> {
                    Brood b = Brood.create(p.getServerWorld(), ahead(6), 180, 0, 30);
                    b.rage(p);
                    return b;
                }, p -> {
                    ((Brood) foe).rage(p);
                    ((Brood) foe).wish(Brood.FEATHERS);
                }),
                new Hit("swirl", 2.6, p -> Changeling.create(p.getServerWorld(), ahead(2.6), 180, 0, 30), p -> ((Changeling) foe).wish(Changeling.SWIRL)),
                new Hit("roots", 7, p -> Changeling.create(p.getServerWorld(), ahead(7), 180, 0, 30), p -> ((Changeling) foe).wish(Changeling.ROOTS)),
                new Hit("ring", 6, p -> Swarm.create(p.getServerWorld(), ahead(6).add(0, 3, 0), 30), p -> ((Swarm) foe).circle()),
                new Hit("stomp", 4, p -> Hollow.create(p.getServerWorld(), ahead(4), 180, 1, 30), p -> ((Hollow) foe).wish(Hollow.Trick.STOMP)),
                new Hit("hurl", 8, p -> {
                    Hollow h = Hollow.create(p.getServerWorld(), ahead(8), 180, 1, 30);
                    h.rouse(p);
                    return h;
                }, p -> ((Hollow) foe).wish(Hollow.Trick.HURL)),
                new Hit("fists", 7, p -> {
                    Sightless.mute = true;
                    Sightless s = Sightless.create(p.getServerWorld(), ahead(7), 180, 30);
                    s.wake();
                    return s;
                }, p -> ((Sightless) foe).wish(Sightless.Trick.RAKE, p.getPos())));
    }

    void blows() {
        field("blows", 30);
        for (Hit h : hits()) {
            scene("new blow: " + h.name, 30, 18000, p -> {
                glim(p, 9);
                wits(p, 100);
                foe = h.who.apply(p);
                foe.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(900);
                foe.setHealth(900);
            });
            step("it strikes: " + h.name).ticks(260).server(p -> {
                sturdy(p);
                h.go.accept(p);
            }).each(this::bleed, () -> eye(foe, 1)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE new blow {}: hurt {}", h.name, lost);
                return lost > 0;
            }).photo();
        }
        scene("jump over the noose", 30, 18000, p -> {
            glim(p, 9);
            foe = rift(p, RiftShade.Kind.GUARDIAN, 9);
        });
        step("it closes under my feet").ticks(200).server(p -> {
            sturdy(p);
            most = 0;
            ((RiftShade) foe).wish("NOOSE");
        }).each(p -> {
            float had = lost;
            bleed(p);
            if (lost > had) LOG.info("SMOKE noose: hurt at {} high {} {}", most, p.getY() - GROUND, ((RiftShade) foe).plot());
            if (most < 2) lost = 0;
            if (most == 0 && ((RiftShade) foe).windup() > 0 && ((RiftShade) foe).plot().startsWith("NOOSE")) most = 1;
            else if (most >= 1 && ((RiftShade) foe).windup() == 0) most++;
            if (most == 4) ((RiftShade) foe).setAiDisabled(true);
            if (most < 44) return;
            foe.discard();
        }, () -> hold(most > 30 && most < 34 ? "j" : "")).until(p -> most > 44).check(p -> {
            LOG.info("SMOKE jumped the noose: hurt {}", lost);
            return lost == 0;
        });
    }

    private void pages() {
        step("gifts of the winter").ticks(20).server(p -> {
            p.getInventory().clear();
            for (net.minecraft.item.Item i : new net.minecraft.item.Item[]{Rime.HOLE, Straw.BRIM, Dice.BONES}) p.getInventory().insertStack(new ItemStack(i));
        }).client(() -> mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player))).photo();
        step("the bag closes").ticks(4).client(() -> mc.setScreen(null)).server(p -> p.getInventory().clear());
    }

    // ---- Під кригою ----

    void ice() {
        step("a lake is poured").ticks(60).server(p -> {
            go(p, LX, TOP + 12, LZ, 0, 30);
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            lake(p.getServerWorld());
        });
        pond("a frozen lake", 9000, p -> {
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            wits(p, 100);
        }).ticks(60).check(p -> {
            BlockPos.Mutable b = new BlockPos.Mutable();
            double lid = Ice.lid(p.getServerWorld(), b, LX, LZ, TOP), top = Ice.top(p.getServerWorld(), b, LX, LZ, TOP);
            LOG.info("SMOKE ice: lid {} top {} place {}", lid - TOP, top - TOP, Rime.place(p.getServerWorld(), p.getPos(), 13));
            return Ice.is(p.getServerWorld().getBlockState(BlockPos.ofFloored(LX, TOP - 1, LZ))) && lid == TOP - 1 && top == TOP && Rime.place(p.getServerWorld(), p.getPos(), 13) != null;
        }).photo();
        pond("somebody swims below", 9000, p -> {
            sturdy(p);
            under(p, 0, 5);
        });
        step("only a shadow under the ice").ticks(70).each(this::bleed, () -> eye(foe, 0)).check(p -> {
            LOG.info("SMOKE rime: {}", rime().plot());
            return !rime().exposed() && foe.getY() < TOP - 1 && lost == 0;
        }).photo();
        String[] names = {"hit", "floe", "fin", "leap", "shards", "feint"};
        for (int i = 0; i < 6; i++) {
            int k = i;
            pond("under ice: " + names[k], 9000, p -> {
                sturdy(p);
                under(p, k == Rime.FIN ? 9 : 3, 7);
            });
            step("it does " + names[k]).ticks(230).server(p -> rime().wish(k)).each(p -> {
                bleed(p);
                flag |= rime().exposed();
            }, () -> {
                eye(foe, 0);
                drawn = Math.max(drawn, Frost.drawn);
            }).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE under ice {}: hurt {} seen {} cracks {} {}", names[k], lost, flag, drawn, rime().plot());
                return lost > 0;
            }).clientCheck(() -> drawn > 0).photo();
            step("a moment after " + names[k]).ticks(5).each(this::bleed, () -> eye(foe, 0)).photo();
        }
        pond("I step aside", 9000, p -> {
            sturdy(p);
            under(p, 3, 6);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        });
        step("and it is stuck").ticks(120).server(p -> {
            began = -1;
            rime().wish(Rime.HIT);
        }).each(p -> {
            bleed(p);
            if (beatsOf(p) == 24) go(p, LX, TOP, LZ - 6, 0, 10);
        }, () -> eye(foe, 0)).until(p -> rime().state() == Rime.STUCK).check(p -> {
            LOG.info("SMOKE stuck: hurt {} {}", lost, rime().plot());
            return lost == 0 && rime().state() == Rime.STUCK && ShadowLogic.said.equals("rime_stuck");
        }).photo();
        step("now it hurts").ticks(70).server(p -> {
            was = foe.getHealth();
            go(p, foe.getX() + 1.6, TOP, foe.getZ() - 2.2, 0, 10);
            foe.damage(p.getDamageSources().playerAttack(p), 10);
            LOG.info("SMOKE hit while stuck: {} -> {}", was, foe.getHealth());
        }).each(this::bleed, () -> eye(foe, 0)).check(p -> was - foe.getHealth() > 7).photo();
        step("it slides back").ticks(90).each(this::bleed, () -> eye(foe, 0)).until(p -> rime().state() == Rime.PROWL).check(p -> rime().state() == Rime.PROWL && !rime().exposed());
        pond("I fall in", 9000, p -> {
            sturdy(p);
            under(p, 2, 8);
        });
        step("it takes me by the leg").ticks(260).server(p -> {
            p.getServerWorld().setBlockState(BlockPos.ofFloored(LX, TOP - 1, LZ), Blocks.WATER.getDefaultState());
            go(p, LX, TOP - 2.6, LZ, 0, 10);
            rime().still(0);
            most = -1;
        }).each(p -> {
            bleed(p);
            if (most != rime().state()) LOG.info("SMOKE drag: {} I am {} {} wet {} hurt {}", rime().plot(), p.getPos().subtract(LX, TOP, LZ), p.squaredDistanceTo(foe), p.isTouchingWater(), lost);
            most = rime().state();
        }, () -> eye(foe, 0)).until(p -> rime().held() == p).check(p -> {
            LOG.info("SMOKE dragged: {}", rime().plot());
            return rime().held() == p && p.getVehicle() == foe;
        }).photo();
        step("deeper and away").ticks(20).each(this::bleed, () -> eye(foe, 0)).check(p -> rime().held() == p).photo();
        step("three blows and it lets go").ticks(70).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) % 9 == 3) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 3);
            }
        }, () -> {
            eye(foe, 0);
            drawn = Math.max(drawn, Frost.drawn);
        }).until(p -> !p.hasVehicle()).check(p -> !p.hasVehicle() && ShadowLogic.said.equals("rime_free"));
        step("light shows the way out").ticks(24).clientCheck(() -> Frost.drawn > 0).photo();
        pond("a rod over the hole", 9000, p -> {
            sturdy(p);
            under(p, 2, 9);
            for (BlockPos b : BlockPos.iterate((int) LX - 1, TOP - 1, (int) LZ + 4, (int) LX + 1, TOP - 1, (int) LZ + 6)) p.getServerWorld().setBlockState(b, Blocks.WATER.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        });
        step("it bites").ticks(300).server(p -> rime().still(900)).each(this::bleed, () -> look(new Vec3d(LX, TOP + 0.4, LZ + 4.6))).at(6, () -> click(1)).until(p -> ShadowLogic.said.equals("rime_bite")).check(p -> {
            LOG.info("SMOKE rod: hook {} {}", p.fishHook, rime().plot());
            return ShadowLogic.said.equals("rime_bite");
        });
        step("and I pull").ticks(40).client(() -> click(1)).each(this::bleed, () -> eye(foe, 0)).check(p -> {
            LOG.info("SMOKE haul: {}", rime().plot());
            return rime().state() == Rime.HAULED && Path.RIME_HAUL.in(data(p));
        }).photo();
        step("it goes back home").ticks(200).each(this::bleed, () -> eye(foe, 0)).until(p -> rime().state() == Rime.PROWL).check(p -> rime().state() == Rime.PROWL);
        pond("a charge under the ice", 9000, p -> {
            sturdy(p);
            under(p, 0, 7);
        });
        step("stunned like a fish").ticks(30).server(p -> p.getServerWorld().createExplosion(null, foe.getX(), foe.getY() + 1, foe.getZ(), 2.5f, World.ExplosionSourceType.TNT)).each(this::bleed, () -> eye(foe, 0)).check(p -> {
            LOG.info("SMOKE blast: said {} {}", ShadowLogic.said, rime().plot());
            return rime().state() == Rime.BREACH || rime().state() == Rime.STUCK;
        }).photo();
        pond("a hole heals", 9000, p -> under(p, 9, 9).still(6000));
        step("open water").ticks(8).server(p -> Ice.shatter(p.getServerWorld(), new Vec3d(LX, TOP, LZ + 5), 2.6, 30)).check(p -> !Ice.is(p.getServerWorld().getBlockState(BlockPos.ofFloored(LX, TOP - 1, LZ + 5)))).photo();
        step("ice again").ticks(260).until(p -> {
            for (BlockPos b : BlockPos.iterate((int) LX - 3, TOP - 1, (int) LZ + 2, (int) LX + 3, TOP - 1, (int) LZ + 8)) if (!Ice.is(p.getServerWorld().getBlockState(b))) return false;
            return true;
        }).check(p -> Ice.is(p.getServerWorld().getBlockState(BlockPos.ofFloored(LX, TOP - 1, LZ + 5))));
        step("the last of it").ticks(60).server(p -> {
            sturdy(p);
            began = -1;
            rime().still(0);
        }).each(p -> {
            bleed(p);
            if (beatsOf(p) < 30) return;
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), 900);
        }, () -> eye(foe, 0)).until(p -> !foe.isAlive() && Path.RIME.in(data(p))).check(p -> {
            int n = p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(30), e -> e.getStack().isOf(Rime.HOLE)).size();
            LOG.info("SMOKE rime is dead: {} path {} holes {}", !foe.isAlive(), Path.RIME.in(data(p)), n);
            return (n > 0 || holds(p, Rime.HOLE)) && Path.RIME.in(data(p));
        }).photo();
        pond("nobody yet", 9000, p -> {
            foe = null;
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            p.getServerWorld().setTimeOfDay(24000 * 40 + 6000);
        });
        step("it comes by itself").ticks(2400).server(p -> {
            began = -1;
            ua.shadowself.Wonder.off = false;
            ua.shadowself.Rules.set(p, ua.shadowself.Rules.Rule.WONDERS.ordinal(), 100);
            p.getServer().getTickManager().setTickRate(100);
        }).each(p -> {
            foe = near(p, Rime.class, 40);
        }, () -> {
        }).until(p -> foe != null).check(p -> {
            LOG.info("SMOKE it came after {}", beatsOf(p));
            p.getServer().getTickManager().setTickRate(20);
            ua.shadowself.Wonder.off = true;
            return foe != null;
        });
        scene("a hole in the pocket", 30, 9000, p -> {
            if (foe != null) foe.discard();
            herd.clear();
            for (int i = 0; i < 4; i++) herd.add(husk(p, FX + (i - 1.5) * 1.1, FZ + 7 + i % 2));
            for (HuskEntity h : herd) h.setAiDisabled(false);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 600, 4));
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Rime.HOLE));
        });
        step("it opens under them").ticks(30).each(p -> {
            for (HuskEntity h : herd) flag |= h.getY() > GROUND + 0.8;
        }, () -> eye(herd.get(1), 0.6)).at(4, () -> click(1)).check(p -> {
            int n = 0;
            for (HuskEntity h : herd) if (h.getHealth() < h.getMaxHealth()) n++;
            LOG.info("SMOKE pocket hole: hurt {} thrown {} said {}", n, flag, ShadowLogic.said);
            return n >= 2 && flag;
        }).photo();
        step("and closes").ticks(50).check(p -> near(p, Rime.class, 30) == null);
    }

    // ---- Опудало ----

    /** Грядки з пшеницею на півночі, хата з дверима на півдні. */
    static Vec3d[] farm(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        int x0 = (int) FX, z0 = (int) FZ;
        for (int x = -5; x <= 5; x++) for (int z = 5; z <= 15; z++) {
            BlockPos b = new BlockPos(x0 + x, GROUND - 1, z0 + z);
            if (x == 0) w.setBlockState(b, Blocks.WATER.getDefaultState(), 2);
            else {
                w.setBlockState(b, Blocks.FARMLAND.getDefaultState().with(net.minecraft.block.FarmlandBlock.MOISTURE, 7), 2);
                w.setBlockState(b.up(), Blocks.WHEAT.getDefaultState().with(CropBlock.AGE, 2 + Math.floorMod(x * 7 + z * 3, 5)), 2);
            }
        }
        for (BlockPos b : BlockPos.iterate(x0 - 3, GROUND, z0 - 15, x0 + 3, GROUND + 3, z0 - 9)) {
            boolean side = b.getX() == x0 - 3 || b.getX() == x0 + 3, end = b.getZ() == z0 - 15 || b.getZ() == z0 - 9;
            w.setBlockState(b, side && end ? Blocks.OAK_LOG.getDefaultState() : side || end ? Blocks.OAK_PLANKS.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
        for (int i = 0; i < 5; i++) for (int z = -16; z <= -8; z++) for (int s : new int[]{-4 + i, 4 - i}) w.setBlockState(new BlockPos(x0 + s, GROUND + 3 + i, z0 + z), i == 4 ? Blocks.DARK_OAK_PLANKS.getDefaultState() : Blocks.DARK_OAK_STAIRS.getDefaultState().with(net.minecraft.block.StairsBlock.FACING, s < 0 ? Direction.EAST : Direction.WEST), 2);
        for (int i = 0; i < 3; i++) for (int x = -3 + i; x <= 3 - i; x++) for (int z : new int[]{-15, -9}) w.setBlockState(new BlockPos(x0 + x, GROUND + 4 + i, z0 + z), Blocks.OAK_PLANKS.getDefaultState(), 2);
        for (int x : new int[]{-2, 2}) w.setBlockState(new BlockPos(x0 + x, GROUND + 1, z0 - 9), Blocks.GLASS.getDefaultState(), 2);
        w.setBlockState(new BlockPos(x0, GROUND + 2, z0 - 13), Blocks.LANTERN.getDefaultState(), 2);
        BlockState door = Blocks.OAK_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH);
        w.setBlockState(new BlockPos(x0, GROUND, z0 - 9), door, 2);
        w.setBlockState(new BlockPos(x0, GROUND + 1, z0 - 9), door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        return Straw.plot(w, p);
    }

    private Straw stands(ServerPlayerEntity p) {
        Vec3d[] at = farm(p);
        if (at == null) throw new IllegalStateException("no field");
        Straw s = Straw.create(p.getServerWorld(), at[0], at[1], 30, p.getUuid());
        foe = s;
        return s;
    }

    void straws() {
        scene("a field of wheat", 30, 9000, p -> {
            wits(p, 100);
            go(p, FX + 6.5, GROUND, FZ + 1, 180, 4);
            p.setHeadYaw(180);
            sturdy(p);
            stands(p);
            was = foe.getPos().distanceTo(new Vec3d(FX, GROUND, FZ - 8));
        });
        step("somebody stands there").ticks(60).each(this::bleed, () -> eye(foe, 1.4)).check(p -> {
            LOG.info("SMOKE straw: {} from home {} said {}", straw().plot(), was, ShadowLogic.said);
            return straw().mode() == Straw.STANDS && foe.getVelocity().horizontalLength() < 0.001 && ShadowLogic.said.equals("straw_seen");
        }).photo();
        step("a morning, and I look away").ticks(60).server(p -> p.getServerWorld().setTimeOfDay(24000 + 600)).each(this::bleed, () -> look(new Vec3d(FX + 30, GROUND + 2, FZ + 3))).until(p -> straw().row() == 1).check(p -> {
            LOG.info("SMOKE next morning: {}", straw().plot());
            return straw().row() == 1;
        });
        step("one row closer").ticks(30).each(this::bleed, () -> eye(foe, 1.4)).check(p -> {
            double d = foe.getPos().distanceTo(new Vec3d(FX, GROUND, FZ - 8));
            LOG.info("SMOKE closer: {} -> {}", was, d);
            return d < was - 1.5;
        }).photo();
        step("five more mornings").ticks(20).server(p -> {
            go(p, FX + 4.5, GROUND, FZ - 2, 0, 4);
            straw().dawn(5);
        }).each(this::bleed, () -> eye(foe, 1.4)).check(p -> {
            LOG.info("SMOKE at the door: {} at {}", straw().plot(), foe.getPos().subtract(FX, GROUND, FZ));
            return straw().row() == Straw.ROWS && foe.getPos().distanceTo(new Vec3d(FX, GROUND, FZ - 7.5)) < 3;
        }).photo();
        step("it is saved with the world").ticks(4).check(p -> {
            net.minecraft.nbt.NbtCompound n = new net.minecraft.nbt.NbtCompound();
            return foe.shouldSave() && foe.saveNbt(n) && n.getInt("row") == Straw.ROWS && n.contains("homeX");
        });
        scene("night in the field", 30, 18000, p -> {
            sturdy(p);
            go(p, FX + 7, GROUND, FZ, 180, 4);
            p.setHeadYaw(180);
            stands(p);
            straw().dawn(3);
            go(p, FX + 7, GROUND, FZ - 3, -90, 4);
        });
        step("it walks while I do not look").ticks(340).server(p -> was = foe.distanceTo(p)).each(this::bleed, () -> look(new Vec3d(FX + 30, GROUND + 2, FZ - 3))).until(p -> ShadowLogic.said.equals("straw_back")).check(p -> {
            LOG.info("SMOKE creeps: {} -> {} said {} {}", was, foe.distanceTo(p), ShadowLogic.said, straw().plot());
            return foe.distanceTo(p) < 4 && ShadowLogic.said.equals("straw_back");
        });
        step("I turn round").ticks(16).each(this::bleed, () -> eye(foe, 1.4)).photo();
        scene("I hit it by day", 30, 9000, p -> {
            sturdy(p);
            go(p, FX + 7, GROUND, FZ, 180, 4);
            p.setHeadYaw(180);
            stands(p);
            straw().dawn(2);
            go(p, FX + 2, GROUND, FZ, 0, 20);
        });
        step("only straw").ticks(30).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 900)).each(this::bleed, () -> eye(foe, 0.3)).check(p -> {
            LOG.info("SMOKE heap: {} said {}", straw().plot(), ShadowLogic.said);
            return straw().mode() == Straw.HEAP && foe.isAlive() && ShadowLogic.said.equals("straw_heap");
        }).photo();
        step("and in the morning it stands again").ticks(60).server(p -> p.getServerWorld().setTimeOfDay(24000 * (p.getServerWorld().getTimeOfDay() / 24000 + 1) + 500)).each(this::bleed, () -> look(new Vec3d(FX + 2, GROUND + 2, FZ - 30))).until(p -> straw().mode() == Straw.STANDS).check(p -> straw().mode() == Straw.STANDS && straw().row() == 3);
        String[] names = {"fork", "spin", "crows", "sink", "crowd"};
        for (int i = 0; i < 5; i++) {
            int k = i;
            scene("straw: " + names[k], 30, 18000, p -> {
                glim(p, 8);
                sturdy(p);
                foe = Straw.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + (k == Straw.SPIN ? 4 : 6)), new Vec3d(FX, GROUND, FZ - 8), 30, p.getUuid());
                straw().wakes(p, null);
                straw().still(200);
            });
            step("it does " + names[k]).ticks(200).server(p -> straw().wish(k)).each(this::bleed, () -> eye(foe, 1.2)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE straw {}: hurt {} {}", names[k], lost, straw().plot());
                return lost > 0;
            }).photo();
            if (k == Straw.SPIN) step("its head goes round").ticks(80).each(this::bleed, () -> eye(foe, 1.2)).until(p -> straw().dizzy() > 0).check(p -> straw().dizzy() > 0).photo();
        }
        scene("five alike", 30, 18000, p -> {
            glim(p, 8);
            sturdy(p);
            foe = Straw.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 6), new Vec3d(FX, GROUND, FZ - 8), 30, p.getUuid());
            straw().wakes(p, null);
            straw().still(400);
        });
        step("which one is it").ticks(40).server(p -> straw().wish(Straw.CROWD)).each(this::bleed, () -> eye(foe, 1.2)).check(p -> count(p, Straw.class, 12) >= 4).photo();
        step("not this one").ticks(6).server(p -> {
            for (Straw s : p.getServerWorld().getEntitiesByClass(Straw.class, p.getBoundingBox().expand(12), Straw::copy)) {
                s.damage(p.getDamageSources().playerAttack(p), 3);
                break;
            }
        }).each(this::bleed, () -> {
        }).check(p -> p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS));
        step("this one").ticks(20).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 3)).each(this::bleed, () -> eye(foe, 1.2)).check(p -> {
            LOG.info("SMOKE found: {} said {}", straw().plot(), ShadowLogic.said);
            return straw().dizzy() > 0 && count(p, Straw.class, 20) == 1 && ShadowLogic.said.equals("straw_found");
        }).photo();
        step("no more straw").ticks(40).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, () -> {
        }).until(p -> holds(p, Straw.BRIM)).check(p -> holds(p, Straw.BRIM) && Path.STRAW.in(data(p))).photo();
        scene("it is only cold", 30, 9000, p -> {
            sturdy(p);
            go(p, FX + 7, GROUND, FZ, 180, 4);
            p.setHeadYaw(180);
            stands(p);
            straw().dawn(1);
            go(p, foe.getX() + 0.4, GROUND, foe.getZ() - 2.4, 0, 0);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.RED_WOOL));
        });
        step("a scarf").ticks(40).server(p -> p.interact(foe, Hand.MAIN_HAND)).each(this::bleed, () -> eye(foe, 1.5)).check(p -> {
            LOG.info("SMOKE scarf: {} {}", straw().plot(), straw().scarf());
            return straw().mode() == Straw.PAL && straw().scarf() >= 0 && Path.STRAW_SPARE.in(data(p));
        }).photo();
        step("it guards the field").ticks(280).server(p -> {
            go(p, FX + 12, GROUND, FZ + 1, -90, 0);
            herd.clear();
            herd.add(husk(p, foe.getX() + 3, foe.getZ() + 1));
            herd.get(0).setAiDisabled(false);
            was = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 5, GROUND, (int) FZ + 5, (int) FX + 5, GROUND, (int) FZ + 15)) if (p.getServerWorld().getBlockState(b).getBlock() instanceof CropBlock) was += p.getServerWorld().getBlockState(b).get(CropBlock.AGE);
        }).each(this::bleed, () -> look(new Vec3d(FX + 40, GROUND + 2, FZ + 1))).check(p -> {
            double now = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 5, GROUND, (int) FZ + 5, (int) FX + 5, GROUND, (int) FZ + 15)) if (p.getServerWorld().getBlockState(b).getBlock() instanceof CropBlock) now += p.getServerWorld().getBlockState(b).get(CropBlock.AGE);
            LOG.info("SMOKE guard: crops {} -> {}, husk at {}", was, now, herd.get(0).distanceTo(foe));
            return now > was + 2 && herd.get(0).distanceTo(foe) > 7;
        });
        step("a gift on the doorstep").ticks(80).server(p -> p.getServerWorld().setTimeOfDay(24000 * (p.getServerWorld().getTimeOfDay() / 24000 + 1) + 500)).each(this::bleed, () -> {
        }).until(p -> ShadowLogic.said.equals("straw_gift")).check(p -> ShadowLogic.said.equals("straw_gift") && !p.getServerWorld().getEntitiesByClass(ItemEntity.class, new net.minecraft.util.math.Box(new BlockPos((int) FX, GROUND, (int) FZ - 7)).expand(3), e -> true).isEmpty());
        scene("under its hat", 30, 18000, p -> {
            glim(p, 9);
            p.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Straw.BRIM));
            foe = husk(p, FX, FZ + 9);
            husk(p).setAiDisabled(true);
        });
        step("I stand like straw").ticks(60).check(p -> ShadowLogic.said.equals("hat_still"));
        step("and it walks past").ticks(60).server(p -> {
            husk(p).setAiDisabled(false);
            husk(p).setTarget(null);
        }).check(p -> {
            LOG.info("SMOKE hat: target {}", husk(p).getTarget());
            return husk(p).getTarget() == null;
        }).client(() -> view(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT)).photo();
        step("a hat from the side").ticks(4).client(this::own);
    }

    private HuskEntity husk(ServerPlayerEntity p) {
        return (HuskEntity) foe;
    }

    // ---- Кості ----

    void dice() {
        scene("two bones", 30, 9000, p -> {
            sturdy(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Dice.BONES));
        });
        step("they roll").ticks(18).client(() -> mc.player.setPitch(34)).at(3, () -> click(1)).clientCheck(() -> Roll.drawn == 2).photo();
        step("and lie still").ticks(34).check(p -> Dice.rule(p) != null && Path.DICE.in(data(p)) && p.getItemCooldownManager().isCoolingDown(Dice.BONES)).clientCheck(() -> Roll.rule() >= 0).photo();
        bones(Dice.Rule.ARROWS, p -> {
            SkeletonEntity s = mob(p, EntityType.SKELETON, FX, FZ + 9);
            s.setAiDisabled(true);
            s.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET)); // удень він горить
            s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(200);
            foe = s;
        });
        step("an arrow comes back").ticks(50).server(p -> {
            ArrowEntity a = new ArrowEntity(p.getServerWorld(), foe, new ItemStack(Items.ARROW), null);
            Vec3d to = p.getEyePos().subtract(foe.getEyePos());
            a.setPosition(foe.getEyePos().add(to.normalize()));
            a.setVelocity(to.x, to.y + 0.9, to.z, 1.6f, 0);
            p.getServerWorld().spawnEntity(a);
            foe.setHealth(200);
            was = foe.getHealth();
        }).each(this::bleed, () -> eye(foe, 1)).check(p -> {
            LOG.info("SMOKE arrows: me {} him {} -> {}", lost, was, foe.getHealth());
            return lost == 0 && foe.getHealth() < was;
        });
        bones(Dice.Rule.JUMP, p -> {
        });
        step("three times higher").ticks(70).server(p -> best = 0).client(() -> hold("j")).each(p -> {
            bleed(p);
            best = Math.max(best, p.getY() - GROUND);
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE jump: {} hurt {}", best, lost);
            return best > 3.2 && best < 5 && lost == 0;
        });
        step("down again").ticks(30).client(this::hold);
        bones(Dice.Rule.SHADOW, p -> {
            foe = husk(p, FX, FZ + 7);
            husk(p).setAiDisabled(false);
        });
        step("the shadow fights for me").ticks(120).each(this::bleed, () -> eye(foe, 1)).until(p -> foe.getHealth() < foe.getMaxHealth() - 10).check(p -> {
            LOG.info("SMOKE shadows {} foe {}", count(p, ShadowEntity.class, 20), foe.getHealth());
            return count(p, ShadowEntity.class, 24) >= 3 && foe.getHealth() < foe.getMaxHealth();
        }).photo();
        bones(Dice.Rule.PAIN, p -> foe = husk(p, FX, FZ + 2.4));
        step("who hits is hurt").ticks(10).server(p -> {
            was = foe.getHealth();
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(foe), 10);
        }).check(p -> {
            LOG.info("SMOKE pain: me {} him {} -> {}", p.getHealth(), was, foe.getHealth());
            return foe.getHealth() < was - 5;
        });
        bones(Dice.Rule.SHOVE, p -> {
            foe = husk(p, FX, FZ + 2.2);
            foe.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0);
            husk(p).setAiDisabled(false);
        });
        step("four times farther").ticks(40).server(p -> {
            p.attack(foe);
        }).each(this::bleed, () -> eye(foe, 1)).check(p -> {
            LOG.info("SMOKE shove: {}", foe.getZ() - FZ);
            return foe.getZ() - FZ > 5;
        });
        bones(Dice.Rule.LUCK, p -> foe = husk(p, FX, FZ + 3));
        step("death misses").ticks(10).server(p -> {
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(foe), 100000);
        }).check(p -> {
            LOG.info("SMOKE luck: {} said {}", p.getHealth(), ShadowLogic.said);
            return p.isAlive() && p.getHealth() > p.getMaxHealth() * 0.4f && Dice.rule(p) == null && ShadowLogic.said.equals("dice_missed");
        }).photo();
        twists();
        step("all six were seen").ticks(4).check(p -> {
            double jump = p.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH), hit = p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_KNOCKBACK);
            LOG.info("SMOKE after the dice: jump {} shove {} path {}", jump, hit, Path.DICE_ALL.in(data(p)));
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            return jump < 0.6 && hit < 0.1 && Path.DICE_ALL.in(data(p));
        });
    }

    private void bones(Dice.Rule r, Consumer<ServerPlayerEntity> more) {
        scene("the dice say " + r.id(), 30, 9000, p -> {
            sturdy(p);
            more.accept(p);
            Dice.roll(p, r.ordinal(), r == Dice.Rule.ARROWS ? 4 : 0);
        }).ticks(42).check(p -> Dice.rule(p) == r).clientCheck(() -> Roll.rule() == r.ordinal());
    }

    /** Чорна кість: біла тим часом показує те, що нічому не заважає. */
    private void dark(Dice.Twist u, Consumer<ServerPlayerEntity> more) {
        scene("the black die says " + u.id(), 30, 9000, p -> {
            sturdy(p);
            more.accept(p);
            Dice.roll(p, u.ordinal() == 5 ? 4 : 5, u.ordinal());
        }).ticks(44).check(p -> Dice.twist(p) == u).clientCheck(() -> Roll.twist() == u.ordinal());
    }

    private void twists() {
        dark(Dice.Twist.SLOW, p -> {
            foe = husk(p, FX, FZ + 9);
            husk(p).setAiDisabled(false);
        });
        step("they wade").ticks(20).check(p -> foe.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS)).photo();
        dark(Dice.Twist.GOLD, p -> foe = mob(p, EntityType.COW, FX, FZ + 3));
        step("twice the loot").ticks(12).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 900)).check(p -> {
            int beef = 0, gold = 0;
            for (ItemEntity i : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(8), e -> true)) {
                if (i.getStack().isOf(Items.BEEF)) beef += i.getStack().getCount();
                if (i.getStack().isOf(Items.GOLD_NUGGET)) gold++;
            }
            LOG.info("SMOKE gold: beef {} nuggets {}", beef, gold);
            return beef >= 2 && beef % 2 == 0 && gold == 1;
        });
        dark(Dice.Twist.SMALL, p -> {
        });
        step("knee high").ticks(10).check(p -> {
            LOG.info("SMOKE small: {}", p.getHeight());
            return p.getHeight() < 0.95;
        }).client(() -> view(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT)).photo();
        dark(Dice.Twist.GIANT, p -> {
        });
        step("big as a house").ticks(10).check(p -> {
            LOG.info("SMOKE giant: {}", p.getHeight());
            return p.getHeight() > 2.8;
        }).client(() -> view(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT)).photo();
        dark(Dice.Twist.PULL, p -> {
        });
        step("everything to me").ticks(50).server(p -> {
            for (int i = 0; i < 5; i++) p.getServerWorld().spawnEntity(new ItemEntity(p.getServerWorld(), FX + 7 * Math.cos(i), GROUND + 0.3, FZ + 7 * Math.sin(i), new ItemStack(Items.APPLE)));
        }).check(p -> p.getInventory().count(Items.APPLE) == 5);
        dark(Dice.Twist.BLOOM, p -> p.setHealth(60));
        step("flowers after me").ticks(90).client(() -> hold("w")).check(p -> {
            int n = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 2, GROUND, (int) FZ - 1, (int) FX + 2, GROUND, (int) FZ + 14)) if (p.getServerWorld().getBlockState(b).isIn(net.minecraft.registry.tag.BlockTags.SMALL_FLOWERS)) n++;
            LOG.info("SMOKE bloom: {} flowers, health {}", n, p.getHealth());
            return n >= 3 && p.getHealth() > 62;
        }).photo();
        step("enough walking").ticks(4).client(this::hold);
        scene("size comes back", 30, 9000, p -> Dice.roll(p, 5, 4)).ticks(44).check(p -> Math.abs(p.getHeight() - 1.8) < 0.1);
        String[] names = {"arrows", "up", "six", "trade", "dance", "jackpot"};
        for (int i = 0; i < 6; i++) {
            int k = i;
            scene("doubles " + names[k], 30, 9000, p -> {
                sturdy(p);
                herd.clear();
                for (int n = 0; n < 4; n++) herd.add(husk(p, FX + 5 * Math.cos(n * 1.5), FZ + 5 * Math.sin(n * 1.5)));
                for (HuskEntity h : herd) h.setAiDisabled(false);
                if (k == 3) p.setHealth(40);
                if (k > 2) for (HuskEntity h : herd) h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(k == 3 ? 300 : 100); // боси не міняються й не танцюють
                lost = 0;
                was = p.getHealth();
            });
            step("it happens " + names[k]).ticks(k == 1 ? 14 : 60).server(p -> {
                was = p.getHealth();
                Dice.event(p, k);
            }).check(p -> switch (k) {
                case 0 -> herd.stream().allMatch(h -> h.getHealth() < h.getMaxHealth());
                case 1 -> herd.stream().allMatch(h -> h.getY() > GROUND + 2);
                case 2 -> count(p, ShadowEntity.class, 24) >= 6;
                case 3 -> p.getHealth() > 150 && herd.stream().anyMatch(h -> h.getHealth() < h.getMaxHealth() * 0.5f);
                case 4 -> p.getHealth() >= was;
                default -> p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(8), e -> true).size() + p.getInventory().size() > 8;
            }).photo();
        }
    }

    // ---- Плівки ----

    private static double[] over(double... way) {
        for (int i = 0; i + 2 < way.length; i += 3) {
            way[i] += LX - FX;
            way[i + 1] += TOP - GROUND;
        }
        return way;
    }

    /** Плівка на озері: поле не чистимо, лід цілий. */
    private Step onIce(String clip, int ticks, double[] way, long time, Consumer<ServerPlayerEntity> ready, Runnable eyes) {
        return film(clip, ticks, over(way), time, p -> {
            if (foe != null) foe.discard();
            clean(p, 80);
            freeze(p.getServerWorld());
            go(p, LX, TOP, LZ, 0, 20);
            p.getInventory().clear();
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            ready.accept(p);
        }, eyes);
    }

    void winterFilms() {
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        step("a lake is poured").ticks(80).server(p -> {
            go(p, LX, TOP + 12, LZ, 0, 30);
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            lake(p.getServerWorld());
        }).client(() -> stay = true).check(p -> true);
        step("on the ice").ticks(40).server(p -> {
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            go(p, LX, TOP, LZ, 0, 20);
        }).check(p -> true);
        onIce("fr-under", 250, new double[]{-5.4, 5.6, -5, 0, -0.6, 1.4, -4.4, 4.4, -5.6, 0, 0.4, 1, 62}, 10300, p -> under(p, 7, 3), () -> {
            gaze(foe, 0, 0.1f);
            remote(this::bleed);
        }).at(120, () -> remote(p -> rime().wish(Rime.HIT))).at(142, () -> hold("s")).at(156, this::hold).at(178, () -> remote(p -> {
            go(p, foe.getX() - foe.getRotationVector().x * 0.4 + 1.9, TOP, foe.getZ() - 1.6, 0, 20);
        })).at(190, () -> bash(7)).at(203, () -> bash(7)).at(216, () -> bash(7));
        onIce("fr-floe", 190, new double[]{6.6, 6.4, -6, 0, -0.2, 0, 5.6, 5.2, -6.2, 0, 0.6, 0, 62}, 10300, p -> under(p, 7, 3), () -> {
            gaze(foe, 0, 0.1f);
            remote(this::bleed);
        }).at(10, () -> remote(p -> rime().wish(Rime.FLOE)));
        onIce("fr-fin", 150, new double[]{-7.6, 4.6, -4.6, 0, 0.1, 1.6, -6.8, 4, -4.4, 0, 0.2, 1.4, 64}, 10300, p -> under(p, 4, 9), () -> {
            gaze(foe, 0.6, 0.14f);
            remote(this::bleed);
        }).at(6, () -> remote(p -> rime().wish(Rime.FIN)));
        onIce("fr-leap", 130, new double[]{7.4, 2.9, -4.2, 0, 1.3, 1.6, 6.8, 2.5, -4.4, 0, 1.3, 1.2, 66}, 10300, p -> under(p, 2, 7), () -> {
            gaze(foe, 0.6, 0.14f);
            remote(this::bleed);
        }).at(6, () -> remote(p -> rime().wish(Rime.LEAP)));
        onIce("fr-spit", 150, new double[]{5.6, 2.6, -2.6, 0, 1, 3, 5, 2.2, -2.2, 0, 1, 3.4, 62}, 10300, p -> under(p, 0, 7), () -> {
            gaze(foe, 1, 0.14f);
            remote(this::bleed);
        }).at(6, () -> remote(p -> rime().wish(Rime.SHARDS)));
        onIce("fr-drag", 150, new double[]{9, -4.2, -6.4, 0, -3, 1, 9.4, -4, -4.6, 1, -3, 2, 66}, 10300, p -> {
            under(p, 1, 8);
            p.getServerWorld().setBlockState(BlockPos.ofFloored(LX, TOP - 1, LZ), Blocks.WATER.getDefaultState());
            go(p, LX, TOP - 2.6, LZ, 0, 10);
            rime().still(0);
        }, () -> {
            gaze(foe, 0, 0.14f);
            remote(p -> {
                bleed(p);
                p.setAir(300);
                if (p.hasVehicle() && beatsOf(p) > 96 && beatsOf(p) % 10 == 0) {
                    p.swingHand(Hand.MAIN_HAND, true);
                    foe.timeUntilRegen = 0;
                    foe.damage(p.getDamageSources().playerAttack(p), 3);
                }
            });
        });
        onIce("fr-haul", 300, new double[]{7, 3, -3.4, 0, 0.8, 3, 6.2, 2.6, -4, 0, 0.9, 1, 62}, 10300, p -> {
            under(p, 1, 9);
            for (BlockPos b : BlockPos.iterate((int) LX - 1, TOP - 1, (int) LZ + 4, (int) LX + 1, TOP - 1, (int) LZ + 6)) p.getServerWorld().setBlockState(b, Blocks.WATER.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
            rime().still(900);
        }, () -> {
            if (!flag) look(new Vec3d(LX, TOP + 0.4, LZ + 4.6));
            else gaze(foe, 0.3, 0.14f);
            remote(p -> {
                bleed(p);
                if (!flag && ShadowLogic.said.equals("rime_bite")) {
                    flag = true;
                    began = -1;
                } else if (flag && beatsOf(p) == 20 && p.fishHook != null) {
                    p.getMainHandStack().use(p.getServerWorld(), p, Hand.MAIN_HAND);
                    p.swingHand(Hand.MAIN_HAND, true);
                } else if (flag && beatsOf(p) > 50 && beatsOf(p) % 11 == 0 && rime().state() == Rime.HAULED) {
                    p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                    if (p.squaredDistanceTo(foe) > 12) p.requestTeleport(foe.getX() + 1.7, TOP, foe.getZ() - 1.6);
                    p.swingHand(Hand.MAIN_HAND, true);
                    foe.timeUntilRegen = 0;
                    foe.damage(p.getDamageSources().playerAttack(p), 7);
                }
            });
        }).at(6, () -> click(1));
        step("back to the field").ticks(40).server(p -> go(p, FX, GROUND, FZ, 0, 0)).client(() -> stay = false).check(p -> true);
        film("fr-pocket", 90, new double[]{5.8, 2.2, 0.6, 0, 0.8, 4.6, 5, 1.8, 1, 0, 1.2, 5, 60}, 10300, p -> {
            firm(p);
            herd.clear();
            for (int i = 0; i < 4; i++) herd.add(husk(p, FX + (i - 1.5) * 1.1, FZ + 5.6 + i % 2));
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Rime.HOLE));
        }, () -> {
            if (now() < 20) look(new Vec3d(FX, GROUND + 0.3, FZ + 6));
        }).at(16, () -> click(1));
        film("fr-rows", 330, new double[]{-13, 4.6, -3, 0, 0.8, 3, -10.5, 3.6, -4.4, 0, 1, -3.4, 60}, 24000 * 3 + 700, p -> {
            go(p, FX + 9, GROUND, FZ - 16, 0, 0);
            firm(p);
            Vec3d[] at = farm(p);
            foe = Straw.create(p.getServerWorld(), at == null ? new Vec3d(FX + 0.5, GROUND, FZ + 14) : at[0], new Vec3d(FX, GROUND, FZ - 7.4), 30, p.getUuid());
        }, () -> remote(p -> {
            int t = beatsOf(p), d = t / 44, k = t % 44;
            p.getServerWorld().setTimeOfDay(24000 * (4 + d) + (k < 30 ? 700 + 380L * k : 12100 + 850L * (k - 30)));
            if (k == 38 && d < 6) straw().dawn(1);
        }));
        film("fr-straw", 430, new double[]{-6.4, 2.8, -3.2, 0.4, 1, 3, -5.6, 2.4, -2.8, 0.4, 1, 3.2, 62}, 13500, p -> {
            glim(p, 15);
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            foe = Straw.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), new Vec3d(FX, GROUND, FZ - 8), 30, p.getUuid());
            straw().wakes(p, null);
            straw().still(30);
        }, () -> {
            gaze(foe, 1.2, 0.2f);
            remote(this::spares);
        }).at(40, () -> beside(0.5, 7, Straw.FORK)).at(92, () -> beside(1.2, 6.5, Straw.SINK)).at(150, () -> beside(0, 5.5, Straw.SPIN)).at(262, () -> beside(1, 7.5, Straw.CROWS)).at(352, () -> beside(0, 5, Straw.CROWD));
        film("fr-scarf", 170, new double[]{3.6, 1.9, 5.4, 0.2, 1.3, 9, 3, 1.7, 6, 0.2, 1.4, 9, 56}, 1800, p -> {
            firm(p);
            farm(p);
            foe = Straw.create(p.getServerWorld(), new Vec3d(FX + 1.2, GROUND, FZ + 9), new Vec3d(FX, GROUND, FZ - 7.4), 30, p.getUuid());
            go(p, FX + 0.9, GROUND, FZ + 7, 0, 0);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.RED_WOOL));
        }, () -> gaze(foe, 1.6, 0.3f)).at(50, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            p.interact(foe, Hand.MAIN_HAND);
        }));
        film("fr-dice", 120, new double[]{1.9, 1.5, 0.8, 0, 0.3, 2.3, 1.5, 1.1, 1.2, 0, 0.2, 2.3, 50}, 10300, p -> {
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Dice.BONES));
        }, () -> mc.player.setPitch(32)).at(14, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            Dice.roll(p, 1, 5);
        }));
        film("fr-giant", 110, new double[]{6.4, 2.6, 5.6, 0, 1.3, 0, 5.6, 2.2, 6.2, 0, 1.4, 0, 60}, 10300, p -> {
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            herd.clear();
            for (int i = 0; i < 2; i++) herd.add(husk(p, FX - 2.5 + 5 * i, FZ + 1.5));
            Dice.roll(p, 5, 3);
        }, () -> mc.player.setPitch(4));
        film("fr-small", 110, new double[]{3.4, 1.4, 3, 0, 0.5, 0, 3, 1.1, 3.2, 0, 0.5, 0, 56}, 10300, p -> {
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            herd.clear();
            herd.add(husk(p, FX - 1.6, FZ + 0.6));
            Dice.roll(p, 5, 2);
        }, () -> mc.player.setPitch(4));
        film("fr-dance", 150, new double[]{6.4, 3, 6.2, 0, 0.9, 0, 5.4, 2.6, 6.6, 0, 1, 0, 62}, 10300, p -> {
            firm(p);
            herd.clear();
            net.minecraft.entity.EntityType<?>[] who = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.COW, EntityType.SPIDER, EntityType.PIG};
            for (int i = 0; i < 6; i++) {
                net.minecraft.entity.mob.MobEntity m = (net.minecraft.entity.mob.MobEntity) who[i].create(p.getServerWorld());
                m.refreshPositionAndAngles(FX + 3.4 * Math.cos(i * 1.047), GROUND, FZ + 3.4 * Math.sin(i * 1.047), i * 60, 0);
                m.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                p.getServerWorld().spawnEntity(m);
            }
        }, () -> mc.player.setPitch(4)).at(14, () -> remote(p -> Dice.event(p, 4)));
        film("fr-jackpot", 110, new double[]{3.6, 2.2, 3.4, 0, 0.7, 1, 3, 1.9, 3.8, 0, 0.8, 1, 58}, 10300, p -> firm(p), () -> mc.player.setPitch(20)).at(10, () -> remote(p -> Dice.event(p, 5)));
        film("fr-bloom", 130, new double[]{5.4, 2.6, 1, 0, 0.5, 4, 4.6, 2.2, 3, 0, 0.5, 7, 60}, 10300, p -> {
            firm(p);
            Dice.roll(p, 4, 5);
        }, () -> mc.player.setPitch(6)).at(34, () -> hold("w")).at(124, this::hold);
        film("fr-jump", 130, new double[]{7, 2.2, 1, 0, 2, 4, 6.4, 2, 2, 0, 2.2, 5, 64}, 10300, p -> {
            firm(p);
            Dice.roll(p, 1, false);
        }, () -> mc.player.setPitch(0)).at(46, () -> hold("wj")).at(122, this::hold);
        film("fr-arrows", 130, new double[]{6.4, 2.4, -1.4, 0, 1.2, 4, 5.8, 2, -1, 0, 1.2, 4.4, 60}, 10300, p -> {
            firm(p);
            Dice.roll(p, 0, false);
            herd.clear();
            for (int i = 0; i < 3; i++) {
                SkeletonEntity s = mob(p, EntityType.SKELETON, FX - 2.4 + i * 2.4, FZ + 9);
                s.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BOW));
                s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60);
                s.setHealth(60);
                s.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                s.setAiDisabled(true);
            }
        }, () -> {
            look(new Vec3d(FX, GROUND + 1.4, FZ + 9));
            remote(p -> {
                bleed(p);
                int t = beatsOf(p);
                if (t < 40 || t % 9 != 0) return;
                List<SkeletonEntity> all = p.getServerWorld().getEntitiesByClass(SkeletonEntity.class, p.getBoundingBox().expand(16), LivingEntity::isAlive);
                if (!all.isEmpty()) all.get(t / 9 % all.size()).shootAt(p, 1);
            });
        });
    }

    /** Кожен новий удар окремою плівкою. Гравець іде навкіс, щоб видно було, куди він б'є. */
    void blowFilms() {
        for (Hit h : hits()) film("fb-" + h.name, h.name.equals("ring") ? 190 : h.name.equals("fists") || h.name.equals("thrice") ? 150 : 120, new double[]{-7.4, 5.2, -3.6, 0, 0.5, h.z * 0.45, -6.6, 4.4, -3.4, 0, 0.5, h.z * 0.45, 62}, 18000, p -> {
            glim(p, 9);
            firm(p);
            wits(p, 100);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            foe = h.who.apply(p);
            foe.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(900);
            foe.setHealth(900);
            ((net.minecraft.entity.mob.MobEntity) foe).setAiDisabled(true);
        }, () -> {
            gaze(foe, 1, 0.2f);
            remote(this::spares);
        }).at(12, () -> remote(p -> {
            ((net.minecraft.entity.mob.MobEntity) foe).setAiDisabled(false);
            h.go.accept(p);
        }));
    }

    private void bash(float n) {
        remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), n);
        });
    }

    private void spares(ServerPlayerEntity p) {
        bleed(p);
        p.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS);
        p.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.DARKNESS);
    }

    private void beside(double x, double z, int trick) {
        remote(p -> {
            p.requestTeleport(FX, GROUND, FZ);
            foe.refreshPositionAndAngles(FX + x, GROUND, FZ + z, 180, 0);
            straw().still(300);
            straw().wish(trick);
        });
    }
}
