package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Затемнення: рідкісний день, коли сонце чорніє, а тіні мобів відриваються від тіл і ходять самі ({@link LooseShade}).
 * Час рахується від часу доби, тож ніч, сон чи команда не зіпсують його й не розтягнуть.
 */
public final class Eclipse {
    /** Скільки триває, як довго чорніє й світлішає, о котрій починається й коли сонце однаково відпустить. */
    public static final int LONG = 10000, RAMP = 1300, DAWN = 1500, LAST = 12400;
    private static final int QUIET_DAYS = 6, ODDS = 7, MANY = 13;

    /** Початок за повним часом доби; -1 - не призначено. Окремо для сервера й для екрана: у грі на самоті вони живуть поруч. */
    private static long start = -1, seen = -1;
    private static long lastDay = -1, told = -1, begun = -1;
    private static final Set<Integer> TORN = new HashSet<>();

    private Eclipse() {
    }

    private static final class Kept extends PersistentState {
        long start = -1, last = -1;

        static Kept read(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            Kept k = new Kept();
            k.start = n.getLong("start");
            k.last = n.getLong("last");
            return k;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            n.putLong("start", start);
            n.putLong("last", last);
            return n;
        }
    }

    private static Kept kept(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(new PersistentState.Type<>(Kept::new, Kept::read, null), "shadowself_eclipse");
    }

    static void init() {
        EntitySleepEvents.ALLOW_SLEEPING.register((p, pos) -> {
            if (!dark(p.getWorld())) return null;
            if (p instanceof ServerPlayerEntity s) ShadowLogic.say(s, "eclipse_sleep");
            return PlayerEntity.SleepFailureReason.OTHER_PROBLEM;
        });
    }

    static void open(MinecraftServer server) {
        Kept k = kept(server);
        start = k.start;
        lastDay = k.last;
        told = begun = -1;
        TORN.clear();
    }

    static void clear() {
        start = lastDay = told = begun = -1;
        TORN.clear();
    }

    /** Клієнту сказали, коли починається. */
    public static void see(long at) {
        seen = at;
    }

    // ---- Котра темрява ----

    /** Наскільки сонце вже чорне: 0 - звичайний день, 1 - повна темрява. */
    public static float depth(World w, float delta) {
        if (w == null || w.getRegistryKey() != World.OVERWORLD) return 0;
        long from = w.isClient ? seen : start;
        if (from < 0) return 0;
        float t = w.getTimeOfDay() - from + delta, end = end(from) - from;
        if (t <= 0 || t >= end) return 0;
        return MathHelper.clamp(Math.min(t, end - t) / RAMP, 0, 1);
    }

    /** Де місяць на сонці: від -1, коли щойно торкнувся, крізь 0 посередині й до 1, коли сходить. */
    public static float side(World w, float delta) {
        long from = w.isClient ? seen : start;
        float d = depth(w, delta);
        return w.getTimeOfDay() + delta - from > (end(from) - from) / 2f ? 1 - d : d - 1;
    }

    private static long end(long from) {
        return Math.min(from + LONG, from / 24000 * 24000 + LAST);
    }

    /** Сонце чорне настільки, що тіні вже вільні. */
    public static boolean dark(World w) {
        return depth(w, 0) > 0.6f;
    }

    /** Чи спадає вже: тіням час додому. */
    static boolean waning(World w) {
        return start >= 0 && w.getTimeOfDay() > end(start) - RAMP;
    }

    // ---- Сервер ----

    static void join(ServerPlayerEntity p) {
        ServerPlayNetworking.send(p, new Net.Sun(start));
    }

    private static void set(MinecraftServer server, long at) {
        start = at;
        Kept k = kept(server);
        k.start = at;
        if (at >= 0) k.last = lastDay = at / 24000;
        k.markDirty();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) join(p);
    }

    /** Покликати затемнення просто зараз; ні, якщо сонце вже надто низько або й так чорне. */
    public static boolean call(ServerPlayerEntity p) {
        ServerWorld w = p.getServer().getOverworld();
        long t = w.getTimeOfDay() % 24000;
        if (p.getWorld() != w || depth(w, 0) > 0 || t > 8500 && t < 23500) return false;
        set(p.getServer(), w.getTimeOfDay() + 40);
        return true;
    }

    /** Для перевірки: спинити. */
    public static void stop(MinecraftServer server) {
        set(server, -1);
        begun = -1;
    }

    static void tick(MinecraftServer server) {
        ServerWorld w = server.getOverworld();
        long now = w.getTimeOfDay(), t = now % 24000, day = now / 24000;
        if (start >= 0 && now > end(start) + 200 || start >= 0 && now < start - 48000) { // минуло, або час повернули назад
            set(server, -1);
            begun = -1;
            TORN.clear();
        }
        if (server.getTicks() % 20 == 0 && start < 0 && told != day && t > 12600 && t < 13400) { // надвечір вирішується, яким зійде завтрашнє сонце
            told = day;
            if (day >= 4 && day - lastDay >= QUIET_DAYS && w.random.nextInt(ODDS) == 0) set(server, (day + 1) * 24000 + DAWN);
        }
        if (start < 0) return;
        List<ServerPlayerEntity> here = new ArrayList<>(w.getPlayers());
        if (now < start) {
            if (server.getTicks() % 100 == 0 && Rifts.night(w)) for (ServerPlayerEntity p : here) if (w.isSkyVisible(p.getBlockPos())) Lore.say(p, Lore.Line.ECLIPSE_EVE);
            return;
        }
        float k = depth(w, 0);
        if (k > 0.05f && begun != start) {
            begun = start;
            for (ServerPlayerEntity p : here) {
                p.sendMessage(Text.translatable("msg.shadowself.eclipse").withColor(0xE8B070), false);
                w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.ECLIPSE, SoundCategory.AMBIENT, 1, 1);
            }
        }
        if (k > 0.55f && server.getTicks() % 20 == 0) for (ServerPlayerEntity p : here) {
            Lore.say(p, Lore.Line.ECLIPSE);
            if (!w.isSkyVisible(p.getBlockPos().up())) continue;
            Lore.open(p, Lore.Page.ECLIPSE);
            Path.done(p, Path.ECLIPSE);
            if (k > 0.98f) Saga.write(p, Saga.Deed.ECLIPSE, Text.empty(), null);
        }
        if (k < 0.75f || waning(w) || server.getTicks() % 26 != 0) return;
        for (ServerPlayerEntity p : here) if (p.isAlive() && !p.isSpectator()) tear(w, p);
    }

    /** Для перевірки: відірвати ще одну просто зараз. */
    public static void test(ServerPlayerEntity p) {
        tear(p.getServerWorld(), p);
    }

    /** Відірвати тінь у когось поруч із гравцем. */
    private static void tear(ServerWorld w, ServerPlayerEntity p) {
        if (w.getEntitiesByClass(LooseShade.class, p.getBoundingBox().expand(56), e -> true).size() >= MANY) return;
        List<MobEntity> near = w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(34, 14, 34), e -> LooseShade.fits(e) && !TORN.contains(e.getId()) && e.squaredDistanceTo(p) > 9);
        if (near.isEmpty()) return;
        MobEntity m = near.get(w.random.nextInt(near.size()));
        TORN.add(m.getId());
        LooseShade.tear(w, m);
    }
}
