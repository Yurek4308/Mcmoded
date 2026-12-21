package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.Arrays;
import java.util.List;

/** What makes hot days a joy: jumping into the water, a nap in the hammock, swimwear and a ring to float in. */
public final class Leisure {
	public static final Block HAMMOCK = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("hammock"),
			new HammockBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.3F).sound(SoundType.WOOL).noCollission().noOcclusion()
					.forceSolidOff().ignitedByLava().pushReaction(PushReaction.DESTROY)));
	public static final Item HAMMOCK_ITEM = item("hammock", new HammockItem(HAMMOCK, new Item.Properties().stacksTo(16)));
	public static final BlockEntityType<HammockBlockEntity> HAMMOCK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("hammock"),
			BlockEntityType.Builder.of(HammockBlockEntity::new, HAMMOCK).build(null));
	public static final EntityType<HammockSeat> HAMMOCK_SEAT = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("hammock_seat"),
			EntityType.Builder.<HammockSeat>of(HammockSeat::new, MobCategory.MISC).sized(0.3F, 0.3F).fireImmune().noSummon().clientTrackingRange(10)
					.build("livingseasons_hammock_seat"));
	public static final EntityType<SwimRingEntity> SWIM_RING = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("swim_ring"),
			EntityType.Builder.<SwimRingEntity>of(SwimRingEntity::new, MobCategory.MISC).sized(1.2F, 0.4F).eyeHeight(0.35F).clientTrackingRange(10)
					.build("livingseasons_swim_ring"));
	/** One ring for each {@link RingDesign}. */
	public static final List<Item> SWIM_RINGS = Arrays.stream(RingDesign.values())
			.map(design -> item(design.id, new SwimRingItem(design, new Item.Properties().stacksTo(1)))).toList();
	public static final Item RUBBER_PATCH = item("rubber_patch", new Item(new Item.Properties()));

	private Leisure() {
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		LeisureSounds.init();
		Splashes.init();
		Naps.init();
		Swimwear.init();
		FlammableBlockRegistry.getDefaultInstance().add(HAMMOCK, 30, 60);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.addAfter(Items.PINK_BED, HAMMOCK_ITEM));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> SWIM_RINGS.forEach(entries::accept));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.addAfter(Items.HONEYCOMB, RUBBER_PATCH));
	}
}
