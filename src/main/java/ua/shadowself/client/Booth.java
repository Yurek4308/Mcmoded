package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.FairGames;
import ua.shadowself.FairPiece;
import ua.shadowself.FairSeat;
import ua.shadowself.FairSpot;
import ua.shadowself.ModItems;

import java.util.List;

/** Підказки біля розваг: що це, як грати й скільки коштує; а в тирі ще й рахунок із часом. */
public final class Booth {
    private static Entity last;
    private static float show, wasShow, aim, wasAim;
    private static FairPiece range;
    private static int score, pop;

    private Booth() {
    }

    static void clear() {
        last = null;
        range = null;
        show = wasShow = aim = wasAim = 0;
        score = pop = 0;
    }

    /** Чи стріляє гравець у тирі просто зараз: тоді ліва кнопка кидає, а не бʼє. */
    static boolean shooting() {
        MinecraftClient c = MinecraftClient.getInstance();
        return range != null && c.player != null && !range.isRemoved() && range.a() == c.player.getId();
    }

    static void tick(MinecraftClient client) {
        wasShow = show;
        wasAim = aim;
        if (pop > 0) pop--;
        if (client.world == null || client.player == null) {
            clear();
            return;
        }
        Entity now = client.crosshairTarget instanceof EntityHitResult h && (h.getEntity() instanceof FairSpot || h.getEntity() instanceof FairSeat) ? h.getEntity() : null;
        if (shooting() || client.player.hasVehicle()) now = null;
        if (now != null && now != last && show > 0.3f) show = Math.max(0.3f, show - 0.35f);
        if (now != null) last = now;
        show = MathHelper.clamp(show + (now != null ? 0.17f : -0.17f), 0, 1);
        if (last != null && (last.isRemoved() || show <= 0 && now == null)) last = null;
        if (client.world.getTime() % 10 == 0) {
            range = null;
            if (AbyssSea.here(client.world)) for (Entity e : client.world.getEntities()) if (e instanceof FairPiece p && p.kind() == FairPiece.Kind.GALLERY) range = p;
        }
        boolean on = shooting();
        aim = MathHelper.clamp(aim + (on ? 0.12f : -0.08f), 0, 1);
        if (on && range.c() != score) {
            if (range.c() > score) pop = 8;
            score = range.c();
        }
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity p = client.player;
        if (p == null || client.options.hudHidden) return;
        float g = MathHelper.lerp(delta, wasAim, aim);
        if (g > 0.03f && range != null) score(ctx, client, g, delta);
        float a = MathHelper.lerp(delta, wasShow, show);
        if (last == null || a < 0.03f) return;
        a = a * a * (3 - 2 * a);
        String key = last instanceof FairSpot s ? s.what().name().toLowerCase(java.util.Locale.ROOT) : last instanceof FairSeat s && s.kind() == FairSeat.CABIN ? "cabin" : "mount";
        String name = last instanceof FairSpot s && s.what() == FairSpot.What.RUNNER ? I18n.translate("fair.shadowself.runner." + s.number()) : I18n.translate("fair.shadowself.spot." + key);
        List<Type.Row> rows = Type.BODY.wrap(I18n.translate("fair.shadowself.spot." + key + ".about"), 9.5f, 172, 0, 0, 0);
        boolean free = last instanceof FairSeat || last instanceof FairSpot s && s.what() == FairSpot.What.CUP;
        int have = p.getInventory().count(ModItems.ESSENCE), w = 192, h = 30 + rows.size() * 11 + 16;
        boolean ok = free || p.isCreative() || have >= FairGames.FEE;
        float x = Math.min(ctx.getScaledWindowWidth() / 2f + 26 + 14 * (1 - a), ctx.getScaledWindowWidth() - 4 - w), y = Math.max(Chronicle.top(), Math.min(ctx.getScaledWindowHeight() / 2f - h / 2f, ctx.getScaledWindowHeight() - 142 - h));
        int veil = MathHelper.clamp((int) (255 * a), 0, 255) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, w, h, p.age + delta);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        Type.HEAD.shaded(ctx, name, 11, 17, Type.HEAD.fit(name, 14.5f, w - 24), veil | 0xFFE9C4);
        float ly = 30;
        for (Type.Row r : rows) {
            Type.BODY.draw(ctx, r.text(), 11, ly, 9.5f, veil | 0xD8C8F0);
            ly += 11;
        }
        String use = client.options.useKey.getBoundKeyLocalizedText().getString(), foot = I18n.translate(free ? "hud.shadowself.fair.sit" : ok ? "hud.shadowself.fair.play" : "hud.shadowself.fair.fee", use);
        if (last instanceof FairSpot) foot = free ? I18n.translate("hud.shadowself.fair.pick", use) : foot;
        Type.SLANT.draw(ctx, foot, 11, h - 8, Type.SLANT.fit(foot, 9, w - 22), veil | (ok ? 0xBFF0B0 : 0xC8A0B0));
        ctx.getMatrices().pop();
    }

    /** Тир: угорі рахунок і смужка часу, а довкола прицілу кільце. */
    private static void score(DrawContext ctx, MinecraftClient client, float a, float delta) {
        double t = client.world.getTime() + delta - range.since();
        float left = shooting() ? (float) MathHelper.clamp(1 - t / FairGames.AIM_LONG, 0, 1) : 0, cx = ctx.getScaledWindowWidth() / 2f, y = 24 - 20 * (1 - a), bump = 1 + 0.25f * Math.max(0, (pop - delta) / 8f);
        int veil = MathHelper.clamp((int) (255 * a), 0, 255) << 24;
        ctx.setShaderColor(1, 1, 1, a);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx - 62, y - 14, 0);
        Shapes.pane(ctx, 0, 0, 124, 42, client.player.age + delta);
        ctx.draw();
        ctx.getMatrices().pop();
        ctx.setShaderColor(1, 1, 1, 1);
        String many = String.valueOf(score);
        float size = 20 * bump;
        Type.HEAD.shaded(ctx, many, cx - Type.HEAD.width(many, size) / 2, y + 8, size, veil | (pop > 0 ? 0xFFF6D0 : 0xFFD98A));
        int bar = Math.round(100 * left);
        ctx.fill(Math.round(cx - 50), Math.round(y + 18), Math.round(cx + 50), Math.round(y + 21), veil >>> 25 << 24 | 0x2A1C48);
        ctx.fill(Math.round(cx - 50), Math.round(y + 18), Math.round(cx - 50) + bar, Math.round(y + 21), veil | (left < 0.2f ? 0xFF7A60 : 0xFFC860));
        float ring = 9 + 3 * bump - 3;
        Shapes.ring(ctx, cx, ctx.getScaledWindowHeight() / 2f, ring - 0.9f, ring, veil | 0xFFD98A, veil | 0xFFD98A);
    }
}
