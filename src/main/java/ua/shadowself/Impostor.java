package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Хто з нас не справжній. Одного потай підмінили: на вигляд він як завжди, а його тінь часом робить не те, що тіло.
 * Решта має вказати на нього разом до кінця часу; а він може ховатися по темних кутках і навіть зіпсувати чужу тінь.
 */
public final class Impostor {
    /** Що робить чужа тінь: махає; лягає назустріч світлу; відстає; росте; тягнеться до когось; розплющує очі. */
    public static final int WAVE = 0, FLIP = 1, STUCK = 2, SWELL = 3, REACH = 4, EYES = 5, TELLS = 6;
    public static final int LASTS = 20 * 60 * 5, WARN = 50, TELL = 64;
    /** Поруч - це скільки. */
    private static final int NEAR = 40, SPOIL = 34;

    public static final class Game {
        final List<UUID> all = new ArrayList<>();
        /** Той, кого підмінили; null - нікого. */
        public UUID fake;
        final int start, total;
        /** Хто на кого вказує й відколи. */
        final Map<UUID, UUID> votes = new HashMap<>();
        final Map<UUID, Integer> votedAt = new HashMap<>(), rested = new HashMap<>();
        int nextTell, wrong, spoils = 2, still;
        /** Зіпсована чужа тінь: чия й коли схибить. */
        UUID spoilt;
        int spoilAt;
        public int tells;

        Game(int start, int total) {
            this.start = start;
            this.total = total;
        }

        int left(MinecraftServer s) {
            return total - (s.getTicks() - start);
        }

        /** Скільки мають вказати на одного. */
        public int need() {
            return all.size() <= 2 ? 1 : all.size() <= 5 ? 2 : 3;
        }
    }

    private static Game now;
    private static AttachmentType<Long> last;
    private static long tried = -1;

