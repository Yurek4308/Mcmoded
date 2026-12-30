package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.JukeboxBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.decoration.painting.PaintingVariant;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Canvas;
import ua.shadowself.Guest;
import ua.shadowself.Kennel;
import ua.shadowself.Lore;
import ua.shadowself.Morph;
import ua.shadowself.Music;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.Skill;
import ua.shadowself.Visits;
import ua.shadowself.Witness;
import ua.shadowself.client.Disco;
import ua.shadowself.client.Easel;
import ua.shadowself.client.Masks;
import ua.shadowself.client.Vision;
import ua.shadowself.client.Voice;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 3.6.0: картини, німий свідок, гість з іншого світу, танці, чужі шкури. */
public class Gala extends Dusk {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private volatile PaintingEntity art;
    private volatile Vec3d stood;
    private volatile boolean allHeard;

    private static boolean did(ServerPlayerEntity p, Path s) {
        return s.in(data(p));
    }

    void gala() {
        pages();
        paintings();
        dances();
        skins();
        effects();
        witness();
        guest();
    }

    private void leaf(String name, int tab, Lore.Page g) {
        step("page " + name).ticks(g == null ? 16 : 110).client(() -> {
            ua.shadowself.client.ShadowScreen s = new ua.shadowself.client.ShadowScreen();
            mc.setScreen(s);
            s.open(tab);
            if (g != null) ua.shadowself.client.Chronicle.show(g);
        }).clientCheck(() -> mc.currentScreen instanceof ua.shadowself.client.ShadowScreen).photo();
    }

    /** Нові сторінки меню: набори під R, шлях, опції, літопис. */
    private void pages() {
        field("pages", 50);
        step("everything on").ticks(30).server(p -> {
            Morph.teach(p, EntityType.WOLF);
            Morph.become(p, data(p), "minecraft:wolf", 1);
            for (Lore.Page g : new Lore.Page[]{Lore.Page.CANVAS, Lore.Page.WITNESS, Lore.Page.GUEST, Lore.Page.DANCE}) Lore.get(p).open |= 1L << g.ordinal();
            Lore.test(p);
        });
        step("nine sets").ticks(14).client(() -> ua.shadowself.client.SkillBar.test = true).clientCheck(() -> ua.shadowself.client.SetWheel.shown() > 0.9f && ua.shadowself.client.SkillBar.current() == Skill.Set.BEAST).photo();
        step("no more sets").ticks(16).client(() -> ua.shadowself.client.SkillBar.test = false).server(p -> Morph.become(p, data(p), "", 0)).check(p -> Morph.of(p) == null);
        leaf("path", 6, null);
        leaf("options", 8, null);
        leaf("skills", 3, null);
        for (Lore.Page g : new Lore.Page[]{Lore.Page.CANVAS, Lore.Page.WITNESS, Lore.Page.GUEST, Lore.Page.DANCE}) leaf(g.id(), 7, g);
        step("pages closed").ticks(4).client(() -> mc.setScreen(null)).check(p -> true);
    }

