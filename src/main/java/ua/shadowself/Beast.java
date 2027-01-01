package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Бестіарій: хто водиться в моді. Сторінка відкривається, коли гравець уперше побачив істоту зблизька або здолав її. */
public enum Beast {
    SHADE(true, () -> ModEntities.SHADE), REBEL(true, () -> ModEntities.REBEL), HOLLOW(true, () -> ModEntities.HOLLOW), CHANGELING(true, () -> ModEntities.CHANGELING), SWARM(true, () -> ModEntities.SWARM),
    LURE(true, () -> ModEntities.FALSE_LIGHT), BLIND(true, () -> ModEntities.SIGHTLESS), STALKER(true, () -> ModEntities.STALKER), HOUND(true, () -> ModEntities.HOUND), EEL(true, () -> ModEntities.EEL), LORD(true, () -> ModEntities.LORD), FIRST(true, () -> ModEntities.FIRST),
    SNAIL(false, () -> ModEntities.SNAIL), PAL(false, () -> ModEntities.PAL), DEER(false, () -> ModEntities.DEER), FOX(false, () -> ModEntities.FOX), CRANE(false, () -> ModEntities.CRANE), JELLY(false, () -> ModEntities.JELLY), WHALE(false, () -> ModEntities.WHALE), CAT(false, () -> ModEntities.SHADE_CAT),
    AVENGER(true, () -> ModEntities.AVENGER), TRACKER(true, () -> ModEntities.TRACKER), VEILED(true, () -> ModEntities.VEILED), BROOD(false, () -> ModEntities.BROOD), HUSH(true, () -> ModEntities.HUSH), RIME(true, () -> ModEntities.RIME), STRAW(true, () -> ModEntities.STRAW), RECKONER(true, () -> ModEntities.RECKONER), LIMNER(true, () -> ModEntities.LIMNER), NAMELESS(true, () -> ModEntities.NAMELESS), STILTER(true, () -> ModEntities.STILTER), DIVER(true, () -> ModEntities.DIVER), ISLE(false, () -> ModEntities.ISLE_FISH), TWAIN(true, () -> ModEntities.TWAIN), SMITHY(true, () -> ModEntities.SMITHY), SQUALL(true, () -> ModEntities.SQUALL), CURATOR(true, () -> ModEntities.CURATOR);

    public final boolean foe;
    private final Supplier<EntityType<?>> type;

    Beast(boolean foe, Supplier<EntityType<?>> type) {
        this.foe = foe;
        this.type = type;
    }

    public EntityType<?> type() {
        return type.get();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Beast of(Entity e) {
        for (Beast b : values()) if (b.type() == e.getType()) return b;
        return null;
    }

    private static AttachmentType<Long> seen;
    private static AttachmentType<Map<String, Integer>> kills;

    static void init() {
        seen = AttachmentRegistry.create(ShadowSelf.id("beasts"), b -> b.persistent(Codec.LONG).copyOnDeath());
        kills = AttachmentRegistry.create(ShadowSelf.id("beast_kills"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath());
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((w, killer, killed) -> {
            if (killer instanceof ServerPlayerEntity p) fell(p, killed);
        });
    }

    private static void fell(ServerPlayerEntity p, LivingEntity e) {
        Beast b = of(e);
        if (b == null || e instanceof RebelShadow r && r.isClone()) return;
        Map<String, Integer> all = new HashMap<>(p.getAttachedOrElse(kills, Map.of()));
        all.merge(b.id(), 1, Integer::sum);
        p.setAttached(kills, all);
        p.setAttached(seen, p.getAttachedOrElse(seen, 0L) | 1L << b.ordinal());
        send(p);
    }

    /** Раз на секунду роззирається довкола. */
    static void tick(ServerPlayerEntity p) {
        if (p.age % 20 != 9 || p.isSpectator()) return;
        long was = p.getAttachedOrElse(seen, 0L), now = was;
        for (Entity e : p.getWorld().getOtherEntities(p, p.getBoundingBox().expand(26, 14, 26))) {
            Beast b = of(e);
            if (b != null && (now >> b.ordinal() & 1) == 0 && !e.isInvisible() && !(e instanceof Hush h && !h.shown()) && p.canSee(e)) now |= 1L << b.ordinal();
        }
        if (now == was) return;
        p.setAttached(seen, now);
        send(p);
        long fresh = now & ~was;
        for (Beast b : values()) if ((fresh >> b.ordinal() & 1) != 0) p.sendMessage(net.minecraft.text.Text.translatable("beast.shadowself.new", b.type().getName()).withColor(0xBFA8E0), false);
    }

    static void send(ServerPlayerEntity p) {
        ServerPlayNetworking.send(p, new Net.Beasts(p.getAttachedOrElse(seen, 0L), kills(p)));
    }

    /** Скільки разів кого здолано, у порядку переліку. */
    public static List<Integer> kills(ServerPlayerEntity p) {
        Map<String, Integer> all = p.getAttachedOrElse(kills, Map.of());
        List<Integer> n = new ArrayList<>();
        for (Beast b : values()) n.add(all.getOrDefault(b.id(), 0));
        return n;
    }

    /** Для перевірки: наче здолав їх стільки разів. */
    public static void beaten(ServerPlayerEntity p, int times) {
        Map<String, Integer> all = new HashMap<>();
        if (times > 0) for (Beast b : values()) if (b.foe) all.put(b.id(), times);
        p.setAttached(kills, all);
        send(p);
    }

    public static boolean knows(ServerPlayerEntity p, Beast b) {
        return (p.getAttachedOrElse(seen, 0L) >> b.ordinal() & 1) != 0;
    }

    /** Для перевірки: побачено все або нічого. */
    public static void all(ServerPlayerEntity p, boolean yes) {
        p.setAttached(seen, yes ? (1L << values().length) - 1 : 0L);
        send(p);
    }
}
