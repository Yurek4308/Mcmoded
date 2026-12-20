package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Blocks and items that come with rare events and with the seasons of the Nether and the End. */
public final class WonderBlocks {
	public static final Block METEORITE = register("meteorite", new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
			.requiresCorrectToolForDrops().strength(3.0F, 9.0F).sound(SoundType.BASALT)));
	public static final Block HOT_METEORITE = register("hot_meteorite", new HotMeteoriteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE)
			.requiresCorrectToolForDrops().strength(3.0F, 9.0F).sound(SoundType.BASALT).lightLevel(state -> 2 + 4 * state.getValue(HotMeteoriteBlock.HEAT))
			.emissiveRendering((state, level, pos) -> true).isValidSpawn((state, level, pos, type) -> type.fireImmune())));
	public static final Block METEORIC_ORE = register("meteoric_ore", new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
			.requiresCorrectToolForDrops().strength(5.0F, 9.0F).sound(SoundType.ANCIENT_DEBRIS).lightLevel(state -> 3)));

	public static final Item METEORITE_ITEM = item("meteorite", new BlockItem(METEORITE, new Item.Properties()));
	public static final Item METEORIC_ORE_ITEM = item("meteoric_ore", new BlockItem(METEORIC_ORE, new Item.Properties()));
	public static final Item METEORIC_IRON = item("meteoric_iron", new Item(new Item.Properties()));
	/** A stone that never cools down. It warms whoever carries it, wherever it is in the bag. */
	public static final Item EMBER_STONE = item("ember_stone", new TipItem(new Item.Properties().stacksTo(1).fireResistant()));

	private WonderBlocks() {
	}

	private static Block register(String name, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	/** Whether something in the bag keeps its bearer warm. */
	static boolean hasEmber(LivingEntity holder) {
		return holder instanceof Player player && player.getInventory().contains(stack -> stack.is(EMBER_STONE));
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries ->
				entries.addAfter(Items.ANCIENT_DEBRIS, METEORITE_ITEM, METEORIC_ORE_ITEM));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.addAfter(Items.RAW_GOLD, METEORIC_IRON));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(EMBER_STONE));
	}
}