    private Impostor() {
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("impostor_day"), b -> b.persistent(Codec.LONG));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity p) || !(entity instanceof ServerPlayerEntity o) || !p.isSneaking() || !p.getMainHandStack().isEmpty()) return ActionResult.PASS;
            return point(p, o) ? ActionResult.SUCCESS : ActionResult.PASS;
        });
    }

    static void clear() {
        now = null;
        tried = -1;
    }

    public static Game game() {
        return now;
    }

    private static List<ServerPlayerEntity> all(MinecraftServer s) {
        List<ServerPlayerEntity> list = new ArrayList<>();
        if (now != null) for (UUID id : now.all) {
            ServerPlayerEntity p = s.getPlayerManager().getPlayer(id);
            if (p != null) list.add(p);
        }
        return list;
    }

    // ---- Початок ----

    /** Гуртом по одному світу, не далі як за сорок блоків одне від одного. */
    private static List<ServerPlayerEntity> circle(ServerPlayerEntity p) {
        List<ServerPlayerEntity> list = new ArrayList<>();
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o.isAlive() && !o.isSpectator() && o.squaredDistanceTo(p) < NEAR * NEAR && (o == p || Duet.friends(o, p)) && Carry.of(o) == null) list.add(o);
        return list;
    }

    /** Слово «хто з нас»: питає кожного, хто поруч, і починає, коли згодні всі. */
    static boolean propose(ServerPlayerEntity p) {
        List<ServerPlayerEntity> with = circle(p);
        with.remove(p);
        if (now != null || with.isEmpty()) {
            ShadowLogic.say(p, now != null ? "impostor_on" : "impostor_alone");
            return false;
        }
        int[] yes = {0};
        boolean[] over = {false};
        for (ServerPlayerEntity o : with) {
            boolean asked = Plea.ask(p, o, Plea.Kind.GAME, Text.translatable("commune.shadowself.ask.game", p.getName()), 20 * 30, ok -> {
                if (over[0]) return;
                if (!ok) {
                    over[0] = true;
                    p.sendMessage(Text.translatable("commune.shadowself.refused_game", o.getName()).withColor(ShadowSelf.VIOLET), false);
                } else if (++yes[0] == with.size() && now == null) {
                    with.add(p);
                    with.removeIf(q -> q.isDisconnected() || q.getWorld() != p.getWorld());
                    if (with.size() > 1) begin(with, pick(with, p.getRandom()), LASTS);
                }
            });
            if (!asked) {
                over[0] = true;
                ShadowLogic.say(p, "impostor_later");
                return false;
            }
        }
        ShadowLogic.say(p, "impostor_asked", with.size());
        return true;
    }

    /** Удвох вгадати було б надто просто, тож часом не підмінено нікого. */
    private static ServerPlayerEntity pick(List<ServerPlayerEntity> of, Random r) {
        return r.nextFloat() < (of.size() == 2 ? 0.34f : 0.12f) ? null : of.get(r.nextInt(of.size()));
    }

    public static void begin(List<ServerPlayerEntity> of, ServerPlayerEntity fake, int lasts) {
        MinecraftServer s = of.get(0).getServer();
        now = new Game(s.getTicks(), lasts);
        for (ServerPlayerEntity p : of) now.all.add(p.getUuid());
        now.fake = fake == null ? null : fake.getUuid();
        now.nextTell = 20 * 14 + of.get(0).getRandom().nextInt(20 * 8);
        s.getOverworld().setAttached(last, Rifts.day(s.getOverworld()));
        List<Integer> ids = new ArrayList<>();
        for (ServerPlayerEntity p : of) ids.add(p.getId());
        for (ServerPlayerEntity p : of) {
            ServerPlayNetworking.send(p, new Net.Circle(ids, p == fake));
            ShadowLogic.sound(p, ModSounds.WHISPER, 0.5f);
            ShadowLogic.puddle(p, 1.5f, 40);
            Lore.open(p, Lore.Page.IMPOSTOR);
            p.sendMessage(Text.translatable(p == fake ? "impostor.shadowself.you" : "impostor.shadowself.someone", now.need()).withColor(p == fake ? 0xFF9AA6 : ShadowSelf.VIOLET), false);
            ShadowLogic.speak(p, p == fake ? "impostor.you" : "impostor.start", p == fake ? 0xFF9AA6 : 0);
        }
        show(s);
    }

    private static void show(MinecraftServer s) {
        Map<UUID, Integer> count = new HashMap<>();
        int most = 0;
        for (UUID v : now.votes.values()) most = Math.max(most, count.merge(v, 1, Integer::sum));
        for (ServerPlayerEntity p : all(s)) ServerPlayNetworking.send(p, new Net.Quest(p.getUuid().equals(now.fake) ? Net.Quest.FAKE : Net.Quest.WHO, Math.max(1, now.left(s)), now.total, most, now.need(), 0, 0, -2000, 0));
    }

    // ---- Щотіка ----

    static void tick(MinecraftServer s) {
        if (now == null) {
            if (s.getTicks() % 100 == 0) wild(s);
            return;
        }
        List<ServerPlayerEntity> all = all(s);
        ServerPlayerEntity fake = now.fake == null ? null : s.getPlayerManager().getPlayer(now.fake);
        if (all.size() < 2 || now.fake != null && fake == null) {
            for (ServerPlayerEntity p : all) p.sendMessage(Text.translatable("impostor.shadowself.gone").withColor(ShadowSelf.VIOLET), false);
            over(s);
            return;
        }
        int t = s.getTicks() - now.start;
        if (t >= now.total) {
            timeUp(s, all, fake);
            return;
        }
        if (now.votes.keySet().removeIf(id -> s.getTicks() - now.votedAt.getOrDefault(id, 0) > 20 * 90)) show(s);
        if (t % 200 == 0) show(s);
        if (fake != null) {
            spoil(s, all, fake);
            if (t == now.nextTell - WARN) ServerPlayNetworking.send(fake, new Net.Tell(fake.getId(), 0, WARN, 0));
            if (t >= now.nextTell) {
                now.nextTell = t + 20 * 15 + fake.getRandom().nextInt(20 * 14);
                tell(all, fake);
                now.tells++;
            }
        }
        if (now.spoilt != null && s.getTicks() >= now.spoilAt) {
            ServerPlayerEntity o = s.getPlayerManager().getPlayer(now.spoilt);
            now.spoilt = null;
            if (o != null) tell(all, o);
        }
    }

    private static void tell(List<ServerPlayerEntity> all, ServerPlayerEntity who) {
        boolean runs = who.getVelocity().horizontalLengthSquared() > 0.002 || who.isSprinting();
        int[] can = runs ? new int[]{FLIP, STUCK, STUCK, SWELL} : new int[]{WAVE, WAVE, FLIP, SWELL, REACH, REACH, EYES};
        show(all, who, can[who.getRandom().nextInt(can.length)]);
    }

    /** Тінь who робить не те; бачать усі, хто в грі. */
    public static void show(List<ServerPlayerEntity> all, ServerPlayerEntity who, int what) {
        for (ServerPlayerEntity p : all) ServerPlayNetworking.send(p, new Net.Tell(who.getId(), what, 0, TELL));
    }

    /** Підмінений стає на чужу тінь навприсядки: за мить схибить уже вона. */
    private static void spoil(MinecraftServer s, List<ServerPlayerEntity> all, ServerPlayerEntity fake) {
        ServerPlayerEntity on = null;
        if (fake.isSneaking() && now.spoils > 0 && now.spoilt == null) for (ServerPlayerEntity o : all) {
            if (o == fake || o.getWorld() != fake.getWorld()) continue;
            float[] way = Slant.of(fake.getServerWorld(), o.getPos(), 1);
            Vec3d a = o.getPos(), b = way == null ? a : a.add(way[0] * 1.9, 0, way[1] * 1.9);
            double dx = b.x - a.x, dz = b.z - a.z, l = dx * dx + dz * dz, k = l < 1e-4 ? 0 : MathHelper.clamp(((fake.getX() - a.x) * dx + (fake.getZ() - a.z) * dz) / l, 0, 1);
            if (Math.hypot(fake.getX() - a.x - dx * k, fake.getZ() - a.z - dz * k) < 0.95 && Math.abs(fake.getY() - o.getY()) < 1.5) on = o;
        }
        now.still = on == null ? 0 : now.still + 1;
        if (on == null || now.still < SPOIL) return;
        now.still = 0;
        now.spoils--;
        now.spoilt = on.getUuid();
        now.spoilAt = s.getTicks() + 20 * 4 + fake.getRandom().nextInt(20 * 5);
        ShadowLogic.say(fake, "impostor_spoilt", on.getName());
        ServerPlayNetworking.send(fake, new Net.Reply(Text.translatable("say.shadowself.impostor.spoilt"), 0xFF9AA6));
    }

    // ---- Вказати ----

    /** Навприсядки порожньою рукою: «це не він». */
    public static boolean point(ServerPlayerEntity p, ServerPlayerEntity at) {
        if (now == null || p == at || !now.all.contains(p.getUuid()) || !now.all.contains(at.getUuid())) return false;
        MinecraftServer s = p.getServer();
        if (s.getTicks() < now.rested.getOrDefault(p.getUuid(), 0)) {
            ShadowLogic.say(p, "impostor_wait", (now.rested.get(p.getUuid()) - s.getTicks()) / 20 + 1);
            return true;
        }
        if (at.getUuid().equals(now.votes.get(p.getUuid()))) return true;
        now.votes.put(p.getUuid(), at.getUuid());
        now.votedAt.put(p.getUuid(), s.getTicks());
        int n = 0;
        // Голос самого підміненого видно всім, але важить він лише тоді, коли інших забагато
        for (Map.Entry<UUID, UUID> v : now.votes.entrySet()) if (v.getValue().equals(at.getUuid()) && (now.all.size() > 3 || !v.getKey().equals(now.fake))) n++;
        ShadowLogic.sound(at, SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.6f);
        for (ServerPlayerEntity o : all(s)) o.sendMessage(Text.translatable("impostor.shadowself.points", p.getName(), at.getName(), Math.min(n, now.need()), now.need()).withColor(0xFFD98A), false);
        show(s);
        if (n >= now.need()) judge(s, at);
        return true;
    }

    private static void judge(MinecraftServer s, ServerPlayerEntity at) {
        List<ServerPlayerEntity> all = all(s), by = new ArrayList<>();
        for (ServerPlayerEntity p : all) if (at.getUuid().equals(now.votes.get(p.getUuid()))) by.add(p);
        if (at.getUuid().equals(now.fake)) {
            caught(s, all, by, at);
            return;
        }
        now.wrong++;
        now.votes.clear();
        ShadowLogic.fx(at, Net.Fx.at(Net.FX_RING, at.getPos(), 3.4f, 1, 18));
        for (ServerPlayerEntity p : by) { // власна тінь ображена: сили лишила на денці
            ShadowData d = ShadowData.get(p);
            d.energy *= 0.2f;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1, false, false, true));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 200, 0, false, false, true));
            now.rested.put(p.getUuid(), s.getTicks() + 20 * 40);
            ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.7f);
        }
        for (ServerPlayerEntity p : all) p.sendMessage(Text.translatable("impostor.shadowself.wrong", at.getName()).withColor(0xFF9AA6), false);
        if (now.wrong >= 2) timeUp(s, all, now.fake == null ? null : s.getPlayerManager().getPlayer(now.fake));
        else show(s);
    }

    /** Знайшли: чуже виривається з-під ніг, а справжній вертається й б'ється разом з усіма. */
    private static void caught(MinecraftServer s, List<ServerPlayerEntity> all, List<ServerPlayerEntity> by, ServerPlayerEntity at) {
        over(s);
        ServerWorld w = at.getServerWorld();
        ShadowLogic.fx(at, Net.Fx.at(Net.FX_BURST, at.getPos().add(0, 0.6, 0), 3, 2, 15));
        ShadowLogic.puddle(at, 2.4f, 44);
        ShadowLogic.sound(at, SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, 0.5f);
        Vec3d back = Skills.ground(w, at.getPos().add(Vec3d.fromPolar(0, at.getYaw() + 180).multiply(1.8)));
        int level = 0;
        for (ServerPlayerEntity p : all) level += ShadowData.get(p).level;
        int mean = level / all.size();
        ShadowTasks.run(t -> {
            if (t < 16) return true;
            Changeling c = Changeling.risen(w, back, at.getYaw() + 180, mean + 3 * (all.size() - 1));
            if (!by.isEmpty()) c.setTarget(by.get(0));
            return false;
        });
        for (ServerPlayerEntity p : all) {
            p.sendMessage(Text.translatable("impostor.shadowself.caught", at.getName()).withColor(0xFFD98A), false);
            ShadowLogic.speak(p, p == at ? "impostor.back" : "impostor.caught", 0);
            if (p == at) continue;
            ShadowLogic.task(p, "impostor", 0.18f);
            Path.done(p, Path.EXPOSE);
            for (int i = 0; i < 2; i++) p.getInventory().offerOrDrop(new net.minecraft.item.ItemStack(ModItems.ESSENCE));
        }
        if (!by.isEmpty()) Commune.warm(by.get(0), "exposed", 8, at.getName());
    }

    private static void timeUp(MinecraftServer s, List<ServerPlayerEntity> all, ServerPlayerEntity fake) {
        int wrong = now.wrong;
        over(s);
        for (ServerPlayerEntity p : all) {
            p.sendMessage((fake == null ? Text.translatable("impostor.shadowself.nobody") : Text.translatable("impostor.shadowself.outwitted", fake.getName())).withColor(fake == null ? 0x9BE8B0 : 0xFF9AA6), false);
            ShadowLogic.sound(p, fake == null ? SoundEvents.BLOCK_BELL_USE : ModSounds.WHISPER, 0.6f);
            if (fake == null && wrong == 0) ShadowLogic.task(p, "impostor", 0.1f); // повірили одне одному
        }
        if (fake == null) return;
        ShadowLogic.fx(fake, Net.Fx.on(Net.FX_COMBO, fake, 1.4f, 0, 26));
        ShadowLogic.speak(fake, "impostor.won", 0xFF9AA6);
        ShadowLogic.task(fake, "impostor", 0.22f);
        for (int i = 0; i < 4; i++) fake.getInventory().offerOrDrop(new net.minecraft.item.ItemStack(ModItems.ESSENCE));
        Path.done(fake, Path.OUTWIT);
    }

    /** Обірвати гру: для показу. */
    public static void stop(MinecraftServer s) {
        if (now != null) over(s);
    }

    private static void over(MinecraftServer s) {
        for (ServerPlayerEntity p : all(s)) {
            ServerPlayNetworking.send(p, new Net.Circle(List.of(), false));
            ServerPlayNetworking.send(p, Net.Quest.NONE);
        }
        now = null;
    }

    // ---- Саме собою ----

    /** Деколи, опівночі, коли гурт сидить разом, хтось потай міняється без жодного запитання. Правило світу це вимикає. */
    private static void wild(MinecraftServer s) {
        ServerWorld w = s.getOverworld();
        if (!Rules.on(w, Rules.Rule.IMPOSTOR) || s.getCurrentPlayerCount() < 3 || !w.isNight()) return;
        long day = Rifts.day(w), was = w.getAttachedOrElse(last, -10L);
        if (tried == day || day - was < 3 && was <= day) return;
        for (ServerPlayerEntity p : w.getPlayers()) {
            List<ServerPlayerEntity> with = circle(p);
            with.removeIf(q -> q.isCreative() || ShadowData.get(q).level < 3 || ShadowData.get(q).rift != null || ShadowData.get(q).boss != null);
            if (with.size() < 3) continue;
            tried = day;
            if (w.random.nextInt(4) == 0) begin(with, with.get(w.random.nextInt(with.size())), LASTS);
            return;
        }
    }

    /** Для перевірки: чужа тінь схибить через стільки тіків. */
    public static void hurry(MinecraftServer s, int tell, int end) {
        if (now == null) return;
        now.nextTell = s.getTicks() - now.start + tell;
        if (end > 0) {
            Game g = new Game(s.getTicks() - now.total + end, now.total);
            g.all.addAll(now.all);
            g.fake = now.fake;
            g.wrong = now.wrong;
            g.nextTell = 1 << 30;
            now = g;
        }
    }
}
