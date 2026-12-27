package ua.shadowself.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import ua.shadowself.ShadowSelf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Звуки мода. Під живим записом зверху звучить власний низ (у sounds.json він зветься under.*), тож рідина важка, а не свистяча.
 * І сторінка, де кожен звук можна послухати окремо.
 */
public final class Under extends Screen {
    private final Screen parent;
    private final List<SoundEvent> all = new ArrayList<>();
    private int played = -1, age, since;

    private Under(Screen parent) {
        super(Text.translatable("options.shadowself.sounds"));
        this.parent = parent;
        for (SoundEvent s : Registries.SOUND_EVENT) if (s.getId().getNamespace().equals(ShadowSelf.ID) && I18n.hasTranslation(key(s))) all.add(s);
        all.sort(Comparator.comparing(s -> I18n.translate(key(s))));
    }

    static void listen() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.getSoundManager().registerListener((sound, set, range) -> {
            Identifier id = sound.getId();
            if (!id.getNamespace().equals(ShadowSelf.ID) || id.getPath().startsWith("under.")) return;
            Identifier low = ShadowSelf.id("under." + id.getPath());
            if (client.getSoundManager().get(low) == null) return;
            // Висота й гучність самого запису сюди не переходять: у низу вони свої
            Random r = Random.create(1);
            float pitch = sound.getPitch() / Math.max(0.05f, sound.getSound().getPitch().get(r)), loud = sound.getVolume() / Math.max(0.05f, sound.getSound().getVolume().get(r));
            client.getSoundManager().play(new PositionedSoundInstance(low, sound.getCategory(), loud, MathHelper.clamp(pitch, 0.5f, 1.4f), Random.create(), false, 0, sound.getAttenuationType(),
                    sound.getX(), sound.getY(), sound.getZ(), sound.isRelative()));
        }));
    }

    static void open(MinecraftClient client, Screen parent) {
        client.setScreen(new Under(parent));
    }

    /** Для перевірки: скільки звуків у списку. */
    public int count() {
        return all.size();
    }

    private static String key(SoundEvent s) {
        return "subtitles.shadowself." + s.getId().getPath();
    }

    private int columns() {
        return width > 520 ? 5 : width > 380 ? 4 : 3;
    }

    private float[] cell(int i) {
        int n = columns(), rows = (all.size() + n - 1) / n;
        float w = Math.min(130, (width - 24f) / n), h = Math.min(20, (height - 66f) / rows);
        return new float[]{width / 2f + (i % n - n / 2f) * w + 2, 38 + i / n * h, w - 4, h - 3};
    }

    @Override
    public void tick() {
        age++;
        since++;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        Type.HEAD.centered(ctx, title.getString(), width / 2f, 24, 15, 0xFFFFE9C4);
        for (int i = 0; i < all.size(); i++) {
            float[] c = cell(i);
            boolean hot = mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3];
            float ring = i == played ? MathHelper.clamp(1 - (since + delta) / 24, 0, 1) : 0;
            ctx.fill(Math.round(c[0]), Math.round(c[1]), Math.round(c[0] + c[2]), Math.round(c[1] + c[3]), hot ? 0xC04A2E88 : 0x90201438);
            if (ring > 0) ctx.fill(Math.round(c[0]), Math.round(c[1] + c[3] - 1), Math.round(c[0] + c[2] * ring), Math.round(c[1] + c[3]), 0xFFFFD98A);
            String s = I18n.translate(key(all.get(i)));
            Type.BODY.centered(ctx, s, c[0] + c[2] / 2, c[1] + c[3] * 0.7f, Type.BODY.fit(s, 9, c[2] - 6), i == played ? 0xFFFFD98A : hot ? 0xFFFFFFFF : 0xFFD8C8F0);
        }
        Type.SLANT.centered(ctx, I18n.translate("options.shadowself.sounds.about"), width / 2f, height - 12, 9.5f, 0xFFCDBBE8);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < all.size(); i++) {
            float[] c = cell(i);
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            if (played >= 0) client.getSoundManager().stopSounds(all.get(played).getId(), null);
            played = i;
            since = 0;
            client.getSoundManager().play(PositionedSoundInstance.master(all.get(i), 1, 0.9f));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
