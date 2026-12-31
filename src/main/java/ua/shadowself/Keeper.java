package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Тінь лишається вдома. Гравець вийшов, а вона сідає біля хати: стереже від мобів, махає своїм, передає залишене слово,
 * береже подарунки й чужі слова у відповідь, а коли господар вернеться - розповідає, хто був і що робив.
 */
public final class Keeper {
    private static final int LEVEL = 5, SEEN = 40, HOME = 24, GIFTS = 9, WORDS = 12;

    /** Одне сидіння: де, від кого, що передати й що вже сталося. */
    public static final class Watch {
        private static final Codec<Watch> CODEC = RecordCodecBuilder.create(i -> i.group(
                Uuids.INT_STREAM_CODEC.fieldOf("id").forGetter(w -> w.id),
                Codec.STRING.fieldOf("name").forGetter(w -> w.name),
                Codec.STRING.optionalFieldOf("skin", "").forGetter(w -> w.skin),
                Codec.STRING.optionalFieldOf("sign", "").forGetter(w -> w.sign),
                Identifier.CODEC.fieldOf("world").forGetter(w -> w.world),
                Vec3d.CODEC.fieldOf("pos").forGetter(w -> w.pos),
                Codec.FLOAT.fieldOf("yaw").forGetter(w -> w.yaw),
                Codec.INT.optionalFieldOf("level", 1).forGetter(w -> w.level),
                Codec.STRING.optionalFieldOf("word", "").forGetter(w -> w.word),
                Codec.STRING.listOf().optionalFieldOf("answers", List.of()).forGetter(w -> w.answers),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("log", Map.of()).forGetter(w -> w.log),
                ItemStack.CODEC.listOf().optionalFieldOf("gifts", List.of()).forGetter(w -> w.gifts),
                Codec.INT.optionalFieldOf("drove", 0).forGetter(w -> w.drove)
        ).apply(i, Watch::new));

        public final UUID id;
        public final String name;
        final String skin, sign;
        public final Identifier world;
        public final Vec3d pos;
        public final float yaw;
        final int level;
        public final String word;
        public final List<String> answers = new ArrayList<>();
        /** Хто що робив: «came:Olena», «chest:Olena», «dug:Olena», «hit:Olena» - скільки разів. */
        public final Map<String, Integer> log = new LinkedHashMap<>();
        public final List<ItemStack> gifts = new ArrayList<>();
        public int drove;
        // Не зберігається
        HomeShade shade;
        final Map<UUID, Long> greeted = new HashMap<>();

        Watch(UUID id, String name, String skin, String sign, Identifier world, Vec3d pos, float yaw, int level, String word, List<String> answers, Map<String, Integer> log, List<ItemStack> gifts, int drove) {
            this.id = id;
            this.name = name;
            this.skin = skin;
            this.sign = sign;
            this.world = world;
            this.pos = pos;
            this.yaw = yaw;
            this.level = level;
            this.word = word;
            this.answers.addAll(answers);
            this.log.putAll(log);
            this.gifts.addAll(gifts);
            this.drove = drove;
        }

        void note(String what, ServerPlayerEntity by) {
            log.merge(what + ":" + by.getGameProfile().getName(), 1, Integer::sum);
        }

        public HomeShade shade() {
            return shade == null || shade.isRemoved() ? null : shade;
        }
    }

    private static AttachmentType<List<Watch>> type;
    private static AttachmentType<String> word;
    /** «Тінь, передай: буду ввечері», «тінь, скажи всім що я в шахті», "shadow, tell them: back soon". */
    private static final Pattern LEAVE = Pattern.compile("^\\s*(?:тінь|тінько|shadow)[,\\s]+(?:передай(?: усім| всім)?|скажи всім|скажи усім|tell them|pass on)\\s*[:,\\-]?\\s*(.*)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ANSWER = Pattern.compile("^\\s*(?:тінь[,\\s]+|shadow[,\\s]+)?(?:передай|скажи (?:йому|їй)|tell (?:him|her)|pass on)\\s*[:,\\-]?\\s*(.+)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private Keeper() {
    }

    static void init() {
        type = AttachmentRegistry.createPersistent(ShadowSelf.id("keepers"), Watch.CODEC.listOf());
        word = AttachmentRegistry.create(ShadowSelf.id("left_word"), b -> b.persistent(Codec.STRING).copyOnDeath());
        PlayerBlockBreakEvents.AFTER.register((w, p, pos, state, be) -> {
            if (p instanceof ServerPlayerEntity s) saw(s, pos, "dug");
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand == net.minecraft.util.Hand.MAIN_HAND && player instanceof ServerPlayerEntity p && !p.isSneaking() && world.getBlockEntity(hit.getBlockPos()) instanceof LootableContainerBlockEntity) saw(p, hit.getBlockPos(), "chest");
            return ActionResult.PASS;
        });
    }

