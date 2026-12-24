package ua.shadowself.smoke;

import java.util.List;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Agile;
import ua.shadowself.Limbs;
import ua.shadowself.ModEntities;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Stumps;

/** Перевірка відсікання: шанс, наслідки, пам'ять і те, що все це видно. */
public class Severing extends Motion {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private MobEntity victim;
    private int most, flew, before;

    private MobEntity victim(ServerPlayerEntity p, EntityType<? extends MobEntity> type, double ahead, boolean still) {
        if (victim != null) victim.discard();
        victim = type.create(p.getServerWorld());
        victim.refreshPositionAndAngles(p.getX(), GROUND, p.getZ() + ahead, 180, 0);
        victim.setHeadYaw(180);
        victim.setBodyYaw(180);
        victim.setPersistent();
        victim.setAiDisabled(still);
        if (type == EntityType.SKELETON || type == EntityType.WITHER_SKELETON) victim.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        if (type == EntityType.PILLAGER) victim.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        if (type == EntityType.ZOMBIE) {
            victim.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            victim.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            victim.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            victim.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        }
        p.getServerWorld().spawnEntity(victim);
        return victim;
    }

    private void off(int bit, ShadowWeapon w) {
        remote(p -> Limbs.sever(p, victim, bit, w));
    }

    private Step watch(String name, int ticks) {
        return step(name).ticks(ticks).each(p -> {
        }, () -> {
            most = Math.max(most, Stumps.stumps);
            flew = Math.max(flew, Stumps.pieces());
        });
    }

