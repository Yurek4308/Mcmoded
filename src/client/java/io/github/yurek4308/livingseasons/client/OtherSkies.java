package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.EndTime;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.NetherTime;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** What a weather station has to say where there is no weather: the season, and whether a storm is about. */
final class OtherSkies {
	private OtherSkies() {
	}

	/** Nothing at all in worlds it knows nothing about. */
	static List<Component> report(Level level) {
		List<Component> lines = new ArrayList<>();
		if (NetherTime.isHere(level)) {
			lines.add(NetherTime.now().describe());
			lines.add(storm(level, Happening.ASH_STORM));
		}
		if (EndTime.isHere(level)) {
			lines.add(EndTime.now().describe());
			lines.add(storm(level, Happening.STAR_STORM));
		}
		return lines;
	}

	private static Component storm(Level level, Happening happening) {
		String stage = !happening.isOn(level) ? "quiet" : happening.isPassing(level) ? "ends" : happening.strength(level, 0.0F) < 0.6F ? "comes" : "rages";
		return Component.translatable("livingseasons.instrument." + happening.id + "." + stage);
	}
}