    private static List<Watch> all(MinecraftServer s) {
        List<Watch> list = s.getOverworld().getAttached(type);
        if (!(list instanceof ArrayList)) s.getOverworld().setAttached(type, list = list == null ? new ArrayList<>() : new ArrayList<>(list));
        return list;
    }

    /** Хто сидить замість цього гравця, або null. */
    public static Watch of(MinecraftServer s, UUID id) {
        for (Watch w : all(s)) if (w.id.equals(id)) return w;
        return null;
    }

    static void clear() {
    }

    // ---- Вийшов і вернувся ----

    static void leave(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        MinecraftServer s = p.getServer();
        ServerWorld w = p.getServerWorld();
        if (d.level < LEVEL || p.isSpectator() || p.getHealth() <= 0 || !Rules.on(w, Rules.Rule.KEEPER) || Carry.of(p) != null || Lent.away(p)) return;
        Vec3d at = p.getPos();
        float yaw = p.getYaw();
        BlockPos bed = p.getSpawnPointPosition();
        boolean far = bed != null && (p.getSpawnPointDimension() != w.getRegistryKey() || bed.getSquaredDistance(at) > HOME * HOME);
        if (far) { // пішов далеко від дому: сідає не тут, а біля ліжка
            w = s.getWorld(p.getSpawnPointDimension());
            if (w == null) return;
            at = beside(w, bed);
            if (at == null) return;
            yaw = (float) Math.toDegrees(Math.atan2(bed.getX() + 0.5 - at.x, at.z - bed.getZ() - 0.5));
        } else if (w.getRegistryKey() == Abyss.WORLD) return; // у Безодні своя домівка: там він сидить біля вогнища
        else at = floor(w, at);
        if (at == null) return;
        String skin = "", sign = "";
        for (var q : p.getGameProfile().getProperties().get("textures")) {
            skin = q.value();
            sign = q.signature() == null ? "" : q.signature();
        }
        all(s).removeIf(o -> {
            if (!o.id.equals(p.getUuid())) return false;
            if (o.shade() != null) o.shade.discard();
            return true;
        });
        all(s).add(new Watch(p.getUuid(), p.getGameProfile().getName(), skin, sign, w.getRegistryKey().getValue(), at, yaw, d.level, p.getAttachedOrElse(word, ""), List.of(), Map.of(), List.of(), 0));
    }

    private static Vec3d floor(World w, Vec3d at) {
        BlockPos.Mutable b = new BlockPos.Mutable(at.x, at.y + 0.2, at.z);
        for (int i = 0; i < 12; i++) {
            if (!w.getFluidState(b).isEmpty()) return null;
            b.move(0, -1, 0);
            var shape = w.getBlockState(b).getCollisionShape(w, b);
            if (!shape.isEmpty()) return new Vec3d(at.x, b.getY() + shape.getMax(net.minecraft.util.math.Direction.Axis.Y), at.z);
        }
        return null;
    }

