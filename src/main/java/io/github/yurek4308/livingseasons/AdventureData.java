package io.github.yurek4308.livingseasons;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** What the world remembers of adventures: where camps were pitched, and which water a drought dried up. Saved with the world. */
public final class AdventureData extends SavedData {
	private static final Factory<AdventureData> FACTORY = new Factory<>(AdventureData::new, AdventureData::load, null);
	private final LongArrayList camps = new LongArrayList();
	private final LongSet dried = new LongOpenHashSet();
	private int chests;

	public static AdventureData get(ServerLevel level) {
		return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID + "_adventures");
	}

	private static AdventureData load(CompoundTag tag, HolderLookup.Provider registries) {
		AdventureData data = new AdventureData();
		for (long camp : tag.getLongArray("Camps")) {
			data.camps.add(camp);
		}
		for (long pos : tag.getLongArray("Dried")) {
			data.dried.add(pos);
		}
		data.chests = tag.getInt("Chests");
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putLongArray("Camps", camps.toLongArray());
		tag.putLongArray("Dried", dried.toLongArray());
		tag.putInt("Chests", chests);
		return tag;
	}

	public boolean campNear(BlockPos pos, double distance) {
		for (long camp : camps) {
			if (BlockPos.of(camp).distSqr(pos) < distance * distance) {
				return true;
			}
		}
		return false;
	}

	public void addCamp(BlockPos pos) {
		camps.add(pos.asLong());
		setDirty();
	}

	public LongSet dried() {
		return dried;
	}

	public void dry(BlockPos pos) {
		dried.add(pos.asLong());
		setDirty();
	}

	public void wet(long pos) {
		dried.remove(pos);
		setDirty();
	}

	public int chests() {
		return chests;
	}

	public void chestFound() {
		chests++;
		setDirty();
	}
}
