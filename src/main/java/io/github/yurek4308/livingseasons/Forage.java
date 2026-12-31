package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.CompostingChanceRegistry;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Mushrooms and berries. They come up by themselves in the days after a good rain, in patches that are the same every
 * year, so that it pays to remember a place. Near houses and fields nothing grows on its own.
 */
public final class Forage {
	/** How soon after rain they come up, and how long there are new ones, in ticks. */
	private static final long FIRST = 12000L;
	private static final long LAST = 84000L;
	/** Without rain for this long, what has come up withers. */
	private static final long DROUGHT = 120000L;
	private static final float SOAKED = 0.2F;
	/** One of so many chances is used, so that they come up one after another. */
	private static final int RARITY = 12;
	private static final int PATCH = 9;
	private static final float PATCH_EDGE = 0.86F;
	private static final float MUSHROOM_DENSITY = 0.06F;
	private static final float BERRY_DENSITY = 0.11F;
	private static final int PEOPLE = 5;

	private static final Map<Wild, Block> PLANTS = new EnumMap<>(Wild.class);
	private static final Map<Wild, Item> FRUIT = new EnumMap<>(Wild.class);

	public static final Item MUSHROOM_SKEWER = register("mushroom_skewer", new Item(new Item.Properties()
			.food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.3F).usingConvertsTo(Items.STICK).build())));
	public static final Item FRIED_MUSHROOM_SKEWER = register("fried_mushroom_skewer", new Item(new Item.Properties()
			.food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.7F).usingConvertsTo(Items.STICK).build())));
	public static final Item MUSHROOM_SOUP = register("forest_soup", new Item(new Item.Properties().stacksTo(16)
			.food(new FoodProperties.Builder().nutrition(10).saturationModifier(0.8F).usingConvertsTo(Items.BOWL)
					.effect(new MobEffectInstance(SeasonItems.WARMED, 3 * 1200), 1.0F).build())));

	static {
		for (Wild wild : Wild.values()) {
			if (wild.berries) {
				Block bush = plant(wild.id + "_bush", new BerryBushBlock(wild, properties().sound(SoundType.SWEET_BERRY_BUSH)));
				PLANTS.put(wild, bush);
				register(wild.id + "_bush", new BlockItem(bush, new Item.Properties()));
				FRUIT.put(wild, register(wild.id.replace("berry", "berries"), new Item(new Item.Properties()
						.food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.1F).fast().build()))));
			} else {
				Block mushroom = plant(wild.id, new WildMushroomBlock(wild, properties().sound(SoundType.FUNGUS)));
				PLANTS.put(wild, mushroom);
				FRUIT.put(wild, register(wild.id, wild == Wild.DEATH_CAP ? new DeathCapItem(mushroom) : new BlockItem(mushroom, new Item.Properties()
						.food(new FoodProperties.Builder().nutrition(wild == Wild.PORCINI ? 3 : 2).saturationModifier(0.3F).build()))));
			}
		}
	}

	private Forage() {
	}

	private static BlockBehaviour.Properties properties() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak().randomTicks().pushReaction(PushReaction.DESTROY);
	}

	private static Block plant(String name, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	/** The mushroom or the bush. */
	public static Block plant(Wild wild) {
		return PLANTS.get(wild);
	}

	/** What ends up in the basket. */
	public static Item fruit(Wild wild) {
		return FRUIT.get(wild);
	}

	/** Whether the last good rain was long enough ago, but not too long. */
	static boolean isPickingTime(NatureData data) {
		return data.sinceRain() >= FIRST && data.sinceRain() < LAST || isFlush(data);
	}

	static boolean isDrought(NatureData data) {
		return data.sinceRain() > DROUGHT;
	}

	/** The flush of mushrooms after a warm rain in early autumn: they come up sooner, and many more of them. */
	private static final long FLUSH_FIRST = 6000L;
	private static final long FLUSH_LAST = 48000L;
	private static final float FLUSH = 3.0F;

	/** A warm rain of late summer and early autumn, not a cold one, nor snow or sleet. */
	public static boolean isWarmRain(Weather weather, float year) {
		return year >= 1.7F && year < 2.7F && (weather == Weather.DRIZZLE || weather == Weather.RAIN || weather == Weather.DOWNPOUR
				|| weather == Weather.THUNDERSTORM);
	}

	/** Whether the mushrooms are coming up in a flush now: in the first two days after a warm autumn rain. */
	public static boolean isFlush(NatureData data) {
		return data.warmRain() && data.sinceRain() >= FLUSH_FIRST && data.sinceRain() < FLUSH_LAST;
	}

	/** Remembers when it rained, also while everybody slept. */
	static void watchTheRain(NatureData data, long passed) {
		if (SeasonClock.weather().wet && SeasonClock.wetness() > SOAKED) {
			data.setWarmRain(isWarmRain(SeasonClock.weather(), SeasonClock.year()));
			data.setRain(0L, data.sinceRain() > FIRST ? data.rains() + 1 : data.rains());
		} else {
			data.setRain(Math.min(data.sinceRain() + passed, 2L * DROUGHT), data.rains());
		}
	}

	/** Whether something that came up by itself has to go again. */
	static boolean isOver(ServerLevel level, BlockPos pos, Wild wild) {
		return !wild.isAbout(SeasonClock.year()) || SeasonClock.isCold(level.getBiome(pos).value(), pos)
				|| isDrought(NatureData.get(level));
	}

	/** @param floor the first free block above the ground, below any leaves */
	public static int tickColumn(ServerLevel level, BlockPos floor, Holder<Biome> biome, RandomSource random) {
		boolean flush = isFlush(NatureData.get(level));
		if (random.nextInt(flush ? RARITY / 3 : RARITY) != 0) {
			return 0;
		}
		BlockState state = level.getBlockState(floor);
		if (state.getBlock() instanceof GrowsWild plant) {
			if (state.getValue(GrowsWild.WILD) && isOver(level, floor, plant.kind())) {
				level.removeBlock(floor, false);
				return 1;
			}
			return 0;
		}
		if (!SeasonConfig.get().forage || !state.isAir() || !level.getBlockState(floor.below()).is(SeasonTags.FORAGE_GROUND)
				|| SeasonClock.isCold(biome.value(), floor)) {
			return 0;
		}
		NatureData data = NatureData.get(level);
		if (!isPickingTime(data)) {
			return 0;
		}
		Wild wild = choose(biome, floor.getX(), floor.getZ(), data.rains(), flush);
		if (wild == null || !suits(level, floor, wild)) {
			return 0;
		}
		level.setBlockAndUpdate(floor, plant(wild).defaultBlockState().setValue(GrowsWild.WILD, true));
		return 1;
	}

	/** Every kind has patches of its own. After each rain, mushrooms come up in other places of them. */
	@Nullable
	public static Wild choose(Holder<Biome> biome, int x, int z, int rains) {
		return choose(biome, x, z, rains, false);
	}

	/** @param flush whether mushrooms come up in a flush now, three times as thick */
	@Nullable
	public static Wild choose(Holder<Biome> biome, int x, int z, int rains, boolean flush) {
		float year = SeasonClock.year();
		Wild best = null;
		float most = PATCH_EDGE;
		for (Wild wild : Wild.values()) {
			if (wild.isAbout(year) && biome.is(wild.biomes)) {
				float here = Noise.smooth(x, z, PATCH, 701 + wild.ordinal() * 37);
				if (here > most) {
					most = here;
					best = wild;
				}
			}
		}
		return best != null && Noise.at(x, best.berries ? best.ordinal() : best.ordinal() + 16 * rains, z)
				< (best.berries ? BERRY_DENSITY : MUSHROOM_DENSITY * (flush ? FLUSH : 1.0F)) ? best : null;
	}

	static boolean suits(ServerLevel level, BlockPos pos, Wild wild) {
		if (wild.place == Wild.Place.SUNNY && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY()) {
			return false;
		}
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-PEOPLE, -2, -PEOPLE), pos.offset(PEOPLE, 4, PEOPLE))) {
			if (level.getBlockState(near).is(SeasonTags.SETTLED)) {
				return false;
			}
		}
		if (wild.trees == null) {
			return true;
		}
		int reach = wild.place.reach;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-reach, 0, -reach), pos.offset(reach, 1, reach))) {
			if (level.getBlockState(near).is(wild.trees)) {
				return true;
			}
		}
		return false;
	}

	static void init() {
		List<Item> plants = new ArrayList<>();
		List<Item> food = new ArrayList<>();
		for (Wild wild : Wild.values()) {
			plants.add(plant(wild).asItem());
			food.add(fruit(wild));
			CompostingChanceRegistry.INSTANCE.add(plant(wild), wild.berries ? 0.5F : 0.65F);
			CompostingChanceRegistry.INSTANCE.add(fruit(wild), wild.berries ? 0.3F : 0.65F);
		}
		food.add(MUSHROOM_SKEWER);
		food.add(FRIED_MUSHROOM_SKEWER);
		food.add(MUSHROOM_SOUP);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> entries.addAfter(Items.RED_MUSHROOM, plants.toArray(Item[]::new)));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> entries.addAfter(Items.SWEET_BERRIES, food.toArray(Item[]::new)));
		FabricBrewingRecipeRegistryBuilder.BUILD.register(brewing -> brewing.addMix(Potions.AWKWARD, fruit(Wild.DEATH_CAP), Potions.POISON));
	}
}
