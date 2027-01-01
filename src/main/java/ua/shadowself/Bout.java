package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Бій бестіаріїв. Двоє випускають одне проти одного тих, кого самі здолали: по одному, до трьох у команді.
 * Істоти б'ються самі, своїми ударами, а господар із-за кола лише наказує: натисни, затулися, зміна, коронний.
 * Немає з ким, то проти стане власна тінь.
 */
public final class Bout {
    public static final int DRAFT = 0, FIGHT = 1, OVER = 2;
    public static final int BUDGET = 7, MOST = 3;
    /** Що можна наказати й скільки це коштує. */
    public static final int STRIKE = 0, GUARD = 1, SWAP = 2, CROWN = 3;
    public static final int[] COST = {3, 2, 2, 0};
    public static final int ENERGY = 10;
    public static final double R = 8.5;
    static final int CHOOSE = 20 * 40, LASTS = 20 * 150;
    private static final int IDLE = 0, WIND = 1, ACT = 2, STUN = 3, SLIP = 4, ENTER = 5, GONE = 6;

    private static final List<Bout> ALL = new ArrayList<>();
    private static final Map<Entity, Boolean> PUPPETS = new WeakHashMap<>();
    private static AttachmentType<Integer> wins;

    /** Один бік: чий, хто в команді, скільки в кого лишилось і що робить той, хто зараз у колі. */
    static final class Corner {
        final UUID owner;
        final Text name;
        final int side;
        List<Fighter> team = List.of();
        float[] hp = {}, most = {}, more = {};
        int on, tired;
        boolean ready;
        float energy = 4, rage;
        MobEntity body;
        Vec3d at = Vec3d.ZERO;
        double high;
        float yaw;
        int mode = GONE, left, rest = 30, guard, guarded = 99, turn = 1, asked, think;
        Fighter.Blow blow;
        boolean boosted, crowned, landing;
        int repeat;
        Vec3d from = Vec3d.ZERO, to = Vec3d.ZERO, slip = Vec3d.ZERO;
        /** Для перевірки й підсумку. */
        int landed, parried, dodged;

        Corner(ServerPlayerEntity p, Text name, int side) {
            owner = p == null ? null : p.getUuid();
            this.name = name;
            this.side = side;
        }

        Fighter now() {
            return team.isEmpty() ? null : team.get(on);
        }

        int alive() {
            int n = 0;
            for (float h : hp) if (h > 0) n++;
            return n;
        }

        float whole() {
            float a = 0, b = 0;
            for (int i = 0; i < hp.length; i++) {
                a += Math.max(0, hp[i]);
                b += most[i];
            }
            return b == 0 ? 0 : a / b;
        }

        /** Стоїть чи йде. */
        void show(int left) {
            now().show(body, null, left, null, false);
        }

        boolean fights() {
            return body != null && !body.isRemoved() && mode != GONE && hp[on] > 0;
        }
    }

    private final ServerWorld w;
    private final Vec3d center;
    private final Vec3d axis;
    private final Corner[] sides = new Corner[2];
    private int stage = DRAFT, clock;
    private Corner winner;
    private boolean told;

    private Bout(ServerWorld w, Vec3d center, Vec3d axis, Corner a, Corner b) {
        this.w = w;
        this.center = center;
        this.axis = axis;
        sides[0] = a;
        sides[1] = b;
    }

