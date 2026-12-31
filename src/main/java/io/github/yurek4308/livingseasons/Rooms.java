package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Heat in a closed room. A fire warms the whole room it burns in, the more the smaller the room is, and the walls keep that heat in:
 * it does not go through them to the other side, and leaks out where a door or a window stands open to the outside.
 *
 * <p>A room is the air that can be reached from a place without going through anything solid or out under the open sky. It is
 * worked out once for all of its air, and remembered for a couple of seconds.
 *
 * <p>What the room is lined with matters too: wool, carpets and hay keep the heat in best, snow nearly as well, wood a little,
 * stone and glass not at all. A room hung with wool gets more out of its fire and keeps more of the cold outside.
 */
public final class Rooms {
	/** Air beyond this is not a room but a hall, a barn or a cave: heat is only felt near the fire there. */
	private static final int MOST_AIR = 640;
	private static final long REMEMBERED = 40L;
	/** Degrees one degree of heat above that of a torch gives a room of one block of air; it thins out with the square root. */
	private static final float SPREAD = 21.6F;
	private static final float MOST_HEATING = 30.0F;
	/** How much of the cold outside the walls of a closed room keep out. */
	private static final float WALLS = 0.55F;
	/** How much more of it a room lined all over with wool keeps out, and how much more it gets out of its fires. */
	private static final float LINED_WALLS = 0.3F;
	private static final float LINED_HEATING = 0.35F;

	/**
	 * @param air how many blocks of air the room holds
	 * @param leaks how many of them are open to the sky
	 * @param sources the heat sources of the room, each as its place and the heat it gives
	 * @param lining how well its walls, floor and ceiling keep the heat in: 0 for bare stone, 1 for wool all over
	 */
	public record Room(int air, int leaks, List<Source> sources, long when, float lining, float chill) {
		public Room(int air, int leaks, List<Source> sources, long when) {
			this(air, leaks, sources, when, 0.0F, 0.0F);
		}

		/**
		 * How many degrees ice, snow and other cold things in the room take off all of it: a cellar with some ice in it stays
		 * cold through the summer, an ice house.
		 */
		public float cooling() {
			return Math.min(MOST_HEATING, SPREAD * chill * (1.0F + LINED_HEATING * lining) / (float) Math.sqrt(Math.max(air, 8)) / (1.0F + 0.2F * leaks));
		}

		/**
		 * How many degrees the fires of the room add to all of it: a campfire about 20 in a room of five by five by three, a torch
		 * only a few. A big room needs more fires.
		 */
		public float heating() {
			float heat = 0.0F;
			for (Source source : sources) {
				heat += Math.max(0.0F, source.heat() - 6.0F);
			}
			return Math.min(MOST_HEATING, SPREAD * heat * (1.0F + LINED_HEATING * lining) / (float) Math.sqrt(Math.max(air, 8)) / (1.0F + 0.2F * leaks));
		}

		/** How much of the cold outside the walls keep out, less with every opening. */
		public float shelter() {
			return (WALLS + LINED_WALLS * lining) / (1.0F + 0.15F * leaks);
		}

		/** The heat of the nearest fire of the room, fading with distance as out in the open. */
		public float near(BlockPos pos) {
			float most = 0.0F;
			for (Source source : sources) {
				most = Math.max(most, source.heat() - 2.0F * (float) Math.sqrt(source.pos().distSqr(pos)));
			}
			return most;
		}
	}

	public record Source(BlockPos pos, float heat) {
	}

	private record Key(Level level, long pos) {
	}

	private static final Map<Key, Room> KNOWN = new ConcurrentHashMap<>();

	private Rooms() {
	}

	/** Forgets every room, as when leaving a world. */
	public static void forget() {
		KNOWN.clear();
	}

