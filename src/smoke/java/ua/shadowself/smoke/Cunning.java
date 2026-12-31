package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Boulder;
import ua.shadowself.Changeling;
import ua.shadowself.FalseLight;
import ua.shadowself.Grudge;
import ua.shadowself.Hollow;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftLord;
import ua.shadowself.RiftShade;
import ua.shadowself.Rifts;
import ua.shadowself.Rules;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Sightless;
import ua.shadowself.Skill;
import ua.shadowself.Swarm;
import ua.shadowself.Wits;
import ua.shadowself.client.Beads;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/** 4.1.0: вороги б'ють зв'язками, вчаться звичок і видихаються. */
public class Cunning extends Gloom {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    volatile LivingEntity foe;
    volatile float lost, last;
    volatile boolean gasped, flag;
    volatile int most, spins;
    private volatile int beads, strikes;
    private volatile boolean sweat;

    static void wits(ServerPlayerEntity p, int v) {
        Rules.set(p, Rules.Rule.WITS.ordinal(), v);
    }

    void reckon(ServerPlayerEntity p) {
        lost = 0;
        last = p.getHealth();
        gasped = flag = false;
        most = spins = 0;
        beads = strikes = 0;
        sweat = false;
        ShadowLogic.said = ShadowLogic.spoke = "";
    }

    /** Рахувати, скільки болю дійшло, і не дати загинути. */
    void bleed(ServerPlayerEntity p) {
        if (p.getHealth() < last) lost += last - p.getHealth();
        if (p.getHealth() < 60) p.setHealth(200);
        last = p.getHealth();
    }

    void sturdy(ServerPlayerEntity p) {
        p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(200);
        p.setHealth(200);
        reckon(p);
    }

    /** Що видно над ворогом. */
    void eyes() {
        if (foe == null) return;
        int n = Beads.left(foe.getId());
        beads = Math.max(beads, n);
        sweat |= Beads.spent(foe.getId());
    }

    /** Ворог робить зв'язку з n ударів: краплі видно, удари дістають, а потім він хапає повітря. */
    private Step row(String name, int n, int ticks, Consumer<ServerPlayerEntity> begin, BooleanSupplier spent) {
        return step(name).ticks(ticks).server(p -> {
            sturdy(p);
            begin.accept(p);
        }).each(p -> {
            bleed(p);
            gasped |= spent.getAsBoolean();
        }, this::eyes).until(p -> gasped && sweat).check(p -> {
            LOG.info("SMOKE row {}: hurt {}, beads {}, gasped {}, seen {}", name, lost, beads, gasped, sweat);
            return gasped && lost > 0 && foe.isAlive();
        }).clientCheck(() -> beads >= n - 1 && sweat).photo();
    }

    void cunning() {
        field("cunning", 30);
        rows();
        habits();
        suits();
        giant();
        lights();
        molts();
        moths();
        bearer();
        lords();
        step("the cunning ones are gone").ticks(10).server(p -> {
            clean(p, 80);
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            wits(p, 100);
        });
    }

    // ---- Тіні розлому ----

    private RiftShade shade(ServerPlayerEntity p, RiftShade.Kind k, double z) {
        RiftShade s = RiftShade.create(p.getServerWorld(), k, 30, new Vec3d(FX, GROUND, FZ + z));
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        s.setHealth(400);
        p.getServerWorld().spawnEntity(s);
        foe = s;
        return s;
    }

