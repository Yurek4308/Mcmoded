package ua.shadowself.smoke;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.ChessTable;
import ua.shadowself.Dreams;
import ua.shadowself.Echoes;
import ua.shadowself.Fright;
import ua.shadowself.Gossip;
import ua.shadowself.Gulp;
import ua.shadowself.Lent;
import ua.shadowself.Lore;
import ua.shadowself.Net;
import ua.shadowself.NightTrain;
import ua.shadowself.Orchard;
import ua.shadowself.Path;
import ua.shadowself.Puppet;
import ua.shadowself.Relief;
import ua.shadowself.Seam;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowNail;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.Sky;
import ua.shadowself.Slant;
import ua.shadowself.StarJar;
import ua.shadowself.Stars;
import ua.shadowself.Still;
import ua.shadowself.Stranger;
import ua.shadowself.UnderBed;
import ua.shadowself.Wonder;
import ua.shadowself.client.ChessHand;
import ua.shadowself.client.Cords;
import ua.shadowself.client.Halt;
import ua.shadowself.client.Maw;
import ua.shadowself.client.Rise;
import ua.shadowself.client.SetWheel;
import ua.shadowself.client.SkillBar;
import ua.shadowself.client.Skies;
import ua.shadowself.client.Terrain;

import java.util.List;

/** 3.7.0: цвях, зшиті тіні, жива мапа, голоси, позичена тінь, шахи, світло, плоди й усі дива. */
public class Marvel extends Gala {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile MobEntity one, two;
    private volatile VillagerEntity man, other;
    private volatile Vec3d mark, was;
    private volatile Entity thing;
    private volatile float had;
    private volatile int count;

    static boolean did(ServerPlayerEntity p, Path s) {
        return s.in(data(p));
    }

    void marvel() {
        growth();
        keys();
        shadows();
        relief();
        voices();
        loan();
        chess();
        light();
        orchard();
        span();
        puppet();
        weather();
        still();
        villagers();
        window();
        nights();
        leaves();
    }

    // ---- Спільне ----

    static void use(ServerPlayerEntity p, Skill s) {
        java.util.Arrays.fill(data(p).readyAt, 0);
        data(p).energy = data(p).maxEnergy();
        act(p, Net.SKILL + s.ordinal());
    }

    HuskEntity husk(ServerPlayerEntity p, double x, double z) {
        HuskEntity h = mob(p, EntityType.HUSK, x, z);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        h.setHealth(400);
        return h;
    }

    static VillagerEntity villager(ServerPlayerEntity p, double x, double z, VillagerProfession job, boolean small) {
        ServerWorld w = p.getServerWorld();
        VillagerEntity v = EntityType.VILLAGER.create(w);
        v.setVillagerData(v.getVillagerData().withProfession(job).withLevel(2));
        v.setBaby(small);
        v.refreshPositionAndAngles(x, GROUND, z, 180, 0);
        v.setPersistent();
        w.spawnEntity(v);
        return v;
    }

