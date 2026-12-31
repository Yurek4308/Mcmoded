package ua.shadowself.smoke;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.enums.BlockFace;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Dread;
import ua.shadowself.Grudge;
import ua.shadowself.Hollow;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.Seep;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.Slant;
import ua.shadowself.Wonder;
import ua.shadowself.client.Moods;
import ua.shadowself.client.NightEyes;
import ua.shadowself.client.ShadowSelfClient;
import ua.shadowself.client.Umbra;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 3.7.0, вороги: очі тіні, щілини, страх, Кривий і порожні лати. */
public class Rivals extends Habit {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile MobEntity foe, next;
    private volatile Hollow suit;
    private volatile float had;
    private volatile int count;
    private volatile BlockPos lever;

    void rivals() {
        sight();
        slits();
        poke();
        dread();
        grudge();
        hollow();
        step("the fields are quiet").ticks(20).server(p -> {
            Grudge.forget(p);
            clean(p, 80);
            bare(p, 22);
            data(p).flags = 0;
            data(p).awakened &= ~(1 << 28);
            p.clearStatusEffects();
        }).client(() -> {
            hold();
            aim = null;
        });
    }

    /** Глуха кімната: ні сонця, ні місяця. */
    static void dark(ServerPlayerEntity p, int r, int back) {
        ServerWorld w = p.getServerWorld();
        int x = (int) FX, z = (int) FZ;
        for (BlockPos b : BlockPos.iterate(x - r, GROUND, z - back, x + r, GROUND + 5, z + 2 * r - back)) {
            boolean wall = b.getX() == x - r || b.getX() == x + r || b.getZ() == z - back || b.getZ() == z + 2 * r - back || b.getY() == GROUND + 5;
            w.setBlockState(b, wall ? Blocks.STONE_BRICKS.getDefaultState() : Blocks.AIR.getDefaultState(), 3);
        }
    }

    // ---- Очі тіні ----

    private void sight() {
        field("foes", 10);
        scene("a dark room", 10, 18000, p -> {
            data(p).awakened &= ~(1 << 28);
            dark(p, 7, 3);
            foe = mob(p, EntityType.COW, FX + 2, FZ + 6);
            next = mob(p, EntityType.ZOMBIE, FX - 2, FZ + 7);
        });
        boolean alone = !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("livingseasons"); // інакше H належить їй, а свої клавіші мод відсуває сам
        if (alone) step("keys do not argue").ticks(2).clientCheck(() -> {
            Map<String, String> taken = new LinkedHashMap<>();
            boolean fine = true;
            for (net.minecraft.client.option.KeyBinding k : mc.options.allKeys) {
                String at = k.getDefaultKey().getTranslationKey(), was = k.isUnbound() ? null : taken.put(at, k.getTranslationKey());
                if (was == null || !was.contains("shadowself") && !k.getTranslationKey().contains("shadowself") || was.contains("oolbarActivator") || k.getTranslationKey().contains("oolbarActivator")) continue;
                LOG.info("SMOKE one key for two: {} for {} and {}", at, was, k.getTranslationKey());
                fine = false;
            }
            return fine;
        });
        step("nothing to see").ticks(50).check(p -> !p.hasStatusEffect(StatusEffects.NIGHT_VISION)).photo();
        step("her eyes").ticks(40).client(() -> {
            if (!alone) remote(p -> act(p, Net.SIGHT));
            else mc.options.sneakKey.setPressed(true);
            if (alone) press(org.lwjgl.glfw.GLFW.GLFW_KEY_H);
        }).at(4, () -> mc.options.sneakKey.setPressed(false)).check(p -> data(p).has(ShadowData.SEES) && p.hasStatusEffect(StatusEffects.NIGHT_VISION) && did(p, Path.SIGHT)).clientCheck(() -> {
            LOG.info("SMOKE eyes: {}", NightEyes.open());
            return NightEyes.open() > 0.9f;
        }).photo();
        step("someone lit a lamp").ticks(70).server(p -> p.getServerWorld().setBlockState(p.getBlockPos().add(1, 0, 1), Blocks.LANTERN.getDefaultState())).check(p -> data(p).has(ShadowData.SIGHT) && !data(p).has(ShadowData.SEES) && !p.hasStatusEffect(StatusEffects.NIGHT_VISION)).clientCheck(() -> NightEyes.open() < 0.05f).photo();
        step("dark again").ticks(30).server(p -> p.getServerWorld().setBlockState(p.getBlockPos().add(1, 0, 1), Blocks.AIR.getDefaultState())).check(p -> data(p).has(ShadowData.SEES));
        step("warm behind a wall").ticks(50).server(p -> {
            data(p).level = 20;
            for (BlockPos b : BlockPos.iterate((int) FX - 6, GROUND, 5, (int) FX + 6, GROUND + 4, 5)) p.getServerWorld().setBlockState(b, Blocks.STONE_BRICKS.getDefaultState());
        }).clientCheck(() -> {
            LOG.info("SMOKE hearts: {}", NightEyes.hearts);
            return NightEyes.hearts == 2;
        }).photo();
        step("eyes shut").ticks(40).server(p -> act(p, Net.SIGHT)).check(p -> !data(p).has(ShadowData.SIGHT) && !p.hasStatusEffect(StatusEffects.NIGHT_VISION));
        step("asked aloud").ticks(20).server(p -> ua.shadowself.Words.hear(p, "дай очі")).check(p -> data(p).has(ShadowData.SEES));
        step("and back").ticks(20).server(p -> act(p, Net.SIGHT)).check(p -> !data(p).has(ShadowData.SIGHT));
    }

