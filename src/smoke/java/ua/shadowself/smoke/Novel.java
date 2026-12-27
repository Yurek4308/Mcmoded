package ua.shadowself.smoke;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.AbyssEcho;
import ua.shadowself.AbyssLand;
import ua.shadowself.Curios;
import ua.shadowself.Eclipse;
import ua.shadowself.Fair;
import ua.shadowself.FairGood;
import ua.shadowself.FairStall;
import ua.shadowself.HouseCandle;
import ua.shadowself.LooseShade;
import ua.shadowself.Lore;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.Saga;
import ua.shadowself.ShadeCat;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Album;
import ua.shadowself.client.Chronicle;
import ua.shadowself.client.Market;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.Snap;
import ua.shadowself.client.Tally;

import java.util.List;

/** Новини 3.2.0: сторінка гравця в літописі, затемнення, ярмарок загублених і нічне господарство. */
public class Novel extends Living {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final int FX = -390, FZ = 160;
    static final BlockPos CANDLE = new BlockPos(FX, GROUND, FZ);
    private int shots, dead;
    private long clock;

    static void use(ServerPlayerEntity p, Item item) {
        p.getInventory().selectedSlot = 0;
        ItemStack s = p.getMainHandStack().isOf(item) ? p.getMainHandStack() : new ItemStack(item);
        p.setStackInHand(Hand.MAIN_HAND, s);
        p.getItemCooldownManager().remove(item);
        p.interactionManager.interactItem(p, p.getServerWorld(), s, Hand.MAIN_HAND);
    }

    private static boolean wrote(ServerPlayerEntity p, Saga.Deed d) {
        return Saga.get(p).has(d);
    }

    // ---- Твоя сторінка ----

