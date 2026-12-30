package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Limbs;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowWeapon;

import java.util.ArrayList;
import java.util.List;

/** Вороги з власними тілами: чужі тіні з розломів і бунтівна тінь у всіх фазах. */
public class Foes extends Alive {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double DEN = -230.5;
    private final List<LivingEntity> den = new ArrayList<>();
    private float hearts;

    private void den() {
        step("foes yard").ticks(50).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.teleport(w, DEN, GROUND, 0.5, 0, 0);
            for (int x = -244; x <= -217; x++) for (int z = 14; z < 17; z++) for (int y = 0; y < 9; y++)
                w.setBlockState(new BlockPos(x, GROUND + y, z), (y % 4 == 3 ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS).getDefaultState(), 2);
        });
    }

    private void clear(ServerPlayerEntity p) {
        den.forEach(Entity::discard);
        den.clear();
        p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(60), e -> e instanceof RiftShade || e instanceof RebelShadow).forEach(Entity::discard);
    }

    private RiftShade shade(ServerPlayerEntity p, RiftShade.Kind k, double x, double z, boolean still) {
        RiftShade s = RiftShade.create(p.getServerWorld(), k, 20, new Vec3d(x, GROUND, z));
        s.setAiDisabled(still);
        s.refreshPositionAndAngles(x, GROUND, z, 180, 0);
        s.setBodyYaw(180);
        s.setHeadYaw(180);
        p.getServerWorld().spawnEntity(s);
        den.add(s);
        return s;
    }

    void foes() {
        den();
        for (RiftShade.Kind k : RiftShade.Kind.values()) {
            ready("foe " + k, ShadowWeapon.SWORD, 25, DEN, 0.5);
            step("foe " + k + " fights").ticks(90).server(p -> {
                clear(p);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, k == RiftShade.Kind.GUARDIAN ? 2 : 1)); // герой стоїть і не ухиляється
                hearts = p.getHealth();
                shade(p, k, DEN, k == RiftShade.Kind.ARCHER ? 11.5 : 5.5, false);
            }).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> {
                LOG.info("SMOKE foe {}: hearts {} -> {}, {} blocks away", k, hearts, p.getHealth(), den.get(0).distanceTo(p));
                return den.get(0).isAlive() && p.getHealth() < hearts;
            }).photo();
        }
        ready("foe without a hand", ShadowWeapon.SCYTHE, 40, DEN, 0.5);
        step("foe loses a hand").ticks(24).server(p -> {
            clear(p);
            RiftShade s = shade(p, RiftShade.Kind.BRUTE, DEN, 5.5, true);
            Limbs.sever(p, s, Limbs.RIGHT_ARM, ShadowWeapon.SCYTHE);
        }).check(p -> Limbs.mask(den.get(0)) == Limbs.RIGHT_ARM).photo();
        for (int phase = 1; phase <= 3; phase++) {
            int now = phase;
            if (phase == 1) {
                ready("rebel body", ShadowWeapon.SWORD, 25, DEN, 0.5);
                step("rebel rises").ticks(50).server(p -> {
                    clear(p);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 2000, 4));
                    den.add(RebelShadow.rise(p, new Vec3d(DEN, GROUND, 6.5), false));
                }).check(p -> den.get(0) instanceof RebelShadow r && p.getUuid().equals(r.face())).photo();
                continue;
            }
            step("rebel phase " + phase).ticks(60).server(p -> den.get(0).setHealth(den.get(0).getMaxHealth() * (now == 2 ? 0.6f : 0.3f))).check(p -> ((RebelShadow) den.get(0)).phase() == now).photo();
        }
        step("foes leave").ticks(10).server(this::clear);
    }

    // ---- Плівки ----

    void foeFilms() {
        den();
        for (RiftShade.Kind k : RiftShade.Kind.values()) {
            String clip = "fo-" + k.name().toLowerCase();
            boolean big = k == RiftShade.Kind.GUARDIAN;
            scene(clip, ShadowWeapon.SWORD, 24, DEN, 0.5, 0, 72, 9, k == RiftShade.Kind.ARCHER ? 9.5f : big ? 7.4f : 6.2f, big ? 1.5f : 1.1f);
            step("reel " + clip).ticks(72).reel(clip, 2).at(1, () -> hold("")).server(p -> {
                clear(p);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 400, 4));
                shade(p, k, DEN + (k == RiftShade.Kind.ARCHER ? 1.5 : 0), k == RiftShade.Kind.ARCHER ? 7.5 : 4.5, false);
            });
            cut(clip);
        }
        for (int phase = 1; phase <= 3; phase++) {
            int now = phase;
            String clip = "rb-" + phase;
            scene(clip, ShadowWeapon.SWORD, 25, DEN, 0.5, 0, 68, 9, 6.6f, 1.2f);
            step("reel " + clip).ticks(80).reel(clip, 2).server(p -> {
                clear(p);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 400, 4));
                RebelShadow r = RebelShadow.rise(p, new Vec3d(DEN, GROUND, 4.5), false);
                r.setHealth(r.getMaxHealth() * (now == 1 ? 1 : now == 2 ? 0.6f : 0.3f));
                den.add(r);
            });
            cut(clip);
        }
        step("foes gone").ticks(5).server(this::clear);
    }
}
