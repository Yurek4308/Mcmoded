package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** What 1.10 brought: rinks, frozen waterfalls, branches the gale broke off, and skis; and the fishing net of 1.11. */
public final class ColdThings {
	/** Shallow water on flat ground frozen smooth: the best ice for skating. */
	public static final Block RINK_ICE = block("rink_ice", new RinkIceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).friction(0.989F)
			.randomTicks().strength(0.5F).sound(SoundType.GLASS).noOcclusion()));
	/** Falling water frozen in a hard frost, a column or a sheet of ice that turns back into water in the thaw. */
	public static final Block FROZEN_FALL = block("frozen_fall", new FrozenFallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).friction(0.98F)
			.randomTicks().strength(0.5F).sound(SoundType.GLASS).noOcclusion().noLootTable().forceSolidOn()));
	/** A branch that a gale tore off a tree. */
	public static final Block FALLEN_BRANCH = block("fallen_branch", new FallenBranchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
			.strength(0.3F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY)));

	/** 1.11: a net set in water, which fish swim into by themselves. */
	public static final Block FISHING_NET = block("fishing_net", new FishingNetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOL)
			.strength(0.4F).sound(SoundType.WOOL).noOcclusion().noCollission().randomTicks().pushReaction(PushReaction.DESTROY)));
	public static final Item FISHING_NET_ITEM = item("fishing_net", new net.minecraft.world.item.BlockItem(FISHING_NET, new Item.Properties()));

	/** Worn instead of boots: fast over snow, slow anywhere else. */
	public static final Item SKIS = item("skis", new ClothesItem("skis", Clothes.BOOTS, 0.5F, -1.0F, 0x9A6438, new Item.Properties().stacksTo(1)));

	private ColdThings() {
	}

	private static <T extends Block> T block(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(SKIS);
			entries.accept(FISHING_NET_ITEM);
		});
	}
}
