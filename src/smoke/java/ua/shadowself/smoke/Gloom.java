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
import ua.shadowself.Dread;
import ua.shadowself.Echoes;
import ua.shadowself.Grudge;
import ua.shadowself.Pals;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;
import ua.shadowself.Sightless;
import ua.shadowself.Stalker;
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
        });
        step("on tiptoe").ticks(150).client(() -> {
            mc.player.setYaw(0);
            hold("wc");
        }).each(p -> {
        }, () -> {
            if (mc.player.getZ() > FZ + 8) mc.player.setYaw(180);
            if (mc.player.getZ() < FZ + 1) mc.player.setYaw(0);
        }).check(p -> {
            LOG.info("SMOKE past: stage {}, alert {}, {}", blind.stage(), blind.alert(), p.getHealth());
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
        step("he goes to the voice").ticks(110).server(p -> say(p, Echoes.Voice.COW, 40)).check(p -> {
            LOG.info("SMOKE lured: stage {}, heard {}, at {}", blind.stage(), blind.heard(), blind.getPos());
            return did(p, Path.BLIND_FOOL) && blind.heard() != null && blind.squaredDistanceTo(blind.heard()) < 5 * 5 && blind.stage() == Sightless.FEELS;
        }).photo();
        step("a warden's voice").ticks(60).server(p -> say(p, Echoes.Voice.WARDEN, 40)).check(p -> blind.stage() == Sightless.DEAF).photo();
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
        step("and another one").ticks(900).server(p -> Stalker.obsession(p, 0.2f)).until(p -> Stalker.of(p) != null && !Stalker.of(p).getBlockPos().equals(it.getBlockPos())).check(p -> {
            LOG.info("SMOKE moved: {}", Stalker.info(p));
            return true;
        });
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

    volatile Vec3d was = Vec3d.ZERO;

    void look(double x, double y, double z) {
        Vec3d d = new Vec3d(x, y, z).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(MathHelper.atan2(-d.x, d.z)));
        mc.player.setPitch((float) -Math.toDegrees(MathHelper.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    // ---- Плівки ----

    void gloomFilms() {
        film("fg-corner", 200, new double[]{0.6, 1.7, 3, 2.6, 1.6, 9.6, 0.6, 1.7, 4.4, 2.6, 1.8, 9.6, 52}, 18000, p -> {
            crypt(p);
            go(p, FX - 6, GROUND, FZ + 1, 120, 0);
            Stalker.forget(p);
            Stalker.begin(p);
            it = Stalker.post(p, at(3, 0, 9), Direction.UP, Stalker.LEAN, Direction.WEST);
        }, () -> {
        }).at(110, () -> look(FX + 2.2, GROUND + 2.4, FZ + 9.5));
        film("fg-climb", 260, new double[]{-2, 1.8, 3.2, 1.5, 2.4, 14, -2, 2.6, 5, -1, 4.6, 13, 62}, 18000, p -> {
            crypt(p);
            go(p, FX - 6, GROUND, FZ - 3, 180, 0);
            Stalker.forget(p);
            Stalker.begin(p);
            it = Stalker.post(p, at(1, 0, 14), Direction.UP, Stalker.WALK, Direction.WEST);
        }, () -> {
        }).at(24, () -> remote(p -> Stalker.send(p, at(-1, 6, 9), Direction.DOWN, Stalker.CRAWL, Direction.NORTH, false)));
        film("fg-stairs", 240, new double[]{-3.4, 1.5, 4.4, -9, 1.7, 5.4, -3.2, 2.6, 5.4, -8.8, 3.6, 7, 60}, 18000, p -> {
            crypt(p);
            go(p, FX + 7, GROUND, FZ - 4, 180, 0);
            Stalker.forget(p);
            Stalker.begin(p);
            it = Stalker.post(p, at(-9, 0, -2), Direction.UP, Stalker.WALK, Direction.WEST);
        }, () -> {
        }).at(10, () -> remote(p -> Stalker.send(p, at(-9, 4, 9), Direction.UP, Stalker.SIT, Direction.EAST, false)));
        film("fg-down", 220, new double[]{-3.4, 2.4, 4.4, -9, 2.4, 6.4, -3.2, 1.7, 3, -9, 1.4, 2, 60}, 18000, p -> {
            crypt(p);
            go(p, FX + 7, GROUND, FZ - 4, 180, 0);
            Stalker.forget(p);
            Stalker.begin(p);
            it = Stalker.post(p, at(-9, 4, 9), Direction.UP, Stalker.WALK, Direction.WEST);
        }, () -> {
        }).at(10, () -> remote(p -> Stalker.send(p, at(-9, 0, -3), Direction.UP, Stalker.WALK, Direction.EAST, false)));
        film("fg-run", 130, new double[]{4, 1.2, 3.4, -1, 1.6, 9, 4, 1.6, 2, -2, 3, 10, 66}, 18000, p -> {
            crypt(p);
            go(p, FX + 6, GROUND, FZ - 4, 180, 0);
            Stalker.forget(p);
            Stalker.begin(p);
            it = Stalker.post(p, at(2, 0, 1), Direction.UP, Stalker.CRAWL, Direction.WEST);
        }, () -> {
        }).at(20, () -> remote(p -> Stalker.send(p, at(-7, 6, 9), Direction.DOWN, Stalker.CRAWL, Direction.EAST, true)));
        film("fg-follow", 260, null, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 14, 0, 0);
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        }, () -> {
            int t = now();
            hold(t < 116 || t > 150 && t < 186 ? "w" : "");
            float to = t > 118 && t < 148 || t > 188 ? 180 : 0;
            mc.player.setYaw(MathHelper.lerp(0.3f, mc.player.getYaw(), to));
            mc.player.setPitch(0);
        }).at(60, () -> remote(p -> Stalker.hurry(p, 10))).at(110, () -> remote(p -> Stalker.hurry(p, 9))).at(182, () -> remote(p -> Stalker.hurry(p, 4)));
        film("fg-hands", 130, null, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 10, 0, 0);
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        }, () -> {
            hold(now() < 84 ? "w" : "");
            mc.player.setPitch(0);
        }).at(66, () -> remote(p -> Stalker.hurry(p, 5))).at(82, () -> remote(p -> Stalker.hurry(p, 2)));
        film("fg-circle", 330, new double[]{8, 7, 4, 0, 0.4, 2, 6.4, 5.4, 5, 0, 0.4, 2, 60}, 18000, p -> {
            Stalker.forget(p);
            go(p, FX, GROUND, FZ - 9, 0, 0);
            Stalker.begin(p);
            Stalker.obsession(p, 1);
        }, () -> {
            int t = now();
            if (it != null && it.state() == Stalker.CAUGHT) {
                hold();
                look(it.getX(), it.getY() + 0.5, it.getZ());
                return;
            }
            hold("w");
            if (t > 62) mc.player.setYaw(mc.player.getYaw() + 4.6f);
        }).at(50, () -> remote(p -> Stalker.hurry(p, 5))).at(66, () -> remote(p -> it = Stalker.hurry(p, 3)));
        film("fg-blind", 300, new double[]{7, 2.6, 0, 0, 1.2, 6, 6, 2.2, 1, 0, 1.2, 4, 60}, 18000, p -> {
            crypt(p);
            Sightless.mute = true;
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 30);
            go(p, FX - 2, GROUND, FZ - 3, 0, 0);
        }, () -> hold(now() > 40 && now() < 60 ? "w" : ""));
        film("fg-voice", 260, new double[]{8, 3, 2, 0, 1, 6, 7, 2.6, 3, 0, 1, 6, 62}, 18000, p -> {
            crypt(p);
            Echoes.test(p, 0xFFFF);
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX - 3, GROUND, FZ + 6), 180, 30);
            blind.wake();
            go(p, FX, GROUND, FZ - 3, 0, 0);
        }, () -> hold("c")).at(40, () -> remote(p -> say(p, Echoes.Voice.COW, -40)));
        film("fg-hand", 200, new double[]{4.6, 2.2, -1, 0, 1.6, 1.8, 4, 2.4, -0.6, 0, 1.7, 2, 58}, 18000, p -> {
            crypt(p);
            blind = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2.4), 180, 30);
            blind.wake();
        }, () -> hold("")).at(20, () -> remote(p -> blind.wish(Sightless.Trick.GRAB, p.getPos())));
        film("fg-mercy", 230, new double[]{3.4, 1.7, -0.4, 0, 1, 2, 2.8, 1.5, 0, 0, 0.9, 2.2, 54}, 18000, p -> {
            Grudge.forget(p);
            Pals.forget(p);
            guy = arrive(p, "minecraft:zombie", 3, 5, FX, FZ + 2.6);
            guy.setAiDisabled(false);
            Grudge.surrender(p);
        }, () -> {
        }).at(70, () -> click(1));
        film("fg-pal", 260, new double[]{7, 3.2, -2, 0, 0.8, 2.5, 6, 2.6, -1, 0, 0.8, 2.5, 62}, 18000, p -> {
            Pals.forget(p);
            for (int i = 0; i < 4; i++) {
                MobEntity m = mob(p, EntityType.HUSK, FX - 4 + 2.6 * i, FZ + 7);
                m.setAiDisabled(false);
                m.setTarget(p);
            }
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 900, 3, false, false));
        }, () -> {
        }).at(24, () -> remote(p -> pal = Pals.aid(p, new Pals.Pal("minecraft:zombie", 3, 3, 5, 0, 0))));
    }
}
