package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** What 1.12 brought: the fireplace, and the lights and snowmen of the New Year winter. */
public final class HomeThings {
	/** Bright enough that the lights shine at night and light up the needles round them. */
	public static final int GARLAND_LIGHT = 11;
	public static final int LIGHTS_LIGHT = 11;
	/** A stone fireplace that burns the wood put into it. */
	public static final Block FIREPLACE = block("fireplace", new FireplaceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
			.instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(2.0F, 6.0F).sound(SoundType.STONE)
			.lightLevel(state -> state.getValue(FireplaceBlock.LIT) ? 13 : 0).noOcclusion()));
	public static final Item FIREPLACE_ITEM = item("fireplace", new BlockItem(FIREPLACE, new Item.Properties()));
	/** Spruce leaves with lights wound through them. */
	public static final Block GARLAND = block("garland_spruce_leaves", new GarlandLeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES)
			.lightLevel(state -> GARLAND_LIGHT)));
	/** Coloured lights along a wall. */
	public static final Block STRING_LIGHTS = block("string_lights", new StringLightsBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW)
			.noCollission().instabreak().sound(SoundType.WOOL).lightLevel(state -> LIGHTS_LIGHT).pushReaction(PushReaction.DESTROY)));
	public static final Item STRING_LIGHTS_ITEM = item("string_lights", new BlockItem(STRING_LIGHTS, new Item.Properties()));
	/** A snowman of three balls of snow. */
	public static final Block SNOWMAN = block("snowman", new SnowmanBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.4F)
			.sound(SoundType.SNOW).randomTicks().noOcclusion().pushReaction(PushReaction.DESTROY)));
	public static final Item SNOWMAN_ITEM = item("snowman", new BlockItem(SNOWMAN, new Item.Properties()));

	private HomeThings() {
	}

	private static <T extends Block> T block(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
			entries.accept(FIREPLACE_ITEM);
			entries.accept(STRING_LIGHTS_ITEM);
			entries.accept(SNOWMAN_ITEM);
		});
	}
}
