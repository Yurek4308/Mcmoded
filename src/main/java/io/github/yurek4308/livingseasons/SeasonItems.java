package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Instruments that tell the season and the weather while they are held, and the sled. */
public final class SeasonItems {
	public static final Item CALENDAR = register("calendar", new Item(new Item.Properties()));
	public static final Item SEASON_CLOCK = register("season_clock", new Item(new Item.Properties()));
	public static final Item THERMOMETER = register("thermometer", new Item(new Item.Properties()));
	public static final Item BAROMETER = register("barometer", new Item(new Item.Properties()));
	public static final Item SLED = register("sled", new SledItem(new Item.Properties().stacksTo(1)));

	public static final Item MUD_BALL = register("mud_ball", new MudBallItem(new Item.Properties().stacksTo(16)));

	private SeasonItems() {
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.addAfter(Items.CLOCK, SEASON_CLOCK, CALENDAR, THERMOMETER, BAROMETER);
			entries.accept(SLED);
			entries.addAfter(Items.SNOWBALL, MUD_BALL);
		});
	}
}
