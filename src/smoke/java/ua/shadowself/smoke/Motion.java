package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Agile;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.Skills;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.Moves;
import ua.shadowself.client.ShadowFx;
import ua.shadowself.client.ShadowPose;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Спільне для всіх перевірок і перевірка рухів: справжні клавіші, справжній ворог, справжня відстань. */
public class Motion {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    /** Камера збоку для зйомки: поворот, нахил, відстань, висота; null - звичайна. */
    public static volatile float[] camera;
    /** Камера на рейках: звідки, куди дивиться, і куди приїде за скільки тіків. */
    public static volatile double[] dolly;
    public static volatile int dollyFrom, dollyTicks = 1;
    /** За ким веде камера: ціль плавно переїжджає на нього. */
    public static volatile net.minecraft.entity.Entity track;
    public static volatile double trackUp = 1;
    public static double[] tracked;

    static final int GROUND = -60;

    static class Step {
        final String name;
        int ticks = 10;
        Consumer<ServerPlayerEntity> server = p -> {
        };
        Runnable client = () -> {
        };
        Predicate<ServerPlayerEntity> check = p -> true;
        BooleanSupplier clientCheck = () -> true;
        boolean photo;
        /** Знімати кожен n-й тік: покадрова перевірка анімації. */
        int film;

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

        /** Щотіку на сервері; виняток тут - це провал кроку. */
        Consumer<ServerPlayerEntity> each;
        Runnable clientEach;
        /** Закінчити раніше, щойно справджується. */
        Predicate<ServerPlayerEntity> until;

        Step each(Consumer<ServerPlayerEntity> server, Runnable client) {
            each = server == null ? p -> {
            } : server;
            clientEach = client == null ? () -> {
            } : client;
            return this;
        }

        Step until(Predicate<ServerPlayerEntity> u) {
            until = u;
            return this;
        }

        Step film(int every) {
            film = every;
            return this;
        }

        Step photo() {
            photo = true;
            return this;
        }

        /** Дії клієнта за розкладом: тік від початку кроку й що зробити. */
        final List<Integer> times = new ArrayList<>();
        final List<Runnable> plan = new ArrayList<>();
        int done;

        Step at(int tick, Runnable what) {
            times.add(tick);
            plan.add(what);
            return this;
        }

        /** Плавна зйомка: perTick кадрів на кожен тік гри, незалежно від того, як повільно малює ця машина. */
        String clip;
        int perTick;

        Step reel(String clip, int perTick) {
            this.clip = clip;
            this.perTick = perTick;
            return this;
        }
    }

    int index = -1, startTick, lastTick;

    final MinecraftClient mc = MinecraftClient.getInstance();
    final List<Step> steps = new ArrayList<>();

    // Памʼять між кроками
    HuskEntity husk;
    double number;
    Vec3d place;

    Step step(String name) {
        Step s = new Step(name);
        steps.add(s);
        return s;
    }

    static ShadowData data(ServerPlayerEntity p) {
        return ShadowData.get(p);
    }

    static void act(ServerPlayerEntity p, int action) {
        ShadowLogic.action(p, action);
    }

    void home(ServerPlayerEntity p) {
        if (ua.shadowself.Abyss.within(p)) p.teleport(p.getServerWorld(), 0.5, ua.shadowself.AbyssLand.DOCK + 1, 12.5, 180, 0);
        else p.teleport(p.getServerWorld(), 0.5, GROUND, 0.5, 0, 0);
        p.setHealth(p.getMaxHealth());
        p.getHungerManager().setFoodLevel(20);
    }

    void enemy(ServerPlayerEntity p, double z) {
        if (husk != null) husk.discard();
        husk = EntityType.HUSK.create(p.getServerWorld());
        husk.refreshPositionAndAngles(0.5, GROUND, z, 180, 0);
        husk.setPersistent();
        p.getServerWorld().spawnEntity(husk);
    }

