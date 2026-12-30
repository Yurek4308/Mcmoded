package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Твоя частина літопису: що трапилось уперше чи лише раз, те тінь записує сама. Сервер памʼятає слова, день і місце,
 * а картину кожному малює його ж гра зі знімка тієї миті.
 */
public final class Saga {
    /** Як стоїть камера: обличчям до героя, за плечем проти ворога, спиною до краєвиду, згори на полеглого. */
    public enum Shot {HERO, FOE, VISTA, FALLEN}

    /** Про що пишеться. variants - скільки є різних записів. У збереженні - за назвою, тож переставляти можна вільно. */
    public enum Deed {
        BEGIN(Shot.HERO, 0x9A78D8), DEATH(Shot.FALLEN, 0x8C6AA8, 3), DEATHS(Shot.FALLEN, 0x7A6A98), NIGHT(Shot.VISTA, 0xC09070), HAIR(Shot.HERO, 0xB05A6E), FALL(Shot.HERO, 0x7F8CC8),
        DIAMOND(Shot.HERO, 0x5FB6C8), PET(Shot.FOE, 0xC8A070, 2), NETHER(Shot.VISTA, 0xC85A3C), END(Shot.VISTA, 0xB0A070), HIGH(Shot.VISTA, 0x86A0D8), DEEP(Shot.HERO, 0x6A6A98), FAR(Shot.VISTA, 0x9A9A78),
        STORM(Shot.VISTA, 0x7088B8), HUNDRED(Shot.HERO, 0xA06080), THOUSAND(Shot.HERO, 0xA04858), DAYS(Shot.VISTA, 0xC8A068), RAID(Shot.HERO, 0x9AA060),
        RIFT(Shot.HERO, 0x58A8A0), REBEL(Shot.HERO, 0xB04858), LORD(Shot.HERO, 0x9A5AD0), FIRST(Shot.HERO, 0xD8BC88), WITHER(Shot.HERO, 0x7890B0), DRAGON(Shot.HERO, 0xA868C8), WARDEN(Shot.HERO, 0x4898A8), GUARDIAN(Shot.HERO, 0x58A898),
        FLIGHT(Shot.VISTA, 0x8A90D0), WHALE(Shot.VISTA, 0x7880D0), FRIEND(Shot.FOE, 0xA080D0), ECLIPSE(Shot.VISTA, 0xC07A50), FAIR(Shot.HERO, 0xC09060), CHORES(Shot.HERO, 0xA08868), EEL(Shot.FOE, 0x3FA8A0), PRIZE(Shot.HERO, 0xD0A050), WHEEL(Shot.VISTA, 0xC890A0), PUP(Shot.FOE, 0xB088D8), CARRY(Shot.HERO, 0x8898D8), DREAM(Shot.HERO, 0xD098C0), TRAIN(Shot.VISTA, 0x6FB8B0),
        /** Записано на прохання: що довкола, те й у словах. */
        MOMENT(Shot.VISTA, 0x9080C0);

        public final Shot shot;
        public final int tone, variants;

        Deed(Shot shot, int tone) {
            this(shot, tone, 1);
        }

        Deed(Shot shot, int tone, int variants) {
            this.shot = shot;
            this.tone = tone;
            this.variants = variants;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Сторінка: номер (за ним зветься й файл картини), про що, день, місцевість, погода з часом доби, чиє імʼя вписати й чи вже прочитано. */
    public record Entry(int id, String deed, int day, String place, String air, Text what, int variant, boolean read) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("deed").forGetter(Entry::deed),
                Codec.INT.optionalFieldOf("day", 1).forGetter(Entry::day),
                Codec.STRING.optionalFieldOf("place", "").forGetter(Entry::place),
                Codec.STRING.optionalFieldOf("air", "day").forGetter(Entry::air),
                TextCodecs.CODEC.optionalFieldOf("what", Text.empty()).forGetter(Entry::what),
                Codec.INT.optionalFieldOf("variant", 0).forGetter(Entry::variant),
                Codec.BOOL.optionalFieldOf("read", false).forGetter(Entry::read)
        ).apply(i, Entry::new));

