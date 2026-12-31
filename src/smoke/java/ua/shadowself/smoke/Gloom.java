package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Boulder;
import ua.shadowself.Changeling;
import ua.shadowself.Curios;
import ua.shadowself.Dread;
import ua.shadowself.Echoes;
import ua.shadowself.FalseLight;
import ua.shadowself.Grudge;
import ua.shadowself.HutSnail;
import ua.shadowself.Pals;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;
import ua.shadowself.Sightless;
import ua.shadowself.Stalker;
import ua.shadowself.Swarm;
import ua.shadowself.client.Gaze;
import ua.shadowself.client.Moods;

import java.util.List;

/** 3.8.0: Сліпий, помилування Кривого, Назирець і нові істоти. */
public class Gloom extends Rivals {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    volatile Sightless blind;
    volatile MobEntity guy, pal;
    volatile float hp;
    volatile Stalker it;

    void gloom() {
        field("gloom", 24);
        blind();
        mercy();
        stalker();
        rage();
        lure();
        changeling();
        swarm();
        snail();
        step("the gloom is gone").ticks(20).server(p -> {
            Grudge.forget(p);
            Pals.forget(p);
            Stalker.forget(p);
            Sightless.mute = false;
            clean(p, 80);
            bare(p, 22);
            data(p).flags = 0;
            p.clearStatusEffects();
        }).client(() -> {
            hold();
            aim = null;
        });
    }

    // ---- Сліпий ----

    private void hall(String name, int level, java.util.function.Consumer<ServerPlayerEntity> more) {
        scene(name, level, 18000, p -> {
            dark(p, 11, 6);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            p.setHealth(20);
            more.accept(p);
        });
    }

