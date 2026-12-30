package ua.shadowself;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Звідки беруться гості: зі старих світів того самого гравця, що лежать поруч на диску. Читаються лише його власні речі, лічильники й назва світу,
 * нічого не змінюється й нікуди не надсилається. На чужому сервері гостей немає: там немає твоїх світів.
 */
public final class Visits {
    public enum Habit {
        MINER(5), FARMER(6), FIGHTER(99), FISHER(6), BUILDER(5), WANDERER(1);

        final int most;

        Habit(int most) {
            this.most = most;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Той світ в одній листівці: назва, день, смерті, вбиті, пройдено блоків, рівень тіні, до чого звик і скільки того було. */
    public record Postcard(String folder, String name, int days, int deaths, int kills, int walked, int shadow, Habit habit, int many, List<ItemStack> gear, ItemStack hand) {
        /** Одягти гостя в те, у чому гравець був там востаннє. */
        void dress(Guest g) {
            EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
            for (int i = 0; i < 4; i++) g.equipStack(slots[i], gear.get(i).copy());
            g.equipStack(EquipmentSlot.MAINHAND, hand.copy());
            for (EquipmentSlot s : EquipmentSlot.values()) g.setEquipmentDropChance(s, 0);
        }

        ItemStack card() {
            ItemStack s = new ItemStack(Items.PAPER);
            s.set(DataComponentTypes.CUSTOM_NAME, Text.translatable("guest.shadowself.card", name).styled(t -> t.withItalic(false).withColor(0xFFE9B0)));
            s.set(DataComponentTypes.LORE, new LoreComponent(List.of(line("guest.shadowself.card.days", days), line("guest.shadowself.card.habit." + habit.id(), many), line("guest.shadowself.card.end"))));
            s.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            return s;
        }

        private static Text line(String key, Object... args) {
            return Text.translatable(key, args).styled(t -> t.withItalic(true).withColor(0xBFA8E0));
        }
    }

    private record Kept(long day, List<String> seen) {
        static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Kept::day), Codec.STRING.listOf().fieldOf("seen").forGetter(Kept::seen)).apply(i, Kept::new));
    }

    private static AttachmentType<Kept> kept;
    private static final Map<UUID, List<Postcard>> CARDS = new HashMap<>();
    private static final Map<UUID, Guest> HERE = new HashMap<>();
    /** Для перевірки. */
    public static boolean off;

    private Visits() {
    }

    static void init() {
        kept = AttachmentRegistry.create(ShadowSelf.id("visits"), b -> b.persistent(Kept.CODEC).copyOnDeath());
    }

    static void clear() {
        CARDS.clear();
        HERE.clear();
    }

    // ---- Старі світи ----

    /** Раз за гру, осторонь від самої гри. */
    private static void read(ServerPlayerEntity p) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUuid();
        CARDS.put(id, List.of());
        if (server == null || server.isDedicated()) return;
        Path here = server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize(), all = here.getParent();
        if (all == null || !Files.isDirectory(all)) return;
        Util.getIoWorkerExecutor().execute(() -> {
            List<Postcard> list = new ArrayList<>();
            try (Stream<Path> s = Files.list(all)) {
                for (Path w : s.filter(x -> Files.isRegularFile(x.resolve("level.dat")) && !x.equals(here)).sorted(Comparator.comparingLong((Path x) -> x.resolve("level.dat").toFile().lastModified()).reversed()).limit(40).toList()) {
                    Postcard c = open(server, w, id);
                    if (c != null) list.add(c);
                }
            } catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger("shadowself").warn("Old worlds are shut", ex);
            }
            server.execute(() -> CARDS.put(id, List.copyOf(list)));
        });
    }

    /** Одна листівка; null, якщо цей гравець там не жив. */
    static Postcard open(MinecraftServer server, Path w, UUID id) {
        try {
            NbtCompound data = NbtIo.readCompressed(w.resolve("level.dat"), NbtSizeTracker.of(64L << 20)).getCompound("Data");
            Path own = w.resolve("playerdata").resolve(id + ".dat");
            NbtCompound p = Files.isRegularFile(own) ? NbtIo.readCompressed(own, NbtSizeTracker.of(64L << 20)) : data.getCompound("Player");
            if (p.isEmpty()) return null;
            int version = NbtHelper.getDataVersion(p, NbtHelper.getDataVersion(data, 1343)); // від 1.12 і новіші
            NbtCompound raw = p;
            p = DataFixTypes.PLAYER.update(server.getDataFixer(), p, version);
            List<ItemStack> gear = new ArrayList<>(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY)), bag = new ArrayList<>();
            int held = p.getInt("SelectedItemSlot");
            ItemStack hand = ItemStack.EMPTY;
            NbtList inv = p.getList("Inventory", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < inv.size(); i++) {
                NbtCompound c = inv.getCompound(i);
                int slot = c.getByte("Slot") & 255;
                ItemStack s = ItemStack.fromNbt(server.getRegistryManager(), c).orElse(ItemStack.EMPTY);
                if (s.isEmpty() || s.getItem() instanceof ShadowWeaponItem) continue;
                if (slot >= 100 && slot < 104) gear.set(slot - 100, s);
                else if (slot < 36) {
                    bag.add(s);
                    if (slot == held) hand = s;
                }
            }
            JsonObject stats = stats(w.resolve("stats").resolve(id + ".json"));
            int mined = sum(stats, "minecraft:mined"), used = sum(stats, "minecraft:used"), kills = one(stats, "minecraft:mob_kills"), fish = one(stats, "minecraft:fish_caught"), bred = one(stats, "minecraft:animals_bred"), deaths = one(stats, "minecraft:deaths");
            int crops = 0;
            for (String k : new String[]{"wheat", "carrots", "potatoes", "beetroots", "melon", "pumpkin", "sugar_cane", "nether_wart"}) crops += of(stats, "minecraft:mined", "minecraft:" + k);
            int walked = 0;
            for (String k : new String[]{"walk", "sprint", "horse", "boat", "aviate", "swim", "walk_on_water"}) walked += one(stats, "minecraft:" + k + "_one_cm") / 100;
            // До чого звик: кожне заняття міряється власною міркою
            float[] score = {mined / 900f, (crops + bred * 12) / 160f, kills / 110f, fish / 14f, used / 1100f, walked / 22000f};
            int best = 5;
            for (int i = 0; i < 6; i++) if (score[i] > score[best]) best = i;
            Habit habit = Habit.values()[best];
            int many = new int[]{mined, crops + bred, kills, fish, used, walked}[best];
            int days = (int) Math.max(1, data.getLong("DayTime") / 24000 + 1);
            int shadow = raw.getCompound("fabric:attachments").getCompound("shadowself:data").getInt("level");
            String name = data.getString("LevelName");
            if (days < 2 && gear.stream().allMatch(ItemStack::isEmpty) && mined < 200) return null; // там іще нікого не встигло бути
            return new Postcard(w.getFileName().toString(), name.isEmpty() ? w.getFileName().toString() : name, days, deaths, kills, walked, shadow, habit, many, gear, tool(habit, bag, hand));
        } catch (Exception ex) { // чужий чи зламаний світ: просто не прийде
            org.slf4j.LoggerFactory.getLogger("shadowself").info("No visitor from {}: {}", w.getFileName(), ex.toString());
            return null;
        }
    }

    /** У руках - те, чим там найбільше працював. */
    private static ItemStack tool(Habit h, List<ItemStack> bag, ItemStack hand) {
        for (ItemStack s : bag) {
            boolean good = switch (h) {
                case MINER -> s.isIn(ItemTags.PICKAXES);
                case FARMER -> s.isIn(ItemTags.HOES);
                case FIGHTER -> s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
                case FISHER -> s.isOf(Items.FISHING_ROD);
                case BUILDER -> s.isOf(Items.TORCH);
                case WANDERER -> s.isOf(Items.COMPASS) || s.isOf(Items.FILLED_MAP) || s.isOf(Items.SPYGLASS);
            };
            if (good) return s;
        }
        if (!hand.isEmpty() && h != Habit.BUILDER && h != Habit.FISHER) return hand;
        return new ItemStack(switch (h) {
            case MINER -> Items.STONE_PICKAXE;
            case FARMER -> Items.WOODEN_HOE;
            case FIGHTER -> Items.STONE_SWORD;
            case FISHER -> Items.FISHING_ROD;
            case BUILDER -> Items.TORCH;
            case WANDERER -> Items.STICK;
        });
    }

    private static JsonObject stats(Path f) {
        try {
            if (Files.isRegularFile(f)) return JsonParser.parseString(Files.readString(f)).getAsJsonObject().getAsJsonObject("stats");
        } catch (Exception ex) {
            // лічильників немає - гість просто мандрівник
        }
        return new JsonObject();
    }

    private static int of(JsonObject s, String group, String what) {
        JsonElement g = s == null ? null : s.get(group);
        JsonElement v = g == null || !g.isJsonObject() ? null : g.getAsJsonObject().get(what);
        return v == null ? 0 : v.getAsInt();
    }

    private static int one(JsonObject s, String what) {
        return of(s, "minecraft:custom", what);
    }

    private static int sum(JsonObject s, String group) {
        JsonElement g = s == null ? null : s.get(group);
        long n = 0;
        if (g != null && g.isJsonObject()) for (Map.Entry<String, JsonElement> e : g.getAsJsonObject().entrySet()) n += e.getValue().getAsInt();
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    // ---- Прихід ----

    static void tick(ServerPlayerEntity p) {
        if (off || !Rules.on(p.getServerWorld(), Rules.Rule.GUESTS)) return;
        if (!CARDS.containsKey(p.getUuid())) read(p);
        if (p.age % 100 != 0 || p.getWorld().getRegistryKey() != World.OVERWORLD) return;
        ServerWorld w = p.getServerWorld();
        long time = w.getTimeOfDay(), day = time / 24000;
        int hour = (int) (time % 24000);
        if (hour < 11600 || hour > 13400 || w.isThundering()) return;
        Guest g = HERE.get(p.getUuid());
        if (g != null && !g.isRemoved()) return;
        Kept k = p.getAttached(kept);
        // Перший гість - уже другого вечора, наступні не частіше, ніж раз на чотири дні
        if (k == null ? day < 1 : day - k.day < 4) return;
        if (p.getRandom().nextInt(k == null ? 3 : 7) != 0 || CARDS.get(p.getUuid()).isEmpty()) return;
        Postcard c = choose(p, k);
        if (c != null) come(p, c);
    }

    private static Postcard choose(ServerPlayerEntity p, Kept k) {
        List<Postcard> all = CARDS.getOrDefault(p.getUuid(), List.of()), fresh = new ArrayList<>(all);
        if (k != null) fresh.removeIf(c -> k.seen.contains(c.folder));
        List<Postcard> from = fresh.isEmpty() ? all : fresh;
        return from.isEmpty() ? null : from.get(p.getRandom().nextInt(from.size()));
    }

    static Guest come(ServerPlayerEntity p, Postcard c) {
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 24; i++) {
            double a = p.getRandom().nextFloat() * MathHelper.TAU, r = 20 + p.getRandom().nextInt(8) - i / 3.0;
            BlockPos at = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, BlockPos.ofFloored(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
            if (Math.abs(at.getY() - p.getY()) > 14 || !w.getFluidState(at.down()).isEmpty() || !w.getBlockState(at).getCollisionShape(w, at).isEmpty()) continue;
            Guest g = Guest.arrive(p, c, Vec3d.ofBottomCenter(at));
            HERE.put(p.getUuid(), g);
            Kept k = p.getAttached(kept);
            List<String> seen = new ArrayList<>(k == null ? List.of() : k.seen);
            seen.remove(c.folder);
            seen.add(c.folder);
            while (seen.size() > 60) seen.remove(0);
            p.setAttached(kept, new Kept(w.getTimeOfDay() / 24000, seen));
            return g;
        }
        return null;
    }

    // ---- Для перевірки ----

    public static List<Postcard> cards(ServerPlayerEntity p) {
        return CARDS.getOrDefault(p.getUuid(), List.of());
    }

    public static Guest guest(ServerPlayerEntity p) {
        return HERE.get(p.getUuid());
    }

    public static Guest call(ServerPlayerEntity p, Postcard c) {
        return come(p, c);
    }

    public static void reread(ServerPlayerEntity p) {
        read(p);
    }
}
