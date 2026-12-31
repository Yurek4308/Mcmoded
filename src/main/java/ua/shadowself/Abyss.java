package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Безодня: як туди стекти, як звідти вийти й чому там не вмирають.
 * Криниці, з яких гравець пив, повʼязані між собою: кожна має своє озерце на пристані.
 */
public final class Abyss {
    public static final RegistryKey<World> WORLD = RegistryKey.of(RegistryKeys.WORLD, ShadowSelf.id("abyss"));
    /** З якого рівня криниця пускає вниз. */
    public static final int LV_ABYSS = 20;
    /** З цього рівня Безодня вже пускає подивитися: раз на день і на чотири хвилини. */
    public static final int LV_GLIMPSE = 8;
    private static final int GLIMPSE = 20 * 60 * 4;
    /** Скільки тіків рідина зімкнута над очима. */
    static final int DIVE = 14;

    /** Криниця верхнього світу. biome - ключ назви місцевості: нею підписане озерце. */
    public record Well(Identifier world, BlockPos pos, String biome) {
        static final Codec<Well> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("world").forGetter(Well::world),
                BlockPos.CODEC.fieldOf("pos").forGetter(Well::pos),
                Codec.STRING.optionalFieldOf("biome", "").forGetter(Well::biome)
        ).apply(i, Well::new));
    }

    public static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Well.CODEC.listOf().optionalFieldOf("wells", List.of()).forGetter(d -> d.wells),
                Well.CODEC.optionalFieldOf("back").forGetter(d -> java.util.Optional.ofNullable(d.back)),
                Codec.INT.optionalFieldOf("memories", 0).forGetter(d -> d.memories),
                Codec.INT.optionalFieldOf("bottom", 0).forGetter(d -> d.bottom),
                Codec.INT.optionalFieldOf("friends", 0).forGetter(d -> d.friends),
                Codec.INT.optionalFieldOf("lair", -1).forGetter(d -> d.lair),
                Codec.INT.optionalFieldOf("lair_stage", 0).forGetter(d -> d.stage),
                Codec.LONG.optionalFieldOf("fruit", -1L).forGetter(d -> d.fruit),
                Codec.INT.optionalFieldOf("depth", 0).forGetter(d -> d.depth),
                Codec.LONG.optionalFieldOf("depth_day", -1L).forGetter(d -> d.depthDay),
                Codec.LONG.optionalFieldOf("glimpse_day", -1L).forGetter(d -> d.glimpseDay)
        ).apply(i, Data::new));

        public final List<Well> wells = new ArrayList<>();
        /** Звідки спустився востаннє. */
        public Well back;
        /** Пройдені спогади, по біту на кожен, і скільки разів пройдено дно. */
        public int memories, bottom;
        /** З ким подружився, по біту на кожен вид. */
        public int friends;
        /** Номер Лігва (-1 - ще немає), яке покоління вже виросло й коли дерево востаннє родило. */
        public int lair = -1, stage;
        long fruit = -1;
        /** Рекорд щоденної глибини й день, коли здобич уже винесено. */
        public int depth;
        long depthDay = -1;
        /** День останнього короткого спуску. */
        long glimpseDay = -1;
        // Не зберігається
        /** Коли малу тінь виштовхне нагору; 0 - ніхто не жене. */
        long glimpse;
        AbyssRealm realm = AbyssRealm.VIOLET;
        Vec3d safe;
        float safeYaw;
        int sunk, wet, wetPool = -1;
        long busyUntil = -1000;
        boolean falling;
        /** Де та земля, на яку падає. */
        double floor;
        /** Уже торкнувся краплі: щоб почати знов, треба від неї відійти. */
        boolean left;
        /** До якої миті кит його не підхоплює. */
        long offWhale;
        long shore = -100000;
        /** Від яких медуз відбився, не торкнувшись землі; скільки їде на киті; скільки стоїть тихо й де; біля чиєї тіні в Лігві. */
        final List<Integer> bounces = new ArrayList<>();
        int ridden, quiet, beside = -1;
        Vec3d stood = Vec3d.ZERO;

        Data() {
        }

        private Data(List<Well> wells, java.util.Optional<Well> back, int memories, int bottom, int friends, int lair, int stage, long fruit, int depth, long depthDay, long glimpseDay) {
            this.glimpseDay = glimpseDay;
            this.friends = friends;
            this.lair = lair;
            this.stage = stage;
            this.fruit = fruit;
            this.depth = depth;
            this.depthDay = depthDay;
            this.wells.addAll(wells);
            this.back = back.orElse(null);
            this.memories = memories;
            this.bottom = bottom;
        }

        public boolean has(int memory) {
            return (memories >> memory & 1) != 0;
        }
    }

    private static AttachmentType<Data> type;

    private Abyss() {
    }

    static void init() {
        Memories.init();
        Lair.init();
        Pit.init();
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Memories.leave(handler.player);
            Pit.leave(handler.player);
            Hearth.leave(handler.player);
        });
        type = AttachmentRegistry.create(ShadowSelf.id("abyss"), b -> b.initializer(Data::new).persistent(Data.CODEC).copyOnDeath());
        Registry.register(Registries.CHUNK_GENERATOR, ShadowSelf.id("abyss"), AbyssGenerator.CODEC);
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            if (w.getRegistryKey() != WORLD || w.getPlayers().isEmpty()) return;
            AbyssWhale.shepherd(w);
            Fauna.shepherd(w);
            Lost.tick(w);
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !within(p)
                || source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL) || !Commune.shield(p, source) && spare(p)); // команду /kill Безодня не скасовує
    }

    public static Data get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    public static boolean within(Entity e) {
        return e.getWorld().getRegistryKey() == WORLD;
    }

    static void send(ServerPlayerEntity p) {
        Data a = get(p);
        List<Well> list = new ArrayList<>(shown(a));
        ServerPlayNetworking.send(p, new Net.Shore(list, a.memories, a.bottom, a.friends, a.lair, a.stage, a.depth, a.depthDay == Pit.today()));
    }

    /** Криниці на пристані: найновіші, скільки вміщується; якщо жодної немає - місце, звідки прийшов. */
    private static List<Well> shown(Data a) {
        List<Well> list = new ArrayList<>(a.wells);
        if (a.back != null && !list.contains(a.back)) list.add(a.back); // стік не крізь криницю: вихід там, де й вхід
        return list.size() <= AbyssWorks.POOLS ? list : list.subList(list.size() - AbyssWorks.POOLS, list.size());
    }

    // ---- Униз ----

    /** З цієї криниці пили: тепер у неї є озерце на пристані. */
    static Well remember(ServerPlayerEntity p, ServerWorld w, BlockPos pos) {
        Data a = get(p);
        Identifier world = w.getRegistryKey().getValue();
        for (Well k : a.wells) if (k.pos.equals(pos) && k.world.equals(world)) return k;
        String biome = w.getBiome(pos).getKey().map(k -> k.getValue().toTranslationKey("biome")).orElse("");
        Well k = new Well(world, pos.toImmutable(), biome);
        a.wells.add(k);
        send(p);
        return k;
    }

    /** Калюжа над криницею стікає вниз. Викликається щотіка, поки гравець розтікся. */
    static void seep(ServerPlayerEntity p, ShadowData d) {
        Data a = get(p);
        if (within(p) || p.getWorld().getTime() < a.busyUntil) return;
        BlockPos at = p.getBlockPos();
        BlockPos well = p.getWorld().getBlockState(at).isOf(ModBlocks.WELL) ? at : p.getWorld().getBlockState(at.down()).isOf(ModBlocks.WELL) ? at.down() : null;
        if (well == null) {
            a.wet = 0;
            return;
        }
        if (++a.wet < 10) return;
        a.wet = 0;
        if (d.level < LV_ABYSS) {
            long day = Rifts.day(p.getServer().getOverworld());
            if (d.level < LV_GLIMPSE || a.glimpseDay == day) {
                a.busyUntil = p.getWorld().getTime() + 60;
                if (d.level < LV_GLIMPSE) ShadowLogic.say(p, "abyss_locked", LV_GLIMPSE);
                else ShadowLogic.say(p, "glimpse_spent", LV_ABYSS);
                return;
            }
            a.glimpseDay = day;
        }
        if (d.fighting() || d.dueling()) {
            ShadowLogic.say(p, "rebel_fight");
            return;
        }
        a.back = remember(p, p.getServerWorld(), well);
        descend(p);
    }

    /** Після дна криниця вже не потрібна: калюжа стікає вниз будь-де. */
    static void seepAnywhere(ServerPlayerEntity p, ShadowData d) {
        Data a = get(p);
        if (p.getWorld().getTime() < a.busyUntil || !p.isOnGround()) return;
        if (d.fighting() || d.dueling()) {
            ShadowLogic.say(p, "rebel_fight");
            return;
        }
        a.back = new Well(p.getWorld().getRegistryKey().getValue(), p.getBlockPos(), "");
        descend(p);
    }

    public static boolean descend(ServerPlayerEntity p) {
        ServerWorld w = p.getServer().getWorld(WORLD);
        if (w == null) return false;
        Data a = get(p);
        if (a.back == null) a.back = new Well(p.getWorld().getRegistryKey().getValue(), p.getBlockPos(), "");
        ready(w, new BlockPos(0, AbyssLand.DOCK, 14));
        dive(p, () -> {
            ShadowData d = ShadowData.get(p);
            d.set(ShadowData.FORM, false);
            d.set(ShadowData.PUDDLE, false);
            if (p.hasVehicle()) p.stopRiding();
            renew(w);
            p.teleport(w, 0.5, AbyssLand.DOCK + 36, 14.5, 180, 24);
            p.calculateDimensions();
            a.safe = new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5);
            a.safeYaw = 180;
            a.falling = true;
            a.floor = AbyssLand.DOCK + 1;
            send(p);
        });
        return true;
    }

    /** Світ зі старішої версії: на пристані ще немає входів до Лігва й глибини. */
    private static void renew(ServerWorld w) {
        int[] l = AbyssWorks.lair(), k = AbyssWorks.pit();
        if (w.getBlockState(new BlockPos(l[0], AbyssLand.DOCK, l[1])).isOf(AbyssBlocks.POOL) && w.getBlockState(new BlockPos(k[0], AbyssLand.DOCK, k[1])).isOf(AbyssBlocks.POOL)) return;
        AbyssWorks.portals((x, y, z, m) -> w.setBlockState(new BlockPos(x, y, z), AbyssGenerator.state(m), 2));
    }

    /** Поки рідина змикається, місце вже вантажиться збоку: сервер його не чекатиме. */
    static void ready(ServerWorld w, BlockPos at) {
        w.getChunkManager().addTicket(net.minecraft.server.world.ChunkTicketType.PORTAL, new net.minecraft.util.math.ChunkPos(at), 3, at);
    }

    /** Рідина змикається над очима, і вже під нею міняється місце. */
    static void dive(ServerPlayerEntity p, Runnable then) {
        Data a = get(p);
        a.busyUntil = p.getWorld().getTime() + DIVE + 40;
        ServerPlayNetworking.send(p, new Net.Dive(DIVE));
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.6f);
        ShadowTasks.run(t -> {
            if (p.isDisconnected() || p.isRemoved() || !p.isAlive()) return false;
            if (t < DIVE) return true;
            then.run();
            a.busyUntil = p.getWorld().getTime() + 40;
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.7f);
            return false;
        });
    }

    // ---- Нагору ----

    /** Гравець стоїть в озерці. */
    static void wade(ServerPlayerEntity p, BlockPos pos) {
        if (!within(p)) return;
        Data a = get(p);
        long now = p.getWorld().getTime();
        if (now < a.busyUntil) return;
        int pool = poolAt(pos);
        if (pool != a.wetPool) {
            a.wetPool = pool;
            a.wet = 0;
        }
        if (++a.wet < 14) return;
        a.wet = 0;
        if (Lair.zone(pos.getX(), pos.getZ())) { // озерце Лігва
            dive(p, () -> back(p, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180));
            return;
        }
        if (pool == LAIR && Commune.of(p) != null && !p.isSneaking()) { // свої чекають; навприсядки - у власне
            Commune.enter(p);
            return;
        }
        if (pool == LAIR && small(p)) return;
        if (pool == LAIR) {
            Lair.enter(p);
            return;
        }
        if (pool == PIT) {
            Pit.enter(p);
            return;
        }
        if (pos.getY() < AbyssLand.DOCK - 10) { // озерце під куполом веде назад на пристань
            dive(p, () -> back(p, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180));
            return;
        }
        if (pool < 0) {
            Memories.bottom(p, a);
            return;
        }
        List<Well> list = shown(a);
        if (pool >= list.size()) {
            a.busyUntil = now + 50;
            ShadowLogic.say(p, "abyss_calm");
            return;
        }
        surface(p, list.get(pool));
    }

    /** Озерця, що ведуть не нагору. */
    private static final int LAIR = 100, PIT = 101;

    /** Номер озерця, або -1, якщо це велике посередині. */
    static int poolAt(BlockPos pos) {
        int[] l = AbyssWorks.lair(), k = AbyssWorks.pit();
        if (Math.abs(l[0] - pos.getX()) <= 2 && Math.abs(l[1] - pos.getZ()) <= 2) return LAIR;
        if (Math.abs(k[0] - pos.getX()) <= 2 && Math.abs(k[1] - pos.getZ()) <= 2) return PIT;
        for (int i = 0; i < AbyssWorks.POOLS; i++) {
            int[] q = AbyssWorks.pool(i);
            if (Math.abs(q[0] - pos.getX()) <= 2 && Math.abs(q[1] - pos.getZ()) <= 2) return i;
        }
        return -1;
    }

    public static boolean surface(ServerPlayerEntity p, Well to) {
        ServerWorld w = p.getServer().getWorld(RegistryKey.of(RegistryKeys.WORLD, to.world));
        if (w == null) return false;
        Data a = get(p);
        BlockState there = w.getBlockState(to.pos); // чанк при цьому вантажиться
        if (!there.isOf(ModBlocks.WELL) && a.wells.remove(to)) {
            send(p);
            ShadowLogic.say(p, "abyss_dry");
            a.busyUntil = p.getWorld().getTime() + 60;
            if (to.equals(a.back) && a.wells.isEmpty()) return surface(p, new Well(to.world, to.pos, "")); // іншого шляху немає
            return false;
        }
        Memories.leave(p);
        dive(p, () -> {
            Vec3d out = Vec3d.ofBottomCenter(to.pos).add(0, there.isOf(ModBlocks.WELL) ? 0.4 : 0.05, 0);
            if (!w.getBlockState(to.pos.up()).getCollisionShape(w, to.pos.up()).isEmpty()) out = beside(w, to.pos);
            p.teleport(w, out.x, out.y, out.z, p.getYaw(), 0);
            p.fallDistance = 0;
            p.setVelocity(0, 0.42, 0);
            p.velocityModified = true;
            ShadowLogic.puddle(p, 1.4f, 24);
        });
        return true;
    }

    private static Vec3d beside(ServerWorld w, BlockPos pos) {
        for (BlockPos at : BlockPos.iterateOutwards(pos, 2, 2, 2))
            if (w.getBlockState(at).getCollisionShape(w, at).isEmpty() && w.getBlockState(at.up()).getCollisionShape(w, at.up()).isEmpty() && !w.getBlockState(at.down()).getCollisionShape(w, at.down()).isEmpty()) return Vec3d.ofBottomCenter(at);
        return Vec3d.ofBottomCenter(pos.up());
    }

    // ---- Щотіка внизу ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (!within(p)) {
            Memories.leave(p); // забрали звідси командою чи порталом
            Pit.leave(p);
            Hearth.tick(p, get(p));
            return;
        }
        Data a = get(p);
        if (Dreams.inside(p.getX(), p.getZ()) || Pit.tick(p, d, a)) return;
        if (p.age == 60 && p.squaredDistanceTo(0, p.getY(), 0) < 60 * 60) renew(p.getServerWorld()); // вийшов зі старої гри просто тут, на пристані
        Fauna.tick(p, a);
        Lair.tick(p, d, a);
        Commune.within(p, d, a);
        long now = p.getWorld().getTime();
        if (glimpse(p, d, a, now)) return;
        if (p.age % 20 == 0) realm(p, a);
        if (a.falling) {
            p.fallDistance = 0;
            // Перші миті після стоку гра ще памʼятає землю верхнього світу під ногами
            if (p.isOnGround() && p.getY() < a.floor + 2.5 || p.isTouchingWater() || p.getAbilities().flying) {
                a.falling = false;
                a.shore = now;
                Lore.open(p, Lore.Page.SHORE);
                Path.done(p, Path.ABYSS);
                Path.done(p, Path.GLIMPSE);
                ShadowLogic.puddle(p, 1.8f, 26);
            } else p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 6, 0, true, false, false));
        }
        if (p.isOnGround() && !p.isTouchingWater() && p.age % 5 == 0) {
            a.safe = p.getPos();
            a.safeYaw = p.getYaw();
        }
        long here = now - a.shore; // перші хвилини на пристані
        if (here == 30) Lore.say(p, Lore.Line.ABYSS);
        else if (here == 260) Lore.say(p, Lore.Line.SWAPPED);
        else if (here == 520 && a.wells.size() > 1) Lore.say(p, Lore.Line.POOLS);
        // Під морем нема нічого: хто провалиться глибше за дно, одразу знову на камені
        if (p.getY() < -8 && !p.isSpectator()) {
            back(p, a.safe == null || a.safe.y < 0 ? new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5) : a.safe, a.safeYaw);
            return;
        }
        // Море не вбиває й не тримає: повертає на останній камінь
        a.sunk = p.isTouchingWater() && !p.getAbilities().flying && !p.isSpectator() ? a.sunk + 1 : 0;
        if (a.sunk > 9 && now >= a.busyUntil) {
            a.sunk = 0;
            Vec3d to = a.safe == null ? new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5) : a.safe;
            float yaw = a.safeYaw;
            Lore.say(p, Lore.Line.SEA);
            dive(p, () -> back(p, to, yaw));
        }
        Memories.tick(p, d, a);
    }

    /** Замала для спогадів і Лігва: унизу лише в гостях. */
    static boolean small(ServerPlayerEntity p) {
        if (ShadowData.get(p).level >= LV_ABYSS || p.isCreative()) return false;
        get(p).busyUntil = p.getWorld().getTime() + 60;
        ShadowLogic.say(p, "abyss_small", LV_ABYSS);
        return true;
    }

    /** Короткий спуск: Безодня тримає малу тінь чотири хвилини, а тоді сама виносить її нагору. */
    private static boolean glimpse(ServerPlayerEntity p, ShadowData d, Data a, long now) {
        if (d.level >= LV_ABYSS || p.isCreative() || p.isSpectator() || Commune.home(p)) {
            a.glimpse = 0;
            return false;
        }
        if (a.falling) return false;
        if (a.glimpse == 0) {
            a.glimpse = now + GLIMPSE;
            Path.done(p, Path.GLIMPSE);
            Lore.say(p, Lore.Line.GLIMPSE);
            ShadowLogic.say(p, "glimpse", GLIMPSE / 1200);
            return false;
        }
        long left = a.glimpse - now;
        if (left > GLIMPSE) a.glimpse = now + GLIMPSE; // час світу перевели назад
        if (left == 1200 || left == 600) ShadowLogic.say(p, "glimpse_left", left / 20);
        else if (left > 0 && left <= 200 && left % 20 == 0) {
            ShadowLogic.say(p, "glimpse_left", left / 20);
            ShadowLogic.sound(p, ModSounds.HEARTBEAT, 1.1f);
        }
        if (left > 0 || now < a.busyUntil) return false;
        Lore.say(p, Lore.Line.GLIMPSE_END);
        surface(p, a.back != null ? a.back : new Well(World.OVERWORLD.getValue(), p.getServer().getOverworld().getSpawnPos(), ""));
        a.glimpse = now + 200; // раптом не вийшло - спробує ще
        return true;
    }

    /** Для перевірки: час короткого спуску вийшов. */
    public static void hurry(ServerPlayerEntity p) {
        get(p).glimpse = p.getWorld().getTime() + 40;
    }

    /** Ступив у новий край: тінь його називає, а чорнило записує. */
    private static void realm(ServerPlayerEntity p, Data a) {
        AbyssRealm r = AbyssRealm.at(p.getX(), p.getZ());
        if (Lair.zone(p.getX(), p.getZ())) r = AbyssRealm.VIOLET;
        if (r == a.realm) return;
        a.realm = r;
        ShadowLogic.say(p, "realm." + r.id());
        if (r == AbyssRealm.VIOLET) return;
        Lore.open(p, Lore.Page.REALMS);
        Lore.say(p, Lore.Line.valueOf("REALM_" + r.name()));
        Lore.Data l = Lore.get(p);
        if (l.heard(Lore.Line.REALM_ICE) && l.heard(Lore.Line.REALM_BLOOM) && l.heard(Lore.Line.REALM_ASH)) Path.done(p, Path.REALMS);
    }

    static void back(ServerPlayerEntity p, Vec3d to, float yaw) {
        if (!within(p)) return; // поки рідина змикалась, забрали нагору
        p.stopRiding();
        p.teleport(p.getServerWorld(), to.x, to.y + 0.1, to.z, yaw, p.getPitch());
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified = true;
        p.fallDistance = 0;
        p.setAir(p.getMaxAir());
    }

    /** Унизу не вмирають: Безодня виштовхує назад на пристань. */
    private static boolean spare(ServerPlayerEntity p) {
        p.setHealth(p.getMaxHealth() * 0.5f);
        p.extinguish();
        p.clearStatusEffects();
        p.timeUntilRegen = 40;
        p.hurtTime = 0;
        Memories.fail(p);
        Pit.fail(p);
        Data a = get(p);
        a.sunk = 0;
        ShadowLogic.say(p, "abyss_spare");
        Lore.say(p, Lore.Line.SPARED);
        dive(p, () -> back(p, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 4, false, false));
        return false;
    }
}