    void limbs() {
        ready("limbs", ShadowWeapon.SWORD, 24, LANE, 0.5).client(() -> {
            hold();
            view(Perspective.FIRST_PERSON);
            mc.options.getFov().setValue(70);
        });
        // Шанс: справжній кидок, багато разів, по напівживому ворогу
        step("limb chances").ticks(8).server(p -> {
            StringBuilder s = new StringBuilder();
            boolean ok = true;
            float last = 0;
            for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.DAGGER, ShadowWeapon.SWORD, ShadowWeapon.SCYTHE}) {
                int hits = 0, n = 4000;
                for (int i = 0; i < n; i++) {
                    MobEntity m = EntityType.HUSK.create(p.getServerWorld());
                    m.setPosition(p.getX(), GROUND - 3, p.getZ() + 4);
                    m.setHealth(2);
                    Limbs.strike(p, data(p), m, w, false, Agile.NONE, 1);
                    if (Limbs.mask(m) != 0) hits++;
                }
                float real = hits / (float) n, want = Limbs.chance(w, 1, data(p).rank(w)) * 0.9f;
                s.append(String.format(java.util.Locale.ROOT, "%s %.4f of %.4f; ", w.id, real, want));
                ok &= Math.abs(real - want) < 0.012f && real > last;
                last = real;
            }
            int whole = 0;
            for (int i = 0; i < 1000; i++) { // хто ще міцно стоїть, той нічого не втрачає
                MobEntity m = EntityType.HUSK.create(p.getServerWorld());
                m.setHealth(12);
                Limbs.strike(p, data(p), m, ShadowWeapon.SCYTHE, true, Agile.JUMP, 1);
                whole += Limbs.mask(m);
            }
            ok &= whole == 0;
            LOG.info("SMOKE limb chances: {}", s);
            number = ok ? 1 : 0;
        }).check(p -> number == 1);
        step("limbs are safe by gamerule").ticks(3).server(p -> {
            p.getServerWorld().getGameRules().get(Limbs.rule).set(false, p.getServer());
            number = 0;
            for (int i = 0; i < 200; i++) {
                MobEntity m = EntityType.HUSK.create(p.getServerWorld());
                m.setHealth(2);
                Limbs.strike(p, data(p), m, ShadowWeapon.SCYTHE, true, Agile.NONE, 1);
                number += Limbs.mask(m);
            }
            p.getServerWorld().getGameRules().get(Limbs.rule).set(true, p.getServer());
        }).check(p -> number == 0);

        // Кожен, кого можна різати: по черзі все, що в нього є
        List<EntityType<? extends MobEntity>> all = List.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.SKELETON, EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE, EntityType.PILLAGER, EntityType.VINDICATOR, EntityType.ENDERMAN, EntityType.WITCH, EntityType.CREEPER, EntityType.SPIDER, EntityType.HOGLIN, EntityType.DROWNED, ModEntities.SHADE);
        ShadowWeapon[] with = {ShadowWeapon.SWORD, ShadowWeapon.SCYTHE, ShadowWeapon.GAUNTLETS};
        for (int k = 0; k < all.size(); k++) {
            EntityType<? extends MobEntity> type = all.get(k);
            ShadowWeapon w = with[k % 3];
            String id = EntityType.getId(type).getPath();
            step("limbs " + id + " stands").ticks(8).server(p -> {
                victim(p, type, type == EntityType.HOGLIN || type == EntityType.SPIDER ? 4 : 3.2, true);
                victim.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(90);
                victim.setHealth(90);
                p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 12);
                most = flew = 0;
            }).clientCheck(() -> mc.world.getEntityById(victim.getId()) != null);
            watch("limbs " + id + " arm", 7).film(2).at(1, () -> off(Limbs.RIGHT_ARM, w)).check(p -> Limbs.mask(victim) == (type == EntityType.WITCH ? 0 : 1)).clientCheck(() -> type == EntityType.WITCH || most > 0 && flew > 0).photo();
            watch("limbs " + id + " leg", 14).film(3).at(1, () -> off(Limbs.LEFT_LEG, w)).check(p -> (Limbs.mask(victim) & Limbs.LEFT_LEG) != 0).clientCheck(() -> Stumps.stumps > 0).photo();
            watch("limbs " + id + " legs", 14).film(3).at(1, () -> {
                off(Limbs.RIGHT_LEG, w);
                if (type == EntityType.SPIDER) for (int bit : new int[]{32, 64}) off(bit, w);
                if (type == EntityType.CREEPER) off(Limbs.LEFT_ARM, w);
            }).check(p -> {
                boolean low = !Limbs.upright(victim) || victim.getHeight() < type.getHeight() * 0.5f;
                LOG.info("SMOKE limbs {}: mask {}, height {} of {}, hand {}, speed {}", id, Limbs.mask(victim), victim.getHeight(), type.getHeight(), victim.getMainHandStack(), victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
                return low && (type == EntityType.WITCH || victim.getMainHandStack().isEmpty());
            }).clientCheck(() -> mc.world.getEntityById(victim.getId()) instanceof MobEntity m && Math.abs(m.getHeight() - victim.getHeight()) < 0.01f).photo();
            watch("limbs " + id + " head", 12).film(2).at(1, () -> off(Limbs.HEAD, w)).check(p -> !victim.isAlive()).photo();
        }

        // Без ніг повзе до гравця, але повільно
        step("limbs a crawler ready").ticks(12).server(p -> {
            victim(p, EntityType.HUSK, 8, false);
            victim.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(200);
            victim.setHealth(90);
            p.setHealth(p.getMaxHealth());
        });
        step("limbs a crawler").ticks(100).server(p -> {
            Limbs.sever(p, victim, Limbs.LEFT_LEG, ShadowWeapon.SWORD);
            Limbs.sever(p, victim, Limbs.RIGHT_LEG, ShadowWeapon.SWORD);
            victim.setTarget(p);
            before = p.age + 25;
        }).each(p -> {
            p.setHealth(p.getMaxHealth());
            victim.setTarget(p);
            if (p.age <= before) number = victim.squaredDistanceTo(p); // спершу його відкидає самим ударом
        }, () -> {
        }).film(6).check(p -> {
            double now = victim.squaredDistanceTo(p);
            LOG.info("SMOKE crawler: from {} to {}, speed {}", Math.sqrt(number), Math.sqrt(now), victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
            return Math.sqrt(now) < Math.sqrt(number) - 1 && victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) < 0.12;
        }).photo();

        // Пам'ятає після збереження
        step("limbs are remembered").ticks(8).server(p -> {
            NbtCompound n = new NbtCompound();
            victim.saveSelfNbt(n);
            victim.discard();
            Entity e = EntityType.loadEntityWithPassengers(n, p.getServerWorld(), x -> x);
            victim = (MobEntity) e;
            p.getServerWorld().spawnEntity(e);
        }).check(p -> {
            LOG.info("SMOKE remembered: mask {}, speed {}, height {}", Limbs.mask(victim), victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED), victim.getHeight());
            return Limbs.mask(victim) == Limbs.LEGS && victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) < 0.12 && victim.getHeight() < 1;
        }).clientCheck(() -> (Limbs.CLIENT.getOrDefault(victim.getId(), 0) & Limbs.LEGS) == Limbs.LEGS && Stumps.stumps > 0);

        // Справжній бій: коса проти натовпу
        for (int percent : new int[]{100, 1000}) {
        step("limbs in a real fight ready").ticks(26).server(p -> {
            arm(p, ShadowWeapon.SCYTHE, 45);
            p.teleport(p.getServerWorld(), LANE, GROUND, 0.5, 0, 10);
            victim.discard();
            before = Limbs.cuts;
            p.getServerWorld().getGameRules().get(Limbs.percent).set(percent, p.getServer());
            for (int i = 0; i < 10; i++) {
                MobEntity m = EntityType.HUSK.create(p.getServerWorld());
                m.refreshPositionAndAngles(LANE + (i % 5 - 2) * 1.1, GROUND, 7 + i / 5 * 1.5, 180, 0);
                m.setPersistent();
                p.getServerWorld().spawnEntity(m);
            }
        });
        step("limbs in a real fight").ticks(260).each(p -> p.setHealth(p.getMaxHealth()), () -> {
            MobEntity best = null;
            for (Entity e : mc.world.getEntities()) if (e instanceof MobEntity m && m.isAlive() && e instanceof net.minecraft.entity.mob.Monster && (best == null || m.distanceTo(mc.player) < best.distanceTo(mc.player))) best = m;
            if (best == null) return;
            var to = best.getPos().add(0, best.getHeight() * 0.5, 0).subtract(mc.player.getEyePos());
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setPitch(MathHelper.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())), -80, 80));
            if (to.length() < 3.6 && mc.player.getAttackCooldownProgress(0) >= 1) click(0);
        }).until(p -> p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(30), Entity::isAlive).isEmpty()).film(5).check(p -> {
            LOG.info("SMOKE real fight at {}%: {} limbs off ten husks", percent, Limbs.cuts - before);
            p.getServerWorld().getGameRules().get(Limbs.percent).set(100, p.getServer());
            return percent == 100 ? Limbs.cuts - before <= 5 : Limbs.cuts - before >= 3;
        }).photo();
        }
        step("limbs over").ticks(150).server(p -> {
            p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(60), e -> true).forEach(Entity::discard);
            home(p);
        }).clientCheck(() -> Stumps.pieces() == 0 && Stumps.stumps == 0);
    }

    // ---- Плівки ----

    private void film(String clip, ShadowWeapon w, int level, EntityType<? extends MobEntity> type, double gap, boolean still, int ticks, int[] bits, int[] when, float... cam) {
        scene(clip, w, level, LANE, 0.5, 0, cam);
        step("reel " + clip + " enters").ticks(3).server(p -> {
            p.getServerWorld().getEntitiesByClass(Entity.class, p.getBoundingBox().expand(40), e -> e instanceof net.minecraft.entity.ItemEntity || e instanceof net.minecraft.entity.ExperienceOrbEntity).forEach(Entity::discard);
            victim(p, type, gap, still);
            victim.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(300);
            victim.setHealth(90);
        }).client(() -> mc.player.setPitch(cam.length == 0 ? 10 : 0));
        Step s = step("reel " + clip).ticks(ticks).reel(clip, 3).each(p -> {
            p.setHealth(p.getMaxHealth());
            if (!still && victim.isAlive()) victim.setTarget(p);
        }, () -> {
        });
        for (int i = 0; i < bits.length; i++) {
            int bit = bits[i];
            s.at(when[i], () -> click(0)).at(when[i] + 1 + w.contact(), () -> { // разом із лезом
                remote(p -> {
                    if (bit == Limbs.HEAD) victim.setHealth(1);
                    Limbs.sever(p, victim, bit, w);
                });
            });
        }
        cut(clip);
    }

    void cuts() {
        step("cuts").ticks(20).server(p -> p.getServerWorld().setTimeOfDay(5000));
        film("lb-sword", ShadowWeapon.SWORD, 24, EntityType.ZOMBIE, 2.2, true, 62, new int[]{1, 2, 16}, new int[]{2, 17, 32}, 75, 9, 4.2f, 0.95f, 1.4f);
        film("lb-scythe", ShadowWeapon.SCYTHE, 45, EntityType.HUSK, 2.5, true, 62, new int[]{8, 16}, new int[]{2, 24}, 75, 9, 4.4f, 0.95f, 1.5f);
        film("lb-fists", ShadowWeapon.GAUNTLETS, 24, EntityType.PIGLIN_BRUTE, 1.9, true, 44, new int[]{1, 2}, new int[]{2, 16}, 75, 9, 4.2f, 0.95f, 1.2f);
        film("lb-skeleton", ShadowWeapon.DAGGER, 12, EntityType.WITHER_SKELETON, 1.9, true, 44, new int[]{2, 4}, new int[]{2, 15}, 75, 9, 4.2f, 0.95f, 1.2f);
        film("lb-spider", ShadowWeapon.SCYTHE, 24, EntityType.SPIDER, 2.8, true, 62, new int[]{2, 128, 1}, new int[]{2, 20, 38}, 60, 16, 4.6f, 0.7f, 1.8f);
        film("lb-crawl", ShadowWeapon.SWORD, 45, EntityType.HUSK, 4.6, false, 110, new int[]{4, 8}, new int[]{1, 14}, 60, 12, 4.4f, 0.6f, 3.4f);
        film("fp-limbs", ShadowWeapon.SCYTHE, 45, EntityType.ZOMBIE, 2.6, true, 70, new int[]{2, 4, 16}, new int[]{2, 22, 42});
        film("fp-limbs-sword", ShadowWeapon.SWORD, 12, EntityType.PILLAGER, 2.5, true, 56, new int[]{1, 2, 16}, new int[]{2, 16, 30});
    }
}
