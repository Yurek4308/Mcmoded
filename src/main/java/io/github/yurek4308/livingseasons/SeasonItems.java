package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;

/** Instruments that tell the season and the weather while they are held, the sled, clothes for winter and summer, tea, and what helps against the heat. */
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
	public static final Item WOOL_UNDERSUIT = clothes("wool_undersuit", Clothes.UNDER, 3.5F, -2.0F, 0xCDB89C);
	public static final Item FUR_UNDERSUIT = clothes("fur_undersuit", Clothes.UNDER, 5.5F, -4.0F, 0x9A6A44);
	public static final Item LINEN_UNDERSUIT = clothes("linen_undersuit", Clothes.UNDER, 0.0F, 6.0F, 0xEFE6D2);
	public static final Item ICE_UNDERSUIT = clothes("ice_undersuit", Clothes.UNDER, -1.0F, 14.0F, 0xB4DCF4);
	/** Not the best at anything, but good all year. */
	public static final Item ALL_SEASON_UNDERSUIT = clothes("all_season_undersuit", Clothes.UNDER, 3.0F, 8.0F, 0x64788A);
	public static final Item SWIM_TRUNKS = clothes("swim_trunks", Clothes.UNDER, 0.0F, 1.0F, 0x2F9BD6);
	public static final Item SWIMSUIT = clothes("swimsuit", Clothes.UNDER, 0.0F, 1.0F, 0xD8433B);
	private static final Item[] CLOTHES = {WARM_HAT, SCARF, MITTENS, FELT_BOOTS, STRAW_HAT, LINEN_SHIRT, SANDALS, WOOL_UNDERSUIT, FUR_UNDERSUIT, LINEN_UNDERSUIT,
			ICE_UNDERSUIT, ALL_SEASON_UNDERSUIT, SWIM_TRUNKS, SWIMSUIT};

	/** Keeps the cold out for a while after a hot drink. */
	public static final Holder<MobEffect> WARMED = effect("warmed", 0xE8913A);
	/** Makes heat and thirst easier to bear after a cold drink. */
	public static final Holder<MobEffect> REFRESHED = effect("refreshed", 0x58B8E8);
	public static final Item COLD_HERB_TEA = tea("cold_herb_tea", TeaItem.Kind.COLD, 3, 1, 0.2F);
	public static final Item HERB_TEA = tea("herb_tea", TeaItem.Kind.HOT, 4, 3, 0.5F);
	public static final Item COLD_BERRY_TEA = tea("cold_berry_tea", TeaItem.Kind.COLD, 4, 2, 0.2F);
	public static final Item BERRY_TEA = tea("berry_tea", TeaItem.Kind.HOT, 6, 5, 0.5F);
	public static final Item ICED_TEA = tea("iced_tea", TeaItem.Kind.ICED, 8, 2, 0.3F);
	public static final Item WARPED_JUICE = tea("warped_juice", TeaItem.Kind.JUICE, 5, 2, 0.2F);
	/** Water for the way. */
	public static final Item FLASK = register("flask", new FlaskItem(new Item.Properties().stacksTo(1)));
	public static final Item FAN = register("fan", new FanItem(new Item.Properties().durability(300)));
	public static final Holder<Potion> COOLNESS = potion("coolness", new MobEffectInstance(REFRESHED, 3 * 1200, 1));
	public static final Holder<Potion> LONG_COOLNESS = potion("long_coolness", new MobEffectInstance(REFRESHED, 8 * 1200, 1));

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
		return register(name, new TeaItem(kind, minutes * 1200, new Item.Properties().stacksTo(16).food(drink)));
	}

	private static Holder<Potion> potion(String name, MobEffectInstance effect) {
		return Registry.registerForHolder(BuiltInRegistries.POTION, LivingSeasons.id(name), new Potion("coolness", effect));
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.addAfter(Items.CLOCK, SEASON_CLOCK, CALENDAR, THERMOMETER, BAROMETER);
			entries.accept(SLED);
			entries.accept(FLASK);
			entries.accept(FAN);
			for (Item item : CLOTHES) {
				entries.accept(item);
			}
			entries.addAfter(Items.SNOWBALL, MUD_BALL);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries ->
				entries.addAfter(Items.HONEY_BOTTLE, COLD_HERB_TEA, HERB_TEA, COLD_BERRY_TEA, BERRY_TEA, ICED_TEA, WARPED_JUICE));
		FabricBrewingRecipeRegistryBuilder.BUILD.register(brewing -> {
			brewing.addMix(Potions.AWKWARD, SeasonBlocks.ICICLE_ITEM, COOLNESS);
			brewing.addMix(Potions.AWKWARD, Items.WARPED_FUNGUS, COOLNESS);
			brewing.addMix(COOLNESS, Items.REDSTONE, LONG_COOLNESS);
		});
	}
}
