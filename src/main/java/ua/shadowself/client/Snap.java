package ua.shadowself.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.Window;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;
import ua.shadowself.Saga;
import ua.shadowself.mixin.client.MinecraftClientInvoker;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Знімає мить для літопису: один зайвий кадр, намальований осторонь від екрана камерою, яку сама собі й шукає.
 * Гравець нічого не помічає, а знімок іде до {@link InkWash}.
 */
public final class Snap {
    private static final int W = InkWash.W * 2, H = InkWash.H * 2;

    /** left - скільки тіків ще чекати й скільки разів уже перезнімали. */
    private record Wish(Saga.Entry page, Vec3d focus, boolean two, int[] left) {
    }

    private static final Deque<Wish> WISHES = new ArrayDeque<>();
    /** Око камери, поки знімається: x, y, z, поворот, нахил. */
    private static double[] eye;
    private static String last = "";
    /** Чи було сховано панелі до знімка; null - знімка з екрана зараз немає. */
    private static Boolean hud;
    private static int taken;

    private Snap() {
    }

    public static double[] eye() {
        return eye;
    }

    /** Скільки знято відколи зайшов у світ: для перевірки в грі. */
    public static int taken() {
        return taken;
    }

    static void clear() {
        WISHES.clear();
        taken = 0;
        if (hud != null) MinecraftClient.getInstance().options.hudHidden = hud;
        hud = null;
    }

    static void ask(Saga.Entry page, Vec3d focus, boolean two) {
        Saga.Deed d = page.kind();
        // Полеглий має встигнути впасти, а решта - бодай домалюватися в новому місці
        int wait = d == Saga.Deed.DEATH || d == Saga.Deed.DEATHS ? 11 : d == Saga.Deed.NETHER || d == Saga.Deed.END ? 30 : d == Saga.Deed.MOMENT ? 4 : 2;
        WISHES.add(new Wish(page, focus, two, new int[]{wait, 0}));
    }

    static void tick(MinecraftClient client) {
        Wish w = WISHES.peek();
        if (w == null || client.world == null || client.player == null || --w.left[0] > 0) return;
        boolean shaders = FabricLoader.getInstance().isModLoaded("iris");
        if (shaders && hud == null) { // шейдерний світ знімаємо просто з екрана: на мить сховати все зайве
            hud = client.options.hudHidden;
            client.options.hudHidden = true;
            w.left[0] = 2;
            return;
        }
        WISHES.poll();
        shoot(client, w);
        if (hud != null) client.options.hudHidden = hud;
        hud = null;
    }

    private static void shoot(MinecraftClient client, Wish w) {
        Saga.Deed d = w.page.kind();
        int tone = d == null ? 0x9080C0 : d.tone, seed = w.page.id() * 7 + 11;
        try {
            int[] rgb = new int[W * H];
            float[] depth = null;
            if (FabricLoader.getInstance().isModLoaded("iris") || !apart(client, w, rgb, depth = new float[W * H])) {
                depth = null; // шейдери малюють світ по-своєму: беремо просто те, що на екрані
                screen(client, rgb);
            }
            // Землю, на яку гравець ще не дивився, гра досі не збудувала: зазирнули - хай добудує, і знімаємо ще раз
            boolean still = d == null || d.shot != Saga.Shot.FALLEN && !w.two;
            if (depth != null && still && (!client.worldRenderer.isTerrainRenderComplete() || d != Saga.Deed.ECLIPSE && bare(depth)) && w.left[1]++ < 7) {
                w.left[0] = 4;
                WISHES.addFirst(w);
                return;
            }
            taken++;
            if (FabricLoader.getInstance().isModLoaded("shadowself_smoke")) proof(client, rgb, w);
            float[] far = depth;
            Thread t = new Thread(() -> {
                try {
                    int[] art = InkWash.paint(rgb, far, tone, seed);
                    client.execute(() -> Album.put(w.page, art));
                } catch (RuntimeException e) {
                    LoggerFactory.getLogger("shadowself").warn("The ink has spilled", e);
                    client.execute(() -> Album.put(w.page, null));
                }
            }, "shadowself-ink");
            t.setDaemon(true);
            t.start();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("shadowself").warn("No picture for {}", w.page.deed(), e);
            Album.put(w.page, null);
        }
    }

    /** Під ногами саме небо: світ іще не намальовано. */
    private static boolean bare(float[] depth) {
        int sky = 0, from = W * (H - H / 8);
        for (int i = from; i < depth.length; i += 7) if (depth[i] >= 399) sky++;
        return sky > (depth.length - from) / 7 / 2;
    }

