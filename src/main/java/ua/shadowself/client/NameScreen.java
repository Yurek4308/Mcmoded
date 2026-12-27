package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Як її назвати: рядок для імені, кілька підказаних імен і кнопка. */
public class NameScreen extends Screen {
    private static final int LONGEST = 20;

    private final List<String> hints = new ArrayList<>();
    private String name;
    private boolean sent;
    private final long since = Util.getMeasuringTimeMs();
    private float x, y;

    public NameScreen(String name) {
        super(Text.translatable("pup.shadowself.name"));
        this.name = name;
        List<String> all = new ArrayList<>(List.of(I18n.translate("pup.shadowself.names").split(", ")));
        Collections.shuffle(all);
        hints.addAll(all.subList(0, Math.min(6, all.size())));
    }

    private static final int W = 236, H = 146;

    @Override
    protected void init() {
        x = (width - W) / 2f;
        y = (height - H) / 2f + 14;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Де підказане імʼя: x, y, ширина. */
    private float[] chip(int i) {
        float wide = (W - 32) / 3f;
        return new float[]{x + 12 + (i % 3) * (wide + 4), y + 66 + i / 3 * 20, wide};
    }

    private boolean over(double mx, double my, float x0, float y0, float w, float h) {
        return mx >= x0 && mx < x0 + w && my >= y0 && my < y0 + h;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float a = MathHelper.clamp((Util.getMeasuringTimeMs() - since) / 260f, 0, 1), time = client == null || client.player == null ? 0 : client.player.age + delta;
        a = a * a * (3 - 2 * a);
        int veil = (int) (255 * a) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 10 * (1 - a), 0);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, x, y, W, H, time);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        Type.HEAD.shaded(ctx, title.getString(), x + 12, y + 20, 15, veil | 0xFFE9C4);
        Type.SLANT.draw(ctx, I18n.translate("pup.shadowself.name.about"), x + 12, y + 32, 9, veil | 0xBFA8E0);
        ctx.draw();
        // Рядок для імені
        ctx.fill(Math.round(x + 12), Math.round(y + 40), Math.round(x + W - 12), Math.round(y + 58), (int) (150 * a) << 24 | 0x05030C);
        ctx.fill(Math.round(x + 12), Math.round(y + 57), Math.round(x + W - 12), Math.round(y + 58), veil | 0xA070E0);
        float size = Type.HEAD.fit(name.isEmpty() ? " " : name, 13, W - 40), wide = Type.HEAD.width(name, size);
        if (!name.isEmpty()) Type.HEAD.draw(ctx, name, x + 17, y + 53, size, veil | 0xFFFFFF);
        ctx.draw();
        if (Util.getMeasuringTimeMs() / 500 % 2 == 0) ctx.fill(Math.round(x + 18 + wide), Math.round(y + 43), Math.round(x + 19 + wide), Math.round(y + 55), veil | 0xFFD98A);
        for (int i = 0; i < hints.size(); i++) {
            float[] c = chip(i);
            boolean on = over(mouseX, mouseY, c[0], c[1], c[2], 16);
            ctx.fill(Math.round(c[0]), Math.round(c[1]), Math.round(c[0] + c[2]), Math.round(c[1] + 16), (int) ((on ? 150 : 90) * a) << 24 | (on ? 0x5A3A98 : 0x2A1C48));
            Type.BODY.centered(ctx, hints.get(i), c[0] + c[2] / 2, c[1] + 11.4f, Type.BODY.fit(hints.get(i), 10, c[2] - 6), veil | (on ? 0xFFF2D8 : 0xD8C8F0));
            ctx.draw();
        }
        boolean ok = !name.isBlank(), on = ok && over(mouseX, mouseY, x + 12, y + 112, W - 24, 22);
        ctx.fill(Math.round(x + 12), Math.round(y + 112), Math.round(x + W - 12), Math.round(y + 134), (int) ((on ? 210 : ok ? 150 : 60) * a) << 24 | (on ? 0x7A4CC8 : 0x4A2E88));
        Type.HEAD.centered(ctx, I18n.translate("pup.shadowself.name.done"), x + W / 2f, y + 126.5f, 11.5f, veil | (ok ? 0xFFE9C4 : 0x8A7AA8));
        ctx.getMatrices().pop();
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (name.length() >= LONGEST || c < 32 || c == 127 || c == '§' || c == ' ' && name.isEmpty()) return false;
        name += c;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!name.isEmpty()) name = hasControlDown() ? "" : name.substring(0, name.length() - 1);
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !name.isBlank()) {
            close();
            return true;
        }
        if (isPaste(key)) {
            for (char c : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) charTyped(c, 0);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < hints.size(); i++) {
            float[] c = chip(i);
            if (!over(mx, my, c[0], c[1], c[2], 16)) continue;
            name = hints.get(i);
            click();
            return true;
        }
        if (!name.isBlank() && over(mx, my, x + 12, y + 112, W - 24, 22)) {
            click();
            close();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void click() {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(ModSounds.BARK, 1.7f, 0.5f));
    }

    /** Закрив без імені - зватиметься Цуценям, поки не дадуть бирку. */
    @Override
    public void close() {
        if (!sent) {
            sent = true;
            ClientPlayNetworking.send(new Net.Naming(name.trim()));
        }
        super.close();
    }

    /** Для плівок і перевірки. */
    public void test(String s) {
        name = s;
    }
}
