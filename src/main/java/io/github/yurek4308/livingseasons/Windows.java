package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Finds glass, panes and windows of every kind, also from other mods, and tells which sides face the weather. */
public final class Windows {
	/** Eaves keep off rain that falls straight down, but not what the wind blows in. */
	private static final int OVERHANG = 3;
	/** Narrower than this, a side is a frame and not a pane. */
	private static final double NARROWEST = 0.35;

	private static final Map<Block, Boolean> KNOWN = new ConcurrentHashMap<>();

	private Windows() {
	}

	/**
	 * One flat side of a window, in blocks from the corner of its block.
	 *
	 * @param depth where the side lies along the axis it faces
	 * @param left  smallest x or z
	 * @param top   distance from the top of the block
	 */
	public record Pane(Direction face, float depth, float left, float top, float right, float bottom) {
	}

	static void forget() {
		KNOWN.clear();
	}

	public static boolean isWindow(BlockState state) {
		return !state.isAir() && KNOWN.computeIfAbsent(state.getBlock(), Windows::decide);
	}

	private static boolean decide(Block block) {
		BlockState state = block.defaultBlockState();
		if (state.is(SeasonTags.NOT_WINDOWS)) {
			return false;
		}
		if (state.is(SeasonTags.WINDOWS)) {
			return true;
		}
		// Glowstone and the like sound like glass, but nobody can look through them.
		if (state.getSoundType() != SoundType.GLASS || state.canOcclude() || state.getLightEmission() > 0) {
			return false;
		}
		String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
		return block instanceof TransparentBlock || block instanceof IronBarsBlock || name.contains("glass") || name.contains("window")
				|| name.contains("pane");
	}

	/** The upright sides of a window that are not hidden by another block. */
	public static List<Pane> panes(BlockGetter level, BlockPos pos, BlockState state) {
		List<Pane> panes = new ArrayList<>();
		for (AABB box : state.getShape(level, pos).toAabbs()) {
			double height = box.maxY - box.minY;
			for (Direction face : Direction.Plane.HORIZONTAL) {
				Direction.Axis across = face.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
				if (height < NARROWEST || box.max(across) - box.min(across) < NARROWEST) {
					continue;
				}
				boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
				double depth = positive ? box.max(face.getAxis()) : box.min(face.getAxis());
				if (positive ? depth > 0.999 : depth < 0.001) {
					BlockPos beside = pos.relative(face);
					BlockState neighbour = level.getBlockState(beside);
					if (neighbour.isCollisionShapeFullBlock(level, beside)) {
						continue;
					}
				}
				panes.add(new Pane(face, (float) depth, (float) box.min(across), (float) (1.0 - box.maxY),
						(float) box.max(across), (float) (1.0 - box.minY)));
			}
		}
		return panes;
	}

	/** Whether rain and wind reach this side of a block. */
	public static boolean isExposed(Level level, BlockPos pos, Direction face) {
		if (face == Direction.DOWN) {
			return false;
		}
		if (face == Direction.UP) {
			return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1;
		}
		BlockPos.MutableBlockPos out = pos.mutable();
		for (int i = 0; i < OVERHANG; i++) {
			out.move(face);
			if (level.getBlockState(out).isCollisionShapeFullBlock(level, out)) {
				return false;
			}
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, out.getX(), out.getZ()) <= out.getY()) {
				return true;
			}
		}
		return false;
	}

	/** Whether there is anything on the glass that a hand could wipe off. */
	public static boolean hasCoating(Level level, BlockPos pos, Direction face) {
		return isExposed(level, pos, face) && (level.isRaining() || SeasonClock.grime() > 0.05F || SeasonClock.plaster() > 0.05F
				|| frost(level, pos) > 0.05F || hasLeaves());
	}

	/** Wet leaves stick to the glass in autumn. */
	public static boolean hasLeaves() {
		float year = SeasonClock.year();
		return year > 2.35F && year < 3.1F;
	}

	/** How far ice ferns have grown, 0 to 1. They need frost, and a hard one covers everything. */
	public static float frost(Level level, BlockPos pos) {
		if (!SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD) {
			return 0.0F;
		}
		return Math.clamp((-1.0F - Climate.outdoorTemperature(level, pos)) / 9.0F, 0.0F, 1.0F);
	}

	/**
	 * How far ice ferns have grown on one window. They grow through the night and shrink a little in the sun, and a stove
	 * or a fire in the room thaws the glass from the inside.
	 *
	 * @param outside right in front of the glass, outdoors
	 * @param inside right behind it, in the room
	 */
	public static float frost(Level level, BlockPos outside, BlockPos inside) {
		float frost = frost(level, outside);
		if (frost <= 0.0F) {
			return 0.0F;
		}
		long time = level.getDayTime() % 24000L;
		boolean night = time > 13000L && time < 23500L;
		frost = night ? Math.min(1.0F, frost * 1.3F + 0.1F) : frost * (1.0F - 0.45F * Climate.sun(level, outside));
		float stove = Climate.warmth(level, inside);
		return frost * Mth.clamp(1.0F - (stove - 1.0F) / 8.0F, 0.0F, 1.0F);
	}

	// How the two slow coatings change, per second.

	static float grimeChange(Weather weather, float severity, float wind) {
		if (weather.wet) {
			return weather.needsWinter() ? 0.0F : -0.012F - 0.02F * severity;
		}
		if (weather == Weather.SANDSTORM) {
			return 0.008F + 0.01F * severity;
		}
		return (0.0002F + 0.0022F * wind * wind) * (weather == Weather.HEATWAVE ? 2.0F : weather == Weather.FOG ? 0.3F : 1.0F);
	}

	static float plasterChange(Weather weather, float severity, float wind, boolean frosty) {
		if (!frosty) {
			return -0.02F;
		}
		return switch (weather) {
			case BLIZZARD -> 0.02F + 0.02F * severity;
			case SNOWFALL -> 0.002F + 0.008F * wind + 0.004F * severity;
			default -> -0.0006F - 0.002F * wind;
		};
	}
}