    static void clean(ServerPlayerEntity p, double r) {
        for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(r), e -> e instanceof LivingEntity && !(e instanceof net.minecraft.entity.player.PlayerEntity) || e instanceof net.minecraft.entity.projectile.PersistentProjectileEntity || e instanceof ItemEntity || e instanceof Wonder || e instanceof ShadowNail || e instanceof ChessTable)) e.discard();
    }

    static void bare(ServerPlayerEntity p, int r) {
        for (BlockPos b : BlockPos.iterate((int) FX - r, GROUND, (int) FZ - r, (int) FX + r, GROUND + 14, (int) FZ + r)) if (!p.getServerWorld().getBlockState(b).isAir()) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
    }

    /** Чисте поле, потрібна година й рівень. */
    Step scene(String name, int level, long time, java.util.function.Consumer<ServerPlayerEntity> more) {
        return step(name).ticks(30).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            if (p.hasVehicle()) p.stopRiding();
            clean(p, 80);
            go(p, FX, GROUND, FZ, 0, 4);
            bare(p, 22);
            p.getInventory().clear();
            p.clearStatusEffects();
            p.setHealth(20);
            ShadowData d = data(p);
            d.level = level;
            d.tamed = level > 25;
            d.weapon = -1;
            d.flags = 0;
            d.energy = d.maxEnergy();
            p.getServerWorld().setTimeOfDay(time);
            p.getServerWorld().setWeather(90000, 0, false, false);
            d.riftDay = time / 24000; // нічний розлом не вломиться посеред перевірки
            if (d.rift != null) d.rift.discard();
            more.accept(p);
        }).client(() -> {
            own();
            hold();
            aim = null;
        });
    }

    static boolean holds(ServerPlayerEntity p, net.minecraft.item.Item i) {
        for (int k = 0; k < p.getInventory().size(); k++) if (p.getInventory().getStack(k).isOf(i)) return true;
        return !p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(6), e -> e.getStack().isOf(i)).isEmpty();
    }

    // ---- Рівні й набір «Дива» ----

    private void growth() {
        field("marvels", 9);
        step("one step from the tenth").ticks(30).server(p -> {
            ShadowData d = data(p);
            d.level = 9;
            d.xp = ShadowData.xpNeeded(9) - 1;
            ShadowLogic.addXp(p, d, 1);
        }).client(this::own).clientCheck(() -> Rise.things() >= 5 && Rise.left() > 0).check(p -> data(p).level == 10 && data(p).has(ShadowData.TRICKS)).photo();
        step("a discovery is a share of the level").check(p -> Path.DANCE.worth(1) < 12 && Path.ALL_SONGS.worth(1) <= 24 && Path.ALL_SONGS.worth(45) > 200);
        step("the wheel has ten").ticks(14).client(() -> SkillBar.test = true).clientCheck(() -> SetWheel.shown() > 0.9f).photo();
        step("the tenth one").ticks(8).client(() -> SetWheel.test(mc, 9)).clientCheck(() -> SkillBar.current() == Skill.Set.TRICKS).photo();
        step("wheel closed").ticks(8).client(() -> SkillBar.test = false).check(p -> true);
        step("the forties are not empty").ticks(40).server(p -> {
            ShadowData d = data(p);
            d.level = 40;
            d.tamed = true;
        }).at(30, () -> remote(p -> {
            data(p).xp = ShadowData.xpNeeded(40) - 1;
            ShadowLogic.addXp(p, data(p), 1);
        })).clientCheck(() -> {
            LOG.info("SMOKE rise at 41: {} things", Rise.things());
            return Rise.things() == 1;
        }).check(p -> data(p).level == 41).photo();
    }

    /** Поруч мод, що сидить на тій самій клавіші: своя відсувається, чужа лишається. */
    private void keys() {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("livingseasons")) return;
        step("keys step aside").ticks(6).client(() -> {
            ua.shadowself.client.Apart.off = false;
            ua.shadowself.client.Apart.settle(mc);
        }).clientCheck(() -> {
            java.util.Map<String, String> at = new java.util.HashMap<>();
            for (var k : mc.options.allKeys) if (k.getTranslationKey().contains("shadowself.") || k.getTranslationKey().contains("livingseasons.")) at.put(k.getTranslationKey(), k.getBoundKeyTranslationKey());
            LOG.info("SMOKE keys: {}", at);
            return !at.get("key.shadowself.mask").equals("key.keyboard.g") && !at.get("key.shadowself.armor").equals("key.keyboard.j") && at.get("key.livingseasons.guide").equals("key.keyboard.g");
        });
        step("and back").ticks(110).client(() -> {
            for (var k : mc.options.allKeys) if (k.getCategory().equals("key.categories.shadowself")) k.setBoundKey(k.getDefaultKey());
            net.minecraft.client.option.KeyBinding.updateKeysByCode();
            ua.shadowself.client.Apart.off = true;
        }).photo();
    }

    // ---- Цвях і нитка ----

    private void shadows() {
        scene("a foe with a shadow", 30, 10400, p -> {
            one = husk(p, FX, FZ + 7);
            act(p, Net.WEAPON + ShadowWeapon.DAGGER.ordinal());
        });
        step("look at the shadow").ticks(24).each(p -> {
            float[] way = Slant.of(p.getServerWorld(), one.getPos(), 1);
            if (way != null) mark = aim = one.getPos().add(way[0] * one.getHeight() * 0.55, 0, way[1] * one.getHeight() * 0.55);
        }, () -> face(0, "", 0)).check(p -> mark != null).photo();
        step("nailed").ticks(30).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE nail: {} at {}, foe {}", ShadowNail.on(one), mark, one.getPos());
            return ShadowNail.on(one) != null && did(p, Path.NAIL);
        }).photo();
        step("it cannot leave").ticks(120).server(p -> {
            was = one.getPos();
            one.setAiDisabled(false);
            go(p, FX, GROUND, FZ - 12, 0, 4);
        }).check(p -> {
            LOG.info("SMOKE nailed foe went {} blocks", one.getPos().distanceTo(was));
            return one.getPos().distanceTo(was) < 5;
        }).photo();
        scene("two foes", 30, 2600, p -> {
            one = husk(p, FX - 1.6, FZ + 5);
            two = husk(p, FX + 1.6, FZ + 5);
        });
        step("the first stitch").ticks(20).client(() -> hold("c")).each(p -> aim = one.getPos(), () -> face(1, "c", -1)).check(p -> p.isSneaking());
        step("sewn to one").ticks(14).server(p -> use(p, Skill.BIND)).check(p -> Seam.knots(p) == 1).photo();
        step("the second stitch").ticks(16).each(p -> aim = two.getPos(), () -> face(1, "c", -1));
        step("sewn together").ticks(24).server(p -> use(p, Skill.BIND)).check(p -> Seam.knots(p) == 2).photo();
        step("what hurts one").ticks(12).client(this::hold).server(p -> {
            had = two.getHealth();
            one.damage(p.getDamageSources().playerAttack(p), 20);
        }).check(p -> {
            LOG.info("SMOKE seam: {} then {}", had, two.getHealth());
            return two.getHealth() < had - 5 && did(p, Path.SEAM);
        }).photo();
    }

    // ---- Мапа, голоси, позичена тінь ----

    private void relief() {
        scene("some hills", 30, 2600, p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < 5; i++) for (int k = 0; k <= i; k++) for (BlockPos b : BlockPos.iterate((int) FX + 6 + k, GROUND, 4 + k, (int) FX + 14 - k, GROUND + k, 12 - k)) w.setBlockState(b, Blocks.STONE.getDefaultState(), 2);
            husk(p, FX - 6, FZ + 8);
        });
        step("a scout beyond the living world").ticks(420).server(p -> {
            ua.shadowself.ShadowEntity e = ua.shadowself.ShadowEntity.release(p, data(p), ua.shadowself.ShadowEntity.Mode.SCOUT, p.getPos());
            Vec3d at = p.getPos().add(0, 6, 0);
            for (int i = 0; i < 40 && p.getServerWorld().shouldTickEntity(BlockPos.ofFloored(at)); i++) at = at.add(8, 0, 0);
            e.setPosition(at);
            LOG.info("SMOKE beyond: at {}, me {}, removed {}, shadows {}", at, p.getPos(), e.isRemoved(), data(p).shadows.size());
            had = data(p).shadows.size();
        }).until(p -> data(p).shadows.isEmpty() && p.age % 20 == 0).check(p -> {
            LOG.info("SMOKE came home: {} of {}", data(p).shadows.size(), had);
            return had > 0 && data(p).shadows.isEmpty();
        });
        step("crouched").ticks(10).client(() -> hold("c")).check(p -> p.isSneaking());
        step("the map spreads").ticks(50).server(p -> use(p, Skill.SCOUT)).client(() -> hold("")).check(p -> Relief.of(p) != null && did(p, Path.RELIEF)).clientCheck(() -> Terrain.cells > 60).photo();
        step("a look at the map").ticks(20).client(() -> mc.player.setPitch(42)).clientCheck(() -> Terrain.dots > 0).photo();
        step("a step into it").ticks(24).server(p -> {
            was = p.getPos();
            use(p, Skill.STEP);
        }).check(p -> {
            LOG.info("SMOKE step into the map: {} blocks", p.getPos().distanceTo(was));
            return p.getPos().distanceTo(was) > 3;
        }).photo();
    }

    private void voices() {
        scene("someone to scare", 20, 2600, p -> {
            Echoes.test(p, (1 << Echoes.Voice.values().length) - 1);
            man = villager(p, FX, FZ + 4, VillagerProfession.FARMER, false);
        });
        step("a hiss").ticks(60).server(p -> was = man.getPos()).client(() -> ClientPlayNetworking.send(new Net.Speak(Echoes.Voice.CREEPER.ordinal()))).check(p -> {
            LOG.info("SMOKE hissed: the farmer ran {} blocks", man.getPos().distanceTo(was));
            return man.getPos().distanceTo(was) > 2;
        }).photo();
    }

    private void loan() {
        scene("an evening", 20, 13000, p -> {
            ServerWorld w = p.getServerWorld();
            for (BlockPos b : BlockPos.iterate((int) FX - 4, GROUND - 1, 6, (int) FX + 4, GROUND - 1, 12)) {
                w.setBlockState(b, Blocks.FARMLAND.getDefaultState(), 2);
                w.setBlockState(b.up(), Blocks.WHEAT.getDefaultState().with(net.minecraft.block.CropBlock.AGE, 7), 2);
            }
            w.setBlockState(new BlockPos((int) FX, GROUND, 4), Blocks.COMPOSTER.getDefaultState());
            man = villager(p, FX + 0.5, FZ + 2.6, VillagerProfession.FARMER, false);
            man.setAiDisabled(true);
        });
        step("crouch and give").ticks(12).each(p -> aim = man.getPos(), () -> face(1, "c", -1)).check(p -> p.isSneaking());
        step("lent").ticks(50).server(p -> use(p, Skill.GUARD)).client(this::hold).check(p -> Lent.away(p) && data(p).has(ShadowData.LENT)).photo();
        step("no skills tonight").ticks(10).server(p -> act(p, Net.FORM)).check(p -> !data(p).has(ShadowData.FORM));
        step("the night shift").ticks(300).check(p -> Lent.shade(man.getUuid()) != null).photo();
        step("dawn").ticks(60).server(p -> {
            count = p.getInventory().count(Items.EMERALD);
            p.getServerWorld().setTimeOfDay(23900);
            Lent.dawn(p);
        }).until(p -> !Lent.away(p)).check(p -> !Lent.away(p) && did(p, Path.LENT)).photo();
    }

    // ---- Шахи ----

    private ChessTable table(ServerPlayerEntity p) {
        List<ChessTable> all = p.getServerWorld().getEntitiesByClass(ChessTable.class, p.getBoundingBox().expand(12), e -> true);
        return all.isEmpty() ? null : all.get(0);
    }

    private void chess() {
        scene("a board at home", 30, 2600, p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ChessTable.ITEM)));
        step("on the ground").ticks(12).client(() -> mc.player.setPitch(34));
        step("the table stands").ticks(40).client(() -> click(1)).check(p -> table(p) != null).photo();
        step("sit down").ticks(40).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE chess: {}", ChessTable.army(p));
            return !ChessTable.army(p).isEmpty();
        }).photo();
        step("a pawn").ticks(16).client(() -> {
            for (Entity e : mc.world.getEntities()) if (e instanceof ChessTable t) ChessHand.test(mc, t, 12);
        }).photo();
        step("two squares").ticks(90).client(() -> {
            for (Entity e : mc.world.getEntities()) if (e instanceof ChessTable t) ChessHand.test(mc, t, 28);
        }).check(p -> {
            LOG.info("SMOKE chess after a move: {}", ChessTable.army(p));
            return true;
        }).photo();
    }

    // ---- Світло й плоди ----

    private void light() {
        scene("a lit yard", 30, 17000, p -> {
            for (int i = 0; i < 8; i++) p.getServerWorld().setBlockState(BlockPos.ofFloored(FX + 4 * Math.cos(i * 0.785), GROUND, FZ + 4 * Math.sin(i * 0.785)), (i % 2 == 0 ? Blocks.TORCH : Blocks.LANTERN).getDefaultState());
            one = husk(p, FX + 1, FZ + 5);
        }).photo();
        step("a hungry shadow").ticks(8).client(() -> hold("c")).check(p -> p.isSneaking());
        step("eating").ticks(80).server(p -> use(p, Skill.ABSORB)).client(this::hold).check(p -> {
            LOG.info("SMOKE eaten: {}", Gulp.count(p));
            return Gulp.count(p) >= 7;
        }).clientCheck(() -> Maw.lights(mc.player.getId()) >= 7).photo();
        step("crouch again").ticks(8).client(() -> hold("c"));
        step("the flare").ticks(5).server(p -> {
            had = one.getHealth();
            use(p, Skill.ABSORB);
        }).photo();
        step("everything is back").ticks(60).client(this::hold).check(p -> {
            int n = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 5, GROUND, -5, (int) FX + 5, GROUND, 6)) if (p.getServerWorld().getBlockState(b).getLuminance() > 10) n++;
            LOG.info("SMOKE lights back: {}, foe {} of {}", n, one.getHealth(), had);
            return n >= 7 && one.getHealth() < had && Gulp.count(p) == 0;
        }).photo();
    }

    private void orchard() {
        scene("an oak", 10, 4000, p -> {
            Orchard.forget(p);
            tree(p.getServerWorld(), (int) FX - 4, 4);
            for (BlockPos b : BlockPos.iterate((int) FX - 7, GROUND, 1, (int) FX - 1, GROUND + 8, 7)) if (p.getServerWorld().getBlockState(b).isOf(Blocks.OAK_LEAVES)) p.getServerWorld().setBlockState(b, Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.DISTANCE, 2), 2); // саме виросло, не посаджене
        });
        step("into its shadow").ticks(20).server(p -> {
            float[] way = Slant.of(p.getServerWorld(), new Vec3d(FX - 3.5, GROUND, 4.5), 1);
            Vec3d at = new Vec3d(FX - 3.5 + way[0] * 4.4, GROUND, 4.5 + way[1] * 4.4);
            go(p, at.x, GROUND, at.z, 0, 70);
        }).client(() -> hold("c")).check(p -> Orchard.above(p.getServerWorld(), p.getPos()) != null).photo();
        for (int i = 0; i < 3; i++) step("shake " + i).ticks(40).client(() -> click(1)).photo();
        step("fruit").ticks(20).client(this::hold).check(p -> did(p, Path.FRUIT));
    }

    // ---- Міст, лялька, погода, мить ----

    private void span() {
        scene("a tower", 30, 11250, p -> {
            for (int y = 0; y < 9; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND + y, 6), Blocks.STONE_BRICKS.getDefaultState());
            // Рів, через який треба перейти
            for (BlockPos b : BlockPos.iterate((int) FX - 20, GROUND - 3, 2, (int) FX + 20, GROUND - 1, 10)) if (Math.abs(b.getX() - FX) > 1.6) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        });
        step("its shadow hardens").ticks(50).each(p -> aim = new Vec3d(FX + 0.0, GROUND + 3, 6.5), () -> face(0, "", 0)).at(24, () -> remote(p -> use(p, Skill.SPAN))).check(p -> {
            int n = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 30, GROUND - 1, -20, (int) FX + 30, GROUND - 1, 34)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP)) n++;
            LOG.info("SMOKE bridge: {} blocks", n);
            return n > 8 && did(p, Path.SPAN);
        }).photo();
        step("from the side").ticks(10).server(p -> go(p, FX - 6, GROUND + 7, -9, -40, 30)).check(p -> true).photo();
        step("the ditch is filled").ticks(5).server(p -> {
            for (BlockPos b : BlockPos.iterate((int) FX - 20, GROUND - 3, 2, (int) FX + 20, GROUND - 1, 10)) p.getServerWorld().setBlockState(b, (b.getY() == GROUND - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).getDefaultState(), 2);
        });
        scene("noon", 30, 6000, p -> {
        });
        step("too short a shadow").ticks(8).server(p -> use(p, Skill.SPAN)).check(p -> true).photo();
    }

    private void puppet() {
        scene("a puppet to be", 30, 2600, p -> {
            one = mob(p, EntityType.HUSK, FX, FZ + 4);
            two = husk(p, FX, FZ + 9);
            one.setAiDisabled(false);
        });
        step("strings").ticks(30).each(p -> aim = one.getPos(), () -> face(1, "", 0)).at(4, () -> remote(p -> use(p, Skill.PUPPET))).check(p -> Puppet.of(p) == one && did(p, Path.PUPPET)).clientCheck(() -> Cords.count(mc.player.getId()) == 1).photo();
        step("you step, it steps").ticks(16).server(p -> was = one.getPos()).client(() -> {
            mc.player.setYaw(0);
            hold("w");
        }).check(p -> {
            LOG.info("SMOKE puppet went {} blocks", one.getPos().distanceTo(was));
            return one.getPos().distanceTo(was) > 1.2;
        }).photo();
        step("you swing, it strikes").ticks(12).client(this::hold).server(p -> {
            one.refreshPositionAndAngles(FX, GROUND, FZ + 7.4, 0, 0);
            two.refreshPositionAndAngles(FX, GROUND, FZ + 9, 180, 0);
            had = two.getHealth();
        }).at(4, () -> mc.player.swingHand(Hand.MAIN_HAND)).check(p -> {
            LOG.info("SMOKE puppet struck: {} of {}", two.getHealth(), had);
            return two.getHealth() < had;
        }).photo();
        step("from aside").ticks(20).client(() -> {
            camera = new float[]{70, 14, 7, 0.4f};
            view(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
        }).photo();
        step("cut").ticks(24).client(this::own).server(p -> use(p, Skill.PUPPET)).check(p -> Puppet.of(p) == null).clientCheck(() -> Cords.count(mc.player.getId()) == 0);
        scene("an archer without a bow", 30, 2600, p -> {
            one = mob(p, EntityType.WITHER_SKELETON, FX, FZ + 4);
            for (var s : net.minecraft.entity.EquipmentSlot.values()) one.equipStack(s, ItemStack.EMPTY);
            two = husk(p, FX, FZ + 12);
            one.setAiDisabled(false);
        });
        step("strings on him").ticks(30).each(p -> aim = one.getPos(), () -> face(1, "", 0)).at(4, () -> remote(p -> use(p, Skill.PUPPET))).check(p -> Puppet.of(p) == one);
        step("he cannot shoot").ticks(16).client(this::hold).at(4, () -> {
            mc.player.setYaw(0);
            mc.player.setPitch(0);
            mc.player.swingHand(Hand.MAIN_HAND);
        }).check(p -> one.isAlive() && p.getServer().isRunning());
        step("cut him loose").ticks(24).client(this::own).server(p -> use(p, Skill.PUPPET)).check(p -> Puppet.of(p) == null);
    }

    private void weather() {
        scene("rain", 40, 6000, p -> {
            Sky.put(p, Sky.Kind.NONE, Sky.Kind.NONE);
            p.getServerWorld().setWeather(0, 6000, true, false);
            p.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(true, p.getServer());
        });
        step("it rains").ticks(200).server(p -> p.getServer().getCommandManager().executeWithPrefix(p.getServer().getCommandSource().withSilent(), "weather rain")).until(p -> p.getServerWorld().isRaining()).check(p -> {
            LOG.info("SMOKE rain asked: {} in the world, {} by the clock, gradient {}, {} above", p.getServerWorld().isRaining(), p.getServerWorld().getLevelProperties().isRaining(), p.getServerWorld().getRainGradient(1), p.getServerWorld().getBiome(p.getBlockPos()).value().getPrecipitation(p.getBlockPos()));
            return p.getServerWorld().isRaining();
        });
        step("into the pocket").ticks(20).server(p -> use(p, Skill.WEATHER)).check(p -> Sky.has(p) == Sky.Kind.RAIN && did(p, Path.SKY)).clientCheck(() -> Skies.held(false) == Sky.Kind.RAIN).photo();
        step("the sky clears").ticks(130).check(p -> {
            p.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(false, p.getServer());
            return !p.getServerWorld().isRaining();
        });
        scene("a fire", 40, 6000, p -> {
            for (int i = -3; i <= 3; i += 2) {
                p.getServerWorld().setBlockState(new BlockPos((int) FX + i, GROUND - 1, 9), Blocks.NETHERRACK.getDefaultState());
                p.getServerWorld().setBlockState(new BlockPos((int) FX + i, GROUND, 9), Blocks.FIRE.getDefaultState());
            }
            one = husk(p, FX, FZ + 11);
        });
        step("rain on demand").ticks(160).client(() -> mc.player.setPitch(9)).server(p -> use(p, Skill.WEATHER)).check(p -> {
            int n = 0;
            for (int i = -3; i <= 3; i += 2) if (p.getServerWorld().getBlockState(new BlockPos((int) FX + i, GROUND, 9)).isOf(Blocks.FIRE)) n++;
            LOG.info("SMOKE rain: clouds {}, fires left {}", Sky.clouds(), n);
            return Sky.clouds() == 1 && n == 0;
        }).photo();
        for (Sky.Kind k : new Sky.Kind[]{Sky.Kind.STORM, Sky.Kind.SNOW, Sky.Kind.FOG}) {
            scene("before " + k, 40, 6000, p -> {
                one = husk(p, FX, FZ + 10);
                Sky.put(p, k, Sky.Kind.RAIN);
            });
            step("loose " + k).ticks(110).client(() -> mc.player.setPitch(6)).server(p -> {
                had = one.getHealth();
                use(p, Skill.WEATHER);
            }).check(p -> {
                LOG.info("SMOKE {}: foe {} of {}, next {}", k, one.getHealth(), had, Sky.has(p));
                return Sky.has(p) == Sky.Kind.RAIN && (k == Sky.Kind.FOG || one.getHealth() < had);
            }).photo();
        }
        step("skies are clean").ticks(4).server(p -> Sky.put(p, Sky.Kind.NONE, Sky.Kind.NONE)).check(p -> true);
    }

    private void still() {
        scene("a busy moment", 40, 6000, p -> {
            one = husk(p, FX, FZ + 12);
            one.setAiDisabled(false);
        });
        step("an arrow in the air").ticks(3).server(p -> {
            ArrowEntity a = new ArrowEntity(p.getServerWorld(), FX + 14, GROUND + 6, FZ + 9, new ItemStack(Items.ARROW), null);
            a.setVelocity(-0.7, 0.25, 0);
            p.getServerWorld().spawnEntity(a);
            thing = a;
        });
        step("stop").ticks(8).server(p -> use(p, Skill.STILL)).client(() -> hold("w")).check(p -> Still.active() && data(p).energy < 30 && true).clientCheck(Halt::on);
        step("nothing moves").ticks(40).server(p -> {
            was = thing.getPos();
            mark = one.getPos();
            count = (int) (p.getZ() * 100);
        }).check(p -> {
            LOG.info("SMOKE still: arrow {} foe {} me {}", thing.getPos().distanceTo(was), one.getPos().distanceTo(mark), p.getZ() * 100 - count);
            return thing.getPos().distanceTo(was) < 0.01 && one.getPos().distanceTo(mark) < 0.01 && p.getZ() * 100 - count > 50;
        }).photo();
        step("it goes on").ticks(90).client(this::hold).check(p -> !Still.active() && (thing.isRemoved() || thing.getPos().distanceTo(was) > 1)).clientCheck(() -> !Halt.on()).photo();
    }

    // ---- Село ----

    private void bedAt(ServerPlayerEntity p, int x, int z) {
        BlockState foot = Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.SOUTH);
        p.getServerWorld().setBlockState(new BlockPos(x, GROUND, z), foot, 2);
        p.getServerWorld().setBlockState(new BlockPos(x, GROUND, z + 1), foot.with(BedBlock.PART, BedPart.HEAD), 2);
    }

    private void villagers() {
        scene("a villager in the dark", 20, 15000, p -> man = villager(p, FX, FZ + 4, VillagerProfession.LIBRARIAN, false));
        step("boo").ticks(70).each(p -> {
            if (beatsOf(p) < 5) aim = man.getPos();
        }, () -> face(1, "", 0)).server(p -> {
            began = -1;
            was = man.getPos();
        }).at(8, () -> remote(p -> use(p, Skill.DREAM))).at(28, () -> remote(p -> {
            if (!did(p, Path.SCARE)) use(p, Skill.DREAM); // відійшов саме тоді, як на нього глянули
        })).check(p -> {
            LOG.info("SMOKE scared: ran {}", man.getPos().distanceTo(was));
            return man.getPos().distanceTo(was) > 2 && did(p, Path.SCARE);
        }).photo();
        scene("a bad dream", 20, 15000, p -> {
            bedAt(p, (int) FX, 3);
            man = villager(p, FX, 5.5, VillagerProfession.MASON, false);
            man.sleep(new BlockPos((int) FX, GROUND, 4));
            Dreams.visit(p, man);
        });
        step("in his dream").ticks(100).check(p -> Abyss.within(p) && Dreams.state(p).startsWith("NIGHTMARE")).photo();
        step("stare at the fears").ticks(1500).each(p -> {
            Vec3d b = Dreams.next(p);
            aim = Dreams.fears(p).isEmpty() ? null : b;
        }, () -> face(1.4, "", 0)).until(p -> !Abyss.within(p) || Dreams.got(p) >= 5).check(p -> {
            LOG.info("SMOKE nightmare: {}", Dreams.state(p));
            return Dreams.got(p) >= 5;
        }).photo();
        step("to the end of it").ticks(1700).each(p -> {
            Vec3d b = Dreams.next(p);
            aim = Dreams.fears(p).isEmpty() ? null : b;
        }, () -> face(1.4, "", 0)).until(p -> !Abyss.within(p)).check(p -> {
            LOG.info("SMOKE after the nightmare: {}, sleeps well {}", Dreams.state(p), !Fright.troubled(man));
            return !Abyss.within(p) && did(p, Path.NIGHTMARE);
        });
        for (int k : new int[]{UnderBed.CUB, UnderBed.YOU, UnderBed.THIEF, UnderBed.HAND}) {
            scene("afraid of number " + k, 20, 14000, p -> {
                bedAt(p, (int) FX, 5);
                man = villager(p, FX + 2, 5.5, VillagerProfession.NONE, true);
            });
            step("who is there " + k).ticks(120).server(p -> UnderBed.begin(p, man, new BlockPos((int) FX, GROUND, 5), k)).each(p -> aim = UnderBed.who(p) == null ? null : UnderBed.who(p).getPos(), () -> face(0.15, "w", 2.4)).check(p -> UnderBed.who(p) != null).photo();
            step("a look below " + k).ticks(70).each(p -> aim = UnderBed.who(p) == null ? aim : UnderBed.who(p).getPos(), () -> face(0.2, "c", 0)).until(p -> UnderBed.state(p).contains("open 4") && k != UnderBed.HAND || Abyss.within(p)).check(p -> {
                LOG.info("SMOKE under the bed: {}", UnderBed.state(p));
                return did(p, Path.UNDER);
            }).photo();
            step("goodbye " + k).ticks(260).client(this::hold).until(p -> UnderBed.state(p).equals("none")).check(p -> UnderBed.state(p).equals("none"));
        }
        step("out of the hand's dream").ticks(200).each(p -> {
        }, () -> hold("c")).until(p -> !Abyss.within(p)).check(p -> !Abyss.within(p) && did(p, Path.ALL_UNDER));
        scene("noon gossip", 20, 5200, p -> {
            man = villager(p, FX - 1.2, FZ + 7, VillagerProfession.FARMER, false);
            other = villager(p, FX + 1.2, FZ + 7, VillagerProfession.CLERIC, false);
        });
        step("two shadows whisper").ticks(80).server(p -> Gossip.begin(p, man, other)).check(Gossip::talking).photo();
        step("lie down beside them").ticks(260).each(p -> aim = man.getPos().lerp(other.getPos(), 0.5), () -> {
            face(0, "cw", 1.6);
            mc.options.sneakKey.setPressed(true);
        }).until(p -> Gossip.stash(p) != null).check(p -> Gossip.stash(p) != null && did(p, Path.GOSSIP)).photo();
        step("over the stash").ticks(60).client(this::hold).server(p -> {
            BlockPos b = Gossip.stash(p);
            go(p, b.getX() + 0.5, GROUND, b.getZ() - 3, 0, 40);
        }).check(p -> !p.getServerWorld().getEntitiesByClass(Wonder.class, p.getBoundingBox().expand(12), e -> e.kind() == Wonder.Kind.CACHE).isEmpty()).photo();
        step("the chest").ticks(50).server(p -> {
            BlockPos b = Gossip.stash(p);
            go(p, b.getX() + 0.5, GROUND, b.getZ() + 0.5, 0, 80);
            p.openHandledScreen((ChestBlockEntity) p.getServerWorld().getBlockEntity(b));
        }).check(p -> Gossip.found(p) == 1 && did(p, Path.STASH)).photo();
        step("closed").ticks(5).client(() -> mc.player.closeHandledScreen());
    }

    /** Темна хата з одним вікном. */
    private void house(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (BlockPos b : BlockPos.iterate((int) FX - 3, GROUND, 8, (int) FX + 3, GROUND + 4, 13)) {
            boolean wall = b.getX() == (int) FX - 3 || b.getX() == (int) FX + 3 || b.getZ() == 8 || b.getZ() == 13 || b.getY() == GROUND + 4;
            if (wall) w.setBlockState(b, Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
        }
        for (int x = -1; x <= 1; x++) for (int y = 1; y <= 2; y++) w.setBlockState(new BlockPos((int) FX + x, GROUND + y, 8), Blocks.GLASS.getDefaultState(), 3);
    }

    private void window() {
        scene("a dark window", 20, 15000, this::house);
        step("someone stands there").ticks(60).server(p -> Stranger.begin(p, new Vec3d(FX, GROUND + 1.5, 8.5), new Vec3d(FX, GROUND, 9.7))).each(p -> aim = Stranger.who(p) == null ? null : Stranger.who(p).getPos(), () -> face(1.4, "", 0)).check(p -> Stranger.state(p).startsWith("window")).photo();
        step("wave").ticks(20).each(p -> {
        }, () -> face(1.4, "", 0)).at(4, () -> mc.player.swingHand(Hand.MAIN_HAND)).check(p -> Stranger.state(p).contains("waved") && did(p, Path.STRANGER)).photo();
        step("he leaves a gift").ticks(90).until(p -> Stranger.state(p).equals("none")).check(p -> Stranger.state(p).equals("none")).photo();
        scene("the window again", 20, 15000, this::house);
        step("no wave").ticks(40).server(p -> {
            Stranger.begin(p, new Vec3d(FX, GROUND + 1.5, 8.5), new Vec3d(FX, GROUND, 9.7));
            Stranger.hurry(p);
            p.getInventory().setStack(20, new ItemStack(Items.COOKIE, 5));
        }).check(p -> Stranger.state(p).startsWith("follows"));
        step("he comes closer").ticks(60).server(Stranger::hurry).check(p -> Stranger.who(p) != null).photo();
        step("turn around").ticks(30).each(p -> aim = Stranger.who(p) == null ? aim : Stranger.who(p).getPos(), () -> face(1.4, "", 0)).check(p -> Stranger.who(p) != null).photo();
        step("wave now").ticks(20).at(4, () -> mc.player.swingHand(Hand.MAIN_HAND)).check(p -> did(p, Path.STRANGER_IN)).photo();
        step("he is gone").ticks(90).until(p -> Stranger.state(p).equals("none")).check(p -> Stranger.state(p).equals("none"));
        scene("and once more", 20, 15000, p -> {
            Stranger.begin(p, new Vec3d(FX, GROUND + 1.5, 8.5), new Vec3d(FX, GROUND, 9.7));
            Stranger.hurry(p);
            p.getInventory().setStack(20, new ItemStack(Items.COOKIE, 5));
        });
        step("he takes something").ticks(320).server(Stranger::hurry).until(p -> Stranger.state(p).equals("none")).check(p -> {
            LOG.info("SMOKE stranger: {}, cookies {}", Stranger.state(p), p.getInventory().count(Items.COOKIE));
            return p.getInventory().count(Items.COOKIE) == 0;
        }).photo();
        step("and brings it back").ticks(220).server(p -> p.getServerWorld().setTimeOfDay(1000)).until(p -> p.getInventory().count(Items.COOKIE) == 5).check(p -> p.getInventory().count(Items.COOKIE) == 5);
    }

    // ---- Зірка й потяг ----

    private void nights() {
        scene("a clear night", 20, 16000, p -> {
        });
        step("a star falls").ticks(24).server(p -> Stars.fall(p, new Vec3d(FX, GROUND, FZ + 24))).client(() -> mc.player.setPitch(-30)).check(p -> Stars.where(p) != null).photo();
        step("on the ground").ticks(60).client(() -> mc.player.setPitch(2)).check(p -> Stars.state(p).contains("star 1")).photo();
        step("run for it").ticks(260).each(p -> aim = Stars.where(p), () -> face(0.6, "wr", 0)).until(p -> did(p, Path.STAR)).check(p -> {
            LOG.info("SMOKE star: {}", Stars.state(p));
            return did(p, Path.STAR) && holds(p, StarJar.ITEM);
        }).photo();
        step("in a jar").ticks(30).client(this::hold).server(p -> {
            for (int i = 0; i < 3; i++) p.getServerWorld().setBlockState(new BlockPos((int) p.getX() - 1 + i, GROUND, (int) p.getZ() + 3), StarJar.BLOCK.getDefaultState());
        }).check(p -> true).photo();
        scene("a quiet field", 20, 17500, p -> {
        });
        step("something comes").ticks(60).server(p -> LOG.info("SMOKE train called: {}", NightTrain.call(p, null))).each(p -> aim = NightTrain.car(p, 1) == null ? null : NightTrain.car(p, 1).getPos(), () -> face(1.4, "", 0)).check(p -> NightTrain.state(p).startsWith("comes")).photo();
        step("it stands").ticks(80).each(p -> aim = NightTrain.car(p, 0) == null ? null : NightTrain.car(p, 0).getPos(), () -> face(1.4, "", 0)).until(p -> NightTrain.state(p).startsWith("waits t12")).check(p -> NightTrain.state(p).startsWith("waits")).photo();
        step("all aboard").ticks(30).server(p -> {
            was = p.getPos();
            Wonder c = NightTrain.car(p, 1);
            go(p, c.getX() + (p.getX() - c.getX()) * 0.4, GROUND, c.getZ() + (p.getZ() - c.getZ()) * 0.4, 0, 0);
            p.interact(c, Hand.MAIN_HAND);
        }).check(ServerPlayerEntity::hasVehicle).photo();
        step("somewhere else").ticks(700).until(p -> did(p, Path.TRAIN)).check(p -> {
            LOG.info("SMOKE train: {}, {} blocks away", NightTrain.state(p), p.getPos().distanceTo(was));
            return p.getPos().distanceTo(was) > 500 && holds(p, NightTrain.TICKET);
        }).photo();
        step("off the train").ticks(60).client(() -> hold("c")).check(p -> !p.hasVehicle());
        step("alone").ticks(400).until(p -> NightTrain.state(p).equals("none")).client(this::hold).check(p -> !p.isInsideWall()).photo();
        step("the way back").ticks(400).server(p -> {
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(NightTrain.TICKET)) {
                ItemStack s = p.getInventory().getStack(i);
                p.getInventory().setStack(i, ItemStack.EMPTY);
                p.setStackInHand(Hand.MAIN_HAND, s);
            }
        }).at(20, () -> click(1)).until(p -> NightTrain.state(p).startsWith("waits")).check(p -> NightTrain.state(p).startsWith("waits")).photo();
        step("home again").ticks(700).server(p -> p.interact(NightTrain.car(p, 2), Hand.MAIN_HAND)).until(p -> p.getPos().distanceTo(was) < 120 && NightTrain.state(p).startsWith("arrives t11")).check(p -> {
            LOG.info("SMOKE back: {} blocks from home, ticket {}", p.getPos().distanceTo(was), holds(p, NightTrain.TICKET));
            return p.getPos().distanceTo(was) < 120 && !holds(p, NightTrain.TICKET);
        }).photo();
        step("home").ticks(40).client(() -> hold("c")).check(p -> !p.hasVehicle());
    }

    // ---- Літопис ----

    private void leaves() {
        scene("pages", 50, 6000, p -> {
            for (Lore.Page g : Lore.Page.values()) {
                if (g.ordinal() < 64) Lore.get(p).open |= 1L << g.ordinal();
                else Lore.get(p).openMore |= 1L << g.ordinal() - 64;
            }
            Lore.test(p);
        });
        for (Lore.Page g : new Lore.Page[]{Lore.Page.GULP, Lore.Page.SPAN, Lore.Page.TRAIN, Lore.Page.UNDER, Lore.Page.STRANGER}) step("leaf " + g.id()).ticks(110).client(() -> {
            ua.shadowself.client.ShadowScreen s = new ua.shadowself.client.ShadowScreen();
            mc.setScreen(s);
            s.open(7);
            ua.shadowself.client.Chronicle.show(g);
        }).clientCheck(() -> mc.currentScreen != null).photo();
        for (int tab : new int[]{3, 6, 8}) step("tab " + tab).ticks(20).client(() -> {
            ua.shadowself.client.ShadowScreen s = new ua.shadowself.client.ShadowScreen();
            mc.setScreen(s);
            s.open(tab);
        }).clientCheck(() -> mc.currentScreen != null).photo();
        step("closed for good").ticks(4).client(() -> mc.setScreen(null)).check(p -> true);
    }

    // ---- Плівки ----

    int shotAt;

    /** Котрий тік плівки, очима гравця. */
    int now() {
        return mc.player.age - shotAt;
    }

    /** Чиста поляна: ні стін, ні ям від попередньої плівки, лише трава далі від дійства. */
    static void tidy(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        bare(p, 21);
        for (BlockPos b : BlockPos.iterate((int) FX - 24, GROUND - 3, (int) FZ - 24, (int) FX + 24, GROUND - 1, (int) FZ + 24)) {
            var s = w.getBlockState(b);
            if (b.getY() == GROUND - 1 ? !s.isOf(Blocks.GRASS_BLOCK) : s.isAir() || !s.getFluidState().isEmpty()) w.setBlockState(b, (b.getY() == GROUND - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).getDefaultState(), 2);
        }
        java.util.Random q = new java.util.Random(7);
        for (int i = 0; i < 90; i++) {
            int x = q.nextInt(41) - 20, z = q.nextInt(41) - 20;
            if (Math.abs(x) + Math.abs(z) > 13) w.setBlockState(new BlockPos((int) FX + x, GROUND, (int) FZ + z), (i % 11 == 0 ? Blocks.OXEYE_DAISY : i % 13 == 0 ? Blocks.POPPY : Blocks.SHORT_GRASS).getDefaultState(), 2);
        }
    }

    /** way: звідки дивиться камера й на що (і куди переїде), від місця гравця; тринадцяте число - кут огляду. Немає - очима гравця. */
    /** Знімати там, де стоїть, а не на поляні. */
    volatile boolean stay;

    Step film(String clip, int ticks, double[] way, long time, java.util.function.Consumer<ServerPlayerEntity> ready, Runnable eyes) {
        Step s = play(clip, ticks, way == null ? null : new float[]{0, 10, 5, 1}, p -> {
            if (!stay) {
                stage(p, 0);
                ua.shadowself.Relief.close(p);
                tidy(p);
                clean(p, 60);
            }
            data(p).level = ShadowData.MAX_LEVEL;
            data(p).xp = 0;
            data(p).tamed = true;
            p.getServerWorld().setTimeOfDay(time);
            data(p).riftDay = time / 24000;
            if (data(p).rift != null) data(p).rift.discard();
            aim = null;
            ready.accept(p);
        }, p -> {
        }, eyes);
        return s.client(() -> {
            shotAt = mc.player.age;
            dolly = null;
            track = null;
            tracked = null;
            trackUp = 1;
            Skies.clear();
            if (way == null) return;
            double[] at = new double[way.length > 11 ? 12 : 6];
            for (int i = 0; i < at.length; i++) at[i] = way[i] + (i % 3 == 0 ? FX : i % 3 == 1 ? GROUND : FZ);
            dollyFrom = shotAt;
            dollyTicks = ticks;
            dolly = at;
            if (way.length % 6 == 1) mc.options.getFov().setValue((int) way[way.length - 1]);
        });
    }

    void marvelFilms() {
        meadow();
        only();
    }

    void meadow() {
        field("films", 40);
        step("a meadow").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.getServer().getGameRules().get(net.minecraft.world.GameRules.ANNOUNCE_ADVANCEMENTS).set(false, p.getServer());
            for (int[] t : new int[][]{{676, 1}, {664, 22}, {688, 34}, {720, 30}, {712, -24}, {684, -22}, {650, -8}, {735, 6}}) tree(w, t[0], t[1]);
        }).check(p -> true);
    }

    private void only() {
        film("fd-nail", 170, new double[]{6.4, 2.2, 0.8, 0.8, 0.7, 2.5, 5.4, 1.6, 3.2, 0.8, 0.6, 3, 52}, 10300, p -> {
            one = husk(p, FX, FZ + 4.6);
            act(p, Net.WEAPON + ShadowWeapon.DAGGER.ordinal());
        }, () -> {
        }).each(p -> {
            float[] way = Slant.of(p.getServerWorld(), one.getPos(), 1);
            if (way != null && beatsOf(p) < 50) aim = one.getPos().add(way[0] * one.getHeight() * 0.55, 0, way[1] * one.getHeight() * 0.55);
            if (beatsOf(p) == 70) one.setAiDisabled(false);
        }, () -> face(0, "", 0)).at(44, () -> click(1));
        film("fd-seam", 200, new double[]{3.4, 3.1, -2.4, 0, 0.5, 3.4, 1.8, 2.6, -2.2, 0, 0.4, 3.6, 56}, 2600, p -> {
            one = husk(p, FX - 1.7, FZ + 4.4);
            two = husk(p, FX + 1.7, FZ + 4.4);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            aim = t < 50 ? one.getPos() : t < 90 ? two.getPos() : one.getPos();
            if (t == 24 || t == 70) use(p, Skill.BIND);
            if (t > 108 && t % 22 == 0) one.damage(p.getDamageSources().playerAttack(p), 6);
        }, () -> face(1, now() < 100 ? "c" : "", -1));
        film("fd-relief", 170, null, 2600, p -> {
            for (int i = 0; i < 5; i++) for (int k = 0; k <= i; k++) for (BlockPos b : BlockPos.iterate((int) FX + 8 + k, GROUND, 6 + k, (int) FX + 16 - k, GROUND + k, 14 - k)) p.getServerWorld().setBlockState(b, Blocks.STONE.getDefaultState(), 2);
            mob(p, EntityType.COW, FX - 9, FZ + 9).setAiDisabled(false);
            mob(p, EntityType.COW, FX - 11, FZ + 6).setAiDisabled(false);
        }, () -> {
            hold("c");
            if (now() > 34) mc.player.setPitch(MathHelper.lerp(0.12f, mc.player.getPitch(), now() < 110 ? 40 : 30));
        }).at(16, () -> remote(p -> use(p, Skill.SCOUT)));
        film("fd-gulp", 200, new double[]{4.6, 2.4, 5.4, 0, 0.5, 0, 3.2, 2, 4.8, 0, 0.6, 0, 62}, 17000, p -> {
            for (int i = 0; i < 10; i++) p.getServerWorld().setBlockState(BlockPos.ofFloored(FX + (3 + i % 3) * Math.cos(i * 0.63), GROUND, FZ + (3 + i % 3) * Math.sin(i * 0.63)), (i % 3 == 0 ? Blocks.LANTERN : Blocks.TORCH).getDefaultState());
            husk(p, FX - 5.5, FZ - 1);
            husk(p, FX - 4, FZ - 5);
            husk(p, FX - 0.5, FZ - 6);
        }, () -> hold("c")).at(16, () -> remote(p -> use(p, Skill.ABSORB))).at(130, () -> remote(p -> use(p, Skill.ABSORB)));
        film("fd-fruit", 170, new double[]{3.2, 2.4, 7.6, -5, 1.2, 4, 2.2, 2, 7.2, -5.5, 1, 4, 58}, 4000, p -> {
            Orchard.forget(p);
            tree(p.getServerWorld(), (int) FX - 4, 4);
            for (BlockPos b : BlockPos.iterate((int) FX - 7, GROUND, 1, (int) FX - 1, GROUND + 8, 7)) if (p.getServerWorld().getBlockState(b).isOf(Blocks.OAK_LEAVES)) p.getServerWorld().setBlockState(b, Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.DISTANCE, 2), 2);
        }, () -> hold("c")).each(p -> {
            if (beatsOf(p) > 2) return;
            float[] way = Slant.of(p.getServerWorld(), new Vec3d(FX - 3.5, GROUND, 4.5), 1);
            if (way != null) go(p, FX - 3.5 + way[0] * 4.4, GROUND, 4.5 + way[1] * 4.4, -60, 60);
        }, () -> hold("c")).at(50, () -> click(1)).at(90, () -> click(1)).at(130, () -> click(1));
        film("fd-span", 220, new double[]{8, 6, -8, 8, 0.2, 6, 12, 4.6, -5.5, 12, 0.3, 6, 62}, 11250, p -> {
            for (int y = 0; y < 9; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND + y, 6), Blocks.STONE_BRICKS.getDefaultState());
            for (BlockPos b : BlockPos.iterate((int) FX - 22, GROUND - 3, 1, (int) FX + 22, GROUND - 1, 11)) if (Math.abs(b.getX() - FX) > 2) p.getServerWorld().setBlockState(b, b.getY() == GROUND - 3 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
            aim = new Vec3d(FX, GROUND + 3, 6.5);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            if (t == 60) aim = new Vec3d(FX + 1.7, GROUND + 1, 6.5);
            if (t > 60 && p.getZ() > 5.9 && aim.x < FX + 5) {
                Vec3d end = aim;
                for (BlockPos b : BlockPos.iterate((int) FX, GROUND - 1, -4, (int) FX + 30, GROUND - 1, 18)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP) && b.getX() > end.x) end = b.toCenterPos().add(0, 1, 0);
                aim = end;
            }
        }, () -> face(0, now() > 62 ? "w" : "", 0.3)).at(24, () -> remote(p -> use(p, Skill.SPAN)));
        film("fd-puppet", 210, new double[]{7, 2.4, 2.6, 0, 0.9, 3.8, 6.4, 2, 4.6, 0, 0.9, 5, 56}, 2600, p -> {
            one = mob(p, EntityType.HUSK, FX, FZ + 3.4);
            two = husk(p, FX, FZ + 8.2);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            aim = t < 40 ? one.getPos() : null;
            if (t == 22) one.setAiDisabled(false);
            if (t == 24) use(p, Skill.PUPPET);
        }, () -> face(1, "", 0)).at(52, () -> hold("w")).at(66, this::hold).at(84, () -> mc.player.swingHand(Hand.MAIN_HAND)).at(104, () -> mc.player.swingHand(Hand.MAIN_HAND)).at(124, () -> mc.player.swingHand(Hand.MAIN_HAND)).at(146, () -> hold("a")).at(158, this::hold).at(172, () -> hold("d")).at(186, this::hold);
        film("fd-rain", 150, new double[]{10, 3.4, -3.5, 0, 3.2, 8, 8.4, 2.8, -2.5, 0, 3.2, 8, 66}, 5000, p -> {
            for (BlockPos b : BlockPos.iterate((int) FX - 5, GROUND - 1, 5, (int) FX + 5, GROUND - 1, 13)) {
                p.getServerWorld().setBlockState(b, Blocks.FARMLAND.getDefaultState(), 2);
                p.getServerWorld().setBlockState(b.up(), Blocks.WHEAT.getDefaultState().with(net.minecraft.block.CropBlock.AGE, 2), 2);
            }
            Sky.put(p, Sky.Kind.RAIN, Sky.Kind.NONE);
            aim = new Vec3d(FX, GROUND, FZ + 8.5);
        }, () -> face(0, "", 0)).at(20, () -> remote(p -> use(p, Skill.WEATHER)));
        film("fd-storm", 160, new double[]{10, 2.6, -4, 0, 3.4, 8, 8.4, 2, -3, 0, 3.4, 8, 66}, 12000, p -> {
            Sky.stop();
            for (int i = 0; i < 4; i++) husk(p, FX - 3 + 2 * i, FZ + 8 + i % 2 * 2);
            Sky.put(p, Sky.Kind.STORM, Sky.Kind.NONE);
            aim = new Vec3d(FX, GROUND, FZ + 8.5);
        }, () -> face(0, "", 0)).at(16, () -> remote(p -> use(p, Skill.WEATHER)));
        film("fd-still", 230, new double[]{6.2, 2, 0.6, 0, 1, 2.4, 4.6, 1.7, 2.8, -0.4, 1, 2.8, 58}, 6000, p -> {
            Sky.stop();
            one = husk(p, FX + 0.4, FZ + 5);
            two = husk(p, FX - 2, FZ + 6);
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            if (t == 6) {
                one.setAiDisabled(false);
                two.setAiDisabled(false);
            }
            if (t < 38 && t % 5 == 0) {
                ArrowEntity a = new ArrowEntity(p.getServerWorld(), FX - 8, GROUND + 1.6 + t % 3 * 0.5, FZ + 2.8 - t * 0.05, new ItemStack(Items.ARROW), null);
                a.setVelocity(1.1, 0.24, 0);
                p.getServerWorld().spawnEntity(a);
            }
            if (t == 40) use(p, Skill.STILL);
        }, () -> {
        }).at(66, () -> hold("d")).at(76, this::hold).at(92, () -> mc.player.swingHand(Hand.MAIN_HAND)).at(110, () -> hold("a")).at(124, this::hold);
        film("fd-scare", 110, new double[]{5.4, 1.9, 0.6, 0, 1, 2, 4.4, 1.6, 2, 0, 1, 2.2, 56}, 12300, p -> man = villager(p, FX, FZ + 3.6, VillagerProfession.LIBRARIAN, false), () -> {
        }).each(p -> {
            if (beatsOf(p) < 26) {
                aim = man.getPos();
                man.getNavigation().stop();
            }
        }, () -> face(1, "", 0)).at(26, () -> remote(p -> use(p, Skill.DREAM)));
        film("fd-fear", 300, null, 15000, p -> {
            bedAt(p, (int) FX, 3);
            man = villager(p, FX, 5.5, VillagerProfession.MASON, false);
            man.sleep(new BlockPos((int) FX, GROUND, 4));
            Dreams.visit(p, man);
        }, () -> {
        }).each(p -> aim = Dreams.fears(p).isEmpty() ? null : Dreams.next(p), () -> face(1.4, "", 0));
        step("awake after fears").ticks(120).client(() -> hold("c")).server(p -> p.getServer().getTickManager().setTickRate(20)).until(p -> !Abyss.within(p)).check(p -> !Abyss.within(p));
        film("fd-under", 220, null, 13300, p -> {
            bedAt(p, (int) FX, 3);
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 5, GROUND, 8), Blocks.LANTERN.getDefaultState());
            man = villager(p, FX - 1.6, 4.5, VillagerProfession.NONE, true);
            UnderBed.begin(p, man, new BlockPos((int) FX, GROUND, 3), UnderBed.CUB);
        }, () -> {
        }).each(p -> aim = UnderBed.who(p) == null ? man.getPos() : UnderBed.who(p).getPos(), () -> face(0.2, now() > 50 ? "c" : "w", now() > 50 ? -1 : 2.1));
        film("fd-gossip", 190, new double[]{3.6, 2.2, 8.4, 0, 0.6, 4.4, 2.2, 1.8, 8, 0, 0.5, 4.2, 56}, 5200, p -> {
            man = villager(p, FX - 1.2, FZ + 5, VillagerProfession.FARMER, false);
            other = villager(p, FX + 1.2, FZ + 5, VillagerProfession.CLERIC, false);
            Gossip.begin(p, man, other);
        }, () -> {
        }).each(p -> aim = man.getPos().lerp(other.getPos(), 0.5), () -> face(0, "cw", 1.6));
        film("fd-window", 210, null, 15000, p -> {
            house(p);
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 5, GROUND, 6), Blocks.LANTERN.getDefaultState());
            Stranger.begin(p, new Vec3d(FX, GROUND + 1.5, 8.5), new Vec3d(FX, GROUND, 9.7));
        }, () -> {
        }).each(p -> aim = Stranger.who(p) == null ? null : Stranger.who(p).getPos(), () -> face(1.4, "w", 4.4)).at(90, () -> mc.player.swingHand(Hand.MAIN_HAND));
        film("fd-star", 170, null, 16000, p -> {
        }, () -> {
        }).each(p -> {
            if (beatsOf(p) == 6) Stars.fall(p, new Vec3d(FX + 2, GROUND, FZ + 20));
            aim = Stars.where(p) == null ? aim : beatsOf(p) < 44 ? new Vec3d(FX + 2, GROUND + 8, FZ + 20) : Stars.where(p);
        }, () -> face(0.6, aim != null && aim.y < GROUND + 5 ? "wr" : "", 0));
        film("fd-train", 200, null, 17500, p -> NightTrain.call(p, null), () -> {
        }).each(p -> {
            Entity c = NightTrain.car(p, beatsOf(p) < 60 ? 0 : 1);
            if (c != null) aim = c.getPos();
            if (beatsOf(p) % 40 == 5) LOG.info("SMOKE train on the server: {} {}", NightTrain.state(p), aim);
        }, () -> {
            face(1.4, "", 0);
            if (now() % 40 == 6) for (Entity e : mc.world.getEntities()) if (e instanceof Wonder w && w.kind() == Wonder.Kind.CAR) LOG.info("SMOKE train on the client: {} {} age {}", w.what(), w.getPos(), w.age);
        });
        step("the platform is empty").ticks(170).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            NightTrain.forget(p);
        }).check(p -> NightTrain.car(p, 0) == null);
        film("fd-ride", 190, new double[]{-4, 2.3, -3, 1, 1.5, 6.5, -5, 2.6, -3.4, -6, 1.6, 6.5, 66}, 17500, p -> {
            NightTrain.call(p, null);
        }, () -> {
        }).each(p -> {
            if (beatsOf(p) == 60 && NightTrain.car(p, 1) != null) p.interact(NightTrain.car(p, 1), Hand.MAIN_HAND);
        }, () -> {
        });
        step("off").ticks(300).client(() -> hold("c")).server(p -> p.getServer().getTickManager().setTickRate(20)).until(p -> !p.hasVehicle()).check(p -> true);
        film("fd-level", 130, new double[]{1.7, 1.6, 4.4, 0, 1.2, 0, 1.2, 1.5, 4, 0, 1.2, 0, 60}, 6000, p -> data(p).level = 9, () -> {
        }).at(14, () -> {
            mc.options.hudHidden = false;
            remote(p -> {
                data(p).xp = ShadowData.xpNeeded(9) - 1;
                ShadowLogic.addXp(p, data(p), 1);
            });
        });
        step("films are over").ticks(20).client(this::hold).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            data(p).level = 50;
        });
    }
}