	/** The closed room around this place, or null out in the open, in a big hall, or where the settings leave heat as it was. */
	@Nullable
	public static Room around(Level level, BlockPos pos) {
		if (!SeasonConfig.get().roomHeat) {
			return null;
		}
		long now = level.getGameTime();
		Room known = KNOWN.get(new Key(level, pos.asLong()));
		if (known != null && now - known.when() < REMEMBERED) {
			return known.air() > 0 ? known : null;
		}
		BlockPos start = isAir(level, pos) ? pos : isAir(level, pos.above()) ? pos.above() : null;
		if (start == null || Climate.isOutside(level, start)) {
			return null;
		}
		Set<BlockPos> seen = new HashSet<>();
		Set<BlockPos> burning = new HashSet<>();
		List<Source> sources = new ArrayList<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		seen.add(start);
		next.add(start);
		int leaks = 0;
		int faces = 0;
		float lined = 0.0F;
		float chill = 0.0F;
		boolean hall = false;
		List<BlockPos> inside = new ArrayList<>();
		while (!next.isEmpty()) {
			BlockPos air = next.poll();
			inside.add(air);
			if (inside.size() > MOST_AIR) {
				hall = true;
				break;
			}
			heatOf(level, air, burning, sources);
			for (Direction side : Direction.values()) {
				BlockPos near = air.relative(side);
				heatOf(level, near, burning, sources);
				if (seen.contains(near) || !level.isLoaded(near)) {
					continue;
				}
				if (!isAir(level, near)) {
					faces++;
					BlockState wall = level.getBlockState(near);
					lined += lining(wall);
					// Each face of a block of ice that the air of the room touches cools it a little. Snow walls do not: an igloo
					// keeps the warmth in.
					if (wall.is(BlockTags.ICE) || wall.is(SeasonBlocks.RIVER_ICE)) {
						chill += Math.max(0.0F, Climate.coldOf(wall) - 4.0F) * 0.25F;
					}
					continue;
				}
				seen.add(near);
				if (Climate.isOutside(level, near)) {
					// An open door or window: the warmth goes out there, and this is as far as the room goes.
					leaks++;
				} else {
					next.add(near);
				}
			}
		}
		Room room = hall ? new Room(0, 0, List.of(), now) : new Room(inside.size(), leaks, List.copyOf(sources), now, faces == 0 ? 0.0F : lined / faces, chill);
		if (KNOWN.size() > 20000) {
			KNOWN.clear();
		}
		// Every block of air of the room has the same room around it, and every block of a hall is in the hall.
		for (BlockPos air : inside) {
			KNOWN.put(new Key(level, air.asLong()), room);
		}
		KNOWN.put(new Key(level, pos.asLong()), room);
		return hall ? null : room;
	}

	private static void heatOf(Level level, BlockPos pos, Set<BlockPos> burning, List<Source> sources) {
		if (burning.contains(pos)) {
			return;
		}
		float heat = Climate.heat(level.getBlockState(pos));
		if (heat > 0.0F) {
			burning.add(pos.immutable());
			sources.add(new Source(pos.immutable(), heat));
		}
	}

	/** How well a block keeps the heat of a room in: 1 for wool, carpets and hay, less for snow and wood, nothing for stone or glass. */
	public static float lining(BlockState state) {
		if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS) || state.is(Blocks.HAY_BLOCK)) {
			return 1.0F;
		}
		if (state.is(Blocks.SNOW_BLOCK) || state.is(WinterThings.SNOW_BRICKS) || state.is(Blocks.SNOW)) {
			return 0.8F;
		}
		if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS)) {
			return 0.4F;
		}
		return 0.0F;
	}

	/** Whether air goes through here: nothing to bump into, or a door, a trapdoor or a gate standing open. */
	static boolean isAir(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			return true;
		}
		if (!state.getFluidState().isEmpty()) {
			return false;
		}
		if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock) {
			return state.getValue(BlockStateProperties.OPEN);
		}
		return state.getCollisionShape(level, pos).isEmpty();
	}
}
