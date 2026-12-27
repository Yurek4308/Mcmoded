package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ярмарок загублених: кожен сьомий день на пристань сходяться тіні, яких ніхто не шукав. Міняються дивними речами, їздять на каруселі, танцюють і грають.
 * Грошей тут немає: кожен хоче чогось із верхнього світу, за чим скучив.
 */
public final class Fair {
    /** Крам і що за нього просять. */
    public record Deal(ItemStack good, ItemStack first, ItemStack second) {
    }

    /** Кухарка перша, коло столів; далі ті самі шестеро, а останній - іграшковик: у нього все за жетони. */
    private static final AbyssEcho.Who[] SELLERS = {AbyssEcho.Who.COOK, AbyssEcho.Who.TAILOR, AbyssEcho.Who.LAMPLIGHTER, AbyssEcho.Who.CLOCKMAKER, AbyssEcho.Who.FISHER, AbyssEcho.Who.PEDLAR, AbyssEcho.Who.READER, AbyssEcho.Who.TOYMAKER};
    private static final Lore.Line[] TALK = {Lore.Line.COOK, Lore.Line.TAILOR, Lore.Line.LAMPLIGHTER, Lore.Line.CLOCKMAKER, Lore.Line.FISHER, Lore.Line.PEDLAR, Lore.Line.READER, Lore.Line.TOYMAKER};
    public static final int STALLS = FairPlan.STALLS, GOODS = 3, TOYS = STALLS - 1, ALL = (STALLS - 1) * GOODS + 6;
    static final int GROUND = AbyssLand.DOCK + 1;

    /** Чим зайнята тінь: гуляє, сидить за столом, танцює, грає, їде, бігає наввипередки, стоїть і дивиться. */
    enum Job {STROLL, TABLE, DANCE, MUSIC, RIDE, TAG, JUGGLE, WATCH, KEEP}

    static final class Guest {
        AbyssEcho who;
        Job job;
        double angle, to, lane;
        int wait, stall = -1, number;
        AbyssEcho.Pose rest = AbyssEcho.Pose.STAND;
        Vec3d at;
        float yaw;
    }

    private static final FairStall[] TENTS = new FairStall[STALLS];
    private static final AbyssEcho[] PEOPLE = new AbyssEcho[STALLS];
    private static final List<FairGood> CRAM = new ArrayList<>();
    static final List<Guest> GUESTS = new ArrayList<>();
    static final List<net.minecraft.entity.Entity> THINGS = new ArrayList<>();
    static long week = -1;
    private static long forced = -1;
    private static int music;
    /** Коли заграла музика: за нею рахують такт ті, хто танцює. */
    static long tune;

    private Fair() {
    }

    static void open(MinecraftServer server) {
        clear();
    }

    static void clear() {
        java.util.Arrays.fill(TENTS, null);
        java.util.Arrays.fill(PEOPLE, null);
        CRAM.clear();
        GUESTS.clear();
        THINGS.clear();
        FairGames.clear();
        week = forced = -1;
    }

    /** Який зараз ярмарок за ліком; -1 - пристань порожня. */
    private static long now(MinecraftServer server) {
        long t = server.getOverworld().getTimeOfDay(), day = t / 24000;
        if (forced >= 0) {
            if (server.getTicks() < forced) return 1000000 + day / 7;
            forced = -1;
        }
        return day % 7 == 6 ? day / 7 : -1;
    }

    public static boolean on(MinecraftServer server) {
        return now(server) >= 0;
    }

    /** Скликати просто зараз на один день. */
    public static boolean call(MinecraftServer server) {
        forced = server.getTicks() + 24000;
        return true;
    }

    /** Для перевірки: розійтися. */
    public static void end(MinecraftServer server) {
        forced = -1;
        fold();
        week = -1;
    }

    static void join(ServerPlayerEntity p) {
        send(p);
    }

    private static void send(ServerPlayerEntity p) {
        Saga.Data a = Saga.get(p);
        ServerPlayNetworking.send(p, new Net.Cram(a.fair == now(p.getServer()) ? a.bought : 0));
    }

