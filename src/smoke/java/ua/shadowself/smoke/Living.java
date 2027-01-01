package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssCrane;
import ua.shadowself.AbyssDeer;
import ua.shadowself.AbyssEcho;
import ua.shadowself.AbyssFox;
import ua.shadowself.AbyssJelly;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssTurtle;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Fauna;
import ua.shadowself.Hearth;
import ua.shadowself.Lair;
import ua.shadowself.LairLand;
import ua.shadowself.Lore;
import ua.shadowself.ModBlocks;
import ua.shadowself.ModItems;
import ua.shadowself.Path;
import ua.shadowself.Pit;
import ua.shadowself.PitLand;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Wild;

import java.util.Comparator;
import java.util.List;

/** Живе: тварини Безодні, Лігво, щоденна глибина й мала тінь удома. */
public class Living extends Nadir {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    static final BlockPos MINE = new BlockPos(-390, GROUND, 120);
    private double top;
    private int count, floor;
    private Vec3d eye = Vec3d.ZERO;
    private float eyeYaw, eyePitch;

    static <T extends Entity> T near(ServerPlayerEntity p, Class<T> type, double r) {
        return p.getServerWorld().getEntitiesByClass(type, p.getBoundingBox().expand(r), e -> e.isAlive()).stream().min(Comparator.comparingDouble(e -> e.squaredDistanceTo(p))).orElse(null);
    }

    static int count(ServerPlayerEntity p, Class<? extends Entity> type, double r) {
        return p.getServerWorld().getEntitiesByClass(type, p.getBoundingBox().expand(r), e -> true).size();
    }

    /** Дикий острів, на якому мають жити сарни. */
    private static AbyssLand.Isle meadow() {
        for (int r = 100; r < 900; r += 40) for (int k = 0; k < 24; k++) {
            int x = (int) (Math.cos(k * 0.26) * r), z = (int) (Math.sin(k * 0.26) * r);
            for (AbyssLand.Isle s : AbyssLand.near(x, z, 30)) if (s.wild() && s.r() > 15 && Fauna.herds(s)) return s;
        }
        return AbyssLand.memory(AbyssLand.YAR);
    }

    void descend(String name) {
        ready(name, ShadowWeapon.SWORD, 50, -390.5, 90.5);
        step(name + ": down").ticks(80).server(p -> {
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            Abyss.get(p).bottom = 1;
            Abyss.get(p).memories = 31;
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        }).check(Abyss::within);
    }

    // ---- Перевірка ----

