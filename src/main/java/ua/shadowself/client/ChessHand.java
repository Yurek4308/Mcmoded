package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Chess;
import ua.shadowself.ChessTable;
import ua.shadowself.Net;

import java.util.List;

/** Рука над шахівницею: куди дивишся, те поле й світиться; права кнопка бере фігуру, а друга ставить. */
public final class ChessHand {
    record Marks(int hover, int chosen, List<Integer> moves) {
    }

    private static ChessTable table;
    private static int hover = -1, chosen = -1;
    private static List<Integer> moves = List.of();
    private static float shown, lastShown;

    private ChessHand() {
    }

    static void clear() {
        table = null;
        hover = chosen = -1;
        moves = List.of();
        shown = lastShown = 0;
    }

    static Marks marks(ChessTable e) {
        return e == table ? new Marks(hover, chosen, moves) : null;
    }

    /** Чи дивиться гравець на дошку: тоді права кнопка належить їй. */
    static boolean busy() {
        return table != null && hover >= 0;
    }

    static void tick(MinecraftClient mc) {
        lastShown = shown;
        ChessTable near = null;
        int sq = -1;
        if (mc.world != null && mc.player != null && mc.currentScreen == null) {
            double best = 5 * 5;
            for (Entity e : mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(5), x -> x instanceof ChessTable)) {
                double far = e.squaredDistanceTo(mc.player);
                if (far >= best) continue;
                best = far;
                near = (ChessTable) e;
                sq = near.look(mc.player.getEyePos(), mc.player.getRotationVec(1));
            }
        }
        if (near != table) {
            chosen = -1;
            moves = List.of();
        }
        if (near != null) table = near;
        hover = near == null ? -1 : sq;
        shown = MathHelper.clamp(shown + (near != null && near.getPos().squaredDistanceTo(mc.player.getPos()) < 16 ? 0.12f : -0.12f), 0, 1);
        if (near == null && shown <= 0) table = null;
        if (table != null && chosen >= 0 && (!table.turn(mc.player) || table.board().at[chosen] * table.board().side <= 0)) {
            chosen = -1;
            moves = List.of();
        }
    }

    static void click(MinecraftClient mc) {
        ChessTable t = table;
        if (t == null || hover < 0 || mc.player == null) return;
        mc.player.swingHand(Hand.MAIN_HAND);
        if (t.result() != Chess.GOES || !t.white(mc.player) && !t.black(mc.player) || t.kind() == ChessTable.SHOW) {
            ClientPlayNetworking.send(new Net.Ply(t.getId(), ChessTable.SIT));
            return;
        }
        if (!t.turn(mc.player)) return;
        Chess c = t.board();
        if (chosen >= 0) for (int m : moves) if (Chess.to(m) == hover) {
            ClientPlayNetworking.send(new Net.Ply(t.getId(), m));
            chosen = -1;
            moves = List.of();
            return;
        }
        boolean own = c.at[hover] * c.side > 0 && hover != chosen;
        chosen = own ? hover : -1;
        moves = own ? c.moves(hover) : List.of();
        if (own) mc.player.playSound(moves.isEmpty() ? SoundEvents.BLOCK_AMETHYST_BLOCK_HIT : SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.5f, 1.3f);
    }

    /** Для перевірки: наче клацнули по цьому полю. */
    public static void test(MinecraftClient mc, ChessTable t, int sq) {
        table = t;
        hover = sq;
        click(mc);
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        ChessTable t = table;
        if (a <= 0.02f || t == null || t.isRemoved() || mc.player == null || mc.options.hudHidden || mc.currentScreen != null) return;
        a = a * a * (3 - 2 * a);
        float x = ctx.getScaledWindowWidth() / 2f, y = 8 - 40 * (1 - a), time = mc.player.age + delta;
        boolean mine = t.white(mc.player), theirs = t.black(mc.player), sits = mine || theirs;
        String key = mc.options.useKey.getBoundKeyLocalizedText().getString(), head, line;
        if (t.kind() == ChessTable.SHOW) {
            head = I18n.translate("chess.shadowself.show");
            line = I18n.translate(t.board().side > 0 ? "chess.shadowself.pale" : "chess.shadowself.dark");
        } else {
            head = t.kind() == ChessTable.FAIR ? I18n.translate("chess.shadowself.foe." + MathHelper.clamp(t.foe(), 0, ChessTable.FOES - 1)) : t.human() ? I18n.translate("chess.shadowself.human") : I18n.translate("chess.shadowself.self");
            if (!sits) line = I18n.translate(t.busy() ? "chess.shadowself.join" : t.kind() == ChessTable.FAIR ? "chess.shadowself.fee" : "chess.shadowself.begin", key);
            else if (t.result() != Chess.GOES) line = I18n.translate(t.result() == Chess.STALE || t.result() == Chess.DRAW ? "chess.shadowself.draw" : t.result() == Chess.WHITE == mine ? "chess.shadowself.won" : "chess.shadowself.lost", key);
            else line = I18n.translate(t.turn(mc.player) ? t.board().check(t.board().side) ? "chess.shadowself.check" : "chess.shadowself.your" : t.human() ? "chess.shadowself.theirs" : "chess.shadowself.thinks");
        }
        float wide = Math.max(130, Math.max(Type.HEAD.width(head, 12), Type.SLANT.width(line, 10)) + 28);
        ctx.draw();
        Shapes.pane(ctx, x - wide / 2, y, wide, 32, time);
        ctx.draw();
        Type.HEAD.centered(ctx, head, x, y + 13, 12, 0xFFFFE9C4);
        Type.SLANT.centered(ctx, line, x, y + 25, 10, sits && t.turn(mc.player) ? 0xFFFFD98A : 0xFFCDB6F2);
        if (hover < 0) return;
        List<String> name = ChessRenderer.name(t, hover);
        if (name.isEmpty()) return;
        float cy = ctx.getScaledWindowHeight() / 2f + 24;
        Type.HEAD.centered(ctx, name.get(0), x, cy, 11.5f, t.board().at[hover] > 0 ? 0xFFF4E8FF : 0xFFFFA8B6);
        if (name.size() > 1) Type.SLANT.centered(ctx, name.get(1), x, cy + 11, 9.5f, 0xFFBFA8E0);
    }
}
