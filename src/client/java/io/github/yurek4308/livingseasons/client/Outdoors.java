package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.HomeThings;
import io.github.yurek4308.livingseasons.CaveFrost;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Glaze;
import io.github.yurek4308.livingseasons.HotSprings;
import io.github.yurek4308.livingseasons.MoreParticles;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.Season;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.WinterThings;
import io.github.yurek4308.livingseasons.Gear;
import io.github.yurek4308.livingseasons.Orchard;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What 1.9 brought to the outdoors on the side of the player: hoarfrost on fences, the halo, hushed snowfalls, misty eyes, a dry storm
 * on the horizon, tinkling ice, leaf whirls, shimmering heat, fish leaping at dusk and steaming hot springs.
 */
final class Outdoors {
	private static final int SPRING_REACH = 16;

	private static final class Whirl {
		double x;
		double y;
		double z;
		int left;
	}

	private static final List<Whirl> WHIRLS = new ArrayList<>();
	private static final List<BlockPos> SPRINGS = new ArrayList<>();
	/** The vents of geysers among the springs, and whether each was bursting a tick ago. */
	private static final Map<BlockPos, Boolean> VENTS = new HashMap<>();
	/** The roofs above the beds of villagers, where smoke rises from a stove in the cold. */
	private static final List<BlockPos> CHIMNEYS = new ArrayList<>();
	private static int chimneyCountdown;
	private static final int MOST_CHIMNEYS = 16;
	private static int springCountdown;

	private Outdoors() {
	}

