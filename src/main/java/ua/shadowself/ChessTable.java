package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Тіньові шахи: на столі стоять ті, кого ти здолав. На ярмарку за столом чекає суперник, удома грає власна тінь, а навпроти завжди може сісти інший гравець.
 * Хто переможений, той має свою фігуру; кого ще не бив, на тому місці стоїть безлика крапля.
 */
public class ChessTable extends Entity {
    /** Де грають: удома, на ярмарку з гравцем, на ярмарку двоє тіней між собою. */
    public static final int HOME = 0, FAIR = 1, SHOW = 2;
    /** Половина дошки, висота її поверхні й поле. */
    public static final float HALF = 0.9f, TOP = 0.86f, CELL = HALF / 4;
    public static final int SIT = -1, FOES = 5;
    private static final TrackedData<String> BOARD = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.STRING), ARMIES = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.STRING);
    /** Останній хід разом із тим, кого взято: хід | (фігура + 8) << 16 | чи на проході << 20; -1 - ще не ходили. */
    private static final TrackedData<Integer> LAST = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER), RESULT = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER),
            KIND = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER), WHITE = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER), BLACK = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER),
            FOE = DataTracker.registerData(ChessTable.class, TrackedDataHandlerRegistry.INTEGER);
    private static final AbyssEcho.Who[] FACES = {AbyssEcho.Who.GUEST_G, AbyssEcho.Who.GUEST_A, AbyssEcho.Who.GUEST_E, AbyssEcho.Who.GUEST_H, AbyssEcho.Who.GUEST_F};
    private static final int[] PRIZE = {2, 3, 4, 6, 10};
    /** Війська суперників ярмарку: пішак, кінь, слон, тура, ферзь, король. */
    private static final String[] TROOPS = {
            "chicken,rabbit,parrot,turtle,fox,sheep",
            "silverfish,spider,bee,iron_golem,witch,villager",
            "zombie,wolf,stray,slime,enderman,husk",
            "pillager,horse,evoker,ravager,witch,vindicator",
            "endermite,hoglin,blaze,shulker,warden,wither_skeleton"};

    public static final Item ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("shadow_chess"), new Item(new Item.Settings().maxCount(1).rarity(Rarity.EPIC)) {
        @Override
        public ActionResult useOnBlock(ItemUsageContext ctx) {
            if (ctx.getSide() != Direction.UP) return ActionResult.PASS;
            Vec3d at = Vec3d.ofBottomCenter(ctx.getBlockPos().up());
            World w = ctx.getWorld();
            if (!w.isSpaceEmpty(new Box(at.x - 0.95, at.y + 0.05, at.z - 0.95, at.x + 0.95, at.y + 1.3, at.z + 0.95))) {
                if (ctx.getPlayer() instanceof ServerPlayerEntity p) ShadowLogic.say(p, "chess_room");
                return ActionResult.FAIL;
            }
            if (w instanceof ServerWorld s) {
                ChessTable t = new ChessTable(ModEntities.CHESS, s);
                float yaw = Math.round((ctx.getPlayerYaw()) / 90) * 90;
                t.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
                s.spawnEntity(t);
                ctx.getStack().decrementUnlessCreative(1, ctx.getPlayer());
                s.playSound(null, at.x, at.y, at.z, ModSounds.FLOW_OUT, SoundCategory.BLOCKS, 0.7f, 0.9f);
            }
            return ActionResult.success(w.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
            ModItems.lore(tooltip, "shadow_chess");
        }
    });

    private static AttachmentType<Integer> beaten;

    private Chess game = new Chess();
    private String parsed = "";
    private AbyssEcho rival, other;
    private CompletableFuture<Integer> thought;
    private long thinkSince, restAt, awaySince = -1;
    private int plies;
    private UUID whiteId, blackId;
    /** Лише на екрані: коли ступили останній раз і чим. */
    public int moved = -1, seenLast = -2, overAt = -1;
    public float shown;

    public ChessTable(EntityType<? extends ChessTable> type, World world) {
        super(type, world);
        ignoreCameraFrustum = true;
    }

    static void init() {
        beaten = AttachmentRegistry.create(ShadowSelf.id("chess"), b -> b.persistent(Codec.INT).copyOnDeath());
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(BOARD, new Chess().save());
        b.add(ARMIES, ",,,,,|,,,,,");
        b.add(LAST, -1);
        b.add(RESULT, 0);
        b.add(KIND, HOME);
        b.add(WHITE, 0);
        b.add(BLACK, 0);
        b.add(FOE, 0);
    }

    // ---- Що бачить екран ----

    public int kind() {
        return dataTracker.get(KIND);
    }

    public int last() {
        return dataTracker.get(LAST);
    }

    /** Кого взято останнім ходом; 0 - нікого. */
    public int taken() {
        return last() < 0 ? 0 : (last() >> 16 & 15) - 8;
    }

    /** Де він стояв: на проході - не там, куди ступили. */
    public int victimAt() {
        int to = Chess.to(last() & 0xFFFF);
        return (last() >> 20 & 1) == 0 ? to : to + (taken() > 0 ? 8 : -8);
    }

    public int result() {
        return dataTracker.get(RESULT);
    }

    public int foe() {
        return dataTracker.get(FOE);
    }

    public boolean white(Entity e) {
        return dataTracker.get(WHITE) == e.getId();
    }

    public boolean black(Entity e) {
        return dataTracker.get(BLACK) == e.getId();
    }

    /** Чи сидить хтось за білих. */
    public boolean busy() {
        return dataTracker.get(WHITE) != 0;
    }

    public boolean human() {
        return dataTracker.get(BLACK) > 0;
    }

    /** Чи зараз черга цього гравця. */
    public boolean turn(Entity e) {
        return result() == Chess.GOES && (board().side > 0 ? white(e) : black(e));
    }

    /** Партія, прочитана з того, що надіслав сервер. */
    public Chess board() {
        if (!getWorld().isClient) return game;
        String s = dataTracker.get(BOARD);
        if (!s.equals(parsed)) {
            parsed = s;
            game = Chess.load(s);
        }
        return game;
    }

    /** Хто стоїть за цю фігуру; порожньо - безлика. */
    public String actor(int piece) {
        String[] sides = dataTracker.get(ARMIES).split("\\|", -1), all = sides[piece > 0 || sides.length < 2 ? 0 : 1].split(",", -1);
        int k = Math.abs(piece) - 1;
        return k < 0 || k >= all.length ? "" : all[k];
    }

    /** Середина поля у світі. Білі стоять ближче до того, хто ставив стіл. */
    public Vec3d cell(int sq) {
        return getPos().add(turned(new Vec3d(((sq & 7) - 3.5) * CELL, TOP, ((sq >> 3) - 3.5) * CELL)));
    }

    /** З місцевого простору дошки (x - стовпчики, z - ряди) у світ. */
    public Vec3d turned(Vec3d v) {
        double a = Math.toRadians(getYaw()), c = Math.cos(a), s = Math.sin(a);
        return new Vec3d(-v.x * c - v.z * s, v.y, -v.x * s + v.z * c);
    }

    /** Поле, на яке падає погляд; фігури теж рахуються, бо вони заступають дошку. -1 - повз. */
    public int look(Vec3d eye, Vec3d way) {
        Chess c = board();
        double near = 7;
        int best = -1;
        for (int sq = 0; sq < 64; sq++) {
            Vec3d at = cell(sq);
            double high = c.at[sq] == 0 ? 0.004 : 0.1 + 0.045 * Math.abs(c.at[sq]), half = c.at[sq] == 0 ? CELL / 2 : CELL * 0.36;
            Box b = new Box(at.x - half, at.y - 0.01, at.z - half, at.x + half, at.y + high, at.z + half);
            var hit = b.raycast(eye, eye.add(way.multiply(near)));
            if (hit.isEmpty()) continue;
            near = hit.get().distanceTo(eye);
            best = sq;
        }
        return best;
    }

    // ---- Сервер: партія ----

    ChessTable of(int kind) {
        dataTracker.set(KIND, kind);
        if (kind == SHOW) dataTracker.set(ARMIES, TROOPS[3] + "|" + TROOPS[2]);
        else if (kind == FAIR) dataTracker.set(ARMIES, ",,,,,|" + TROOPS[0]);
        return this;
    }

    private void tell() {
        dataTracker.set(BOARD, game.save());
    }

    private void sound(SoundEvent s, float pitch) {
        getWorld().playSound(null, getX(), getY() + TOP, getZ(), s, SoundCategory.PLAYERS, 0.7f, pitch);
    }

    private ServerPlayerEntity player(UUID id) {
        return id != null && getWorld().getPlayerByUuid(id) instanceof ServerPlayerEntity p && p.isAlive() ? p : null;
    }

    static int beaten(ServerPlayerEntity p) {
        return p.getAttachedOrElse(beaten, 0);
    }

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(beaten);
    }

    /** Наступний суперник на ярмарку: спершу малеча, останнім майстер. */
    static int next(ServerPlayerEntity p) {
        int mask = beaten(p);
        for (int i = 0; i < FOES; i++) if ((mask >> i & 1) == 0) return i;
        return FOES - 1;
    }

    private static final String[][] ROLES = {
            {"silverfish", "endermite", "zombie", "skeleton", "drowned", "husk", "chicken", "rabbit", "slime", "zombified_piglin", "pillager", "bee", "pig", "sheep"},
            {"horse", "spider", "cave_spider", "wolf", "hoglin", "strider", "goat", "donkey", "llama", "camel", "polar_bear", "fox", "zoglin"},
            {"witch", "evoker", "stray", "blaze", "illusioner", "phantom", "breeze", "bogged", "skeleton", "vex", "allay", "cat", "parrot"},
            {"iron_golem", "ravager", "shulker", "slime", "magma_cube", "guardian", "cow", "mooshroom", "turtle", "panda", "creeper"},
            {"warden", "wither", "elder_guardian", "enderman", "evoker", "ghast", "witch", "creeper", "snow_golem", "villager"},
            {"wither_skeleton", "piglin_brute", "vindicator", "piglin", "zombie_villager", "husk", "drowned", "pillager", "zombie", "skeleton", "iron_golem"}};

    /** Військо з переможених: на кожну роль - найдостойніший, якого вже бито, і жоден не стоїть двічі. */
    public static String army(ServerPlayerEntity p) {
        Map<String, Integer> slain = Morph.slain(p);
        List<String> taken = new ArrayList<>();
        String[] all = {"", "", "", "", "", ""};
        for (int k : new int[]{5, 4, 3, 1, 2, 0}) for (String id : ROLES[k]) {
            if (all[k].isEmpty() && !taken.contains(id) && slain.containsKey("minecraft:" + id)) {
                all[k] = id;
                taken.add(id);
            }
        }
        return String.join(",", all);
    }

    /** Торкнувся дошки: сісти, продовжити або походити. */
    static void touch(ServerPlayerEntity p, int table, int move) {
        if (!(p.getWorld().getEntityById(table) instanceof ChessTable t) || t.squaredDistanceTo(p) > 5 * 5) return;
        t.touch(p, move);
    }

    void touch(ServerPlayerEntity p, int move) {
        int kind = kind();
        if (kind == SHOW) {
            ShadowLogic.say(p, "chess_watch");
            return;
        }
        boolean mine = p.getUuid().equals(whiteId), theirs = p.getUuid().equals(blackId);
        if (result() != Chess.GOES || !mine && !theirs && player(whiteId) == null) {
            sit(p);
            return;
        }
        if (!mine && !theirs) {
            if (kind == HOME && player(blackId) == null || kind == FAIR && blackId == null && plies < 8) { // живий суперник цікавіший
                blackId = p.getUuid();
                dataTracker.set(BLACK, p.getId());
                dataTracker.set(ARMIES, dataTracker.get(ARMIES).split("\\|", -1)[0] + "|" + army(p));
                thought = null;
                ServerPlayerEntity w = player(whiteId);
                if (w != null) ShadowLogic.say(w, "chess_joined", p.getDisplayName());
                ShadowLogic.say(p, "chess_black");
                if (rival != null) rival.pose(AbyssEcho.Pose.CLAP);
            } else ShadowLogic.say(p, "fair_busy");
            return;
        }
        if (mine) dataTracker.set(WHITE, p.getId());
        else dataTracker.set(BLACK, p.getId());
        if (move < 0 || (game.side > 0 ? !mine : !theirs)) return;
        go(move);
    }

    private void sit(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        boolean fair = kind() == FAIR, fresh = fair || result() != Chess.GOES || plies == 0 || whiteId != null && !whiteId.equals(p.getUuid());
        if (!fair && d.has(ShadowData.LENT)) {
            ShadowLogic.say(p, "lend_away");
            return;
        }
        if (fair && !FairGames.pay(p)) return;
        whiteId = p.getUuid();
        blackId = null;
        awaySince = -1;
        dataTracker.set(WHITE, p.getId());
        dataTracker.set(BLACK, -1);
        int foe = fair ? next(p) : -1;
        dataTracker.set(FOE, foe);
        dataTracker.set(ARMIES, army(p) + "|" + (fair ? TROOPS[foe] : army(p)));
        if (fresh) reset();
        if (fair) {
            seat(foe);
            speak(p, "start");
        } else {
            ShadowLogic.say(p, "chess_self");
            Lore.say(p, Lore.Line.CHESS);
        }
        if (army(p).split(",").length == 0) ShadowLogic.say(p, "chess_empty");
        sound(ModSounds.FLOW_IN, 1.2f);
        Lore.open(p, Lore.Page.CHESS);
    }

    private void reset() {
        game = new Chess();
        plies = 0;
        thought = null;
        dataTracker.set(LAST, -1);
        dataTracker.set(RESULT, 0);
        tell();
    }

    /** Сила того, хто грає чорними сам. */
    private int skill() {
        if (kind() == FAIR) return foe();
        ServerPlayerEntity p = player(whiteId);
        return p == null ? 1 : MathHelper.clamp(ShadowData.get(p).level / 10, 0, 5);
    }

    private void go(int m) {
        int spot = game.victim(m), who = spot < 0 ? 0 : game.at[spot];
        if (!game.play(m)) return;
        plies++;
        dataTracker.set(LAST, m | who + 8 << 16 | (spot >= 0 && spot != Chess.to(m) ? 1 << 20 : 0));
        tell();
        restAt = getWorld().getTime() + 14;
        sound(ModSounds.STEP, 1.5f);
        if (who != 0) ShadowTasks.run(t -> {
            if (t < 8) return true;
            if (!isRemoved()) sound(ModSounds.SPLAT, 1.35f);
            return false;
        });
        boolean check = game.check(game.side);
        if (check) sound(ModSounds.HEARTBEAT, 1.2f);
        ServerPlayerEntity p = player(whiteId), q = player(blackId);
        if (check && p != null) ShadowLogic.say(p, "chess_check");
        if (check && q != null) ShadowLogic.say(q, "chess_check");
        if (kind() == FAIR && q == null && p != null && random.nextInt(3) == 0) {
            if (check && game.side < 0) speak(p, "check");
            else if (who < 0 && Math.abs(who) >= Chess.KNIGHT) speak(p, "lost");
            else if (who > 0 && Math.abs(who) >= Chess.KNIGHT) speak(p, "took");
        }
        int over = game.over();
        if (over != Chess.GOES) end(over);
    }

    private void end(int over) {
        dataTracker.set(RESULT, over);
        overAt = age;
        ServerPlayerEntity p = player(whiteId), q = player(blackId);
        boolean won = over == Chess.WHITE, draw = over == Chess.STALE || over == Chess.DRAW;
        sound(draw ? ModSounds.HUM : ModSounds.COMBO, won ? 1.1f : 0.8f);
        if (kind() == SHOW) {
            restAt = getWorld().getTime() + 240;
            return;
        }
        for (ServerPlayerEntity x : new ServerPlayerEntity[]{p, q}) {
            if (x == null) continue;
            boolean mine = x == p ? won : over == Chess.BLACK;
            ShadowLogic.say(x, draw ? over == Chess.STALE ? "chess_stale" : "chess_draw" : mine ? "chess_won" : "chess_lost");
            if (mine) Path.done(x, Path.CHESS);
        }
        if (p == null || q != null) return;
        if (kind() == FAIR) {
            speak(p, won ? "loses" : draw ? "draw" : "wins");
            if (rival != null) rival.pose(won ? AbyssEcho.Pose.CLAP : AbyssEcho.Pose.LAUGH);
            if (!won) return;
            int mask = beaten(p), foe = foe();
            boolean first = mask == 0;
            p.setAttached(beaten, mask | 1 << foe);
            FairGames.win(p, PRIZE[foe], getPos(), Text.translatable("item.shadowself.shadow_chess"));
            if (first) p.getInventory().offerOrDrop(new ItemStack(ITEM));
            if ((mask | 1 << foe) == (1 << FOES) - 1) {
                if (mask != (1 << FOES) - 1) p.getInventory().offerOrDrop(new ItemStack(ModItems.HEART, 2));
                Path.done(p, Path.CHESS_ALL);
            }
        } else if (won) {
            if (plies > 14) ShadowLogic.addXp(p, ShadowData.get(p), 10 + 10 * skill());
            Words.say(p, Text.translatable("chess.shadowself.self.loses." + random.nextInt(2)));
        } else if (!draw) Words.say(p, Text.translatable("chess.shadowself.self.wins." + random.nextInt(2)));
    }

    /** Каже суперник, а не тінь. */
    private void speak(ServerPlayerEntity p, String what) {
        ServerPlayNetworking.send(p, new Net.Reply(Text.translatable("chess.shadowself.foe." + foe() + "." + what), 0x9FEBD6));
    }

    private AbyssEcho seat(AbyssEcho.Who who, double side) {
        Vec3d at = getPos().add(turned(new Vec3d(0, 0, 1.42 * side))), to = getPos().subtract(at);
        AbyssEcho e = AbyssEcho.come((ServerWorld) getWorld(), who, AbyssEcho.Pose.STAND, at, (float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        Fair.THINGS.add(e);
        return e;
    }

    private void seat(int foe) {
        if (rival != null && !rival.isRemoved() && rival.who() == FACES[foe]) return;
        if (rival != null) rival.fade();
        rival = seat(FACES[foe], 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            shown = Math.min(1, shown + 0.05f);
            if (last() != seenLast) {
                moved = seenLast == -2 ? -100 : age;
                seenLast = last();
            }
            if (result() == Chess.GOES) overAt = -1;
            else if (overAt < 0) overAt = age;
            return;
        }
        long now = getWorld().getTime();
        int kind = kind();
        if (kind != HOME && rival == null) {
            seat(kind == SHOW ? 3 : 0);
            if (kind == SHOW) other = seat(FACES[1], -1);
        }
        ServerPlayerEntity p = player(whiteId), q = player(blackId);
        if (kind != SHOW) {
            // Встав і пішов: на ярмарку партія пропала, удома чекатиме
            boolean gone = whiteId != null && (p == null || p.squaredDistanceTo(this) > 14 * 14);
            if (!gone) awaySince = -1;
            else if (awaySince < 0) awaySince = now;
            else if (now - awaySince > 300) {
                if (kind == FAIR) reset();
                whiteId = kind == FAIR ? null : whiteId;
                blackId = null;
                dataTracker.set(WHITE, 0);
                dataTracker.set(BLACK, 0);
                awaySince = -1;
            }
            if (blackId != null && q == null) {
                blackId = null;
                dataTracker.set(BLACK, -1);
            }
            if (rival != null && p != null && age % 30 == 0 && result() == Chess.GOES) rival.pose(game.side < 0 ? AbyssEcho.Pose.CHAT : AbyssEcho.Pose.STAND);
        }
        if (result() != Chess.GOES) {
            if (kind == SHOW && now > restAt) reset();
            return;
        }
        boolean thinks = kind == SHOW ? near(24) : p != null && q == null && blackId == null && game.side < 0 && dataTracker.get(WHITE) != 0;
        if (!thinks) return;
        if (thought == null) {
            Chess c = game.copy();
            int skill = kind == SHOW ? 2 + (game.side > 0 ? 1 : 0) : skill();
            long seed = random.nextLong();
            thinkSince = now;
            thought = CompletableFuture.supplyAsync(() -> c.think(skill, seed), Util.getMainWorkerExecutor());
        } else if (thought.isDone() && now > restAt && now - thinkSince > (kind == SHOW ? 50 : 16 + skill() * 5)) {
            int m = thought.join();
            thought = null;
            go(m);
        }
    }

    private boolean near(double far) {
        return getWorld().getClosestPlayer(this, far) != null;
    }

    /** Для перевірки: чия черга, чим усе скінчилося, і поставити будь-яку позицію. */
    public Chess game() {
        return game;
    }

    public void pose(String board) {
        game = Chess.load(board);
        thought = null;
        plies = 20;
        tell();
    }

    static ChessTable open(ServerWorld w, int kind, Vec3d at, float yaw) {
        ChessTable t = new ChessTable(ModEntities.CHESS, w).of(kind);
        t.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        w.spawnEntity(t);
        Fair.THINGS.add(t);
        return t;
    }

    // ---- Сама річ ----

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        return ActionResult.CONSUME; // куди саме дивиться, рахує екран і шле окремо
    }

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean isCollidable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Домашній стіл забирають навприсядки, порожньою рукою. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || isRemoved() || kind() != HOME || !(source.getAttacker() instanceof PlayerEntity p) || !p.isSneaking()) return false;
        if (!p.isCreative()) dropStack(new ItemStack(ITEM));
        sound(ModSounds.FLOW_IN, 0.9f);
        discard();
        return true;
    }

    @Override
    public boolean shouldSave() {
        return kind() == HOME && super.shouldSave();
    }

    @Override
    public ItemStack getPickBlockStack() {
        return new ItemStack(ITEM);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (!nbt.contains("Board")) return;
        game = Chess.load(nbt.getString("Board"));
        tell();
        dataTracker.set(ARMIES, nbt.getString("Armies"));
        dataTracker.set(RESULT, nbt.getInt("Result"));
        plies = nbt.getInt("Plies");
        if (nbt.containsUuid("White")) whiteId = nbt.getUuid("White");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putString("Board", game.save());
        nbt.putString("Armies", dataTracker.get(ARMIES));
        nbt.putInt("Result", result());
        nbt.putInt("Plies", plies);
        if (whiteId != null) nbt.putUuid("White", whiteId);
    }
}