    // ---- Де хто стоїть ----

    /** Місце ятки; погляд продавця - до озера. */
    public static Vec3d stall(int i) {
        return at(FairPlan.angle(i), FairPlan.RING);
    }

    static Vec3d at(double angle, double far) {
        double[] p = FairPlan.polar(angle, far);
        return new Vec3d(p[0], GROUND, p[1]);
    }

    private static float yaw(int i) {
        return FairPlan.inward(FairPlan.angle(i));
    }

    /** Точка відносно місця під кутом angle на відстані far: side - убік, ahead - до озера. */
    static Vec3d near(double angle, double far, double side, double ahead, double up) {
        return at(angle, far).add(-Math.cos(angle) * ahead - Math.sin(angle) * side, up, -Math.sin(angle) * ahead + Math.cos(angle) * side);
    }

    // ---- Крам ----

    private static ItemStack of(ItemConvertible i, int n) {
        return new ItemStack(i, n);
    }

    private static Deal deal(ItemStack good, ItemStack first) {
        return new Deal(good, first, ItemStack.EMPTY);
    }

    private static Deal deal(ItemStack good, ItemStack first, ItemStack second) {
        return new Deal(good, first, second);
    }

    /** Перший крам у кожного завжди той самий, заради якого до нього й ідуть; решта щоразу інша. */
    static List<Deal> cram(int stall, long week) {
        if (stall == TOYS) { // шість іграшок завжди, решта - як пощастить
            List<Deal> toys = new ArrayList<>();
            int from = (int) Math.floorMod(week * 3, (long) Toy.KINDS);
            for (int i = 0; i < 3; i++) toys.add(deal(of(Toy.ITEMS[(from + i) % Toy.KINDS], 1), of(Curios.TOKEN, 4)));
            toys.add(deal(of(Curios.BALLOON, 1), of(Curios.TOKEN, 2)));
            toys.add(deal(of(Curios.CRACKER, 8), of(Curios.TOKEN, 1)));
            toys.add(week % 2 == 0 ? deal(of(ModItems.CORE, 1), of(Curios.TOKEN, 6)) : deal(of(ModItems.HEART, 1), of(Curios.TOKEN, 14)));
            return toys;
        }
        List<Deal> all = new ArrayList<>(switch (stall) {
            case 0 -> List.of(deal(of(Curios.FOG_CANDY, 3), of(Items.SUGAR, 8)), deal(of(Curios.HONEY_APPLE, 2), of(Items.APPLE, 2), of(Items.HONEY_BOTTLE, 1)), deal(of(Curios.STAR_COOKIE, 4), of(Items.WHEAT, 8), of(Items.SUGAR, 2)),
                    deal(of(Curios.UZVAR, 2), of(Items.SWEET_BERRIES, 6), of(Items.APPLE, 2)));
            case 1 -> List.of(deal(of(Curios.MASK, 1), of(Curios.SCRAP, 6), of(Items.WHITE_WOOL, 12)), deal(of(Curios.HUSH, 3), of(Items.RABBIT_HIDE, 4), of(ModItems.ESSENCE, 5)),
                    deal(of(Items.PHANTOM_MEMBRANE, 6), of(Curios.SCRAP, 2)), deal(of(AbyssBlocks.BLOOM, 6), of(Items.STRING, 16)), deal(of(Items.TOTEM_OF_UNDYING, 1), of(Curios.SCRAP, 12), of(ModItems.HEART, 1)));
            case 2 -> List.of(deal(of(Curios.LANTERN, 1), of(Items.SOUL_LANTERN, 1), of(Curios.SCRAP, 5)), deal(of(Curios.JAR_ITEM, 2), of(Items.HONEY_BOTTLE, 2), of(Items.GLOWSTONE_DUST, 8)),
                    deal(of(HouseCandle.ITEM, 1), of(Items.CANDLE, 4), of(ModItems.ESSENCE, 6)), deal(of(Items.SHROOMLIGHT, 8), of(Items.COAL, 32)), deal(of(ModItems.DARK_MATTER, 2), of(Items.INK_SAC, 8), of(Items.COAL_BLOCK, 4)));
            case 3 -> List.of(deal(of(Curios.YESTERDAY, 1), of(Items.CLOCK, 1), of(ModItems.ESSENCE, 12)), deal(of(Curios.EYE, 1), of(Items.AMETHYST_SHARD, 8), of(ModItems.DARK_MATTER, 3)),
                    deal(of(ModItems.RIFT_KEY, 2), of(Items.COPPER_INGOT, 24), of(ModItems.ESSENCE, 4)), deal(of(Items.ECHO_SHARD, 2), of(Items.CLOCK, 1), of(Curios.SCRAP, 2)), deal(of(Items.RECOVERY_COMPASS, 1), of(Items.COMPASS, 1), of(Curios.SCRAP, 5)));
            case 4 -> List.of(deal(of(Curios.SHELL, 1), of(Items.NAUTILUS_SHELL, 1), of(ModItems.ESSENCE, 6)), deal(of(Items.ENDER_PEARL, 6), of(Items.SALMON, 10)),
                    deal(of(Items.HEART_OF_THE_SEA, 1), of(Items.PUFFERFISH, 6), of(ModItems.HEART, 1)), deal(of(Items.SPONGE, 3), of(Items.COD, 16)), deal(of(Items.PRISMARINE_CRYSTALS, 16), of(Items.TROPICAL_FISH, 3)));
            case 5 -> List.of(deal(of(Curios.BELL, 1), of(Items.COOKIE, 16), of(Curios.SCRAP, 4)), deal(of(Items.NAME_TAG, 2), of(Items.PUMPKIN_PIE, 4)), deal(of(disc(week), 1), of(Items.CAKE, 1)),
                    deal(of(Items.SADDLE, 1), of(Items.SWEET_BERRIES, 24)), deal(of(Items.FIREWORK_ROCKET, 24), of(Items.COOKIE, 12)));
            default -> List.of(deal(of(ModItems.PAGE, 1), of(Items.BOOK, 3), of(Items.INK_SAC, 3)), deal(of(ModItems.CORE, 1), of(ModItems.ESSENCE, 14), of(Items.LAPIS_LAZULI, 16)), deal(of(Items.EXPERIENCE_BOTTLE, 12), of(Items.BOOK, 6)),
                    deal(of(ModItems.HEART, 1), of(ModItems.CORE, 6), of(Items.DIAMOND, 3)), deal(of(ModItems.ESSENCE, 6), of(Items.FEATHER, 16), of(Items.PAPER, 16)));
        });
        List<Deal> out = new ArrayList<>(List.of(all.remove(0)));
        java.util.Collections.shuffle(all, new Random(week * 31 + stall * 977));
        out.addAll(all.subList(0, GOODS - 1));
        return out;
    }

