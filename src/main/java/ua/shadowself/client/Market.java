package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Fair;
import ua.shadowself.FairGood;
import ua.shadowself.Net;

import java.util.List;

/** Ярмаркова табличка: на що дивишся, що це таке, чим платять і чи вистачає. */
public final class Market {
    private static final String[] WHO = {"cook", "tailor", "lamplighter", "clockmaker", "fisher", "pedlar", "reader", "toymaker"};
    private static int bought;
    private static FairGood last;
    private static float show, wasShow;

    private Market() {
    }

    static void receive(Net.Cram m) {
        bought = m.taken();
    }

    static void clear() {
        bought = 0;
        last = null;
        show = wasShow = 0;
    }

    public static boolean taken(int place) {
        return (bought >> place & 1) != 0;
    }

    /** На який крам гравець зараз дивиться. */
    public static FairGood current() {
        return show > 0.5f ? last : null;
    }

    static void tick(MinecraftClient client) {
        wasShow = show;
        FairGood now = client.crosshairTarget instanceof EntityHitResult h && h.getEntity() instanceof FairGood g ? g : null;
        if (now != null && now != last && show > 0.3f) show = Math.max(0.3f, show - 0.35f);
        if (now != null) last = now;
        show = MathHelper.clamp(show + (now != null ? 0.17f : -0.17f), 0, 1);
        if (last != null && (last.isRemoved() || show <= 0 && now == null)) last = null;
        if (client.world == null) return;
        for (Entity e : client.world.getEntities()) if (e instanceof FairGood g) g.near += ((g == now ? 1 : 0) - g.near) * 0.28f;
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity p = client.player;
        float a = MathHelper.lerp(delta, wasShow, show);
        if (last == null || p == null || a < 0.03f || client.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        ItemStack good = last.good();
        Identifier id = Registries.ITEM.getId(good.getItem());
        boolean mine = taken(last.place());
        String name = good.getName().getString() + (good.getCount() > 1 ? " ×" + good.getCount() : ""), who = I18n.translate("voice.shadowself.who." + WHO[Math.min(last.place() / Fair.GOODS, WHO.length - 1)]);
        // Своя примовка для кожної звичайної речі, а в дивних - пояснення, що вони роблять
        String about = Language.getInstance().get("fair.shadowself." + id.getPath(), Language.getInstance().get("tooltip.shadowself." + id.getPath(), ""));
        List<Type.Row> rows = about.isEmpty() ? List.of() : Type.BODY.wrap(about, 9.5f, 172, 0, 0, 0);
        ItemStack[] prices = {last.first(), last.second()};
        int count = prices[1].isEmpty() ? 1 : 2, w = 192, h = 38 + rows.size() * 11 + (mine ? 0 : count * 18 + 6) + 14;
        float x = ctx.getScaledWindowWidth() / 2f + 26 + 14 * (1 - a), y = Math.max(Chronicle.top(), Math.min(ctx.getScaledWindowHeight() / 2f - h / 2f, ctx.getScaledWindowHeight() - 142 - h));
        if (x + w > ctx.getScaledWindowWidth() - 4) x = ctx.getScaledWindowWidth() - 4 - w;
        float time = p.age + delta;
        int veil = MathHelper.clamp((int) (255 * a), 0, 255) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, w, h, time);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        Type.SLANT.draw(ctx, who, 11, 13, 9, veil | 0xA88AD8);
        Type.HEAD.shaded(ctx, name, 11, 27, Type.HEAD.fit(name, 14.5f, w - 24), veil | 0xFFE9C4);
        float ly = 39;
        for (Type.Row r : rows) {
            Type.BODY.draw(ctx, r.text(), 11, ly, 9.5f, veil | 0xD8C8F0);
            ly += 11;
        }
        boolean enough = true;
        if (!mine) {
            ly += 1;
            for (int i = 0; i < count; i++) {
                int need = Fair.asks(p, prices[i]), have = p.isCreative() ? need : p.getInventory().count(prices[i].getItem());
                boolean ok = have >= need;
                enough &= ok;
                if (a > 0.5f) ctx.drawItem(prices[i], 10, Math.round(ly - 5));
                String what = prices[i].getName().getString(), many = have + " / " + need;
                float mw = Type.HEAD.width(many, 11.5f);
                Type.BODY.draw(ctx, what, 31, ly + 7, Type.BODY.fit(what, 10.5f, w - 52 - mw), veil | (ok ? 0xF0E4FF : 0xB49AB8));
                Type.HEAD.draw(ctx, many, w - 12 - mw, ly + 7, 11.5f, veil | (ok ? 0xBFF0B0 : 0xFF9A8E));
                ly += 18;
            }
        }
        String foot = mine ? I18n.translate("hud.shadowself.fair.mine") : enough ? I18n.translate("hud.shadowself.fair.trade", client.options.useKey.getBoundKeyLocalizedText().getString()) : I18n.translate("hud.shadowself.fair.poor");
        Type.SLANT.draw(ctx, foot, 11, h - 8, Type.SLANT.fit(foot, 9, w - 22), veil | (mine ? 0xA88AD8 : enough ? 0xBFF0B0 : 0xC8A0B0));
        ctx.getMatrices().pop();
    }
}