    /** Лише в перевірці: сам знімок, доки його не вкрила туш. */
    private static void proof(MinecraftClient client, int[] rgb, Wish w) {
        try (NativeImage im = new NativeImage(W, H, false)) {
            for (int i = 0; i < rgb.length; i++) im.setColor(i % W, i / W, 0xFF000000 | (rgb[i] & 255) << 16 | rgb[i] & 0xFF00 | rgb[i] >> 16 & 255);
            java.nio.file.Path at = client.runDirectory.toPath().resolve("screenshots");
            java.nio.file.Files.createDirectories(at);
            im.writeTo(at.resolve("900-raw-" + w.page.id() + "-" + w.page.deed() + ".png"));
            LoggerFactory.getLogger("shadowself-smoke").info("SMOKE snap {}: hero {} eye {} pose {}", w.page.deed(), client.player.getPos(), last, client.player.getPose());
        } catch (java.io.IOException e) {
            LoggerFactory.getLogger("shadowself").warn("No proof", e);
        }
    }

    /** Окремий кадр: високе полотно, вузький кут, камера збоку від героя. */
    private static boolean apart(MinecraftClient client, Wish w, int[] rgb, float[] depth) {
        ClientPlayerEntity p = client.player;
        Window win = client.getWindow();
        Framebuffer screen = client.getFramebuffer(), canvas = new SimpleFramebuffer(W, H, true, MinecraftClient.IS_SYSTEM_MAC);
        Perspective seen = client.options.getPerspective();
        int width = win.getFramebufferWidth(), height = win.getFramebufferHeight(), fov = client.options.getFov().getValue();
        boolean hidden = client.options.hudHidden;
        try {
            eye = place(client, p, w);
            last = java.util.Arrays.toString(eye);
            canvas.setClearColor(0, 0, 0, 0);
            ((MinecraftClientInvoker) client).shadowself$canvas(canvas);
            win.setFramebufferWidth(W);
            win.setFramebufferHeight(H);
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            client.options.getFov().setValue(w.page.kind() != null && w.page.kind().shot == Saga.Shot.VISTA ? 62 : 52);
            client.options.hudHidden = true;
            client.gameRenderer.setRenderHand(false); // заради руки гра стирає глибину, а вона потрібна контурам
            client.worldRenderer.onResized(W, H); // бо полотно для обведення істот інакше перемкне розмір кадру посеред малювання
            canvas.beginWrite(true);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            client.gameRenderer.renderWorld(client.getRenderTickCounter());
            read(canvas, rgb, depth, client.options.getClampedViewDistance() * 64f);
            return true;
        } finally {
            eye = null;
            ((MinecraftClientInvoker) client).shadowself$canvas(screen);
            win.setFramebufferWidth(width);
            win.setFramebufferHeight(height);
            client.options.setPerspective(seen);
            client.options.getFov().setValue(fov);
            client.options.hudHidden = hidden;
            client.gameRenderer.setRenderHand(true);
            client.worldRenderer.onResized(width, height);
            canvas.delete();
            screen.beginWrite(true);
            client.worldRenderer.scheduleTerrainUpdate();
        }
    }