    private static Item disc(long week) {
        Item[] all = {Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_BLOCKS, Items.MUSIC_DISC_CHIRP, Items.MUSIC_DISC_FAR, Items.MUSIC_DISC_MALL, Items.MUSIC_DISC_MELLOHI, Items.MUSIC_DISC_STAL, Items.MUSIC_DISC_STRAD, Items.MUSIC_DISC_WARD, Items.MUSIC_DISC_WAIT};
        return all[(int) Math.floorMod(week, (long) all.length)];
    }

    /** Кому в масці - дешевше на чверть. */
    public static int asks(net.minecraft.entity.LivingEntity p, ItemStack price) {
        return price.isEmpty() ? 0 : Curios.masked(p) ? Math.max(1, (int) Math.ceil(price.getCount() * 0.75)) : price.getCount();
    }

    static void trade(ServerPlayerEntity p, FairGood g) {
        if (p.squaredDistanceTo(g) > 6 * 6) return;
        int stall = Math.min(TOYS, g.place() / GOODS);
        Saga.Data mine = Saga.get(p);
        if (mine.fair != week) {
            mine.fair = week;
            mine.bought = 0;
        }
        if ((mine.bought >> g.place() & 1) != 0) {
            ShadowLogic.say(p, "fair_taken");
            return;
        }
        for (ItemStack price : new ItemStack[]{g.first(), g.second()}) if (!p.isCreative() && !price.isEmpty() && p.getInventory().count(price.getItem()) < asks(p, price)) {
            ShadowLogic.say(p, "fair_poor", price.getName());
            ShadowLogic.sound(g, net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 0.7f);
            return;
        }
        if (!p.isCreative()) for (ItemStack price : new ItemStack[]{g.first(), g.second()}) if (!price.isEmpty()) take(p, price.getItem(), asks(p, price));
        ItemStack good = g.good().copy();
        if (!p.getInventory().insertStack(good)) p.dropItem(good, false);
        mine.bought |= 1 << g.place();
        send(p);
        ShadowLogic.sound(g, ModSounds.COIN, 1);
        p.getServerWorld().spawnParticles(ModParticles.SPARK, g.getX(), g.getY() + 0.4, g.getZ(), 16, 0.3, 0.3, 0.3, 0.03);
        Lore.say(p, TALK[stall]);
        if (PEOPLE[stall] != null) PEOPLE[stall].look(p);
        Lore.open(p, Lore.Page.FAIR);
        Path.done(p, Path.FAIR);
        Saga.write(p, Saga.Deed.FAIR, g.good().getName(), PEOPLE[stall]);
        if (good.getItem() instanceof net.minecraft.item.BlockItem || g.good().getItem() instanceof net.minecraft.item.BlockItem) Toy.got(p, g.good().getItem());
    }

