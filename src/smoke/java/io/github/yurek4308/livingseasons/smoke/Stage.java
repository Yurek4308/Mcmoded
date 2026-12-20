package io.github.yurek4308.livingseasons.smoke;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What a scene has to work with. */
record Stage(ServerLevel level, BlockPos valley, ServerPlayer player) {
	/** A place in the valley, with the first block of air above the ground at y = 1. */
	BlockPos at(int x, int y, int z) {
		return new BlockPos(valley.getX() + x, Site.GROUND + y, valley.getZ() + z);
	}

	void command(String command) {
		Site.command(level.getServer(), command);
	}

	/** 0 is the beginning of spring, 1 of summer, 2 of autumn and 3 of winter. */
	void year(float year) {
		SmokeRun.year(level, year);
	}
}
