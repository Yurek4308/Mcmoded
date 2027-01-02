package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Curator;
import ua.shadowself.Path;
import ua.shadowself.Rope;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Squall;
import ua.shadowself.Tug;
import ua.shadowself.client.Skyfolk;

import java.util.List;

/** 4.8.0: Грозова медуза, Колекціонер і канат. */
public class Skyfarer extends Seafarer {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final BlockPos FROM = new BlockPos((int) FX, GROUND + 15, (int) FZ + 2), TO = new BlockPos((int) FX, GROUND + 7, (int) FZ + 36);
    private volatile double high, was;
    private volatile Vec3d began2 = Vec3d.ZERO;
    private volatile MobEntity one;
    volatile Tug pull;

    private Squall cloud() {
        return (Squall) foe;
    }

    private Curator sir() {
        return (Curator) foe;
    }

    private static double low(Squall s) {
        return s.getY() - s.getWorld().getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(s.getX()), (int) Math.floor(s.getZ()));
    }

    void skyfarers() {
        field("skyfarers", 30);
        squall();
        curator();
        rope();
        lonely();
    }

    private static void storm(ServerPlayerEntity p, boolean on) {
        if (on) p.getServerWorld().setWeather(0, 24000, true, true);
        else p.getServerWorld().setWeather(90000, 0, false, false);
    }

    /** Медуза вже висить на своїй висоті. */
    private void looms(ServerPlayerEntity p, double z) {
        sturdy(p);
        storm(p, true);
        foe = Squall.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30);
        foe.setPosition(FX, GROUND + Squall.HIGH, FZ + z);
        cloud().still(4000);
    }

    private void squall() {
        scene("a cloud with eyes", 30, 6000, p -> {
            sturdy(p);
            storm(p, true);
            foe = Squall.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 12), 30);
            cloud().still(4000);
        });
        step("tentacles down to the grass").ticks(200).each(this::bleed, () -> eye(foe, 0)).until(p -> low(cloud()) < Squall.HIGH + 0.6).check(p -> {
            LOG.info("SMOKE squall: {} low {} said {}", cloud().plot(), low(cloud()), ShadowLogic.said);
            return low(cloud()) < Squall.HIGH + 0.6 && Math.abs(cloud().room() - low(cloud())) < 1 && ShadowLogic.said.equals("squall_near");
        }).photo();
        step("right above").ticks(60).each(this::bleed, () -> eye(foe, 0)).check(p -> foe.getPos().subtract(p.getPos()).horizontalLength() < 9).photo();
        String[] names = {"bolts", "drag", "cage", "pulse"};
        for (int i = 0; i < 4; i++) {
            int k = i;
            scene("the cloud, " + names[k], 30, 6000, p -> looms(p, 5));
            step("it does " + names[k]).ticks(110).server(p -> {
                lost = 0;
                cloud().wish(k);
            }).each(this::bleed, () -> eye(foe, -5)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE squall {}: hurt {} {}", names[k], lost, cloud().plot());
                return lost > 0;
            }).photo();
        }
        scene("a rod takes it", 30, 6000, p -> {
            looms(p, 5);
            p.getServerWorld().setBlockState(BlockPos.ofFloored(FX + 4, GROUND, FZ), Blocks.LIGHTNING_ROD.getDefaultState());
        });
        step("not into me").ticks(100).server(p -> {
            lost = 0;
            cloud().wish(Squall.BOLTS);
        }).each(p -> {
            bleed(p);
            if (cloud().windup() == 0) cloud().still(4000); // лише блискавки, нічого після них
        }, () -> eye(foe, -5)).check(p -> {
            LOG.info("SMOKE rod: hurt {} path {}", lost, Path.SQUALL_ROD.in(data(p)));
            return lost == 0 && Path.SQUALL_ROD.in(data(p));
        }).photo();
        scene("stand it", 30, 6000, p -> looms(p, 4));
        step("a sword is not enough").ticks(6).server(p -> {
            was = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 20);
        }).check(p -> was - foe.getHealth() > 5 && was - foe.getHealth() < 12);
        step("a minute passes").ticks(60).server(p -> cloud().endured(Squall.NEED - 20)).each(this::bleed, () -> eye(foe, 0)).until(p -> cloud().state() == Squall.MEEK).check(p -> {
            LOG.info("SMOKE meek: {} said {}", cloud().plot(), ShadowLogic.said);
            return cloud().state() == Squall.MEEK && Path.SQUALL.in(data(p)) && ShadowLogic.said.equals("squall_meek");
        });
        step("it comes low").ticks(160).each(this::bleed, () -> eye(foe, 1)).until(p -> low(cloud()) < 3).check(p -> low(cloud()) < 3).photo();
        step("may I").ticks(50).at(10, () -> click(1)).at(30, () -> {
            if (!mc.player.hasVehicle()) click(1);
        }).each(this::bleed, () -> {
            if (!mc.player.hasVehicle()) eye(foe, 1);
        }).until(p -> p.getVehicle() == foe).check(p -> p.getVehicle() == foe && cloud().state() == Squall.CARRIES && Path.SQUALL_RIDE.in(data(p)));
        step("up we go").ticks(90).server(p -> {
            high = foe.getY();
            began2 = foe.getPos();
        }).client(() -> {
            hold("w");
            look(mc.player.getEyePos().add(0, 6, 12));
            view(Perspective.THIRD_PERSON_BACK);
        }).check(p -> {
            LOG.info("SMOKE flight: up {} far {} {}", foe.getY() - high, foe.getPos().subtract(began2).horizontalLength(), cloud().plot());
            return foe.getY() - high > 8 && foe.getPos().subtract(began2).horizontalLength() > 15 && p.getVehicle() == foe;
        }).photo();
        step("me from the front").ticks(20).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> true).photo();
        step("down again").ticks(260).client(() -> {
            view(Perspective.FIRST_PERSON);
            hold("w");
            look(mc.player.getEyePos().add(0, -5, 8));
        }).until(p -> low(cloud()) < 9).check(p -> {
            LOG.info("SMOKE down: {} {}", low(cloud()), cloud().plot());
            return low(cloud()) < 12 && p.getVehicle() == foe;
        });
        step("where I wave").ticks(40).server(p -> {
            Vec3d at = foe.getPos().add(0, 0, 12);
            one = mob(p, EntityType.HUSK, at.x, at.z);
        }).client(() -> hold()).at(6, () -> eye(one, 0.9)).at(10, () -> eye(one, 0.9)).at(14, () -> eye(one, 0.9)).at(15, () -> click(0)).check(p -> {
            LOG.info("SMOKE bolt: {} of {} path {}", one.getHealth(), one.getMaxHealth(), Path.SQUALL_BOLT.in(data(p)));
            return one.getHealth() < one.getMaxHealth() && Path.SQUALL_BOLT.in(data(p));
        }).photo();
        step("thank you").ticks(300).server(p -> p.stopRiding()).each(this::bleed, () -> eye(foe, 2)).until(p -> cloud().state() == Squall.LEAVES).check(p -> {
            LOG.info("SMOKE bye: {} said {} lost {}", cloud().plot(), ShadowLogic.said, lost);
            return cloud().state() == Squall.LEAVES && holds(p, Squall.WHIP) && ShadowLogic.said.equals("squall_bye");
        }).photo();
        scene("a lash of thunder", 30, 6000, p -> {
            sturdy(p);
            storm(p, false);
            one = mob(p, EntityType.HUSK, FX, FZ + 11);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Squall.WHIP));
        });
        step("count to the thunder").ticks(20).at(4, () -> eye(one, 0.9)).at(6, () -> click(1)).check(p -> {
            boolean fire = false;
            for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(FX - 4, GROUND, FZ + 7), BlockPos.ofFloored(FX + 4, GROUND + 1, FZ + 15))) fire |= p.getServerWorld().getBlockState(b).isOf(Blocks.FIRE);
            LOG.info("SMOKE lash: {} of {} fire {} path {}", one.getHealth(), one.getMaxHealth(), fire, Path.LASH.in(data(p)));
            return one.getHealth() < one.getMaxHealth() - 5 && !fire && Path.LASH.in(data(p)) && p.getHealth() == p.getMaxHealth();
        }).photo();
    }

    // ---- Колекціонер ----

    private void stands(ServerPlayerEntity p, double z, int shelf, int worn) {
        sturdy(p);
        glim(p, 9);
        foe = Curator.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30, p);
        foe.setYaw(180);
        foe.bodyYaw = foe.headYaw = 180;
        if (shelf > 0) sir().shelf(shelf, worn);
        sir().still(4000);
    }

    private void curator() {
        scene("a gentleman with a cabinet", 30, 18000, p -> {
            Curator.has(p, false);
            stands(p, 5, 0b111111, Curator.BONE);
        });
        step("good evening").ticks(40).each(this::bleed, () -> eye(foe, 2.3)).check(p -> {
            LOG.info("SMOKE curator: {} said {}", sir().plot(), ShadowLogic.said);
            return sir().worn() == Curator.BONE && ShadowLogic.said.equals("curator_near");
        }).clientCheck(() -> {
            LOG.info("SMOKE heads on the shelf: {}", Skyfolk.shown);
            return Skyfolk.shown == 5;
        }).photo();
        step("what is behind him").ticks(24).server(p -> {
            sir().setAiDisabled(true);
            foe.setYaw(0);
            foe.bodyYaw = foe.headYaw = 0;
            p.requestTeleport(FX, GROUND, FZ + 1.6);
        }).each(this::bleed, () -> eye(foe, 1.9)).check(p -> true).photo();
        String[] names = {"arrows", "the black sword", "hands from below", "hissing heads", "tusks", "breath", "my own dash", "shears"};
        double[] far = {7, 3.6, 7, 8, 9, 4, 6, 3};
        for (int i = 0; i < 8; i++) {
            int k = i;
            scene("the collector, " + names[k], 30, 18000, p -> stands(p, far[k], k == Curator.SNIP ? 1 : 1 << k | 0b10011, k == Curator.SNIP ? 0 : k));
            step("he thinks of " + names[k]).ticks(8).each(this::bleed, () -> eye(foe, 2.2));
            step("he does " + names[k]).ticks(90).server(p -> {
                lost = 0;
                sir().wish(k);
            }).each(this::bleed, () -> eye(foe, 2)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE curator {}: hurt {} {}", names[k], lost, sir().plot());
                return lost > 0;
            }).photo();
        }
        scene("he is choosing", 30, 18000, p -> stands(p, 3, 0b000101, Curator.ROT));
        step("which one today").ticks(30).server(p -> sir().swap()).each(this::bleed, () -> eye(foe, 2)).check(p -> {
            LOG.info("SMOKE swaps: {} said {}", sir().plot(), ShadowLogic.said);
            return sir().state() == Curator.SWAPS && ShadowLogic.said.equals("curator_swaps");
        }).photo();
        step("knock it out").ticks(16).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 30)).each(this::bleed, () -> eye(foe, 2)).check(p -> {
            LOG.info("SMOKE lost a head: {} said {}", sir().plot(), ShadowLogic.said);
            return sir().shelf() == 1 && sir().worn() == Curator.BONE && Path.CURATOR_HEAD.in(data(p)) && holds(p, Items.ZOMBIE_HEAD);
        }).photo();
        step("the last one").ticks(40).server(p -> {
            sir().swap();
            foe.timeUntilRegen = 0;
        }).each(p -> {
            bleed(p);
            if (sir().state() == Curator.SWAPS) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 20);
            }
        }, () -> eye(foe, 2)).until(p -> sir().state() == Curator.BARE).check(p -> {
            LOG.info("SMOKE bare: {} said {}", sir().plot(), ShadowLogic.said);
            return sir().state() == Curator.BARE && sir().worn() < 0 && ShadowLogic.said.equals("curator_bare");
        });
        step("only shears").ticks(30).each(this::bleed, () -> eye(foe, 2.2)).check(p -> true).photo();
        scene("the empty place", 30, 18000, p -> stands(p, 3, 0b000011, Curator.BONE));
        step("he takes mine").ticks(60).server(p -> {
            p.setHealth(1); // один удар чужої тіні всього здоров'я не забирає
            p.timeUntilRegen = 0;
            p.damage(foe.getDamageSources().mobAttack(foe), 99999);
        }).at(30, () -> {
            if (mc.player.isDead()) mc.player.requestRespawn();
        }).check(p -> {
            LOG.info("SMOKE taken: {} {}", Curator.has(p), sir().plot());
            return p.isAlive() && Curator.has(p) && (sir().shelf() >> Curator.MINE & 1) == 1;
        });
        scene("we meet again", 30, 18000, p -> stands(p, 4, 0, 0));
        step("my own face").ticks(40).server(p -> sir().shelf(1 << Curator.MINE | 0b11, Curator.MINE)).each(this::bleed, () -> eye(foe, 2.2)).check(p -> {
            LOG.info("SMOKE mine: {} head {} said {}", sir().plot(), sir().head(Curator.MINE).getComponents().get(net.minecraft.component.DataComponentTypes.PROFILE), ShadowLogic.said);
            return ShadowLogic.said.equals("curator_again") && sir().head(Curator.MINE).contains(net.minecraft.component.DataComponentTypes.PROFILE);
        }).photo();
        step("give it back").ticks(40).server(p -> sir().swap()).each(p -> {
            bleed(p);
            if (sir().state() == Curator.SWAPS) {
                foe.timeUntilRegen = 0;
                foe.damage(p.getDamageSources().playerAttack(p), 20);
            }
        }, () -> eye(foe, 2)).until(p -> !Curator.has(p)).check(p -> !Curator.has(p) && Path.CURATOR_MINE.in(data(p)) && ShadowLogic.said.equals("curator_mine"));
        step("the collection is closed").ticks(30).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> Path.CURATOR.in(data(p)) && holds(p, Curator.LENS));
        scene("an exhibit", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            one = mob(p, EntityType.ZOMBIE, FX, FZ + 4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Curator.LENS));
        });
        step("described and numbered").ticks(20).at(4, () -> eye(one, 1)).at(6, () -> click(1)).check(p -> {
            LOG.info("SMOKE lens: tags {} said {}", one.getCommandTags(), ShadowLogic.said);
            return one.getCommandTags().contains("shadowself_marked") && one.isGlowing() && Path.LENS.in(data(p)) && ShadowLogic.said.startsWith("lens_marked");
        }).photo();
        step("twice as much").ticks(10).server(p -> one.damage(p.getDamageSources().playerAttack(p), 9000)).check(p -> {
            List<ItemEntity> all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, new Box(one.getBlockPos()).expand(4), e -> true);
            LOG.info("SMOKE dropped: {}", all.stream().map(e -> e.getStack().toString()).toList());
            return holds(p, Items.ZOMBIE_HEAD);
        });
    }

    // ---- Канат ----

    private static void tower(ServerWorld w, BlockPos top) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = GROUND; y <= top.getY(); y++) w.setBlockState(new BlockPos(top.getX() + x, y, top.getZ() + z), (y == top.getY() ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE).getDefaultState(), 2);
    }

    private static void fell(ServerWorld w, BlockPos top) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = top.getY() + 2; y >= GROUND; y--) w.setBlockState(new BlockPos(top.getX() + x, y, top.getZ() + z), Blocks.AIR.getDefaultState(), 2);
    }

    /** Дві вежі й стовпчики, до яких в'яжуть. */
    private void cliffs(ServerPlayerEntity p) {
        for (BlockPos b : new BlockPos[]{FROM, TO}) {
            tower(p.getServerWorld(), b);
            p.getServerWorld().setBlockState(b.up(), Blocks.OAK_FENCE.getDefaultState());
            p.getServerWorld().setBlockState(b.up(2), Blocks.OAK_FENCE.getDefaultState());
        }
    }

    private static boolean ties(ServerPlayerEntity p, BlockPos b) {
        return p.getMainHandStack().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(b), Direction.UP, b, false))).isAccepted();
    }

    private static List<Rope> knots(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(Rope.class, new Box(FROM).expand(70), e -> !e.isRemoved());
    }

    private void rope() {
        scene("two towers", 30, 6000, p -> {
            sturdy(p);
            cliffs(p);
            go(p, FROM.getX() + 0.5, FROM.getY() + 1, FROM.getZ() - 0.5, 0, 10);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Rope.ITEM, 2));
        });
        step("from here to there").ticks(30).server(p -> {
            boolean a = ties(p, FROM.up(2));
            String said = ShadowLogic.said;
            boolean b = ties(p, TO.up(2));
            LOG.info("SMOKE tied: {} {} then {} {} knots {}", a, said, b, ShadowLogic.said, knots(p).size());
        }).check(p -> knots(p).size() == 2 && p.getMainHandStack().getCount() == 1 && Path.ROPE.in(data(p)) && ShadowLogic.said.equals("rope_tied")).client(() -> look(Vec3d.ofCenter(TO.up(2)))).photo();
        step("hold on").ticks(40).each(p -> {
        }, () -> {
            if (!mc.player.hasVehicle()) look(Vec3d.ofCenter(FROM.up(2)).add(0, 0.9, 0));
        }).at(8, () -> click(1)).until(p -> p.getVehicle() instanceof Rope.Sling).check(p -> {
            LOG.info("SMOKE holds: {} at {}", p.getVehicle(), p.getPos());
            return p.getVehicle() instanceof Rope.Sling;
        });
        step("over the chasm").ticks(26).client(() -> {
            look(Vec3d.ofCenter(TO.up(2)));
            view(Perspective.THIRD_PERSON_BACK);
        }).check(p -> p.getVehicle() instanceof Rope.Sling && p.getZ() > FROM.getZ() + 4).photo();
        step("the other end").ticks(200).client(() -> view(Perspective.FIRST_PERSON)).until(p -> !p.hasVehicle() && beatsOf(p) > 5).check(p -> {
            LOG.info("SMOKE arrived: {} ground {} health {} path {}", p.getPos(), p.isOnGround(), p.getHealth(), Path.ROPE_RIDE.in(data(p)));
            return !p.hasVehicle() && Path.ROPE_RIDE.in(data(p)) && p.getPos().distanceTo(Vec3d.ofCenter(TO.up())) < 3.5;
        });
        step("on my feet").ticks(20).check(p -> p.getY() > TO.getY() + 0.5 && p.getHealth() == p.getMaxHealth()).photo();
        step("up the hill").ticks(300).server(p -> began = -1).each(p -> {
        }, () -> {
            if (!mc.player.hasVehicle()) look(Vec3d.ofCenter(TO.up(2)).add(0, 0.9, 0));
        }).at(8, () -> click(1)).until(p -> beatsOf(p) > 40 && !p.hasVehicle()).check(p -> {
            LOG.info("SMOKE climbed: {}", p.getPos());
            return p.getY() > FROM.getY() - 1;
        });
        step("take it down").ticks(20).server(p -> knots(p).get(0).damage(p.getDamageSources().playerAttack(p), 1)).check(p -> {
            List<ItemEntity> all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, new Box(FROM).expand(70), e -> e.getStack().isOf(Rope.ITEM));
            LOG.info("SMOKE untied: knots {} ropes {}", knots(p).size(), all.size());
            return knots(p).isEmpty() && (all.size() == 1 || p.getMainHandStack().getCount() == 2);
        });
        step("no post, no rope").ticks(60).server(p -> {
            Rope.tie(p.getServerWorld(), FROM.up(2), TO.up(2));
            p.getServerWorld().setBlockState(TO.up(2), Blocks.AIR.getDefaultState());
        }).until(p -> beatsOf(p) > 10 && knots(p).isEmpty()).check(p -> knots(p).isEmpty());
        step("the towers fall").ticks(6).server(p -> {
            go(p, FX, GROUND, FZ, 0, 4);
            fell(p.getServerWorld(), FROM);
            fell(p.getServerWorld(), TO);
        }).check(p -> true);
    }

    // ---- Прірва, поки без друга ----

    private void lonely() {
        scene("a rope out of the dark", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            if (pull != null) pull.discard();
            pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2), 0);
        });
        step("one is not enough").ticks(30).each(this::bleed, () -> eye(pull, 0.5)).at(6, () -> click(1)).check(p -> {
            LOG.info("SMOKE tug: {} said {}", pull.plot(), ShadowLogic.said);
            return pull.state() == Tug.WAITS && ShadowLogic.said.equals("tug_alone");
        }).photo();
        scene("but for a test", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            Tug.alone = true;
            if (pull != null) pull.discard();
            pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2), 0);
        });
        step("something pulls back").ticks(50).each(this::bleed, () -> {
            if (pull.state() == Tug.WAITS) eye(pull, 0.5);
            else look(new Vec3d(FX, GROUND + 1, FZ + 12));
        }).at(6, () -> click(1)).check(p -> pull.state() == Tug.PULLS).photo();
        step("in time").ticks(900).server(p -> began = -1).each(this::bleed, () -> {
            look(new Vec3d(FX, GROUND + 1, FZ + 12));
            heaves();
        }).until(p -> pull.state() > Tug.PULLS).check(p -> {
            LOG.info("SMOKE pulled: {} said {} path {}", pull.plot(), ShadowLogic.said, Path.TUG.in(data(p)));
            return pull.state() == Tug.WON && Path.TUG.in(data(p));
        });
        step("a tooth").ticks(24).client(() -> hold()).each(this::bleed, () -> look(new Vec3d(FX, GROUND + 2, FZ + 12))).check(p -> true).photo();
        step("what it had in its mouth").ticks(50).check(p -> {
            List<ItemEntity> all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, new Box(p.getBlockPos()).expand(20), e -> true);
            LOG.info("SMOKE mouth: {}", all.stream().map(e -> e.getStack().toString()).toList());
            return holds(p, Rope.ITEM) || all.stream().anyMatch(e -> e.getStack().isOf(Rope.ITEM));
        });
        scene("out of time", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            if (pull != null) pull.discard();
            pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2), 0);
        });
        step("it is hungry").ticks(300).each(this::bleed, () -> {
            if (pull.state() == Tug.WAITS) eye(pull, 0.5);
            else look(new Vec3d(FX, GROUND + 1, FZ + 12));
        }).at(6, () -> click(1)).at(20, () -> remote(p -> pull.part(0.12f))).until(p -> pull.state() == Tug.LOST).check(p -> {
            LOG.info("SMOKE lost: {} hurt {} said {}", pull.plot(), lost, ShadowLogic.said);
            return pull.state() == Tug.LOST && ShadowLogic.said.equals("tug_lost");
        }).photo();
        step("never mind").ticks(4).server(p -> Tug.alone = false).check(p -> true);
    }

    /** Тягне в такт і присідає, коли коло червоне. */
    void heaves() {
        Tug t = pull;
        if (t == null || t.state() != Tug.PULLS) {
            hold();
            return;
        }
        hold(t.kind() == 1 && t.next() < 20 ? "c" : "");
        if (t.kind() == 0 && t.next() == 0) click(0);
    }

    // ---- Плівки ----

    void skyfarerFilms() {
        step("eyes see in the dark").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fa-storm", 300, new double[]{16, 3, -9, 0, 9, 8, 13, 2.4, -5, 0, 10, 6, 74}, 6000, p -> {
            firm(p);
            storm(p, true);
            foe = Squall.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 11), 30);
            cloud().still(4000);
        }, () -> {
            gaze(foe, 0, 0.3f);
            remote(this::bleed);
        });
        film("fa-bolts", 380, new double[]{15, 5, -8, 0, 6, 4, 14, 4, -6, 0, 6, 5, 74}, 6000, p -> {
            firm(p);
            looms(p, 5);
        }, () -> {
            gaze(foe, -2, 0.3f);
            remote(this::bleed);
        }).at(6, () -> remote(p -> cloud().wish(Squall.BOLTS))).at(95, () -> remote(p -> cloud().wish(Squall.DRAG))).at(190, () -> remote(p -> cloud().wish(Squall.PULSE))).at(285, () -> remote(p -> cloud().wish(Squall.CAGE)));
        film("fa-eyes", 200, new double[]{6.5, 13.4, -4, 0, 12.4, 5, 3.4, 9.6, -3, 0, 12, 5, 62}, 6000, p -> {
            firm(p);
            looms(p, 5);
            cloud().setAiDisabled(true);
        }, () -> remote(this::bleed));
        film("fa-meek", 260, new double[]{11, 3, -4, 0, 4.4, 4, 9, 2.6, -3, 0, 3, 4, 70}, 6000, p -> {
            firm(p);
            looms(p, 6);
            foe.damage(p.getDamageSources().playerAttack(p), 1);
            cloud().endured(Squall.NEED - 2);
        }, () -> {
            gaze(foe, 1, 0.3f);
            remote(this::bleed);
        }).at(170, () -> remote(p -> cloud().interact(p, Hand.MAIN_HAND)));
        film("fa-flight", 300, null, 6000, p -> {
            firm(p);
            storm(p, true);
            looms(p, 4);
            foe.setPosition(FX, GROUND + 9, FZ + 2);
            foe.damage(p.getDamageSources().playerAttack(p), 1);
            cloud().endured(Squall.NEED);
        }, () -> {
            view(Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(20 * net.minecraft.util.math.MathHelper.sin(now() * 0.02f));
            mc.player.setPitch(now() < 90 ? -24 : now() < 170 ? 8 : 34);
            hold(mc.player.hasVehicle() ? "w" : "");
            if (now() > 130 && now() % 24 == 0) click(0);
        }).at(8, () -> remote(p -> cloud().interact(p, Hand.MAIN_HAND))).at(296, this::hold);
        film("fa-lash", 140, new double[]{7, 2.6, -2, 0, 1.4, 6, 6, 2.2, -1, 0, 1.4, 7, 62}, 13200, p -> {
            firm(p);
            storm(p, false);
            one = mob(p, EntityType.HUSK, FX, FZ + 10);
            one.setAiDisabled(false);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Squall.WHIP));
        }, () -> gaze(one, 0.9, 0.4f)).at(20, () -> click(1)).at(80, () -> remote(p -> p.getItemCooldownManager().remove(Squall.WHIP))).at(84, () -> click(1));
        film("fa-curator", 220, new double[]{4, 2, -0.8, 0, 2, 3.4, 2.4, 2.2, -0.4, 0, 2.2, 3.4, 58}, 18000, p -> {
            firm(p);
            Curator.has(p, false);
            stands(p, 4.6, 0b111111, Curator.BONE);
        }, () -> {
            gaze(foe, 2.2, 0.3f);
            remote(this::bleed);
        });
        film("fa-shelf", 240, new double[]{2, 2.5, 8.4, 0, 1.9, 4, -0.8, 2.1, 7.2, 0, 1.7, 4, 58}, 18000, p -> {
            firm(p);
            stands(p, 4.6, 0b111111, Curator.ASH);
        }, () -> {
            gaze(foe, 2.2, 0.3f);
            remote(this::bleed);
        }).at(90, () -> remote(p -> sir().swap()));
        film("fa-heads", 560, new double[]{8.2, 3, -2, 0, 1.6, 3.6, 7.4, 2.7, -1, 0, 1.6, 3.6, 66}, 18000, p -> {
            firm(p);
            stands(p, 7, 0b111111, Curator.BONE);
        }, () -> {
            gaze(foe, 2, 0.3f);
            remote(this::bleed);
        }).at(6, () -> remote(p -> dons(p, Curator.BONE, 7))).at(80, () -> remote(p -> dons(p, Curator.ASH, 3.6))).at(155, () -> remote(p -> dons(p, Curator.ROT, 7))).at(235, () -> remote(p -> dons(p, Curator.FUSE, 7))).at(320, () -> remote(p -> dons(p, Curator.TUSK, 9))).at(395, () -> remote(p -> dons(p, Curator.BREATH, 4.4))).at(480, () -> remote(p -> dons(p, Curator.SNIP, 3)));
        film("fa-knock", 200, new double[]{4.6, 2.2, -0.6, 0, 1.9, 3.4, 3.6, 2, 0.4, 0, 1.9, 3.4, 58}, 18000, p -> {
            firm(p);
            stands(p, 3, 0b000111, Curator.ROT);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        }, () -> {
            gaze(foe, 2, 0.3f);
            remote(this::bleed);
        }).at(20, () -> remote(p -> sir().swap())).at(52, () -> click(0)).at(54, () -> remote(p -> {
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), 30);
        }));
        film("fa-rope", 190, new double[]{26, 14, 2, 0, 11, 16, 24, 11, 30, 0, 8, 28, 70}, 1500, p -> {
            firm(p);
            cliffs(p);
            go(p, FROM.getX() + 0.5, FROM.getY() + 1, FROM.getZ() - 0.5, 0, 10);
            Rope.tie(p.getServerWorld(), FROM.up(2), TO.up(2));
        }, () -> mc.player.setYaw(0)).at(30, () -> remote(p -> knots(p).stream().min(java.util.Comparator.comparingDouble(e -> e.squaredDistanceTo(p))).ifPresent(e -> e.interact(p, Hand.MAIN_HAND))));
        step("the towers fall").ticks(6).server(p -> {
            for (Rope r : knots(p)) r.discard();
            fell(p.getServerWorld(), FROM);
            fell(p.getServerWorld(), TO);
        }).check(p -> true);
    }

    private void dons(ServerPlayerEntity p, int head, double z) {
        foe.refreshPositionAndAngles(FX, GROUND, FZ + z, 180, 0);
        go(p, FX, GROUND, FZ, 0, 0);
        if (head != Curator.SNIP) sir().shelf(0b111111, head);
        sir().wish(head);
    }
}