        /** Невідомий запис (з новішої версії) просто не показується. */
        public Deed kind() {
            for (Deed d : Deed.values()) if (d.id().equals(deed)) return d;
            return null;
        }

        public Text title() {
            return kind() == Deed.MOMENT ? place.isEmpty() ? Text.translatable("saga.shadowself.moment") : Text.translatable(place) : Text.translatable("saga.shadowself." + deed);
        }

        public Text when() {
            Text air = Text.translatable("saga.shadowself.air." + this.air);
            return place.isEmpty() || kind() == Deed.MOMENT ? Text.translatable("saga.shadowself.when.here", day, air) : Text.translatable("saga.shadowself.when", day, Text.translatable(place), air);
        }

        public Text text() {
            Deed k = kind();
            if (k == Deed.MOMENT) return Text.translatable("saga.shadowself.moment." + air + ".text");
            return Text.translatable("saga.shadowself." + deed + (k != null && k.variants > 1 ? "." + variant % k.variants : "") + ".text", what);
        }

        void write(RegistryByteBuf b) {
            b.writeVarInt(id);
            b.writeString(deed);
            b.writeVarInt(day);
            b.writeString(place);
            b.writeString(air);
            TextCodecs.REGISTRY_PACKET_CODEC.encode(b, what);
            b.writeVarInt(variant);
            b.writeBoolean(read);
        }

        static Entry read(RegistryByteBuf b) {
            return new Entry(b.readVarInt(), b.readString(), b.readVarInt(), b.readString(), b.readString(), TextCodecs.REGISTRY_PACKET_CODEC.decode(b), b.readVarInt(), b.readBoolean());
        }

