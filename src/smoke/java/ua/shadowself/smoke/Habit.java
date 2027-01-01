package ua.shadowself.smoke;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Brew;
import ua.shadowself.Debt;
import ua.shadowself.HideSeek;
import ua.shadowself.Lent;
import ua.shadowself.Mastery;
import ua.shadowself.Morph;
import ua.shadowself.Music;
import ua.shadowself.Net;
import ua.shadowself.Palsy;
import ua.shadowself.Path;
import ua.shadowself.ShadowBolt;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.Wonder;
import ua.shadowself.client.Blind;
import ua.shadowself.client.Cue;
import ua.shadowself.client.Disco;
import ua.shadowself.client.Gains;
import ua.shadowself.client.Knack;
import ua.shadowself.client.Own;
import ua.shadowself.client.PalsyScreen;
import ua.shadowself.client.SetWheel;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.SkillBar;
import ua.shadowself.client.Tomorrow;

/** 3.7.0, звички: майстерність, свій набір, зілля, нові танці, параліч, позика в завтра, хованки й підказки під прицілом. */
public class Habit extends Marvel {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final int DAB = 22;
    private volatile MobEntity foe, next;
    private volatile float had;
    private volatile int count;

    void habit() {
        mastery();
        gains();
        ownSet();
        brews();
        jigs();
        palsy();
        debt();
        hide();
        cues();
        step("nothing is left on").ticks(20).server(p -> {
            clean(p, 80);
            Mastery.wipe(p);
            Debt.forget(p);
            HideSeek.forget(p);
            Palsy.forget(p);
            data(p).flags = 0;
        }).client(() -> {
            Own.forget();
            hold();
            aim = null;
        }).check(p -> !Lent.away(p) && !Debt.owes(p));
    }

    // ---- Майстерність ----

