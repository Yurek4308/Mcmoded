package ua.shadowself.smoke;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.ModEffects;
import ua.shadowself.Net;
import ua.shadowself.Pack;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSteed;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;
import ua.shadowself.client.SkillBar;
import ua.shadowself.client.SteedRide;

/** Зграя й скакун: стрій, кільце, спільний удар, чвал по воді й стінах, навички в сідлі. */
public class Herd extends Severing {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    /** Окремий майданчик: ставок, висока стіна, низький тунель. */
    private static final double RUN = -100.5;
    private static final int POOL = 20, CLIFF = -130;

    private final List<HuskEntity> foes = new ArrayList<>();
    private double high, far, low, least;
    private boolean wet, climbed, crossed, choked;
    private int walls, hooves;
    private final List<Integer> bites = new ArrayList<>();
    private final List<Float> bitten = new ArrayList<>();
    private float blow;
    private float before;
    private long tick0;

    static List<ShadowEntity> guards(ServerPlayerEntity p) {
        return data(p).shadows.stream().filter(s -> s.mode == ShadowEntity.Mode.GUARD).toList();
    }

    private static ShadowSteed steed(ServerPlayerEntity p) {
        return p.getVehicle() instanceof ShadowSteed s ? s : null;
    }

    private void yard() {
        step("herd yard").ticks(50).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.teleport(w, RUN, GROUND, 0.5, 0, 0);
            for (int x = -108; x <= -93; x++) for (int z = POOL; z < POOL + 26; z++) {
                w.setBlockState(new BlockPos(x, GROUND - 2, z), Blocks.GRAVEL.getDefaultState(), 2);
                w.setBlockState(new BlockPos(x, GROUND - 1, z), Blocks.WATER.getDefaultState(), 2);
            }
            for (int z = -8; z <= 60; z++) for (int y = 0; y < 14; y++) for (int x = CLIFF; x < CLIFF + 4; x++)
                w.setBlockState(new BlockPos(x, GROUND + y, z), (y % 5 == 4 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS).getDefaultState(), 2);
            for (int z = -34; z < -22; z++) for (int x = -103; x <= -98; x++) { // тунель заввишки у два блоки
                w.setBlockState(new BlockPos(x, GROUND + 2, z), Blocks.STONE.getDefaultState(), 2);
                if (x == -103 || x == -98) for (int y = 0; y < 2; y++) w.setBlockState(new BlockPos(x, GROUND + y, z), Blocks.STONE.getDefaultState(), 2);
            }
        });
    }

    /** Чисте місце, зброя, енергія й стільки охоронців. */
    private Step pack(String name, ShadowWeapon w, int level, double x, double z, int guards, Pack.Formation form) {
        ready(name, w, level, x, z);
        return step(name + " guards").ticks(34).server(p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            data(p).shadows.forEach(Entity::discard);
            data(p).shadows.clear();
            data(p).awakened = data(p).awakened & ~(3 << 24) | form.ordinal() << 24;
            p.setAttacking(null);
            p.setAttacker(null);
            for (int i = 0; i < guards; i++) ShadowEntity.release(p, data(p), ShadowEntity.Mode.GUARD, p.getPos());
        });
    }

    private HuskEntity foe(ServerPlayerEntity p, double x, double z, double health, boolean still) {
        HuskEntity h = EntityType.HUSK.create(p.getServerWorld());
        h.refreshPositionAndAngles(x, GROUND, z, 180, 0);
        h.setPersistent();
        h.setAiDisabled(still);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(health);
        h.setHealth((float) health);
        p.getServerWorld().spawnEntity(h);
        foes.add(h);
        return h;
    }

    void herd() {
        yard();
        for (Pack.Formation f : Pack.Formation.values()) {
            pack("pack " + f.id(), ShadowWeapon.SWORD, 30, RUN, 0.5, 6, f).check(p -> {
                List<ShadowEntity> g = guards(p);
                double worst = 0, nearest = 9, eyes = 9;
                for (ShadowEntity s : g) {
                    Vec3d to = s.getPos().subtract(p.getPos());
                    worst = Math.max(worst, to.length());
                    nearest = Math.min(nearest, to.length());
                    // Просто перед очима нікого: видно, куди йдеш
                    if (to.normalize().dotProduct(Vec3d.fromPolar(0, p.getYaw())) > 0.93) eyes = Math.min(eyes, to.length());
                }
                LOG.info("SMOKE formation {}: {} guards, {} to {} blocks away, before the eyes {}", f, g.size(), nearest, worst, eyes);
                return g.size() == 6 && worst < 6 && nearest > 1.2 && eyes > 3.5 && Pack.Formation.valueOf(f.name()) == f;
            }).photo();
        }
        step("pack walks along").ticks(40).client(() -> hold("w")).check(p -> guards(p).stream().allMatch(s -> s.distanceTo(p) < 7));
        step("pack stops").ticks(30).client(this::hold).check(p -> guards(p).stream().allMatch(s -> s.getVelocity().length() < 0.1));

        pack("pack hunts", ShadowWeapon.SWORD, 30, RUN, 0.5, 6, Pack.Formation.WEDGE);
        step("pack surrounds").ticks(50).server(p -> foe(p, RUN, 9.5, 900, false).getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE).setBaseValue(40)).client(() -> {
            mc.player.setYaw(0);
            mc.player.setPitch(4);
        }).at(4, () -> click(2)).each(p -> {
            if (p.age % 6 == 0 && !foes.isEmpty()) LOG.info("SMOKE ring: husk {} at {} going {}, shadows {}", foes.get(0).getTarget() == null ? "calm" : foes.get(0).getTarget().getName().getString(), foes.get(0).getPos(), foes.get(0).getVelocity(), guards(p).stream().map(q -> String.format("%.1f/%.1f", q.distanceTo(foes.get(0)), q.spot() == null ? -1 : Math.sqrt(q.squaredDistanceTo(q.spot())))).toList());
        }, () -> {
        }).check(p -> {
            Pack k = data(p).pack;
            HuskEntity h = foes.get(0);
            List<Double> turns = new ArrayList<>();
            for (ShadowEntity s : guards(p)) turns.add(Math.toDegrees(Math.atan2(s.getZ() - h.getZ(), s.getX() - h.getX())));
            turns.sort(Double::compare);
            double gap = 0;
            for (int i = 0; i < turns.size(); i++) gap = Math.max(gap, i == 0 ? 360 + turns.get(0) - turns.get(turns.size() - 1) : turns.get(i) - turns.get(i - 1));
            LOG.info("SMOKE surround: order {}, closed {}, widest gap {} degrees, slowed {}, husk lost {}", k.order(), k.closed(), Math.round(gap), h.hasStatusEffect(StatusEffects.SLOWNESS), 900 - h.getHealth());
            return k.order() == Pack.Order.HUNT && k.prey() == h && k.closed() && gap < 150 && h.hasStatusEffect(StatusEffects.SLOWNESS);
        }).photo();

        pack("pack together", ShadowWeapon.SWORD, 30, RUN, 0.5, 5, Pack.Formation.WEDGE);
        step("pack closes in").ticks(46).server(p -> foe(p, RUN, 3.4, 900, true)).client(() -> mc.player.setPitch(8)).at(3, () -> click(2)).check(p -> data(p).pack.closed());
        step("one blow, six blades").ticks(14).server(p -> {
            bites.clear();
            bitten.clear();
            blow = 0;
            before = foes.get(0).getHealth();
            number = data(p).pack.together;
            guards(p).forEach(s -> s.getWorld().getTime());
        }).each(p -> {
            float now = foes.get(0).getHealth();
            if (now < before) {
                bites.add((int) (p.getWorld().getTime()));
                bitten.add(before - now); // найбільше за три тіки поспіль: дрібна рана перед ударом не рахується за удар
                float sum = 0;
                for (int i = bites.size() - 1; i >= 0 && bites.get(bites.size() - 1) - bites.get(i) <= 2; i--) sum += bitten.get(i);
                blow = Math.max(blow, sum);
            }
            before = now;
        }, () -> {
        }).at(2, () -> click(0)).check(p -> {
            LOG.info("SMOKE together: {} shadows joined, wounds on ticks {}, at once {}, husk {}", data(p).pack.joined, bites, blow, foes.get(0).getHealth());
            return data(p).pack.together > number && data(p).pack.joined >= 4 && !bites.isEmpty() && blow > 20; // за мить по тому тіні вже можуть почати власний прийом
        }).photo();
        step("pack hunts the next one").ticks(60).server(p -> {
            foe(p, RUN + 3, 6.5, 400, true);
            foes.get(0).setHealth(1);
            foes.get(0).kill();
        }).check(p -> data(p).pack.prey() == foes.get(1));

        pack("pack volley", ShadowWeapon.SPEAR, 40, RUN, 0.5, 6, Pack.Formation.CRESCENT);
        step("pack strikes many").ticks(20).server(p -> {
            for (int i = 0; i < 3; i++) foe(p, RUN - 4 + i * 4, 9.5, 400, true);
            act(p, Net.SKILL + Skill.VOLLEY.ordinal());
        }).check(p -> {
            LOG.info("SMOKE volley: {}", foes.stream().map(h -> 400 - h.getHealth()).toList());
            return foes.stream().allMatch(h -> h.getHealth() < 395);
        }).photo();
        pack("pack holds", ShadowWeapon.SWORD, 30, RUN, 0.5, 5, Pack.Formation.RING);
        step("pack stands guard").ticks(50).client(() -> mc.player.setPitch(12)).at(3, () -> remote(p -> act(p, Net.SKILL + Skill.HOLD.ordinal()))).at(8, () -> hold("s")).at(36, this::hold).check(p -> {
            Vec3d c = guards(p).stream().map(Entity::getPos).reduce(Vec3d.ZERO, Vec3d::add).multiply(1.0 / guards(p).size());
            LOG.info("SMOKE hold: the pack stays {} blocks away", c.distanceTo(p.getPos()));
            return data(p).pack.order() == Pack.Order.HOLD && c.distanceTo(p.getPos()) > 8;
        });
        step("pack rallies").ticks(12).server(p -> act(p, Net.SKILL + Skill.RALLY.ordinal())).check(p -> data(p).pack.order() == Pack.Order.FOLLOW && guards(p).stream().allMatch(s -> s.distanceTo(p) < 5));
        step("a shadow takes the hit").ticks(8).server(p -> {
            HuskEntity h = foe(p, p.getX(), p.getZ() + 2.4, 100, true);
            p.setHealth(20);
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().mobAttack(h), 7);
        }).check(p -> p.getHealth() >= 20).photo();
        step("pack over").ticks(20).server(p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            data(p).shadows.forEach(Entity::discard);
        }).check(p -> !data(p).has(ShadowData.PACK));
        rides();
    }

    // ---- Скакун ----

    private Step mounted(String name, ShadowWeapon w, int level, double x, double z, float yaw) {
        ready(name, w, level, x, z);
        return step(name + " mounts").ticks(30).server(p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            if (data(p).steed != null) data(p).steed.discard();
            p.teleport(p.getServerWorld(), x, GROUND, z, yaw, 0);
        }).client(() -> mc.player.setYaw(yaw)).at(2, () -> press(GLFW.GLFW_KEY_SEMICOLON));
    }

    private void follow(ServerPlayerEntity p) {
        ShadowSteed s = steed(p);
        if (s == null) return;
        high = Math.max(high, s.getY());
        low = Math.min(low, s.getY());
        wet |= s.onFluid();
        if (s.wall() != null) walls++;
        choked |= p.isInsideWall();
    }

    private void begin(ServerPlayerEntity p, boolean now) {
        high = p.getY();
        low = 999;
        wet = choked = false;
        walls = 0;
        place = p.getPos();
        number = p.getHealth();
        hooves = SteedRide.steps();
    }

    /** Модель одна на всіх гравців: розведені в сідлі ноги не мають ні розходитись далі з кожним кадром, ні лишатися такими потім. */
    private boolean legs(float most) {
        float x = mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerEntityRenderer r ? Math.abs(r.getModel().rightLeg.pivotX) : 99;
        LOG.info("SMOKE rider's leg stands {} px aside", x);
        return x <= most;
    }

    void rides() {
        mounted("steed", ShadowWeapon.SWORD, 15, RUN, -14.5, 0).check(p -> {
            ShadowSteed s = steed(p);
            LOG.info("SMOKE steed: {}, rider sits {} above it", s, s == null ? 0 : p.getY() - s.getY());
            return s != null && data(p).has(ShadowData.STEED) && Math.abs(p.getY() - s.getY() - 0.83) < 0.05;
        }).clientCheck(() -> mc.player.getVehicle() instanceof ShadowSteed && SkillBar.current() == Skill.Set.STEED).photo();
        step("steed trots").ticks(40).server(p -> begin(p, true)).client(() -> hold("w")).each(this::follow, () -> {
        }).check(p -> p.getPos().distanceTo(place) > 9 && p.getPos().distanceTo(place) < 16);
        step("steed over water").ticks(76).server(p -> begin(p, true)).client(() -> hold("wr")).each(this::follow, () -> {
        }).check(p -> {
            LOG.info("SMOKE gallop: {} blocks in 76 ticks, wet {}, lowest {}, steps {}", p.getPos().distanceTo(place), wet, low, SteedRide.steps() - hooves);
            return p.getPos().distanceTo(place) > 32 && wet && low > GROUND - 0.3 && SteedRide.steps() - hooves > 20 && !p.isTouchingWater();
        }).clientCheck(() -> legs(3.2f)).photo();
        step("steed stands on water").ticks(20).client(this::hold).clientCheck(() -> { // калюжа ворушиться, хоч він і стоїть
            LOG.info("SMOKE pool: highest wave {} blocks", SteedRide.wave());
            return SteedRide.wave() > 0.004 && SteedRide.wave() < 0.12;
        });

        mounted("steed jump", ShadowWeapon.SWORD, 15, RUN, -14.5, 0);
        step("steed leaps").ticks(46).server(p -> begin(p, true)).each(this::follow, () -> {
        }).at(1, () -> hold("j")).at(14, this::hold).check(p -> {
            LOG.info("SMOKE leap: {} blocks high", high - GROUND);
            return high - GROUND > 3 && p.getHealth() >= number && steed(p) != null && steed(p).isOnGround();
        });

        mounted("steed wall", ShadowWeapon.SCYTHE, 24, CLIFF + 12.5, 10.5, 90);
        step("steed up the wall").ticks(60).server(p -> begin(p, true)).client(() -> hold("wr")).each(p -> {
            follow(p);
            crossed |= p.getX() < CLIFF - 1;
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE wall: {} ticks on it, highest {}, crossed {}, now at {}", walls, high - GROUND, crossed, p.getPos());
            return walls > 8 && high - GROUND > 13 && p.getX() < CLIFF + 4;
        });
        step("steed lands behind").ticks(30).client(this::hold).check(p -> steed(p) != null && p.getHealth() >= number);
        mounted("steed along", ShadowWeapon.SPEAR, 40, CLIFF + 12.5, -4.5, 90);
        step("steed runs along the wall").ticks(70).server(p -> begin(p, true)).client(() -> hold("wr")).each(this::follow, () -> {
            if (mc.player.getVehicle() instanceof ShadowSteed s && s.wall() != null && s.getY() > GROUND + 5 && mc.player.getYaw() > 60) mc.player.setYaw(0);
        }).check(p -> {
            LOG.info("SMOKE along: {} ticks on the wall, z {} -> {}, y {}", walls, place.z, p.getZ(), p.getY() - GROUND);
            return walls > 40 && p.getZ() - place.z > 18 && p.getY() > GROUND + 3;
        }).photo();
        step("steed jumps off the wall").ticks(40).client(() -> hold("j")).at(8, this::hold).check(p -> steed(p) != null && steed(p).wall() == null && p.getX() > CLIFF + 6);

        mounted("steed tunnel", ShadowWeapon.SWORD, 24, RUN, -40.5, 0);
        step("steed ducks in a tunnel").ticks(46).server(p -> begin(p, true)).client(() -> hold("w")).each(this::follow, () -> {
        }).check(p -> {
            LOG.info("SMOKE tunnel: z {}, choked {}, health {} of {}", p.getZ(), choked, p.getHealth(), number);
            return p.getZ() > -30 && !choked && p.getHealth() >= number;
        });
        step("steed out of the tunnel").ticks(40).check(p -> !choked).client(() -> hold("w"));

        mounted("steed tramples", ShadowWeapon.SWORD, 24, RUN, -14.5, 0);
        step("steed runs them over").ticks(40).server(p -> {
            begin(p, true);
            for (int i = 0; i < 3; i++) foe(p, RUN, -4.5 + i * 4, 200, true);
        }).client(() -> hold("wr")).check(p -> {
            LOG.info("SMOKE trample: {}", foes.stream().map(h -> 200 - h.getHealth()).toList());
            return foes.stream().filter(h -> h.getHealth() < 199).count() >= 2;
        });
        Skill[] tricks = {Skill.TRAMPLE, Skill.STOMP, Skill.SHADE_LEAP, Skill.MIRE, Skill.HURL};
        for (Skill k : tricks) {
            mounted("steed " + k.id(), ShadowWeapon.SWORD, 40, RUN, -14.5, 0);
            step("steed skill " + k.id()).ticks(k == Skill.MIRE ? 60 : 34).server(p -> {
                begin(p, true);
                foe(p, RUN + 0.6, k == Skill.SHADE_LEAP ? -30.5 : k == Skill.MIRE ? -10.5 : k == Skill.STOMP ? -11.5 : -6.5, 300, k != Skill.MIRE);
            }).at(1, () -> SkillBar.press(mc, List.of(tricks).indexOf(k))).at(4, () -> hold(k == Skill.MIRE ? "wr" : "")).each(p -> {
                follow(p);
                climbed |= foes.get(0).hasStatusEffect(ModEffects.BOUND);
            }, () -> {
            }).check(p -> {
                LivingEntity h = foes.get(0);
                boolean caught = climbed;
                climbed = false;
                LOG.info("SMOKE steed skill {}: moved {}, husk lost {}, bound {}, mounted {}", k.id(), p.getPos().distanceTo(place), 300 - h.getHealth(), caught, steed(p) != null);
                return switch (k) {
                    case SHADE_LEAP -> p.getPos().distanceTo(place) > 12 && steed(p) != null;
                    case MIRE -> caught;
                    case HURL -> steed(p) == null && h.getHealth() < 299;
                    default -> h.getHealth() < 299;
                };
            }).photo();
        }
        mounted("steed wings", ShadowWeapon.SWORD, 40, RUN, -14.5, 0);
        step("steed flies").ticks(50).server(p -> {
            begin(p, true);
            act(p, Net.WINGS);
        }).each(this::follow, () -> {
        }).at(8, () -> hold("j")).at(11, () -> hold("")).at(20, () -> hold("j")).at(22, () -> hold("")).at(28, () -> hold("j")).at(30, () -> hold("")).check(p -> {
            LOG.info("SMOKE steed flies: {} high", high - GROUND);
            return high - GROUND > 5 && steed(p) != null;
        }).photo();
        step("steed off").ticks(20).server(p -> act(p, Net.WINGS)).at(2, () -> hold("c")).at(5, this::hold).check(p -> steed(p) == null && data(p).steed != null).clientCheck(() -> legs(2));
        step("steed melts").ticks(150).check(p -> data(p).steed == null && p.getServerWorld().getEntitiesByClass(ShadowSteed.class, p.getBoundingBox().expand(60), e -> true).isEmpty());
    }

    // ---- Плівки ----

    private Step ride(String clip, ShadowWeapon w, int level, double x, double z, float yaw, int frames, float... cam) {
        scene(clip, w, level, x, z, 0, cam);
        step("reel " + clip + " mount").ticks(24).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            if (data(p).steed != null) data(p).steed.discard();
            p.teleport(p.getServerWorld(), x, GROUND, z, yaw, 0);
            p.getServerWorld().getEntitiesByClass(ShadowSteed.class, p.getBoundingBox().expand(60), e -> true).forEach(Entity::discard);
        }).client(() -> mc.player.setYaw(yaw)).at(2, () -> press(GLFW.GLFW_KEY_SEMICOLON));
        step("reel " + clip + " slowly").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(4));
        return step("reel " + clip).ticks(frames);
    }

    void herdFilms() {
        yard();
        // Поява: з калюжі під гравцем
        for (int stage = 0; stage < 3; stage++) {
            int level = stage == 0 ? 15 : stage == 1 ? 24 : 45;
            scene("hr-rise-" + stage, ShadowWeapon.SWORD, level, RUN, -14.5, 0, 55, 9, 5f, 0.9f);
            step("reel hr-rise-" + stage + " clear").ticks(8).server(p -> p.getServerWorld().getEntitiesByClass(ShadowSteed.class, p.getBoundingBox().expand(80), q -> true).forEach(Entity::discard));
            step("reel hr-rise-" + stage).ticks(stage == 1 ? 60 : 34).reel("hr-rise-" + stage, 2).at(2, () -> press(GLFW.GLFW_KEY_SEMICOLON));
            cut("hr-rise-" + stage);
        }
        ride("hr-pool", ShadowWeapon.SWORD, 15, RUN, -16.5, 0, 60, 52, 24, 3.3f, 0.35f).reel("hr-pool", 2);
        cut("hr-pool");
        ride("hr-trot", ShadowWeapon.SWORD, 15, RUN, -16.5, 0, 44, 88, 7, 4.9f, 0.6f).reel("hr-trot", 3).at(1, () -> hold("w"));
        cut("hr-trot");
        ride("hr-run", ShadowWeapon.SWORD, 24, RUN, -16.5, 0, 48, 80, 8, 5.2f, 0.6f).reel("hr-run", 3).at(1, () -> hold("wr"));
        cut("hr-run");
        ride("hr-water", ShadowWeapon.SCYTHE, 45, RUN, 12.5, 0, 50, 70, 9, 5.4f, 0.5f).reel("hr-water", 3).at(1, () -> hold("wr"));
        cut("hr-water");
        ride("hr-wall", ShadowWeapon.SWORD, 24, CLIFF + 13.5, 10.5, 90, 56, 160, 6, 6.4f, 0.6f).reel("hr-wall", 3).at(1, () -> hold("wr"));
        cut("hr-wall");
        ride("hr-along", ShadowWeapon.SCYTHE, 45, CLIFF + 12.5, -4.5, 90, 56, 60, 10, 6.2f, 0.4f).reel("hr-along", 2).each(p -> {
        }, () -> {
            if (mc.player.getVehicle() instanceof ShadowSteed s && s.wall() != null && s.getY() > GROUND + 4 && mc.player.getYaw() > 60) mc.player.setYaw(0);
        }).at(1, () -> hold("wr"));
        cut("hr-along");
        ride("hr-leap", ShadowWeapon.SPEAR, 24, RUN, -16.5, 0, 56, 80, 6, 7, 1.2f).reel("hr-leap", 2).at(1, () -> hold("wr")).at(10, () -> hold("wrj")).at(22, () -> hold("wr"));
        cut("hr-leap");
        ride("fp-ride", ShadowWeapon.SWORD, 24, RUN, 2.5, 0, 60).reel("fp-ride", 2).at(1, () -> hold("wr")).at(34, () -> hold("wrj")).at(44, () -> hold("wr"));
        cut("fp-ride");
        ride("fp-climb", ShadowWeapon.SWORD, 45, CLIFF + 13.5, 10.5, 90, 50).reel("fp-climb", 2).at(1, () -> {
            hold("wr");
            mc.player.setPitch(-28);
        });
        cut("fp-climb");
        Object[][] tricks = {{"trample", 0}, {"stomp", 1}, {"shade_leap", 2}, {"hurl", 4}};
        for (Object[] t : tricks) {
            ride("hr-" + t[0], ShadowWeapon.SWORD, 45, RUN, -14.5, 0, 40, 75, 10, 6.4f, 0.7f).reel("hr-" + t[0], 2).server(p -> foe(p, RUN, -9.5, 400, true)).at(2, () -> SkillBar.press(mc, (int) t[1]));
            cut("hr-" + t[0]);
        }
        // Зграя
        for (Pack.Formation f : Pack.Formation.values()) {
            String clip = "pk-" + f.id();
            pack("reel " + clip, ShadowWeapon.SWORD, 30, RUN, 0.5, 6, f);
            step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
                camera = new float[]{25, 32, 9, 0.8f};
                view(Perspective.THIRD_PERSON_BACK);
                mc.options.hudHidden = true;
            });
            step("reel " + clip).ticks(26).reel(clip, 2).at(2, () -> hold("w")).at(16, this::hold);
            cut(clip);
        }
        pack("reel pk-hunt", ShadowWeapon.SWORD, 30, RUN, 0.5, 6, Pack.Formation.WEDGE);
        step("reel pk-hunt slow").ticks(3).server(p -> {
            p.getServer().getTickManager().setTickRate(4);
            foe(p, RUN, 4.1, 900, true);
        }).client(() -> {
            camera = new float[]{60, 26, 8, 0.7f, 2};
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.hudHidden = true;
            mc.player.setPitch(8);
        });
        step("reel pk-hunt").ticks(76).reel("pk-hunt", 2).at(2, () -> click(2)).at(30, () -> click(0)).at(43, () -> click(0)).at(56, () -> click(0)).at(69, () -> click(0));
        cut("pk-hunt");
        pack("reel pk-volley", ShadowWeapon.SPEAR, 45, RUN, 0.5, 6, Pack.Formation.CRESCENT);
        step("reel pk-volley slow").ticks(3).server(p -> {
            p.getServer().getTickManager().setTickRate(4);
            for (int i = 0; i < 3; i++) foe(p, RUN - 3.5 + i * 3.5, 6.5, 400, true);
        }).client(() -> {
            camera = new float[]{40, 30, 9, 0.7f, 3};
            view(Perspective.THIRD_PERSON_BACK);
            mc.options.hudHidden = true;
        });
        step("reel pk-volley").ticks(32).reel("pk-volley", 3).at(2, () -> remote(p -> act(p, Net.SKILL + Skill.VOLLEY.ordinal())));
        cut("pk-volley");
        step("herd films over").ticks(10).server(p -> {
            foes.forEach(Entity::discard);
            foes.clear();
            data(p).shadows.forEach(Entity::discard);
        });
    }
}