    private static void sweep(ServerPlayerEntity p, double r) {
        for (Entity e : p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(r), e -> e instanceof LivingEntity || e instanceof ItemEntity || e instanceof PaintingEntity)) e.discard();
    }

    // ---- Картини ----

    private static RegistryEntry<PaintingVariant> variant(ServerWorld w, String id) {
        return w.getRegistryManager().get(RegistryKeys.PAINTING_VARIANT).getEntry(RegistryKey.of(RegistryKeys.PAINTING_VARIANT, Identifier.of(id))).orElseThrow();
    }

    /** Стіна перед гравцем і картина на ній; гравець дивиться просто на неї. */
    void hang(ServerPlayerEntity p, String id, double away) {
        ServerWorld w = p.getServerWorld();
        for (Entity e : w.getOtherEntities(p, p.getBoundingBox().expand(24), e -> e instanceof PaintingEntity)) e.discard();
        for (BlockPos b : BlockPos.iterate(694, GROUND, 7, 707, GROUND + 7, 7)) w.setBlockState(b, (b.getY() == GROUND || b.getY() == GROUND + 7 ? Blocks.SPRUCE_PLANKS : Blocks.WHITE_TERRACOTTA).getDefaultState(), 2);
        for (int x : new int[]{694, 707}) for (int y = 0; y < 8; y++) w.setBlockState(new BlockPos(x, GROUND + y, 7), Blocks.SPRUCE_LOG.getDefaultState(), 2);
        PaintingEntity a = new PaintingEntity(w, new BlockPos(700, GROUND + 2, 6), Direction.NORTH, variant(w, id));
        // Великі тягнуться вгору від першої дошки: низ завжди на блок від землі
        double low = a.getBoundingBox().minY - GROUND;
        if (low < 0.9) a = new PaintingEntity(w, new BlockPos(700, GROUND + 2 + (int) Math.ceil(0.9 - low), 6), Direction.NORTH, variant(w, id));
        w.spawnEntity(a);
        art = a;
        Vec3d c = a.getBoundingBox().getCenter();
        go(p, c.x, GROUND, 7 - away, 0, (float) Math.toDegrees(Math.atan2(GROUND + 1.62 - c.y, away)));
        p.getInventory().clear();
    }

    void paintings() {
        field("paintings", 20);
        step("every painting has a way through").ticks(5).clientCheck(() -> {
            var all = mc.world.getRegistryManager().get(RegistryKeys.PAINTING_VARIANT);
            int lost = 0;
            for (var e : all.getEntrySet()) {
                String s = Easel.rehearse(e.getKey().getValue().toString(), e.getValue().assetId(), e.getValue().width(), e.getValue().height());
                LOG.info("SMOKE painting {}: {}", e.getKey().getValue(), s);
                if (!s.endsWith("won")) lost++;
            }
            LOG.info("SMOKE paintings: {}, lost {}", all.size(), lost);
            return lost == 0 && all.size() >= 40;
        });
        step("too young for a canvas").ticks(8).server(p -> {
            Canvas.forget(p);
            hang(p, "minecraft:bust", 2.6);
            data(p).level = 2;
        }).check(p -> !Canvas.enter(p, art) && !Canvas.inside(p));
        step("a painting on the wall").ticks(12).server(p -> {
            data(p).level = 20;
            Easel.pilot = false;
        }).client(this::own).photo();
        step("touch it").ticks(24).client(() -> click(1)).check(p -> {
            stood = p.getPos();
            return Canvas.inside(p) && data(p).has(ShadowData.INSIDE);
        }).clientCheck(() -> {
            LOG.info("SMOKE easel: {}", Easel.state());
            return mc.currentScreen instanceof Easel && Easel.state().startsWith("WATCH 0/");
        }).photo();
        step("safe inside").ticks(4).server(p -> p.damage(p.getDamageSources().mobAttack(EntityType.HUSK.create(p.getServerWorld())), 8)).check(p -> p.getHealth() == p.getMaxHealth());
        step("walk it").ticks(2400).client(() -> Easel.pilot = true).until(p -> !Canvas.inside(p)).check(p -> {
            LOG.info("SMOKE canvas: {} at {}, stood {}, essence {}", Canvas.gallery(p), p.getPos(), stood, have(p, ua.shadowself.ModItems.ESSENCE));
            return Canvas.gallery(p).containsKey("minecraft:bust") && did(p, Path.CANVAS) && Lore.Page.CANVAS.in(Lore.get(p).open) && have(p, ua.shadowself.ModItems.ESSENCE) > 0 && p.getPos().distanceTo(stood) < 0.8 && !data(p).has(ShadowData.INSIDE);
        }).clientCheck(() -> mc.currentScreen == null);
        step("a trace of her").ticks(40).client(this::own).server(p -> {
            Vec3d c = art.getBoundingBox().getCenter();
            go(p, c.x + 0.6, GROUND, c.z - 2.4, 8, 0);
        }).photo();
        step("in and out").ticks(20).server(p -> Canvas.enter(p, art)).check(Canvas::inside);
        step("out by hand").ticks(12).client(() -> mc.currentScreen.close()).check(p -> !Canvas.inside(p) && Canvas.gallery(p).size() == 1);
        step("in again").ticks(20).server(p -> Canvas.enter(p, art)).check(Canvas::inside);
        step("the painting is gone").ticks(12).server(p -> art.discard()).check(p -> !Canvas.inside(p) && !data(p).has(ShadowData.INSIDE)).clientCheck(() -> mc.currentScreen == null);
        for (String s : new String[]{"kebab", "wanderer", "pool", "match", "earth", "sunset", "void", "stage", "skull_and_roses", "tides", "graham", "pointer", "bouquet", "orb"}) {
            step("canvas " + s).ticks(90).server(p -> {
                hang(p, "minecraft:" + s, 3);
                Canvas.enter(p, art);
            }).client(() -> Easel.pilot = true).check(Canvas::inside).photo();
            step("leave " + s).ticks(8).client(() -> mc.setScreen(null)).check(p -> !Canvas.inside(p));
        }
        step("no more paintings").ticks(10).client(() -> Easel.pilot = false).server(p -> {
            sweep(p, 30);
            for (BlockPos b : BlockPos.iterate(694, GROUND, 7, 707, GROUND + 7, 7)) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        });
    }

    // ---- Танці ----

    static final BlockPos BOX = new BlockPos(702, GROUND, 5);

    static void spin(ServerPlayerEntity p, Item disc) {
        ServerWorld w = p.getServerWorld();
        w.setBlockState(BOX, Blocks.JUKEBOX.getDefaultState());
        if (w.getBlockEntity(BOX) instanceof JukeboxBlockEntity j) {
            j.setStack(ItemStack.EMPTY);
            if (disc != null) j.setStack(new ItemStack(disc));
        }
    }

    /** Присідати рівно в такт. */
    private void tap() {
        float b = Disco.beat(0);
        float off = b - (float) Math.floor(b);
        hold(off > 0.92f || off < 0.4f ? "c" : "");
    }

    private void dances() {
        field("dances", 20);
        step("a record").ticks(120).server(p -> {
            Music.forget(p);
            spin(p, Items.MUSIC_DISC_CAT);
        }).client(() -> aside(30, 14, 5, 0.4f)).check(Music::hears).clientCheck(() -> {
            LOG.info("SMOKE dance: plays {}, beat {}, partner {}", Disco.plays(), Disco.beat(0), Disco.partner(mc.player.getId()));
            return Disco.plays() && Disco.partner(mc.player.getId()) > 0.9f;
        }).photo();
        step("every record is heard").ticks(1200).client(() -> allHeard = false).each(p -> {
        }, () -> {
            boolean all = true;
            for (var s : mc.world.getRegistryManager().get(RegistryKeys.JUKEBOX_SONG)) all &= Disco.bpm(s.soundEvent().value().getId()) != 0;
            allHeard = all;
        }).until(p -> allHeard).clientCheck(() -> {
            int bad = 0;
            for (var s : mc.world.getRegistryManager().get(RegistryKeys.JUKEBOX_SONG)) {
                float b = Disco.bpm(s.soundEvent().value().getId());
                LOG.info("SMOKE song {}: {} bpm", s.soundEvent().value().getId(), b);
                if (b == 0 || Math.abs(b) < 45 || Math.abs(b) > 200) bad++;
            }
            return allHeard && bad == 0;
        });
        step("crouch in time").ticks(160).each(p -> {
        }, this::tap).until(p -> data(p).has(ShadowData.DANCE)).check(p -> data(p).has(ShadowData.DANCE)).photo();
        step("dance together").ticks(190).client(() -> {
            hold();
            aside(200, 10, 4.6f, 0.4f);
        }).each(p -> {
        }, this::tap).check(p -> {
            LOG.info("SMOKE danced: {}, flags {}, energy {}", Music.known(p), data(p).flags, data(p).energy);
            return Music.known(p).contains("minecraft:cat") && did(p, Path.DANCE) && Lore.Page.DANCE.in(Lore.get(p).open) && data(p).has(ShadowData.DANCE);
        }).photo();
        step("a step aside").ticks(16).client(() -> hold("w")).check(p -> !data(p).has(ShadowData.DANCE));
        step("the pack and the hound").ticks(110).client(() -> {
            hold();
            aside(20, 22, 7.5f, 0.2f);
        }).server(p -> {
            go(p, FX, GROUND, FZ, 0, 10);
            data(p).level = 40;
            for (int i = 0; i < 3; i++) ShadowEntity.release(p, data(p), ShadowEntity.Mode.GUARD, p.getPos());
            Kennel.test(p, true, 80, "Смолка");
            spin(p, Items.MUSIC_DISC_PIGSTEP);
        }).check(Music::hears).photo();
        step("silence").ticks(60).server(p -> spin(p, null)).check(p -> !Music.hears(p)).clientCheck(() -> !Disco.plays() && Disco.partner(mc.player.getId()) <= 0.01f);
        step("the box is gone").ticks(10).client(this::own).server(p -> {
            act(p, Net.RECALL);
            Kennel.test(p, false, 0, "");
            p.getServerWorld().setBlockState(BOX, Blocks.AIR.getDefaultState());
            sweep(p, 40);
        });
    }

    // ---- Чужі шкури ----

    private void skin(String name, EntityType<?> t, float size, java.util.function.Predicate<ServerPlayerEntity> good) {
        step("skin " + name).ticks(26).server(p -> {
            data(p).energy = data(p).maxEnergy();
            p.changeGameMode(GameMode.SURVIVAL);
            go(p, FX, GROUND, FZ, 0, 8);
            if (!Morph.become(p, data(p), net.minecraft.registry.Registries.ENTITY_TYPE.getId(t).toString(), size)) LOG.info("SMOKE FAIL cannot become {}", t);
        }).client(() -> aside(150, 12, 1.5f + 1.5f * size * Math.max(Morph.body(t).height(), Morph.body(t).width()), 0.1f)).check(p -> {
            LOG.info("SMOKE skin {}: {}, health {}, speed {}", name, Morph.state(p), p.getMaxHealth(), p.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
            return Morph.of(p) == t && data(p).has(ShadowData.MORPH) && good.test(p);
        }).clientCheck(() -> Morph.of(mc.player) == t && Math.abs(mc.player.getWidth() - Morph.body(t).width() * size) < 0.03f + 0.02f * size).photo(); // і на екрані тіло того ж розміру
    }

    private HuskEntity victim(ServerPlayerEntity p, double x, double z) {
        HuskEntity h = mob(p, EntityType.HUSK, x, z);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(400);
        h.setHealth(400);
        return h;
    }

    private final List<HuskEntity> husks = new ArrayList<>();

    private void skill(Skill s, int ticks, java.util.function.Predicate<ServerPlayerEntity> then) {
        step("skill " + s.name()).ticks(ticks).server(p -> {
            java.util.Arrays.fill(data(p).readyAt, 0);
            data(p).energy = data(p).maxEnergy();
            for (HuskEntity h : husks) h.setHealth(400);
            act(p, Net.SKILL + s.ordinal());
        }).check(p -> {
            LOG.info("SMOKE {}: {}, husks {}", s, Morph.state(p), husks.stream().map(LivingEntity::getHealth).toList());
            return then.test(p);
        }).photo();
    }

    private static final EntityType<?>[] ZOO = {EntityType.SPIDER, EntityType.BAT, EntityType.CREEPER, EntityType.ENDERMAN, EntityType.IRON_GOLEM, EntityType.COW, EntityType.SLIME, EntityType.BLAZE, EntityType.GUARDIAN, EntityType.WOLF, EntityType.HORSE,
            EntityType.GHAST, EntityType.WARDEN, EntityType.ALLAY, EntityType.VILLAGER, EntityType.WITCH, EntityType.SKELETON, EntityType.PHANTOM, EntityType.RABBIT, EntityType.FROG, EntityType.SQUID, EntityType.PANDA, EntityType.HOGLIN, EntityType.SNIFFER,
            EntityType.WITHER, EntityType.BREEZE, EntityType.STRIDER, EntityType.AXOLOTL, EntityType.LLAMA, EntityType.BEE, EntityType.TURTLE, EntityType.SILVERFISH, EntityType.RAVAGER, EntityType.SHULKER, EntityType.MAGMA_CUBE, EntityType.VEX, EntityType.PARROT, EntityType.COD, EntityType.DOLPHIN, EntityType.FOX};

    void skins() {
        field("skins", 40);
        step("no one yet").ticks(6).server(Morph::forget);
        step("no one to wear yet").ticks(10).client(() -> press(GLFW.GLFW_KEY_G)).check(p -> Morph.of(p) == null && Morph.known(p) == 0);
        step("the first one").ticks(20).server(p -> {
            MobEntity c = mob(p, EntityType.CHICKEN, FX, FZ + 1.6);
            c.setHealth(1);
            p.attack(c);
        }).check(p -> Morph.known(p) >= 1);
        step("into it by the key").ticks(24).client(() -> {
            aside(150, 12, 3, 0.1f);
            press(GLFW.GLFW_KEY_G);
        }).check(p -> {
            LOG.info("SMOKE skin by key: {}", Morph.state(p));
            return Morph.of(p) != null && did(p, Path.MASK) && p.getHeight() < 1.2f;
        }).clientCheck(() -> mc.player.getHeight() < 1.2f).photo();
        step("back by the key").ticks(20).client(() -> press(GLFW.GLFW_KEY_G)).check(p -> Morph.of(p) == null && !data(p).has(ShadowData.MORPH) && Math.abs(p.getHeight() - 1.8f * data(p).size) < 0.9f);
        step("a whole zoo").ticks(6).server(p -> {
            sweep(p, 40);
            Morph.teach(p, ZOO);
            data(p).level = 50;
            p.getServerWorld().setTimeOfDay(5000);
        });
        for (EntityType<?> t : ZOO) skin(t.getUntranslatedName(), t, 1, p -> Math.abs(p.getHeight() - Morph.body(t).height()) < 0.08f * p.getHeight() + 0.02f);
        skin("tiny spider", EntityType.SPIDER, 0.3f, p -> p.getWidth() < 0.6f);
        skin("huge spider", EntityType.SPIDER, 2.6f, p -> p.getWidth() > 3.2f);
        skin("tiny creeper", EntityType.CREEPER, 0.35f, p -> p.getHeight() < 0.7f);
        skin("huge creeper", EntityType.CREEPER, 3, p -> p.getHeight() > 4.5f);
        step("smaller by the key").ticks(12).client(() -> press(GLFW.GLFW_KEY_LEFT_BRACKET)).check(p -> {
            LOG.info("SMOKE smaller: {}", Morph.state(p));
            return p.getHeight() < 1.7f * 2.99f && Morph.of(p) == EntityType.CREEPER;
        });
        step("up the wall").ticks(70).server(p -> {
            Morph.become(p, data(p), "minecraft:spider", 1);
            go(p, WALL - 1.6, GROUND, 20.5, -90, 0);
        }).client(() -> {
            aside(-40, 10, 6, 0.4f);
            hold("w");
        }).check(p -> {
            LOG.info("SMOKE climb: {}", p.getPos());
            return p.getY() > GROUND + 4;
        }).photo();
        for (int rate : new int[]{20, 4}) step("from afar at " + rate).ticks(120).server(p -> {
            p.getServer().getTickManager().setTickRate(rate);
            Morph.become(p, data(p), "minecraft:spider", 1);
            go(p, WALL - 7, GROUND, 20.5, -90, 0);
        }).client(() -> hold("w")).each(p -> {
        }, () -> {
            if (mc.player.age % 12 == 0) LOG.info("SMOKE wall: {} v {} hits {} climbs {} ground {} flags {} step {}", mc.player.getPos(), mc.player.getVelocity(), mc.player.horizontalCollision, mc.player.isClimbing(), mc.player.isOnGround(), Net.flags(mc.player), mc.player.getStepHeight());
        }).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            return p.getY() > GROUND + 4;
        });
        step("on wings").ticks(40).client(this::hold).server(p -> {
            go(p, FX, GROUND, FZ, 0, 8);
            Morph.become(p, data(p), "minecraft:bat", 1);
        }).check(p -> p.getAbilities().allowFlying);
        step("in the air").ticks(50).server(p -> {
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
        }).client(() -> hold("jw")).check(p -> {
            LOG.info("SMOKE bat: {} flying {} energy {}", p.getPos(), p.getAbilities().flying, data(p).energy);
            return p.getY() > GROUND + 3 && data(p).energy < data(p).maxEnergy();
        }).photo();
        step("wings off").ticks(260).client(this::hold).server(p -> Morph.become(p, data(p), "minecraft:creeper", 1)).check(p -> !p.getAbilities().allowFlying && p.isOnGround() && p.getHealth() == p.getMaxHealth());
        step("one of them").ticks(90).server(p -> {
            sweep(p, 40);
            go(p, FX, GROUND, FZ, 0, 8);
            p.getServerWorld().setTimeOfDay(14000);
            HuskEntity h = mob(p, EntityType.HUSK, FX, FZ + 6);
            h.setAiDisabled(false);
            husks.clear();
            husks.add(h);
        }).check(p -> {
            LOG.info("SMOKE fooled: target {}", husks.get(0).getTarget());
            return husks.get(0).getTarget() == null && p.getHealth() == p.getMaxHealth();
        });
        step("two husks").ticks(10).server(p -> {
            sweep(p, 40);
            husks.clear();
            husks.add(victim(p, FX, FZ + 2.2));
            husks.add(victim(p, FX + 1.4, FZ + 2.8));
            p.getServerWorld().setTimeOfDay(5000);
        });
        step("a blow that bursts").ticks(12).server(p -> p.attack(husks.get(0))).check(p -> {
            LOG.info("SMOKE burst: {} {}", husks.get(0).getHealth(), husks.get(1).getHealth());
            return husks.get(0).getHealth() < 400 && husks.get(1).getHealth() < 400;
        });
        step("a blow that tangles").ticks(24).server(p -> {
            Morph.become(p, data(p), "minecraft:spider", 1);
            for (HuskEntity h : husks) h.clearStatusEffects();
        }).client(() -> aside(120, 16, 5, 0.3f));
        step("tangled").ticks(6).server(p -> p.attack(husks.get(0))).check(p -> husks.get(0).hasStatusEffect(StatusEffects.SLOWNESS));
        skill(Skill.POWER, 16, p -> true);
        skill(Skill.POUNCE, 40, p -> husks.get(0).getHealth() < 400);
        step("face them again").ticks(10).server(p -> {
            go(p, FX, GROUND, FZ, 0, 8);
        });
        skill(Skill.GROW, 24, p -> p.getWidth() > 2.2f && husks.get(0).getHealth() < 400);
        step("shrinks back").ticks(170).check(p -> p.getWidth() < 1.6f);
        skill(Skill.BROOD, 50, p -> p.getServerWorld().getEntitiesByClass(ShadowEntity.class, p.getBoundingBox().expand(30), e -> true).size() >= 5);
        for (int i = 1; i <= 3; i++) {
            int n = i;
            skill(Skill.SHIFT, 16, p -> Morph.state(p).contains("links " + n) && Morph.chain(p) > 1);
        }
        step("shifted thrice").ticks(4).check(p -> did(p, Path.SHIFTER));
        step("a low roof").ticks(10).server(p -> {
            act(p, Net.RECALL);
            sweep(p, 40);
            go(p, FX, GROUND, FZ, 0, 0);
            Morph.become(p, data(p), "minecraft:spider", 0.5f);
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) p.getServerWorld().setBlockState(new BlockPos(700 + x, GROUND + 2, z), Blocks.STONE.getDefaultState());
        });
        step("too big for it").ticks(20).server(p -> Morph.become(p, data(p), "minecraft:creeper", 3)).check(p -> {
            LOG.info("SMOKE under the roof: {}", Morph.state(p));
            return p.getHeight() <= 2.01f && !p.isInsideWall();
        });
        step("the roof is gone").ticks(6).server(p -> {
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) p.getServerWorld().setBlockState(new BlockPos(700 + x, GROUND + 2, z), Blocks.AIR.getDefaultState());
        });
        step("the wardrobe").ticks(30).client(() -> {
            own();
            mc.setScreen(new Masks());
        }).clientCheck(() -> mc.currentScreen instanceof Masks && Masks.count() >= ZOO.length).photo();
        step("the next page").ticks(20).client(() -> mc.currentScreen.mouseScrolled(0, 0, 0, -1)).photo();
        step("pick one").ticks(24).client(() -> mc.currentScreen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0)).check(p -> Morph.of(p) != null).clientCheck(() -> mc.currentScreen == null).photo();
        step("a word").ticks(20).client(() -> mc.player.networkHandler.sendChatMessage("перекинься")).check(p -> {
            LOG.info("SMOKE by word: {}", Morph.state(p));
            return true;
        });
        step("form takes it off").ticks(20).server(p -> {
            if (Morph.of(p) == null) Morph.become(p, data(p), "minecraft:wolf", 1);
            data(p).energy = data(p).maxEnergy();
            act(p, Net.FORM);
        }).check(p -> Morph.of(p) == null);
        step("no skins left").ticks(10).server(p -> {
            data(p).flags = 0;
            data(p).size = 1;
            p.calculateDimensions();
            sweep(p, 40);
        }).check(p -> !p.getAbilities().allowFlying && Math.abs(p.getHeight() - 1.8f) < 0.05f);
    }

    // ---- Ефекти: у кожної стихії свій, а дві різні зливаються ----

    private static final EntityType<?>[] ELEMENTS = {EntityType.CREEPER, EntityType.ENDERMAN, EntityType.BLAZE, EntityType.SKELETON, EntityType.SPIDER, EntityType.ZOMBIE, EntityType.WITCH, EntityType.PHANTOM, EntityType.GUARDIAN, EntityType.WARDEN,
            EntityType.EVOKER, EntityType.WITHER_SKELETON, EntityType.GHAST, EntityType.IRON_GOLEM, EntityType.WOLF, EntityType.COW, EntityType.VINDICATOR};

    private void target(ServerPlayerEntity p, double z) {
        sweep(p, 40);
        p.clearStatusEffects();
        go(p, FX, GROUND, FZ, 0, 8);
        husks.clear();
        husks.add(victim(p, FX, FZ + z));
        husks.add(victim(p, FX + 1.9, FZ + z + 0.8));
    }

    private void turn(ServerPlayerEntity p, EntityType<?> t) {
        data(p).energy = data(p).maxEnergy();
        java.util.Arrays.fill(data(p).readyAt, 0);
        if (!Morph.become(p, data(p), net.minecraft.registry.Registries.ENTITY_TYPE.getId(t).toString(), 1)) LOG.info("SMOKE FAIL cannot become {}", t);
    }

    void effects() {
        field("effects", 50);
        step("all the elements").ticks(6).server(p -> {
            Morph.teach(p, ELEMENTS);
            p.getServerWorld().setTimeOfDay(5000);
        });
        for (EntityType<?> t : ELEMENTS) {
            step("strike " + t.getUntranslatedName()).ticks(34).server(p -> {
                target(p, 2.6);
                turn(p, t);
            }).client(() -> aside(78, 12, 4.4f, 0.1f));
            step("struck " + t.getUntranslatedName()).ticks(9).server(p -> p.attack(husks.get(0))).check(p -> husks.get(0).getHealth() < 400).photo();
            step("power " + t.getUntranslatedName()).ticks(11).server(p -> act(p, Net.SKILL + Skill.POWER.ordinal())).client(() -> aside(118, 20, 8, 0.1f)).photo();
        }
        EntityType<?>[][] pairs = {{EntityType.BLAZE, EntityType.SPIDER}, {EntityType.BLAZE, EntityType.PHANTOM}, {EntityType.CREEPER, EntityType.WITCH}, {EntityType.CREEPER, EntityType.IRON_GOLEM}, {EntityType.SPIDER, EntityType.PHANTOM},
                {EntityType.SPIDER, EntityType.WITHER_SKELETON}, {EntityType.SPIDER, EntityType.IRON_GOLEM}, {EntityType.WOLF, EntityType.WITCH}, {EntityType.WOLF, EntityType.IRON_GOLEM}, {EntityType.WITCH, EntityType.WARDEN}};
        for (int i = 0; i < pairs.length; i++) {
            EntityType<?>[] two = pairs[i];
            ua.shadowself.Alloy.Mix want = ua.shadowself.Alloy.Mix.values()[i];
            step("first of " + want.id()).ticks(16).server(p -> {
                target(p, 2.2);
                turn(p, two[0]);
                p.attack(husks.get(0));
                ua.shadowself.Alloy.last = null;
            }).client(() -> aside(78, 14, 5, 0.2f));
            step("mix " + want.id()).ticks(13).server(p -> {
                turn(p, two[1]);
                p.attack(husks.get(0));
            }).check(p -> {
                LOG.info("SMOKE mix {}: {}, husks {}", want, ua.shadowself.Alloy.last, husks.stream().map(LivingEntity::getHealth).toList());
                return ua.shadowself.Alloy.last == want;
            }).photo();
        }
        step("himself again").ticks(20).server(p -> {
            Morph.become(p, data(p), "", 0);
            sweep(p, 40);
        }).client(() -> aside(150, 18, 7, 0.1f));
        String[] names = {"scream", "shroud", "crater", "roses", "rift", "unchain", "souls", "moon", "twin"};
        float[] sizes = {9, 1.15f, 4.8f, 5.5f, 0.9f, 0.75f, 9, 7.5f, 1.1f};
        int[] lasts = {26, 66, 24, 60, 18, 28, 30, 24, 18};
        for (int i = 0; i < names.length; i++) {
            int n = i;
            step("own " + names[i]).ticks(Math.round(lasts[i] * 0.45f)).server(p -> ua.shadowself.ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, n, 0, sizes[n], lasts[n]))).client(() -> aside(150, 20, sizes[n] > 6 ? 13 : sizes[n] > 3 ? 9 : 4.6f, 0.1f)).photo();
            step("after " + names[i]).ticks(lasts[i]);
        }
        step("quiet again").ticks(10).client(this::own).server(p -> {
            data(p).flags = 0;
            data(p).size = 1;
            p.calculateDimensions();
            sweep(p, 40);
        });
    }

    // ---- Німий свідок ----

    void witness() {
        field("witness", 20);
        step("someone far away").ticks(70).server(p -> {
            Witness.off = false;
            p.getServer().getGameRules().get(GameRules.DO_MOB_GRIEFING).set(false, p.getServer());
            go(p, FX - 42, GROUND, FZ, 90, 0);
            CreeperEntity c = mob(p, EntityType.CREEPER, FX + 8, FZ + 10);
            foe = c;
        }).each(p -> {
            if (foe != null && foe.isAlive()) foe.refreshPositionAndAngles(foe.getX() - 0.13, GROUND, foe.getZ() - 0.14, 135, 0);
        }, () -> {
        }).check(p -> foe.isAlive());
        step("bang").ticks(60).server(p -> {
            foe.setAiDisabled(false);
            ((CreeperEntity) foe).ignite();
        }).check(p -> !foe.isAlive());
        step("she killed him").ticks(50).server(p -> {
            HuskEntity h = mob(p, EntityType.HUSK, FX + 3, FZ + 4);
            var v = mob(p, EntityType.VILLAGER, FX + 4, FZ + 5);
            foe = h;
            v.damage(p.getDamageSources().mobAttack(h), 200);
        }).check(p -> {
            foe.discard();
            go(p, FX, GROUND, FZ + 1, 0, 14);
            LOG.info("SMOKE witness: {} scenes near, kept {}", Witness.near(p), Witness.keeps(p.getServerWorld()));
            return Witness.near(p) == 2 && Witness.keeps(p.getServerWorld()) >= 2;
        });
        step("a while").ticks(80).client(this::own);
        step("hold still").ticks(50).client(() -> {
            own();
            hold("c");
        }).check(p -> true);
        step("she shows").ticks(26).client(() -> {
            hold("c");
            aside(-20, 18, 6, 0.4f);
        }).check(p -> did(p, Path.WITNESS) && Lore.Page.WITNESS.in(Lore.get(p).open)).clientCheck(() -> {
            LOG.info("SMOKE vision: {}", Vision.shown());
            return Vision.shown() > 0;
        }).photo();
        for (int i = 0; i < 5; i++) step("she shows " + i).ticks(34).photo();
        step("all told").ticks(300).client(() -> {
            hold();
            own();
        }).clientCheck(() -> Vision.shown() == 0);
        step("a chest").ticks(30).server(p -> {
            BlockPos b = BlockPos.ofFloored(FX, GROUND, FZ + 3);
            p.getServerWorld().setBlockState(b, Blocks.CHEST.getDefaultState());
            if (p.getServerWorld().getBlockEntity(b) instanceof ChestBlockEntity c) c.setStack(0, new ItemStack(Items.BREAD));
            go(p, FX, GROUND, FZ + 0.6, 0, 32);
        }).client(() -> click(1)).check(p -> Witness.near(p) == 3);
        step("much later").ticks(150).client(() -> mc.player.closeHandledScreen()).server(Witness::unsee);
        step("who was here").ticks(40).client(() -> {
            aside(140, 20, 5, 0.4f);
            mc.player.networkHandler.sendChatMessage("що тут було");
        }).clientCheck(() -> {
            LOG.info("SMOKE asked: {} shown, says {}", Vision.shown(), Voice.words());
            return Vision.shown() > 0;
        }).photo();
        step("passers by").ticks(120).server(p -> {
            go(p, FX + 200, GROUND, FZ, 0, 10);
        }).client(this::own);
        step("a sheep goes past").ticks(160).server(p -> foe = mob(p, EntityType.SHEEP, FX + 206, FZ + 12)).each(p -> {
            foe.refreshPositionAndAngles(foe.getX() - 0.09, GROUND, foe.getZ() - 0.07, 128, 0);
        }, () -> {
        }).check(p -> {
            foe.discard();
            return Witness.near(p) == 0;
        });
        step("only a sheep").ticks(40).client(() -> mc.player.networkHandler.sendChatMessage("тінь, що тут було?")).clientCheck(() -> Vision.shown() == 1).photo();
        step("quiet place").ticks(220).server(p -> go(p, FX + 480, GROUND, FZ, 0, 10));
        step("nothing here").ticks(30).client(() -> mc.player.networkHandler.sendChatMessage("що тут було")).clientCheck(() -> {
            LOG.info("SMOKE quiet: {} says {}", Vision.shown(), Voice.words());
            return Vision.shown() == 0 && !Voice.words().isEmpty();
        });
        step("she forgets").ticks(10).server(p -> {
            Witness.off = true;
            p.getServer().getGameRules().get(GameRules.DO_MOB_GRIEFING).set(true, p.getServer());
            go(p, FX, GROUND, FZ, 0, 10);
            p.getServerWorld().setBlockState(BlockPos.ofFloored(FX, GROUND, FZ + 3), Blocks.AIR.getDefaultState());
        });
    }

    private MobEntity foe;

    // ---- Гість ----

    private static NbtCompound item(String id, int slot, int count, boolean old) {
        NbtCompound c = new NbtCompound();
        c.putString("id", id);
        c.putByte("Slot", (byte) slot);
        if (old) c.putByte("Count", (byte) count);
        else c.putInt("count", count);
        return c;
    }

    /** Кладе поруч старий світ: назва, день, речі й лічильники, як їх лишає сама гра. */
    static void world(ServerPlayerEntity p, String folder, String name, int version, int days, int shadow, String stats, NbtCompound... items) {
        try {
            java.nio.file.Path at = p.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().getParent().resolve(folder);
            UUID id = p.getUuid();
            Files.createDirectories(at.resolve("playerdata"));
            Files.createDirectories(at.resolve("stats"));
            NbtCompound me = new NbtCompound(), root = new NbtCompound(), data = new NbtCompound();
            me.putInt("DataVersion", version);
            NbtList inv = new NbtList();
            for (NbtCompound c : items) inv.add(c);
            me.put("Inventory", inv);
            me.putInt("SelectedItemSlot", 0);
            if (shadow > 0) {
                NbtCompound all = new NbtCompound(), own = new NbtCompound();
                own.putInt("level", shadow);
                all.put("shadowself:data", own);
                me.put("fabric:attachments", all);
            }
            data.putInt("DataVersion", version);
            data.putString("LevelName", name);
            data.putLong("DayTime", days * 24000L - 9000);
            root.put("Data", data);
            NbtIo.writeCompressed(root, at.resolve("level.dat"));
            NbtIo.writeCompressed(me, at.resolve("playerdata").resolve(id + ".dat"));
            Files.writeString(at.resolve("stats").resolve(id + ".json"), "{\"stats\":" + stats + ",\"DataVersion\":" + version + "}");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static void worlds(ServerPlayerEntity p) {
        world(p, "old_valley", "Стара долина", 3955, 212, 23, "{\"minecraft:mined\":{\"minecraft:stone\":7210,\"minecraft:diamond_ore\":31},\"minecraft:custom\":{\"minecraft:deaths\":3,\"minecraft:mob_kills\":61,\"minecraft:walk_one_cm\":4100000}}",
                item("minecraft:iron_pickaxe", 0, 1, false), item("minecraft:iron_boots", 100, 1, false), item("minecraft:iron_leggings", 101, 1, false), item("minecraft:diamond_chestplate", 102, 1, false), item("minecraft:turtle_helmet", 103, 1, false));
        world(p, "first_house", "Мій перший дім", 2586, 64, 0, "{\"minecraft:mined\":{\"minecraft:wheat\":640,\"minecraft:carrots\":210},\"minecraft:custom\":{\"minecraft:animals_bred\":38,\"minecraft:deaths\":0}}",
                item("minecraft:wooden_hoe", 0, 1, true), item("minecraft:leather_boots", 100, 1, true), item("minecraft:leather_chestplate", 102, 1, true));
        world(p, "broken", "Зламаний", 3955, 9, 0, "не json", item("minecraft:no_such_thing", 100, 1, false));
    }

    static void forgetWorlds(ServerPlayerEntity p) {
        java.nio.file.Path all = p.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().getParent();
        for (String s : new String[]{"old_valley", "first_house", "broken"}) try (var f = Files.walk(all.resolve(s))) {
            for (java.nio.file.Path x : f.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(x);
        } catch (IOException ex) {
            LOG.info("SMOKE FAIL old world stays: {}", ex.toString());
        }
    }

    static Visits.Postcard card(ServerPlayerEntity p, Visits.Habit h) {
        for (Visits.Postcard c : Visits.cards(p)) if (c.habit() == h) return c;
        throw new IllegalStateException("no card for " + h + " in " + Visits.cards(p));
    }

    void guest() {
        field("guest", 20);
        step("old worlds").ticks(80).server(p -> {
            worlds(p);
            Visits.reread(p);
        }).check(p -> {
            LOG.info("SMOKE cards: {}", Visits.cards(p));
            Visits.Postcard a = card(p, Visits.Habit.MINER), b = card(p, Visits.Habit.FARMER);
            return a.name().equals("Стара долина") && a.days() == 212 && a.shadow() == 23 && a.deaths() == 3 && a.gear().get(2).isOf(Items.DIAMOND_CHESTPLATE) && a.gear().get(3).isOf(Items.TURTLE_HELMET) && a.hand().isOf(Items.IRON_PICKAXE)
                    && b.days() == 64 && b.gear().get(0).isOf(Items.LEATHER_BOOTS) && b.hand().isOf(Items.WOODEN_HOE) && b.deaths() == 0;
        });
        step("a stone, a fire, a field").ticks(10).server(p -> {
            ServerWorld w = p.getServerWorld();
            w.setTimeOfDay(24000 * 3 + 12500);
            w.setBlockState(new BlockPos(703, GROUND, 3), Blocks.CAMPFIRE.getDefaultState());
            for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) w.setBlockState(new BlockPos(694 + x, GROUND + y, 4 + z), (x == 1 && y == 0 && z == 0 ? Blocks.COAL_ORE : Blocks.STONE).getDefaultState());
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
                w.setBlockState(new BlockPos(704 + x, GROUND - 1, -6 + z), Blocks.FARMLAND.getDefaultState().with(net.minecraft.block.FarmlandBlock.MOISTURE, 7));
                w.setBlockState(new BlockPos(704 + x, GROUND, -6 + z), Blocks.WHEAT.getDefaultState());
            }
        });
        step("he comes").ticks(700).server(p -> Visits.call(p, card(p, Visits.Habit.MINER))).client(this::own).until(p -> did(p, Path.GUEST)).check(p -> {
            Guest g = Visits.guest(p);
            LOG.info("SMOKE guest: {} at {}, {} away", g.home(), g.getPos(), g.distanceTo(p));
            return g.distanceTo(p) < 7 && Lore.Page.GUEST.in(Lore.get(p).open);
        });
        step("hello").ticks(30).each(p -> aim = Visits.guest(p).getPos(), () -> face(1.4, "", 0)).clientCheck(() -> {
            LOG.info("SMOKE guest says: {}", Voice.words());
            return !Voice.words().isEmpty();
        }).photo();
        step("he works").ticks(900).each(p -> aim = Visits.guest(p).getPos(), () -> face(1.4, "", 0)).until(p -> !p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(30), e -> true).isEmpty() || have(p, Items.COAL) + have(p, Items.RAW_IRON) + have(p, Items.RAW_COPPER) + have(p, Items.FLINT) + have(p, Items.RAW_GOLD) > 0).check(p -> {
            LOG.info("SMOKE found by the guest: {}", p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(30), e -> true));
            return p.getServerWorld().getBlockState(new BlockPos(695, GROUND, 4)).isOf(Blocks.COAL_ORE);
        }).photo();
        for (int i = 0; i < 3; i++) step("talk " + i).ticks(46).server(p -> p.interact(Visits.guest(p), Hand.MAIN_HAND)).each(p -> aim = Visits.guest(p).getPos(), () -> face(1.4, "", 0)).clientCheck(() -> {
            LOG.info("SMOKE guest says: {}", Voice.words());
            return !Voice.words().isEmpty();
        });
        step("a postcard").ticks(30).check(p -> {
            int n = have(p, Items.PAPER);
            for (ItemEntity e : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(30), e -> e.getStack().isOf(Items.PAPER))) n += e.getStack().getCount();
            return n == 1 && have(p, ua.shadowself.ModItems.ESSENCE) >= 3;
        });
        step("by the fire").ticks(500).each(p -> aim = Visits.guest(p).getPos(), () -> face(1, "", 0)).until(p -> Visits.guest(p).sits() && Visits.guest(p).age % 40 == 39).check(p -> Visits.guest(p).sits()).photo();
        step("it is getting light").ticks(60).server(p -> p.getServerWorld().setTimeOfDay(24000 * 3 + 23400)).each(p -> aim = Visits.guest(p).getPos(), () -> face(1.4, "", 0)).photo();
        step("gone").ticks(60).check(p -> Visits.guest(p).isRemoved());
        step("the farmer").ticks(700).server(p -> {
            p.getServerWorld().setTimeOfDay(24000 * 9 + 12500);
            Visits.call(p, card(p, Visits.Habit.FARMER));
        }).until(p -> did(p, Path.GUEST) && Visits.guest(p).distanceTo(p) < 6).check(p -> Visits.guest(p).home().equals("Мій перший дім")).photo();
        step("he helps with the field").ticks(1200).each(p -> aim = Visits.guest(p).getPos(), () -> face(1.4, "", 0)).until(Gala::grown).check(Gala::grown).photo();
        step("goodbye, farmer").ticks(120).server(p -> p.getServerWorld().setTimeOfDay(24000 * 9 + 23400)).check(p -> Visits.guest(p).isRemoved());
        step("he comes by himself").ticks(5000).server(p -> {
            p.getServerWorld().setTimeOfDay(24000 * 20 + 12000);
            Visits.off = false;
            p.getServer().getTickManager().setTickRate(100);
        }).until(p -> !Visits.guest(p).isRemoved()).check(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Visits.off = true;
            LOG.info("SMOKE by himself: {}", Visits.guest(p).home());
            boolean here = !Visits.guest(p).isRemoved();
            Visits.guest(p).discard();
            return here;
        });
        step("the old worlds are gone").ticks(10).server(p -> {
            forgetWorlds(p);
            ServerWorld w = p.getServerWorld();
            for (BlockPos b : BlockPos.iterate(692, GROUND, -8, 710, GROUND + 3, 8)) w.setBlockState(b, Blocks.AIR.getDefaultState());
            for (BlockPos b : BlockPos.iterate(704, GROUND - 1, -6, 707, GROUND - 1, -3)) w.setBlockState(b, Blocks.GRASS_BLOCK.getDefaultState());
            sweep(p, 40);
        });
    }

    private static boolean grown(ServerPlayerEntity p) {
        int n = 0;
        for (BlockPos b : BlockPos.iterate(704, GROUND, -6, 707, GROUND, -3)) {
            var s = p.getServerWorld().getBlockState(b);
            if (s.getBlock() instanceof CropBlock c) n += c.getAge(s);
        }
        return n > 6;
    }

    // ---- Плівки ----

    @Override
    Step play(String clip, int ticks, float[] cam, java.util.function.Consumer<ServerPlayerEntity> ready, java.util.function.Consumer<ServerPlayerEntity> then, Runnable eyes) {
        return FILMS.isEmpty() || FILMS.contains(clip) ? super.play(clip, ticks, cam, ready, then, eyes) : new Step(clip);
    }

    /** Що знімати цього разу; порожньо - усе нове. */
    static final List<String> FILMS = List.of("fd-relief", "fd-gulp", "fd-fruit", "fd-span", "fd-rain", "fd-storm", "fd-still", "fd-under", "fd-ride", "fd-jigs", "fd-pall", "fd-palsy", "fe-slit", "fe-dread", "fe-hollow", "fe-dark");

    private void art(String clip, String id, int ticks) {
        play(clip, ticks, null, p -> {
            stage(p, 0);
            Canvas.forget(p);
            hang(p, "minecraft:" + id, 3.1);
        }, p -> {
        }, () -> {
        }).at(1, () -> Easel.pilot = true).at(22, () -> remote(p -> Canvas.enter(p, art)));
        step("out of " + clip).ticks(20).client(() -> {
            Easel.pilot = false;
            mc.setScreen(null);
        }).server(p -> p.getServer().getTickManager().setTickRate(20));
    }

    private Step mask(String clip, int ticks, float[] cam, String id, float size, java.util.function.Consumer<ServerPlayerEntity> more, Runnable eyes) {
        return play(clip, ticks, cam, p -> {
            stage(p, 0);
            data(p).level = 50;
            Morph.teach(p, ZOO);
            Morph.become(p, data(p), "minecraft:" + id, size);
            more.accept(p);
        }, p -> {
        }, eyes);
    }

    void galaFilms() {
        only = ONLY;
        duskFilms();
        only = List.of();
        art("fc-bust", "bust", 420);
        art("fc-wanderer", "wanderer", 300);
        art("fc-water", "water", 300);
        art("fc-match", "match", 300);
        art("fc-earth", "earth", 300);
        play("fc-trace", 150, new float[]{22, 2, 2.6f, 0.5f}, p -> {
            stage(p, 0);
            hang(p, "minecraft:pointer", 6);
            Canvas.mark(p, "minecraft:pointer");
            go(p, 700.5, GROUND, 1.2, 0, -8);
        }, p -> {
        }, () -> hold(mc.player.getZ() < 4.6 ? "w" : ""));
        step("the wall is gone").ticks(20).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            sweep(p, 30);
            for (BlockPos b : BlockPos.iterate(694, GROUND, 7, 707, GROUND + 7, 7)) p.getServerWorld().setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        }).client(this::hold);
        play("fc-dance", 420, new float[]{118, 13, 5.2f, 0.2f}, p -> {
            stage(p, 0);
            spin(p, null);
        }, p -> spin(p, Items.MUSIC_DISC_CAT), () -> {
            if (Disco.partner(mc.player.getId()) > 0.9f && mc.player.age > 0 && ++clicks > 90 && (Net.flags(mc.player) & ShadowData.DANCE) == 0) tap();
            else hold();
        });
        play("fc-stal", 260, new float[]{118, 13, 5.2f, 0.2f}, p -> {
            stage(p, 0);
            spin(p, null);
        }, p -> spin(p, Items.MUSIC_DISC_STAL), () -> {
            if (Disco.partner(mc.player.getId()) > 0.9f && (Net.flags(mc.player) & ShadowData.DANCE) == 0) tap();
            else hold();
        });
        play("fc-pack", 320, new float[]{205, 17, 6.6f, 0.1f}, p -> {
            stage(p, 0);
            for (int i = 0; i < 4; i++) ShadowEntity.release(p, data(p), ShadowEntity.Mode.GUARD, p.getPos());
            Kennel.test(p, true, 80, "Смолка");
            spin(p, null);
        }, p -> spin(p, Items.MUSIC_DISC_PIGSTEP), () -> {
            if (Disco.partner(mc.player.getId()) > 0.9f && (Net.flags(mc.player) & ShadowData.DANCE) == 0) tap();
            else hold();
        });
        step("the music is over").ticks(20).client(this::hold).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            act(p, Net.RECALL);
            Kennel.test(p, false, 0, "");
            p.getServerWorld().setBlockState(BOX, Blocks.AIR.getDefaultState());
        });
        step("someone was here").ticks(280).server(p -> {
            stage(p, 90);
            Witness.off = false;
            p.getServer().getGameRules().get(GameRules.DO_MOB_GRIEFING).set(false, p.getServer());
            ServerWorld w = p.getServerWorld();
            w.setBlockState(new BlockPos(701, GROUND, 3), Blocks.CHEST.getDefaultState());
            go(p, FX - 42, GROUND, FZ, 90, 0);
            foe = mob(p, EntityType.CREEPER, FX + 9, FZ + 11);
        }).each(p -> {
            foe.refreshPositionAndAngles(foe.getX() - 0.034, GROUND, foe.getZ() - 0.03, 130, 0);
        }, () -> {
        });
        step("bang, far away").ticks(100).server(p -> {
            foe.setAiDisabled(false);
            ((CreeperEntity) foe).ignite();
        });
        // А тоді хтось заглянув у скриню: сам гравець, лише про це забув
        step("to the chest").ticks(90).server(p -> go(p, 696.5, GROUND, -3.5, -38, 10)).client(() -> {
            own();
            hold("w");
        }).each(p -> {
        }, () -> {
            Vec3d to = new Vec3d(701.5, GROUND + 0.6, 3.5).subtract(mc.player.getEyePos());
            mc.player.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setPitch((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalLength())));
            hold(to.horizontalLength() > 2.4 && mc.currentScreen == null ? "w" : "");
            if (to.horizontalLength() < 2.6 && mc.currentScreen == null && clicks++ == 0) click(1);
        });
        step("and away").ticks(60).client(() -> {
            if (mc.currentScreen != null) mc.player.closeHandledScreen();
            hold("s");
        });
        step("an hour later").ticks(150).client(this::hold);
        play("fc-witness", 330, new float[]{-14, 15, 5, 0.4f}, p -> {
            stage(p, 0);
            go(p, FX - 3.2, GROUND, FZ - 0.4, -50, 10);
            Witness.unsee(p);
        }, p -> {
        }, () -> hold("c"));
        step("nothing to hide").ticks(20).client(this::hold).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            Witness.off = true;
            p.getServerWorld().setBlockState(new BlockPos(701, GROUND, 3), Blocks.AIR.getDefaultState());
        });
        step("other worlds").ticks(80).server(p -> {
            stage(p, 0);
            worlds(p);
            Visits.reread(p);
            p.getServerWorld().setBlockState(new BlockPos(703, GROUND, 3), Blocks.CAMPFIRE.getDefaultState());
        });
        play("fc-guest", 420, null, p -> {
            stage(p, 0);
            p.getServerWorld().setTimeOfDay(12600);
            go(p, FX, GROUND, FZ, 0, 4);
        }, p -> {
            Guest g = Visits.call(p, card(p, Visits.Habit.MINER));
            g.refreshPositionAndAngles(FX + 0.6, GROUND, FZ + 13, 180, 0);
        }, () -> face(1.3, "", 0)).each(p -> {
            if (Visits.guest(p) != null) aim = Visits.guest(p).getPos();
        }, () -> face(1.3, "", 0)).at(250, () -> remote(p -> p.interact(Visits.guest(p), Hand.MAIN_HAND)));
        if (FILMS.isEmpty() || FILMS.contains("fc-guest")) step("he sits down").ticks(600).until(p -> Visits.guest(p).sits() && Visits.guest(p).squaredDistanceTo(703.5, GROUND, 3.5) < 10).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            p.getServerWorld().setTimeOfDay(13600);
            go(p, FX + 1, GROUND, FZ - 1, -20, 12);
        });
        play("fc-fire", 200, null, p -> p.getServerWorld().setTimeOfDay(13600), p -> {
        }, () -> {
        }).each(p -> {
            if (Visits.guest(p) != null) aim = Visits.guest(p).getPos();
        }, () -> face(0.7, "", 0));
        step("the guest is gone").ticks(20).server(p -> {
            p.getServer().getTickManager().setTickRate(20);
            if (Visits.guest(p) != null) Visits.guest(p).discard();
            forgetWorlds(p);
            p.getServerWorld().setBlockState(new BlockPos(703, GROUND, 3), Blocks.AIR.getDefaultState());
            sweep(p, 40);
        });
        mask("fc-spider", 190, new float[]{-35, 8, 5.8f, 0.3f}, "spider", 1, p -> go(p, WALL - 7, GROUND, 20.5, -90, 0), () -> {
            hold("w");
            if (mc.player.age % 10 == 0) LOG.info("SMOKE wall: {} v {} hits {} climbs {} flags {} looks {}", mc.player.getPos(), mc.player.getVelocity(), mc.player.horizontalCollision, mc.player.isClimbing(), Net.flags(mc.player), mc.player.getYaw());
        });
        mask("fc-bat", 200, new float[]{165, 2, 2.1f, 0.1f}, "bat", 1, p -> {
        }, () -> {
            hold(mc.player.getY() < GROUND + 5 ? "wj" : "w");
            mc.player.setPitch(-4);
            mc.player.setYaw(mc.player.getYaw() + 0.7f);
        }).at(2, () -> remote(p -> {
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
        }));
        Step size = mask("fc-size", 260, new float[]{150, 3, 8.4f, 0.9f}, "creeper", 1, p -> {
        }, () -> {
        });
        for (int i = 0; i < 5; i++) size.at(24 + i * 7, () -> press(GLFW.GLFW_KEY_LEFT_BRACKET));
        for (int i = 0; i < 18; i++) size.at(100 + i * 7, () -> press(GLFW.GLFW_KEY_RIGHT_BRACKET));
        Step shift = mask("fc-shift", 230, new float[]{118, 15, 4.9f, 0.4f}, "wolf", 1, p -> {
            Morph.become(p, data(p), "minecraft:iron_golem", 0);
            Morph.become(p, data(p), "minecraft:spider", 0);
            Morph.become(p, data(p), "minecraft:wolf", 0);
            for (int i = 0; i < 3; i++) victim(p, FX - 1.6 + 1.6 * i, FZ + 2.7 + (i == 1 ? 0.4 : 0));
        }, () -> {
        });
        for (int i = 0; i < 6; i++) shift.at(20 + i * 34, () -> mc.player.swingHand(Hand.MAIN_HAND)).at(22 + i * 34, () -> remote(p -> {
            for (HuskEntity h : p.getServerWorld().getEntitiesByClass(HuskEntity.class, p.getBoundingBox().expand(4), e -> true)) p.attack(h);
        })).at(38 + i * 34, () -> remote(p -> {
            java.util.Arrays.fill(data(p).readyAt, 0);
            data(p).energy = data(p).maxEnergy();
            act(p, Net.SKILL + Skill.SHIFT.ordinal());
        }));
        mask("fc-brood", 270, new float[]{62, 20, 7.2f, 0.2f}, "spider", 1, p -> {
            for (int i = 0; i < 3; i++) victim(p, FX - 2.4 + 2.4 * i, FZ + 6);
        }, () -> {
        }).at(16, () -> remote(p -> act(p, Net.SKILL + Skill.BROOD.ordinal()))).at(110, () -> remote(p -> act(p, Net.SKILL + Skill.GROW.ordinal())));
        Step box = mask("fc-wardrobe", 260, null, "enderman", 1, p -> {
        }, () -> {
        }).at(16, () -> mc.setScreen(new Masks()));
        for (int i = 0; i < 9; i++) box.at(50 + i * 18, () -> {
            if (mc.currentScreen != null) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
        });
        box.at(226, () -> {
            if (mc.currentScreen != null) mc.currentScreen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        play("fc-mix", 420, new float[]{74, 14, 5, 0.2f}, p -> {
            stage(p, 0);
            data(p).level = 50;
            Morph.teach(p, ELEMENTS);
            target(p, 2.3);
            turn(p, EntityType.SPIDER);
        }, p -> {
        }, () -> {
        }).each(p -> {
            EntityType<?>[] row = {EntityType.SPIDER, EntityType.BLAZE, EntityType.WITCH, EntityType.PHANTOM, EntityType.IRON_GOLEM, EntityType.CREEPER, EntityType.SPIDER};
            int t = beatsOf(p), i = t / 60;
            if (i >= row.length) return;
            if (t % 60 == 4 && i > 0) turn(p, row[i]);
            if (t % 60 == 26 && !husks.isEmpty()) {
                p.swingHand(Hand.MAIN_HAND, true);
                p.attack(husks.get(0));
            }
            for (HuskEntity h : husks) if (t % 60 == 2) {
                h.setHealth(400);
                h.clearStatusEffects();
                h.extinguish();
                h.refreshPositionAndAngles(FX + 1.9 * husks.indexOf(h), GROUND, FZ + 2.3 + 0.8 * husks.indexOf(h), 150, 0);
            }
        }, () -> {
        });
        play("fc-powers", 480, new float[]{122, 20, 8, 0.1f}, p -> {
            stage(p, 0);
            data(p).level = 50;
            Morph.teach(p, ELEMENTS);
            target(p, 5);
            turn(p, EntityType.SPIDER);
        }, p -> {
        }, () -> {
        }).each(p -> {
            EntityType<?>[] row = {EntityType.SPIDER, EntityType.EVOKER, EntityType.WARDEN, EntityType.WITCH, EntityType.WITHER_SKELETON, EntityType.IRON_GOLEM, EntityType.PHANTOM};
            int t = beatsOf(p), i = t / 66;
            if (i >= row.length) return;
            if (t % 66 == 3 && i > 0) turn(p, row[i]);
            if (t % 66 == 25) act(p, Net.SKILL + Skill.POWER.ordinal());
            if (t % 66 == 1) for (HuskEntity h : husks) {
                h.setHealth(400);
                h.refreshPositionAndAngles(FX + 1.9 * husks.indexOf(h), GROUND, FZ + 5 + 0.8 * husks.indexOf(h), 150, 0);
            }
        }, () -> {
        });
        play("fc-own", 322, new float[]{150, 20, 9, 0.1f}, p -> {
            stage(p, 0);
            sweep(p, 40);
        }, p -> {
        }, () -> {
        }).each(p -> {
            int[] what = {Net.Fx.SCREAM, Net.Fx.ROSES, Net.Fx.MOON, Net.Fx.SOULS, Net.Fx.UNCHAIN, Net.Fx.CRATER, Net.Fx.RIFT}, last = {30, 64, 26, 32, 30, 26, 20};
            float[] wide = {8, 5.5f, 6.5f, 8, 0.75f, 4.6f, 0.9f};
            int t = beatsOf(p), at = 6;
            for (int i = 0; i < what.length; i++) {
                if (t == at) ua.shadowself.ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, what[i], 0, wide[i], last[i]));
                at += last[i] + 16;
            }
        }, () -> {
        });
        step("curtain").ticks(10).client(() -> {
            hold();
            mc.setScreen(null);
        }).server(p -> p.getServer().getTickManager().setTickRate(20));
    }
}
