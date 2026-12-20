package io.github.yurek4308.livingseasons;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** What the woods remember: which birches have given their sap, and when it rained. Saved with the world. */
public final class NatureData extends SavedData {
	private static final Factory<NatureData> FACTORY = new Factory<>(NatureData::new, NatureData::load, null);

	/** Buckets of sap that each tree has given this spring, by the column its trunk stands in. */
	private final Long2IntMap sap = new Long2IntOpenHashMap();
	/** Ticks since a rain that soaked the ground. A new world begins dry. */
	private long sinceRain = 96000L;
	/** Counts the rains, so that each brings mushrooms up in other spots. */
	private int rains;

	public static NatureData get(ServerLevel level) {
		return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID + "_nature");
	}

	private static NatureData load(CompoundTag tag, HolderLookup.Provider registries) {
		NatureData data = new NatureData();
		long[] trees = tag.getLongArray("SapTrees");
		int[] given = tag.getIntArray("SapGiven");
		for (int i = 0; i < Math.min(trees.length, given.length); i++) {
			data.sap.put(trees[i], given[i]);
		}
		if (tag.contains("Rains")) {
			data.sinceRain = tag.getLong("SinceRain");
			data.rains = tag.getInt("Rains");
		}
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		long[] trees = sap.keySet().toLongArray();
		int[] given = new int[trees.length];
		for (int i = 0; i < trees.length; i++) {
			given[i] = sap.get(trees[i]);
		}
		tag.putLongArray("SapTrees", trees);
		tag.putIntArray("SapGiven", given);
		tag.putLong("SinceRain", sinceRain);
		tag.putInt("Rains", rains);
		return tag;
	}

	public long sinceRain() {
		return sinceRain;
	}

	public int rains() {
		return rains;
	}

	public void setRain(long since, int count) {
		sinceRain = since;
		rains = count;
		setDirty();
	}

	int sapGiven(long tree) {
		return sap.get(tree);
	}

	void giveSap(long tree) {
		sap.put(tree, sap.get(tree) + 1);
		setDirty();
	}

	/** Every tree has rested by the next spring. */
	void forgetSap() {
		if (!sap.isEmpty()) {
			sap.clear();
			setDirty();
		}
	}
}