    // ---- Щілини ----

    /** Стіна поперек дороги, а в ній одна щілина. */
    private static void wall(ServerPlayerEntity p, BlockState hole) {
        ServerWorld w = p.getServerWorld();
        for (int x = -4; x <= 4; x++) for (int y = 0; y < 3; y++) w.setBlockState(new BlockPos((int) FX + x, GROUND + y, 4), Blocks.STONE_BRICKS.getDefaultState(), 2);
        w.setBlockState(new BlockPos((int) FX, GROUND, 4), hole, 2);
    }

    private void slits() {
        Map<String, BlockState> all = new LinkedHashMap<>();
        all.put("a chest", Blocks.CHEST.getDefaultState());
        all.put("iron bars", Blocks.IRON_BARS.getDefaultState().with(Properties.EAST, true).with(Properties.WEST, true));
        all.put("cracked bricks", Blocks.CRACKED_STONE_BRICKS.getDefaultState());
        all.put("a grate", Blocks.COPPER_GRATE.getDefaultState());
        all.put("an iron door", Blocks.IRON_DOOR.getDefaultState());
        all.put("a cactus", Blocks.CACTUS.getDefaultState());
        all.put("an anvil", Blocks.ANVIL.getDefaultState());
        all.put("under a slab", Blocks.STONE_SLAB.getDefaultState().with(Properties.SLAB_TYPE, net.minecraft.block.enums.SlabType.TOP));
        all.put("under a bed", Blocks.RED_BED.getDefaultState());
        all.put("a wall post", Blocks.COBBLESTONE_WALL.getDefaultState());
        all.put("a window", Blocks.GLASS.getDefaultState());
        all.put("a solid brick", Blocks.STONE_BRICKS.getDefaultState());
        all.forEach((name, s) -> {
            boolean shut = name.equals("a window") || name.equals("a solid brick");
            scene("in the way: " + name, 20, 3000, p -> {
                wall(p, s);
                if (shut) for (int x = -4; x <= 4; x++) for (int y = 3; y < 12; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + y, 4), Blocks.STONE_BRICKS.getDefaultState(), 2); // щоб не перелізла згори
                go(p, FX, GROUND, FZ + 1, 0, 10);
                act(p, Net.FORM);
            });
            Step flow = step("through " + name).ticks(55).client(() -> {
                mc.player.setYaw(0);
                hold("cw");
            });
            if (name.equals("cracked bricks") || name.equals("a chest") || name.equals("iron bars")) flow.at(20, () -> photoNow("inside " + name));
            flow.check(p -> {
                LOG.info("SMOKE slit {}: z {} y {}, side {}", name, p.getZ(), p.getY(), data(p).surface);
                return shut ? p.getZ() < 5 : p.getZ() > 5 && p.getY() < GROUND + 1;
            });
        });
        step("a step for it").check(p -> did(p, Path.SLIT)).server(p -> data(p).flags = 0);
        scene("a crack in the floor", 20, 3000, p -> {
            for (int x = -2; x <= 2; x++) for (int z = 2; z <= 6; z++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND, z), Blocks.CRACKED_STONE_BRICKS.getDefaultState(), 2);
            go(p, FX, GROUND + 1, 4.5, 0, 10);
            act(p, Net.FORM);
        });
        step("it still holds you").ticks(30).client(() -> hold("c")).check(p -> p.getY() > GROUND + 0.9);
        step("no longer a puddle").ticks(10).client(this::hold).server(p -> data(p).flags = 0);
    }

    /** Знімок посеред кроку. */
    private void photoNow(String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(mc.runDirectory, String.format("%03d-%s.png", 900 + count++ % 90, name.replace(' ', '-')), mc.getFramebuffer(), t -> {
        });
    }

    private void poke() {
        scene("a lever behind an iron door", 20, 3000, p -> {
            wall(p, Blocks.IRON_DOOR.getDefaultState());
            p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND + 1, 4), Blocks.IRON_DOOR.getDefaultState().with(Properties.DOUBLE_BLOCK_HALF, net.minecraft.block.enums.DoubleBlockHalf.UPPER), 2);
            lever = new BlockPos((int) FX + 1, GROUND + 1, 5);
            p.getServerWorld().setBlockState(lever, Blocks.LEVER.getDefaultState().with(LeverBlock.FACE, BlockFace.WALL).with(LeverBlock.FACING, Direction.SOUTH), 3);
        });
        step("send her").ticks(50).client(() -> ShadowSelfClient.toggleControl(mc, mc.player)).clientCheck(ShadowSelfClient::controlling);
        step("to the other side").ticks(20).each(p -> {
            ShadowEntity s = data(p).controlled;
            if (s != null) s.refreshPositionAndAngles(lever.getX() + 0.5, GROUND, lever.getZ() + 2.2, 180, 0);
        }, () -> {
            mc.player.setYaw(180);
            mc.player.setPitch(4);
        }).photo();
        step("press it").ticks(14).client(() -> click(1)).check(p -> p.getServerWorld().getBlockState(lever).get(Properties.POWERED)).photo();
        step("back to myself").ticks(20).client(() -> ShadowSelfClient.toggleControl(mc, mc.player)).clientCheck(() -> !ShadowSelfClient.controlling()).check(p -> true);
    }

    // ---- Страх ----

    private void dread() {
        scene("four of them", 20, 18000, p -> {
            data(p).level = 20;
            foe = mob(p, EntityType.SKELETON, FX, FZ + 7);
            foe.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            foe.setAiDisabled(false);
            next = mob(p, EntityType.SKELETON, FX + 3, FZ + 11);
            next.setAiDisabled(false);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(StatusEffects.NIGHT_VISION, 2000));
        });
        step("one cannot take it").ticks(13).server(p -> Dread.frighten(p, foe.getPos())).check(p -> {
            LOG.info("SMOKE dread: {}, holds {}", Dread.state(foe), foe.getMainHandStack());
            return Dread.state(foe).equals("freezes") && foe.getMainHandStack().isEmpty() && did(p, Path.DREAD);
        }).clientCheck(() -> Moods.mood(foe.getId()) == 1).photo();
        step("and runs").ticks(60).server(p -> had = foe.distanceTo(p)).check(p -> {
            LOG.info("SMOKE ran: from {} to {}, {}", had, foe.distanceTo(p), Dread.state(foe));
            return foe.distanceTo(p) > had + 5 && foe.getTarget() == null;
        }).photo();
        step("gone for good").ticks(400).until(p -> !Dread.state(foe).equals("runs") && !Dread.state(foe).equals("cornered")).check(p -> {
            LOG.info("SMOKE after the fear: {}, removed {}", Dread.state(foe), foe.isRemoved());
            return foe.isRemoved() || Dread.state(foe).equals("meek");
        });
        scene("a corner", 20, 18000, p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = -2; i <= 2; i++) for (int y = 0; y < 3; y++) {
                w.setBlockState(new BlockPos((int) FX + i, GROUND + y, 7), Blocks.STONE_BRICKS.getDefaultState(), 2);
                w.setBlockState(new BlockPos((int) FX - 2, GROUND + y, 5 + i), Blocks.STONE_BRICKS.getDefaultState(), 2);
                w.setBlockState(new BlockPos((int) FX + 2, GROUND + y, 5 + i), Blocks.STONE_BRICKS.getDefaultState(), 2);
            }
            foe = mob(p, EntityType.ZOMBIE, FX, FZ + 5.4);
            go(p, FX, GROUND, FZ + 2.6, 0, 8);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(StatusEffects.NIGHT_VISION, 2000));
        });
        step("nowhere to run").ticks(240).server(p -> {
            foe.setAiDisabled(false);
            Dread.frighten(p, foe.getPos());
        }).until(p -> Dread.state(foe).equals("cornered")).check(p -> {
            LOG.info("SMOKE in the corner: {} at {}, {} from me", Dread.state(foe), foe.getPos(), foe.distanceTo(p));
            return Dread.state(foe).equals("cornered");
        });
        step("he hides his face").ticks(20).clientCheck(() -> Moods.mood(foe.getId()) == 2).photo();
        step("he will not bite").ticks(10).check(p -> foe.getTarget() == null);
        scene("three in a row", 20, 18000, p -> {
            count = 0;
            Wonder.off = false;
        });
        step("sometimes it is enough").ticks(6).server(p -> {
            for (int i = 0; i < 40 && count == 0; i++) {
                foe = mob(p, EntityType.ZOMBIE, FX, FZ + 6);
                for (int k = 0; k < 3; k++) mob(p, EntityType.ZOMBIE, FX + 2, FZ + 4).damage(p.getDamageSources().playerAttack(p), 900);
                if (Dread.runs(foe)) count = i + 1;
                foe.discard();
                Dread.test(p);
            }
            Wonder.off = true;
            LOG.info("SMOKE scared on try {}", count);
        }).check(p -> count > 0);
    }

    // ---- Кривий ----

    private Grudge.Foe one(ServerPlayerEntity p) {
        List<Grudge.Foe> all = Grudge.of(p);
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    MobEntity arrive(ServerPlayerEntity p, String type, int scars, int ways, double x, double z) {
        ServerWorld w = p.getServerWorld();
        MobEntity m = (MobEntity) net.minecraft.registry.Registries.ENTITY_TYPE.get(net.minecraft.util.Identifier.of(type)).create(w);
        m.refreshPositionAndAngles(x, GROUND, z, 180, 0);
        Grudge.arrive(p, new Grudge.Foe(type, 3, scars, ways, 0, false, "minecraft:overworld"), m);
        m.setAiDisabled(true);
        m.setBodyYaw(180);
        m.setHeadYaw(180);
        return m;
    }

    private void grudge() {
        scene("one who got away", 20, 18000, p -> {
            Grudge.forget(p);
            Wonder.off = false;
            foe = mob(p, EntityType.ZOMBIE, FX, FZ + 2.4);
            foe.damage(p.getDamageSources().playerAttack(p), 9);
        });
        step("he remembers").ticks(10).server(p -> {
            for (int i = 0; i < 20 && Grudge.of(p).isEmpty(); i++) {
                foe = mob(p, EntityType.ZOMBIE, FX, FZ + 2.4);
                foe.damage(p.getDamageSources().playerAttack(p), 9);
                foe.refreshPositionAndAngles(FX, GROUND, FZ + 30, 0, 0);
                Grudge.settle(p);
            }
            Wonder.off = true;
        }).check(p -> {
            LOG.info("SMOKE grudges: {}", Grudge.of(p));
            return one(p) != null && one(p).scars() == 1 && one(p).ways() == 1;
        });
        step("he comes by himself").ticks(30).server(p -> {
            foe = Grudge.come(p, one(p));
            LOG.info("SMOKE came: {} at {} blocks", foe, foe == null ? -1 : foe.distanceTo(p));
        }).check(p -> foe != null && foe.distanceTo(p) > 10 && foe.getTarget() == p && foe.hasCustomName()).photo();
        scene("face to face", 30, 18000, p -> {
            Grudge.forget(p);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(StatusEffects.NIGHT_VISION, 4000));
            foe = arrive(p, "minecraft:zombie", 3, 5, FX, FZ + 2.1);
        });
        step("scars and a shield").ticks(20).client(() -> mc.player.setPitch(2)).clientCheck(() -> {
            LOG.info("SMOKE scars drawn: {}", Moods.drawn);
            return Moods.scars(foe.getId()) == 3 && Moods.drawn > 0;
        }).photo();
        step("the old way does not work").ticks(4).server(p -> {
            foe.timeUntilRegen = 0;
            had = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE from the front: {}", had - foe.getHealth());
            return had - foe.getHealth() < 4;
        }).photo();
        step("from behind it does").ticks(4).server(p -> {
            foe.setBodyYaw(0);
            foe.setYaw(0);
            foe.setHeadYaw(0);
            foe.timeUntilRegen = 0;
            had = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE from behind: {}", had - foe.getHealth());
            return had - foe.getHealth() > 4;
        });
        step("an arrow surprises him").ticks(4).server(p -> {
            foe.setBodyYaw(180);
            foe.setYaw(180);
            foe.timeUntilRegen = 0;
            net.minecraft.entity.projectile.ArrowEntity a = new net.minecraft.entity.projectile.ArrowEntity(p.getServerWorld(), p, new ItemStack(Items.ARROW), null);
            foe.damage(p.getDamageSources().arrow(a, p), 4);
            foe.timeUntilRegen = 0;
            had = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE after a surprise: {}", had - foe.getHealth());
            return had - foe.getHealth() > 4;
        });
        step("the end of him").ticks(30).server(p -> {
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), 4000);
            foe.timeUntilRegen = 0;
            if (foe.isAlive()) foe.damage(p.getDamageSources().playerAttack(p), 4000);
        }).check(p -> did(p, Path.GRUDGE) && Grudge.of(p).isEmpty() && holds(p, ModItems.ESSENCE) && holds(p, ModItems.CORE) && holds(p, Items.SHIELD)).photo();
        scene("others with scars", 30, 18000, p -> {
            Grudge.forget(p);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(StatusEffects.NIGHT_VISION, 4000));
            int i = 0;
            for (String t : new String[]{"minecraft:skeleton", "minecraft:creeper", "minecraft:spider", "minecraft:pillager", "minecraft:witch"}) arrive(p, t, 1 + i % 3, 1 << i % 4, FX - 4 + 2 * i++, FZ + 3.6);
        });
        step("each its own").ticks(20).photo();
    }

    // ---- Порожні лати ----

    private void suits(ServerPlayerEntity p, int set, double z, boolean lit) {
        dark(p, 8, 4);
        if (lit) p.getServerWorld().setBlockState(new BlockPos((int) FX - 3, GROUND, 6), Blocks.TORCH.getDefaultState());
        suit = Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, z), 180, set, data(p).level);
        if (lit) p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(StatusEffects.NIGHT_VISION, 4000, 0, false, false, false));
        p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
    }

    private void hollow() {
        scene("someone's armor", 20, 18000, p -> suits(p, 1, FZ + 6, true));
        step("it only stands").ticks(40).check(p -> suit.stage() == Hollow.STANDS && suit.lit()).clientCheck(() -> {
            LOG.info("SMOKE shadows drawn: {}", Umbra.drawn);
            return Umbra.drawn > 0;
        }).photo();
        step("up close").ticks(20).server(p -> go(p, FX, GROUND, FZ + 1.2, 0, 14)).photo();
        step("it wakes").ticks(16).server(p -> {
            had = suit.getHealth();
            suit.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> suit.stage() == Hollow.WAKES && suit.getHealth() == had).photo();
        step("hitting iron").ticks(20).server(p -> {
            suit.damage(p.getDamageSources().playerAttack(p), 10);
            suit.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> suit.stage() == Hollow.FIGHTS && suit.getHealth() == had);
        for (Hollow.Trick t : new Hollow.Trick[]{Hollow.Trick.SLASH, Hollow.Trick.SMASH, Hollow.Trick.CHARGE}) {
            step("warned of a " + t).ticks(t.warn - 2).server(p -> {
                p.setHealth(20);
                go(p, FX, GROUND, t == Hollow.Trick.CHARGE ? FZ - 1.5 : FZ + 3.6, 0, 6);
                suit.refreshPositionAndAngles(FX, GROUND, FZ + 6, 180, 0);
                suit.wish(t);
            }).photo();
            step("a " + t).ticks(t == Hollow.Trick.CHARGE ? 26 : 12).check(p -> {
                LOG.info("SMOKE {}: {} left, blocked {}", t, p.getHealth(), suit.trick());
                return p.getHealth() < 20;
            }).photo();
        }
        step("aim lower").ticks(16).server(p -> {
            p.setHealth(20);
            suit.setAiDisabled(true);
            suit.refreshPositionAndAngles(FX, GROUND, FZ + 6, 180, 0);
            Vec3d h = suit.heartAt();
            LOG.info("SMOKE heart at {}, way {}", h, java.util.Arrays.toString(Slant.of(p.getWorld(), suit.getPos(), 1)));
            Vec3d from = h.add(0, 0, -1.7);
            go(p, from.x, GROUND, from.z, 0, 40);
            had = suit.getHealth();
        }).each(p -> aim = suit.heartAt(), () -> face(0, "", 99)).photo();
        step("a sword through the shadow").ticks(6).client(() -> click(0)).check(p -> {
            LOG.info("SMOKE shadow struck: {} then {}", had, suit.getHealth());
            return suit.getHealth() < had - 5 && did(p, Path.HOLLOW);
        }).photo();
        step("a skill on the floor").ticks(24).server(p -> {
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            had = suit.getHealth();
        }).at(14, () -> click(0)).check(p -> {
            LOG.info("SMOKE by the shadow blade: {} then {}, wears {}", had, suit.getHealth(), suit.getEquippedStack(EquipmentSlot.FEET));
            return suit.getHealth() < had;
        }).photo();
        step("pieces fall").ticks(10).server(p -> suit.strike(p, suit.getMaxHealth() * 0.3f, false, null)).check(p -> suit.getEquippedStack(EquipmentSlot.FEET).isEmpty() && suit.isAlive()).photo();
        step("nothing left").ticks(34).server(p -> suit.strike(p, 900, true, null)).check(p -> suit.isRemoved() && holds(p, ModItems.ESSENCE)).photo();
        scene("no light at all", 20, 18000, p -> {
            suits(p, 3, FZ + 4, false);
            suit.rouse(p);
        });
        step("it lives inside").ticks(50).each(p -> p.setHealth(20), () -> {
        }).check(p -> {
            LOG.info("SMOKE in the dark: lit {}, heart {}", suit.lit(), suit.heartAt());
            return !suit.lit() && suit.heartAt() == null;
        }).photo();
        scene("a torch in its way", 20, 18000, p -> {
            ua.shadowself.Rules.set(p, ua.shadowself.Rules.Rule.WITS.ordinal(), 0); // щоб тінь не зривалась, коли перевіряється світло
            suits(p, 0, FZ + 7, true);
            suit.rouse(p);
        });
        step("it puts it out").ticks(300).each(p -> {
            p.setHealth(20);
            if (beatsOf(p) == 40) suit.wish(Hollow.Trick.SNUFF);
        }, () -> {
        }).until(p -> !p.getServerWorld().getBlockState(new BlockPos((int) FX - 3, GROUND, 6)).isOf(Blocks.TORCH)).check(p -> !p.getServerWorld().getBlockState(new BlockPos((int) FX - 3, GROUND, 6)).isOf(Blocks.TORCH)).photo();
        step("a puddle is enough").ticks(40).server(p -> {
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 3, GROUND, 6), Blocks.TORCH.getDefaultState());
            suit.setAiDisabled(false);
            ua.shadowself.Rules.set(p, ua.shadowself.Rules.Rule.WITS.ordinal(), 100);
            had = suit.getHealth();
        }).check(p -> suit.isAlive());
    }

    // ---- Плівки ----

    void rivalFilms() {
        film("fe-sight", 200, null, 18000, p -> {
            data(p).awakened &= ~(1 << 28);
            dark(p, 9, 3);
            for (int x = -8; x <= 8; x++) if (Math.abs(x) > 1) for (int y = 0; y < 5; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + y, 7), Blocks.STONE_BRICKS.getDefaultState());
            mob(p, EntityType.COW, FX + 4, FZ + 9);
            mob(p, EntityType.ZOMBIE, FX - 4, FZ + 10);
            mob(p, EntityType.SPIDER, FX + 0.5, FZ + 11);
        }, () -> {
        }).at(50, () -> remote(p -> act(p, Net.SIGHT))).at(80, () -> hold("w")).at(112, this::hold).each(p -> {
        }, () -> {
            if (mc.player.age % 2 == 0) mc.player.setYaw(mc.player.getYaw() + 0.5f * (float) Math.sin(mc.player.age * 0.05));
        });
        film("fe-slit", 130, new double[]{3.4, 1.8, 0.4, 0, 0.3, 3.6, 2.8, 3.9, 5.4, 0, 0, 7.6, 62}, 3000, p -> {
            data(p).awakened &= ~(1 << 28);
            wall(p, Blocks.CRACKED_STONE_BRICKS.getDefaultState());
            for (int x = -4; x <= 4; x++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND, 8), Blocks.IRON_BARS.getDefaultState().with(Properties.EAST, true).with(Properties.WEST, true), 3);
            for (int x = -4; x <= 4; x++) {
                p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + 1, 8), Blocks.STONE_BRICKS.getDefaultState());
                p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + 2, 4), Blocks.AIR.getDefaultState());
            }
            act(p, Net.FORM);
        }, () -> {
        }).at(26, () -> hold("c")).at(36, () -> hold("cw")).at(100, this::hold);
        film("fe-dread", 200, null, 12700, p -> {
            data(p).flags = 0;
            for (int i = 0; i < 4; i++) {
                MobEntity m = mob(p, EntityType.SKELETON, FX - 3 + 2 * i, FZ + 7 + i % 2);
                m.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                if (i == 2) foe = m;
            }
            act(p, Net.WEAPON + ShadowWeapon.SCYTHE.ordinal());
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            if (t == 40) for (MobEntity m : p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(14), e -> e != foe && e.isAlive())) m.damage(p.getDamageSources().playerAttack(p), 90);
            if (t == 62) {
                foe.setAiDisabled(false);
                Dread.frighten(p, foe.getPos());
            }
            aim = foe.getPos();
        }, () -> face(1.2, "", 0)).at(34, () -> remote(p -> use(p, Skill.REAP)));
        film("fe-grudge", 270, null, 12200, p -> {
            Grudge.forget(p);
            foe = arrive(p, "minecraft:zombie", 3, 1, FX, FZ + 9);
            foe.setAiDisabled(false);
            foe.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60);
            foe.setHealth(foe.getMaxHealth());
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
        }, () -> {
        }).each(p -> {
            p.setHealth(20);
            aim = foe.getPos();
        }, () -> face(1.4, "", 0)).at(110, () -> click(0)).at(128, () -> click(0)).at(146, () -> click(0)).at(186, () -> remote(p -> use(p, Skill.BLADE_WAVE))).at(200, () -> click(0)).at(216, () -> click(0)).at(232, () -> click(0));
        step("forgiven").ticks(5).server(Grudge::forget);
        film("fe-hollow", 310, null, 18000, p -> {
            suits(p, 1, FZ + 7, true);
            p.getServerWorld().setBlockState(new BlockPos((int) FX + 4, GROUND, 9), Blocks.TORCH.getDefaultState());
        }, () -> {
        }).each(p -> {
            int t = beatsOf(p);
            p.setHealth(20);
            if (t == 70) suit.rouse(p);
            if (t > 100 && t < 118) suit.wish(Hollow.Trick.SMASH);
            Vec3d h = suit.heartAt();
            aim = t < 120 || h == null ? suit.getPos().add(0, 1.1, 0) : h;
            if (t > 150 && t % 26 == 0 && suit.isAlive() && h != null) suit.strike(p, suit.getMaxHealth() * 0.15f, true, h);
        }, () -> face(0, "", 0)).at(176, () -> click(0)).at(202, () -> click(0)).at(228, () -> click(0)).at(254, () -> click(0)).at(280, () -> click(0)).at(306, () -> click(0));
        film("fe-dark", 180, null, 18000, p -> suits(p, 3, FZ + 6, true), () -> {
        }).each(p -> {
            int t = beatsOf(p);
            p.setHealth(20);
            if (t == 20) suit.rouse(p);
            if (t == 60) p.getServerWorld().breakBlock(new BlockPos((int) FX - 3, GROUND, 6), false);
            aim = suit.getPos().add(0, 1.2, 0);
        }, () -> face(0, "", 0));
        step("the last film is over").ticks(10).server(p -> {
            clean(p, 80);
            bare(p, 22);
            data(p).flags = 0;
        }).check(p -> true);
    }

    static boolean seeps(Block b) {
        return Seep.kind(b.getDefaultState()) > 0;
    }

    static Entity any(ServerPlayerEntity p, EntityType<?> t) {
        for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(30), e -> e.getType() == t)) return e;
        return null;
    }
}
