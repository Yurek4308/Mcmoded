package ua.shadowself;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;

public class ModBlocks {
    public static final Block WELL = Registry.register(Registries.BLOCK, ShadowSelf.id("shadow_well"), new ShadowWell(AbstractBlock.Settings.create()
            .mapColor(MapColor.DEEPSLATE_GRAY).strength(3.5f, 6).requiresTool().sounds(BlockSoundGroup.DEEPSLATE_TILES).luminance(s -> 3).nonOpaque()));
    public static final BlockEntityType<ShadowWell.Entity> WELL_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, ShadowSelf.id("shadow_well"),
            BlockEntityType.Builder.create(ShadowWell.Entity::new, WELL).build(null));

    static void init() {
        AbyssBlocks.init();
        Registry.register(Registries.FEATURE, ShadowSelf.id("shrine"), new Shrine(DefaultFeatureConfig.CODEC));
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Feature.SURFACE_STRUCTURES, RegistryKey.of(RegistryKeys.PLACED_FEATURE, ShadowSelf.id("shrine")));
    }
}
