package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWhale;
import ua.shadowself.AbyssWorks;
import ua.shadowself.WhalePath;
import ua.shadowself.Lore;
import ua.shadowself.ModBlocks;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Shore;
import ua.shadowself.client.Twin;

/** Безодня: спуск крізь криницю, пристань, море, що повертає, і вихід в іншій криниці. */
public class Deep extends Tale {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final int WELLS = -390;
    private Vec3d was;

    private static boolean deep(ServerPlayerEntity p) {
        return Abyss.within(p);
    }

    private static BlockPos well(int i) {
        return new BlockPos(WELLS + i * 12, GROUND, 6);
    }

    /** Одразу в потрібне місце Безодні, без падіння. */
    /** Де зараз усе відбувається: нагорі чи в Безодні. */
    boolean above;

    void go(ServerPlayerEntity p, double x, double y, double z, float yaw, float pitch) {
        ServerWorld w = above ? p.getServer().getOverworld() : p.getServer().getWorld(Abyss.WORLD);
        p.teleport(w, x, y, z, yaw, pitch);
        p.setVelocity(Vec3d.ZERO);
    }

    void leaveAbyss() {
        step("back to the world above").ticks(60).server(p -> {
            p.getAbilities().flying = false;
            p.getAbilities().allowFlying = false;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServer().getOverworld(), LANE, GROUND, 0.5, 0, 0);
        }).check(p -> !deep(p));
    }

    private static boolean watched;

    /** Хто й за що б'є гравця внизу: сама Безодня цього робити не має. */
    static void vigil() {
        if (watched) return;
        watched = true;
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, s, a) -> {
            if (e instanceof ServerPlayerEntity p && deep(p)) LOG.info("SMOKE hurt below: {} by {}, health {}, at {}, fell {}", a, s.getName(), p.getHealth(), p.getPos(), p.fallDistance);
            return true;
        });
    }

    void abyss() {
        vigil();
        ready("abyss", ShadowWeapon.SWORD, 24, WELLS + 0.5, 0.5);
        step("two wells").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < 2; i++) w.setBlockState(well(i), ModBlocks.WELL.getDefaultState());
            Abyss.get(p).wells.clear(); // у повному проході з криниці вже пили
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            data(p).level = 24;
        });
        step("drink from the second").ticks(10).server(p -> p.teleport(p.getServerWorld(), well(1).getX() + 0.5, GROUND, well(1).getZ() - 1.5, 0, 40))
                .at(4, () -> mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(well(1)), Direction.UP, well(1), false)))
                .check(p -> Abyss.get(p).wells.size() == 1);
        step("pour down the first").ticks(400).server(p -> {
            act(p, Net.FORM);
            p.teleport(p.getServerWorld(), well(0).getX() + 0.5, GROUND + 1, well(0).getZ() + 0.5, 0, 60);
        }).client(() -> view(Perspective.FIRST_PERSON)).at(4, () -> hold("c")).at(24, this::hold).until(p -> deep(p) && p.isOnGround() && p.getY() < AbyssLand.DOCK + 3).check(p -> {
            LOG.info("SMOKE abyss: world {}, at {}, wells {}, health {}", p.getWorld().getRegistryKey().getValue(), p.getPos(), Abyss.get(p).wells.size(), p.getHealth());
            return deep(p) && Abyss.get(p).wells.size() == 2 && p.getHealth() > 18;
        });
        step("the shore").ticks(70).client(() -> mc.player.setPitch(5)).check(p -> {
            int[] q = AbyssWorks.pool(0);
            return p.isOnGround() && p.getServerWorld().getBlockState(new BlockPos(q[0], AbyssLand.DOCK, q[1])).isOf(AbyssBlocks.POOL);
        }).clientCheck(() -> Shore.wells() == 2 && mc.world.getRegistryKey() == Abyss.WORLD).photo();
        step("someone walks beside").ticks(110).client(() -> view(Perspective.THIRD_PERSON_FRONT)).at(60, () -> hold("w")).at(75, this::hold).check(p -> true).clientCheck(() -> {
            LOG.info("SMOKE twin: shown {}, at {}, me at {}", Twin.shown(), Twin.where(), mc.player.getPos());
            return Twin.shown() > 0.9f && Twin.where().distanceTo(mc.player.getPos()) < 5;
        }).photo();
        rideWhale(false);
        step("the sea gives back").ticks(70).server(p -> {
            was = p.getPos();
            Abyss.get(p);
            p.teleport(p.getServerWorld(), 60.5, AbyssLand.SEA + 3, 60.5, 0, 0);
        }).check(p -> {
            LOG.info("SMOKE sea: from {} to {}", was, p.getPos());
            return p.getPos().distanceTo(was) < 3;
        });
        step("no one dies here").ticks(60).server(p -> p.damage(p.getDamageSources().magic(), 900)).check(p -> p.isAlive() && deep(p) && p.getHealth() > 3);
        step("an empty pool is calm").ticks(40).server(p -> {
            int[] q = AbyssWorks.pool(5);
            p.teleport(p.getServerWorld(), q[0] + 0.5, AbyssLand.DOCK + 1, q[1] + 0.5, 0, 0);
        }).check(Deep::deep);
        step("the great pool is shut").ticks(40).server(p -> p.teleport(p.getServerWorld(), 0.5, AbyssLand.DOCK + 1, 2.5, 0, 0)).check(Deep::deep);
        step("out of another well").ticks(120).server(p -> {
            int[] q = AbyssWorks.pool(0);
            p.teleport(p.getServerWorld(), q[0] + 0.5, AbyssLand.DOCK + 1, q[1] + 0.5, 0, 0);
        }).until(p -> !deep(p) && p.age % 20 == 0).check(p -> {
            LOG.info("SMOKE surfaced at {}, the well at {}", p.getPos(), well(1));
            return !deep(p) && p.squaredDistanceTo(Vec3d.ofCenter(well(1))) < 9;
        }).photo();
        step("abyss ends").ticks(10).server(p -> p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, p.getBoundingBox().expand(40), e -> true).forEach(Entity::discard));
    }

    /** Наздогнати кита, стрибнути йому на спину, проїхатись і зіскочити. */
    private void rideWhale(boolean film) {
        step("where the whale swims").ticks(70).server(p -> {
            p.changeGameMode(GameMode.SPECTATOR);
            double[] at = WhalePath.at(WhalePath.along(0, p.getWorld().getTime() + 60));
            go(p, at[0], at[1] + 7, at[2], 0, 60);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> {
            LOG.info("SMOKE whale: {}", AbyssWhale.whale(0));
            return AbyssWhale.whale(0) != null && AbyssWhale.whale(0).age > 10;
        });
        step("onto its back").ticks(26).server(p -> {
            Vec3d at = AbyssWhale.whale(0).back(1).add(0, 1, 0);
            go(p, at.x, at.y, at.z, AbyssWhale.whale(0).getYaw(), 10);
            p.changeGameMode(GameMode.SURVIVAL);
        }).check(p -> {
            LOG.info("SMOKE on the whale: vehicle {}, me {}, back {}", p.getVehicle(), p.getPos(), AbyssWhale.whale(0).back(1));
            return p.getVehicle() instanceof AbyssWhale;
        }).clientCheck(() -> mc.player.getVehicle() instanceof AbyssWhale);
        if (film) {
            step("reel ab-ride slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
                view(Perspective.THIRD_PERSON_BACK);
                mc.options.hudHidden = true;
                mc.player.setYaw(mc.player.getVehicle().getYaw() + 35);
                mc.player.setPitch(16);
            });
            step("reel ab-ride").ticks(60).reel("ab-ride", 2);
            step("reel ab-ride done").ticks(2).server(p -> p.getServer().getTickManager().setTickRate(20));
        } else step("the ride").ticks(120).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> p.getVehicle() instanceof AbyssWhale).clientCheck(() -> {
            LOG.info("SMOKE ride: whale {}, me {}, twin {}", mc.player.getVehicle().getPos(), mc.player.getPos(), Twin.shown());
            return mc.player.getVehicle().distanceTo(mc.player) < 5;
        }).photo();
        step("leap off").ticks(30).at(2, () -> hold("c")).at(6, this::hold).check(p -> !p.hasVehicle());
        step("back on the shore").ticks(20).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> p.isOnGround());
    }

    /** Вид: {звідки x, y, z, куди дивитись, нахил}. */
    void sight(String clip, int ticks, double x, double y, double z, float yaw, float pitch, Runnable during) {
        step("reel " + clip + " ready").ticks(90).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(GameMode.SPECTATOR);
            if (during == null) { // збоку від кита, попереду на його дорозі
                double t = p.getWorld().getTime() + 90, s = WhalePath.along(0, t);
                double[] at = WhalePath.at(s + 16), a = WhalePath.at(s + 6), b = WhalePath.at(s + 7);
                Vec3d f = new Vec3d(b[0] - a[0], 0, b[2] - a[2]).normalize(), eye = new Vec3d(at[0] - f.z * 13, at[1] + 1.5, at[2] + f.x * 13), to = new Vec3d(a[0], a[1], a[2]).subtract(eye);
                go(p, eye.x, eye.y, eye.z, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0);
            } else go(p, x, y, z, yaw, pitch);
        }).client(() -> {
            hold();
            camera = null;
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(75);
        });
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
            if (during == null) return;
            mc.player.setYaw(yaw);
            mc.player.setPitch(pitch);
        });
        step("reel " + clip).ticks(ticks).reel(clip, 2).at(1, during == null ? this::hold : during).check(p -> {
            LOG.info("SMOKE sight {}: at {}, in {}, below {}", clip, p.getPos(), p.getServerWorld().getBlockState(p.getBlockPos().up()), p.getServerWorld().getBlockState(p.getBlockPos().down(2)));
            return true;
        });
    }

    void abyssFilms() {
        vigil();
        ready("abyss films", ShadowWeapon.SWORD, 24, WELLS + 0.5, 0.5);
        step("a well for the fall").ticks(20).server(p -> {
            p.getServerWorld().setBlockState(well(0), ModBlocks.WELL.getDefaultState());
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
        });
        String clip = "ab-fall";
        step("reel " + clip + " slow").ticks(3).server(p -> {
            p.getServer().getTickManager().setTickRate(4);
            act(p, Net.FORM);
            p.teleport(p.getServerWorld(), well(0).getX() + 0.5, GROUND + 1, well(0).getZ() + 0.5, 0, 40);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
            mc.options.getFov().setValue(78);
        });
        step("reel " + clip).ticks(26).reel(clip, 2).at(2, () -> hold("c")).at(24, this::hold);
        step("falling").ticks(12).until(p -> deep(p) && p.age > 5);
        step("reel ab-land").ticks(190).reel("ab-land", 1);
        cut(clip);
        sight("ab-shore", 40, 0.5, 66, 17, 180, 2, () -> hold("w"));
        sight("ab-wide", 30, -40, 104, 40, 225, 24, () -> {
        });
        sight("ab-forest", 40, 0.5, 74, -104, 180, 6, () -> hold("w"));
        sight("ab-forge", 30, 62, 70, 98, -25, 14, () -> {
        });
        sight("ab-gate", 30, -94, 74, 100, 0, 6, () -> {
        });
        sight("ab-house", 30, -128, 88, -46, 90, 14, () -> {
        });
        sight("ab-bells", 30, 134, 82, -52, -80, 6, () -> {
        });
        sight("ab-sea", 40, 30, 47, 44, -60, 4, () -> {
        });
        sight("ab-dome", 30, 17, 9, 17, 135, -8, () -> {
        });
        sight("ab-whale", 60, 0, 0, 0, 0, 0, null);
        rideWhale(true);
        step("reel ab-twin ready").ticks(110).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, 0.5, AbyssLand.DOCK + 1, 16.5, 200, 4);
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
        });
        step("reel ab-twin slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
        step("reel ab-twin").ticks(70).reel("ab-twin", 2).at(22, () -> hold("c")).at(30, this::hold).at(44, () -> click(0));
        step("films end").ticks(5).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
        }).client(() -> {
            hold();
            mc.options.hudHidden = false;
        });
        leaveAbyss();
    }
}
