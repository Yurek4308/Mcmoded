package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Feats;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.SeasonData;
import io.github.yurek4308.livingseasons.SeasonTriggers;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** The advancements and the Book of Seasons. */
final class GuideTests {
	/** Every advancement of the tab, so that one that fails to load is noticed. */
	private static final String[] ADVANCEMENTS = {"root", "snowdrop", "flood", "rainbow", "aurora", "firefly", "all_fireflies", "summer_clothes",
			"sandstorm", "leaf_pile", "mud_ball", "drew_with_mud", "hid_from_hail", "hail_hit", "tornado", "first_snow", "sled", "faster_than_a_horse",
			"icicle_eaten", "icicle_hit", "avalanche", "deep_winter", "whole_year", "tea", "all_teas", "coolness", "cool_head_in_the_nether", "undersuit",
			"dressed", "enchanted", "hardened", "instruments"};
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
