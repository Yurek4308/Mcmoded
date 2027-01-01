package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
import ua.shadowself.Brolly;
import ua.shadowself.Limner;
import ua.shadowself.Lune;
import ua.shadowself.Omen;
import ua.shadowself.PaintedDoor;
import ua.shadowself.Path;
import ua.shadowself.Reckoner;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Uprain;
import ua.shadowself.Whistle;
import ua.shadowself.client.Figures;
import ua.shadowself.client.Heavens;
import ua.shadowself.client.Parasol;
import ua.shadowself.client.Scribes;

import java.util.List;
import java.util.function.Consumer;

/** 4.5.0: парасоля, свисток, Лічильник, Нічний маляр, місяць, що дивиться, і дощ угору. */
public class Skyward extends Winter {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile double start, peak;
    private volatile int most;
    private volatile Vec3d mark = Vec3d.ZERO;

    private Reckoner clerk() {
        return (Reckoner) foe;
    }

    private Limner painter() {
        return (Limner) foe;
    }

    void omens() {
        field("omens", 30);
        brolly();
        whistle();
        reckoner();
        limner();
        uprain();
        lune();
    }

    // ---- Парасоля ----

    private void brolly() {
        scene("noon without an umbrella", 30, 6000, p -> {
        }).check(p -> !ShadowLogic.isDark(p));
        step("a night over my head").ticks(30).server(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Brolly.ITEM))).client(() -> view(Perspective.THIRD_PERSON_BACK)).check(p -> {
            LOG.info("SMOKE umbrella: dark {} path {}", ShadowLogic.isDark(p), Path.BROLLY.in(data(p)));
            return ShadowLogic.isDark(p) && Path.BROLLY.in(data(p));
        }).clientCheck(() -> Parasol.mine() > 0.9f && Parasol.drawn > 0).photo();
        step("from the front").ticks(8).client(() -> view(Perspective.THIRD_PERSON_FRONT)).check(p -> true).photo();
        step("through my eyes").ticks(8).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setPitch(-10);
        }).check(p -> true).photo();
        step("look up under it").ticks(8).client(() -> mc.player.setPitch(-60)).check(p -> true).photo();
        scene("on a mountain", 30, 6000, p -> {
            p.setStackInHand(Hand.OFF_HAND, new ItemStack(Brolly.ITEM));
            go(p, FX, GROUND + 15, FZ - 20, 0, 10);
        }).ticks(4).client(() -> {
            own();
            hold("w");
        }).check(p -> true);
        step("the wind carries me").ticks(70).client(() -> {
            view(Perspective.THIRD_PERSON_BACK);
            hold("w");
        }).check(p -> {
            LOG.info("SMOKE glide: at {} health {}", p.getPos(), p.getHealth());
            return p.getY() > GROUND + 4 && p.getZ() > FZ - 10 && p.getHealth() == 20;
        }).photo();
        step("a soft landing").ticks(150).until(ServerPlayerEntity::isOnGround).check(p -> {
            LOG.info("SMOKE landed: at {} health {} path {}", p.getPos(), p.getHealth(), Path.BROLLY_FLY.in(data(p)));
            return (p.isOnGround() || p.getY() < GROUND + 4) && p.getHealth() == 20;
        });
        step("so that is flying").ticks(4).client(this::hold).check(p -> Path.BROLLY_FLY.in(data(p)));
        scene("a fire below", 30, 6000, p -> {
            p.getServerWorld().setBlockState(new BlockPos((int) FX, GROUND, (int) FZ), Blocks.CAMPFIRE.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Brolly.ITEM));
        });
        step("warm air lifts me").ticks(60).server(p -> {
            peak = -999;
            go(p, (int) FX + 0.5, GROUND + 4, (int) FZ + 0.5, 0, 60);
        }).each(p -> peak = Math.max(peak, p.getY()), null).check(p -> {
            LOG.info("SMOKE warm air: up to {}", peak - GROUND);
            return peak > GROUND + 7;
        }).photo();
        scene("without it I just fall", 30, 6000, p -> p.getInventory().clear());
    }

    // ---- Свисток ----

    private static ItemEntity drop(ServerPlayerEntity p, Item i, double x, double z) {
        ItemEntity e = new ItemEntity(p.getServerWorld(), x, GROUND + 0.1, z, new ItemStack(i), 0, 0, 0);
        e.setThrower(p);
        e.setPickupDelay(40);
        p.getServerWorld().spawnEntity(e);
        return e;
    }

    private void whistle() {
        scene("nobody comes", 30, 6000, p -> use(p, Whistle.ITEM)).check(p -> ShadowLogic.said.equals("whistle_none"));
        scene("things I lost", 30, 6000, p -> {
            Item[] all = {Items.DIAMOND_SWORD, Items.BREAD, Items.LEATHER_BOOTS, Items.APPLE};
            for (int i = 0; i < 4; i++) drop(p, all[i], FX - 3 + i * 2, FZ + 11);
            for (int i = 0; i < 9; i++) drop(p, List.of(Items.STICK, Items.BONE, Items.CLAY_BALL, Items.EGG, Items.FLINT, Items.FEATHER, Items.STRING, Items.PAPER, Items.BOOK).get(i), FX - 12 + i * 3, FZ + 14);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Whistle.ITEM));
            p.getItemCooldownManager().remove(Whistle.ITEM);
        });
        step("legs of their own").ticks(36).client(() -> click(1)).check(p -> {
            LOG.info("SMOKE whistle: {} follow, said {}", Whistle.follow(p), ShadowLogic.said);
            return Whistle.follow(p) >= 9 && ShadowLogic.said.equals("whistle_come");
        }).clientCheck(() -> Heavens.legs >= 9).photo();
        step("they come home").ticks(360).until(p -> Whistle.follow(p) == 0).check(p -> {
            LOG.info("SMOKE came: sword {} left {} path {}", holds(p, Items.DIAMOND_SWORD), Whistle.follow(p), Path.WHISTLE_ALL.in(data(p)));
            return holds(p, Items.DIAMOND_SWORD) && holds(p, Items.BOOK) && holds(p, Items.LEATHER_BOOTS) && Path.WHISTLE.in(data(p)) && Path.WHISTLE_ALL.in(data(p));
        });
        scene("I die with my things", 30, 6000, p -> {
            p.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.KEEP_INVENTORY).set(false, p.getServer());
            p.getInventory().insertStack(new ItemStack(Items.NETHERITE_AXE));
            p.getInventory().insertStack(new ItemStack(Items.CAKE));
        });
        step("dead").ticks(20).server(ServerPlayerEntity::kill).check(p -> true);
        again();
        step("far from that place").ticks(30).server(p -> {
            p.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.KEEP_INVENTORY).set(true, p.getServer());
            go(p, FX + 112, GROUND, FZ, 90, 0);
        }).check(p -> true);
        step("even from there").ticks(420).server(p -> use(p, Whistle.ITEM)).until(p -> holds(p, Items.NETHERITE_AXE) && holds(p, Items.CAKE)).check(p -> {
            LOG.info("SMOKE from far: axe {} cake {} said {}", holds(p, Items.NETHERITE_AXE), holds(p, Items.CAKE), ShadowLogic.said);
            return holds(p, Items.NETHERITE_AXE) && holds(p, Items.CAKE);
        });
    }

    // ---- Лічильник ----

    private void clerk(ServerPlayerEntity p, double z, int n) {
        sturdy(p);
        glim(p, 7);
        foe = Reckoner.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30, n);
        clerk().still(4000);
    }

    private void blow(ServerPlayerEntity p, float n) {
        p.swingHand(Hand.MAIN_HAND, true);
        foe.timeUntilRegen = 0;
        foe.damage(p.getDamageSources().playerAttack(p), n);
    }

    private void reckoner() {
        scene("a number above it", 30, 18000, p -> clerk(p, 4, 7));
        step("seven").ticks(20).each(this::bleed, () -> eye(foe, 1.9)).check(p -> clerk().left() == 7 && ShadowLogic.said.equals("reckoner_near")).clientCheck(() -> Figures.drawn > 0).photo();
        step("seven blows").ticks(70).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) % 8 == 2 && clerk().left() > 0) blow(p, beatsOf(p) < 12 ? 5000 : 1);
        }, () -> eye(foe, 1.9)).until(p -> clerk().zero() > 0).check(p -> {
            LOG.info("SMOKE reckoner: {} said {}", clerk().plot(), ShadowLogic.said);
            return clerk().left() == 0 && clerk().zero() > 0 && ShadowLogic.said.equals("reckoner_zero");
        }).photo();
        step("one too many").ticks(16).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) == 8) blow(p, 1);
        }, () -> eye(foe, 1.9)).check(p -> {
            LOG.info("SMOKE over: {} said {}", clerk().plot(), ShadowLogic.said);
            return clerk().left() == 9 && clerk().whole() == 9 && ShadowLogic.said.equals("reckoner_over");
        }).photo();
        scene("once more", 30, 18000, p -> clerk(p, 3.4, 4));
        step("and now exactly").ticks(150).server(p -> began = -1).each(p -> {
            bleed(p);
            if (beatsOf(p) % 8 == 2 && clerk().left() > 0 && clerk().zero() == 0) blow(p, 1);
        }, () -> eye(foe, 1.9)).until(p -> !foe.isAlive()).check(p -> {
            LOG.info("SMOKE exact: {} path {} {}", clerk().plot(), Path.RECKONER.in(data(p)), Path.RECKONER_EXACT.in(data(p)));
            return !foe.isAlive() && Path.RECKONER.in(data(p)) && Path.RECKONER_EXACT.in(data(p));
        });
        step("it leaves its abacus").ticks(30).check(p -> holds(p, Reckoner.ABACUS) || !p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(8), e -> e.getStack().isOf(Reckoner.ABACUS)).isEmpty()).photo();
        String[] names = {"pen", "ruler", "beads", "minus"};
        double[] far = {3.6, 2.4, 6, 5};
        for (int i = 0; i < 4; i++) {
            int k = i;
            scene("reckoner " + names[k], 30, 18000, p -> {
                clerk(p, far[k], 9);
                if (k == 3) blow(p, 1);
            });
            step("it does " + names[k]).ticks(90).server(p -> clerk().wish(k)).each(this::bleed, () -> eye(foe, 1.6)).until(p -> lost > 0).check(p -> {
                LOG.info("SMOKE reckoner {}: hurt {} {}", names[k], lost, clerk().plot());
                return lost > 0 && (k != 3 || clerk().left() == 10);
            }).photo();
            step("a moment after " + names[k]).ticks(5).each(this::bleed, () -> eye(foe, 1.6)).photo();
        }
        scene("I jump over the ruler", 30, 18000, p -> clerk(p, 2.4, 9));
        step("and it misses").ticks(44).server(p -> {
            began = -1;
            clerk().wish(Reckoner.RULER);
        }).each(this::bleed, () -> {
            eye(foe, 1.6);
            if (clerk().windup() == 5) hold("j");
        }).check(p -> {
            LOG.info("SMOKE over the ruler: hurt {}", lost);
            return lost == 0;
        });
        step("feet on the ground").ticks(6).client(this::hold).check(p -> true);
        scene("its abacus in my hand", 30, 18000, p -> {
            sturdy(p);
            glim(p, 9);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            p.setStackInHand(Hand.OFF_HAND, new ItemStack(Reckoner.ABACUS));
            foe = mob(p, EntityType.HUSK, FX, FZ + 2.6);
            ((MobEntity) foe).setAiDisabled(true);
            mob(p, EntityType.COW, FX + 3, FZ + 5).setAiDisabled(true);
            mob(p, EntityType.CREEPER, FX - 3, FZ + 5).setAiDisabled(true);
        });
        step("how many more").ticks(20).each(p -> {
        }, () -> eye(foe, 1.2)).check(p -> true).clientCheck(() -> {
            LOG.info("SMOKE abacus: {} numbers, {} blows for the husk", Figures.drawn, Figures.last);
            most = Figures.last;
            return Figures.drawn == 3 && Figures.last > 1;
        }).photo();
        step("it was telling the truth").ticks(150).server(p -> {
            began = -1;
            peak = 0;
        }).each(p -> {
            if (beatsOf(p) % 22 == 2 && foe.isAlive()) {
                p.attack(foe);
                peak++;
            }
        }, () -> eye(foe, 1.2)).until(p -> !foe.isAlive()).check(p -> {
            LOG.info("SMOKE abacus said {}, it took {}", most, peak);
            return Math.abs(peak - most) <= 1;
        });
    }

    // ---- Маляр ----

    /** Кам'яна стіна навпроти й ще одна за спиною. */
    private static void walls(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (int x = -6; x <= 6; x++) for (int y = 0; y < 4; y++) {
            w.setBlockState(new BlockPos((int) FX + x, GROUND + y, (int) FZ + 9), Blocks.STONE_BRICKS.getDefaultState());
            w.setBlockState(new BlockPos((int) FX + x, GROUND + y, (int) FZ - 8), Blocks.DARK_OAK_PLANKS.getDefaultState());
        }
    }

    private static final BlockPos AHEAD = new BlockPos((int) FX, GROUND, (int) FZ + 8), BEHIND = new BlockPos((int) FX, GROUND, (int) FZ - 7);

    private void paints(ServerPlayerEntity p, double z) {
        sturdy(p);
        glim(p, 8);
        walls(p);
        foe = Limner.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + z), 30);
        painter().still(4000);
    }

    private static List<PaintedDoor> doors(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(PaintedDoor.class, p.getBoundingBox().expand(40), d -> !d.isRemoved());
    }

    /** Намалювати двоє дверей пензлем: спереду й за спиною. */
    private static void brush(ServerPlayerEntity p, BlockPos foot, Direction side) {
        ItemStack s = new ItemStack(Limner.TOOL);
        p.setStackInHand(Hand.MAIN_HAND, s);
        BlockPos wall = foot.offset(side.getOpposite());
        s.useOnBlock(new net.minecraft.item.ItemUsageContext(p, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(wall).add(Vec3d.of(side.getVector()).multiply(0.5)), side, wall, false)));
    }

    private boolean crossed;

    private void limner() {
        scene("somebody paints", 30, 18000, p -> {
            paints(p, 6.4);
            painter().paints(AHEAD, Direction.NORTH);
        });
        step("a door on the wall").ticks(40).each(this::bleed, () -> eye(foe, 1.2)).until(p -> !doors(p).isEmpty()).check(p -> !doors(p).isEmpty()).photo();
        step("and it dries").ticks(30).server(p -> painter().still(4000)).each(this::bleed, () -> look(Vec3d.ofCenter(AHEAD).add(0, 0.6, 0))).clientCheck(() -> Scribes.doors > 0).photo();
        step("the other one").ticks(60).server(p -> {
            crossed = false;
            foe.requestTeleport(FX, GROUND, FZ - 5.5);
            painter().paints(BEHIND, Direction.SOUTH);
        }).until(p -> doors(p).size() >= 2).each(p -> {
            bleed(p);
            crossed |= foe.getZ() > FZ + 4;
        }, null).check(p -> {
            LOG.info("SMOKE doors: {} linked {}", doors(p).size(), doors(p).stream().filter(PaintedDoor::linked).count());
            return doors(p).size() == 2 && doors(p).stream().allMatch(PaintedDoor::linked);
        });
        step("it walks through").ticks(160).until(p -> crossed).each(p -> {
            bleed(p);
            crossed |= foe.getZ() > FZ + 4;
        }, () -> eye(foe, 1.2)).check(p -> {
            LOG.info("SMOKE through: {} at {}", painter().plot(), foe.getPos().subtract(FX, GROUND, FZ));
            return crossed;
        });
        scene("two doors of my own", 30, 6000, p -> {
            walls(p);
            brush(p, AHEAD, Direction.NORTH);
            p.getItemCooldownManager().remove(Limner.TOOL);
            brush(p, BEHIND, Direction.SOUTH);
            p.getInventory().clear();
            go(p, AHEAD.getX() + 0.5, GROUND, FZ + 6.4, 0, 20);
        });
        step("knock knock").ticks(16).client(() -> click(1)).each(null, () -> look(Vec3d.ofCenter(AHEAD).add(0, 0.9, 0.4))).check(p -> {
            LOG.info("SMOKE my doors: {} ajar {}", doors(p).size(), doors(p).stream().mapToInt(PaintedDoor::ajar).max().orElse(0));
            return doors(p).size() == 2 && doors(p).stream().anyMatch(d -> d.ajar() > 0);
        }).photo();
        step("in here, out there").ticks(50).client(() -> hold("w")).until(p -> p.getZ() < FZ).check(p -> {
            LOG.info("SMOKE I am at {} path {}", p.getPos().subtract(FX, GROUND, FZ), Path.LIMNER_DOOR.in(data(p)));
            return p.getZ() < FZ - 4 && Path.LIMNER_DOOR.in(data(p));
        });
        step("and out into the field").ticks(12).client(this::hold).check(p -> true).photo();
        step("water washes it off").ticks(40).server(p -> {
            go(p, BEHIND.getX() + 0.5, GROUND, FZ - 4.6, 180, 20);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            doors(p).stream().filter(d -> d.getZ() < FZ).findFirst().ifPresent(d -> d.interact(p, Hand.MAIN_HAND));
        }).each(null, () -> look(Vec3d.ofCenter(BEHIND).add(0, 0.6, -0.4))).check(p -> {
            LOG.info("SMOKE washed: {} left, hand {}", doors(p).size(), p.getMainHandStack());
            return doors(p).size() == 1 && p.getMainHandStack().isOf(Items.BUCKET);
        });
        scene("ugly wall", 30, 6000, p -> {
            BlockPos lone = new BlockPos((int) FX, GROUND, (int) FZ + 3);
            p.getServerWorld().setBlockState(lone, Blocks.STONE.getDefaultState());
            brush(p, lone.north(), Direction.NORTH);
        }).check(p -> ShadowLogic.said.equals("brush_wall"));
        String[] names = {"splash", "pit", "stroke", "fake"};
        double[] far = {3.2, 5, 4, 5};
        for (int i = 0; i < 4; i++) {
            int k = i;
            scene("painter " + names[k], 30, 18000, p -> paints(p, far[k]));
            step("it does " + names[k]).ticks(90).server(p -> painter().wish(k)).each(this::bleed, () -> eye(foe, 1.4)).until(p -> k == 3 ? count(p, Limner.class, 30) > 2 : lost > 0).check(p -> {
                LOG.info("SMOKE painter {}: hurt {} {} there are {}", names[k], lost, painter().plot(), count(p, Limner.class, 30));
                return k == 3 ? count(p, Limner.class, 30) > 2 : lost > 0;
            }).photo();
            step("a moment after " + names[k]).ticks(6).each(this::bleed, () -> eye(foe, 1.4)).photo();
        }
        scene("a bucket over its head", 30, 18000, p -> {
            paints(p, 2.4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        });
        step("the paint runs").ticks(16).server(p -> p.interact(foe, Hand.MAIN_HAND)).each(this::bleed, () -> eye(foe, 1.2)).check(p -> painter().state() == Limner.SOAKED && ShadowLogic.said.equals("limner_wet")).photo();
        step("no more painter").ticks(40).server(p -> foe.damage(p.getDamageSources().playerAttack(p), 9000)).each(this::bleed, null).check(p -> Path.LIMNER.in(data(p)) && (holds(p, Limner.TOOL) || !p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(8), e -> e.getStack().isOf(Limner.TOOL)).isEmpty()));
    }

    // ---- Дощ угору ----

    private void uprain() {
        scene("before the rain", 30, 6000, p -> {
            Omen.RAIN.begin(p.getServer());
            foe = mob(p, EntityType.COW, FX + 1, FZ + 4);
            ((MobEntity) foe).setAiDisabled(false);
        }).check(p -> Omen.RAIN.on(p.getServerWorld())).clientCheck(() -> Omen.RAIN.on(mc.world));
        step("it goes up").ticks(170).each(null, () -> mc.player.setPitch(-4)).check(p -> {
            LOG.info("SMOKE uprain: gravity {} cow {}", p.getAttributeValue(EntityAttributes.GENERIC_GRAVITY), foe.getY() - GROUND);
            return p.getAttributeValue(EntityAttributes.GENERIC_GRAVITY) < 0.04 && foe.getY() > GROUND + 0.8 && ShadowLogic.said.equals("uprain");
        }).clientCheck(() -> Heavens.streaks > 40).photo();
        step("higher than a house").ticks(60).server(p -> {
            peak = -999;
            p.setHealth(p.getMaxHealth());
        }).each(p -> peak = Math.max(peak, p.getY()), null).client(() -> hold("j")).check(p -> {
            LOG.info("SMOKE leap: {} path {} health {} of {}", peak - GROUND, Path.UPRAIN.in(data(p)), p.getHealth(), p.getMaxHealth());
            return peak > GROUND + 2.6 && Path.UPRAIN.in(data(p)) && p.getHealth() == p.getMaxHealth();
        });
        step("a cow in the sky").ticks(50).client(this::hold).each(p -> {
        }, () -> eye(foe, 0.7)).check(p -> foe.getY() > GROUND + 1.3).photo();
        step("high milk").ticks(6).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BUCKET));
            p.interact(foe, Hand.MAIN_HAND);
            CowEntity c = (CowEntity) foe;
            net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(p, p.getWorld(), Hand.MAIN_HAND, c, null);
        }).check(p -> true);
        step("rain in a bottle").ticks(12).server(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE))).at(4, () -> {
            mc.player.setPitch(-50);
            click(1);
        }).check(p -> {
            LOG.info("SMOKE bottle: {} path {} milk {}", holds(p, Uprain.BOTTLE), Path.UPRAIN_BOTTLE.in(data(p)), Path.UPRAIN_MILK.in(data(p)));
            return holds(p, Uprain.BOTTLE) && Path.UPRAIN_BOTTLE.in(data(p));
        });
        step("arrows forget to fall").ticks(20).server(p -> {
            ArrowEntity a = new ArrowEntity(p.getServerWorld(), FX + 4, GROUND + 2, FZ - 2, new ItemStack(Items.ARROW), null);
            a.setVelocity(0, 0, 1.2);
            p.getServerWorld().spawnEntity(a);
            mark = a.getPos();
            start = a.getId();
        }).check(p -> {
            net.minecraft.entity.Entity a = p.getServerWorld().getEntityById((int) start);
            LOG.info("SMOKE arrow: y {}", a == null ? null : a.getY() - GROUND);
            return a != null && a.getY() > GROUND + 1.1;
        });
        step("and it is over").ticks(40).server(p -> Omen.RAIN.stop(p.getServer())).check(p -> {
            LOG.info("SMOKE dry: gravity {} cow {}", p.getAttributeValue(EntityAttributes.GENERIC_GRAVITY), foe.getY() - GROUND);
            return p.getAttributeValue(EntityAttributes.GENERIC_GRAVITY) > 0.07 && !Uprain.light(foe);
        }).clientCheck(() -> !Omen.RAIN.on(mc.world) && Heavens.streaks == 0);
        scene("one sip", 30, 6000, p -> {
            sturdy(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Uprain.BOTTLE));
        });
        step("down it goes").ticks(50).each(null, () -> mc.options.useKey.setPressed(true)).until(p -> Uprain.light(p)).check(p -> Uprain.light(p) && p.getAttributeValue(EntityAttributes.GENERIC_GRAVITY) < 0.04);
        step("empty bottle").ticks(6).client(() -> mc.options.useKey.setPressed(false)).check(p -> true);
    }

    // ---- Місяць ----

    private void lune() {
        scene("the moon grows", 30, 14500, p -> {
            sturdy(p);
            Omen.MOON.begin(p.getServer());
        }).check(p -> Omen.MOON.on(p.getServerWorld()));
        step("it opens its eye").ticks(260).each(this::bleed, () -> {
            float a = mc.world.getSkyAngleRadians(1);
            look(mc.player.getEyePos().add(-Math.sin(a) * -40, Math.cos(a) * -40, 0));
        }).until(p -> Lune.marks(p) > 0).check(p -> {
            LOG.info("SMOKE moon: marks {} said {}", Lune.marks(p), ShadowLogic.said);
            return Lune.marks(p) == 1 && ShadowLogic.said.equals("lune_mark") && p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.GLOWING);
        }).clientCheck(() -> Heavens.eye).photo();
        step("its light burns").ticks(30).each(this::bleed, () -> mc.player.setPitch(20)).until(p -> lost > 0).check(p -> true).clientCheck(() -> Heavens.beams > 0).photo();
        step("under my own night").ticks(420).server(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Brolly.ITEM))).each(p -> {
            bleed(p);
            if (Lune.looks(p.getServerWorld())) most++;
        }, null).check(p -> {
            LOG.info("SMOKE hidden: marks {} looked {} ticks", Lune.marks(p), most);
            return Lune.marks(p) == 1 && most > 20;
        }).photo();
        step("a tear on the grass").ticks(500).each(p -> {
            bleed(p);
            List<ItemEntity> all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(24), e -> e.getStack().isOf(Lune.TEAR) && e.isOnGround());
            if (!all.isEmpty() && p.age % 10 == 0) go(p, all.get(0).getX(), GROUND, all.get(0).getZ(), 0, 30);
        }, null).until(p -> Lune.tears(p) > 0).check(p -> {
            LOG.info("SMOKE tears: {} {}", holds(p, Lune.TEAR), Lune.tears(p));
            return holds(p, Lune.TEAR) && Lune.tears(p) > 0;
        });
        step("it closes").ticks(20).server(p -> Omen.MOON.stop(p.getServer())).check(p -> ShadowLogic.said.equals("lune_over")).clientCheck(() -> !Omen.MOON.on(mc.world));
        scene("a broken tear", 30, 18000, p -> {
            sturdy(p);
            p.setHealth(100);
            foe = husk(p, FX + 2, FZ + 3);
            ((HuskEntity) foe).setAiDisabled(true);
        });
        step("moonlight on the ground").ticks(60).server(p -> {
            start = p.getHealth();
            use(p, Lune.TEAR);
        }).check(p -> {
            LOG.info("SMOKE pool: health {} -> {} husk glows {}", start, p.getHealth(), foe.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.GLOWING));
            return p.getHealth() > start + 3 && foe.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.GLOWING);
        }).clientCheck(() -> Heavens.beams > 0).photo();
        step("plain again").ticks(4).server(p -> {
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
        }).check(p -> true);
    }

    // ---- Плівки ----

    void omenFilms() {
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fo-umbrella", 120, new double[]{3.4, 1.2, 4.2, 0, 1.5, 0, 2.2, 0.5, 2.6, 0, 1.9, 0, 58}, 6000, p -> firm(p), () -> mc.player.setPitch(0)).at(24, () -> remote(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Brolly.ITEM))));
        film("fo-glide", 150, new double[]{9, 15, 4, 0, 13, 0, 10, 5, 46, 0, 3, 44, 62}, 6000, p -> {
            firm(p);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Brolly.ITEM));
            go(p, FX, GROUND + 14, FZ - 4, 0, 10);
        }, () -> {
            mc.player.setPitch(6);
            track = mc.player;
        }).at(4, () -> hold("w")).at(146, () -> {
            hold();
            track = null;
        });
        film("fo-whistle", 190, new double[]{5.6, 2.6, 7.6, 0, 0.6, 3.4, 4.4, 1.7, 3.6, 0, 0.5, 0.6, 60}, 6000, p -> {
            firm(p);
            Item[] all = {Items.DIAMOND_SWORD, Items.BREAD, Items.LEATHER_BOOTS, Items.APPLE, Items.GOLDEN_HELMET, Items.COOKIE, Items.BOOK, Items.BUCKET, Items.CLOCK};
            for (int i = 0; i < 9; i++) drop(p, all[i], FX - 5 + i * 1.2, FZ + 8 + 1.6 * Math.sin(i * 2.1));
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Whistle.ITEM));
            p.getItemCooldownManager().remove(Whistle.ITEM);
        }, () -> mc.player.setPitch(12)).at(16, () -> click(1));
        film("fo-clerk", 330, new double[]{7.6, 3, -1.2, 0, 1.7, 2, 6.8, 2.6, -1.8, 0, 1.7, 2, 60}, 18000, p -> {
            firm(p);
            glim(p, 9);
            foe = Reckoner.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 3.2), 30, 7);
            clerk().still(4000);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        }, () -> {
            gaze(foe, 1.6, 0.3f);
            remote(p -> {
                bleed(p);
                int b = beatsOf(p);
                if (b >= 24 && b % 14 == 2 && foe.isAlive() && clerk().left() > 0 && clerk().zero() == 0) blow(p, 1);
                else if (b >= 24 && b < 200 && clerk().zero() > 0 && clerk().zero() < Reckoner.HOLD - 14 && clerk().whole() == 7) blow(p, 1); // зайвий
            });
        });
        film("fo-pen", 220, new double[]{8, 3.6, -1, 0, 1.3, 2, 7.2, 3.2, -1.6, 0, 1.3, 2, 62}, 18000, p -> {
            firm(p);
            glim(p, 9);
            foe = Reckoner.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 4), 30, 12);
            clerk().still(4000);
        }, () -> {
            gaze(foe, 1.4, 0.3f);
            remote(this::bleed);
        }).at(10, () -> remote(p -> clerk().wish(Reckoner.PEN))).at(60, () -> remote(p -> clerk().wish(Reckoner.RULER))).at(112, () -> remote(p -> clerk().wish(Reckoner.BEADS))).at(164, () -> remote(p -> clerk().wish(Reckoner.MINUS)));
        film("fo-painter", 250, new double[]{6, 3, 1.4, 0, 1.2, 6, 5.4, 2.7, 0.6, 0, 1.2, 5, 64}, 18000, p -> {
            firm(p);
            paints(p, 6.4);
            go(p, FX, GROUND, FZ + 1, 0, 0);
        }, () -> {
            gaze(foe, 1.2, 0.12f);
            remote(this::bleed);
        }).at(10, () -> remote(p -> painter().paints(AHEAD, Direction.NORTH))).at(66, () -> remote(p -> {
            foe.requestTeleport(FX, GROUND, FZ - 5.5);
            painter().paints(BEHIND, Direction.SOUTH);
        })).at(400, () -> remote(p -> {
            foe.requestTeleport(FX + 0.6, GROUND, FZ + 5.6);
            p.requestTeleport(FX, GROUND, FZ - 3);
        }));
        film("fo-paint", 230, new double[]{8.4, 3.8, -1, 0, 1, 2, 7.6, 3.4, -1.4, 0, 1, 2, 62}, 18000, p -> {
            firm(p);
            paints(p, 4);
        }, () -> {
            gaze(foe, 1.2, 0.3f);
            remote(p -> {
                bleed(p);
                p.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS);
            });
        }).at(8, () -> remote(p -> painter().wish(Limner.SPLASH))).at(56, () -> remote(p -> painter().wish(Limner.STROKE))).at(106, () -> remote(p -> painter().wish(Limner.PIT))).at(168, () -> remote(p -> painter().wish(Limner.FAKE)));
        film("fo-wash", 130, new double[]{3.8, 2, 0.4, 0, 1.1, 2.6, 3.2, 1.7, 0.6, 0, 0.9, 2.6, 60}, 18000, p -> {
            firm(p);
            paints(p, 2.4);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        }, () -> {
            gaze(foe, 1.2, 0.3f);
            remote(this::bleed);
        }).at(24, () -> remote(p -> {
            p.swingHand(Hand.MAIN_HAND, true);
            p.interact(foe, Hand.MAIN_HAND);
        }));
        film("fo-door", 130, new double[]{3, 2.2, 3.4, 0.5, 1, 8, 2.4, 1.9, 4.4, 0.5, 1, 8, 62}, 6000, p -> {
            firm(p);
            walls(p);
            brush(p, AHEAD, Direction.NORTH);
            p.getItemCooldownManager().remove(Limner.TOOL);
            brush(p, BEHIND, Direction.SOUTH);
            p.getInventory().clear();
            go(p, AHEAD.getX() + 0.5, GROUND, FZ + 5.4, 0, 8);
        }, () -> {
            if (mc.player.getZ() > FZ) look(Vec3d.ofCenter(AHEAD).add(0, 0.9, 0.4));
        }).at(44, () -> click(1)).at(62, () -> hold("w")).at(110, this::hold);
        film("fo-uprain", 220, new double[]{7.4, 1.8, -4.4, 0, 2, 2, 6.4, 2.4, -5.4, 0, 2.4, 2, 68}, 6000, p -> {
            firm(p);
            Omen.RAIN.begin(p.getServer());
            for (int i = 0; i < 5; i++) {
                double x = FX - 5 + i * 2.3, z = FZ + 4 + 2 * Math.sin(i * 2.4);
                if (i == 3) mob(p, EntityType.PIG, x, z);
                else if (i == 4) mob(p, EntityType.SHEEP, x, z);
                else mob(p, EntityType.COW, x, z);
                p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(20), MobEntity::isAiDisabled).forEach(m -> m.setAiDisabled(false));
            }
        }, () -> mc.player.setPitch(-6)).at(150, () -> hold("j")).at(214, this::hold);
        step("dry").ticks(10).server(p -> Omen.RAIN.stop(p.getServer())).check(p -> true);
        film("fo-moon", 260, new double[]{-5, 1.3, 0.7, 4, 5.2, 0, -5.6, 1.1, 0.7, 4, 5.6, 0, 70}, 15400, p -> {
            firm(p);
            Omen.MOON.begin(p.getServer());
        }, () -> {
            mc.player.setYaw(-90);
            mc.player.setPitch(-30);
            remote(this::bleed);
        });
        film("fo-beams", 200, new double[]{5.6, 3.6, -5, 0, 1.4, 1, 5, 3.2, -4.6, 0, 1.4, 1, 66}, 15400, p -> {
            firm(p);
            glim(p, 7);
        }, () -> remote(p -> {
            bleed(p);
            if (Lune.marks(p) < 4 && p.age % 3 == 0) p.getServerWorld().setTimeOfDay(15400);
        }));
        step("moonset").ticks(10).server(p -> Omen.MOON.stop(p.getServer())).check(p -> true);
        film("fo-tear", 130, new double[]{6, 3.4, -4, 0, 0.6, 1, 5.2, 2.8, -4.2, 0, 0.6, 1, 62}, 18000, p -> {
            firm(p);
            p.setHealth(90);
            for (int i = 0; i < 3; i++) husk(p, FX - 2.6 + 2.6 * i, FZ + 3.4).setAiDisabled(i != 1);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Lune.TEAR));
            p.getItemCooldownManager().remove(Lune.TEAR);
        }, () -> mc.player.setPitch(24)).at(20, () -> click(1));
    }
}