        private Entry seen() {
            return new Entry(id, deed, day, place, air, what, variant, true);
        }
    }

    public static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Entry.CODEC.listOf().optionalFieldOf("pages", List.of()).forGetter(d -> d.pages),
                Codec.INT.optionalFieldOf("next", 0).forGetter(d -> d.next),
                Codec.INT.optionalFieldOf("kills", 0).forGetter(d -> d.kills),
                Codec.LONG.optionalFieldOf("fair", -1L).forGetter(d -> d.fair),
                Codec.INT.optionalFieldOf("bought", 0).forGetter(d -> d.bought),
                Codec.INT.optionalFieldOf("wins", 0).forGetter(d -> d.wins),
                Codec.LONG.optionalFieldOf("danced", -1L).forGetter(d -> d.danced),
                Codec.INT.optionalFieldOf("toys", 0).forGetter(d -> d.toys)
        ).apply(i, Data::new));

        public final List<Entry> pages = new ArrayList<>();
        int next;
        public int kills;
        /** На якому ярмарку був востаннє й що там узяв, по біту на річ. */
        long fair = -1;
        int bought;
        /** Скільки разів вигравав, на якому ярмарку витанцював своє, які іграшки вже має. */
        public int wins, toys;
        long danced = -1;
        // Не зберігається
        int here;
        long askedAt = -1000, nightFrom = -1;
        double fell;
        Vec3d born;

        Data() {
        }

        private Data(List<Entry> pages, int next, int kills, long fair, int bought, int wins, long danced, int toys) {
            this.wins = wins;
            this.danced = danced;
            this.toys = toys;
            this.fair = fair;
            this.bought = bought;
            this.pages.addAll(pages);
            this.next = next;
            this.kills = kills;
        }

        public boolean has(Deed d) {
            for (Entry e : pages) if (e.deed.equals(d.id())) return true;
            return false;
        }

        long moments() {
            return pages.stream().filter(e -> e.kind() == Deed.MOMENT).count();
        }
    }

    /** Стільки сторінок можна записати на власне прохання. */
    public static final int MOMENTS = 45;
    private static AttachmentType<Data> type;

    private Saga() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("saga"), b -> b.initializer(Data::new).persistent(Data.CODEC).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (!(e instanceof ServerPlayerEntity p)) return;
            Data a = get(p);
            Text how = source.getDeathMessage(p);
            if (!write(p, Deed.DEATH, how, null) && p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.DEATHS)) >= 9) write(p, Deed.DEATHS, how, null);
            a.nightFrom = -1;
        });
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((w, killer, killed) -> {
            if (!(killer instanceof ServerPlayerEntity p) || !(killed instanceof net.minecraft.entity.mob.Monster)) return;
            Data a = get(p);
            a.kills++;
            if (a.kills >= 100) write(p, Deed.HUNDRED, killed.getType().getName(), null);
            if (a.kills >= 1000) write(p, Deed.THOUSAND, killed.getType().getName(), null);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> { // боса згадують усі, хто стояв поруч
            Deed d = e instanceof WitherEntity ? Deed.WITHER : e instanceof EnderDragonEntity ? Deed.DRAGON : e instanceof WardenEntity ? Deed.WARDEN : e instanceof ElderGuardianEntity ? Deed.GUARDIAN : null;
            if (d == null || !(e.getWorld() instanceof ServerWorld w)) return;
            for (ServerPlayerEntity p : w.getPlayers(k -> k.isAlive() && k.squaredDistanceTo(e) < (d == Deed.DRAGON ? 200 * 200 : 48 * 48))) write(p, d, e.getName(), d == Deed.DRAGON ? null : e);
        });
        PlayerBlockBreakEvents.AFTER.register((w, player, pos, state, be) -> {
            if (player instanceof ServerPlayerEntity p && (state.isOf(Blocks.DIAMOND_ORE) || state.isOf(Blocks.DEEPSLATE_DIAMOND_ORE))) write(p, Deed.DIAMOND, Text.empty(), null);
        });
    }

    public static Data get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    static void join(ServerPlayerEntity p) {
        Data a = get(p);
        a.here = 0;
        a.kills = Math.max(a.kills, p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.MOB_KILLS)));
        ServerPlayNetworking.send(p, new Net.Saga(List.copyOf(a.pages), -1, Vec3d.ZERO, false));
    }

    /** Записати, якщо про таке ще не писали. foe - кого взяти в кадр разом із героєм. */
    public static boolean write(ServerPlayerEntity p, Deed d, Text what, Entity foe) {
        Data a = get(p);
        if (d != Deed.MOMENT && a.has(d) || p.isSpectator()) return false;
        Entry e = new Entry(a.next++, d.id(), (int) (Rifts.day(p.getServer().getOverworld()) + 1), place(p), air(p), what == null ? Text.empty() : what, p.getRandom().nextInt(Math.max(1, d.variants)), false);
        a.pages.add(e);
        ServerPlayNetworking.send(p, new Net.Saga(List.of(e), e.id, foe == null ? Vec3d.ZERO : foe.getPos().add(0, foe.getHeight() * 0.6, 0), foe != null));
        if (d == Deed.BEGIN) Lore.say(p, Lore.Line.SAGA);
        return true;
    }

    private static String place(ServerPlayerEntity p) {
        return Abyss.within(p) ? "saga.shadowself.place.abyss" : p.getWorld().getBiome(p.getBlockPos()).getKey().map(k -> k.getValue().toTranslationKey("biome")).orElse("");
    }

    /** Одне слово про те, що довкола. */
    private static String air(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        BlockPos at = p.getBlockPos();
        if (w.getRegistryKey() == Abyss.WORLD) return "abyss";
        if (w.getRegistryKey() == World.NETHER) return "nether";
        if (w.getRegistryKey() == World.END) return "end";
        if (p.isSubmergedInWater()) return "water";
        if (Eclipse.dark(w) && w.isSkyVisible(at)) return "eclipse";
        if (w.getLightLevel(LightType.SKY, at) < 3 && at.getY() < w.getSeaLevel() + 4) return "cave";
        if (w.isThundering()) return "thunder";
        if (w.hasRain(at.up(2))) return "rain";
        if (w.isRaining() && w.getBiome(at).value().isCold(at)) return "snow";
        if (at.getY() > 150) return "high";
        long t = w.getTimeOfDay() % 24000;
        return t < 1200 || t > 22800 ? "dawn" : t < 11200 ? "day" : t < 13400 ? "dusk" : "night";
    }

    /** Гравець сам просить запамʼятати цю мить. */
    static void moment(ServerPlayerEntity p) {
        Data a = get(p);
        long now = p.getServer().getTicks();
        if (!p.isAlive() || now - a.askedAt < 20 * 6) return;
        if (a.moments() >= MOMENTS) {
            ShadowLogic.say(p, "saga_full", MOMENTS);
            return;
        }
        a.askedAt = now;
        write(p, Deed.MOMENT, null, null);
    }

    /** Вирвати можна лише те, про що просив сам. */
    static void tear(ServerPlayerEntity p, int id) {
        if (get(p).pages.removeIf(e -> e.id == id && e.kind() == Deed.MOMENT)) join(p);
    }

    static void read(ServerPlayerEntity p, int id) {
        List<Entry> all = get(p).pages;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id == id) all.set(i, all.get(i).seen());
    }

    // ---- Щотіка ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Data a = get(p);
        a.here++;
        if (a.born == null) a.born = p.getPos();
        // Падіння: скільки летів, видно вже після приземлення
        if (p.fallDistance > a.fell) a.fell = p.fallDistance;
        else if (p.isOnGround()) {
            if (a.fell > 23 && a.here > 100 && p.isAlive()) write(p, Deed.FALL, Text.literal(String.valueOf((int) a.fell)), null);
            a.fell = 0;
        }
        if (p.getHealth() <= 2 && p.isAlive() && a.here > 100) write(p, Deed.HAIR, Text.empty(), p.getAttacker());
        if (p.age % 20 != 13) return;
        ServerWorld w = p.getServerWorld();
        if (a.here > 20 * 12) write(p, Deed.BEGIN, p.getName(), null);
        if (a.here < 20 * 20) return;
        if (w.getRegistryKey() == World.NETHER) write(p, Deed.NETHER, Text.empty(), null);
        else if (w.getRegistryKey() == World.END) write(p, Deed.END, Text.empty(), null);
        else if (w.getRegistryKey() == World.OVERWORLD) {
            boolean sky = w.isSkyVisible(p.getBlockPos().up());
            long t = w.getTimeOfDay() % 24000;
            if (p.isSleeping()) a.nightFrom = -1;
            else if (Rifts.night(w)) {
                if (a.nightFrom < 0 && t < 14500 && sky) a.nightFrom = w.getTimeOfDay();
            } else if (a.nightFrom >= 0 && t > 23000) { // світанок того, хто всю ніч не лягав
                if (sky && w.getTimeOfDay() - a.nightFrom < 12000) write(p, Deed.NIGHT, Text.empty(), null);
                a.nightFrom = -1;
            }
            if (p.getY() > 235 && sky && p.isOnGround()) write(p, Deed.HIGH, Text.literal(String.valueOf(p.getBlockY())), null);
            if (p.getY() < w.getBottomY() + 10) write(p, Deed.DEEP, Text.empty(), null);
            if (p.getBlockPos().getSquaredDistance(w.getSpawnPos()) > 3000.0 * 3000) write(p, Deed.FAR, Text.literal(String.valueOf((int) Math.sqrt(p.getBlockPos().getSquaredDistance(w.getSpawnPos())))), null);
            if (w.getTimeOfDay() / 24000 >= 99 && sky && !Rifts.night(w)) write(p, Deed.DAYS, Text.empty(), null);
        }
        if (d.has(ShadowData.WINGS) && !p.isOnGround() && p.getVelocity().horizontalLength() + d.drift.horizontalLength() > 0.3 && p.getY() - w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) > 14) write(p, Deed.FLIGHT, Text.empty(), null);
        if (p.getVehicle() == null && p.hasStatusEffect(StatusEffects.HERO_OF_THE_VILLAGE)) write(p, Deed.RAID, Text.empty(), null);
        if (!a.has(Deed.STORM)) for (net.minecraft.entity.LightningEntity e : w.getEntitiesByClass(net.minecraft.entity.LightningEntity.class, p.getBoundingBox().expand(14), e -> true)) write(p, Deed.STORM, Text.empty(), e);
        if (!a.has(Deed.PET)) for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(5), e -> e instanceof TameableEntity t && p.getUuid().equals(t.getOwnerUuid()) || e instanceof AbstractHorseEntity h && p.getUuid().equals(h.getOwnerUuid()))) {
            write(p, Deed.PET, e.hasCustomName() ? e.getCustomName().copy() : e.getType().getName(), e);
            break;
        }
    }
}