    private static void read(Framebuffer canvas, int[] rgb, float[] depth, float far) {
        try (NativeImage shot = ScreenshotRecorder.takeScreenshot(canvas)) {
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int c = shot.getColor(x, y); // ABGR
                rgb[y * W + x] = (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255;
            }
        }
        FloatBuffer z = MemoryUtil.memAllocFloat(W * H);
        try {
            GlStateManager._bindTexture(canvas.getDepthAttachment());
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, z);
            float near = 0.05f;
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                float n = z.get((H - 1 - y) * W + x) * 2 - 1;
                depth[y * W + x] = n > 0.99999f ? 400 : Math.min(370, 2 * near * far / (far + near - n * (far - near))); // 400 - небо
            }
        } finally {
            MemoryUtil.memFree(z);
        }
    }

    /** Те, що просто зараз на екрані, обрізане до висоти картини. */
    private static void screen(MinecraftClient client, int[] rgb) {
        try (NativeImage shot = ScreenshotRecorder.takeScreenshot(client.getFramebuffer())) {
            float k = Math.min(shot.getWidth() / (float) W, shot.getHeight() / (float) H), x0 = (shot.getWidth() - W * k) / 2, y0 = (shot.getHeight() - H * k) / 2;
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int c = shot.getColor(Math.min(shot.getWidth() - 1, (int) (x0 + x * k)), Math.min(shot.getHeight() - 1, (int) (y0 + y * k)));
                rgb[y * W + x] = (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255;
            }
        }
    }

    // ---- Де стати ----

    /** Пробує кілька місць і бере те, звідки героя видно й де ніщо не затуляє. */
    private static double[] place(MinecraftClient client, ClientPlayerEntity p, Wish w) {
        Saga.Shot shot = w.page.kind() == null ? Saga.Shot.HERO : w.page.kind().shot;
        float delta = client.getRenderTickCounter().getTickDelta(true);
        Vec3d at = p.getLerpedPos(delta), body = at.add(0, shot == Saga.Shot.FALLEN ? 0.35 : p.getHeight() * 0.62, 0), aim = body;
        float face = p.getYaw(delta);
        if (w.page.kind() == Saga.Deed.ECLIPSE) { // герой унизу, а над ним чорне сонце
            float sun = client.world.getSkyAngle(delta) * 360, high = sun > 180 ? sun - 270 : 90 - sun;
            float yaw = sun > 180 ? -90 : 90, up = MathHelper.clamp(high - 15, 6, 34);
            for (int side = 0; side < 5; side++) { // трохи збоку, якщо позаду стіна
                float turn = yaw + (side % 2 == 0 ? 1 : -1) * (side + 1) / 2 * 14 + 9;
                Vec3d from = body.subtract(Vec3d.fromPolar(0, turn).multiply(3.1)).add(0, side == 4 ? 0.5 : -0.62, 0); // майже від землі, щоб герой виріс до неба
                if (side < 4 && client.world.raycast(new RaycastContext(body, from, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p)).getType() != HitResult.Type.MISS) continue;
                return new double[]{from.x, from.y, from.z, yaw + (turn - yaw) * 0.4, -up};
            }
        }
        boolean two = w.two && w.focus.squaredDistanceTo(at) < 26 * 26;
        if (two) {
            Vec3d to = w.focus.subtract(at);
            face = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            aim = body.lerp(w.focus, 0.42);
        } else if (shot == Saga.Shot.FOE) shot = Saga.Shot.HERO;
        double span = two ? Math.min(9, w.focus.distanceTo(at)) : 0, best = -1e9;
        double[] eye = null;
        double[] turns = two ? new double[]{152, -152, 128, -128, 100, -100, 62, -62, 0} : shot == Saga.Shot.VISTA ? new double[]{164, -164, 150, -150, 180, 128, -128} : new double[]{34, -34, 14, -14, 58, -58, 90, -90, 180};
        double[] lifts = shot == Saga.Shot.FALLEN ? new double[]{2.6, 1.8, 3.4} : shot == Saga.Shot.VISTA ? new double[]{1.5, 0.8, 2.3} : new double[]{-0.25, 0.4, 1.1};
        double far = shot == Saga.Shot.FALLEN ? 2.6 : shot == Saga.Shot.VISTA ? 5.2 : 3.7;
        for (double turn : turns) for (double lift : lifts) {
            Vec3d side = Vec3d.fromPolar(0, (float) (face + turn)), from = (two ? body : aim).add(side.multiply(far + span * 0.45)).add(0, lift + span * 0.10, 0);
            HitResult hit = client.world.raycast(new RaycastContext(body, from, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p));
            double free = hit.getType() == HitResult.Type.MISS ? 1 : hit.getPos().distanceTo(body) / from.distanceTo(body);
            Vec3d stand = body.lerp(from, Math.max(0.12, free * (free < 1 ? 0.86 : 1)));
            Vec3d look = shot == Saga.Shot.VISTA && !two ? body.add(Vec3d.fromPolar(0, face).multiply(9)).add(0, 0.3 + 0.9 * (1.5 - lift), 0) : aim.add(0, two ? 0.1 : 0.12, 0);
            double open = shot == Saga.Shot.VISTA ? Math.min(1, client.world.raycast(new RaycastContext(stand, stand.add(look.subtract(stand).normalize().multiply(40)), RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p)).getPos().distanceTo(stand) / 40) : 0;
            double score = free * 3 + open * 1.5 - Math.abs(turn - turns[0]) * 0.0016 - Math.abs(lift - lifts[0]) * 0.18;
            if (two) { // і ворога має бути видно
                HitResult foe = client.world.raycast(new RaycastContext(stand, w.focus, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, p));
                if (foe.getType() != HitResult.Type.MISS && foe.getPos().distanceTo(w.focus) > 1.5) score -= 1.2;
            }
            if (score <= best) continue;
            best = score;
            Vec3d v = look.subtract(stand);
            eye = new double[]{stand.x, stand.y, stand.z, Math.toDegrees(Math.atan2(-v.x, v.z)), MathHelper.clamp(-Math.toDegrees(Math.atan2(v.y, v.horizontalLength())), -89, 89)};
        }
        return eye;
    }
}
