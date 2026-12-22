package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** What belongs to the ice and the snow: freezing rain, igloos, hot springs in the mountains, skates, winter fish and drifting ice. */
public final class WinterThings {
	public static final Block GLAZE = block("glaze", new GlazeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(0.1F)
			.friction(0.98F).sound(SoundType.GLASS).noCollission().noOcclusion().replaceable().noLootTable().pushReaction(PushReaction.DESTROY)));
	public static final Block SNOW_BRICKS = block("snow_bricks", new SnowBricks.Bricks(snow()));
	public static final Block SNOW_BRICK_STAIRS = block("snow_brick_stairs", new SnowBricks.Stairs(SNOW_BRICKS.defaultBlockState(), snow()));
	public static final Block SNOW_BRICK_SLAB = block("snow_brick_slab", new SnowBricks.Slab(snow()));
	/** The pale crust that hot water leaves around a spring. It stays warm and glows faintly. */
	public static final Block HOT_SPRING_STONE = block("hot_spring_stone", new Block(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE)
			.instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(1.2F).sound(SoundType.CALCITE).lightLevel(state -> 3)));
	/** A thin stream of meltwater that runs down a sunny slope in the thaw. */
	public static final Block MELTWATER = block("meltwater", new MeltwaterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).strength(0.0F)
			.noCollission().noOcclusion().replaceable().noLootTable().sound(SoundType.EMPTY).pushReaction(PushReaction.DESTROY)));

	public static final Item SNOW_BRICKS_ITEM = item("snow_bricks", new BlockItem(SNOW_BRICKS, new Item.Properties()));
	public static final Item SNOW_BRICK_STAIRS_ITEM = item("snow_brick_stairs", new BlockItem(SNOW_BRICK_STAIRS, new Item.Properties()));
	public static final Item SNOW_BRICK_SLAB_ITEM = item("snow_brick_slab", new BlockItem(SNOW_BRICK_SLAB, new Item.Properties()));
	public static final Item HOT_SPRING_STONE_ITEM = item("hot_spring_stone", new BlockItem(HOT_SPRING_STONE, new Item.Properties()));
	public static final Item SKATES = item("skates", new ClothesItem("skates", Clothes.BOOTS, 1.0F, -1.0F, 0x3A2E2A, new Item.Properties().stacksTo(1)));
	/** Fish that only bite under the ice. */
	public static final Item BURBOT = item("burbot", new Item(new Item.Properties().food(fish(2, 0.1F))));
	public static final Item COOKED_BURBOT = item("cooked_burbot", new Item(new Item.Properties().food(fish(7, 0.8F))));
	public static final Item PERCH = item("perch", new Item(new Item.Properties().food(fish(2, 0.1F))));
	public static final Item COOKED_PERCH = item("cooked_perch", new Item(new Item.Properties().food(fish(5, 0.6F))));

	public static final EntityType<IceFloeEntity> ICE_FLOE = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("ice_floe"),
			EntityType.Builder.<IceFloeEntity>of(IceFloeEntity::new, MobCategory.MISC).sized(2.0F, 0.35F).clientTrackingRange(10).noSummon()
					.build("livingseasons_ice_floe"));

	private WinterThings() {
	}

	private static BlockBehaviour.Properties snow() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5F).sound(SoundType.SNOW);
	}

	private static FoodProperties fish(int nutrition, float saturation) {
		return new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
	}

	private static <T extends Block> T block(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> entries.accept(SNOW_BRICKS_ITEM));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
			entries.accept(SNOW_BRICK_STAIRS_ITEM);
			entries.accept(SNOW_BRICK_SLAB_ITEM);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> entries.addAfter(Items.CALCITE, HOT_SPRING_STONE_ITEM));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(SKATES));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> entries.addAfter(Items.COOKED_SALMON, PERCH, COOKED_PERCH, BURBOT, COOKED_BURBOT));
	}
}
