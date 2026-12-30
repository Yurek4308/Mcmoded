package ua.shadowself.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Echoes;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/** Хор чужих голосів: коротко натиснув - озвався останнім, потримав - колесо, і говорить той, на кому відпустив. */
public final class Choir extends Screen {
    private static final Echoes.Voice[] ALL = Echoes.Voice.values();
    private static KeyBinding key;
    private static int known, last, held;
    private final Map<Echoes.Voice, LivingEntity> bodies = new HashMap<>();
    private float open;
    private int over = -1;

    static void bind() {
        key = ShadowSelfClient.key("voice", GLFW.GLFW_KEY_H);
    }

    /** Клавіша, яка належить обличчю тіні: просто - голос, навприсядки - очі. */
    static String eyes() {
        return Text.keybind("key.sneak").getString() + "+" + Text.keybind("key.shadowself.voice").getString();
    }

    static void receive(Net.Choir m) {
        known = m.known();
        last = m.last();
    }

    static void clear() {
        known = last = 0;
    }

    public static int known() {
        return known;
    }

    static void tick(MinecraftClient mc) {
        boolean down = key.isPressed() && mc.currentScreen == null;
        while (key.wasPressed()) {
            if (mc.options.sneakKey.isPressed()) ShadowSelfClient.send(Net.SIGHT); // навприсядки та сама клавіша розплющує очі тіні
            else if (held == 0) held = 1;
        }
        if (held == 0) return;
        if (down) {
            if (++held > 6) {
                held = 0;
                mc.setScreen(new Choir());
            }
        } else {
            held = 0;
            if (mc.currentScreen == null) ClientPlayNetworking.send(new Net.Speak(-1));
        }
    }

    public Choir() {
        super(Text.translatable("choir.shadowself.title"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private float far() {
        return Math.min(96, Math.min(width, height) * 0.36f);
    }

    private float[] spot(int i) {
        double a = -Math.PI / 2 + i * Math.PI * 2 / ALL.length;
        return new float[]{width / 2f + (float) Math.cos(a) * far() * 1.12f, height / 2f + (float) Math.sin(a) * far()};
    }

    private int at(double mx, double my) {
        double dx = mx - width / 2f, dy = my - height / 2f;
        if (dx * dx + dy * dy < 20 * 20) return -1;
        return Math.floorMod((int) Math.round((Math.atan2(dy / far(), dx / (far() * 1.12f)) + Math.PI / 2) / (Math.PI * 2 / ALL.length)), ALL.length);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float frame) {
        open = Math.min(1, open + 0.16f);
        float a = open * open * (3 - 2 * open), time = client == null || client.player == null ? 0 : client.player.age + client.getRenderTickCounter().getTickDelta(true), cx = width / 2f, cy = height / 2f;
        ctx.fillGradient(0, 0, width, height, (int) (120 * a) << 24 | 0x0A0516, (int) (165 * a) << 24 | 0x0A0516);
        ctx.draw();
        over = at(mx, my);
        int veil = MathHelper.clamp((int) (255 * a), 4, 255) << 24;
        Shapes.ring(ctx, cx, cy, far() * 0.42f, far() * 0.42f + 1.2f, 0x808A5CE0);
        for (int i = 0; i < ALL.length; i++) {
            Echoes.Voice v = ALL[i];
            float[] s = spot(i);
            float x = cx + (s[0] - cx) * a, y = cy + (s[1] - cy) * a, r = i == over ? 20 : 16.5f;
            boolean knows = v.in(known);
            Shapes.ring(ctx, x, y, 0, r, knows ? i == over ? 0xE0563A94 : 0xB02E1C54 : 0x90160E26, knows ? i == over ? 0xE0301C5C : 0xB0180E30 : 0x90100A1C);
            Shapes.ring(ctx, x, y, r, r + (i == last ? 2.2f : 1.2f), i == over && knows ? 0xFFFFE3A0 : i == last && knows ? 0xFFB98CFF : knows ? 0xC07A58B8 : 0x80403058);
            if (i == over && knows) { // від обраного розходяться кола
                for (int k = 0; k < 3; k++) {
                    float u = (time * 0.04f + k / 3f) % 1;
                    Shapes.ring(ctx, x, y, r + 14 * u, r + 14 * u + 1, (int) (170 * (1 - u)) << 24 | 0xFFE3A0);
                }
            }
            face(ctx, v, x, y, r, knows, i == over ? time * 0.06f : 0.5f);
        }
        ctx.draw();
        Type.HEAD.centered(ctx, title.getString(), cx, cy - far() - 30, 13, veil | 0xFFE9C4);
        if (over >= 0) {
            Echoes.Voice v = ALL[over];
            boolean knows = v.in(known);
            Type.HEAD.centered(ctx, knows ? I18n.translate("echo.shadowself." + v.id()) : v.who.getName().getString(), cx, cy - 1, 12, veil | (knows ? 0xFFF3D8 : 0x9A88B4));
            String line = knows ? I18n.translate("echo.shadowself." + v.id() + ".does") : I18n.translate(v == Echoes.Voice.CREEPER ? "choir.shadowself.creeper" : "choir.shadowself.learn");
            java.util.List<String> rows = rows(line, far() * 1.15f);
            for (int i = 0; i < rows.size(); i++) Type.SLANT.centered(ctx, rows.get(i), cx, cy + 12 + i * 10, 9.5f, veil | (knows ? 0xCDB6F2 : 0x8A78A8));
        } else Type.SLANT.centered(ctx, Integer.bitCount(known) + " / " + ALL.length, cx, cy + 3, 11, veil | 0xBFA8E0);
        ctx.draw();
    }

    private static java.util.List<String> rows(String text, float room) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!row.isEmpty() && Type.SLANT.width(row + " " + word, 9.5f) > room) {
                out.add(row.toString());
                row.setLength(0);
            }
            row.append(row.isEmpty() ? "" : " ").append(word);
        }
        out.add(row.toString());
        return out;
    }

    private void face(DrawContext ctx, Echoes.Voice v, float x, float y, float r, boolean knows, float turn) {
        LivingEntity e = bodies.computeIfAbsent(v, k -> Mask.make(k.who));
        if (e == null) return;
        float big = Math.max(e.getType().getDimensions().height(), e.getType().getDimensions().width() * 1.15f), dx = MathHelper.sin(turn) * 40;
        ctx.draw();
        if (knows) ctx.setShaderColor(0.72f, 0.56f, 1, 1);
        else ctx.setShaderColor(0.12f, 0.08f, 0.18f, 1);
        try {
            InventoryScreen.drawEntity(ctx, Math.round(x - r), Math.round(y - r), Math.round(x + r), Math.round(y + r), Math.max(3, Math.round(r * 1.35f / Math.max(0.7f, big))), 0.0625f, x + dx, y - 6, e);
        } catch (RuntimeException ex) {
            bodies.put(v, null);
        }
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
    }

    private void speak() {
        if (over >= 0 && ALL[over].in(known)) {
            last = over;
            ClientPlayNetworking.send(new Net.Speak(over));
        }
        close();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        over = at(mx, my);
        speak();
        return true;
    }

    /** Відпустив клавішу - вибір зроблено. */
    @Override
    public boolean keyReleased(int code, int scan, int mods) {
        if (KeyBindingHelper.getBoundKeyOf(key).getCode() == code) {
            speak();
            return true;
        }
        return super.keyReleased(code, scan, mods);
    }
}