    private void mastery() {
        field("habits", 14);
        scene("a sword and a foe", 45, 2600, p -> {
            Mastery.wipe(p);
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            foe = husk(p, FX, FZ + 2.6);
        });
        step("fourteen swings behind").ticks(10).server(p -> Mastery.set(p, Skill.WHIRL, 14)).clientCheck(() -> Knack.points(Skill.WHIRL) == 14 && Knack.rank(Skill.WHIRL) == 0);
        step("the fifteenth teaches").ticks(30).server(p -> use(p, Skill.WHIRL)).check(p -> {
            LOG.info("SMOKE mastery: {} points, rank {}", Mastery.points(p, Skill.WHIRL), Mastery.rank(p, Skill.WHIRL));
            return Mastery.rank(p, Skill.WHIRL) == 1 && did(p, Path.MASTER);
        }).clientCheck(() -> Knack.left() > 0).photo();
        step("an empty swing teaches nothing").ticks(30).server(p -> {
            foe.discard();
            count = Mastery.points(p, Skill.WHIRL);
            use(p, Skill.WHIRL);
        }).check(p -> Mastery.points(p, Skill.WHIRL) == count);
        step("two foes, one out of reach").ticks(10).server(p -> {
            foe = husk(p, FX, FZ + 3);
            next = husk(p, FX, FZ + 7.4);
            Mastery.set(p, Skill.BLADE_WAVE, 0);
            Mastery.set(p, Skill.WHIRL, 0);
        });
        step("how hard it hits").ticks(24).server(p -> {
            had = foe.getHealth();
            use(p, Skill.WHIRL);
        }).check(p -> {
            count = Math.round(had - foe.getHealth());
            LOG.info("SMOKE whirl unlearned: {}", count);
            return count > 0;
        });
        step("rot leaps to a neighbor").ticks(30).server(p -> {
            act(p, Net.WEAPON + ShadowWeapon.DAGGER.ordinal());
            Mastery.set(p, Skill.ROT, 130);
            had = next.getHealth();
        });
        step("from one to the other").ticks(30).server(p -> use(p, Skill.ROT)).check(p -> {
            LOG.info("SMOKE leap: the far one {} then {}", had, next.getHealth());
            return next.getHealth() < had;
        }).photo();
        step("four perfect ones").ticks(20).server(p -> {
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            Mastery.set(p, Skill.WHIRL, 600);
        }).check(p -> !Mastery.great(p, Skill.WHIRL));
        for (int i = 0; i < 4; i++) step("perfect " + (i + 1)).ticks(16).server(p -> use(p, Skill.WHIRL));
        step("the fifth is great and free").ticks(14).server(p -> {
            LOG.info("SMOKE great next: {}", Mastery.great(p, Skill.WHIRL));
            data(p).energy = 100;
            java.util.Arrays.fill(data(p).readyAt, 0);
            count = Mastery.great(p, Skill.WHIRL) ? 1 : 0;
            act(p, Net.SKILL + Skill.WHIRL.ordinal());
        }).check(p -> count == 1 && data(p).energy >= 100).photo();
        step("every skill survives its gifts").ticks(20).server(p -> {
            for (Skill s : Skill.values()) if (Mastery.gifts(s) != null) Mastery.set(p, s, 260);
        }).check(p -> Mastery.rank(p, Skill.METEOR) == 4);
        step("the book shows it").ticks(24).client(() -> {
            mc.setScreen(new ShadowScreen());
            ((ShadowScreen) mc.currentScreen).open(3);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("after the fiftieth it flows into the skill").ticks(6).client(() -> mc.setScreen(null)).server(p -> {
            data(p).level = 50;
            data(p).lastSkill = Skill.WHIRL;
            Mastery.set(p, Skill.WHIRL, 200);
            ShadowLogic.addXp(p, data(p), 180);
        }).check(p -> {
            LOG.info("SMOKE fed: {}", Mastery.points(p, Skill.WHIRL));
            return Mastery.points(p, Skill.WHIRL) == 203;
        });
    }

    private void gains() {
        scene("an errand is done", 30, 2600, p -> data(p).xp = 0);
        step("it says so").ticks(12).server(p -> {
            ShadowLogic.task(p, "canvas", 0.1f);
            ShadowLogic.task(p, "fish", 0.03f);
        }).clientCheck(() -> Gains.rows() == 2).check(p -> data(p).xp > 20 && data(p).xp < ShadowData.xpNeeded(30) / 5).photo();
        step("the same again pays less").ticks(4).server(p -> {
            data(p).xp = 0;
            ShadowLogic.task(p, "hide", 0.1f);
            count = data(p).xp;
            data(p).xp = 0;
            ShadowLogic.task(p, "hide", 0.1f);
        }).check(p -> data(p).xp > 0 && data(p).xp < count);
    }

    // ---- Свій набір ----

    private void ownSet() {
        scene("bare hands", 45, 2600, p -> foe = husk(p, FX, FZ + 3));
        step("put together").ticks(6).client(() -> {
            Own.put(0, Skill.WHIRL);
            Own.put(1, Skill.SPIKES);
            Own.put(2, Skill.METEOR);
        }).clientCheck(() -> Own.made() && Skill.Set.OWN.skills[0] == Skill.WHIRL);
        step("the eleventh cell").ticks(10).client(() -> SetWheel.test(mc, 10)).clientCheck(() -> SkillBar.current() == Skill.Set.OWN).photo();
        step("the sword comes by itself").ticks(24).server(p -> {
            java.util.Arrays.fill(data(p).readyAt, 0);
            had = foe.getHealth();
        }).client(() -> SkillBar.press(mc, 0)).check(p -> {
            LOG.info("SMOKE own set: weapon {}, foe {} then {}", data(p).weapon, had, foe.getHealth());
            return data(p).weapon == ShadowWeapon.SWORD.ordinal() && foe.getHealth() < had;
        }).clientCheck(() -> SkillBar.current() == Skill.Set.OWN).photo();
        step("and the armor").ticks(24).client(() -> SkillBar.press(mc, 1)).check(p -> data(p).has(ShadowData.ARMOR) && data(p).readyAt[Skill.SPIKES.ordinal()] > p.getWorld().getTime() - 60).photo();
        step("folded").ticks(6).server(p -> data(p).flags = 0).client(Own::forget);
    }

    // ---- Зілля ----

    private void brews() {
        scene("a witch to be", 30, 2600, p -> {
            Morph.teach(p, EntityType.WITCH, EntityType.SKELETON, EntityType.BLAZE, EntityType.GHAST);
            foe = husk(p, FX, FZ + 9);
        });
        step("she is one").ticks(30).server(p -> Morph.become(p, data(p), "minecraft:witch", 1)).client(() -> hold("")).check(p -> Morph.of(p) == EntityType.WITCH && Brew.ready(p)).photo();
        step("a flask in the air").ticks(8).each(p -> aim = foe.getPos().add(0, 1.4, 0), () -> face(0, "", 99)).client(() -> click(0)).check(p -> {
            var all = p.getServerWorld().getEntitiesByClass(ShadowBolt.class, p.getBoundingBox().expand(20), ShadowBolt::isFlask);
            LOG.info("SMOKE flasks: {}", all.size());
            return !all.isEmpty();
        }).photo();
        step("it breaks").ticks(16).check(p -> {
            LOG.info("SMOKE brewed: {}", foe.getStatusEffects());
            return foe.hasStatusEffect(StatusEffects.SLOWNESS) && did(p, Path.BREW);
        }).photo();
        step("what she throws up close").check(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 4, 0, 0);
            return Brew.test(p, foe) != Brew.Potion.SLOW;
        });
        step("she drinks").ticks(40).server(p -> {
            p.setHealth(6);
            had = p.getHealth();
        }).client(() -> hold("c")).at(8, () -> click(0)).check(p -> {
            LOG.info("SMOKE drank: {} then {}", had, p.getHealth());
            return p.getHealth() > had + 4;
        }).photo();
        for (String who : new String[]{"skeleton", "blaze", "ghast"}) {
            step("as a " + who).ticks(80).server(p -> {
                foe.refreshPositionAndAngles(FX, GROUND, FZ + 9, 0, 0);
                foe.setHealth(400);
                data(p).energy = data(p).maxEnergy();
                Morph.become(p, data(p), "minecraft:" + who, 1);
            }).client(() -> hold(""));
            step(who + " shoots").ticks(40).client(() -> click(0)).each(p -> aim = foe.getPos().add(0, 1, 0), () -> face(0, "", 99)).check(p -> {
                LOG.info("SMOKE {}: the foe has {}", who, foe.getHealth());
                return foe.getHealth() < 400;
            }).photo();
        }
        step("herself again").ticks(20).server(p -> Morph.become(p, data(p), "", 0)).client(this::hold).check(p -> Morph.of(p) == null);
    }

