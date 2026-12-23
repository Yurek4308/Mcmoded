package ua.shadowself.smoke;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.ModEffects;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.MarkRenderer;
import ua.shadowself.client.ShadowEntityRenderer;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.ShadowSelfClient;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Запускає справжню гру, пробує кожну здібність, фотографує її й закриває гру. */
public class SmokeRun implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final int GROUND = -60;

    private static class Step {
        final String name;
        int ticks = 10;
        Consumer<ServerPlayerEntity> server = p -> {
        };
        Runnable client = () -> {
        };
        Predicate<ServerPlayerEntity> check = p -> true;
        BooleanSupplier clientCheck = () -> true;
        boolean photo;

        Step(String name) {
            this.name = name;
        }

        Step server(Consumer<ServerPlayerEntity> a) {
            server = a;
            return this;
        }

        Step client(Runnable a) {
            client = a;
            return this;
        }

        Step ticks(int n) {
            ticks = n;
            return this;
        }

        Step check(Predicate<ServerPlayerEntity> c) {
            check = c;
            return this;
        }

        Step clientCheck(BooleanSupplier c) {
            clientCheck = c;
            return this;
        }

        Step photo() {
            photo = true;
            return this;
        }
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final List<Step> steps = new ArrayList<>();
    private boolean opened;
    private int index = -1, startTick, lastTick, failures;

    // Памʼять між кроками
    private HuskEntity husk;
    private double number;
    private Vec3d place;

    private Step step(String name) {
        Step s = new Step(name);
        steps.add(s);
        return s;
    }

    @Override
    public void onInitializeClient() {
        script();
        ClientTickEvents.END_CLIENT_TICK.register(c -> tick());
    }

    private static ShadowData data(ServerPlayerEntity p) {
        return ShadowData.get(p);
    }

    private static void act(ServerPlayerEntity p, int action) {
        ShadowLogic.action(p, action);
    }

    private void home(ServerPlayerEntity p) {
        p.teleport(p.getServerWorld(), 0.5, GROUND, 0.5, 0, 0);
        p.setHealth(p.getMaxHealth());
        p.getHungerManager().setFoodLevel(20);
    }

    private void enemy(ServerPlayerEntity p, double z) {
        if (husk != null) husk.discard();
        husk = EntityType.HUSK.create(p.getServerWorld());
        husk.refreshPositionAndAngles(0.5, GROUND, z, 180, 0);
        husk.setPersistent();
        p.getServerWorld().spawnEntity(husk);
    }

    private void view(Perspective view) {
        mc.options.setPerspective(view);
    }

    private void script() {
        step("build the site").ticks(60).server(p -> {
            ServerWorld w = p.getServerWorld();
            GameRules r = w.getGameRules();
            r.get(GameRules.DO_DAYLIGHT_CYCLE).set(false, w.getServer());
            r.get(GameRules.DO_MOB_SPAWNING).set(false, w.getServer());
            r.get(GameRules.DO_WEATHER_CYCLE).set(false, w.getServer());
            w.setTimeOfDay(5000);
            for (int x = -5; x <= 5; x++) for (int y = 0; y < 6; y++) for (int z = 12; z < 16; z++) {
                w.setBlockState(new BlockPos(x, GROUND + y, z), Blocks.STONE.getDefaultState());
            }
            w.setBlockState(new BlockPos(-2, GROUND + 2, 13), Blocks.DIAMOND_ORE.getDefaultState());
            w.setBlockState(new BlockPos(0, GROUND + 3, 14), Blocks.GOLD_ORE.getDefaultState());
            w.setBlockState(new BlockPos(2, GROUND + 1, 13), Blocks.CHEST.getDefaultState());
            w.setBlockState(new BlockPos(3, GROUND + 3, 14), Blocks.SPAWNER.getDefaultState());
            for (int x = 20; x <= 30; x++) for (int z = -5; z <= 20; z++) for (int y = -1; y < 5; y++) {
                boolean wall = x == 20 || x == 30 || z == -5 || z == 20 || y == -1;
                w.setBlockState(new BlockPos(x, GROUND + y, z), (wall ? Blocks.GLASS : Blocks.WATER).getDefaultState(), 2);
            }
            home(p);
        });

        // Перший рівень
        step("fresh player is level 1").check(p -> data(p).level == 1 && data(p).energy > 99)
                .clientCheck(() -> Net.CLIENT.containsKey(mc.player.getId()));
        step("scout goes out").ticks(9).server(p -> act(p, Net.SCOUT)).check(p -> data(p).shadows.size() == 1 && data(p).energy < 99).photo();
        step("only one shadow on level 1").server(p -> act(p, Net.SCOUT)).check(p -> data(p).shadows.size() == 1);
        step("scout marks ore and chest").ticks(70).clientCheck(() -> MarkRenderer.count() >= 4).photo();
        step("recall").ticks(100).server(p -> act(p, Net.RECALL)).check(p -> data(p).shadows.isEmpty() && data(p).xp > 0);
        step("high abilities are locked").server(p -> {
            act(p, Net.WINGS);
            act(p, Net.SHIELD);
            act(p, Net.WEAPON + ShadowWeapon.SCYTHE.ordinal());
        }).check(p -> !data(p).active() && data(p).weapon == -1 && !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem));
        step("energy grows faster in meditation").ticks(20).server(p -> {
            home(p);
            data(p).energy = 0;
        });
        step("meditation").ticks(40).server(p -> {
            number = data(p).energy;
            act(p, Net.MEDITATE);
        }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> {
            LOG.info("SMOKE energy: {} in 20 ticks, then {} in 40 ticks of meditation", number, data(p).energy - number);
            return data(p).has(ShadowData.MEDITATE) && data(p).energy - number > number * 3;
        }).photo();
        step("essence gives xp").server(p -> {
            home(p);
            data(p).level = 10;
            data(p).xp = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.ESSENCE, 2));
            p.getMainHandStack().use(p.getWorld(), p, Hand.MAIN_HAND);
        }).check(p -> data(p).xp >= 40 && p.getMainHandStack().getCount() == 1);
        step("dark matter speeds growth").server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.DARK_MATTER));
            p.setStackInHand(Hand.MAIN_HAND, p.getMainHandStack().finishUsing(p.getWorld(), p));
        }).check(p -> p.hasStatusEffect(ModEffects.GROWTH) && data(p).xp >= 100);
        step("a kill gives xp").server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            number = data(p).xp;
            enemy(p, 4);
            husk.damage(p.getDamageSources().playerAttack(p), 1000);
        }).check(p -> data(p).xp > number);

        // Зброя
        step("max level").server(p -> {
            home(p);
            p.clearStatusEffects();
            data(p).level = 50;
        }).check(p -> data(p).infinite());
        for (ShadowWeapon w : ShadowWeapon.values()) {
            Step s = step("weapon " + w.id).server(p -> act(p, Net.WEAPON + w.ordinal())).client(() -> view(Perspective.THIRD_PERSON_FRONT))
                    .check(p -> p.getMainHandStack().getItem() instanceof ShadowWeaponItem i && i.weapon == w && data(p).weapon == w.ordinal());
            s.photo();
        }
        step("spin").ticks(6).server(p -> {
            p.getItemCooldownManager().set(p.getMainHandStack().getItem(), 0);
            p.getMainHandStack().use(p.getWorld(), p, Hand.MAIN_HAND);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).photo();
        step("scythe in first person").client(() -> view(Perspective.FIRST_PERSON)).photo();
        step("scythe hurts").ticks(25).server(p -> enemy(p, 3));
        step("scythe strike").server(p -> {
            number = husk.getHealth();
            p.attack(husk);
        }).check(p -> {
            LOG.info("SMOKE scythe: husk {} -> {}", number, husk.getHealth());
            return husk.getHealth() < number;
        });
        step("javelin flies").ticks(20).server(p -> {
            act(p, Net.WEAPON + ShadowWeapon.JAVELIN.ordinal());
            home(p);
            enemy(p, 8);
            p.setPitch(2);
            p.getMainHandStack().use(p.getWorld(), p, Hand.MAIN_HAND);
        }).check(p -> {
            LOG.info("SMOKE javelin: husk {} of {}", husk.getHealth(), husk.getMaxHealth());
            return husk.getHealth() < husk.getMaxHealth();
        });
        step("dropped weapon fades").client(() -> mc.player.dropSelectedItem(true)).check(p ->
                p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(16), e -> e.getStack().getItem() instanceof ShadowWeaponItem).isEmpty());
        step("weapon off").server(p -> {
            act(p, Net.WEAPON);
            act(p, Net.WEAPON);
        }).check(p -> p.getMainHandStack().isEmpty() && data(p).weapon == -1);

        // Сковування
        step("bind").ticks(24).server(p -> {
            home(p);
            enemy(p, 6);
            husk.setTarget(p);
            act(p, Net.BIND);
            place = husk.getPos();
        }).check(p -> husk.hasStatusEffect(ModEffects.BOUND) && husk.getPos().distanceTo(place) < 0.3).photo();

        // Форма тіні
        step("form").server(p -> {
            husk.discard();
            home(p);
            act(p, Net.FORM);
        }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> data(p).has(ShadowData.FORM))
                .clientCheck(() -> mc.player.getSkinTextures().texture().equals(ShadowEntityRenderer.SILHOUETTE)).photo();
        step("giant form").server(p -> {
            for (int i = 0; i < 12; i++) act(p, Net.BIGGER);
            p.teleport(p.getServerWorld(), 0.5, GROUND, 0.5, 180, 0);
        }).ticks(20).check(p -> p.getHeight() > 5).photo();
        step("tiny form").server(p -> {
            for (int i = 0; i < 30; i++) act(p, Net.SMALLER);
        }).ticks(20).check(p -> p.getHeight() < 0.4).photo();
        step("climbs walls").ticks(30).server(p -> {
            for (int i = 0; i < 10; i++) act(p, Net.BIGGER);
            p.teleport(p.getServerWorld(), 0.5, GROUND, 11, 0, 0);
        }).client(() -> mc.options.forwardKey.setPressed(true)).check(p -> {
            LOG.info("SMOKE climbed {} blocks", p.getY() - GROUND);
            return p.getY() > GROUND + 1.5;
        });
        step("back to human").client(() -> mc.options.forwardKey.setPressed(false)).server(p -> {
            act(p, Net.FORM);
            data(p).size = 1;
            home(p);
        }).check(p -> Math.abs(p.getHeight() - 1.8) < 0.01);

        // Броня, крила, щит
        step("armor and shield").ticks(30).server(p -> {
            act(p, Net.ARMOR);
            act(p, Net.SHIELD);
        }).check(p -> p.getArmor() >= 20).photo();
        step("shield blocks").server(p -> {
            enemy(p, 5);
            number = p.getHealth();
            husk.refreshPositionAndAngles(-1.5, GROUND, 2.6, 180, 0);
            husk.setAiDisabled(true);
            p.damage(p.getDamageSources().mobAttack(husk), 6);
            LOG.info("SMOKE shield: health {} -> {}", number, p.getHealth());
        }).ticks(5).check(p -> p.getHealth() >= number).photo();
        step("wings").ticks(26).server(p -> {
            husk.discard();
            home(p);
            act(p, Net.SHIELD);
            act(p, Net.ARMOR);
            act(p, Net.WINGS);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> data(p).has(ShadowData.WINGS)).photo();
        step("in the air").ticks(6).server(p -> p.teleport(p.getServerWorld(), 0.5, GROUND + 6, 0.5, 0, -20));
        step("flap").ticks(8).client(() -> {
            number = mc.player.getY();
            mc.options.jumpKey.setPressed(true);
        }).clientCheck(() -> {
            LOG.info("SMOKE flap: {} -> {}", number, mc.player.getY());
            return mc.player.getY() > number + 0.5;
        }).photo();
        step("glide").ticks(12).client(() -> view(Perspective.THIRD_PERSON_FRONT)).photo();
        step("glide and land").ticks(90).check(p -> p.getHealth() >= p.getMaxHealth());
        step("take the wings off").client(() -> mc.options.jumpKey.setPressed(false)).server(p -> {
            act(p, Net.WINGS);
            home(p);
        }).check(p -> !data(p).active() && p.getArmor() == 0);
        step("swim").ticks(24).client(() -> mc.options.jumpKey.setPressed(false))
                .server(p -> {
                    p.teleport(p.getServerWorld(), 25.5, GROUND + 1, 0, 0, 0);
                }).check(p -> data(p).has(ShadowData.SWIM)).photo();
        step("swim from the front").client(() -> view(Perspective.THIRD_PERSON_FRONT)).photo();
        step("own hands in water").client(() -> view(Perspective.FIRST_PERSON)).photo();
        step("swims fast").ticks(20).client(() -> {
            view(Perspective.FIRST_PERSON);
            number = mc.player.getZ();
            mc.options.forwardKey.setPressed(true);
            mc.options.sprintKey.setPressed(true);
        }).clientCheck(() -> {
            LOG.info("SMOKE swam {} blocks in a second", mc.player.getZ() - number);
            return mc.player.getZ() - number > 5;
        }).photo();
        step("out of water").client(() -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
        }).server(p -> {
            home(p);
        }).check(p -> !data(p).has(ShadowData.SWIM));

        // Керування тінню
        step("take control").ticks(40).client(() -> {
            view(Perspective.FIRST_PERSON);
            ShadowSelfClient.toggleControl(mc, mc.player);
        }).clientCheck(() -> mc.getCameraEntity() instanceof ShadowEntity);
        step("steer").ticks(20).client(() -> {
            place = mc.getCameraEntity().getPos();
            mc.options.forwardKey.setPressed(true);
        }).clientCheck(() -> {
            double moved = mc.getCameraEntity().getPos().distanceTo(place);
            LOG.info("SMOKE steered {} blocks", moved);
            return moved > 5;
        }).check(p -> data(p).controlled != null && p.getPos().distanceTo(new Vec3d(0.5, GROUND, 0.5)) < 1).photo();
        step("give control back").client(() -> {
            mc.options.forwardKey.setPressed(false);
            ShadowSelfClient.toggleControl(mc, mc.player);
        }).clientCheck(() -> mc.getCameraEntity() == mc.player);

        // Загін
        step("guards rise").ticks(60).server(p -> {
            act(p, Net.RECALL);
            home(p);
        });
        step("guards").ticks(50).server(p -> {
            p.getServerWorld().setTimeOfDay(12600);
            act(p, Net.GUARD);
            act(p, Net.GUARD);
        }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> data(p).shadows.size() >= 10).photo();
        step("guards fight").ticks(80).server(p -> {
            enemy(p, 7);
            husk.setTarget(p);
        }).check(p -> {
            LOG.info("SMOKE guards left the husk {} health", husk.getHealth());
            return husk.getHealth() < husk.getMaxHealth();
        });
        step("guards from behind").ticks(20).server(p -> husk.discard()).client(() -> view(Perspective.THIRD_PERSON_BACK)).photo();
        step("menu shadow").ticks(20).server(p -> p.getServerWorld().setTimeOfDay(5000)).client(() -> mc.setScreen(new ShadowScreen())).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("menu body").ticks(20).server(p -> data(p).level = 13).client(() -> {
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_2, 0, 0);
            for (int i = 0; i < 3; i++) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }).photo();
        step("menu weapon").ticks(20).client(() -> {
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_3, 0, 0);
            for (int i = 0; i < 2; i++) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }).photo();
        step("menu acts").client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0))
                .check(p -> data(p).weapon == ShadowWeapon.SWORD.ordinal()).clientCheck(() -> mc.currentScreen == null);
        step("menu closed").client(() -> mc.setScreen(null)).server(p -> act(p, Net.RECALL));

        // Прогрес не губиться після смерті
        step("death").ticks(30).server(p -> {
            data(p).level = 23;
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            p.kill();
        });
        step("respawn").ticks(40).client(() -> {
            mc.player.requestRespawn();
            mc.setScreen(null);
        }).check(p -> p.isAlive() && data(p).level == 23 && !data(p).active() && !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem));
    }

    private void tick() {
        if (!opened) {
            if (mc.currentScreen instanceof TitleScreen) {
                opened = true;
                mc.createIntegratedServerLoader().createAndStart("smoke",
                        new LevelInfo("smoke", GameMode.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), DataConfiguration.SAFE_MODE),
                        new GeneratorOptions(4308, false, false),
                        registries -> registries.get(RegistryKeys.WORLD_PRESET).entryOf(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                        mc.currentScreen);
            }
            return;
        }
        IntegratedServer server = mc.getServer();
        if (mc.world == null || mc.player == null || server == null) return;
        if (server.getTicks() == lastTick) return;
        lastTick = server.getTicks();
        if (index < 0) {
            next(server);
            return;
        }
        Step s = steps.get(index);
        if (lastTick - startTick < s.ticks) return;
        boolean ok;
        try {
            ok = server.submit(() -> s.check.test(player(server))).join() && s.clientCheck.getAsBoolean();
        } catch (Exception e) {
            LOG.error("SMOKE exception in {}", s.name, e);
            ok = false;
        }
        if (s.photo) {
            String file = String.format("%02d-%s.png", index, s.name.replace(' ', '-'));
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, file, mc.getFramebuffer(), t -> {
            });
        }
        if (ok) LOG.info("SMOKE pass: {}", s.name);
        else {
            failures++;
            LOG.error("SMOKE FAIL: {}", s.name);
        }
        next(server);
    }

    private void next(IntegratedServer server) {
        if (++index >= steps.size()) {
            LOG.info(failures == 0 ? "SMOKE OK, {} steps, {} failures" : "SMOKE DONE, {} steps, {} failures", steps.size(), failures);
            index = steps.size() - 1;
            startTick = Integer.MAX_VALUE / 2;
            mc.scheduleStop();
            return;
        }
        Step s = steps.get(index);
        startTick = server.getTicks();
        // Знімки без сторонніх написів
        mc.getToastManager().clear();
        mc.inGameHud.getChatHud().clear(false);
        try {
            server.submit(() -> s.server.accept(player(server))).join();
            s.client.run();
        } catch (Exception e) {
            LOG.error("SMOKE exception at the start of {}", s.name, e);
        }
    }

    private static ServerPlayerEntity player(IntegratedServer server) {
        return server.getPlayerManager().getPlayerList().get(0);
    }
}
