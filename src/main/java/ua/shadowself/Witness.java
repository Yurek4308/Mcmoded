package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Німий свідок. Тінь бачить усе, що діється довкола, навіть коли господаря немає: хто ліз у скриню, звідки прийшов крипер, хто загриз вівцю.
 * Присядь на тому місці, і вона покаже це силуетами. Що сталося важливого, те пишеться разом зі світом, а просто перехожих памʼять тримає недовго.
 */
public final class Witness {
    public static final int LEVEL = 3;

    /** Що саме сталося. */
    public enum Deed {BLAST, KILL, CHEST, BREAK, TAKE, WALK}

    /** Хто це був: рід, імʼя (якщо гравець чи названий), дитинча, розмір. */
    private record Who(String type, String name, UUID id, boolean baby) {
        static Who of(LivingEntity e) {
            return new Who(Registries.ENTITY_TYPE.getId(e.getType()).toString(), e instanceof ServerPlayerEntity || e.hasCustomName() ? e.getName().getString() : "", e instanceof ServerPlayerEntity ? e.getUuid() : null, e.isBaby());
        }
    }

    /** Записана подія: хто, коли, де, яким шляхом прийшов і куди подався. Крок шляху - пів секунди: x, y, z, поворот. */
    public static final class Scene {
        final int id;
        final long at;
        final Deed deed;
        final Who who, whom;
        final BlockPos place;
        final List<float[]> path;
        /** На якому кроці шляху це сталося. */
        int beat;
        int tail = 9;
        final Set<UUID> seen = new HashSet<>();

        Scene(int id, long at, Deed deed, Who who, Who whom, BlockPos place, List<float[]> path) {
            this.id = id;
            this.at = at;
            this.deed = deed;
            this.who = who;
            this.whom = whom;
            this.place = place;
            this.path = path;
            beat = Math.max(0, path.size() - 1);
        }
    }

    private static final class Track {
        final Who who;
        final ArrayDeque<float[]> steps = new ArrayDeque<>();
        long last;
        BlockState carried;
        final List<Scene> open = new ArrayList<>();

        Track(Who who) {
            this.who = who;
        }
    }

    private static final class Log extends PersistentState {
        final List<Scene> scenes = new ArrayList<>();
        int next = 1;

        static Log read(NbtCompound n, RegistryWrapper.WrapperLookup l) {
            Log g = new Log();
            g.next = Math.max(1, n.getInt("next"));
            for (NbtElement x : n.getList("scenes", NbtElement.COMPOUND_TYPE)) {
                NbtCompound c = (NbtCompound) x;
                int[] p = c.getIntArray("path");
                List<float[]> path = new ArrayList<>();
                for (int i = 0; i + 3 < p.length; i += 4) path.add(new float[]{p[i] / 32f, p[i + 1] / 32f, p[i + 2] / 32f, p[i + 3]});
                int d = c.getInt("deed");
                if (path.isEmpty() || d < 0 || d >= Deed.values().length) continue;
                Scene s = new Scene(c.getInt("id"), c.getLong("at"), Deed.values()[d], who(c.getCompound("who")), c.contains("whom") ? who(c.getCompound("whom")) : null, BlockPos.fromLong(c.getLong("place")), path);
                s.beat = c.getInt("beat");
                s.tail = 0;
                for (NbtElement u : c.getList("seen", NbtElement.INT_ARRAY_TYPE)) s.seen.add(net.minecraft.nbt.NbtHelper.toUuid(u));
                g.scenes.add(s);
            }
            return g;
        }

        private static Who who(NbtCompound c) {
            return new Who(c.getString("type"), c.getString("name"), c.containsUuid("id") ? c.getUuid("id") : null, c.getBoolean("baby"));
        }

        private static NbtCompound who(Who w) {
            NbtCompound c = new NbtCompound();
            c.putString("type", w.type);
            c.putString("name", w.name);
            if (w.id != null) c.putUuid("id", w.id);
            c.putBoolean("baby", w.baby);
            return c;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup l) {
            NbtList all = new NbtList();
            for (Scene s : scenes) {
                NbtCompound c = new NbtCompound();
                c.putInt("id", s.id);
                c.putLong("at", s.at);
                c.putInt("deed", s.deed.ordinal());
                c.put("who", who(s.who));
                if (s.whom != null) c.put("whom", who(s.whom));
                c.putLong("place", s.place.asLong());
                c.putInt("beat", s.beat);
                int[] p = new int[s.path.size() * 4];
                for (int i = 0; i < s.path.size(); i++) for (int k = 0; k < 4; k++) p[i * 4 + k] = Math.round(s.path.get(i)[k] * (k < 3 ? 32 : 1));
                c.putIntArray("path", p);
                NbtList seen = new NbtList();
                for (UUID u : s.seen) seen.add(net.minecraft.nbt.NbtHelper.fromUuid(u));
                c.put("seen", seen);
                all.add(c);
            }
            n.put("scenes", all);
            n.putInt("next", next);
            return n;
        }
    }

