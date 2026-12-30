package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Нічний потяг. Раз на кілька ночей повз проходить поїзд тіней: без рейок і без звуку. Стане на хвильку, а хто встиг заскочити,
 * вийде там, де ще не був. Квиток назад лишається в кишені.
 */
public final class NightTrain {
    /** Паровоз і чотири вагони, відстань між ними, скільки тіків під'їжджає, стоїть і звідки. */
    public static final int CARS = 5, IN = 100, WAIT = 260;
    public static final double GAP = 6.4, FROM = 64;

    private static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("night", -1L).forGetter(d -> d.night), BlockPos.CODEC.listOf().optionalFieldOf("stations", List.of()).forGetter(d -> d.stations)).apply(i, Data::new));
        long night;
        final List<BlockPos> stations;

        Data(long night, List<BlockPos> stations) {
            this.night = night;
            this.stations = new ArrayList<>(stations);
        }
    }

    private static final class Trip {
        ServerWorld w;
        BlockPos stop, from, to;
        float yaw;
        int t, leave = -1, on;
        final Wonder[] cars = new Wonder[CARS];
        ServerPlayerEntity rider;
        UUID guest;
        boolean last, back;
    }

    public static final Item TICKET = Registry.register(Registries.ITEM, ShadowSelf.id("train_ticket"), new Item(new Item.Settings().maxCount(1).rarity(Rarity.RARE)) {
        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack s = user.getStackInHand(hand);
            if (!(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
            BlockPos to = place(s);
            if (to == null || p.getWorld().getRegistryKey() != World.OVERWORLD) {
                ShadowLogic.say(p, "train_not_here");
                return TypedActionResult.fail(s);
            }
            if (!call(p, to)) {
                boolean waits = false;
                for (Trip o : ALL) waits |= o.rider == p || p.getUuid().equals(o.guest);
                ShadowLogic.say(p, waits ? "train_waits" : "train_no_room");
                return TypedActionResult.fail(s);
            }
            p.getItemCooldownManager().set(this, 200);
            return TypedActionResult.success(s);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "train_ticket");
            BlockPos to = place(stack);
            if (to != null) tooltip.add(Text.translatable("flavor.shadowself.train_ticket.to", to.getX(), to.getZ()).withColor(ShadowSelf.TEAL));
        }
    });

    private static AttachmentType<Data> type;
    private static final List<Trip> ALL = new ArrayList<>();

    private NightTrain() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("train"), b -> b.persistent(Data.CODEC).initializer(() -> new Data(-1, List.of())).copyOnDeath());
    }

    /** Відпустити потяг, що чекає на нього: для перевірки. */
    public static void forget(ServerPlayerEntity p) {
        for (Trip r : ALL) if (p.getUuid().equals(r.guest) && r.rider == null && r.leave < 0) r.leave = r.t;
    }

    static void clear() {
        ALL.clear();
    }

    private static BlockPos place(ItemStack s) {
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return null;
        NbtCompound n = c.copyNbt();
        return n.contains("x") ? new BlockPos(n.getInt("x"), n.getInt("y"), n.getInt("z")) : null;
    }

    static ItemStack ticket(BlockPos to) {
        NbtCompound n = new NbtCompound();
        n.putInt("x", to.getX());
        n.putInt("y", to.getY());
        n.putInt("z", to.getZ());
        ItemStack s = new ItemStack(TICKET);
        s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        return s;
    }

    // ---- Рух ----

    /** Скільки блоків від зупинки: спершу здаля, тоді нуль, а відколи рушив - уперед. */
    public static double way(double t, int leave) {
        if (leave >= 0 && t > leave) {
            double u = t - leave;
            return 0.0065 * u * u;
        }
        double k = 1 - Math.min(1, t / IN);
        return -FROM * k * k;
    }

    /** Де середина цього вагона: другий стає просто навпроти зупинки. */
    public static Vec3d at(BlockPos stop, float yaw, int number, double way) {
        Vec3d dir = Vec3d.fromPolar(0, yaw).multiply(way + (1 - number) * GAP);
        return new Vec3d(stop.getX() + 0.5 + dir.x, stop.getY(), stop.getZ() + 0.5 + dir.z);
    }

    // ---- Коли приходить ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 40 != 7 || p.getWorld().getRegistryKey() != World.OVERWORLD || p.hasVehicle() || d.fighting() || d.dueling() || Carry.of(p) != null) return;
        ServerWorld w = p.getServerWorld();
        long t = Math.floorMod(w.getTimeOfDay(), 24000L), night = w.getTimeOfDay() / 24000;
        if (t < 16200 || t > 21500 || !w.isSkyVisible(p.getBlockPos().up())) return;
        Data a = p.getAttachedOrCreate(type);
        if (a.night >= night || !Wonder.may(p)) return;
        if (a.night < 0 && night < 2) return; // не в перші дві ночі: ще ніхто й не знає, хто така тінь
        if (Math.floorMod(night * 31 + p.getUuid().hashCode(), 3) != 0 && night - a.night < 5) return;
        if (!call(p, null)) return;
        a.night = night;
        p.setAttached(type, a);
    }

    /** Чи вільно тут потягові: рахує, скільки кліток на дорозі зайнято. */
    private static int blocked(ServerWorld w, BlockPos stop, float yaw) {
        Vec3d dir = Vec3d.fromPolar(0, yaw), side = Vec3d.fromPolar(0, yaw + 90);
        int bad = 0;
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int s = -16; s <= 14; s += 2) for (int o = -1; o <= 1; o++) for (int y = 0; y <= 2; y++) {
            b.set(MathHelper.floor(stop.getX() + 0.5 + dir.x * s + side.x * o), stop.getY() + y, MathHelper.floor(stop.getZ() + 0.5 + dir.z * s + side.z * o));
            BlockState c = w.getBlockState(b);
            if (!c.getCollisionShape(w, b).isEmpty()) bad += Math.abs(s) < 8 ? 3 : 1;
        }
        return bad;
    }

    /** Покликати до гравця; to - куди везе, null - куди сам знає. */
    public static boolean call(ServerPlayerEntity p, BlockPos to) {
        ServerWorld w = p.getServerWorld();
        for (Trip o : ALL) if (o.rider == p || p.getUuid().equals(o.guest)) return false;
        BlockPos best = null;
        float turn = 0;
        int least = 26;
        for (int i = 0; i < 16; i++) {
            float yaw = p.getYaw() + 90 + (i / 2) * 45;
            Vec3d side = Vec3d.fromPolar(0, yaw - 90).multiply(i % 2 == 0 ? 6.5 : -6.5);
            Vec3d g = Skills.ground(w, p.getPos().add(side).add(0, 3, 0));
            if (Math.abs(g.y - p.getY()) > 3) continue;
            BlockPos s = BlockPos.ofFloored(g.x, g.y + 0.3, g.z);
            int bad = blocked(w, s, yaw) + i / 4;
            if (bad < least) {
                least = bad;
                best = s;
                turn = yaw;
            }
        }
        if (best == null) return false;
        Trip r = new Trip();
        r.w = w;
        r.stop = best;
        r.yaw = MathHelper.wrapDegrees(turn);
        r.guest = p.getUuid();
        r.to = to;
        r.back = to != null;
        build(r);
        ALL.add(r);
        ShadowLogic.speak(p, "train.come", ShadowSelf.TEAL);
        return true;
    }

    private static void build(Trip r) {
        for (int i = 0; i < CARS; i++) {
            Vec3d at = at(r.stop, r.yaw, i, way(r.t, r.leave));
            Wonder c = Wonder.make(r.w, Wonder.Kind.CAR, at, r.yaw, i, null);
            c.rails(r.stop, r.yaw, i, r.t);
            c.touch = i == 0 ? p -> false : p -> board(r, c, p);
            r.cars[i] = c;
        }
    }

    private static boolean board(Trip r, Wonder c, ServerPlayerEntity p) {
        if (r.last || r.rider != null || p.hasVehicle() || r.leave >= 0 && r.t > r.leave + 34) return false;
        ShadowData d = ShadowData.get(p);
        if (d.has(ShadowData.PUDDLE) || d.has(ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || !p.startRiding(c)) return false;
        r.rider = p;
        r.from = p.getBlockPos();
        r.on = r.t;
        if (r.leave < 0) r.leave = r.t + 24;
        if (r.to == null) r.to = find(r.w, p, r.yaw);
        if (r.to == null) r.to = r.w.getSpawnPos();
        r.w.getChunkManager().addTicket(ChunkTicketType.PORTAL, new ChunkPos(r.to), 3, r.to);
        ShadowLogic.sound(p, ModSounds.STEP, 0.6f);
        ShadowLogic.say(p, "train_on");
        for (Wonder w : r.cars) w.time(r.t, r.leave);
        return true;
    }

    /** Куди везе: далеко, не в море й не туди, де вже був. */
    private static BlockPos find(ServerWorld w, ServerPlayerEntity p, float yaw) {
        Random q = w.random;
        List<BlockPos> known = p.getAttachedOrCreate(type).stations;
        var gen = w.getChunkManager().getChunkGenerator().getBiomeSource();
        var noise = w.getChunkManager().getNoiseConfig().getMultiNoiseSampler();
        for (int i = 0; i < 40; i++) {
            double a = Math.toRadians(yaw + 90 + (q.nextDouble() - 0.5) * (60 + i * 8)), far = 700 + q.nextInt(700);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * far), z = MathHelper.floor(p.getZ() + Math.sin(a) * far);
            BlockPos at = new BlockPos(x, 64, z);
            if (!w.getWorldBorder().contains(at) || at.isWithinDistance(w.getSpawnPos().withY(64), 260)) continue;
            boolean been = false;
            for (BlockPos k : known) been |= k.withY(64).isWithinDistance(at, 300);
            if (been) continue;
            RegistryEntry<Biome> b = gen.getBiome(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(68), BiomeCoords.fromBlock(z), noise);
            if (b.isIn(BiomeTags.IS_OCEAN) || b.isIn(BiomeTags.IS_DEEP_OCEAN) || b.isIn(BiomeTags.IS_RIVER) || b.isIn(BiomeTags.IS_BEACH)) continue;
            return at;
        }
        return null;
    }

    /** Суха рівна місцина поблизу. */
    private static BlockPos land(ServerWorld w, BlockPos to) {
        for (int r = 0; r <= 48; r += 6) for (int i = 0; i < Math.max(1, r); i += 3) {
            double a = i * Math.PI * 2 / Math.max(1, r);
            int x = to.getX() + (int) (Math.cos(a) * r), z = to.getZ() + (int) (Math.sin(a) * r);
            w.getChunk(x >> 4, z >> 4);
            BlockPos b = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (b.getY() > w.getBottomY() + 1 && w.getFluidState(b.down()).isEmpty() && w.getBlockState(b.down()).isSolidBlock(w, b.down())) return b;
        }
        return w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, to);
    }

    // ---- Щотіка ----

    static void tick() {
        for (Trip r : List.copyOf(ALL)) if (!run(r)) {
            for (Wonder c : r.cars) if (c != null) {
                c.removeAllPassengers();
                c.discard();
            }
            ALL.remove(r);
        }
    }

    private static boolean run(Trip r) {
        r.t++;
        if (r.rider != null && (r.rider.isRemoved() || r.rider.isDisconnected() || !r.rider.isAlive())) return false;
        for (Wonder c : r.cars) {
            if (c == null || c.isRemoved()) return false;
            if (r.t % 10 == 0) c.time(r.t, r.leave);
            else c.drive(r.t);
        }
        if (r.last) return arrive(r);
        ServerPlayerEntity p = r.guest == null ? null : r.w.getServer().getPlayerManager().getPlayer(r.guest);
        if (r.t == IN && p != null) ShadowLogic.speak(p, "train.stop", ShadowSelf.TEAL);
        if (r.leave < 0 && r.t >= IN + WAIT) {
            r.leave = r.t;
            if (p != null) {
                ShadowLogic.say(p, "train_gone");
                Lore.open(p, Lore.Page.TRAIN);
            }
            for (Wonder c : r.cars) c.time(r.t, r.leave);
        }
        if (r.leave < 0) { // заскочити можна й з розгону
            for (ServerPlayerEntity o : r.w.getPlayers()) for (int i = 1; i < CARS; i++) {
                if (r.t > IN * 0.7 && !o.hasVehicle() && !o.isOnGround() && o.isSprinting() && o.getBoundingBox().intersects(r.cars[i].getBoundingBox().contract(0.4, 0, 0.4)) && board(r, r.cars[i], o)) break;
            }
            return true;
        }
        int gone = r.t - r.leave;
        if (r.rider == null) return gone < 130;
        if (gone < 74 && r.rider.getVehicle() == null) { // передумав
            r.rider = null;
            return true;
        }
        if (gone == 42) ServerPlayNetworking.send(r.rider, new Net.Dive(34));
        if (gone < 75) return true;
        go(r);
        return false;
    }

    private static void go(Trip r) {
        ServerPlayerEntity p = r.rider;
        p.stopRiding();
        BlockPos at = land(r.w, r.to);
        Trip n = new Trip();
        n.w = r.w;
        n.last = true;
        n.back = r.back;
        n.from = r.from;
        n.stop = at;
        n.t = 34;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            int bad = blocked(n.w, at, r.yaw + i * 45);
            if (bad < least) {
                least = bad;
                n.yaw = MathHelper.wrapDegrees(r.yaw + i * 45);
            }
        }
        Vec3d s = at(at, n.yaw, 1, way(n.t, -1));
        p.teleport(n.w, s.x, s.y + 1, s.z, n.yaw, 0);
        p.setVelocity(Vec3d.ZERO);
        p.fallDistance = 0;
        p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING, 60, 0, false, false, false));
        n.rider = p;
        n.guest = p.getUuid();
        build(n);
        ALL.add(n);
    }

    private static boolean arrive(Trip r) {
        ServerPlayerEntity p = r.rider;
        if (r.on == 0 && r.t >= 37) {
            r.on = p.startRiding(r.cars[1], true) ? r.t : -1;
        }
        p.fallDistance = 0;
        if (r.t == IN + 8) {
            int far = (int) Math.sqrt(r.from.getSquaredDistance(r.stop));
            ShadowLogic.speak(p, "train.end", ShadowSelf.TEAL);
            ShadowLogic.say(p, "train_end", far);
            Data a = p.getAttachedOrCreate(type);
            a.stations.add(r.stop);
            while (a.stations.size() > 40) a.stations.remove(0);
            p.setAttached(type, a);
            if (r.back) take(p, r.stop);
            else {
                ItemStack s = ticket(r.from);
                if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
                ShadowLogic.task(p, "train", 0.12f);
            }
            Path.done(p, Path.TRAIN);
            if (a.stations.size() >= 5) Path.done(p, Path.TRAIN_FAR);
            Lore.open(p, Lore.Page.TRAIN);
            Lore.say(p, Lore.Line.TRAIN);
            Saga.write(p, Saga.Deed.TRAIN, Text.translatable("saga.shadowself.train", far), null);
        }
        boolean off = p.getVehicle() == null && r.t > IN + 8;
        if (r.leave < 0 && r.t > IN + 8 && (off || r.t > IN + 200)) {
            r.leave = r.t + 16;
            for (Wonder c : r.cars) c.time(r.t, r.leave);
        }
        if (r.leave >= 0 && r.t == r.leave && !off) p.stopRiding();
        return r.leave < 0 || r.t - r.leave < 130;
    }

    /** Квиток прокомпостовано. */
    private static void take(ServerPlayerEntity p, BlockPos at) {
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack s = p.getInventory().getStack(i);
            BlockPos to = s.isOf(TICKET) ? place(s) : null;
            if (to == null || to.withY(0).getSquaredDistance(at.withY(0)) > 80 * 80) continue;
            s.decrement(1);
            return;
        }
    }

    /** Для перевірки: чи їде хтось і що з ним. */
    public static String state(ServerPlayerEntity p) {
        for (Trip r : ALL) if (r.rider == p || p.getUuid().equals(r.guest)) return (r.last ? "arrives" : r.leave < 0 ? r.t < IN ? "comes" : "waits" : "leaves") + " t" + r.t + (p.hasVehicle() ? " riding" : "");
        return "none";
    }

    public static Wonder car(ServerPlayerEntity p, int i) {
        for (Trip r : ALL) if (r.rider == p || p.getUuid().equals(r.guest)) return r.cars[i];
        return null;
    }
}
