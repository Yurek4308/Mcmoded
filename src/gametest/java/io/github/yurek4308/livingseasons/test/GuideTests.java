package io.github.yurek4308.livingseasons.test;

import com.google.gson.JsonObject;
import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.Feats;
import io.github.yurek4308.livingseasons.GuideBook;
import io.github.yurek4308.livingseasons.GuideContents;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonData;
import io.github.yurek4308.livingseasons.SeasonTriggers;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/** The advancements and the Book of Seasons. */
final class GuideTests {
	/** Every advancement of the tab, so that one that fails to load is noticed. */
	private static final String[] ADVANCEMENTS = {"root", "guide", "snowdrop", "flood", "rainbow", "aurora", "firefly", "all_fireflies", "summer_clothes",
			"sandstorm", "leaf_pile", "mud_ball", "drew_with_mud", "hid_from_hail", "hail_hit", "tornado", "first_snow", "sled", "faster_than_a_horse",
			"icicle_eaten", "icicle_hit", "avalanche", "deep_winter", "whole_year", "tea", "all_teas", "coolness", "cool_head_in_the_nether", "undersuit",
			"dressed", "enchanted", "hardened", "instruments"};
	private static final String[] LANGUAGES = {"en_us", "uk_ua"};
	private static final String[] FIREFLIES = {"meadow", "dipper", "choir", "canopy", "ghost", "glowworm"};
	/** Small enough steps through the year that nobody seems to have been away. */
	private static final float STEP = 0.02F;

	private GuideTests() {
	}

	static void advancementsLoad(GameTestHelper helper, ServerLevel level) {
		for (String name : ADVANCEMENTS) {
			helper.assertTrue(advancement(level, name) != null, "the advancement " + name + " did not load");
		}
		long own = level.getServer().getAdvancements().getAllAdvancements().stream()
				.filter(each -> each.id().getNamespace().equals(LivingSeasons.MOD_ID) && each.id().getPath().startsWith("seasons/")).count();
		helper.assertTrue(own >= 30, "there should be about 30 advancements, found " + own);
	}

	static void fireflyCatcherNeedsAllSix(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = player(helper);
		for (int i = 0; i < FIREFLIES.length - 1; i++) {
			SeasonTriggers.happened(player, "caught_" + FIREFLIES[i]);
		}
		helper.assertTrue(done(level, player, "firefly"), "one firefly should be enough for the first jar");
		helper.assertFalse(done(level, player, "all_fireflies"), "five kinds of fireflies are not all of them");
		SeasonTriggers.happened(player, "caught_" + FIREFLIES[FIREFLIES.length - 1]);
		helper.assertTrue(done(level, player, "all_fireflies"), "six kinds of fireflies are all of them");
		level.getServer().getPlayerList().remove(player);
	}

	/** Whoever an avalanche swept along has lived through it once it has stopped. */
	static void avalancheSurvivorsAreNoticed(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = player(helper);
		Avalanche.finishAll();
		Feats.check(player);
		helper.assertFalse(done(level, player, "avalanche"), "nobody should survive an avalanche that never came");
		Feats.sweptAway(player);
		Feats.check(player);
		helper.assertTrue(done(level, player, "avalanche"), "who came out of an avalanche alive should be noticed");
		level.getServer().getPlayerList().remove(player);
	}

	/** Only who is there from the first day to the thaw has lived through the deep winter. Long progress outlives a jump. */
	static void deepWinterAndAWholeYear(GameTestHelper helper, ServerLevel level) {
		SeasonData data = SeasonData.get(level);
		float before = data.year();
		ServerPlayer late = player(helper);
		ServerPlayer early = player(helper);
		walk(data, Phase.EARLY_WINTER.begins() + 0.1F, Phase.DEEP_WINTER.begins() + 0.2F, early);
		walk(data, Phase.DEEP_WINTER.begins() + 0.2F, Phase.WINTER_THAW.begins() + 0.05F, early, late);
		helper.assertTrue(done(level, early, "deep_winter"), "a whole deep winter should count");
		helper.assertFalse(done(level, late, "deep_winter"), "half of the deep winter is not enough");

		ServerPlayer traveller = player(helper);
		walk(data, 0.0F, 3.9F, traveller);
		helper.assertFalse(done(level, traveller, "whole_year"), "most of a year is not a whole year yet");
		data.setYear(1.0F);
		Feats.check(traveller);
		helper.assertFalse(done(level, traveller, "whole_year"), "jumping through the calendar should not count");
		walk(data, 1.0F, 1.2F, traveller);
		helper.assertTrue(done(level, traveller, "whole_year"), "a whole year should count");
		data.setYear(before);
		for (ServerPlayer player : new ServerPlayer[] {late, early, traveller}) {
			level.getServer().getPlayerList().remove(player);
		}
	}

