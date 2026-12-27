package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Живність Безодні: хто на якому острові живе, як із ким подружитися й хто згодом оселиться в Лігві.
 * Ніхто з них не зберігається у світі: де є гравці, там вони й з'являються, завжди ті самі на тих самих островах.
 */
public final class Fauna {
    public enum Species {
        DEER, FOX, CRANE, JELLY, MOTH, WHALE;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Lore.Page page() {
            return Lore.Page.valueOf("BEAST_" + name());
        }
    }

    public static final int ALL = (1 << Species.values().length) - 1;

    private static final Map<Long, List<Entity>> LIVE = new HashMap<>();
    private static final Map<Long, Long> COOL = new HashMap<>();
    private static final List<AbyssJelly> JELLIES = new ArrayList<>();
    /** Хижаки на своїх островах і коли їх знову чекати. */
    private static final Map<Long, List<Entity>> WILD = new HashMap<>();
    private static final Map<Long, Long> QUIET = new HashMap<>();
    private static long rested, checked = -100;

    private Fauna() {
    }

    static void clear() {
        LIVE.clear();
        COOL.clear();
        WILD.clear();
        QUIET.clear();
        JELLIES.clear();
        rested = 0;
        checked = -100;
    }

    // ---- Дружба ----

    public static boolean friend(ServerPlayerEntity p, Species s) {
        return (Abyss.get(p).friends >> s.ordinal() & 1) != 0;
    }

