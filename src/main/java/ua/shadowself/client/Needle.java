package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Vane;

/** Стрілка компаса, що показує на кривдника, і його ім'я, поки компас у руці. */
public final class Needle {
    private static Net.Grudge foe = new Net.Grudge("", 0, 0, 0, false);
    private static float shown, lastShown, angle, speed;
    private static long ticked;

    private Needle() {
    }

    static void init() {
        ModelPredicateProviderRegistry.register(Vane.ITEM, ShadowSelf.id("angle"), (stack, world, holder, seed) -> {
            Entity e = holder != null ? holder : stack.getHolder();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world == null || mc.player == null) return 0;
            if (e == null || e == mc.player) return angle;
            return MathHelper.floorMod((mc.world.getTime() % 720) / 720f * 7 + seed * 0.13f, 1);
        });
    }

    static void receive(Net.Grudge m) {
        foe = m;
    }

    static void clear() {
        foe = new Net.Grudge("", 0, 0, 0, false);
        shown = lastShown = angle = speed = 0;
    }

    /** На кого показує: для перевірки. */
    public static String name() {
        return foe.name();
    }

    /** Куди дивиться стрілка: 0 - уперед, 0.5 - назад. */
    public static float angle() {
        return angle;
    }

    /** Куди має дивитися. */
    public static float want(MinecraftClient mc) {
        if (foe.name().isEmpty() || !foe.here()) return MathHelper.floorMod(mc.world.getTime() * 0.037f, 1); // не знає: крутиться
        Vec3d to = new Vec3d(foe.x(), foe.y(), foe.z()).subtract(mc.player.getPos());
        return MathHelper.floorMod((float) (Math.toDegrees(Math.atan2(-to.x, to.z)) - mc.player.getYaw()) / 360f, 1);
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null || ticked == mc.world.getTime()) return;
        ticked = mc.world.getTime();
        float off = MathHelper.floorMod(want(mc) - angle + 0.5f, 1) - 0.5f;
        speed = (speed + off * 0.14f) * 0.78f; // важка: перелітає й вертається
        angle = MathHelper.floorMod(angle + speed, 1);
        boolean held = mc.player.getMainHandStack().isOf(Vane.ITEM) || mc.player.getOffHandStack().isOf(Vane.ITEM);
        lastShown = shown;
        shown += ((held && !foe.name().isEmpty() ? 1 : 0) - shown) * 0.2f;
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float k = MathHelper.lerp(delta, lastShown, shown);
        if (k < 0.05f || mc.player == null || mc.options.hudHidden) return;
        TextRenderer font = mc.textRenderer;
        int x = ctx.getScaledWindowWidth() / 2, y = ctx.getScaledWindowHeight() / 2 - 62, a = Math.max(8, (int) (255 * k));
        double far = new Vec3d(foe.x(), foe.y(), foe.z()).distanceTo(mc.player.getPos());
        Text who = Erase.on() ? Erase.blank() : Text.literal(foe.name()), where = foe.here() ? Text.translatable("hud.shadowself.vane", Math.round(far)) : Text.translatable("hud.shadowself.vane_far");
        ctx.drawText(font, who, x - font.getWidth(who) / 2, y, a << 24 | 0xFF9A8A, true);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y + 11, 0);
        ctx.getMatrices().scale(0.75f, 0.75f, 1);
        ctx.drawText(font, where, -font.getWidth(where) / 2, 0, a << 24 | 0xC9BCD8, true);
        ctx.getMatrices().pop();
        // Тонка дуга над прицілом: світліє там, куди йти
        for (int i = -12; i <= 12; i++) {
            float off = MathHelper.floorMod(angle + 0.5f, 1) - 0.5f, near = Math.max(0, 1 - Math.abs(MathHelper.clamp(off, -0.25f, 0.25f) * 48 - i) * 0.34f);
            int px = x + i * 3, py = y - 4 + Math.round(0.016f * i * i);
            ctx.fill(px, py, px + 2, py + 1, (int) (k * (50 + 205 * near)) << 24 | Brush.mixed(0x8A7AA8, 0xFF7A5A, near));
        }
    }
}
