package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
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
import net.minecraft.world.level.biome.Biomes;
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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Heat and cold. Only things that really burn give warmth: a campfire or lava does, glowstone and
 * redstone lamps do not. Blocks from other mods are recognised by what they are, or by the tags
 * livingseasons:heat/strong, heat/medium, heat/weak and livingseasons:cold.
 */
public final class Climate {
	/** This much warmth melts snow and keeps people from freezing. */
	static final float MELTING = 4.0F;
	/** How much warmer it feels at noon in the sun than in the shade. */
	public static final float SUN_DEGREES = 5.0F;
	/** Nobody needs ice below this temperature. */
	private static final float WARM = 20.0F;
	/** Lava is everywhere down there, so it does not make it much hotter. */
	private static final float MOST_NETHER_HEAT = 8.0F;
	/** Above this a closed room heats up more slowly. */
	public static final float ROOM_WARM = 26.0F;
	private static final int CHILL_REACH = 4;
	private static final int CHILL_REACH_UP = 3;
	private static final int REACH = 5;
	private static final int REACH_UP = 3;
	private static final int MELT_RADIUS = 8;
	private static final int MELT_TRIES = 12;
	/** What each kind of block gives, worked out once. The server and the client both ask. */
	private static final Map<BlockState, Float> HEAT = new ConcurrentHashMap<>();
	private static final Map<BlockState, Float> COLD = new ConcurrentHashMap<>();

	private Climate() {
	}

	/** How much heat a block gives off right next to it. */
	public static float heatOf(BlockState state) {
		// A tiled stove gives back the heat of its tiles after the fire has gone out.
		if (state.getBlock() instanceof TileStoveBlock) {
			return TileStoveBlock.heatOf(state);
		}
		if (state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) {
			return 0.0F;
		}
		if (state.is(SeasonTags.COLD_FIRE)) {
			return 0.0F;
		}
		// What the data packs of a mod pack say comes before anything the mod would guess.
		Float ruled = Rules.heatOf(state);
		if (ruled != null) {
			return Math.max(0.0F, ruled);
		}
		Block block = state.getBlock();
		if (block instanceof SaunaStoveBlock) {
			return SaunaStoveBlock.HEAT;
		}
		if (block instanceof FireplaceBlock) {
			return FireplaceBlock.HEAT;
		}
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(SeasonTags.HEAT_STRONG)
				|| block instanceof BaseFireBlock || block instanceof CampfireBlock) {
			return 14.0F;
		}
		if (state.is(SeasonTags.HEAT_MEDIUM) || block instanceof AbstractFurnaceBlock || block instanceof MagmaBlock || state.is(WinterThings.HOT_SPRING_STONE)) {
			return 10.0F;
		}
		if (state.is(SeasonTags.HEAT_WEAK) || state.is(BlockTags.CANDLES) || block instanceof LanternBlock && !(block instanceof FireflyJarBlock) && !(block instanceof StarLanternBlock)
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
		return strongest(level, pos, REACH, REACH_UP, HEAT, Climate::heatOf, 2.0F);
	}

