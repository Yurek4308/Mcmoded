package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Instruments that tell the season and the weather while they are held, the sled, warm clothes and tea. */
public final class SeasonItems {
	public static final Item CALENDAR = register("calendar", new Item(new Item.Properties()));
	public static final Item SEASON_CLOCK = register("season_clock", new Item(new Item.Properties()));
	public static final Item THERMOMETER = register("thermometer", new Item(new Item.Properties()));
	public static final Item BAROMETER = register("barometer", new Item(new Item.Properties()));
	public static final Item SLED = register("sled", new SledItem(new Item.Properties().stacksTo(1)));

	public static final Item MUD_BALL = register("mud_ball", new MudBallItem(new Item.Properties().stacksTo(16)));

	public static final Item WARM_HAT = clothes(Clothes.HAT);
	public static final Item SCARF = clothes(Clothes.SCARF);
	public static final Item MITTENS = clothes(Clothes.MITTENS);
	public static final Item FELT_BOOTS = clothes(Clothes.BOOTS);

	/** Keeps the cold out for a while after a hot drink. */
	public static final Holder<MobEffect> WARMED = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("warmed"),
			new MobEffect(MobEffectCategory.BENEFICIAL, 0xE8913A) {
			});
	public static final Item COLD_HERB_TEA = tea("cold_herb_tea", 0, 1, 0.2F);
	public static final Item HERB_TEA = tea("herb_tea", 4 * 1200, 3, 0.5F);
	public static final Item COLD_BERRY_TEA = tea("cold_berry_tea", 0, 2, 0.2F);
	public static final Item BERRY_TEA = tea("berry_tea", 6 * 1200, 5, 0.5F);

	private SeasonItems() {
	}

	private static Item clothes(Clothes kind) {
		return register(kind.id, new ClothesItem(kind, new Item.Properties().stacksTo(1)));
	}

	private static Item tea(String name, int warmsFor, int nutrition, float saturation) {
		FoodProperties drink = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build();
		return register(name, new TeaItem(warmsFor, new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE).food(drink)));
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.addAfter(Items.CLOCK, SEASON_CLOCK, CALENDAR, THERMOMETER, BAROMETER);
			entries.accept(SLED);
			entries.accept(WARM_HAT);
			entries.accept(SCARF);
			entries.accept(MITTENS);
			entries.accept(FELT_BOOTS);
			entries.addAfter(Items.SNOWBALL, MUD_BALL);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries ->
				entries.addAfter(Items.HONEY_BOTTLE, COLD_HERB_TEA, HERB_TEA, COLD_BERRY_TEA, BERRY_TEA));
	}
}