    // ---- Танці ----

    private void jigs() {
        scene("no music at all", 20, 2600, p -> Music.forget(p));
        step("a dab out of nowhere").ticks(40).server(p -> Music.jig(p, data(p), DAB)).client(() -> aside(30, 14, 5, 0.4f)).check(p -> data(p).has(ShadowData.DANCE)).clientCheck(() -> {
            LOG.info("SMOKE jig: {}, partner {}", Disco.doing(mc.player), Disco.partner(mc.player.getId()));
            return Disco.doing(mc.player).equals("DAB") && Disco.partner(mc.player.getId()) > 0.8f && Disco.moves() == Music.MOVES;
        }).photo();
        for (int i = DAB + 1; i < Music.MOVES; i++) {
            int move = i;
            step("move " + move).ticks(46).server(p -> Music.jig(p, data(p), move)).check(p -> data(p).has(ShadowData.DANCE)).clientCheck(() -> !Disco.doing(mc.player).isEmpty()).photo();
        }
        step("the digits pick").ticks(12).client(() -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_6)).clientCheck(() -> Disco.doing(mc.player).equals("WORM")).check(p -> did(p, Path.MEME)).photo();
        step("it ends by itself").ticks(150).client(() -> own()).check(p -> !data(p).has(ShadowData.DANCE));
        step("asked by word").ticks(30).server(p -> ua.shadowself.Words.hear(p, "тінь макарена")).check(p -> data(p).has(ShadowData.DANCE)).photo();
        step("enough").ticks(10).client(() -> hold("w")).check(p -> !data(p).has(ShadowData.DANCE));
    }

    // ---- Сонний параліч ----

    private static final BlockPos COT = new BlockPos((int) FX, GROUND, 6);

    private void room(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (BlockPos b : BlockPos.iterate(COT.add(-4, 0, -7), COT.add(4, 4, 3))) {
            boolean wall = b.getX() == COT.getX() - 4 || b.getX() == COT.getX() + 4 || b.getZ() == COT.getZ() - 7 || b.getZ() == COT.getZ() + 3 || b.getY() == GROUND + 4;
            w.setBlockState(b, wall ? Blocks.SPRUCE_PLANKS.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
        for (int y = 1; y < 3; y++) w.setBlockState(COT.add(-1, y, -7), Blocks.GLASS.getDefaultState(), 2);
        w.setBlockState(COT, Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.SOUTH).with(BedBlock.PART, BedPart.FOOT), 2);
        w.setBlockState(COT.south(), Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.SOUTH).with(BedBlock.PART, BedPart.HEAD), 2);
        w.setBlockState(COT.add(2, 0, 1), Blocks.LANTERN.getDefaultState(), 2);
        go(p, COT.getX() + 1.5, GROUND, COT.getZ() + 0.5, 90, 10);
    }

    private Step toBed(String name) {
        return scene(name, 20, 15000, this::room);
    }

    private void palsy() {
        toBed("a bed and a lantern");
        step("awake inside").ticks(12).server(p -> {
            LOG.info("SMOKE to bed: {}", p.trySleep(COT.south()));
            Palsy.begin(p);
        }).check(p -> {
            LOG.info("SMOKE palsy: {}", Palsy.state(p));
            return Palsy.who(p) != null;
        }).clientCheck(() -> PalsyScreen.stage() == 1 && mc.currentScreen instanceof PalsyScreen).photo();
        for (int i = 1; i <= 3; i++) step("she is closer " + i).ticks(26).check(p -> p.isSleeping() && Palsy.who(p) != null).photo();
        step("on the chest").ticks(44).check(p -> Palsy.who(p) != null && Palsy.who(p).stage() == 2).photo();
        step("two of you").ticks(80).until(p -> Palsy.state(p).equals("inside")).check(p -> {
            LOG.info("SMOKE palsy ends: {}", Palsy.state(p));
            return Palsy.state(p).equals("inside") && did(p, Path.PALSY) && p.hasStatusEffect(StatusEffects.STRENGTH);
        });
        step("the room again").ticks(10).clientCheck(() -> PalsyScreen.stage() == 0);
        step("up").ticks(30).server(p -> {
            p.wakeUp(true, true);
            Palsy.forget(p);
        }).check(p -> !p.isSleeping()).clientCheck(() -> !(mc.currentScreen instanceof PalsyScreen));
        toBed("the bed again");
        step("wriggling").ticks(160).server(p -> {
            p.trySleep(COT.south());
            Palsy.begin(p);
        }).each(p -> {
            if (p.age % 4 == 0) act(p, Net.WRIGGLE);
        }, () -> {
        }).until(p -> Palsy.state(p).contains("free")).check(p -> {
            LOG.info("SMOKE wriggled: {}", Palsy.state(p));
            return Palsy.state(p).contains("free");
        }).photo();
        step("she leaves").ticks(70).until(p -> Palsy.state(p).equals("none")).check(p -> Palsy.state(p).equals("none"));
        step("morning").ticks(10).server(p -> {
            if (p.isSleeping()) p.wakeUp(true, true);
            Palsy.forget(p);
        }).check(p -> !p.isSleeping());
    }

    // ---- Позика в завтра ----

    private void debt() {
        scene("nothing borrowed yet", 25, 2600, p -> {
            Debt.forget(p);
            foe = husk(p, FX, FZ + 2.4);
        });
        step("asks first").ticks(12).client(() -> hold("c")).at(8, () -> remote(p -> act(p, Net.SKILL + Skill.STEP.ordinal()))).check(p -> !Debt.owes(p));
        step("two shadows").ticks(40).server(p -> act(p, Net.SKILL + Skill.STEP.ordinal())).client(this::hold).at(10, () -> aside(60, 24, 5.5f, 0.6f)).check(p -> {
            LOG.info("SMOKE debt: {}", Debt.state(p));
            return Debt.strong(p);
        }).clientCheck(() -> Tomorrow.state(mc.player.getId()) == 1).photo();
        step("each blow lands twice").ticks(16).server(p -> {
            had = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 20);
            count = Math.round(had - foe.getHealth());
        }).check(p -> {
            LOG.info("SMOKE doubled: {} at once, {} in all", count, had - foe.getHealth());
            return had - foe.getHealth() > count * 1.8f;
        }).photo();
        step("it runs out").ticks(10).client(this::own).server(Debt::hurry).check(p -> !Debt.strong(p) && Debt.owes(p));
        step("the next morning").ticks(40).server(p -> p.getServerWorld().setTimeOfDay((p.getServerWorld().getTimeOfDay() / 24000 + 1) * 24000 + 500)).check(p -> {
            LOG.info("SMOKE morning after: {}", Debt.state(p));
            return Debt.pays(p) && data(p).has(ShadowData.LENT);
        }).clientCheck(() -> Tomorrow.state(mc.player.getId()) == 2).photo();
        step("no shape without a shadow").ticks(8).server(p -> act(p, Net.FORM)).check(p -> !data(p).has(ShadowData.FORM));
        step("noon").ticks(30).server(p -> p.getServerWorld().setTimeOfDay(p.getServerWorld().getTimeOfDay() / 24000 * 24000 + 6010)).check(p -> !Debt.owes(p) && !data(p).has(ShadowData.LENT) && did(p, Path.DEBT)).photo();
    }

    // ---- Хованки ----

    private void hide() {
        scene("three children", 20, 3000, p -> {
            ServerWorld w = p.getServerWorld();
            HideSeek.forget(p);
            for (int[] h : new int[][]{{-14, 8}, {12, 12}, {-10, -14}, {15, -9}}) for (BlockPos b : BlockPos.iterate((int) FX + h[0] - 2, GROUND, h[1] - 2, (int) FX + h[0] + 2, GROUND + 3, h[1] + 2)) w.setBlockState(b, Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
            for (int i = 0; i < 3; i++) villager(p, FX - 2 + 2 * i, FZ + 3, VillagerProfession.NONE, true);
        });
        step("eyes shut").ticks(60).server(p -> {
            VillagerEntity v = p.getServerWorld().getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(10), VillagerEntity::isBaby).get(0);
            LOG.info("SMOKE hide and seek begins: {}", HideSeek.begin(p, v));
        }).check(p -> HideSeek.hides(p) && data(p).has(ShadowData.LENT)).clientCheck(() -> Blind.stage() == 1).photo();
        step("everyone hid").ticks(70).check(p -> {
            LOG.info("SMOKE hidden: {}", HideSeek.state(p));
            return HideSeek.who(p) != null;
        }).clientCheck(() -> Blind.stage() == 2).photo();
        step("the unfair tree shadow").ticks(24).server(p -> {
            Vec3d at = HideSeek.who(p).getPos();
            go(p, at.x + 1.5, GROUND, at.z - 5, 0, 30);
            aim = at;
        }).each(p -> {
        }, () -> face(0, "", 99)).photo();
        step("one by one").ticks(700).each(p -> {
            VillagerEntity v = HideSeek.next(p);
            Wonder she = HideSeek.who(p);
            Vec3d at = v != null ? v.getPos().add(0, 0.6, 0) : she == null ? null : she.getPos().add(Vec3d.fromPolar(0, she.getYaw()).multiply(1.1));
            if (at == null) return;
            aim = at;
            if (p.age % 12 == 0 && (p.getPos().distanceTo(at) > 3.4 || p.age % 84 == 0)) {
                int from = p.getRandom().nextInt(16); // застряг за рогом: глянь з іншого боку
                for (int j = 0; j < 16; j++) {
                    int i = (from + j) % 16; // звідки його справді видно: не крізь хату
                    Vec3d to = new Vec3d(at.x + 2.4 * Math.cos(i * 0.393), GROUND, at.z + 2.4 * Math.sin(i * 0.393)), eye = to.add(0, 1.6, 0);
                    if (!p.getServerWorld().isSpaceEmpty(p, p.getDimensions(net.minecraft.entity.EntityPose.STANDING).getBoxAt(to.add(0, 0.13, 0)))) continue; // сніг чи листя під ногами не заважають
                    if (p.getServerWorld().raycast(new net.minecraft.world.RaycastContext(eye, at.add(0, 0.3, 0), net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, p)).getType() != net.minecraft.util.hit.HitResult.Type.MISS) continue;
                    go(p, to.x, GROUND, to.z, p.getYaw(), p.getPitch());
                    break;
                }
            }
        }, () -> face(0, "", 99)).until(p -> HideSeek.state(p).contains("ends")).check(p -> {
            LOG.info("SMOKE sought: {}", HideSeek.state(p));
            return did(p, Path.HIDE);
        }).photo();
        step("the game is over").ticks(80).client(() -> hold("")).check(p -> HideSeek.state(p).equals("none") && !data(p).has(ShadowData.LENT));
    }

    // ---- Підказки під прицілом ----

    private void cues() {
        scene("a painting on the wall", 20, 2600, p -> {
            ServerWorld w = p.getServerWorld();
            for (BlockPos b : BlockPos.iterate((int) FX - 2, GROUND, 4, (int) FX + 2, GROUND + 3, 4)) w.setBlockState(b, Blocks.STONE_BRICKS.getDefaultState(), 2);
            PaintingEntity.placePainting(w, new BlockPos((int) FX, GROUND + 1, 3), Direction.NORTH).ifPresent(w::spawnEntity);
            Path.CANVAS.mark(data(p), false);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Net.Steps(data(p).path, data(p).path2, data(p).path3, data(p).path4));
            aim = new Vec3d(FX, GROUND + 1.5, 4);
        });
        step("what one can do with it").ticks(30).each(p -> {
        }, () -> face(0, "", 99)).clientCheck(() -> {
            LOG.info("SMOKE cue: {}", Cue.text());
            return true;
        }).photo();
    }

    // ---- Плівки ----

    void habitFilms() {
        film("fd-master", 230, new double[]{3.6, 3, -3.8, 0, 0.8, 1.6, 2.4, 2.6, -3.8, 0, 0.8, 1.8, 64}, 2600, p -> {
            for (int i = 0; i < 4; i++) husk(p, FX - 3 + 2 * i, FZ + 2.6 + i % 2);
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            Mastery.set(p, Skill.WHIRL, 14);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            if (t == 30) use(p, Skill.WHIRL);
            if (t == 80) {
                Mastery.set(p, Skill.WHIRL, 130);
                use(p, Skill.WHIRL);
            }
            if (t == 120) Mastery.set(p, Skill.WHIRL, 600);
            if (t > 125 && t % 22 == 0) use(p, Skill.WHIRL);
        }, () -> {
        });
        film("fd-brew", 200, new double[]{7, 2.3, 1.4, 0, 0.9, 3.2, 6.2, 2, 2.4, 0, 0.9, 3.4, 58}, 11000, p -> {
            Morph.teach(p, EntityType.WITCH);
            Morph.become(p, data(p), "minecraft:witch", 1);
            for (int i = 0; i < 3; i++) husk(p, FX - 1.8 + 1.8 * i, FZ + 6 + i % 2);
            aim = new Vec3d(FX, GROUND + 1.2, FZ + 6);
        }, () -> {
            if (now() < 156) face(0, "", 0);
        }).at(20, () -> click(0)).at(66, () -> click(0)).at(112, () -> click(0)).at(158, () -> hold("c")).at(162, () -> click(0));
        film("fd-jigs", 430, new double[]{2, 1.7, 5.6, 0.9, 0.85, 0, 0.2, 1.6, 5.6, 0.9, 0.85, 0, 52}, 11000, p -> {
            Morph.become(p, data(p), "", 0);
            Music.jig(p, data(p), DAB);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p), n = t / 47;
            int[] all = {22, 23, 24, 26, 28, 30, 32, 29, 34};
            if (t % 47 == 1 && n < all.length) Music.jig(p, data(p), all[n]);
        }, () -> {
        });
        film("fd-pall", 170, new double[]{3.4, 2.2, 8, 2, 1, 0, 1, 1.8, 7.2, 2, 1, 0, 54}, 11900, p -> Music.jig(p, data(p), 35), () -> {
        }).each(p -> {
            if (beatsOf(p) == 95) Music.jig(p, data(p), 35);
        }, () -> {
        });
        film("fd-palsy", 260, null, 15000, p -> {
            room(p);
        }, () -> {
        }).each(p -> {
            if (beatsOf(p) == 3) LOG.info("SMOKE to bed for the film: {}", p.trySleep(COT.south()));
            if (beatsOf(p) == 12) Palsy.begin(p);
        }, () -> {
        });
        step("awake").ticks(10).server(p -> {
            if (p.isSleeping()) p.wakeUp(true, true);
            Palsy.forget(p);
            p.clearStatusEffects();
            bare(p, 18);
        });
        film("fd-debt", 240, new double[]{4, 3, -3.6, 0, 0.7, 1.6, 2.8, 2.6, -3.8, 0, 0.7, 1.8, 64}, 2200, p -> {
            Debt.forget(p);
            for (int i = 0; i < 4; i++) husk(p, FX - 3 + 2 * i, FZ + 3 + i % 2);
            act(p, Net.WEAPON + ShadowWeapon.SCYTHE.ordinal());
        }, () -> {
        }).at(20, () -> hold("c")).at(26, () -> remote(p -> act(p, Net.SKILL + Skill.STEP.ordinal()))).at(40, () -> remote(p -> act(p, Net.SKILL + Skill.STEP.ordinal()))).at(46, this::hold).at(80, () -> click(0)).at(96, () -> click(0)).at(112, () -> click(0)).at(150, () -> remote(p -> use(p, Skill.REAP))).at(200, () -> remote(p -> use(p, Skill.HARVEST)));
        step("the debt is forgiven").ticks(5).server(Debt::forget);
        film("fd-hide", 330, null, 3000, p -> {
            HideSeek.forget(p);
            for (int[] h : new int[][]{{-9, 9}, {10, 11}}) for (BlockPos b : BlockPos.iterate((int) FX + h[0] - 2, GROUND, h[1] - 2, (int) FX + h[0] + 2, GROUND + 3, h[1] + 2)) p.getServerWorld().setBlockState(b, Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
            VillagerEntity first = villager(p, FX, FZ + 3, VillagerProfession.NONE, true);
            villager(p, FX - 1.5, FZ + 3.4, VillagerProfession.NONE, true);
            villager(p, FX + 1.5, FZ + 3.4, VillagerProfession.NONE, true);
            HideSeek.begin(p, first);
        }, () -> face(0, "", 99)).each(p -> {
            int t = beatsOf(p);
            VillagerEntity v = HideSeek.next(p);
            Wonder she = HideSeek.who(p);
            if (t > 110) aim = t < 230 && v != null ? v.getPos().add(0, 0.6, 0) : she == null ? aim : she.getPos().add(Vec3d.fromPolar(0, she.getYaw()).multiply(1.2));
        }, () -> face(0.12, Blind.stage() == 2 ? "w" : "", 3));
        film("fd-own", 200, null, 2600, p -> {
            for (int i = 0; i < 4; i++) husk(p, FX - 3 + 2 * i, FZ + 4 + i % 2);
        }, () -> {
            Own.put(0, Skill.BLADE_WAVE);
            Own.put(1, Skill.SPIKES);
            Own.put(2, Skill.METEOR);
            Own.put(3, Skill.REAP);
            Own.put(4, Skill.FAN);
            SetWheel.test(mc, 10);
        }).at(30, () -> SkillBar.press(mc, 0)).at(80, () -> SkillBar.press(mc, 1)).at(125, () -> SkillBar.press(mc, 3)).at(165, () -> SkillBar.press(mc, 4));
        step("folded away").ticks(5).client(Own::forget).server(p -> data(p).flags = 0).check(p -> true);
    }

    /** Чи річ у нього: щоб не залежати від місця. */
    static boolean has(ServerPlayerEntity p, net.minecraft.item.Item i) {
        return p.getInventory().contains(new ItemStack(i)) || !p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(6), (Entity e) -> e instanceof net.minecraft.entity.ItemEntity x && x.getStack().isOf(i)).isEmpty();
    }
}
