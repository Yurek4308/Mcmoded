package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssEcho;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssRealm;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Fauna;
import ua.shadowself.HoundBed;
import ua.shadowself.Kennel;
import ua.shadowself.Lair;
import ua.shadowself.LairLand;
import ua.shadowself.Lore;
import ua.shadowself.Lost;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.RiftShade;
import ua.shadowself.Rules;
import ua.shadowself.Saga;
import ua.shadowself.ShadeHound;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.client.NameScreen;
import ua.shadowself.client.Options;
import ua.shadowself.client.SetWheel;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.SkillBar;

import java.util.ArrayList;
import java.util.List;

/** 3.4.0: цуценя гончої, загублені на островах, дзвінкі ліхтарі. */
public class Kin extends Feast {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private int before, beats;
    private final List<LivingEntity> foes = new ArrayList<>();

    static ShadeHound pup(ServerPlayerEntity p) {
        ShadeHound h = Kennel.get(p).body;
        return h == null || h.isRemoved() ? null : h;
    }

    private static boolean did(ServerPlayerEntity p, Path s) {
        return s.in(data(p).path);
    }

    private static void hold(ServerPlayerEntity p, Item item, int n) {
        p.getInventory().clear();
        p.getInventory().selectedSlot = 0;
        if (item != null) p.setStackInHand(Hand.MAIN_HAND, new ItemStack(item, n));
    }

    /** Верх землі тут. */
    Vec3d on(ServerPlayerEntity p, double x, double z) {
        ServerWorld w = p.getServerWorld();
        int y = isle.top() + 14;
        BlockPos.Mutable at = new BlockPos.Mutable();
        while (y > isle.top() - 8 && w.getBlockState(at.set(x, y - 1, z)).getCollisionShape(w, at).isEmpty()) y--;
        return new Vec3d(x, y, z);
    }

