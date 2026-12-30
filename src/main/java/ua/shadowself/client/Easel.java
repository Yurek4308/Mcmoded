package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Картина зсередини. Полотно вицвіле, наче на ньому лишилася сама тінь; кожна зібрана барва хвилею вертає свій колір.
 * Рівень рахує {@link Etude}, а тут він оживає: полотно хвилюється, риси пружинять, чорнило стікає рамою.
 */
public final class Easel extends Screen {
    private static final Identifier CANVAS = ShadowSelf.id("dynamic/easel");
    /** Що діється в якій картині; решті припадає за назвою. */
    private static final Map<String, Etude.Rule> RULES = Map.ofEntries(
            Map.entry("kebab", Etude.Rule.CALM), Map.entry("aztec", Etude.Rule.CALM), Map.entry("alban", Etude.Rule.CALM), Map.entry("aztec2", Etude.Rule.BLINK), Map.entry("bomb", Etude.Rule.FIRE),
            Map.entry("plant", Etude.Rule.CALM), Map.entry("wasteland", Etude.Rule.WIND), Map.entry("pool", Etude.Rule.SWIM), Map.entry("courbet", Etude.Rule.CALM), Map.entry("sea", Etude.Rule.TIDE),
            Map.entry("sunset", Etude.Rule.DARK), Map.entry("creebet", Etude.Rule.WATCH), Map.entry("wanderer", Etude.Rule.WIND), Map.entry("graham", Etude.Rule.ECHO), Map.entry("match", Etude.Rule.FIRE),
            Map.entry("bust", Etude.Rule.WATCH), Map.entry("stage", Etude.Rule.BLINK), Map.entry("void", Etude.Rule.FLOAT), Map.entry("skull_and_roses", Etude.Rule.DRIP), Map.entry("wither", Etude.Rule.ROLL),
            Map.entry("fighters", Etude.Rule.ECHO), Map.entry("pointer", Etude.Rule.ROLL), Map.entry("pigscene", Etude.Rule.BLINK), Map.entry("burning_skull", Etude.Rule.FIRE), Map.entry("skeleton", Etude.Rule.DARK),
            Map.entry("donkey_kong", Etude.Rule.ROLL), Map.entry("earth", Etude.Rule.ROLL), Map.entry("wind", Etude.Rule.WIND), Map.entry("water", Etude.Rule.SWIM), Map.entry("fire", Etude.Rule.FIRE),
            Map.entry("baroque", Etude.Rule.DRIP), Map.entry("humble", Etude.Rule.CALM), Map.entry("meditative", Etude.Rule.FLOAT), Map.entry("prairie_ride", Etude.Rule.WIND), Map.entry("unpacked", Etude.Rule.ROLL),
            Map.entry("backyard", Etude.Rule.CALM), Map.entry("bouquet", Etude.Rule.DRIP), Map.entry("cavebird", Etude.Rule.DARK), Map.entry("changing", Etude.Rule.BLINK), Map.entry("cotan", Etude.Rule.WATCH),
            Map.entry("endboss", Etude.Rule.FLOAT), Map.entry("fern", Etude.Rule.CALM), Map.entry("finding", Etude.Rule.ECHO), Map.entry("lowmist", Etude.Rule.TIDE), Map.entry("orb", Etude.Rule.WATCH),
            Map.entry("owlemons", Etude.Rule.DRIP), Map.entry("passage", Etude.Rule.ECHO), Map.entry("pond", Etude.Rule.SWIM), Map.entry("sunflowers", Etude.Rule.CALM), Map.entry("tides", Etude.Rule.TIDE));

    /** Для перевірки: грає сама. */
    public static boolean pilot;
    private static Easel now;

    private final Net.Easel info;
    private final Etude game;
    private final NativeImage bright;
    private final NativeImageBackedTexture cloth;
    private final int pw, ph;
    private final Etude.Keys keys = new Etude.Keys();
    /** Хвилі на полотні: де, відколи, наскільки сильні. */
    private final List<float[]> waves = new ArrayList<>();
    private final List<float[]> specks = new ArrayList<>();
    private final java.util.Random random = new java.util.Random();
    private int ticks, landed, jumped, hit, steps;
    private float last = -1, spare, over = -1, dirty = -1, seenEye;
    private boolean left;
    private float x0, y0, k;

    // ---- Вхід ----

    static void receive(Net.Easel m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (m.wide() == 0) {
            if (mc.currentScreen instanceof Easel e) {
                e.left = true;
                mc.setScreen(null);
            }
            return;
        }
        Identifier file = Identifier.of(m.art().getNamespace(), "textures/painting/" + m.art().getPath() + ".png");
        try (InputStream in = mc.getResourceManager().getResourceOrThrow(file).getInputStream()) {
            mc.setScreen(new Easel(m, NativeImage.read(in)));
        } catch (Exception ex) { // картини без малюнка не буває, але чужий пакет ресурсів уміє все
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("No canvas for {}", m.id(), ex);
            ClientPlayNetworking.send(new Net.Leave(false, 0));
        }
    }

    /** Що зараз на полотні: для перевірки в грі. */
    public static String state() {
        Easel e = now;
        return e == null ? "none" : e.game.rule + " " + e.game.got + "/" + e.game.hues.length + " falls " + e.game.falls + " time " + (int) e.game.time + (e.game.won ? " won" : "");
    }

    /** Для перевірки: сама проходить картину наперед, без екрана. Повертає правило, скільки барв, падінь, секунд і чи пройшла. */
    public static String rehearse(String id, Identifier art, int wide, int high) {
        Identifier file = Identifier.of(art.getNamespace(), "textures/painting/" + art.getPath() + ".png");
        try (InputStream in = MinecraftClient.getInstance().getResourceManager().getResourceOrThrow(file).getInputStream(); NativeImage image = NativeImage.read(in)) {
            Etude e = etude(id, image, wide, high);
            float t = 0;
            while (!e.won && t < 150) {
                e.step(e.solve());
                t += Etude.STEP;
            }
            return e.rule + " " + wide + "x" + high + " hues " + e.got + "/" + e.hues.length + " ledges " + e.ledges.size() + " falls " + e.falls + " time " + (int) t + (e.won ? " won" : " lost");
        } catch (Exception ex) {
            return "broken " + ex;
        }
    }

