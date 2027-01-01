package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Balloon;
import ua.shadowself.Gloam;
import ua.shadowself.Islet;
import ua.shadowself.Nameless;
import ua.shadowself.Omen;
import ua.shadowself.Path;
import ua.shadowself.ShadowLogic;
import ua.shadowself.StiltLeg;
import ua.shadowself.StiltRide;
import ua.shadowself.Stilter;
import ua.shadowself.Vane;
import ua.shadowself.client.Erase;
import ua.shadowself.client.Murk;
import ua.shadowself.client.Needle;
import ua.shadowself.client.Travelers;

/** 4.6.0: ніч без імен, порожня куля, Ходульник, відро темряви й компас на кривдника. */
public class Wayfarer extends Skyward {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile Balloon ball;
    private volatile BlockPos isle;
    private volatile double high, came;
    private volatile int was;
    private volatile MobEntity other;

    private Nameless nobody() {
        return (Nameless) foe;
    }

    private Stilter tall() {
        return (Stilter) foe;
    }

    void wayfarers() {
        field("wayfarers", 30);
        names();
        gloam();
        vane();
        stilter();
        stilts();
        balloon();
    }

    // ---- Ніч без імен ----

    private void asks(ServerPlayerEntity p, double z) {
        sturdy(p);
        glim(p, 8);
        p.removeCommandTag("shadowself_asked");
        for (Nameless n : p.getServerWorld().getEntitiesByClass(Nameless.class, p.getBoundingBox().expand(60), e -> true)) n.discard();
        foe = Nameless.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), p);
        p.addCommandTag("shadowself_asked");
    }

    private void tells(String words) {
        mc.player.networkHandler.sendChatMessage(words);
    }

    private void names() {
        scene("a named night", 30, 18000, p -> {
            sturdy(p);
            glim(p, 8);
            MobEntity cow = mob(p, EntityType.COW, FX - 1.4, FZ + 4);
            cow.setCustomName(Text.literal("Рябуха"));
            cow.setCustomNameVisible(true);
            p.getServerWorld().setBlockState(new BlockPos((int) FX + 1, GROUND, (int) FZ + 3), Blocks.OAK_SIGN.getDefaultState().with(net.minecraft.block.SignBlock.ROTATION, 8));
            if (p.getServerWorld().getBlockEntity(new BlockPos((int) FX + 1, GROUND, (int) FZ + 3)) instanceof SignBlockEntity s) s.changeText(t -> t.withMessage(1, Text.literal("Моя хата")), true);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            p.addCommandTag("shadowself_asked");
        }).clientCheck(() -> !Erase.on()).photo();
        step("the labels fall off").ticks(50).server(p -> Omen.NAMES.begin(p.getServer())).check(p -> Omen.NAMES.on(p.getServerWorld())).clientCheck(() -> {
            LOG.info("SMOKE erased: {} letters {}", Erase.hidden, Erase.flying);
            return Erase.on() && Erase.hidden > 40 && Erase.flying > 20;
        }).photo();
        scene("who is there", 30, 18000, p -> asks(p, 9));
        step("it asks").ticks(160).each(this::bleed, () -> eye(foe, 1.6)).until(p -> nobody().state() == Nameless.ASKS).check(p -> {
            LOG.info("SMOKE nameless: {} said {}", nobody().plot(), ShadowLogic.said);
            return nobody().state() == Nameless.ASKS && ShadowLogic.said.equals("nameless_hint") && lost == 0;
        });
        step("it waits for an answer").ticks(24).each(this::bleed, () -> eye(foe, 1.6)).photo();
        step("nobody to hit").ticks(6).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 900)).check(p -> foe.isAlive() && foe.getHealth() == foe.getMaxHealth());
        step("call me a pig").ticks(40).client(() -> tells("Мене звати Свиня!")).until(p -> foe.isRemoved()).check(p -> {
            boolean pig = !p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(10), e -> e.getType() == EntityType.PIG && e.hasCustomName()).isEmpty();
            LOG.info("SMOKE lie: pig {} path {} at {}", pig, Path.NAMES_LIE.in(data(p)), foe.isRemoved());
            return pig && Path.NAMES_LIE.in(data(p));
        }).photo();
        scene("a made up name", 30, 18000, p -> asks(p, 4));
        step("it asks again").ticks(100).each(this::bleed, () -> eye(foe, 1.6)).until(p -> nobody().state() == Nameless.ASKS).check(p -> nobody().state() == Nameless.ASKS);
        step("call me Barabolya").ticks(40).client(() -> tells("Бараболя")).each(null, () -> eye(foe, 1.6)).check(p -> nobody().state() == Nameless.GLAD && nobody().name().equals("Бараболя")).photo();
        scene("say nothing", 30, 18000, p -> asks(p, 4));
        step("three times").ticks(220).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) % 50 == 49 && nobody().state() == Nameless.ASKS) nobody().hurry();
        }, () -> eye(foe, 1.6)).until(p -> foe.isRemoved()).check(p -> foe.isRemoved() && Path.NAMES.in(data(p)) && ShadowLogic.said.equals("nameless_leave"));
        scene("the truth", 30, 18000, p -> {
            asks(p, 4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
            p.equipStack(net.minecraft.entity.EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
        });
        step("it asks me").ticks(100).each(this::bleed, () -> eye(foe, 1.6)).until(p -> nobody().state() == Nameless.ASKS).check(p -> nobody().state() == Nameless.ASKS);
        step("now it is me").ticks(50).client(() -> tells("Я " + mc.player.getGameProfile().getName())).each(p -> {
            bleed(p);
            if (nobody().state() == Nameless.YOU) nobody().still(400);
        }, () -> eye(foe, 1.6)).check(p -> {
            LOG.info("SMOKE took: {} robbed {}", nobody().plot(), Nameless.robbed(p));
            return nobody().state() == Nameless.YOU && Nameless.robbed(p) && foe.getMainHandStack().isOf(Items.DIAMOND_AXE);
        }).clientCheck(() -> Travelers.copies > 0).photo();
        String[] tricks = {"lunge", "spin", "echo", "call"};
        double[] far = {5, 2.6, 5, 5};
        for (int i = 0; i < 4; i++) {
            int k = i;
            step("me, " + tricks[k]).ticks(20).server(p -> {
                go(p, FX, GROUND, FZ, 0, 0);
                foe.refreshPositionAndAngles(FX, GROUND, FZ + far[k], 180, 0);
                nobody().still(k == 2 ? 900 : 200);
                lost = 0;
            }).each(this::bleed, () -> eye(foe, 1.5));
            step("it does " + tricks[k]).ticks(70).server(p -> {
                lost = 0;
                nobody().wish(k);
            }).each(this::bleed, () -> eye(foe, 1.5)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE nameless {}: hurt {} {}", tricks[k], lost, nobody().plot());
                return lost > 0;
            }).photo();
        }
        step("give it back").ticks(40).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> {
            LOG.info("SMOKE back: path {} said {}", Path.NAMES_BACK.in(data(p)), ShadowLogic.said);
            return Path.NAMES_BACK.in(data(p)) && (holds(p, Nameless.THREAD) || !p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(9), e -> e.getStack().isOf(Nameless.THREAD)).isEmpty());
        });
        scene("a name on a thread", 30, 18000, p -> {
            sturdy(p);
            glim(p, 8);
            foe = mob(p, EntityType.ZOMBIE, FX, FZ + 2.4);
            other = mob(p, EntityType.SKELETON, FX + 2, FZ + 6);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Nameless.THREAD));
        });
        step("tied").ticks(20).at(4, () -> eye(foe, 1.2)).at(8, () -> click(1)).check(p -> {
            LOG.info("SMOKE tied: {} said {}", Nameless.tied(foe), ShadowLogic.said);
            return Nameless.tied(foe) && ShadowLogic.said.equals("thread_tied");
        }).photo();
        step("it fights for me").ticks(200).server(p -> {
            ((MobEntity) foe).setAiDisabled(false);
            other.setHealth(other.getMaxHealth());
        }).each(this::bleed, () -> eye(foe, 1.2)).until(p -> other.getHealth() < other.getMaxHealth()).check(p -> other.getHealth() < other.getMaxHealth());
        step("names are back").ticks(10).server(p -> Omen.NAMES.stop(p.getServer())).check(p -> !Omen.NAMES.on(p.getServerWorld())).clientCheck(() -> !Erase.on());
    }

    // ---- Відро темряви ----

    private static int spread(ServerPlayerEntity p) {
        int n = 0;
        for (BlockPos b : BlockPos.iterate((int) FX - 7, GROUND - 1, (int) FZ - 7, (int) FX + 7, GROUND + 1, (int) FZ + 9)) if (Gloam.is(p.getServerWorld().getFluidState(b))) n++;
        return n;
    }

    private void gloam() {
        scene("a full bucket", 30, 18000, p -> {
            sturdy(p);
            glim(p, 8);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Gloam.BUCKET));
            go(p, FX, GROUND, FZ, 0, 55);
        });
        step("it flows").ticks(90).at(3, () -> click(1)).check(p -> {
            LOG.info("SMOKE gloam: {} cells, hides {}", spread(p), Gloam.hides(p));
            return spread(p) > 20 && holds(p, Items.BUCKET) && Gloam.hides(p) && p.isInvisible();
        }).clientCheck(() -> Murk.body() > 0.8f).photo();
        step("from above").ticks(8).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.player.setPitch(50);
        }).check(p -> true).photo();
        step("nobody sees me").ticks(60).client(() -> view(Perspective.FIRST_PERSON)).server(p -> {
            foe = mob(p, EntityType.HUSK, FX, FZ + 7);
            ((MobEntity) foe).setAiDisabled(false);
            ((MobEntity) foe).setTarget(p);
        }).each(this::bleed, () -> mc.player.setPitch(20)).check(p -> {
            LOG.info("SMOKE hidden: target {} lost {} path {}", ((MobEntity) foe).getTarget(), lost, Path.GLOAM.in(data(p)));
            return ((MobEntity) foe).getTarget() == null && Path.GLOAM.in(data(p));
        }).photo();
        step("a blow from the dark").ticks(10).server(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 2, 180, 0);
            foe.setHealth(400);
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), 10);
        }).check(p -> {
            LOG.info("SMOKE ambush: {}", 400 - foe.getHealth());
            return 400 - foe.getHealth() > 17;
        });
        step("my face under it").ticks(20).server(p -> {
            for (BlockPos b : BlockPos.iterate((int) FX - 2, GROUND, (int) FZ - 2, (int) FX + 2, GROUND + 2, (int) FZ + 2)) p.getServerWorld().setBlockState(b, Gloam.STILL.getDefaultState().getBlockState());
        }).client(() -> mc.player.setPitch(0)).check(p -> true).photo();
        step("scooped back").ticks(20).server(p -> {
            for (BlockPos b : BlockPos.iterate((int) FX - 8, GROUND - 1, (int) FZ - 8, (int) FX + 8, GROUND + 3, (int) FZ + 9)) if (Gloam.is(p.getServerWorld().getFluidState(b))) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState());
            p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND, (int) FZ + 2), Gloam.STILL.getDefaultState().getBlockState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BUCKET));
        }).at(8, () -> {
            look(new Vec3d(FX, GROUND + 0.6, FZ + 2));
            click(1);
        }).check(p -> {
            LOG.info("SMOKE scooped: {} left {}", holds(p, Gloam.BUCKET), spread(p));
            return holds(p, Gloam.BUCKET);
        });
    }

    // ---- Компас ----

    private void vane() {
        scene("a compass and a grudge", 30, 6000, p -> {
            sturdy(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Vane.ITEM));
            foe = husk(p, FX - 4, FZ + 3);
            foe.setCustomName(Text.literal("Степан"));
        });
        step("he hit me").ticks(50).server(p -> p.damage(p.getDamageSources().mobAttack(foe), 3)).client(() -> mc.player.setPitch(8)).check(p -> {
            LOG.info("SMOKE vane: after {} path {}", Vane.after(p), Path.VANE.in(data(p)));
            return Vane.after(p).equals("Степан") && Path.VANE.in(data(p));
        }).clientCheck(() -> {
            float off = Math.abs(MathHelper.floorMod(Needle.want(mc) - Needle.angle() + 0.5f, 1) - 0.5f);
            LOG.info("SMOKE needle: {} at {} off {}", Needle.name(), Needle.angle(), off);
            return Needle.name().equals("Степан") && off < 0.03f;
        }).photo();
        step("he ran away").ticks(50).server(p -> foe.requestTeleport(FX + 20, GROUND, FZ - 14)).check(p -> true).clientCheck(() -> {
            float want = MathHelper.floorMod((float) (Math.toDegrees(Math.atan2(-(FX + 20 - mc.player.getX()), FZ - 14 - mc.player.getZ())) - mc.player.getYaw()) / 360f, 1), off = Math.abs(MathHelper.floorMod(want - Needle.angle() + 0.5f, 1) - 0.5f);
            LOG.info("SMOKE needle far: {} want {}", Needle.angle(), want);
            return off < 0.04f;
        }).photo();
        step("how far is he").ticks(10).at(2, () -> click(1)).check(p -> ShadowLogic.said.equals("vane_far") && foe.isGlowing());
        step("we are even").ticks(20).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).check(p -> Path.VANE_PAID.in(data(p)) && Vane.after(p).isEmpty() && ShadowLogic.said.equals("vane_paid")).clientCheck(() -> Needle.name().isEmpty());
    }

    // ---- Ходульник ----

    private void stands(ServerPlayerEntity p, double z) {
        sturdy(p);
        glim(p, 8);
        foe = Stilter.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30);
        tall().still(4000);
    }

    /** Світло високо вгорі: інакше того, хто вищий за дерева, вночі не розгледіти. */
    private void lofty(ServerPlayerEntity p) {
        for (int y = 5; y <= 13; y += 4) for (int x = -12; x <= 12; x += 4) for (int z = -8; z <= 16; z += 4) {
            BlockPos b = new BlockPos((int) FX + x, GROUND + y, (int) FZ + z);
            if (p.getServerWorld().getBlockState(b).isAir()) p.getServerWorld().setBlockState(b, Blocks.LIGHT.getDefaultState().with(net.minecraft.block.LightBlock.LEVEL_15, 11), 2);
        }
    }

    private int turn;

    private void chop(ServerPlayerEntity p) {
        StiltLeg l = tall().leg(0);
        if (l == null) return;
        l.timeUntilRegen = 0;
        p.swingHand(Hand.MAIN_HAND, true);
        l.damage(p.getDamageSources().playerAttack(p), 16);
    }

    private void stilter() {
        scene("somebody taller than trees", 30, 18000, p -> stands(p, 11));
        step("a lantern up there").ticks(40).each(this::bleed, () -> eye(foe, 0.4)).check(p -> {
            LOG.info("SMOKE stilter: {} up {} said {}", tall().plot(), foe.getY() - GROUND, ShadowLogic.said);
            return foe.getY() > GROUND + 7.5 && tall().leg(0) != null && tall().leg(1) != null && tall().leg(0).getY() < GROUND + 3;
        }).photo();
        String[] names = {"stomp", "sweep", "junk", "trample"};
        double[] far = {5, 4, 7, 9};
        for (int i = 0; i < 4; i++) {
            int k = i;
            scene("stilter " + names[k], 30, 18000, p -> stands(p, far[k]));
            step("settles before " + names[k]).ticks(24).each(this::bleed, () -> eye(foe, k == 1 ? -3 : 0));
            step("it does " + names[k]).ticks(k == 3 ? 70 : 150).server(p -> {
                lost = 0;
                tall().wish(k);
            }).each(this::bleed, () -> eye(foe, k == 1 ? -4 : 0)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE stilter {}: hurt {} {}", names[k], lost, tall().plot());
                return lost > 0;
            }).photo();
        }
        scene("it takes what lies there", 30, 18000, p -> {
            stands(p, 6);
            ItemEntity e = new ItemEntity(p.getServerWorld(), FX, GROUND + 0.1, FZ + 6, new ItemStack(Items.BREAD), 0, 0, 0);
            e.setPickupDelay(4000);
            p.getServerWorld().spawnEntity(e);
        });
        step("stolen").ticks(90).each(this::bleed, () -> eye(foe, -3)).until(p -> ShadowLogic.said.equals("stilter_steals")).check(p -> ShadowLogic.said.equals("stilter_steals"));
        step("chop chop").ticks(100).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) % 12 == 3 && tall().state() == Stilter.ALOFT) chop(p);
        }, () -> eye(tall().leg(0) == null ? foe : tall().leg(0), 1.4)).until(p -> tall().state() == Stilter.FALLS).check(p -> {
            LOG.info("SMOKE chopped: {} said {}", tall().plot(), ShadowLogic.said);
            return tall().state() == Stilter.FALLS && ShadowLogic.said.equals("stilter_falls");
        }).photo();
        step("timber").ticks(40).each(this::bleed, () -> eye(foe, 0.6)).until(p -> tall().state() == Stilter.LIES).check(p -> {
            LOG.info("SMOKE timber: {} at {}", tall().plot(), foe.getY() - GROUND);
            return tall().state() == Stilter.LIES && Math.abs(foe.getY() - GROUND) < 0.4;
        });
        step("down here").ticks(20).each(this::bleed, () -> eye(foe, 0.6)).check(p -> ShadowLogic.said.equals("stilter_lies")).photo();
        step("up again, but lower").ticks(150).each(this::bleed, () -> eye(foe, 0.6)).until(p -> tall().state() == Stilter.ALOFT).check(p -> {
            LOG.info("SMOKE again: {} at {}", tall().plot(), foe.getY() - GROUND);
            return tall().state() == Stilter.ALOFT && foe.getY() - GROUND < 7 && foe.getY() - GROUND > 5;
        }).photo();
        step("twice more").ticks(700).server(p -> began = -1).each(p -> {
            bleed(p);
            tall().still(400);
            if (beatsOf(p) % 10 == 3 && tall().state() == Stilter.ALOFT) chop(p);
        }, () -> eye(foe, 0.8)).until(p -> tall().state() == Stilter.FOOT).check(p -> {
            LOG.info("SMOKE foot: {} at {}", tall().plot(), foe.getY() - GROUND);
            return tall().state() == Stilter.FOOT;
        });
        step("on foot").ticks(30).server(p -> tall().still(200)).each(this::bleed, () -> eye(foe, 1)).check(p -> true).photo();
        for (int i = 4; i < 6; i++) {
            int k = i;
            step("with the sack " + k).ticks(90).server(p -> {
                go(p, FX, GROUND, FZ, 0, 0);
                foe.refreshPositionAndAngles(FX, GROUND, FZ + (k == 4 ? 2.4 : 6), 180, 0);
                lost = 0;
                tall().wish(k);
            }).each(this::bleed, () -> eye(foe, 1)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE stilter foot {}: hurt {} {}", k, lost, tall().plot());
                return lost > 0;
            }).photo();
        }
        step("the sack is open").ticks(40).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> {
            var all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(14), e -> true);
            boolean bread = holds(p, Items.BREAD) || p.getInventory().count(Items.BREAD) > 0 || all.stream().anyMatch(e -> e.getStack().isOf(Items.BREAD)), stilts = p.getInventory().count(Stilter.STILTS) > 0 || all.stream().anyMatch(e -> e.getStack().isOf(Stilter.STILTS));
            LOG.info("SMOKE loot: bread {} stilts {} items {} path {}", bread, stilts, all.size(), Path.STILTER.in(data(p)));
            return bread && stilts && Path.STILTER.in(data(p));
        });
    }

    private void stilts() {
        scene("my own stilts", 30, 6000, p -> {
            sturdy(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Stilter.STILTS));
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 2; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + y, (int) FZ + 7), Blocks.OAK_PLANKS.getDefaultState());
        });
        step("up").ticks(20).at(3, () -> click(1)).check(p -> {
            LOG.info("SMOKE stilts: {} at {}", p.getVehicle(), p.getY() - GROUND);
            return p.getVehicle() instanceof StiltRide && p.getY() > GROUND + 2.4;
        });
        step("look at me").ticks(10).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> true).photo();
        step("over the wall").ticks(70).server(p -> came = p.getZ()).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            hold("w");
        }).each(p -> high = Math.max(high, p.getY()), () -> mc.player.setYaw(0)).check(p -> {
            LOG.info("SMOKE strode: {} to {} high {}", came, p.getZ(), high - GROUND);
            return p.getZ() > FZ + 9 && p.getVehicle() instanceof StiltRide;
        }).photo();
        step("down").ticks(20).client(() -> hold("c")).check(p -> !p.hasVehicle() && p.getY() < GROUND + 1 && p.getHealth() == p.getMaxHealth());
        step("let go").ticks(4).client(() -> {
            hold();
            view(Perspective.FIRST_PERSON);
        }).check(p -> p.getServerWorld().getEntitiesByClass(StiltRide.class, p.getBoundingBox().expand(20), e -> true).isEmpty());
    }

    // ---- Порожня куля ----

    private void balloon() {
        scene("a balloon without people", 30, 6000, p -> {
            sturdy(p);
            ball = Balloon.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 14);
        });
        step("it comes down").ticks(300).each(null, () -> eye(ball, 3)).until(p -> ball.state() == Balloon.STANDS).check(p -> {
            LOG.info("SMOKE balloon: state {} at {}", ball.state(), ball.getPos());
            return ball.state() == Balloon.STANDS && Math.abs(ball.getY() - GROUND) < 0.1;
        }).clientCheck(() -> Travelers.balloons > 0).photo();
        step("nobody in the basket").ticks(14).server(p -> go(p, FX, GROUND, FZ + 4.6, 0, 20)).check(p -> ball.getPassengerList().isEmpty()).photo();
        step("I get in").ticks(20).at(4, () -> look(new Vec3d(FX, GROUND + 0.9, FZ + 7))).at(8, () -> click(1)).check(p -> p.getVehicle() == ball);
        step("standing in it").ticks(20).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> true).photo();
        step("up").ticks(200).client(() -> view(Perspective.FIRST_PERSON)).each(null, () -> mc.player.setPitch(40)).until(p -> p.getY() > GROUND + 40).check(p -> {
            LOG.info("SMOKE rising: {} state {}", p.getY(), ball.state());
            return p.getY() > GROUND + 40 && ball.state() == Balloon.RISES && p.getVehicle() == ball;
        }).photo();
        step("an island").ticks(900).until(p -> ball.state() == Balloon.HOLDS).check(p -> {
            isle = ball.isle();
            LOG.info("SMOKE isle: {} me {} riding {} path {}", isle, p.getPos(), p.hasVehicle(), Path.BALLOON.in(data(p)));
            return ball.state() == Balloon.HOLDS && Path.BALLOON.in(data(p));
        });
        step("solid cloud").ticks(50).client(() -> mc.player.setPitch(6)).each(null, () -> look(Vec3d.ofCenter(isle).add(0, 2, 0))).check(p -> {
            ServerWorld w = p.getServerWorld();
            int chests = 0;
            for (BlockPos b : BlockPos.iterate(isle.add(-9, 0, -9), isle.add(9, 3, 9))) if (w.getBlockState(b).isOf(Blocks.CHEST)) chests++;
            LOG.info("SMOKE on isle: {} ground {} chests {} sheep {}", p.getPos(), p.isOnGround(), chests, count(p, SheepEntity.class, 30));
            return p.isOnGround() && p.getY() > Islet.TOP - 2 && chests == 1 && count(p, SheepEntity.class, 30) == 2;
        }).photo();
        step("from the edge").ticks(20).server(p -> go(p, isle.getX() + 0.5, isle.getY() + 1, isle.getZ() + 0.5, 0, 10)).each(null, () -> look(ball.getPos().add(0, 4, 0))).check(p -> true).photo();
        step("a cloud under my feet").ticks(40).server(p -> {
            go(p, isle.getX() + 0.5, isle.getY() + 14, isle.getZ() + 0.5, 0, 60);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Islet.JAR));
            p.getItemCooldownManager().remove(Islet.JAR);
        }).at(5, () -> click(1)).check(p -> {
            LOG.info("SMOKE jar: {} ground {} path {}", p.getY() - isle.getY(), p.isOnGround(), Path.BALLOON_CLOUD.in(data(p)));
            return p.isOnGround() && p.getY() > isle.getY() + 8 && Path.BALLOON_CLOUD.in(data(p));
        }).photo();
        step("it melts away").ticks(280).each(null, () -> mc.player.setPitch(40)).check(p -> {
            LOG.info("SMOKE melted: {} health {}", p.getY() - isle.getY(), p.getHealth());
            return p.getY() < isle.getY() + 8 && p.getHealth() == p.getMaxHealth();
        });
        step("back into the basket").ticks(90).server(p -> p.startRiding(ball, true)).until(p -> ball.state() == Balloon.BACK).check(p -> ball.state() == Balloon.BACK);
        step("the same meadow").ticks(900).server(p -> p.setHealth(p.getMaxHealth())).each(null, () -> mc.player.setPitch(35)).until(p -> !p.hasVehicle()).check(p -> {
            LOG.info("SMOKE home: {} state {} health {}", p.getPos(), ball.state(), p.getHealth());
            return p.getY() < GROUND + 2 && Math.abs(p.getX() - FX) < 5 && p.getHealth() == p.getMaxHealth();
        }).photo();
        step("it flies away and the cloud with it").ticks(60).server(p -> ball.hurry()).check(p -> {
            ServerWorld w = p.getServerWorld();
            w.getChunk(isle);
            int left = 0;
            for (BlockPos b : BlockPos.iterate(isle.add(-15, -8, -15), isle.add(15, 12, 15))) if (!w.getBlockState(b).isAir()) left++;
            LOG.info("SMOKE gone: state {} blocks left {}", ball.state(), left);
            return ball.state() == Balloon.LEAVES && left == 0;
        }).photo();
    }

    // ---- Плівки ----

    private interface Made {
        net.minecraft.entity.mob.MobEntity at(ServerWorld w, Vec3d at);
    }

    /** Нові лиця ворогів зблизька: стоять і дивляться просто в камеру. */
    private void faces() {
        java.util.LinkedHashMap<String, Made> all = new java.util.LinkedHashMap<>();
        all.put("clerk", (w, at) -> ua.shadowself.Reckoner.create(w, at, 30, 9));
        all.put("dauber", (w, at) -> ua.shadowself.Limner.create(w, at, 30));
        all.put("straw", (w, at) -> ua.shadowself.Straw.create(w, at, at.add(0, 0, -14), 30, new java.util.UUID(1, 1)));
        all.put("hush", (w, at) -> ua.shadowself.Hush.create(w, at, 30));
        all.put("snout", (w, at) -> ua.shadowself.Tracker.create(w, at, 180, 30));
        all.put("stilter", (w, at) -> Stilter.create(w, at, 30));
        java.util.Map<String, Double> high = java.util.Map.of("clerk", 2.35, "dauber", 1.8, "straw", 2.1, "hush", 2.1, "snout", 0.75, "stilter", 9.9);
        all.forEach((name, made) -> film("fy-face-" + name, 110, name.equals("stilter") ? new double[]{1.6, 7.9, 0, 0, 9.5, 4, 0.5, 8.5, 2, 0, 9.9, 4, 60} : new double[]{2.2, high.get(name) + 0.25, -1, 0, high.get(name) - 0.45, 4, 0.9, high.get(name) + 0.1, 1.2, 0, high.get(name) - 0.1, 4, 56}, 18000, p -> {
            firm(p);
            glim(p, 9);
            if (name.equals("stilter")) for (int x = -2; x <= 2; x++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x * 2, GROUND + 11, (int) FZ + 1), Blocks.LIGHT.getDefaultState());
            foe = made.at(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 4));
            if (name.equals("straw")) ((ua.shadowself.Straw) foe).dawn(6);
            foe.refreshPositionAndAngles(FX, foe.getY(), FZ + 4, 180, 0);
            foe.bodyYaw = foe.headYaw = 180;
            ((MobEntity) foe).setAiDisabled(!name.equals("stilter"));
            if (foe instanceof Stilter t) t.still(4000);
            go(p, FX + 7, GROUND, FZ - 7, 0, 0);
        }, () -> remote(p -> {
            bleed(p);
            if (foe instanceof Stilter) { // сам він весь час кудись іде
                foe.setPosition(FX, foe.getY(), FZ + 4);
                foe.setYaw(180);
                foe.bodyYaw = foe.headYaw = 180;
            }
        })));
    }

    void wayfarerFilms() {
        faces();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fy-names", 200, new double[]{4.6, 2, -2.6, 0, 1.2, 3, 4, 1.8, -2, 0, 1.4, 3, 62}, 18000, p -> {
            firm(p);
            glim(p, 9);
            String[] who = {"Рябуха", "Степан", "Мурко"};
            EntityType<?>[] what = {EntityType.COW, EntityType.VILLAGER, EntityType.CAT};
            for (int i = 0; i < 3; i++) {
                @SuppressWarnings("unchecked") MobEntity m = mob(p, (EntityType<? extends MobEntity>) what[i], FX - 2.6 + 2.6 * i, FZ + 4);
                m.setCustomName(Text.literal(who[i]));
                m.setCustomNameVisible(true);
            }
            p.addCommandTag("shadowself_asked");
        }, () -> mc.player.setPitch(4)).at(40, () -> remote(p -> Omen.NAMES.begin(p.getServer())));
        film("fy-asks", 250, new double[]{4.4, 1.9, -1.4, 0, 1.4, 2.2, 3.4, 1.7, -0.8, 0, 1.4, 2.2, 58}, 18000, p -> {
            firm(p);
            asks(p, 8);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        }, () -> {
            gaze(foe, 1.5, 0.3f);
            remote(p -> {
                bleed(p);
                if (nobody().state() == Nameless.YOU) nobody().still(400);
            });
        }).at(150, () -> tells("Я " + mc.player.getGameProfile().getName()));
        film("fy-me", 230, new double[]{7.4, 3.2, -1, 0, 1.2, 2.4, 6.8, 2.8, -1.4, 0, 1.2, 2.4, 60}, 18000, p -> {
            firm(p);
            asks(p, 4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            nobody().takes(p);
            nobody().still(4000);
        }, () -> {
            gaze(foe, 1.4, 0.3f);
            remote(this::bleed);
        }).at(20, () -> remote(p -> nobody().wish(Nameless.LUNGE))).at(66, () -> remote(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 3, 180, 0);
            nobody().wish(Nameless.SPIN);
        })).at(112, () -> remote(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 5, 180, 0);
            nobody().wish(Nameless.ECHO);
        })).at(170, () -> remote(p -> nobody().wish(Nameless.CALL)));
        step("names again").ticks(10).server(p -> Omen.NAMES.stop(p.getServer())).check(p -> true);
        film("fy-gloam", 200, new double[]{5, 4.4, -3.6, 0, 0.3, 2.4, 4.2, 3.8, -3.4, 0, 0.3, 2.4, 62}, 18000, p -> {
            firm(p);
            glim(p, 9);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Gloam.BUCKET));
            go(p, FX, GROUND, FZ, 0, 40);
            HuskEntity h = husk(p, FX, FZ + 9);
            h.setAiDisabled(false);
            foe = h;
        }, () -> mc.player.setPitch(40)).at(16, () -> click(1)).at(60, () -> remote(p -> ((MobEntity) foe).setTarget(p)));
        film("fy-stilter", 200, new double[]{9.6, 1.5, -7, 0, 5, 3, 8.6, 1.4, -6, 0, 5.2, 3, 80}, 18000, p -> {
            firm(p);
            lofty(p);
            stands(p, 18);
            tall().still(30);
        }, () -> {
            gaze(foe, 0, 0.3f);
            remote(this::bleed);
        });
        film("fy-stilts-fight", 260, new double[]{11, 4.4, -4.4, 0, 4.6, 2, 10.4, 4, -4, 0, 4.6, 2, 74}, 18000, p -> {
            firm(p);
            lofty(p);
            stands(p, 7);
        }, () -> {
            gaze(foe, -2, 0.3f);
            remote(this::bleed);
        }).at(8, () -> remote(p -> tall().wish(Stilter.STOMP))).at(92, () -> remote(p -> tall().wish(Stilter.SWEEP))).at(146, () -> remote(p -> tall().wish(Stilter.JUNK))).at(216, () -> remote(p -> tall().wish(Stilter.TRAMPLE)));
        film("fy-timber", 210, new double[]{14, 5, -7, 0, 3.8, 0, 11.4, 4.2, -6, 0, 2.2, 0, 72}, 18000, p -> {
            firm(p);
            lofty(p);
            stands(p, 4.4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        }, () -> {
            gaze(tall().state() == Stilter.ALOFT && tall().leg(0) != null ? tall().leg(0) : foe, 1, 0.3f);
            remote(p -> {
                bleed(p);
                int b = beatsOf(p);
                if (b >= 20 && b % 14 == 2 && b < 120 && tall().state() == Stilter.ALOFT) chop(p);
            });
        });
        film("fy-stride", 190, new double[]{9.4, 3, 2, 0, 2.6, 6, 9.4, 2.6, 9, 0, 2.8, 7.4, 68}, 6000, p -> {
            firm(p);
            turn = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Stilter.STILTS));
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 2; y++) p.getServerWorld().setBlockState(new BlockPos((int) FX + x, GROUND + y, (int) FZ + 8), (y == 1 ? Blocks.OAK_FENCE : Blocks.OAK_PLANKS).getDefaultState());
        }, () -> {
            mc.player.setPitch(4);
            mc.player.setYaw(turn);
        }).at(10, () -> click(1)).at(34, () -> hold("w")).at(70, this::hold).at(92, () -> turn = 60).at(95, () -> turn = 120).at(98, () -> turn = 180).at(106, () -> hold("w")).at(142, this::hold);
        film("fy-balloon", 210, new double[]{11, 3, -5, 0, 5, 6, 10, 2.4, -4, 0, 4.6, 6, 74}, 5000, p -> {
            firm(p);
            ball = Balloon.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 8);
        }, () -> gaze(ball, 3, 0.2f));
        film("fy-rise", 200, new double[]{9, 3, -3, 0, 4, 6, 12, 1.6, -6, 0, 13, 7, 74}, 5000, p -> {
            firm(p);
            if (ball != null) ball.discard();
            ball = Balloon.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 7), 0.2);
            ball.setPosition(FX, GROUND + 0.1, FZ + 7);
        }, () -> mc.player.setPitch(10)).at(20, () -> remote(p -> p.startRiding(ball, true)));
        BlockPos c = new BlockPos((int) FX, GROUND + 286, (int) FZ + 20);
        double[][] ways = {{9, 292, -2, 0, 287.6, 20, 14, 294, 8, 0, 287.6, 20, 72}, {-8, 292, 2, 0, 287.6, 21, -14, 294, 12, 0, 287.6, 21, 72}, {13, 292, 7, 0, 287.6, 19, 15, 296, 20, 0, 287, 20, 70}};
        for (int i = 0; i < 3; i++) {
            int k = i;
            film("fy-isle" + k, 130, ways[k], 5000, p -> {
                firm(p);
                Vec3d step = Islet.build(p.getServerWorld(), c, net.minecraft.util.math.Direction.NORTH, k, p.getRandom());
                go(p, step.x, step.y, step.z, 0, 0);
                ball = Balloon.create(p.getServerWorld(), Vec3d.ofBottomCenter(c.north(16)).add(0, 0.4, 0), 0.2);
                ball.setPosition(Vec3d.ofBottomCenter(c.north(16)).add(0, 0.4, 0));
            }, () -> {
                mc.player.setYaw(0);
                mc.player.setPitch(6);
            }).at(30, () -> hold("w")).at(80, this::hold);
            step("blown away " + k).ticks(10).server(p -> {
                ball.discard();
                Islet.clear(p.getServerWorld(), c);
            }).check(p -> true);
        }
    }
}