    public static boolean befriend(ServerPlayerEntity p, Species s) {
        Abyss.Data a = Abyss.get(p);
        if (friend(p, s)) return false;
        a.friends |= 1 << s.ordinal();
        Abyss.send(p);
        p.sendMessage(Text.translatable("msg.shadowself.friend", Text.translatable("beast.shadowself." + s.id())).withColor(0xFFD9A0), false);
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.5f);
        ShadowLogic.addXp(p, ShadowData.get(p), 60);
        Lore.open(p, s.page());
        Path.done(p, Path.BEAST);
        Text who = Text.translatable("beast.shadowself." + s.id());
        if (s == Species.WHALE) Saga.write(p, Saga.Deed.WHALE, who, null);
        else Saga.write(p, Saga.Deed.FRIEND, who, p.getServerWorld().getEntitiesByClass(net.minecraft.entity.LivingEntity.class, p.getBoundingBox().expand(9), e -> e instanceof AbyssBeast).stream().min(java.util.Comparator.comparingDouble(e -> e.squaredDistanceTo(p))).orElse(null));
        if (a.friends == ALL) Path.done(p, Path.HERD);
        return true;
    }

    /** Іскри радості довкола тварини. */
    static void glad(Entity e) {
        ((ServerWorld) e.getWorld()).spawnParticles(ModParticles.SPARK, e.getX(), e.getY() + e.getHeight() * 0.8, e.getZ(), 12, e.getWidth() * 0.6, 0.3, e.getWidth() * 0.6, 0.03);
    }

    /** Відбився від медузи: три різні поспіль, не торкнувшись землі, - і медузи вважають тебе своїм. */
    static void bounced(ServerPlayerEntity p, AbyssJelly j) {
        Abyss.Data a = Abyss.get(p);
        if (a.bounces.isEmpty() || a.bounces.get(a.bounces.size() - 1) != j.getId()) a.bounces.add(j.getId());
        if (a.bounces.stream().distinct().count() >= 3) befriend(p, Species.JELLY);
        else if (a.bounces.size() == 1) Lore.say(p, Lore.Line.JELLY);
    }

    /** Щотіка для гравця внизу: з нічницями дружить той, хто вміє постояти. */
    static void tick(ServerPlayerEntity p, Abyss.Data a) {
        if (p.isOnGround()) a.bounces.clear();
        if (p.getVehicle() instanceof AbyssWhale) {
            if (++a.ridden == 20 * 45) befriend(p, Species.WHALE);
        } else a.ridden = 0;
        if (p.age % 10 != 0 || friend(p, Species.MOTH)) return;
        Vec3d at = p.getPos();
        a.quiet = at.squaredDistanceTo(a.stood) < 0.02 && p.isOnGround() && glowing(p) ? a.quiet + 1 : 0;
        a.stood = at;
        if (a.quiet == 6) Lore.say(p, Lore.Line.MOTHS);
        if (a.quiet >= 20) befriend(p, Species.MOTH);
    }

    /** Поруч світить квітка чи ліхтар: туди злітаються нічниці. */
    private static boolean glowing(ServerPlayerEntity p) {
        for (BlockPos at : BlockPos.iterateOutwards(p.getBlockPos().up(), 4, 3, 4)) {
            BlockState s = p.getWorld().getBlockState(at);
            if (s.isOf(AbyssBlocks.BLOOM) || s.isOf(AbyssBlocks.LAMP) || s.isOf(AbyssBlocks.FIRST_LAMP)) return true;
        }
        return false;
    }

    // ---- Земля ----

    /** Верх землі біля висоти y, або NaN, якщо там прірва чи вода. */
    static double floor(World w, double x, double y, double z, double range) {
        BlockPos.Mutable at = new BlockPos.Mutable();
        int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
        for (int by = MathHelper.floor(y + range); by >= MathHelper.floor(y - range) - 1; by--) {
            VoxelShape s = w.getBlockState(at.set(bx, by, bz)).getCollisionShape(w, at);
            if (s.isEmpty()) {
                if (!w.getFluidState(at).isEmpty()) return Double.NaN;
                continue;
            }
            double top = by + s.getMax(net.minecraft.util.math.Direction.Axis.Y);
            if (top > y + range || !w.getBlockState(at.set(bx, by + 1, bz)).getCollisionShape(w, at).isEmpty()) continue;
            return top;
        }
        return Double.NaN;
    }

    /** Напрям від точки до точки, у градусах повороту. */
    static float bearing(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Чи можна йти туди на стільки блоків: земля є, не надто крута й над нею вільно. */
    static boolean clear(World w, double x0, double y0, double z0, float yaw, double reach, boolean tall) {
        double s = -Math.sin(Math.toRadians(yaw)), c = Math.cos(Math.toRadians(yaw)), y = y0;
        BlockPos.Mutable up = new BlockPos.Mutable();
        for (double d = 0.7; d <= reach + 0.01; d += 0.75) {
            double x = x0 + s * d, z = z0 + c * d, f = floor(w, x, y, z, 1.6);
            if (Double.isNaN(f) || Math.abs(f - y) > 1.15) return false;
            if (tall && !w.getBlockState(up.set(MathHelper.floor(x), MathHelper.floor(f + 1.02), MathHelper.floor(z))).getCollisionShape(w, up).isEmpty()) return false;
            y = f;
        }
        return true;
    }

    /** Найкращий напрям: якнайближчий до бажаного й до того, куди вже несе, але по землі й повз дерева. NaN - нікуди. */
    static float way(World w, double x, double y, double z, float want, float heading, double reach, boolean tall) {
        float best = Float.NaN, cost = 1e9f;
        for (int i = 0; i < 13; i++) {
            float off = (i + 1) / 2 * 22f * (i % 2 == 0 ? 1 : -1), yaw = want + off, price = Math.abs(off) + 0.35f * Math.abs(MathHelper.wrapDegrees(yaw - heading));
            if (price >= cost || !clear(w, x, y, z, yaw, reach, tall)) continue;
            cost = price;
            best = yaw;
        }
        return best;
    }

    static BlockPos stand(World w, BlockPos near, int range) {
        double y = floor(w, near.getX() + 0.5, near.getY(), near.getZ() + 0.5, range);
        return Double.isNaN(y) ? null : BlockPos.ofFloored(near.getX() + 0.5, y + 0.01, near.getZ() + 0.5);
    }

    // ---- Хто де живе ----

    static void shepherd(ServerWorld w) {
        if (Math.abs(w.getTime() - checked) < 20) return;
        checked = w.getTime();
        JELLIES.removeIf(Entity::isRemoved);
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (Depths.inside(p) || Pit.inside(p.getX(), p.getZ()) || Dreams.inside(p.getX(), p.getZ())) continue;
            if (Lair.zone(p.getX(), p.getZ())) continue; // у Лігві своя громада
            for (AbyssLand.Isle s : AbyssLand.near(p.getBlockX(), p.getBlockZ(), 62)) {
                people(w, s, p);
                predators(w, s, p);
            }
            jellies(w, p);
        }
    }

    private static void people(ServerWorld w, AbyssLand.Isle s, ServerPlayerEntity p) {
        long key = (long) s.x() << 32 | s.z() & 0xFFFFFFFFL;
        List<Entity> here = LIVE.computeIfAbsent(key, k -> new ArrayList<>());
        boolean calm = here.removeIf(e -> e.isRemoved() && !(e instanceof AbyssBeast b && b.melted)), hurt = here.removeIf(Entity::isRemoved);
        if (calm && !hurt && here.isEmpty()) COOL.remove(key); // просто далеко відійшов: громада на місці, щойно повернешся
        int id = s.wild() ? -1 : s.seed() - 900;
        if (id >= 0 && id < 5 && Memories.busy(id)) { // спогад не терпить сторонніх
            here.forEach(Entity::discard);
            here.clear();
            COOL.put(key, w.getTime() + 200);
            return;
        }
        if (!w.shouldTickEntity(new BlockPos(s.x(), s.top(), s.z()))) return;
        if (id == 90) guide(w, p, here);
        if (here.stream().anyMatch(e -> !(e instanceof AbyssFox)) || id != 90 && !here.isEmpty() || w.getTime() < COOL.getOrDefault(key, 0L)) return;
        COOL.put(key, w.getTime() + 20 * 45);
        Random r = Random.create(s.seed() * 7919L + w.getTime() / 24000);
        boolean dock = id == 90;
        float who = AbyssLand.rnd(s.seed(), 201, 5);
        if (herds(s)) herd(w, s, r, here);
        if (id == AbyssLand.VERES || dock || s.wild() && s.r() > 9 && who > 0.45f) for (int i = 0; i < 2; i++) crane(w, s, r, here, dock ? 23 : s.r() * 0.7f);
        if (s.wild()) digger(w, s, here);
    }

    // ---- Хижаки ----

    /** Чи тут лігво гончих. */
    public static boolean dens(AbyssLand.Isle s) {
        return s.wild() && s.r() > 10.5f && AbyssLand.rnd(s.seed(), 203, 8) < 0.36f;
    }

    /** Чи довкола цього острова плаває мурена. */
    public static boolean coils(AbyssLand.Isle s) {
        return s.wild() && s.r() > 12.5f && !dens(s) && AbyssLand.rnd(s.seed(), 204, 9) < 0.34f;
    }

    /** Вони є лише на диких островах і лише для тих, хто вже втримав перший спогад або досить виріс. Убитих того самого дня не вертає. */
    private static void predators(ServerWorld w, AbyssLand.Isle s, ServerPlayerEntity p) {
        long key = (long) s.x() << 32 | s.z() & 0xFFFFFFFFL, now = w.getTime();
        List<Entity> here = WILD.get(key);
        if (here != null) {
            boolean slain = here.stream().anyMatch(e -> e instanceof net.minecraft.entity.LivingEntity l && l.isDead());
            here.removeIf(Entity::isRemoved);
            if (here.isEmpty()) {
                WILD.remove(key);
                QUIET.put(key, now + (slain ? 20 * 60 * 14 : 20 * 25));
            } else if (slain) QUIET.put(key, now + 20 * 60 * 14);
            return;
        }
        boolean yard = !s.wild() && s.seed() == 900 + AbyssLand.YAR && Abyss.get(p).has(AbyssLand.YAR) && !Memories.busy(AbyssLand.YAR) && AbyssLand.rnd((int) (now / 24000), 205, 3) < 0.5f;
        if (!dens(s) && !coils(s) && !yard || now < QUIET.getOrDefault(key, 0L) || w.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        int level = ShadowData.get(p).level;
        if (!Rules.on(w, Rules.Rule.HUNTERS) || Abyss.get(p).memories == 0 && level < 22 || p.isCreative() || p.isSpectator() || !w.shouldTickEntity(new BlockPos(s.x(), s.top(), s.z()))) return;
        if (Math.hypot(p.getX() - s.x(), p.getZ() - s.z()) > s.r() + 34) return;
        hunt(w, s, p.getPos(), Math.max(4, Math.min(40, level * 7 / 10)), coils(s));
    }

    /** Випустити хижаків на цей острів. */
    public static List<Entity> hunt(ServerWorld w, AbyssLand.Isle s, Vec3d from, int level, boolean eel) {
        List<Entity> list = new ArrayList<>();
        if (eel) list.add(AbyssEel.come(w, s, level));
        else {
            Vec3d den = null, home = new Vec3d(s.x() + 0.5, s.top() + 1, s.z() + 0.5);
            for (int i = 0; i < 12; i++) { // лігво - якнайдалі від гостя
                Vec3d at = spot(w, s, w.random, s.r() * 0.75f);
                if (at != null && (den == null || at.squaredDistanceTo(from) > den.squaredDistanceTo(from))) den = at;
            }
            if (den == null) return list;
            Hunt pack = new Hunt();
            int n = 3 + (level > 12 ? 1 : 0) + (level > 26 ? 1 : 0);
            for (int i = 0; i < n; i++) {
                double a = i * 2.4, x = den.x + Math.cos(a) * (i == 0 ? 0 : 1.6), z = den.z + Math.sin(a) * (i == 0 ? 0 : 1.6), y = floor(w, x, den.y, z, 3);
                AbyssHound h = AbyssHound.come(w, Double.isNaN(y) ? den : new Vec3d(x, y, z), home, Math.round(s.r()), level, i == 0);
                pack.add(h);
                list.add(h);
            }
        }
        WILD.put((long) s.x() << 32 | s.z() & 0xFFFFFFFFL, list);
        return list;
    }

    /** Чи пасуться на цьому острові сарни. */
    public static boolean herds(AbyssLand.Isle s) {
        return s.seed() == 900 + AbyssLand.YAR && !s.wild() || s.wild() && s.r() > 12.5f && AbyssLand.rnd(s.seed(), 201, 5) < 0.62f;
    }

    private static Vec3d spot(ServerWorld w, AbyssLand.Isle s, Random r, float wide) {
        for (int i = 0; i < 14; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = wide * Math.sqrt(0.15 + 0.85 * r.nextDouble());
            int x = s.x() + (int) Math.round(Math.cos(a) * d), z = s.z() + (int) Math.round(Math.sin(a) * d), y = AbyssLand.top(s, x, z);
            if (y < 0 || !w.isChunkLoaded(x >> 4, z >> 4)) continue;
            double top = floor(w, x + 0.5, y + 1, z + 0.5, 2);
            if (!Double.isNaN(top)) return new Vec3d(x + 0.5, top, z + 0.5);
        }
        return null;
    }

    private static <T extends AbyssBeast> T put(ServerWorld w, T e, Vec3d at, Vec3d home, int range, java.util.UUID keeper) {
        e.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextFloat() * 360, 0);
        e.bodyYaw = e.headYaw = e.prevBodyYaw = e.prevHeadYaw = e.getYaw();
        e.settle(home, range, keeper);
        w.spawnEntity(e);
        return e;
    }

    /** Для перевірки й плівок: поставити тварину просто тут. */
    public static Entity place(ServerWorld w, Species s, Vec3d at, int range) {
        AbyssBeast e = switch (s) {
            case FOX -> new AbyssFox(ModEntities.FOX, w);
            case CRANE -> new AbyssCrane(ModEntities.CRANE, w);
            default -> {
                AbyssDeer d = new AbyssDeer(ModEntities.DEER, w);
                d.grow(AbyssDeer.DOE);
                yield d;
            }
        };
        return put(w, e, at, at, range, null);
    }

    /** Гурт сарн на цьому острові: n голів. */
    public static List<Entity> graze(ServerWorld w, AbyssLand.Isle s, int n) {
        List<Entity> list = new ArrayList<>();
        herd(w, s, w.random, list, n);
        return list;
    }

    private static void herd(ServerWorld w, AbyssLand.Isle s, Random r, List<Entity> here) {
        herd(w, s, r, here, 4 + r.nextInt(3));
    }

    private static void herd(ServerWorld w, AbyssLand.Isle s, Random r, List<Entity> here, int n) {
        Vec3d mid = spot(w, s, r, s.r() * 0.6f), home = new Vec3d(s.x() + 0.5, s.top() + 1, s.z() + 0.5);
        if (mid == null) return;
        Herd herd = new Herd();
        for (int i = 0; i < n; i++) {
            double x = mid.x, z = mid.z, y = Double.NaN;
            for (int k = 0; k < 6 && Double.isNaN(y); k++) {
                x = mid.x + (r.nextDouble() - 0.5) * 7;
                z = mid.z + (r.nextDouble() - 0.5) * 7;
                y = floor(w, x, mid.y, z, 4);
            }
            if (Double.isNaN(y)) continue;
            AbyssDeer d = new AbyssDeer(ModEntities.DEER, w);
            d.grow(i == 0 || i == 3 && n > 4 ? AbyssDeer.STAG : i == 2 || i == 5 ? AbyssDeer.FAWN : AbyssDeer.DOE);
            herd.add(d);
            here.add(put(w, d, new Vec3d(x, y, z), home, (int) (s.r() * 0.85f), null));
        }
    }

    private static void crane(ServerWorld w, AbyssLand.Isle s, Random r, List<Entity> here, float wide) {
        Vec3d at = spot(w, s, r, wide);
        if (at != null) here.add(put(w, new AbyssCrane(ModEntities.CRANE, w), at, new Vec3d(s.x() + 0.5, s.top() + 1, s.z() + 0.5), Math.round(wide), null));
    }

    /** На пристані лис сидить біля арки найближчого непройденого спогаду й веде до нього. */
    private static void guide(ServerWorld w, ServerPlayerEntity p, List<Entity> here) {
        Abyss.Data a = Abyss.get(p);
        int next = -1;
        for (int i = 0; i < 5 && next < 0; i++) if (!a.has(i) && (i != AbyssLand.VERES || Path.LORD.in(ShadowData.get(p).path))) next = i;
        for (Entity e : here)
            if (e instanceof AbyssFox f) {
                if (f.idle() && f.aim != next && f.squaredDistanceTo(p) > 12 * 12) f.melt(); // той спогад уже пройдено
                return;
            }
        if (next < 0 || w.getTime() < rested) return;
        rested = w.getTime() + 20 * 30;
        double c = Math.cos(AbyssLand.angle(next)), q = Math.sin(AbyssLand.angle(next));
        Vec3d at = new Vec3d(c * 23 - q * 2.6 + 0.5, AbyssLand.DOCK + 1, q * 23 + c * 2.6 + 0.5);
        AbyssFox f = put(w, new AbyssFox(ModEntities.FOX, w), at, at, 200, null);
        List<Vec3d> way = new ArrayList<>();
        for (double t = 26; t < AbyssWorks.roadEnd(next); t += 4) {
            double[] k = AbyssWorks.road(next, t);
            way.add(new Vec3d(k[0], k[1], k[2]));
        }
        double[] end = AbyssWorks.start(next);
        way.add(new Vec3d(end[0], end[1], end[2]));
        f.lead(way);
        f.aim = next;
        here.add(f);
    }

    /** На дикому острові лис знає, де закопано скриню. */
    private static void digger(ServerWorld w, AbyssLand.Isle s, List<Entity> here) {
        int[] c = AbyssWorks.chest(s);
        if (c == null || !w.isChunkLoaded(c[0] >> 4, c[2] >> 4)) return;
        BlockEntity b = w.getBlockEntity(new BlockPos(c[0], c[1], c[2]));
        if (!(b instanceof LootableContainerBlockEntity k) || k.getLootTable() == null) return; // уже порожня
        double a = AbyssLand.rnd(s.seed(), 202, 7) * Math.PI * 2, d = s.r() * 0.66;
        double x = s.x() + 0.5 + Math.cos(a) * d, z = s.z() + 0.5 + Math.sin(a) * d, y = floor(w, x, AbyssLand.top(s, MathHelper.floor(x), MathHelper.floor(z)) + 1, z, 3);
        if (Double.isNaN(y)) return;
        AbyssFox f = put(w, new AbyssFox(ModEntities.FOX, w), new Vec3d(x, y, z), new Vec3d(x, y, z), 60, null);
        Vec3d from = new Vec3d(x, y, z), to = new Vec3d(c[0] + 0.5, c[1], c[2] + 0.5), way = to.subtract(from);
        double len = way.horizontalLength();
        f.lead(List.of(from.add(way.multiply(0.33)).add(-way.z / len * 3, 0, way.x / len * 3), from.add(way.multiply(0.7)).add(way.z / len * 2, 0, -way.x / len * 2), to.subtract(way.multiply(1.5 / len))));
        here.add(f);
    }

    private static void jellies(ServerWorld w, ServerPlayerEntity p) {
        int near = 0;
        for (AbyssJelly j : JELLIES) if (j.squaredDistanceTo(p) < 62 * 62) near++;
        if (near >= 11) return;
        for (int k = 0; k < 6; k++) {
            double a = w.random.nextDouble() * Math.PI * 2, d = 16 + w.random.nextDouble() * 42, x = p.getX() + Math.cos(a) * d, z = p.getZ() + Math.sin(a) * d;
            double y = Math.max(AbyssLand.SEA + 9, p.getY() - 14 + w.random.nextDouble() * 34);
            if (y > 180 || Math.hypot(x, z) < AbyssLand.DOCK_R + 7 || !w.isChunkLoaded(MathHelper.floor(x) >> 4, MathHelper.floor(z) >> 4)) continue;
            boolean clear = true;
            for (AbyssLand.Isle s : AbyssLand.near(MathHelper.floor(x), MathHelper.floor(z), 8)) if (!s.wild() || Math.abs(y - s.top()) < 5 && Math.hypot(x - s.x(), z - s.z()) < s.r() + 4) clear = false;
            for (AbyssJelly j : JELLIES) if (j.squaredDistanceTo(x, y, z) < 90) clear = false;
            if (!clear || !w.isSpaceEmpty(new net.minecraft.util.math.Box(x - 4, y - 3, z - 4, x + 4, y + 4, z + 4))) continue;
            JELLIES.add(AbyssJelly.come(w, new Vec3d(x, y, z), w.random.nextInt(1000)));
            return;
        }
    }

    // ---- У Лігві ----

    /** Хто з друзів оселяється в Лігві цього гравця. */
    static List<Entity> settle(ServerWorld w, ServerPlayerEntity p, Vec3d home, float wide) {
        List<Entity> all = new ArrayList<>();
        Random r = Random.create(p.getUuid().hashCode());
        java.util.function.Supplier<Vec3d> any = () -> {
            for (int i = 0; i < 20; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 5 + r.nextDouble() * (wide - 8), x = home.x + Math.cos(a) * d, z = home.z + Math.sin(a) * d, y = floor(w, x, home.y, z, 4);
                if (!Double.isNaN(y)) return new Vec3d(x, y, z);
            }
            return home;
        };
        if (friend(p, Species.DEER)) {
            Herd herd = new Herd();
            for (int i = 0; i < 4; i++) {
                AbyssDeer d = new AbyssDeer(ModEntities.DEER, w);
                d.grow(i == 3 ? AbyssDeer.STAG : 2 - i);
                herd.add(d);
                all.add(put(w, d, any.get(), home, Math.round(wide - 3), p.getUuid()));
            }
        }
        if (friend(p, Species.FOX)) all.add(put(w, new AbyssFox(ModEntities.FOX, w), any.get(), home, Math.round(wide - 3), p.getUuid()));
        if (friend(p, Species.CRANE)) for (int i = 0; i < 2; i++) all.add(put(w, new AbyssCrane(ModEntities.CRANE, w), any.get(), home, Math.round(wide - 3), p.getUuid()));
        if (friend(p, Species.JELLY)) for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5 + 0.4;
            all.add(AbyssJelly.come(w, home.add(Math.cos(a) * (wide + 9), 2 + i * 3.4, Math.sin(a) * (wide + 9)), i * 7 + 3));
        }
        return all;
    }
}