	/** Once per player, never again: not after losing it, not after joining again. */
	static void bookIsGivenOnce(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = player(helper);
		// Joining may already have given it.
		boolean given = player.getInventory().countItem(GuideBook.GUIDE) > 0;
		helper.assertTrue(GuideBook.welcome(player) != given, "a newcomer should get the book");
		helper.assertTrue(player.getInventory().countItem(GuideBook.GUIDE) == 1, "there should be one book in the bag");
		helper.assertFalse(GuideBook.welcome(player), "the book should not come twice");
		player.getInventory().clearContent();
		helper.assertFalse(GuideBook.welcome(player), "a lost book should not come back by itself");
		helper.assertTrue(player.getInventory().countItem(GuideBook.GUIDE) == 0, "nothing should appear in the bag");
		SeasonConfig.get().giveGuide = false;
		ServerPlayer other = player(helper);
		helper.assertFalse(GuideBook.welcome(other) || other.getInventory().countItem(GuideBook.GUIDE) > 0, "nobody should get the book when the world does not want it");
		SeasonConfig.get().giveGuide = true;
		ItemStack none = ItemStack.EMPTY;
		CraftingInput grid = CraftingInput.of(2, 2, List.of(new ItemStack(Items.BOOK), new ItemStack(Items.BIRCH_LEAVES), none, none));
		ItemStack made = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).map(found -> found.value().assemble(grid, level.registryAccess()))
				.orElse(ItemStack.EMPTY);
		helper.assertTrue(made.is(GuideBook.GUIDE), "a book and leaves should make the Book of Seasons, found " + made);
		level.getServer().getPlayerList().remove(player);
		level.getServer().getPlayerList().remove(other);
	}

	/** Every item, recipe, picture and link the book names exists, and both languages have the same pages. */
	static void bookNamesWhatExists(GameTestHelper helper, ServerLevel level) {
		Map<String, List<GuideContents.Chapter>> languages = new TreeMap<>();
		for (String language : LANGUAGES) {
			languages.put(language, chapters(helper, language));
		}
		List<GuideContents.Chapter> english = languages.get(GuideContents.FALLBACK);
		helper.assertTrue(english.size() >= 10, "the book should have its chapters, found " + english.size());
		Set<String> places = new HashSet<>();
		for (GuideContents.Chapter chapter : english) {
			places.add(GuideContents.CHAPTER + chapter.id());
			for (GuideContents.Page page : chapter.pages()) {
				helper.assertTrue(places.add(page.id()), "two pages are called " + page.id());
			}
		}
		for (List<GuideContents.Chapter> chapters : languages.values()) {
			helper.assertTrue(shape(chapters).equals(shape(english)), "the languages should have the same pages and blocks");
			for (GuideContents.Chapter chapter : chapters) {
				helper.assertTrue(exists(chapter.icon()), "no item " + chapter.icon());
				for (GuideContents.Page page : chapter.pages()) {
					for (String item : GuideContents.items(page)) {
						helper.assertTrue(exists(item), "the page " + page.id() + " shows an unknown item " + item);
					}
					for (String recipe : GuideContents.recipes(page)) {
						helper.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse(recipe)).isPresent(), "the page " + page.id() + " shows an unknown recipe " + recipe);
					}
					for (String link : GuideContents.links(page)) {
						helper.assertTrue(places.contains(link), "the page " + page.id() + " links to nothing: " + link);
					}
					for (JsonObject block : page.blocks()) {
						if (block.has("image")) {
							String picture = "assets/livingseasons/textures/gui/guide/" + block.get("image").getAsString() + ".png";
							helper.assertTrue(mod().findPath(picture).isPresent(), "no picture " + picture);
						}
						if (block.has("brewing")) {
							helper.assertTrue(BuiltInRegistries.POTION.containsKey(ResourceLocation.parse(block.get("brewing").getAsString())), "no potion " + block);
						}
					}
				}
			}
		}
	}

	private static List<GuideContents.Chapter> chapters(GameTestHelper helper, String language) {
		Path folder = mod().findPath("assets/livingseasons/guide/" + language).orElse(null);
		helper.assertTrue(folder != null, "no book in " + language);
		List<GuideContents.Chapter> chapters = new ArrayList<>();
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.sorted().toList()) {
				try (Reader reader = Files.newBufferedReader(file)) {
					chapters.add(GuideContents.read(reader));
				}
			}
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return chapters;
	}

	/** Chapters, pages and kinds of blocks, without words. */
	private static List<String> shape(List<GuideContents.Chapter> chapters) {
		List<String> shape = new ArrayList<>();
		for (GuideContents.Chapter chapter : chapters) {
			shape.add(chapter.id() + " " + chapter.order() + " " + chapter.icon());
			for (GuideContents.Page page : chapter.pages()) {
				shape.add(page.id() + " " + page.icon() + " " + page.phases() + " " + page.blocks().stream().map(block -> block.keySet().toString()).toList()
						+ " " + GuideContents.links(page) + " " + GuideContents.items(page) + " " + GuideContents.recipes(page));
			}
		}
		return shape;
	}

	private static boolean exists(String item) {
		ResourceLocation id = ResourceLocation.tryParse(item);
		return id != null && BuiltInRegistries.ITEM.containsKey(id);
	}

	private static ModContainer mod() {
		return FabricLoader.getInstance().getModContainer(LivingSeasons.MOD_ID).orElseThrow();
	}

	private static void walk(SeasonData data, float from, float to, ServerPlayer... players) {
		for (float year = from; year <= to; year += STEP) {
			data.setYear(year);
			for (ServerPlayer player : players) {
				Feats.check(player);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		return player;
	}

	private static AdvancementHolder advancement(ServerLevel level, String name) {
		return level.getServer().getAdvancements().get(LivingSeasons.id("seasons/" + name));
	}

	static boolean done(ServerLevel level, ServerPlayer player, String name) {
		return player.getAdvancements().getOrStartProgress(advancement(level, name)).isDone();
	}
}
