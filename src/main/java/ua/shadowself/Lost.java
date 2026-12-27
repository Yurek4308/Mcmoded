package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Загублені на диких островах. Кожна тінь лишилась тут через щось недороблене: не дослухала пісню, не догралась, не погладила собаку.
 * Допоможеш - подякує й піде далі. На день їх трапляється не більше трьох.
 */
public final class Lost {
    /** Чого просить. */
    public enum Wish {BLOOM, LIGHT, SONG, DOG, SIT, SEEK, MIRROR}

    private static final int A_DAY = 3;

    private static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("day", -1L).forGetter(d -> d.day),
                Codec.INT.optionalFieldOf("done", 0).forGetter(d -> d.done),
                Codec.INT.optionalFieldOf("all", 0).forGetter(d -> d.all)
        ).apply(i, Data::new));
        long day = -1;
        int done, all;

        Data() {
        }

        private Data(long day, int done, int all) {
            this.day = day;
            this.done = done;
            this.all = all;
        }
    }

    /** Одна загублена на одному острові. */
    private static final class Soul {
        final AbyssLand.Isle isle;
        final Wish wish;
        final Vec3d spot;
        AbyssEcho body;
        ServerPlayerEntity friend;
        int time, step, wait, held;
        boolean asked, done;
        final Set<Integer> notes = new HashSet<>();
        final List<Integer> moves = new ArrayList<>();
        boolean wasSneaking, wasUp, swung;
        int shown = -1;

        Soul(AbyssLand.Isle isle, Wish wish, Vec3d spot) {
            this.isle = isle;
            this.wish = wish;
            this.spot = spot;
        }
    }

    private static final Map<Long, Soul> ON = new HashMap<>();
    private static final Map<Long, Long> REST = new HashMap<>();
    private static AttachmentType<Data> type;

    private Lost() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("lost"), b -> b.initializer(Data::new).persistent(Data.CODEC).copyOnDeath());
    }

    static void clear() {
        ON.clear();
        REST.clear();
    }

    private static Data get(ServerPlayerEntity p) {
        Data d = p.getAttachedOrCreate(type);
        long day = Rifts.day(p.getServer().getOverworld());
        if (d.day != day) {
            d.day = day;
            d.done = 0;
        }
        return d;
    }

    // ---- Де чекають ----

    static void tick(ServerWorld w) {
        if (w.getTime() % 40 == 0) for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.isSpectator() || Memories.of(p) != null || Depths.inside(p) || Lair.zone(p.getX(), p.getZ()) || get(p).done >= A_DAY) continue;
            for (AbyssLand.Isle s : AbyssLand.near(p.getBlockX(), p.getBlockZ(), 34)) appear(w, p, s);
        }
        for (var i = ON.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            Soul s = e.getValue();
            boolean gone = s.body == null || s.body.isRemoved() && s.wish != Wish.SEEK || s.done && s.body.isRemoved();
            if (!gone && !s.done && w.getPlayers(p -> p.squaredDistanceTo(s.spot) < 90 * 90).isEmpty()) {
                s.body.discard();
                gone = true;
            }
            if (gone) {
                REST.put(e.getKey(), w.getTime() + (s.done ? 24000 : 400));
                i.remove();
            } else if (!s.done) live(w, s);
        }
    }

    private static long key(AbyssLand.Isle s) {
        return (long) s.x() << 32 | s.z() & 0xFFFFFFFFL;
    }

    private static void appear(ServerWorld w, ServerPlayerEntity p, AbyssLand.Isle s) {
        long key = key(s);
        if (!s.wild() || s.r() < 7.5f || Fauna.dens(s) || Fauna.coils(s) || ON.containsKey(key) || w.getTime() < REST.getOrDefault(key, 0L)) return;
        int today = (int) Rifts.day(p.getServer().getOverworld());
        if (AbyssLand.rnd(s.seed(), 207, today) > 0.34f || !w.shouldTickEntity(new BlockPos(s.x(), s.top(), s.z()))) return;
        Random r = Random.create(s.seed() * 31L + today);
        Vec3d at = spot(w, s, r, s.r() * 0.6f);
        if (at == null) return;
        List<Wish> all = new ArrayList<>(List.of(Wish.BLOOM, Wish.LIGHT, Wish.SIT, Wish.SEEK, Wish.MIRROR));
        if (lamps(w, at) >= 3) all.addAll(List.of(Wish.SONG, Wish.SONG));
        if (Kennel.get(p).have) all.add(Wish.DOG);
        put(w, s, all.get(r.nextInt(all.size())), at, r);
    }

    private static int lamps(ServerWorld w, Vec3d at) {
        Set<Integer> notes = new HashSet<>();
        for (BlockPos b : BlockPos.iterateOutwards(BlockPos.ofFloored(at), 14, 9, 14)) if (w.getBlockState(b).isOf(AbyssBlocks.LAMP)) notes.add(Chimes.step(w, b));
        return notes.size();
    }

    private static Vec3d spot(ServerWorld w, AbyssLand.Isle s, Random r, float wide) {
        for (int i = 0; i < 16; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * wide, x = Math.floor(s.x() + Math.cos(a) * d) + 0.5, z = Math.floor(s.z() + Math.sin(a) * d) + 0.5, y = Fauna.floor(w, x, s.top() + 1, z, 6);
            if (!Double.isNaN(y) && w.isSpaceEmpty(ModEntities.ECHO.getDimensions().getBoxAt(x, y, z))) return new Vec3d(x, y, z);
        }
        return null;
    }

    private static AbyssEcho.Who face(Wish wish, Random r) {
        if (wish == Wish.SEEK) return r.nextBoolean() ? AbyssEcho.Who.GUEST_D : AbyssEcho.Who.GUEST_G;
        AbyssEcho.Who[] all = {AbyssEcho.Who.GUEST_A, AbyssEcho.Who.GUEST_B, AbyssEcho.Who.GUEST_C, AbyssEcho.Who.GUEST_E, AbyssEcho.Who.GUEST_F, AbyssEcho.Who.GUEST_H};
        return all[r.nextInt(all.length)];
    }

    /** Поставити загублену тут: також для плівок і перевірки. */
    public static AbyssEcho put(ServerWorld w, AbyssLand.Isle s, Wish wish, Vec3d at, Random r) {
        Soul o = new Soul(s, wish, at);
        o.body = AbyssEcho.come(w, face(wish, r), wish == Wish.SIT ? AbyssEcho.Pose.SIT : AbyssEcho.Pose.STAND, at, r.nextFloat() * 360);
        o.body.asks(true);
        Soul was = ON.put(key(s), o);
        if (was != null && was.body != null) was.body.discard();
        return o.body;
    }

    /** Для перевірки: сьогодні ще нікому не допомагав. */
    public static void fresh(ServerPlayerEntity p) {
        get(p).done = 0;
    }

    /** Скільком цей гравець уже допоміг. */
    public static int helped(ServerPlayerEntity p) {
        return get(p).all;
    }

    /** Для перевірки: чого просить найближча й на якому кроці. */
    public static String state(Vec3d near) {
        return ON.values().stream().filter(s -> s.spot.squaredDistanceTo(near) < 60 * 60).findFirst().map(s -> s.wish + " step " + s.step + " held " + s.held + " moves " + s.moves + " done " + s.done).orElse("none");
    }

    public static AbyssEcho body(Vec3d near) {
        return ON.values().stream().filter(s -> s.spot.squaredDistanceTo(near) < 60 * 60).findFirst().map(s -> s.body).orElse(null);
    }

    public static List<Integer> moves(Vec3d near) {
        return ON.values().stream().filter(s -> s.spot.squaredDistanceTo(near) < 60 * 60).findFirst().map(s -> List.copyOf(s.moves)).orElse(List.of());
    }

    // ---- Розмова ----

    static void touch(ServerPlayerEntity p, AbyssEcho e) {
        Soul s = ON.values().stream().filter(o -> o.body == e).findFirst().orElse(null);
        if (s == null || s.done || e.going()) return;
        e.look(p);
        if (!s.asked) {
            s.friend = p;
            ask(p, s);
            if (s.wish == Wish.BLOOM || s.wish == Wish.LIGHT) return;
        }
        if (s.friend != p) return;
        ItemStack h = p.getMainHandStack();
        switch (s.wish) {
            case BLOOM -> {
                if (h.isOf(AbyssBlocks.BLOOM.asItem())) take(p, s, h);
                else ShadowLogic.say(p, "wish.bloom");
            }
            case LIGHT -> {
                if (shines(h)) take(p, s, h);
                else ShadowLogic.say(p, "wish.light");
            }
            case SEEK -> {
                if (s.step == 0) hide(p, s);
                else found(p, s);
            }
            case MIRROR -> {
                if (s.step == 0) begin(s);
            }
            default -> ShadowLogic.say(p, "wish." + s.wish.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static boolean shines(ItemStack s) {
        return s.getItem() instanceof BlockItem b && b.getBlock().getDefaultState().getLuminance() >= 10 || s.isOf(Items.LANTERN) || s.isOf(Items.GLOWSTONE_DUST);
    }

    private static void ask(ServerPlayerEntity p, Soul s) {
        s.asked = true;
        s.time = 0;
        Lore.say(p, Lore.Line.valueOf("ASK_" + s.wish.name()));
        ShadowLogic.say(p, "wish." + s.wish.name().toLowerCase(java.util.Locale.ROOT));
        ShadowLogic.sound(s.body, ModSounds.WHISPER, 1.2f);
    }

    private static void take(ServerPlayerEntity p, Soul s, ItemStack h) {
        Item i = h.getItem();
        h.decrementUnlessCreative(1, p);
        s.body.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(i));
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        thanks(p, s);
    }

    // ---- Щотіка ----

    private static void live(ServerWorld w, Soul s) {
        s.time++;
        AbyssEcho e = s.body;
        ServerPlayerEntity p = s.friend;
        if (p == null) {
            if (w.getClosestPlayer(e, 9) instanceof ServerPlayerEntity near && !near.isSpectator()) {
                e.look(near);
                if (!s.asked && near.squaredDistanceTo(e) < 5.5 * 5.5) {
                    s.friend = near;
                    ask(near, s);
                }
                if (s.wish != Wish.SIT) e.pose(s.time / 30 % 4 == 0 ? AbyssEcho.Pose.WAVE : AbyssEcho.Pose.STAND);
            }
            return;
        }
        if (p.isRemoved() || p.getWorld() != w || p.squaredDistanceTo(s.spot) > 70 * 70) {
            e.discard();
            return;
        }
        double far = p.distanceTo(e);
        switch (s.wish) {
            case BLOOM, LIGHT -> {
                e.look(p);
                e.pose(s.time < 60 ? AbyssEcho.Pose.CHAT : AbyssEcho.Pose.STAND);
            }
            case SONG -> {
                e.look(p);
                e.pose(s.notes.isEmpty() ? AbyssEcho.Pose.STAND : AbyssEcho.Pose.SKY);
            }
            case DOG -> dog(p, s);
            case SIT -> {
                e.pose(AbyssEcho.Pose.SIT);
                boolean calm = far < 3.6 && (p.isSneaking() || p.hasVehicle() || ShadowData.get(p).has(ShadowData.MEDITATE));
                s.held = calm ? s.held + 1 : Math.max(0, s.held - 2);
                if (calm && s.held % 20 == 0) w.spawnParticles(ModParticles.RISE, e.getX(), e.getY() + 1.1, e.getZ(), 3, 0.2, 0.2, 0.2, 0.01);
                if (s.held == 90) Lore.say(p, Lore.Line.SIT_TALK);
                if (s.held >= 20 * 11) thanks(p, s);
            }
            case SEEK -> seek(w, p, s, far);
            case MIRROR -> mirror(w, p, s, far);
        }
    }

    private static void dog(ServerPlayerEntity p, Soul s) {
        AbyssEcho e = s.body;
        ShadeHound h = Kennel.get(p).body;
        if (s.step == 0) {
            e.look(p);
            if (h != null && !h.isRemoved() && h.squaredDistanceTo(e) < 6 * 6) {
                s.step = 1;
                s.held = 0;
            }
            return;
        }
        if (h == null || h.isRemoved()) {
            s.step = 0;
            return;
        }
        s.held++;
        e.look(h);
        if (h.squaredDistanceTo(e) > 1.7 * 1.7 && s.held < 80) {
            h.visit(e);
            return;
        }
        e.pose(AbyssEcho.Pose.KNEEL);
        if (s.step == 1) {
            s.step = 2;
            s.held = 100;
            h.stroke(p);
        } else if (s.held == 136) h.stroke(p);
        else if (s.held > 176) thanks(p, s);
    }

    /** Ліхтар поруч озвався. */
    static void heard(ServerPlayerEntity p, BlockPos at, int step) {
        for (Soul s : ON.values()) {
            if (s.wish != Wish.SONG || s.done || s.friend != p || !at.isWithinDistance(s.spot, 26)) continue;
            s.notes.add(step);
            if (s.notes.size() >= 3) thanks(p, s);
            else ShadowLogic.say(p, "wish.song_more", 3 - s.notes.size());
        }
    }

    // ---- Хованки ----

    private static void hide(ServerPlayerEntity p, Soul s) {
        s.step++;
        s.wait = 60;
        s.body.asks(false);
        s.body.fade();
        ShadowLogic.sound(s.body, ModSounds.FLOW_IN, 1.6f);
        ShadowLogic.say(p, "wish.count");
    }

    private static void seek(ServerWorld w, ServerPlayerEntity p, Soul s, double far) {
        if (s.step == 0) {
            s.body.look(p);
            s.body.pose(s.time / 14 % 2 == 0 ? AbyssEcho.Pose.HOP : AbyssEcho.Pose.STAND);
            if (s.time > 70) hide(p, s);
            return;
        }
        if (s.wait > 0) {
            if (--s.wait > 0) return;
            Vec3d best = null;
            for (int i = 0; i < 14; i++) { // ховається там, де її не видно
                Vec3d at = spot(w, s.isle, w.random, s.isle.r() * 0.82f);
                if (at == null || at.squaredDistanceTo(p.getPos()) < 36) continue;
                boolean seen = w.raycast(new net.minecraft.world.RaycastContext(p.getEyePos(), at.add(0, 0.9, 0), net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, p)).getType() == net.minecraft.util.hit.HitResult.Type.MISS;
                if (best == null || !seen) best = at;
                if (!seen) break;
            }
            AbyssEcho.Who who = s.body.who();
            s.body.discard();
            s.body = AbyssEcho.come(w, who, AbyssEcho.Pose.KNEEL, best == null ? s.spot : best, w.random.nextFloat() * 360);
            s.body.asks(true);
            s.time = 0;
            ShadowLogic.say(p, "wish.seek");
            return;
        }
        if (far < 2.4) {
            found(p, s);
            return;
        }
        // Не втримується й пирскає: що довше шукаєш, то частіше
        if (s.time % Math.max(50, 130 - s.time / 12) == 40) {
            w.playSound(null, s.body.getX(), s.body.getY() + 0.8, s.body.getZ(), ModSounds.GIGGLE, SoundCategory.NEUTRAL, 1.7f, 1.05f + 0.15f * w.random.nextFloat());
            w.spawnParticles(ModParticles.SPARK, s.body.getX(), s.body.getY() + 1.6, s.body.getZ(), 6, 0.2, 0.3, 0.2, 0.03);
        }
    }

    private static void found(ServerPlayerEntity p, Soul s) {
        if (s.wait > 0) return;
        s.body.look(p);
        ShadowLogic.sound(s.body, ModSounds.GIGGLE, 1.2f);
        if (s.step >= 3) {
            thanks(p, s);
            return;
        }
        Lore.say(p, Lore.Line.SEEK_FOUND);
        s.body.pose(AbyssEcho.Pose.CHEER);
        AbyssEcho was = s.body;
        s.wait = 1000;
        ShadowTasks.run(t -> {
            if (t < 34) return true;
            if (!was.isRemoved() && !p.isRemoved()) hide(p, s);
            return false;
        });
    }

    // ---- Повтори за мною ----

    private static void begin(Soul s) {
        s.step = 1;
        s.time = 0;
        s.moves.clear();
        for (int i = 0; i < 4; i++) {
            int m;
            do m = s.body.getRandom().nextInt(3); while (i > 1 && m == s.moves.get(i - 1) && m == s.moves.get(i - 2));
            s.moves.add(m);
        }
        s.held = 0;
        s.shown = -1;
    }

    /** Показує чотири рухи: присів, підскочив, махнув. Далі твоя черга. */
    private static void mirror(ServerWorld w, ServerPlayerEntity p, Soul s, double far) {
        AbyssEcho e = s.body;
        e.look(p);
        if (s.step == 0) {
            e.pose(AbyssEcho.Pose.CHAT);
            if (s.time > 80 && far < 7) begin(s);
            return;
        }
        if (s.step == 1) {
            int i = s.time / 26, in = s.time % 26;
            if (i >= s.moves.size()) {
                e.pose(AbyssEcho.Pose.STAND);
                s.step = 2;
                s.held = 0;
                s.time = 0;
                ShadowLogic.say(p, "wish.your_turn");
                s.wasSneaking = p.isSneaking();
                s.wasUp = !p.isOnGround();
                s.swung = p.handSwinging;
                return;
            }
            e.pose(in > 18 ? AbyssEcho.Pose.STAND : switch (s.moves.get(i)) {
                case 0 -> AbyssEcho.Pose.KNEEL;
                case 1 -> AbyssEcho.Pose.HOP;
                default -> AbyssEcho.Pose.WAVE;
            });
            if (s.shown != i) {
                s.shown = i;
                note(w, e, s.moves.get(i), 1);
                ShadowLogic.say(p, "wish.move." + s.moves.get(i));
            }
            return;
        }
        // Черга гравця: ловить мить, коли рух почався
        boolean sneak = p.isSneaking(), up = !p.isOnGround() && p.getVelocity().y > 0 || p.getY() - p.prevY > 0.2, swing = p.handSwinging;
        int did = sneak && !s.wasSneaking ? 0 : up && !s.wasUp ? 1 : swing && !s.swung ? 2 : -1;
        s.wasSneaking = sneak;
        s.wasUp = up;
        s.swung = swing;
        if (s.time > 20 * 14) {
            again(p, s);
            return;
        }
        if (did < 0 || s.time < 4) return;
        if (did != s.moves.get(s.held)) {
            again(p, s);
            return;
        }
        s.held++;
        s.time = 4;
        note(w, p, did, 0.5f);
        if (s.held < s.moves.size()) return;
        e.pose(AbyssEcho.Pose.CLAP);
        thanks(p, s);
    }

    private static void again(ServerPlayerEntity p, Soul s) {
        ShadowLogic.sound(s.body, ModSounds.GIGGLE, 0.85f);
        ShadowLogic.say(p, "wish.again");
        s.step = 1;
        s.time = -24;
        s.shown = -1;
        s.body.pose(AbyssEcho.Pose.LAUGH);
    }

    private static void note(ServerWorld w, net.minecraft.entity.Entity at, int move, float shift) {
        w.playSound(null, at.getX(), at.getY() + 1, at.getZ(), ModSounds.CHIME, SoundCategory.NEUTRAL, 1.2f, new float[]{0.75f, 1.12f, 1.5f}[move]);
        w.spawnParticles(ModParticles.SPARK, at.getX(), at.getY() + 1.9, at.getZ(), 5, 0.2, 0.1, 0.2, 0.03);
    }

    // ---- Дякує ----

    private static void thanks(ServerPlayerEntity p, Soul s) {
        if (s.done) return;
        s.done = true;
        Data d = get(p);
        d.done++;
        d.all++;
        AbyssEcho e = s.body;
        e.asks(false);
        e.look(p);
        Lore.say(p, Lore.Line.LOST_THANKS);
        ShadowData data = ShadowData.get(p);
        ShadowLogic.addXp(p, data, 60 + data.level * 3);
        Path.done(p, Path.LOST);
        ShadowTasks.run(t -> {
            if (e.isRemoved()) return false;
            if (t < 8) return true;
            if (t == 8) {
                if (e.stance() != AbyssEcho.Pose.CLAP) e.pose(AbyssEcho.Pose.WAVE);
                gifts(p, d, e);
                ShadowLogic.sound(e, ModSounds.SOUL, 1.3f);
            }
            if (t < 64) return true;
            ShadowLogic.fx(e, Net.Fx.at(Net.FX_RING, e.getPos(), 1.6f, 1, 20));
            e.fade();
            return false;
        });
    }

    private static void gifts(ServerPlayerEntity p, Data d, AbyssEcho e) {
        Random r = p.getRandom();
        give(p, e, new ItemStack(ModItems.ESSENCE, 1 + r.nextInt(2)));
        if (d.all % 3 == 0) {
            if (!Lore.found(p)) give(p, e, new ItemStack(ModItems.CORE));
        } else give(p, e, new ItemStack(r.nextBoolean() ? Curios.SCRAP : Curios.TOKEN, 1 + r.nextInt(2)));
    }

    private static void give(ServerPlayerEntity p, AbyssEcho e, ItemStack s) {
        Vec3d to = p.getPos().subtract(e.getPos()).multiply(1, 0, 1);
        net.minecraft.entity.ItemEntity i = new net.minecraft.entity.ItemEntity(e.getWorld(), e.getX(), e.getY() + 1, e.getZ(), s);
        i.setVelocity(to.normalize().multiply(MathHelper.clamp(to.length() * 0.07, 0.05, 0.3)).add((p.getRandom().nextFloat() - 0.5) * 0.06, 0.2, (p.getRandom().nextFloat() - 0.5) * 0.06));
        i.setPickupDelay(10);
        e.getWorld().spawnEntity(i);
    }
}
