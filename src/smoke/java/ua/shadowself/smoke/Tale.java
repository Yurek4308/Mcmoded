package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Lore;
import ua.shadowself.ModBlocks;
import ua.shadowself.ModItems;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Shrine;
import ua.shadowself.client.Chronicle;
import ua.shadowself.client.ShadowScreen;
import ua.shadowself.client.Voice;

/** Лор: літопис, голос тіні, вирвані сторінки, капище й криниця. */
public class Tale extends Fury {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double PLACE = -330.5;
    private BlockPos well;
    private float before;

    private static void forget(ServerPlayerEntity p) {
        Lore.Data l = Lore.get(p);
        l.open = l.read = l.said = 0;
        l.well = -1;
    }

    private void turn(Lore.Page g) {
        mc.setScreen(new ShadowScreen());
        mc.currentScreen.keyPressed(GLFW.GLFW_KEY_8, 0, 0);
        Chronicle.show(g);
    }

    private static String line(Lore.Line s, int v) {
        return s.key(v);
    }

    /** Капище просто перед гравцем; повертає місце криниці. */
    private void raise(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        w.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(40), e -> true).forEach(Entity::discard);
        Shrine.build(p);
        well = null;
        for (BlockPos at : BlockPos.iterateOutwards(p.getBlockPos(), 14, 4, 14)) if (w.getBlockState(at).isOf(ModBlocks.WELL)) {
            well = at.toImmutable();
            break;
        }
    }

    void tale() {
        ready("lore", ShadowWeapon.DAGGER, 1, PLACE, 0.5);
        step("every page is written").clientCheck(() -> {
            for (Lore.Page g : Lore.Page.values()) {
                boolean art = mc.getResourceManager().getResource(ShadowSelf.id("textures/gui/lore/" + g.id() + ".png")).isPresent();
                if (!art || !I18n.hasTranslation("lore.shadowself." + g.id()) || !I18n.hasTranslation("lore.shadowself." + g.id() + ".text")) {
                    LOG.warn("SMOKE page {} is not finished, picture {}", g, art);
                    return false;
                }
            }
            for (Lore.Line s : Lore.Line.values()) for (int v = 0; v < s.variants(); v++) if (!I18n.hasTranslation(line(s, v))) {
                LOG.warn("SMOKE no words for {}", s);
                return false;
            }
            return true;
        });
        step("the shadow says hello").ticks(150).server(p -> {
            forget(p);
            data(p).path = 0;
            data(p).rifts = 0;
            data(p).tamed = false;
            Lore.join(p, data(p));
            Lore.get(p).said = ~(1L << Lore.Line.HELLO.ordinal());
            for (Lore.Line s : Lore.Line.values()) if (s != Lore.Line.HELLO) Lore.get(p).hear(s);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> Lore.Page.DROP.in(Lore.get(p).open) && !Lore.Page.LIGHT.in(Lore.get(p).open)).clientCheck(() -> Voice.current() == Lore.Line.HELLO && Chronicle.isOpen(Lore.Page.DROP)).photo();
        step("a level brings a page").ticks(60).server(p -> data(p).level = 7).check(p -> Lore.Page.LIGHT.in(Lore.get(p).open) && Lore.Page.OWNER.in(Lore.get(p).open) && !Lore.Page.HUNGER.in(Lore.get(p).open))
                .clientCheck(() -> Chronicle.isOpen(Lore.Page.OWNER) && !Chronicle.isRead(Lore.Page.OWNER)).photo();
        step("chronicle").ticks(130).client(() -> turn(Lore.Page.OWNER)).check(p -> Lore.Page.OWNER.in(Lore.get(p).read)).clientCheck(() -> mc.currentScreen instanceof ShadowScreen && Chronicle.isRead(Lore.Page.OWNER)).photo();
        step("chronicle locked page").ticks(30).client(() -> turn(Lore.Page.HUNGER)).clientCheck(() -> !Chronicle.isRead(Lore.Page.HUNGER)).photo();
        step("torn page").ticks(30).client(() -> mc.setScreen(null)).server(p -> {
            p.getItemCooldownManager().remove(ModItems.PAGE);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.PAGE, 3));
        }).at(8, () -> hold("u")).at(10, this::hold).check(p -> {
            int own = 0;
            for (Lore.Page g : Lore.Page.values()) if (g.part == Lore.Part.DIARY && g.in(Lore.get(p).open)) own++;
            LOG.info("SMOKE torn pages: opened {}, left in hand {}", own, p.getMainHandStack());
            return own == 1 && p.getMainHandStack().getCount() == 2;
        }).photo();
        step("everything is open").ticks(40).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            for (Lore.Page g : Lore.Page.values()) Lore.open(p, g);
        }).clientCheck(() -> Chronicle.isOpen(Lore.Page.NOON));
        for (Lore.Page g : new Lore.Page[]{Lore.Page.DROP, Lore.Page.VERES, Lore.Page.REBEL, Lore.Page.LORD, Lore.Page.WINTER, Lore.Page.RHYME, Lore.Page.BEAST_DEER, Lore.Page.DEPTH})
            step("chronicle " + g.id()).ticks(300).client(() -> turn(g)).clientCheck(() -> Chronicle.isRead(g)).photo();
        step("arrows turn pages").ticks(60).client(() -> {
            turn(Lore.Page.DROP);
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        }).at(20, () -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0)).clientCheck(() -> mc.currentScreen instanceof ShadowScreen && Chronicle.shown() == Lore.Page.OWNER);
        step("half a turn").ticks(26).at(20, () -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0)).clientCheck(() -> Chronicle.shown() == Lore.Page.SHAPE).photo();
        step("up leads to the contents").ticks(40).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_UP, 0, 0)).clientCheck(() -> Chronicle.shown() == null).photo();
        step("the living ones").ticks(30).client(() -> Chronicle.show(Lore.Part.LIFE)).photo();
        step("the seventh page opened twice is ink").ticks(20).client(() -> mc.setScreen(null)).check(p -> !Lore.found(p));
        step("a veteran remembers").ticks(30).server(p -> {
            forget(p);
            data(p).level = 44;
            data(p).rifts = 3;
            data(p).tamed = true;
            Lore.join(p, data(p));
        }).check(p -> {
            long open = Lore.get(p).open;
            return Lore.Page.FIRE.in(open) && Lore.Page.TUR.in(open) && Lore.Page.WHISPER.in(open) && !Lore.Page.LORD.in(open) && !Lore.Page.SPRING.in(open);
        }).clientCheck(() -> !Chronicle.isRead(Lore.Page.FIRE));
        ready("shrine", ShadowWeapon.SWORD, 24, PLACE, 20.5);
        step("shrine stands").ticks(60).server(this::raise).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.player.setPitch(12);
        }).check(p -> {
            if (well == null) return false;
            ServerWorld w = p.getServerWorld();
            int candles = 0;
            boolean pages = false;
            for (BlockPos at : BlockPos.iterateOutwards(well, 6, 6, 6)) {
                if (w.getBlockState(at).isOf(Blocks.BLACK_CANDLE)) candles++;
                if (w.getBlockEntity(at) instanceof ChestBlockEntity c) {
                    c.generateLoot(p);
                    for (int i = 0; i < c.size(); i++) pages |= c.getStack(i).isOf(ModItems.PAGE);
                }
            }
            LOG.info("SMOKE shrine: {} candles, a page in the chest {}", candles, pages);
            return candles >= 4 && pages;
        }).photo();
        step("shrines grow in the world").check(p -> {
            var feature = p.getServerWorld().getRegistryManager().get(RegistryKeys.PLACED_FEATURE).get(ShadowSelf.id("shrine"));
            var biome = p.getServerWorld().getBiome(p.getBlockPos()).value(); // у пласкому світі інших немає
            return feature != null && biome.getGenerationSettings().isFeatureAllowed(feature);
        });
        step("to the well").ticks(30).server(p -> {
            data(p).energy = 5;
            data(p).set(ShadowData.MEDITATE, false);
            data(p).xp = 0;
            data(p).level = 26;
            Lore.get(p).well = -1;
            p.teleport(p.getServerWorld(), well.getX() + 0.5, GROUND, well.getZ() - 1.4, 0, 42);
        }).client(() -> view(Perspective.FIRST_PERSON)).photo();
        step("drink from the well").ticks(12).at(2, () -> mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(well), Direction.UP, well, false))).server(p -> {
            data(p).energy = 5;
            before = data(p).xp;
        }).check(p -> {
            LOG.info("SMOKE well: energy {}, xp {} -> {}", data(p).energy, before, data(p).xp);
            return data(p).energy > data(p).maxEnergy() - 5 && data(p).xp > before + 20;
        }).photo();
        step("the well gives once a day").ticks(12).at(2, () -> mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(well), Direction.UP, well, false))).server(p -> {
            data(p).energy = 5;
            before = data(p).xp;
        }).check(p -> data(p).energy > data(p).maxEnergy() - 5 && data(p).xp < before + 5);
        step("the shadow is afraid").ticks(40).server(p -> {
            p.setHealth(p.getMaxHealth());
            Lore.rested(p);
            Lore.get(p).said = -1;
        }).at(16, () -> remote(p -> LOG.info("SMOKE before the fear: {}", Lore.fear(p)))).at(18, () -> remote(p -> p.setHealth(4))).at(24, () -> remote(p -> LOG.info("SMOKE the fear: {}", Lore.fear(p)))).clientCheck(() -> {
            LOG.info("SMOKE the voice now: {}", Voice.current());
            return Voice.current() == Lore.Line.LOW;
        }).photo();
        step("lord speaks").ticks(50).server(p -> {
            p.setHealth(p.getMaxHealth());
            Lore.say(p, Lore.Line.VERES_START);
        }).clientCheck(() -> Voice.current() == Lore.Line.VERES_START).photo();
        step("lore ends").ticks(10).server(p -> {
            data(p).level = 24;
            data(p).tamed = true;
            data(p).rifts = 0;
            Lore.get(p).said = -1;
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    private int looked;
    private final java.util.List<BlockPos> found = new java.util.ArrayList<>();

    /** Розвідати справжній світ, доки не знайдеться кілька капищ. */
    void wild() {
        step("new world").ticks(60).server(p -> {
            p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            p.getServerWorld().setTimeOfDay(5000);
        });
        step("look for shrines").ticks(6000).each(p -> {
            ServerWorld w = p.getServerWorld();
            for (int i = 0; i < 8; i++) { // спіраль чанків від початку світу
                int n = looked++, k = (int) Math.ceil((Math.sqrt(n + 1) - 1) / 2), side = 2 * k, rest = n - (2 * k - 1) * (2 * k - 1), x = 0, z = 0;
                if (k > 0) switch (rest / side) {
                    case 0 -> { x = k; z = -k + 1 + rest % side; }
                    case 1 -> { x = k - 1 - rest % side; z = k; }
                    case 2 -> { x = -k; z = k - 1 - rest % side; }
                    default -> { x = -k + 1 + rest % side; z = -k; }
                }
                var chunk = w.getChunk(x, z);
                for (BlockPos at : chunk.getBlockEntityPositions()) if (w.getBlockState(at).isOf(ModBlocks.WELL)) {
                    found.add(at.toImmutable());
                    LOG.info("SMOKE shrine {} at {} in {}, chunk {}", found.size(), at, w.getBiome(at).getIdAsString(), looked);
                }
            }
        }, () -> {
        }).until(p -> found.size() >= 6 || looked > 5000).check(p -> {
            LOG.info("SMOKE wild: {} shrines in {} chunks", found.size(), looked);
            return found.size() >= 3;
        });
        for (int i = 0; i < 4; i++) {
            int n = i;
            step("wild shrine " + i).ticks(110).server(p -> {
                if (found.size() > n) p.teleport(p.getServerWorld(), found.get(n).getX() + 0.5, found.get(n).getY() + 7, found.get(n).getZ() - 10.5, 0, 33);
            }).client(() -> {
                view(Perspective.FIRST_PERSON);
                mc.options.hudHidden = true;
            }).check(p -> found.size() <= n || p.getServerWorld().getBlockState(found.get(n)).isOf(ModBlocks.WELL));
            step("reel wl-" + i).ticks(3).reel("wl-" + i, 1);
        }
    }

    /** Капище з усіх боків, криниця зблизька, голос і сторінка, що проступає. */
    void taleFilms() {
        String clip = "lr-shrine";
        scene(clip, ShadowWeapon.SWORD, 24, PLACE, 20.5, 0, 24, 16, 9.5f, 1.4f);
        step("reel " + clip).ticks(90).reel(clip, 2).server(p -> {
            p.getServerWorld().setTimeOfDay(12700);
            raise(p);
        }).at(8, () -> hold("w")).at(34, this::hold);
        cut(clip);
        clip = "lr-well";
        scene(clip, ShadowWeapon.SWORD, 24, PLACE, 20.5, 0);
        step("reel " + clip).ticks(90).reel(clip, 2).server(p -> {
            Lore.Data l = Lore.get(p);
            l.said = -1 ^ 1L << Lore.Line.WELL.ordinal();
            l.well = -1;
            data(p).energy = 5;
            p.teleport(p.getServerWorld(), well.getX() + 0.5, GROUND, well.getZ() - 1.5, 0, 46);
        }).at(20, () -> mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(well), Direction.UP, well, false)));
        cut(clip);
        clip = "lr-page";
        scene(clip, ShadowWeapon.SWORD, 24, PLACE, 0.5, 0);
        step("reel " + clip).ticks(300).reel(clip, 2).server(p -> {
            p.getServerWorld().setTimeOfDay(5000);
            forget(p);
            for (Lore.Page g : Lore.Page.values()) if (g != Lore.Page.LORD && g != Lore.Page.NOON) Lore.open(p, g);
        }).at(6, () -> {
            turn(Lore.Page.WINTER);
            Chronicle.show(Lore.Part.LIFE);
        }).at(50, () -> Chronicle.show(Lore.Page.BEAST_WHALE)).at(150, () -> Chronicle.show(Lore.Page.LAIR)).at(220, () -> Chronicle.show(Lore.Page.VERES)).at(290, () -> mc.setScreen(null));
        cut(clip);
        clip = "lr-voice";
        scene(clip, ShadowWeapon.SWORD, 24, PLACE, 0.5, 0);
        step("reel " + clip).ticks(170).reel(clip, 2).server(p -> {
            p.getServerWorld().setTimeOfDay(15000);
            Lore.get(p).said = 0;
            Lore.say(p, Lore.Line.NIGHT);
        }).at(90, () -> remote(p -> Lore.say(p, Lore.Line.RHYME)));
        cut(clip);
        step("tales are told").ticks(5).server(p -> {
            p.getServerWorld().setTimeOfDay(5000);
            Lore.get(p).said = -1;
        });
    }
}