	static void init() {
		ParticleFactoryRegistry.getInstance().register(MoreParticles.WHIRL_LEAF, WhirlLeafParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(MoreParticles.LEAPING_FISH, LeapingFishParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(MoreParticles.SHIMMER, ShimmerParticle.Provider::new);
		BlockRenderLayerMap.INSTANCE.putBlock(WinterThings.GLAZE, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(ColdThings.RINK_ICE, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(ColdThings.FROZEN_FALL, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(ColdThings.FALLEN_BRANCH, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(ColdThings.FISHING_NET, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(HomeThings.FIREPLACE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(HomeThings.GARLAND, RenderType.cutoutMipped());
		BlockRenderLayerMap.INSTANCE.putBlock(HomeThings.STRING_LIGHTS, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(HomeThings.SNOWMAN, RenderType.cutout());
		// The needles of a spruce with lights in them are coloured as the needles of any spruce; the lights keep their own colours.
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> tint == 0
				? Minecraft.getInstance().getBlockColors().getColor(Blocks.SPRUCE_LEAVES.defaultBlockState(), view, pos, 0) : -1, HomeThings.GARLAND);
		BlockRenderLayerMap.INSTANCE.putBlock(WinterThings.MELTWATER, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(Orchard.HANGING_APPLE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(Orchard.FALLEN_APPLE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(Gear.WEATHER_VANE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(Gear.SLEEPING_BAG, RenderType.cutout());
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? 0x3F76E4 : BiomeColors.getAverageWaterColor(view, pos),
				WinterThings.MELTWATER);
		EntityRendererRegistry.register(WinterThings.ICE_FLOE, IceFloeRenderer::new);
		EntityModelLayerRegistry.registerModelLayer(WeatherVaneRenderer.LAYER, WeatherVaneRenderer::createLayer);
		BlockEntityRenderers.register(Gear.WEATHER_VANE_ENTITY, WeatherVaneRenderer::new);
	}

	static int chimneys() {
		return CHIMNEYS.size();
	}

	static void reset() {
		io.github.yurek4308.livingseasons.Rooms.forget();
		WinterSky.reset();
		WinterStars.reset();
		LightPillars.reset();
		Frosting.reset();
		Muffle.reset();
		LensFog.reset();
		DryStorm.reset();
		WHIRLS.clear();
		SPRINGS.clear();
		VENTS.clear();
		CHIMNEYS.clear();
		chimneyCountdown = 0;
		Hearths.reset();
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye, boolean outside, boolean here) {
		Muffle.tick(level, eye, outside && here);
		if (!here) {
			return;
		}
		RandomSource random = level.getRandom();
		WinterSky.tick(level, eye, outside);
		WinterStars.tick(level, eye);
		LightPillars.tick(level, eye);
		Frosting.tick(level, eye);
		LensFog.tick(client, level, eye);
		DryStorm.tick(client, level, eye);
		tinkle(level, eye, random);
		whirls(level, eye, random, outside);
		shimmer(level, eye, random, outside);
		leap(level, eye, random);
		steam(level, eye, random);
		chimneys(level, eye, random);
		Hearths.tick(level, eye, random);
		caveDrips(level, eye, random, outside);
	}

	static void render(Minecraft client, ClientLevel level, Vec3 camera, MultiBufferSource buffers, float partialTick) {
		Frosting.render(camera, buffers);
	}

	/** Ice on the twigs rings in the wind like glass. */
	private static void tinkle(ClientLevel level, BlockPos eye, RandomSource random) {
		if (SeasonClock.windStrength() < 0.15F || random.nextInt(6) != 0) {
			return;
		}
		BlockPos pos = eye.offset(random.nextInt(17) - 8, random.nextInt(10) - 2, random.nextInt(17) - 8);
		BlockState state = level.getBlockState(pos);
		boolean icy = level.getBlockState(pos.above()).is(WinterThings.GLAZE) || Glaze.isIcyRain(level, pos) && level.isRaining();
		if (state.is(BlockTags.LEAVES) && icy) {
			level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.25F + random.nextFloat() * 0.2F, 1.3F + random.nextFloat() * 0.6F, false);
		}
	}

	/** In autumn a gust now and then whirls the fallen leaves up into a little turning column that wanders off with the wind. */
	private static void whirls(ClientLevel level, BlockPos eye, RandomSource random, boolean outside) {
		float year = SeasonClock.year();
		float wind = SeasonClock.windStrength();
		if (outside && year > 2.2F && year < 3.05F && wind > 0.25F && !SeasonClock.weather().wet && WHIRLS.size() < 2
				&& random.nextInt(Math.round(900.0F / wind)) == 0) {
			int far = 6 + random.nextInt(12);
			float angle = random.nextFloat() * Mth.TWO_PI;
			int x = eye.getX() + Math.round(Mth.cos(angle) * far);
			int z = eye.getZ() + Math.round(Mth.sin(angle) * far);
			Whirl whirl = new Whirl();
			whirl.x = x + 0.5;
			whirl.z = z + 0.5;
			whirl.y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			whirl.left = 50 + random.nextInt(60);
			WHIRLS.add(whirl);
			level.playLocalSound(whirl.x, whirl.y, whirl.z, SeasonSounds.LEAVES, SoundSource.AMBIENT, 0.6F, 0.8F, false);
		}
		Direction blowing = SeasonClock.wind();
		for (Iterator<Whirl> i = WHIRLS.iterator(); i.hasNext();) {
			Whirl whirl = i.next();
			if (whirl.left-- <= 0) {
				i.remove();
				continue;
			}
			whirl.x += blowing.getStepX() * (0.02 + wind * 0.08);
			whirl.z += blowing.getStepZ() * (0.02 + wind * 0.08);
			int leaves = Math.round(2.0F * ParticleBudget.share());
			for (int n = 0; n < leaves; n++) {
				float around = random.nextFloat() * Mth.TWO_PI;
				float radius = 0.3F + random.nextFloat() * 0.6F;
				level.addParticle(MoreParticles.WHIRL_LEAF, whirl.x + Mth.cos(around) * radius, whirl.y + 0.1, whirl.z + Mth.sin(around) * radius,
						whirl.x, 0.08 + random.nextDouble() * 0.06, whirl.z);
			}
			if (whirl.left % 25 == 0) {
				level.playLocalSound(whirl.x, whirl.y, whirl.z, SeasonSounds.LEAVES, SoundSource.AMBIENT, 0.35F, 1.0F + random.nextFloat() * 0.3F, false);
			}
		}
	}

	/** Over sun-baked sand and stone the air trembles at midday in the summer heat. */
	private static void shimmer(ClientLevel level, BlockPos eye, RandomSource random, boolean outside) {
		long time = level.getDayTime() % 24000L;
		if (!outside || time < 4500L || time > 9500L || SeasonClock.weather().wet || SeasonClock.cloudiness() > 0.5F) {
			return;
		}
		boolean heat = SeasonClock.weather() == Weather.HEATWAVE || SeasonClock.season() == Season.SUMMER && Climate.outdoorTemperature(level, eye) > 27.0F;
		if (!heat) {
			return;
		}
		int tries = Math.round(5.0F * ParticleBudget.share());
		for (int i = 0; i < tries; i++) {
			int x = eye.getX() + random.nextInt(41) - 20;
			int z = eye.getZ() + random.nextInt(41) - 20;
			if (Math.abs(x - eye.getX()) + Math.abs(z - eye.getZ()) < 6) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			BlockState ground = level.getBlockState(new BlockPos(x, y - 1, z));
			boolean baked = ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
					|| ground.is(net.minecraft.world.level.block.Blocks.DIRT_PATH) || ground.is(net.minecraft.world.level.block.Blocks.GRAVEL);
			if (baked || random.nextInt(4) == 0) {
				level.addParticle(MoreParticles.SHIMMER, x + random.nextDouble(), y + 0.15, z + random.nextDouble(), 0.0, 0.0, 0.0);
			}
		}
	}

	/** At dawn and at dusk, when the water lies still, fish leap out of it now and then. */
	private static void leap(ClientLevel level, BlockPos eye, RandomSource random) {
		long time = level.getDayTime() % 24000L;
		boolean dusk = time > 11500L && time < 13600L || time > 22600L || time < 900L;
		if (!dusk || SeasonClock.season() == Season.WINTER || SeasonClock.windStrength() > 0.6F || random.nextInt(25) != 0) {
			return;
		}
		int x = eye.getX() + random.nextInt(41) - 20;
		int z = eye.getZ() + random.nextInt(41) - 20;
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		BlockPos water = new BlockPos(x, y - 1, z);
		if (level.getFluidState(water).is(FluidTags.WATER) && level.getFluidState(water.below()).is(FluidTags.WATER) && level.getBlockState(water.above()).isAir()) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			double speed = 0.06 + random.nextDouble() * 0.05;
			level.addParticle(MoreParticles.LEAPING_FISH, x + 0.5, y - 0.05, z + 0.5, Mth.cos(angle) * speed, 0.28 + random.nextDouble() * 0.12, Mth.sin(angle) * speed);
		}
	}

	/** Hot springs steam, a lot in the frost and a little even in summer. */
	private static void steam(ClientLevel level, BlockPos eye, RandomSource random) {
		if (springCountdown-- <= 0) {
			springCountdown = 60;
			SPRINGS.clear();
			Map<BlockPos, Boolean> before = new HashMap<>(VENTS);
			VENTS.clear();
			for (int x = -SPRING_REACH; x <= SPRING_REACH; x++) {
				for (int z = -SPRING_REACH; z <= SPRING_REACH; z++) {
					int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, eye.getX() + x, eye.getZ() + z) - 1;
					BlockPos top = new BlockPos(eye.getX() + x, y, eye.getZ() + z);
					if (!level.getFluidState(top).is(FluidTags.WATER)) {
						continue;
					}
					for (int down = 1; down <= 3; down++) {
						if (level.getBlockState(top.below(down)).is(WinterThings.HOT_SPRING_STONE)) {
							SPRINGS.add(top);
							if (HotSprings.isVent(level, top)) {
								VENTS.put(top, before.getOrDefault(top, false));
							}
							break;
						}
					}
				}
			}
		}
		if (SPRINGS.isEmpty()) {
			return;
		}
		geysers(level, random);
		float air = Climate.outdoorTemperature(level, eye);
		// Thick in a frost, thin in a mild day, and only a wisp now and then in summer.
		int puffs = air < 0.0F ? 3 : air < 8.0F ? 2 : air < 15.0F ? 1 : random.nextInt(4) == 0 ? 1 : 0;
		for (int i = 0; i < puffs; i++) {
			BlockPos spring = SPRINGS.get(random.nextInt(SPRINGS.size()));
			level.addParticle(MoreParticles.STEAM, spring.getX() + random.nextDouble(), spring.getY() + 0.9, spring.getZ() + random.nextDouble(),
					(random.nextDouble() - 0.5) * 0.01, 0.02 + random.nextDouble() * 0.02, (random.nextDouble() - 0.5) * 0.01);
		}
	}

	/** Every few minutes a geyser throws up a column of water and steam with a roar, which falls back as spray. */
	private static void geysers(ClientLevel level, RandomSource random) {
		for (Map.Entry<BlockPos, Boolean> vent : VENTS.entrySet()) {
			BlockPos at = vent.getKey();
			float burst = HotSprings.eruption(at, level.getDayTime());
			double x = at.getX() + 0.5;
			double y = at.getY() + 0.9;
			double z = at.getZ() + 0.5;
			if (burst <= 0.0F) {
				vent.setValue(false);
				if (random.nextInt(3) == 0) {
					level.addParticle(MoreParticles.STEAM, x, y, z, 0.0, 0.05, 0.0);
				}
				continue;
			}
			if (!vent.getValue()) {
				vent.setValue(true);
				level.playLocalSound(x, y, z, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, SoundSource.BLOCKS, 1.6F, 0.6F, false);
				level.playLocalSound(x, y, z, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.4F, 0.7F, false);
			}
			// The column: fast white water shooting up, spray falling all round, and steam above it all.
			for (int i = 0; i < Math.round(6 * burst); i++) {
				level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, x + (random.nextDouble() - 0.5) * 0.4, y, z + (random.nextDouble() - 0.5) * 0.4,
						(random.nextDouble() - 0.5) * 0.06, (0.55 + random.nextDouble() * 0.5) * burst, (random.nextDouble() - 0.5) * 0.06);
			}
			for (int i = 0; i < Math.round(5 * burst); i++) {
				level.addParticle(ParticleTypes.SPLASH, x + (random.nextDouble() - 0.5) * 3.0, y + 0.2, z + (random.nextDouble() - 0.5) * 3.0, 0.0, 0.2, 0.0);
			}
			for (int i = 0; i < Math.round(3 * burst); i++) {
				level.addAlwaysVisibleParticle(MoreParticles.STEAM, true, x + (random.nextDouble() - 0.5) * 1.2, y + 2.0 + random.nextDouble() * 5.0 * burst,
						z + (random.nextDouble() - 0.5) * 1.2, 0.0, 0.06, 0.0);
			}
		}
	}

	/** In the cold every village house that has a bed in it smokes from its roof: the stove inside is lit. */
	private static void chimneys(ClientLevel level, BlockPos eye, RandomSource random) {
		if (!SeasonConfig.get().villageChores) {
			return;
		}
		if (chimneyCountdown-- <= 0) {
			chimneyCountdown = 100;
			CHIMNEYS.clear();
			for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(eye).inflate(48.0, 20.0, 48.0))) {
				BlockPos home = villager.blockPosition();
				search:
				for (BlockPos pos : BlockPos.betweenClosed(home.offset(-4, -2, -4), home.offset(4, 2, 4))) {
					BlockState state = level.getBlockState(pos);
					if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) {
						BlockPos roof = roofAbove(level, pos.immutable());
						if (roof != null && !CHIMNEYS.contains(roof) && CHIMNEYS.size() < MOST_CHIMNEYS) {
							CHIMNEYS.add(roof);
						}
						break search;
					}
				}
			}
		}
		if (CHIMNEYS.isEmpty() || Climate.outdoorTemperature(level, eye) > 4.0F) {
			return;
		}
		Direction wind = SeasonClock.wind();
		float blow = SeasonClock.windStrength();
		for (BlockPos roof : CHIMNEYS) {
			if (random.nextInt(6) == 0) {
				level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, roof.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.3, roof.getY() + 0.2,
						roof.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.3, wind.getStepX() * 0.02 * blow, 0.05, wind.getStepZ() * 0.02 * blow);
			}
		}
	}

	/** The first open air above the roof over a bed, or null if the bed stands under the open sky. */
	private static BlockPos roofAbove(ClientLevel level, BlockPos bed) {
		boolean roofed = false;
		BlockPos.MutableBlockPos pos = bed.mutable();
		for (int up = 1; up <= 20; up++) {
			pos.move(Direction.UP);
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) {
				roofed = true;
			} else if (roofed && level.canSeeSky(pos)) {
				return pos.immutable();
			}
		}
		return null;
	}

	/** In the thaw, the mouth of a cave drips from its roof. */
	private static void caveDrips(ClientLevel level, BlockPos eye, RandomSource random, boolean outside) {
		if (outside || !SeasonConfig.get().caveIce || !CaveFrost.nearTheMouth(level, eye) || Climate.outdoorTemperature(level, eye) < 1.0F) {
			return;
		}
		Phase phase = SeasonClock.phase();
		boolean wet = phase == Phase.FIRST_THAW || phase == Phase.WINTER_THAW || phase == Phase.SPRING || level.isRaining();
		if (!wet) {
			return;
		}
		for (int i = 0; i < 4; i++) {
			BlockPos pos = eye.offset(random.nextInt(13) - 6, random.nextInt(7) - 1, random.nextInt(13) - 6);
			BlockState roof = level.getBlockState(pos.above());
			if (level.getBlockState(pos).isAir() && roof.is(BlockTags.BASE_STONE_OVERWORLD) && CaveFrost.nearTheMouth(level, pos)) {
				level.addParticle(ParticleTypes.DRIPPING_WATER, pos.getX() + random.nextDouble(), pos.getY() + 0.95, pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
				if (random.nextInt(10) == 0) {
					level.playLocalSound(pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.4F, 0.9F + random.nextFloat() * 0.2F, false);
				}
			}
		}
	}
}
