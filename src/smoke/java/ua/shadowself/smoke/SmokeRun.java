package ua.shadowself.smoke;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;
import net.minecraft.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Combo;
import ua.shadowself.Depths;
import ua.shadowself.ModEffects;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowTasks;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;
import ua.shadowself.Skills;
import ua.shadowself.client.MarkRenderer;
import ua.shadowself.client.ShadowEntityRenderer;
import ua.shadowself.client.Moves;
import ua.shadowself.client.ShadowFx;
import ua.shadowself.client.ShadowPose;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.ShadowSelfClient;
import ua.shadowself.client.SkillBar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Запускає справжню гру, пробує кожну здібність, фотографує її й закриває гру. */
public class SmokeRun extends Heave implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private boolean opened;
    private int failures;

    @Override
    public void onInitializeClient() {
        if (Boolean.getBoolean("smoke.guest")) {
            new Second().start();
            return;
        }
        ua.shadowself.Carry.off = ua.shadowself.Odd.off = ua.shadowself.Dreams.off = ua.shadowself.Witness.off = ua.shadowself.Visits.off = ua.shadowself.Wonder.off = ua.shadowself.client.Apart.off = true; // старі сценарії про них не знають
        Slow.watch();
        script();
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (e instanceof ServerPlayerEntity) pain = source.getName() + " by " + source.getAttacker() + " at " + e.getServer().getTicks();
        });
        ClientTickEvents.END_CLIENT_TICK.register(c -> tick());
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START.register(c -> frame());
        Thread watch = new Thread(this::watch, "smoke-watch");
        watch.setDaemon(true);
        watch.start();
    }

    /** Чотири удари поспіль, знятих щотіку. */
    private void chain(String name, ShadowWeapon w, int ticks, Perspective from) {
        step(name + " ready").ticks(28).server(p -> {
            home(p);
            data(p).weapon = w.ordinal();
            data(p).level = w == ShadowWeapon.SWORD ? 24 : w == ShadowWeapon.SCYTHE ? 45 : w == ShadowWeapon.SPEAR ? 32 : 14; // усі три покоління на плівках
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[w.ordinal()]));
        }).client(() -> {
            view(from);
            mc.options.getFov().setValue(from == Perspective.FIRST_PERSON ? 70 : 60);
        }).photo();
        for (int i = 1; i <= 4; i++) step(name + " " + i).ticks(ticks).film(1).client(() -> mc.player.swingHand(Hand.MAIN_HAND));
    }

    private static ShadowWeapon s0(int stage) {
        return stage == 0 ? ShadowWeapon.SWORD : stage == 1 ? ShadowWeapon.SCYTHE : ShadowWeapon.SPEAR;
    }

    private static void ready(ServerPlayerEntity p) {
        java.util.Arrays.fill(data(p).readyAt, 0);
        data(p).energy = data(p).maxEnergy();
    }

    // ---- Хаос: усе підряд і одночасно ----

    /** Щоразу інша послідовність; число в журналі дозволяє її повторити. */
    private final long seed = Long.getLong("smoke.seed", System.currentTimeMillis());
    private final java.util.Random rnd = new java.util.Random(seed);
    private final java.util.ArrayDeque<String> recent = new java.util.ArrayDeque<>();
    private int chaosErrors, fallen, calm;
    private float slowest, hurt;
    private long fightStart;

    private static final List<EntityType<? extends net.minecraft.entity.mob.MobEntity>> CROWD = List.of(EntityType.HUSK, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER,
            EntityType.ENDERMAN, EntityType.WITCH, EntityType.PHANTOM, EntityType.SLIME, EntityType.WITHER_SKELETON, EntityType.PILLAGER);

    private static List<LivingEntity> crowd(ServerPlayerEntity p, double r) {
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r), e -> e instanceof net.minecraft.entity.mob.Monster && e.isAlive());
    }

    private void chaos(ServerPlayerEntity p) {
        ShadowData d = data(p);
        boolean deep = Abyss.within(p);
        double floor = !deep ? GROUND : Depths.inside(p) ? AbyssLand.FLOOR : Math.max(AbyssLand.SEA + 3, Math.floor(p.getY()));
        if (deep) stir(p);
        if (p.age % 160 == 0) {
            d.level = new int[]{1, 8, 24, 26, 40, 50}[rnd.nextInt(6)];
            d.tamed = d.level > 25;
            d.energy = d.maxEnergy() * rnd.nextFloat();
        }
        p.setHealth(p.getMaxHealth());
        p.getHungerManager().setFoodLevel(20);
        if (rnd.nextInt(6) == 0) java.util.Arrays.fill(d.readyAt, 0);
        if (rnd.nextInt(3) == 0) d.energy = Math.min(d.maxEnergy(), d.energy + 40);
        if (rnd.nextInt(12) == 0 && crowd(p, 40).size() < 10) {
            var mob = CROWD.get(rnd.nextInt(CROWD.size())).create(p.getServerWorld());
            mob.refreshPositionAndAngles(p.getX() + rnd.nextInt(17) - 8, floor + 1, p.getZ() + rnd.nextInt(17) - 8, 0, 0);
            p.getServerWorld().spawnEntity(mob);
        }
        int r = rnd.nextInt(10);
        if (r < 5) {
            List<Skill.Set> sets = new ArrayList<>();
            for (Skill.Set set : Skill.Set.values()) if (set.available(d.flags, d.weapon, d.controlled != null)) sets.add(set);
            if (!sets.isEmpty()) {
                Skill[] k = sets.get(rnd.nextInt(sets.size())).skills;
                Skill one = k[rnd.nextInt(k.length)];
                remember(one.name(), p);
                act(p, Net.SKILL + one.ordinal());
            }
        } else if (r < 7) {
            int a = rnd.nextInt(20);
            a = a < 16 ? a : a < 18 ? Net.STEED : a == 18 ? Net.PACK : Net.PACK_FORM;
            remember("action " + a, p);
            act(p, a);
        }
        else if (r == 7 && rnd.nextInt(4) == 0) act(p, Net.WEAPON + rnd.nextInt(7));
        if (rnd.nextInt(30) == 0) p.getItemCooldownManager().remove(p.getMainHandStack().getItem());
        if (rnd.nextInt(500) == 0) act(p, Net.AWAKEN + rnd.nextInt(7));
        if (rnd.nextInt(400) == 0) {
            remember("rift", p);
            ua.shadowself.Rifts.call(p);
        }
        if (rnd.nextInt(700) == 0 && d.rift != null) d.rift.vanish();
        if (rnd.nextInt(170) == 0) { // чужа шкура посеред усього
            var skin = CROWD.get(rnd.nextInt(CROWD.size()));
            ua.shadowself.Morph.teach(p, skin);
            remember("skin " + skin.getUntranslatedName(), p);
            ua.shadowself.Morph.become(p, d, net.minecraft.registry.Registries.ENTITY_TYPE.getId(skin).toString(), 0.3f + rnd.nextFloat() * 2.5f);
        }
        if (!deep && rnd.nextInt(260) == 0) p.teleport(p.getServerWorld(), rnd.nextInt(20) - 10, GROUND + rnd.nextInt(30), rnd.nextInt(20) - 10, 0, 0);
        if (!Double.isFinite(p.getX() + p.getY() + p.getZ())) throw new IllegalStateException("position is broken");
        double low = Abyss.within(p) ? -12 : GROUND - 6, wide = Abyss.within(p) ? 400 : 90;
        if (p.getY() < low || Math.abs(p.getX()) > wide || Math.abs(p.getZ()) > wide) {
            if (p.getY() < low) {
                fallen++;
                LOG.error("SMOKE fell out at {}: {}", p.getPos(), recent);
            }
            home(p);
        }
        slowest = Math.max(slowest, p.getServer().getAverageTickTime());
    }

    /** Унизу безлад свій: спогади, великі озера, спина кита, море й та, що запалила світло. */
    private void stir(ServerPlayerEntity p) {
        if (rnd.nextInt(180) != 0) return;
        ServerWorld w = p.getServerWorld();
        int r = rnd.nextInt(10);
        remember("place " + r, p);
        if (r < 5) {
            double[] s = AbyssWorks.start(r);
            p.teleport(w, s[0], s[1] + 0.2, s[2], rnd.nextInt(360), 0);
        } else if (r < 7) {
            Abyss.get(p).memories = 31;
            p.teleport(w, 0.5, AbyssLand.DOCK + 1, 2.5, 180, 0);
        } else if (r == 7) p.teleport(w, 60.5, AbyssLand.SEA + 2, 60.5, 0, 0);
        else if (r == 8) {
            var whales = w.getEntitiesByClass(ua.shadowself.AbyssWhale.class, p.getBoundingBox().expand(300), e -> true);
            if (!whales.isEmpty()) p.startRiding(whales.get(rnd.nextInt(whales.size())), true);
        } else {
            int[] q = AbyssWorks.pool(0);
            p.teleport(w, q[0] + 0.5, AbyssLand.DOCK + 1, q[1] + 0.5, 0, 0);
        }
    }

    private void remember(String what, ServerPlayerEntity p) {
        recent.add(what + "@" + Math.round(p.getY()));
        Slow.during = what;
        if (recent.size() > 25) recent.poll();
    }

    private void fumble() {
        var o = mc.options;
        if (mc.currentScreen != null && mc.currentScreen.shouldPause() && !(mc.currentScreen instanceof ShadowScreen)) mc.setScreen(null); // чужий мод відкрив своє й спинив гру
        for (var key : new net.minecraft.client.option.KeyBinding[]{o.forwardKey, o.backKey, o.leftKey, o.rightKey, o.jumpKey, o.sneakKey, o.sprintKey}) if (rnd.nextInt(14) == 0) key.setPressed(rnd.nextBoolean());
        if (rnd.nextInt(8) == 0) {
            mc.player.setYaw(rnd.nextInt(360));
            mc.player.setPitch(rnd.nextInt(180) - 90);
        }
        if (rnd.nextInt(5) == 0 && mc.currentScreen == null) {
            click(0); // справжній клац, а не виклик методу: так само тисне гравець
        }
        if (rnd.nextInt(7) == 0 && mc.currentScreen == null) click(1);
        if (rnd.nextInt(20) == 0 && mc.currentScreen == null) click(2);
        if (rnd.nextInt(25) == 0) mc.options.useKey.setPressed(rnd.nextBoolean());
        if (rnd.nextInt(18) == 0 && mc.currentScreen == null) flow();
        if (rnd.nextInt(16) == 0 && mc.currentScreen == null) press(GLFW.GLFW_KEY_LEFT_ALT);
        if (rnd.nextInt(90) == 0 && mc.currentScreen == null) press(GLFW.GLFW_KEY_G);
        if (rnd.nextInt(40) == 0) view(Perspective.values()[rnd.nextInt(3)]);
        if (rnd.nextInt(70) == 0) ShadowSelfClient.toggleControl(mc, mc.player);
        if (rnd.nextInt(60) == 0) {
            if (mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) mc.player.closeHandledScreen();
            else mc.setScreen(mc.currentScreen == null ? new ShadowScreen() : null);
        }
        if (rnd.nextInt(50) == 0) mc.player.getInventory().selectedSlot = rnd.nextInt(9);
    }

    private void release() {
        var o = mc.options;
        for (var key : new net.minecraft.client.option.KeyBinding[]{o.forwardKey, o.backKey, o.leftKey, o.rightKey, o.jumpKey, o.sneakKey, o.sprintKey, o.useKey}) key.setPressed(false);
        mc.setScreen(null);
        if (mc.getCameraEntity() != mc.player) ShadowSelfClient.toggleControl(mc, mc.player);
        mc.player.getInventory().selectedSlot = 0;
    }

    /** Простий боєць: йде до найближчого ворога й б'є, щойно зброя готова. Так видно, чи чесний бій. */
    private void fight() {
        LivingEntity best = null;
        for (var e : mc.world.getEntities()) if (e instanceof LivingEntity l && e instanceof net.minecraft.entity.mob.Monster && l.isAlive() && (best == null || l.distanceTo(mc.player) < best.distanceTo(mc.player))) best = l;
        if (best == null) {
            mc.options.forwardKey.setPressed(false);
            return;
        }
        Vec3d to = best.getPos().add(0, best.getHeight() * 0.6, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
        mc.options.forwardKey.setPressed(to.length() > 2.6);
        if (to.length() < 3.4 && mc.player.getAttackCooldownProgress(0) >= 1) {
            click(0); // справжній клац: шкода прийде з лезом, як і в гравця
        }
    }

    private void duel(String name, int level, ShadowWeapon w, int husks, int limit) {
        step(name).ticks(limit).server(p -> {
            crowd(p, 90).forEach(net.minecraft.entity.Entity::discard);
            home(p);
            data(p).level = level;
            data(p).tamed = level > 25;
            data(p).weapon = w.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[w.ordinal()]));
            hurt = 0;
            fightStart = p.getWorld().getTime();
            for (int i = 0; i < husks; i++) {
                HuskEntity h = EntityType.HUSK.create(p.getServerWorld());
                h.refreshPositionAndAngles(0.5 + (i - husks / 2) * 1.6, GROUND, 9, 180, 0);
                p.getServerWorld().spawnEntity(h);
            }
            if (husks == 0) act(p, Net.REBEL);
        }).client(() -> view(Perspective.FIRST_PERSON)).each(p -> {
            hurt += p.getMaxHealth() - p.getHealth();
            p.setHealth(p.getMaxHealth());
        }, this::fight).until(p -> p.getWorld().getTime() > fightStart + 20 && crowd(p, 80).isEmpty()).check(p -> {
            LOG.info("SMOKE duel {}: {} s, lost {} hp, enemies left {}", name, (p.getWorld().getTime() - fightStart) / 20f, hurt, crowd(p, 80).size());
            return crowd(p, 80).isEmpty();
        });
    }

    // ---- Зброя, що росте, особливі дії, перетікання, розломи ----

    private final StringBuilder blows = new StringBuilder();
    private float was;

    /** Кожне поранення манекена: тік, скільки здоров'я зникло й де він був. */
    private void blow(ServerPlayerEntity p) {
        if (husk == null || husk.getHealth() == was) return;
        blows.append(String.format(java.util.Locale.ROOT, " %d: -%.2f at %.1f, %d hits;", p.age, was - husk.getHealth(), husk.distanceTo(p), data(p).hits));
        was = husk.getHealth();
    }

    static void flow() {
        net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.fromKeyCode(GLFW.GLFW_KEY_F, 0));
    }

    private void dummy(ServerPlayerEntity p, double z, double health) {
        enemy(p, z);
        husk.setAiDisabled(false);
        husk.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(health);
        husk.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0);
        husk.setHealth((float) health);
    }

    private void arsenal() {
        step("arsenal").server(p -> {
            crowd(p, 90).forEach(Entity::discard);
            p.getServerWorld().setTimeOfDay(5000);
            act(p, Net.RECALL);
        }).ticks(30);
        for (int s = 0; s < 3; s++) {
            int stage = s;
            step("bag " + s).ticks(12).server(p -> arm(p, s0(stage), 15 + 15 * stage)).client(() -> mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player))).photo();
        }
        step("bag closed").ticks(3).client(() -> mc.setScreen(null));
        for (ShadowWeapon w : ShadowWeapon.values()) for (int s = 0; s < 3; s++) {
            int stage = s;
            step("look " + w.id + " " + s).ticks(16).server(p -> arm(p, w, 15 + 15 * stage)).client(() -> {
                view(Perspective.FIRST_PERSON);
                mc.options.getFov().setValue(70);
            }).clientCheck(() -> ShadowWeaponItem.stage(mc.player.getMainHandStack()) == stage).photo();
        }
        // Лук натягують
        step("look bow 0 drawn").ticks(16).server(p -> arm(p, ShadowWeapon.BOW, 15)).client(() -> mc.options.useKey.setPressed(true)).photo();
        step("bow rests").ticks(6).client(() -> mc.options.useKey.setPressed(false));

        // Меч відбиває удар
        step("rmb sword ready").ticks(14).server(p -> {
            arm(p, ShadowWeapon.SWORD, 24);
            dummy(p, 2.6, 80);
            husk.setAiDisabled(true);
        }).client(() -> view(Perspective.FIRST_PERSON));
        step("rmb sword parry").ticks(5).film(1).client(() -> click(1)).check(p -> data(p).parryUntil > p.getWorld().getTime());
        step("rmb sword caught").ticks(6).film(1).server(p -> {
            number = p.getHealth();
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(husk), 9);
        }).check(p -> {
            LOG.info("SMOKE parry: health {} -> {}, riposte {}", number, p.getHealth(), data(p).riposteUntil - p.getWorld().getTime());
            return p.getHealth() >= number && data(p).riposteUntil > p.getWorld().getTime() && husk.hasStatusEffect(ModEffects.BOUND);
        }).photo();
        step("rmb sword riposte").ticks(12).film(1).server(p -> number = husk.getHealth()).client(() -> {
            mc.player.setPitch(8);
            LivingEntity t = (LivingEntity) mc.world.getEntityById(husk.getId());
            ua.shadowself.client.Blow.aim(t);
            mc.player.swingHand(Hand.MAIN_HAND);
        }).check(p -> {
            LOG.info("SMOKE riposte: husk {} -> {}", number, husk.getHealth());
            return husk.getHealth() < number - 12 && data(p).riposteUntil < 0;
        }).clientCheck(() -> ua.shadowself.client.Wounds.count() > 0).photo();
        step("parry an arrow ready").ticks(26).server(p -> {
            arm(p, ShadowWeapon.SWORD, 24);
            dummy(p, 9, 60);
            husk.setAiDisabled(true);
        });
        step("parry an arrow").ticks(34).server(p -> {
            number = p.getHealth();
            var arrow = new net.minecraft.entity.projectile.ArrowEntity(p.getServerWorld(), husk, new ItemStack(Items.ARROW), null);
            arrow.setPosition(0.5, GROUND + 1.5, 7);
            arrow.setVelocity(0, 0.05, -1.4);
            p.getServerWorld().spawnEntity(arrow);
        }).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE arrow back: health {} -> {}, archer {} of 60", number, p.getHealth(), husk.getHealth());
            return p.getHealth() >= number && husk.getHealth() < 60;
        });

        // Коса збирає душі й випускає їх
        step("rmb scythe takes a soul").ticks(12).server(p -> {
            arm(p, ShadowWeapon.SCYTHE, 24);
            data(p).souls = 0;
            enemy(p, 3);
            husk.damage(p.getDamageSources().playerAttack(p), 1000);
        }).check(p -> data(p).souls == 1);
        step("rmb scythe souls").ticks(20).server(p -> {
            data(p).souls = 5;
            dummy(p, 7, 90);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).clientCheck(() -> Net.CLIENT.get(mc.player.getId()).souls() == 5).photo();
        step("rmb scythe release").ticks(44).film(4).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE souls: husk {} of 90, souls left {}", husk.getHealth(), data(p).souls);
            return data(p).souls == 0 && husk.getHealth() < 60;
        });

        // Спис підтягує до ворога і до стіни
        step("rmb spear ready").ticks(14).server(p -> {
            arm(p, ShadowWeapon.SPEAR, 24);
            dummy(p, 11, 90);
        }).client(() -> view(Perspective.FIRST_PERSON));
        step("rmb spear pull").ticks(30).film(2).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE spear: distance {}, husk {} of 90", p.distanceTo(husk), husk.getHealth());
            return p.distanceTo(husk) < 5.5 && husk.getHealth() < 85;
        });
        step("rmb spear wall ready").ticks(14).server(p -> {
            husk.discard();
            arm(p, ShadowWeapon.SPEAR, 24);
        }).client(() -> mc.player.setPitch(-18));
        step("rmb spear wall").ticks(24).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE spear to the wall: at {}", p.getPos());
            return p.getZ() > 8;
        });

        // Кинджал: мітка і стрибок
        step("rmb dagger ready").ticks(14).server(p -> {
            arm(p, ShadowWeapon.DAGGER, 24);
            dummy(p, 9, 90);
            husk.setAiDisabled(true); // інакше озирається, і спина опиняється з іншого боку
        }).client(() -> mc.player.setPitch(0));
        step("rmb dagger mark").ticks(14).client(() -> click(1)).check(p -> data(p).marked == husk).clientCheck(() -> Net.CLIENT.get(mc.player.getId()).marked()).photo();
        step("rmb dagger jump").ticks(12).film(1).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE dagger: at {}, husk {} of 90 at {}, mark {}", p.getPos(), husk.getHealth(), husk.getPos(), data(p).markUntil);
            return p.getZ() > 9.3 && husk.getHealth() < 80 && data(p).markUntil < 0;
        });

        // Рукавиці накопичують удар
        step("rmb fists ready").ticks(14).server(p -> {
            arm(p, ShadowWeapon.GAUNTLETS, 24);
            dummy(p, 3, 90);
        }).client(() -> view(Perspective.FIRST_PERSON));
        step("rmb fists charge").ticks(30).film(3).client(() -> mc.options.useKey.setPressed(true)).clientCheck(() -> mc.player.isUsingItem()).photo();
        step("rmb fists punch").ticks(12).film(1).client(() -> mc.options.useKey.setPressed(false)).check(p -> {
            LOG.info("SMOKE punch: husk {} of 90, thrown to {}", husk.getHealth(), husk.getZ());
            return husk.getHealth() < 70 && husk.getZ() > 5;
        });

        // Метальне копйо: застрягло - перенеслись
        step("rmb javelin ready").ticks(14).server(p -> {
            husk.discard();
            arm(p, ShadowWeapon.JAVELIN, 24);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.player.setPitch(-10);
        });
        step("rmb javelin throw").ticks(16).film(2).client(() -> click(1)).check(p -> data(p).stuck != null && data(p).stuck.isStuck()).clientCheck(() -> Net.CLIENT.get(mc.player.getId()).stuck()).photo();
        step("rmb javelin blink").ticks(14).film(2).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE javelin: at {}", p.getPos());
            return p.getZ() > 9 && data(p).stuck == null && !p.isInsideWall();
        });
        step("rmb javelin into a foe").ticks(16).server(p -> {
            arm(p, ShadowWeapon.JAVELIN, 24);
            dummy(p, 8, 90);
        }).client(() -> mc.player.setPitch(0));
        step("rmb javelin holds").ticks(12).client(() -> click(1)).check(p -> data(p).stuck != null && data(p).stuck.isStuck() && data(p).stuck.distanceTo(husk) < 2 && husk.getHealth() < 85);

        // Лук пробиває всіх у ряд
        step("rmb bow ready").ticks(14).server(p -> {
            husk.discard();
            arm(p, ShadowWeapon.BOW, 24);
            for (int i = 0; i < 3; i++) {
                dummy(p, 5 + i * 2, 60);
                husk = null;
            }
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setPitch(4);
        });
        step("rmb bow draw").ticks(44).film(4).client(() -> mc.options.useKey.setPressed(true)).photo();
        step("rmb bow pierce").ticks(8).film(1).client(() -> mc.options.useKey.setPressed(false)).check(p -> {
            int hit = 0;
            for (LivingEntity e : crowd(p, 30)) if (e.getHealth() < 60) hit++;
            LOG.info("SMOKE bow: pierced {} of 3", hit);
            return hit == 3;
        });

        // Перетікання посеред серії
        for (ShadowWeapon w : ShadowWeapon.values()) {
            ShadowWeapon from = w == ShadowWeapon.SWORD ? ShadowWeapon.SPEAR : ShadowWeapon.SWORD;
            step("morph " + w.id + " ready").ticks(18).server(p -> {
                crowd(p, 60).forEach(Entity::discard);
                arm(p, from, 24 + 20 * (w.ordinal() % 2));
                data(p).other = w.ordinal();
                dummy(p, 3.4, 90);
            }).client(() -> {
                view(Perspective.THIRD_PERSON_BACK);
                mc.player.setPitch(6);
            });
            step("morph " + w.id + " first").ticks(9).film(1).client(() -> {
                ua.shadowself.client.Blow.aim(mc.world.getEntityById(husk.getId())); // як справжній клік: влучання разом із лезом
                mc.player.swingHand(Hand.MAIN_HAND);
            }).server(p -> {
                blows.setLength(0);
                was = husk.getHealth();
            }).each(this::blow, () -> {
            });
            step("morph " + w.id + " flow").ticks(24).film(1).server(p -> {
                number = husk.getHealth();
                blows.append(" F");
            }).client(SmokeRun::flow).each(this::blow, () -> {
            }).check(p -> {
                LOG.info("SMOKE blows {}:{}", w.id, blows);
                LOG.info("SMOKE morph to {}: weapon {}, husk {} -> {}", w.id, data(p).weapon, number, husk.getHealth());
                // Меч і ланцюг мають дістати й самі, не лише хвилею попереднього удару
                return data(p).weapon == w.ordinal() && number - husk.getHealth() > (w == ShadowWeapon.SWORD ? 18 : w == ShadowWeapon.CHAIN ? 12 : 4) && data(p).other == from.ordinal();
            });
        }

        // Ядра пробуджують зброю
        step("before awakening").ticks(6).server(p -> {
            crowd(p, 60).forEach(Entity::discard);
            p.getInventory().clear();
            data(p).awakened = 0;
            arm(p, ShadowWeapon.SWORD, 24);
        });
        step("a core awakens").ticks(16).server(p -> {
            number = p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            p.getInventory().setStack(5, new ItemStack(ModItems.CORE, 2));
            act(p, Net.AWAKEN + ShadowWeapon.SWORD.ordinal());
            act(p, Net.AWAKEN + ShadowWeapon.SWORD.ordinal()); // на другий ранг одного ядра замало
        }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> {
            LOG.info("SMOKE awake: rank {}, cores left {}, damage {} -> {}", data(p).rank(ShadowWeapon.SWORD), p.getInventory().count(ModItems.CORE), number, p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE));
            return data(p).rank(ShadowWeapon.SWORD) == 1 && p.getInventory().count(ModItems.CORE) == 1 && p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) > number + 0.5;
        }).photo();
        step("awake to the brink").ticks(30).server(p -> {
            p.getInventory().setStack(5, new ItemStack(ModItems.CORE, 9));
            act(p, Net.AWAKEN + ShadowWeapon.SWORD.ordinal());
            act(p, Net.AWAKEN + ShadowWeapon.SWORD.ordinal());
        }).check(p -> data(p).rank(ShadowWeapon.SWORD) == 3 && p.getInventory().count(ModItems.CORE) == 0).clientCheck(() -> ShadowWeaponItem.rank(mc.player.getMainHandStack()) == 3).photo();
        step("menu awakened").ticks(16).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_3, 0, 0);
            for (int i = 0; i < 2; i++) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }).photo();
        step("awakening survives saving").client(() -> mc.setScreen(null)).server(p -> {
            NbtCompound saved = p.writeNbt(new NbtCompound());
            data(p).awakened = 0;
            p.readNbt(saved);
        }).check(p -> data(p).rank(ShadowWeapon.SWORD) == 3);

        // Розлом: ключ, хвилі, ядра
        step("rift opens").ticks(28).server(p -> {
            data(p).awakened = 0;
            arm(p, ShadowWeapon.SWORD, 34);
            p.getServerWorld().setTimeOfDay(14500);
            p.setStackInHand(Hand.OFF_HAND, new ItemStack(ModItems.RIFT_KEY, 2));
            p.getOffHandStack().use(p.getWorld(), p, Hand.OFF_HAND);
        }).client(() -> view(Perspective.FIRST_PERSON)).film(4).check(p -> data(p).rift != null && p.getOffHandStack().getCount() == 1).clientCheck(ua.shadowself.client.ShadowHud::hasRift).photo();
        step("rift wave").ticks(75).film(6).server(p -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 4000, 4, false, false))).check(p -> data(p).rift != null && data(p).rift.wave() == 1 && shades(p) >= 3).photo();
        step("rift fight").ticks(90).film(8).each(p -> p.setHealth(p.getMaxHealth()), this::fight).photo();
        step("rift later waves").ticks(900).client(this::release).server(p -> home(p)).each(p -> {
            for (LivingEntity e : crowd(p, 60)) if (e instanceof ua.shadowself.RiftShade s && s.age > 12 && s.kind() != ua.shadowself.RiftShade.Kind.GUARDIAN) s.damage(p.getDamageSources().playerAttack(p), 500);
        }, () -> {
        }).until(p -> crowd(p, 60).stream().anyMatch(e -> e instanceof ua.shadowself.RiftShade s && s.kind() == ua.shadowself.RiftShade.Kind.GUARDIAN)).check(p -> data(p).rift != null && data(p).rift.wave() == 4);
        step("rift guardian").ticks(60).film(5).server(p -> home(p)).photo();
        step("rift closes").ticks(200).server(p -> {
            home(p);
            number = data(p).rifts;
            crowd(p, 60).forEach(e -> e.damage(p.getDamageSources().playerAttack(p), 9000));
        }).until(p -> data(p).rifts > number).check(p -> {
            LOG.info("SMOKE rift: closed {}, level {}", data(p).rifts, data(p).level);
            return data(p).rifts == number + 1 && data(p).rift == null;
        }).photo();
        step("rift leaves cores").ticks(70).client(() -> view(Perspective.THIRD_PERSON_BACK)).server(p -> p.teleport(p.getServerWorld(), 0.5, GROUND, 8.5, 0, 0)).check(p -> {
            int cores = p.getInventory().count(ModItems.CORE);
            for (ItemEntity e : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(30), e -> e.getStack().isOf(ModItems.CORE))) cores += e.getStack().getCount(); // однакові злипаються
            LOG.info("SMOKE rift: {} cores", cores);
            return cores >= 4 && p.getServerWorld().getEntitiesByClass(ua.shadowself.RiftEntity.class, p.getBoundingBox().expand(60), e -> true).isEmpty();
        }).clientCheck(() -> !ua.shadowself.client.ShadowHud.hasRift());
        // Уночі розлом відкривається сам, а вдосвіта затягується
        step("rift by night").ticks(9000).server(p -> {
            p.getServer().getTickManager().setTickRate(200);
            p.getInventory().clear();
            arm(p, ShadowWeapon.SWORD, 12);
            data(p).riftDay = -1;
        }).until(p -> data(p).rift != null).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            LOG.info("SMOKE rift by night: {}", data(p).rift == null ? "none" : p.distanceTo(data(p).rift) + " blocks away");
            return data(p).rift != null && p.distanceTo(data(p).rift) > 15;
        });
        step("rift compass").ticks(12).client(() -> {
            release();
            view(Perspective.FIRST_PERSON);
        }).photo();
        step("rift heals at dawn").ticks(60).server(p -> p.getServerWorld().setTimeOfDay(23500)).check(p -> data(p).rift == null && data(p).riftDay >= 0);
        rift("duel rift level 8", 8, ShadowWeapon.SWORD);
        rift("duel rift level 30", 30, ShadowWeapon.SCYTHE);
        step("arsenal closed").server(p -> {
            crowd(p, 90).forEach(Entity::discard);
            if (data(p).rift != null) data(p).rift.vanish();
            crowd(p, 90).forEach(Entity::discard);
            p.getInventory().clear();
            p.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
            data(p).flags = 0;
            data(p).weapon = -1;
            data(p).awakened = 0;
            p.getServerWorld().setTimeOfDay(13200);
            home(p);
        }).client(() -> mc.player.setPitch(0));
    }

    private int wave;

    private static int shades(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(ua.shadowself.RiftShade.class, p.getBoundingBox().expand(60), e -> true).size();
    }

    /** Простий боєць проти цілого розлому: скільки це триває і чого коштує. */
    private void rift(String name, int level, ShadowWeapon w) {
        step(name).ticks(4200).server(p -> {
            crowd(p, 90).forEach(Entity::discard);
            p.getServerWorld().setTimeOfDay(14500);
            arm(p, w, level);
            data(p).riftDay = -1;
            hurt = 0;
            fightStart = p.getWorld().getTime();
            number = data(p).rifts;
            if (level >= 25) act(p, Net.ARMOR);
            wave = 0;
            ua.shadowself.Rifts.call(p);
        }).client(() -> view(Perspective.FIRST_PERSON)).each(p -> {
            float cut = p.getMaxHealth() - p.getHealth();
            if (cut > 7) LOG.info("SMOKE rift: {} hp at once from {}, {} ticks since the last look, {}", cut, p.getRecentDamageSource() == null ? null : p.getRecentDamageSource().getAttacker() instanceof RiftShade r ? r.kind() + " " + r.plot() : p.getRecentDamageSource(), p.age - looked, crowd(p, 60).size());
            looked = p.age;
            hurt += cut;
            p.setHealth(p.getMaxHealth());
            if (data(p).rift != null && data(p).rift.wave() != wave) {
                wave = data(p).rift.wave();
                LOG.info("SMOKE rift: level {} wave {} after {} s, lost {} hp", level, wave, (p.getWorld().getTime() - fightStart) / 20f, hurt);
            }
        }, this::fight).until(p -> data(p).rifts > number).check(p -> {
            LOG.info("SMOKE duel {}: {} s, lost {} hp, waves done {}", name, (p.getWorld().getTime() - fightStart) / 20f, hurt, data(p).rifts > number);
            return data(p).rifts > number;
        });
    }

    private boolean worked;
    private int looked;
    private volatile String pain = "never";
    private final java.util.List<Entity> LOST = new java.util.ArrayList<>();

    /** Одна навичка: потрібна форма, ворог попереду, застосувати, сфотографувати. */
    private void skill(Skill.Set set, Skill k) {
        step("skill " + set.name().toLowerCase() + " " + k.id()).ticks(k == Skill.METEOR || k == Skill.DRAGON ? 24 : k == Skill.STARS || k == Skill.VORTEX || k == Skill.RAIN ? 18 : k == Skill.BLADE_WAVE || k == Skill.GUST || k == Skill.HARVEST ? 5 : 9).server(p -> {
            ShadowData d = data(p);
            for (ShadowEntity e : d.shadows) e.discard();
            d.shadows.clear();
            d.level = 50;
            d.absorbed = "";
            d.charges = 0;
            d.flags = set == Skill.Set.FORM ? ShadowData.FORM : set == Skill.Set.ARMOR ? ShadowData.ARMOR : set == Skill.Set.WINGS ? ShadowData.WINGS : set == Skill.Set.BOSSES ? ShadowData.TROPHY : 0;
            if (k.trophy() != null) give(p, k.trophy(), true);
            if (set == Skill.Set.BEAST) { // чужа шкура: павук, а перед ним був кріпер
                ua.shadowself.Morph.teach(p, EntityType.CREEPER, EntityType.SPIDER);
                for (String skin : new String[]{"minecraft:creeper", "minecraft:spider"}) ua.shadowself.Morph.become(p, d, skin, 1);
            }
            d.weapon = set.weapon() ? ShadowWeapon.valueOf(set.name()).ordinal() : -1;
            p.setStackInHand(Hand.MAIN_HAND, set.weapon() ? new ItemStack(ModItems.WEAPONS[d.weapon]) : ItemStack.EMPTY);
            p.clearStatusEffects();
            ready(p);
            home(p);
            if (k == Skill.DIVE) p.teleport(p.getServerWorld(), 0.5, GROUND + 9, 0.5, 0, 0);
            enemy(p, 4.5);
            husk.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(90);
            husk.setHealth(k == Skill.ABSORB ? 20 : 90);
            p.setOnGround(k != Skill.DIVE);
            if (set == Skill.Set.CONTROL) {
                ShadowEntity e = ShadowEntity.release(p, d, ShadowEntity.Mode.SCOUT, p.getPos());
                e.refreshPositionAndAngles(0.5, GROUND, 2.5, 0, 0);
                e.steer(p, 0, 0, 0);
            }
            if (d.steed != null) {
                p.stopRiding();
                d.steed.discard();
                d.steed = null;
            }
            if (set == Skill.Set.PACK) for (int i = 0; i < 4; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos().add(i - 1.5, 0, -1)).age = ShadowEntity.RISE;
            if (set == Skill.Set.STEED) act(p, Net.STEED);
            if (set == Skill.Set.PACK || set == Skill.Set.STEED) d.set(set == Skill.Set.PACK ? ShadowData.PACK : ShadowData.STEED, true);
            worked = Skills.use(p, k);
        }).client(() -> {
            ShadowFx.clear();
            view(Perspective.THIRD_PERSON_BACK);
        }).check(p -> {
            LOG.info("SMOKE skill {} {}: worked {}, husk {} of 90", set, k, worked, husk.getHealth());
            return worked && (k != Skill.ABSORB || data(p).absorbed.equals("HORDE"));
        }).photo();
    }

    /** Додому у верхній світ, хоч де б безлад його лишив. */
    private void up(ServerPlayerEntity p) {
        p.stopRiding();
        if (Abyss.within(p)) go(p.getServer().getOverworld(), p);
        home(p);
    }

    private static void go(ServerWorld w, ServerPlayerEntity p) {
        p.teleport(w, 0.5, GROUND, 0.5, 0, 0);
    }

    /** Кілька хвилин безладу, а потім усе вимкнути й перевірити, що по ньому нічого не лишилось. */
    private void chaosRound(int n) {
        step("chaos " + n).ticks(3000).server(p -> {
            rnd.setSeed(seed + n);
            fallen = 0;
            slowest = 0;
            Slow.worst = 0;
            LOG.info("SMOKE chaos seed {}", seed + n);
            p.getServer().getTickManager().setTickRate(50);
            p.getServer().getGameRules().get(GameRules.DO_MOB_GRIEFING).set(false, p.getServer());
            if (n % 2 == 0) go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
            else home(p);
        }).each(this::chaos, this::fumble);
        step("chaos with the rebel " + n).ticks(700).server(p -> {
            data(p).level = 25;
            data(p).tamed = false;
            data(p).flags = 0;
            up(p);
            act(p, Net.REBEL);
        }).each(this::chaos, this::fumble);
        step("calm down " + n).ticks(20).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            if (data(p).rift != null) data(p).rift.vanish();
            crowd(p, 120).forEach(net.minecraft.entity.Entity::discard);
            up(p);
        }).client(this::release);
        step("everything off " + n).ticks(460).server(p -> {
            calm = p.age + 120;
            if (Abyss.within(p)) up(p); // саме стікав униз, коли все спинилось
            ShadowData d = data(p);
            d.level = 50;
            for (int a : new int[]{Net.FORM, Net.ARMOR, Net.WINGS, Net.SHIELD, Net.MEDITATE}) {
                int flag = a == Net.FORM ? ShadowData.FORM : a == Net.ARMOR ? ShadowData.ARMOR : a == Net.WINGS ? ShadowData.WINGS : a == Net.SHIELD ? ShadowData.SHIELD : ShadowData.MEDITATE;
                if (d.has(flag)) act(p, a);
            }
            if (d.has(ShadowData.MORPH)) act(p, Net.MASK); // безлад міг перекинути на когось, а чужа шкура сама не злазить
            if (d.weapon >= 0) act(p, Net.WEAPON + d.weapon);
            act(p, Net.RECALL);
            if (d.steed != null && p.getVehicle() == d.steed) act(p, Net.STEED); // у сідлі клавіша відпускає скакуна, а пішки кличе нового
            else if (d.steed != null) d.steed.discard();
            act(p, Net.MOVE + ua.shadowself.Agile.STAND);
        }).until(p -> p.age > calm && data(p).shadows.isEmpty()).check(p -> { // розвідниця з краю світу летить додому до двадцяти секунд
            ShadowData d = data(p);
            int left = p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(200), e -> e instanceof ShadowEntity || e instanceof ua.shadowself.ShadowSteed || e instanceof ua.shadowself.RebelShadow || e instanceof ua.shadowself.RiftShade).size()
                    + p.getServerWorld().getEntitiesByClass(ua.shadowself.ShadowBolt.class, p.getBoundingBox().expand(200), e -> e.age > 220).size();
            for (Entity e : p.getServerWorld().getEntitiesByClass(Entity.class, p.getBoundingBox().expand(200), e -> !(e instanceof ServerPlayerEntity) && !(e instanceof ItemEntity))) LOG.info("SMOKE still here: {} at {}, age {}", e.getType(), e.getPos(), e.age);
            boolean clean = true;
            for (var a : List.of(EntityAttributes.GENERIC_SCALE, EntityAttributes.GENERIC_MOVEMENT_SPEED, EntityAttributes.GENERIC_ARMOR, EntityAttributes.GENERIC_STEP_HEIGHT, EntityAttributes.GENERIC_ATTACK_DAMAGE, EntityAttributes.PLAYER_SNEAKING_SPEED)) {
                for (var m : p.getAttributeInstance(a).getModifiers()) if (m.id().getNamespace().equals("shadowself") && !m.id().getPath().startsWith("gift_")) { // дари спогадів лишаються назавжди
                    clean = false;
                    LOG.error("SMOKE left over: {}", m);
                }
            }
            LOG.info("SMOKE after chaos: flags {}, weapon {}, shadows {}, entities {}, fell out {} times, slowest average tick {} ms, single {} ms, in a wall {}", d.flags, d.weapon, d.shadows.size(), left, fallen, slowest, Slow.worst, p.isInsideWall());
            return !d.active() && d.weapon < 0 && d.shadows.isEmpty() && left == 0 && clean && !p.isInsideWall() && fallen == 0 && !Abyss.within(p) && ua.shadowself.Memories.current(p) == -1;
        }).clientCheck(() -> mc.getCameraEntity() == mc.player && mc.player.getHeight() > 1.7f).photo();
    }

    private void script() {
        if (System.getProperty("smoke.part", "").equals("wild")) { // справжній світ із горами й водою: чи росте там капище
            wild();
            return;
        }
        step("build the site").ticks(60).server(p -> {
            ServerWorld w = p.getServerWorld();
            GameRules r = w.getGameRules();
            r.get(GameRules.DO_DAYLIGHT_CYCLE).set(false, w.getServer());
            r.get(GameRules.DO_MOB_SPAWNING).set(false, w.getServer());
            r.get(GameRules.DO_WEATHER_CYCLE).set(false, w.getServer());
            for (Entity e : w.iterateEntities()) if (e instanceof net.minecraft.entity.mob.MobEntity) LOST.add(e); // хто встиг народитися, поки правил ще не було
            for (Entity e : LOST) {
                LOG.info("SMOKE wild: {}", e);
                e.discard();
            }
            // Голос і нові сторінки перевіряє Tale, а решті знімків вони лише заважали б
            ua.shadowself.Lore.get(p).said = -1;
            ua.shadowself.Lore.get(p).open = (1L << ua.shadowself.Lore.Page.values().length) - 1;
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

        int rounds = Integer.getInteger("smoke.chaos", 0);
        if (rounds > 0) { // лише хаос: швидка перевірка на витривалість
            for (int i = 1; i <= rounds; i++) chaosRound(i);
            return;
        }

        String reel = System.getProperty("smoke.reel", "");
        switch (System.getProperty("smoke.part", "")) {
            case "foes" -> {
                site();
                if (reel.isEmpty()) foes();
                else foeFilms();
                return;
            }
            case "trail" -> {
                site();
                if (reel.isEmpty()) trail();
                else poolFilms();
                return;
            }
            case "flow" -> { // бій так, як його бачить гравець
                site();
                flowFilms();
                return;
            }
            case "looks" -> { // зброя кожного покоління в русі
                reels();
                site();
                drawFilms();
                return;
            }
            case "wrath" -> {
                site();
                if (reel.isEmpty()) wrath();
                else wrathFilms();
                return;
            }
            case "tricks" -> {
                site();
                if (reel.isEmpty()) patterns();
                else patternFilms();
                return;
            }
            case "summit" -> {
                site();
                if (reel.isEmpty()) summit();
                else summitFilms();
                return;
            }
            case "abyss" -> {
                site();
                if (reel.isEmpty()) abyss();
                else abyssFilms();
                return;
            }
            case "past" -> {
                site();
                if (reel.isEmpty()) memories();
                else pastFilms();
                return;
            }
            case "living" -> {
                site();
                if (reel.isEmpty()) living();
                else livingFilms();
                return;
            }
            case "guide" -> { // підказки після бою з бунтівною тінню
                site();
                foes();
                trail();
                return;
            }
            case "news" -> {
                site();
                if (reel.isEmpty()) news();
                else newsFilms();
                return;
            }
            case "beasts" -> {
                site();
                beastFilms();
                return;
            }
            case "kin" -> {
                site();
                if (reel.isEmpty()) kin();
                else kinFilms();
                return;
            }
            case "dusk" -> {
                site();
                if (reel.isEmpty()) dusk();
                else duskFilms();
                return;
            }
            case "gala" -> {
                site();
                if (reel.isEmpty()) gala();
                else galaFilms();
                return;
            }
            case "duo" -> {
                site();
                meadow();
                if (reel.isEmpty()) duo();
                else duoFilms();
                return;
            }
            case "duel" -> { // чи можна цих ворогів перемогти: б'ється проста машина, що лише йде й клацає
                site();
                for (int wits : new int[]{0, 100, 200}) { // однаковий боєць у залізі проти простих, кмітливих і нещадних
                    step("wits " + wits).ticks(10).server(p -> {
                        wits(p, wits);
                        int k = 0;
                        for (var i : new net.minecraft.item.Item[]{Items.IRON_BOOTS, Items.IRON_LEGGINGS, Items.IRON_CHESTPLATE, Items.IRON_HELMET}) p.getInventory().armor.set(k++, new ItemStack(i));
                    });
                    rift("duel rift level 8", 8, ShadowWeapon.SWORD);
                    rift("duel rift level 15", 15, ShadowWeapon.SWORD);
                    rift("duel rift level 30", 30, ShadowWeapon.SCYTHE);
                    duel("duel rebel level 25", 25, ShadowWeapon.SWORD, 0, 2400);
                    duel("duel rebel level 25 again", 25, ShadowWeapon.SWORD, 0, 2400);
                }
                return;
            }
            case "wits" -> {
                site();
                if (reel.isEmpty()) cunning();
                else {
                    meadow();
                    cunningFilms();
                }
                return;
            }
            case "kith" -> {
                site();
                if (reel.isEmpty()) kith();
                else {
                    meadow();
                    kithFilms();
                }
                return;
            }
            case "mute" -> {
                site();
                if (reel.isEmpty()) mute();
                else {
                    meadow();
                    muteFilms();
                }
                return;
            }
            case "frost" -> {
                site();
                if (reel.isEmpty()) winter();
                else {
                    meadow();
                    winterFilms();
                }
                return;
            }
            case "tide" -> {
                site();
                if (reel.isEmpty()) seafarers();
                else {
                    meadow();
                    seafarerFilms();
                }
                return;
            }
            case "sky" -> {
                site();
                if (reel.isEmpty()) skyfarers();
                else {
                    meadow();
                    skyfarerFilms();
                }
                return;
            }
            case "heave" -> {
                site();
                meadow();
                if (reel.isEmpty()) heave();
                else heaveFilms();
                return;
            }
            case "road" -> {
                site();
                if (reel.isEmpty()) wayfarers();
                else {
                    meadow();
                    wayfarerFilms();
                }
                return;
            }
            case "omen" -> {
                site();
                if (reel.isEmpty()) omens();
                else {
                    meadow();
                    omenFilms();
                }
                return;
            }
            case "blows" -> {
                site();
                if (reel.isEmpty()) blows();
                else {
                    meadow();
                    step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
                    blowFilms();
                }
                return;
            }
            case "yoke" -> {
                site();
                meadow();
                if (reel.isEmpty()) yoke();
                else yokeFilms();
                return;
            }
            case "pair" -> {
                site();
                meadow();
                if (reel.isEmpty()) pairs();
                else pairFilms();
                return;
            }
            case "band" -> {
                site();
                meadow();
                if (reel.isEmpty()) band();
                else bandFilms();
                return;
            }
            case "gloom" -> {
                site();
                if (reel.isEmpty()) gloom();
                else {
                    meadow();
                    gloomFilms();
                }
                return;
            }
            case "marvel" -> {
                site();
                if (reel.isEmpty()) {
                    marvel();
                    habit();
                    rivals();
                    gloom();
                } else {
                    marvelFilms();
                    habitFilms();
                    rivalFilms();
                    gloomFilms();
                }
                return;
            }
            case "feast" -> {
                site();
                if (reel.isEmpty()) feast();
                else feastFilms();
                return;
            }
            case "bottom" -> {
                site();
                if (reel.isEmpty()) nadir();
                else nadirFilms();
                return;
            }
            case "lore" -> {
                site();
                if (reel.isEmpty()) tale();
                else taleFilms();
                return;
            }
            case "chain" -> {
                site();
                if (reel.isEmpty()) kusari();
                else chainFilms();
                return;
            }
            default -> {
            }
        }
        if (Boolean.getBoolean("smoke.motion")) { // лише рухи
            site();
            motion();
            if (!reel.isEmpty()) films();
            return;
        }
        if (Boolean.getBoolean("smoke.herd")) { // лише зграя й скакун
            site();
            if (reel.isEmpty()) herd();
            else herdFilms();
            return;
        }
        if (Boolean.getBoolean("smoke.life")) { // лише живе тіло
            site();
            if (reel.isEmpty()) alive();
            else lifeFilms();
            return;
        }
        if (Boolean.getBoolean("smoke.limbs")) { // лише відсікання
            site();
            limbs();
            if (!reel.isEmpty()) cuts();
            return;
        }
        if (!reel.isEmpty()) {
            if (!reel.equals("motion")) reels();
            site();
            films();
            if (!reel.equals("motion")) {
                cuts();
                herdFilms();
                lifeFilms();
                foeFilms();
                poolFilms();
                chainFilms();
                summitFilms();
                wrathFilms();
                patternFilms();
            }
            return;
        }
        if (Boolean.getBoolean("smoke.arsenal")) { // лише зброя й розломи
            arsenal();
            return;
        }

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
        // Очима тіні вдарити власне тіло: сервер не повинен викинути
        step("hit own body").ticks(20).server(p -> ready(p)).client(() -> {
            var shadow = mc.getCameraEntity();
            Vec3d to = mc.player.getEyePos().subtract(shadow.getEyePos());
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            click(0);
        }).each(p -> {
        }, () -> click(0)).clientCheck(() -> mc.getNetworkHandler() != null && mc.world != null && mc.getNetworkHandler().getConnection().isOpen());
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
            ready(p);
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

        // Кожна навичка кожного набору
        step("before skills").server(p -> p.getServerWorld().setTimeOfDay(5000));
        java.util.Set<Skill> seen = new java.util.HashSet<>();
        for (Skill.Set set : Skill.Set.values()) for (Skill k : set.skills) if (set != Skill.Set.TRICKS && k != Skill.RETURN && seen.add(k)) skill(set, k); // диву потрібне своє місце: їх перевіряє Marvel
        step("jaws").ticks(16).server(p -> {
            data(p).flags = 0;
            data(p).weapon = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            data(p).absorbed = "";
            data(p).charges = 0;
            ready(p);
            home(p);
            enemy(p, 5);
            husk.setHealth(3);
            worked = Skills.use(p, Skill.ABSORB);
        }).client(() -> {
            ShadowFx.clear();
            view(Perspective.FIRST_PERSON);
        }).check(p -> worked).photo();
        step("dash trail").ticks(7).server(p -> {
            husk.discard();
            p.teleport(p.getServerWorld(), -6, GROUND, 6, -90, 0);
            data(p).weapon = ShadowWeapon.SWORD.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[ShadowWeapon.SWORD.ordinal()]));
            ready(p);
            worked = Skills.use(p, Skill.DASH);
        }).client(() -> {
            ShadowFx.clear();
            view(Perspective.THIRD_PERSON_FRONT);
        }).check(p -> worked).photo();
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.SWORD, ShadowWeapon.SCYTHE, ShadowWeapon.SPEAR, ShadowWeapon.GAUNTLETS}) {
            step("ready to swing " + w.id).ticks(14).server(p -> {
                home(p);
                p.clearStatusEffects();
                data(p).weapon = w.ordinal();
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[w.ordinal()]));
            }).client(() -> view(Perspective.FIRST_PERSON));
            step("swing " + w.id).ticks(4).client(() -> {
                ShadowFx.clear();
                mc.player.swingHand(Hand.MAIN_HAND);
            }).photo();
        }
        step("claws").ticks(4).server(p -> {
            data(p).weapon = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            enemy(p, 5);
            ShadowEntity e = ShadowEntity.release(p, data(p), ShadowEntity.Mode.SCOUT, p.getPos());
            e.refreshPositionAndAngles(0.5, GROUND, 2.6, 0, 0);
            e.steer(p, 0, 0, 0);
            ready(p);
            worked = Skills.use(p, Skill.CLAW);
        }).check(p -> worked).photo();
        step("spears in flight").ticks(5).server(p -> {
            for (ShadowEntity e : data(p).shadows) e.discard();
            data(p).weapon = ShadowWeapon.JAVELIN.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[ShadowWeapon.JAVELIN.ordinal()]));
            husk.discard();
            ready(p);
            worked = Skills.use(p, Skill.TRIPLE);
        }).client(ShadowFx::clear).check(p -> worked).photo();
        // Комбо: скувати й ударити зі спини
        step("combo").ticks(12).server(p -> {
            data(p).weapon = ShadowWeapon.DAGGER.ordinal();
            data(p).flags = 0;
            data(p).combos = 0;
            data(p).lastSkill = null;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[ShadowWeapon.DAGGER.ordinal()]));
            p.clearStatusEffects();
            ready(p);
            home(p);
            enemy(p, 5);
            worked = Skills.use(p, Skill.BIND) && Skills.use(p, Skill.BACKSTAB);
        }).client(() -> {
            ShadowFx.clear();
            view(Perspective.THIRD_PERSON_BACK);
        }).check(p -> worked && data(p).combos == 1 << Combo.EXECUTION.ordinal() && data(p).comboUntil > p.getWorld().getTime()).photo();
        // Плівки
        step("form for film").ticks(16).server(p -> {
            husk.discard();
            data(p).weapon = ShadowWeapon.SWORD.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.WEAPONS[ShadowWeapon.SWORD.ordinal()]));
            home(p);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_FRONT);
            mc.options.getFov().setValue(48);
        });
        chain("tp sword", ShadowWeapon.SWORD, 14, Perspective.THIRD_PERSON_FRONT);
        chain("tp dagger", ShadowWeapon.DAGGER, 11, Perspective.THIRD_PERSON_FRONT);
        chain("tp scythe", ShadowWeapon.SCYTHE, 19, Perspective.THIRD_PERSON_FRONT);
        chain("tp spear", ShadowWeapon.SPEAR, 14, Perspective.THIRD_PERSON_BACK);
        chain("tp fists", ShadowWeapon.GAUNTLETS, 12, Perspective.THIRD_PERSON_FRONT);
        chain("fp sword", ShadowWeapon.SWORD, 14, Perspective.FIRST_PERSON);
        chain("fp scythe", ShadowWeapon.SCYTHE, 19, Perspective.FIRST_PERSON);
        chain("fp spear", ShadowWeapon.SPEAR, 13, Perspective.FIRST_PERSON);
        chain("fp fists", ShadowWeapon.GAUNTLETS, 11, Perspective.FIRST_PERSON);
        step("hooks work").clientCheck(() -> {
            LOG.info("SMOKE hooks: wrist {}, trail {}, view {}", ShadowPose.wrists, ShadowPose.trails, ShadowPose.views);
            return ShadowPose.wrists > 0 && ShadowPose.trails > 0 && ShadowPose.views > 0;
        });
        step("left handed").ticks(8).server(p -> p.setMainArm(net.minecraft.util.Arm.LEFT)).client(() -> mc.options.getMainArm().setValue(net.minecraft.util.Arm.LEFT));
        chain("tp left", ShadowWeapon.SWORD, 14, Perspective.THIRD_PERSON_FRONT);
        chain("fp left", ShadowWeapon.SWORD, 14, Perspective.FIRST_PERSON);
        step("right handed").ticks(8).server(p -> p.setMainArm(net.minecraft.util.Arm.RIGHT)).client(() -> mc.options.getMainArm().setValue(net.minecraft.util.Arm.RIGHT));
        // Крила й удари: руки не мають проходити крізь перетинку
        step("wings for the fight").ticks(16).server(p -> act(p, Net.WINGS));
        chain("tp winged", ShadowWeapon.SWORD, 14, Perspective.THIRD_PERSON_BACK);
        step("wings folded").ticks(16).server(p -> act(p, Net.WINGS));
        // Меч у формі тіні теж видно
        step("form with a sword").ticks(20).server(p -> act(p, Net.FORM));
        chain("tp form", ShadowWeapon.SWORD, 14, Perspective.THIRD_PERSON_FRONT);
        step("form off again").ticks(16).server(p -> act(p, Net.FORM));
        // Удар на бігу: ноги біжать далі
        step("run up").ticks(10).server(p -> p.teleport(p.getServerWorld(), 0.5, GROUND, -16, 0, 0)).client(() -> mc.options.forwardKey.setPressed(true));
        for (int i = 1; i <= 2; i++) step("tp running " + i).ticks(12).film(1).client(() -> mc.player.swingHand(Hand.MAIN_HAND));
        step("run down").ticks(4).client(() -> mc.options.forwardKey.setPressed(false));
        // Замах без прицілу ранить того, хто збоку в межах дуги
        step("arc hits aside").ticks(8).server(p -> {
            home(p);
            enemy(p, 2);
            Vec3d side = p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 50).multiply(2.4));
            husk.refreshPositionAndAngles(side.x, side.y, side.z, 0, 0);
            husk.setAiDisabled(true);
            data(p).arcAt = -1000;
        });
        step("tp arc").ticks(9).film(1).client(() -> mc.player.swingHand(Hand.MAIN_HAND)).check(p -> {
            LOG.info("SMOKE arc: husk {} of {}", husk.getHealth(), husk.getMaxHealth());
            return husk.getHealth() < husk.getMaxHealth();
        }).photo();
        step("arc in own eyes").ticks(16).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.getFov().setValue(70);
        });
        step("fp arc").ticks(9).film(1).client(() -> mc.player.swingHand(Hand.MAIN_HAND));
        step("arc spares the one behind").ticks(8).server(p -> {
            husk.setHealth(husk.getMaxHealth());
            Vec3d back = p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180).multiply(2));
            husk.refreshPositionAndAngles(back.x, back.y, back.z, 0, 0);
            husk.setVelocity(Vec3d.ZERO);
            data(p).arcAt = -1000;
        });
        step("arc missed").ticks(8).client(() -> mc.player.swingHand(Hand.MAIN_HAND)).check(p -> husk.getHealth() == husk.getMaxHealth());
        // Дракон і жителі не їстівні
        step("not food").server(p -> husk.discard()).check(p -> {
            var villager = net.minecraft.entity.EntityType.VILLAGER.create(p.getServerWorld());
            var dragon = net.minecraft.entity.EntityType.ENDER_DRAGON.create(p.getServerWorld());
            villager.setHealth(1);
            dragon.setHealth(1);
            return !ua.shadowself.Absorbed.edible(data(p), villager) && !ua.shadowself.Absorbed.edible(data(p), dragon);
        });
        step("empty hands").ticks(12).server(p -> {
            data(p).weapon = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        });
        step("own eyes").ticks(8).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.getFov().setValue(70);
        });
        for (Moves a : new Moves[]{Moves.PUSH, Moves.RAISE, Moves.PULL, Moves.SLAM, Moves.ROAR, Moves.GRASP}) {
            step("fp " + a.name().toLowerCase()).ticks(18).film(2).client(() -> ShadowPose.play(mc.player.getId(), a));
        }
        step("own claws").ticks(18).server(p -> act(p, Net.FORM)).photo();
        step("fp claw").ticks(8).film(2).client(() -> mc.player.swingHand(Hand.MAIN_HAND));
        step("claws away").ticks(16).server(p -> act(p, Net.FORM));
        step("third view").ticks(6).client(() -> {
            view(Perspective.THIRD_PERSON_FRONT);
            mc.options.getFov().setValue(48);
        });
        for (Moves a : new Moves[]{Moves.PUSH, Moves.RAISE, Moves.KNEEL, Moves.ROAR, Moves.CROSS, Moves.SLAM, Moves.THROW, Moves.LEAP}) {
            step("tp " + a.name().toLowerCase()).ticks(18).film(2).client(() -> ShadowPose.play(mc.player.getId(), a));
        }
        step("shadow run").ticks(24).film(5).server(p -> {
            act(p, Net.FORM);
            p.teleport(p.getServerWorld(), 0.5, GROUND, -14, 0, 0);
        }).client(() -> {
            mc.options.forwardKey.setPressed(true);
            mc.options.sprintKey.setPressed(true);
        });
        step("shadow run side").ticks(12).photo().film(5).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.getFov().setValue(70);
        });
        step("stops").ticks(6).client(() -> view(Perspective.THIRD_PERSON_FRONT));
        step("melting").ticks(16).film(3).client(() -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
            mc.options.sneakKey.setPressed(true);
        });
        step("rising").ticks(16).film(3).client(() -> mc.options.sneakKey.setPressed(false));
        step("armor flows").ticks(18).film(3).server(p -> {
            act(p, Net.FORM);
            home(p);
            act(p, Net.ARMOR);
        });
        step("high armor").ticks(6).photo();
        step("high armor back").ticks(8).client(() -> view(Perspective.THIRD_PERSON_BACK)).photo();
        step("armor off").ticks(16).server(p -> act(p, Net.ARMOR));
        step("cloak in the wind").ticks(18).film(5).photo().server(p -> {
            p.teleport(p.getServerWorld(), 0.5, GROUND, -14, 0, 0);
            act(p, Net.ARMOR);
        }).client(() -> {
            mc.options.forwardKey.setPressed(true);
            mc.options.sprintKey.setPressed(true);
        });
        step("wings open").ticks(24).film(4).server(p -> {
            act(p, Net.ARMOR);
            act(p, Net.WINGS);
            home(p);
        }).client(() -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
            view(Perspective.THIRD_PERSON_BACK);
        }).photo();
        step("wings beat").ticks(28).film(4).client(() -> mc.options.jumpKey.setPressed(true)).photo();
        step("wings away").ticks(26).server(p -> act(p, Net.WINGS)).client(() -> mc.options.jumpKey.setPressed(false));
        step("dark meditation").ticks(60).film(9).server(p -> {
            home(p);
            act(p, Net.MEDITATE);
        }).client(() -> view(Perspective.FIRST_PERSON)).photo();
        step("meditation aside").ticks(6).client(() -> view(Perspective.THIRD_PERSON_FRONT)).photo();
        step("wake").ticks(16).server(p -> act(p, Net.MEDITATE));

        step("absorbed power works").ticks(30).server(p -> {
            data(p).flags = 0;
            data(p).weapon = -1;
            for (ShadowEntity e : data(p).shadows) e.discard();
            data(p).shadows.clear();
            husk.discard();
            data(p).absorbed = "HORDE";
            data(p).charges = 2;
            ready(p);
            worked = Skills.use(p, Skill.ABSORB);
        }).check(p -> worked && data(p).charges == 1 && data(p).shadows.size() == 4);

        // Панель сама перемикається на щойно взяту форму
        step("sword on the bar").server(p -> {
            for (ShadowEntity e : data(p).shadows) e.discard();
            home(p);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            ready(p);
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
        }).client(() -> view(Perspective.FIRST_PERSON)).clientCheck(() -> SkillBar.current() == Skill.Set.SWORD).photo();
        step("first button uses the sword skill").server(p -> ready(p)).client(() -> SkillBar.press(mc, 0))
                .check(p -> data(p).readyAt[Skill.DASH.ordinal()] > 0);
        step("wings on the bar").server(p -> act(p, Net.WINGS)).clientCheck(() -> SkillBar.current() == Skill.Set.WINGS);
        step("back to the sword").server(p -> act(p, Net.WINGS)).clientCheck(() -> SkillBar.current() == Skill.Set.SWORD);

        // Калюжа під залізними дверима
        step("puddle").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int x = -4; x <= 4; x++) for (int y = 0; y < 3; y++) if (x != 0 || y == 2) w.setBlockState(new BlockPos(x, GROUND + y, 4), Blocks.STONE_BRICKS.getDefaultState());
            w.setBlockState(new BlockPos(0, GROUND, 4), Blocks.IRON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH), 18);
            w.setBlockState(new BlockPos(0, GROUND + 1, 4), Blocks.IRON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH).with(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
            act(p, Net.WEAPON + ShadowWeapon.SWORD.ordinal());
            data(p).size = 1;
            home(p);
            act(p, Net.FORM);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.sneakKey.setPressed(true);
        }).check(p -> data(p).has(ShadowData.PUDDLE) && p.getHeight() < 0.3).clientCheck(() -> mc.player.getHeight() < 0.3).photo();
        step("under the door").ticks(30).client(() -> mc.options.forwardKey.setPressed(true)).check(p -> {
            LOG.info("SMOKE puddle flowed to z {}", p.getZ());
            return p.getZ() > 5;
        });
        step("human again").client(() -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
        }).check(p -> !data(p).has(ShadowData.PUDDLE) && p.getHeight() > 1.5);
        step("the door stops a human").ticks(20).server(p -> {
            act(p, Net.FORM);
            home(p);
        }).client(() -> mc.options.forwardKey.setPressed(true)).check(p -> {
            LOG.info("SMOKE a human stopped at z {}", p.getZ());
            return p.getZ() < 4.7;
        });

        // По стіні вгору і далі по стелі
        step("crawl site").ticks(12).client(() -> mc.options.forwardKey.setPressed(false)).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int x = -4; x <= 4; x++) for (int y = 0; y < 3; y++) w.setBlockState(new BlockPos(x, GROUND + y, 4), Blocks.AIR.getDefaultState(), 18);
            for (int x = -4; x <= 4; x++) for (int z = 3; z < 12; z++) w.setBlockState(new BlockPos(x, GROUND + 6, z), Blocks.STONE_BRICKS.getDefaultState());
            p.teleport(w, 0.5, GROUND, 9.5, 0, 0);
            act(p, Net.FORM);
        });
        step("puddle again").ticks(14).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.sneakKey.setPressed(true);
        }).check(p -> data(p).has(ShadowData.PUDDLE));
        step("up the wall").ticks(22).client(() -> mc.options.forwardKey.setPressed(true)).check(p -> {
            LOG.info("SMOKE crawl: height {}, surface {}", p.getY() - GROUND, data(p).surface);
            return p.getY() > GROUND + 1 && data(p).surface > 2;
        }).photo();
        step("along the ceiling").ticks(26).check(p -> {
            LOG.info("SMOKE crawl: height {}, z {}, surface {}", p.getY() - GROUND, p.getZ(), data(p).surface);
            return p.getY() > GROUND + 5.5 && data(p).surface == 2 && p.getZ() < 11;
        }).photo();
        step("hangs still").ticks(20).client(() -> mc.options.forwardKey.setPressed(false)).check(p -> {
            LOG.info("SMOKE crawl: hangs at {}, surface {}", p.getY() - GROUND, data(p).surface);
            return p.getY() > GROUND + 5.5 && data(p).surface == 2;
        }).photo();
        step("human below the ceiling").ticks(6).client(() -> mc.options.sneakKey.setPressed(false)).check(p -> {
            LOG.info("SMOKE crawl: human at {}, tall {}", p.getY() - GROUND, p.getHeight());
            return !data(p).has(ShadowData.PUDDLE) && p.getHeight() > 1.7 && p.getY() < GROUND + 4.5;
        });
        step("over the top").ticks(14).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int x = -4; x <= 4; x++) for (int z = 3; z < 12; z++) w.setBlockState(new BlockPos(x, GROUND + 6, z), Blocks.AIR.getDefaultState());
            p.teleport(w, 0.5, GROUND, 11, 0, 0);
        }).client(() -> mc.options.sneakKey.setPressed(true));
        step("on top of the wall").ticks(45).client(() -> mc.options.forwardKey.setPressed(true)).check(p -> {
            LOG.info("SMOKE crawl: after the edge height {}, z {}, surface {}", p.getY() - GROUND, p.getZ(), data(p).surface);
            return p.getZ() > 12.2;
        });
        step("down again").ticks(12).client(() -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
        }).server(p -> {
            act(p, Net.FORM);
            home(p);
        });

        // Кишеня
        step("pocket").ticks(15).client(() -> mc.options.forwardKey.setPressed(false)).server(p -> {
            for (int x = -4; x <= 4; x++) for (int y = 0; y < 3; y++) p.getServerWorld().setBlockState(new BlockPos(x, GROUND + y, 4), Blocks.AIR.getDefaultState(), 18);
            home(p);
            data(p).pocket.setStack(3, new ItemStack(Items.DIAMOND, 7));
            act(p, Net.POCKET);
        }).clientCheck(() -> mc.currentScreen instanceof GenericContainerScreen).photo();
        step("pocket survives saving").client(() -> mc.player.closeHandledScreen()).server(p -> {
            NbtCompound saved = p.writeNbt(new NbtCompound());
            data(p).pocket.clear();
            p.readNbt(saved);
        }).check(p -> data(p).pocket.getStack(3).isOf(Items.DIAMOND) && data(p).pocket.getStack(3).getCount() == 7);

        // Повстання тіні
        step("level 25 is the limit").server(p -> {
            data(p).level = 25;
            data(p).tamed = false;
            data(p).xp = 0;
            ShadowLogic.addXp(p, data(p), 5000);
        }).check(p -> data(p).level == 25);
        step("the shadow rebels").ticks(45).server(p -> {
            p.getServerWorld().setTimeOfDay(13200);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 2000, 4, false, false));
            home(p);
            act(p, Net.REBEL);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> data(p).fighting()).photo();
        step("rebel second phase").ticks(100).server(p -> {
            home(p);
            data(p).boss.setHealth(data(p).boss.getMaxHealth() * 0.55f);
        }).check(p -> data(p).fighting() && data(p).boss.phase() == 2).photo();
        step("rebel third phase").ticks(40).server(p -> {
            home(p);
            data(p).boss.setHealth(data(p).boss.getMaxHealth() * 0.25f);
            data(p).boss.refreshPositionAndAngles(0.5, GROUND, 6.5, 180, 0);
        }).check(p -> data(p).fighting() && data(p).boss.phase() == 3).photo();
        step("rebel fights on").ticks(120).server(p -> home(p)).check(p -> data(p).fighting());
        step("the shadow obeys").ticks(110).server(p -> ShadowTasks.run(t -> { // пірнула чи стала дзеркалом: б'ємо, коли знову дістати
            if (!data(p).fighting()) return false;
            if (t % 5 == 0) data(p).boss.damage(p.getDamageSources().playerAttack(p), 5000);
            return t < 105;
        })).check(p ->
                data(p).tamed && data(p).level > 25 && !data(p).fighting());
        step("golden eyes").ticks(45).server(p -> {
            home(p);
            p.clearStatusEffects();
            ready(p);
            Skills.use(p, Skill.GUARD);
            data(p).readyAt[Skill.GUARD.ordinal()] = 0;
            Skills.use(p, Skill.GUARD);
        }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> data(p).shadows.size() == 2).photo();
        step("menu skills").ticks(20).server(p -> p.getServerWorld().setTimeOfDay(5000)).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_4, 0, 0);
            for (int i = 0; i < 6; i++) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }).photo();
        step("menu moves").ticks(14).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_5, 0, 0)).photo();
        step("menu combos").ticks(14).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_6, 0, 0)).photo();
        step("menu closes").client(() -> mc.setScreen(null)).server(p -> act(p, Net.RECALL));

        arsenal();

        // Чи чесний бій: простий боєць без жодної навички
        duel("duel dagger level 1", 1, ShadowWeapon.DAGGER, 2, 700);
        duel("duel sword level 5", 5, ShadowWeapon.SWORD, 4, 700);
        duel("duel scythe level 22", 22, ShadowWeapon.SCYTHE, 6, 700);
        duel("duel rebel level 25", 25, ShadowWeapon.SWORD, 0, 2400);

        // Інший вимір і назад: форми, зброя й панель на місці
        step("to the nether").ticks(60).server(p -> {
            home(p);
            data(p).level = 40;
            data(p).tamed = true;
            data(p).energy = data(p).maxEnergy();
            data(p).flags = 0;
            data(p).weapon = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            act(p, Net.WINGS);
            act(p, Net.ARMOR);
            act(p, Net.WEAPON + ShadowWeapon.SPEAR.ordinal());
            var nether = p.getServer().getWorld(net.minecraft.world.World.NETHER);
            BlockPos floor = new BlockPos(0, 60, 0);
            for (BlockPos b : BlockPos.iterate(floor.add(-4, 0, -4), floor.add(4, 5, 4))) nether.setBlockState(b, (b.getY() == 60 ? Blocks.STONE : Blocks.AIR).getDefaultState());
            p.teleport(nether, 0.5, 61, 0.5, 0, 0);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> p.getWorld().getRegistryKey() == net.minecraft.world.World.NETHER && data(p).has(ShadowData.WINGS) && data(p).has(ShadowData.ARMOR)
                && p.getMainHandStack().getItem() instanceof ShadowWeaponItem).clientCheck(() -> (Net.flags(mc.player) & ShadowData.WINGS) != 0 && mc.getCameraEntity() == mc.player).photo();
        step("skills in the nether").ticks(10).server(p -> {
            ready(p);
            worked = Skills.use(p, Skill.LUNGE);
        }).check(p -> worked);
        step("back from the nether").ticks(60).server(p -> p.teleport(p.getServer().getOverworld(), 0.5, GROUND, 0.5, 0, 0)).check(p -> data(p).has(ShadowData.ARMOR) && p.getMainHandStack().getItem() instanceof ShadowWeaponItem);

        // Сорок тіней поруч: чи не гальмує
        step("army").ticks(60).server(p -> {
            data(p).flags = 0;
            data(p).level = 50;
            for (int i = 0; i < 8; i++) {
                ready(p);
                Skills.use(p, Skill.GUARD);
            }
        }).check(p -> {
            LOG.info("SMOKE army: {} shadows, server tick {} ms", data(p).shadows.size(), p.getServer().getAverageTickTime());
            return data(p).shadows.size() >= 40;
        }).clientCheck(() -> {
            LOG.info("SMOKE army fps {}", mc.getCurrentFps());
            return true;
        }).photo();
        step("army leaves").ticks(80).server(p -> act(p, Net.RECALL)).check(p -> data(p).shadows.isEmpty()).clientCheck(() -> {
            LOG.info("SMOKE empty fps {}", mc.getCurrentFps());
            return true;
        });

        site();
        motion();
        limbs();
        herd();
        alive();
        foes();
        trail();
        tale();
        abyss();
        memories();
        nadir();
        living();
        news();
        kusari();
        summit();
        wrath();
        patterns();
        chaosRound(1);
        chaosRound(2);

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

    // ---- Плавні плівки ----

    private String rolling;
    private double rollStart, shown = -1;
    private int mark, lost;

    /** На початку кадру в пам'яті ще лежить попередній, повний: його й зберігаємо, якщо настав його час. */
    private void frame() {
        if (index < 0 || index >= steps.size() || mc.player == null) return;
        Step s = steps.get(index);
        double t = mc.player.age + mc.getRenderTickCounter().getTickDelta(false);
        if (s.clip == null || !s.clip.equals(rolling)) {
            if (rolling != null) LOG.info("SMOKE reel {}: {} frames, {} lost", rolling, mark, lost);
            rolling = s.clip;
            rollStart = t;
            shown = -1;
            mark = lost = 0;
            return;
        }
        int now = (int) Math.floor((shown - rollStart) * s.perTick);
        if (shown >= 0 && now >= mark) {
            lost += now - mark;
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, String.format("reel-%s-%d-%04d.png", rolling, s.perTick, now), mc.getFramebuffer(), x -> {
            });
            mark = now + 1;
        }
        shown = t;
    }

    private void take(String clip, ShadowWeapon w, int level, int ticks, Perspective from, int fov, float turn) {
        step("reel " + clip + " ready").ticks(30).server(p -> {
            home(p);
            p.getServerWorld().setTimeOfDay(5000);
            data(p).level = level;
            data(p).energy = data(p).maxEnergy();
            data(p).weapon = w.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(w, ShadowData.stage(data(p).level), 0));
            if (from == Perspective.FIRST_PERSON) dummy(p);
            else if (husk != null) husk.discard();
        }).client(() -> {
            view(from);
            mc.options.hudHidden = from != Perspective.FIRST_PERSON;
            mc.options.getFov().setValue(fov);
            mc.options.getBobView().setValue(true);
            mc.player.setPitch(from == Perspective.FIRST_PERSON ? 4 : 6);
        });
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        for (int i = 1; i <= 4; i++) step("reel " + clip + " " + i).ticks(ticks).reel(clip, 3).client(() -> mc.player.swingHand(Hand.MAIN_HAND)).each(p -> {
        }, () -> {
            if (turn != 0) mc.player.setYaw(mc.player.getYaw() + turn);
        });
        step("reel " + clip + " end").ticks(10).reel(clip, 3);
        step("reel " + clip + " done").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(20));
    }

    /** Лише плівки для опису: зброя кожного покоління в русі. */
    private void reels() {
        step("reels").ticks(40).server(p -> {
            ready(p);
            p.getServerWorld().setTimeOfDay(5000);
            p.getServer().getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, p.getServer());
            p.getServer().getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, p.getServer());
        });
        take("fp-sword", ShadowWeapon.SWORD, 12, 13, Perspective.FIRST_PERSON, 74, 0);
        take("fp-dagger", ShadowWeapon.DAGGER, 25, 10, Perspective.FIRST_PERSON, 74, 0);
        take("fp-scythe", ShadowWeapon.SCYTHE, 50, 17, Perspective.FIRST_PERSON, 78, 0);
        take("fp-fists", ShadowWeapon.GAUNTLETS, 25, 10, Perspective.FIRST_PERSON, 74, 0);
        take("tp-sword", ShadowWeapon.SWORD, 25, 13, Perspective.THIRD_PERSON_FRONT, 50, 0);
        take("tp-scythe", ShadowWeapon.SCYTHE, 50, 17, Perspective.THIRD_PERSON_FRONT, 54, 0);
        take("tp-spear", ShadowWeapon.SPEAR, 12, 13, Perspective.THIRD_PERSON_FRONT, 54, 0);
        // Уламки в спокої: летять, міняються місцями, відстають від погляду
        step("reel shards ready").ticks(30).server(p -> {
            home(p);
            if (husk != null) husk.discard();
            data(p).level = 50;
            data(p).weapon = ShadowWeapon.SWORD.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(ShadowWeapon.SWORD, 2, 0));
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
            mc.options.getFov().setValue(60);
        });
        step("reel shards slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel shards").ticks(110).reel("shards", 2).each(p -> {
        }, () -> {
            int t = lastTick - startTick;
            float speed = t > 60 && t < 68 ? 9 : t > 76 && t < 84 ? -9 : 0;
            mc.player.setYaw(mc.player.getYaw() + speed);
        });
        step("reel shards done").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(20));
        // Зброя перетікає з руки в руку: дістати кожну
        step("reel draw ready").ticks(20).client(() -> mc.options.getFov().setValue(70));
        step("reel draw slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        for (ShadowWeapon w : ShadowWeapon.values()) step("reel draw " + w.id).ticks(17).reel("draw", 2).server(p -> {
            data(p).level = 10 + 20 * (w.ordinal() % 3);
            data(p).weapon = w.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(w, ShadowData.stage(data(p).level), 0));
        });
        step("reel draw done").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(20));
    }

    /** Гра мовчить пів хвилини - зняти, що робить кожен потік, і закінчити. */
    private void watch() {
        int seen = -1, silent = 0;
        while (true) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
            if (!opened || index < 0 || startTick > Integer.MAX_VALUE / 4) continue;
            silent = seen == lastTick ? silent + 1 : 0;
            seen = lastTick;
            if (silent < 40) continue;
            LOG.error("SMOKE FAIL: the game hangs in \"{}\", screen {}, recent {}", steps.get(index).name, mc.currentScreen, recent);
            Thread.getAllStackTraces().forEach((t, stack) -> {
                if (!t.getName().contains("Server thread") && !t.getName().contains("Render thread")) return;
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < Math.min(45, stack.length); i++) b.append("\n\tat ").append(stack[i]);
                LOG.error("SMOKE stack of {} ({}):{}", t.getName(), t.getState(), b);
            });
            Runtime.getRuntime().halt(1);
        }
    }

    private void tick() {
        if (!opened) {
            if (mc.currentScreen instanceof TitleScreen) {
                opened = true;
                mc.createIntegratedServerLoader().createAndStart("smoke",
                        new LevelInfo("smoke", GameMode.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), DataConfiguration.SAFE_MODE),
                        new GeneratorOptions(4308, false, false),
                        registries -> registries.get(RegistryKeys.WORLD_PRESET).entryOf(System.getProperty("smoke.part", "").equals("wild") ? WorldPresets.DEFAULT : WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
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
        while (s.done < s.plan.size() && s.times.get(s.done) <= lastTick - startTick) s.plan.get(s.done++).run();
        if (s.film > 0 && (lastTick - startTick) % s.film == 0) {
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, String.format("film-%03d-%s-%02d.png", index, s.name.replace(' ', '_'), (lastTick - startTick) / s.film), mc.getFramebuffer(), t -> {
            });
        }
        if (s.each != null) {
            try {
                server.submit(() -> s.each.accept(player(server))).join();
                s.clientEach.run();
            } catch (Exception e) {
                if (chaosErrors++ < 5) LOG.error("SMOKE FAIL: exception in {}", s.name, e);
                failures++;
            }
        }
        boolean early = s.until != null && server.submit(() -> s.until.test(player(server))).join();
        if (!early && lastTick - startTick < s.ticks) return;
        boolean ok;
        try {
            boolean there = server.submit(() -> s.check.test(player(server))).join(), here = s.clientCheck.getAsBoolean();
            ok = there && here;
            if (!ok) LOG.info("SMOKE which side: {}, last said {}, last hurt {}, now {}", there ? "screen" : here ? "server" : "both", ShadowLogic.said, pain, server.getTicks());
        } catch (Exception e) {
            LOG.error("SMOKE exception in {}", s.name, e);
            ok = false;
        }
        if (s.photo) {
            String file = String.format("%03d-%s.png", index, s.name.replace(' ', '-').replace(":", ""));
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, file, mc.getFramebuffer(), t -> {
            });
        }
        Slow.during = "after " + s.name;
        if (ok) LOG.info("SMOKE pass: {}", s.name);
        else {
            failures++;
            LOG.error("SMOKE FAIL: {}", s.name);
            if (mc.currentScreen != null) LOG.info("SMOKE behind {}", mc.currentScreen);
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