    private static Vec3d beside(ServerWorld w, BlockPos bed) {
        w.getChunk(bed);
        for (int r = 1; r <= 3; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            BlockPos q = bed.add(dx, 0, dz);
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r || !w.getBlockState(q).getCollisionShape(w, q).isEmpty() || !w.getBlockState(q.up()).getCollisionShape(w, q.up()).isEmpty()) continue;
            if (w.getBlockState(q.down()).getCollisionShape(w, q.down()).isEmpty()) continue;
            return Vec3d.ofBottomCenter(q);
        }
        return null;
    }

    /** Повернувся: тінь стікає до нього й розказує, що було. */
    static void join(ServerPlayerEntity p) {
        MinecraftServer s = p.getServer();
        Watch w = of(s, p.getUuid());
        if (w == null) return;
        all(s).remove(w);
        if (w.shade() != null) w.shade.leave();
        ShadowTasks.run(t -> {
            if (p.isDisconnected()) {
                Watch again = of(s, p.getUuid());
                if (again != null) again.gifts.addAll(w.gifts); // вийшов, не дослухавши: подарунки не пропадуть
                return false;
            }
            if (t < 70) return true;
            report(p, w);
            return false;
        });
    }

    private static void report(ServerPlayerEntity p, Watch w) {
        if (w.log.isEmpty() && w.drove == 0 && w.answers.isEmpty() && w.gifts.isEmpty()) return;
        ShadowLogic.speak(p, "keeper.back", 0);
        p.sendMessage(Text.translatable("keeper.shadowself.title").withColor(0xFFD98A), false);
        w.log.forEach((k, n) -> {
            int at = k.indexOf(':');
            p.sendMessage(Text.literal(" • ").append(Text.translatable("keeper.shadowself.log." + k.substring(0, at), k.substring(at + 1), n)).withColor(0xCDBBEE), false);
        });
        if (w.drove > 0) p.sendMessage(Text.literal(" • ").append(Text.translatable("keeper.shadowself.drove", w.drove)).withColor(0xCDBBEE), false);
        for (String a : w.answers) p.sendMessage(Text.literal(" “ ").append(a).append(" ”").withColor(0xF0E4FF), false);
        for (ItemStack g : w.gifts) p.getInventory().offerOrDrop(g.copy());
        if (!w.gifts.isEmpty()) p.sendMessage(Text.translatable("keeper.shadowself.gifts", w.gifts.size()).withColor(0xFFD98A), false);
        ShadowLogic.sound(p, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f);
        Path.done(p, Path.KEEPER);
        Lore.open(p, Lore.Page.KEEPER);
    }

    // ---- Щотіка ----

    static void tick(MinecraftServer s) {
        if (s.getTicks() % 20 != 0) return;
        for (Watch q : List.copyOf(all(s))) {
            ServerWorld w = s.getWorld(RegistryKey.of(RegistryKeys.WORLD, q.world));
            if (w == null) continue;
            boolean seen = false;
            for (ServerPlayerEntity p : w.getPlayers()) seen |= p.squaredDistanceTo(q.pos) < SEEN * SEEN;
            HomeShade e = q.shade();
            if (!seen || !w.shouldTickEntity(BlockPos.ofFloored(q.pos))) {
                if (e != null) e.discard();
                q.shade = null;
                continue;
            }
            if (e == null) {
                e = q.shade = new HomeShade(ModEntities.HOME_SHADE, w);
                e.owner = q.id;
                e.home = q.pos;
                e.homeYaw = q.yaw;
                e.level = q.level;
                NbtCompound n = new NbtCompound();
                n.putUuid("id", q.id);
                n.putString("name", q.name);
                n.putString("skin", q.skin);
                n.putString("sign", q.sign);
                e.who(n);
                e.refreshPositionAndAngles(q.pos.x, q.pos.y, q.pos.z, q.yaw, 0);
                e.setBodyYaw(q.yaw);
                e.setHeadYaw(q.yaw);
                w.spawnEntity(e);
            }
            for (ServerPlayerEntity p : w.getPlayers()) if (!p.isSpectator() && p.squaredDistanceTo(e) < 7 * 7 && e.foe == null && e.canSee(p)) greet(q, e, p);
        }
    }

    private static void greet(Watch q, HomeShade e, ServerPlayerEntity p) {
        long now = p.getWorld().getTime();
        Long was = q.greeted.get(p.getUuid());
        if (was != null && now - was < 20 * 60 * 3 && now >= was) {
            return;
        }
        q.greeted.put(p.getUuid(), now);
        if (was == null || now - was > 20 * 60 * 10) q.note("came", p);
        e.wave();
        speak(q, p, q.word.isEmpty() ? null : q.word);
    }

    private static void speak(Watch q, ServerPlayerEntity p, String said) {
        MutableText t = said == null ? Text.translatable("say.shadowself.keeper.away." + p.getRandom().nextInt(3), q.name) : Text.translatable("say.shadowself.keeper.word", q.name, said);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Net.Reply(t, 0xBFE4FF));
        ShadowLogic.sound(p, ModSounds.WHISPER, 0.9f);
    }

    private static Watch watch(HomeShade e) {
        return e.getServer() == null || e.owner == null ? null : of(e.getServer(), e.owner);
    }

    static void touch(HomeShade e, ServerPlayerEntity p, ItemStack s) {
        Watch q = watch(e);
        if (q == null) return;
        if (!s.isEmpty() && p.isSneaking()) { // подарунок
            if (q.gifts.size() >= GIFTS) {
                ShadowLogic.say(p, "keeper_full");
                return;
            }
            q.gifts.add(s.copy());
            q.note("gift", p);
            ShadowLogic.say(p, "keeper_took", s.getName(), q.name);
            if (!p.isCreative()) s.setCount(0);
            e.wave();
            ShadowLogic.sound(e, SoundEvents.ENTITY_ITEM_PICKUP, 0.7f);
            return;
        }
        e.wave();
        speak(q, p, q.word.isEmpty() ? null : q.word);
        p.sendMessage(Text.translatable("keeper.shadowself.how", q.name).withColor(ShadowSelf.VIOLET), false);
    }

    /** Нагнала когось від хати. */
    static void drove(HomeShade e) {
        Watch q = watch(e);
        if (q != null) q.drove++;
    }

    static void struck(HomeShade e, ServerPlayerEntity by) {
        Watch q = watch(e);
        if (q == null) return;
        if (by.age % 3 == 0) q.note("hit", by);
        ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, e.getPos(), 0.9f, 0, 14));
    }

    private static void saw(ServerPlayerEntity p, BlockPos pos, String what) {
        for (Watch q : all(p.getServer())) {
            HomeShade e = q.shade();
            if (e == null || q.id.equals(p.getUuid()) || e.getWorld() != p.getWorld() || pos.getSquaredDistance(q.pos) > 14 * 14) continue;
            q.note(what, p);
        }
    }

    /** Насторожується до того, хто тут уже щось ламав чи порався у скринях, якщо він не з її громади. */
    static boolean wary(HomeShade e, ServerPlayerEntity p) {
        Watch q = watch(e);
        if (q == null || p.isCreative()) return false;
        Commune.Group g = Commune.of(p);
        if (g != null && g.member(q.id) != null) return false;
        String n = p.getGameProfile().getName();
        return q.log.getOrDefault("dug:" + n, 0) >= 3 || q.log.containsKey("hit:" + n);
    }

    // ---- Слова ----

    /** Залишити слово перед виходом або відповісти чужій тіні. */
    static boolean hear(ServerPlayerEntity p, String raw) {
        for (Watch q : all(p.getServer())) {
            HomeShade e = q.shade();
            if (e == null || e.getWorld() != p.getWorld() || e.squaredDistanceTo(p) > 7 * 7) continue;
            Matcher m = ANSWER.matcher(raw);
            if (!m.matches()) break;
            if (q.answers.size() >= WORDS) q.answers.remove(0);
            q.answers.add(p.getGameProfile().getName() + ": " + cut(m.group(1)));
            e.wave();
            ShadowLogic.speak(p, "keeper.will_pass", 0xBFE4FF, q.name);
            return true;
        }
        Matcher m = LEAVE.matcher(raw);
        if (!m.matches()) return false;
        String s = cut(m.group(1));
        if (s.isEmpty() || s.equals("-")) {
            p.removeAttached(word);
            ShadowLogic.speak(p, "keeper.nothing", 0);
        } else if (ShadowData.get(p).level < LEVEL) ShadowLogic.speak(p, "keeper.small", 0, LEVEL);
        else {
            p.setAttached(word, s);
            ShadowLogic.speak(p, "keeper.kept", 0, s);
        }
        return true;
    }

    private static String cut(String s) {
        s = s.strip();
        return s.length() > 140 ? s.substring(0, 140) : s;
    }
}