    /** Стати поруч із кимось і дивитися на нього. */
    void beside(ServerPlayerEntity p, Entity e, double far, double up) {
        Vec3d to = p.getPos().subtract(e.getPos()).multiply(1, 0, 1);
        to = to.lengthSquared() < 0.01 ? new Vec3d(1, 0, 0) : to.normalize();
        Vec3d at = e.getPos().add(to.multiply(far)), look = e.getPos().add(0, up, 0).subtract(at.add(0, 1.62, 0));
        go(p, at.x, isle != null && Abyss.within(p) ? on(p, at.x, at.z).y : at.y, at.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalLength())));
    }

    /** Камера збоку від гравця. */
    void aside(float yaw, float pitch, float far, float up) {
        camera = new float[]{yaw, pitch, far, up};
        view(Perspective.THIRD_PERSON_BACK);
        mc.options.hudHidden = true;
    }

    void own() {
        camera = null;
        view(Perspective.FIRST_PERSON);
        mc.options.hudHidden = false;
    }

    private void note(ServerPlayerEntity p) {
        ShadeHound h = pup(p);
        if (h != null) {
            seen.add("p" + h.state());
            if (!h.mouth().isEmpty()) seen.add("mouth");
        }
    }

    void kin() {
        letters();
        orphan();
        friend();
        chimes();
        wishes();
        leaveAbyss();
        work();
        duty();
    }

    // ---- Чотири краї, ранній спуск, набори, налаштування ----

    void letters() {
        ready("letters", ShadowWeapon.SWORD, 30, LANE, 0.5);
        step("calm for a day").ticks(4).server(p -> number = ShadowLogic.quiet(p, 2000)).check(p -> {
            LOG.info("SMOKE calm: {} xp of 2000", number);
            return number == 460;
        });
        step("hold R").ticks(30).server(p -> {
            act(p, Net.ARMOR);
            act(p, Net.WINGS);
        });
        step("the ribbon of sets").ticks(14).client(() -> {
            own();
            SkillBar.test = true;
        }).clientCheck(() -> SetWheel.shown() > 0.9f).photo();
        step("R and four").ticks(6).client(() -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_4)).clientCheck(() -> SkillBar.current() == Skill.Set.ARMOR && mc.player.getInventory().selectedSlot == 0);
        step("R and two").ticks(6).client(() -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_2)).clientCheck(() -> SkillBar.current() == Skill.Set.SWORD);
        step("R and three").ticks(16).client(() -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_3)).clientCheck(() -> SkillBar.current() == Skill.Set.FORM).check(p -> data(p).has(ShadowData.FORM));
        step("let it go").ticks(20).client(() -> SkillBar.test = false).server(p -> act(p, Net.FORM)).clientCheck(() -> SetWheel.shown() < 0.1f);
        step("the settings").ticks(14).client(() -> {
            ShadowScreen s = new ShadowScreen();
            mc.setScreen(s);
            s.open(8);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("faster growth").ticks(12).client(() -> {
            float[] at = Options.spot(mc.currentScreen.width, mc.currentScreen.height, 1, Rules.Rule.XP.ordinal(), 3);
            mc.currentScreen.mouseClicked(at[0], at[1], 0);
            at = Options.spot(mc.currentScreen.width, mc.currentScreen.height, 0, 6, 0);
            mc.currentScreen.mouseClicked(at[0], at[1], 0);
        }).clientCheck(() -> Options.now(1, 0) == 300 && Options.now(0, 6) == 75).check(p -> Rules.get(p.getServer(), Rules.Rule.XP) == 300).photo();
        step("back as it was").ticks(12).client(() -> {
            float[] at = Options.spot(mc.currentScreen.width, mc.currentScreen.height, 1, Rules.Rule.XP.ordinal(), 1);
            mc.currentScreen.mouseClicked(at[0], at[1], 0);
            at = Options.spot(mc.currentScreen.width, mc.currentScreen.height, 0, 6, 1);
            mc.currentScreen.mouseClicked(at[0], at[1], 0);
            mc.currentScreen.close();
        }).check(p -> Rules.get(p.getServer(), Rules.Rule.XP) == 100);
        // Малий спуск: рівень 8, калюжа над криницею
        step("a well for the small one").ticks(120).server(p -> {
            data(p).level = 8;
            data(p).flags = 0;
            data(p).path &= ~(1L << Path.GLIMPSE.ordinal());
            Lore.get(p).said = Lore.get(p).more = 0;
            p.changeGameMode(GameMode.SURVIVAL);
            BlockPos well = new BlockPos(-64, GROUND - 1, 6);
            p.getServerWorld().setBlockState(well, ua.shadowself.ModBlocks.WELL.getDefaultState());
            p.teleport(p.getServerWorld(), -63.5, GROUND, 6.5, 0, 0);
            data(p).energy = data(p).maxEnergy();
            act(p, Net.FORM);
        }).client(() -> {
            own();
            hold("c");
        }).until(Abyss::within).check(p -> {
            LOG.info("SMOKE glimpse: within {}, flags {}, at {}", Abyss.within(p), data(p).flags, p.getPos());
            return Abyss.within(p);
        });
        step("four minutes").ticks(260).client(this::hold).until(p -> did(p, Path.GLIMPSE)).check(p -> did(p, Path.GLIMPSE)).photo();
        step("too small for a memory").ticks(4).check(p -> !ua.shadowself.Memories.begin(p, data(p), 0));
        step("time is up").ticks(160).server(Abyss::hurry).until(p -> !Abyss.within(p)).check(p -> !Abyss.within(p));
        step("not twice a day").ticks(90).server(p -> {
            data(p).energy = data(p).maxEnergy();
            p.teleport(p.getServerWorld(), -63.5, GROUND, 6.5, 0, 0);
        }).at(30, () -> remote(p -> {
            data(p).energy = data(p).maxEnergy();
            if (!data(p).has(ShadowData.FORM)) act(p, Net.FORM);
        })).each(p -> {
        }, () -> hold("c")).check(p -> {
            LOG.info("SMOKE again: within {}, flags {}, energy {}, at {}", Abyss.within(p), data(p).flags, data(p).energy, p.getPos());
            return !Abyss.within(p) && data(p).has(ShadowData.PUDDLE);
        });
        step("on two legs").ticks(10).client(this::hold).server(p -> data(p).flags = 0);
        descend("realms");
        for (AbyssRealm r : AbyssRealm.ALL) {
            step("an isle of " + r).ticks(160).server(p -> {
                p.changeGameMode(GameMode.SPECTATOR);
                data(p).path &= ~(1L << Path.REALMS.ordinal());
                AbyssLand.Isle best = isle = of(r);
                LOG.info("SMOKE realm {}: {}", r, best);
                go(p, best.x() + 0.5, best.top() + 12, best.z() + best.r() + 9, 180, 26);
            }).client(this::own).check(p -> isle != null).photo();
            step("on the ground of " + r).ticks(70).server(p -> {
                Vec3d m = mid(p);
                p.changeGameMode(GameMode.SURVIVAL);
                go(p, m.x, m.y, m.z, 40, 4);
                flock = Fauna.graze(p.getServerWorld(), isle, 4);
            }).client(() -> mc.options.hudHidden = true).check(p -> AbyssRealm.at(p.getX(), p.getZ()) == r).photo();
        }
        step("all four ways").ticks(30).server(this::calm).check(p -> {
            LOG.info("SMOKE realms: path {}, page {}", did(p, Path.REALMS), Lore.Page.REALMS.in(Lore.get(p).open));
            return did(p, Path.REALMS) && Lore.Page.REALMS.in(Lore.get(p).open);
        });
        leaveAbyss();
    }

    /** Просторий острів цього краю. */
    private static AbyssLand.Isle of(AbyssRealm r) {
        for (int d = 360; d < 900; d += 15) for (int k = -4; k <= 4; k++) {
            double a = (r == AbyssRealm.ICE ? -90 : r == AbyssRealm.BLOOM ? 0 : r == AbyssRealm.ASH ? 90 : 180) + k * 6;
            for (AbyssLand.Isle s : AbyssLand.near((int) (Math.cos(Math.toRadians(a)) * d), (int) (Math.sin(Math.toRadians(a)) * d), 10))
                if (s.wild() && s.r() > 14 && AbyssRealm.at(s.x(), s.z()) == r) return s;
        }
        return null;
    }

    // ---- Знайти й приручити ----

    void orphan() {
        vigil();
        descend("kin");
        step("a quiet isle").ticks(120).server(p -> {
            isle = wild(15);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 90, 10);
            Kennel.test(p, false, 0, "");
        }).check(p -> isle != null);
        step("someone is left").ticks(120).server(p -> {
            hold(p, null, 0);
            Vec3d m = mid(p), at = on(p, m.x - 7, m.z);
            data(p).path &= ~(1L << Path.PUP.ordinal());
            Kennel.orphan(p, at);
        }).client(this::own).check(p -> {
            LOG.info("SMOKE orphan: {} {}", pup(p) == null ? "none" : pup(p).mind(), pup(p) == null ? "" : pup(p).getPos());
            return pup(p) != null && !pup(p).tame();
        }).photo();
        step("she is shy").ticks(60).server(p -> {
            seen.clear();
            beside(p, pup(p), 2.4, 0.3);
        }).each(this::note, () -> follow(ShadeHound.class, 0.3)).check(p -> {
            LOG.info("SMOKE shy: {} at {} blocks, {}", seen, pup(p).distanceTo(p), pup(p).mind());
            return seen.contains("p16") && pup(p).distanceTo(p) > 3;
        }).photo();
        step("three treats").ticks(900).server(p -> {
            hold(p, Items.COOKED_BEEF, 8);
            beside(p, pup(p), 3.2, 0.3);
            seen.clear();
        }).client(() -> hold("c")).at(40, () -> snap("sniff")).each(p -> {
            note(p);
            if (p.age % 10 != 0 || pup(p) == null || Kennel.get(p).have) return;
            if (pup(p).distanceTo(p) > 5) beside(p, pup(p), 3, 0.3);
            else if (pup(p).distanceTo(p) < 2.6) p.interact(pup(p), Hand.MAIN_HAND);
        }, () -> {
            follow(ShadeHound.class, 0.3);
            if (mc.currentScreen == null) hold("c");
        }).until(p -> Kennel.get(p).have).check(p -> {
            LOG.info("SMOKE treats: {} left {}, seen {}", Kennel.get(p).have, p.getMainHandStack().getCount(), seen);
            return Kennel.get(p).have && p.getMainHandStack().getCount() == 5 && did(p, Path.PUP) && Lore.Page.PUP.in(Lore.get(p).open);
        });
        step("what is her name").ticks(30).clientCheck(() -> mc.currentScreen instanceof NameScreen).photo();
        step("she has a name").ticks(24).client(() -> {
            hold();
            if (mc.currentScreen instanceof NameScreen s) {
                s.test("Смолка");
                s.close();
            }
        }).check(p -> {
            LOG.info("SMOKE name: {} saga {}", Kennel.get(p).name, Saga.get(p).has(Saga.Deed.PUP));
            return Kennel.get(p).name.equals("Смолка") && Saga.get(p).has(Saga.Deed.PUP) && pup(p) != null && pup(p).tame();
        });
    }

    // ---- Бавитись ----

    void friend() {
        step("a word about her").ticks(40).server(p -> {
            hold(p, null, 0);
            beside(p, pup(p), 1.9, 0.3);
        }).each(p -> {
        }, () -> follow(ShadeHound.class, 0.3)).client(this::own).photo();
        step("a good girl").ticks(16).server(p -> p.interact(pup(p), Hand.MAIN_HAND)).client(() -> aside(120, 16, 3.2f, 0.5f)).check(p -> pup(p).state() == ShadeHound.PET || pup(p).state() == ShadeHound.ROLL).photo();
        step("a red scarf").ticks(30).server(p -> {
            hold(p, Items.RED_DYE, 1);
            p.interact(pup(p), Hand.MAIN_HAND);
        }).check(p -> Kennel.get(p).scarf >= 0 && pup(p).scarf() == Kennel.get(p).scarf && p.getMainHandStack().isEmpty()).photo();
        step("a name tag").ticks(20).server(p -> {
            hold(p, null, 0);
            ItemStack tag = new ItemStack(Items.NAME_TAG);
            tag.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, net.minecraft.text.Text.literal("Жужа"));
            p.setStackInHand(Hand.MAIN_HAND, tag);
            p.interact(pup(p), Hand.MAIN_HAND);
        }).check(p -> Kennel.get(p).name.equals("Жужа"));
        step("fetch").ticks(420).server(p -> {
            seen.clear();
            hold(p, Items.STICK, 3);
            pup(p).calm();
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 40, -12);
            pup(p).refreshPositionAndAngles(m.x + 1.2, m.y, m.z + 0.6, 0, 0);
        }).client(() -> aside(100, 20, 6f, 0.6f)).at(30, () -> click(1)).at(56, () -> snap("fetch-1")).at(76, () -> snap("fetch-2")).at(96, () -> snap("fetch-3")).each(this::note, () -> {
        }).until(p -> seen.contains("mouth") && p.getInventory().count(Items.STICK) == 3).check(p -> {
            LOG.info("SMOKE fetch: {} sticks {}, {}", seen, p.getInventory().count(Items.STICK), pup(p).mind());
            return seen.contains("mouth") && p.getInventory().count(Items.STICK) == 3;
        });
        int[] all = {ShadeHound.SIT, ShadeHound.LIE, ShadeHound.NAP, ShadeHound.BOW, ShadeHound.ROLL, ShadeHound.DIG, ShadeHound.HOWL, ShadeHound.SPIN, ShadeHound.SNARL, ShadeHound.SNIFF};
        for (int i = 0; i < all.length; i++) {
            int k = all[i], care = new int[]{0, 40, 100, 220}[i % 4];
            step("she does " + k).ticks(26).server(p -> {
                hold(p, null, 0);
                Kennel.get(p).care = care;
                Vec3d m = mid(p);
                go(p, m.x, m.y, m.z, 0, 20);
                pup(p).refreshPositionAndAngles(m.x + 0.2, m.y, m.z + 1.7, 60, 0);
                pup(p).getNavigation().stop();
                pup(p).test(k);
            }).client(() -> aside(118, 14, 3.4f, 0.4f)).check(p -> true).photo();
        }
    }

    // ---- Ліхтарі ----

    private static void ring(ServerPlayerEntity p, BlockPos at) {
        p.interactionManager.interactBlock(p, p.getServerWorld(), ItemStack.EMPTY, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(at), Direction.SOUTH, at, false));
    }

    /** Лампа i: що далі, то довше пасмо. */
    BlockPos lamp(ServerPlayerEntity p, int i) {
        Vec3d m = mid(p);
        return BlockPos.ofFloored(m.x - 4 + i * 2, m.y + 7 - i, m.z - 4);
    }

    void hang(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 5; i++) {
            BlockPos at = lamp(p, i);
            w.setBlockState(at.up(i + 1), AbyssBlocks.BRICK.getDefaultState(), 2);
            for (int k = i; k > 0; k--) w.setBlockState(at.up(k), AbyssBlocks.STRAND.getDefaultState(), 2);
            w.setBlockState(at, AbyssBlocks.LAMP.getDefaultState(), 2);
        }
    }

    void chimes() {
        int[] song = {0, 2, 4, 3, 1, 2, 0};
        step("a tune on the lanterns").ticks(330).server(p -> {
            hang(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z + 3, 180, -14);
            hold(p, null, 0);
            data(p).path &= ~(1L << Path.CHIME.ordinal());
            beats = 0;
        }).client(this::own).each(p -> {
            if (beats++ % 9 == 8 && beats / 9 <= song.length) ring(p, lamp(p, song[beats / 9 - 1]));
        }, () -> {
        }).at(50, () -> snap("ringing")).until(p -> did(p, Path.CHIME)).check(p -> {
            LOG.info("SMOKE chimes: answered {}, drops {}", did(p, Path.CHIME), p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(20), e -> true).size());
            return did(p, Path.CHIME);
        }).photo();
    }

    // ---- Загублені ----

    void wishes() {
        for (Lost.Wish w : Lost.Wish.values()) {
            step("a wish for " + w).ticks(1100).server(p -> {
                p.changeGameMode(GameMode.SURVIVAL);
                Vec3d m = mid(p), at = on(p, m.x + 2, m.z + 2);
                before = Lost.helped(p);
                beats = 0;
                seen.clear();
                Lore.rested(p);
                AbyssEcho e = Lost.put(p.getServerWorld(), isle, w, at, Random.create(w.ordinal() * 77L + 5));
                hold(p, w == Lost.Wish.BLOOM ? AbyssBlocks.BLOOM.asItem() : w == Lost.Wish.LIGHT ? Items.TORCH : null, 2);
                beside(p, e, 2.4, 1.3);
            }).client(() -> {
                own();
                hold(w == Lost.Wish.SIT ? "c" : "");
            }).at(70, () -> snap("wish-" + w)).each(p -> {
                beats++;
                AbyssEcho e = Lost.body(p.getPos());
                if (e == null || beats < 60) return;
                String s = Lost.state(p.getPos());
                switch (w) {
                    case BLOOM, LIGHT -> {
                        if (beats % 30 == 0) p.interact(e, Hand.MAIN_HAND);
                    }
                    case SONG -> {
                        if (beats % 24 == 0) ring(p, lamp(p, beats / 24 % 5));
                    }
                    case SEEK -> {
                        if (beats % 50 == 0 && !e.going() && s.contains("step") && !s.contains("step 0")) go(p, e.getX() + 0.9, e.getY(), e.getZ(), 90, 10);
                    }
                    case MIRROR -> {
                        if (!s.contains("step 2") || beats % 12 != 0) {
                            if (beats % 12 == 6) p.setSneaking(false);
                            return;
                        }
                        List<Integer> moves = Lost.moves(p.getPos());
                        int held = Integer.parseInt(s.replaceAll(".*held (\\d+).*", "$1"));
                        if (held >= moves.size()) return;
                        seen.add("m" + moves.get(held));
                        if (moves.get(held) == 0) p.setSneaking(true);
                        else if (moves.get(held) == 1) {
                            p.setVelocity(0, 0.42, 0);
                            p.velocityModified = true;
                        } else p.swingHand(Hand.MAIN_HAND, true);
                    }
                    default -> {
                    }
                }
            }, () -> {
                if (w == Lost.Wish.SIT) hold("c");
            }).until(p -> Lost.helped(p) > before).check(p -> {
                LOG.info("SMOKE wish {}: helped {} (was {}), took {}, {}", w, Lost.helped(p), before, beats, Lost.state(p.getPos()));
                return Lost.helped(p) == before + 1 && did(p, Path.LOST);
            });
            step("thanks for " + w).ticks(100).client(() -> hold()).at(34, () -> snap("thanks-" + w)).check(p -> {
                int gifts = p.getInventory().size();
                LOG.info("SMOKE thanks {}: {} now {}", w, p.getInventory().main.stream().filter(s -> !s.isEmpty()).toList(), Lost.state(p.getPos()));
                return gifts > 0;
            });
        }
        step("someone waits by themselves").ticks(260).server(p -> {
            tough(p);
            Lost.fresh(p);
            int today = (int) (p.getServer().getOverworld().getTimeOfDay() / 24000);
            AbyssLand.Isle best = null;
            for (int d = 160; d < 1500 && best == null; d += 20) for (int k = 0; k < 40; k++) for (AbyssLand.Isle s : AbyssLand.near((int) (Math.cos(k * 0.157) * d), (int) (Math.sin(k * 0.157) * d), 20))
                if (best == null && s.wild() && s.r() > 9 && !Fauna.dens(s) && !Fauna.coils(s) && AbyssLand.rnd(s.seed(), 207, today) < 0.34f) best = s;
            LOG.info("SMOKE isle of the lost {} on day {}", best, today);
            isle = best;
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 0);
            Kennel.get(p).care = 0;
        }).until(p -> !Lost.state(p.getPos()).equals("none")).check(p -> {
            LOG.info("SMOKE came: {}", Lost.state(p.getPos()));
            return Lost.body(p.getPos()) != null;
        });
    }

    // ---- Робота ----

    void work() {
        step("follow the nose").ticks(700).server(p -> {
            isle = null;
            above = true;
            Kennel.test(p, true, 40, "Смолка");
            Kennel.get(p).scarf = 0xB02E26;
            tough(p);
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 0);
            data(p).path &= ~(1L << Path.NOSE.ordinal());
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < 3; i++) w.setBlockState(new BlockPos(-62 + i, GROUND - 3 - i % 2, 16), Blocks.IRON_ORE.getDefaultState());
            hold(p, Items.RAW_IRON, 1);
            beats = 0;
        }).client(this::own).each(p -> {
            if (pup(p) == null) return;
            if (beats++ == 20) p.interact(pup(p), Hand.MAIN_HAND);
            if (beats % 15 == 0 && pup(p).distanceTo(p) > 5) beside(p, pup(p), 3.4, 0.3);
        }, () -> follow(ShadeHound.class, 0.3)).until(p -> did(p, Path.NOSE)).check(p -> {
            LOG.info("SMOKE nose: {} at {} {}", did(p, Path.NOSE), pup(p) == null ? null : pup(p).getPos(), pup(p) == null ? "" : pup(p).mind());
            return did(p, Path.NOSE) && Math.abs(pup(p).getZ() - 16.5) < 3.5;
        });
        step("she digs").ticks(22).client(() -> mc.options.hudHidden = false).clientCheck(() -> ua.shadowself.client.MarkRenderer.count() >= 3).photo();
        step("a spider somewhere").ticks(500).server(p -> {
            MobEntity s = EntityType.SPIDER.create(p.getServerWorld());
            s.refreshPositionAndAngles(LANE + 2, GROUND, 32.5, 0, 0);
            s.setAiDisabled(true);
            s.setPersistent();
            p.getServerWorld().spawnEntity(s);
            foes.clear();
            foes.add(s);
            pup(p).calm();
            hold(p, Items.STRING, 1);
            beats = 0;
        }).each(p -> {
            if (pup(p) == null) return;
            if (beats++ == 60) p.interact(pup(p), Hand.MAIN_HAND);
            if (beats % 15 == 0 && pup(p).distanceTo(p) > 5) beside(p, pup(p), 3.4, 0.3);
        }, () -> follow(ShadeHound.class, 0.3)).until(p -> foes.get(0).hasStatusEffect(StatusEffects.GLOWING)).check(p -> {
            LOG.info("SMOKE spider: glows {}, {}", foes.get(0).hasStatusEffect(StatusEffects.GLOWING), pup(p) == null ? "" : pup(p).mind());
            return foes.get(0).hasStatusEffect(StatusEffects.GLOWING);
        });
        step("she fights beside me").ticks(400).server(p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            seen.clear();
            tough(p);
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 0);
            foes.add(husk(p, 5, 80));
            hold(p, null, 0);
        }).client(() -> aside(60, 18, 6.5f, 1)).at(40, () -> remote(p -> p.attack(foes.get(0)))).each(this::note, () -> {
        }).at(80, () -> snap("fight-1")).at(100, () -> snap("fight-2")).until(p -> foes.get(0).getHealth() < 66).check(p -> {
            LOG.info("SMOKE fight: husk {} seen {} pup {}", foes.get(0).getHealth(), seen, pup(p) == null ? "gone" : pup(p).mind());
            return foes.get(0).getHealth() < 76 && seen.contains("p10") && seen.contains("p11");
        }).photo();
        step("a howl").ticks(300).server(p -> {
            seen.clear();
            Kennel.get(p).care = 100;
            foes.add(husk(p, 6, 80));
            foes.add(husk(p, 7, 80));
            pup(p).calm();
            p.attack(foes.get(1));
        }).each(p -> {
            note(p);
            if (foes.stream().anyMatch(e -> e.hasStatusEffect(StatusEffects.SLOWNESS))) seen.add("slow");
        }, () -> {
        }).until(p -> seen.contains("slow")).check(p -> {
            LOG.info("SMOKE howl: {}", seen);
            return seen.contains("p8") && seen.contains("slow");
        }).photo();
        step("she melts").ticks(6).server(p -> {
            ShadeHound h = pup(p);
            h.timeUntilRegen = 0;
            h.damage(p.getDamageSources().mobAttack(foes.get(0)), 9999);
        }).check(p -> pup(p) == null && Kennel.get(p).rest > 100);
        step("she is back").ticks(60).server(p -> {
            foes.forEach(Entity::discard);
            Kennel.get(p).rest = 10;
        }).until(p -> pup(p) != null).check(p -> pup(p) != null);
        step("grown up").ticks(50).server(p -> {
            data(p).path &= ~(1L << Path.GROWN.ordinal());
            Kennel.get(p).care = 78;
            Kennel.grow(p, 4);
        }).check(p -> did(p, Path.GROWN) && pup(p).stage() == 2).photo();
        step("high in the sky").ticks(50).server(p -> {
            p.changeGameMode(GameMode.CREATIVE);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), LANE, GROUND + 60, 0.5, 0, 0);
        }).check(p -> pup(p) == null);
        step("down again").ticks(80).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 0);
        }).until(p -> pup(p) != null).check(p -> pup(p) != null);
    }

    private LivingEntity husk(ServerPlayerEntity p, double z, double hp) {
        MobEntity h = EntityType.HUSK.create(p.getServerWorld());
        h.refreshPositionAndAngles(p.getX() + foes.size() * 1.4 - 1, GROUND, p.getZ() + z, 180, 0);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        h.setHealth((float) hp);
        h.setPersistent();
        p.getServerWorld().spawnEntity(h);
        return h;
    }

    // ---- Стереже ----

    void duty() {
        BlockPos bed = new BlockPos(-58, GROUND, 4);
        step("a bed of her own").ticks(60).server(p -> {
            p.getServerWorld().setBlockState(bed, HoundBed.BLOCK.getDefaultState());
            hold(p, null, 0);
            p.interactionManager.interactBlock(p, p.getServerWorld(), ItemStack.EMPTY, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(bed), Direction.UP, bed, false));
        }).client(() -> aside(-40, 24, 5, 0.6f)).check(p -> Kennel.get(p).mode == Kennel.Mode.GUARD && Kennel.get(p).home.pos().equals(bed));
        step("she lies on it").ticks(30).server(p -> {
            pup(p).refreshPositionAndAngles(bed.getX() + 0.5, GROUND + 0.2, bed.getZ() + 0.5, 60, 0);
            pup(p).getNavigation().stop();
            pup(p).test(ShadeHound.LIE);
            p.teleport(p.getServerWorld(), -56.4, GROUND, 2.4, 40, 20);
        }).check(p -> true).photo();
        step("far away").ticks(80).server(p -> p.teleport(p.getServerWorld(), LANE + 420, GROUND, 0.5, 0, 0)).until(p -> pup(p) == null).check(p -> pup(p) == null && Kennel.get(p).mode == Kennel.Mode.GUARD);
        step("home again").ticks(500).server(p -> {
            seen.clear();
            Kennel.absent(p);
            p.teleport(p.getServerWorld(), LANE, GROUND, -10.5, 0, 10);
        }).client(this::own).each(this::note, () -> follow(ShadeHound.class, 0.3)).until(p -> seen.contains("p13") && seen.contains("mouth") && pup(p).mouth().isEmpty()).check(p -> {
            LOG.info("SMOKE greeting: {} {}, inventory {}", seen, pup(p) == null ? "" : pup(p).mind(), p.getInventory().main.stream().filter(s -> !s.isEmpty()).toList());
            return seen.contains("p13") && seen.contains("mouth");
        }).photo();
        step("down to the lair").ticks(2).server(p -> above = false);
        descend("raid");
        step("the lair of the raid").ticks(400).server(p -> {
            data(p).level = 40;
            Abyss.get(p).lair = -1;
            Abyss.get(p).stage = 0;
            for (Path s : Lair.SHADES) data(p).path |= 1L << s.ordinal();
            int[] l = AbyssWorks.lair();
            Kennel.get(p).mode = Kennel.Mode.WITH;
            Kennel.get(p).care = 120;
            go(p, l[0] + 0.5, AbyssLand.DOCK + 1, l[1] + 0.5, 0, 0);
        }).until(p -> Lair.zone(p.getX(), p.getZ()) && pup(p) != null).check(p -> {
            Kennel.Data d = Kennel.get(p);
            LOG.info("SMOKE lair pup: zone {}, pup {}, rest {}, have {} {} ground {} vehicle {} at {} {}", Lair.zone(p.getX(), p.getZ()), pup(p) == null ? "none" : pup(p).mind(), d.rest, d.have, d.mode, p.isOnGround(), p.getVehicle(), p.getPos(), p.interactionManager.getGameMode());
            return Lair.zone(p.getX(), p.getZ()) && pup(p) != null;
        });
        step("the lair has grown").ticks(900).until(p -> Abyss.get(p).stage >= 2).check(p -> Abyss.get(p).stage >= 1);
        step("guard this").ticks(20).server(p -> {
            tough(p);
            hold(p, null, 0);
            data(p).weapon = -1;
            p.setSneaking(true);
            if (pup(p) != null) p.interact(pup(p), Hand.MAIN_HAND);
        }).check(p -> {
            p.setSneaking(false);
            return Kennel.get(p).mode == Kennel.Mode.GUARD;
        });
        step("strangers from the sea").ticks(200).server(p -> {
            seen.clear();
            before = Kennel.get(p).care;
            Kennel.startRaid(p);
        }).at(50, () -> snap("alarm")).each(this::note, () -> {
        }).until(p -> Kennel.raiders(p) >= 2 && count(p, RiftShade.class, 60) >= 2 && p.age % 60 == 0).check(p -> {
            LOG.info("SMOKE raid: {} raiders, seen {}", Kennel.raiders(p), seen);
            return Kennel.raiders(p) >= 2 && seen.contains("p9");
        }).photo();
        step("the raid is over").ticks(160).each(p -> {
            if (p.age % 20 == 0) for (RiftShade s : p.getServerWorld().getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(70), e -> true)) s.damage(p.getDamageSources().genericKill(), 9999);
        }, () -> {
        }).until(p -> Kennel.raiders(p) < 0).check(p -> {
            LOG.info("SMOKE raid over: {} care {} was {}", Kennel.raiders(p), Kennel.get(p).care, before);
            return Kennel.raiders(p) < 0 && Kennel.get(p).care > before;
        });
        step("the end of kin").ticks(10).client(this::own).server(p -> {
            Kennel.test(p, false, 0, "");
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
        });
        leaveAbyss();
    }

    // ---- Плівки ----

    /** Сценка з гравцем і гончою: камера збоку, час уповільнено для плавності. */
    private Step play(String clip, int ticks, float[] cam, java.util.function.Consumer<ServerPlayerEntity> ready, java.util.function.Consumer<ServerPlayerEntity> then, Runnable eyes) {
        step("reel " + clip + " ready").ticks(70).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            hold(p, null, 0);
            data(p).weapon = -1;
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            ready.accept(p);
            if (isle != null) mow(p);
        }).client(() -> {
            hold();
            Options.mine(4, 0);
            Options.mine(5, 0);
            if (cam == null) own();
            else {
                camera = cam.clone();
                view(Perspective.THIRD_PERSON_BACK);
            }
            mc.options.hudHidden = cam != null;
            mc.options.getFov().setValue(70);
        });
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        return step("reel " + clip).ticks(ticks).reel(clip, 2).server(p -> {
            beats = 0;
            if (then != null) then.accept(p);
        }).each(p -> {
            beats++;
            p.setHealth(p.getMaxHealth());
        }, eyes).check(p -> true);
    }

    /** Погляд гравця поволі за гончою. */
    private void gaze() {
        trail(ShadeHound.class, 0.3);
    }

    void put(ServerPlayerEntity p, double dx, double dz, float yaw, int what) {
        ShadeHound h = pup(p);
        if (h == null) return;
        Vec3d at = isle == null ? new Vec3d(p.getX() + dx, GROUND, p.getZ() + dz) : on(p, p.getX() + dx, p.getZ() + dz);
        h.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        h.bodyYaw = h.headYaw = yaw;
        h.getNavigation().stop();
        h.calm();
        h.test(what);
    }

    /** Обліт острова: здалеку й знизу, а тоді над самою галявиною. */
    private Vec3d fly(float t) {
        double a = 1.1 - 1.9 * t, far = isle.r() * (1.75 - 0.75 * t) + 6 * (1 - t), up = 13 - 5.5 * t;
        return new Vec3d(isle.x() + Math.cos(a) * far, isle.top() + up, isle.z() + Math.sin(a) * far);
    }

    private Vec3d eye(float t) {
        return new Vec3d(isle.x(), isle.top() + 3 + 1.5 * t, isle.z());
    }

    /** Чи знімати й обльоти країв: вони довгі. */
    private static final boolean WIDE = false;

    /** Скосити квіти довкола: у кадрі має бути видно звірів. */
    private void mow(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (BlockPos b : BlockPos.iterate(p.getBlockPos().add(-6, -3, -6), p.getBlockPos().add(6, 3, 6))) if (w.getBlockState(b).getBlock() instanceof net.minecraft.block.PlantBlock) w.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
    }

    void kinFilms() {
        vigil();
        descend("films");
        step("an isle of the film").ticks(120).server(p -> {
            isle = of(AbyssRealm.BLOOM);
            for (Saga.Deed d : Saga.Deed.values()) Saga.write(p, d, null, null);
            data(p).path = -1L;
            Lore.get(p).open = -1L;
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 90, 0);
        });
        if (WIDE) for (AbyssRealm r : new AbyssRealm[]{AbyssRealm.ICE, AbyssRealm.BLOOM, AbyssRealm.ASH}) {
            step("to the side of " + r).ticks(200).server(p -> {
                calm(p);
                p.changeGameMode(GameMode.SPECTATOR);
                isle = of(r);
                go(p, isle.x() + 0.5, isle.top() + 8, isle.z() + isle.r() + 8, 180, 20);
                flock = Fauna.graze(p.getServerWorld(), isle, 5);
            });
            shot("fs-" + r.id(), 190, 2, p -> look(p, fly(0), eye(0)), null, () -> {
                float t = MathHelper.clamp(beat++ / 190f, 0, 1);
                Vec3d at = fly(t), to = eye(t).subtract(at);
                mc.player.setPosition(at.x, at.y - mc.player.getStandingEyeHeight(), at.z);
                mc.player.setVelocity(Vec3d.ZERO);
                mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            }).client(() -> beat = 0);
        }
        step("back to the isle of the film").ticks(120).server(p -> {
            calm(p);
            isle = of(AbyssRealm.BLOOM);
            tough(p);
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 90, 0);
        });
        play("fs-orphan", 190, new float[]{168, 12, 3.2f, 0.6f}, p -> {
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 90, 28);
            hold(p, Items.COOKED_BEEF, 9);
            Kennel.test(p, false, 0, "");
            Kennel.orphan(p, on(p, m.x - 2.9, m.z));
        }, p -> beats = 0, this::gaze).each(p -> {
            beats++;
            if (beats % 12 == 0 && pup(p) != null && !Kennel.get(p).have && pup(p).distanceTo(p) < 2.7) p.interact(pup(p), Hand.MAIN_HAND);
        }, () -> {
            gaze();
            if (mc.currentScreen instanceof NameScreen n) {
                n.test("Смолка");
                n.close();
            }
            hold("c");
        });
        play("fs-pet", 150, new float[]{106, 12, 2.7f, 0.5f}, p -> {
            Kennel.test(p, true, 10, "Смолка");
            Kennel.get(p).scarf = 0xC23A3A;
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 0, 34);
        }, p -> put(p, 0.1, 1.5, 170, ShadeHound.SIT), this::gaze).at(18, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            p.interact(pup(p), Hand.MAIN_HAND);
        })).at(34, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            p.interact(pup(p), Hand.MAIN_HAND);
        })).at(104, () -> remote(p -> pup(p).test(ShadeHound.SPIN)));
        play("fs-fetch", 210, new float[]{128, 14, 4.6f, 0.7f}, p -> {
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, 40, -6);
            hold(p, Items.STICK, 3);
        }, p -> put(p, 0.9, 1.2, 40, ShadeHound.BOW), () -> {
        }).at(16, () -> click(1));
        for (int i = 0; i < 4; i++) { // росте на очах: чотири віки з одного місця
            int care = new int[]{0, 46, 100, 230}[i];
            play("fs-age" + i, 44, new float[]{116, 9, 3.1f, 0.6f}, p -> {
                Kennel.get(p).care = care;
                Vec3d m = mid(p);
                go(p, m.x, m.y, m.z, 0, 20);
                put(p, 0.3, 1.8, 100, ShadeHound.STAND);
            }, p -> put(p, 0.3, 1.8, 100, care == 0 ? ShadeHound.BOW : care == 46 ? ShadeHound.SPEAK : care == 100 ? ShadeHound.HOWL : ShadeHound.SIT), () -> {
            });
        }
        // Мелодія
        play("fs-chimes", 200, null, p -> {
            Kennel.get(p).care = 30;
            hang(p);
            Vec3d m = mid(p);
            go(p, m.x + 1.6, m.y, m.z + 2.4, 160, -18);
            put(p, -1.4, -0.6, 200, ShadeHound.SIT);
        }, null, () -> {
        }).each(p -> {
            int[] song = {0, 2, 4, 3, 1, 2, 0, 4};
            if (beats++ % 9 == 8 && beats / 9 <= song.length) {
                p.swingHand(Hand.MAIN_HAND, true);
                ring(p, lamp(p, song[beats / 9 - 1]));
            }
        }, () -> {
            mc.options.hudHidden = true;
        });
        wish("fs-mirror", Lost.Wish.MIRROR, 260, new float[]{42, 8, 3.7f, 0.9f});
        wish("fs-sit", Lost.Wish.SIT, 150, new float[]{200, 9, 3.9f, 0.7f});
        wish("fs-dog", Lost.Wish.DOG, 190, new float[]{38, 10, 3.5f, 0.6f});
        step("back up").ticks(5).client(this::own).server(p -> p.getServer().getTickManager().setTickRate(20));
        leaveAbyss();
        step("a field of the film").ticks(60).server(p -> {
            isle = null;
            above = true;
            tough(p);
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 0);
            for (int i = 0; i < 4; i++) p.getServerWorld().setBlockState(new BlockPos(-62 + i, GROUND - 3 - i % 2, 13), Blocks.DIAMOND_ORE.getDefaultState());
        });
        play("fs-nose", 230, null, p -> {
            Kennel.test(p, true, 90, "Смолка");
            Kennel.get(p).scarf = 0xC23A3A;
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 20);
            hold(p, Items.DIAMOND, 1);
        }, p -> {
            put(p, 0.4, 2.2, 170, ShadeHound.STAND);
            p.interact(pup(p), Hand.MAIN_HAND);
        }, () -> {
            gaze();
            mc.options.hudHidden = false;
            double far = mc.world.getEntitiesByClass(ShadeHound.class, mc.player.getBoundingBox().expand(40), e -> true).stream().mapToDouble(e -> e.distanceTo(mc.player)).min().orElse(0);
            hold(far > 3.6 ? "w" : "");
        });
        play("fs-guard", 240, new float[]{82, 12, 5.4f, 0.9f}, p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            p.teleport(p.getServerWorld(), LANE, GROUND, -8, 0, 0);
            Kennel.get(p).care = 130;
            put(p, 1.2, 0.8, 0, ShadeHound.STAND);
            for (int i = 0; i < 3; i++) foes.add(husk(p, 4.4 + i * 0.9, 20));
        }, p -> p.attack(foes.get(0)), () -> {
        });
        step("the films of kin are over").ticks(5).client(() -> {
            hold();
            own();
            Options.mine(4, 100);
            Options.mine(5, 100);
        }).server(p -> {
            above = false;
            p.getServer().getTickManager().setTickRate(20);
            foes.forEach(Entity::discard);
            Kennel.test(p, false, 0, "");
        });
    }

    private void wish(String clip, Lost.Wish w, int ticks, float[] cam) {
        play(clip, ticks, cam, p -> {
            Kennel.get(p).care = w == Lost.Wish.DOG ? 20 : 60;
            Vec3d m = mid(p);
            go(p, m.x, m.y, m.z, -45, 6);
        }, p -> {
            Vec3d m = mid(p);
            Lore.rested(p);
            AbyssEcho e = Lost.put(p.getServerWorld(), isle, w, on(p, m.x + 1.5, m.z + 1.5), Random.create(w.ordinal() * 77L + 5));
            if (w == Lost.Wish.SIT) e.refreshPositionAndAngles(e.getX() - 0.2, e.getY(), e.getZ() - 1.6, 0, 0);
            put(p, -0.9, 0.6, 0, w == Lost.Wish.DOG ? ShadeHound.STAND : ShadeHound.SIT);
        }, () -> {
        }).each(p -> {
            beats++;
            if (w != Lost.Wish.MIRROR) return;
            String s = Lost.state(p.getPos());
            if (!s.contains("step 2")) return;
            if (beats % 16 == 8) p.setSneaking(false);
            if (beats % 16 != 0) return;
            List<Integer> moves = Lost.moves(p.getPos());
            int held = Integer.parseInt(s.replaceAll(".*held (\\d+).*", "$1"));
            if (held >= moves.size()) return;
            if (moves.get(held) == 0) p.setSneaking(true);
            else if (moves.get(held) == 1) {
                p.setVelocity(0, 0.42, 0);
                p.velocityModified = true;
            } else p.swingHand(Hand.MAIN_HAND, true);
        }, () -> hold(w == Lost.Wish.SIT ? "c" : ""));
    }
}