    private void rows() {
        for (RiftShade.Kind k : RiftShade.Kind.values()) for (int i = 0; i < RiftShade.rows(k); i++) {
            int at = i;
            scene(k + " in a row " + i, 30, 18000, p -> wits(p, 100));
            row(k + " strikes " + i, 2, 330, p -> shade(p, k, k == RiftShade.Kind.ARCHER ? 9 : 5).combo(at), () -> {
                if (k == RiftShade.Kind.GUARDIAN && at < 2 && foe.age % 6 == 0) LOG.info("SMOKE plot {}: {}", foe.age, ((RiftShade) foe).plot());
                return ((RiftShade) foe).gasps();
            });
        }
        for (int i = 0; i < 10; i++) {
            int at = i;
            scene("the rebel in a row " + i, 25, 18000, p -> {
            });
            row("the rebel strikes " + i, 2, 360, p -> {
                RebelShadow r = RebelShadow.rise(p, new Vec3d(FX, GROUND, FZ + 6), false);
                r.setHealth(r.getMaxHealth() * 0.3f);
                foe = r;
            }, () -> ((RebelShadow) foe).gasps()).at(12, () -> remote(p -> ((RebelShadow) foe).combo(at)));
        }
        scene("the rebel listens", 25, 18000, p -> wits(p, 200));
        step("she answers with my skill").ticks(500).server(p -> {
            sturdy(p);
            RebelShadow r = RebelShadow.rise(p, new Vec3d(FX, GROUND, FZ + 7), false);
            foe = r;
        }).each(p -> {
            bleed(p);
            if (foe.age > 70 && beatsOf(p) % 40 == 0) {
                data(p).lastSkill = Skill.DASH;
                data(p).lastSkillAt = p.getServerWorld().getTime();
            }
            flag |= ShadowLogic.said.equals("rebel_echo");
        }, this::eyes).until(p -> flag).check(p -> flag).photo();
    }

    // ---- Звички ----