    private void blind() {
        hall("a boulder in the dark", 20, p -> {
            Sightless.mute = true;
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 9), 180, 20);
        });
        step("it only looks like a boulder").ticks(60).check(p -> {
            LOG.info("SMOKE blind: stage {}, alert {}", blind.stage(), blind.alert());
            return blind.stage() == Sightless.SITS;
        }).photo();
        step("a pickaxe rings").ticks(70).server(p -> {
            BlockPos b = new BlockPos((int) FX + 3, GROUND, (int) FZ + 5);
            p.getServerWorld().setBlockState(b, Blocks.STONE.getDefaultState());
            p.getServerWorld().breakBlock(b, false, p);
        }).check(p -> {
            LOG.info("SMOKE blind woke: stage {}, alert {}, heard {}", blind.stage(), blind.alert(), blind.heard());
            return blind.stage() != Sightless.SITS;
        }).photo();
        hall("past his nose", 20, p -> {
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX + 4, GROUND, FZ + 5), 90, 20);
            blind.wake();
            hp = p.getHealth();
            p.setInvulnerable(true); // від спраги сусіднього мода зойкаєш, а він це чує
        });
        step("on tiptoe").ticks(112).client(() -> {
            mc.player.setYaw(0);
            hold("wc");
        }).each(p -> {
        }, () -> {
            if (mc.player.getZ() > FZ + 8) mc.player.setYaw(180);
            if (mc.player.getZ() < FZ + 1) mc.player.setYaw(0);
        }).check(p -> {
            LOG.info("SMOKE past: stage {}, alert {}, {}, heard {}", blind.stage(), blind.alert(), p.getHealth(), blind.ear());
            p.setInvulnerable(false);
            return blind.stage() == Sightless.LISTENS && p.getHealth() == hp && did(p, Path.BLIND);
        }).photo();
        step("one loud step").ticks(60).client(() -> {
            mc.player.setYaw(0);
            hold("wr");
        }).until(p -> blind.stage() == Sightless.HUNTS).check(p -> {
            LOG.info("SMOKE heard: stage {}, alert {}", blind.stage(), blind.alert());
            return blind.stage() == Sightless.HUNTS;
        });
        step("he strikes where he heard").ticks(120).client(this::hold).until(p -> blind.windup() == 6 && blind.stage() == Sightless.HUNTS).check(p -> blind.windup() > 0).photo();
        hall("the ring", 20, p -> {
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 20);
            blind.wake();
        });
        step("he clicks his tongue").ticks(60).server(p -> blind.wish(Sightless.Trick.CLICK, new Vec3d(FX, GROUND, FZ + 5))).at(30, () -> {
        }).check(p -> {
            LOG.info("SMOKE click: stage {}, alert {}", blind.stage(), blind.alert());
            return p.getHealth() == 20;
        }).photo();
        hall("a stranger's voice", 25, p -> {
            Echoes.test(p, 0xFFFF);
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX - 4, GROUND, FZ + 5), 90, 25);
            blind.wake();
        });
        step("he goes to the voice").ticks(110).client(() -> hold("c")).server(p -> say(p, Echoes.Voice.COW, 40)).check(p -> {
            LOG.info("SMOKE lured: stage {}, heard {}, at {}", blind.stage(), blind.heard(), blind.getPos());
            return did(p, Path.BLIND_FOOL) && blind.heard() != null && blind.squaredDistanceTo(blind.heard()) < 5 * 5 && blind.stage() == Sightless.FEELS;
        }).photo();
        step("a warden's voice").ticks(60).client(this::hold).server(p -> say(p, Echoes.Voice.WARDEN, 40)).check(p -> blind.stage() == Sightless.DEAF).photo();
        step("deaf and soft").ticks(4).server(p -> {
            blind.timeUntilRegen = 0;
            hp = blind.getHealth();
            blind.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE deaf hit: {}", hp - blind.getHealth());
            return hp - blind.getHealth() > 14;
        });
        hall("in his hand", 20, p -> {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 2, false, false));
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.2), 180, 20);
            blind.wake();
        });
        step("he finds me").ticks(60).client(() -> mc.player.setPitch(-20)).server(p -> blind.wish(Sightless.Trick.GRAB, p.getPos())).until(p -> p.getVehicle() == blind).check(p -> p.getVehicle() == blind).photo();
        step("do not breathe").ticks(40).check(p -> p.getVehicle() == blind).photo();
        step("he puts me down").ticks(50).until(p -> !p.hasVehicle()).check(p -> {
            LOG.info("SMOKE put down: {} hp, {} from him, stage {}", p.getHealth(), p.distanceTo(blind), blind.stage());
            return !p.hasVehicle() && p.getHealth() > 15 && blind.stage() == Sightless.LISTENS;
        });
        step("again").ticks(70).server(p -> {
            go(p, blind.getX(), GROUND, blind.getZ() - 2, 0, 0);
            blind.wish(Sightless.Trick.GRAB, p.getPos());
        }).until(p -> p.getVehicle() == blind).check(p -> p.getVehicle() == blind);
        step("I could not stand it").ticks(40).server(p -> hp = p.getHealth()).at(20, () -> hold("w")).check(p -> {
            LOG.info("SMOKE crushed: {} to {}, {} away", hp, p.getHealth(), p.distanceTo(blind));
            return !p.hasVehicle() && p.getHealth() < hp;
        }).photo();
        hall("too far to reach", 20, p -> {
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 13), 180, 20);
            blind.wake();
            hp = p.getHealth();
        });
        step("a stone instead").ticks(26).client(this::hold).server(p -> blind.wish(Sightless.Trick.ROCK, p.getPos())).check(p -> blind.windup() > 0).photo();
        step("it flies").ticks(60).until(p -> p.getHealth() < hp).check(p -> {
            LOG.info("SMOKE stone: {} hp, stones {}", p.getHealth(), p.getServerWorld().getEntitiesByClass(Boulder.class, p.getBoundingBox().expand(30), e -> true).size());
            return p.getHealth() < hp;
        }).photo();
        step("in the ear").ticks(40).server(p -> {
            blind.setHealth(4);
            blind.damage(p.getDamageSources().playerAttack(p), 60);
        }).check(p -> !blind.isAlive() && holds(p, Sightless.EAR) || p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(30), e -> e.getStack().isOf(Sightless.EAR)).size() == 1).photo();
        hall("his ear", 20, p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Sightless.EAR));
            guy = mob(p, EntityType.ZOMBIE, FX + 3, FZ + 8);
        });
        step("everything answers").ticks(34).at(4, () -> click(1)).check(p -> guy.hasStatusEffect(StatusEffects.GLOWING)).photo();
        step("silence").ticks(4).server(p -> {
            Sightless.mute = false;
            p.getInventory().clear();
        });
    }

    /** Чужий голос лунає, куди глянув. */
    private void say(ServerPlayerEntity p, Echoes.Voice v, float yaw) {
        go(p, p.getX(), p.getY(), p.getZ(), yaw, 12);
        Echoes.speak(p, v.ordinal());
    }

    // ---- Помилування ----

    private void mercy() {
        scene("he is on his knees", 20, 18000, p -> {
            Grudge.forget(p);
            Pals.forget(p);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            guy = arrive(p, "minecraft:zombie", 2, 5, FX, FZ + 2.6);
        });
        step("he waits").ticks(10).server(Grudge::surrender).clientCheck(() -> Moods.mood(guy.getId()) == 3).photo();
        step("a blow already on its way").ticks(2).server(p -> {
            guy.timeUntilRegen = 0;
            hp = guy.getHealth();
            guy.damage(p.getDamageSources().playerAttack(p), 30);
        }).check(p -> guy.isAlive() && guy.getHealth() == hp);
        step("he bows").ticks(30).check(p -> guy.getTarget() == null).photo();
        step("I let him go").ticks(24).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE pals: {}, grudges {}", Pals.all(p), Grudge.of(p));
            return Pals.all(p).size() == 1 && Grudge.of(p).isEmpty() && did(p, Path.MERCY);
        }).photo();
        step("he leaves").ticks(170).server(p -> guy.setAiDisabled(false)).until(p -> guy.isRemoved()).check(p -> guy.isRemoved());
        scene("no mercy", 20, 18000, p -> {
            guy = arrive(p, "minecraft:skeleton", 1, 1, FX, FZ + 2.6);
            Grudge.surrender(p);
        });
        step("the last blow").ticks(50).at(40, () -> remote(p -> {
            guy.timeUntilRegen = 0;
            guy.damage(p.getDamageSources().playerAttack(p), 1);
        })).check(p -> {
            LOG.info("SMOKE finished: alive {}, pals {}", guy.isAlive(), Pals.all(p).size());
            return !guy.isAlive() && Pals.all(p).size() == 1;
        });
        scene("trouble", 20, 18000, p -> {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 9000, 3, false, false));
            Pals.ready(p, 0);
            for (int i = 0; i < 3; i++) {
                MobEntity m = mob(p, EntityType.HUSK, FX - 3 + 3 * i, FZ + 6);
                m.setAiDisabled(false);
                m.setTarget(p);
            }
            ua.shadowself.Wonder.off = false;
            p.setHealth(6);
        });
        step("he comes by himself").ticks(60).until(p -> Pals.who(p) != null).check(p -> {
            ua.shadowself.Wonder.off = true;
            pal = Pals.who(p);
            LOG.info("SMOKE came for me: {}", pal);
            return pal != null && did(p, Path.FRIEND);
        }).photo();
        step("side by side").ticks(140).each(p -> p.setHealth(Math.max(6, p.getHealth())), () -> {
        }).check(p -> {
            if (pal == null) return false;
            LOG.info("SMOKE he fought: {} dealt, target {}, alive {}", Pals.dealt(p), pal.getTarget(), pal.isAlive());
            return Pals.dealt(p) > 6;
        }).clientCheck(() -> pal != null && Moods.mood(pal.getId()) == 4).photo();
        step("he never hits me").ticks(2).server(p -> {
            if (pal == null) return;
            hp = p.getHealth();
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(pal), 5);
            pal.timeUntilRegen = 0;
            float was = pal.getHealth();
            pal.damage(p.getDamageSources().playerAttack(p), 5);
            hp -= p.getHealth() + (was - pal.getHealth());
        }).check(p -> hp == 0);
        step("goodbye").ticks(160).server(p -> {
            for (LivingEntity e : p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(40), e -> e.getType() == EntityType.HUSK)) e.discard();
            Pals.hurry(p);
        }).until(p -> pal == null || pal.isRemoved()).check(p -> pal != null && pal.isRemoved() && Pals.all(p).size() == 1 && Pals.all(p).get(0).helped() == 1);
        step("the third time").ticks(20).server(p -> {
            Pals.ready(p, 2);
            pal = Pals.all(p).isEmpty() ? null : Pals.aid(p, Pals.all(p).get(0));
        }).check(p -> pal != null).photo();
        step("even").ticks(120).server(Pals::hurry).check(p -> {
            LOG.info("SMOKE even: pals {}", Pals.all(p));
            return Pals.all(p).isEmpty();
        }).photo();
    }

    // ---- Назирець ----

    /** Кам'яна зала з виступами: ріг, стеля, сходи, дах. */
    static void crypt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        int x = (int) FX, z = (int) FZ;
        for (BlockPos b : BlockPos.iterate(x - 11, GROUND, z - 6, x + 11, GROUND + 7, z + 16)) {
            boolean wall = b.getX() == x - 11 || b.getX() == x + 11 || b.getZ() == z - 6 || b.getZ() == z + 16 || b.getY() == GROUND + 7;
            w.setBlockState(b, wall ? (b.getX() * 7 + b.getY() * 3 + b.getZ() * 5) % 6 == 0 ? Blocks.COBBLED_DEEPSLATE.getDefaultState() : Blocks.DEEPSLATE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
        for (BlockPos b : BlockPos.iterate(x - 10, GROUND - 1, z - 5, x + 10, GROUND - 1, z + 15)) w.setBlockState(b, Blocks.DEEPSLATE.getDefaultState(), 2);
        // Перегородка з рогом, сходи й поміст
        for (BlockPos b : BlockPos.iterate(x + 3, GROUND, z + 7, x + 10, GROUND + 6, z + 8)) w.setBlockState(b, Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2);
        for (int i = 0; i < 4; i++) for (BlockPos b : BlockPos.iterate(x - 10 + 0, GROUND, z + 3 + i, x - 8, GROUND + i, z + 3 + i)) w.setBlockState(b, Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 10, GROUND, z + 7, x - 5, GROUND + 3, z + 13)) w.setBlockState(b, Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
        for (int[] l : new int[][]{{-9, 0, -4}, {9, 0, 3}, {0, 6, 6}, {-3, 0, 14}, {6, 0, 14}, {-7, 4, 12}}) w.setBlockState(new BlockPos(x + l[0], GROUND + l[1], z + l[2]), (l[1] == 6 ? Blocks.SOUL_LANTERN.getDefaultState().with(net.minecraft.block.LanternBlock.HANGING, true) : Blocks.SOUL_LANTERN.getDefaultState()), 2);
    }

    private void lair(String name, java.util.function.Consumer<ServerPlayerEntity> more) {
        scene(name, 20, 18000, p -> {
            crypt(p);
            Stalker.forget(p);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            p.setHealth(20);
            Stalker.begin(p);
            more.accept(p);
        });
    }

    private BlockPos at(int x, int y, int z) {
        return new BlockPos((int) FX + x, GROUND + y, (int) FZ + z);
    }

    private void stalker() {
        lair("someone behind the corner", p -> it = Stalker.post(p, at(3, 0, 9), Direction.UP, Stalker.LEAN, Direction.WEST));
        step("he looks out").ticks(50).each(p -> {
        }, () -> {
            mc.player.setYaw(60);
            mc.player.setPitch(0);
        }).check(p -> it.out()).photo();
        step("I look back").ticks(16).client(() -> look(FX + 2.2, GROUND + 2.4, FZ + 9.5)).photo().check(p -> true);
        step("and he hides").ticks(70).until(p -> !it.out()).check(p -> {
            LOG.info("SMOKE stalker: {}", Stalker.info(p));
            return !it.out();
        }).photo();
        lair("on the ceiling", p -> it = Stalker.post(p, at(-1, 6, 8), Direction.DOWN, Stalker.CRAWL, Direction.NORTH));
        step("above").ticks(40).client(() -> look(FX - 0.5, GROUND + 6, FZ + 8.5)).check(p -> true).photo();
        lair("on the ledge", p -> it = Stalker.post(p, at(-5, 4, 8), Direction.UP, Stalker.SIT, Direction.EAST));
        step("he sits and watches").ticks(26).client(() -> look(FX - 4.5, GROUND + 5, FZ + 8.5)).photo().check(p -> true);
        lair("he knows the way", p -> it = Stalker.post(p, at(5, 0, 10), Direction.UP, Stalker.WALK, Direction.WEST));
        step("over the wall").ticks(4).client(() -> mc.player.setYaw(170)).server(p -> hp = Stalker.send(p, at(-1, 6, 12), Direction.DOWN, Stalker.CRAWL, Direction.NORTH, false)).check(p -> {
            LOG.info("SMOKE way of {}", hp);
            return hp > 6;
        });
        step("there").ticks(260).until(p -> it.getBlockPos().equals(at(-1, 6, 12))).check(p -> {
            LOG.info("SMOKE arrived: {}, {}", it.getBlockPos(), Stalker.info(p));
            return it.getBlockPos().equals(at(-1, 6, 12)) && it.normal() == Direction.DOWN;
        });
        lair("he picks a place himself", p -> {
        });
        step("somewhere").ticks(400).client(() -> mc.player.setYaw(180)).until(p -> Stalker.of(p) != null && Stalker.of(p).isAlive() && Stalker.of(p).age > 20).check(p -> {
            it = Stalker.of(p);
            LOG.info("SMOKE perch: {}", Stalker.info(p));
            return it != null && it.age > 0;
        });
        step("and another one").ticks(900).server(p -> {
            Stalker.obsession(p, 0.2f);
            was = it.getPos();
        }).until(p -> Stalker.of(p) != null && Stalker.of(p).getPos().distanceTo(was) > 2).check(p -> {
            LOG.info("SMOKE moved: {}", Stalker.info(p));
            return Stalker.of(p) != null && Stalker.of(p).getPos().distanceTo(was) > 2;
        });
        company();
        scene("extra steps", 20, 18000, p -> {
            Stalker.forget(p);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        });
        for (int i = 0; i < 3; i++) {
            step("walk " + i).ticks(42).client(() -> {
                mc.player.setYaw(mc.player.getYaw() + 180);
                hold("w");
            });
            step("stop " + i).ticks(26).client(this::hold);
        }
        step("I heard it").check(p -> {
            LOG.info("SMOKE omens: {}", Stalker.info(p));
            return Stalker.omens(p) >= 2;
        });
        scene("he follows", 20, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 14, 0, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        });
        step("a long walk").ticks(110).client(() -> {
            mc.player.setYaw(0);
            hold("w");
        }).at(60, () -> remote(p -> Stalker.hurry(p, 9))).check(p -> {
            LOG.info("SMOKE follows: {}", Stalker.info(p));
            return Stalker.of(p) != null;
        });
        step("closer").ticks(30).server(p -> Stalker.hurry(p, 7)).check(p -> Stalker.of(p) != null);
        step("turn around").ticks(12).client(() -> {
            hold();
            mc.player.setYaw(180);
            mc.player.setPitch(0);
        }).check(p -> {
            LOG.info("SMOKE seen: {}", Stalker.info(p));
            return did(p, Path.STALKER);
        }).photo();
        step("he stands still").ticks(24).server(p -> was = Stalker.of(p).getPos()).check(p -> Stalker.of(p).getPos().distanceTo(was) < 0.05).photo();
        step("my hand goes through").ticks(8).server(p -> Stalker.of(p).damage(p.getDamageSources().playerAttack(p), 20)).check(p -> {
            LOG.info("SMOKE slipped: {}, blinked {}", Stalker.info(p), Gaze.blinking());
            return Stalker.of(p).getHealth() == Stalker.of(p).getMaxHealth() && Stalker.of(p).getPos().distanceTo(was) > 3;
        });
        step("he speaks").ticks(50).server(p -> Stalker.say(p, "deaths", 7)).check(p -> true).photo();
        step("hands").ticks(200).client(() -> {
            mc.player.setYaw(0);
            hold();
        }).server(p -> {
            hp = p.getHealth();
            Stalker.hurry(p, 3);
        }).until(p -> p.getHealth() < hp).check(p -> {
            LOG.info("SMOKE covered: {}, {} hp, hands {}", Stalker.info(p), p.getHealth(), Gaze.cover());
            return p.getHealth() < hp && Gaze.cover() > 0.5f;
        }).photo();
        scene("a circle", 20, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 10, 0, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        });
        step("straight first").ticks(80).client(() -> {
            mc.player.setYaw(0);
            hold("w");
        }).at(64, () -> remote(p -> Stalker.hurry(p, 6))).check(p -> true);
        step("then round").ticks(220).at(2, () -> remote(p -> Stalker.hurry(p, 4))).each(p -> {
        }, () -> mc.player.setYaw(mc.player.getYaw() + 4.6f)).until(p -> Stalker.info(p).matches(".*trap=[1-9].*")).check(p -> {
            LOG.info("SMOKE circle: {}", Stalker.info(p));
            it = Stalker.of(p);
            return it != null && it.state() == Stalker.CAUGHT;
        });
        step("he is mine").ticks(30).client(() -> hold()).each(p -> {
        }, () -> {
            if (it != null) look(it.getX(), it.getY() + 0.6, it.getZ());
        }).clientCheck(() -> Gaze.loop() > 8).photo();
        step("he throws himself about").ticks(60).check(p -> it.isAlive()).photo();
        step("now it hurts").ticks(4).server(p -> {
            hp = it.getHealth();
            it.timeUntilRegen = 0;
            it.damage(p.getDamageSources().playerAttack(p), 20);
        }).check(p -> it.getHealth() < hp - 15);
        step("gone").ticks(30).server(p -> {
            it.setHealth(1);
            it.timeUntilRegen = 0;
            it.damage(p.getDamageSources().playerAttack(p), 20);
        }).check(p -> {
            LOG.info("SMOKE beaten: {}", Stalker.info(p));
            return !it.isAlive() && did(p, Path.STALKER_DEAD) && p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(20), e -> e.getStack().isOf(Stalker.EXTRA)).size() + (holds(p, Stalker.EXTRA) ? 1 : 0) > 0;
        }).photo();
    }

    // ---- Лють ----

    private static final int[] SHAFT = {-4, 4};

    /** Коридор із перешкодами: сходинка, стіна на два блоки, яма, паркан, стіна з отвором один на один. */
    private static void course(ServerPlayerEntity p, boolean open) {
        ServerWorld w = p.getServerWorld();
        int x = (int) FX, z = (int) FZ;
        for (BlockPos b : BlockPos.iterate(x - 5, GROUND - 3, z - 16, x + 5, GROUND - 1, z + 20)) w.setBlockState(b, Blocks.DEEPSLATE_TILES.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 5, GROUND, z - 16, x + 5, GROUND + 4, z + 20)) w.setBlockState(b, (b.getX() == x + 5 ) || !open && b.getX() == x - 5 ? Blocks.DEEPSLATE_BRICKS.getDefaultState() : b.getX() == x - 5 ? Blocks.BARRIER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 4, GROUND, z - 9, x + 4, GROUND, z - 9)) w.setBlockState(b, Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 4, GROUND, z - 5, x + 4, GROUND + 1, z - 5)) w.setBlockState(b, Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 4, GROUND - 3, z, x + 4, GROUND - 1, z + 3)) w.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 4, GROUND, z + 7, x + 4, GROUND, z + 7)) w.setBlockState(b, Blocks.DARK_OAK_FENCE.getDefaultState().with(net.minecraft.block.FenceBlock.EAST, true).with(net.minecraft.block.FenceBlock.WEST, true), 2);
        for (BlockPos b : BlockPos.iterate(x - 4, GROUND, z + 12, x + 4, GROUND + 4, z + 13)) if (!(b.getX() == x && b.getY() == GROUND + 1)) w.setBlockState(b, Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 5, GROUND + 5, z + 10, x + 5, GROUND + 5, z + 14)) w.setBlockState(b, Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2);
        for (BlockPos b : BlockPos.iterate(x - 5, GROUND, z - 17, x + 5, GROUND + 4, z - 17)) w.setBlockState(b, open ? Blocks.BARRIER.getDefaultState() : Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2); // щоб не обійшов збоку
        for (int[] l : new int[][]{{4, -13}, {4, -2}, {4, 5}, {4, 10}, {4, 17}}) w.setBlockState(new BlockPos(x + l[0], GROUND, z + l[1]), Blocks.SOUL_LANTERN.getDefaultState(), 2);
    }

    private static void flatten(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (BlockPos b : BlockPos.iterate((int) FX - 8, GROUND - 3, (int) FZ - 18, (int) FX + 8, GROUND + 6, (int) FZ + 24)) w.setBlockState(b, (b.getY() >= GROUND ? Blocks.AIR : b.getY() == GROUND - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).getDefaultState(), 2);
    }

    volatile int leapt, squeezed, near;
    volatile String last = "";

    private void watch(ServerPlayerEntity p) {
        Stalker s = Stalker.of(p);
        if (s == null) return;
        if (s.posture() == Stalker.LEAP) leapt++;
        if (Math.abs(s.getZ() - FZ - 13) < 0.9 && s.getY() < GROUND + 2) squeezed++;
        if (s.distanceTo(p) < 3) near++;
        if (now() % 20 == 0) LOG.info("SMOKE chase {} at {} {} {}: {}", now(), Math.round(s.getX() - FX), Math.round((s.getY() - GROUND) * 10) / 10f, Math.round((s.getZ() - FZ) * 10) / 10f, last = Stalker.chase(p));
    }

    private void rage() {
        scene("he remembers every blow", 20, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 16, 0, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        });
        step("he walks behind").ticks(130).client(() -> {
            mc.player.setYaw(0);
            hold("w");
        }).at(60, () -> remote(p -> Stalker.hurry(p, 9))).check(p -> Stalker.of(p) != null);
        step("four blows").ticks(100).client(() -> hold()).each(p -> {
            if (now() % 16 == 0 && Stalker.of(p) != null && Stalker.raging(p) == 0) Stalker.of(p).damage(p.getDamageSources().playerAttack(p), 6);
        }, () -> {
        }).until(p -> Stalker.raging(p) > 0).check(p -> {
            LOG.info("SMOKE rage: {}, wrath {}", Stalker.chase(p), Stalker.wrath(p));
            it = Stalker.of(p);
            return Stalker.raging(p) > 0 && it.distanceTo(p) > 6;
        });
        step("he drops on all fours").ticks(40).each(p -> {
        }, () -> {
            if (it != null) look(it.getX(), it.getY() + 0.8, it.getZ());
        }).check(p -> it.posture() == Stalker.CRAWL).photo();
        step("now it can be hurt").ticks(6).server(p -> {
            hp = it.getHealth();
            it.timeUntilRegen = 0;
            it.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE hurt in rage: {} of {}", it.getHealth(), hp);
            return it.getHealth() < hp - 4 && Stalker.raging(p) > 0;
        });
        step("he bites").ticks(200).server(p -> hp = p.getHealth()).each(this::watch, () -> {
            if (it != null) look(it.getX(), it.getY() + 0.5, it.getZ());
        }).until(p -> p.getHealth() < hp - 1).check(p -> {
            LOG.info("SMOKE bitten: {} of {}, {}", p.getHealth(), hp, Stalker.chase(p));
            return p.getHealth() < hp - 1;
        }).photo();
        step("he backs off when it hurts").ticks(12).server(p -> {
            p.setHealth(20);
            it.timeUntilRegen = 0;
            for (int i = 0; i < 6; i++) {
                it.timeUntilRegen = 0;
                it.damage(p.getDamageSources().playerAttack(p), 14);
            }
        }).check(p -> {
            LOG.info("SMOKE fled: {}, {} hp, {} away", Stalker.chase(p), it.getHealth(), it.distanceTo(p));
            return Stalker.raging(p) == 0 && it.isAlive() && it.posture() == Stalker.WALK;
        });
        scene("over everything", 20, 18000, p -> {
            course(p, false);
            Stalker.forget(p);
            leapt = squeezed = near = 0;
            go(p, FX, GROUND, FZ + 18, 180, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 4, false, false));
            Stalker.begin(p);
        });
        step("he comes for me").ticks(300).server(p -> it = Stalker.loose(p, at(-1, 0, -14), 6)).each(this::watch, () -> {
        }).until(p -> near > 0).check(p -> {
            LOG.info("SMOKE course: {} ticks, leapt {}, in the hole {}, {}", now(), leapt, squeezed, last);
            return near > 0 && leapt > 8 && squeezed > 2;
        });
        scene("he will not swim", 20, 18000, p -> {
            flatten(p);
            for (BlockPos b : BlockPos.iterate((int) FX - 4, GROUND - 3, (int) FZ - 4, (int) FX + 4, GROUND - 1, (int) FZ + 4)) p.getServerWorld().setBlockState(b, b.getY() == GROUND - 3 ? Blocks.STONE.getDefaultState() : Blocks.WATER.getDefaultState(), 2);
            Stalker.forget(p);
            go(p, FX, GROUND - 1, FZ, 0, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.WATER_BREATHING, 900, 0, false, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
        });
        step("only the shore").ticks(170).server(p -> {
            hp = p.getHealth();
            near = 0;
            it = Stalker.loose(p, at(0, 0, 13), 6);
        }).each(p -> {
            watch(p);
            if (it != null && it.isTouchingWater()) near += 100;
        }, () -> {
            if (it != null) look(it.getX(), it.getY() + 0.5, it.getZ());
        }).check(p -> {
            LOG.info("SMOKE water: {} of {}, near {}, {}", p.getHealth(), hp, near, Stalker.chase(p));
            return p.getHealth() >= hp && near < 100 && it.distanceTo(p) < 9;
        }).photo();
        scene("somebody else", 20, 18000, p -> {
            flatten(p);
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 6, 0, 0);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
            prey = net.minecraft.entity.EntityType.COW.create(p.getServerWorld());
            prey.refreshPositionAndAngles(FX + 3, GROUND, FZ + 8, 90, 0);
            p.getServerWorld().spawnEntity(prey);
        });
        step("he runs it down").ticks(200).server(p -> {
            it = Stalker.loose(p, at(-6, 0, 12), 1);
            Stalker.feed(p, prey);
        }).each(this::watch, () -> {
            if (prey != null) look(prey.getX(), prey.getY() + 0.7, prey.getZ());
        }).until(p -> Stalker.chase(p).endsWith("carried")).check(p -> {
            LOG.info("SMOKE cow: {}", Stalker.chase(p));
            return Stalker.chase(p).endsWith("carried") && it.prey() == p;
        });
        step("and drags it away").ticks(24).photo().check(p -> prey.distanceTo(it) < 2 && prey.isAlive());
        step("it was not me").ticks(160).each(this::watch, () -> {
        }).until(p -> !prey.isAlive()).check(p -> !prey.isAlive() && p.getHealth() >= 19);
        scene("four walls and a door", 20, 18000, p -> {
            flatten(p);
            Stalker.forget(p);
            ServerWorld w = p.getServerWorld();
            for (BlockPos b : BlockPos.iterate(at(-2, 0, -2), at(2, 3, 2))) if (Math.abs(b.getX() - (int) FX) == 2 || Math.abs(b.getZ() - (int) FZ) == 2 || b.getY() == GROUND + 3) w.setBlockState(b, Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
            w.setBlockState(at(0, 0, 2), Blocks.SPRUCE_DOOR.getDefaultState().with(net.minecraft.block.DoorBlock.HALF, net.minecraft.block.enums.DoubleBlockHalf.LOWER), 2);
            w.setBlockState(at(0, 1, 2), Blocks.SPRUCE_DOOR.getDefaultState().with(net.minecraft.block.DoorBlock.HALF, net.minecraft.block.enums.DoubleBlockHalf.UPPER), 2);
            go(p, FX, GROUND, FZ, 0, 4);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            Stalker.begin(p);
        });
        step("the door will not hold").ticks(330).server(p -> {
            hp = p.getHealth();
            it = Stalker.loose(p, at(2, 0, 12), 2);
        }).each(this::watch, () -> mc.player.setYaw(0)).until(p -> p.getServerWorld().getBlockState(at(0, 0, 2)).get(net.minecraft.block.DoorBlock.OPEN)).check(p -> {
            LOG.info("SMOKE door: {}, planning {} us at most, {} us on average of {}", Stalker.chase(p), Stalker.dearest / 1000, Stalker.spent / Math.max(1, Stalker.plans) / 1000, Stalker.plans);
            return p.getServerWorld().getBlockState(at(0, 0, 2)).get(net.minecraft.block.DoorBlock.OPEN) && p.getHealth() >= hp;
        }).photo();
        step("he is inside").ticks(100).each(this::watch, () -> {
        }).until(p -> p.getHealth() < hp).check(p -> p.getHealth() < hp).photo();
        step("the ground is whole").ticks(6).server(p -> {
            Stalker.forget(p);
            flatten(p);
        }).check(p -> true);
    }

    volatile net.minecraft.entity.passive.CowEntity prey;

    volatile Vec3d was = Vec3d.ZERO;
    volatile net.fabricmc.fabric.api.entity.FakePlayer friend;

    /** Двоє в полі: спершу він ходить за одним, тоді йому стає цікавіше з іншим. */
    private void company() {
        scene("two of us", 20, 18000, p -> {
            Stalker.forget(p);
            friend = net.fabricmc.fabric.api.entity.FakePlayer.get(p.getServerWorld(), new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-00000000a11e"), "Lost"));
            friend.refreshPositionAndAngles(FX + 19, GROUND, FZ + 6, 0, 0);
            data(friend).level = 20;
            friend.setHealth(3);
            p.getServerWorld().onPlayerConnected(friend);
            Stalker.begin(p);
            Stalker.bore(p);
        });
        step("he would rather have the other one").ticks(260).until(p -> !Stalker.info(friend).equals("none")).check(p -> {
            LOG.info("SMOKE interest: mine {}, his {}", Stalker.info(p), Stalker.info(friend));
            return Stalker.info(p).equals("none") && !Stalker.info(friend).equals("none");
        });
        step("and he settles near him").ticks(500).until(p -> Stalker.of(friend) != null && Stalker.of(friend).age > 5 && Stalker.of(friend).squaredDistanceTo(friend) < 40 * 40).check(p -> {
            LOG.info("SMOKE near the other: {}", Stalker.info(friend));
            return Stalker.of(friend) != null && Stalker.of(friend).prey() == friend;
        });
        step("alone again").ticks(4).server(p -> {
            Stalker.forget(friend);
            friend.discard();
        });
    }

    // ---- Нові істоти ----

    volatile FalseLight bulb;
    volatile Changeling cow;
    volatile Swarm moths;
    volatile HutSnail hut;

    private void lure() {
        hall("a lantern in the dark", 20, p -> bulb = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 200, 20));
        step("it is only a lantern").ticks(50).client(() -> mc.player.setPitch(6)).check(p -> bulb.stage() == FalseLight.LURES && bulb.windup() == 0).photo();
        step("a pig comes closer").ticks(30).server(p -> guy = mob(p, EntityType.PIG, FX + 0.6, FZ + 7.8)).until(p -> bulb.stage() == FalseLight.UP).check(p -> {
            LOG.info("SMOKE lure: stage {}, pig {}", bulb.stage(), guy.getHealth());
            return bulb.stage() == FalseLight.UP && guy.getHealth() < guy.getMaxHealth();
        }).photo();
        step("it leaps at a sound").ticks(140).server(p -> {
            guy.discard();
            hp = p.getHealth();
        }).until(p -> p.getHealth() < hp).check(p -> {
            LOG.info("SMOKE leapt: {} hp, {} away", p.getHealth(), p.distanceTo(bulb));
            return p.getHealth() < hp;
        }).photo();
        step("and goes back under").ticks(320).server(p -> ua.shadowself.Rules.set(p, ua.shadowself.Rules.Rule.WITS.ordinal(), 0)).each(p -> p.setHealth(20), () -> {
        }).until(p -> bulb.stage() == FalseLight.DIVES).check(p -> bulb.stage() == FalseLight.DIVES);
        step("somewhere else").ticks(60).each(p -> p.setHealth(20), () -> {
        }).until(p -> bulb.stage() == FalseLight.LURES).check(p -> {
            LOG.info("SMOKE moved to {}, stage {}", bulb.getPos(), bulb.stage());
            ua.shadowself.Rules.set(p, ua.shadowself.Rules.Rule.WITS.ordinal(), 100); // простий лише перелазить, кмітливий одразу полює
            return bulb.stage() == FalseLight.LURES;
        });
        hall("the bulb", 20, p -> bulb = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 20));
        step("an arrow").ticks(30).client(() -> mc.player.setPitch(4)).server(this::arrow).until(p -> bulb.stage() == FalseLight.DAZED).check(p -> bulb.stage() == FalseLight.DAZED && did(p, Path.LURE));
        step("blind and helpless").ticks(16).check(p -> true).photo();
        step("soft now").ticks(2).server(p -> {
            hp = bulb.getHealth();
            bulb.timeUntilRegen = 0;
            bulb.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> hp - bulb.getHealth() > 12);
        step("two lights left").ticks(30).server(p -> {
            bulb.setHealth(1);
            bulb.timeUntilRegen = 0;
            bulb.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> !bulb.isAlive() && drops(p, FalseLight.ITEM) > 0);
        hall("live bait", 20, p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(FalseLight.ITEM, 3));
            for (int i = -1; i < 2; i += 2) {
                MobEntity m = mob(p, EntityType.HUSK, FX + 3 * i, FZ + 9);
                m.setAiDisabled(false);
                m.setTarget(p);
                guy = m;
            }
        });
        step("look there").ticks(90).client(() -> mc.player.setPitch(24)).at(3, () -> click(1)).check(p -> {
            LOG.info("SMOKE bait: target {}, {} left", guy.getTarget(), p.getMainHandStack().getCount());
            FalseLight b = p.getServerWorld().getEntitiesByClass(FalseLight.class, p.getBoundingBox().expand(20), e -> e.stage() == FalseLight.BAIT).stream().findFirst().orElse(null);
            return b != null && guy.getTarget() == null && guy.squaredDistanceTo(b) < 16 && p.getMainHandStack().getCount() == 2 && p.getHealth() == 20;
        }).photo();
    }

    private void arrow(ServerPlayerEntity p) {
        net.minecraft.entity.projectile.ArrowEntity a = new net.minecraft.entity.projectile.ArrowEntity(p.getServerWorld(), p, new ItemStack(net.minecraft.item.Items.ARROW), null);
        Vec3d to = bulb.lamp().subtract(p.getEyePos());
        a.setPosition(p.getEyePos().add(0, -0.1, 0));
        a.setVelocity(to.x, to.y + to.length() * 0.02, to.z, 2.6f, 0);
        p.getServerWorld().spawnEntity(a);
    }

    private static int drops(ServerPlayerEntity p, net.minecraft.item.Item i) {
        int n = 0;
        for (net.minecraft.entity.ItemEntity e : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(24), e -> e.getStack().isOf(i))) n += e.getStack().getCount();
        return n + p.getInventory().count(i);
    }

    private void herd(ServerPlayerEntity p, double x, double z, int n) {
        for (int i = 0; i < n; i++) mob(p, EntityType.COW, x + 2.1 * Math.cos(i * 1.7), z + 2.1 * Math.sin(i * 1.7)).setAiDisabled(false);
    }

    private void changeling() {
        scene("a herd", 20, 2000, p -> {
            herd(p, FX - 1, FZ + 9, 5);
            cow = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 8), 120, 0, 20);
        });
        step("one of them keeps apart").ticks(110).each(p -> {
        }, () -> look(cow.getX(), GROUND + 0.4, cow.getZ())).check(p -> {
            double least = 99;
            for (LivingEntity e : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.passive.CowEntity.class, p.getBoundingBox().expand(40), e -> true)) least = Math.min(least, e.distanceTo(cow));
            LOG.info("SMOKE herd: nearest cow {} away, stage {}", least, cow.stage());
            return cow.stage() == Changeling.HIDES && least > 2.4;
        }).photo();
        step("closer to its shadow").ticks(12).server(p -> go(p, cow.getX() + 1, GROUND, cow.getZ() - 4.4, 10, 20)).each(p -> {
        }, () -> look(cow.getX(), GROUND + 0.4, cow.getZ())).check(p -> true).photo();
        step("I strike first").ticks(12).server(p -> cow.damage(p.getDamageSources().playerAttack(p), 6)).check(p -> cow.stage() != Changeling.HIDES && did(p, Path.CHANGELING)).photo();
        step("upside down").ticks(40).until(p -> cow.stage() == Changeling.FIGHTS).check(p -> cow.stage() == Changeling.FIGHTS).photo();
        step("it stabs").ticks(160).server(p -> hp = p.getHealth()).each(p -> {
        }, () -> look(cow.getX(), GROUND + 0.8, cow.getZ())).until(p -> p.getHealth() < hp).check(p -> {
            LOG.info("SMOKE stabbed: {} hp", p.getHealth());
            return p.getHealth() < hp;
        }).photo();
        step("a cow no more").ticks(30).server(p -> {
            p.setHealth(20);
            cow.setHealth(1);
            cow.timeUntilRegen = 0;
            cow.damage(p.getDamageSources().playerAttack(p), 9);
        }).check(p -> !cow.isAlive() && drops(p, net.minecraft.item.Items.LEATHER) > 0);
        scene("I only came to milk it", 20, 2000, p -> {
            cow = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.2), 90, 0, 20);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.BUCKET));
        });
        step("a hand on its side").ticks(10).client(() -> mc.player.setPitch(20)).at(2, () -> click(1)).check(p -> cow.stage() != Changeling.HIDES).photo();
        for (int i = 1; i < 3; i++) {
            int shape = i;
            scene("shape " + i, 20, 2000, p -> {
                cow = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 6), 90, shape, 20);
            });
            step("shape " + i + " as is").ticks(14).client(() -> mc.player.setPitch(14)).check(p -> cow.stage() == Changeling.HIDES).photo();
            step("shape " + i + " turned").ticks(44).server(p -> cow.reveal()).check(p -> cow.stage() == Changeling.FIGHTS).photo();
        }
    }

    private void swarm() {
        scene("black moths", 20, 18000, p -> {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            moths = Swarm.create(p.getServerWorld(), new Vec3d(FX + 5, GROUND + 3, FZ + 7), 20);
        });
        step("one body").ticks(34).each(p -> {
        }, () -> look(moths.getX(), moths.getY() + 0.5, moths.getZ())).check(p -> moths.isAlive()).photo();
        step("it makes a face").ticks(240).until(p -> moths.form() == Swarm.FACE).check(p -> moths.form() == Swarm.FACE);
        step("it looks at me").ticks(34).client(() -> {
            mc.player.setYaw(0);
            mc.player.setPitch(-10);
        }).check(p -> true).photo();
        step("wings in my eyes").ticks(80).server(p -> hp = p.getHealth()).until(p -> p.getHealth() < hp).check(p -> {
            LOG.info("SMOKE wings: {} hp, blind {}", p.getHealth(), p.hasStatusEffect(StatusEffects.BLINDNESS));
            return p.getHealth() < hp && p.hasStatusEffect(StatusEffects.BLINDNESS);
        });
        step("a blade finds nothing").ticks(4).server(p -> {
            p.setHealth(20);
            p.removeStatusEffect(StatusEffects.BLINDNESS);
            hp = moths.getHealth();
            moths.timeUntilRegen = 0;
            moths.damage(p.getDamageSources().playerAttack(p), 10);
            hp -= moths.getHealth();
        }).check(p -> hp < 2.5);
        step("a torch does").ticks(4).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.TORCH));
            hp = moths.getHealth();
            moths.timeUntilRegen = 0;
            moths.damage(p.getDamageSources().playerAttack(p), 1);
            hp -= moths.getHealth();
        }).check(p -> hp > 8 && did(p, Path.SWARM));
        step("a campfire").ticks(120).server(p -> {
            moths.setHealth(moths.getMaxHealth());
            p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 6), Blocks.CAMPFIRE.getDefaultState());
        }).each(p -> p.setHealth(20), () -> look(FX + 0.5, GROUND + 1.2, FZ + 6.5)).until(p -> moths.getHealth() < moths.getMaxHealth() * 0.8f).check(p -> {
            LOG.info("SMOKE fire: form {}, {} of {}", moths.form(), moths.getHealth(), moths.getMaxHealth());
            return moths.form() == Swarm.LIGHT && moths.getHealth() < moths.getMaxHealth();
        }).photo();
        step("ashes").ticks(300).each(p -> p.setHealth(20), () -> {
        }).until(p -> !moths.isAlive()).check(p -> !moths.isAlive() && drops(p, Curios.JAR_ITEM) > 0).photo();
        scene("a torch in the field", 20, 18000, p -> {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 6), Blocks.TORCH.getDefaultState());
            moths = Swarm.create(p.getServerWorld(), new Vec3d(FX, GROUND + 3, FZ + 8), 20);
        });
        step("beaten out by wings").ticks(260).until(p -> p.getServerWorld().getBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 6)).isAir()).check(p -> moths.isAlive() && p.getServerWorld().getBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 6)).isAir());
    }

    private void snail() {
        scene("a house goes by", 20, 2000, p -> hut = HutSnail.create(p.getServerWorld(), new Vec3d(FX + 2, GROUND, FZ + 4), 90));
        step("slowly").ticks(60).server(p -> hut.getNavigation().startMovingTo(FX - 3, GROUND, FZ + 4, 1.4)).each(p -> {
            if (p.age % 20 == 0) hut.getNavigation().startMovingTo(FX - 3, GROUND, FZ + 4, 1.4);
        }, () -> look(hut.getX(), GROUND + 0.8, hut.getZ())).check(p -> {
            LOG.info("SMOKE snail at {}", hut.getPos());
            return hut.getX() < FX + 1.4;
        }).photo();
        step("slippery").ticks(14).server(p -> {
            p.removeStatusEffect(StatusEffects.SPEED);
            go(p, FX + 2, GROUND, FZ + 4, 90, 10);
        }).check(p -> p.hasStatusEffect(StatusEffects.SPEED)).photo();
        step("knock knock").ticks(24).server(p -> {
            hut.getNavigation().stop();
            go(p, hut.getX() + Vec3d.fromPolar(0, hut.bodyYaw).x * 2.2, GROUND, hut.getZ() + Vec3d.fromPolar(0, hut.bodyYaw).z * 2.2, 0, 0);
        }).each(p -> {
        }, () -> look(hut.getX(), GROUND + 0.8, hut.getZ())).at(6, () -> click(1)).check(p -> hut.opens()).photo();
        step("something small").ticks(50).until(p -> did(p, Path.SNAIL)).check(p -> did(p, Path.SNAIL)).photo();
        step("not twice a day").ticks(70).at(60, () -> click(1)).check(p -> !hut.opens());
        step("it is afraid").ticks(16).server(p -> hut.damage(p.getDamageSources().playerAttack(p), 5)).check(p -> hut.hides() && hut.getHealth() == hut.getMaxHealth()).photo();
        step("a treat").ticks(200).until(p -> !hut.hides()).check(p -> !hut.hides());
        step("berries").ticks(30).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(net.minecraft.item.Items.SWEET_BERRIES));
            go(p, hut.getX() + 1.6, GROUND, hut.getZ(), 90, 20);
        }).each(p -> {
        }, () -> look(hut.getX(), GROUND + 0.8, hut.getZ())).at(6, () -> click(1)).check(p -> hut.happy()).photo();
    }

    void look(double x, double y, double z) {
        Vec3d d = new Vec3d(x, y, z).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(MathHelper.atan2(-d.x, d.z)));
        mc.player.setPitch((float) -Math.toDegrees(MathHelper.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    // ---- Плівки ----

    static final int DUSK = 12760;

    /** Невидиме світло, щоб на плівці було видно темну залу. */
    static void glim(ServerPlayerEntity p, int level) {
        ServerWorld w = p.getServerWorld();
        for (BlockPos b : BlockPos.iterate((int) FX - 10, GROUND + 2, (int) FZ - 5, (int) FX + 10, GROUND + 6, (int) FZ + 15))
            if ((b.getX() & 3) == 0 && (b.getZ() & 3) == 0 && (b.getY() - GROUND) % 4 == 2 && w.getBlockState(b).isAir()) w.setBlockState(b, Blocks.LIGHT.getDefaultState().with(net.minecraft.block.LightBlock.LEVEL_15, level), 2);
    }

    /** Хата з двосхилим дахом, вікно світиться. */
    private static void cabin(ServerWorld w, int x, int z) {
        for (BlockPos b : BlockPos.iterate(x, GROUND, z, x + 6, GROUND + 3, z + 6)) {
            boolean wall = b.getX() == x || b.getX() == x + 6 || b.getZ() == z || b.getZ() == z + 6, corner = (b.getX() == x || b.getX() == x + 6) && (b.getZ() == z || b.getZ() == z + 6);
            w.setBlockState(b, corner ? Blocks.SPRUCE_LOG.getDefaultState() : wall ? Blocks.SPRUCE_PLANKS.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
        for (int i = 0; i < 4; i++) for (int k = -1; k <= 7; k++) for (int s : new int[]{i - 1, 7 - i}) {
            BlockPos b = new BlockPos(x + s, GROUND + 3 + i, z + k);
            if (i == 3) w.setBlockState(new BlockPos(x + 3, GROUND + 7, z + k), Blocks.DARK_OAK_PLANKS.getDefaultState(), 2);
            w.setBlockState(b, Blocks.DARK_OAK_STAIRS.getDefaultState().with(net.minecraft.block.StairsBlock.FACING, s == i - 1 ? Direction.EAST : Direction.WEST), 2);
            if (k >= 0 && k <= 6 && i > 0) for (int q = x + i; q <= x + 6 - i; q++) if (w.getBlockState(new BlockPos(q, GROUND + 3 + i, z + k)).isAir() && (k == 0 || k == 6)) w.setBlockState(new BlockPos(q, GROUND + 3 + i, z + k), Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
        }
        for (int k = -1; k <= 7; k++) w.setBlockState(new BlockPos(x + 3, GROUND + 6, z + k), Blocks.DARK_OAK_PLANKS.getDefaultState(), 2);
        for (int k : new int[]{2, 4}) w.setBlockState(new BlockPos(x + k, GROUND + 1, z), Blocks.YELLOW_STAINED_GLASS.getDefaultState(), 2);
        w.setBlockState(new BlockPos(x + 3, GROUND + 1, z + 3), Blocks.LANTERN.getDefaultState(), 2);
    }

    /** Поволі перевести погляд. */
    private void stare(net.minecraft.entity.Entity e, double up, float k) {
        Vec3d to = e.getPos().add(0, up, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw(MathHelper.lerpAngleDegrees(k, mc.player.getYaw(), (float) Math.toDegrees(MathHelper.atan2(-to.x, to.z))));
        mc.player.setPitch(MathHelper.lerp(k, mc.player.getPitch(), (float) -Math.toDegrees(MathHelper.atan2(to.y, to.horizontalLength()))));
    }

    /** Камера веде за ним. */
    private Runnable after(java.util.function.Supplier<net.minecraft.entity.Entity> who, double up) {
        return () -> {
            track = who.get();
            trackUp = up;
        };
    }

    private void haunt(ServerPlayerEntity p, double x, double z, float yaw) {
        go(p, x, GROUND, z, yaw, 0);
        Stalker.forget(p);
        Stalker.begin(p);
    }

    void gloomFilms() {
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fg-course", 150, new double[]{-8.5, 3, -9, 0, 1, -8, -8.5, 3, 11, 0, 1, 12, 62}, 18000, p -> {
            course(p, true);
            glim(p, 14);
            haunt(p, FX, FZ + 18, 180);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 4, false, false));
        }, after(() -> it, 0.8)).at(6, () -> remote(p -> it = Stalker.loose(p, at(-1, 0, -14), 8)));
        film("fg-hole", 120, new double[]{2.6, 1.7, 17, 0, 1.4, 13, 1.4, 1.5, 17.4, 0, 1.4, 13, 56}, 18000, p -> {
            course(p, false);
            glim(p, 14);
            haunt(p, FX - 3, FZ + 19, 180);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 4, false, false));
        }, () -> {
        }).at(6, () -> remote(p -> it = Stalker.loose(p, at(1, 0, 9), 2)));
        film("fg-rage", 330, null, DUSK, p -> {
            flatten(p);
            haunt(p, FX, FZ - 16, 0);
            p.setHealth(20);
        }, () -> {
            int t = now();
            if (t < 60 && it != null) stare(it, 0.9, 0.2f);
            else {
                mc.player.setPitch(0);
                float to = t > 118 && t < 142 || t > 178 && t < 196 || t > 236 && t < 262 ? 180 : 0;
                mc.player.setYaw(MathHelper.lerp(0.35f, mc.player.getYaw(), to));
            }
            hold(t < 60 ? "" : t > 270 ? "" : Math.abs(mc.player.getYaw()) < 30 ? "wr" : "s");
        }).at(2, () -> remote(p -> it = Stalker.loose(p, at(0, 0, -29), 34)));
        film("fg-leap", 130, new double[]{6.6, 2.4, -7.6, 0, 1, 0, 6.2, 2.1, 3.4, 0, 1, 2, 60}, DUSK, p -> {
            flatten(p);
            for (int[] b : new int[][]{{0, -5}, {1, -5}, {0, 2}}) for (int x = -8; x <= 8; x++) p.getServerWorld().setBlockState(at(x, b[0], b[1]), b[1] < 0 ? Blocks.MOSSY_COBBLESTONE.getDefaultState() : Blocks.OAK_FENCE.getDefaultState().with(net.minecraft.block.FenceBlock.EAST, true).with(net.minecraft.block.FenceBlock.WEST, true), 2);
            haunt(p, FX, FZ + 9, 180);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 4, false, false));
        }, after(() -> it, 0.7)).at(6, () -> remote(p -> it = Stalker.loose(p, at(0, 0, -13), 4)));
        film("fg-cow", 170, new double[]{8.4, 1.7, 7, 2, 0.8, 8, 9, 1.9, 21, 0, 0.8, 12, 56}, DUSK, p -> {
            flatten(p);
            haunt(p, FX, FZ - 6, 0);
            prey = net.minecraft.entity.EntityType.COW.create(p.getServerWorld());
            prey.refreshPositionAndAngles(FX + 3, GROUND, FZ + 8, 90, 0);
            p.getServerWorld().spawnEntity(prey);
        }, after(() -> now() < 40 ? prey : it, 0.8)).at(14, () -> remote(p -> {
            it = Stalker.loose(p, at(-8, 0, 13), 1);
            Stalker.feed(p, prey);
        }));
        film("fg-corner", 230, new double[]{0.4, 1.6, 4.4, 2.8, 1.7, 9.4, 0.9, 1.7, 5.6, 2.6, 1.9, 9.4, 46}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            haunt(p, FX - 6, FZ + 1, 120);
            it = Stalker.post(p, at(3, 0, 9), Direction.UP, Stalker.LEAN, Direction.WEST);
        }, () -> {
        }).at(140, () -> look(FX + 2.2, GROUND + 2.4, FZ + 9.5));
        film("fg-above", 190, null, 18000, p -> {
            crypt(p);
            glim(p, 11);
            haunt(p, FX, FZ + 2, 0);
            it = Stalker.post(p, at(0, 6, 8), Direction.DOWN, Stalker.CRAWL, Direction.NORTH);
        }, () -> {
            int t = now();
            hold(t < 26 ? "w" : "");
            if (t < 60 || it == null || !it.isAlive()) return;
            stare(it, 0.3, 0.07f);
            if (t < 104) mc.options.getFov().setValue(Math.max(36, 70 - Math.max(0, t - 70)));
            else mc.options.getFov().setValue(Math.min(70, mc.options.getFov().getValue() + 4));
        });
        film("fg-climb", 260, new double[]{-3, 1.7, 5, 1.5, 1.6, 14, -3.6, 2.2, 7, -1, 4.6, 13, 58}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            haunt(p, FX - 6, FZ - 3, 180);
            it = Stalker.post(p, at(1, 0, 14), Direction.UP, Stalker.WALK, Direction.WEST);
        }, after(() -> it, 1)).at(16, () -> remote(p -> Stalker.send(p, at(-1, 6, 9), Direction.DOWN, Stalker.CRAWL, Direction.NORTH, false)));
        film("fg-stairs", 250, new double[]{-3.4, 1.6, 2.6, -9, 1.7, 0, -3.6, 5.3, 4.4, -9, 4.6, 8, 48}, 18000, p -> {
            crypt(p);
            glim(p, 14);
            haunt(p, FX + 7, FZ - 4, 180);
            it = Stalker.post(p, at(-9, 0, -2), Direction.UP, Stalker.WALK, Direction.WEST);
        }, after(() -> it, 1.3)).at(8, () -> remote(p -> Stalker.send(p, at(-9, 4, 10), Direction.UP, Stalker.SIT, Direction.EAST, false)));
        film("fg-down", 230, new double[]{-3.6, 5.3, 4.4, -9, 4.6, 8, -3.4, 1.6, 2.6, -9, 1.4, 0, 48}, 18000, p -> {
            crypt(p);
            glim(p, 14);
            haunt(p, FX + 7, FZ - 4, 180);
            it = Stalker.post(p, at(-9, 4, 10), Direction.UP, Stalker.WALK, Direction.WEST);
        }, after(() -> it, 1.3)).at(8, () -> remote(p -> Stalker.send(p, at(-9, 0, -3), Direction.UP, Stalker.WALK, Direction.EAST, false)));
        film("fg-run", 140, new double[]{4, 1.4, 5.4, 2, 0.6, 1, 2.6, 1.6, 4.4, -2, 3, 10, 64}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            haunt(p, FX + 6, FZ - 4, 180);
            it = Stalker.post(p, at(2, 0, 0), Direction.UP, Stalker.CRAWL, Direction.WEST);
        }, after(() -> it, 0.5)).at(20, () -> remote(p -> Stalker.send(p, at(-7, 6, 9), Direction.DOWN, Stalker.CRAWL, Direction.EAST, true)));
        film("fg-roof", 210, null, DUSK, p -> {
            cabin(p.getServerWorld(), (int) FX - 3, (int) FZ + 7);
            haunt(p, FX - 1.5, FZ - 7, 0);
            it = Stalker.post(p, at(0, 8, 7), Direction.UP, Stalker.SIT, Direction.NORTH);
        }, () -> {
            int t = now();
            hold(t < 30 ? "w" : "");
            if (t < 66 || it == null || !it.isAlive()) return;
            stare(it, 0.7, 0.07f);
            mc.options.getFov().setValue(Math.max(30, 70 - Math.max(0, t - 96)));
        });
        film("fg-follow", 270, null, DUSK, p -> {
            haunt(p, FX, FZ - 14, 0);
            Stalker.obsession(p, 1);
        }, () -> {
            int t = now();
            hold(t < 116 || t > 156 && t < 192 ? "w" : "");
            float to = t > 118 && t < 154 || t > 194 ? 180 : 0;
            mc.player.setYaw(MathHelper.lerp(0.3f, mc.player.getYaw(), to));
            mc.player.setPitch(0);
        }).at(60, () -> remote(p -> Stalker.hurry(p, 11))).at(110, () -> remote(p -> Stalker.hurry(p, 9))).at(188, () -> remote(p -> Stalker.hurry(p, 4.6)));
        film("fg-hands", 190, null, DUSK, p -> {
            haunt(p, FX, FZ - 16, 0);
            Stalker.obsession(p, 1);
        }, () -> {
            hold(now() < 112 ? "w" : "");
            mc.player.setPitch(0);
        }).at(60, () -> remote(p -> Stalker.hurry(p, 9))).at(108, () -> remote(p -> Stalker.hurry(p, 4.5)));
        film("fg-circle", 400, new double[]{7.5, 5.6, 3, 0, 0.4, 1, 6, 4.6, 4, 0, 0.4, 1, 56}, DUSK, p -> {
            haunt(p, FX, FZ - 12, 0);
            Stalker.obsession(p, 1);
        }, () -> {
            int t = now();
            it = null;
            LivingEntity s = null;
            for (net.minecraft.entity.Entity e : mc.world.getEntities()) if (e instanceof Stalker k) {
                s = k;
                if (k.state() == Stalker.CAUGHT) it = k;
            }
            if (it != null) {
                hold();
                look(it.getX(), it.getY() + 0.5, it.getZ());
                track = it;
                trackUp = 0.4;
                return;
            }
            hold("w");
            if (t > 70) mc.player.setYaw(mc.player.getYaw() + 4.6f);
            if (t < 90) {
                track = s == null ? mc.player : s;
                trackUp = 1.2;
            } else track = null;
        }).at(56, () -> remote(p -> Stalker.hurry(p, 9))).at(72, () -> remote(p -> Stalker.hurry(p, 7)));
        film("fg-blind", 300, new double[]{6.4, 2.4, 1, 0, 1.2, 6, 5.4, 2, 2, 0, 1.2, 4, 60}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            Sightless.mute = false;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 3, false, false));
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 8), 180, 30);
            go(p, FX - 2, GROUND, FZ - 4, 0, 0);
        }, () -> {
            int t = now();
            hold(t > 40 && t < 60 ? "wr" : t > 118 && t < 200 ? "dc" : "");
            track = blind;
            trackUp = 1.3;
        });
        film("fg-voice", 260, new double[]{7, 3, 3, 0, 1, 6, 6, 2.6, 4, -1, 1, 6, 60}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            Echoes.test(p, 0xFFFF);
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX + 1, GROUND, FZ + 5), 180, 30);
            blind.wake();
            go(p, FX, GROUND, FZ - 3, 0, 0);
        }, () -> {
            hold("c");
            track = blind;
            trackUp = 1.4;
        }).at(40, () -> remote(p -> say(p, Echoes.Voice.COW, 34)));
        film("fg-hand", 200, new double[]{4.4, 2, -0.6, 0, 1.6, 1.8, 3.8, 2.2, -0.2, 0, 1.7, 2, 56}, 18000, p -> {
            crypt(p);
            glim(p, 13);
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.4), 180, 30);
            blind.wake();
        }, () -> hold("")).at(20, () -> remote(p -> blind.wish(Sightless.Trick.GRAB, p.getPos())));
        film("fg-mercy", 230, new double[]{3.4, 1.7, -0.4, 0, 1, 2, 2.8, 1.5, 0, 0, 0.9, 2.2, 54}, DUSK, p -> {
            Grudge.forget(p);
            Pals.forget(p);
            guy = arrive(p, "minecraft:zombie", 3, 5, FX, FZ + 2.6);
            guy.setAiDisabled(false);
            Grudge.surrender(p);
        }, () -> {
        }).at(70, () -> click(1));
        film("fg-pal", 260, new double[]{5.4, 2.4, -2.4, 0, 1, 2, 4.6, 2, -1.8, 0, 1, 2, 60}, DUSK, p -> {
            Pals.forget(p);
            pal = null;
            for (int i = 0; i < 4; i++) {
                MobEntity m = mob(p, EntityType.HUSK, FX - 4 + 2.6 * i, FZ + 9);
                m.setAiDisabled(false);
                m.setTarget(p);
            }
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 3, false, false));
        }, () -> {
            track = pal != null && pal.isAlive() ? pal : mc.player;
            trackUp = 1;
        }).at(24, () -> remote(p -> pal = Pals.aid(p, new Pals.Pal("minecraft:zombie", 3, 3, 5, 0, 0))));
        film("fg-lure", 230, new double[]{-3.8, 1.9, 2.6, 0, 0.9, 7, -3.4, 1.7, 3, 0, 0.8, 6.6, 54}, 18000, p -> {
            crypt(p);
            for (int[] l : new int[][]{{-9, 0, -4}, {9, 0, 3}, {0, 6, 6}, {-3, 0, 14}, {6, 0, 14}, {-7, 4, 12}}) p.getServerWorld().setBlockState(new BlockPos((int) FX + l[0], GROUND + l[1], (int) FZ + l[2]), Blocks.AIR.getDefaultState(), 2);
            glim(p, 9);
            bulb = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 150, 24);
            guy = mob(p, EntityType.PIG, FX + 2, FZ + 1);
            guy.setAiDisabled(false);
            go(p, FX + 7, GROUND, FZ - 3, 0, 0);
        }, () -> hold("c")).each(p -> {
            if (guy.isAlive() && p.age % 10 == 0 && beatsOf(p) > 24) guy.getNavigation().startMovingTo(FX, GROUND, FZ + 7, 1);
        }, () -> {
            hold("c");
            track = bulb;
            trackUp = 0.8;
        });
        film("fg-bulb", 190, new double[]{-4, 1.8, 3, 0, 0.9, 7, -3.2, 1.6, 4, 0, 0.8, 7, 50}, 18000, p -> {
            crypt(p);
            glim(p, 11);
            bulb = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 150, 24);
        }, () -> {
        }).at(50, () -> remote(this::arrow));
        film("fg-bait", 220, new double[]{6.4, 2.8, 0, -0.6, 0.9, 4, 5.6, 2.4, 0.6, -0.6, 0.9, 4, 58}, DUSK, p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(FalseLight.ITEM, 3));
            for (int i = 0; i < 4; i++) {
                MobEntity m = i % 2 == 0 ? mob(p, EntityType.HUSK, FX - 4.5 + 3 * i, FZ + 15) : mob(p, EntityType.SKELETON, FX - 4.5 + 3 * i, FZ + 15);
                m.setAiDisabled(false);
                m.setTarget(p);
            }
        }, () -> mc.player.setPitch(22)).at(24, () -> click(1));
        film("fg-herd", 330, new double[]{-3.4, 2.4, 1.4, 0, 0.5, 6.4, -2.6, 2, 2.2, 0, 0.6, 6.4, 54}, 1700, p -> {
            herd(p, FX + 1, FZ + 11, 5);
            cow = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 6.5), 100, 0, 24);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 3, false, false));
        }, () -> {
            track = cow;
            trackUp = 0.6;
        }).at(120, () -> remote(p -> cow.damage(p.getDamageSources().playerAttack(p), 4)));
        film("fg-swarm", 340, null, DUSK, p -> {
            moths = null;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 3, false, false));
        }, () -> {
            if (moths == null || !moths.isAlive()) return;
            Vec3d to = moths.getPos().add(0, 0.5, 0).subtract(mc.player.getEyePos());
            mc.player.setYaw(MathHelper.lerpAngleDegrees(0.12f, mc.player.getYaw(), (float) Math.toDegrees(MathHelper.atan2(-to.x, to.z))));
            mc.player.setPitch(MathHelper.lerp(0.12f, mc.player.getPitch(), (float) -Math.toDegrees(MathHelper.atan2(to.y, to.horizontalLength()))));
        }).at(1, () -> remote(p -> moths = Swarm.create(p.getServerWorld(), new Vec3d(FX + 4, GROUND + 4, FZ + 9), 24))).at(180, () -> remote(p -> p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 6), Blocks.CAMPFIRE.getDefaultState())));
        film("fg-snail", 330, new double[]{-3.6, 1.9, 2, 2, 0.8, 5, -3.2, 1.5, 3.2, -1, 0.9, 5, 48}, 1700, p -> {
            hut = HutSnail.create(p.getServerWorld(), new Vec3d(FX + 3, GROUND, FZ + 5), 90);
            go(p, FX - 0.8, GROUND, FZ + 7, 180, 0);
        }, () -> {
            track = hut;
            trackUp = 0.8;
            look(hut.getX(), GROUND + 0.8, hut.getZ());
        }).each(p -> {
            if (p.age % 20 == 0 && beatsOf(p) < 150) hut.getNavigation().startMovingTo(FX - 0.6, GROUND, FZ + 5, 1.4);
            if (beatsOf(p) == 160) hut.getNavigation().stop();
        }, () -> {
            track = hut;
            trackUp = 0.8;
            look(hut.getX(), GROUND + 0.8, hut.getZ());
        }).at(180, () -> click(1));
        step("eyes as they were").ticks(2).client(() -> mc.options.getGamma().setValue(0.5)).check(p -> true);
    }
}
