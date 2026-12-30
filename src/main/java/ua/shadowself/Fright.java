package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillageGossipType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Сон замість когось. Селянинові сняться жахіття: темний дим над подушкою. Торкнешся, і опинишся в його сні.
 * А хто спить спокійно або не спить зовсім, того тінь просто налякає: заверещить, побіжить і щось загубить.
 */
public final class Fright {
    private static AttachmentType<Long> healed;
    /** Скільки разів і якого дня лякав; golem не залізний. */
    private static final Map<UUID, long[]> COUNT = new HashMap<>();
    private static final Map<UUID, Long> ROBBED = new HashMap<>();

    private Fright() {
    }

    static void init() {
        healed = AttachmentRegistry.create(ShadowSelf.id("sleeps_well"), b -> b.persistent(Codec.LONG));
    }

    static void clear() {
        COUNT.clear();
        ROBBED.clear();
    }

    private static long night(ServerWorld w) {
        return (w.getTimeOfDay() + 6000) / 24000;
    }

    /** Чи сниться йому цієї ночі погане. */
    public static boolean troubled(VillagerEntity v) {
        long n = night((ServerWorld) v.getWorld());
        return v.isSleeping() && !v.isBaby() && v.getAttachedOrElse(healed, -1L) < n && Math.floorMod(v.getUuid().getLeastSignificantBits() * 31 + n * 17, 3) == 0;
    }

    /** Кілька ночей спатиме спокійно. */
    static void heal(VillagerEntity v) {
        v.setAttached(healed, night((ServerWorld) v.getWorld()) + 8);
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        LivingEntity t = ShadowLogic.lookTarget(p, p, 7);
        if (!(t instanceof VillagerEntity v)) {
            ShadowLogic.say(p, "dream_who");
            return false;
        }
        if (troubled(v)) {
            Dreams.visit(p, v);
            Lore.open(p, Lore.Page.NIGHTMARE);
            return true;
        }
        if (v.isBaby()) {
            ShadowLogic.say(p, "scare_baby");
            return false;
        }
        scare(p, d, v);
        return true;
    }

    static void scare(ServerPlayerEntity p, ShadowData d, VillagerEntity v) {
        ServerWorld w = p.getServerWorld();
        if (v.isSleeping()) v.wakeUp();
        Vec3d back = v.getPos().subtract(Vec3d.fromPolar(0, v.getYaw()).multiply(1.1));
        Wonder loom = Wonder.make(w, Wonder.Kind.FEAR, back, v.getYaw(), v.getId(), p); // тінь виростає в нього за спиною
        loom.part(1);
        loom.stage(2);
        loom.mind = e -> {
            if (e.age > 34) e.discard();
        };
        ShadowLogic.sound(v, ModSounds.WHISPER, 0.6f);
        Skills.after(p, 11, () -> {
            if (!v.isAlive()) return;
            v.playSound(SoundEvents.ENTITY_VILLAGER_HURT, 1.6f, 1.35f);
            v.setVelocity(v.getVelocity().x, 0.42, v.getVelocity().z);
            v.velocityModified = true;
            List<VillagerEntity> near = w.getEntitiesByClass(VillagerEntity.class, v.getBoundingBox().expand(6), e -> e != v && !e.isSleeping() && e.isAlive());
            Echoes.flee(p, List.of(v), v.getPos().add(p.getPos().subtract(v.getPos()).multiply(0.4)), 130, 0.95);
            if (!near.isEmpty()) Echoes.flee(p, near, v.getPos(), 60, 0.8); // паніка чіпка
            long day = Rifts.day(w.getServer().getOverworld());
            if (ROBBED.getOrDefault(v.getUuid(), -1L) != day && v.getRandom().nextFloat() < 0.6f) {
                ROBBED.put(v.getUuid(), day);
                v.dropStack(trifle(v));
            }
            v.getGossip().startGossip(p.getUuid(), VillageGossipType.MINOR_NEGATIVE, 5);
            long[] c = COUNT.computeIfAbsent(p.getUuid(), k -> new long[2]);
            if (c[0] != day) {
                c[0] = day;
                c[1] = 0;
            }
            if (++c[1] >= 4) for (IronGolemEntity g : w.getEntitiesByClass(IronGolemEntity.class, v.getBoundingBox().expand(20), LivingEntity::isAlive)) { // досить із нього цих жартів
                g.setTarget(p);
                ShadowLogic.say(p, "scare_golem");
            }
        });
        ShadowLogic.say(p, "scared");
        Path.done(p, Path.SCARE);
        Lore.say(p, Lore.Line.SCARE);
    }

    /** Що випало з кишені: кожному ремеслу своє. */
    static ItemStack trifle(VillagerEntity v) {
        Item[] own = switch (Registries.VILLAGER_PROFESSION.getId(v.getVillagerData().getProfession()).getPath()) {
            case "farmer" -> new Item[]{Items.BREAD, Items.CARROT, Items.PUMPKIN_PIE};
            case "librarian" -> new Item[]{Items.PAPER, Items.BOOK, Items.INK_SAC};
            case "cleric" -> new Item[]{Items.REDSTONE, Items.GLOWSTONE_DUST, Items.LAPIS_LAZULI};
            case "fisherman" -> new Item[]{Items.COD, Items.STRING, Items.SALMON};
            case "fletcher" -> new Item[]{Items.ARROW, Items.FEATHER, Items.FLINT};
            case "shepherd" -> new Item[]{Items.WHITE_WOOL, Items.SHEARS, Items.BLUE_DYE};
            case "butcher" -> new Item[]{Items.COOKED_PORKCHOP, Items.RABBIT_STEW, Items.SWEET_BERRIES};
            case "cartographer" -> new Item[]{Items.PAPER, Items.GLASS_PANE, Items.COMPASS};
            case "leatherworker" -> new Item[]{Items.LEATHER, Items.RABBIT_HIDE, Items.SADDLE};
            case "mason" -> new Item[]{Items.BRICK, Items.CLAY_BALL, Items.QUARTZ};
            case "armorer", "toolsmith", "weaponsmith" -> new Item[]{Items.IRON_NUGGET, Items.COAL, Items.IRON_INGOT};
            default -> new Item[]{Items.EMERALD, Items.APPLE, Items.POTATO};
        };
        return v.getRandom().nextInt(4) == 0 ? new ItemStack(Items.EMERALD) : new ItemStack(own[v.getRandom().nextInt(own.length)], 1);
    }

    /** Дим над тими, кому погано спиться: видно здалеку. */
    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 8 != 3 || Abyss.within(p) || d.level < Skill.DREAM.level || p.getServerWorld().isDay()) return;
        ServerWorld w = p.getServerWorld();
        for (VillagerEntity v : w.getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(18, 8, 18), VillagerEntity::isSleeping)) {
            if (!troubled(v)) continue;
            w.spawnParticles(ModParticles.WISP, v.getX(), v.getY() + 0.75, v.getZ(), 3, 0.22, 0.16, 0.22, 0.012);
            if (v.getRandom().nextInt(16) == 0) v.playSound(ModSounds.WHISPER, 0.35f, 0.6f);
            if (p.squaredDistanceTo(v) < 36 && p.age % 800 == 3) ShadowLogic.say(p, "dream_near", net.minecraft.text.Text.keybind("key.shadowself.skill4"));
        }
    }
}
