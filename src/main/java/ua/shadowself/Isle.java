package ua.shadowself;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.AbstractDecorationEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.VehicleEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Риба-острів. На спині в неї справжні блоки: копай, саджай, став хату. Увечері голодна пірнає, разом із усім, що на ній стоїть, а вранці
 * виринає, і хата ціла. Тут усе про сам острів: де він, що на ньому і як його зняти та покласти назад. Сама риба - {@link IsleFish}.
 */
public final class Isle {
    /** Острів - циліндр: стільки блоків від середини, стільки під водою і стільки над нею. */
    public static final int R = 12, DOWN = 7, UP = 30, W = R * 2 + 1;
    static final int WARNING = 300, SINK = 130, RISE = 80;
    private static final int QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;

    /** Шкура: копнеш, і їй лоскітно. */
    public static final Block HIDE = Registry.register(Registries.BLOCK, ShadowSelf.id("isle_hide"), new Hide(AbstractBlock.Settings.create().mapColor(MapColor.TERRACOTTA_CYAN).strength(1.4f).sounds(BlockSoundGroup.WET_SPONGE)));
    public static final Item HIDE_ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("isle_hide"), new BlockItem(HIDE, new Item.Settings()));

    private Isle() {
    }

    static void init() {
    }

    private static final class Hide extends Block {
        Hide(Settings s) {
            super(s);
        }

        @Override
        public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            if (player instanceof ServerPlayerEntity p) tickled(p, pos);
            return super.onBreak(world, pos, state, player);
        }
    }

    /** Один острів. */
    static final class One {
        UUID owner;
        /** Середина: блок води на самій поверхні. */
        BlockPos at;
        Direction face = Direction.NORTH;
        boolean up;
        /** Дні: коли годували, коли пірнула. */
        long fed = -1, went = -1;
        NbtCompound cargo;

        IsleFish fish;
        int tickles, busy;
        long laughed, called = -9999;

        Vec3d head() {
            return Vec3d.ofBottomCenter(at).add(face.getOffsetX() * IsleFish.AHEAD, -1.6, face.getOffsetZ() * IsleFish.AHEAD);
        }

        boolean holds(Vec3d p) {
            return Math.abs(p.y - at.getY() - 10) < 24 && MathHelper.square(p.x - at.getX() - 0.5) + MathHelper.square(p.z - at.getZ() - 0.5) < (R + 2) * (R + 2);
        }
    }

    private static final class Kept extends PersistentState {
        final List<One> all = new ArrayList<>();

        static Kept read(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            Kept k = new Kept();
            for (NbtElement e : n.getList("fish", NbtElement.COMPOUND_TYPE)) {
                NbtCompound c = (NbtCompound) e;
                One o = new One();
                o.owner = c.getUuid("owner");
                o.at = BlockPos.fromLong(c.getLong("at"));
                o.face = Direction.fromHorizontal(c.getInt("face"));
                o.up = c.getBoolean("up");
                o.fed = c.getLong("fed");
                o.went = c.getLong("went");
                if (c.contains("cargo")) o.cargo = c.getCompound("cargo");
                k.all.add(o);
            }
            return k;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            NbtList l = new NbtList();
            for (One o : all) {
                NbtCompound c = new NbtCompound();
                c.putUuid("owner", o.owner);
                c.putLong("at", o.at.asLong());
                c.putInt("face", o.face.getHorizontal());
                c.putBoolean("up", o.up);
                c.putLong("fed", o.fed);
                c.putLong("went", o.went);
                if (o.cargo != null) c.put("cargo", o.cargo);
                l.add(c);
            }
            n.put("fish", l);
            return n;
        }
    }

    private static Kept kept(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(new PersistentState.Type<>(Kept::new, Kept::read, null), "shadowself_isle_fish");
    }

    static One of(ServerPlayerEntity p) {
        for (One o : kept(p.getServer()).all) if (o.owner.equals(p.getUuid())) return o;
        return null;
    }

    /** Чий це острів, якщо тут є острів. */
    static One under(ServerWorld w, Vec3d at) {
        if (w.getRegistryKey() != World.OVERWORLD) return null;
        for (One o : kept(w.getServer()).all) if (o.up && o.holds(at)) return o;
        return null;
    }

    private static long day(ServerWorld w) {
        return w.getTimeOfDay() / 24000;
    }

    // ---- Щоденне життя ----

    private static int lately = -1;

    static void tick(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        if (w.getRegistryKey() != World.OVERWORLD) return;
        if (w.getServer().getTicks() != lately) {
            lately = w.getServer().getTicks();
            for (One o : List.copyOf(kept(w.getServer()).all)) lives(w, o);
        }
        if (p.age % 10 == 3) bait(p, w);
        if (p.age % 20 == 7) {
            One o = under(w, p.getPos());
            if (o != null && p.isOnGround()) {
                Path.done(p, Path.ISLE);
                Lore.open(p, Lore.Page.ISLE);
                Lore.say(p, Lore.Line.ISLE);
                long tod = w.getTimeOfDay() % 24000;
                if (o.fed != day(w) && tod > 9500 && tod < 12400 && p.age % 800 == 7) ShadowLogic.say(p, "isle_hungry");
            }
        }
        if (p.age % 100 != 57 || Wonder.off || d.level < 5 || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling() || of(p) != null) return;
        long tod = w.getTimeOfDay() % 24000;
        if (tod > 9000 || !w.getBiome(p.getBlockPos()).isIn(BiomeTags.IS_OCEAN) || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(16) != 0) return;
        for (int i = 0; i < 14; i++) {
            BlockPos at = sea(w, p.getX(), p.getZ(), 42 + p.getRandom().nextInt(14), p.getRandom().nextDouble() * MathHelper.TAU);
            if (at == null) continue;
            appears(p, at, Direction.fromHorizontal(p.getRandom().nextInt(4)));
            ShadowLogic.say(p, "isle_near");
            return;
        }
    }

    /** Острівець, якого вчора не було. */
    public static IsleFish appears(ServerPlayerEntity p, BlockPos at, Direction face) {
        ServerWorld w = p.getServerWorld();
        Kept k = kept(w.getServer());
        k.all.removeIf(o -> o.owner.equals(p.getUuid()) && forget(w, o));
        One o = new One();
        o.owner = p.getUuid();
        o.at = at;
        o.face = face;
        o.up = true;
        build(w, at, face, w.random);
        k.all.add(o);
        k.markDirty();
        o.fish = IsleFish.create(w, o);
        return o.fish;
    }

    /** Для перевірки: прибрати острів цілком. */
    public static boolean forget(ServerWorld w, One o) {
        if (o.up) clear(w, o.at);
        if (o.fish != null) o.fish.discard();
        return true;
    }

    public static void forget(ServerPlayerEntity p) {
        Kept k = kept(p.getServer());
        k.all.removeIf(o -> o.owner.equals(p.getUuid()) && forget(p.getServer().getOverworld(), o));
        k.markDirty();
    }

    public static IsleFish fish(ServerPlayerEntity p) {
        One o = of(p);
        return o == null ? null : o.fish;
    }

    public static String plot(ServerPlayerEntity p) {
        One o = of(p);
        return o == null ? "no isle" : "up " + o.up + " at " + o.at.toShortString() + " fed " + o.fed + " busy " + o.busy + " tickles " + o.tickles + " cargo " + (o.cargo == null ? "-" : o.cargo.getIntArray("cells").length) + " fish " + (o.fish == null ? "-" : o.fish.state() + (o.fish.isRemoved() ? " gone" : ""));
    }

    private static boolean loaded(ServerWorld w, BlockPos c) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!w.isChunkLoaded(ChunkPos.toLong(c.getX() + x * (R + 3) >> 4, c.getZ() + z * (R + 3) >> 4))) return false;
        return true;
    }

    private static List<ServerPlayerEntity> near(ServerWorld w, One o, double r) {
        List<ServerPlayerEntity> l = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (MathHelper.square(p.getX() - o.at.getX()) + MathHelper.square(p.getZ() - o.at.getZ()) < r * r) l.add(p);
        return l;
    }

    private static void lives(ServerWorld w, One o) {
        if (o.busy > 0 || w.getTime() % 20 != 0) return;
        List<ServerPlayerEntity> all = near(w, o, 110);
        if (all.isEmpty() || !loaded(w, o.at)) return;
        long tod = w.getTimeOfDay() % 24000;
        if (o.up) {
            if (o.fish == null || o.fish.isRemoved()) o.fish = IsleFish.create(w, o);
            if (o.fish.state() == IsleFish.CALM && tod > 12600 && tod < 22800 && o.fed != day(w)) warns(w, o, WARNING);
            return;
        }
        if (o.cargo == null) return;
        boolean morning = (tod > 23200 || tod < 12000) && (day(w) > o.went || tod > 23200);
        if (!morning) return;
        BlockPos at = clear(w, o.at, false) ? o.at : null;
        for (int i = 0; i < 12 && at == null; i++) at = sea(w, o.at.getX(), o.at.getZ(), 10 + i * 3, w.random.nextDouble() * MathHelper.TAU);
        if (at != null) surfaces(w, o, at);
    }

    /** Копнули по шкурі. */
    private static void tickled(ServerPlayerEntity p, BlockPos pos) {
        ServerWorld w = p.getServerWorld();
        One o = under(w, Vec3d.ofCenter(pos));
        if (o == null || o.fish == null || p.isCreative() && !Wonder.off) return;
        if (w.getTime() - o.laughed > 900) o.tickles = 0;
        o.laughed = w.getTime();
        o.tickles++;
        o.fish.shudder(1);
        w.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.ENTITY_ELDER_GUARDIAN_HURT, SoundCategory.NEUTRAL, 1.6f, 0.4f);
        if (o.tickles < 3) ShadowLogic.say(p, o.tickles == 1 ? "isle_tickle" : "isle_tickle2");
        else if (o.fish.state() == IsleFish.CALM) {
            o.fed = -1;
            warns(w, o, 80);
            for (ServerPlayerEntity q : near(w, o, 40)) ShadowLogic.say(q, "isle_laughs");
        }
    }

    /** Нагодували: цієї ночі не пірне. */
    static boolean feeds(ServerPlayerEntity p, One o, ItemStack s) {
        ServerWorld w = p.getServerWorld();
        if (!s.isIn(ItemTags.FISHES) || o == null || o.fish == null || o.fish.state() > IsleFish.WARNS) return false;
        boolean first = o.fed != day(w);
        o.fed = day(w);
        o.tickles = 0;
        kept(w.getServer()).markDirty();
        o.fish.eats();
        Path.done(p, Path.ISLE_FED);
        if (!first) {
            ShadowLogic.say(p, "isle_full");
            return true;
        }
        ShadowLogic.say(p, "isle_fed");
        ShadowLogic.task(p, "isle", 0.06f);
        Random r = w.random;
        ItemStack gift = switch (r.nextInt(6)) { // щось та й застрягло між зубами
            case 0 -> new ItemStack(Items.NAUTILUS_SHELL);
            case 1 -> new ItemStack(Items.PRISMARINE_CRYSTALS, 2 + r.nextInt(3));
            case 2 -> new ItemStack(Items.GOLD_INGOT, 1 + r.nextInt(2));
            case 3 -> new ItemStack(Items.EXPERIENCE_BOTTLE, 2);
            case 4 -> new ItemStack(ModItems.ESSENCE, 2);
            default -> new ItemStack(Items.EMERALD, 1 + r.nextInt(2));
        };
        Vec3d from = o.head().add(0, 2.4, 0), to = p.getPos().subtract(from);
        ItemEntity e = new ItemEntity(w, from.x, from.y, from.z, gift, to.x * 0.06, 0.42, to.z * 0.06);
        e.setPickupDelay(10);
        w.spawnEntity(e);
        return true;
    }

    /** Риба в морі: поруч з островом то їжа, а далеко від нього то поклик. */
    private static void bait(ServerPlayerEntity p, ServerWorld w) {
        for (ItemEntity i : w.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(22, 10, 22), i -> i.isAlive() && i.age > 14 && i.isTouchingWater() && i.getOwner() == p && i.getStack().isIn(ItemTags.FISHES))) {
            for (One o : kept(w.getServer()).all) if (o.up && o.fish != null && o.head().squaredDistanceTo(i.getPos()) < 13 * 13 && feeds(p, o, i.getStack())) {
                take(w, i);
                return;
            }
            One o = of(p);
            if (o == null || o.busy > 0 || o.up && near(w, o, 46).contains(p)) continue;
            if (w.getTime() - o.called < 2400) {
                ShadowLogic.say(p, "isle_tired");
                i.age = -400;
                return;
            }
            Vec3d look = Vec3d.fromPolar(0, p.getYaw());
            BlockPos at = null;
            double yaw = Math.atan2(look.z, look.x);
            for (int k = 0; k < 15 && at == null; k++) at = sea(w, p.getX(), p.getZ(), R + 10 + k / 5 * 4, yaw + (k % 5 + 1) / 2 * (k % 2 == 0 ? 0.5 : -0.5));
            if (at == null) {
                ShadowLogic.say(p, "isle_shallow");
                i.age = -400;
                return;
            }
            take(w, i);
            comes(p, w, o, at);
            return;
        }
    }

    private static void take(ServerWorld w, ItemEntity i) {
        w.playSound(null, i.getX(), i.getY(), i.getZ(), SoundEvents.ENTITY_DOLPHIN_EAT, SoundCategory.NEUTRAL, 1.4f, 0.5f);
        w.spawnParticles(net.minecraft.particle.ParticleTypes.BUBBLE, i.getX(), i.getY(), i.getZ(), 20, 0.3, 0.3, 0.3, 0.1);
        i.getStack().decrement(1);
        if (i.getStack().isEmpty()) i.discard();
    }

    /** Припливе туди, де кинули рибу, хоч би де була. */
    private static void comes(ServerPlayerEntity p, ServerWorld w, One o, BlockPos at) {
        o.called = w.getTime();
        o.busy = 1;
        ShadowLogic.say(p, "isle_comes");
        if (o.up) {
            w.getChunkManager().addTicket(ChunkTicketType.PORTAL, new ChunkPos(o.at), 3, o.at);
            w.getChunk(o.at);
        }
        ShadowTasks.run(t -> {
            if (t < 50) return true;
            if (o.up) lifts(w, o);
            o.busy = 0;
            o.fed = day(w);
            surfaces(w, o, at);
            ServerPlayerEntity q = w.getServer().getPlayerManager().getPlayer(o.owner);
            if (q != null) Path.done(q, Path.ISLE_CALL);
            return false;
        });
    }

    // ---- Пірнає й виринає ----

    private static void warns(ServerWorld w, One o, int ticks) {
        o.fish.state(IsleFish.WARNS);
        for (ServerPlayerEntity p : near(w, o, 40)) ShadowLogic.say(p, "isle_warns");
        IsleFish f = o.fish;
        ShadowTasks.run(t -> {
            if (f.isRemoved() || !o.up || f.state() != IsleFish.WARNS) return false;
            if (o.fed == day(w)) { // встигли
                f.state(IsleFish.CALM);
                return false;
            }
            if (t % 40 == 0) w.playSound(null, o.at.getX(), o.at.getY(), o.at.getZ(), SoundEvents.ENTITY_ELDER_GUARDIAN_AMBIENT_LAND, SoundCategory.NEUTRAL, 3, 0.4f);
            if (t < ticks) return true;
            dives(w, o);
            return false;
        });
    }

    /** Для перевірки: пірнай зараз. */
    public static void dive(ServerPlayerEntity p) {
        One o = of(p);
        if (o != null && o.up && o.fish != null) dives(p.getServerWorld(), o);
    }

    public static void rise(ServerPlayerEntity p) {
        One o = of(p);
        if (o != null && !o.up && o.cargo != null && o.busy == 0) surfaces(p.getServerWorld(), o, o.at);
    }

    private static void dives(ServerWorld w, One o) {
        for (ServerPlayerEntity p : near(w, o, R + 1)) {
            if (p.currentScreenHandler != p.playerScreenHandler) p.closeHandledScreen();
            if (p.isSleeping()) p.wakeUp(true, true);
            if (o.holds(p.getPos())) Path.done(p, Path.ISLE_DIVE);
        }
        o.went = day(w);
        packs(w, o, false);
        IsleFish f = o.fish;
        f.state(IsleFish.DIVES);
        shows(f, o, 0);
        w.playSound(null, o.at.getX(), o.at.getY(), o.at.getZ(), SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.NEUTRAL, 3, 0.5f);
        w.playSound(null, o.at.getX(), o.at.getY(), o.at.getZ(), SoundEvents.ENTITY_ELDER_GUARDIAN_DEATH_LAND, SoundCategory.NEUTRAL, 3, 0.5f);
        for (ServerPlayerEntity p : near(w, o, 40)) ShadowLogic.say(p, "isle_dives");
        o.busy = 1;
        ShadowTasks.run(t -> {
            if (t == 2) lifts(w, o);
            if (t < 26) for (ServerPlayerEntity p : near(w, o, R)) if (p.isTouchingWater() && !p.isCreative() && !p.hasVehicle()) { // тягне за собою, та не дуже
                p.addVelocity(0, -0.035, 0);
                p.velocityModified = true;
            }
            if (t < SINK) return true;
            f.discard();
            o.busy = 0;
            return false;
        });
    }

    private static void surfaces(ServerWorld w, One o, BlockPos at) {
        o.at = at;
        o.busy = 1;
        o.tickles = 0;
        if (o.fish != null) o.fish.discard();
        IsleFish f = o.fish = IsleFish.create(w, o);
        f.state(IsleFish.RISES);
        shows(f, o, 2);
        w.playSound(null, at.getX(), at.getY(), at.getZ(), SoundEvents.ENTITY_ELDER_GUARDIAN_AMBIENT_LAND, SoundCategory.NEUTRAL, 4, 0.4f);
        ShadowTasks.run(t -> {
            if (t == 30) w.playSound(null, at.getX(), at.getY(), at.getZ(), SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.NEUTRAL, 4, 0.5f);
            if (t < RISE) return true;
            o.busy = 0;
            if (!clear(w, at, false)) { // хтось устиг щось тут поставити
                f.discard();
                return false;
            }
            lays(w, o);
            f.state(IsleFish.CALM);
            for (ServerPlayerEntity p : near(w, o, 60)) ShadowLogic.say(p, "isle_up");
            return false;
        });
    }

    /** Показати всім довкола, що саме тоне чи виринає. */
    private static void shows(IsleFish f, One o, int wait) {
        if (o.cargo == null) return;
        int[] cells = o.cargo.getIntArray("cells"), ids = o.cargo.getIntArray("ids");
        List<BlockState> all = palette((ServerWorld) f.getWorld(), o.cargo);
        int[] raw = new int[all.size()];
        for (int i = 0; i < raw.length; i++) raw[i] = Block.getRawIdFromState(all.get(i));
        Net.Cargo m = new Net.Cargo(f.getId(), raw, cells, ids);
        ShadowTasks.run(t -> { // спершу клієнт має дізнатися про саму рибу
            if (t < wait) return true;
            for (ServerPlayerEntity p : PlayerLookup.tracking(f)) if (ServerPlayNetworking.canSend(p, Net.Cargo.ID)) ServerPlayNetworking.send(p, m);
            return false;
        });
    }

    // ---- Зняти й покласти ----

    private static int cell(int x, int y, int z) {
        return ((y + DOWN) * W + z + R) * W + x + R;
    }

    public static BlockPos spot(BlockPos c, int cell) {
        return c.add(cell % W - R, cell / (W * W) - DOWN, cell / W % W - R);
    }

    private static boolean in(int x, int z) {
        return x * x + z * z <= (R + 0.4) * (R + 0.4);
    }

    /** Звичайне море: вода, водорості, повітря над нею. */
    private static boolean wild(BlockState s, boolean below) {
        return below ? s.isOf(Blocks.WATER) || s.isOf(Blocks.KELP) || s.isOf(Blocks.KELP_PLANT) || s.isOf(Blocks.SEAGRASS) || s.isOf(Blocks.TALL_SEAGRASS) || s.isOf(Blocks.BUBBLE_COLUMN) : s.isAir();
    }

    private static List<BlockState> palette(ServerWorld w, NbtCompound cargo) {
        List<BlockState> l = new ArrayList<>();
        var blocks = w.createCommandRegistryWrapper(net.minecraft.registry.RegistryKeys.BLOCK);
        for (NbtElement e : cargo.getList("states", NbtElement.COMPOUND_TYPE)) l.add(NbtHelper.toBlockState(blocks, (NbtCompound) e));
        return l;
    }

    /** Знімає острів із моря: блоки, скрині, картини, овець. */
    private static void lifts(ServerWorld w, One o) {
        packs(w, o, true);
        clear(w, o.at);
        o.up = false;
        kept(w.getServer()).markDirty();
    }

    /** Записує все, що на острові; take - заразом забирає овець і картини. */
    private static void packs(ServerWorld w, One o, boolean take) {
        BlockPos c = o.at;
        Map<BlockState, Integer> palette = new LinkedHashMap<>();
        IntArrayList cells = new IntArrayList(), ids = new IntArrayList();
        NbtList tiles = new NbtList(), beasts = new NbtList(), states = new NbtList();
        Box box = new Box(c).expand(R, 0, R).stretch(0, UP, 0).stretch(0, -DOWN, 0);
        for (Entity e : w.getEntitiesByClass(Entity.class, box, e -> e.isAlive() && !e.hasVehicle() && !e.hasPassengers() && in(e.getBlockX() - c.getX(), e.getBlockZ() - c.getZ()))) {
            if (!(e instanceof AbstractDecorationEntity || e instanceof ArmorStandEntity || e instanceof VehicleEntity || e instanceof LivingEntity l && !(l instanceof PlayerEntity) && !(l instanceof Monster))) continue;
            NbtCompound n = new NbtCompound();
            if (e instanceof IsleFish || !e.saveNbt(n)) continue;
            n.putDouble("isle_x", e.getX() - c.getX());
            n.putDouble("isle_y", e.getY() - c.getY());
            n.putDouble("isle_z", e.getZ() - c.getZ());
            beasts.add(n);
            if (take) e.discard();
        }
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int y = -DOWN; y <= UP; y++) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) {
            if (!in(x, z)) continue;
            BlockState s = w.getBlockState(b.set(c, x, y, z));
            if (wild(s, y <= 0)) continue;
            cells.add(cell(x, y, z));
            ids.add(palette.computeIfAbsent(s, q -> palette.size()).intValue());
            BlockEntity e = w.getBlockEntity(b);
            if (e == null) continue;
            NbtCompound n = e.createNbtWithIdentifyingData(w.getRegistryManager());
            n.putInt("isle_cell", cell(x, y, z));
            tiles.add(n);
        }
        for (BlockState s : palette.keySet()) states.add(NbtHelper.fromBlockState(s));
        NbtCompound cargo = new NbtCompound();
        cargo.put("states", states);
        cargo.putIntArray("cells", cells.toIntArray());
        cargo.putIntArray("ids", ids.toIntArray());
        cargo.put("tiles", tiles);
        cargo.put("beasts", beasts);
        o.cargo = cargo;
    }

    /** Вертає море на місце. */
    static void clear(ServerWorld w, BlockPos c) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int pass = 0; pass < 2; pass++) for (int y = UP; y >= -DOWN; y--) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) {
            if (!in(x, z)) continue;
            BlockState s = w.getBlockState(b.set(c, x, y, z));
            if (wild(s, y <= 0)) continue;
            if (s.hasBlockEntity()) w.removeBlockEntity(b.toImmutable());
            w.setBlockState(b, (y <= 0 ? Blocks.WATER : Blocks.AIR).getDefaultState(), QUIET);
        }
    }

    /** Чи є тут тільки море. */
    private static boolean clear(ServerWorld w, BlockPos c, boolean edges) {
        if (!loaded(w, c)) return false;
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int y = -DOWN; y <= UP; y++) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) if (in(x, z) && !wild(w.getBlockState(b.set(c, x, y, z)), y <= 0)) return false;
        return true;
    }

    /** Кладе все назад: хату, скрині з усім, що в них, картини на стінах. */
    private static void lays(ServerWorld w, One o) {
        BlockPos c = o.at;
        NbtCompound cargo = o.cargo;
        if (cargo == null) return;
        int[] cells = cargo.getIntArray("cells"), ids = cargo.getIntArray("ids");
        List<BlockState> all = palette(w, cargo);
        for (int i = 0; i < cells.length; i++) w.setBlockState(spot(c, cells[i]), all.get(ids[i]), QUIET);
        for (NbtElement e : cargo.getList("tiles", NbtElement.COMPOUND_TYPE)) {
            NbtCompound n = ((NbtCompound) e).copy();
            BlockPos at = spot(c, n.getInt("isle_cell"));
            n.putInt("x", at.getX());
            n.putInt("y", at.getY());
            n.putInt("z", at.getZ());
            BlockEntity b = BlockEntity.createFromNbt(at, w.getBlockState(at), n, w.getRegistryManager());
            if (b != null) {
                w.addBlockEntity(b);
                w.updateListeners(at, w.getBlockState(at), w.getBlockState(at), Block.NOTIFY_LISTENERS);
            }
        }
        for (ServerPlayerEntity p : near(w, o, R + 1)) { // хто плив угорі, той опиняється на березі
            Entity e = p.getRootVehicle();
            int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, e.getBlockX(), e.getBlockZ());
            if (e.getY() > top - 0.1 || e.getY() < c.getY() - DOWN) continue;
            e.requestTeleport(e.getX(), top + 0.1, e.getZ());
            e.fallDistance = 0;
        }
        for (NbtElement e : cargo.getList("beasts", NbtElement.COMPOUND_TYPE)) {
            NbtCompound n = ((NbtCompound) e).copy();
            double x = c.getX() + n.getDouble("isle_x"), y = c.getY() + n.getDouble("isle_y"), z = c.getZ() + n.getDouble("isle_z");
            if (n.contains("TileX")) {
                NbtList was = n.getList("Pos", NbtElement.DOUBLE_TYPE);
                n.putInt("TileX", n.getInt("TileX") + (int) Math.round(x - was.getDouble(0)));
                n.putInt("TileY", n.getInt("TileY") + (int) Math.round(y - was.getDouble(1)));
                n.putInt("TileZ", n.getInt("TileZ") + (int) Math.round(z - was.getDouble(2)));
            }
            NbtList pos = new NbtList();
            pos.add(NbtDouble.of(x));
            pos.add(NbtDouble.of(y));
            pos.add(NbtDouble.of(z));
            n.put("Pos", pos);
            Entity b = EntityType.loadEntityWithPassengers(n, w, q -> q);
            if (b != null) w.spawnEntity(b);
        }
        o.up = true;
        o.cargo = null;
        kept(w.getServer()).markDirty();
    }

    // ---- Де є місце ----

    /** Глибоке чисте море в цьому напрямі; null - мілко або зайнято. */
    private static BlockPos sea(ServerWorld w, double x, double z, double far, double yaw) {
        int cx = MathHelper.floor(x + Math.cos(yaw) * far), cz = MathHelper.floor(z + Math.sin(yaw) * far);
        if (!loaded(w, new BlockPos(cx, 0, cz))) return null;
        int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, cx, cz) - 1;
        for (int i = 0; i < 17; i++) {
            double a = i * MathHelper.TAU / 8, r = i == 0 ? 0 : i < 9 ? R + 2 : R * 0.6;
            int bx = cx + (int) Math.round(Math.cos(a) * r), bz = cz + (int) Math.round(Math.sin(a) * r);
            if (w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz) - 1 != top || !w.getFluidState(new BlockPos(bx, top, bz)).isIn(FluidTags.WATER) || top - w.getTopY(Heightmap.Type.OCEAN_FLOOR, bx, bz) < (i == 0 || i > 8 ? 11 : 9)) return null;
        }
        BlockPos c = new BlockPos(cx, top, cz);
        return clear(w, c, false) ? c : null;
    }

    /** Для перевірки: чи годиться це місце. */
    public static BlockPos sea(ServerWorld w, BlockPos c) {
        return sea(w, c.getX() + 0.5, c.getZ() + 0.5, 0, 0);
    }

    // ---- Будова ----

    private static void put(ServerWorld w, BlockPos b, BlockState s) {
        w.setBlockState(b, s, QUIET);
    }

    private static BlockState wet(Block b) {
        return b.getDefaultState().withIfExists(Properties.WATERLOGGED, true);
    }

    private static void build(ServerWorld w, BlockPos c, Direction face, Random r) {
        int seed = r.nextInt(100);
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + z * z), a = Math.atan2(z, x), edge = 9.9 + 0.9 * Math.sin(a * 3 + seed) + 0.6 * Math.sin(a * 5 - seed * 1.7), t = d / edge;
            if (t > 1) continue;
            double bump = 0.5 * Math.sin(x * 0.7 + seed) * Math.cos(z * 0.6 - seed);
            int top = (int) Math.round(3.3 * (1 - t * t) + bump - 0.25), low = -(int) Math.round(4.6 * (1 - t * t * t) + 0.6);
            boolean beach = t > 0.7 || top <= 0;
            for (int y = low; y <= top; y++) put(w, b.set(c, x, y, z), y >= top - 1 && y >= 0 ? beach ? Blocks.SAND.getDefaultState() : y == top ? Blocks.GRASS_BLOCK.getDefaultState() : Blocks.DIRT.getDefaultState() : HIDE.getDefaultState());
            BlockPos over = c.add(x, top + 1, z);
            if (top + 1 <= 0) {
                if (r.nextInt(4) == 0) put(w, over, r.nextBoolean() ? Blocks.SEA_PICKLE.getDefaultState().with(Properties.PICKLES, 1 + r.nextInt(3)).with(Properties.WATERLOGGED, true) : wet(Blocks.FIRE_CORAL_FAN));
            } else if (!beach && r.nextInt(3) == 0) put(w, over, (switch (r.nextInt(7)) {
                case 0 -> Blocks.AZURE_BLUET;
                case 1 -> Blocks.POPPY;
                case 2 -> Blocks.FERN;
                default -> Blocks.SHORT_GRASS;
            }).getDefaultState());
        }
        Direction side = face.rotateYClockwise();
        palm(w, c.offset(side, 4).offset(face.getOpposite(), 2), side, 6);
        palm(w, c.offset(side, 2).offset(face.getOpposite(), 4), face.getOpposite(), 4);
        // Хтось тут уже жив: кострище, колода й бочка
        BlockPos camp = ground(w, c.offset(side, -3).offset(face, 1));
        put(w, camp, Blocks.CAMPFIRE.getDefaultState().with(Properties.LIT, false));
        put(w, ground(w, c.offset(side, -3).offset(face, 3)), Blocks.STRIPPED_OAK_LOG.getDefaultState().with(Properties.AXIS, side.getAxis()));
        BlockPos box = ground(w, c.offset(side, -5).offset(face, 0));
        put(w, box, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
        if (w.getBlockEntity(box) instanceof BarrelBlockEntity e) {
            e.setStack(4, new ItemStack(Items.COD, 3 + r.nextInt(3)));
            e.setStack(11, new ItemStack(Items.FISHING_ROD));
            e.setStack(13, new ItemStack(Items.SPYGLASS));
            e.setStack(15, new ItemStack(Items.BREAD, 2 + r.nextInt(4)));
            e.setStack(21, new ItemStack(ModItems.ESSENCE, 3 + r.nextInt(3)));
            e.markDirty();
        }
        // Дихало: чорна дірка, з якої час від часу б'є
        BlockPos hole = hole(c, face);
        for (int y = 5; y >= -2; y--) {
            BlockPos at = new BlockPos(hole.getX(), c.getY() + y, hole.getZ());
            BlockState s = w.getBlockState(at);
            if (y > -2 && !wild(s, y <= 0)) put(w, at, y <= 0 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState());
        }
        for (Direction q : Direction.Type.HORIZONTAL) {
            BlockPos g = ground(w, hole.offset(q)).down();
            put(w, g, HIDE.getDefaultState());
            if (w.getBlockState(g.up()).isIn(net.minecraft.registry.tag.BlockTags.REPLACEABLE) || w.getBlockState(g.up()).isReplaceable()) put(w, g.up(), (g.getY() < c.getY() ? Blocks.WATER : Blocks.AIR).getDefaultState());
        }
    }

    static BlockPos hole(BlockPos c, Direction face) {
        return c.offset(face, 6);
    }

    private static BlockPos ground(ServerWorld w, BlockPos at) {
        BlockPos b = new BlockPos(at.getX(), at.getY() + 8, at.getZ());
        while (b.getY() > at.getY() - DOWN && (w.getBlockState(b.down()).isReplaceable() || w.getBlockState(b.down()).getCollisionShape(w, b.down()).isEmpty())) b = b.down();
        return b;
    }

    /** Пальма нахилена, як годиться на острові. */
    private static void palm(ServerWorld w, BlockPos from, Direction lean, int tall) {
        BlockPos b = ground(w, from);
        for (int i = 0; i < tall; i++) {
            put(w, b, Blocks.JUNGLE_LOG.getDefaultState());
            if (i == tall / 2 || i == tall - 2) put(w, b = b.offset(lean), Blocks.JUNGLE_LOG.getDefaultState());
            b = b.up();
        }
        BlockState leaf = Blocks.JUNGLE_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        put(w, b, leaf);
        for (Direction q : Direction.Type.HORIZONTAL) {
            put(w, b.offset(q), leaf);
            put(w, b.offset(q, 2), leaf);
            put(w, b.offset(q, 3).down(), leaf);
            put(w, b.offset(q).offset(q.rotateYClockwise()), leaf);
            put(w, b.offset(q, 2).offset(q.rotateYClockwise(), 2).down(), leaf);
        }
    }
}
