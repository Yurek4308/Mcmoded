package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Позика в завтра. Завтрашня тінь приходить сьогодні, і їх під ногами дві: друга повторює кожен твій удар. А завтра її нема з чого взяти,
 * тож до самого обіду ти ходиш без тіні.
 */
public final class Debt {
    public static final int LASTS = 20 * 150, NOON = 6000;

    /** Скільки ще тіків позичено, якого дня платити й чи вже платиш. */
    private record Owed(int left, long day, boolean paying) {
        private static final Codec<Owed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("left").forGetter(Owed::left), Codec.LONG.fieldOf("day").forGetter(Owed::day), Codec.BOOL.fieldOf("paying").forGetter(Owed::paying)).apply(i, Owed::new));
    }

    private static AttachmentType<Owed> owed;
    /** До якого тіка чекаємо на друге натискання: такого випадком не беруть. */
    private static final Map<UUID, Integer> SURE = new HashMap<>();
    /** Щоб відбиток удару не відбивався знову. */
    private static boolean busy;

    private Debt() {
    }

    static void init() {
        owed = AttachmentRegistry.create(ShadowSelf.id("debt"), b -> b.persistent(Owed.CODEC).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (busy || taken <= 0 || !(source.getAttacker() instanceof ServerPlayerEntity p) || e == p || source.isIn(DamageTypeTags.IS_FIRE) || !strong(p)) return;
            Skills.after(p, 6, () -> second(p, e, taken));
        });
    }

    static void clear() {
        SURE.clear();
    }

    /** Завтрашня тінь б'є туди ж, куди щойно бив ти. */
    private static void second(ServerPlayerEntity p, LivingEntity e, float taken) {
        if (!e.isAlive() || e.getWorld() != p.getWorld()) return;
        busy = true;
        try {
            Skills.wound(p, e, taken);
        } finally {
            busy = false;
        }
        ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, p.getRandom().nextFloat() * MathHelper.TAU, 2, 8));
        ShadowLogic.sound(e, ModSounds.SWING, 0.62f);
    }

    /** Чи з ним зараз дві тіні. */
    public static boolean strong(ServerPlayerEntity p) {
        Owed o = p.getAttached(owed);
        return o != null && o.left > 0;
    }

    /** Чи платить він саме зараз. */
    public static boolean pays(ServerPlayerEntity p) {
        Owed o = p.getAttached(owed);
        return o != null && o.paying;
    }

    public static boolean owes(ServerPlayerEntity p) {
        return p.getAttached(owed) != null;
    }

    private static long clock(ServerPlayerEntity p) {
        return p.getServer().getOverworld().getTimeOfDay();
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        if (owes(p)) {
            ShadowLogic.say(p, "debt_owed");
            return false;
        }
        if (SURE.getOrDefault(p.getUuid(), 0) < p.age) {
            SURE.put(p.getUuid(), p.age + 80);
            ShadowLogic.say(p, "debt_sure");
            ShadowLogic.sound(p, ModSounds.WHISPER, 0.8f);
            return false;
        }
        SURE.remove(p.getUuid());
        int lasts = d.level >= ShadowData.LV_LOAN ? LASTS * 8 / 5 : LASTS;
        p.setAttached(owed, new Owed(lasts, clock(p) / 24000 + 1, false));
        d.energy = d.maxEnergy();
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_TORNADO, p, 1.1f, 0, 34));
        ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.TWIN, 0, 1.3f, 26));
        ShadowLogic.sound(p, ModSounds.AWAKEN, 0.7f);
        ShadowLogic.say(p, "debt_taken", lasts / 20);
        Lore.open(p, Lore.Page.DEBT);
        Lore.say(p, Lore.Line.DEBT);
        tell(p, 1, lasts);
        return true;
    }

    private static void tell(ServerPlayerEntity p, int state, int ticks) {
        Net.Debt m = new Net.Debt(p.getId(), state, ticks);
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Owed o = p.getAttached(owed);
        if (o == null) return;
        long now = clock(p), day = now / 24000;
        int hour = (int) Math.floorMod(now, 24000L);
        if (o.left > 0) {
            o = new Owed(o.left - 1, o.day, false);
            p.setAttached(owed, o);
            d.energy = Math.min(d.maxEnergy(), d.energy + d.regen(false) * 2);
            if (o.left % 20 == 0) tell(p, o.left > 0 ? 1 : 0, o.left);
            if (o.left == 0) {
                ShadowLogic.say(p, "debt_ends");
                ShadowLogic.puddle(p, 1.4f, 34);
                ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.6f);
            }
            return;
        }
        if (!o.paying) {
            if (day < o.day) return;
            if (hour >= NOON) { // цей ранок минув без нього: віддасть наступного
                if (day >= o.day) p.setAttached(owed, new Owed(0, day + 1, false));
                return;
            }
            p.setAttached(owed, new Owed(0, o.day, true));
            ShadowLogic.dissolve(p, d);
            d.steed = null;
            d.set(ShadowData.LENT, true);
            ShadowLogic.puddle(p, 1.3f, 36);
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.7f);
            Words.say(p, net.minecraft.text.Text.translatable("debt.shadowself.go"));
            ShadowLogic.say(p, "debt_pays");
            tell(p, 2, NOON - hour);
            return;
        }
        if (hour < NOON && day >= o.day && day < o.day + 1) {
            if (p.age % 20 == 0) tell(p, 2, NOON - hour);
            return;
        }
        home(p, d);
    }

    private static void home(ServerPlayerEntity p, ShadowData d) {
        p.removeAttached(owed);
        d.set(ShadowData.LENT, false);
        d.energy = d.maxEnergy();
        tell(p, 0, 0);
        ShadowLogic.puddle(p, 1.3f, 30);
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.9f);
        Words.say(p, net.minecraft.text.Text.translatable("debt.shadowself.back." + p.getRandom().nextInt(2)));
        ShadowLogic.say(p, "debt_paid");
        Path.done(p, Path.DEBT);
    }

    /** Для перевірки. */
    public static void forget(ServerPlayerEntity p) {
        if (!owes(p)) return;
        p.removeAttached(owed);
        SURE.remove(p.getUuid());
        ShadowData.get(p).set(ShadowData.LENT, false);
        tell(p, 0, 0);
    }

    public static String state(ServerPlayerEntity p) {
        Owed o = p.getAttached(owed);
        return o == null ? "none" : "left " + o.left + " day " + o.day + (o.paying ? " pays" : "");
    }

    /** Для перевірки: позичене вже скінчилося. */
    public static void hurry(ServerPlayerEntity p) {
        Owed o = p.getAttached(owed);
        if (o != null && o.left > 2) p.setAttached(owed, new Owed(2, o.day, false));
    }
}
