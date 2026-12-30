package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Пліткарі. Опівдні, коли тіні найкоротші, тіні двох селян зливаються й шепочуться. Ляж своєю поруч і дізнаєшся, хто що закопав і де.
 */
public final class Gossip {
    /** Скільки балакають, скільки треба слухати, як близько лягти. */
    private static final int LONG = 20 * 60, LISTEN = 70;
    private static final double NEAR = 3.4;
    /** Хто міг щось закопати: ремесло каже, що там лежить. */
    private static final String[] WHO = {"farmer", "librarian", "cleric", "fisherman", "butcher", "mason", "weaponsmith", "cartographer"};

    record Stash(BlockPos pos, int who) {
        static final Codec<Stash> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("pos").forGetter(Stash::pos), Codec.INT.fieldOf("who").forGetter(Stash::who)).apply(i, Stash::new));
    }

    private static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("day", -1L).forGetter(d -> d.day), Codec.INT.optionalFieldOf("found", 0).forGetter(d -> d.found),
                Stash.CODEC.listOf().optionalFieldOf("stashes", List.of()).forGetter(d -> d.stashes)).apply(i, Data::new));
        long day;
        int found;
        final List<Stash> stashes;

        Data(long day, int found, List<Stash> stashes) {
            this.day = day;
            this.found = found;
            this.stashes = new ArrayList<>(stashes);
        }
    }

    private static final class Talk {
        VillagerEntity a, b;
        int t, heard;
    }

    private static AttachmentType<Data> type;
    private static final Map<UUID, Talk> ON = new HashMap<>();
    private static final Map<UUID, Wonder> MARKS = new HashMap<>();

    private Gossip() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("gossip"), b -> b.persistent(Data.CODEC).initializer(() -> new Data(-1, 0, List.of())).copyOnDeath());
    }

    static void clear() {
        ON.clear();
        MARKS.clear();
    }

    private static boolean noon(ServerWorld w) {
        long t = Math.floorMod(w.getTimeOfDay(), 24000L);
        return t > 4800 && t < 7600 && !w.isRaining();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.getWorld().getRegistryKey() != World.OVERWORLD) return;
        ServerWorld w = p.getServerWorld();
        Talk k = ON.get(p.getUuid());
        if (k != null) {
            if (!talk(p, d, w, k)) {
                hush(w, k);
                ON.remove(p.getUuid());
            }
        } else if (p.age % 50 == 11 && noon(w) && p.getAttachedOrCreate(type).day < w.getTimeOfDay() / 24000 && Wonder.may(p)) meet(p, w);
        if (p.age % 20 == 5) dig(p, w);
    }

    private static boolean fits(VillagerEntity v) {
        return v.isAlive() && !v.isBaby() && !v.isSleeping() && !v.hasCustomer() && v.isOnGround() && v.getWorld().isSkyVisible(v.getBlockPos().up());
    }

    private static void meet(ServerPlayerEntity p, ServerWorld w) {
        List<VillagerEntity> all = w.getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(20, 8, 20), Gossip::fits);
        for (VillagerEntity a : all) for (VillagerEntity b : all) if (a.getId() < b.getId() && a.squaredDistanceTo(b) < 36 && Math.abs(a.getY() - b.getY()) < 1.2 && begin(p, a, b)) return;
    }

    public static boolean begin(ServerPlayerEntity p, VillagerEntity a, VillagerEntity b) {
        if (ON.containsKey(p.getUuid())) return false;
        Talk k = new Talk();
        k.a = a;
        k.b = b;
        ON.put(p.getUuid(), k);
        send(p.getServerWorld(), k, LONG);
        return true;
    }

    private static void send(ServerWorld w, Talk k, int ticks) {
        for (ServerPlayerEntity o : w.getPlayers()) if (o.squaredDistanceTo(k.a) < 60 * 60) ServerPlayNetworking.send(o, new Net.Whispers(k.a.getId(), k.b.getId(), ticks));
    }

    private static void hush(ServerWorld w, Talk k) {
        send(w, k, 0);
    }

    static Vec3d middle(Talk k) {
        return k.a.getPos().lerp(k.b.getPos(), 0.5);
    }

    private static boolean talk(ServerPlayerEntity p, ShadowData d, ServerWorld w, Talk k) {
        k.t++;
        if (k.t > LONG || k.a.isRemoved() || k.b.isRemoved() || !k.a.isAlive() || !k.b.isAlive() || k.a.hasCustomer() || k.b.hasCustomer() || k.a.squaredDistanceTo(k.b) > 90 || p.squaredDistanceTo(k.a) > 40 * 40 || !noon(w)) return false;
        for (int i = 0; i < 2; i++) { // стоять, як стояли, і дивляться одне на одного
            VillagerEntity v = i == 0 ? k.a : k.b, o = i == 0 ? k.b : k.a;
            double far = v.squaredDistanceTo(o);
            v.getBrain().forget(MemoryModuleType.WALK_TARGET);
            if (far > 3.2 * 3.2 && k.t < 200) v.getNavigation().startMovingTo(o, 0.5);
            else v.getNavigation().stop();
            v.getLookControl().lookAt(o, 30, 30);
        }
        Vec3d mid = middle(k);
        if (k.t % 46 == 0) w.playSound(null, mid.x, mid.y, mid.z, ModSounds.WHISPER, net.minecraft.sound.SoundCategory.NEUTRAL, 0.55f, 1.2f + 0.3f * w.random.nextFloat());
        double far = p.getPos().distanceTo(mid);
        if (k.t == 60 && far < 16) ShadowLogic.say(p, "gossip_near");
        if (far < 6 && p.isSprinting()) { // тупотиш
            ShadowLogic.say(p, "gossip_loud");
            miss(p, w);
            return false;
        }
        boolean lies = far < NEAR && (p.isSneaking() || d.has(ShadowData.PRONE) || d.has(ShadowData.PUDDLE));
        k.heard = lies ? k.heard + 1 : Math.max(0, k.heard - 2);
        if (lies && k.heard % 14 == 1) ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, p.getPos().lerp(mid, 0.45), 0.7f, 0, 22));
        if (k.heard < LISTEN) return true;
        hear(p, w, k);
        return false;
    }

    private static void miss(ServerPlayerEntity p, ServerWorld w) {
        Data a = p.getAttachedOrCreate(type);
        a.day = w.getTimeOfDay() / 24000;
        p.setAttached(type, a);
    }

    private static void hear(ServerPlayerEntity p, ServerWorld w, Talk k) {
        miss(p, w);
        Vec3d mid = middle(k);
        int who = w.random.nextInt(WHO.length);
        BlockPos at = bury(w, mid, who);
        Path.done(p, Path.GOSSIP);
        Lore.open(p, Lore.Page.GOSSIP);
        ShadowLogic.sound(p, ModSounds.WHISPER, 1.6f);
        if (at == null) { // нема де закопати: просто плітка
            ShadowLogic.speak(p, "gossip.idle." + w.random.nextInt(4), 0xFFD9A0);
            return;
        }
        Data a = p.getAttachedOrCreate(type);
        a.stashes.add(new Stash(at, who));
        while (a.stashes.size() > 6) a.stashes.remove(0);
        p.setAttached(type, a);
        int steps = (int) Math.round(Math.sqrt(at.getSquaredDistance(mid.x, at.getY(), mid.z)));
        ShadowLogic.speak(p, "gossip." + w.random.nextInt(4), 0xFFD9A0, Text.translatable("entity.minecraft.villager." + WHO[who]), side(mid, at), steps);
    }

    /** Бік світу словами. */
    private static Text side(Vec3d from, BlockPos to) {
        int i = Math.floorMod(Math.round((float) Math.toDegrees(MathHelper.atan2(to.getZ() + 0.5 - from.z, to.getX() + 0.5 - from.x)) / 45), 8);
        return Text.translatable("side.shadowself." + new String[]{"e", "se", "s", "sw", "w", "nw", "n", "ne"}[i]);
    }

    /** Скриня під двома блоками землі. */
    private static BlockPos bury(ServerWorld w, Vec3d mid, int who) {
        for (int i = 0; i < 60; i++) {
            double t = w.random.nextDouble() * Math.PI * 2, r = 16 + w.random.nextDouble() * 28;
            BlockPos b = BlockPos.ofFloored(mid.x + Math.cos(t) * r, 0, mid.z + Math.sin(t) * r);
            if (!w.isChunkLoaded(b)) continue;
            b = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, b).down();
            if (Math.abs(b.getY() - mid.y) > 10) continue;
            boolean good = true;
            for (int y = 0; y <= 2 && good; y++) {
                BlockState s = w.getBlockState(b.down(y));
                good = s.isIn(BlockTags.DIRT) || s.isOf(Blocks.SAND) || s.isOf(Blocks.GRAVEL) || s.isOf(Blocks.RED_SAND) || y > 0 && s.isIn(BlockTags.BASE_STONE_OVERWORLD);
            }
            if (!good) continue;
            BlockPos at = b.down(2).toImmutable();
            w.setBlockState(at, Blocks.CHEST.getDefaultState(), Block.NOTIFY_LISTENERS);
            if (!(w.getBlockEntity(at) instanceof ChestBlockEntity c)) continue;
            fill(w, c, who);
            return at;
        }
        return null;
    }

    private static void fill(ServerWorld w, ChestBlockEntity c, int who) {
        Object[] own = switch (WHO[who]) {
            case "farmer" -> new Object[]{Items.GOLDEN_CARROT, 5, Items.PUMPKIN_PIE, 4, Items.CAKE, 1, Items.HONEY_BOTTLE, 2, Items.GOLDEN_APPLE, 1};
            case "librarian" -> new Object[]{Items.BOOK, 6, Items.LAPIS_LAZULI, 12, Items.EXPERIENCE_BOTTLE, 8, Items.NAME_TAG, 1, ModItems.PAGE, 1};
            case "cleric" -> new Object[]{Items.ENDER_PEARL, 4, Items.GLOWSTONE, 5, Items.EXPERIENCE_BOTTLE, 6, Items.GHAST_TEAR, 1, Items.NETHER_WART, 6};
            case "fisherman" -> new Object[]{Items.NAUTILUS_SHELL, 2, Items.PRISMARINE_CRYSTALS, 8, Items.COOKED_SALMON, 9, Items.SADDLE, 1, Items.LILY_PAD, 5};
            case "butcher" -> new Object[]{Items.COOKED_BEEF, 14, Items.RABBIT_FOOT, 1, Items.LEATHER, 8, Items.IRON_AXE, 1, Items.BONE_BLOCK, 4};
            case "mason" -> new Object[]{Items.QUARTZ_BLOCK, 12, Items.TERRACOTTA, 16, Items.AMETHYST_BLOCK, 4, Items.DIAMOND, 1, Items.CALCITE, 16};
            case "weaponsmith" -> new Object[]{Items.IRON_INGOT, 9, Items.DIAMOND, 2, Items.OBSIDIAN, 4, Items.IRON_SWORD, 1, Items.GOLD_INGOT, 6};
            default -> new Object[]{Items.COMPASS, 1, Items.SPYGLASS, 1, Items.ENDER_PEARL, 2, Items.GLASS_PANE, 12, Items.RECOVERY_COMPASS, 1};
        };
        for (int i = 0; i < own.length; i += 2) {
            if (i >= 4 && w.random.nextInt(3) == 0) continue;
            int n = (int) own[i + 1];
            put(w, c, new ItemStack((Item) own[i], Math.max(1, n - w.random.nextInt(n / 2 + 1))));
        }
        put(w, c, new ItemStack(Items.EMERALD, 4 + w.random.nextInt(9)));
        put(w, c, new ItemStack(ModItems.ESSENCE, 1 + w.random.nextInt(3)));
    }

    private static void put(ServerWorld w, ChestBlockEntity c, ItemStack s) {
        for (int i = 0; i < 12; i++) {
            int at = w.random.nextInt(c.size());
            if (!c.getStack(at).isEmpty()) continue;
            c.setStack(at, s);
            return;
        }
    }

    // ---- Схованка ----

    /** Поблизу схованки на землі дихає тінь; відкрив скриню - знайшов. */
    private static void dig(ServerPlayerEntity p, ServerWorld w) {
        Data a = p.getAttached(type);
        Wonder mark = MARKS.get(p.getUuid());
        if (a == null || a.stashes.isEmpty()) {
            if (mark != null) mark.discard();
            MARKS.remove(p.getUuid());
            return;
        }
        Stash near = null;
        for (Stash s : a.stashes) if (s.pos.isWithinDistance(p.getPos(), 22)) near = s;
        if (near == null) {
            if (mark != null) mark.discard();
            MARKS.remove(p.getUuid());
            return;
        }
        boolean there = w.getBlockState(near.pos).isOf(Blocks.CHEST), opened = there && p.currentScreenHandler instanceof net.minecraft.screen.GenericContainerScreenHandler g && g.getInventory() == w.getBlockEntity(near.pos);
        if (!there || opened) {
            a.stashes.remove(near);
            if (opened) {
                a.found++;
                ShadowLogic.task(p, "stash", 0.1f);
                ShadowLogic.say(p, "stash_found");
                Path.done(p, Path.STASH);
                Lore.say(p, Lore.Line.GOSSIP);
            }
            p.setAttached(type, a);
            if (mark != null) mark.discard();
            MARKS.remove(p.getUuid());
            return;
        }
        if (mark != null && !mark.isRemoved()) return;
        BlockPos top = near.pos.up(3);
        Vec3d at = Skills.ground(w, Vec3d.ofBottomCenter(top).add(0, 1, 0));
        Wonder m = Wonder.make(w, Wonder.Kind.CACHE, at, (near.pos.hashCode() & 255) * 1.4f, near.who, p);
        m.mind = e -> {
            if (p.isRemoved() || p.getWorld() != w || e.squaredDistanceTo(p) > 40 * 40) e.discard();
        };
        MARKS.put(p.getUuid(), m);
    }

    /** Для перевірки. */
    public static BlockPos stash(ServerPlayerEntity p) {
        Data a = p.getAttached(type);
        return a == null || a.stashes.isEmpty() ? null : a.stashes.get(a.stashes.size() - 1).pos;
    }

    public static int found(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type).found;
    }

    public static boolean talking(ServerPlayerEntity p) {
        return ON.containsKey(p.getUuid());
    }
}
