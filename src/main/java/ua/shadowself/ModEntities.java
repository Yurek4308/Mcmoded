package ua.shadowself;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public class ModEntities {
    public static final EntityType<ShadowEntity> SHADOW = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shadow"),
            EntityType.Builder.<ShadowEntity>create(ShadowEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(12).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("shadow"));

    public static final EntityType<ShadowBolt> BOLT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("bolt"),
            EntityType.Builder.<ShadowBolt>create(ShadowBolt::new, SpawnGroup.MISC)
                    .dimensions(0.35f, 0.35f).maxTrackingRange(6).trackingTickInterval(10)
                    .disableSaving().build("bolt"));

    public static void init() {
        FabricDefaultAttributeRegistry.register(SHADOW, ShadowEntity.createAttributes());
    }
}
