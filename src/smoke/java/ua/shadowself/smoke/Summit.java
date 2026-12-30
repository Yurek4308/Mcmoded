package ua.shadowself.smoke;

import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.RiftEntity;
import ua.shadowself.RiftLord;
import ua.shadowself.RiftShade;
import ua.shadowself.Rifts;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowLogic;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.List;

/** Кінець гри: тіні босів, глибокі розломи й Володар. */
public class Summit extends Kusari {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double PEAK = -330.5;
    private final List<LivingEntity> prey = new ArrayList<>();
    private float before;

    private void clean(ServerPlayerEntity p) {
        prey.forEach(Entity::discard);
        prey.clear();
        p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(70), e -> e != p).forEach(Entity::discard);
        ShadowData d = data(p);
        d.lord = null;
        if (d.rift != null) d.rift.vanish();
    }

    private void husk(ServerPlayerEntity p, double side, double ahead) {
        HuskEntity h = EntityType.HUSK.create(p.getServerWorld());
        h.refreshPositionAndAngles(p.getX() + side, GROUND, p.getZ() + ahead, 180, 0);
        h.setPersistent();
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(99);
        h.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0);
        h.setHealth(99);
        p.getServerWorld().spawnEntity(h);
        prey.add(h);
    }

    static void give(ServerPlayerEntity p, Path s, boolean yes) {
        AdvancementEntry e = s.entry(p);
        if (yes) p.getAdvancementTracker().grantCriterion(e, "done");
        else p.getAdvancementTracker().revokeCriterion(e, "done");
        data(p).path = Path.read(p);
    }

    private static final Skill[] POWERS = {Skill.SKULLS, Skill.BREATH, Skill.HEARTBEAT, Skill.CURSE, Skill.ABYSS};

    private void cast(ServerPlayerEntity p, Skill k) {
        java.util.Arrays.fill(data(p).readyAt, 0);
        data(p).energy = data(p).maxEnergy();
        data(p).set(ShadowData.TROPHY, true);
        act(p, Net.SKILL + k.ordinal());
    }

    void summit() {
        ready("boss powers", ShadowWeapon.SWORD, 45, PEAK, 0.5);
        step("power is locked").ticks(12).server(p -> {
            clean(p);
            for (Skill k : POWERS) give(p, k.trophy(), false);
            husk(p, 0, 6);
            cast(p, Skill.SKULLS);
        }).check(p -> prey.get(0).getHealth() == 99);
        for (Skill k : POWERS) {
            step("power " + k.id()).ticks(k == Skill.ABYSS ? 92 : 74).server(p -> {
                clean(p);
                give(p, k.trophy(), true);
                husk(p, -1.6, 7);
                husk(p, 1.8, 9);
                p.setYaw(0);
                p.setPitch(8);
                cast(p, k);
            }).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> {
                float a = 99 - prey.get(0).getHealth(), b = 99 - prey.get(1).getHealth();
                LOG.info("SMOKE power {}: took {} and {}", k, a, b);
                return a > 8 && b > 8;
            }).photo();
        }
        step("a real wither leaves its shadow").ticks(20).server(p -> {
            clean(p);
            give(p, Path.WITHER, false);
            WitherEntity w = EntityType.WITHER.create(p.getServerWorld());
            w.refreshPositionAndAngles(p.getX(), GROUND + 6, p.getZ() + 9, 0, 0);
            w.setAiDisabled(true);
            p.getServerWorld().spawnEntity(w);
            w.setHealth(1);
            w.damage(p.getDamageSources().playerAttack(p), 50);
        }).check(p -> Path.WITHER.in(Path.read(p)));

        ready("the gate", ShadowWeapon.SWORD, 49, PEAK, 0.5);
        step("level 50 is locked").ticks(8).server(p -> {
            clean(p);
            give(p, Path.LORD, false);
            data(p).level = 49;
            data(p).xp = 0;
            ShadowLogic.addXp(p, data(p), 5000);
        }).check(p -> data(p).level == 49 && data(p).xp == ShadowData.xpNeeded(49));
        step("a deep rift").ticks(40).server(p -> data(p).rift = RiftEntity.tear(p, data(p), new Vec3d(PEAK, GROUND, 8.5), true))
                .check(p -> data(p).rift != null && data(p).rift.isDeep()).photo();
        step("the seal calls").ticks(75).server(p -> {
            clean(p);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 6000, 3));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 6000, 4));
            Rifts.summon(p);
        }).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> data(p).dueling() && data(p).lord.phase() == 1).photo();
        for (int phase = 1; phase <= 3; phase++) {
            int now = phase;
            step("lord phase " + phase).ticks(phase == 1 ? 160 : 260).server(p -> {
                before = p.getHealth();
                if (now > 1) data(p).lord.setHealth(now == 2 ? 640 : 310);
            }).each(p -> before = Math.min(before, p.getHealth()), () -> {
            }).check(p -> {
                LOG.info("SMOKE lord phase {}: at {} blocks, lowest hearts {}", now, data(p).lord == null ? -1 : data(p).lord.distanceTo(p), before);
                return data(p).dueling() && data(p).lord.phase() == now && before < p.getMaxHealth();
            }).photo();
        }
        step("one blow takes no more than the cap").ticks(6).server(p -> {
            data(p).lord.timeUntilRegen = 0;
            before = data(p).lord.getHealth();
            data(p).lord.damage(p.getDamageSources().magic(), 900);
        }).check(p -> before - data(p).lord.getHealth() < 50);
        step("the lord falls").ticks(40).server(p -> {
            data(p).xp = ShadowData.xpNeeded(49);
            data(p).lord.setHealth(2);
            data(p).lord.timeUntilRegen = 0;
            data(p).lord.damage(p.getDamageSources().playerAttack(p), 40);
        }).check(p -> Path.LORD.in(Path.read(p)) && data(p).level == 50 && data(p).lord == null).photo();
        step("the seal comes back").ticks(40).server(p -> {
            clean(p);
            p.getInventory().remove(s -> s.isOf(ModItems.LORD_SEAL), -1, p.playerScreenHandler.getCraftingInput());
            Rifts.summon(p);
            p.teleport(p.getServerWorld(), PEAK - 120, GROUND, 0.5, 0, 0);
        }).check(p -> {
            LOG.info("SMOKE seal: {} back, lord {}, at {}, level {}", p.getInventory().count(ModItems.LORD_SEAL), data(p).lord, p.getPos(), data(p).level);
            return p.getInventory().count(ModItems.LORD_SEAL) == 1 && data(p).lord == null;
        });
        step("summit ends").ticks(5).server(p -> {
            clean(p);
            p.getInventory().remove(s -> s.isOf(ModItems.LORD_SEAL), -1, p.playerScreenHandler.getCraftingInput());
            p.clearStatusEffects();
            home(p);
        });
    }

    // ---- Плівки ----

    private void power(String clip, Skill k, int ticks, float... cam) {
        scene(clip, ShadowWeapon.SWORD, 45, PEAK, 0.5, 0, cam);
        step("reel " + clip).ticks(ticks).reel(clip, 2).server(p -> {
            clean(p);
            give(p, k.trophy(), true);
            husk(p, -2, 8);
            husk(p, 0.6, 10);
            husk(p, 2.8, 8.5);
        }).at(3, () -> remote(p -> cast(p, k)));
        cut(clip);
    }

    private void lord(String clip, int phase, int skip, int ticks, float... cam) {
        scene(clip, ShadowWeapon.SWORD, 45, PEAK, 0.5, 0, cam);
        step("reel " + clip + " wakes").ticks(skip).server(p -> {
            clean(p);
            p.getServer().getTickManager().setTickRate(20);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 2000, 4));
            Rifts.summon(p);
            if (phase > 1) data(p).lord.setHealth(phase == 2 ? 640 : 310);
        });
        step("reel " + clip).ticks(ticks).reel(clip, 2).server(p -> p.getServer().getTickManager().setTickRate(4));
        cut(clip);
    }

    void summitFilms() {
        power("bs-wither", Skill.SKULLS, 66, 28, 6, 9, 2);
        power("bs-dragon", Skill.BREATH, 72, 74, 6, 15, 3);
        power("bs-warden", Skill.HEARTBEAT, 66, 32, 8, 9, 1.8f);
        power("bs-guardian", Skill.CURSE, 70, 34, 10, 10, 2.4f);
        power("bs-abyss", Skill.ABYSS, 90, 36, 12, 12, 2.4f);
        lord("ld-rise", 1, 1, 96, 40, 8, 12, 2.4f);
        lord("ld-one", 1, 66, 130, 62, 10, 13, 2);
        lord("ld-two", 2, 116, 130, 62, 10, 13, 2.2f);
        lord("ld-three", 3, 116, 150, 60, 12, 14, 2.4f);
        step("summit films end").ticks(5).server(p -> {
            clean(p);
            p.clearStatusEffects();
        });
    }
}
