package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Наскільки моторошно можна цьому гравцеві: 100 - усе, 50 - м'якше й рідше, 0 - нічого такого.
 * Діє менше з двох: його власне налаштування й правило світу.
 */
public final class Nerve {
    private static AttachmentType<Integer> own;

    private Nerve() {
    }

    static void init() {
        own = AttachmentRegistry.create(ShadowSelf.id("nerve"), b -> b.persistent(Codec.INT).copyOnDeath());
    }

    public static void set(ServerPlayerEntity p, int v) {
        v = v <= 0 ? 0 : v < 100 ? 50 : 100;
        p.setAttached(own, v);
        if (v == 0) Stalker.calm(p);
    }

    public static int of(ServerPlayerEntity p) {
        return Math.min(p.getAttachedOrElse(own, 100), Rules.get(p.getServer(), Rules.Rule.SCARE));
    }

    /** Чи може щось таке статися з ним зараз. М'який рівень пропускає кожне друге. */
    static boolean may(ServerPlayerEntity p) {
        int n = of(p);
        return n >= 100 || n > 0 && p.getRandom().nextInt(2) == 0;
    }

    /** Він іде лише за тими, хто не проти, і не приходить, коли поруч хтось проти. */
    static boolean bold(ServerPlayerEntity p, double r) {
        if (of(p) == 0) return false;
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o != p && !o.isSpectator() && of(o) == 0 && o.squaredDistanceTo(p) < r * r) return false;
        return true;
    }
}
