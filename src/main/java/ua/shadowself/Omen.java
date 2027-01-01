package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

/** Небесна подія: коли почалася, скільки триває, і щоб перезапуск світу її не загубив. Час ігровий, тож сон чи команда його не розтягнуть. */
public final class Omen {
    /** Дощ навпаки; місяць, що дивиться; ніч, коли зникли всі підписи. */
    public static final Omen RAIN = new Omen("uprain", 2600, 140), MOON = new Omen("lune", 3700, 110), NAMES = new Omen("nameless", 5200, 120);
    private static final Omen[] ALL = {RAIN, MOON, NAMES};

    private final String id;
    public final int length, ramp;
    /** Початок окремо для сервера й для екрана: у грі на самоті вони живуть поруч. */
    private long start = -1, seen = -1;
    private long last = -99;

    private Omen(String id, int length, int ramp) {
        this.id = id;
        this.length = length;
        this.ramp = ramp;
    }

    private static final class Kept extends PersistentState {
        long start = -1, last = -99;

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

    private Kept kept(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(new PersistentState.Type<>(Kept::new, Kept::read, null), "shadowself_" + id);
    }

    static void open(MinecraftServer server) {
        for (Omen o : ALL) {
            Kept k = o.kept(server);
            o.start = k.start;
            o.last = k.last;
        }
    }

    static void clear() {
        for (Omen o : ALL) {
            o.start = -1;
            o.last = -99;
        }
    }

    static void join(ServerPlayerEntity p) {
        for (int i = 0; i < ALL.length; i++) if (ServerPlayNetworking.canSend(p, Net.Omened.ID)) ServerPlayNetworking.send(p, new Net.Omened(i, ALL[i].start));
    }

    /** Клієнту сказали, коли почалося. */
    public static void see(int which, long at) {
        ALL[MathHelper.clamp(which, 0, ALL.length - 1)].seen = at;
    }

    public static void forget() {
        for (Omen o : ALL) o.seen = -1;
    }

    /** Скільки тіків уже триває; -1 - не зараз. */
    public long age(World w) {
        long from = w == null || w.getRegistryKey() != World.OVERWORLD ? -1 : w.isClient ? seen : start;
        if (from < 0) return -1;
        long t = w.getTime() - from;
        return t < 0 || t >= length ? -1 : t;
    }

    public boolean on(World w) {
        return age(w) >= 0;
    }

    /** Наскільки вже розійшлося: 0 - нічого, 1 - на повну. */
    public float depth(World w, float delta) {
        long t = age(w);
        return t < 0 ? 0 : MathHelper.clamp(Math.min(t + delta, length - t - delta) / ramp, 0, 1);
    }

    /** Скільки днів минуло від попередньої. */
    long since(MinecraftServer server) {
        return day(server) - last;
    }

    private static long day(MinecraftServer server) {
        return server.getOverworld().getTimeOfDay() / 24000;
    }

    public void begin(MinecraftServer server) {
        set(server, server.getOverworld().getTime());
    }

    public void stop(MinecraftServer server) {
        if (start >= 0) set(server, -1);
    }

    private void set(MinecraftServer server, long at) {
        start = at;
        Kept k = kept(server);
        k.start = at;
        if (at >= 0) k.last = last = day(server);
        k.markDirty();
        server.getPlayerManager().getPlayerList().forEach(Omen::join);
    }
}
