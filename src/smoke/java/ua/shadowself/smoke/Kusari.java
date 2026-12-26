package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Net;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.List;

/** Ланцюг із серпом: удари здалеку, млин, гак і чотири навички. */
public class Kusari extends Trail {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double YARD = -290.5;
    private final List<HuskEntity> prey = new ArrayList<>();
    private double far, high;
    private boolean arrowBack;

    private void free(ServerPlayerEntity p) {
        prey.forEach(Entity::discard);
        prey.clear();
        p.getServerWorld().getEntitiesByClass(ArrowEntity.class, p.getBoundingBox().expand(40), a -> true).forEach(Entity::discard);
    }

    private HuskEntity put(ServerPlayerEntity p, double side, double ahead) {
        HuskEntity h = EntityType.HUSK.create(p.getServerWorld());
        h.refreshPositionAndAngles(p.getX() + side, GROUND, p.getZ() + ahead, 180, 0);
        h.setPersistent();
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(90);
        h.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0);
        h.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(0);
        h.setHealth(90);
        p.getServerWorld().spawnEntity(h);
        prey.add(h);
        return h;
    }

    private float lost(int i) {
        return 90 - prey.get(i).getHealth();
    }

    private void use(Skill k) {
        remote(p -> {
            java.util.Arrays.fill(data(p).readyAt, 0);
            data(p).energy = data(p).maxEnergy();
            act(p, Net.SKILL + k.ordinal());
        });
    }

    void kusari() {
        ready("chain in hand", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("chain hangs").ticks(30).server(this::free).client(() -> view(Perspective.THIRD_PERSON_FRONT)).photo();
        step("chain hits far").ticks(16).server(p -> {
            free(p);
            put(p, 0, 5);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).at(2, () -> click(0)).check(p -> {
            LOG.info("SMOKE chain: first swing took {}", lost(0));
            return lost(0) > 3;
        }).photo();
        ready("chain spin", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("chain whirls").ticks(34).server(p -> {
            free(p);
            put(p, 2.2, 0);
            ArrowEntity a = new ArrowEntity(p.getServerWorld(), p.getX(), GROUND + 1.2, p.getZ() + 9, new ItemStack(Items.ARROW), null);
            a.setNoGravity(true);
            a.setVelocity(0, 0, -0.45);
            p.getServerWorld().spawnEntity(a);
            arrowBack = false;
        }).at(1, () -> hold("u")).each(p -> p.getServerWorld().getEntitiesByClass(ArrowEntity.class, p.getBoundingBox().expand(20), a -> a.getOwner() == p).forEach(a -> arrowBack = true), () -> {
        }).check(p -> {
            LOG.info("SMOKE chain: whirl took {}, arrow turned {}", lost(0), arrowBack);
            return lost(0) > 2 && arrowBack;
        }).photo();
        step("whirl ends").ticks(20).client(this::hold);
        ready("chain hook", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("hook drags").ticks(44).server(p -> {
            free(p);
            put(p, 0, 9.5);
        }).at(2, () -> hold("u")).at(20, this::hold).check(p -> {
            far = prey.get(0).distanceTo(p);
            LOG.info("SMOKE chain: hook took {}, now {} blocks away", lost(0), far);
            return lost(0) > 5 && far < 4.5;
        }).photo();
        ready("chain lasso", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("lasso catches three").ticks(28).server(p -> {
            free(p);
            put(p, -3, 7);
            put(p, 0, 8);
            put(p, 3, 7);
        }).at(2, () -> use(Skill.LASSO)).check(p -> {
            far = 0;
            for (HuskEntity h : prey) far = Math.max(far, h.distanceTo(p));
            LOG.info("SMOKE chain: lasso, farthest {}", far);
            return far < 5.2 && lost(0) > 3 && lost(1) > 3 && lost(2) > 3;
        }).photo();
        ready("chain mill", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("mill mows").ticks(50).server(p -> {
            free(p);
            put(p, 3, 0);
            put(p, -3, 1);
        }).at(2, () -> use(Skill.MILL)).check(p -> {
            LOG.info("SMOKE chain: mill took {} and {}", lost(0), lost(1));
            return lost(0) > 12 && lost(1) > 12;
        }).photo();
        ready("chain anchor", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("anchor shares pain").ticks(40).server(p -> {
            free(p);
            put(p, 0, 5);
            put(p, 3, 7);
        }).at(2, () -> use(Skill.ANCHOR)).at(24, () -> remote(p -> {
            high = prey.get(1).getHealth();
            prey.get(0).damage(p.getDamageSources().magic(), 20);
        })).check(p -> {
            LOG.info("SMOKE chain: the other one felt {}", high - prey.get(1).getHealth());
            return high - prey.get(1).getHealth() > 4;
        }).photo();
        ready("chain gallows", ShadowWeapon.CHAIN, 40, YARD, 0.5);
        step("gallows lifts").ticks(60).server(p -> {
            free(p);
            put(p, 0, 7);
            high = 0;
        }).at(2, () -> use(Skill.GALLOWS)).each(p -> high = Math.max(high, prey.isEmpty() ? 0 : prey.get(0).getY() - GROUND), () -> {
        }).check(p -> {
            LOG.info("SMOKE chain: gallows lifted {} and took {}", high, lost(0));
            return high > 2.5 && (lost(0) > 25 || !prey.get(0).isAlive());
        }).photo();
        step("chain put away").ticks(8).server(p -> {
            free(p);
            act(p, Net.WEAPON_LAST);
        });
    }

    // ---- Плівки ----

    private void series(String clip, int level, float... cam) {
        scene(clip, ShadowWeapon.CHAIN, level, YARD, 0.5, cam.length == 0 ? 4.6 : 0, cam);
        step("reel " + clip).ticks(76).reel(clip, 2).at(2, () -> click(0)).at(18, () -> click(0)).at(34, () -> click(0)).at(50, () -> click(0)).server(this::free);
        cut(clip);
    }

    private void trick(String clip, int level, Skill k, int ticks, double near, float... cam) {
        scene(clip, ShadowWeapon.CHAIN, level, YARD, 0.5, 0, cam);
        step("reel " + clip).ticks(ticks).reel(clip, 2).server(p -> {
            free(p);
            put(p, -2.6, 6.5 * near);
            put(p, 0.4, 7.5 * near);
            put(p, 2.8, 6 * near);
        }).at(3, () -> use(k));
        cut(clip);
    }

    void chainFilms() {
        series("ch-void", 24 - 5, 150, 14, 5.4f, 1);
        series("ch-beast", 30, 140, 12, 5.4f, 1);
        series("ch-shard", 42, 35, 16, 5.4f, 1);
        series("ch-first", 30);
        series("ch-first-shard", 42);
        for (int i = 0; i < 2; i++) {
            boolean first = i == 1;
            String clip = first ? "ch-hook-first" : "ch-hook";
            float[] cam = first ? new float[0] : new float[]{58, 14, 6.4f, 1};
            scene(clip, ShadowWeapon.CHAIN, 30, YARD, 0.5, 0, cam);
            step("reel " + clip).ticks(70).reel(clip, 2).server(p -> {
                free(p);
                put(p, 0, 8.5);
            }).at(2, () -> hold("u")).at(34, this::hold);
            cut(clip);
        }
        for (int i = 0; i < 2; i++) { // посеред бою меч перетікає в ланцюг і дістає відкинутого
            String clip = i == 0 ? "ch-flow" : "ch-flow-first";
            scene(clip, ShadowWeapon.SWORD, 44, YARD, 0.5, 3.2, i == 0 ? new float[]{66, 12, 6.2f, 1} : new float[0]);
            step("reel " + clip).ticks(46).reel(clip, 1).server(p -> data(p).other = ShadowWeapon.CHAIN.ordinal())
                    .at(3, () -> mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND)).at(12, SmokeRun::flow);
            cut(clip);
        }
        trick("ch-lasso", 30, Skill.LASSO, 44, 1, 48, 18, 6.5f, 1);
        trick("ch-mill", 42, Skill.MILL, 60, 0.55, 40, 22, 6.5f, 1);
        trick("ch-anchor", 34, Skill.ANCHOR, 60, 0.9, 58, 26, 7.5f, 0.6f);
        trick("ch-gallows", 44, Skill.GALLOWS, 60, 1, 62, 6, 8.5f, 2);
        step("chain films end").ticks(5).server(this::free);
    }
}