    private static final int KEEP = 160, NEAR = 14, STEPS = 40;
    private static final long FORGET = 24000L * 6;
    private static final Map<World, Map<Integer, Track>> TRACKS = new HashMap<>();
    /** Хто щойно пішов: перехожі лишаються в памʼяті на кілька хвилин. */
    private static final Map<World, ArrayDeque<Track>> GONE = new HashMap<>();
    private static final Map<UUID, Integer> CROUCHED = new HashMap<>(), REST = new HashMap<>();
    /** Для перевірки: старі сценарії нічого не мають бачити. */
    public static boolean off;

    private Witness() {
    }

    static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (!(e.getWorld() instanceof ServerWorld w) || off) return;
            Entity by = source.getAttacker();
            if (!(by instanceof LivingEntity k) || k instanceof ShadowEntity) return;
            boolean minds = e instanceof ServerPlayerEntity || e instanceof MerchantEntity || e instanceof TameableEntity t && t.isTamed() || e instanceof GolemEntity || e.hasCustomName() || !(e instanceof Monster);
            if (minds) note(w, k, Deed.KILL, Who.of(e), e.getBlockPos());
        });
        UseBlockCallback.EVENT.register((p, world, hand, hit) -> {
            if (!off && world instanceof ServerWorld w && p instanceof ServerPlayerEntity s && world.getBlockEntity(hit.getBlockPos()) instanceof LootableContainerBlockEntity && !p.isSneaking()) note(w, s, Deed.CHEST, null, hit.getBlockPos());
            return ActionResult.PASS;
        });
        PlayerBlockBreakEvents.AFTER.register((world, p, pos, state, be) -> {
            if (!off && be != null && world instanceof ServerWorld w && p instanceof ServerPlayerEntity s) note(w, s, Deed.BREAK, null, pos);
        });
    }

    static void clear() {
        TRACKS.clear();
        GONE.clear();
        CROUCHED.clear();
        REST.clear();
    }

    private static Log log(ServerWorld w) {
        return w.getPersistentStateManager().getOrCreate(new PersistentState.Type<>(Log::new, Log::read, null), "shadowself_witness");
    }

    // ---- Запис ----

    /** Крипер рвонув: про це каже він сам. */
    public static void blast(LivingEntity e) {
        if (!off && e.getWorld() instanceof ServerWorld w) note(w, e, Deed.BLAST, null, e.getBlockPos());
    }

    private static float[] step(LivingEntity e) {
        return new float[]{(float) e.getX(), (float) e.getY(), (float) e.getZ(), e.getBodyYaw()};
    }

    private static void note(ServerWorld w, LivingEntity by, Deed deed, Who whom, BlockPos at) {
        Track t = TRACKS.computeIfAbsent(w, k -> new HashMap<>()).computeIfAbsent(by.getId(), k -> new Track(Who.of(by)));
        Log g = log(w);
        long now = w.getTime();
        // Те саме двічі поспіль - це одна подія
        for (Scene s : g.scenes) if (s.deed == deed && now - s.at < 600 && s.place.getSquaredDistance(at) < 9 && s.who.equals(t.who)) return;
        List<float[]> path = new ArrayList<>(t.steps);
        while (path.size() > STEPS) path.remove(0);
        path.add(step(by));
        Scene s = new Scene(g.next++, now, deed, t.who, whom, at.toImmutable(), path);
        // Хто сам це бачив, тому показувати нічого
        for (ServerPlayerEntity p : w.getPlayers()) if (p == by || p.squaredDistanceTo(by) < 34 * 34 && (p.canSee(by) || p.squaredDistanceTo(by) < 25)) s.seen.add(p.getUuid());
        if (deed != Deed.BLAST) t.open.add(s);
        g.scenes.add(s);
        g.scenes.removeIf(o -> now - o.at > FORGET);
        while (g.scenes.size() > KEEP) g.scenes.remove(0);
        g.markDirty();
    }

    /** Раз на пів секунди: де хто стоїть. */
    static void watch(ServerWorld w) {
        if (off || w.getTime() % 10 != 0 || w.getPlayers().isEmpty()) return;
        Map<Integer, Track> all = TRACKS.computeIfAbsent(w, k -> new HashMap<>());
        long now = w.getTime();
        for (ServerPlayerEntity p : w.getPlayers()) {
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(56, 24, 56), x -> x.isAlive() && (x instanceof MobEntity || x instanceof ServerPlayerEntity) && !(x instanceof ShadowEntity) && !x.isSpectator())) {
                Track t = all.get(e.getId());
                if (t == null) all.put(e.getId(), t = new Track(Who.of(e)));
                if (t.last == now) continue;
                t.last = now;
                float[] s = step(e), was = t.steps.peekLast();
                boolean still = was != null && Math.abs(was[0] - s[0]) + Math.abs(was[1] - s[1]) + Math.abs(was[2] - s[2]) < 0.05f;
                for (Iterator<Scene> i = t.open.iterator(); i.hasNext(); ) {
                    Scene c = i.next();
                    c.path.add(s);
                    if (--c.tail <= 0) i.remove();
                }
                if (!still) {
                    t.steps.addLast(s);
                    if (t.steps.size() > 240) t.steps.pollFirst();
                }
                if (e instanceof EndermanEntity m) {
                    BlockState c = m.getCarriedBlock();
                    if (c != null && t.carried == null && t.steps.size() > 2) note(w, e, Deed.TAKE, null, e.getBlockPos());
                    t.carried = c;
                }
            }
        }
        ArrayDeque<Track> gone = GONE.computeIfAbsent(w, k -> new ArrayDeque<>());
        all.values().removeIf(t -> {
            if (now - t.last < 60) return false;
            if (t.steps.size() > 6) gone.addLast(t);
            return true;
        });
        while (gone.size() > 80 || !gone.isEmpty() && now - gone.peekFirst().last > 20 * 60 * 8) gone.pollFirst();
    }

    // ---- Показ ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (off || d.level < LEVEL || p.isSpectator() || d.has(ShadowData.INSIDE) || d.has(ShadowData.SPIRIT)) return;
        ServerWorld w = p.getServerWorld();
        int rest = REST.merge(p.getUuid(), -1, Integer::sum);
        if (rest < 0) REST.put(p.getUuid(), 0);
        if (rest > 0) return;
        if (p.age % 20 == 0) { // тягне за рукав: тут щось було без тебе
            Scene s = fresh(w, p, NEAR + 4);
            if (s != null) {
                float[] at = s.path.get(Math.min(s.beat, s.path.size() - 1));
                w.spawnParticles(p, ModParticles.WISP, false, at[0], at[1] + 0.2, at[2], 5, 0.5, 0.1, 0.5, 0.005);
                Lore.say(p, Lore.Line.WITNESS);
            }
        }
        boolean calm = p.isSneaking() && p.isOnGround() && p.getVelocity().horizontalLengthSquared() < 0.002 && !p.handSwinging && !d.has(ShadowData.PUDDLE) && !Music.hears(p);
        int held = calm ? CROUCHED.merge(p.getUuid(), 1, Integer::sum) : 0;
        if (!calm) CROUCHED.put(p.getUuid(), 0);
        if (held == 34 && fresh(w, p, NEAR) != null) show(p, false);
    }

    private static Scene fresh(ServerWorld w, ServerPlayerEntity p, double r) {
        Scene best = null;
        for (Scene s : log(w).scenes) if (!s.seen.contains(p.getUuid()) && s.tail <= 0 | w.getTime() - s.at > 120 && s.place.getSquaredDistance(p.getPos()) < r * r && (best == null || s.at > best.at)) best = s;
        return best;
    }

    /** Показати, що тут було; asked - спитали вголос, тоді годяться й давно бачені події, і просто перехожі. Повертає, скільки силуетів. */
    public static int show(ServerPlayerEntity p, boolean asked) {
        ServerWorld w = p.getServerWorld();
        long now = w.getTime();
        Log g = log(w);
        List<Scene> list = new ArrayList<>();
        for (Scene s : g.scenes) if (s.place.getSquaredDistance(p.getPos()) < NEAR * NEAR && now - s.at > 60 && (asked || !s.seen.contains(p.getUuid()))) list.add(s);
        list.sort(Comparator.comparingLong((Scene s) -> s.seen.contains(p.getUuid()) ? s.at - FORGET : s.at).reversed());
        while (list.size() > 4) list.remove(list.size() - 1);
        list.sort(Comparator.comparingLong(s -> s.at));
        if (asked && list.size() < 3) for (Scene s : passers(w, p, now)) if (list.size() < 5) list.add(0, s);
        if (list.isEmpty()) {
            if (asked) Lore.say(p, Lore.Line.QUIET);
            return 0;
        }
        List<Net.Ghost> out = new ArrayList<>();
        int start = 0;
        long before = -1;
        for (Scene s : list) {
            // Що сталося майже водночас, те й показуємо разом; решту - одне за одним
            if (before >= 0) start += s.at - before < 200 ? (int) (s.at - before) : last(out) - start + 8;
            before = s.at;
            int from = Math.max(0, s.beat - 26), to = Math.min(s.path.size(), s.beat + 10);
            List<float[]> path = new ArrayList<>(s.path.subList(from, Math.max(from + 1, to)));
            out.add(new Net.Ghost(s.who.type, s.who.name, s.who.id, s.who.baby, s.deed.ordinal(), start, s.beat - from, s.place, s.whom == null ? "" : s.whom.type, s.whom == null ? "" : s.whom.name, caption(s, now), path));
            s.seen.add(p.getUuid());
        }
        g.markDirty();
        REST.put(p.getUuid(), last(out) + 60);
        ServerPlayNetworking.send(p, new Net.Vision(out));
        ShadowLogic.sound(p, ModSounds.WHISPER, 0.8f);
        ShadowLogic.puddle(p, 1.3f, 40);
        Path.done(p, Path.WITNESS);
        ShadowLogic.task(p, "witness", 0.03f);
        Lore.open(p, Lore.Page.WITNESS);
        return out.size();
    }

    /** Коли закінчиться останній силует, у тіках. */
    private static int last(List<Net.Ghost> all) {
        int end = 0;
        for (Net.Ghost g : all) end = Math.max(end, g.start() + g.path().size() * 6 + 14);
        return end;
    }

    /** Хто просто проходив повз останні хвилини. */
    private static List<Scene> passers(ServerWorld w, ServerPlayerEntity p, long now) {
        List<Track> all = new ArrayList<>(GONE.getOrDefault(w, new ArrayDeque<>()));
        for (Map.Entry<Integer, Track> t : TRACKS.getOrDefault(w, Map.of()).entrySet()) if (t.getKey() != p.getId()) all.add(t.getValue());
        List<Scene> out = new ArrayList<>();
        for (Track t : all) {
            List<float[]> steps = new ArrayList<>(t.steps);
            int near = -1;
            double best = 10 * 10;
            for (int i = 0; i < steps.size() - 8; i++) {
                float[] s = steps.get(i);
                double d = p.squaredDistanceTo(s[0], s[1], s[2]);
                if (d < best) {
                    best = d;
                    near = i;
                }
            }
            if (near < 0) continue;
            int from = Math.max(0, near - 14), to = Math.min(steps.size(), near + 14);
            Scene s = new Scene(0, t.last - (steps.size() - near) * 10L, Deed.WALK, t.who, null, BlockPos.ofFloored(steps.get(near)[0], steps.get(near)[1], steps.get(near)[2]), new ArrayList<>(steps.subList(from, to)));
            s.beat = near - from;
            out.add(s);
        }
        out.sort(Comparator.comparingLong((Scene s) -> s.at).reversed());
        return out.size() > 4 ? new ArrayList<>(out.subList(0, 4)) : out;
    }

    private static Text name(Who w) {
        EntityType<?> t = Morph.type(w.type);
        return !w.name.isEmpty() ? Text.literal(w.name) : t == null ? Text.literal("?") : t.getName();
    }

    private static MutableText caption(Scene s, long now) {
        long ago = Math.max(0, now - s.at) / 20;
        Text when = ago < 90 ? Text.translatable("ago.shadowself.now") : ago < 1200 ? Text.translatable("ago.shadowself.minutes", Math.max(1, ago / 60)) : ago < 2400 ? Text.translatable("ago.shadowself.day") : Text.translatable("ago.shadowself.days", ago / 1200);
        return Text.translatable("witness.shadowself." + s.deed.name().toLowerCase(java.util.Locale.ROOT), when, name(s.who), s.whom == null ? "" : name(s.whom));
    }

    /** Для перевірки: скільки подій записано поблизу. */
    public static int near(ServerPlayerEntity p) {
        int n = 0;
        for (Scene s : log(p.getServerWorld()).scenes) if (s.place.getSquaredDistance(p.getPos()) < NEAR * NEAR) n++;
        return n;
    }

    /** Для перевірки: наче гравець нічого з цього не бачив. */
    public static void unsee(ServerPlayerEntity p) {
        for (Scene s : log(p.getServerWorld()).scenes) s.seen.remove(p.getUuid());
        REST.put(p.getUuid(), 0);
    }

    /** Для перевірки: скільки подій переживе збереження світу. */
    public static int keeps(ServerWorld w) {
        return Log.read(log(w).writeNbt(new NbtCompound(), w.getRegistryManager()), w.getRegistryManager()).scenes.size();
    }

    static int clamp(int v, int lo, int hi) {
        return MathHelper.clamp(v, lo, hi);
    }

    static Vec3d at(float[] s) {
        return new Vec3d(s[0], s[1], s[2]);
    }
}
