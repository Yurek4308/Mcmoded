package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Heat and cold. Only things that really burn give warmth: a campfire or lava does, glowstone and
 * redstone lamps do not. Blocks from other mods are recognised by what they are, or by the tags
 * livingseasons:heat/strong, heat/medium, heat/weak and livingseasons:cold.
 */
public final class Climate {
	/** This much warmth melts snow and keeps people from freezing. */
	static final float MELTING = 4.0F;
	private static final int REACH = 5;
	private static final int REACH_UP = 3;
	private static final int MELT_RADIUS = 8;
	private static final int MELT_TRIES = 12;

	private Climate() {
	}

	/** How much heat a block gives off right next to it. */
	public static float heatOf(BlockState state) {
		if (state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) {
			return 0.0F;
		}
		Block block = state.getBlock();
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(SeasonTags.HEAT_STRONG)
				|| block instanceof BaseFireBlock || block instanceof CampfireBlock) {
			return 14.0F;
		}
		if (state.is(SeasonTags.HEAT_MEDIUM) || block instanceof AbstractFurnaceBlock || block instanceof MagmaBlock) {
			return 10.0F;
		}
		if (state.is(SeasonTags.HEAT_WEAK) || state.is(BlockTags.CANDLES) || block instanceof LanternBlock
				|| block instanceof BaseTorchBlock && !(block instanceof RedstoneTorchBlock)) {
			return 8.0F;
		}
		return 0.0F;
	}

	/** Warmth at a position. It fades by two with every block of distance. */
	public static float warmth(Level level, BlockPos pos) {
		// Every heat source glows, so darkness saves the search.
		if (level.getBrightness(LightLayer.BLOCK, pos) == 0) {
			return 0.0F;
		}
		float warmest = 0.0F;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-REACH, -REACH_UP, -REACH), pos.offset(REACH, REACH_UP, REACH))) {
			BlockState state = level.getBlockState(near);
			if (state.isAir()) {
				continue;
			}
			float heat = heatOf(state);
			if (heat > 0.0F) {
				warmest = Math.max(warmest, heat - 2.0F * (float) Math.sqrt(near.distSqr(pos)));
			}
		}
		return warmest;
	}

	/** Snow on packed ice, blue ice and the like does not melt by itself. */
	static boolean isChilled(BlockState ground) {
		return ground.is(SeasonTags.COLD) || ground.is(Blocks.PACKED_ICE) || ground.is(Blocks.BLUE_ICE);
	}

	public static boolean isOutside(Level level, BlockPos pos) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1;
	}

	/** The temperature in degrees Celsius, as a thermometer held here would show it. */
	public static float temperature(Level level, BlockPos pos) {
		float heat = Math.max(0.0F, warmth(level, pos) - 2.0F) * 2.5F;
		if (level.dimension() == Level.NETHER) {
			return 48.0F + heat;
		}
		if (level.dimension() == Level.END) {
			return -18.0F + heat;
		}
		Biome biome = level.getBiome(pos).value();
		int sky = level.getBrightness(LightLayer.SKY, pos);
		if (sky == 0) {
			// Deep below the ground it is always the same.
			return 9.0F + heat + Math.max(0, 20 - pos.getY()) * 0.12F;
		}
		float outside = outdoorTemperature(level, biome, pos);
		// Walls keep out half of the cold and of the heat.
		return heat + (isOutside(level, pos) ? outside : Mth.lerp(0.45F, outside, 15.0F));
	}

	/** The temperature out in the open at this place, whatever burns nearby. */
	public static float outdoorTemperature(Level level, BlockPos pos) {
		return outdoorTemperature(level, level.getBiome(pos).value(), pos);
	}

	private static float outdoorTemperature(Level level, Biome biome, BlockPos pos) {
		return outdoorTemperature(biome, pos, SeasonClock.isRunning() ? SeasonClock.year() : 1.0F, level.getSunAngle(1.0F),
				SeasonClock.weather(), SeasonClock.severity());
	}

	/** The temperature under the open sky at this place when so many ticks have passed. */
	public static float temperatureIn(Level level, BlockPos pos, int ticks) {
		Forecast then = Outlook.in(ticks);
		float year = (SeasonClock.year() + ticks / (24000.0F * SeasonClock.daysPerSeason())) % 4.0F;
		float sun = level.dimensionType().timeOfDay(level.getDayTime() + ticks) * Mth.TWO_PI;
		return outdoorTemperature(level.getBiome(pos).value(), pos, year, sun, then.weather(), then.severity());
	}

	private static float outdoorTemperature(Biome biome, BlockPos pos, float year, float sun, Weather weather, float severity) {
		float base = biome.getBaseTemperature();
		float mean = 8.0F + (base - 0.75F) * 15.0F;
		boolean seasonal = SeasonClock.hasSeasons(biome);
		float temperature = mean + (seasonal ? 14.0F : 3.0F) * Mth.cos(Mth.PI * 2.0F * (year - 1.5F) / 4.0F);
		temperature += seasonal ? Phase.at(year).warmer : 0.0F;
		temperature += 4.5F * Mth.cos(sun - 0.35F);
		temperature -= Math.max(0, pos.getY() - 64) * 0.05F;
		temperature += switch (weather) {
			case HEATWAVE -> 5.0F + 8.0F * severity;
			case BLIZZARD -> -6.0F - 8.0F * severity;
			case SNOWFALL -> -1.0F - 2.0F * severity;
			case DRIZZLE, FOG -> -1.5F;
			case RAIN, DOWNPOUR, HAIL, THUNDERSTORM, TORNADO -> -3.0F - 2.0F * severity;
			default -> 0.0F;
		};
		// Never above zero where water freezes, and never below where it does not.
		boolean freezing = SeasonClock.isCold(biome, pos.getY(), year) || biome.getBaseTemperature() < 0.15F;
		return freezing ? Math.min(temperature, -0.5F) : Math.max(temperature, 1.0F);
	}

	/** How cold the wind makes it feel out in the open. */
	public static float feltTemperature(Level level, BlockPos pos) {
		float temperature = temperature(level, pos);
		if (level.dimension() != Level.OVERWORLD || !isOutside(level, pos) || temperature > 12.0F) {
			return temperature;
		}
		return temperature - SeasonClock.windStrength() * 9.0F;
	}

	public static float pressureOf(Forecast forecast) {
		return forecast.weather().pressure(forecast.severity());
	}

	/** Air pressure in hectopascal. It starts to change before the weather does. */
	public static float pressure() {
		float now = SeasonClock.weather().pressure(SeasonClock.severity());
		if (SeasonClock.forecast().isEmpty()) {
			return now;
		}
		Forecast next = SeasonClock.forecast().getFirst();
		float coming = 1.0F - Mth.clamp(SeasonClock.weatherTicks() / 4800.0F, 0.0F, 1.0F);
		return Mth.lerp(coming * 0.85F, now, next.weather().pressure(next.severity()));
	}

	/** Out in the open during a blizzard, with no fire close by. */
	public static boolean isInBlizzard(Player player) {
		Level level = player.level();
		if (SeasonClock.weather() != Weather.BLIZZARD || level.dimension() != Level.OVERWORLD) {
			return false;
		}
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		return isOutside(level, pos) && isCold(level, pos) && warmth(level, pos) < MELTING;
	}

	/** Out in the sun during a heat wave. */
	private static boolean isInScorchingSun(Player player) {
		Level level = player.level();
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		return SeasonClock.weather() == Weather.HEATWAVE && level.dimension() == Level.OVERWORLD && level.isDay()
				&& !player.isInWater() && isOutside(level, pos);
	}

	/** Extreme cold and heat make players hungry faster. */
	public static float hunger(Player player) {
		if (player.level().isClientSide) {
			return 1.0F;
		}
		return isInBlizzard(player) ? 2.0F : isInScorchingSun(player) ? 1.25F + 0.5F * SeasonClock.severity() : 1.0F;
	}

	private static boolean isCold(Level level, BlockPos pos) {
		Biome biome = level.getBiome(pos).value();
		return biome.coldEnoughToSnow(pos) || SeasonClock.isCold(biome, pos);
	}

	/** A torch or a lantern in the hand warms a little, a campfire or a bucket of lava a little more. */
	public static int carriedWarmth(LivingEntity holder) {
		int warmth = 0;
		for (ItemStack stack : holder.getHandSlots()) {
			float heat = stack.is(Items.LAVA_BUCKET) ? 14.0F
					: stack.getItem() instanceof BlockItem item ? heatOf(item.getBlock().defaultBlockState()) : 0.0F;
			warmth = Math.max(warmth, heat >= 14.0F ? 2 : heat > 0.0F ? 1 : 0);
		}
		return warmth;
	}

	/**
	 * How fast a player loses warmth, 0 for not at all. A calm winter day is harmless. Blizzards, icy water
	 * and wet snowy nights are not.
	 */
	public static int chill(ServerPlayer player) {
		Level level = player.level();
		if (level.dimension() != Level.OVERWORLD) {
			return 0;
		}
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		if (!isCold(level, pos)) {
			return 0;
		}
		int chill = 1;
		if (player.isInWater()) {
			chill += 5;
		}
		if (isOutside(level, pos)) {
			chill += level.isNight() ? 1 : 0;
			chill += SeasonClock.weather() == Weather.SNOWFALL ? 1 : 0;
			chill += SeasonClock.weather() == Weather.BLIZZARD ? 3 + Math.round(SeasonClock.severity() * 2.0F) : 0;
			chill += SeasonClock.weather() != Weather.BLIZZARD && SeasonClock.windStrength() > 0.6F ? 1 : 0;
		}
		BlockState floor = level.getBlockState(player.getOnPos());
		chill += isChilled(floor) || floor.is(BlockTags.ICE) ? 1 : 0;
		return chill >= 4 && warmth(level, pos) < MELTING ? Math.max(0, chill - 3 - carriedWarmth(player)) : 0;
	}

	static void tick(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (SeasonConfig.get().freezingPlayers && !player.isSpectator() && !player.isCreative() && player.canFreeze()) {
				freeze(player);
			}
			meltAround(level, player.blockPosition(), level.getRandom());
		}
	}

	/** Vanilla thaws a player by two every tick, so freezing has to add a little more than that. */
	private static void freeze(ServerPlayer player) {
		// The check searches for fires nearby, so it runs four times a second and counts for five ticks.
		if (player.tickCount % 5 == 0) {
			int chill = chill(player);
			if (chill > 0) {
				int gain = 10 + Math.min(chill, 5);
				player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 11, player.getTicksFrozen() + gain));
			}
		}
	}

	/** Snow near a fire melts while you watch, so a row of torches clears a path. */
	private static void meltAround(ServerLevel level, BlockPos around, RandomSource random) {
		for (int i = 0; i < MELT_TRIES; i++) {
			int x = around.getX() + random.nextInt(MELT_RADIUS * 2 + 1) - MELT_RADIUS;
			int z = around.getZ() + random.nextInt(MELT_RADIUS * 2 + 1) - MELT_RADIUS;
			if (Snow.isLoaded(level, x, z) && Snow.depth(level, x, z) > 0
					&& warmth(level, Snow.top(level, x, z)) >= MELTING) {
				Snow.remove(level, x, z, 1);
			}
		}
	}
}
