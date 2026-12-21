package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/** Remembers rare events together with the world save: what goes on right now, and which craters still smoke. */
final class HappeningData extends SavedData {
	private static final Factory<HappeningData> FACTORY = new Factory<>(HappeningData::new, HappeningData::load, null);

	/** A column of smoke over a crater, until a certain game time. */
	record Smoke(BlockPos pos, long until) {
	}

	/** An eclipse waits for a day with a clear sky. */
	private boolean eclipseDue;
	private final List<Smoke> smokes = new ArrayList<>();

	static HappeningData get(ServerLevel level) {
		return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID + "_happenings");
	}

	private static HappeningData load(CompoundTag tag, HolderLookup.Provider registries) {
		HappeningData data = new HappeningData();
		for (Happening happening : Happening.values()) {
			if (tag.contains(happening.id)) {
				CompoundTag times = tag.getCompound(happening.id);
				happening.set(times.getLong("Begin"), times.getLong("End"));
			}
		}
		data.eclipseDue = tag.getBoolean("EclipseDue");
		for (Tag entry : tag.getList("Smokes", Tag.TAG_COMPOUND)) {
			CompoundTag smoke = (CompoundTag) entry;
			data.smokes.add(new Smoke(BlockPos.of(smoke.getLong("Pos")), smoke.getLong("Until")));
		}
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		for (Happening happening : Happening.values()) {
			CompoundTag times = new CompoundTag();
			times.putLong("Begin", happening.begin());
			times.putLong("End", happening.end());
			tag.put(happening.id, times);
		}
		tag.putBoolean("EclipseDue", eclipseDue);
		ListTag list = new ListTag();
		for (Smoke smoke : smokes) {
			CompoundTag entry = new CompoundTag();
			entry.putLong("Pos", smoke.pos().asLong());
			entry.putLong("Until", smoke.until());
			list.add(entry);
		}
		tag.put("Smokes", list);
		return tag;
	}

	boolean isEclipseDue() {
		return eclipseDue;
	}

	void setEclipseDue(boolean due) {
		eclipseDue = due;
		setDirty();
	}

	/** Columns of smoke. Call {@link #setDirty()} after a change. */
	List<Smoke> smokes() {
		return smokes;
	}
}
