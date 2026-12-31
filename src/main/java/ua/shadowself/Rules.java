package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Правила світу з екрана налаштувань. Зберігаються разом зі світом, міняти їх може господар світу або оператор сервера. */
public final class Rules {
    public enum Rule {
        /** Скільки досвіду дістає тінь. */
        XP(100, 50, 100, 200, 300),
        /** Як часто відлітають кінцівки: це те саме ігрове правило, що й у команді. */
        LIMBS(100, 0, 50, 100, 200),
        /** Як часто вночі відкриваються розломи. */
        RIFTS(100, 0, 50, 100),
        /** Які міцні чужі тіні, гончі й мурена. */
        FOES(100, 75, 100, 150, 200),
        /** Чи полюють у Безодні хижаки. */
        HUNTERS(100, 0, 100),
        /** Чи лізуть чужі до Лігва. */
        RAIDS(100, 0, 100),
        /** Чи може тінь донести тіло після смертельного удару. */
        CARRY(100, 0, 100),
        /** Як часто щось сниться. */
        DREAMS(100, 0, 50, 100),
        /** Чи приходять гості зі старих світів. */
        GUESTS(100, 0, 100),
        /** Чи трапляються самі дива: зірки, потяг, пліткарі, хтось під ліжком і у вікні. */
        WONDERS(100, 0, 50, 100),
        /** Чи може вночі когось із гурту підмінити само. */
        IMPOSTOR(100, 0, 100),
        /** Чи лишається тінь удома, коли гравець вийшов. */
        KEEPER(100, 0, 100),
        /** Наскільки моторошним може бути світ для всіх; кожен ще має своє налаштування. */
        SCARE(100, 0, 50, 100),
        /** Як б'ються вороги: поодинокими ударами, зв'язками чи зовсім без жалю. */
        WITS(100, 0, 100, 200);

        public final int usual;
        public final int[] choices;

        Rule(int usual, int... choices) {
            this.usual = usual;
            this.choices = choices;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static AttachmentType<Map<String, Integer>> type;

    private Rules() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("rules"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> send(handler.player)));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (e instanceof net.minecraft.entity.mob.HostileEntity m && m.getClass().getPackageName().equals("ua.shadowself") && !(e instanceof Calm)) company(m, w);
        });
    }

    public static int get(MinecraftServer s, Rule r) {
        if (r == Rule.LIMBS) return s.getGameRules().getInt(Limbs.percent);
        Map<String, Integer> all = s.getOverworld().getAttached(type);
        return all == null ? r.usual : all.getOrDefault(r.id(), r.usual);
    }

    static float part(ServerWorld w, Rule r) {
        return get(w.getServer(), r) / 100f;
    }

    static boolean on(ServerWorld w, Rule r) {
        return get(w.getServer(), r) > 0;
    }

    private static boolean may(ServerPlayerEntity p) {
        return p.hasPermissionLevel(2) || p.getServer().isHost(p.getGameProfile());
    }

    public static void set(ServerPlayerEntity p, int rule, int value) {
        if (!may(p) || rule < 0 || rule >= Rule.values().length) return;
        Rule r = Rule.values()[rule];
        boolean known = false;
        for (int c : r.choices) known |= c == value;
        if (!known) return;
        MinecraftServer s = p.getServer();
        if (r == Rule.LIMBS) s.getGameRules().get(Limbs.percent).set(value, s);
        else {
            Map<String, Integer> all = new HashMap<>(s.getOverworld().getAttachedOrElse(type, Map.of()));
            all.put(r.id(), value);
            s.getOverworld().setAttached(type, all);
        }
        for (ServerPlayerEntity each : s.getPlayerManager().getPlayerList()) send(each);
    }

    private static void send(ServerPlayerEntity p) {
        List<Integer> all = new ArrayList<>();
        for (Rule r : Rule.values()) all.add(get(p.getServer(), r));
        if (ServerPlayNetworking.canSend(p, Net.Laws.ID)) ServerPlayNetworking.send(p, new Net.Laws(all, may(p)));
    }

    /** Міцність ворога за правилом світу. */
    private static final String MET = "shadowself.met";

    /**
     * Чужі тіні й боси мода міцнішають від гурту: що більше гравців поруч у ту мить, коли вони з'явились, то більше життя,
     * а шкода росте ледь-ледь, щоб один удар не вбивав того, кому просто не пощастило.
     */
    static void company(LivingEntity e, ServerWorld w) {
        if (e.getCommandTags().contains(MET)) return;
        e.addCommandTag(MET);
        int wits = part(w, Rule.WITS) >= 2 ? 2 : on(w, Rule.WITS) ? 1 : 0;
        if (wits > 0) tougher(e, wits == 1 ? 1.2f : 1.5f, wits == 1 ? 1.1f : 1.3f);
        int n = 0;
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.squaredDistanceTo(e) < 56 * 56) n++;
        crowd(e, n);
    }

    private static void tougher(LivingEntity e, float health, float harm) {
        var hp = e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        var hit = e.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        float part = e.getHealth() / e.getMaxHealth();
        hp.setBaseValue(hp.getBaseValue() * health);
        if (hit != null) hit.setBaseValue(hit.getBaseValue() * harm);
        e.setHealth(e.getMaxHealth() * part);
    }

    public static void crowd(LivingEntity e, int n) {
        if (n < 2) return;
        n = Math.min(n, 6);
        var hp = e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        var hit = e.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        float part = e.getHealth() / e.getMaxHealth();
        hp.setBaseValue(hp.getBaseValue() * (1 + 0.55 * (n - 1)));
        if (hit != null) hit.setBaseValue(hit.getBaseValue() * (1 + 0.07 * (n - 1)));
        e.setHealth(e.getMaxHealth() * part);
    }

    static void harden(LivingEntity e, ServerWorld w) {
        float k = part(w, Rule.FOES);
        if (k == 1) return;
        var hp = e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        var hit = e.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        hp.setBaseValue(hp.getBaseValue() * k);
        if (hit != null) hit.setBaseValue(hit.getBaseValue() * (1 + k) / 2);
        e.setHealth(e.getMaxHealth());
    }
}