    private static void take(ServerPlayerEntity p, Item item, int n) {
        for (int i = 0; i < p.getInventory().size() && n > 0; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (!s.isOf(item)) continue;
            int k = Math.min(n, s.getCount());
            s.decrement(k);
            n -= k;
        }
    }

    // ---- Щотіка ----

    static void tick(MinecraftServer server) {
        long is = now(server);
        if (server.getTicks() % 100 == 7 && is >= 0) for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
            if (!Abyss.within(p) && Path.ABYSS.in(ShadowData.get(p).path)) Lore.say(p, Lore.Line.FAIR);
        ServerWorld w = server.getWorld(Abyss.WORLD);
        if (w == null) return;
        boolean near = false;
        for (ServerPlayerEntity p : w.getPlayers()) near |= p.getPos().multiply(1, 0, 1).lengthSquared() < 74 * 74 && !p.isRemoved();
        if (is < 0 || !near) {
            if (week >= 0) fold();
            if (is < 0) week = -1;
            else if (!near) week = -2 - is; // той самий ярмарок, лише без глядачів: хто що взяв, памʼятає Saga.Data
            return;
        }
        if (week != is) {
            week = is;
            unfold(w);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) send(p);
        }
        if (music-- <= 0) { // музики грають по колу
            music = TUNE - 1;
            tune = w.getTime();
            Vec3d at = at(BAND, BAND_R);
            w.playSound(null, at.x, at.y + 1.5, at.z, ModSounds.FAIR_MUSIC, net.minecraft.sound.SoundCategory.RECORDS, 2.6f, 1);
        }
        if (server.getTicks() % 9 == 0 && w.random.nextInt(2) == 0) { // гомін: щоразу інший голос з іншого кутка
            double turn = w.random.nextFloat() * Math.PI * 2, far = 8 + w.random.nextFloat() * 26;
            w.playSound(null, Math.cos(turn) * far, GROUND + 1.5, Math.sin(turn) * far, ModSounds.CROWD, net.minecraft.sound.SoundCategory.AMBIENT, 0.55f, 0.62f + 0.6f * w.random.nextFloat());
        }
        for (int i = 0; i < STALLS; i++) {
            AbyssEcho e = PEOPLE[i];
            if (e == null || e.isRemoved()) continue;
            ServerPlayerEntity p = (ServerPlayerEntity) w.getClosestPlayer(e, 7);
            if (p != null) {
                e.look(p);
                if (server.getTicks() % 20 == 0 && p.squaredDistanceTo(e) < 4.6 * 4.6 && w.random.nextInt(5) == 0) Lore.say(p, TALK[i]);
            } else e.look(yaw(i), 0.05f);
            if (server.getTicks() % 30 == i * 3) e.pose(p != null && p.squaredDistanceTo(e) < 5 * 5 ? AbyssEcho.Pose.OFFER : FairGames.sky(w) ? AbyssEcho.Pose.SKY : i % 3 == 0 ? AbyssEcho.Pose.CHAT : i % 3 == 1 ? AbyssEcho.Pose.SIT : AbyssEcho.Pose.STAND);
        }
        FairGames.tick(w);
        FairCrowd.tick(w);
    }

    /** Довжина мелодії в тіках і де стоять музики. */
    static final int TUNE = 1440;
    static final double BAND = Math.toRadians(72.8), BAND_R = 14.9;

    private static void unfold(ServerWorld w) {
        fold();
        music = 30;
        for (int i = 0; i < STALLS; i++) {
            double a = FairPlan.angle(i);
            Vec3d at = stall(i);
            FairStall t = new FairStall(ModEntities.STALL, w).of(i);
            t.refreshPositionAndAngles(at.x, at.y, at.z, yaw(i), 0);
            w.spawnEntity(t);
            TENTS[i] = t;
            PEOPLE[i] = AbyssEcho.come(w, SELLERS[i], AbyssEcho.Pose.STAND, near(a, FairPlan.RING, 0, -0.95, 0), yaw(i));
            List<Deal> deals = cram(i, week);
            for (int k = 0; k < deals.size(); k++) { // на прилавку; в іграшковика ще й на поличці вище
                Vec3d c = near(a, FairPlan.RING, (k % 3 - 1) * 1.05, k < 3 ? 0.62 : 0.1, k < 3 ? 1.02 : 1.72);
                FairGood g = new FairGood(ModEntities.GOOD, w).of(i * GOODS + k, deals.get(k));
                g.refreshPositionAndAngles(c.x, c.y, c.z, yaw(i), 0);
                w.spawnEntity(g);
                CRAM.add(g);
            }
        }
        FairGames.unfold(w);
        FairCrowd.unfold(w);
    }

    static FairPiece piece(ServerWorld w, FairPiece.Kind kind, int number, Vec3d at, float yaw) {
        FairPiece p = new FairPiece(ModEntities.PIECE, w).of(kind, number);
        p.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        w.spawnEntity(p);
        THINGS.add(p);
        return p;
    }

    private static void fold() {
        for (FairStall t : TENTS) if (t != null) t.fold();
        for (AbyssEcho e : PEOPLE) if (e != null) e.fade();
        for (FairGood g : CRAM) g.discard();
        for (Guest g : GUESTS) {
            g.who.stopRiding();
            g.who.fade();
        }
        FairGames.fold();
        for (net.minecraft.entity.Entity e : THINGS) if (e instanceof FairPiece p) p.fold();
        else if (e instanceof AbyssEcho c) c.fade();
        else e.discard();
        java.util.Arrays.fill(TENTS, null);
        java.util.Arrays.fill(PEOPLE, null);
        CRAM.clear();
        GUESTS.clear();
        THINGS.clear();
    }

    /** Поступився місцем живій людині: іде геть, а на його місце колись прийде інший. */
    static void off(net.minecraft.entity.Entity e) {
        if (e instanceof AbyssEcho c) {
            c.fade();
            GUESTS.removeIf(g -> g.who == c);
        }
    }

    /** Для перевірки: крам на своїх місцях. */
    public static List<FairGood> cram() {
        return List.copyOf(CRAM);
    }

    public static int guests() {
        return GUESTS.size();
    }
}
