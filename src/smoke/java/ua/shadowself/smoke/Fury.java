package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Feats;
import ua.shadowself.Net;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftLord;
import ua.shadowself.RiftShade;
import ua.shadowself.Rifts;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;
import ua.shadowself.Wrath;

import java.util.ArrayList;
import java.util.List;

/** Сили третього покоління й нові прийоми: ворогів, бунтівної тіні, Володаря та зграї. */
public class Fury extends Summit {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double PIT = -380.5;
    private final List<LivingEntity> prey = new ArrayList<>();
    private float low, was;
    private int count;

    private void sweep(ServerPlayerEntity p) {
        prey.clear();
        p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(80), e -> e != p).forEach(Entity::discard);
        ShadowData d = data(p);
        d.shadows.clear();
        d.lord = null;
        p.clearStatusEffects();
        p.setHealth(p.getMaxHealth());
    }

    private HuskEntity husk(ServerPlayerEntity p, double side, double ahead) {
        HuskEntity h = EntityType.HUSK.create(p.getServerWorld());
        h.refreshPositionAndAngles(p.getX() + side, GROUND, p.getZ() + ahead, 180, 0);
        h.setPersistent();
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(99);
        h.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0);
        h.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(0);
        h.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(0.8);
        h.setHealth(99);
        p.getServerWorld().spawnEntity(h);
        prey.add(h);
        return h;
    }

    private float lost(int i) {
        return 99 - prey.get(i).getHealth();
    }

    private static void rank(ServerPlayerEntity p, ShadowWeapon w, int rank) {
        ShadowData d = data(p);
        d.awakened = d.awakened & ~(3 << w.ordinal() * 2) | rank << w.ordinal() * 2;
    }

    /** Запамʼятовує найгіршу мить і не дає впасти. */
    private void nurse(ServerPlayerEntity p) {
        low = Math.min(low, p.getHealth());
        if (p.getHealth() < 14) p.setHealth(p.getMaxHealth());
    }

    private static void sturdy(ServerPlayerEntity p, int amplifier) {
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 4000, amplifier));
    }

    // ---- Сили ----

    void wrath() {
        for (ShadowWeapon w : new ShadowWeapon[]{ShadowWeapon.SWORD, ShadowWeapon.SCYTHE, ShadowWeapon.GAUNTLETS}) {
            ready("wrath " + w, w, 45, PIT, 0.5);
            step("fangs of " + w).ticks(26).server(p -> {
                sweep(p);
                rank(p, w, 0);
                husk(p, 0, 2.4);
                husk(p, 1.5, 6.4);
                husk(p, -1.5, 6.4);
            }).client(() -> view(Perspective.THIRD_PERSON_BACK)).at(2, () -> click(0)).check(p -> {
                LOG.info("SMOKE wrath {}: the first lost {}, neighbours {} and {}", w, lost(0), lost(1), lost(2));
                return lost(0) > 3 && lost(1) + lost(2) > 2 && !Wrath.burns(prey.get(0));
            }).photo();
        }
        ready("wrath fire", ShadowWeapon.SWORD, 45, PIT, 0.5);
        step("black fire").ticks(50).server(p -> {
            sweep(p);
            rank(p, ShadowWeapon.SWORD, 1);
            p.setHealth(10);
            p.getHungerManager().setFoodLevel(10);
            husk(p, 0, 2.4);
        }).at(2, () -> click(0)).each(p -> count = Wrath.burns(prey.get(0)) ? count + 1 : count, () -> {
        }).check(p -> {
            LOG.info("SMOKE wrath fire: burnt for {} ticks, took {}, healed to {}", count, lost(0), p.getHealth());
            return count > 25 && lost(0) > 12 && p.getHealth() > 10;
        }).photo();
        ready("wrath maw", ShadowWeapon.SWORD, 45, PIT, 0.5);
        step("maw bites").ticks(84).server(p -> {
            sweep(p);
            rank(p, ShadowWeapon.SWORD, 3);
            husk(p, 0, 2.4);
            husk(p, 2, 4.2);
            husk(p, -2, 4.2);
        }).at(2, () -> click(0)).at(18, () -> click(0)).at(34, () -> click(0)).at(50, () -> click(0)).check(p -> {
            LOG.info("SMOKE wrath maw: took {}, neighbours {} and {}, burning {} {}", lost(0), lost(1), lost(2), Wrath.burns(prey.get(1)), Wrath.burns(prey.get(2)));
            return lost(0) > 60 || !prey.get(0).isAlive();
        }).photo();
        ready("wrath of the bow", ShadowWeapon.BOW, 45, PIT, 0.5);
        step("arrow calls fangs").ticks(44).server(p -> {
            sweep(p);
            rank(p, ShadowWeapon.BOW, 2);
            husk(p, 0, 8);
            husk(p, 2.5, 9);
        }).at(2, () -> hold("u")).at(20, this::hold).check(p -> {
            LOG.info("SMOKE wrath bow: {} and {}", lost(0), lost(1));
            return lost(0) > 3 && lost(1) > 1;
        }).photo();
        step("wrath ends").ticks(5).server(p -> {
            sweep(p);
            data(p).awakened = 0;
        }).client(this::hold);
    }

    // ---- Прийоми ворогів ----

    private static double from(String trick) {
        return switch (trick) {
            case "CLAW", "FIST", "CLAP" -> 2.4;
            case "DART" -> 5;
            case "FLURRY", "SPIN", "REAP" -> 3;
            case "QUAKE", "VAULT" -> 4.5;
            case "GRAB" -> 2.4;
            case "GLIDE", "HURL", "TOSS", "FADE" -> 8;
            case "POUNCE", "FURROW" -> 7;
            case "CHARGE", "SHOT", "FAN", "GRASP", "LEAP" -> 9;
            default -> 11.5;
        };
    }

    void patterns() {
        for (RiftShade.Kind k : RiftShade.Kind.values()) for (String t : RiftShade.tricks(k)) {
            ready("trick " + t, ShadowWeapon.SWORD, 30, PIT, 0.5);
            step("shade does " + t).ticks(80).server(p -> {
                sweep(p);
                sturdy(p, 1);
                low = p.getHealth();
                RiftShade s = RiftShade.create(p.getServerWorld(), k, 30, new Vec3d(PIT, GROUND, 0.5 + from(t)));
                p.getServerWorld().spawnEntity(s);
                s.wish(t);
                prey.add(s);
                if (t.equals("TOSS")) p.getServerWorld().spawnEntity(RiftShade.create(p.getServerWorld(), RiftShade.Kind.STALKER, 30, new Vec3d(PIT + 1.6, GROUND, 9.4)));
            }).client(() -> view(Perspective.THIRD_PERSON_BACK)).each(this::nurse, () -> {
            }).check(p -> {
                LOG.info("SMOKE trick {}: lowest hearts {} of {}, {} blocks away", t, low, p.getMaxHealth(), prey.get(0).distanceTo(p));
                return low < p.getMaxHealth() && prey.get(0).isAlive();
            }).photo();
        }
        for (String t : RebelShadow.tricks()) {
            ready("rebel trick " + t, ShadowWeapon.SWORD, 25, PIT, 0.5);
            step("rebel does " + t).ticks(t.equals("CLONES") ? 74 : 100).server(p -> {
                sweep(p);
                sturdy(p, 1);
                low = p.getHealth();
                RebelShadow r = RebelShadow.rise(p, new Vec3d(PIT, GROUND, t.equals("SERIES") || t.equals("MIRROR") ? 3 : 7.5), false);
                r.setHealth(r.getMaxHealth() * 0.3f);
                r.wish(t); // найперший же прийом
                prey.add(r);
                count = 0;
            }).at(32, () -> remote(p -> low = p.getHealth())).at(50, () -> poke(t)).at(58, () -> poke(t)).at(66, () -> poke(t)).at(74, () -> poke(t)).each(this::nurse, () -> {
            }).check(p -> {
                int clones = p.getServerWorld().getEntitiesByClass(RebelShadow.class, p.getBoundingBox().expand(40), RebelShadow::isClone).size();
                LOG.info("SMOKE rebel {}: lowest hearts {}, clones {}, mirrored {}, hidden {}", t, low, clones, count, prey.get(0).isInvisible());
                return (t.equals("CLONES") ? clones >= 2 : t.equals("MIRROR") ? count == 1 && low < p.getMaxHealth() : t.equals("STEP") || low < p.getMaxHealth()) && prey.get(0).isAlive();
            }).photo();
        }
        ready("lord tricks", ShadowWeapon.SWORD, 49, PIT, 0.5);
        step("lord comes").ticks(75).server(p -> {
            sweep(p);
            Rifts.summon(p);
        }).check(p -> data(p).dueling());
        for (String t : RiftLord.tricks()) {
            if (t.equals("BACK") || t.equals("CALL") || t.equals("ABYSS") || t.equals("HOLES")) continue;
            step("lord does " + t).ticks(t.equals("PRISON") || t.equals("HANDS") ? 210 : 120).server(p -> {
                sturdy(p, 2);
                p.setHealth(p.getMaxHealth());
                p.teleport(p.getServerWorld(), PIT, GROUND, 0.5, 0, 0);
                RiftLord l = data(p).lord;
                l.setHealth(l.getMaxHealth() * 0.6f);
                l.refreshPositionAndAngles(PIT, GROUND, t.equals("SWEEP") || t.equals("ROUND") || t.equals("STAR") ? 6 : 8.5, 180, 0);
                l.wish(t);
                low = p.getHealth();
            }).at(t.equals("PRISON") || t.equals("HANDS") ? 104 : 62, () -> remote(p -> { // промені зірки можуть і розминутися з тим, хто стоїть: тоді ще раз зблизька
                if (low < p.getMaxHealth() || data(p).lord == null) return;
                p.teleport(p.getServerWorld(), data(p).lord.getX(), GROUND, data(p).lord.getZ() - 4, 0, 0);
                data(p).lord.wish(t);
            })).each(this::nurse, () -> {
            }).until(p -> low < p.getMaxHealth() && (t.equals("PRISON") || t.equals("HANDS"))).check(p -> {
                LOG.info("SMOKE lord {}: lowest hearts {}, {} blocks away", t, low, data(p).lord == null ? -1 : data(p).lord.distanceTo(p));
                return low < p.getMaxHealth() && data(p).dueling();
            }).photo();
        }
        step("lord goes").ticks(5).server(this::sweep);
        feats();
    }

    /** Вдарити по дзеркалу: удар має пропасти. */
    private void poke(String trick) {
        if (trick.equals("MIRROR")) remote(p -> {
            if (count > 0) return;
            was = prey.get(0).getHealth();
            prey.get(0).timeUntilRegen = 0;
            prey.get(0).damage(p.getDamageSources().playerAttack(p), 5);
            if (prey.get(0).getHealth() == was) count = 1;
        });
    }

    private void pack(ServerPlayerEntity p, int level, ShadowWeapon... arms) {
        sweep(p);
        ShadowData d = data(p);
        d.level = level;
        d.tamed = true;
        d.energy = d.maxEnergy();
        for (ShadowWeapon w : arms) {
            ShadowEntity s = ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos().add(0, 0, -1));
            s.age = ShadowEntity.RISE;
            s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(w, ShadowData.stage(level), 0));
        }
    }

    private void hunt() {
        remote(p -> {
            java.util.Arrays.fill(data(p).readyAt, 0);
            act(p, Net.SKILL + Skill.HUNT.ordinal());
            data(p).shadows.forEach(ShadowEntity::eager);
        });
    }

    private void feats() {
        for (ShadowWeapon w : ShadowWeapon.values()) {
            if (w == ShadowWeapon.CHAIN) continue;
            ready("feat of " + w, ShadowWeapon.SWORD, 30, PIT, 0.5);
            step("guard feat " + w).ticks(60).server(p -> {
                pack(p, 30, w);
                husk(p, 0, 6);
                count = Feats.solo;
            }).client(() -> view(Perspective.THIRD_PERSON_BACK)).at(3, this::hunt).check(p -> {
                LOG.info("SMOKE feat {}: {} shown, prey lost {}", w, Feats.solo - count, lost(0));
                return Feats.solo > count && lost(0) > 4;
            }).photo();
        }
        for (String g : new String[]{"SCISSORS", "TOSS", "CAROUSEL"}) {
            ready("group feat " + g, ShadowWeapon.SWORD, 30, PIT, 0.5);
            step("pack does " + g).ticks(90).server(p -> {
                pack(p, 30, ShadowWeapon.SWORD, ShadowWeapon.DAGGER, ShadowWeapon.SCYTHE, ShadowWeapon.SPEAR, ShadowWeapon.SWORD);
                data(p).pack.wish(g);
                husk(p, 0, 5);
                count = Feats.together;
            }).at(3, this::hunt).check(p -> {
                LOG.info("SMOKE group {}: {} shown, prey lost {}", g, Feats.together - count, lost(0));
                return Feats.together > count && (lost(0) > 10 || !prey.get(0).isAlive());
            }).photo();
        }
        step("feats end").ticks(5).server(p -> {
            sweep(p);
            home(p);
        });
    }

    // ---- Плівки ----

    private void slash(String clip, ShadowWeapon w, int rank, float... cam) {
        scene(clip, w, 45, PIT, 0.5, 0, cam);
        step("reel " + clip).ticks(78).reel(clip, 2).server(p -> {
            sweep(p);
            rank(p, w, rank);
            husk(p, 0, 2.7);
            husk(p, 1.9, 4.8);
            husk(p, -2, 4.6);
            husk(p, 0.3, 6.6);
        }).at(2, () -> click(0)).at(18, () -> click(0)).at(34, () -> click(0)).at(50, () -> click(0));
        cut(clip);
    }

    private void show(String clip, RiftShade.Kind k, float... cam) {
        List<String> all = RiftShade.tricks(k);
        for (int part = 0; part < all.size(); part += 2) {
            String a = all.get(part), b = all.get(Math.min(all.size() - 1, part + 1)), name = clip + "-" + (part / 2 + 1);
            scene(name, ShadowWeapon.SWORD, 30, PIT, 0.5, 0, cam);
            step("reel " + name).ticks(120).reel(name, 2).server(p -> {
                sweep(p);
                sturdy(p, 4);
                RiftShade s = RiftShade.create(p.getServerWorld(), k, 30, new Vec3d(PIT, GROUND, 0.5 + from(a)));
                p.getServerWorld().spawnEntity(s);
                s.wish(a);
                prey.add(s);
                if (a.equals("TOSS")) p.getServerWorld().spawnEntity(RiftShade.create(p.getServerWorld(), RiftShade.Kind.STALKER, 30, new Vec3d(PIT + 1.6, GROUND, 9.4)));
            }).at(62, () -> remote(p -> {
                RiftShade s = (RiftShade) prey.get(0);
                p.teleport(p.getServerWorld(), PIT, GROUND, 0.5, 0, 0);
                s.refreshPositionAndAngles(PIT, GROUND, 0.5 + from(b), 180, 0);
                s.wish(b);
                if (b.equals("TOSS")) p.getServerWorld().spawnEntity(RiftShade.create(p.getServerWorld(), RiftShade.Kind.STALKER, 30, new Vec3d(PIT + 1.6, GROUND, 9.4)));
            }));
            cut(name);
        }
    }

    private void rebel(String clip, float health, String... tricks) {
        scene(clip, ShadowWeapon.SWORD, 25, PIT, 0.5, 0, 60, 12, 8.5f, 1.4f);
        step("reel " + clip + " rises").ticks(26).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            sweep(p);
            sturdy(p, 4);
            RebelShadow r = RebelShadow.rise(p, new Vec3d(PIT, GROUND, 6), false);
            r.setHealth(r.getMaxHealth() * health);
            prey.add(r);
        });
        var film = step("reel " + clip).ticks(20 + 58 * tricks.length).reel(clip, 2).server(p -> p.getServer().getTickManager().setTickRate(4));
        for (int i = 0; i < tricks.length; i++) {
            String t = tricks[i];
            film.at(4 + 58 * i, () -> remote(p -> ((RebelShadow) prey.get(0)).wish(t)));
            if (t.equals("MIRROR")) film.at(30 + 58 * i, () -> remote(p -> prey.get(0).damage(p.getDamageSources().playerAttack(p), 6)));
        }
        cut(clip);
    }

    private void duke(String clip, int gap, String... tricks) {
        scene(clip, ShadowWeapon.SWORD, 45, PIT, 0.5, 0, 58, 14, 15, 2.4f);
        step("reel " + clip + " wakes").ticks(116).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            sweep(p);
            sturdy(p, 4);
            Rifts.summon(p);
            data(p).lord.setHealth(600);
        });
        var film = step("reel " + clip).ticks(gap * tricks.length).reel(clip, 2).server(p -> p.getServer().getTickManager().setTickRate(4));
        for (int i = 0; i < tricks.length; i++) {
            String t = tricks[i];
            film.at(2 + gap * i, () -> remote(p -> {
                if (data(p).lord != null) data(p).lord.wish(t);
            }));
        }
        cut(clip);
    }

    void wrathFilms() {
        slash("wr-fangs", ShadowWeapon.SWORD, 0, 34, 14, 6.4f, 1);
        slash("wr-fire", ShadowWeapon.SCYTHE, 1, 40, 14, 6.8f, 1);
        slash("wr-maw", ShadowWeapon.SWORD, 3, 58, 12, 6.8f, 1.1f);
        slash("wr-first", ShadowWeapon.SCYTHE, 3);
        slash("wr-first-sword", ShadowWeapon.SWORD, 3);
        slash("wr-first-fists", ShadowWeapon.GAUNTLETS, 3);
        step("wrath films end").ticks(5).server(this::sweep);
    }

    void patternFilms() {
        show("ft-stalker", RiftShade.Kind.STALKER, 62, 12, 7, 1.1f);
        show("ft-brute", RiftShade.Kind.BRUTE, 62, 13, 9, 1.3f);
        show("ft-archer", RiftShade.Kind.ARCHER, 62, 13, 10.5f, 1.3f);
        show("ft-guardian", RiftShade.Kind.GUARDIAN, 62, 14, 9.5f, 1.6f);
        rebel("ft-rebel-1", 0.6f, "SERIES", "WAVES", "DIVE");
        rebel("ft-rebel-2", 0.3f, "MIRROR", "HARVEST", "RAIN");
        duke("ft-lord-1", 74, "STOMP", "STAR", "ROCKS");
        duke("ft-lord-2", 90, "HANDS", "PRISON");
        String[] groups = {"SCISSORS", "TOSS", "CAROUSEL"};
        for (String g : groups) {
            String clip = "ft-pack-" + g.toLowerCase();
            scene(clip, ShadowWeapon.SWORD, 30, PIT, 0.5, 0, 38, 18, 6.8f, 1.1f);
            step("reel " + clip).ticks(76).reel(clip, 2).server(p -> {
                pack(p, 30, ShadowWeapon.SWORD, ShadowWeapon.DAGGER, ShadowWeapon.SCYTHE, ShadowWeapon.SPEAR, ShadowWeapon.SWORD, ShadowWeapon.GAUNTLETS);
                data(p).pack.wish(g);
                husk(p, 0, 4.4);
            }).at(2, this::hunt);
            cut(clip);
        }
        scene("ft-pack-solo", ShadowWeapon.SWORD, 42, PIT, 0.5, 0, 38, 16, 7.4f, 1.1f);
        step("reel ft-pack-solo").ticks(110).reel("ft-pack-solo", 2).server(p -> {
            pack(p, 42, ShadowWeapon.GAUNTLETS, ShadowWeapon.SWORD, ShadowWeapon.DAGGER, ShadowWeapon.JAVELIN, ShadowWeapon.SPEAR, ShadowWeapon.SCYTHE);
            husk(p, 0, 6);
        }).at(2, this::hunt).at(40, () -> remote(p -> data(p).shadows.forEach(ShadowEntity::eager))).at(75, () -> remote(p -> data(p).shadows.forEach(ShadowEntity::eager)));
        cut("ft-pack-solo");
        step("pattern films end").ticks(5).server(p -> {
            sweep(p);
            home(p);
        });
    }
}
