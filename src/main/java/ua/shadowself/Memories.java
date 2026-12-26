package ua.shadowself;

import net.minecraft.server.network.ServerPlayerEntity;

/** Пʼять спогадів Погаслих і дно. */
public final class Memories {
    private Memories() {
    }

    static void tick(ServerPlayerEntity p, ShadowData d, Abyss.Data a) {
    }

    /** Велике озеро посередині пристані. */
    static void bottom(ServerPlayerEntity p, Abyss.Data a) {
        a.busyUntil = p.getWorld().getTime() + 60;
        ShadowLogic.say(p, "abyss_shut", Integer.bitCount(a.memories), 5);
    }

    static void leave(ServerPlayerEntity p) {
    }

    static void fail(ServerPlayerEntity p) {
    }
}
