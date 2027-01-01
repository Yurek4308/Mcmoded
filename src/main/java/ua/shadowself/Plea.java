package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Запитання одного гравця до іншого. Поки той сам не сказав «так», не стається нічого; мовчання теж означає «ні». */
public final class Plea {
    public enum Kind {JOIN, CALL, GAME, BOUT}

    private record Open(Kind kind, UUID from, int until, Consumer<Boolean> then) {
    }

    private static final Map<UUID, Open> ALL = new HashMap<>();
    /** Кому відмовили, той із тим самим не набридає: ключ - хто кого. */
    private static final Map<String, Integer> REFUSED = new HashMap<>();
    public static final int QUIET = 20 * 45;

    private Plea() {
    }

    static void clear() {
        ALL.clear();
        REFUSED.clear();
    }

    private static String key(UUID from, UUID to, Kind kind) {
        return from + ">" + to + kind;
    }

    /** Чи може спитати просто зараз. */
    static boolean free(ServerPlayerEntity from, ServerPlayerEntity to, Kind kind) {
        Integer until = REFUSED.get(key(from.getUuid(), to.getUuid(), kind));
        return !ALL.containsKey(to.getUuid()) && (until == null || from.getServer().getTicks() > until);
    }

    static boolean ask(ServerPlayerEntity from, ServerPlayerEntity to, Kind kind, Text words, int ticks, Consumer<Boolean> then) {
        if (!free(from, to, kind)) return false;
        ALL.put(to.getUuid(), new Open(kind, from.getUuid(), from.getServer().getTicks() + ticks, then));
        ServerPlayNetworking.send(to, new Net.Ask(kind.ordinal(), words, ticks));
        to.sendMessage(words.copy().withColor(ShadowSelf.VIOLET).append(" ").append(button("yes", "/commune yes", 0x9BE8B0)).append(" ").append(button("no", "/commune no", 0xE8A0A8)), false);
        ShadowLogic.sound(to, net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f);
        return true;
    }

    static MutableText button(String what, String run, int hue) {
        return Text.literal("[").append(Text.translatable("commune.shadowself.button." + what)).append("]").styled(s -> s.withColor(hue).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(run))));
    }

    /** Хто зараз питає цього гравця, або null. */
    public static Kind pending(ServerPlayerEntity p) {
        Open o = ALL.get(p.getUuid());
        return o == null ? null : o.kind;
    }

    public static boolean answer(ServerPlayerEntity p, boolean yes) {
        Open o = ALL.remove(p.getUuid());
        if (o == null) return false;
        ServerPlayNetworking.send(p, new Net.Ask(o.kind.ordinal(), Text.empty(), 0));
        if (!yes) REFUSED.put(key(o.from, p.getUuid(), o.kind), p.getServer().getTicks() + QUIET);
        ShadowLogic.sound(p, yes ? net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE : net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, yes ? 1.2f : 0.6f);
        o.then.accept(yes);
        return true;
    }

    /** Для перевірки: ніби про відмови забуто, а хто мовчить, той мовчить давно. */
    public static void forget() {
        REFUSED.clear();
        ALL.replaceAll((id, o) -> new Open(o.kind, o.from, 0, o.then));
    }

    static void tick(MinecraftServer server) {
        if (ALL.isEmpty()) return;
        List<UUID> late = new ArrayList<>();
        ALL.forEach((id, o) -> {
            if (server.getTicks() > o.until || server.getPlayerManager().getPlayer(o.from) == null) late.add(id);
        });
        for (UUID id : late) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null) answer(p, false);
            else ALL.remove(id);
        }
    }
}
