package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Igloos: domes of snow bricks, rounded off with stairs and slabs, in a few designs. A small one with a short way in, a bigger one
 * with windows of ice and a tunnel against the wind, and a big one with a little room at its side. Out on the snowy plains one finds
 * them now and then, left by someone, with a sleeping bag and a couple of candles inside. Like any igloo they melt in a thaw.
 */
public final class Igloos {
	public static final Feature<NoneFeatureConfiguration> FEATURE = Registry.register(BuiltInRegistries.FEATURE, LivingSeasons.id("igloo"), new Found());
	private static final ResourceKey<PlacedFeature> PLACED = ResourceKey.create(Registries.PLACED_FEATURE, LivingSeasons.id("igloo"));

	/** The designs, from small to big. */
	public enum Design {
		SMALL(3.2F, 2.9F, 1, 0, false),
		WINDOWS(3.8F, 3.3F, 2, 2, false),
		BIG(4.6F, 3.9F, 2, 3, true);

		final float across;
		final float high;
		final int tunnel;
		final int windows;
		final boolean sideRoom;

		Design(float across, float high, int tunnel, int windows, boolean sideRoom) {
			this.across = across;
			this.high = high;
			this.tunnel = tunnel;
			this.windows = windows;
			this.sideRoom = sideRoom;
		}

		/** How far from the middle it reaches, the way in and a side room included. */
		public int reach() {
			return (int) Math.ceil(across) + tunnel + (sideRoom ? 4 : 1);
		}
	}

	private Igloos() {
	}

