package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.item.DyeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShearsItem;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Kennel;
import ua.shadowself.ModItems;
import ua.shadowself.Scent;
import ua.shadowself.ShadeHound;

import java.util.ArrayList;
import java.util.List;

/** Підказка біля гончої: як звуть, скільки їй ще рости й що зробить права кнопка з тим, що зараз у руці. */
public final class Paw {
    private static ShadeHound last;
    private static float show, was;

    private Paw() {
    }

    static void clear() {
        last = null;
        show = was = 0;
    }

    static void tick(MinecraftClient client) {
        was = show;
        if (client.world == null || client.player == null) {
            clear();
            return;
        }
        ShadeHound now = client.crosshairTarget instanceof EntityHitResult h && h.getEntity() instanceof ShadeHound s ? s : null;
        if (now != null) {
            if (last != now) show = was = 0;
            last = now;
        }
        show = MathHelper.clamp(show + (now != null ? 0.14f : -0.2f), 0, 1);
        if (last != null && (last.isRemoved() || show <= 0 && now == null)) last = null;
    }

    private static List<String> lines(ClientPlayerEntity p, ShadeHound h, String use, String sneak) {
        List<String> all = new ArrayList<>();
        ItemStack s = p.getMainHandStack();
        if (!h.tame()) {
            all.add(I18n.translate(food(s) ? "pup.shadowself.wild.food" : "pup.shadowself.wild", use, sneak));
            return all;
        }
        if (!h.of(p)) {
            all.add(I18n.translate("pup.shadowself.pet", use));
            return all;
        }
        if (s.isEmpty()) {
            all.add(I18n.translate("pup.shadowself.pet", use));
            all.add(I18n.translate(h.mode() == Kennel.Mode.WITH ? "pup.shadowself.stay" : "pup.shadowself.follow", sneak, use));
        } else if (food(s)) all.add(I18n.translate("pup.shadowself.feed", use));
        else if (s.isOf(Items.STICK)) all.add(I18n.translate("pup.shadowself.throw", use));
        else if (s.isOf(Items.NAME_TAG)) all.add(I18n.translate("pup.shadowself.rename", use));
        else if (s.getItem() instanceof DyeItem) all.add(I18n.translate("pup.shadowself.scarf", use));
        else if (s.getItem() instanceof ShearsItem && h.scarf() >= 0) all.add(I18n.translate("pup.shadowself.unscarf", use));
        else {
            Scent k = Scent.of(s);
            all.add(k == null ? I18n.translate("pup.shadowself.no_scent") : I18n.translate("pup.shadowself.smell", use, k.name.getString()));
        }
        return all;
    }

    private static boolean food(ItemStack s) {
        return s.isIn(ItemTags.WOLF_FOOD) || s.isOf(Items.BONE) || s.isOf(ModItems.ESSENCE);
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity p = client.player;
        float a = MathHelper.lerp(delta, was, show);
        if (p == null || client.options.hudHidden || last == null || a < 0.03f || client.currentScreen != null) return;
        a = a * a * (3 - 2 * a);
        ShadeHound h = last;
        List<Type.Row> rows = new ArrayList<>();
        for (String s : lines(p, h, client.options.useKey.getBoundKeyLocalizedText().getString(), client.options.sneakKey.getBoundKeyLocalizedText().getString())) rows.addAll(Type.BODY.wrap(s, 9.2f, 158, 0, 0, 0));
        boolean tame = h.tame();
        int w = 178, head = tame ? 42 : 25, tall = head + rows.size() * 11 + 4;
        float x = Math.min(ctx.getScaledWindowWidth() / 2f + 26 + 12 * (1 - a), ctx.getScaledWindowWidth() - 4 - w), y = Math.max(Chronicle.top(), Math.min(ctx.getScaledWindowHeight() / 2f - tall / 2f, ctx.getScaledWindowHeight() - 60 - tall));
        int veil = MathHelper.clamp((int) (255 * a), 0, 255) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, w, tall, p.age + delta);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        String name = tame && h.getCustomName() != null ? h.getCustomName().getString() : I18n.translate("pup.shadowself.nobody");
        Type.HEAD.shaded(ctx, name, 11, 17, Type.HEAD.fit(name, 14, w - 22), veil | 0xFFE9C4);
        if (tame) {
            int care = h.care(), stage = Kennel.stage(care), from = new int[]{0, Kennel.YOUNG, Kennel.GROWN, Kennel.OLD}[stage], to = new int[]{Kennel.YOUNG, Kennel.GROWN, Kennel.OLD, Kennel.OLD}[stage];
            String age = I18n.translate("pup.shadowself.stage." + stage);
            Type.SLANT.draw(ctx, age, 11, 28, 9, veil | 0xBFA8E0);
            float x0 = 11, x1 = w - 12, k = stage == 3 ? 1 : (care - from) / (float) (to - from);
            ctx.draw();
            ctx.fill(Math.round(x0), 32, Math.round(x1), 34, veil >>> 25 << 24 | 0x3A2A58);
            ctx.fill(Math.round(x0), 32, Math.round(x0 + (x1 - x0) * k), 34, veil | 0xFFC47A);
        }
        float ly = head + 2;
        for (Type.Row r : rows) {
            Type.BODY.draw(ctx, r.text(), 11, ly, 9.2f, veil | 0xD8C8F0);
            ly += 11;
        }
        ctx.getMatrices().pop();
    }
}
