package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Hush;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Тиша довкола Німоти: що ближче вона, то глухіше все, аж до нуля. Вкрадені звуки пам'ятає й віддає назад, коли вона вдавиться. */
public final class Muffle {
    private record Stolen(net.minecraft.util.Identifier id, float volume, float pitch) {
    }

    private static final Deque<Stolen> STOLEN = new ArrayDeque<>();
    private static final List<Stolen> OUT = new ArrayList<>();
    private static Hush near, loud;
    /** Скільки ще чути, від 0 до 1. */
    private static float heard = 1;
    private static int clock, burst;
    /** Для перевірки: скільки звуків вкрадено й скільки повернуто. */
    public static int stolen, returned;

    private Muffle() {
    }

    static void clear() {
        if (heard < 1) volume(MinecraftClient.getInstance(), 1);
        STOLEN.clear();
        OUT.clear();
        near = loud = null;
        heard = 1;
    }

    public static float heard() {
        return heard;
    }

    static void tick(MinecraftClient mc) {
        clock++;
        Hush found = null;
        double best = Hush.FAR * Hush.FAR;
        if (mc.world != null && mc.player != null) for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof Hush h) || h.isRemoved() || !h.isAlive() || h.isAiDisabled()) continue;
            if (h.choked() > 0) {
                if (loud != h && h.choked() > Hush.CHOKE - 20 && h.squaredDistanceTo(mc.player) < 40 * 40) erupts(h);
                continue;
            }
            if (loud == h) loud = null;
            double d = h.squaredDistanceTo(mc.player);
            if (d < best) {
                best = d;
                found = h;
            }
        }
        near = found;
        float want = found == null ? 1 : MathHelper.clamp((float) ((Math.sqrt(best) - Hush.NEAR) / (Hush.FAR - Hush.NEAR)), 0, 1), was = heard;
        want *= want;
        heard += MathHelper.clamp(want - heard, -0.045f, loud != null ? 1 : 0.06f);
        if (heard < 0.999f || was < 0.999f) volume(mc, heard);
        if (found == null && loud == null && heard >= 1) STOLEN.clear();
        if (!OUT.isEmpty() && loud != null) { // усе вкрадене виривається за секунду
            int n = Math.max(1, OUT.size() / Math.max(1, 22 - burst));
            burst++;
            for (int i = 0; i < n && !OUT.isEmpty(); i++) {
                Stolen s = OUT.remove(0);
                mc.getSoundManager().play(new PositionedSoundInstance(SoundEvent.of(s.id), SoundCategory.HOSTILE, Math.min(1, s.volume * 1.6f), s.pitch, net.minecraft.util.math.random.Random.create(), loud.getX(), loud.getY() + 1.6, loud.getZ()));
                returned++;
            }
        }
    }

    private static void erupts(Hush h) {
        loud = h;
        burst = 0;
        OUT.clear();
        OUT.addAll(STOLEN);
        STOLEN.clear();
    }

    /** Нуль зупинив би всі звуки зовсім, тож лишається невловима крихта. */
    private static void volume(MinecraftClient mc, float k) {
        float own = mc.options.getSoundVolume(SoundCategory.MASTER);
        if (own > 0) mc.getSoundManager().updateSoundVolume(SoundCategory.MASTER, Math.max(0.0002f, own * k));
    }

    /** Кожен звук, що мав би пролунати в тиші: його видно, бо він тече до неї. */
    public static void hears(SoundInstance s, float volume) {
        Hush h = near;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (h == null || heard > 0.3f || mc.player == null || s.isRelative() || volume < 0.45f || s.getCategory() == SoundCategory.MUSIC || s.getCategory() == SoundCategory.AMBIENT || s.getCategory() == SoundCategory.WEATHER) return;
        Vec3d at = new Vec3d(s.getX(), s.getY(), s.getZ());
        if (at.squaredDistanceTo(h.getPos()) > 20 * 20) return;
        stolen++;
        if (STOLEN.size() >= 26) STOLEN.poll();
        STOLEN.add(new Stolen(s.getId(), Math.min(1, volume), s.getPitch()));
        if (at.squaredDistanceTo(h.getPos()) > 2) Ripples.gulp(new Vec3d(at.x, mc.player.getY() > at.y + 3 ? at.y : Math.min(at.y, mc.player.getY()), at.z), h, 0.5f + 0.9f * Math.min(1, volume));
    }
}
