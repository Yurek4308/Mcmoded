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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Lore;
import ua.shadowself.ModBlocks;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Shore;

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
    void go(ServerPlayerEntity p, double x, double y, double z, float yaw, float pitch) {
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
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

    void abyss() {
        ready("abyss", ShadowWeapon.SWORD, 24, WELLS + 0.5, 0.5);
        step("two wells").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < 2; i++) w.setBlockState(well(i), ModBlocks.WELL.getDefaultState());
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            data(p).level = 24;
        });
        step("drink from the second").ticks(10).server(p -> p.teleport(p.getServerWorld(), well(1).getX() + 0.5, GROUND, well(1).getZ() - 1.5, 0, 40))
                .at(4, () -> mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(well(1)), Direction.UP, well(1), false)))
                .check(p -> Abyss.get(p).wells.size() == 1);
        step("pour down the first").ticks(140).server(p -> {
            act(p, Net.FORM);
            p.teleport(p.getServerWorld(), well(0).getX() + 0.5, GROUND + 1, well(0).getZ() + 0.5, 0, 60);
        }).client(() -> view(Perspective.FIRST_PERSON)).at(4, () -> hold("c")).at(24, this::hold).until(p -> deep(p) && p.isOnGround()).check(p -> {
            LOG.info("SMOKE abyss: world {}, at {}, wells {}", p.getWorld().getRegistryKey().getValue(), p.getPos(), Abyss.get(p).wells.size());
            return deep(p) && Abyss.get(p).wells.size() == 2;
        });
        step("the shore").ticks(70).client(() -> mc.player.setPitch(5)).check(p -> {
            int[] q = AbyssWorks.pool(0);
            return p.isOnGround() && p.getServerWorld().getBlockState(new BlockPos(q[0], AbyssLand.DOCK, q[1])).isOf(AbyssBlocks.POOL);
        }).clientCheck(() -> Shore.wells() == 2 && mc.world.getRegistryKey() == Abyss.WORLD).photo();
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

    /** Вид: {звідки x, y, z, куди дивитись, нахил}. */
    private void sight(String clip, int ticks, double x, double y, double z, float yaw, float pitch, Runnable during) {
        step("reel " + clip + " ready").ticks(90).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            go(p, x, y, z, yaw, pitch);
        }).client(() -> {
            hold();
            camera = null;
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = true;
            mc.options.getFov().setValue(75);
        });
        step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4)).client(() -> {
            mc.player.setYaw(yaw);
            mc.player.setPitch(pitch);
        });
        step("reel " + clip).ticks(ticks).reel(clip, 2).at(1, during).check(p -> {
            LOG.info("SMOKE sight {}: at {}, in {}, below {}", clip, p.getPos(), p.getServerWorld().getBlockState(p.getBlockPos().up()), p.getServerWorld().getBlockState(p.getBlockPos().down(2)));
            return true;
        });
    }

    void abyssFilms() {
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
        step("reel ab-land").ticks(110).reel("ab-land", 1);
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
        sight("ab-dome", 30, 15, 9, 15, 135, -4, () -> {
        });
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
