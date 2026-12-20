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

/** Instruments that tell the season and the weather while they are held, the sled, clothes for winter and summer, and tea. */
public final class SeasonItems {
	public static final Item CALENDAR = register("calendar", new Item(new Item.Properties()));
	public static final Item SEASON_CLOCK = register("season_clock", new Item(new Item.Properties()));
	public static final Item THERMOMETER = register("thermometer", new Item(new Item.Properties()));
	public static final Item BAROMETER = register("barometer", new Item(new Item.Properties()));
	public static final Item SLED = register("sled", new SledItem(new Item.Properties().stacksTo(1)));

	public static final Item MUD_BALL = register("mud_ball", new MudBallItem(new Item.Properties().stacksTo(16)));

	public static final Item WARM_HAT = clothes("warm_hat", Clothes.HAT, 2.0F, -3.0F, 0xB5473C);
	public static final Item SCARF = clothes("scarf", Clothes.SCARF, 1.5F, -2.0F, 0x3F7FA6);
	public static final Item MITTENS = clothes("mittens", Clothes.MITTENS, 1.0F, -1.0F, 0xB5473C);
	public static final Item FELT_BOOTS = clothes("felt_boots", Clothes.BOOTS, 1.5F, -2.0F, 0x8C8479);
	public static final Item STRAW_HAT = clothes("straw_hat", Clothes.HAT, 0.0F, 1.0F, 0xE2C06A);
	public static final Item LINEN_SHIRT = clothes("linen_shirt", Clothes.SCARF, 0.0F, 4.0F, 0xF2ECDD);
	public static final Item SANDALS = clothes("sandals", Clothes.BOOTS, 0.0F, 2.0F, 0x9A6A3E);
	private static final Item[] CLOTHES = {WARM_HAT, SCARF, MITTENS, FELT_BOOTS, STRAW_HAT, LINEN_SHIRT, SANDALS};

	/** Keeps the cold out for a while after a hot drink. */
	public static final Holder<MobEffect> WARMED = effect("warmed", 0xE8913A);
	/** Makes heat and thirst easier to bear after a cold drink. */
	public static final Holder<MobEffect> REFRESHED = effect("refreshed", 0x58B8E8);
	public static final Item COLD_HERB_TEA = tea("cold_herb_tea", TeaItem.Kind.COLD, 3, 1, 0.2F);
	public static final Item HERB_TEA = tea("herb_tea", TeaItem.Kind.HOT, 4, 3, 0.5F);
	public static final Item COLD_BERRY_TEA = tea("cold_berry_tea", TeaItem.Kind.COLD, 4, 2, 0.2F);
	public static final Item BERRY_TEA = tea("berry_tea", TeaItem.Kind.HOT, 6, 5, 0.5F);
	public static final Item ICED_TEA = tea("iced_tea", TeaItem.Kind.ICED, 8, 2, 0.3F);

	private SeasonItems() {
	}

	private static Item clothes(String name, Clothes place, float warmth, float airy, int color) {
		return register(name, new ClothesItem(name, place, warmth, airy, color, new Item.Properties().stacksTo(1)));
	}

	/** Everything that can be worn against frost or heat. */
	public static Item[] allClothes() {
		return CLOTHES.clone();
	}

	private static Holder<MobEffect> effect(String name, int color) {
		return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id(name), new MobEffect(MobEffectCategory.BENEFICIAL, color) {
		});
	}

	private static Item tea(String name, TeaItem.Kind kind, int minutes, int nutrition, float saturation) {
		FoodProperties drink = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build();
		return register(name, new TeaItem(kind, minutes * 1200, new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE).food(drink)));
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.addAfter(Items.CLOCK, SEASON_CLOCK, CALENDAR, THERMOMETER, BAROMETER);
			entries.accept(SLED);
			for (Item item : CLOTHES) {
				entries.accept(item);
			}
			entries.addAfter(Items.SNOWBALL, MUD_BALL);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries ->
				entries.addAfter(Items.HONEY_BOTTLE, COLD_HERB_TEA, HERB_TEA, COLD_BERRY_TEA, BERRY_TEA, ICED_TEA));
	}
}
