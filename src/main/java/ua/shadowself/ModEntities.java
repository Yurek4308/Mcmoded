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

    public static final EntityType<RebelShadow> REBEL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rebel"),
            EntityType.Builder.<RebelShadow>create(RebelShadow::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(8).makeFireImmune().disableSaving().build("rebel"));

    public static final EntityType<RiftShade> SHADE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift_shade"),
            EntityType.Builder.<RiftShade>create(RiftShade::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(8).makeFireImmune().disableSaving().build("rift_shade"));

    public static final EntityType<RiftLord> LORD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift_lord"),
            EntityType.Builder.<RiftLord>create(RiftLord::new, SpawnGroup.MONSTER)
                    .dimensions(0.7f, 1.95f).maxTrackingRange(10).makeFireImmune().disableSaving().build("rift_lord"));

    public static final EntityType<RiftEntity> RIFT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift"),
            EntityType.Builder.<RiftEntity>create(RiftEntity::new, SpawnGroup.MISC)
                    .dimensions(1.6f, 3.4f).maxTrackingRange(10).makeFireImmune().disableSaving().build("rift"));

    public static final EntityType<ShadowSteed> STEED = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("steed"),
            EntityType.Builder.<ShadowSteed>create(ShadowSteed::new, SpawnGroup.MISC)
                    .dimensions(0.95f, 1.6f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("steed"));

    public static final EntityType<AbyssWhale> WHALE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("whale"),
            EntityType.Builder.<AbyssWhale>create(AbyssWhale::new, SpawnGroup.MISC)
                    .dimensions(4.2f, 3.2f).maxTrackingRange(14).trackingTickInterval(20)
                    .makeFireImmune().disableSaving().build("whale"));

    public static final EntityType<AbyssEcho> ECHO = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("echo"),
            EntityType.Builder.<AbyssEcho>create(AbyssEcho::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("echo"));

    public static final EntityType<FirstLight> FIRST = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("first"),
            EntityType.Builder.<FirstLight>create(FirstLight::new, SpawnGroup.MONSTER)
                    .dimensions(0.7f, 1.95f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("first"));

    public static void init() {
        FabricDefaultAttributeRegistry.register(FIRST, FirstLight.createAttributes());
        FabricDefaultAttributeRegistry.register(ECHO, AbyssEcho.createAttributes());
        FabricDefaultAttributeRegistry.register(STEED, ShadowSteed.createAttributes());
        FabricDefaultAttributeRegistry.register(LORD, RiftLord.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADE, RiftShade.createAttributes());
        FabricDefaultAttributeRegistry.register(REBEL, RebelShadow.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADOW, ShadowEntity.createAttributes());
    }
}