    private void habits() {
        scene("always to the left", 30, 18000, p -> wits(p, 200));
        step("he sees a habit").ticks(900).server(p -> {
            sturdy(p);
            shade(p, RiftShade.Kind.BRUTE, 4);
            Wits.teach(p, 0, 0, 0);
        }).each(this::bleed, () -> { // щойно замах, відскакує ліворуч
            if (foe == null || mc.world.getEntityById(foe.getId()) == null) return;
            stareAt(foe);
            hold(((RiftShade) foe).windup() > 0 ? "a" : "");
        }).until(p -> Wits.habit(p)[0] > 0.55).check(p -> {
            LOG.info("SMOKE habit: {}", java.util.Arrays.toString(Wits.habit(p)));
            return Wits.habit(p)[0] > 0.4;
        });
        step("he tells me so").ticks(700).server(p -> {
            foe.discard();
            shade(p, RiftShade.Kind.STALKER, 6);
        }).client(this::hold).each(p -> {
            bleed(p);
            if (beatsOf(p) % 40 == 1 && !flag) Wits.teach(p, 1, 0, 0);
            flag |= ShadowLogic.spoke.equals("wits_left");
        }, () -> {
        }).until(p -> flag).check(p -> flag);
        scene("a snack in the fight", 30, 18000, p -> p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE, 60)));
        step("he does not let me eat").ticks(400).server(p -> {
            sturdy(p);
            Wits.teach(p, 0, 0, 0);
            shade(p, RiftShade.Kind.STALKER, 7);
        }).each(p -> {
            bleed(p);
            if (!p.isUsingItem()) p.setCurrentHand(net.minecraft.util.Hand.MAIN_HAND);
            flag |= ShadowLogic.spoke.equals("wits_eat");
        }, () -> {
        }).until(p -> flag && lost > 0).check(p -> flag && lost > 0);
    }

    private void stareAt(Entity e) {
        Entity own = mc.world.getEntityById(e.getId());
        if (own == null) return;
        Vec3d to = own.getPos().add(0, 1, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
    }

    // ---- Лати ----

    private Hollow suit(ServerPlayerEntity p, double z) {
        wits(p, 100);
        dark(p, 10, 6);
        for (int[] b : new int[][]{{-3, 2}, {3, 8}}) p.getServerWorld().setBlockState(new BlockPos((int) FX + b[0], GROUND, (int) FZ + b[1]), Blocks.TORCH.getDefaultState());
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 4000, 0, false, false, false));
        Hollow h = Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 180, 1, 30);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        h.setHealth(400);
        h.rouse(p);
        foe = h;
        return h;
    }

    private void suits() {
        for (int i = 0; i < 6; i++) {
            int at = i;
            scene("armor in a row " + i, 30, 18000, p -> suit(p, 3.2));
            row("armor strikes " + i, 2, 420, p -> ((Hollow) foe).combo(at), () -> ((Hollow) foe).gasps());
        }
        scene("its shadow is restless", 30, 18000, p -> suit(p, 7));
        step("the shadow slips away").ticks(170).server(p -> {
            sturdy(p);
            ((Hollow) foe).wish(Hollow.Trick.SHADE);
        }).each(p -> {
            bleed(p);
            most = (int) Math.max(most, 10 * ((Hollow) foe).feet().distanceTo(foe.getPos()));
        }, () -> flag |= mc.world.getEntityById(foe.getId()) instanceof Hollow h && h.away(1).length() > 2).until(p -> lost > 0).check(p -> {
            LOG.info("SMOKE loose shadow: went {}, hurt {}, the armor {}", most / 10f, lost, foe.getPos());
            return lost > 0 && most > 40 && ((Hollow) foe).loose();
        }).clientCheck(() -> flag).photo();
        step("it comes home").ticks(260).until(p -> !((Hollow) foe).loose()).check(p -> !((Hollow) foe).loose());
        step("caught on the run").ticks(120).server(p -> {
            go(p, FX, GROUND, FZ, 0, 20);
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 7, 180, 0);
            reckon(p);
            ((Hollow) foe).wish(Hollow.Trick.SHADE);
        }).each(p -> {
            Hollow h = (Hollow) foe;
            if (!flag && h.loose() && h.feet().distanceTo(h.getPos()) > 2.5) {
                flag = true;
                h.strike(p, 6, true, h.heartAt());
            }
            gasped |= h.gasps();
        }, this::eyes).until(p -> gasped && sweat).check(p -> gasped && ShadowLogic.said.equals("hollow_caught")).photo();
    }

    // ---- Сліпий ----

    private void giant() {
        for (int i = 0; i < 5; i++) {
            int at = i;
            scene("the blind one in a row " + i, 30, 18000, p -> cave(p, 3.4));
            row("the blind one strikes " + i, 2, 420, p -> ((Sightless) foe).combo(at, p.getPos()), () -> ((Sightless) foe).gasps());
        }
        scene("loud steps", 30, 18000, p -> cave(p, 8));
        step("the ceiling follows my steps").ticks(200).server(this::sturdy).client(() -> {
            mc.player.setYaw(90);
            hold("wr");
        }).each(p -> {
            bleed(p);
            if (beatsOf(p) >= 22 && spins == 0) {
                spins = 1;
                ((Sightless) foe).wish(Sightless.Trick.PELT, foe.getPos().add(0, 0, -2));
            }
            most = Math.max(most, p.getServerWorld().getEntitiesByClass(Boulder.class, p.getBoundingBox().expand(20), b -> true).size());
        }, () -> {
            if (Math.abs(mc.player.getX() - FX) > 5) mc.player.setYaw(mc.player.getX() > FX ? 90 : -90);
        }).until(p -> most > 1 && beatsOf(p) > 70).check(p -> {
            LOG.info("SMOKE pelt: {} boulders at once, hurt {}", most, lost);
            return most > 0;
        }).photo();
    }

    private void cave(ServerPlayerEntity p, double z) {
        dark(p, 11, 6);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
        Sightless.mute = true;
        Sightless s = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 180, 30);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(900);
        s.setHealth(900);
        s.wake();
        foe = s;
    }

    // ---- Вудильник ----

    private void lights() {
        scene("a light that hunts", 30, 18000, p -> {
            dark(p, 11, 6);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 9000, 0, false, false));
            foe = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 30);
        });
        step("it goes under the floor").ticks(420).server(p -> {
            sturdy(p);
            ((FalseLight) foe).hunt();
        }).each(p -> {
            bleed(p);
            flag |= ((FalseLight) foe).stage() == FalseLight.HUNT;
            gasped |= ((FalseLight) foe).gasps();
        }, this::eyes).until(p -> gasped && sweat).check(p -> {
            LOG.info("SMOKE under the floor: hunted {}, hurt {}, beads {}, now {}", flag, lost, beads, ((FalseLight) foe).stage());
            return flag && gasped && lost > 0;
        }).clientCheck(() -> beads >= 1).photo();
    }

    // ---- Підмінок ----

    private void molts() {
        for (int i = 0; i < 4; i++) {
            int at = i;
            scene("the changeling in a row " + i, 30, 6000, p -> foe = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 4), 180, 0, 30));
            step("he is caught " + i).ticks(40).server(p -> ((Changeling) foe).reveal());
            row("the changeling strikes " + i, 2, 260, p -> {
                foe.setHealth(foe.getMaxHealth());
                ((Changeling) foe).combo(at);
            }, () -> ((Changeling) foe).gasps());
        }
        step("he sheds his skin").ticks(60).server(p -> {
            reckon(p);
            foe.setHealth(foe.getMaxHealth() * 0.4f);
        }).until(p -> !((Changeling) foe).husks().isEmpty() && beatsOf(p) > 40).check(p -> {
            LOG.info("SMOKE molt: {} husks, stage {}, said {}", ((Changeling) foe).husks().size(), ((Changeling) foe).stage(), ShadowLogic.said);
            return ((Changeling) foe).husks().size() == 2 && ((Changeling) foe).stage() == Changeling.HIDES;
        }).photo();
        step("the wrong cow").ticks(60).server(p -> {
            sturdy(p);
            Changeling h = ((Changeling) foe).husks().get(0);
            h.damage(p.getDamageSources().playerAttack(p), 3);
            flag = h.isRemoved() && p.hasStatusEffect(StatusEffects.SLOWNESS);
        }).each(this::bleed, () -> {
        }).check(p -> {
            LOG.info("SMOKE husk popped {}, stage {}, husks left {}", flag, ((Changeling) foe).stage(), ((Changeling) foe).husks().stream().filter(h -> !h.isRemoved()).count());
            return flag && ((Changeling) foe).stage() == Changeling.FIGHTS && ((Changeling) foe).husks().stream().allMatch(Entity::isRemoved);
        }).photo();
    }

    // ---- Рій ----

    private void moths() {
        scene("moths again and again", 30, 18000, p -> foe = Swarm.create(p.getServerWorld(), new Vec3d(FX, GROUND + 3, FZ + 6), 30));
        row("moths rush thrice", 3, 300, p -> ((Swarm) foe).rush(3), () -> ((Swarm) foe).gasps());
        scene("a hand of moths", 30, 18000, p -> foe = Swarm.create(p.getServerWorld(), new Vec3d(FX, GROUND + 3, FZ + 6), 30));
        step("the hand hangs").ticks(200).server(p -> {
            sturdy(p);
            ((Swarm) foe).hand();
        }).client(() -> mc.player.setPitch(-40)).each(p -> {
            bleed(p);
            flag |= ((Swarm) foe).form() == Swarm.HAND;
            if (((Swarm) foe).form() == Swarm.HAND) spins++;
        }, () -> {
        }).until(p -> spins > 28).check(p -> flag && lost == 0).photo();
        step("the hand falls").ticks(60).until(p -> lost > 0).each(this::bleed, () -> {
        }).check(p -> {
            LOG.info("SMOKE hand: hurt {}, gasps {}", lost, ((Swarm) foe).gasps());
            return lost > 0;
        }).photo();
    }

    // ---- Кривий ----

    private void bearer() {
        scene("he comes back", 30, 18000, p -> {
            MobEntity m = EntityType.ZOMBIE.create(p.getServerWorld());
            m.refreshPositionAndAngles(FX, GROUND, FZ + 7, 180, 0);
            foe = Grudge.arrive(p, new Grudge.Foe("minecraft:zombie", 3, 2, 1, 0, false, "minecraft:overworld"), m);
        });
        step("he lunges").ticks(400).server(p -> {
            sturdy(p);
            foe.setHealth(foe.getMaxHealth());
        }).each(p -> {
            bleed(p);
            Vec3d to = foe.getPos().subtract(p.getPos());
            if (to.length() < 2.6 && beatsOf(p) % 30 == 0) go(p, FX, GROUND, foe.getZ() > FZ ? foe.getZ() - 6 : foe.getZ() + 6, 0, 0);
            spins += foe.getVelocity().horizontalLength() > 0.4 ? 1 : 0;
        }, this::eyes).until(p -> sweat && spins > 2 && lost > 0).check(p -> {
            LOG.info("SMOKE lunge: flew {} ticks, hurt {}, beads {}", spins, lost, beads);
            return spins > 2 && lost > 0;
        }).clientCheck(() -> sweat).photo();
    }

    // ---- Володар ----

    private RiftLord lord(ServerPlayerEntity p) {
        return data(p).lord;
    }

    private void lords() {
        scene("the lord in a row", 49, 18000, p -> {
        });
        step("he is called").ticks(75).server(Rifts::summon).check(p -> data(p).dueling() && lord(p) != null);
        step("he is wounded").ticks(130).server(p -> { // межі фаз він переступає не в зв'язці
            sturdy(p);
            lord(p).setHealth(lord(p).getMaxHealth() * 0.3f);
        }).each(this::bleed, () -> {
        });
        for (int i = 0; i < 8; i++) {
            int at = i;
            row("the lord strikes " + i, 2, 420, p -> {
                RiftLord l = lord(p);
                foe = l;
                l.setHealth(l.getMaxHealth() * 0.3f);
                p.teleport(p.getServerWorld(), FX, GROUND, FZ, 0, 0);
                l.refreshPositionAndAngles(FX, GROUND, FZ + 7.5, 180, 0);
                l.combo(at);
            }, () -> ((RiftLord) foe).gasps());
        }
        step("he catches his breath").ticks(100);
        step("duck, jump, duck").ticks(260).server(p -> {
            sturdy(p);
            RiftLord l = lord(p);
            p.teleport(p.getServerWorld(), FX, GROUND, FZ, 0, 0);
            l.refreshPositionAndAngles(FX, GROUND, FZ + 5, 180, 0);
            l.wish("THRICE");
        }).each(p -> {
            bleed(p);
            RiftLord l = lord(p);
            if (l != null) spins = Math.max(spins, l.beat);
            if (l != null && l.beat < 0 && spins < 1) lost = 0; // удар, що почався раніше, не рахується
            for (RiftShade s : p.getServerWorld().getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(40), e -> true)) s.discard(); // покликані тіні тут зайві
        }, () -> {
            int t = foe instanceof RiftLord l ? l.beat : -1;
            hold(t >= 0 && t < 12 || t > 24 ? "c" : t > 14 && t < 19 ? "j" : "");
        }).until(p -> spins > 30 && lord(p) != null && lord(p).beat < 0).check(p -> {
            LOG.info("SMOKE duck jump duck: hurt {}", lost);
            return lost < 5;
        }).photo();
        step("the lord goes").ticks(8).server(p -> clean(p, 90)).client(this::hold);
    }

    // ---- Плівки ----

    /** У плівці ніхто нікуди не відлітає: видно бій, а не порожнє поле. */
    private void rooted(ServerPlayerEntity p) {
        sturdy(p);
        p.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
    }

    private void clear(ServerPlayerEntity p) {
        bleed(p);
        p.removeStatusEffect(StatusEffects.BLINDNESS);
        p.removeStatusEffect(StatusEffects.DARKNESS);
    }

    void cunningFilms() {
        film("fw-suit", 250, new double[]{7.4, 3.6, 2.4, 0, 0.3, 4, 6.4, 3, 2.2, 0, 0.3, 3.4, 60}, 18000, p -> {
            glim(p, 9);
            Hollow h = Hollow.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 13), 180, 1, 40);
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 3, GROUND, (int) FZ + 10), Blocks.LANTERN.getDefaultState());
            h.rouse(p);
            foe = h;
            rooted(p);
        }, () -> mc.player.setPitch(24)).at(1, () -> remote(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 8.5, 180, 0);
            ((Hollow) foe).wish(Hollow.Trick.SHADE);
        })).at(104, () -> remote(p -> {
            Hollow h = (Hollow) foe;
            if (h.loose() && h.heartAt() != null) h.strike(p, 6, true, h.heartAt());
        }));
        film("fw-row", 220, new double[]{6, 2.3, -0.4, 0, 1.1, 1.8, 5.2, 1.9, 0, 0, 1.1, 1.8, 54}, DUSK, p -> {
            rooted(p);
            shade(p, RiftShade.Kind.BRUTE, 4.2);
        }, () -> {
        }).at(12, () -> remote(p -> ((RiftShade) foe).combo(0)));
        film("fw-hand", 200, new double[]{1.9, 0.7, -6.4, 0, 3.1, 0.6, 1.5, 0.6, -5.8, 0, 2.6, 0.6, 72}, DUSK, p -> {
            rooted(p);
            foe = Swarm.create(p.getServerWorld(), new Vec3d(FX, GROUND + 3, FZ + 6), 40);
        }, () -> {
            mc.player.setPitch(-46);
            remote(this::clear);
        }).at(10, () -> remote(p -> ((Swarm) foe).hand()));
        film("fw-under", 250, new double[]{7, 3.8, -1.6, 0, 0.4, 2.6, 6.2, 3.4, -1.2, 0, 0.4, 0.4, 62}, 18000, p -> {
            glim(p, 9);
            rooted(p);
            foe = FalseLight.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 30);
        }, () -> {
            int t = now();
            mc.player.setYaw(t < 110 ? 0 : 180);
            hold(t > 104 && t < 118 ? "s" : "");
        }).at(8, () -> remote(p -> ((FalseLight) foe).hunt()));
        film("fw-molt", 270, new double[]{-8.6, 5.4, -6.2, 0, 0.3, 0.6, -7.8, 4.8, -5.6, 0, 0.3, 0.4, 62}, 1700, p -> {
            rooted(p);
            foe = Changeling.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 4), 180, 0, 40);
            ((Changeling) foe).reveal();
        }, () -> {
            if (now() > 70) mc.player.setYaw((now() - 70) * 2.4f);
        }).at(56, () -> remote(p -> foe.setHealth(foe.getMaxHealth() * 0.4f))).at(190, () -> remote(p -> {
            if (!((Changeling) foe).husks().isEmpty()) ((Changeling) foe).husks().get(0).damage(p.getDamageSources().playerAttack(p), 3);
        }));
        film("fw-pelt", 150, new double[]{6.4, 3, 1, -1, 1, 3.4, 5.6, 2.6, 0.4, -1, 1, 2.6, 62}, 18000, p -> {
            glim(p, 9);
            rooted(p);
            Sightless.mute = true;
            Sightless s = Sightless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 180, 40);
            s.wake();
            foe = s;
        }, () -> {
            int t = now();
            mc.player.setYaw(t < 60 ? 90 : -90);
            hold(t > 14 && t < 34 || t > 60 && t < 100 ? "wr" : "");
        }).at(36, () -> remote(p -> ((Sightless) foe).wish(Sightless.Trick.PELT, foe.getPos().add(0, 0, -2))));
        film("fw-lord", 190, new double[]{9, 3, -3, 0, 1.6, 2.2, 8, 2.4, -2, 0, 1.4, 2, 64}, 18000, p -> {
            rooted(p);
            Rifts.summon(p);
        }, () -> {
            int t = now() > 82 && foe instanceof RiftLord l ? l.beat : -1;
            hold(t >= 0 && t < 12 || t > 24 ? "c" : t > 14 && t < 19 ? "j" : "");
        }).at(80, () -> remote(p -> {
            RiftLord l = lord(p);
            if (l == null) return;
            foe = l;
            l.refreshPositionAndAngles(FX, GROUND, FZ + 5, 180, 0);
            l.wish("THRICE");
        }));
    }
}
