package ua.shadowself.smoke;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Brute;
import ua.shadowself.Diver;
import ua.shadowself.Isle;
import ua.shadowself.IsleFish;
import ua.shadowself.Path;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Smithy;
import ua.shadowself.Twain;
import ua.shadowself.client.Seafolk;

/** 4.7.0: Водолаз, Риба-острів, Дві голови й Кузня на ногах. */
public class Seafarer extends Wayfarer {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    /** Море, якого в пласкому світі нема: басейн із прозорими стінами. */
    private static final int SX = (int) FX + 72, SZ = (int) FZ + 40, SEA = GROUND + 12;
    private volatile double high, fell, was;
    private volatile int most;
    private volatile MobEntity one, two;

    private Diver copper() {
        return (Diver) foe;
    }

    private Twain heads() {
        return (Twain) foe;
    }

    private Smithy forge() {
        return (Smithy) foe;
    }

    void seafarers() {
        field("seafarers", 30);
        sea();
        isle();
        diver();
        twain();
        smithy();
    }

    /** Басейн 46 на 110, тринадцять блоків глибини. */
    private void sea() {
        for (int i = 0; i < 11; i++) {
            int k = i;
            step("the sea, part " + k).ticks(3).server(p -> {
                if (k == 0) p.teleport(p.getServer().getOverworld(), SX, SEA + 8, SZ, 0, 20);
                p.getAbilities().allowFlying = p.getAbilities().flying = true;
                p.sendAbilitiesUpdate();
                ServerWorld w = p.getServerWorld();
                for (BlockPos b : BlockPos.iterate(SX - 24, GROUND, SZ - 55 + k * 10, SX + 24, SEA, SZ - 46 + k * 10)) {
                    boolean wall = Math.abs(b.getX() - SX) == 24 || b.getZ() == SZ - 55 || b.getZ() == SZ + 54;
                    w.setBlockState(b, (wall ? Blocks.LIGHT_BLUE_STAINED_GLASS : b.getY() == GROUND ? Blocks.SAND : Blocks.WATER).getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                }
            });
        }
        step("the sea is calm").ticks(10).server(p -> {
            p.getAbilities().allowFlying = p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
        }).check(p -> p.getServerWorld().getFluidState(new BlockPos(SX, SEA, SZ)).isStill());
    }

    // ---- Риба-острів ----

    private static final BlockPos HOME = new BlockPos(SX, SEA, SZ - 34), THERE = new BlockPos(SX, SEA, SZ + 34);

    private static BlockPos top(ServerWorld w, int x, int z) {
        return new BlockPos(x, w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static ItemEntity toss(ServerPlayerEntity p, ItemStack s, Vec3d at) {
        ItemEntity e = new ItemEntity(p.getServerWorld(), at.x, at.y, at.z, s, 0, 0, 0);
        e.setThrower(p);
        e.setPickupDelay(200);
        p.getServerWorld().spawnEntity(e);
        return e;
    }

    private void settle(ServerPlayerEntity p, BlockPos c) {
        ServerWorld w = p.getServerWorld();
        Isle.forget(p);
        Isle.appears(p, c, Direction.NORTH);
        BlockPos a = top(w, c.getX() + 3, c.getZ() + 3), b = top(w, c.getX() + 5, c.getZ() + 1);
        w.setBlockState(a, Blocks.CHEST.getDefaultState());
        if (w.getBlockEntity(a) instanceof ChestBlockEntity e) e.setStack(7, new ItemStack(Items.DIAMOND, 11));
        w.setBlockState(b, Blocks.OAK_SIGN.getDefaultState());
        if (w.getBlockEntity(b) instanceof SignBlockEntity s) s.changeText(t -> t.withMessage(1, Text.literal("Моя хата")), true);
        for (int y = 0; y < 3; y++) for (int x = -1; x <= 1; x++) w.setBlockState(new BlockPos(c.getX() + x, c.getY() + 4 + y, c.getZ() + 6), Blocks.OAK_PLANKS.getDefaultState());
        SheepEntity s = EntityType.SHEEP.create(w);
        s.refreshPositionAndAngles(c.getX() - 1.5, top(w, c.getX() - 2, c.getZ()).getY(), c.getZ() + 0.5, 0, 0);
        s.setCustomName(Text.literal("Хмаринка"));
        s.setPersistent();
        w.spawnEntity(s);
        PaintingEntity.placePainting(w, new BlockPos(c.getX(), c.getY() + 5, c.getZ() + 5), Direction.NORTH).ifPresent(w::spawnEntity);
    }

    private static boolean whole(ServerPlayerEntity p, BlockPos c) {
        ServerWorld w = p.getServerWorld();
        boolean chest = false, sign = false;
        for (BlockPos b : BlockPos.iterate(c.add(-8, -2, -8), c.add(8, 9, 8))) {
            if (w.getBlockEntity(b) instanceof ChestBlockEntity e && e.getStack(7).isOf(Items.DIAMOND) && e.getStack(7).getCount() == 11) chest = true;
            if (w.getBlockEntity(b) instanceof SignBlockEntity s && s.getFrontText().getMessage(1, false).getString().equals("Моя хата")) sign = true;
        }
        Box box = new Box(c).expand(12, 12, 12);
        int sheep = w.getEntitiesByClass(SheepEntity.class, box, e -> e.hasCustomName()).size(), art = w.getEntitiesByClass(PaintingEntity.class, box, e -> true).size(), loose = w.getEntitiesByClass(ItemEntity.class, box, e -> !e.getStack().isIn(net.minecraft.registry.tag.ItemTags.FISHES)).size();
        LOG.info("SMOKE house: chest {} sign {} sheep {} painting {} loose {} {}", chest, sign, sheep, art, loose, Isle.plot(p));
        return chest && sign && sheep == 1 && art == 1 && loose == 0;
    }

    /** Скільки смужок зараз на екрані. */
    static int bars() {
        try {
            for (var f : net.minecraft.client.gui.hud.BossBarHud.class.getDeclaredFields()) if (java.util.Map.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                return ((java.util.Map<?, ?>) f.get(mc.inGameHud.getBossBarHud())).size();
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return -1;
    }

    private void isle() {
        scene("an islet nobody saw", 30, 1000, p -> {
            sturdy(p);
            settle(p, HOME);
            p.getServerWorld().setBlockState(HOME.add(2, 1, 21), Blocks.OAK_PLANKS.getDefaultState());
            go(p, HOME.getX() + 2.5, SEA + 2, HOME.getZ() + 21.5, 180, 8);
        });
        step("it lies on the water").ticks(30).check(p -> {
            LOG.info("SMOKE isle: {}", Isle.plot(p));
            return Isle.fish(p) != null && Isle.fish(p).state() == IsleFish.CALM && whole(p, HOME);
        }).clientCheck(() -> mc.world.getEntityById(Isle.fish(server()).getId()) instanceof IsleFish).photo();
        step("its face").ticks(20).server(p -> {
            p.getServerWorld().setBlockState(HOME.add(6, 2, -20).down(), Blocks.OAK_PLANKS.getDefaultState());
            go(p, HOME.getX() + 6.5, SEA + 3, HOME.getZ() - 19.5, 20, 6);
        }).each(null, () -> eye(Isle.fish(server()), 1)).check(p -> true).photo();
        step("on its back").ticks(50).server(p -> {
            BlockPos at = top(p.getServerWorld(), HOME.getX() + 1, HOME.getZ() + 2);
            go(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 10);
        }).check(p -> Path.ISLE.in(data(p))).photo();
        step("the blowhole").ticks(60).server(p -> {
            BlockPos hole = HOME.north(6);
            go(p, hole.getX() + 0.5, hole.getY() + 1, hole.getZ() + 0.5, 0, -10);
            high = 0;
            Isle.fish(p).spouts(p.getServerWorld());
        }).each(p -> high = Math.max(high, p.getY() - SEA), null).at(36, () -> mc.player.setPitch(70)).check(p -> {
            LOG.info("SMOKE spout: {}", high);
            return high > 7 && Path.ISLE_SPOUT.in(data(p));
        }).photo();
        step("supper from the hand").ticks(20).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.COD, 3));
            Isle.fish(p).interact(p, Hand.MAIN_HAND);
        }).check(p -> {
            LOG.info("SMOKE fed: {} said {} left {}", Isle.plot(p), ShadowLogic.said, p.getMainHandStack().getCount());
            return Path.ISLE_FED.in(data(p)) && p.getMainHandStack().getCount() == 2;
        });
        step("fed, it stays").ticks(60).server(p -> p.getServerWorld().setTimeOfDay(13200)).check(p -> Isle.fish(p).state() == IsleFish.CALM);
        step("hungry, it trembles").ticks(60).server(p -> {
            BlockPos at = top(p.getServerWorld(), HOME.getX() + 1, HOME.getZ() + 2);
            go(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 10);
            p.getServerWorld().setTimeOfDay(24000 + 12800);
        }).check(p -> {
            LOG.info("SMOKE trembles: {} said {}", Isle.plot(p), ShadowLogic.said);
            return Isle.fish(p).state() == IsleFish.WARNS && ShadowLogic.said.equals("isle_warns");
        });
        step("a fish just in time").ticks(40).server(p -> toss(p, new ItemStack(Items.SALMON), Isle.fish(p).getPos().add(3, 1.2, -3))).check(p -> {
            LOG.info("SMOKE in time: {} said {}", Isle.plot(p), ShadowLogic.said);
            return Isle.fish(p).state() == IsleFish.CALM;
        });
        step("it dives").ticks(44).server(p -> {
            for (ItemEntity e : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(40), e -> true)) e.discard(); // дарунки за рибу
            go(p, HOME.getX() + 2.5, SEA + 2, HOME.getZ() + 21.5, 180, 8);
            Isle.dive(p);
        }).check(p -> {
            LOG.info("SMOKE dives: {} middle {}", Isle.plot(p), p.getServerWorld().getBlockState(HOME));
            return p.getServerWorld().getBlockState(HOME).isOf(Blocks.WATER) && p.getServerWorld().getBlockState(HOME.up(2)).isAir() && Isle.fish(p).state() == IsleFish.DIVES;
        }).clientCheck(() -> {
            LOG.info("SMOKE afloat: {}", Seafolk.afloat);
            return Seafolk.afloat > 500;
        }).photo();
        step("only the sea").ticks(110).check(p -> {
            LOG.info("SMOKE gone: {}", Isle.plot(p));
            return Isle.fish(p).isRemoved() && p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(30), e -> true).isEmpty();
        });
        step("morning").ticks(70).server(p -> p.getServerWorld().setTimeOfDay(3 * 24000 + 500)).check(p -> {
            LOG.info("SMOKE morning: {}", Isle.plot(p));
            return Isle.fish(p).state() == IsleFish.RISES;
        }).photo();
        step("and the house is whole").ticks(60).check(p -> Isle.fish(p).state() == IsleFish.CALM && whole(p, HOME)).photo();
        step("home comes to me").ticks(190).server(p -> {
            p.getServerWorld().setBlockState(THERE.add(0, 1, -22), Blocks.OAK_PLANKS.getDefaultState());
            go(p, THERE.getX() + 0.5, SEA + 2, THERE.getZ() - 21.5, 0, 8);
        }).at(20, () -> remote(p -> toss(p, new ItemStack(Items.COD), new Vec3d(THERE.getX() + 2, SEA + 0.6, THERE.getZ() - 15)))).check(p -> {
            LOG.info("SMOKE call: {} said {}", Isle.plot(p), ShadowLogic.said);
            return Path.ISLE_CALL.in(data(p)) && Isle.fish(p).state() == IsleFish.CALM && p.getServerWorld().getBlockState(HOME).isOf(Blocks.WATER);
        }).photo();
        step("with everything on it").ticks(6).check(p -> {
            BlockPos c = BlockPos.ofFloored(Isle.fish(p).middle());
            return c.getSquaredDistance(HOME) > 900 && whole(p, c);
        });
        step("ticklish").ticks(30).server(p -> {
            BlockPos c = BlockPos.ofFloored(Isle.fish(p).middle());
            BlockPos at = top(p.getServerWorld(), c.getX() + 1, c.getZ() + 2);
            go(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 10);
            int n = 0;
            for (BlockPos b : BlockPos.iterate(c.add(-3, -3, -3), c.add(3, 0, 3))) if (n < 3 && p.getServerWorld().getBlockState(b).isOf(Isle.HIDE)) {
                p.interactionManager.tryBreakBlock(b.toImmutable());
                n++;
            }
        }).check(p -> {
            LOG.info("SMOKE tickled: {} said {}", Isle.plot(p), ShadowLogic.said);
            return Isle.fish(p).state() == IsleFish.WARNS;
        });
        step("with me on it").ticks(110).check(p -> {
            LOG.info("SMOKE with me: {} path {} at {}", Isle.plot(p), Path.ISLE_DIVE.in(data(p)), p.getY() - SEA);
            return Path.ISLE_DIVE.in(data(p)) && p.isTouchingWater() && p.isAlive();
        }).photo();
        step("no more islets").ticks(4).server(Isle::forget).check(p -> Isle.fish(p) == null);
    }

    /** Гравець на сервері, коли питає клієнт. */
    private ServerPlayerEntity server() {
        return mc.getServer().getPlayerManager().getPlayerList().get(0);
    }

    // ---- Водолаз ----

    private void dives(ServerPlayerEntity p, double z) {
        sturdy(p);
        glim(p, 9);
        foe = Diver.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), new Vec3d(FX + 3, GROUND, FZ + z + 15), 30);
        copper().still(4000);
    }

    private boolean chop;

    private void cuts(ServerPlayerEntity p) {
        var l = copper().link(4);
        if (l != null) l.damage(p.getDamageSources().playerAttack(p), 500);
    }

    private void diver() {
        scene("something in the sea", 30, 18000, p -> {
            sturdy(p);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) p.getServerWorld().setBlockState(new BlockPos(SX - 16 + x, SEA + 1, SZ + z), Blocks.SANDSTONE.getDefaultState());
            go(p, SX - 15.5, SEA + 2, SZ + 0.5, -90, 20);
        });
        step("it comes out").ticks(50).server(p -> foe = Diver.comes(p, 30)).each(this::bleed, () -> eye(foe, 1.5)).check(p -> {
            LOG.info("SMOKE diver: {}", foe == null ? null : copper().plot() + " at " + foe.getPos() + " deep " + copper().deep());
            return foe != null && foe.isAlive() && copper().link(0) != null && copper().link(6) != null && foe.isTouchingWater();
        });
        scene("copper on the shore", 30, 18000, p -> dives(p, 6));
        step("an eye behind the glass").ticks(30).each(this::bleed, () -> eye(foe, 1.9)).check(p -> {
            LOG.info("SMOKE hose: {} links {}", copper().plot(), copper().link(3) == null ? null : copper().link(3).getPos());
            return ShadowLogic.said.equals("diver_near") && copper().link(6) != null;
        }).photo();
        String[] names = {"anchor", "stomp", "steam", "lash", "geyser"};
        double[] far = {8, 3, 4, 4, 7};
        for (int i = 0; i < 5; i++) {
            int k = i;
            scene("the diver, " + names[k], 30, 18000, p -> dives(p, far[k]));
            step("it thinks of " + names[k]).ticks(16).server(p -> {
                if (k == Diver.LASH) { // біля самого шланга
                    Vec3d l = copper().link(5).getPos();
                    go(p, l.x + 0.6, GROUND, l.z, 0, 0);
                }
            }).each(this::bleed, () -> eye(foe, 1.5));
            step("the diver does " + names[k]).ticks(90).server(p -> {
                lost = 0;
                copper().wish(k);
            }).each(this::bleed, () -> eye(foe, 1.5)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE diver {}: hurt {} {}", names[k], lost, copper().plot());
                return lost > 0;
            }).photo();
        }
        scene("cut the hose", 30, 18000, p -> dives(p, 5));
        step("copper is hard").ticks(16).server(p -> {
            was = foe.getHealth();
            foe.damage(p.getDamageSources().playerAttack(p), 20);
        }).each(this::bleed, () -> eye(foe, 1.5)).check(p -> {
            LOG.info("SMOKE hard: {}", was - foe.getHealth());
            return was - foe.getHealth() < 7;
        });
        step("it whistles").ticks(20).server(this::cuts).each(this::bleed, () -> eye(foe, 1.5)).check(p -> {
            LOG.info("SMOKE cut: {} left {}", copper().plot(), copper().cut());
            return copper().state() == Diver.BLOWS && copper().cut() == 4;
        }).photo();
        step("it chokes").ticks(60).each(this::bleed, () -> eye(foe, 1.2)).until(p -> copper().state() == Diver.GASPS).check(p -> copper().state() == Diver.GASPS);
        step("now it hurts").ticks(20).server(p -> {
            was = foe.getHealth();
            foe.timeUntilRegen = 0;
            foe.damage(p.getDamageSources().playerAttack(p), 20);
        }).each(this::bleed, () -> eye(foe, 1.2)).check(p -> {
            LOG.info("SMOKE soft: {}", was - foe.getHealth());
            return was - foe.getHealth() > 15;
        }).photo();
        step("back to its breath").ticks(400).each(this::bleed, () -> eye(foe, 1.5)).until(p -> copper().state() == Diver.FED).check(p -> {
            LOG.info("SMOKE plugged: {} said {}", copper().plot(), ShadowLogic.said);
            return copper().state() == Diver.FED && copper().cut() == 7;
        });
        for (int i = 0; i < 2; i++) {
            int k = i;
            step("cut again " + k).ticks(k == 0 ? 420 : 200).server(p -> {
                began = -1;
                chop = true;
            }).each(p -> {
                bleed(p);
                if (chop && copper().state() == Diver.FED && copper().link(4) != null) { // шланг знову на місці
                    cuts(p);
                    chop = false;
                }
            }, () -> eye(foe, 1.5)).until(p -> !chop && beatsOf(p) > 10 && copper().state() == (k == 0 ? Diver.FED : Diver.EMPTY)).check(p -> copper().state() == (k == 0 ? Diver.FED : Diver.EMPTY));
        }
        step("what was inside").ticks(30).each(this::bleed, () -> eye(foe, 1.7)).check(p -> {
            LOG.info("SMOKE empty: {} said {}", copper().plot(), ShadowLogic.said);
            return ShadowLogic.said.equals("diver_empty");
        }).photo();
        step("the helmet is mine").ticks(30).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> Path.DIVER.in(data(p)) && (holds(p, Diver.HELMET) || !p.getServerWorld().getEntitiesByClass(ItemEntity.class, foe.getBoundingBox().expand(40), e -> e.getStack().isOf(Diver.HELMET)).isEmpty()));
        scene("a walk on the bottom", 30, 6000, p -> {
            sturdy(p);
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Diver.HELMET));
            go(p, SX + 8.5, GROUND + 1, SZ - 8.5, 0, 0);
        });
        step("on foot").ticks(90).client(() -> hold("w")).check(p -> {
            LOG.info("SMOKE bottom: air {} of {} night {} path {} went {}", p.getAir(), p.getMaxAir(), p.hasStatusEffect(StatusEffects.NIGHT_VISION), Path.DIVER_WALK.in(data(p)), p.getZ() - (SZ - 8.5));
            return p.getAir() == p.getMaxAir() && p.hasStatusEffect(StatusEffects.NIGHT_VISION) && Path.DIVER_WALK.in(data(p)) && p.getZ() - (SZ - 8.5) > 6;
        }).photo();
        step("me in copper").ticks(20).client(() -> {
            hold();
            view(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
        }).check(p -> true).photo();
        step("dry again").ticks(4).client(this::own).check(p -> true);
    }

    // ---- Дві голови ----

    private void twins(ServerPlayerEntity p, double z) {
        sturdy(p);
        glim(p, 9);
        foe = Twain.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30);
        foe.setYaw(180);
        foe.bodyYaw = foe.headYaw = 180;
        heads().still(4000);
    }

    /** Кинути голові: нуль - ліва. */
    private void gives(ServerPlayerEntity p, int head, ItemStack s) {
        Vec3d side = Vec3d.fromPolar(0, foe.bodyYaw + (head == 0 ? -90 : 90)).multiply(1.3);
        toss(p, s, foe.getPos().add(side).add(0, 0.2, 0)).age = 7;
    }

    private void twain() {
        scene("two on one body", 30, 18000, p -> twins(p, 7));
        step("they quarrel").ticks(150).each(this::bleed, () -> eye(foe, 3)).until(p -> heads().line(0) >= 0 && heads().line(1) >= 0).check(p -> {
            LOG.info("SMOKE twain: {} said {}", heads().plot(), ShadowLogic.said);
            return heads().line(0) >= 0 && heads().line(1) >= 0;
        }).photo();
        scene("a pie and a bun", 30, 18000, p -> twins(p, 5));
        step("the left one first").ticks(20).server(p -> gives(p, 0, new ItemStack(Items.PUMPKIN_PIE))).each(this::bleed, () -> eye(foe, 3)).check(p -> {
            LOG.info("SMOKE given: {}", heads().plot());
            return heads().has(0).isOf(Items.PUMPKIN_PIE);
        });
        step("and the right one").ticks(50).server(p -> {
            was = foe.getHealth();
            gives(p, 1, new ItemStack(Items.BREAD));
        }).each(this::bleed, () -> eye(foe, 3)).check(p -> {
            LOG.info("SMOKE bicker: {} lost {}", heads().plot(), was - foe.getHealth());
            return heads().state() == Twain.BICKERS && was - foe.getHealth() > 5 && Path.TWAIN_BICKER.in(data(p));
        }).photo();
        step("tired of it").ticks(200).each(this::bleed, () -> eye(foe, 3)).until(p -> heads().state() == Twain.FIGHTS).check(p -> heads().state() == Twain.FIGHTS && heads().has(0).isEmpty());
        scene("only one of them", 30, 18000, p -> twins(p, 5));
        step("nothing for the right").ticks(190).server(p -> gives(p, 0, new ItemStack(Items.APPLE))).each(this::bleed, () -> eye(foe, 3)).until(p -> heads().sulk() == 2).check(p -> {
            LOG.info("SMOKE sulk: {}", heads().plot());
            return heads().sulk() == 2 && Path.TWAIN_SULK.in(data(p));
        });
        step("its arm hangs").ticks(24).each(this::bleed, () -> eye(foe, 2.6)).check(p -> true).photo();
        scene("equal shares", 30, 18000, p -> twins(p, 6));
        step("they agree").ticks(30).server(p -> {
            gives(p, 0, new ItemStack(Items.COOKIE));
            gives(p, 1, new ItemStack(Items.COOKIE));
        }).each(this::bleed, () -> eye(foe, 2.6)).check(p -> {
            LOG.info("SMOKE agree: {}", heads().plot());
            return heads().state() == Twain.AGREES;
        }).photo();
        String[] names = {"club", "sweep", "rock", "scoop", "clap", "stamp", "butt"};
        double[] far = {4, 3.4, 8, 3, 5, 4, 8};
        for (int i = 0; i < 7; i++) {
            int k = i;
            scene("the heads, " + names[k], 30, 18000, p -> twins(p, far[k]));
            step("they think of " + names[k]).ticks(10).each(this::bleed, () -> eye(foe, 2.6));
            step("the heads do " + names[k]).ticks(90).server(p -> {
                lost = 0;
                heads().wish(k);
            }).each(this::bleed, () -> eye(foe, 2.4)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE twain {}: hurt {} {}", names[k], lost, heads().plot());
                return lost > 0;
            }).photo();
        }
        step("too far to care").ticks(50).server(p -> {
            number = heads().watched();
            go(p, FX + 400, GROUND, FZ, 0, 0);
        }).check(p -> {
            LOG.info("SMOKE bar: {} then {} removed {}", number, heads().watched(), foe.isRemoved());
            return number == 1 && heads().watched() == 0;
        }).clientCheck(() -> bars() == 0);
        scene("back to them", 30, 18000, p -> twins(p, 5));
        step("silence").ticks(30).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> Path.TWAIN.in(data(p)) && holds(p, Twain.APPLE));
        scene("an apple for two", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            one = mob(p, EntityType.ZOMBIE, FX - 1.5, FZ + 9);
            two = mob(p, EntityType.HUSK, FX + 1.5, FZ + 9);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Twain.APPLE));
        });
        step("share it yourselves").ticks(170).server(p -> {
            one.setAiDisabled(false);
            two.setAiDisabled(false);
        }).at(4, () -> eye(one, 0.8)).at(8, () -> click(1)).each(this::bleed, () -> eye(one, 1)).until(p -> one.getHealth() < one.getMaxHealth() && two.getHealth() < two.getMaxHealth()).check(p -> {
            LOG.info("SMOKE apple: {} {} targets {} {} path {}", one.getHealth(), two.getHealth(), one.getTarget(), two.getTarget(), Path.APPLE.in(data(p)));
            return one.getTarget() == two && two.getTarget() == one && Path.APPLE.in(data(p)) && one.getHealth() < one.getMaxHealth();
        }).photo();
    }

    // ---- Кузня на ногах ----

    private void rings(ServerPlayerEntity p, double z, int weapon) {
        sturdy(p);
        glim(p, 9);
        foe = Smithy.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30);
        foe.setYaw(180);
        foe.bodyYaw = foe.headYaw = 180;
        forge().arm(weapon);
        forge().still(4000);
    }

    private void smithy() {
        scene("ringing in the dark", 30, 18000, p -> rings(p, 6, Smithy.HAMMER));
        step("four legs and a grate").ticks(30).each(this::bleed, () -> eye(foe, 1.6)).check(p -> {
            LOG.info("SMOKE smithy: {} said {}", forge().plot(), ShadowLogic.said);
            return ShadowLogic.said.equals("smithy_near");
        }).photo();
        scene("it forges", 30, 18000, p -> rings(p, 9, Smithy.NONE));
        step("three blows").ticks(140).server(p -> lost = 0).each(this::bleed, () -> eye(foe, 1.3)).until(p -> forge().strikes() == 2).check(p -> forge().state() == Smithy.FORGES).photo();
        step("a weapon is ready").ticks(60).each(this::bleed, () -> eye(foe, 1.5)).until(p -> forge().weapon() > 0).check(p -> {
            LOG.info("SMOKE forged: {} said {}", forge().plot(), ShadowLogic.said);
            return forge().weapon() > 0 && ShadowLogic.said.startsWith("smithy_weapon");
        }).photo();
        String[] names = {"slash", "thrust", "spin", "maul", "coals", "bellows"};
        double[] far = {3.6, 6, 5, 3.6, 8, 4};
        for (int i = 0; i < 6; i++) {
            int k = i;
            scene("the forge, " + names[k], 30, 18000, p -> rings(p, far[k], k < 4 ? k + 1 : Smithy.HAMMER));
            step("it thinks of " + names[k]).ticks(10).each(this::bleed, () -> eye(foe, 1.5));
            step("the forge does " + names[k]).ticks(90).server(p -> {
                lost = 0;
                forge().wish(k);
            }).each(this::bleed, () -> eye(foe, 1.5)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE smithy {}: hurt {} {}", names[k], lost, forge().plot());
                return lost > 0;
            }).photo();
        }
        scene("not so fast", 30, 18000, p -> rings(p, 6, Smithy.NONE));
        step("it starts").ticks(100).each(this::bleed, () -> eye(foe, 1.3)).until(p -> forge().state() == Smithy.FORGES).check(p -> forge().state() == Smithy.FORGES);
        step("the iron cracks").ticks(10).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 60)).each(this::bleed, () -> eye(foe, 1.3)).check(p -> {
            LOG.info("SMOKE cracked: {} said {}", forge().plot(), ShadowLogic.said);
            return forge().state() == Smithy.WALKS && Path.SMITHY_CRACK.in(data(p)) && forge().weapon() == 0;
        }).photo();
        scene("a bucket of water", 30, 18000, p -> {
            rings(p, 2.8, Smithy.SWORD);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        });
        step("it hisses").ticks(30).at(3, () -> eye(foe, 1.2)).at(6, () -> click(1)).each(this::bleed, () -> eye(foe, 1.2)).check(p -> {
            LOG.info("SMOKE doused: {} hand {}", forge().plot(), p.getMainHandStack());
            return forge().state() == Smithy.DOUSED && p.getMainHandStack().isOf(Items.BUCKET) && Path.SMITHY_WATER.in(data(p));
        }).photo();
        scene("take mine", 30, 18000, p -> rings(p, 4, Smithy.SWORD));
        step("it swallows").ticks(30).server(p -> {
            ItemStack s = new ItemStack(Items.DIAMOND_SWORD);
            s.addEnchantment(p.getServerWorld().getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(Enchantments.SHARPNESS), 5);
            s.setDamage(900);
            toss(p, s, foe.getPos().add(0, 0.3, -1.4)).age = 5;
        }).each(this::bleed, () -> eye(foe, 1.5)).check(p -> {
            LOG.info("SMOKE gulp: {}", forge().plot());
            return forge().fed().isOf(Items.DIAMOND_SWORD) && Path.SMITHY_GEAR.in(data(p));
        }).photo();
        step("and gives it back").ticks(30).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> {
            ItemStack back = ItemStack.EMPTY;
            for (ItemEntity e : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(12), e -> e.getStack().isOf(Items.DIAMOND_SWORD))) back = e.getStack();
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(Items.DIAMOND_SWORD)) back = p.getInventory().getStack(i);
            int sharp = EnchantmentHelper.getLevel(p.getServerWorld().getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(Enchantments.SHARPNESS), back);
            LOG.info("SMOKE back: {} damage {} sharp {}", back, back.getDamage(), sharp);
            return !back.isEmpty() && back.getDamage() == 0 && sharp == 6 && Path.SMITHY.in(data(p)) && holds(p, Smithy.MALLET);
        });
        scene("a traveling hammer", 30, 6000, p -> {
            sturdy(p);
            ItemStack s = new ItemStack(Items.IRON_PICKAXE);
            s.setDamage(200);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Smithy.MALLET));
            p.setStackInHand(Hand.OFF_HAND, s);
            p.getInventory().setStack(5, new ItemStack(Items.IRON_INGOT, 2));
        });
        step("it mends").ticks(20).at(3, () -> click(1)).check(p -> {
            LOG.info("SMOKE mended: {} iron {}", p.getOffHandStack().getDamage(), p.getInventory().getStack(5).getCount());
            return p.getOffHandStack().getDamage() < 130 && p.getInventory().getStack(5).getCount() == 1 && Path.MALLET.in(data(p));
        }).photo();
    }

    // ---- Плівки ----

    void seafarerFilms() {
        sea();
        step("eyes see in the dark").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        double dx = HOME.getX() - FX, dz = HOME.getZ() - FZ;
        film("fz-isle", 160, new double[]{dx + 27, 20, dz - 22, dx, 13, dz - 4, dx + 22, 17, dz - 30, dx, 13, dz - 8, 66}, 1500, p -> {
            firm(p);
            settle(p, HOME);
            BlockPos at = top(p.getServerWorld(), HOME.getX() + 1, HOME.getZ() + 2);
            go(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        }, () -> mc.player.setYaw(180)).at(40, () -> remote(p -> Isle.fish(p).spouts(p.getServerWorld())));
        film("fz-supper", 150, new double[]{dx + 6.4, 16, dz - 25.5, dx, 12.4, dz - 13, dx + 3.4, 15, dz - 24, dx, 12.4, dz - 13, 62}, 5000, p -> {
            firm(p);
            BlockPos at = top(p.getServerWorld(), HOME.getX() + 2, HOME.getZ() - 8);
            go(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.COD, 8));
        }, () -> gaze(Isle.fish(server()), 2, 0.3f)).at(40, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            Isle.fish(p).interact(p, Hand.MAIN_HAND);
        })).at(95, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            Isle.fish(p).interact(p, Hand.MAIN_HAND);
        }));
        film("fz-dive", 200, new double[]{dx + 30, 21, dz + 16, dx, 14, dz, dx + 26, 16, dz + 20, dx, 12, dz, 66}, 12900, p -> {
            firm(p);
            p.getServerWorld().setBlockState(HOME.add(2, 1, 21), Blocks.OAK_PLANKS.getDefaultState());
            go(p, HOME.getX() + 2.5, SEA + 2, HOME.getZ() + 21.5, 180, 8);
        }, () -> mc.player.setYaw(180)).at(50, () -> remote(Isle::dive));
        film("fz-rise", 190, new double[]{dx + 26, 16, dz + 20, dx, 12, dz, dx + 30, 21, dz + 12, dx, 15, dz, 66}, 500, p -> {
            firm(p);
            go(p, HOME.getX() + 2.5, SEA + 2, HOME.getZ() + 21.5, 180, 8);
        }, () -> mc.player.setYaw(180)).at(24, () -> remote(Isle::rise));
        film("fz-bottom", 150, new double[]{SX - FX + 14, 4.6, SZ - FZ - 8, SX - FX + 8, 1.8, SZ - FZ - 9, SX - FX + 13, 3.4, SZ - FZ + 12, SX - FX + 8, 2, SZ - FZ + 13, 62}, 6000, p -> {
            firm(p);
            reef(p.getServerWorld());
            Isle.forget(p);
            p.equipStack(EquipmentSlot.HEAD, new ItemStack(Diver.HELMET));
            go(p, SX + 8.5, GROUND + 1, SZ - 10.5, 0, 0);
        }, () -> mc.player.setYaw(0)).at(6, () -> hold("w")).at(146, this::hold);
        film("fz-diver", 200, new double[]{5.4, 1.9, -1.4, 0, 1.6, 4, 3, 1.9, 0.2, 0, 1.9, 4, 60}, 18000, p -> {
            firm(p);
            dives(p, 13);
        }, () -> {
            gaze(foe, 1.6, 0.3f);
            remote(this::bleed);
        });
        film("fz-copper", 340, new double[]{7.6, 2.8, -1.6, 0, 1.7, 3.6, 6.8, 2.5, -0.8, 0, 1.6, 4, 62}, 18000, p -> {
            firm(p);
            dives(p, 7);
        }, () -> {
            gaze(foe, 1.5, 0.3f);
            remote(this::bleed);
        }).at(8, () -> remote(p -> copper().wish(Diver.ANCHOR))).at(90, () -> remote(p -> copper().wish(Diver.STEAM))).at(165, () -> remote(p -> copper().wish(Diver.GEYSER))).at(255, () -> remote(p -> copper().wish(Diver.STOMP)));
        film("fz-hose", 330, new double[]{8.4, 3, -2.4, 0, 1.4, 5, 7.6, 2.4, -1, 0, 1.2, 5, 62}, 18000, p -> {
            firm(p);
            dives(p, 5);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        }, () -> {
            gaze(foe, 1.5, 0.3f);
            remote(this::bleed);
        }).at(26, () -> remote(this::cuts)).at(210, () -> remote(p -> {
            if (copper().state() != Diver.FED) return;
            cuts(p);
        }));
        film("fz-empty", 200, new double[]{4.8, 2, -0.9, 0, 1.6, 3, 3.9, 2, 0, 0, 1.8, 3, 60}, 18000, p -> {
            firm(p);
            dives(p, 4);
            copper().burst();
        }, () -> {
            gaze(foe, 1.7, 0.3f);
            remote(this::bleed);
        });
        film("fz-twain", 260, new double[]{6.4, 3, -2.2, 0, 2.7, 5, 4.4, 2.8, -0.6, 0, 3, 5, 62}, 18000, p -> {
            firm(p);
            twins(p, 10);
        }, () -> {
            gaze(foe, 3, 0.3f);
            remote(this::bleed);
        });
        film("fz-bicker", 260, new double[]{6, 3.2, -1.6, 0, 2.6, 5, 5, 3, -0.8, 0, 2.8, 5, 62}, 18000, p -> {
            firm(p);
            twins(p, 5);
        }, () -> {
            gaze(foe, 3, 0.3f);
            remote(this::bleed);
        }).at(14, () -> remote(p -> gives(p, 0, new ItemStack(Items.PUMPKIN_PIE)))).at(44, () -> remote(p -> gives(p, 1, new ItemStack(Items.BREAD))));
        film("fz-heads", 400, new double[]{9, 3.8, -2.6, 0, 2.4, 3.6, 8, 3.4, -1.8, 0, 2.4, 3.6, 66}, 18000, p -> {
            firm(p);
            twins(p, 6);
        }, () -> {
            gaze(foe, 2.6, 0.3f);
            remote(this::bleed);
        }).at(8, () -> remote(p -> heads().wish(Twain.CLUB))).at(80, () -> remote(p -> heads().wish(Twain.ROCK))).at(165, () -> remote(p -> heads().wish(Twain.CLAP))).at(235, () -> remote(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 3.2, 180, 0);
            heads().wish(Twain.SCOOP);
        })).at(310, () -> remote(p -> {
            foe.refreshPositionAndAngles(FX, GROUND, FZ + 9, 180, 0);
            go(p, FX, GROUND, FZ, 0, 0);
            heads().wish(Twain.BUTT);
        }));
        film("fz-apple", 170, new double[]{9, 3.4, -1, 0, 1, 4, 8, 3, 0, 0, 1, 4.4, 62}, 18000, p -> {
            firm(p);
            glim(p, 9);
            one = mob(p, EntityType.ZOMBIE, FX - 1.5, FZ + 8);
            two = mob(p, EntityType.HUSK, FX + 1.5, FZ + 8.4);
            foe = mob(p, EntityType.SKELETON, FX, FZ + 10);
            for (MobEntity m : new MobEntity[]{one, two, (MobEntity) foe}) m.setAiDisabled(false);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Twain.APPLE));
        }, () -> {
            gaze(one, 0.8, 0.4f);
            remote(this::bleed);
        }).at(10, () -> click(1));
        film("fz-forge", 230, new double[]{5.8, 2.4, -1.2, 0, 1.4, 4, 5, 2.1, -0.4, 0, 1.5, 4, 62}, 18000, p -> {
            firm(p);
            rings(p, 5, Smithy.NONE);
        }, () -> {
            gaze(foe, 1.4, 0.3f);
            remote(this::bleed);
        });
        film("fz-smithy", 400, new double[]{7.8, 3, -2.4, 0, 1.7, 3.2, 7, 2.7, -1.6, 0, 1.7, 3.2, 64}, 18000, p -> {
            firm(p);
            rings(p, 5.4, Smithy.SWORD);
        }, () -> {
            gaze(foe, 1.5, 0.3f);
            remote(this::bleed);
        }).at(8, () -> remote(p -> forge().wish(Smithy.SLASH))).at(74, () -> remote(p -> arms(p, Smithy.SPEAR, Smithy.THRUST, 7))).at(150, () -> remote(p -> arms(p, Smithy.CHAIN, Smithy.SPIN, 5))).at(235, () -> remote(p -> arms(p, Smithy.HAMMER, Smithy.MAUL, 4))).at(310, () -> remote(p -> arms(p, Smithy.HAMMER, Smithy.BELLOWS, 5)));
        film("fz-gulp", 220, new double[]{5, 2, -0.8, 0, 1.4, 4, 3.6, 1.8, 0.6, 0, 1.4, 4, 58}, 18000, p -> {
            firm(p);
            rings(p, 4.6, Smithy.HAMMER);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        }, () -> {
            gaze(foe, 1.5, 0.3f);
            remote(this::bleed);
        }).at(20, () -> remote(p -> {
            ItemStack s = new ItemStack(Items.DIAMOND_SWORD);
            s.setDamage(900);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            p.swingHand(Hand.MAIN_HAND, true);
            ItemEntity e = toss(p, s, p.getEyePos().add(0, -0.3, 0.6));
            e.setVelocity(0, 0.2, 0.32);
        })).at(130, () -> remote(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)));
        film("fz-doused", 140, new double[]{5, 2, -1, 0, 1.4, 3, 4, 1.8, 0, 0, 1.4, 3, 58}, 18000, p -> {
            firm(p);
            rings(p, 2.9, Smithy.SWORD);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        }, () -> {
            gaze(foe, 1.3, 0.4f);
            remote(this::bleed);
        }).at(24, () -> click(1));
    }

    /** Дно, на яке приємно дивитись: корали, трава й морські огірки, що світяться. */
    private static void reef(ServerWorld w) {
        net.minecraft.util.math.random.Random r = net.minecraft.util.math.random.Random.create(7);
        Block[] coral = {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK, Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK}, fan = {Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL, Blocks.FIRE_CORAL, Blocks.HORN_CORAL};
        for (int i = 0; i < 260; i++) {
            BlockPos b = new BlockPos(SX + 8 - 16 + r.nextInt(23), GROUND + 1, SZ - 14 + r.nextInt(46));
            if (Math.abs(b.getX() - SX - 8) < 2) continue;
            int k = r.nextInt(5);
            if (i % 5 == 0) {
                w.setBlockState(b, coral[k].getDefaultState(), 2);
                w.setBlockState(b.up(), fan[k].getDefaultState(), 2);
            } else if (i % 5 == 1) w.setBlockState(b, Blocks.SEA_PICKLE.getDefaultState().with(net.minecraft.block.SeaPickleBlock.PICKLES, 1 + k % 4), 2);
            else w.setBlockState(b, Blocks.SEAGRASS.getDefaultState(), 2);
        }
    }

    private void arms(ServerPlayerEntity p, int weapon, int trick, double z) {
        foe.refreshPositionAndAngles(FX, GROUND, FZ + z, 180, 0);
        go(p, FX, GROUND, FZ, 0, 0);
        forge().arm(weapon);
        forge().wish(trick);
    }
}
