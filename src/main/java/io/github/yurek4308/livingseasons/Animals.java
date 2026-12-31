package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;

/**
 * Animals through the year. Sheep grow a thick coat for the winter, so they give more wool in autumn and winter. Hens lay much less in the dark
 * months. And on winter nights hungry wolves come down in packs to the edge of the villages, after the sheep and the hens, and go
 * back into the woods at dawn.
 */
public final class Animals {
	public static final String WINTER_WOLF = "livingseasons_winter_wolf";
	private static final int PACK_REACH = 96;
	private static final int VILLAGE_REACH = 64;

	private Animals() {
	}

	/** One or two more fleeces from a sheep in its thick coat, which it grows in autumn and keeps through the winter. */
	public static void sheared(Sheep sheep) {
		if (!SeasonClock.isRunning() || sheep.level().isClientSide) {
			return;
		}
		float year = SeasonClock.year();
		if (year < 2.0F || year > 3.8F || !SeasonClock.hasSeasons(sheep.level().getBiome(sheep.blockPosition()).value())) {
			return;
		}
		ResourceLocation wool = ResourceLocation.withDefaultNamespace(sheep.getColor().getName() + "_wool");
		int more = 1 + sheep.getRandom().nextInt(2);
		for (int i = 0; i < more; i++) {
			sheep.spawnAtLocation(new ItemStack(BuiltInRegistries.ITEM.get(wool)), 1.0F);
		}
	}

	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (now % 100L == 0L) {
			hens(level);
		}
		if (now % 200L == 0L) {
			wolves(level);
		}
	}

	/** In winter a hen lays an egg about every third time she would. */
	private static void hens(ServerLevel level) {
		if (!SeasonClock.isRunning() || SeasonClock.season() != Season.WINTER) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			for (Chicken hen : level.getEntitiesOfClass(Chicken.class, player.getBoundingBox().inflate(64.0))) {
				if (hen.eggTime < 100 && !hen.isBaby() && hen.getRandom().nextInt(3) != 0) {
					hen.eggTime += 6000 + hen.getRandom().nextInt(6000);
				}
			}
		}
	}

	/** A pack comes on some winter nights; at dawn the wild ones go back. */
	private static void wolves(ServerLevel level) {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().winterWolves) {
			return;
		}
		long time = level.getDayTime() % 24000L;
		boolean night = time > 13000L && time < 22500L;
		boolean winter = SeasonClock.season() == Season.WINTER;
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			List<Wolf> pack = level.getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(PACK_REACH), wolf -> wolf.getTags().contains(WINTER_WOLF));
			if (pack.isEmpty() && !(night && winter)) {
				continue;
			}
			Optional<BlockPos> bell = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), player.blockPosition(), VILLAGE_REACH,
					PoiManager.Occupancy.ANY);
			if (night && winter) {
				if (pack.isEmpty() && bell.isPresent() && random.nextInt(8) == 0) {
					come(level, bell.get(), player, random);
				} else if (bell.isPresent()) {
					// Closer and closer to the houses, where the animals sleep.
					for (Wolf wolf : pack) {
						if (!wolf.isTame() && wolf.getTarget() == null && random.nextInt(3) == 0) {
							BlockPos to = bell.get().offset(random.nextInt(25) - 12, 0, random.nextInt(25) - 12);
							wolf.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.0);
						}
					}
				}
			} else {
				for (Wolf wolf : pack) {
					if (!wolf.isTame() && level.getNearestPlayer(wolf, 40.0) == null) {
						wolf.discard();
					}
				}
			}
		}
	}

	private static void come(ServerLevel level, BlockPos bell, ServerPlayer player, RandomSource random) {
		float angle = random.nextFloat() * (float) Math.PI * 2.0F;
		int far = 40 + random.nextInt(16);
		int x = bell.getX() + Math.round((float) Math.cos(angle) * far);
		int z = bell.getZ() + Math.round((float) Math.sin(angle) * far);
		if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
			return;
		}
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		if (!level.getFluidState(ground.below()).isEmpty() || ground.distSqr(player.blockPosition()) < 24 * 24
				|| !level.getEntitiesOfClass(Wolf.class, new AABB(ground).inflate(32.0)).isEmpty()) {
			return;
		}
		int size = 3 + random.nextInt(2);
		for (int i = 0; i < size; i++) {
			Wolf wolf = EntityType.WOLF.create(level);
			if (wolf == null) {
				return;
			}
			wolf.moveTo(ground.getX() + random.nextDouble() * 2.0 - 0.5, ground.getY(), ground.getZ() + random.nextDouble() * 2.0 - 0.5, random.nextFloat() * 360.0F, 0.0F);
			wolf.addTag(WINTER_WOLF);
			level.addFreshEntity(wolf);
		}
		level.playSound(null, ground, SoundEvents.WOLF_HOWL, SoundSource.HOSTILE, 4.0F, 0.85F + random.nextFloat() * 0.2F);
	}
}