    void beasts() {
        vigil();
        descend("beasts");
        step("two new pools on the dock").ticks(5).server(p -> {
            Abyss.get(p).friends = 0;
            Abyss.get(p).memories = 0;
        }).check(p -> {
            int[] l = AbyssWorks.lair(), k = AbyssWorks.pit();
            return p.getServerWorld().getBlockState(new BlockPos(l[0], AbyssLand.DOCK, l[1])).isOf(AbyssBlocks.POOL) && p.getServerWorld().getBlockState(new BlockPos(k[0], AbyssLand.DOCK, k[1])).isOf(AbyssBlocks.POOL);
        });
        step("cranes on the dock").ticks(400).until(p -> near(p, AbyssCrane.class, 40) != null).check(p -> near(p, AbyssCrane.class, 40) != null);
        step("bow twice").ticks(120).each(p -> {
            AbyssCrane c = near(p, AbyssCrane.class, 60);
            if (c != null && c.squaredDistanceTo(p) > 20 && c.state() != AbyssCrane.FLY) go(p, c.getX() + 2, c.getY(), c.getZ() + 1.5, 0, 10);
        }, () -> {
            int t = mc.player.age % 24;
            hold(t < 8 ? "c" : "");
        }).until(p -> Fauna.friend(p, Fauna.Species.CRANE)).check(p -> {
            LOG.info("SMOKE crane: friend {}, state {}", Fauna.friend(p, Fauna.Species.CRANE), near(p, AbyssCrane.class, 60) == null ? -1 : near(p, AbyssCrane.class, 60).state());
            return Fauna.friend(p, Fauna.Species.CRANE);
        });
        step("it dances").ticks(50).client(this::hold).check(p -> near(p, AbyssCrane.class, 30) != null && near(p, AbyssCrane.class, 30).state() == AbyssCrane.DANCE).photo();
        step("the fox waits").ticks(1000).server(p -> go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0)).until(p -> near(p, AbyssFox.class, 40) != null).check(p -> near(p, AbyssFox.class, 40) != null);
        step("the fox leads").ticks(1500).each(p -> {
            AbyssFox f = near(p, AbyssFox.class, 90);
            if (f != null && p.age % 5 == 0 && f.squaredDistanceTo(p) > 30) go(p, f.getX(), f.getY() + 0.2, f.getZ(), f.getYaw(), 10);
        }, () -> {
        }).until(p -> Fauna.friend(p, Fauna.Species.FOX)).check(p -> {
            LOG.info("SMOKE fox: brought to {}, friend {}", p.getPos(), Fauna.friend(p, Fauna.Species.FOX));
            return Fauna.friend(p, Fauna.Species.FOX);
        }).photo();
        step("a herd on a wild isle").ticks(400).server(p -> {
            AbyssLand.Isle s = meadow();
            Abyss.get(p).memories = 31;
            LOG.info("SMOKE meadow {}", s);
            go(p, s.x() + 0.5, s.top() + 8, s.z() + 0.5, 0, 20);
        }).until(p -> count(p, AbyssDeer.class, 40) >= 3).check(p -> {
            LOG.info("SMOKE herd: {} deer, at {}", count(p, AbyssDeer.class, 40), p.getPos());
            return count(p, AbyssDeer.class, 40) >= 3;
        });
        step("a flower for a deer").ticks(60).server(p -> {
            AbyssDeer d = near(p, AbyssDeer.class, 40);
            go(p, d.getX() + 1, d.getY(), d.getZ(), 90, 10);
            p.getInventory().selectedSlot = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(AbyssBlocks.BLOOM, 3));
            p.interact(d, Hand.MAIN_HAND);
        }).check(p -> {
            LOG.info("SMOKE deer: friend {}, left {}", Fauna.friend(p, Fauna.Species.DEER), p.getMainHandStack());
            return Fauna.friend(p, Fauna.Species.DEER) && p.getMainHandStack().getCount() == 2;
        }).photo();
        step("they cannot be hurt").ticks(30).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            AbyssDeer d = near(p, AbyssDeer.class, 40);
            d.damage(p.getDamageSources().playerAttack(p), 500);
        }).check(p -> count(p, AbyssDeer.class, 60) >= 3 || near(p, AbyssDeer.class, 60) != null);
        step("jellies in the air").ticks(500).until(p -> count(p, AbyssJelly.class, 80) >= 3).check(p -> {
            LOG.info("SMOKE jellies: {}", count(p, AbyssJelly.class, 80));
            return count(p, AbyssJelly.class, 80) >= 3;
        });
        step("bounce").ticks(70).server(p -> {
            AbyssJelly j = near(p, AbyssJelly.class, 80);
            go(p, j.getX(), j.getY() + 6, j.getZ(), 0, 40);
            top = 0;
            count = 0;
        }).each(p -> {
            AbyssJelly j = near(p, AbyssJelly.class, 30);
            if (j == null) return;
            double over = p.getY() - j.getY();
            if (count == 0 && over < 2.4) count = 1;
            if (count == 1) top = Math.max(top, over);
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE bounce: rose {} above the bell", top);
            return top > 5;
        }).photo();
        step("still beside a lamp").ticks(420).server(p -> {
            AbyssLand.Isle s = AbyssLand.memory(AbyssLand.HLOD);
            int x = s.x() + 24, z = s.z();
            go(p, x + 0.5, s.top() + 1, z + 0.5, 0, 0);
            p.getServerWorld().setBlockState(new BlockPos(x + 1, s.top() + 2, z), AbyssBlocks.BLOOM.getDefaultState());
        }).until(p -> Fauna.friend(p, Fauna.Species.MOTH) && Wild.moths() > 0).check(p -> {
            LOG.info("SMOKE moths: {} around, friend {}", Wild.moths(), Fauna.friend(p, Fauna.Species.MOTH));
            return Fauna.friend(p, Fauna.Species.MOTH) && Wild.moths() > 0;
        }).photo();
        step("everyone").ticks(10).server(p -> {
            Fauna.befriend(p, Fauna.Species.JELLY);
            Fauna.befriend(p, Fauna.Species.WHALE);
        }).check(p -> Path.HERD.in(data(p).path));
    }

    void lair() {
        descend("lair");
        step("a lair of one's own").ticks(120).server(p -> {
            Abyss.get(p).lair = -1;
            Abyss.get(p).stage = 0;
            Abyss.get(p).friends = Fauna.ALL;
            for (Path s : Lair.SHADES) give(p, s, true);
            int[] l = AbyssWorks.lair();
            go(p, l[0] + 0.5, AbyssLand.DOCK + 1, l[1] + 0.5, 0, 0);
        }).until(p -> Lair.zone(p.getX(), p.getZ())).check(p -> {
            LOG.info("SMOKE lair {}: at {}, stage {}", Abyss.get(p).lair, p.getPos(), Abyss.get(p).stage);
            return Lair.zone(p.getX(), p.getZ()) && Abyss.get(p).stage >= 1;
        }).photo();
        step("something of mine").ticks(2).server(p -> {
            int[] o = LairLand.origin(Abyss.get(p).lair);
            p.getServerWorld().setBlockState(new BlockPos(o[0] + 16, LairLand.TOP, o[1]), Blocks.GOLD_BLOCK.getDefaultState());
        });
        step("it grows").ticks(900).until(p -> Abyss.get(p).stage == 4).check(p -> {
            int[] o = LairLand.origin(Abyss.get(p).lair);
            LOG.info("SMOKE lair stage {}, my block {}", Abyss.get(p).stage, p.getServerWorld().getBlockState(new BlockPos(o[0] + 16, LairLand.TOP, o[1])));
            return Abyss.get(p).stage == 4 && p.getServerWorld().getBlockState(new BlockPos(o[0] + 16, LairLand.TOP, o[1])).isOf(Blocks.GOLD_BLOCK);
        }).photo();
        step("who lives here").ticks(260).check(p -> {
            LOG.info("SMOKE lair folk: turtle {}, deer {}, fox {}, cranes {}, jellies {}", count(p, AbyssTurtle.class, 60), count(p, AbyssDeer.class, 40), count(p, AbyssFox.class, 40), count(p, AbyssCrane.class, 40), count(p, AbyssJelly.class, 60));
            return count(p, AbyssTurtle.class, 60) == 1 && count(p, AbyssDeer.class, 40) == 4 && count(p, AbyssFox.class, 40) == 1 && count(p, AbyssCrane.class, 40) == 2 && count(p, AbyssJelly.class, 60) == 5;
        });
        step("a plinth gives its weapon").ticks(30).server(p -> {
            int[] o = LairLand.origin(Abyss.get(p).lair), a = LairLand.arm(6);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            data(p).weapon = -1;
            BlockPos at = new BlockPos(o[0] + a[0], LairLand.TOP + 1, o[1] + a[1]);
            p.interactionManager.interactBlock(p, p.getServerWorld(), ItemStack.EMPTY, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(at), Direction.UP, at, false));
        }).check(p -> {
            LOG.info("SMOKE plinth: weapon {} hand {}", data(p).weapon, p.getMainHandStack());
            return data(p).weapon == 6;
        });
        for (int i = 0; i < LairLand.SHADES; i += 2) {
            int k = i;
            step("shade " + Lair.SHADES[i]).ticks(40).server(p -> {
                int[] o = LairLand.origin(Abyss.get(p).lair);
                double[] s = LairLand.shade(k);
                double q = Math.hypot(s[0], s[1]);
                go(p, o[0] + 0.5 + s[0] * (1 - 4 / q), LairLand.TOP + 1, o[1] + 0.5 + s[1] * (1 - 4 / q), (float) Math.toDegrees(Math.atan2(-s[0], s[1])), 0);
            }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> p.getHealth() > 0).photo();
        }
        step("back to the dock").ticks(120).server(p -> {
            int[] o = LairLand.origin(Abyss.get(p).lair), q = LairLand.pool();
            go(p, o[0] + q[0] + 0.5, LairLand.TOP + 1, o[1] + q[1] + 0.5, 0, 0);
        }).until(p -> Abyss.within(p) && Math.hypot(p.getX(), p.getZ()) < 30).check(p -> Math.hypot(p.getX(), p.getZ()) < 30);
    }

    void depth() {
        descend("depth");
        step("the well of the day").ticks(300).server(p -> {
            Abyss.get(p).depth = 0;
            p.getInventory().clear();
            int[] l = AbyssWorks.pit();
            go(p, l[0] + 0.5, AbyssLand.DOCK + 1, l[1] + 0.5, 0, 0);
        }).until(p -> Pit.floor(p) == 1 && p.isOnGround() && p.getY() < PitLand.TOP + 3).check(p -> {
            LOG.info("SMOKE pit: {} at {}, rules today {}", Pit.state(p), p.getPos(), Pit.rules(Pit.today()));
            return Pit.floor(p) == 1;
        }).photo();
        Pit.Rule[] rules = Pit.Rule.values();
        Pit.Gift[] gifts = {Pit.Gift.BLADE, Pit.Gift.HIDE, Pit.Gift.STEP, Pit.Gift.SIPHON, Pit.Gift.SPRING, Pit.Gift.GREED, Pit.Gift.VEIL, Pit.Gift.HEAL};
        for (int i = 0; i < rules.length; i++) {
            int k = i;
            step("floor with " + rules[i]).ticks(170).server(p -> {
                Pit.test(p, "rule " + rules[k]);
                p.setHealth(p.getMaxHealth()); // бот стоїть на місці й без броні, тож без опору довго не протягне
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 20 * 200, 3));
            }).each(p -> {
                if (p.getHealth() < 14) p.setHealth(p.getMaxHealth());
            }, () -> {
                if (mc.player.age % 12 == 0) click(0);
            }).check(p -> {
                LOG.info("SMOKE {}: {}, hearts {}", rules[k], Pit.state(p), p.getHealth());
                return Pit.floor(p) == k + 1;
            }).photo();
            step("clear " + (i + 1)).ticks(200).each(p -> {
                if (!Pit.state(p).contains("CHOICE")) Pit.test(p, "clear");
            }, () -> {
            }).until(p -> Pit.state(p).contains("CHOICE")).check(p -> Pit.state(p).contains("CHOICE")).photo();
            step("deeper with " + gifts[i]).ticks(260).server(p -> {
                floor = Pit.floor(p);
                Pit.test(p, "gift " + gifts[k]);
            }).until(p -> Pit.floor(p) == floor + 1 && Pit.state(p).contains("FIGHT")).check(p -> {
                LOG.info("SMOKE fell to {}, at {}", Pit.state(p), p.getPos());
                return Pit.floor(p) == floor + 1 && p.getHealth() > 0;
            });
        }
        step("home with the spoils").ticks(300).each(p -> {
            if (Pit.floor(p) > 0 && !Pit.state(p).contains("CHOICE")) Pit.test(p, "clear");
            else if (Pit.state(p).contains("CHOICE t3")) Pit.test(p, "gift HOME");
        }, () -> {
        }).until(p -> Pit.floor(p) == 0 && Math.hypot(p.getX(), p.getZ()) < 30).check(p -> {
            int e = p.getInventory().count(ModItems.ESSENCE), c = p.getInventory().count(ModItems.CORE);
            LOG.info("SMOKE spoils: {} essence, {} matter, {} cores; record {}", e, p.getInventory().count(ModItems.DARK_MATTER), c, Abyss.get(p).depth);
            return e > 5 && c > 0 && Abyss.get(p).depth == 9 && Math.hypot(p.getX(), p.getZ()) < 30;
        });
        step("again, deeper from the start").ticks(300).server(p -> Pit.enter(p)).until(p -> Pit.floor(p) == 6 && Pit.state(p).contains("FIGHT")).check(p -> Pit.floor(p) == 6);
        step("beaten there").ticks(160).server(p -> p.damage(p.getDamageSources().generic(), 5000)).until(p -> Pit.floor(p) == 0 && Math.hypot(p.getX(), p.getZ()) < 30).check(p -> {
            LOG.info("SMOKE after the fall: {} at {}, health {}", Pit.state(p), p.getPos(), p.getHealth());
            return Pit.floor(p) == 0 && Math.hypot(p.getX(), p.getZ()) < 30 && p.isAlive();
        });
    }

    void hearth() {
        ready("a well at home", ShadowWeapon.SWORD, 50, MINE.getX() + 6.5, MINE.getZ() + 0.5);
        step("she comes to the well").ticks(200).server(p -> {
            ServerWorld w = p.getServerWorld();
            w.setBlockState(MINE, ModBlocks.WELL.getDefaultState());
            w.setTimeOfDay(18000);
            Abyss.Data a = Abyss.get(p);
            a.bottom = 1;
            a.wells.clear();
            a.wells.add(new Abyss.Well(w.getRegistryKey().getValue(), MINE, "biome.minecraft.plains"));
            p.setSpawnPoint(w.getRegistryKey(), MINE.add(4, 0, 0), 0, true, false);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setYaw(90);
            mc.player.setPitch(6);
        }).until(p -> Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.WAVE && Hearth.of(p).age > 20).check(p -> {
            LOG.info("SMOKE little one: {}", Hearth.of(p) == null ? "none" : Hearth.of(p).stance() + " at " + Hearth.of(p).getPos());
            return Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.WAVE;
        }).photo();
        step("a gift").ticks(30).server(p -> {
            p.getInventory().clear();
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.interact(Hearth.of(p), Hand.MAIN_HAND);
        }).check(p -> {
            LOG.info("SMOKE gift: {}", p.getInventory().main.stream().filter(s -> !s.isEmpty()).toList());
            return p.getInventory().main.stream().anyMatch(s -> !s.isEmpty());
        });
        step("counting on one foot").ticks(1800).until(p -> Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.HOP).check(p -> Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.HOP).photo();
        step("the well is gone").ticks(200).server(p -> p.getServerWorld().breakBlock(MINE, false)).check(p -> p.getHealth() > 0);
        step("good night").ticks(5).server(p -> {
            p.getServerWorld().setTimeOfDay(6000);
            Abyss.get(p).wells.clear();
        });
    }

    void living() {
        beasts();
        lair();
        depth();
        leaveAbyss();
        hearth();
    }

    // ---- Плівки ----

    void look(ServerPlayerEntity p, Vec3d from, Vec3d at) {
        Vec3d to = at.subtract(from);
        eye = from;
        eyeYaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        eyePitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength()));
        go(p, from.x, from.y - 1.62, from.z, eyeYaw, eyePitch);
    }

    /** Кадр збоку: гравець-глядач стає туди, звідки видно потрібне. Місце обирається вже на місці. */
    /** Камера не відводить очей від найближчої такої тварини. */
    void follow(Class<? extends Entity> kind, double up) {
        var f = mc.world.getEntitiesByClass(kind, mc.player.getBoundingBox().expand(60), e -> true).stream().min(Comparator.comparingDouble(e -> e.squaredDistanceTo(mc.player))).orElse(null);
        if (f == null) return;
        Vec3d to = f.getPos().add(0, up, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
    }

    Step shot(String clip, int ticks, int per, java.util.function.Consumer<ServerPlayerEntity> place, java.util.function.Consumer<ServerPlayerEntity> then) {
        return shot(clip, ticks, per, place, then, () -> {
        });
    }

    Step shot(String clip, int ticks, int per, java.util.function.Consumer<ServerPlayerEntity> place, java.util.function.Consumer<ServerPlayerEntity> then, Runnable eyes) {
        step("reel " + clip + " ready").ticks(100).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SPECTATOR);
        }).client(() -> {
            hold();
            camera = null;
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(70);
        }).at(40, () -> remote(place)).at(80, () -> remote(place));
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
            mc.player.setYaw(eyeYaw);
            mc.player.setPitch(eyePitch);
        });
        return step("reel " + clip).ticks(ticks).reel(clip, per).server(p -> {
            if (then != null) then.accept(p);
        }).each(p -> {
        }, eyes).check(p -> true);
    }

    /** Хатинка й садок за криницею: щоб було куди повертатися. */
    void cottage(ServerWorld w) {
        cottage(w, MINE);
    }

    void cottage(ServerWorld w, BlockPos mid) {
        BlockPos o = mid.add(-6, 0, -7);
        for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 8; y++) {
            boolean edge = Math.abs(x) == 3 || Math.abs(z) == 2, in = Math.abs(x) <= 3 && Math.abs(z) <= 2, corner = Math.abs(x) == 3 && Math.abs(z) == 2;
            var b = Blocks.AIR.getDefaultState();
            if (y < 3 && in && edge) b = corner ? Blocks.STRIPPED_SPRUCE_LOG.getDefaultState() : y == 1 && z == 2 && Math.abs(x) == 2 ? Blocks.YELLOW_STAINED_GLASS.getDefaultState() : z == 2 && x == 0 && y < 2 ? Blocks.AIR.getDefaultState() : Blocks.SPRUCE_PLANKS.getDefaultState();
            int rise = y - 3;
            if (rise >= 0 && rise <= 3 && Math.abs(z) == 3 - rise) b = rise == 3 ? Blocks.DARK_OAK_SLAB.getDefaultState() : Blocks.DARK_OAK_STAIRS.getDefaultState().with(net.minecraft.block.StairsBlock.FACING, z > 0 ? Direction.NORTH : Direction.SOUTH);
            else if (rise >= 0 && rise < 3 && Math.abs(x) == 3 && Math.abs(z) < 3 - rise) b = Blocks.SPRUCE_PLANKS.getDefaultState();
            if (!b.isAir() || y < 3 && in) w.setBlockState(o.add(x, y, z), b);
        }
        for (int x = -2; x <= 2; x += 4) w.setBlockState(o.add(x, 1, 0), Blocks.GLOWSTONE.getDefaultState());
        w.setBlockState(o.add(1, 1, 3), Blocks.LANTERN.getDefaultState());
        w.setBlockState(o.add(1, 0, 3), Blocks.SPRUCE_FENCE.getDefaultState());
        for (int i = 0; i < 4; i++) w.setBlockState(o.add(i, -1, 4 + i), Blocks.DIRT_PATH.getDefaultState());
        for (int[] t : new int[][]{{3, -6}, {-13, -3}, {5, -10}}) {
            BlockPos at = mid.add(t[0], 0, t[1]);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 3; y < 6; y++) if (Math.abs(x) + Math.abs(z) < (y == 5 ? 2 : 4)) w.setBlockState(at.add(x, y, z), Blocks.CHERRY_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
            for (int y = 0; y < 5; y++) w.setBlockState(at.up(y), Blocks.CHERRY_LOG.getDefaultState());
        }
        w.setBlockState(mid.add(2, 0, -2), Blocks.SPRUCE_FENCE.getDefaultState());
        w.setBlockState(mid.add(2, 1, -2), Blocks.LANTERN.getDefaultState());
        for (int[] f : new int[][]{{-2, 1}, {1, -2}, {-1, 2}, {3, 0}, {-3, -1}, {0, 3}}) w.setBlockState(mid.add(f[0], 0, f[1]), (f[0] % 2 == 0 ? Blocks.AZURE_BLUET : Blocks.ALLIUM).getDefaultState());
    }

    void livingFilms() {
        vigil();
        descend("films");
        step("friends of the film").ticks(5).server(p -> {
            Abyss.get(p).friends = 0;
            for (Path s : Lair.SHADES) give(p, s, true);
        });
        shot("lv-deer", 60, 2, p -> {
            AbyssDeer d = near(p, AbyssDeer.class, 60);
            if (d == null) {
                AbyssLand.Isle s = meadow();
                go(p, s.x() + 0.5, s.top() + 9, s.z() + 0.5, 0, 30);
            } else look(p, d.getPos().add(4.5, 2.1, 4), d.getPos().add(0, 1, 0));
        }, null);
        shot("lv-crane", 60, 2, p -> {
            AbyssCrane c = near(p, AbyssCrane.class, 60);
            if (c == null) go(p, 0.5, AbyssLand.DOCK + 5, 8.5, 180, 20);
            else look(p, c.getPos().add(3.2, 1.7, 3), c.getPos().add(0, 1, 0));
        }, p -> {
            AbyssCrane c = near(p, AbyssCrane.class, 60);
            if (c != null) c.test(AbyssCrane.DANCE);
        });
        shot("lv-crane-fly", 60, 2, p -> {
            AbyssCrane c = near(p, AbyssCrane.class, 60);
            if (c == null) go(p, 0.5, AbyssLand.DOCK + 5, 8.5, 180, 20);
            else look(p, c.getPos().add(5, 2.6, 5), c.getPos().add(0, 2.4, 0));
        }, p -> {
            AbyssCrane c = near(p, AbyssCrane.class, 60);
            if (c != null) c.test(AbyssCrane.FLY);
        }, () -> follow(AbyssCrane.class, 0.8));
        shot("lv-jelly", 50, 2, p -> {
            AbyssJelly j = near(p, AbyssJelly.class, 80);
            if (j == null) go(p, 60.5, AbyssLand.DOCK + 14, 60.5, 180, 0);
            else look(p, j.getPos().add(3.4, 0.9, 3.1), j.getPos().add(0, 0.5, 0));
        }, null);
        shot("lv-moth", 70, 2, p -> {
            AbyssLand.Isle s = meadow();
            if (p.squaredDistanceTo(s.x(), s.top(), s.z()) > 60 * 60) {
                go(p, s.x() + 0.5, s.top() + 9, s.z() + 0.5, 0, 30);
                return;
            }
            BlockPos best = null;
            for (BlockPos at : BlockPos.iterateOutwards(new BlockPos(s.x(), s.top() + 2, s.z()), 14, 4, 14)) if (p.getServerWorld().getBlockState(at).isOf(AbyssBlocks.BLOOM) && p.getServerWorld().getBlockState(at.add(2, 1, 2)).isAir()) {
                best = at.toImmutable();
                break;
            }
            if (best == null) return;
            for (int[] k : new int[][]{{1, 0}, {0, 1}, {-1, 1}}) if (p.getServerWorld().getBlockState(best.add(k[0], 0, k[1])).isAir() && p.getServerWorld().getBlockState(best.add(k[0], -1, k[1])).isOpaque()) p.getServerWorld().setBlockState(best.add(k[0], 0, k[1]), AbyssBlocks.BLOOM.getDefaultState());
            Vec3d c = Vec3d.ofCenter(best).add(0, 0.4, 0);
            look(p, c.add(2.3, 0.7, 2.1), c);
        }, null);
        step("reel lv-fox ready").ticks(1200).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            Abyss.get(p).memories = 1;
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        }).client(() -> {
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(60);
        }).until(p -> near(p, AbyssFox.class, 40) != null);
        step("reel lv-fox led").ticks(60).server(p -> {
            AbyssFox f = near(p, AbyssFox.class, 60);
            if (f != null) go(p, f.getX() * 0.86, f.getY(), f.getZ() * 0.86, 0, 0);
        });
        step("reel lv-fox").ticks(200).reel("lv-fox", 2).each(p -> {
            AbyssFox f = near(p, AbyssFox.class, 60);
            if (f == null) return;
            Vec3d back = p.getPos().subtract(f.getPos()).multiply(1, 0, 1);
            if (back.length() > 7) p.setVelocity(back.normalize().multiply(-0.24).add(0, p.getVelocity().y, 0));
            p.velocityModified = true;
        }, () -> follow(AbyssFox.class, 0.6)).client(() -> view(Perspective.FIRST_PERSON)).check(p -> true);
        step("reel lv-serpent wait").ticks(6000).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            double[] n = Wild.next(new Vec3d(120, 70, 120), p.getServerWorld().getTime() + 260);
            LOG.info("SMOKE next serpent {}", n == null ? "none" : n[0] + " " + n[1] + " in " + n[2]);
            if (n == null) return;
            count = (int) n[2] + 260 - 12;
            p.getServer().getSaveProperties().getMainWorldProperties().setTime(p.getServerWorld().getTime() + Math.max(0, count - 200));
            count = Math.min(count, 200);
            Vec3d mid = new Vec3d(n[0], AbyssLand.SEA + 9, n[1]);
            look(p, mid.add(34, 5, 30), mid);
        }).until(p -> --count <= 0);
        step("reel lv-serpent slow").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
            mc.player.setYaw(eyeYaw);
            mc.player.setPitch(eyePitch);
        });
        step("reel lv-serpent").ticks(150).reel("lv-serpent", 1).check(p -> true);
        step("reel lv-lair ready").ticks(400).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            Abyss.get(p).lair = -1;
            Abyss.get(p).stage = 0;
            Abyss.get(p).friends = Fauna.ALL;
            Lair.enter(p);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
        }).until(p -> Lair.zone(p.getX(), p.getZ()) && p.isOnGround());
        step("reel lv-grow").ticks(170).reel("lv-grow", 2).check(p -> true);
        step("reel lv-lair grown").ticks(900).until(p -> Abyss.get(p).stage == 4);
        step("reel lv-lair settled").ticks(260);
        double[][] eyes = {{0, 17, 44, 0, 2, 0}, {40, 4, 18, 0, 4, -8}, {0.5, 3, 9, 0, 3.4, -10}, {26, 13, -52, 0, 1, -30}, {3, 3, 0, -6, 2.4, -9.5}, {-3, 3, 0, 6, 2.4, -9.5}};
        String[] names = {"lv-lair-wide", "lv-lair-side", "lv-lair-eyes", "lv-lair-head", "lv-lair-west", "lv-lair-east"};
        for (int i = 0; i < eyes.length; i++) {
            double[] e = eyes[i];
            shot(names[i], 40, 2, p -> {
                int[] o = LairLand.origin(Abyss.get(p).lair);
                Vec3d mid = new Vec3d(o[0] + 0.5, LairLand.TOP, o[1] + 0.5);
                look(p, mid.add(e[0], e[1], e[2]), mid.add(e[3], e[4], e[5]));
            }, null);
        }
        step("reel lv-pit ready").ticks(60).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            Abyss.get(p).depth = 9;
            Pit.enter(p);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
        }).until(p -> Pit.floor(p) > 0);
        step("reel lv-pit slow").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel lv-pit").ticks(150).reel("lv-pit", 1).each(p -> p.setHealth(p.getMaxHealth()), () -> {
            if (mc.player.age % 8 == 0) click(0);
        }).check(p -> true);
        step("reel lv-gifts ready").ticks(200).server(p -> p.getServer().getTickManager().setTickRate(20)).each(p -> {
            if (!Pit.state(p).contains("CHOICE")) Pit.test(p, "clear");
            p.setHealth(p.getMaxHealth());
        }, () -> {
        }).until(p -> Pit.state(p).contains("CHOICE t1"));
        step("reel lv-gifts slow").ticks(2).server(p -> {
            int[] o = PitLand.origin(0);
            go(p, o[0] + 0.5, p.getY(), o[1] + 0.5, 30, 6);
            p.getServer().getTickManager().setTickRate(4);
        });
        step("reel lv-gifts").ticks(110).reel("lv-gifts", 1).at(34, () -> remote(p -> Pit.test(p, "gift BLADE"))).check(p -> true);
        step("reel lv-home ready").ticks(200).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.teleport(p.getServer().getOverworld(), MINE.getX() + 4.2, GROUND, MINE.getZ() + 4.0, 134, 3);
            ServerWorld w = p.getServerWorld();
            w.setBlockState(MINE, ModBlocks.WELL.getDefaultState());
            w.setTimeOfDay(13350);
            cottage(w);
            Abyss.Data a = Abyss.get(p);
            a.bottom = 1;
            a.wells.clear();
            a.wells.add(new Abyss.Well(w.getRegistryKey().getValue(), MINE, "biome.minecraft.plains"));
            p.setSpawnPoint(w.getRegistryKey(), MINE.add(4, 0, 0), 0, true, false);
        }).client(() -> {
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(50);
            mc.player.setYaw(134);
            mc.player.setPitch(3);
        }).until(p -> Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.WAVE);
        step("reel lv-home slow").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel lv-home").ticks(70).reel("lv-home", 2).check(p -> true);
        step("reel lv-hop ready").ticks(1800).server(p -> p.getServer().getTickManager().setTickRate(20)).until(p -> Hearth.of(p) != null && Hearth.of(p).stance() == AbyssEcho.Pose.HOP);
        step("reel lv-hop slow").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel lv-hop").ticks(80).reel("lv-hop", 2).check(p -> true);
        step("films end").ticks(5).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Abyss.get(p).wells.clear();
        }).client(() -> {
            hold();
            mc.options.hudHidden = false;
        });
    }
}
