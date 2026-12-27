package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssRealm;
import ua.shadowself.Angling;
import ua.shadowself.Carry;
import ua.shadowself.Dreams;
import ua.shadowself.InkBobber;
import ua.shadowself.Kennel;
import ua.shadowself.Lore;
import ua.shadowself.Net;
import ua.shadowself.Odd;
import ua.shadowself.OddShadow;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Words;
import ua.shadowself.client.Beam;
import ua.shadowself.client.Options;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.Under;
import ua.shadowself.client.Voice;

import java.util.ArrayList;
import java.util.List;

/** 3.5.0: донеси мене, слово тіні, чужа тінь, сни, риболовля в калюжі, звуки. */
public class Dusk extends Kin {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    /** Чисте поле подалі від старих стін. */
    private static final double FX = 700.5, FZ = 0.5;
    private static final BlockPos BED = new BlockPos(700, GROUND, 18);
    private volatile Vec3d aim;
    private int clicks, most;
    private long clock;
    private String heard = "";

    private static boolean did(ServerPlayerEntity p, Path s) {
        return s.in(data(p));
    }

    private void field(String name, int level) {
        ready(name, ShadowWeapon.SWORD, level, FX, FZ);
        step(name + ": a field").ticks(60).server(p -> {
            above = true;
            isle = null;
            p.changeGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            data(p).weapon = -1;
            data(p).energy = data(p).maxEnergy();
            data(p).level = level;
            p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20);
            p.setHealth(20);
            p.getHungerManager().setFoodLevel(20);
            go(p, FX, GROUND, FZ, 0, 10);
            p.getServerWorld().setTimeOfDay(6500);
            p.getServerWorld().setWeather(6000, 0, false, false);
            for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(60), e -> e instanceof LivingEntity || e instanceof ItemEntity)) e.discard();
        }).client(this::own);
    }

    private void word(String name, String said, java.util.function.Predicate<ServerPlayerEntity> then) {
        step("word: " + name).ticks(26).client(() -> mc.player.networkHandler.sendChatMessage(said)).each(p -> {
        }, () -> {
            if (!Voice.words().isEmpty()) heard = Voice.words();
        }).check(p -> {
            LOG.info("SMOKE said {} heard {}", said, heard);
            heard = "";
            return then.test(p);
        });
    }

    void dusk() {
        sounds();
        words();
        carry();
        odd();
        angling();
        dreams();
    }

    // ---- Звуки ----

    void sounds() {
        field("sounds", 30);
        step("every sound is there").ticks(5).clientCheck(() -> {
            int bad = 0, all = 0;
            for (SoundEvent s : Registries.SOUND_EVENT) {
                if (!s.getId().getNamespace().equals(ShadowSelf.ID)) continue;
                all++;
                var set = mc.getSoundManager().get(s.getId());
                for (int i = 0; i < 12; i++) {
                    if (set != null && set.getSound(Random.create(i * 31L)) != net.minecraft.client.sound.SoundManager.MISSING_SOUND) continue;
                    LOG.info("SMOKE no sound: {}", s.getId());
                    bad++;
                    break;
                }
            }
            LOG.info("SMOKE sounds: {} all, {} bad", all, bad);
            return bad == 0 && all > 40;
        });
        step("the page of options").ticks(20).client(() -> {
            ShadowScreen s = new ShadowScreen();
            mc.setScreen(s);
            s.open(8);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("listen to it all").ticks(20).client(() -> {
            float[] s = Options.ears(mc.getWindow().getScaledWidth());
            mc.currentScreen.mouseClicked(s[0], s[1], 0);
        }).clientCheck(() -> {
            LOG.info("SMOKE ear: {} {}", mc.currentScreen, mc.currentScreen instanceof Under u ? u.count() : -1);
            return mc.currentScreen instanceof Under u && u.count() > 40;
        }).photo();
        step("a loud one").ticks(20).client(() -> {
            mc.currentScreen.mouseClicked(mc.getWindow().getScaledWidth() / 2f - 20, 80, 0);
            for (SoundEvent s : Registries.SOUND_EVENT) if (s.getId().getNamespace().equals(ShadowSelf.ID)) mc.getSoundManager().play(PositionedSoundInstance.master(s, 1, 0.2f));
        }).check(p -> true);
        step("the path in full").ticks(20).client(() -> {
            ShadowScreen s = new ShadowScreen();
            mc.setScreen(s);
            s.open(6);
        }).check(p -> true).photo();
        step("close it").ticks(4).client(() -> mc.setScreen(null)).check(p -> true);
    }

    // ---- Слово тіні ----

    void words() {
        field("words", 30);
        word("hello", "Привіт!", p -> !did(p, Path.WORDS) && Lore.Page.WORDS.in(Lore.get(p).open));
        word("armor", "Броня", p -> data(p).has(ShadowData.ARMOR) && did(p, Path.WORDS));
        word("dagger", "дай кинджал", p -> data(p).weapon == ShadowWeapon.DAGGER.ordinal());
        step("things lie around").ticks(10).server(p -> {
            p.getInventory().clear();
            data(p).weapon = -1;
            for (int i = 0; i < 5; i++) {
                ItemEntity e = new ItemEntity(p.getServerWorld(), FX + 9 - i * 4, GROUND + 0.2, FZ + 8, new ItemStack(Items.APPLE), 0, 0, 0);
                e.setPickupDelay(6000);
                p.getServerWorld().spawnEntity(e);
            }
        }).check(p -> true);
        word("fetch", "принеси", p -> p.getInventory().count(Items.APPLE) == 5);
        step("a diamond below").ticks(4).server(p -> {
            data(p).energy = data(p).maxEnergy();
            p.getServerWorld().setBlockState(new BlockPos(694, GROUND - 4, 4), Blocks.DIAMOND_ORE.getDefaultState());
        }).check(p -> true);
        step("find diamonds").ticks(24).client(() -> mc.player.networkHandler.sendChatMessage("шукай алмази")).clientCheck(() -> {
            LOG.info("SMOKE find: {}", Voice.words());
            return Voice.words().startsWith("Є,");
        }).photo();
        word("a lesson", "гайда це скакун", p -> data(p).steed == null);
        word("the lesson learnt", "Гайда!", p -> data(p).steed != null);
        step("off the horse").ticks(30).server(p -> {
            if (data(p).steed != null) data(p).steed.melt();
            p.stopRiding();
        }).check(p -> true);
        word("not for her", "у мене є меч і це добре", p -> data(p).weapon < 0);
        word("too early", "гайда це крила", p -> true);
        step("small").ticks(2).server(p -> data(p).level = 2).check(p -> true);
        word("wings of the small", "крила", p -> !data(p).has(ShadowData.WINGS));
        step("all the talk").ticks(30).server(p -> {
            data(p).level = 30;
            for (String s : new String[]{"як ти", "хто ти", "дякую", "вибач", "люблю тебе", "добраніч", "я боюсь", "нудно", "жарт", "котра година", "де дім", "де я", "хто тут", "мовчи", "слова", "тінь, абракадабра", "чекай", "до мене", "how are you", "what time is it", "where am i"})
                if (!Words.hear(p, s)) LOG.info("SMOKE FAIL deaf to {}", s);
            if (Words.hear(p, "ходімо копати") || Words.hear(p, "стій, не туди")) LOG.info("SMOKE FAIL hears too much");
        }).clientCheck(() -> !Voice.words().isEmpty()).photo();
    }

    // ---- Донеси мене ----

    private void bed(ServerWorld w) {
        var s = Blocks.RED_BED.getDefaultState().with(net.minecraft.block.BedBlock.FACING, Direction.SOUTH);
        w.setBlockState(BED, s);
        w.setBlockState(BED.south(), s.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD));
    }

    private void walk() {
        Vec3d to = aim;
        if (to == null) return;
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-(to.x - mc.player.getX()), to.z - mc.player.getZ())));
        mc.player.setPitch(12);
        hold("wr");
    }

    void carry() {
        field("carry", 20);
        step("a deadly blow").ticks(24).server(p -> {
            Carry.off = false;
            Carry.rested(p);
            bed(p.getServerWorld());
            p.setHealth(3);
            MobEntity z = EntityType.HUSK.create(p.getServerWorld());
            z.refreshPositionAndAngles(FX + 1.4, GROUND, FZ, 90, 0);
            p.getServerWorld().spawnEntity(z);
            p.damage(p.getDamageSources().mobAttack(z), 40);
        }).client(() -> {
            aside(-50, 14, 4.6f, 0.6f);
        }).check(p -> {
            LOG.info("SMOKE carry: alive {}, run {}, flags {}, to {}", p.isAlive(), Carry.of(p) != null, data(p).flags, Carry.of(p) == null ? null : Carry.of(p).to);
            return p.isAlive() && Carry.of(p) != null && Carry.spirit(p) && Carry.of(p).kind == Net.Quest.CARRY_BED && Carry.of(p).body != null;
        }).clientCheck(() -> Beam.kind() == Net.Quest.CARRY_BED).photo();
        step("drag it").ticks(900).server(p -> {
            aim = Carry.of(p) == null ? null : Carry.of(p).to;
            most = 0;
        }).client(() -> mc.options.hudHidden = false).at(50, () -> remote(p -> LOG.info("SMOKE body at {}, me at {}", Carry.of(p) == null ? null : Carry.of(p).body.getPos(), p.getPos()))).each(p -> {
            if (Carry.of(p) != null && Carry.of(p).body != null) most = Math.max(most, (int) (Carry.of(p).body.distanceTo(p) * 10));
        }, this::walk).until(p -> Carry.of(p) == null).check(p -> {
            LOG.info("SMOKE carried: alive {}, health {}, at {}, rope {}", p.isAlive(), p.getHealth(), p.getPos(), most / 10f);
            return p.isAlive() && p.getHealth() >= 8 && p.squaredDistanceTo(Vec3d.ofCenter(BED)) < 16 && did(p, Path.CARRY) && Lore.Page.CARRY.in(Lore.get(p).open) && !Carry.spirit(p) && most < 90;
        }).photo();
        step("half way there").ticks(6).client(this::hold).check(p -> !Carry.ready(p));
        step("not twice a day").ticks(20).server(p -> {
            p.clearStatusEffects();
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().generic(), 999);
        }).check(p -> !p.isAlive());
        back();
        step("no light anywhere").ticks(20).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            Carry.rested(p);
            go(p, FX + 160, GROUND, FZ, 0, 0);
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().fall(), 999);
        }).check(p -> Carry.of(p) != null && Carry.of(p).kind == Net.Quest.CARRY_RAY && Carry.of(p).to.distanceTo(p.getPos()) > 9);
        step("the light of the ray").ticks(30).server(p -> {
            Vec3d to = Carry.of(p).to.subtract(p.getPos());
            go(p, p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 4);
        }).client(this::own).check(p -> true).photo();
        step("too late").ticks(60).server(p -> Carry.hurry(p, 12)).until(p -> !p.isAlive()).check(p -> !p.isAlive() && Carry.of(p) == null);
        back();
        step("a torch will do").ticks(700).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            Carry.rested(p);
            go(p, FX - 160, GROUND, FZ, 0, 0);
            p.getServerWorld().setBlockState(new BlockPos((int) FX - 160, GROUND, 14), Blocks.TORCH.getDefaultState());
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().generic(), 999);
            aim = Carry.of(p) == null ? null : Carry.of(p).to;
            LOG.info("SMOKE torch: {} {}", Carry.of(p) == null ? -1 : Carry.of(p).kind, aim);
        }).each(p -> {
        }, this::walk).until(p -> Carry.of(p) == null).check(p -> p.isAlive() && p.getZ() > 9);
        step("rest").ticks(4).client(this::hold).server(p -> Carry.off = true).check(p -> true);
    }

    private void back() {
        step("respawn at dusk").ticks(90).client(() -> {
            hold();
            mc.player.requestRespawn();
            mc.setScreen(null);
        }).check(ServerPlayerEntity::isAlive);
    }

    // ---- Чужа тінь ----

    private <T extends MobEntity> T mob(ServerPlayerEntity p, EntityType<T> t, double x, double z) {
        T m = t.create(p.getServerWorld());
        m.refreshPositionAndAngles(x, GROUND, z, 150, 0);
        m.setAiDisabled(true);
        m.setPersistent();
        p.getServerWorld().spawnEntity(m);
        return m;
    }

    private void cast(OddShadow.Kind k, EntityType<? extends MobEntity> who) {
        String id = k.id();
        step("odd " + id).ticks(50).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.clearStatusEffects();
            for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(80), e -> e instanceof LivingEntity)) e.discard();
            p.getServerWorld().setTimeOfDay(3200);
            data(p).level = 30;
            go(p, FX + 3, GROUND, FZ - 6.5, 25, 26);
            Vec3d at = who == null ? new Vec3d(FX - 24.5, GROUND, FZ) : new Vec3d(FX + 1.5, GROUND, FZ);
            if (who == null) go(p, FX - 23, GROUND, FZ - 6.5, 25, 26);
            if (who == null) {
                for (int y = 0; y < 5; y++) p.getServerWorld().setBlockState(BlockPos.ofFloored(at.x, GROUND + y, at.z), Blocks.OAK_LOG.getDefaultState());
                for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(at).add(-2, 4, -2), BlockPos.ofFloored(at).add(2, 6, 2))) if (p.getServerWorld().getBlockState(b).isAir()) p.getServerWorld().setBlockState(b, Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
            }
            Odd.test(p, k, who == null ? null : mob(p, who, at.x, at.z), at);
        }).client(this::own).check(p -> Odd.shadow(p) != null && !Odd.shadow(p).isRemoved()).photo();
        step("touch " + id).ticks(40).server(p -> {
            OddShadow s = Odd.shadow(p);
            Vec3d on = s.getPos().add(Vec3d.fromPolar(0, s.lie(1)[0]).multiply(1.6));
            go(p, on.x, GROUND, on.z, 0, 20);
        }).client(() -> hold("c")).until(p -> Odd.state(p).contains("begun")).check(p -> {
            LOG.info("SMOKE odd: {}, alive {}", Odd.state(p), p.isAlive());
            return Odd.state(p).contains("begun");
        });
    }

    void odd() {
        field("odd", 30);
        step("no steps yet").ticks(2).server(p -> Odd.hurry(p, 0)).check(p -> Odd.done(p) == 0);

        cast(OddShadow.Kind.DRAGON, EntityType.CHICKEN);
        step("on the back of a dragon").ticks(60).client(() -> {
            hold();
            aside(150, 12, 9, 0.5f);
        }).each(p -> aim = Odd.aim(p), this::fly).check(p -> p.getVehicle() instanceof OddShadow && p.getY() > GROUND + 6).photo();
        step("sparks").ticks(1000).client(this::own).each(p -> aim = Odd.aim(p), this::fly).until(p -> !Odd.state(p).startsWith("DRAGON")).check(p -> {
            LOG.info("SMOKE flight: done {}, at {}, riding {}", Odd.done(p), p.getPos(), p.getVehicle());
            return (Odd.done(p) & 1 << OddShadow.Kind.DRAGON.ordinal()) != 0 && p.getVehicle() == null && did(p, Path.ODD) && Lore.Page.ODD.in(Lore.get(p).open);
        });

        cast(OddShadow.Kind.MAN, null);
        step("follow the man").ticks(900).client(this::hold).at(60, () -> remote(p -> LOG.info("SMOKE man: {} goes to {}", Odd.shadow(p) == null ? null : Odd.shadow(p).getPos(), Odd.aim(p)))).each(p -> {
            OddShadow s = Odd.shadow(p);
            if (s != null && p.age % 12 == 0 && s.squaredDistanceTo(p) > 9 && s.state() == OddShadow.WALK) go(p, s.getX(), s.getY(), s.getZ() - 2, 0, 30);
        }, () -> {
        }).until(p -> chest(p) != null).check(p -> {
            BlockPos c = chest(p);
            LOG.info("SMOKE chest at {} with {}", c, c != null && p.getServerWorld().getBlockEntity(c) instanceof ChestBlockEntity e ? e.count(Items.AIR) : -1);
            return c != null && p.getServerWorld().getBlockEntity(c) instanceof ChestBlockEntity e && !e.isEmpty();
        }).photo();
        step("dig it up").ticks(40).server(p -> {
            if (p.getServerWorld().getBlockEntity(chest(p)) instanceof ChestBlockEntity e) e.clear();
        }).until(p -> (Odd.done(p) & 2) != 0).check(p -> (Odd.done(p) & 2) != 0);

        cast(OddShadow.Kind.TOWER, EntityType.COW);
        step("the tower grows").ticks(70).client(() -> {
            hold();
            aside(40, 6, 16, 4);
        }).check(p -> {
            int n = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 14, GROUND, -14, (int) FX + 16, GROUND + 30, 14)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP)) n++;
            LOG.info("SMOKE tower: {} steps, top {}", n, Odd.aim(p));
            return n > 50;
        }).photo();
        step("the first steps").ticks(50).server(p -> {
            BlockPos low = null;
            for (BlockPos b : BlockPos.iterate((int) FX - 14, GROUND, -14, (int) FX + 16, GROUND, 14)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP) && p.getServerWorld().getBlockState(b).get(net.minecraft.block.SlabBlock.TYPE) == net.minecraft.block.enums.SlabType.BOTTOM && b.getX() > Odd.aim(p).x && b.getZ() < Odd.aim(p).z) low = b.toImmutable();
            LOG.info("SMOKE first step {}", low);
            if (low != null) go(p, low.getX() + 0.5, GROUND + 0.5, low.getZ() + 0.5, 0, 10);
        }).client(() -> {
            own();
            hold("w");
        }).until(p -> p.getY() > GROUND + 1.4).check(p -> p.getY() > GROUND + 1.4);
        step("at the top").ticks(60).client(this::hold).server(p -> {
            Vec3d t = Odd.aim(p);
            go(p, t.x + 0.6, t.y - 0.2, t.z, 90, 20);
        }).until(p -> (Odd.done(p) & 4) != 0).check(p -> (Odd.done(p) & 4) != 0).photo();
        step("it melts").ticks(1100).server(p -> p.getServer().getTickManager().setTickRate(100)).until(p -> {
            if (p.age % 20 != 0) return false;
            for (BlockPos b : BlockPos.iterate((int) FX - 14, GROUND, -14, (int) FX + 16, GROUND + 30, 14)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP)) return false;
            return true;
        }).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            int n = 0;
            for (BlockPos b : BlockPos.iterate((int) FX - 14, GROUND, -14, (int) FX + 16, GROUND + 30, 14)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP)) n++;
            return n == 0;
        });

        cast(OddShadow.Kind.WOLF, EntityType.SHEEP);
        step("the wolf").ticks(30).client(() -> {
            hold();
            follow(ua.shadowself.LooseShade.class, 0.8);
        }).server(this::tough).check(p -> !p.getServerWorld().getEntitiesByClass(ua.shadowself.LooseShade.class, p.getBoundingBox().expand(40), e -> true).isEmpty()).photo();
        step("the wolf is gone").ticks(60).server(p -> {
            for (var e : p.getServerWorld().getEntitiesByClass(ua.shadowself.LooseShade.class, p.getBoundingBox().expand(40), e -> true)) e.damage(p.getDamageSources().playerAttack(p), 9999);
        }).until(p -> (Odd.done(p) & 8) != 0).check(p -> (Odd.done(p) & 8) != 0);

        cast(OddShadow.Kind.CHILD, EntityType.VILLAGER);
        step("tag").ticks(500).client(this::hold).each(p -> {
            OddShadow s = Odd.shadow(p);
            if (s != null && p.age % 34 == 0) go(p, s.getX(), s.getY(), s.getZ(), 0, 40);
        }, () -> {
        }).until(p -> (Odd.done(p) & 16) != 0).check(p -> {
            LOG.info("SMOKE odd all: {}", Odd.done(p));
            return Odd.done(p) == 31 && did(p, Path.ALL_ODD);
        });

        step("one comes by itself").ticks(400).server(p -> {
            for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(80), e -> e instanceof LivingEntity)) e.discard();
            p.getServerWorld().setTimeOfDay(5000);
            go(p, FX, GROUND, FZ - 6, 0, 10);
            for (int i = 0; i < 4; i++) {
                MobEntity m = mob(p, EntityType.CHICKEN, FX - 9 + i * 6, FZ + 9);
                m.setAiDisabled(false);
            }
            p.setAttacker(null);
            Odd.off = false;
            Odd.hurry(p, 31);
        }).until(p -> Odd.shadow(p) != null).check(p -> {
            LOG.info("SMOKE by itself: {}", Odd.state(p));
            Odd.off = true;
            return Odd.shadow(p) != null;
        });
        step("off with it").ticks(20).server(p -> go(p, FX + 300, GROUND, FZ, 0, 0)).check(p -> Odd.shadow(p) == null || Odd.shadow(p).isRemoved());
    }

    private void fly() {
        Vec3d to = aim;
        if (to == null) return;
        Vec3d d = to.subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalLength())));
    }

    private static BlockPos chest(ServerPlayerEntity p) {
        Vec3d a = Odd.aim(p);
        if (a == null) return null;
        for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(a).add(0, -4, 0), BlockPos.ofFloored(a).add(0, 1, 0))) if (p.getServerWorld().getBlockState(b).isOf(Blocks.CHEST)) return b.toImmutable();
        return null;
    }

    // ---- Риболовля ----

    private void rod() {
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
    }

    void angling() {
        field("angling", 30);
        step("cast into yourself").ticks(30).server(p -> {
            p.getInventory().selectedSlot = 0;
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
            Angling.forget(p);
        }).client(() -> mc.player.setPitch(68)).at(12, this::rod).check(p -> Angling.of(p) != null && !Angling.of(p).isRemoved() && p.fishHook == null).photo();
        step("a bite").ticks(8).server(p -> Angling.of(p).test(Angling.Catch.INKLING)).check(p -> Angling.of(p).phase() == InkBobber.BITE).photo();
        step("pull").ticks(40).client(this::rod).until(p -> have(p, Angling.Catch.INKLING.item) > 0).check(p -> {
            LOG.info("SMOKE fish: {} inklings, {} kinds", have(p, Angling.Catch.INKLING.item), Angling.count(p));
            return have(p, Angling.Catch.INKLING.item) == 1 && Angling.count(p) == 1 && did(p, Path.ANGLE) && Lore.Page.ANGLE.in(Lore.get(p).open);
        });
        big("a strong one", Angling.Catch.NOONFISH);
        step("a careless one").ticks(200).client(() -> {
            clicks = 0;
            mc.player.setPitch(68);
        }).at(4, this::rod).at(20, () -> remote(p -> Angling.of(p).test(Angling.Catch.GLASS_PIKE))).at(24, this::rod).each(p -> {
        }, () -> {
            InkBobber b = bobber();
            if (b != null && b.phase() == InkBobber.FIGHT && mc.player.age % 9 == 0) rod();
        }).check(p -> {
            LOG.info("SMOKE careless: {} pikes, phase {}", have(p, Angling.Catch.GLASS_PIKE.item), Angling.of(p) == null ? -1 : Angling.of(p).phase());
            return have(p, Angling.Catch.GLASS_PIKE.item) == 0;
        });
        step("all twelve").ticks(60).server(p -> {
            p.getInventory().clear();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
            for (Angling.Catch c : Angling.Catch.values()) if (c != Angling.Catch.PULL) Angling.gain(p, c);
        }).check(p -> {
            LOG.info("SMOKE kinds: {} of {}", Angling.count(p), Angling.FISH);
            return Angling.count(p) == Angling.FISH && did(p, Path.ALL_FISH);
        });
        step("what lives here").ticks(4).server(p -> {
            int[] n = new int[Angling.Catch.values().length];
            for (int i = 0; i < 4000; i++) n[Angling.test(p, p.getRandom()).ordinal()]++;
            LOG.info("SMOKE often: {}", java.util.Arrays.toString(n));
        }).check(p -> true);
        step("fish in the bag").ticks(16).client(() -> mc.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(mc.player))).check(p -> true).photo();
        step("bag closed").ticks(4).client(() -> mc.player.closeHandledScreen()).check(p -> true);
    }

    private InkBobber bobber() {
        return mc.world.getEntitiesByClass(InkBobber.class, mc.player.getBoundingBox().expand(8), b -> b.phase() != InkBobber.GONE).stream().findFirst().orElse(null);
    }

    private void big(String name, Angling.Catch c) {
        step(name).ticks(500).client(() -> mc.player.setPitch(68)).at(4, () -> {
            if (bobber() == null) rod();
        }).at(20, () -> remote(p -> Angling.of(p).test(c))).each(p -> {
        }, () -> {
            InkBobber b = bobber();
            if (b != null && (b.phase() == InkBobber.BITE || b.phase() == InkBobber.TIRED) && ++clicks % 5 == 0) rod();
        }).until(p -> have(p, c.item) > 0).check(p -> {
            LOG.info("SMOKE big: {} x{}", c, have(p, c.item));
            return have(p, c.item) > 0;
        });
    }

    // ---- Сни ----

    void dreams() {
        field("dreams", 20);
        step("a day to remember").ticks(4).server(p -> {
            Dreams.get(p).what.clear();
            for (int i = 0; i < 3; i++) {
                MobEntity m = mob(p, EntityType.CREEPER, FX + 2, FZ + 2);
                m.damage(p.getDamageSources().playerAttack(p), 999);
            }
        }).check(p -> {
            LOG.info("SMOKE day: {}", Dreams.get(p).what);
            return Dreams.get(p).what.getOrDefault("bit:minecraft:creeper", 0) == 3;
        });
        step("asleep for real").ticks(260).server(p -> {
            for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(80), e -> e instanceof LivingEntity)) e.discard();
            bed(p.getServerWorld());
            p.getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(true, p.getServer());
            p.getServerWorld().setTimeOfDay(14000);
            clock = p.getServerWorld().getTimeOfDay();
            go(p, BED.getX() + 1.5, GROUND, BED.getZ() + 0.5, 90, 10);
            Dreams.off = false;
        }).at(10, () -> remote(p -> LOG.info("SMOKE to bed: {}", p.trySleep(BED.south())))).until(p -> !Dreams.state(p).equals("awake")).check(p -> {
            LOG.info("SMOKE dream: {}", Dreams.state(p));
            return Dreams.state(p).startsWith("GIANT") && Abyss.within(p) && p.interactionManager.getGameMode() == GameMode.ADVENTURE;
        });
        step("a creeper as big as a house").ticks(70).client(() -> {
            own();
            mc.player.setPitch(-10);
        }).each(p -> {
        }, () -> follow(net.minecraft.entity.mob.CreeperEntity.class, 5)).check(p -> Dreams.giant(p) != null && Dreams.giant(p).getHeight() > 6).photo();
        step("hit its heels").ticks(700).each(p -> {
            MobEntity g = Dreams.giant(p);
            if (g == null || g.isRemoved()) return;
            if (p.age % 9 == 0) g.damage(p.getDamageSources().playerAttack(p), 1);
            if (g.getHeight() < 1.5 && p.age % 14 == 0) p.teleport(p.getServerWorld(), g.getX(), g.getY(), g.getZ(), 0, 30);
        }, () -> {
        }).until(p -> !Abyss.within(p)).check(p -> {
            LOG.info("SMOKE after the giant: {} at {}, gunpowder {}, mode {}", Dreams.state(p), p.getPos(), have(p, Items.GUNPOWDER), p.interactionManager.getGameMode());
            return !Abyss.within(p) && have(p, Items.GUNPOWDER) == 6 && p.interactionManager.getGameMode() == GameMode.SURVIVAL && p.squaredDistanceTo(Vec3d.ofCenter(BED)) < 25 && did(p, Path.DREAM) && Lore.Page.DREAM.in(Lore.get(p).open);
        });
        step("and it is morning").ticks(40).check(p -> {
            LOG.info("SMOKE night: from {} to {}, day {}", clock, p.getServerWorld().getTimeOfDay(), p.getServerWorld().isDay());
            Dreams.off = true;
            p.getServer().getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, p.getServer());
            return p.getServerWorld().isDay() && p.getServerWorld().getTimeOfDay() > clock + 4000;
        });

        dream(Dreams.Dream.ORES, 60, () -> follow(ua.shadowself.DreamOre.class, 0.4));
        step("catch them").ticks(500).each(p -> {
            Vec3d g = Dreams.next(p);
            if (g != null && p.age % 10 == 0) p.teleport(p.getServerWorld(), g.x, g.y, g.z, 0, 30);
        }, () -> {
        }).until(p -> !Abyss.within(p)).check(p -> woke(p, true));

        dream(Dreams.Dream.RINGS, 70, () -> {
        });
        step("up through the rings").ticks(900).each(p -> aim = Dreams.next(p), () -> {
            Vec3d to = aim;
            if (to == null) return;
            Vec3d v = mc.player.getVelocity(), d = to.subtract(mc.player.getPos()).multiply(1, 0, 1);
            double k = Math.min(0.24, d.length() * 0.2) / Math.max(0.01, d.length());
            mc.player.setVelocity(d.x * k, v.y, d.z * k);
        }).until(p -> !Abyss.within(p)).check(p -> woke(p, true));

        dream(Dreams.Dream.CROWD, 50, () -> {
        });
        step("point at the wrong one").ticks(300).each(p -> {
            if (p.age % 30 == 0 && Dreams.wrong(p) != null) Dreams.point(p, Dreams.wrong(p));
        }, () -> {
        }).until(p -> !Abyss.within(p)).check(p -> woke(p, true));

        dream(Dreams.Dream.CHASE, 60, () -> mc.player.setYaw(0));
        step("the dark comes").ticks(45).client(() -> {
            mc.player.setYaw(170);
            mc.player.setPitch(4);
        }).check(p -> Abyss.within(p)).photo();
        step("to the bed").ticks(120).server(p -> {
            Vec3d g = Dreams.next(p);
            p.teleport(p.getServerWorld(), g.x, g.y + 0.2, g.z - 0.6, 0, 20);
        }).until(p -> !Abyss.within(p)).check(p -> woke(p, true));

        dream(Dreams.Dream.CHASE, 20, () -> {
        });
        step("too slow").ticks(400).until(p -> !Abyss.within(p)).check(p -> woke(p, false));
        dream(Dreams.Dream.RINGS, 20, () -> {
        });
        step("crouch to wake").ticks(160).each(p -> {
        }, () -> hold("c")).until(p -> !Abyss.within(p)).check(p -> woke(p, false));
        step("nothing left behind").ticks(20).client(this::hold).check(p -> {
            ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
            int n = 0;
            for (Entity e : w.iterateEntities()) if (Dreams.inside(e.getX(), e.getZ())) n++;
            LOG.info("SMOKE left of dreams: {}", n);
            return n == 0;
        });
    }

    private boolean woke(ServerPlayerEntity p, boolean good) {
        int xp = have(p, ua.shadowself.ModItems.ESSENCE);
        LOG.info("SMOKE woke: {} at {}, essence {}, mode {}", Dreams.state(p), p.getPos(), xp, p.interactionManager.getGameMode());
        return !Abyss.within(p) && p.interactionManager.getGameMode() == GameMode.SURVIVAL && xp > 0 == good && p.hasNoGravity() == false;
    }

    private void dream(Dreams.Dream k, int ticks, Runnable eyes) {
        step("dream " + k.id()).ticks(ticks).server(p -> {
            p.getInventory().clear();
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, FX, GROUND, FZ, 0, 0);
            Dreams.begin(p, k);
        }).client(() -> {
            own();
            hold();
        }).each(p -> {
        }, eyes).check(p -> {
            LOG.info("SMOKE dream {}: {} at {}", k, Dreams.state(p), p.getPos());
            return Dreams.state(p).startsWith(k.name()) && Abyss.within(p);
        }).photo();
    }

    // ---- Плівки ----

    /** Де ставити все для плівок: рівне поле з кількома деревами. */
    private void stage(ServerPlayerEntity p, float yaw) {
        above = true;
        isle = null;
        began = -1;
        clicks = 0;
        for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(90), e -> e instanceof LivingEntity || e instanceof OddShadow || e instanceof ItemEntity)) e.discard();
        p.clearStatusEffects();
        p.extinguish();
        if (p.hasVehicle()) p.stopRiding();
        if (data(p).steed != null) data(p).steed.discard();
        p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 1_000_000, 4, false, false, false));
        for (BlockPos b : BlockPos.iterate((int) FX - 16, GROUND, -16, (int) FX + 18, GROUND + 30, 16)) if (p.getServerWorld().getBlockState(b).isOf(AbyssBlocks.STEP)) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        data(p).level = 40;
        data(p).flags = 0;
        data(p).energy = data(p).maxEnergy();
        p.getServerWorld().setTimeOfDay(2600);
        p.getServerWorld().setWeather(9000, 0, false, false);
        go(p, FX, GROUND, FZ, yaw, 4);
    }

    private void tree(ServerWorld w, int x, int z) {
        for (int y = 0; y < 5; y++) w.setBlockState(new BlockPos(x, GROUND + y, z), Blocks.OAK_LOG.getDefaultState());
        for (BlockPos b : BlockPos.iterate(x - 2, GROUND + 3, z - 2, x + 2, GROUND + 6, z + 2))
            if (w.getBlockState(b).isAir() && Math.hypot(b.getX() - x, b.getZ() - z) < (b.getY() > GROUND + 4 ? 1.7 : 2.7)) w.setBlockState(b, Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
    }

    private void odd(String clip, int ticks, float[] cam, OddShadow.Kind k, EntityType<? extends MobEntity> who, Runnable eyes) {
        play(clip, ticks, cam, p -> {
            stage(p, 90);
            p.getServerWorld().setTimeOfDay(k == OddShadow.Kind.TOWER ? 1800 : 3000);
            Vec3d at = new Vec3d(who == null ? 676.5 : FX + 3.2, GROUND, FZ + 0.6);
            if (who == null) go(p, 672.5, GROUND, FZ - 1.6, 90, 4);
            Odd.test(p, k, who == null ? null : mob(p, who, at.x, at.z), at);
        }, p -> {
        }, eyes).at(46, () -> remote(Odd::touch)).each(p -> {
            aim = Odd.shadow(p) == null ? null : k == OddShadow.Kind.DRAGON ? Odd.aim(p) : Odd.shadow(p).getPos();
            if (k == OddShadow.Kind.WOLF) for (var e : p.getServerWorld().getEntitiesByClass(ua.shadowself.LooseShade.class, p.getBoundingBox().expand(30), e -> true)) aim = e.getPos();
        }, eyes);
    }

    private void face(double up, String keys, double near) {
        Vec3d to = aim;
        if (to == null) return;
        Vec3d d = to.add(0, up, 0).subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalLength()));
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * 0.3f);
        mc.player.setPitch(MathHelper.lerp(0.3f, mc.player.getPitch(), pitch));
        hold(d.horizontalLength() > near ? keys : "");
    }

    private void sleep(String clip, Dreams.Dream k, int ticks, float[] cam, java.util.function.Consumer<ServerPlayerEntity> each, Runnable eyes) {
        play(clip, ticks, cam, p -> {
            stage(p, 0);
            Dreams.off = false;
            if (k == Dreams.Dream.GIANT) Dreams.get(p).what.put("bit:minecraft:creeper", 9);
            Dreams.begin(p, k);
        }, p -> {
        }, eyes).each(each, eyes);
        step("awake after " + clip).ticks(80).server(p -> p.getServer().getTickManager().setTickRate(20)).client(() -> {
            own();
            hold("c");
        }).until(p -> !Abyss.within(p)).check(p -> !Abyss.within(p));
    }

    private long began;

    /** Скільки тіків минуло від початку цієї плівки. */
    private int beatsOf(ServerPlayerEntity p) {
        long t = p.getServer().getTicks();
        if (began < 0) began = t;
        return (int) (t - began);
    }

    /** Що знімати цього разу; порожньо - усе. */
    private static final List<String> ONLY = List.of("fs-wolf", "fs-child", "fs-ores", "fs-crowd", "fs-chase", "fs-angle");

    @Override
    Step play(String clip, int ticks, float[] cam, java.util.function.Consumer<ServerPlayerEntity> ready, java.util.function.Consumer<ServerPlayerEntity> then, Runnable eyes) {
        return ONLY.isEmpty() || ONLY.contains(clip) ? super.play(clip, ticks, cam, ready, then, eyes) : new Step(clip);
    }

    void duskFilms() {
        field("films", 40);
        step("a stage").ticks(20).server(p -> {
            ServerWorld w = p.getServerWorld();
            for (int[] t : new int[][]{{676, 1}, {664, 22}, {688, 34}, {720, 30}, {712, -24}, {684, -22}, {650, -8}, {735, 6}}) tree(w, t[0], t[1]);
            for (int i = 0; i < 260; i++) {
                BlockPos b = new BlockPos((int) FX - 60 + w.random.nextInt(120), GROUND, -50 + w.random.nextInt(100));
                if (w.getBlockState(b).isAir()) w.setBlockState(b, (i % 9 == 0 ? Blocks.POPPY : i % 7 == 0 ? Blocks.OXEYE_DAISY : Blocks.SHORT_GRASS).getDefaultState(), 2);
            }
            bed(w);
            for (int[] c : new int[][]{{698, 21}, {702, 21}}) {
                w.setBlockState(new BlockPos(c[0], GROUND, c[1]), Blocks.OAK_FENCE.getDefaultState());
                w.setBlockState(new BlockPos(c[0], GROUND + 1, c[1]), Blocks.LANTERN.getDefaultState());
            }
        }).check(p -> true);
        play("fs-carry", 260, new float[]{-62, 12, 4.4f, 0.9f}, p -> {
            stage(p, 0);
            p.getServerWorld().setTimeOfDay(13200);
            Carry.off = false;
            Carry.rested(p);
        }, p -> {
            MobEntity z = EntityType.HUSK.create(p.getServerWorld());
            z.refreshPositionAndAngles(FX - 0.4, GROUND, FZ - 1.7, 0, 0);
            p.getServerWorld().spawnEntity(z);
        }, () -> {
        }).at(14, () -> remote(p -> {
            p.clearStatusEffects();
            p.timeUntilRegen = 0;
            p.damage(p.getDamageSources().generic(), 999);
            if (Carry.of(p) != null) aim = Carry.of(p).to;
        })).at(20, () -> aim = null).each(p -> {
            if (Carry.of(p) != null) aim = Carry.of(p).to;
            if (Carry.of(p) == null && beatsOf(p) > 40) {
                aim = null;
                for (var e : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class, p.getBoundingBox().expand(40), e -> true)) e.discard();
            }
        }, () -> {
            if (aim == null) hold();
            else face(1, "w", 0.4);
        });
        step("after the carrying").ticks(5).client(this::hold).server(p -> Carry.off = true).check(p -> true);
        play("fs-words", 330, null, p -> {
            stage(p, 90);
            go(p, FX, GROUND, FZ, 128, 6);
            Words.hear(p, "гайда це скакун");
        }, p -> {
        }, () -> {
        }).at(14, () -> mc.player.networkHandler.sendChatMessage("привіт")).at(96, () -> mc.player.networkHandler.sendChatMessage("дай косу")).at(150, () -> mc.player.networkHandler.sendChatMessage("гайда")).at(236, () -> mc.player.networkHandler.sendChatMessage("розкажи жарт"));
        step("off the horse again").ticks(20).server(p -> {
            p.stopRiding();
            if (data(p).steed != null) data(p).steed.melt();
            data(p).weapon = -1;
        }).check(p -> true);
        odd("fs-dragon", 330, new float[]{-150, 14, 7.5f, 1.1f}, OddShadow.Kind.DRAGON, EntityType.CHICKEN, () -> {
            if (mc.player.hasVehicle()) fly();
        });
        odd("fs-man", 260, new float[]{35, 16, 5.2f, 1}, OddShadow.Kind.MAN, null, () -> face(0, "w", 3.2));
        odd("fs-tower", 150, new float[]{-125, -4, 13, 5}, OddShadow.Kind.TOWER, EntityType.COW, () -> {
        });
        odd("fs-wolf", 190, new float[]{40, 10, 5.6f, 0.9f}, OddShadow.Kind.WOLF, EntityType.SHEEP, () -> face(0.6, "", 0));
        odd("fs-child", 260, new float[]{25, 34, 4.6f, 0.4f}, OddShadow.Kind.CHILD, EntityType.VILLAGER, () -> face(0, "wr", 0.3));
        sleep("fs-giant", Dreams.Dream.GIANT, 330, new float[]{12, -6, 5.5f, 0.6f}, p -> {
            MobEntity g = Dreams.giant(p);
            if (g == null) return;
            aim = g.getPos();
            if (p.age % 11 == 0 && g.distanceTo(p) < g.getWidth() / 2 + 2.6) {
                p.swingHand(Hand.MAIN_HAND, true);
                g.damage(p.getDamageSources().playerAttack(p), 1);
            }
        }, () -> face(2, "w", 3.4));
        sleep("fs-ores", Dreams.Dream.ORES, 280, new float[]{18, 20, 4.6f, 0.8f}, p -> aim = Dreams.next(p), () -> face(0, mc.player.horizontalCollision ? "wrj" : "wr", 0.2));
        sleep("fs-rings", Dreams.Dream.RINGS, 330, new float[]{25, -38, 5.5f, 0}, p -> aim = Dreams.next(p), () -> {
            Vec3d to = aim;
            if (to == null) return;
            Vec3d v = mc.player.getVelocity(), d = to.subtract(mc.player.getPos()).multiply(1, 0, 1);
            double k = Math.min(0.22, d.length() * 0.18) / Math.max(0.01, d.length());
            mc.player.setVelocity(MathHelper.lerp(0.4, v.x, d.x * k), v.y, MathHelper.lerp(0.4, v.z, d.z * k));
            mc.player.setPitch(-70);
        });
        sleep("fs-crowd", Dreams.Dream.CROWD, 300, null, p -> {
            aim = Dreams.wrong(p) == null ? null : Dreams.wrong(p).getPos();
            if (beatsOf(p) > 262 && Dreams.got(p) == 0) Dreams.point(p, Dreams.wrong(p));
        }, () -> {
            int t = mc.player.age % 100000;
            if (clicks < 1) clicks = t;
            if (t - clicks < 200) mc.player.setYaw(mc.player.getYaw() + 1.9f);
            else face(1, "", 0);
            mc.player.setPitch(20);
        });
        sleep("fs-chase", Dreams.Dream.CHASE, 330, new float[]{168, 14, 6.5f, 1}, p -> aim = Dreams.next(p), () -> {
            Vec3d at = mc.player.getPos();
            boolean gap = mc.world.getBlockState(BlockPos.ofFloored(at.x, at.y - 0.5, at.z + 1)).isAir(), wall = !mc.world.getBlockState(BlockPos.ofFloored(at.x, at.y + 0.2, at.z + 1.2)).isAir();
            double side = 0; // держатися середини ковдри
            for (int x = -4; x <= 4; x++) if (!mc.world.getBlockState(BlockPos.ofFloored(at.x + x, at.y - 0.5, at.z + 2)).isAir()) side += x * 0.12;
            for (int z = 1; z <= 3; z++) for (int x = -1; x <= 1; x++) // подушку оминати здалеку
                if (!mc.world.getBlockState(BlockPos.ofFloored(at.x + x * 0.45, at.y + 0.2, at.z + z)).isAir()) side -= (x == 0 ? mc.world.getBlockState(BlockPos.ofFloored(at.x + 1, at.y + 0.2, at.z + z)).isAir() ? -0.9 : 0.9 : x * 0.5);
            mc.player.setYaw((float) MathHelper.clamp(-side * 60, -55, 55));
            mc.player.setPitch(6);
            hold(gap ? "wrj" : "wr");
        });
        play("fs-angle", 300, new float[]{198, 34, 3.4f, 0.1f}, p -> {
            stage(p, 90);
            go(p, FX, GROUND, FZ, 60, 66);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
            Angling.forget(p);
        }, p -> {
            for (BlockPos b : BlockPos.iterate(p.getBlockPos().add(-4, 0, -4), p.getBlockPos().add(4, 0, 4))) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        }, () -> {
        }).at(12, this::rod).at(64, () -> remote(p -> Angling.of(p).test(Angling.Catch.LANTERN_EEL))).each(p -> {
        }, () -> {
            InkBobber b = bobber();
            if (b != null && (b.phase() == InkBobber.BITE || b.phase() == InkBobber.TIRED) && ++clicks % 8 == 0) rod();
        });
    }
}
