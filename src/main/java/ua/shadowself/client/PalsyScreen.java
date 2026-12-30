package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Net;
import ua.shadowself.Palsy;
import ua.shadowself.mixin.PlayerSleepAccessor;

/** Сонний параліч очима того, хто лежить: повіки, що кліпають самі, і дві клавіші, які ще слухаються. */
public final class PalsyScreen extends Screen {
    private static int stage, ticks, part;
    private static float eased;
    private static Perspective before;
    private int side = -1, tapped;

    PalsyScreen() {
        super(Text.translatable("palsy.shadowself.title"));
    }

    static void receive(MinecraftClient mc, Net.Palsy m) {
        if (m.stage() == 0) {
            stage = 0;
            if (before != null) mc.options.setPerspective(before);
            before = null;
            if (mc.currentScreen instanceof PalsyScreen) mc.setScreen(null);
            return;
        }
        if (stage == 0) {
            before = mc.options.getPerspective();
            eased = 0;
        }
        if (m.stage() != stage || m.stage() < 3) ticks = m.stage() == 3 ? 0 : m.ticks();
        stage = m.stage();
        if (stage < 3) part = m.part();
        mc.options.setPerspective(Perspective.FIRST_PERSON);
        if (!(mc.currentScreen instanceof PalsyScreen)) mc.setScreen(new PalsyScreen());
    }

    static void clear() {
        stage = 0;
        before = null;
    }

    public static int stage() {
        return stage;
    }

    static void tick(MinecraftClient mc) {
        if (stage == 0) return;
        ticks++;
        eased += (part - eased) * 0.3f;
        ((PlayerSleepAccessor) mc.player).shadowself$sleepTimer(24); // щоб чорнота звичайного сну не заступила кімнати
        if (!mc.player.isSleeping()) receive(mc, new Net.Palsy(0, 0, 0));
    }

    /** Наскільки зімкнені повіки. */
    private static float lids(float t) {
        int walks = Palsy.BLINK * Palsy.STEPS;
        if (stage == 3) return 0;
        if (t >= walks) return 1 - ease((t - walks - 7) / 8);
        float at = t % Palsy.BLINK;
        return at >= 17 ? ease((at - 17) / 4) : t < Palsy.BLINK ? 1 - ease(t / 14) : 1 - ease(at / 4);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float frame) {
        if (client == null || client.player == null) return;
        float delta = client.getRenderTickCounter().getTickDelta(true), t = ticks + delta, time = client.player.age + delta, beat = 0.5f + 0.5f * MathHelper.sin(time * 0.48f);
        int edge = (int) (120 + 60 * beat) << 24 | 0x070310;
        ctx.fillGradient(0, 0, width, height / 3, edge, 0x00070310);
        ctx.fillGradient(0, height - height / 3, width, height, 0x00070310, edge);
        if (stage == 3) { // рідина заливає очі
            float k = ease(t / (Palsy.ENTERS - 4f));
            for (int i = 0; i < 9; i++) {
                float a = i * 2.4f, far = Math.max(width, height) * 0.62f * (1 - k);
                Shapes.ring(ctx, width / 2f + MathHelper.cos(a) * far, height / 2f + MathHelper.sin(a) * far * 0.7f, 0, Math.max(width, height) * 0.5f * k, 0xF2090414, 0xFF0B0518);
            }
            ctx.fill(0, 0, width, height, (int) (255 * k * k) << 24 | 0x07030F);
            return;
        }
        Blind.lids(ctx, width, height, lids(t), 0x030108);
        float cy = height - 74;
        Type.SLANT.centered(ctx, I18n.translate("palsy.shadowself.stuck"), width / 2f, cy - 14, 12, 0xFFCDBBE8);
        String[] keys = {client.options.leftKey.getBoundKeyLocalizedText().getString(), client.options.rightKey.getBoundKeyLocalizedText().getString()};
        for (int i = 0; i < 2; i++) {
            boolean want = side < 0 ? i == (int) (time / 6) % 2 : i != side, hit = !want && time - tapped < 4;
            float x = width / 2f + (i == 0 ? -34 : 34), s = hit ? 9 : 11;
            ctx.fill((int) (x - s), (int) (cy + 9 - s), (int) (x + s), (int) (cy + 9 + s), want ? 0xE05A34A8 : 0xB0201438);
            ctx.fill((int) (x - s), (int) (cy + 8 + s), (int) (x + s), (int) (cy + 9 + s), want ? 0xFFFFD98A : 0xFF4A3170);
            Type.HEAD.centered(ctx, keys[i], x, cy + 13, Type.HEAD.fit(keys[i], 12, s * 2 - 4), want ? 0xFFFFFFFF : 0xFF9A88B4);
        }
        ctx.draw();
        Shapes.ring(ctx, width / 2f, cy + 9, 9, 12, 0xC0201438);
        Shapes.arc(ctx, width / 2f, cy + 9, 9, 12, MathHelper.clamp(eased / 100, 0, 1), 0xFFFFD98A);
        ctx.draw();
    }

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (client == null || client.player == null) return true;
        int now = client.options.leftKey.matchesKey(key, scan) ? 0 : client.options.rightKey.matchesKey(key, scan) ? 1 : -1;
        if (key == GLFW.GLFW_KEY_ESCAPE) { // не до жартів: просто встати
            client.player.networkHandler.sendPacket(new ClientCommandC2SPacket(client.player, ClientCommandC2SPacket.Mode.STOP_SLEEPING));
            return true;
        }
        if (now >= 0 && now != side) {
            side = now;
            tapped = client.player.age;
            ShadowSelfClient.send(Net.WRIGGLE);
        }
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