    static void init() {
        wins = AttachmentRegistry.create(ShadowSelf.id("bout_wins"), b -> b.persistent(Codec.INT).copyOnDeath());
        ServerTickEvents.END_SERVER_TICK.register(s -> ALL.removeIf(b -> !b.tick()));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(CommandManager.literal("bout")
                .executes(c -> ask(c.getSource().getPlayerOrThrow(), true) ? 1 : 0)
                .then(CommandManager.literal("shadow").executes(c -> ask(c.getSource().getPlayerOrThrow(), false) ? 1 : 0))
                .then(CommandManager.literal("leave").executes(c -> leave(c.getSource().getPlayerOrThrow()) ? 1 : 0))));
    }

    static void clear() {
        ALL.clear();
        PUPPETS.clear();
    }

    /** Ця істота зараз лише лялька в колі: її не б'ють і вона нікого не зачепить. */
    public static boolean puppet(Entity e) {
        return !PUPPETS.isEmpty() && PUPPETS.containsKey(e);
    }

    public static Bout of(ServerPlayerEntity p) {
        for (Bout b : ALL) if (b.stage != OVER && (b.sides[0].owner != null || b.sides[1].owner != null) && (p.getUuid().equals(b.sides[0].owner) || p.getUuid().equals(b.sides[1].owner))) return b;
        return null;
    }

    private Corner mine(ServerPlayerEntity p) {
        return p.getUuid().equals(sides[0].owner) ? sides[0] : sides[1];
    }

    // ---- Виклик ----

    private static boolean fits(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        return p.isAlive() && !p.isSpectator() && !p.isSleeping() && !d.has(ShadowData.LENT | ShadowData.SPIRIT) && !d.has(ShadowData.INSIDE) && !d.fighting() && !d.dueling() && of(p) == null && Burden.of(p) == null;
    }

    private static ServerPlayerEntity mate(ServerPlayerEntity p) {
        ServerPlayerEntity best = null;
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o != p && fits(o) && o.squaredDistanceTo(p) < 24 * 24 && (best == null || o.squaredDistanceTo(p) < best.squaredDistanceTo(p))) best = o;
        return best;
    }

    /** Кличе найближчого друга або власну тінь. */
    public static boolean ask(ServerPlayerEntity p, boolean friend) {
        if (!fits(p)) {
            ShadowLogic.say(p, "bout_busy");
            return false;
        }
        ServerPlayerEntity o = friend ? mate(p) : null;
        if (friend && o == null) {
            ShadowLogic.say(p, "bout_nobody");
            return false;
        }
        if (o == null) return begin(p, null) != null;
        if (ring(p, o) == null) {
            ShadowLogic.say(p, "bout_rough");
            return false;
        }
        boolean asked = Plea.ask(p, o, Plea.Kind.BOUT, Text.translatable("commune.shadowself.ask.bout", p.getName()), 20 * 30, yes -> {
            if (!yes) {
                ShadowLogic.say(p, "bout_no", o.getDisplayName());
                return;
            }
            if (!fits(p) || !fits(o) || o.squaredDistanceTo(p) > 40 * 40 || begin(p, o) == null) ShadowLogic.say(p, "bout_rough");
        });
        ShadowLogic.say(p, asked ? "bout_asked" : "bout_later", o.getDisplayName());
        return asked;
    }

    /** Рівне сухе коло поруч: центр, або null. */
    private static Vec3d ring(ServerPlayerEntity p, ServerPlayerEntity o) {
        ServerWorld w = p.getServerWorld();
        Vec3d mid = o == null ? p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(R + 2.5)) : p.getPos().lerp(o.getPos(), 0.5);
        Vec3d best = null;
        double least = 1e9;
        for (int i = 0; i < 30; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, far = i == 0 ? 0 : 3 + i * 0.35;
            Vec3d at = Skills.ground(w, new Vec3d(mid.x + Math.cos(a) * far, p.getY() + 2.5, mid.z + Math.sin(a) * far));
            double rough = Math.abs(at.y - p.getY()) * 0.6 + far * 0.12;
            for (int j = 0; j < 16 && rough < least; j++) {
                double q = j * MathHelper.TAU / 8, r = j < 8 ? 3.5 : 7;
                Vec3d s = Skills.ground(w, at.add(Math.cos(q) * r, 2.5, Math.sin(q) * r));
                double d = Math.abs(s.y - at.y);
                boolean wet = !w.getFluidState(BlockPos.ofFloored(s).down()).isEmpty() || !w.getFluidState(BlockPos.ofFloored(s)).isEmpty(), shut = !w.getBlockState(BlockPos.ofFloored(s).up()).getCollisionShape(w, BlockPos.ofFloored(s).up()).isEmpty();
                rough += d * d * 0.35 + (wet ? 5 : 0) + (shut ? 2 : 0);
            }
            if (rough < least) {
                least = rough;
                best = at;
            }
            if (least < 0.5) break;
        }
        return least > 16 ? null : best;
    }

    public static Bout begin(ServerPlayerEntity p, ServerPlayerEntity o) {
        Vec3d at = ring(p, o);
        if (at == null) {
            ShadowLogic.say(p, "bout_rough");
            return null;
        }
        Vec3d axis = p.getPos().subtract(at).multiply(1, 0, 1);
        axis = axis.lengthSquared() < 0.5 ? Vec3d.fromPolar(0, p.getYaw() + 180) : axis.normalize();
        Bout b = new Bout(p.getServerWorld(), at, axis, new Corner(p, p.getDisplayName(), 0), new Corner(o, o == null ? Text.translatable("bout.shadowself.shadow") : o.getDisplayName(), 1));
        ALL.add(b);
        for (ServerPlayerEntity q : b.owners()) {
            Lore.open(q, Lore.Page.BOUT);
            Beast.send(q);
            q.playSoundToPlayer(ModSounds.CHIME, SoundCategory.PLAYERS, 0.9f, 0.8f);
        }
        if (o != null) for (ServerPlayerEntity q : List.of(p, o)) b.aside(q); // господарі стоять за колом, а не посеред нього
        if (o == null) { // тінь обирає першою, але не показує
            Corner s = b.sides[1];
            b.put(s, b.guess(p), p);
            s.ready = true;
        }
        b.show(true);
        return b;
    }

    private void aside(ServerPlayerEntity p) {
        if (p.getPos().subtract(center).horizontalLength() > R + 0.6) return;
        Vec3d out = axis.multiply(mine(p).side == 0 ? R + 1.8 : -R - 1.8);
        for (int i = 0; i < 9; i++) {
            Vec3d at = Skills.ground(w, center.add(out.rotateY((i + 1) / 2 * (i % 2 == 0 ? 0.16f : -0.16f))).add(0, 2.5, 0));
            if (Math.abs(at.y - center.y) > 3 || !Sense.safe(w, at) || !w.isSpaceEmpty(p, p.getDimensions(p.getPose()).getBoxAt(at).contract(0.01))) continue;
            p.stopRiding();
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, p.getPos(), 1, 0, 24));
            p.teleport(w, at.x, at.y, at.z, yaw(center.subtract(at)), 8);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, 1, 0, 24));
            ShadowLogic.sound(p, ModSounds.STEP, 0.9f);
            return;
        }
    }

    private List<ServerPlayerEntity> owners() {
        List<ServerPlayerEntity> all = new ArrayList<>();
        for (Corner c : sides) if (c.owner != null && w.getServer().getPlayerManager().getPlayer(c.owner) instanceof ServerPlayerEntity p) all.add(p);
        return all;
    }

    // ---- Хто вийде ----

    /** Випадкова команда з тих, кого цей гравець уже бачив переможеними. */
    private List<Fighter> guess(ServerPlayerEntity p) {
        List<Integer> kills = Beast.kills(p);
        List<Fighter> pool = new ArrayList<>(), team = new ArrayList<>();
        for (Fighter f : Fighter.values()) if (f.owned(kills)) pool.add(f);
        Random r = p.getRandom();
        int left = BUDGET;
        for (int i = 0; i < 12 && team.size() < MOST; i++) {
            Fighter f = pool.get(r.nextInt(pool.size()));
            if (f.cost > left || team.contains(f) && pool.size() > 2) continue;
            team.add(f);
            left -= f.cost;
        }
        if (team.isEmpty()) team.add(Fighter.SHADE);
        return team;
    }

    private void put(Corner c, List<Fighter> team, ServerPlayerEntity by) {
        List<Integer> kills = by == null ? List.of() : Beast.kills(by);
        c.team = List.copyOf(team);
        c.hp = new float[team.size()];
        c.most = new float[team.size()];
        c.more = new float[team.size()];
        for (int i = 0; i < team.size(); i++) {
            Fighter f = team.get(i);
            c.more[i] = 1 + Math.min(0.15f, 0.01f * (f.beast.ordinal() < kills.size() ? kills.get(f.beast.ordinal()) : 0)); // кого здолав багато разів, того й знаєш краще
            c.most[i] = c.hp[i] = f.health() * c.more[i];
        }
    }

    /** Гравець обрав команду. */
    static void pick(ServerPlayerEntity p, List<Integer> list) {
        Bout b = of(p);
        if (b == null || b.stage != DRAFT) return;
        List<Integer> kills = Beast.kills(p);
        List<Fighter> team = new ArrayList<>();
        int left = BUDGET;
        for (int i : list) {
            if (i < 0 || i >= Fighter.values().length || team.size() >= MOST) continue;
            Fighter f = Fighter.values()[i];
            if (!f.owned(kills) || f.cost > left) continue;
            left -= f.cost;
            team.add(f);
        }
        Corner c = b.mine(p);
        if (team.isEmpty()) return;
        b.put(c, team, p);
        c.ready = true;
        b.show(true);
    }

    public static boolean leave(ServerPlayerEntity p) {
        Bout b = of(p);
        if (b == null) return false;
        b.ends(b.sides[b.mine(p).side ^ 1], "bout_left");
        return true;
    }

    // ---- Для перевірки ----

    /** Двоє без господарів: лише щоб звірити, чи всі однаково сильні. Повертає бій, який веде сам себе. */
    public static Bout trial(ServerWorld w, Vec3d at, List<Fighter> a, List<Fighter> b) {
        Bout t = new Bout(w, at, new Vec3d(1, 0, 0), new Corner(null, Text.empty(), 0), new Corner(null, Text.empty(), 1));
        t.put(t.sides[0], a, null);
        t.put(t.sides[1], b, null);
        t.sides[0].ready = t.sides[1].ready = true;
        ALL.add(t);
        return t;
    }

    public int clock() {
        return clock;
    }

    public int stage() {
        return stage;
    }

    public Vec3d center() {
        return center;
    }

    public MobEntity body(int side) {
        return sides[side].body;
    }

    public float whole(int side) {
        return sides[side].whole();
    }

    public int alive(int side) {
        return sides[side].alive();
    }

    public Fighter now(int side) {
        return sides[side].now();
    }

    public void team(int side, Fighter... team) {
        put(sides[side], List.of(team), null);
        sides[side].ready = true;
    }

    public void fill(int side, float energy, float rage) {
        sides[side].energy = energy;
        sides[side].rage = rage;
    }

    public void wound(int side, float part) {
        Corner c = sides[side];
        if (c.hp[c.on] > 0) c.hp[c.on] = c.most[c.on] * part;
    }

    /** Стоять і чекають: щоб роздивитися один удар. */
    public void calm(int ticks) {
        for (Corner c : sides) c.rest = ticks;
    }

    /** Один удар на замовлення. */
    public void wish(int side, int blow) {
        Corner c = sides[side];
        c.rest = 0;
        Fighter.Blow b = c.now().blows[blow];
        Vec3d off = c.at.subtract(sides[side ^ 1].at).multiply(1, 0, 1);
        if (b.how() == Fighter.How.HIT && off.length() > b.reach() * 0.85) c.at = c.at.subtract(off.normalize().multiply(off.length() - b.reach() * 0.85)); // здалеку не дістане
        start(c, b, false);
    }

    public int won() {
        return winner == null ? -1 : winner.side;
    }

    public int count(int side, String what) {
        Corner c = sides[side];
        return switch (what) {
            case "landed" -> c.landed;
            case "parried" -> c.parried;
            case "dodged" -> c.dodged;
            default -> c.asked;
        };
    }

    public String plot() {
        StringBuilder s = new StringBuilder("stage " + stage + " clock " + clock);
        for (Corner c : sides) s.append(" | ").append(c.team).append(" on ").append(c.on).append(" hp ").append(c.hp.length == 0 ? 0 : Math.round(c.hp[c.on])).append(" mode ").append(c.mode).append(" left ").append(c.left).append(" rest ").append(c.rest).append(" energy ").append(Math.round(c.energy)).append(" rage ").append(Math.round(c.rage)).append(" landed ").append(c.landed).append(" dodged ").append(c.dodged).append(" parried ").append(c.parried);
        return s.toString();
    }

    // ---- Хід ----

    private boolean tick() {
        clock++;
        for (Corner c : sides) {
            if (stage == OVER || c.owner == null) continue;
            ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(c.owner);
            if (p == null || !p.isAlive() || p.getWorld() != w || p.getPos().squaredDistanceTo(center) > 42 * 42) {
                ends(sides[c.side ^ 1], "bout_left");
                break;
            }
        }
        switch (stage) {
            case DRAFT -> {
                if (sides[0].ready && sides[1].ready || clock > CHOOSE) {
                    for (Corner c : sides) if (!c.ready) put(c, guess(w.getServer().getPlayerManager().getPlayer(c.owner)), w.getServer().getPlayerManager().getPlayer(c.owner));
                    stage = FIGHT;
                    clock = 0;
                    for (Corner c : sides) enter(c, 0);
                    sound(center, ModSounds.AWAKEN, 1.1f, 0.9f);
                }
            }
            case FIGHT -> fight();
            default -> {
                if (clock == 60) for (Corner c : sides) melt(c);
                if (clock > 70) return false;
                for (Corner c : sides) if (c.fights()) {
                    c.show(-1);
                    settle(c);
                }
            }
        }
        if (clock % 3 == 0 || stage == DRAFT && clock % 20 == 0) show(false);
        return true;
    }

    private void fight() {
        for (Corner c : sides) {
            c.energy = Math.min(ENERGY, c.energy + 1 / 32f);
            if (c.owner == null) coaches(c, sides[c.side ^ 1]);
        }
        for (Corner c : sides) acts(c, sides[c.side ^ 1]);
        // Двоє не стоять одне в одному
        Corner a = sides[0], b = sides[1];
        if (a.fights() && b.fights()) {
            Vec3d d = b.at.subtract(a.at).multiply(1, 0, 1);
            double far = d.length(), need = 0.8 + 0.5 * (a.body.getWidth() + b.body.getWidth());
            if (far < need && a.mode != ACT && b.mode != ACT) {
                Vec3d push = (far < 0.05 ? axis : d.multiply(1 / far)).multiply((need - far) * 0.3);
                a.at = a.at.subtract(push);
                b.at = b.at.add(push);
            }
        }
        for (Corner c : sides) settle(c);
        for (Corner c : sides) if (c.alive() == 0 && c.left <= 0 && c.mode == GONE) {
            ends(sides[c.side ^ 1], null);
            return;
        }
        if (clock >= LASTS) ends(sides[0].whole() == sides[1].whole() ? null : sides[0].whole() > sides[1].whole() ? sides[0] : sides[1], "bout_time");
        else if (clock == LASTS - 20 * 30) for (ServerPlayerEntity p : owners()) ShadowLogic.say(p, "bout_late");
    }

    private void enter(Corner c, int i) {
        c.on = i;
        Fighter f = c.team.get(i);
        Vec3d at = Skills.ground(w, center.add(axis.multiply(c.side == 0 ? 5 : -5)).add(0, 2.5, 0));
        MobEntity e = f.body(w);
        if (e == null) return;
        c.body = e;
        c.at = at;
        c.high = 0;
        c.yaw = yaw(center.subtract(at));
        c.mode = ENTER;
        c.left = 22;
        c.rest = 20 + w.random.nextInt(14);
        c.guard = 0;
        c.repeat = 0;
        PUPPETS.put(e, true);
        e.refreshPositionAndAngles(at.x, at.y + f.high, at.z, c.yaw, 0);
        e.bodyYaw = e.headYaw = c.yaw;
        w.spawnEntity(e);
        e.addCommandTag(Skills.EATEN); // світ закриють посеред бою, і бійці не лишаться стояти статуями
        f.show(e, null, -1, null, false);
        e.setHealth(Math.max(1, 100 * c.hp[i] / c.most[i]));
        ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, at, 1.6f, c.side == 0 ? 4 : 2, 40));
        ripple(at, 0.3f, 2.6f, 16, hue(c));
        sound(at, ModSounds.FLOW_OUT, 1, 0.7f);
    }

    private static int hue(Corner c) {
        return c.side == 0 ? 0x5FC8FF : 0xFF7890;
    }

    private void melt(Corner c) {
        if (c.body == null || c.body.isRemoved()) return;
        ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_PUDDLE, c.body.getPos(), 1.6f, 0, 26));
        ShadowLogic.puff(c.body, 14);
        c.body.discard();
        c.body = null;
    }

    private static float yaw(Vec3d to) {
        return (float) Math.toDegrees(Math.atan2(-to.x, to.z));
    }

    private void ripple(Vec3d at, float from, float to, int life, int hue) {
        Hush.send(w, new Net.Ripple(at.x, at.y, at.z, from, to, 0, 180, life, hue));
    }

    private void sound(Vec3d at, SoundEvent s, float loud, float pitch) {
        w.playSound(null, at.x, at.y + 1, at.z, s, SoundCategory.PLAYERS, loud, pitch);
    }

    /** Тіло стає туди, де йому бути: на землю, у межах кола, лицем куди слід. */
    private void settle(Corner c) {
        if (c.body == null || c.body.isRemoved() || c.hp.length == 0) return;
        Vec3d off = c.at.subtract(center).multiply(1, 0, 1);
        double edge = R - 0.5 - c.body.getWidth() * 0.4;
        if (off.length() > edge) off = off.normalize().multiply(edge);
        Vec3d at = new Vec3d(center.x + off.x, c.at.y, center.z + off.z);
        double y = Slant.top(w, new BlockPos.Mutable(), MathHelper.floor(at.x), MathHelper.floor(at.y + 0.5), MathHelper.floor(at.z), 2, 6);
        if (!Double.isNaN(y)) at = new Vec3d(at.x, MathHelper.lerp(Math.abs(y - at.y) > 1.6 ? 1 : 0.5, at.y, y), at.z);
        c.at = at;
        if (c.hp[c.on] <= 0) return; // уже стікає
        c.body.setPosition(at.x, at.y + c.now().high + c.high, at.z);
        c.body.setOnGround(c.high < 0.05 && c.now().high < 0.4);
        c.body.setYaw(c.yaw);
        c.body.setBodyYaw(c.yaw);
        c.body.setHeadYaw(c.yaw);
        c.body.setVelocity(Vec3d.ZERO);
        c.body.fallDistance = 0;
    }

    private void face(Corner c, Vec3d at, float most) {
        Vec3d to = at.subtract(c.at);
        if (to.horizontalLengthSquared() > 0.04) c.yaw = MathHelper.stepUnwrappedAngleTowards(c.yaw, yaw(to), most);
    }

    private void acts(Corner c, Corner f) {
        if (c.mode == GONE) { // той упав: за мить виходить наступний
            if (c.left > 0 && --c.left == 0) for (int i = 0; i < c.hp.length; i++) if (c.hp[i] > 0) {
                enter(c, i);
                break;
            }
            return;
        }
        if (c.body == null || c.body.isRemoved()) { // хтось чужий прибрав тіло: виходить знову
            if (c.hp[c.on] > 0) enter(c, c.on);
            return;
        }
        Fighter me = c.now();
        boolean foe = f.fights() && f.mode != ENTER;
        LivingEntity him = f.body;
        Vec3d to = f.at.subtract(c.at).multiply(1, 0, 1);
        double far = to.length();
        if (c.guard > 0) {
            c.guard--;
            c.guarded++;
            if (c.guard == 0 && c.mode == IDLE) c.rest = Math.min(c.rest, 8);
        }
        switch (c.mode) {
            case ENTER -> {
                c.show(-1);
                if (--c.left <= 0) c.mode = IDLE;
            }
            case STUN -> {
                me.show(c.body, null, -1, him, true);
                c.high = 0;
                if (clock % 10 == 0) ShadowLogic.puff(c.body, 2);
                if (--c.left <= 0) c.mode = IDLE;
            }
            case SLIP -> {
                c.show(-1);
                c.at = c.at.add(c.slip);
                c.high = 0.5 * MathHelper.sin(c.left / 7f * MathHelper.PI);
                if (foe) face(c, f.at, 30);
                if (--c.left <= 0) {
                    c.high = 0;
                    c.mode = IDLE;
                }
            }
            case WIND -> {
                c.left--;
                if (foe && c.left > 3) face(c, f.at, 24);
                if (foe && c.left > 2 && c.blow.how() == Fighter.How.HIT && far > c.blow.reach() * 0.7) c.at = c.at.add(to.multiply(me.pace * 0.55 / far)); // замахуючись, ще підступає, а не б'є повітря
                me.show(c.body, c.blow, c.left, him, false);
                if (c.left == c.blow.warn() / 2 && foe) slips(f, c);
                if (c.left <= 0) strike(c, f);
            }
            case ACT -> goes(c, f);
            default -> {
                c.show(-1);
                if (c.rest > 0) c.rest--;
                if (!foe || c.guard > 0) {
                    if (foe) face(c, f.at, 20);
                    return;
                }
                face(c, f.at, 16);
                if (c.think-- <= 0) {
                    c.think = 24 + w.random.nextInt(26);
                    c.turn = w.random.nextInt(3) - 1;
                }
                Fighter.Blow b = choose(c, far);
                if (c.rest <= 0 && b != null) {
                    start(c, b, false);
                    return;
                }
                // Тримається там, звідки дістане, і ходить колом
                double want = c.rest > 12 ? 5.2 : 2.2;
                Vec3d in = far < 0.05 ? axis : to.multiply(1 / far), side = new Vec3d(-in.z, 0, in.x).multiply(c.turn);
                double go = far > want + 0.5 ? 1 : far < want - 0.8 ? -0.7 : 0;
                Vec3d step = in.multiply(go).add(side.multiply(go == 0 ? 0.75 : 0.4));
                if (step.lengthSquared() > 0.01) c.at = c.at.add(step.normalize().multiply(me.pace * (c.rest > 12 ? 0.55 : 0.85)));
            }
        }
    }

    /** Звичайний удар, яким звідси дістати; коронного без наказу не бачити. */
    private Fighter.Blow choose(Corner c, double far) {
        Fighter.Blow[] all = c.now().blows;
        List<Fighter.Blow> can = new ArrayList<>();
        for (int i = 0; i < all.length - 1; i++) {
            Fighter.Blow b = all[i];
            double near = switch (b.how()) {
                case DASH, LEAP -> 2.4;
                case SHOT, LINE, PULL, TRAP -> 3;
                case BLINK, UNDER -> 3.4;
                default -> 0;
            };
            if (far <= b.reach() * 0.95 && far >= near) can.add(b);
        }
        return can.isEmpty() ? null : can.get(w.random.nextInt(can.size()));
    }

    private void start(Corner c, Fighter.Blow b, boolean boosted) {
        c.blow = b;
        c.boosted = boosted;
        c.crowned = b == c.now().crown();
        c.mode = WIND;
        c.high = 0;
        c.left = Math.max(6, Math.round(b.warn() * (boosted && !c.crowned ? 0.72f : 1)));
        if (c.repeat == 0) c.repeat = b.times();
        if (b.how() == Fighter.How.WAVE || b.how() == Fighter.How.TRAP) ripple(c.at, 3.4f, 0.3f, c.left, hue(c));
    }

    /** Бачить замах і відскакує: спритні частіше, важкі рідко. */
    private void slips(Corner f, Corner by) {
        if (f.mode != IDLE || f.guard > 0) return;
        int role = f.now().role;
        float chance = role == Fighter.SWIFT ? 0.44f : role == Fighter.SLY ? 0.33f : 0.17f;
        if (by.crowned) chance *= 0.5f;
        if (w.random.nextFloat() > chance) return;
        Vec3d in = by.at.subtract(f.at).multiply(1, 0, 1);
        in = in.lengthSquared() < 0.01 ? axis : in.normalize();
        int s = w.random.nextBoolean() ? 1 : -1;
        Fighter.How h = by.blow.how();
        boolean back = h == Fighter.How.HIT;
        f.slip = (back ? in.multiply(-0.85).add(-in.z * 0.5 * s, 0, in.x * 0.5 * s) : new Vec3d(-in.z * s, 0, in.x * s)).normalize().multiply(0.4);
        f.mode = SLIP;
        f.left = Math.min(11, by.left + (h == Fighter.How.HIT ? 2 : 7));
        sound(f.at, ModSounds.WHOOSH, 0.5f, 1.4f);
    }

    // ---- Удари ----

    private void strike(Corner c, Corner f) {
        Fighter.Blow b = c.blow;
        c.from = c.at;
        Vec3d look = Vec3d.fromPolar(0, c.yaw);
        boolean foe = f.fights();
        Vec3d aim = foe ? f.at : c.at.add(look.multiply(4));
        Vec3d way = aim.subtract(c.at).multiply(1, 0, 1);
        double far = Math.max(0.5, way.length());
        way = way.multiply(1 / far);
        sound(c.at, ModSounds.SWING, 0.9f, 0.9f);
        c.mode = ACT;
        switch (b.how()) {
            case HIT -> {
                c.left = 5;
                if (foe && far <= b.reach() + 0.7) lands(c, f, 1);
                if (c.crowned || c.boosted) ShadowLogic.fx(c.body, Net.Fx.on(Net.FX_SLASH, c.body, 0, c.side == 0 ? 0 : 1, 8));
            }
            case DASH -> {
                c.to = c.at.add(way.multiply(Math.min(b.reach() + 1.5, far + 2.2)));
                c.left = 10;
                c.landing = false;
                sound(c.at, ModSounds.WHOOSH, 0.9f, 0.9f);
            }
            case LEAP -> {
                c.to = c.at.add(way.multiply(Math.max(0, Math.min(b.reach() + 1, far - 0.9))));
                c.left = 11;
                sound(c.at, ModSounds.WHOOSH, 0.9f, 1.1f);
            }
            case LINE -> {
                c.left = 14;
                line(c, f, c.at, way, b.reach(), 1.35, 1, true);
            }
            case SHOT -> {
                c.left = 9;
                boolean arcs = c.now() == Fighter.HUSH;
                if (arcs) Hush.send(w, new Net.Ripple(c.at.x, c.at.y, c.at.z, 0.5f, b.reach(), c.yaw, 13, 15, hue(c)));
                else if (c.now() == Fighter.FIRST) ShadowLogic.fx(c.body, new Net.Fx(Net.FX_BEAM, (int) Math.min(b.reach(), far + 3), c.at.x, c.at.y + 1.4, c.at.z, yaw(way), 4, 12));
                else ShadowLogic.fx(c.body, new Net.Fx(Net.FX_WAVE, c.side == 0 ? 0 : -1, c.at.x, c.at.y + 0.9, c.at.z, yaw(way), 1.1f, 16));
                line(c, f, c.at, way, b.reach(), 1.1, 1.3, false);
            }
            case WAVE -> {
                c.left = 12;
                float r = b.reach();
                ripple(c.at, 0.4f, r, 14, 0xFFFFFF);
                if (c.crowned) ripple(c.at, 0.4f, r * 0.7f, 18, hue(c));
                sound(c.at, ModSounds.SLAM, 1, 0.8f);
                Vec3d at = c.at;
                MobEntity his = f.body;
                ShadowTasks.run(t -> {
                    if (stage != FIGHT || f.body != his || !f.fights()) return false;
                    float k = (t + 0.5f) / 14, q = 0.4f + (r - 0.4f) * (1 - (1 - k) * (1 - k));
                    if (Math.abs(f.at.subtract(at).horizontalLength() - q) < 0.9) {
                        lands(c, f, 1);
                        return false;
                    }
                    return t < 13;
                });
            }
            case TRAP -> {
                c.left = 18;
                Vec3d at = aim;
                MobEntity his = f.body;
                float wide = c.crowned ? 2.6f : 1.9f;
                ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_PUDDLE, at, wide, c.side == 0 ? 4 : 1, 30));
                ripple(at, wide, 0.3f, 14, hue(c));
                ShadowTasks.run(t -> {
                    if (stage != FIGHT) return false;
                    if (t < 14) return true;
                    if (c.body != null) ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_SPIKES, at, wide, c.side == 0 ? 4 : 1, 18));
                    sound(at, ModSounds.SPIKES, 1, 0.9f);
                    if (f.body == his && f.fights() && f.at.subtract(at).horizontalLength() < wide + 0.3) lands(c, f, 1);
                    return false;
                });
            }
            case BLINK -> {
                ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_PUDDLE, c.at, 1.3f, 0, 22));
                sound(c.at, ModSounds.STEP, 0.9f, 0.9f);
                c.at = aim.add(Vec3d.fromPolar(0, f.yaw).multiply(-1.7));
                face(c, aim, 360);
                ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_PUDDLE, c.at, 1.3f, 0, 22));
                c.left = 8;
            }
            case UNDER -> {
                ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_PUDDLE, c.at, 1.6f, 0, 24));
                ripple(aim, 2.2f, 0.3f, 15, hue(c));
                c.to = aim;
                c.left = 20;
            }
            case PULL -> {
                c.left = 12;
                if (foe && (f.mode != SLIP) && far <= b.reach()) {
                    ShadowLogic.fx(c.body, Net.Fx.on(Net.FX_TETHER, c.body, f.body.getId(), 0, 12));
                    f.from = f.at;
                    f.at = c.at.add(way.multiply(2.4));
                    lands(c, f, 1);
                    if (f.fights() && f.mode != STUN) stun(f, 14);
                }
            }
        }
    }

    /** Борозна чи постріл біжить у цей бік: хто стоїть на дорозі, того дістане. */
    private void line(Corner c, Corner f, Vec3d at, Vec3d way, double far, double wide, double pace, boolean spikes) {
        MobEntity his = f.body;
        ShadowTasks.run(t -> {
            if (stage != FIGHT || c.body == null) return false;
            double d = 1.2 + t * pace;
            Vec3d p = at.add(way.multiply(d));
            if (spikes && t % 2 == 0) {
                ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_SPIKES, Skills.ground(w, p.add(0, 1, 0)), 0.95f, c.side == 0 ? 4 : 1, 15));
                if (t % 4 == 0) sound(p, ModSounds.SPIKES, 0.6f, 1.1f);
            }
            if (f.body == his && f.fights()) {
                Vec3d off = f.at.subtract(at).multiply(1, 0, 1);
                double along = off.dotProduct(way), side = off.subtract(way.multiply(along)).length();
                if (Math.abs(along - d) < pace + 0.5 && side < wide) {
                    lands(c, f, 1);
                    return false;
                }
            }
            return d < far;
        });
    }

    /** Удар ще триває: летить, біжить, виринає. */
    private void goes(Corner c, Corner f) {
        Fighter me = c.now();
        Fighter.Blow b = c.blow;
        c.left--;
        boolean foe = f.fights();
        switch (b.how()) {
            case DASH -> {
                float t = 1 - c.left / 10f;
                Vec3d was = c.at;
                c.at = c.from.lerp(c.to, t);
                me.show(c.body, b, 0, f.body, false);
                if (!c.landing && foe && f.at.subtract(was.lerp(c.at, 0.5)).horizontalLength() < 1.5) {
                    c.landing = true;
                    lands(c, f, 1);
                }
            }
            case LEAP -> {
                float t = 1 - c.left / 11f;
                if (foe && f.mode != SLIP && t < 0.7f) { // у польоті ще трохи довертає за тим, хто просто йде колом
                    Vec3d off = f.at.subtract(c.to).multiply(1, 0, 1);
                    double d = off.length() - 0.9;
                    if (d > 0.05) c.to = c.to.add(off.normalize().multiply(Math.min(0.17, d)));
                }
                c.at = new Vec3d(MathHelper.lerp(t, c.from.x, c.to.x), c.at.y, MathHelper.lerp(t, c.from.z, c.to.z));
                c.high = 4 * t * (1 - t) * (c.crowned && me == Fighter.REBEL ? 5 : 1.5);
                me.show(c.body, b, 0, f.body, false);
                if (c.left == 0) {
                    c.high = 0;
                    ripple(c.at, 0.3f, c.crowned ? 4.5f : 2.2f, 10, 0xFFFFFF);
                    sound(c.at, ModSounds.SLAM, 0.8f, 1.1f);
                    if (foe && f.at.subtract(c.at).horizontalLength() < (c.crowned && me == Fighter.REBEL ? 4 : 2.1)) lands(c, f, 1);
                }
            }
            case BLINK -> {
                me.show(c.body, b, c.left > 3 ? c.left : c.left == 3 ? 0 : -1, f.body, false);
                if (foe) face(c, f.at, 40);
                if (c.left == 3 && foe && f.at.subtract(c.at).horizontalLength() < 3) lands(c, f, 1);
            }
            case UNDER -> {
                if (c.left > 5) {
                    me.show(c.body, b, 0, f.body, false);
                    if (c.left == 9) c.at = c.to;
                } else {
                    me.show(c.body, b, c.left == 5 ? 2 : -1, f.body, false);
                    if (c.left == 5) {
                        ShadowLogic.fx(c.body, Net.Fx.at(Net.FX_SPIKES, c.at, 1.3f, 0, 14));
                        sound(c.at, ModSounds.BURST, 0.9f, 0.8f);
                        if (foe && f.at.subtract(c.at).horizontalLength() < 1.9) lands(c, f, 1);
                    }
                }
            }
            default -> me.show(c.body, b, c.left >= 3 ? 0 : -1, f.body, false);
        }
        if (c.left > 0) return;
        c.high = 0;
        c.mode = IDLE;
        int role = me.role;
        c.rest = (role == Fighter.SWIFT ? 24 : role == Fighter.SLY ? 31 : 38) + w.random.nextInt(12);
        if (c.repeat > 0) c.repeat--;
        if (c.repeat > 0 && foe) { // коронний б'є кілька разів поспіль
            boolean boosted = c.boosted;
            int left = c.repeat;
            start(c, b, boosted);
            c.repeat = left;
            c.left = Math.max(5, b.warn() / 2);
        } else c.repeat = 0;
    }

    private void stun(Corner c, int ticks) {
        c.mode = STUN;
        c.left = ticks;
        c.high = 0;
        c.repeat = 0;
        c.guard = 0;
    }

    private void lands(Corner c, Corner f, float part) {
        if (!f.fights() || f.mode == ENTER) return;
        if (f.mode == SLIP && c.blow.how() != Fighter.How.TRAP) { // відскочив
            f.dodged++;
            ripple(f.at, 0.3f, 1.2f, 8, hue(f));
            return;
        }
        Fighter me = c.now(), him = f.now();
        float k = Fighter.against(me.role, him.role), harm = me.harm() * c.blow.power() * part * c.more[c.on] * k * (c.boosted ? 1.35f : 1) * (0.9f + 0.2f * w.random.nextFloat()) * (clock > LASTS - 20 * 30 ? 1.5f : 1);
        if (f.guard > 0) {
            if (f.guarded <= 11 && !c.crowned) { // затулився саме вчасно
                f.parried++;
                f.energy = Math.min(ENERGY, f.energy + 1);
                f.rage = Math.min(100, f.rage + 12);
                Vec3d mid = c.at.lerp(f.at, 0.5);
                ShadowLogic.fx(f.body, new Net.Fx(Net.FX_PARRY, 0, mid.x, mid.y + 1.2, mid.z, f.yaw, 0, 12));
                sound(mid, ModSounds.PARRY, 1.2f, 1);
                stun(c, 32);
                return;
            }
            harm *= 0.28f;
            sound(f.at, ModSounds.SHIELD, 0.9f, 1);
        }
        c.landed++;
        f.hp[f.on] -= harm;
        c.rage = Math.min(100, c.rage + (c.crowned ? 0 : 9));
        f.rage = Math.min(100, f.rage + 13);
        Vec3d away = f.at.subtract(c.at).multiply(1, 0, 1);
        if (away.lengthSquared() > 0.01) f.at = f.at.add(away.normalize().multiply((f.guard > 0 ? 0.2 : c.crowned ? 1.3 : 0.5) * (him.role == Fighter.MIGHT ? 0.5 : 1)));
        w.sendEntityDamage(f.body, w.getDamageSources().generic());
        Vec3d at = f.body.getPos().add(0, f.body.getHeight() * 0.55, 0);
        w.spawnParticles(ModParticles.DROP, at.x, at.y, at.z, c.crowned ? 26 : 11, 0.3, 0.35, 0.3, 0.14);
        ripple(f.at, 0.2f, c.crowned ? 3 : k > 1 ? 1.9f : 1.3f, 9, k > 1 ? 0xFFE08A : 0xFFFFFF);
        sound(f.at, c.crowned ? ModSounds.BURST : ModSounds.CUT, c.crowned ? 1.1f : 0.8f, k > 1 ? 1.2f : 0.95f);
        if (f.hp[f.on] > 0) {
            f.body.setHealth(Math.max(1, 100 * f.hp[f.on] / f.most[f.on]));
            if (c.crowned && f.mode != ACT) stun(f, 16);
            return;
        }
        f.hp[f.on] = 0; // упав: стікає в землю
        f.mode = GONE;
        f.left = 34;
        f.guard = f.repeat = 0;
        f.body.setHealth(0);
        ShadowLogic.fx(f.body, Net.Fx.at(Net.FX_PUDDLE, f.at, 2, 0, 50));
        ShadowLogic.puff(f.body, 20);
        sound(f.at, ModSounds.SPLAT, 1, 0.6f);
        c.rest = Math.max(c.rest, 20);
        for (ServerPlayerEntity p : owners()) ShadowLogic.say(p, "bout_fell", him.beast.type().getName());
    }

    // ---- Накази ----

    public static void order(ServerPlayerEntity p, int what) {
        Bout b = of(p);
        if (b != null && b.stage == FIGHT) b.does(b.mine(p), what, p);
    }

    private boolean does(Corner c, int what, ServerPlayerEntity p) {
        if (what < 0 || what > CROWN || !c.fights() || c.mode == ENTER) return false;
        Corner f = sides[c.side ^ 1];
        String no = c.energy < COST[what] ? "bout_tired" : what == CROWN && c.rage < 100 ? "bout_calm" : what == SWAP && c.alive() < 2 ? "bout_last" : c.mode == STUN && what != SWAP ? "bout_stunned" : what != SWAP && what != GUARD && (c.mode == WIND || c.mode == ACT) ? "bout_acts" : (what == STRIKE || what == CROWN) && !f.fights() ? "bout_acts" : null;
        if (no != null) {
            if (p != null) ShadowLogic.say(p, no);
            return false;
        }
        switch (what) {
            case STRIKE -> {
                double far = f.at.subtract(c.at).horizontalLength();
                Fighter.Blow best = choose(c, far);
                if (best == null) for (int i = 0; i < c.now().blows.length - 1; i++) if (best == null || c.now().blows[i].reach() > best.reach()) best = c.now().blows[i];
                c.repeat = 0;
                start(c, best, true);
            }
            case GUARD -> {
                if (c.mode == WIND || c.mode == ACT && c.high < 0.05) c.mode = IDLE;
                c.repeat = 0;
                c.guard = 32;
                c.guarded = 0;
                ShadowLogic.fx(c.body, Net.Fx.on(Net.FX_DOME, c.body, 0.9f + c.body.getWidth() * 0.5f, 1, 30));
                sound(c.at, ModSounds.SHIELD, 0.8f, 1.3f);
            }
            case SWAP -> {
                int to = c.on;
                do to = (to + 1) % c.hp.length; while (c.hp[to] <= 0);
                melt(c);
                enter(c, to);
            }
            default -> {
                c.rage = 0;
                c.repeat = 0;
                start(c, c.now().crown(), true);
                ShadowLogic.fx(c.body, Net.Fx.on(Net.FX_DOME, c.body, 1.4f + c.body.getWidth() * 0.5f, 1, 16));
                sound(c.at, ModSounds.CHARGE, 1.3f, 0.8f);
                for (ServerPlayerEntity q : owners()) q.sendMessage(Text.translatable("bout.shadowself.crown", c.now().beast.type().getName(), Text.translatable("bout.shadowself.crown." + c.now().id())).withColor(hue(c)), true);
            }
        }
        c.energy -= COST[what];
        c.asked++;
        return true;
    }

    /** Тінь наказує не гірше за людину, але теж помиляється. */
    private void coaches(Corner c, Corner f) {
        if (!c.fights() || c.tired-- > 0) return;
        c.tired = 5;
        Random r = w.random;
        if (f.mode == WIND && f.left < 9 && f.left > 2 && c.guard == 0 && c.mode == IDLE && c.energy >= COST[GUARD] && r.nextFloat() < (f.crowned ? 0.5f : 0.22f)) {
            does(c, GUARD, null);
            return;
        }
        if (c.rage >= 100 && c.mode == IDLE && f.fights() && r.nextFloat() < 0.16f) {
            does(c, CROWN, null);
            return;
        }
        boolean bad = f.fights() && Fighter.against(f.now().role, c.now().role) > 1, weak = c.hp[c.on] < c.most[c.on] * 0.25f;
        if ((bad || weak) && c.alive() > 1 && c.energy >= COST[SWAP] + 2 && c.mode == IDLE && r.nextFloat() < 0.05f) {
            does(c, SWAP, null);
            return;
        }
        if (c.energy >= 6 && c.mode == IDLE && f.fights() && r.nextFloat() < 0.12f) does(c, STRIKE, null);
    }

    // ---- Кінець ----

    private void ends(Corner won, String why) {
        if (stage == OVER) return;
        boolean fought = stage == FIGHT;
        winner = won;
        stage = OVER;
        clock = 0;
        for (ServerPlayerEntity p : owners()) {
            Corner c = mine(p);
            boolean friend = sides[c.side ^ 1].owner != null;
            if (why != null) ShadowLogic.say(p, why);
            if (!fought) continue;
            Lore.say(p, Lore.Line.BOUT);
            if (won == null) {
                ShadowLogic.say(p, "bout_even");
                continue;
            }
            boolean mine = won == c;
            if (why == null || why.equals("bout_time")) Path.done(p, Path.BOUT);
            p.playSoundToPlayer(mine ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : ModSounds.SPLAT, SoundCategory.PLAYERS, mine ? 0.7f : 1, mine ? 1.2f : 0.5f);
            p.sendMessage(Text.translatable(mine ? "msg.shadowself.bout_won" : "msg.shadowself.bout_lost", sides[c.side ^ 1].name).withColor(mine ? 0x9BE8B0 : 0xFFA9C0), false);
            ShadowLogic.task(p, friend ? "bout" : "bout_shadow", mine ? friend ? 0.14f : 0.07f : 0.04f);
            if (!mine) continue;
            p.setAttached(wins, p.getAttachedOrElse(wins, 0) + 1);
            if (friend && (why == null || why.equals("bout_time"))) { // хто просто вийшов, той нічого не дарує
                Path.done(p, Path.BOUT_WIN);
                p.getInventory().offerOrDrop(new ItemStack(ModItems.ESSENCE, 2));
            }
            for (int i = 0; i < 3; i++) ripple(center, 0.5f, (float) R + 1 - 2 * i, 22 + 5 * i, hue(c));
        }
        show(true);
    }

    private void show(boolean all) {
        List<Net.Bout.Side> two = new ArrayList<>();
        for (Corner c : sides) {
            List<Integer> team = new ArrayList<>(), hp = new ArrayList<>();
            for (int i = 0; i < c.team.size(); i++) {
                team.add(c.team.get(i).ordinal());
                hp.add(MathHelper.ceil(100 * Math.max(0, c.hp[i]) / c.most[i]));
            }
            two.add(new Net.Bout.Side(c.name, c.ready, Math.round(c.energy * 10), Math.round(c.rage), c.guard > 0, c.mode == STUN, c.on, c.body == null ? 0 : c.body.getId(), team, hp));
        }
        int left = stage == DRAFT ? CHOOSE - clock : stage == FIGHT ? LASTS - clock : Math.max(0, 70 - clock);
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.getPos().squaredDistanceTo(center) > 48 * 48 || !ServerPlayNetworking.canSend(p, Net.Bout.ID)) continue;
            int side = p.getUuid().equals(sides[0].owner) ? 0 : p.getUuid().equals(sides[1].owner) ? 1 : -1;
            ServerPlayNetworking.send(p, new Net.Bout(stage, left, center.x, center.y, center.z, yaw(axis), side, winner == null ? -1 : winner.side, stage == DRAFT && side >= 0 ? hides(two, side) : two));
        }
    }

    /** Поки обирають, чужу команду не видно: лише чи вже готовий. */
    private static List<Net.Bout.Side> hides(List<Net.Bout.Side> two, int side) {
        List<Net.Bout.Side> all = new ArrayList<>(two);
        Net.Bout.Side o = two.get(side ^ 1);
        all.set(side ^ 1, new Net.Bout.Side(o.name(), o.ready(), o.energy(), o.rage(), false, false, 0, 0, Collections.emptyList(), Collections.emptyList()));
        return all;
    }

    /** Що прийшло з екрана: 0 - кличу друга, 1 - кличу тінь, 2 - моя команда, 3 - наказ, 4 - здаюся. */
    static void hears(ServerPlayerEntity p, int what, List<Integer> list) {
        switch (what) {
            case 0 -> ask(p, true);
            case 1 -> ask(p, false);
            case 2 -> pick(p, list);
            case 3 -> {
                if (!list.isEmpty()) order(p, list.get(0));
            }
            default -> leave(p);
        }
    }
}