    static Etude etude(String id, NativeImage image, int wide, int high) {
        int w = wide * 16, h = high * 16;
        int[] rgb = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int xa = x * image.getWidth() / w, xb = Math.max(xa + 1, (x + 1) * image.getWidth() / w), ya = y * image.getHeight() / h, yb = Math.max(ya + 1, (y + 1) * image.getHeight() / h), r = 0, g = 0, b = 0, n = 0;
            for (int q = ya; q < yb; q++) for (int p = xa; p < xb; p++) {
                int c = image.getColor(p, q); // гра тримає ABGR
                r += c & 255;
                g += c >> 8 & 255;
                b += c >> 16 & 255;
                n++;
            }
            rgb[y * w + x] = r / n << 16 | g / n << 8 | b / n;
        }
        String name = id.substring(id.indexOf(':') + 1);
        Etude.Rule rule = RULES.get(name);
        if (rule == null || !id.startsWith("minecraft:")) rule = Etude.Rule.values()[Math.floorMod(id.hashCode(), Etude.Rule.values().length)];
        return new Etude(rgb, w, h, id.hashCode() * 31L + 7, rule);
    }

    private Easel(Net.Easel m, NativeImage image) {
        super(Text.translatable("painting." + m.id().replace(':', '.') + ".title"));
        info = m;
        bright = image;
        pw = image.getWidth();
        ph = image.getHeight();
        game = etude(m.id(), image, m.wide(), m.high());
        cloth = new NativeImageBackedTexture(pw, ph, false);
        MinecraftClient.getInstance().getTextureManager().registerTexture(CANVAS, cloth);
        dye();
        now = this;
        wave(game.x, game.y - game.tall * 0.4f, 1.3f);
        sound(ModSounds.SPLAT, 0.8f, 0.7f);
    }

    @Override
    protected void init() {
        float room = Math.min((width - 60f) / game.w, (height - 78f) / game.h);
        k = Math.max(1, room);
        x0 = (width - game.w * k) / 2;
        y0 = (height - 30 - game.h * k) / 2 + 2;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void applyBlur(float delta) {
    }

    @Override
    public void removed() {
        if (!left) {
            left = true;
            ClientPlayNetworking.send(new Net.Leave(game.won, game.falls));
        }
        bright.close();
        MinecraftClient.getInstance().getTextureManager().destroyTexture(CANVAS);
        if (now == this) now = null;
        super.removed();
    }

    @Override
    public void tick() {
        ticks++;
        if (over > 3.4f && client != null && client.currentScreen == this) close(); // не посеред кадру: полотно ще малюється
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (code == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(code, scan, mods);
        if (over > 0.8f) close();
        return true;
    }

    // ---- Звук, хвилі, бризки ----

    private static void sound(SoundEvent s, float pitch, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(s, pitch, volume));
    }

    private void wave(float x, float y, float power) {
        if (waves.size() > 7) waves.remove(0);
        waves.add(new float[]{x, y, game.time, power});
    }

    private void splash(float x, float y, int n, int color, float speed) {
        for (int i = 0; i < n && specks.size() < 260; i++) {
            float a = random.nextFloat() * MathHelper.TAU, v = speed * (0.3f + 0.7f * random.nextFloat()) * game.tall;
            specks.add(new float[]{x, y, MathHelper.cos(a) * v, MathHelper.sin(a) * v - speed * game.tall * 0.8f, 0.5f + 0.5f * random.nextFloat(), color, game.tall * (0.035f + 0.05f * random.nextFloat())});
        }
    }

    private boolean held(KeyBinding b, int other) {
        long w = client.getWindow().getHandle();
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(b);
        return key.getCategory() == InputUtil.Type.KEYSYM && key.getCode() > 0 && InputUtil.isKeyPressed(w, key.getCode()) || InputUtil.isKeyPressed(w, other);
    }

    private void advance(float dt) {
        spare = Math.min(0.12f, spare + dt);
        while (spare >= Etude.STEP) {
            spare -= Etude.STEP;
            Etude.Keys q = keys;
            if (pilot) q = game.solve();
            else {
                keys.x = (held(client.options.rightKey, GLFW.GLFW_KEY_RIGHT) ? 1 : 0) - (held(client.options.leftKey, GLFW.GLFW_KEY_LEFT) ? 1 : 0);
                keys.y = (held(client.options.backKey, GLFW.GLFW_KEY_DOWN) ? 1 : 0) - (held(client.options.forwardKey, GLFW.GLFW_KEY_UP) ? 1 : 0);
                keys.jump = held(client.options.jumpKey, GLFW.GLFW_KEY_UP) || game.rule != Etude.Rule.SWIM && held(client.options.forwardKey, GLFW.GLFW_KEY_W);
                keys.down = held(client.options.backKey, GLFW.GLFW_KEY_DOWN) || held(client.options.sneakKey, GLFW.GLFW_KEY_DOWN);
            }
            int got = game.got;
            boolean won = game.won;
            game.step(q);
            if (game.jumped != jumped) {
                jumped = game.jumped;
                sound(ModSounds.STEP, 1.25f, 0.35f);
                wave(game.x, game.y, 0.35f);
            }
            if (game.landed != landed) {
                landed = game.landed;
                sound(ModSounds.STEP, 0.9f, 0.4f);
                wave(game.x, game.y, 0.5f);
                splash(game.x, game.y, 4, 0xFF1B1030, 1.6f);
            }
            if (game.hit != hit) {
                hit = game.hit;
                sound(ModSounds.SPLAT, 0.8f, 0.9f);
                wave(game.x, game.y - game.tall * 0.4f, 1.1f);
                splash(game.x, game.y - game.tall * 0.4f, 34, 0xFF160C28, 4.2f);
            }
            if (game.got != got) {
                Etude.Hue d = game.hues[game.picked];
                sound(ModSounds.CHIME, (float) Math.pow(2, new int[]{0, 4, 7, 12, 16}[(game.got - 1) % 5] / 12.0), 0.8f);
                wave(d.x, d.y, 1.4f);
                splash(d.x, d.y, 26, 0xFF000000 | d.color, 3.4f);
                if (game.open()) sound(ModSounds.FLOW_OUT, 1.3f, 0.5f);
            }
            if (game.won && !won) {
                over = 0;
                sound(ModSounds.CHIME, 1.5f, 1);
                sound(ModSounds.FLOW_OUT, 0.8f, 0.9f);
                wave(game.x, game.y - game.tall * 0.5f, 2);
                for (Etude.Hue h : game.hues) splash(game.x, game.y - game.tall * 0.5f, 14, 0xFF000000 | h.color, 5);
            }
            if (game.eye > 0.5f != seenEye > 0.5f) sound(ModSounds.WHISPER, game.eye > 0.5f ? 0.7f : 1.3f, 0.5f);
            seenEye = game.eye;
            int step = (int) (game.stride / Math.PI);
            if (step != steps) {
                steps = step;
                if (game.on != null && Math.abs(game.vx) > game.run * 0.4f) splash(game.x, game.y, 1, 0xFF1B1030, 0.9f);
            }
            for (float[] s : specks) {
                s[0] += s[2] * Etude.STEP;
                s[1] += s[3] * Etude.STEP;
                s[3] += 14 * game.tall * Etude.STEP;
                s[4] -= Etude.STEP;
            }
            specks.removeIf(s -> s[4] <= 0);
        }
        waves.removeIf(w -> game.time - w[2] > 2.6f);
        if (over >= 0) {
            over += dt;
        }
        boolean spreads = false;
        for (Etude.Hue d : game.hues) spreads |= d.got() && d.since < 1.7f;
        if (spreads && game.time - dirty > 0.03f) {
            dirty = game.time;
            dye();
        }
    }

    /** Перемалювати полотно: де барва вже розтеклася, там справжній колір, далі - вицвілий, як старе фото. */
    private void dye() {
        NativeImage to = cloth.getImage();
        if (to == null) return;
        float far = (float) Math.hypot(game.w, game.h);
        int n = game.hues.length;
        for (int y = 0; y < ph; y++) for (int x = 0; x < pw; x++) {
            int c = bright.getColor(x, y), r = c & 255, g = c >> 8 & 255, b = c >> 16 & 255;
            float px = (x + 0.5f) * game.w / pw, py = (y + 0.5f) * game.h / ph, l = r * 0.3f + g * 0.59f + b * 0.11f;
            int own = game.owner[Math.min(game.h - 1, (int) py) * game.w + Math.min(game.w - 1, (int) px)];
            float back = own < 0 ? game.got / (float) n : 0;
            if (own >= 0 && game.hues[own].got()) {
                Etude.Hue d = game.hues[own];
                float reach = d.since * far * 0.85f, off = (float) Math.hypot(px - d.x, py - d.y) + 1.6f * Hide.hash(x, y, own);
                back = d.since > 1.6f ? 1 : Etude.smooth((reach - off) / (far * 0.12f));
            }
            float gr = l * 0.72f + 14, gg = l * 0.66f + 8, gb = l * 0.8f + 26; // сутінковий сірий із фіолетом
            to.setColor(x, y, 0xFF000000 | mix(gb, b, back) << 16 | mix(gg, g, back) << 8 | mix(gr, r, back));
        }
        cloth.upload();
    }

    private static int mix(float a, float b, float t) {
        return MathHelper.clamp(Math.round(a + (b - a) * t), 0, 255);
    }

    // ---- Малювання ----

    private Matrix4f at;
    private BufferBuilder buf;

    private void begin(boolean additive) {
        RenderSystem.enableBlend();
        if (additive) RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
    }

    private void end() {
        BuiltBuffer b = buf.endNullable();
        if (b != null) BufferRenderer.drawWithGlobalProgram(b);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        buf = null;
    }

    /** Точка полотна на екрані. */
    private float sx(float x) {
        return x0 + x * k;
    }

    private float sy(float y) {
        return y0 + y * k;
    }

    private void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int a, int b, int c, int d) {
        buf.vertex(at, ax, ay, 0).color(a);
        buf.vertex(at, bx, by, 0).color(b);
        buf.vertex(at, cx, cy, 0).color(c);
        buf.vertex(at, dx, dy, 0).color(d);
    }

    private void rect(float x, float y, float w, float h, int top, int low) {
        quad(x, y, x, y + h, x + w, y + h, x + w, y, top, low, low, top);
    }

    /** Мʼяка пляма світла чи темряви. */
    private void glow(float x, float y, float r, int inside) {
        int out = inside & 0xFFFFFF;
        for (int i = 0; i < 14; i++) {
            float a = i * MathHelper.TAU / 14, b = (i + 1) * MathHelper.TAU / 14;
            quad(x, y, x + MathHelper.cos(a) * r, y + MathHelper.sin(a) * r, x + MathHelper.cos(b) * r, y + MathHelper.sin(b) * r, x, y, inside, out, out, inside);
        }
    }

    private void disc(float x, float y, float r, int c) {
        for (int i = 0; i < 12; i++) {
            float a = i * MathHelper.TAU / 12, b = (i + 1) * MathHelper.TAU / 12;
            quad(x, y, x + MathHelper.cos(a) * r, y + MathHelper.sin(a) * r, x + MathHelper.cos(b) * r, y + MathHelper.sin(b) * r, x, y, c, c, c, c);
        }
    }

    private float[] warp(float x, float y) {
        float ox = 0, oy = 0;
        for (float[] w : waves) {
            float t = game.time - w[2], dx = x - w[0], dy = y - w[1], d = (float) Math.sqrt(dx * dx + dy * dy) + 0.01f, unit = game.tall, front = t * unit * 9;
            float s = w[3] * 0.16f * unit * (float) Math.exp(-t * 2.2f - d / (unit * 7)) * MathHelper.sin((d - front) * 2.4f / unit) * Etude.smooth((front - d) / unit + 1);
            ox += dx / d * s;
            oy += dy / d * s;
        }
        return new float[]{x + ox, y + oy};
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float frame) {
        float delta = client.getRenderTickCounter().getTickDelta(true), t = (ticks + delta) / 20f;
        if (last < 0) last = t;
        float dt = MathHelper.clamp(t - last, 0, 0.1f);
        last = t;
        advance(dt);
        float in = Etude.smooth(t / 0.55f), out = over < 0 ? 0 : Etude.smooth((over - 2.7f) / 0.6f), show = in * (1 - out), part = spare / Etude.STEP;
        ctx.draw();
        ctx.getMatrices().push();
        float grow = 0.42f + 0.58f * in + 0.05f * out, cx = width / 2f, cy = y0 + game.h * k / 2;
        at = ctx.getMatrices().peek().getPositionMatrix();
        begin(false);
        rect(0, 0, width, height, Mite.fade(0xE6090512, show), Mite.fade(0xF0120A20, show));
        end();
        ctx.getMatrices().translate(cx, cy, 0);
        ctx.getMatrices().scale(grow, grow, 1);
        ctx.getMatrices().translate(-cx, -cy, 0);
        at = ctx.getMatrices().peek().getPositionMatrix();
        frame(show, t);
        cloth(show);
        ctx.enableScissor((int) Math.floor(cx + (sx(0) - cx) * grow), (int) Math.floor(cy + (sy(0) - cy) * grow), (int) Math.ceil(cx + (sx(game.w) - cx) * grow), (int) Math.ceil(cy + (sy(game.h) - cy) * grow));
        begin(false);
        ledges(show);
        world(show, part);
        hero(show, part);
        front(show, part);
        end();
        ctx.disableScissor();
        begin(true);
        lights(show, part);
        end();
        ctx.getMatrices().pop();
        at = ctx.getMatrices().peek().getPositionMatrix();
        words(ctx, show, t);
        ctx.draw();
    }

    /** Рама: темне дерево з золотим кантом, кутики й чорнило, що стікає. */
    private void frame(float show, float t) {
        begin(false);
        float x = sx(0), y = sy(0), w = game.w * k, h = game.h * k, b = 11;
        for (int i = 6; i > 0; i--) rect(x - b - i * 2.4f, y - b - i * 2.4f + 4, w + 2 * b + i * 4.8f, h + 2 * b + i * 4.8f, Mite.fade(0x12000000, show), Mite.fade(0x18000000, show)); // тінь від рами
        int[] wood = {0xFF3A2438, 0xFF1C1022, 0xFF2A1830, 0xFF140A1A};
        float a0 = b, a1 = 0;
        // Чотири боки зі скосом: згори світліше
        quad(x - a0, y - a0, x - a1, y - a1, x + w + a1, y - a1, x + w + a0, y - a0, f(wood[0], show), f(wood[1], show), f(wood[1], show), f(wood[0], show));
        quad(x - a0, y - a0, x - a0, y + h + a0, x - a1, y + h + a1, x - a1, y - a1, f(wood[0], show), f(wood[2], show), f(wood[3], show), f(wood[1], show));
        quad(x + w + a1, y - a1, x + w + a1, y + h + a1, x + w + a0, y + h + a0, x + w + a0, y - a0, f(wood[3], show), f(wood[3], show), f(wood[2], show), f(wood[1], show));
        quad(x - a1, y + h + a1, x - a0, y + h + a0, x + w + a0, y + h + a0, x + w + a1, y + h + a1, f(wood[3], show), f(wood[2], show), f(wood[2], show), f(wood[3], show));
        float full = game.got / (float) game.hues.length;
        int gold = 0xFF000000 | mix(0x6A, 0xFF, full) << 16 | mix(0x50, 0xD2, full) << 8 | mix(0x86, 0x7A, full); // разом із барвами золотіє й рама
        for (int i = 0; i < 2; i++) {
            float o = i == 0 ? b : 2.2f, s = i == 0 ? 1.3f : 1;
            int c = f(gold, show * (i == 0 ? 0.75f : 1)), d = f(0xFF000000 | (gold >> 1 & 0x7F7F7F), show);
            rect(x - o, y - o, w + 2 * o, s, c, c);
            rect(x - o, y + h + o - s, w + 2 * o, s, d, d);
            rect(x - o, y - o, s, h + 2 * o, c, d);
            rect(x + w + o - s, y - o, s, h + 2 * o, c, d);
        }
        for (int i = 0; i < 4; i++) { // кутики
            float qx = i % 2 == 0 ? x - b / 2 - 0.6f : x + w + b / 2 + 0.6f, qy = i < 2 ? y - b / 2 - 0.6f : y + h + b / 2 + 0.6f, r = 4.2f;
            quad(qx - r, qy, qx, qy + r, qx + r, qy, qx, qy - r, f(gold, show), f(0xFF000000 | (gold >> 1 & 0x7F7F7F), show), f(gold, show), f(0xFFFFF0D0, show));
            quad(qx - 1.7f, qy, qx, qy + 1.7f, qx + 1.7f, qy, qx, qy - 1.7f, f(0xFF1A0E26, show), f(0xFF1A0E26, show), f(0xFF1A0E26, show), f(0xFF1A0E26, show));
        }
        for (int i = 0; i < 9; i++) { // чорнило стікає з рами, доки барви не повернуто
            float s = Hide.hash(i, 3, game.w), qx = x - 4 + (w + 8) * (i + 0.2f + 0.6f * s) / 9, len = (7 + 16 * Hide.hash(i, 7, game.h) + 3 * MathHelper.sin(t * 0.7f + i * 2)) * (1 - full) * show, r = 1.5f + 1.2f * s;
            int c = f(0xFF160C28, show * (1 - full));
            rect(qx - r * 0.6f, y + h + b - 1, r * 1.2f, len, c, c);
            disc(qx, y + h + b + len, r, c);
        }
        end();
    }

    private static int f(int argb, float a) {
        return Mite.fade(argb, a);
    }

    private void cloth(float show) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, CANVAS);
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        int nx = waves.isEmpty() ? 1 : Math.min(48, game.w), ny = waves.isEmpty() ? 1 : Math.min(48, game.h), c = f(-1, show);
        float[][] p = new float[(nx + 1) * (ny + 1)][];
        for (int j = 0; j <= ny; j++) for (int i = 0; i <= nx; i++) {
            float x = i * game.w / (float) nx, y = j * game.h / (float) ny;
            p[j * (nx + 1) + i] = i == 0 || j == 0 || i == nx || j == ny ? new float[]{x, y} : warp(x, y);
        }
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) for (int q = 0; q < 4; q++) {
            int a = i + (q == 2 || q == 3 ? 1 : 0), d = j + (q == 1 || q == 2 ? 1 : 0);
            float[] v = p[d * (nx + 1) + a];
            b.vertex(at, sx(v[0]), sy(v[1]), 0).texture(a / (float) nx, d / (float) ny).color(c);
        }
        BufferRenderer.drawWithGlobalProgram(b.end());
        RenderSystem.enableCull();
    }

    /** Риси, на яких можна стояти: мазок пензля зі світлим верхнім краєм; домальовані - самим чорнилом, із крапельками. */
    private void ledges(float show) {
        float u = game.tall * k;
        for (int n = 0; n < game.ledges.size(); n++) {
            Etude.Ledge l = game.ledges.get(n);
            boolean base = l == game.ground;
            int seg = Math.max(4, (int) ((l.x1 - l.x0) / game.tall * 3));
            float a = show * l.shade, shake = l.shade < 0.95f && l.shade > 0.2f ? 0.6f * MathHelper.sin(game.time * 40) : 0;
            float px = 0, py = 0, pr = 0;
            for (int i = 0; i <= seg; i++) {
                float t = i / (float) seg, x = sx(l.x0 + (l.x1 - l.x0) * t) + shake, thick = base ? 0.1f : 0.055f + 0.05f * MathHelper.sin(t * MathHelper.PI) + 0.025f * Hide.hash(i, n, 5);
                float off = (l.x0 + (l.x1 - l.x0) * t - game.x) / game.tall, y = sy(l.y) + u * 0.12f * l.bounce * (float) Math.exp(-off * off * 1.4f), r = thick * u;
                if (!base) r *= Math.min(1, Math.min(t, 1 - t) * 7 + 0.15f);
                if (i > 0) {
                    int ink = f(l.ink ? 0xF0160C28 : 0xD81C1030, a), edge = f(l.ink ? 0xFFA98BE0 : 0xFFF2E6FF, a * (l.ink ? 0.75f : 0.85f));
                    quad(px, py, px, py + pr * 1.7f, x, y + r * 1.7f, x, y, ink, f(ink, 0.35f), f(ink, 0.35f), ink);
                    float e = Math.max(0.8f, u * 0.028f);
                    quad(px, py - e, px, py, x, y, x, y - e, edge, edge, edge, edge);
                }
                px = x;
                py = y;
                pr = r;
            }
            if (l.ink) for (int i = 0; i < 3; i++) { // свіжий мазок іще капає
                float q = Hide.hash(n, i, 9), x = sx(l.x0 + (l.x1 - l.x0) * (0.15f + 0.7f * q)), len = u * (0.1f + 0.2f * Hide.hash(n, i, 4)) * (1 + 0.15f * MathHelper.sin(game.time * 1.3f + i * 2));
                int c = f(0xF0160C28, a);
                rect(x - u * 0.018f, sy(l.y), u * 0.036f, len, c, c);
                disc(x, sy(l.y) + len, u * 0.032f, c);
            }
        }
        // Двері: спершу лише обрис, а як зібрано все - світло крізь щілину в полотні
        float open = game.open() ? Etude.smooth(Math.min(1, game.hues[game.picked].since * 1.2f)) : 0, dx = sx(game.door.mid()), dy = sy(game.door.y), w = u * 0.36f, h = u * 1.18f;
        int rim = f(open > 0 ? 0xFFFFE9B0 : 0x70CDB8F0, show), core = f(0xFFFFF8E0, show * open);
        if (open > 0) for (int i = 0; i < 6; i++) {
            float t0 = i / 6f, t1 = (i + 1) / 6f, r0 = w * MathHelper.sqrt(Math.max(0, 1 - t0 * t0)), r1 = w * MathHelper.sqrt(Math.max(0, 1 - t1 * t1));
            quad(dx - r0 * open, dy - h * 0.6f - t0 * h * 0.4f, dx + r0 * open, dy - h * 0.6f - t0 * h * 0.4f, dx + r1 * open, dy - h * 0.6f - t1 * h * 0.4f, dx - r1 * open, dy - h * 0.6f - t1 * h * 0.4f, core, core, core, core);
        }
        if (open > 0) rect(dx - w * open, dy - h * 0.6f, w * 2 * open, h * 0.6f, core, f(0xFFFFE2A0, show * open));
        float e = Math.max(1, u * 0.035f);
        for (int i = 0; i < 12; i++) {
            float a0 = i / 12f * MathHelper.PI, a1 = (i + 1) / 12f * MathHelper.PI;
            float ax = dx - MathHelper.cos(a0) * w, ay = dy - h * 0.6f - MathHelper.sin(a0) * h * 0.4f, bx = dx - MathHelper.cos(a1) * w, by = dy - h * 0.6f - MathHelper.sin(a1) * h * 0.4f;
            float cx = dx - MathHelper.cos(a0) * (w + e), cy = dy - h * 0.6f - MathHelper.sin(a0) * (h * 0.4f + e), ex = dx - MathHelper.cos(a1) * (w + e), ey = dy - h * 0.6f - MathHelper.sin(a1) * (h * 0.4f + e);
            quad(ax, ay, bx, by, ex, ey, cx, cy, rim, rim, rim, rim);
        }
        rect(dx - w - e, dy - h * 0.6f, e, h * 0.6f, rim, rim);
        rect(dx + w, dy - h * 0.6f, e, h * 0.6f, rim, rim);
    }

    /** Барви, плями, той, хто йде слідом. */
    private void world(float show, float part) {
        float u = game.tall * k;
        for (Etude.Hue d : game.hues) {
            float x = sx(d.x), y = sy(d.y) + u * 0.06f * MathHelper.sin(game.time * 2.6f + d.x);
            if (d.got()) continue;
            int c = f(0xFF000000 | d.color, show);
            float r = u * 0.17f;
            // Краплина фарби: кругла знизу, гостра згори
            quad(x, y - r * 2, x - r * 0.92f, y - r * 0.2f, x, y + r * 0.2f, x + r * 0.92f, y - r * 0.2f, c, c, c, c);
            disc(x, y, r, c);
            disc(x - r * 0.35f, y - r * 0.2f, r * 0.26f, f(0xE0FFFFFF, show));
        }
        for (Etude.Blot b : game.blots) blot(b, show, u);
        if (game.echo != null) { // біла копія
            float[] e = game.echo;
            new Mite(this::quad, sx(e[0]), sy(e[1]), u, e[2], 1, 1, 0.85f * show).draw(game.time, e[3], e[4] > 0 ? 0.2f : 1, e[4] > 0 ? 0.6f : 0, 0, 0, 0, 1, 0xFFE8DCFF, 0xFF8A5CE0, 0xFF2A0E4A);
        }
        for (float[] s : specks) disc(sx(s[0]), sy(s[1]), s[6] * k * Math.min(1, s[4] * 4), f((int) s[5] | 0xFF000000, show));
    }

    private void blot(Etude.Blot b, float show, float u) {
        float x = sx(b.x), y = sy(b.y), r = b.r * k;
        int c = f(0xFF1A0E2E, show), edge = f(0xFFB05CF0, show);
        if (b.wait > 0) {
            float grow = 1 - b.wait / 0.95f;
            if (game.rule == Etude.Rule.DRIP) { // набрякає на краю рами
                disc(x, sy(0) - r * 0.4f + r * 1.2f * grow, r * (0.5f + 0.7f * grow), edge);
                disc(x, sy(0) - r * 0.4f + r * 1.2f * grow, r * (0.35f + 0.7f * grow), c);
                rect(x - 0.5f, sy(0), 1, game.h * k * grow, f(0x50B05CF0, show * grow), f(0x00B05CF0, 0));
            } else {
                disc(x, y, r * grow * 1.12f, edge);
                disc(x, y, r * grow, c);
            }
            return;
        }
        if (game.rule == Etude.Rule.SWIM) { // рибина-пляма
            float s = Math.signum(b.vx), wag = MathHelper.sin(game.time * 9 + b.turn) * 0.3f;
            Mite m = new Mite(this::quad, x, y, r, s, 1, 1, show);
            for (int p = 0; p < 2; p++) {
                float fat = p == 0 ? 0.14f : 0;
                int q = p == 0 ? 0xFFB05CF0 : 0xFF1A0E2E;
                m.stroke(0.5f, 0, -0.6f, 0.1f * wag, 0.85f + fat, 0.5f + fat, q);
                m.stroke(-0.8f, 0.1f * wag, -1.9f, -0.75f + wag, 0.3f + fat, 0.08f + fat, q);
                m.stroke(-0.8f, 0.1f * wag, -1.9f, 0.75f + wag, 0.3f + fat, 0.08f + fat, q);
                m.stroke(0.1f, -0.6f, -0.6f, -1.25f, 0.2f + fat, 0.05f + fat, q);
            }
            m.blob(0.8f, -0.2f, 0.2f, 0xFFFFE9B0);
            m.blob(0.86f, -0.2f, 0.09f, 0xFF1A0E2E);
            return;
        }
        if (game.rule == Etude.Rule.DRIP) {
            quad(x, y - r * 3.4f, x - r * 0.95f, y, x, y + r * 0.3f, x + r * 0.95f, y, f(edge, 0), edge, edge, edge);
            disc(x, y, r * 1.12f, edge);
            quad(x, y - r * 2.4f, x - r * 0.8f, y, x, y + r * 0.3f, x + r * 0.8f, y, f(c, 0), c, c, c);
            disc(x, y, r * 0.88f, c);
            disc(x - r * 0.3f, y - r * 0.2f, r * 0.22f, f(0xD0E8D8FF, show));
            return;
        }
        for (int i = 0; i < 7; i++) { // котиться, розмахуючи відростками
            float a = b.turn + i * MathHelper.TAU / 7, l = r * (1.28f + 0.16f * MathHelper.sin(game.time * 11 + i * 2));
            quad(x + MathHelper.cos(a - 0.32f) * r * 0.9f, y + MathHelper.sin(a - 0.32f) * r * 0.9f, x + MathHelper.cos(a) * l, y + MathHelper.sin(a) * l, x + MathHelper.cos(a + 0.32f) * r * 0.9f, y + MathHelper.sin(a + 0.32f) * r * 0.9f, x, y, edge, edge, edge, edge);
        }
        disc(x, y, r * 1.08f, edge);
        disc(x, y, r * 0.95f, c);
        float look = Math.signum(b.vx) * r * 0.25f;
        disc(x + look, y - r * 0.1f, r * 0.36f, f(0xFFFFE9B0, show));
        disc(x + look * 1.5f, y - r * 0.1f, r * 0.16f, c);
    }

    private void hero(float show, float part) {
        float u = game.tall * k, x = sx(MathHelper.lerp(part, game.lastX, game.x)), y = sy(MathHelper.lerp(part, game.lastY, game.y));
        if (game.on != null) y += u * 0.12f * game.on.bounce;
        if (game.melt > 0) { // розтікся
            float t = 1 - game.melt / 0.75f;
            new Mite(this::quad, x, y, u, game.face, 1 + 1.4f * t, Math.max(0.06f, 1 - t * 1.05f), show * (1 - t * t)).draw(game.time, game.stride, 0, 0, 0, 0, 0, 0, Mite.INK, Mite.RIM, Mite.EYES);
            return;
        }
        float up = Etude.smooth(game.born), s = game.squash, big = 1, alpha = show;
        if (over >= 0) { // стрибає з полотна назовні, на глядача
            float t = Etude.smooth(over / 1.1f);
            big = 1 + 7 * t * t;
            y += u * (1.6f * t * t * 3 - 1.1f * MathHelper.sin(t * MathHelper.PI));
            alpha *= 1 - Etude.smooth((over - 0.55f) / 0.5f);
            if (alpha <= 0.01f) return;
        }
        boolean swims = game.rule == Etude.Rule.SWIM;
        float pace = Math.min(1, Math.abs(game.vx) / game.run), air = game.on == null && !swims && over < 0 ? MathHelper.clamp(game.vy / game.jump, -1, 1) : 0;
        if (game.on == null && !swims && Math.abs(air) < 0.06f) air = 0.06f;
        float still = game.on != null && pace < 0.1f ? 1 : 0, blink = game.time % 3.3f < 0.1f ? 0.1f : 1, wave = over >= 0 ? 1 : 0;
        new Mite(this::quad, x, y, u * big, game.face, (1 + 0.6f * s) * (1 + 0.5f * (1 - up)), (1 - 0.75f * s) * Math.max(0.05f, up), alpha)
                .draw(game.time, game.stride, swims ? 0 : pace, air, swims ? 1 : 0, game.wind * -game.face * 0.7f, wave, blink, Mite.INK, Mite.RIM, Mite.EYES);
    }

    /** Те, що попереду всього: вода, вогонь, вітер, темрява, око. */
    private void front(float show, float part) {
        float u = game.tall * k, w = game.w * k, x = sx(0), low = sy(game.h);
        switch (game.rule) {
            case TIDE, FIRE -> {
                float top = sy(game.level(part));
                if (top > low) break;
                boolean hot = game.rule == Etude.Rule.FIRE;
                int n = 26, a = f(hot ? 0xD0C02A48 : 0xC0241448, show), b = f(hot ? 0xF03A0A28 : 0xF0100820, show), rim = f(hot ? 0xFFFFC060 : 0xFFB68CFF, show);
                for (int i = 0; i < n; i++) {
                    float t0 = i / (float) n, t1 = (i + 1) / (float) n, y0 = top + crest(t0, hot) * u, y1 = top + crest(t1, hot) * u;
                    quad(x + w * t0, y0, x + w * t0, low, x + w * t1, low, x + w * t1, y1, a, b, b, a);
                    quad(x + w * t0, y0 - u * 0.05f, x + w * t0, y0 + u * 0.05f, x + w * t1, y1 + u * 0.05f, x + w * t1, y1 - u * 0.05f, rim, f(rim, 0.2f), f(rim, 0.2f), rim);
                }
            }
            case WIND -> {
                float g = Math.abs(game.wind);
                if (g > 0.02f) for (int i = 0; i < 16; i++) {
                    float q = Hide.hash(i, 1, 2), t = (game.time * (0.5f + 0.5f * q) + q * 7) % 1, dir = Math.signum(game.wind), px = x + w * (dir > 0 ? t : 1 - t), py = sy(game.h * Hide.hash(i, 5, 2)) + u * 0.3f * MathHelper.sin(t * 9 + i), len = u * (0.8f + q) * g * dir;
                    int c = f(0xFFF4ECFF, show * 0.55f * g * MathHelper.sin(t * MathHelper.PI));
                    quad(px, py, px, py + Math.max(1, u * 0.03f), px - len, py + u * 0.1f, px - len, py + u * 0.1f, c, c, f(c, 0), f(c, 0));
                }
            }
            case DARK -> { // видно лише довкола себе
                float hx = sx(MathHelper.lerp(part, game.lastX, game.x)), hy = sy(MathHelper.lerp(part, game.lastY, game.y)) - u * 0.5f, r = u * (2.5f + 0.1f * MathHelper.sin(game.time * 3)) * (1 + 0.45f * game.got), far = (game.w + game.h) * k * 1.5f;
                float night = show * (1 - Etude.smooth(over < 0 ? 0 : over));
                int dark = f(0xF40A0516, night);
                for (int i = 0; i < 30; i++) {
                    float a = i * MathHelper.TAU / 30, b = (i + 1) * MathHelper.TAU / 30, ca = MathHelper.cos(a), sa = MathHelper.sin(a), cb = MathHelper.cos(b), sb = MathHelper.sin(b), r0 = r * 0.55f;
                    quad(hx + ca * r0, hy + sa * r0, hx + ca * r, hy + sa * r, hx + cb * r, hy + sb * r, hx + cb * r0, hy + sb * r0, f(dark, 0), dark, dark, f(dark, 0));
                    quad(hx + ca * r, hy + sa * r, hx + ca * far, hy + sa * far, hx + cb * far, hy + sb * far, hx + cb * r, hy + sb * r, dark, dark, dark, dark);
                }
            }
            case WATCH -> {
                float ex = x + w / 2, ey = sy(0) + u * 0.62f, open = game.eye, rx = u * 0.85f, ry = u * 0.42f * Math.max(0.05f, open), c = game.time % 6.4f, warn = Etude.smooth((c - 2.9f) / 0.5f) * (c < 6.35f ? 1 : 0);
                if (open > 0.03f) quad(ex, ey, sx(-game.w * 0.2f), low, sx(game.w * 1.2f), low, ex, ey, f(0x50FFE2A0, show * open), f(0x30FFE2A0, show * open), f(0x30FFE2A0, show * open), f(0x50FFE2A0, show * open));
                for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 16; i++) {
                    float a = i * MathHelper.TAU / 16, b = (i + 1) * MathHelper.TAU / 16, m = pass == 0 ? 1.14f : 1, n = pass == 0 ? ry + u * 0.09f : ry;
                    int q = pass == 0 ? f(0xFF1A0E2E, show) : f(open > 0.05f ? 0xFFFFF0D0 : 0xFF4A2E78, show * (0.4f + 0.6f * Math.max(open, warn)));
                    quad(ex, ey, ex + MathHelper.cos(a) * rx * m, ey + MathHelper.sin(a) * n, ex + MathHelper.cos(b) * rx * m, ey + MathHelper.sin(b) * n, ex, ey, q, q, q, q);
                }
                if (open > 0.2f) {
                    float lx = MathHelper.clamp((sx(game.x) - ex) / w * 1.4f, -0.45f, 0.45f) * rx;
                    disc(ex + lx, ey, Math.min(ry * 0.95f, u * 0.26f), f(0xFFC03058, show));
                    disc(ex + lx, ey, Math.min(ry * 0.6f, u * 0.13f), f(0xFF14081E, show));
                }
            }
            case SWIM -> {
                for (int i = 0; i < 12; i++) { // бульбашки
                    float q = Hide.hash(i, 8, 1), t = (game.time * (0.09f + 0.1f * q) + q) % 1, px = sx(game.w * Hide.hash(i, 2, 8)) + u * 0.12f * MathHelper.sin(game.time * 2 + i), py = low - game.h * k * t, r = u * (0.04f + 0.07f * q);
                    disc(px, py, r, f(0x60CFE4FF, show));
                    disc(px - r * 0.3f, py - r * 0.3f, r * 0.3f, f(0xC0FFFFFF, show));
                }
                rect(x, sy(0), w, game.h * k, f(0x304A78D8, show * (1 - 0.7f * game.got / game.hues.length)), f(0x581A1460, show * (1 - 0.7f * game.got / game.hues.length)));
            }
            default -> {
            }
        }
    }

    private float crest(float t, boolean hot) {
        float w = game.time * (hot ? 5 : 2.2f), s = t * game.w / game.tall;
        return 0.1f * MathHelper.sin(s * 1.7f + w) + 0.07f * MathHelper.sin(s * 3.1f - w * 1.3f) - (hot ? 0.16f * Math.max(0, MathHelper.sin(s * 5.3f + w * 1.9f)) : 0);
    }

    private void lights(float show, float part) {
        float u = game.tall * k;
        for (Etude.Hue d : game.hues) {
            if (!d.got()) glow(sx(d.x), sy(d.y), u * (0.62f + 0.08f * MathHelper.sin(game.time * 3 + d.x)), f(0xFF000000 | d.color, show * 0.55f));
            else if (d.since < 0.9f) glow(sx(d.x), sy(d.y), u * (0.6f + 5 * d.since), f(0xFF000000 | d.color, show * 0.7f * (1 - d.since / 0.9f)));
        }
        if (game.open()) glow(sx(game.door.mid()), sy(game.door.y) - u * 0.6f, u * (1.35f + 0.1f * MathHelper.sin(game.time * 4)), f(0xFFFFD890, show * 0.65f));
        if (over >= 0) glow(sx(game.w / 2f), sy(game.h / 2f), (game.w + game.h) * k * 0.5f, f(0xFFFFE9C0, show * 0.35f * MathHelper.sin(Math.min(1, over / 1.6f) * MathHelper.PI)));
    }

    /** Під рамою: назва, зібрані барви й підказка, що тут діється. */
    private void words(DrawContext ctx, float show, float t) {
        int a = (int) (255 * show) << 24;
        if (a >>> 24 < 8) return;
        float y = sy(game.h) + 26, cx = width / 2f;
        String name = title.getString();
        Type.HEAD.shaded(ctx, name, cx - Type.HEAD.width(name, 14) / 2, y, 14, a | 0xFFE9C4);
        ctx.draw();
        begin(false);
        int n = game.hues.length;
        for (int i = 0; i < n; i++) {
            Etude.Hue d = game.hues[i];
            float x = cx + (i - (n - 1) / 2f) * 15, r = 4 + (d.got() ? 2.2f * Math.max(0, 1 - d.since * 2) : 0);
            disc(x, y + 12, r + 1.1f, f(0xFF6A5088, show));
            disc(x, y + 12, r, f(d.got() ? 0xFF000000 | d.color : 0xFF181022, show));
            if (d.got()) disc(x - 1.2f, y + 10.8f, 1.1f, f(0xD0FFFFFF, show));
        }
        end();
        String line = over >= 0 ? I18n.translate(game.falls == 0 ? "canvas.shadowself.clean" : "canvas.shadowself.done", game.falls) : game.open() ? I18n.translate("canvas.shadowself.door") : t < 7 ? I18n.translate("canvas.shadowself." + game.rule.name().toLowerCase(java.util.Locale.ROOT)) : "";
        float seen = over >= 0 || game.open() ? 1 : MathHelper.clamp(Math.min(t * 2 - 0.6f, 7 - t), 0, 1);
        if (!line.isEmpty() && seen > 0.05f) {
            float top = Math.max(11, sy(0) - 20);
            Type.SLANT.draw(ctx, line, cx - Type.SLANT.width(line, 10) / 2, top, 10, (int) (255 * show * seen) << 24 | (over >= 0 ? 0xFFE9B0 : 0xD9C6F6));
        }
    }

    // ---- Те саме на стіні ----

    private static final java.util.Set<String> DONE = new java.util.HashSet<>();

    static void receive(Net.Gallery m) {
        DONE.clear();
        DONE.addAll(m.done());
    }

    static void clear() {
        DONE.clear();
    }

    /** У картині, якій повернуто барви, лишається слід: крихітна тінь ходить полотном, а як підійдеш, махає. */
    public static void trace(net.minecraft.entity.decoration.painting.PaintingEntity e, float delta, net.minecraft.client.util.math.MatrixStack m, net.minecraft.client.render.VertexConsumerProvider buffers, int light) {
        String id = e.getVariant().getKey().map(q -> q.getValue().toString()).orElse("");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        boolean guest = false;
        for (var p : e.getWorld().getPlayers()) if ((Net.flags(p) & ua.shadowself.ShadowData.INSIDE) != 0 && p.squaredDistanceTo(e) < 7 * 7) guest = true;
        if (!DONE.contains(id) && !guest || e.squaredDistanceTo(mc.player) > 26 * 26) return;
        int w = e.getVariant().value().width(), h = e.getVariant().value().height();
        float time = (e.getWorld().getTime() % 24000 + delta) / 20f, pace = 0.32f + 0.02f * w, seed = (e.getId() % 17) * 1.3f, tall = 0.2f + 0.045f * Math.min(w, h), room = w - 0.36f;
        double near = e.squaredDistanceTo(mc.player);
        float go = guest ? 1.4f : 1, s = (time * pace * go + seed) % (2 * room), x = s < room ? s : 2 * room - s, side = s < room ? 1 : -1;
        // Ходить і зупиняється; коли гравець поруч - обертається й махає
        boolean waves = near < 3.4 * 3.4 && !guest;
        float hold = waves ? 1 : 0;
        if (waves) x = room * (0.3f + 0.4f * Hide.hash(e.getId(), 1, 1));
        m.push();
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(180 - e.getYaw(delta)));
        m.translate(0, 0, -0.036);
        net.minecraft.client.render.VertexConsumer v = buffers.getBuffer(Layers.decal("blank"));
        Matrix4f at = m.peek().getPositionMatrix();
        float shade = MathHelper.clamp((Math.max(light >> 4 & 15, light >> 20 & 15) + 3) / 15f, 0.3f, 1);
        // Полотно на стіні дивиться в мінус z, і х на ньому йде справа наліво
        float left = w / 2f - 0.18f, floor = -h / 2f + 0.05f;
        Mite.Sink out = (ax, ay, bx, by, cx, cy, dx, dy, a, b, c, d) -> {
            v.vertex(at, left - ax, floor - ay, 0).texture(0.5f, 0.5f).color(dim(a, shade));
            v.vertex(at, left - bx, floor - by, 0).texture(0.5f, 0.5f).color(dim(b, shade));
            v.vertex(at, left - cx, floor - cy, 0).texture(0.5f, 0.5f).color(dim(c, shade));
            v.vertex(at, left - dx, floor - dy, 0).texture(0.5f, 0.5f).color(dim(d, shade));
        };
        new Mite(out, x, 0, tall, side, 1, 1, 0.96f).draw(time, time * pace * 9 / tall * 0.3f, 1 - hold, 0, 0, 0, hold, time % 3.1f < 0.12f ? 0.1f : 1, Mite.INK, Mite.RIM, Mite.EYES);
        m.pop();
    }

    private static int dim(int c, float k) {
        return c & 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
    }
}
