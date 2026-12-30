package ua.shadowself;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * П'ять спогадів Погаслих. Над кожним островом висить крапля: торкнешся - і ти в чужій миті, яку треба дотримати до кінця.
 * У кожного своя гра. Поруч із гравцем водночас триває не більше одного спогаду, на острові теж.
 */
public final class Memories {
    static final String[] NAMES = {"yar", "vilha", "hlod", "tur", "veres"};
    private static final Trial[] ON = new Trial[5];

    private Memories() {
    }

    static void init() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            Trial t = of(sender);
            if (t != null) t.heard(message.getSignedContent().toLowerCase(Locale.ROOT));
        });
    }

    static void clear() {
        java.util.Arrays.fill(ON, null);
    }

    static Trial of(ServerPlayerEntity p) {
        for (Trial t : ON) if (t != null && t.p == p) return t;
        return null;
    }

    /** Котрий спогад зараз триває для гравця, або -1. */
    public static int current(ServerPlayerEntity p) {
        Trial t = of(p);
        return t == null ? -1 : t.memory;
    }

    /** Чи триває на цьому острові чийсь спогад. */
    static boolean busy(int memory) {
        return ON[memory] != null;
    }

    /** Для перевірки в грі: стан спогаду словами. */
    public static String state(ServerPlayerEntity p) {
        Trial t = of(p);
        return t == null ? "none" : NAMES[t.memory] + " t" + t.time + " " + t;
    }

    public static Trial trial(ServerPlayerEntity p) {
        return of(p);
    }

    static void tick(ServerPlayerEntity p, ShadowData d, Abyss.Data a) {
        Trial t = of(p);
        if (t != null) {
            t.run();
            return;
        }
        if (p.isSpectator() || p.age % 2 != 0) return;
        boolean near = false;
        for (int i = 0; i < 5; i++) {
            double[] s = AbyssWorks.start(i);
            double far = p.squaredDistanceTo(s[0], s[1], s[2]);
            if (far < 5 * 5) near = true;
            if (far > 1.7 * 1.7 || a.left) continue;
            a.left = true;
            begin(p, d, i);
        }
        if (!near) a.left = false;
    }

    public static boolean begin(ServerPlayerEntity p, ShadowData d, int i) {
        if (of(p) != null || Abyss.small(p)) return false;
        if (i == AbyssLand.VERES && !Path.LORD.in(d.path) && !p.isCreative()) {
            ShadowLogic.say(p, "memory_veres");
            return false;
        }
        if (p.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            ShadowLogic.say(p, "memory_peaceful");
            return false;
        }
        if (ON[i] != null && (ON[i].p.isDisconnected() || !Abyss.within(ON[i].p))) ON[i].close();
        if (ON[i] != null) {
            ShadowLogic.say(p, "memory_busy", ON[i].p.getName());
            return false;
        }
        ON[i] = switch (i) {
            case AbyssLand.YAR -> new TrailTrial(p);
            case AbyssLand.VILHA -> new BellTrial(p);
            case AbyssLand.HLOD -> new HammerTrial(p);
            case AbyssLand.TUR -> new LampTrial(p);
            default -> new RhymeTrial(p);
        };
        ON[i].enter();
        return true;
    }

    /** Велике озеро посередині пристані. */
    static void bottom(ServerPlayerEntity p, Abyss.Data a) {
        if (Integer.bitCount(a.memories) >= 5) {
            Depths.sink(p);
            return;
        }
        a.busyUntil = p.getWorld().getTime() + 60;
        ShadowLogic.say(p, "abyss_shut", Integer.bitCount(a.memories), 5);
    }

    static void leave(ServerPlayerEntity p) {
        Trial t = of(p);
        if (t != null) t.close();
    }

    static void fail(ServerPlayerEntity p) {
        Trial t = of(p);
        if (t != null) t.lose("memory_lost");
    }

    /** Одне випробування від дотику до краплі й до останнього слова. */
    public abstract static class Trial {
        final ServerPlayerEntity p;
        final ServerWorld w;
        final ShadowData d;
        final AbyssLand.Isle isle;
        final int memory;
        private final ServerBossBar bar;
        private final List<Entity> mine = new ArrayList<>();
        int time;
        /** Скільки тіків триває прощання після перемоги; -1 - ще граємо. */
        int won = -1;
        private Net.Trial last;
        /** Перші слова: звучать, коли назва спогаду вже зійшла з екрана. */
        Lore.Line opening;

        Trial(ServerPlayerEntity p, int memory) {
            this.p = p;
            this.memory = memory;
            w = p.getServerWorld();
            d = ShadowData.get(p);
            isle = AbyssLand.memory(memory);
            bar = new ServerBossBar(Text.translatable("memory.shadowself." + NAMES[memory]), BossBar.Color.YELLOW, BossBar.Style.PROGRESS);
        }

        private void enter() {
            d.set(ShadowData.WINGS, false);
            if (d.steed != null) d.steed.melt();
            ServerPlayNetworking.send(p, new Net.Dive(5));
            ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.5f);
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(8, 46, 16));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable("memory.shadowself." + NAMES[memory] + ".goal").withColor(0xE8D9B0)));
            p.networkHandler.sendPacket(new TitleS2CPacket(Text.translatable("memory.shadowself." + NAMES[memory]).withColor(0xFFD98A)));
            bar.addPlayer(p);
            bar.setPercent(0);
            begin();
        }

        abstract void begin();

        /** Гра; після перемоги вже не кличеться. */
        abstract void play();

        /** Прощання: t - тіки від перемоги. Повертає true, коли все сказано. */
        abstract boolean farewell(int t);

        void heard(String words) {
        }

        /** Для перевірки в грі: пришвидшити те, що інакше тривало б хвилинами. */
        public void test(String what) {
        }

        /** Прибрати за собою все, крім сутностей: ними займається сам спогад. */
        void clean() {
        }

        final void run() {
            if (p.isDisconnected() || p.isRemoved() || p.getWorld() != w) {
                close();
                return;
            }
            time++;
            if (time == 62 && opening != null) Lore.say(p, opening);
            if (d.has(ShadowData.WINGS)) {
                d.set(ShadowData.WINGS, false);
                ShadowLogic.say(p, "memory_wings");
            }
            double far = Math.hypot(p.getX() - isle.x(), p.getZ() - isle.z());
            if (won < 0 && far > reach()) {
                lose("memory_left");
                return;
            }
            mine.removeIf(Entity::isRemoved);
            if (won >= 0) {
                if (farewell(won++)) {
                    close();
                }
                return;
            }
            play();
        }

        /** Далі за цю відстань від середини острова спогад не тримає. */
        double reach() {
            return isle.r() + 14;
        }

        final void progress(float k) {
            bar.setPercent(Math.max(0, Math.min(1, k)));
        }

        final void title(String key, Object... args) {
            bar.setName(Text.translatable("memory.shadowself." + NAMES[memory] + "." + key, args));
        }

        final void hot(boolean on) {
            bar.setColor(on ? BossBar.Color.RED : BossBar.Color.YELLOW);
        }

        final void hint(String key, Object... args) {
            p.sendMessage(Text.translatable("memory.shadowself." + NAMES[memory] + "." + key, args).withColor(0xFFD98A), true);
        }

        final <T extends Entity> T keep(T e) {
            mine.add(e);
            return e;
        }

        final AbyssEcho echo(AbyssEcho.Who who, AbyssEcho.Pose pose, Vec3d at, float yaw) {
            AbyssEcho e = keep(AbyssEcho.come(w, who, pose, at, yaw));
            w.spawnParticles(ModParticles.SPARK, at.x, at.y + 0.9, at.z, 14, 0.3, 0.6, 0.3, 0.02);
            return e;
        }

        /** Рівень чужих тіней у спогадах: відчутний, але не більший за справжні розломи. */
        final int level() {
            return Math.max(6, Math.min(34, d.level * 3 / 5));
        }

        final RiftShade shade(RiftShade.Kind kind, Vec3d at, RiftShade.Will will) {
            RiftShade s = RiftShade.create(w, kind, level(), at);
            s.will = will == null ? (x, y) -> false : will;
            s.poor();
            w.spawnEntity(s);
            ShadowLogic.puddle(s, 1.3f, 26);
            ShadowLogic.puff(s, 12);
            ShadowLogic.sound(s, ModSounds.FLOW_OUT, 0.7f);
            return keep(s);
        }

        final void tell(int stage, int a, int b) {
            Net.Trial m = new Net.Trial(memory, stage, a, b);
            if (m.equals(last)) return;
            last = m;
            ServerPlayNetworking.send(p, m);
        }

        final void sound(Vec3d at, SoundEvent s, float volume, float pitch) {
            w.playSound(null, at.x, at.y, at.z, s, net.minecraft.sound.SoundCategory.AMBIENT, volume, pitch);
        }

        final void win() {
            if (won >= 0) return;
            won = 0;
            progress(1);
            hot(false);
            for (Entity e : mine) if (e instanceof RiftShade s) s.vanish();
            else if (e instanceof net.minecraft.entity.passive.WolfEntity f) {
                ShadowLogic.puff(f, 12);
                f.discard();
            }
            Abyss.Data a = Abyss.get(p);
            boolean first = !a.has(memory);
            a.memories |= 1 << memory;
            Abyss.send(p);
            if (Integer.bitCount(a.memories) >= 5) Path.done(p, Path.MEMORIES);
            ShadowLogic.task(p, "memory", first ? 0.5f : 0.12f);
            ShadowTasks.run(t -> {
                if (t < 60) return true;
                if (p.isDisconnected()) return false;
                p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
                p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable(first ? "memory.shadowself." + NAMES[memory] + ".gift" : "memory.shadowself.again").withColor(0xE8D9B0)));
                p.networkHandler.sendPacket(new TitleS2CPacket(Text.translatable("memory.shadowself.kept").withColor(0xFFD98A)));
                w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.AWAKEN, net.minecraft.sound.SoundCategory.PLAYERS, 0.6f, 1.25f);
                if (first) Lore.open(p, Lore.Page.values()[Lore.Page.KEPT_YAR.ordinal() + memory]);
                return false;
            });
        }

        final void lose(String why) {
            if (won < 0) ShadowLogic.say(p, why);
            else return;
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.5f);
            close();
        }

        final void close() {
            clean();
            bar.clearPlayers();
            for (Entity e : List.copyOf(mine)) {
                if (e.isRemoved()) continue;
                if (e instanceof AbyssEcho c) c.fade();
                else if (e instanceof RiftShade s) s.vanish();
                else e.discard();
            }
            mine.clear();
            if (ON[memory] == this) ON[memory] = null;
            if (!p.isDisconnected()) ServerPlayNetworking.send(p, new Net.Trial(-1, 0, 0, 0));
        }
    }
}