    void saga() {
        ready("saga", ShadowWeapon.SWORD, 50, FX + 0.5, FZ - 12.5);
        step("the first page").ticks(90).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.getServerWorld().setTimeOfDay(11800);
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            Saga.get(p).pages.clear();
            Saga.write(p, Saga.Deed.BEGIN, null, null);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            shots = Snap.taken();
        }).check(p -> wrote(p, Saga.Deed.BEGIN)).clientCheck(() -> {
            LOG.info("SMOKE saga: {} pages on the client, {} shots taken, screen {}x{}", Album.pages().size(), Snap.taken() - shots, mc.getFramebuffer().textureWidth, mc.getFramebuffer().textureHeight);
            return Snap.taken() > shots && !Album.pages().isEmpty() && mc.options.getPerspective() == Perspective.FIRST_PERSON;
        }).photo();
        step("a moment on request").ticks(90).client(() -> ClientPlayNetworking.send(new Net.Leaf(0, 2))).check(p -> wrote(p, Saga.Deed.MOMENT));
        step("how the hero stands").ticks(20).client(() -> view(Perspective.THIRD_PERSON_FRONT)).photo();
        step("a boss falls").ticks(90).server(p -> {
            var foe = EntityType.ELDER_GUARDIAN.create(p.getServerWorld());
            foe.setAiDisabled(true);
            foe.refreshPositionAndAngles(p.getX(), GROUND, p.getZ() + 6, 180, 0);
            p.getServerWorld().spawnEntity(foe);
            foe.damage(p.getDamageSources().playerAttack(p), 1000);
        }).check(p -> wrote(p, Saga.Deed.GUARDIAN));
        step("the first death").ticks(60).client(() -> view(Perspective.FIRST_PERSON)).server(p -> {
            dead = p.getId();
            p.getAbilities().invulnerable = false;
            p.damage(p.getDamageSources().fall(), 5000);
        }).check(p -> true);
        step("and back").ticks(140).client(() -> {
            if (mc.player.isDead() || mc.currentScreen instanceof net.minecraft.client.gui.screen.DeathScreen) mc.player.requestRespawn();
        }).check(p -> {
            LOG.info("SMOKE after death: alive {}, wrote {}", p.isAlive(), Saga.get(p).pages.stream().map(Saga.Entry::deed).toList());
            return p.isAlive() && wrote(p, Saga.Deed.DEATH);
        }).clientCheck(() -> {
            if (mc.player.age >= 0 && Snap.taken() < 0) return false;
            int there = Saga.get(mc.getServer().getPlayerManager().getPlayerList().get(0)).pages.size();
            LOG.info("SMOKE pages: {} here, {} there", Album.pages().stream().map(Saga.Entry::deed).toList(), there);
            return Album.pages().size() >= there;
        });
        step("pictures on disk").ticks(5).server(this::home).check(p -> {
            java.nio.file.Path at = p.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT).resolve("shadowself/saga/" + p.getUuidAsString());
            String[] f = at.toFile().list();
            LOG.info("SMOKE pictures: {}", f == null ? "none" : List.of(f));
            return f != null && f.length >= 4;
        });
        step("my part of the book").ticks(40).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_8, 0, 0);
            Chronicle.show(Lore.Part.MINE);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen && Chronicle.mine() < 0).photo();
        for (Saga.Deed d : new Saga.Deed[]{Saga.Deed.BEGIN, Saga.Deed.GUARDIAN, Saga.Deed.DEATH, Saga.Deed.MOMENT}) {
            step("page " + d.id()).ticks(70).client(() -> {
                for (Saga.Entry e : Album.pages()) if (e.kind() == d) Chronicle.show(e);
            }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen && Chronicle.mine() >= 0).photo();
        }
        step("the contents of it all").ticks(30).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_UP, 0, 0)).photo();
        for (Lore.Page g : new Lore.Page[]{Lore.Page.ECLIPSE, Lore.Page.FAIR, Lore.Page.CHORES}) {
            step("chronicle " + g.id()).ticks(200).server(p -> {
                Lore.get(p).open &= ~(1L << g.ordinal());
                Lore.get(p).read &= ~(1L << g.ordinal());
                Lore.open(p, g);
            }).at(20, () -> Chronicle.show(g)).clientCheck(() -> Chronicle.isRead(g)).photo();
        }
        step("tear it out").ticks(30).client(() -> {
            mc.setScreen(null);
            for (Saga.Entry e : List.copyOf(Album.pages())) if (e.kind() == Saga.Deed.MOMENT) ClientPlayNetworking.send(new Net.Leaf(e.id(), 1));
        }).check(p -> !wrote(p, Saga.Deed.MOMENT)).clientCheck(() -> Album.pages().stream().noneMatch(e -> e.kind() == Saga.Deed.MOMENT));
    }

    // ---- Затемнення ----

    private static int shades(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(LooseShade.class, p.getBoundingBox().expand(60), e -> !e.going()).size();
    }

    private void herd(ServerPlayerEntity p, double x, double z) {
        ServerWorld w = p.getServerWorld();
        EntityType<?>[] all = {EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN, EntityType.VILLAGER, EntityType.HORSE, EntityType.ZOMBIE, EntityType.SPIDER, EntityType.CREEPER, EntityType.COW, EntityType.SHEEP, EntityType.WOLF};
        for (int i = 0; i < all.length; i++) {
            double a = i * 0.52 - 1.4;
            if (!(all[i].create(w) instanceof MobEntity m)) continue;
            m.refreshPositionAndAngles(x + Math.sin(a) * (7 + i % 3 * 2), GROUND, z + Math.cos(a) * (7 + i % 3 * 2), i * 40, 0);
            m.setPersistent();
            if (i == 9) m.setBaby(true);
            m.addCommandTag("smoke");
            m.setOnGround(true);
            w.spawnEntity(m);
        }
    }

    private static void clean(ServerPlayerEntity p) {
        for (var e : p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(90), e -> e.getCommandTags().contains("smoke") || e instanceof LooseShade)) e.discard();
        for (var e : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(90), e -> true)) e.discard();
    }

    private void clockwork(boolean on) {
        step(on ? "time flows" : "time stands").ticks(2).server(p -> p.getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(on, p.getServer()));
    }

    void eclipse() {
        ready("eclipse", ShadowWeapon.SWORD, 50, FX + 0.5, FZ - 12.5);
        clockwork(true);
        step("an eye for the sun").ticks(60).server(p -> {
            p.changeGameMode(GameMode.CREATIVE);
            p.getServerWorld().setTimeOfDay(4 * 24000 + 1500);
            clean(p);
            herd(p, p.getX(), p.getZ());
            use(p, Curios.EYE);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setYaw(-90);
            mc.player.setPitch(-32);
        }).check(p -> {
            LOG.info("SMOKE eclipse: depth {}", Eclipse.depth(p.getServerWorld(), 0));
            return Eclipse.depth(p.getServerWorld(), 0) > 0;
        });
        double[] at = {0.35, 0.72, 0.925};
        for (double k : at) step("the sun at " + (int) (k * 100)).ticks(34).server(p -> {
            ServerWorld w = p.getServerWorld();
            while (Eclipse.depth(w, 0) < k) w.setTimeOfDay(w.getTimeOfDay() + 10);
        }).client(this::sunward).clientCheck(() -> Math.abs(Eclipse.depth(mc.world, 0) - k) < 0.06).photo();
        step("the black sun").ticks(40).server(p -> {
            ServerWorld w = p.getServerWorld();
            while (Eclipse.depth(w, 0) < 1) w.setTimeOfDay(w.getTimeOfDay() + 10);
        }).client(this::sunward).check(p -> {
            LOG.info("SMOKE black: dark {}, day {}, page {}, step {}", Eclipse.dark(p.getServerWorld()), p.getServerWorld().isDay(), wrote(p, Saga.Deed.ECLIPSE), Path.ECLIPSE.in(data(p).path));
            return Eclipse.dark(p.getServerWorld()) && !p.getServerWorld().isDay() && Path.ECLIPSE.in(data(p).path) && Lore.Page.ECLIPSE.in(Lore.get(p).open);
        }).photo();
        step("shadows tear loose").ticks(400).client(() -> {
            mc.player.setYaw(0);
            mc.player.setPitch(8);
        }).until(p -> shades(p) >= 7).check(p -> {
            LOG.info("SMOKE loose: {}", p.getServerWorld().getEntitiesByClass(LooseShade.class, p.getBoundingBox().expand(60), e -> true).stream().map(e -> e.kind() + (e.wild() ? " wild" : "")).toList());
            return shades(p) >= 7 && wrote(p, Saga.Deed.ECLIPSE);
        }).photo();
        step("they walk").ticks(60).client(() -> mc.player.setYaw(40)).check(p -> shades(p) >= 5).photo();
        step("let one go").ticks(40).server(p -> {
            LooseShade s = p.getServerWorld().getEntitiesByClass(LooseShade.class, p.getBoundingBox().expand(60), e -> !e.wild() && !e.going()).get(0);
            go(p.getServerWorld(), p, s.getX() + 1.5, s.getZ());
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.getInventory().clear();
            p.interact(s, Hand.MAIN_HAND);
        }).check(p -> {
            int n = p.getInventory().count(Curios.SCRAP) + p.getServerWorld().getEntitiesByClass(net.minecraft.entity.ItemEntity.class, p.getBoundingBox().expand(8), e -> e.getStack().isOf(Curios.SCRAP)).size();
            LOG.info("SMOKE let go: {} scraps", n);
            return n > 0;
        });
        step("the wild ones bite").ticks(500).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            LooseShade s = p.getServerWorld().getEntitiesByClass(LooseShade.class, p.getBoundingBox().expand(60), e -> e.wild() && !e.going()).stream().findFirst().orElse(null);
            LOG.info("SMOKE wild: {} at {}, me at {}", s == null ? "none" : s.kind(), s == null ? "" : s.getPos(), p.getPos());
            if (s != null) go(p.getServerWorld(), p, s.getX() + 5, s.getZ()); // здалеку вона могла й не помітити
        }).until(p -> p.getHealth() < p.getMaxHealth()).check(p -> {
            LOG.info("SMOKE wild: health {}", p.getHealth());
            return p.getHealth() < p.getMaxHealth();
        });
        step("no sleep under it").ticks(5).check(p -> net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents.ALLOW_SLEEPING.invoker().allowSleep(p, p.getBlockPos()) != null);
        step("the sun comes back").ticks(700).server(p -> {
            p.changeGameMode(GameMode.CREATIVE);
            ServerWorld w = p.getServerWorld();
            while (Eclipse.depth(w, 0) >= 0.5) w.setTimeOfDay(w.getTimeOfDay() + 20);
        }).until(p -> shades(p) == 0).check(p -> {
            LOG.info("SMOKE they went home: {} left", shades(p));
            return shades(p) == 0;
        });
        step("an ordinary noon").ticks(20).server(p -> {
            Eclipse.stop(p.getServer());
            p.getServerWorld().setTimeOfDay(6000);
            clean(p);
        }).check(p -> !Eclipse.dark(p.getServerWorld())).clientCheck(() -> Eclipse.depth(mc.world, 0) == 0);
        clockwork(false);
    }

    private void go(ServerWorld w, ServerPlayerEntity p, double x, double z) {
        p.teleport(w, x, GROUND, z, p.getYaw(), p.getPitch());
        p.setVelocity(Vec3d.ZERO);
    }

    /** Глянути просто на сонце. */
    private void sunward() {
        float a = mc.world.getSkyAngle(1) * 360, up = 90 - a; // від зеніту на схід
        if (a > 180) {
            mc.player.setYaw(-90);
            mc.player.setPitch(-(a - 270) + 8);
        } else {
            mc.player.setYaw(90);
            mc.player.setPitch(-up + 8);
        }
    }

    // ---- Ярмарок ----

    void face(ServerPlayerEntity p, int stall, double far) {
        Vec3d s = Fair.stall(stall);
        double k = 1 - far / Math.hypot(s.x - 0.5, s.z - 0.5), x = 0.5 + (s.x - 0.5) * k, z = 0.5 + (s.z - 0.5) * k;
        go(p, x, s.y, z, (float) Math.toDegrees(Math.atan2(-(s.x - x), s.z - z)), 14);
    }

    static FairGood good(int place) {
        for (FairGood g : Fair.cram()) if (g.place() == place) return g;
        return null;
    }

    void fair() {
        descend("fair");
        step("lanterns on the dock").ticks(200).server(p -> {
            Fair.call(p.getServer());
            go(p, 0.5, AbyssLand.DOCK + 1, 13.5, 180, 4);
        }).until(p -> Fair.cram().size() == Fair.ALL && Fair.cram().get(0).age > 60).check(p -> {
            int tents = p.getServerWorld().getEntitiesByClass(FairStall.class, p.getBoundingBox().expand(60), e -> true).size(), folk = p.getServerWorld().getEntitiesByClass(AbyssEcho.class, p.getBoundingBox().expand(60), e -> e.who().folk()).size();
            LOG.info("SMOKE fair: {} stalls, {} goods, {} folk", tents, Fair.cram().size(), folk);
            return tents == Fair.STALLS && Fair.cram().size() == Fair.ALL && folk >= Fair.STALLS + 25;
        }).photo();
        for (int i = 0; i < Fair.STALLS; i++) {
            int k = i;
            step("stall " + i).ticks(60).server(p -> face(p, k, 4.2)).check(p -> p.getHealth() > 0).photo();
        }
        step("too poor").ticks(20).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            face(p, 1, 3.6);
            p.interact(good(3), Hand.MAIN_HAND);
        }).check(p -> p.getInventory().count(Curios.MASK) == 0);
        step("eyes on the goods").ticks(30).server(p -> {
            p.getInventory().insertStack(new ItemStack(Curios.SCRAP, 6));
            p.getInventory().insertStack(new ItemStack(Items.WHITE_WOOL, 12));
        }).each(p -> {
        }, () -> aim(3)).clientCheck(() -> {
            LOG.info("SMOKE market: looking at {}", Market.current() == null ? null : Market.current().good());
            return Market.current() != null && Market.current().place() == 3;
        }).photo();
        step("a bargain").ticks(30).client(() -> click(1)).each(p -> {
        }, () -> aim(3)).check(p -> {
            LOG.info("SMOKE bargain: mask {}, scraps {}, wool {}", p.getInventory().count(Curios.MASK), p.getInventory().count(Curios.SCRAP), p.getInventory().count(Items.WHITE_WOOL));
            return p.getInventory().count(Curios.MASK) == 1 && p.getInventory().count(Curios.SCRAP) == 0 && wrote(p, Saga.Deed.FAIR) && Path.FAIR.in(data(p).path) && Lore.Page.FAIR.in(Lore.get(p).open);
        }).clientCheck(() -> Market.taken(3)).photo();
        step("only once").ticks(10).server(p -> {
            p.getInventory().insertStack(new ItemStack(Curios.SCRAP, 6));
            p.getInventory().insertStack(new ItemStack(Items.WHITE_WOOL, 12));
            p.interact(good(3), Hand.MAIN_HAND);
        }).check(p -> p.getInventory().count(Curios.MASK) == 1 && p.getInventory().count(Curios.SCRAP) == 6);
        step("a mask makes it cheaper").ticks(20).server(p -> {
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Curios.MASK));
            p.getInventory().clear();
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Curios.MASK));
            p.getInventory().insertStack(new ItemStack(Items.COOKIE, 12));
            p.getInventory().insertStack(new ItemStack(Curios.SCRAP, 3));
            face(p, 5, 3.4);
            p.interact(good(15), Hand.MAIN_HAND);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_FRONT);
            mc.player.setPitch(6);
        }).check(p -> p.getInventory().count(Curios.BELL) == 1 && p.getInventory().count(Items.COOKIE) == 0).photo();
        step("guests walk about").ticks(200).server(p -> {
            p.changeGameMode(GameMode.SPECTATOR);
            go(p, 0.5, AbyssLand.DOCK + 6, 11, 180, 28);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
        }).check(p -> p.getHealth() > 0).photo();
        step("the fair is over").ticks(60).server(p -> {
            Fair.end(p.getServer());
            p.changeGameMode(GameMode.SURVIVAL);
        }).client(() -> mc.options.hudHidden = false).check(p -> p.getServerWorld().getEntitiesByClass(FairStall.class, p.getBoundingBox().expand(60), e -> true).isEmpty() && p.getServerWorld().getEntitiesByClass(FairGood.class, p.getBoundingBox().expand(60), e -> true).isEmpty());
        leaveAbyss();
    }

    /** Навести приціл на крам. */
    void aim(int place) {
        for (var e : mc.world.getEntities()) if (e instanceof FairGood g && g.place() == place) {
            Vec3d to = g.getPos().add(0, 0.25, 0).subtract(mc.player.getEyePos());
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
        }
    }

    // ---- Господарство ----

    static void farm(ServerWorld w) {
        BlockPos o = CANDLE;
        for (int x = -14; x <= 14; x++) for (int z = -10; z <= 14; z++) for (int y = 0; y < 6; y++) w.setBlockState(o.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
        for (int x = -14; x <= 14; x++) for (int z = -10; z <= 14; z++) w.setBlockState(o.add(x, -1, z), Blocks.GRASS_BLOCK.getDefaultState(), 2);
        for (int x = 3; x <= 9; x++) for (int z = 2; z <= 8; z++) {
            boolean water = x == 6;
            w.setBlockState(o.add(x, -1, z), (water ? Blocks.WATER : Blocks.FARMLAND).getDefaultState(), 2);
            if (!water) {
                Block crop = x < 6 ? Blocks.WHEAT : Blocks.CARROTS;
                w.setBlockState(o.add(x, 0, z), ((CropBlock) crop).withAge(7), 2);
            }
        }
        w.setBlockState(o.add(-2, 0, -1), Blocks.CHEST.getDefaultState(), 3);
        w.setBlockState(o.add(2, 0, -1), Blocks.BARREL.getDefaultState(), 3);
        for (int i = 0; i < 4; i++) {
            w.setBlockState(o.add(-6 + i, -3, 4), Blocks.IRON_ORE.getDefaultState(), 2);
            w.setBlockState(o.add(-6 + i, -4, 5), Blocks.DEEPSLATE_DIAMOND_ORE.getDefaultState(), 2);
            w.setBlockState(o.add(-6 + i, -3, 6), Blocks.COAL_ORE.getDefaultState(), 2);
        }
        w.setBlockState(o.add(0, 0, -5), Blocks.PURPLE_BED.getDefaultState().with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.FOOT).with(net.minecraft.block.HorizontalFacingBlock.FACING, Direction.NORTH), 2);
        w.setBlockState(o.add(0, 0, -6), Blocks.PURPLE_BED.getDefaultState().with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD).with(net.minecraft.block.HorizontalFacingBlock.FACING, Direction.NORTH), 2);
        w.setBlockState(o.add(-4, 0, -1), Blocks.LANTERN.getDefaultState());
        w.setBlockState(o.add(4, 0, 0), Blocks.LANTERN.getDefaultState());
    }

    private static int stored(ServerWorld w, Item item) {
        int n = 0;
        for (BlockPos at : new BlockPos[]{CANDLE.add(-2, 0, -1), CANDLE.add(2, 0, -1)}) if (w.getBlockEntity(at) instanceof Inventory in) n += in.count(item);
        return n;
    }

    private static int count(ServerWorld w, Block b, int age) {
        int n = 0;
        for (BlockPos at : BlockPos.iterate(CANDLE.add(-14, -8, -10), CANDLE.add(14, 1, 14))) if (w.getBlockState(at).isOf(b) && (age < 0 || w.getBlockState(at).get(CropBlock.AGE) == age)) n++;
        return n;
    }

    private static int helpers(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(AbyssEcho.class, p.getBoundingBox().expand(40), e -> e.who() == AbyssEcho.Who.HELPER).size();
    }

    void chores() {
        ready("chores", ShadowWeapon.SWORD, 50, FX + 0.5, FZ + 3.5);
        step("a farm and a candle").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.changeGameMode(GameMode.SURVIVAL);
            clean(p);
            farm(w);
            w.setTimeOfDay(5 * 24000 + 6000);
            for (int i = 0; i < 2; i++) {
                SheepEntity s = EntityType.SHEEP.create(w);
                s.refreshPositionAndAngles(FX - 7.5 + i * 2, GROUND, FZ + 8.5, 0, 0);
                s.setAiDisabled(true);
                s.setPersistent();
                s.addCommandTag("smoke");
                w.spawnEntity(s);
            }
            p.getInventory().clear();
            p.getInventory().selectedSlot = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(HouseCandle.ITEM));
            p.interactionManager.interactBlock(p, w, p.getMainHandStack(), Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofBottomCenter(CANDLE), Direction.UP, CANDLE.down(), false));
            LOG.info("SMOKE farm: {} wheat, {} carrots, {} iron, {} diamond", count(w, Blocks.WHEAT, 7), count(w, Blocks.CARROTS, 7), count(w, Blocks.IRON_ORE, -1), count(w, Blocks.DEEPSLATE_DIAMOND_ORE, -1));
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> p.getServerWorld().getBlockState(CANDLE).isOf(HouseCandle.BLOCK) && helpers(p) == 0);
        step("night falls").ticks(260).server(p -> {
            p.getServerWorld().setTimeOfDay(5 * 24000 + 13400);
            p.setHealth(p.getMaxHealth());
            p.changeGameMode(GameMode.CREATIVE);
            p.teleport(p.getServerWorld(), FX - 1.5, GROUND + 3, FZ + 14.5, 200, 28);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
        }).check(p -> {
            LOG.info("SMOKE night shift: {} helpers", helpers(p));
            return helpers(p) >= 4;
        }).photo();
        for (int i = 0; i < 3; i++) step("they work " + i).ticks(160).check(p -> helpers(p) >= 3).photo();
        step("something is in the chests").ticks(1500).until(p -> stored(p.getServerWorld(), Items.WHEAT) > 0 && stored(p.getServerWorld(), Items.RAW_IRON) + stored(p.getServerWorld(), Items.DIAMOND) + stored(p.getServerWorld(), Items.COAL) > 0).check(p -> {
            ServerWorld w = p.getServerWorld();
            LOG.info("SMOKE so far: wheat {}, iron {}, diamonds {}, coal {}; replanted {}", stored(w, Items.WHEAT), stored(w, Items.RAW_IRON), stored(w, Items.DIAMOND), stored(w, Items.COAL), count(w, Blocks.WHEAT, 0));
            return stored(w, Items.WHEAT) > 0 && count(w, Blocks.WHEAT, 0) > 0;
        }).photo();
        clockwork(true);
        step("asleep").ticks(300).server(p -> {
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            p.changeGameMode(GameMode.SURVIVAL);
            p.teleport(p.getServerWorld(), FX + 1.5, GROUND, FZ - 4.5, 0, 0);
            for (var m : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.HostileEntity.class, p.getBoundingBox().expand(20), e -> true)) m.discard();
            clock = p.getServerWorld().getTimeOfDay();
            LOG.info("SMOKE to bed: {}", p.trySleep(CANDLE.add(0, 0, -6)));
        }).until(p -> !p.isSleeping() && p.getServerWorld().getTimeOfDay() > clock + 2000 && p.age % 60 == 59).check(p -> {
            LOG.info("SMOKE morning at {} (slept at {})", p.getServerWorld().getTimeOfDay() % 24000, clock % 24000);
            return p.getServerWorld().getTimeOfDay() > clock + 2000;
        });
        step("the morning note").ticks(60).server(p -> p.teleport(p.getServerWorld(), FX + 0.5, GROUND, FZ + 5.5, 180, 12)).check(p -> {
            ServerWorld w = p.getServerWorld();
            LOG.info("SMOKE morning: wheat {}, carrots {}, seeds {}, wool {}, iron {} (ore left {}), diamonds {} (ore left {}); ripe left {}", stored(w, Items.WHEAT), stored(w, Items.CARROT), stored(w, Items.WHEAT_SEEDS), stored(w, Items.WHITE_WOOL), stored(w, Items.RAW_IRON), count(w, Blocks.IRON_ORE, -1), stored(w, Items.DIAMOND), count(w, Blocks.DEEPSLATE_DIAMOND_ORE, -1), count(w, Blocks.WHEAT, 7));
            return stored(w, Items.WHEAT) >= 21 && stored(w, Items.CARROT) >= 21 && count(w, Blocks.WHEAT, 7) == 0 && count(w, Blocks.IRON_ORE, -1) == 0 && stored(w, Items.RAW_IRON) >= 4 && stored(w, Items.DIAMOND) >= 4 && Path.CANDLE.in(data(p).path) && wrote(p, Saga.Deed.CHORES) && helpers(p) == 0;
        }).clientCheck(() -> {
            LOG.info("SMOKE note: {} rows", Tally.rows());
            return Tally.rows() >= 4;
        }).photo();
        clockwork(false);
        step("put it out").ticks(60).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            for (int i = 0; i < 3; i++) p.interactionManager.interactBlock(p, w, ItemStack.EMPTY, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(CANDLE), Direction.UP, CANDLE, false));
            w.setTimeOfDay(6 * 24000 + 14000);
        }).check(p -> p.getServerWorld().getBlockState(CANDLE).get(HouseCandle.JOB) == 3 && helpers(p) == 0);
    }

    // ---- Дивні речі ----

    void curios() {
        ready("curios", ShadowWeapon.SWORD, 50, FX + 0.5, FZ - 12.5);
        step("a cat in a bell").ticks(60).server(p -> {
            p.getServerWorld().setTimeOfDay(6000);
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            use(p, Curios.BELL);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setYaw(0);
            mc.player.setPitch(30);
        }).check(p -> {
            List<ShadeCat> c = p.getServerWorld().getEntitiesByClass(ShadeCat.class, p.getBoundingBox().expand(12), e -> true);
            LOG.info("SMOKE cat: {}, bell left {}", c.size(), p.getInventory().count(Curios.BELL));
            return c.size() == 1 && c.get(0).isOwner(p) && p.getInventory().count(Curios.BELL) == 0;
        }).photo();
        step("it cannot be killed").ticks(20).server(p -> p.getServerWorld().getEntitiesByClass(ShadeCat.class, p.getBoundingBox().expand(12), e -> true).get(0).damage(p.getDamageSources().generic(), 500)).check(p -> p.getServerWorld().getEntitiesByClass(ShadeCat.class, p.getBoundingBox().expand(12), e -> e.isAlive()).size() == 1);
        step("back into the bell").ticks(20).server(p -> {
            p.setSneaking(true);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.interact(p.getServerWorld().getEntitiesByClass(ShadeCat.class, p.getBoundingBox().expand(12), e -> true).get(0), Hand.MAIN_HAND);
            p.setSneaking(false);
        }).check(p -> p.getInventory().count(Curios.BELL) == 1 && p.getServerWorld().getEntitiesByClass(ShadeCat.class, p.getBoundingBox().expand(12), e -> true).isEmpty());
        step("stand here a while").ticks(140).server(p -> p.setHealth(16)).check(p -> true);
        step("and walk away").ticks(100).server(p -> {
            p.setHealth(6);
            p.teleport(p.getServerWorld(), FX + 20.5, GROUND, FZ - 12.5, 0, 0);
        });
        step("a step into yesterday").ticks(30).server(p -> use(p, Curios.YESTERDAY)).check(p -> {
            LOG.info("SMOKE yesterday: at {}, health {}", p.getPos(), p.getHealth());
            return Math.abs(p.getX() - FX - 0.5) < 4 && p.getHealth() >= 15;
        });
        step("nobody hears me").ticks(40).server(p -> {
            var z = EntityType.HUSK.create(p.getServerWorld());
            z.refreshPositionAndAngles(p.getX(), GROUND, p.getZ() + 8, 180, 0);
            z.addCommandTag("smoke");
            p.getServerWorld().spawnEntity(z);
            z.setTarget(p);
            use(p, Curios.HUSH);
        }).check(p -> Curios.quiet(p) && p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class, p.getBoundingBox().expand(12), e -> e.getTarget() == p).isEmpty());
        step("the shell").ticks(20).server(p -> {
            clean(p);
            use(p, Curios.SHELL);
        });
        step("darkness in the hand").ticks(20).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Curios.LANTERN));
        }).check(p -> ua.shadowself.ShadowLogic.isDark(p));
        step("moths in a jar and a face").ticks(60).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = -1; i <= 1; i++) w.setBlockState(p.getBlockPos().add(i * 2, 0, 3), i == 0 ? HouseCandle.BLOCK.getDefaultState() : Curios.JAR.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Curios.MASK));
        }).client(() -> {
            mc.player.setYaw(0);
            mc.player.setPitch(24);
        }).photo();
        step("a face from the front").ticks(30).client(() -> {
            view(Perspective.THIRD_PERSON_FRONT);
            mc.player.setPitch(4);
        }).photo();
        step("all in the bag").ticks(20).server(p -> {
            p.getInventory().clear();
            for (Item i : new Item[]{Curios.SCRAP, Curios.EYE, Curios.BELL, Curios.LANTERN, Curios.YESTERDAY, Curios.HUSH, Curios.SHELL, Curios.MASK, Curios.JAR_ITEM, HouseCandle.ITEM}) p.getInventory().insertStack(new ItemStack(i));
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player));
        }).photo();
        step("closed").ticks(5).client(() -> mc.setScreen(null)).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = -1; i <= 1; i++) w.setBlockState(p.getBlockPos().add(i * 2, 0, 3), Blocks.AIR.getDefaultState());
            p.getInventory().clear();
            p.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        });
    }

    void news() {
        vigil();
        saga();
        eclipse();
        fair();
        chores();
        curios();
    }

    // ---- Плівки ----

    int beat;

    /** Камера пливе від точки до точки й дивиться туди, куди сказано; t - від 0 до 1. */
    void glide(int all, Vec3d from, Vec3d to, Vec3d look0, Vec3d look1) {
        double t = Math.min(1, beat++ / (double) all);
        t = t * t * (3 - 2 * t);
        Vec3d eye = from.lerp(to, t), at = look0.lerp(look1, t).subtract(eye);
        mc.player.setPosition(eye.x, eye.y - mc.player.getStandingEyeHeight(), eye.z);
        mc.player.setVelocity(Vec3d.ZERO);
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-at.x, at.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(at.y, at.horizontalLength())));
    }

    private void tree(ServerWorld w, BlockPos at, Block log, Block leaf, int high) {
        for (int y = 0; y < high; y++) w.setBlockState(at.up(y), log.getDefaultState(), 2);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = high - 2; y <= high + 1; y++) {
            int far = Math.abs(x) + Math.abs(z);
            if (far < (y > high ? 2 : y == high ? 3 : 4) && w.getBlockState(at.add(x, y, z)).isAir()) w.setBlockState(at.add(x, y, z), leaf.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true), 2);
        }
    }

    private static final BlockPos MEADOW = new BlockPos(-390, GROUND, 220);

    /** Галявина з деревами, травою й камінням, щоб було де чорніти сонцю. */
    private void meadow(ServerWorld w) {
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 700; i++) {
            BlockPos at = MEADOW.add(r.nextInt(70) - 35, 0, r.nextInt(70) - 35);
            if (w.getBlockState(at).isAir() && at.getSquaredDistance(MEADOW) > 6) w.setBlockState(at, (r.nextInt(9) == 0 ? r.nextBoolean() ? Blocks.CORNFLOWER : Blocks.OXEYE_DAISY : r.nextInt(3) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).getDefaultState(), 2);
        }
        for (int[] t : new int[][]{{14, -6, 6}, {17, 4, 7}, {12, 12, 5}, {-13, 9, 6}, {-9, -14, 7}, {20, -14, 6}, {24, 8, 8}, {27, -3, 7}, {5, 19, 6}, {-18, -4, 6}, {30, 14, 7}, {-22, 14, 6}, {-3, 26, 7}, {9, -22, 6}}) tree(w, MEADOW.add(t[0], 0, t[1]), t[2] % 2 == 0 ? Blocks.OAK_LOG : Blocks.BIRCH_LOG, t[2] % 2 == 0 ? Blocks.OAK_LEAVES : Blocks.BIRCH_LEAVES, t[2]);
    }

    private void cattle(ServerPlayerEntity p, boolean still) {
        ServerWorld w = p.getServerWorld();
        Object[][] all = {{EntityType.COW, 0.0, 0.0, 60}, {EntityType.SHEEP, 2.6, 1.4, 120}, {EntityType.PIG, -2.4, 1.8, -40}, {EntityType.HORSE, 0.8, 4.2, 100}, {EntityType.CHICKEN, -1.1, -1.6, 20}};
        for (Object[] a : all) {
            MobEntity m = (MobEntity) ((EntityType<?>) a[0]).create(w);
            m.refreshPositionAndAngles(MEADOW.getX() + 0.5 + (double) a[1], GROUND, MEADOW.getZ() + 0.5 + (double) a[2], (int) a[3], 0);
            m.bodyYaw = m.headYaw = (int) a[3];
            m.setAiDisabled(still);
            m.setPersistent();
            m.setOnGround(true);
            m.addCommandTag("smoke");
            w.spawnEntity(m);
        }
    }

    private long sunAt() {
        return 4 * 24000 + 1560 + Math.min(1500, 220 + beat * 9L);
    }

    void newsFilms() {
        vigil();
        ready("films", ShadowWeapon.SWORD, 50, MEADOW.getX() + 0.5, MEADOW.getZ() + 0.5);
        step("a meadow").ticks(120).server(p -> {
            ServerWorld w = p.getServerWorld();
            above = true;
            p.changeGameMode(GameMode.SPECTATOR);
            w.getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, w.getServer());
            w.setTimeOfDay(4 * 24000 + 1500);
            meadow(w);
            p.getInventory().clear();
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            for (Saga.Deed d : new Saga.Deed[]{Saga.Deed.BEGIN, Saga.Deed.DEEP, Saga.Deed.ECLIPSE, Saga.Deed.FAIR, Saga.Deed.CHORES, Saga.Deed.PET}) Saga.write(p, d, null, null); // щоб написи не лізли в кадр
        });
        // Сонце чорніє
        shot("nw-sun", 150, 2, p -> {
            Eclipse.stop(p.getServer());
            p.getServerWorld().setTimeOfDay(4 * 24000 + 1500);
            Eclipse.call(p);
            look(p, Vec3d.of(MEADOW).add(-6, 2.2, 1), Vec3d.of(MEADOW).add(4, 8.6, 1));
        }, null).client(() -> beat = 0).each(p -> p.getServerWorld().setTimeOfDay(sunAt()), () -> {
            mc.world.setTimeOfDay(sunAt());
            glide(150, Vec3d.of(MEADOW).add(-6, 2.2, 1), Vec3d.of(MEADOW).add(-5, 2.6, 0.5), Vec3d.of(MEADOW).add(4, 8.4, 1), Vec3d.of(MEADOW).add(4, 9.6, 0.5));
        });
        // Тіні підводяться з трави
        shot("nw-tear", 110, 2, p -> {
            ServerWorld w = p.getServerWorld();
            clean(p);
            cattle(p, true);
            w.setTimeOfDay(4 * 24000 + 1540 + 1700);
            look(p, Vec3d.of(MEADOW).add(-3.4, 2.0, -5.2), Vec3d.of(MEADOW).add(0.6, 0.8, 1));
        }, null, () -> glide(110, Vec3d.of(MEADOW).add(-3.4, 2.0, -5.2), Vec3d.of(MEADOW).add(3.6, 1.7, -4.8), Vec3d.of(MEADOW).add(0.4, 0.8, 1), Vec3d.of(MEADOW).add(0.4, 0.9, 1.4))).client(() -> {
            beat = 0;
        }).at(8, () -> remote(Eclipse::test)).at(24, () -> remote(Eclipse::test)).at(42, () -> remote(Eclipse::test)).at(62, () -> remote(Eclipse::test));
        step("they wander").ticks(200).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            clean(p);
            cattle(p, false);
            herd(p, MEADOW.getX() + 0.5, MEADOW.getZ() + 0.5);
        }).each(p -> {
            if (p.age % 9 == 0) Eclipse.test(p);
        }, () -> {
        });
        shot("nw-walk", 110, 2, p -> look(p, Vec3d.of(MEADOW).add(-9, 2.4, -7), Vec3d.of(MEADOW).add(0, 1, 0)), null, () -> glide(110, Vec3d.of(MEADOW).add(-9, 2.6, -7), Vec3d.of(MEADOW).add(-8, 1.6, 4), Vec3d.of(MEADOW).add(1, 1, 0), Vec3d.of(MEADOW).add(1, 1.6, 1))).client(() -> beat = 0);
        step("the sun is back").ticks(5).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Eclipse.stop(p.getServer());
            clean(p);
            above = false;
        });
        // Ярмарок
        descend("films");
        step("the fair of the film").ticks(160).server(p -> {
            Fair.call(p.getServer());
            p.changeGameMode(GameMode.SPECTATOR);
        });
        double y = AbyssLand.DOCK + 1;
        shot("nw-fair", 170, 2, p -> look(p, new Vec3d(0.5, y + 5.5, 17), new Vec3d(0.5, y + 1, 0)), null, () -> glide(170, new Vec3d(4.5, y + 4.6, 14.5), new Vec3d(-1.2, y + 2.2, 6.6), new Vec3d(0.5, y + 1.6, 0), new Vec3d(-1.5, y + 1.8, -8))).client(() -> beat = 0);
        for (int i = 0; i < Fair.STALLS; i++) {
            Vec3d s = Fair.stall(i), in = new Vec3d(0.5 - s.x, 0, 0.5 - s.z).normalize(), side = new Vec3d(-in.z, 0, in.x);
            shot("nw-stall" + i, 50, 2, p -> look(p, s.add(in.multiply(2.9)).add(side.multiply(1.3)).add(0, 1.7, 0), s.add(0, 1.0, 0)), null, () -> glide(50, s.add(in.multiply(2.9)).add(side.multiply(1.2)).add(0, 1.75, 0), s.add(in.multiply(2.7)).add(side.multiply(-0.9)).add(0, 1.6, 0), s.add(0, 1.0, 0), s.add(0, 1.0, 0))).client(() -> beat = 0);
        }
        step("a purse for the film").ticks(60).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            p.getInventory().selectedSlot = 8;
            p.getInventory().setStack(0, new ItemStack(Curios.SCRAP, 9));
            p.getInventory().setStack(1, new ItemStack(Items.WHITE_WOOL, 32));
            face(p, 1, 3.5);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
            mc.options.getFov().setValue(70);
            mc.player.getInventory().selectedSlot = 8;
        });
        step("reel nw-bargain slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(5)).client(() -> aim(4));
        step("reel nw-bargain").ticks(110).reel("nw-bargain", 1).client(() -> beat = 0).each(p -> {
        }, () -> {
            beat++;
            for (var e : mc.world.getEntities()) if (e instanceof FairGood g && g.place() == (beat < 12 ? 4 : 3)) { // погляд перебігає поволі
                Vec3d to = g.getPos().add(0, 0.25, 0).subtract(mc.player.getEyePos());
                float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength()));
                mc.player.setYaw(mc.player.getYaw() + net.minecraft.util.math.MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * 0.25f);
                mc.player.setPitch(mc.player.getPitch() + (pitch - mc.player.getPitch()) * 0.25f);
            }
            if (beat == 52) click(1);
        });
        step("the end of the fair").ticks(10).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Fair.end(p.getServer());
        });
        leaveAbyss();
        // Нічна зміна
        step("a home of the film").ticks(140).server(p -> {
            above = true;
            ServerWorld w = p.getServer().getOverworld();
            p.teleport(w, FX + 0.5, GROUND, FZ + 3.5, 0, 0);
            farm(w);
            cottage(w, CANDLE.add(3, 0, 1));
            for (int x = -3; x <= 2; x++) for (int z = -2; z <= 1; z++) if (!w.getBlockState(CANDLE.add(x, 0, z)).hasBlockEntity() && !w.getBlockState(CANDLE.add(x, 0, z)).isOf(Blocks.LANTERN)) w.setBlockState(CANDLE.add(x, 0, z), Blocks.AIR.getDefaultState(), 2);
            for (int i = 0; i < 2; i++) w.setBlockState(CANDLE.add(-3 - i, 0, -6), Blocks.PURPLE_BED.getDefaultState().with(net.minecraft.block.BedBlock.PART, i == 0 ? net.minecraft.block.enums.BedPart.FOOT : net.minecraft.block.enums.BedPart.HEAD).with(net.minecraft.block.HorizontalFacingBlock.FACING, Direction.WEST), 2);
            tree(w, CANDLE.add(12, 0, 0), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 6);
            tree(w, CANDLE.add(-12, 0, 6), Blocks.OAK_LOG, Blocks.OAK_LEAVES, 6);
            tree(w, CANDLE.add(11, 0, 12), Blocks.OAK_LOG, Blocks.OAK_LEAVES, 5);
            w.setTimeOfDay(5 * 24000 + 6000);
            p.changeGameMode(GameMode.SURVIVAL);
            data(p).level = 50;
            p.getInventory().selectedSlot = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(HouseCandle.ITEM));
            p.interactionManager.interactBlock(p, w, p.getMainHandStack(), Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofBottomCenter(CANDLE), Direction.UP, CANDLE.down(), false));
            for (int i = 0; i < 2; i++) {
                SheepEntity s = EntityType.SHEEP.create(w);
                s.refreshPositionAndAngles(FX - 8.5 + i * 2.4, GROUND, FZ + 9.5, 140 + i * 60, 0);
                s.setAiDisabled(true);
                s.setPersistent();
                s.addCommandTag("smoke");
                w.spawnEntity(s);
            }
        });
        step("dusk of the film").ticks(190).server(p -> {
            p.getServerWorld().setTimeOfDay(5 * 24000 + 13250);
            p.changeGameMode(GameMode.SPECTATOR);
        }).client(() -> mc.options.hudHidden = true);
        Vec3d c = Vec3d.of(CANDLE);
        shot("nw-night", 200, 2, p -> look(p, c.add(-5, 4.4, 13), c.add(1, 0.6, 2)), null, () -> glide(200, c.add(-6, 4.2, 13.5), c.add(6, 2.6, 12), c.add(0, 0.6, 2), c.add(3, 0.7, 3))).client(() -> beat = 0);
        shot("nw-chest", 120, 2, p -> look(p, c.add(-4.4, 2.0, 4.2), c.add(-0.5, 0.7, 0)), null, () -> glide(120, c.add(-4.4, 2.2, 4.4), c.add(-1.2, 1.7, 4.6), c.add(-0.6, 0.7, 0), c.add(0, 0.7, 0))).client(() -> beat = 0);
        step("to bed for the film").ticks(300).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.getServer().getTickManager().setTickRate(20);
            w.getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(true, w.getServer());
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            p.teleport(w, FX - 2.5, GROUND, FZ - 4.5, 0, 0);
            clock = w.getTimeOfDay();
            LOG.info("SMOKE film to bed: {}, candle {}", p.trySleep(CANDLE.add(-4, 0, -6)), w.getBlockState(CANDLE));
        }).client(() -> mc.options.hudHidden = false).until(p -> !p.isSleeping() && p.getServerWorld().getTimeOfDay() > clock + 2000);
        step("reel nw-note slow").ticks(3).server(p -> {
            p.teleport(p.getServerWorld(), FX - 0.5, GROUND, FZ + 5.5, 172, 10);
            p.getServer().getTickManager().setTickRate(5);
        });
        step("reel nw-note").ticks(150).reel("nw-note", 1).check(p -> true);
        // Кіт
        step("a cat of the film").ticks(30).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.getServerWorld().getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, p.getServer());
            p.getServerWorld().setTimeOfDay(11900);
            p.teleport(p.getServerWorld(), FX - 1.5, GROUND, FZ + 6.5, 200, 20);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Curios.MASK));
            use(p, Curios.BELL);
        });
        shot("nw-cat", 80, 2, p -> {
            var k = near(p, ShadeCat.class, 30);
            if (k != null) look(p, k.getPos().add(1.6, 0.9, 1.5), k.getPos().add(0, 0.25, 0));
        }, null, () -> follow(ShadeCat.class, 0.25));
        step("reel nw-face ready").ticks(40).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SURVIVAL);
            p.teleport(p.getServerWorld(), FX - 1.5, GROUND, FZ + 6.5, 30, 0);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_FRONT);
            mc.options.getFov().setValue(40);
            mc.player.setPitch(2);
        });
        step("reel nw-face slow").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel nw-face").ticks(50).reel("nw-face", 2).each(p -> {
        }, () -> mc.player.setYaw(mc.player.getYaw() + 1.2f));
        // Сторінка про самого героя
        step("a page of the film").ticks(110).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.teleport(p.getServerWorld(), FX - 4.5, GROUND, FZ + 7.5, 210, 0);
            p.getServerWorld().setTimeOfDay(12300);
            Saga.get(p).pages.clear();
            Saga.write(p, Saga.Deed.BEGIN, null, null);
            Saga.write(p, Saga.Deed.DAYS, null, null);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.getFov().setValue(70);
        });
        step("a storm of the film").ticks(60).server(p -> {
            Saga.write(p, Saga.Deed.HAIR, null, null);
            Saga.write(p, Saga.Deed.NIGHT, null, null);
        });
        step("the book of the film").ticks(30).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_8, 0, 0);
            Chronicle.show(Lore.Part.MINE);
        });
        step("reel nw-book slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(5));
        step("reel nw-book").ticks(190).reel("nw-book", 1).at(26, () -> {
            for (Saga.Entry e : Album.pages()) if (e.kind() == Saga.Deed.DAYS) Chronicle.show(e);
        }).check(p -> true);
        step("films end").ticks(5).server(p -> {
            above = false;
            p.getServer().getTickManager().setTickRate(20);
        }).client(() -> {
            mc.setScreen(null);
            hold();
            mc.options.hudHidden = false;
        });
    }
}