	/**
	 * The strongest of something around pos that fades with distance. Parts of the world whose blocks hold none of it
	 * are skipped at once, and what a kind of block gives is worked out only once.
	 */
	/**
	 * A chunk that is loaded already. The server hands its chunks only to its own thread, so anyone else, such as the
	 * game window of a world of one's own, asks it and waits for the answer.
	 */
	@Nullable
	private static LevelChunk loaded(Level level, int chunkX, int chunkZ) {
		if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
			return server.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) instanceof LevelChunk chunk ? chunk : null;
		}
		return level.getChunkSource().getChunkNow(chunkX, chunkZ);
	}

	private static float strongest(Level level, BlockPos pos, int reach, int reachUp, Map<BlockState, Float> known,
			ToDoubleFunction<BlockState> of, float fade) {
		Predicate<BlockState> gives = state -> amount(known, of, state) > 0.0F;
		int lowest = Math.max(pos.getY() - reachUp, level.getMinBuildHeight());
		int highest = Math.min(pos.getY() + reachUp, level.getMaxBuildHeight() - 1);
		float most = 0.0F;
		for (int chunkX = pos.getX() - reach >> 4; chunkX <= pos.getX() + reach >> 4; chunkX++) {
			for (int chunkZ = pos.getZ() - reach >> 4; chunkZ <= pos.getZ() + reach >> 4; chunkZ++) {
				// Only what is loaded already: nothing is loaded for a guess at the weather.
				LevelChunk chunk = loaded(level, chunkX, chunkZ);
				if (chunk == null) {
					continue;
				}
				int fromX = Math.max(pos.getX() - reach, chunkX << 4);
				int toX = Math.min(pos.getX() + reach, (chunkX << 4) + 15);
				int fromZ = Math.max(pos.getZ() - reach, chunkZ << 4);
				int toZ = Math.min(pos.getZ() + reach, (chunkZ << 4) + 15);
				for (int sectionY = lowest >> 4; sectionY <= highest >> 4; sectionY++) {
					LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
					if (section.hasOnlyAir() || !section.maybeHas(gives)) {
						continue;
					}
					int fromY = Math.max(lowest, sectionY << 4);
					int toY = Math.min(highest, (sectionY << 4) + 15);
					for (int y = fromY; y <= toY; y++) {
						for (int z = fromZ; z <= toZ; z++) {
							for (int x = fromX; x <= toX; x++) {
								BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
								if (state.isAir()) {
									continue;
								}
								float amount = amount(known, of, state);
								if (amount > most) {
									float dx = x - pos.getX();
									float dy = y - pos.getY();
									float dz = z - pos.getZ();
									most = Math.max(most, amount - fade * Mth.sqrt(dx * dx + dy * dy + dz * dz));
								}
							}
						}
					}
				}
			}
		}
		return most;
	}

	/** What {@link #heatOf} says, from memory. */
	public static float heat(BlockState state) {
		return amount(HEAT, Climate::heatOf, state);
	}

	private static float amount(Map<BlockState, Float> known, ToDoubleFunction<BlockState> of, BlockState state) {
		Float amount = known.get(state);
		if (amount == null) {
			amount = (float) of.applyAsDouble(state);
			known.put(state, amount);
		}
		return amount;
	}

	/** Tags of heat and cold can change with data packs. */
	static void init() {
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> forget());
		Rules.init();
	}

	/** Forgets what every block gives, so that it is worked out again. */
	static void forget() {
		HEAT.clear();
		Rooms.forget();
		COLD.clear();
	}

	private static float netherTemperature(Holder<Biome> biome) {
		return biome.is(Biomes.BASALT_DELTAS) ? 45.0F : biome.is(Biomes.WARPED_FOREST) ? 34.0F : biome.is(Biomes.SOUL_SAND_VALLEY) ? 33.0F
				: biome.is(Biomes.CRIMSON_FOREST) ? 39.0F : 41.0F;
	}

	/** How much cold a block gives off right next to it. The blue fire of souls burns without any warmth. */
	public static float coldOf(BlockState state) {
		if (state.is(SeasonTags.COLD_FIRE)) {
			return state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT) ? 0.0F : state.getLightEmission() >= 10
					&& !(state.getBlock() instanceof BaseTorchBlock) && !(state.getBlock() instanceof LanternBlock) ? 13.0F : 9.0F;
		}
		Float ruled = Rules.heatOf(state);
		if (ruled != null) {
			return Math.max(0.0F, -ruled);
		}
		return state.is(Blocks.BLUE_ICE) ? 17.0F : state.is(Blocks.PACKED_ICE) ? 13.0F : state.is(SeasonTags.COLD) ? 10.0F
				: state.is(BlockTags.ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(SeasonBlocks.RIVER_ICE) ? 7.0F : state.is(Blocks.POWDER_SNOW_CAULDRON) ? 8.0F : state.is(SeasonBlocks.ICICLE) || state.is(Blocks.WATER_CAULDRON) ? 4.0F : 0.0F;
	}

	/** How much ice nearby takes away from the heat, in degrees. */
	/** How many degrees cold things nearby take off the heat. */
	public static float chill(Level level, BlockPos pos) {
		return strongest(level, pos, CHILL_REACH, CHILL_REACH_UP, COLD, Climate::coldOf, 2.2F);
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
			return netherTemperature(level.getBiome(pos)) + NetherTime.warmth() + Math.min(heat, MOST_NETHER_HEAT);
		}
		if (level.dimension() == Level.END) {
			return -18.0F + heat;
		}
		Biome biome = level.getBiome(pos).value();
		int sky = level.getBrightness(LightLayer.SKY, pos);
		// In a closed room the fires warm all of its air, and nothing burning on the other side of a wall does.
		Rooms.Room room = isOutside(level, pos) ? null : Rooms.around(level, pos);
		if (room != null) {
			heat = Math.max(Math.max(0.0F, room.near(pos) - 2.0F) * 2.5F, room.heating());
		}
		// Whoever is up to the neck in a snowdrift is not in a cave.
		if (sky == 0 && !Snow.isSnow(level.getBlockState(pos))) {
			// Deep below the ground it is always the same.
			return roomWarmth(room, 9.0F + heat + Math.max(0, 20 - pos.getY()) * 0.12F);
		}
		float outside = outdoorTemperature(level, biome, pos);
		if (isOutside(level, pos)) {
			return heat + outside;
		}
		// Snow walls keep in the warmth of whoever is inside, so an igloo is warm even in a blizzard.
		if (outside < 10.0F && SnowBricks.isInIgloo(level, pos)) {
			return heat + Mth.lerp(0.8F, outside, 10.0F);
		}
		// Other walls keep out half of the cold and of the heat, a closed room a little more.
		return roomWarmth(room, heat + Mth.lerp(room != null ? room.shelter() : 0.45F, outside, 15.0F));
	}

	/**
	 * A closed room warms up quickly to begin with, but the hotter it gets, the more of its heat goes out through the walls. Ice
	 * in it cools it, but not below the cold of melting ice.
	 */
	private static float roomWarmth(@Nullable Rooms.Room room, float warmth) {
		if (room == null) {
			return warmth;
		}
		float warm = warmth > ROOM_WARM ? ROOM_WARM + (warmth - ROOM_WARM) * 0.35F : warmth;
		float cooling = room.cooling();
		return cooling <= 0.0F ? warm : Math.max(Math.min(warm, ICE_HOUSE), warm - cooling);
	}

	/** As cold as an ice house gets: a little above freezing. */
	public static final float ICE_HOUSE = 2.0F;

	/** The temperature out in the open at this place, whatever burns nearby. */
	public static float outdoorTemperature(Level level, BlockPos pos) {
		return outdoorTemperature(level, level.getBiome(pos).value(), pos);
	}

	private static float outdoorTemperature(Level level, Biome biome, BlockPos pos) {
		float outside = Eclipse.cool(level, outdoorTemperature(biome, pos, SeasonClock.isRunning() ? SeasonClock.year() : 1.0F, level.getSunAngle(1.0F),
				SeasonClock.weather(), SeasonClock.severity()));
		// Freezing rain falls through a cold layer of air.
		return Glaze.isIcyDay(level) && Glaze.isIcyRain(biome, pos) ? Math.min(outside, -1.0F) : outside;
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
			case SLEET -> -2.5F - 1.5F * severity;
			case RAIN, DOWNPOUR, HAIL, THUNDERSTORM, TORNADO -> -3.0F - 2.0F * severity;
			default -> 0.0F;
		};
		// Never above zero where water freezes, and never below where it does not.
		boolean freezing = SeasonClock.isCold(biome, pos.getY(), year) || biome.getBaseTemperature() < 0.15F;
		return freezing ? Math.min(temperature, -0.5F) : Math.max(temperature, 1.0F);
	}

	/** How cold the wind makes it feel out in the open, and how much ice cools in the heat. */
	public static float feltTemperature(Level level, BlockPos pos) {
		return feltTemperature(level, pos, 1.0F);
	}

	/** @param exposed how much of the wind gets through the clothes */
	static float feltTemperature(Level level, BlockPos pos, float exposed) {
		float temperature = temperature(level, pos);
		if (temperature > WARM) {
			return Math.max(WARM, temperature - chill(level, pos));
		}
		if (level.dimension() != Level.OVERWORLD || !isOutside(level, pos) || temperature > 12.0F) {
			return temperature;
		}
		return temperature - SeasonClock.windStrength() * 9.0F * exposed;
	}

	/** How strongly the sun shines on this place, 0 in the shade or at night, 1 at noon under a clear sky. */
	public static float sun(Level level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD || level.isRaining() || !isOutside(level, pos)) {
			return 0.0F;
		}
		float height = Mth.clamp(Mth.cos(level.getSunAngle(1.0F)) * 1.4F, 0.0F, 1.0F);
		float clouds = SeasonClock.isRunning() ? Mth.clamp((SeasonClock.cloudiness() - 0.3F) / 0.7F, 0.0F, 1.0F) : 0.0F;
		return height * (1.0F - 0.6F * clouds) * (1.0F - Eclipse.darkness(level, 0.0F));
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

	/** Ice or a soul lantern in the hand cools a little. */
	public static float carriedCold(LivingEntity holder) {
		float most = 0.0F;
		for (ItemStack stack : holder.getHandSlots()) {
			Float ruled = Rules.heatOf(stack);
			if (ruled != null) {
				most = Math.max(most, Math.min(3.0F, Math.max(0.0F, -ruled)));
				continue;
			}
			float cold = stack.getItem() instanceof BlockItem item ? coldOf(item.getBlock().defaultBlockState()) : stack.is(Items.SNOWBALL) ? 4.0F : 0.0F;
			most = Math.max(most, cold >= 13.0F ? 3.0F : cold >= 7.0F ? 2.0F : cold > 0.0F ? 1.0F : 0.0F);
		}
		return most;
	}

	/** A torch or a lantern in the hand warms a little, a campfire or a bucket of lava a little more. */
	public static int carriedWarmth(LivingEntity holder) {
		int warmth = WonderBlocks.hasEmber(holder) ? 2 : 0;
		for (ItemStack stack : holder.getHandSlots()) {
			Float ruled = Rules.heatOf(stack);
			if (ruled != null) {
				warmth = Math.max(warmth, Math.min(2, Math.max(0, Math.round(ruled))));
				continue;
			}
			float heat = stack.is(Items.LAVA_BUCKET) ? 14.0F
					: stack.getItem() instanceof BlockItem item ? heatOf(item.getBlock().defaultBlockState()) : 0.0F;
			warmth = Math.max(warmth, heat >= 14.0F ? 2 : heat > 0.0F ? 1 : 0);
		}
		return warmth;
	}

	static void tick(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			meltAround(level, player.blockPosition(), level.getRandom());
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