    /** Зброя w на рівні level, без перезарядок. */
    void arm(ServerPlayerEntity p, ShadowWeapon w, int level) {
        ShadowData d = data(p);
        d.level = level;
        d.tamed = true;
        d.flags = 0;
        d.weapon = d.lastWeapon = w.ordinal();
        d.pressedAt = d.morphAt = d.markUntil = d.riposteUntil = -1000;
        d.energy = d.maxEnergy();
        p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(w, ShadowData.stage(level), d.rank(w)));
        for (ShadowWeapon any : ShadowWeapon.values()) p.getItemCooldownManager().remove(ModItems.WEAPONS[any.ordinal()]);
        p.clearStatusEffects();
        home(p);
    }

    void dummy(ServerPlayerEntity p) {
        enemy(p, 3.1);
        husk.setAiDisabled(true);
        husk.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);
        husk.setHealth(1000);
    }

    static void click(int button) {
        net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(button));
    }

    void view(Perspective view) {
        mc.options.setPerspective(view);
    }

    static void press(int key) {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(key, 0));
    }

    /** Утримувати рівно ці клавіші: w a s d, j - стрибок, c - присісти, r - біг. Самі клавіші з'являються пізніше за сценарій. */
    void hold(String on) {
        var o = mc.options;
        KeyBinding[] all = {o.forwardKey, o.leftKey, o.backKey, o.rightKey, o.jumpKey, o.sneakKey, o.sprintKey, o.useKey};
        for (int i = 0; i < all.length; i++) all[i].setPressed(on.indexOf("wasdjcru".charAt(i)) >= 0);
    }

    void hold() {
        hold("");
    }

    void remote(Consumer<ServerPlayerEntity> what) {
        mc.getServer().execute(() -> what.accept(mc.getServer().getPlayerManager().getPlayerList().get(0)));
    }

    // ---- Рухи ----

    static final double LANE = -60.5, WALL = -50.36;
    final Set<String> seen = new HashSet<>();
    private double top, tall;
    private int flags;
    private long began;
    private boolean struck;

    void site() {
        step("motion site").ticks(40).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.teleport(w, LANE, GROUND, 0.5, 0, 0);
            for (int z = -6; z <= 46; z++) for (int y = 0; y < 9; y++) w.setBlockState(new BlockPos(-50, GROUND + y, z), Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2);
            for (int x = -78; x <= -72; x++) for (int y = 1; y < 4; y++) for (int z = 12; z < 14; z++) w.setBlockState(new BlockPos(x, GROUND + y, z), Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
            for (int y = 0; y < 4; y++) for (int z = 12; z < 14; z++) for (int x : new int[]{-79, -71}) w.setBlockState(new BlockPos(x, GROUND + y, z), Blocks.SPRUCE_LOG.getDefaultState(), 2);
        });
    }

    /** Стати на місце зі свіжою зброєю; null - без тіні взагалі. */
    Step ready(String name, ShadowWeapon w, int level, double x, double z) {
        return step(name + " ready").ticks(w == null ? 10 : 26).server(p -> {
            if (husk != null) husk.discard();
            husk = null;
            // Заблукалий слимак не має втручатись у вимір
            p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, p.getBoundingBox().expand(80), e -> true).forEach(net.minecraft.entity.Entity::discard);
            act(p, Net.MOVE + Agile.STAND);
            arm(p, w == null ? ShadowWeapon.SWORD : w, level);
            if (w == null) {
                data(p).weapon = -1;
                p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            }
            p.fallDistance = 0;
            p.teleport(p.getServerWorld(), x, GROUND, z, 0, 0);
        }).client(() -> {
            // Чуже вікно (меню сусіднього мода) з'їло б усі клавіші
            if (mc.currentScreen != null) {
                LOG.info("SMOKE closes {}", mc.currentScreen);
                mc.setScreen(null);
            }
            hold();
        });
    }

    private void foe(ServerPlayerEntity p, double ahead) {
        if (husk != null) husk.discard();
        husk = EntityType.HUSK.create(p.getServerWorld());
        husk.refreshPositionAndAngles(p.getX(), GROUND, p.getZ() + ahead, 180, 0);
        husk.setPersistent();
        husk.setAiDisabled(true);
        husk.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(600);
        husk.setHealth(600);
        p.getServerWorld().spawnEntity(husk);
    }

    /** Крок, що весь час стежить за тілом. */
    private Step move(String name, int ticks) {
        return step(name).ticks(ticks).server(this::begin).each(this::track, () -> seen.add(String.valueOf(ShadowPose.current(mc.player.getId()))));
    }

    void begin(ServerPlayerEntity p) {
        place = p.getPos();
        top = p.getY();
        tall = 9;
        flags = 0;
        number = p.getHealth();
        began = p.getWorld().getTime();
        seen.clear();
        struck = false;
    }

    void track(ServerPlayerEntity p) {
        top = Math.max(top, p.getY());
        tall = Math.min(tall, p.getHeight());
        flags |= data(p).flags;
    }

    private boolean report(String name, ServerPlayerEntity p, boolean ok) {
        Vec3d d = p.getPos().subtract(place);
        LOG.info("SMOKE move {}: went {} {} {}, top {}, height {}, flags {}, health {} of {}, acts {}", name, r(d.x), r(d.y), r(d.z), r(top - place.y), r(tall), flags, p.getHealth(), number, seen);
        return ok;
    }

    static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }

    void aim() {
        if (husk == null || !(mc.world.getEntityById(husk.getId()) instanceof LivingEntity t)) return;
        Vec3d to = t.getPos().add(0, t.getHeight() * 0.55, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
    }

    private double away() {
        return husk == null || !(mc.world.getEntityById(husk.getId()) instanceof LivingEntity t) ? 99 : t.getPos().subtract(mc.player.getPos()).horizontalLength();
    }

    private static String family(ShadowWeapon w) {
        return switch (w) {
            case SWORD, DAGGER -> "ONE";
            case GAUNTLETS -> "FIST";
            case SCYTHE -> "SCYTHE";
            default -> "POLE";
        };
    }

    private static final String[] FROM = {"", "JUMP", "FALL", "CROUCH", "PRONE", "RUN", "ROLL", "SLIDE", "DASH"};
    private static final double[] GAP = {0, 2.3, 1.4, 2.3, 2.3, 8, 5.4, 9.5, 6.5};

    /** Довести тіло до потрібного положення й ударити; найраніше - на тіку early, коли ворог поруч. */
    private Step strike(String name, int from, int ticks) {
        int early = new int[]{0, 4, 5, 6, 13, 10, 8, 14, 7}[from];
        Step s = step(name).ticks(ticks).server(p -> {
            foe(p, GAP[from]);
            begin(p);
        }).client(this::deaf).each(this::track, () -> {
            listen();
            seen.add(String.valueOf(ShadowPose.current(mc.player.getId())));
            aim();
            if (!struck && lastTick - startTick >= early && (from == Agile.FALL || away() < 2.9)) {
                struck = true;
                click(0);
            }
        });
        switch (from) {
            case Agile.JUMP -> s.at(1, () -> hold("j")).at(3, this::hold);
            case Agile.FALL -> s.at(1, () -> remote(p -> p.teleport(p.getServerWorld(), p.getX(), GROUND + 8, p.getZ(), 0, 40)));
            case Agile.CROUCH -> s.at(1, () -> hold("c")).at(20, this::hold);
            case Agile.PRONE -> s.at(1, () -> hold("c")).at(3, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(5, this::hold);
            case Agile.RUN -> s.at(1, () -> hold("wr")).at(24, this::hold);
            case Agile.FROM_ROLL -> s.at(1, () -> hold("w")).at(2, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(12, this::hold);
            case Agile.FROM_SLIDE -> s.at(1, () -> hold("wr")).at(12, () -> hold("wrc")).at(34, this::hold);
            case Agile.FROM_DASH -> s.at(1, () -> hold("wj")).at(3, () -> hold("w")).at(5, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(14, this::hold);
            default -> {
            }
        }
        return s;
    }

    // ---- Удар і мітка разом із лезом ----

    /** Де було лезо відносно ворога, коли той почервонів і коли лягла мітка: 0 - саме торкалось, мінус - ще летіло. */
    private final List<Float> hurts = new ArrayList<>(), marks = new ArrayList<>();
    private int lastHurt, lastMarks;

    private void listen() {
        if (husk != null && mc.world.getEntityById(husk.getId()) instanceof LivingEntity t) {
            if (t.hurtTime > lastHurt) hurts.add(ShadowPose.reached(mc.player.getId(), 0));
            lastHurt = t.hurtTime;
        }
        if (ShadowFx.marks != lastMarks) marks.add(ShadowFx.reached);
        lastMarks = ShadowFx.marks;
    }

    private void deaf() {
        hurts.clear();
        marks.clear();
        lastHurt = 0;
        lastMarks = ShadowFx.marks;
    }

    private boolean together(String name, int least) {
        LOG.info("SMOKE sync {}: red at {}, marks at {}", name, hurts, marks);
        // У третього покоління ту саму ціль за мить добиває ще й ікло
        float late = ShadowWeaponItem.stage(mc.player.getMainHandStack()) == 2 ? 7 : 2.8f;
        return hurts.size() >= least && hurts.stream().allMatch(v -> v >= -1.35f && v <= late) && marks.stream().allMatch(v -> v >= -0.05f && v <= 2.5f);
    }

    private void sync() {
        int[] clicks = {0, 0};
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.DAGGER, ShadowWeapon.SWORD, ShadowWeapon.GAUNTLETS, ShadowWeapon.SPEAR, ShadowWeapon.JAVELIN, ShadowWeapon.SCYTHE}) {
            ready("sync " + w.id, w, 24, LANE, 0.5);
            step("sync " + w.id).ticks(100).server(p -> {
                foe(p, 2.1);
                begin(p);
            }).client(() -> {
                clicks[0] = clicks[1] = 0;
                deaf();
            }).each(this::track, () -> {
                listen();
                aim();
                if (away() < 4 && clicks[0] < 4 && lastTick - startTick > 3 && lastTick - clicks[1] > 3 && mc.player.getAttackCooldownProgress(0) >= 1 && ShadowPose.settled(mc.player.getId())) {
                    clicks[0]++;
                    clicks[1] = lastTick;
                    click(0);
                }
            }).check(p -> {
                // Удар, що прийшов пізніше за замах, має бити на повну силу
                double full = 4 * p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE), lost = husk.getMaxHealth() - husk.getHealth();
                LOG.info("SMOKE strength {}: {} of {}", w.id, lost, full);
                return together(w.id, 4) && marks.size() >= 4 && lost > full * 0.8;
            });
        }
        ready("an early click waits", ShadowWeapon.SWORD, 24, LANE, 0.5);
        step("an early click waits").ticks(34).server(p -> {
            foe(p, 2.1);
            begin(p);
        }).client(this::deaf).each(this::track, () -> {
            listen();
            aim();
        }).at(3, () -> click(0)).at(5, () -> click(0)).at(11, () -> click(0)).check(p -> together("early click", 2) && hurts.size() == 2);
        Object[][] skills = {{ShadowWeapon.DAGGER, Skill.BACKSTAB}, {ShadowWeapon.DAGGER, Skill.ROT}, {ShadowWeapon.SWORD, Skill.WHIRL}, {ShadowWeapon.GAUNTLETS, Skill.SLAM}, {ShadowWeapon.SPEAR, Skill.UPPERCUT}, {ShadowWeapon.SCYTHE, Skill.HARVEST}, {ShadowWeapon.SCYTHE, Skill.REAP}, {ShadowWeapon.SCYTHE, Skill.REAPER}};
        for (Object[] k : skills) {
            ShadowWeapon w = (ShadowWeapon) k[0];
            Skill skill = (Skill) k[1];
            ready("sync " + skill.id(), w, 50, LANE, 0.5);
            step("sync " + skill.id()).ticks(22).server(p -> {
                foe(p, 2.3);
                begin(p);
            }).client(this::deaf).each(this::track, () -> {
                listen();
                if (lastTick - startTick < 6) aim();
            }).at(6, () -> remote(p -> Skills.use(p, skill))).check(p -> together(skill.id(), 1));
        }
    }

    void motion() {
        step("motion").ticks(5).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.getServerWorld().setTimeOfDay(5000);
        }).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.getFov().setValue(70);
            camera = null;
        });
        String[] ways = {"w", "s", "a", "d"};
        String[] names = {"ROLL_FORWARD", "ROLL_BACK", "ROLL_LEFT", "ROLL_RIGHT"};
        for (int i = 0; i < 4; i++) {
            int k = i;
            ready("roll " + k, k == 0 ? null : ShadowWeapon.SWORD, 24, LANE, 0.5);
            move("roll " + k, 20).at(1, () -> hold(ways[k])).at(4, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(7, this::hold).check(p -> {
                Vec3d d = p.getPos().subtract(place);
                double far = k == 0 ? d.z : k == 1 ? -d.z : k == 2 ? d.x : -d.x;
                return report("roll " + k, p, far > 2.8 && far < 6 && seen.contains(names[k]));
            });
        }
        ready("double tap", ShadowWeapon.DAGGER, 24, LANE, 0.5);
        move("double tap", 20).at(1, () -> hold("a")).at(3, this::hold).at(4, () -> hold("a")).at(6, this::hold).check(p -> report("double tap", p, seen.contains("ROLL_LEFT")));
        ready("perfect dodge", ShadowWeapon.SWORD, 24, LANE, 0.5);
        move("perfect dodge", 14).at(1, () -> remote(p -> foe(p, -2))).at(2, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(6, () -> remote(p -> {
            data(p).energy = 40;
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(husk), 8);
        })).check(p -> report("perfect dodge", p, p.getHealth() >= number && data(p).energy >= 50 && data(p).riposteUntil > p.getWorld().getTime())).photo();
        ready("air dashes", ShadowWeapon.SPEAR, 45, LANE, 0.5);
        move("air dashes", 44).at(1, () -> hold("wj")).at(4, () -> hold("w")).at(6, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(14, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(22, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(30, this::hold)
                .check(p -> report("air dashes", p, p.getZ() - place.z > 12 && seen.contains("DASH")));
        ready("one dash at first", ShadowWeapon.SWORD, 5, LANE, 0.5);
        move("one dash at first", 30).at(1, () -> remote(p -> p.teleport(p.getServerWorld(), p.getX(), GROUND + 9, p.getZ(), 0, 0))).at(5, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).at(13, () -> press(GLFW.GLFW_KEY_LEFT_ALT))
                .check(p -> report("one dash at first", p, p.getZ() - place.z > 3 && p.getZ() - place.z < 11));
        ready("slide", ShadowWeapon.SWORD, 24, -75.5, 1.5);
        boolean[] low = {false};
        step("slide under the beam").ticks(60).server(p -> {
            begin(p);
            low[0] = false;
        }).each(this::track, () -> {
            seen.add(String.valueOf(ShadowPose.current(mc.player.getId())));
            if (!low[0] && mc.player.getZ() > 8.4) {
                low[0] = true;
                hold("wrc");
            }
            if (mc.player.getZ() > 17) hold();
        }).at(1, () -> hold("wr")).check(p -> report("slide under the beam", p, p.getZ() > 15 && (flags & ShadowData.LOW) != 0 && tall < 1 && seen.contains("SLIDE") && p.getHeight() > 1.4)).photo();
        ready("slide and leap", ShadowWeapon.SWORD, 24, LANE, 0.5);
        move("slide and leap", 50).at(1, () -> hold("wr")).at(14, () -> hold("wrc")).at(21, () -> hold("wrcj")).at(23, this::hold)
                .check(p -> report("slide and leap", p, top - place.y > 0.9 && p.getZ() - place.z > 10));
        ready("lie down", ShadowWeapon.SWORD, 24, LANE, 0.5);
        move("lie down", 16).at(1, () -> hold("c")).at(3, this::hold).at(5, () -> hold("c")).at(7, this::hold)
                .check(p -> report("lie down", p, data(p).has(ShadowData.PRONE) && p.getHeight() < 0.7)).clientCheck(() -> mc.player.getHeight() < 0.7).photo();
        move("crawl", 30).at(1, () -> hold("w")).at(28, this::hold).check(p -> report("crawl", p, p.getZ() - place.z > 0.8 && data(p).has(ShadowData.PRONE)));
        move("spring up", 24).at(1, () -> press(GLFW.GLFW_KEY_LEFT_ALT)).check(p -> report("spring up", p, !data(p).has(ShadowData.PRONE) && p.getHeight() > 1.7 && seen.contains("KIP") && top - place.y > 0.4));
        ready("wall jump", ShadowWeapon.SWORD, 24, WALL, 0.5);
        move("wall jump", 40).at(1, () -> hold("j")).at(4, this::hold).at(8, () -> hold("j")).at(10, this::hold).check(p -> report("wall jump", p, seen.contains("WALL_JUMP") && top - place.y > 1.9 && p.getX() < place.x - 0.8));
        ready("wall run", ShadowWeapon.SWORD, 24, WALL, 0.5);
        move("wall run", 62).at(1, () -> hold("wr")).at(12, () -> hold("wrj")).at(14, () -> hold("wr")).at(50, this::hold)
                .check(p -> report("wall run", p, (flags & ShadowData.WALL_LEFT) != 0 && p.getZ() - place.z > 12 && !data(p).has(ShadowData.WALL_LEFT)));
        ready("tumble", ShadowWeapon.SWORD, 24, LANE, 0.5);
        step("tumble").ticks(50).server(this::begin).at(1, () -> remote(p -> p.teleport(p.getServerWorld(), p.getX(), GROUND + 14, p.getZ(), 0, 0))).each(this::track, () -> {
            seen.add(String.valueOf(ShadowPose.current(mc.player.getId())));
            if (!struck && mc.player.fallDistance > 4 && mc.player.getY() < GROUND + 3) {
                struck = true;
                press(GLFW.GLFW_KEY_LEFT_ALT);
            }
        }).check(p -> report("tumble", p, struck && number - p.getHealth() < 3 && p.isOnGround() && seen.contains("ROLL_FORWARD")));
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.SWORD, ShadowWeapon.SPEAR, ShadowWeapon.SCYTHE, ShadowWeapon.GAUNTLETS, ShadowWeapon.DAGGER, ShadowWeapon.JAVELIN}) for (int f = 1; f <= 8; f++) {
            int from = f;
            String name = w.id + " " + FROM[f].toLowerCase();
            ready(name, w, 10 + 20 * (w.ordinal() % 3), LANE, 0.5);
            strike(name, f, f == Agile.FROM_SLIDE ? 44 : 32).check(p -> {
                float lost = 600 - husk.getHealth();
                LOG.info("SMOKE strike {}: from {}, damage {}, plunging {}, prone {}", name, data(p).strike, lost, data(p).plunging, data(p).has(ShadowData.PRONE));
                return report(name, p, (from == Agile.FALL ? together(name, 1) || !hurts.isEmpty() : together(name, 1)) && struck && data(p).strikeAt >= began && data(p).strike == from && lost > 1 && !data(p).plunging && p.getHealth() >= number && seen.contains(FROM[from] + "_" + family(w)));
            });
        }
        sync();
        step("motion over").ticks(10).server(p -> {
            if (husk != null) husk.discard();
            husk = null;
            act(p, Net.MOVE + Agile.STAND);
            data(p).weapon = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            home(p);
        }).client(this::hold);
    }

    // ---- Плівки рухів ----

    /** Підготувати кадр: зброя, місце, камера збоку; далі гра йде вп'ятеро повільніше. */
    void scene(String clip, ShadowWeapon w, int level, double x, double z, double foe, float... cam) {
        ready("reel " + clip, w, level, x, z);
        step("reel " + clip + " slow").ticks(3).server(p -> {
            p.getServer().getTickManager().setTickRate(4);
            if (foe != 0) foe(p, foe);
        }).client(() -> {
            camera = cam.length == 0 ? null : cam;
            view(cam.length == 0 ? Perspective.FIRST_PERSON : Perspective.THIRD_PERSON_BACK);
            mc.options.hudHidden = cam.length > 0;
            mc.options.getFov().setValue(cam.length == 0 ? 78 : 60);
            mc.player.setPitch(cam.length == 0 ? 6 : 0);
        });
    }

    void cut(String clip) {
        step("reel " + clip + " done").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(20)).client(() -> {
            hold();
            camera = null;
        });
    }

    /** Справжній бій: ті самі кліки, що й у гравця. Збоку, власними очима, на бігу й боком. */
    void flowFilms() {
        ShadowWeapon[] all = {ShadowWeapon.SWORD, ShadowWeapon.SCYTHE, ShadowWeapon.SPEAR, ShadowWeapon.DAGGER, ShadowWeapon.GAUNTLETS, ShadowWeapon.CHAIN};
        int[] levels = {45, 24, 12, 24, 45, 24}, gaps = {13, 21, 16, 8, 9, 16};
        for (int i = 0; i < all.length; i++) for (int eyes = 0; eyes < 2; eyes++) {
            String clip = "fl-" + all[i].id + (eyes == 0 ? "-side" : "-eyes");
            if (eyes == 0) scene(clip, all[i], levels[i], LANE, 0.5, 2.6, 300, 9, 4.3f, 1);
            else scene(clip, all[i], levels[i], LANE, 0.5, 2.6);
            Step s = step("reel " + clip).ticks(gaps[i] * 4 + 22).reel(clip, 2);
            for (int hit = 0; hit < 4; hit++) s.at(2 + hit * gaps[i], () -> click(0));
            cut(clip);
        }
        for (String way : new String[]{"run", "side", "eyes"}) {
            String clip = "fl-go-" + way;
            if (way.equals("eyes")) scene(clip, ShadowWeapon.SWORD, 24, LANE, -14.5, 0);
            else scene(clip, ShadowWeapon.SWORD, 24, LANE, -14.5, 0, way.equals("run") ? 330 : 60, 9, 4.4f, 1);
            Step s = step("reel " + clip).ticks(76).reel(clip, 2).at(1, () -> hold(way.equals("side") ? "d" : "wr"));
            for (int hit = 0; hit < 4; hit++) s.at(10 + hit * 13, () -> click(0));
            s.at(64, this::hold);
            cut(clip);
        }
    }

    void drawFilms() {
        // Дістає зброю з власної тіні
        scene("tp-draw", ShadowWeapon.SWORD, 24, LANE, 0.5, 0, 160, 8, 3.8f, 1);
        draws("tp-draw", 3);
        cut("tp-draw");
        scene("fp-draw", ShadowWeapon.SWORD, 24, LANE, 0.5, 0);
        draws("fp-draw", 3);
        cut("fp-draw");
    }

    void films() {
        Runnable roll = () -> press(GLFW.GLFW_KEY_LEFT_ALT);
        step("films").ticks(20).server(p -> p.getServerWorld().setTimeOfDay(5000));
        scene("mv-run", ShadowWeapon.SWORD, 24, LANE, 0.5, 0, 80, 8, 4.4f, 1);
        step("reel mv-run").ticks(48).reel("mv-run", 3).at(1, () -> hold("wr")).at(20, () -> hold("wrj")).at(22, () -> hold("wr")).at(40, this::hold);
        cut("mv-run");
        scene("mv-roll", ShadowWeapon.DAGGER, 24, LANE, 0.5, 0, 70, 10, 4.6f, 0.9f);
        step("reel mv-roll").ticks(50).reel("mv-roll", 3).at(1, () -> hold("w")).at(2, roll).at(4, this::hold).at(17, () -> hold("d")).at(18, roll).at(20, this::hold).at(33, () -> hold("s")).at(34, roll).at(36, this::hold);
        cut("mv-roll");
        scene("mv-dodge", ShadowWeapon.SWORD, 45, LANE, 0.5, -1.8, 75, 10, 4.4f, 0.9f);
        step("reel mv-dodge").ticks(30).reel("mv-dodge", 3).at(1, () -> hold("w")).at(2, roll).at(4, this::hold).at(5, () -> remote(p -> {
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(husk), 8);
        }));
        cut("mv-dodge");
        scene("mv-air", ShadowWeapon.SCYTHE, 45, LANE, 0.5, 17, 80, 6, 6, 1);
        step("reel mv-air").ticks(50).reel("mv-air", 3).at(1, () -> hold("wj")).at(3, () -> hold("w")).at(6, roll).at(14, () -> remote(p -> data(p).energy = 100)).at(15, roll).at(24, () -> {
            hold();
            click(0);
        });
        cut("mv-air");
        scene("mv-slide", ShadowWeapon.SWORD, 45, -75.5, 1.5, 0, 80, 8, 5, 0.9f);
        step("reel mv-slide").ticks(62).reel("mv-slide", 2).each(p -> {
        }, () -> {
            if (mc.player.getZ() > 8.4 && mc.player.getZ() < 14.2) hold("wrc");
            else if (mc.player.getZ() > 17) hold();
        }).at(1, () -> hold("wr"));
        cut("mv-slide");
        scene("mv-wall", ShadowWeapon.SWORD, 24, WALL, 0.5, 0, -65, 6, 5, 1);
        step("reel mv-wall").ticks(56).reel("mv-wall", 2).at(1, () -> hold("wr")).at(12, () -> hold("wrj")).at(14, () -> hold("wr")).at(32, () -> hold("wrj")).at(34, () -> hold("w"));
        cut("mv-wall");
        scene("mv-lie", ShadowWeapon.SWORD, 24, LANE, 0.5, 4.2, 75, 14, 4.2f, 0.7f);
        step("reel mv-lie").ticks(60).reel("mv-lie", 2).at(1, () -> hold("c")).at(3, roll).at(5, this::hold).at(10, () -> hold("w")).at(30, this::hold).at(32, this::aim).at(34, () -> click(0)).at(48, roll);
        cut("mv-lie");
        Object[][] shots = {{ShadowWeapon.SWORD, 24, 1}, {ShadowWeapon.SWORD, 24, 2}, {ShadowWeapon.DAGGER, 12, 3}, {ShadowWeapon.SWORD, 45, 5}, {ShadowWeapon.SCYTHE, 45, 1}, {ShadowWeapon.SCYTHE, 24, 7}, {ShadowWeapon.SPEAR, 24, 8}, {ShadowWeapon.SPEAR, 12, 3}, {ShadowWeapon.GAUNTLETS, 24, 6}, {ShadowWeapon.GAUNTLETS, 45, 2}, {ShadowWeapon.GAUNTLETS, 24, 1}, {ShadowWeapon.JAVELIN, 45, 5}};
        for (Object[] s : shots) {
            ShadowWeapon w = (ShadowWeapon) s[0];
            int from = (int) s[2];
            String clip = "st-" + FROM[from].toLowerCase() + "-" + w.id;
            scene(clip, w, (int) s[1], LANE, 0.5, 0, 80, 8, 4.8f, 1);
            strike("reel " + clip, from, from == Agile.FROM_SLIDE ? 36 : 28).reel(clip, 3);
            cut(clip);
        }
        drawFilms();
        scene("fp-moves", ShadowWeapon.SWORD, 24, LANE, 0.5, 0);
        step("reel fp-moves").ticks(70).reel("fp-moves", 2).at(1, () -> hold("wr")).at(6, roll).at(22, () -> hold("wrc")).at(44, () -> hold("wr")).at(48, () -> hold("wrj")).at(50, () -> hold("wr")).at(53, () -> click(0)).at(64, this::hold);
        cut("fp-moves");
        // Мітки: кожна зброя по-своєму
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.SWORD, ShadowWeapon.DAGGER, ShadowWeapon.SCYTHE, ShadowWeapon.SPEAR, ShadowWeapon.GAUNTLETS}) {
            String clip = "fp-marks-" + w.id;
            scene(clip, w, 10 + 18 * (w.ordinal() % 3), LANE, 0.5, 2.5);
            for (int i = 0; i < 4; i++) step("reel " + clip + " " + i).ticks(w == ShadowWeapon.SCYTHE ? 24 : 15).reel(clip, 2).client(() -> {
                aim();
                click(0);
            });
            cut(clip);
        }
    }

    private void draws(String clip, int per) {
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.SCYTHE, ShadowWeapon.DAGGER, ShadowWeapon.SPEAR, ShadowWeapon.GAUNTLETS, ShadowWeapon.BOW, ShadowWeapon.SWORD}) step("reel " + clip + " " + w.id).ticks(19).reel(clip, per).server(p -> {
            data(p).level = w == ShadowWeapon.DAGGER || w == ShadowWeapon.BOW ? 12 : w == ShadowWeapon.SCYTHE || w == ShadowWeapon.GAUNTLETS ? 45 : 24;
            data(p).weapon = w.ordinal();
            p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(w, ShadowData.stage(data(p).level), 0));
        });
    }
}
