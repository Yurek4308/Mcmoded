package ua.shadowself.client;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import ua.shadowself.ShadowSelf;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Істоти мода поруч: перебираємо світ раз на тік, а не в кожному ефекті окремо. */
final class Near {
    static final List<Entity> OURS = new ArrayList<>();
    private static final Map<EntityType<?>, Boolean> KNOWN = new IdentityHashMap<>();

    private Near() {
    }

    static void tick(ClientWorld w) {
        OURS.clear();
        for (Entity e : w.getEntities()) if (KNOWN.computeIfAbsent(e.getType(), t -> Registries.ENTITY_TYPE.getId(t).getNamespace().equals(ShadowSelf.ID))) OURS.add(e);
    }

    static void clear() {
        OURS.clear();
    }
}