	static void init() {
		BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.ICE_SPIKES),
				GenerationStep.Decoration.SURFACE_STRUCTURES, PLACED);
	}

	/** Builds an igloo whose floor is at {@code floor}, the first air above the ground in its middle, with its way in towards {@code door}. */
	public static void build(Placer world, BlockPos floor, Direction door, Design design, boolean furnished, RandomSource random) {
		Direction side = door.getClockWise();
		Room main = new Room(floor, design.across, design.high);
		Room room = design.sideRoom ? new Room(floor.relative(side, Math.round(design.across + 1.4F)), 2.5F, 2.3F) : null;
		if (room != null) {
			dome(world, room);
		}
		dome(world, main);
		// Packed snow underfoot.
		int inner = (int) Math.ceil(design.across - 1.0F);
		for (int dx = -inner; dx <= inner; dx++) {
			for (int dz = -inner; dz <= inner; dz++) {
				if (dx * dx + dz * dz <= (design.across - 1.0F) * (design.across - 1.0F)) {
					world.set(floor.offset(dx, -1, dz), Blocks.SNOW_BLOCK.defaultBlockState());
				}
			}
		}
		// The way in: through the wall, and for the bigger ones on through a low tunnel that keeps the wind out.
		passage(world, floor, door, (int) Math.floor(design.across - 1.0F), (int) Math.ceil(design.across) + design.tunnel - 1, true, main, room);
		if (room != null) {
			// A low way through to the side room.
			passage(world, floor, side, 1, Math.round(design.across + 1.4F) - 1, false, main, room);
		}
		windows(world, main, door, design);
		if (furnished) {
			furnish(world, floor, door);
		}
	}

	/** A dome: its middle on the floor, how far it reaches across and how high. */
	private record Room(BlockPos floor, float across, float high) {
		boolean hollow(BlockPos pos) {
			return inside(pos.getX() - floor.getX(), pos.getY() - floor.getY(), pos.getZ() - floor.getZ(), across - 1.0F, high - 1.0F);
		}

		boolean holds(BlockPos pos) {
			return inside(pos.getX() - floor.getX(), pos.getY() - floor.getY(), pos.getZ() - floor.getZ(), across, high);
		}
	}

	private static boolean hollow(BlockPos pos, Room main, Room room) {
		return main.hollow(pos) || room != null && room.hollow(pos);
	}

	/** A way two blocks high and one wide from {@code from} to {@code to} blocks out: walls of snow bricks where there is no room around it, and a roof over it. */
	private static void passage(Placer world, BlockPos floor, Direction way, int from, int to, boolean outside, Room main, Room room) {
		Direction side = way.getClockWise();
		for (int step = from; step <= to; step++) {
			BlockPos at = floor.relative(way, step);
			world.set(at, Blocks.AIR.defaultBlockState());
			world.set(at.above(), Blocks.AIR.defaultBlockState());
			for (BlockPos wall : new BlockPos[] {at.relative(side), at.relative(side).above(), at.relative(side.getOpposite()), at.relative(side.getOpposite()).above()}) {
				if (!hollow(wall, main, room)) {
					world.set(wall, WinterThings.SNOW_BRICKS.defaultBlockState());
				}
			}
			for (BlockPos roof : new BlockPos[] {at.above(2), at.relative(side).above(2), at.relative(side.getOpposite()).above(2)}) {
				if (!hollow(roof, main, room) && !main.holds(roof.above()) && (room == null || !room.holds(roof.above()))) {
					boolean edge = !roof.equals(at.above(2)) || outside && step == to;
					world.set(roof, edge ? WinterThings.SNOW_BRICK_SLAB.defaultBlockState() : WinterThings.SNOW_BRICKS.defaultBlockState());
				} else if (!hollow(roof, main, room)) {
					world.set(roof, WinterThings.SNOW_BRICKS.defaultBlockState());
				}
			}
			if (outside && !main.holds(at)) {
				world.set(at.below(), Blocks.SNOW_BLOCK.defaultBlockState());
			}
		}
	}

	/** A dome on the floor: a shell of snow bricks one block thick, its top and edges stepped with slabs and stairs so that it looks round. */
	private static void dome(Placer world, Room room) {
		BlockPos floor = room.floor();
		float across = room.across();
		float high = room.high();
		int reach = (int) Math.ceil(across);
		int up = (int) Math.ceil(high);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				for (int dy = 0; dy <= up; dy++) {
					BlockPos pos = floor.offset(dx, dy, dz);
					if (!inside(dx, dy, dz, across, high)) {
						continue;
					}
					if (inside(dx, dy, dz, across - 1.0F, high - 1.0F)) {
						world.set(pos, Blocks.AIR.defaultBlockState());
					} else {
						world.set(pos, shell(dx, dy, dz, across, high));
					}
				}
			}
		}
	}

	private static boolean inside(int dx, int dy, int dz, float across, float high) {
		if (across <= 0.0F || high <= 0.0F) {
			return false;
		}
		double y = dy + 0.5;
		return (dx * dx + dz * dz) / (double) (across * across) + y * y / (high * high) <= 1.0;
	}

	/** The block for a place in the shell: a full brick, or where the dome's surface passes low through it, a slab or a stair. */
	private static BlockState shell(int dx, int dy, int dz, float across, float high) {
		BlockState brick = WinterThings.SNOW_BRICKS.defaultBlockState();
		if (inside(dx, dy + 1, dz, across, high)) {
			return brick;
		}
		double flat = 1.0 - (dx * dx + dz * dz) / (double) (across * across);
		double surface = high * Math.sqrt(Math.max(0.0, flat)) - dy;
		if (surface < 0.5) {
			return WinterThings.SNOW_BRICK_SLAB.defaultBlockState();
		}
		if (surface < 0.95 && (dx != 0 || dz != 0)) {
			// The tall side of the stair towards the middle, the step outwards.
			Direction in = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
			return WinterThings.SNOW_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in);
		}
		return brick;
	}

	/** Windows of clear ice at eye height, to the sides and at the back, each in the first brick of the shell out from the middle. */
	private static void windows(Placer world, Room main, Direction door, Design design) {
		Direction[] ways = {door.getCounterClockWise(), door.getOpposite(), door.getClockWise()};
		for (int i = 0; i < design.windows; i++) {
			if (design.sideRoom && ways[i] == door.getClockWise()) {
				continue;
			}
			for (int far = 1; far <= Math.ceil(design.across); far++) {
				BlockPos at = main.floor().relative(ways[i], far).above(1);
				if (!main.hollow(at) && main.holds(at)) {
					if (world.get(at).is(WinterThings.SNOW_BRICKS)) {
						world.set(at, Blocks.ICE.defaultBlockState());
					}
					break;
				}
			}
		}
	}

	/** A sleeping bag at the back and two candles beside it: no more light than an igloo can bear without melting its windows. */
	private static void furnish(Placer world, BlockPos floor, Direction door) {
		Direction back = door.getOpposite();
		BlockPos foot = floor.relative(door.getCounterClockWise());
		BlockPos head = foot.relative(back);
		if (world.get(foot).isAir() && world.get(head).isAir()) {
			BlockState bag = Gear.SLEEPING_BAG.defaultBlockState().setValue(BedBlock.FACING, back);
			world.set(foot, bag.setValue(BedBlock.PART, BedPart.FOOT));
			world.set(head, bag.setValue(BedBlock.PART, BedPart.HEAD));
		}
		BlockPos candles = floor.relative(door.getClockWise()).relative(back);
		if (world.get(candles).isAir()) {
			world.set(candles, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
		}
	}

	/** Igloos found out on the snow, on flat ground. */
	private static final class Found extends Feature<NoneFeatureConfiguration> {
		Found() {
			super(NoneFeatureConfiguration.CODEC);
		}

		@Override
		public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
			WorldGenLevel level = context.level();
			RandomSource random = context.random();
			BlockPos origin = context.origin();
			Design design = Design.values()[random.nextInt(Design.values().length)];
			int reach = design.reach();
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
			for (int dx = -reach; dx <= reach; dx += 2) {
				for (int dz = -reach; dz <= reach; dz += 2) {
					int there = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX() + dx, origin.getZ() + dz);
					if (Math.abs(there - ground) > 1) {
						return false;
					}
				}
			}
			BlockPos floor = new BlockPos(origin.getX(), ground, origin.getZ());
			BlockState under = level.getBlockState(floor.below());
			if (!under.is(BlockTags.DIRT) && !under.is(Blocks.SNOW_BLOCK) && !under.is(Blocks.SNOW) && !under.is(BlockTags.BASE_STONE_OVERWORLD)) {
				return false;
			}
			// Make room: away with the snow cover, grass and saplings where it stands.
			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					for (int dy = 0; dy <= 5; dy++) {
						BlockPos pos = floor.offset(dx, dy, dz);
						if (!level.getBlockState(pos).isAir() && level.getBlockState(pos).canBeReplaced()) {
							level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
						}
					}
				}
			}
			build(Placer.of(level), floor, Direction.Plane.HORIZONTAL.getRandomDirection(random), design, true, random);
			return true;
		}
	}
}
