package ua.shadowself.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import ua.shadowself.Nameless;
import ua.shadowself.Omen;

import java.util.ArrayList;
import java.util.List;

/** Ніч без імен: підписи зникають з усього, а літери з них повільно злітають у небо. */
public final class Erase {
    private static final String LETTERS = "АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯ";
    /** Літера: звідки злетіла, яка вона, коли. */
    private record Letter(double x, double y, double z, int what, int seed, long born) {
    }

    private static final List<Letter> ALL = new ArrayList<>();
    /** Скільки підписів сховано з початку ночі й скільки літер у повітрі: для перевірки. */
    public static int hidden, flying;

    private Erase() {
    }

    static void init() {
        ItemTooltipCallback.EVENT.register((stack, ctx, type, lines) -> {
            if (!on() || lines.isEmpty()) return;
            lines.set(0, blank());
            hidden++;
        });
    }

    static void clear() {
        ALL.clear();
        hidden = flying = 0;
    }

    public static boolean on() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.world != null && Omen.NAMES.on(mc.world);
    }

    /** Чи сховати підпис над цією істотою. Той, хто вкрав ім'я, носить його на видноті. */
    public static boolean hides(Entity e) {
        if (e instanceof Nameless || !on()) return false;
        hidden++;
        return true;
    }

    /** Чи сховати все інше: таблички, назву речі в руці. */
    public static boolean hides() {
        if (!on()) return false;
        hidden++;
        return true;
    }

    public static Text blank() {
        return Text.literal("· · ·").withColor(0x6E6A80);
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null || mc.isPaused()) return;
        long now = mc.world.getTime();
        ALL.removeIf(l -> now - l.born > 130 || now < l.born);
        long age = Omen.NAMES.age(mc.world);
        if (age < 0) return;
        int n = age < 160 ? 3 : mc.world.random.nextInt(7) == 0 ? 1 : 0; // спершу злітають усі одразу, далі поодинці
        for (int i = 0; i < n && ALL.size() < 260; i++) {
            List<Entity> named = age < 160 && i == 0 ? mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(20), e -> e.hasCustomName() || e.isPlayer()) : List.of();
            double x, y, z;
            if (!named.isEmpty()) {
                Entity e = named.get(mc.world.random.nextInt(named.size()));
                x = e.getX() + (mc.world.random.nextDouble() - 0.5) * 0.8;
                y = e.getY() + e.getHeight() + 0.4;
                z = e.getZ() + (mc.world.random.nextDouble() - 0.5) * 0.8;
            } else {
                double a = mc.world.random.nextDouble() * MathHelper.TAU, r = 3 + Math.sqrt(mc.world.random.nextDouble()) * 17;
                x = mc.player.getX() + Math.cos(a) * r;
                z = mc.player.getZ() + Math.sin(a) * r;
                y = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
                if (Math.abs(y - mc.player.getY()) > 12) continue;
            }
            ALL.add(new Letter(x, y, z, mc.world.random.nextInt(LETTERS.length()), mc.world.random.nextInt(1000), now));
        }
    }

    static void render(WorldRenderContext ctx) {
        flying = ALL.size();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        TextRenderer font = mc.textRenderer;
        for (Letter l : ALL) {
            float t = mc.world.getTime() - l.born + delta, k = t / 130, a = MathHelper.clamp(Math.min(t / 12, (130 - t) / 45), 0, 1), size = 0.018f + 0.012f * Hide.hash(l.seed, 1, 3);
            if (a < 0.05f) continue;
            double swirl = t * 0.03 + l.seed, x = l.x + Math.sin(swirl) * 0.5 * k * 2 - cam.x, y = l.y + 0.1 + 9 * k * k + 2 * k - cam.y, z = l.z + Math.cos(swirl * 0.8) * 0.5 * k * 2 - cam.z;
            String s = LETTERS.substring(l.what, l.what + 1);
            m.push();
            m.translate(x, y, z);
            m.multiply(ctx.camera().getRotation());
            m.multiply(RotationAxis.POSITIVE_Z.rotation(0.6f * MathHelper.sin(t * 0.05f + l.seed)));
            m.multiply(RotationAxis.POSITIVE_Y.rotation(0.9f * MathHelper.sin(t * 0.07f + l.seed * 2)));
            m.scale(size, -size, size);
            int rgb = Brush.mixed(0xFFFFFF, 0x9FB2E8, 0.5f + 0.5f * MathHelper.sin(l.seed));
            font.draw(s, -font.getWidth(s) / 2f, -4, (int) (255 * a) << 24 | rgb, false, m.peek().getPositionMatrix(), ctx.consumers(), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            m.pop();
        }
    }
}
