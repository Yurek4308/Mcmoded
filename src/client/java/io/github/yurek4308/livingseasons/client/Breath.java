package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.WinterThings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** In the cold one can see warm air: breath from mouths, steam above fires, and smoke from the chimneys of stoves. */
final class Breath {
	private static final float COLD = 3.0F;
	private static final double REACH = 24.0;
	private static final int SEARCH = 22;
	private static final int SEARCH_UP = 12;
	private static final int SEARCH_TICKS = 40;
	private static final int TALLEST_CHIMNEY = 24;

	/** Where the smoke of a fire comes out. */
	private record Fire(BlockPos source, Vec3 vent, boolean chimney, long seen) {
	}

	private static final Map<Integer, Float> AIR = new HashMap<>();
	private static final Map<BlockPos, Fire> FIRES = new HashMap<>();
	private static int slice;

	private Breath() {
	}

	static void reset() {
		AIR.clear();
		FIRES.clear();
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye) {
		if (!SeasonConfig.get().breath || level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof LivingEntity living && breathes(living) && entity.distanceToSqr(camera) < REACH * REACH) {
				breathe(client, level, living, random);
			}
		}
		if (level.getGameTime() % 200L == 0L) {
			AIR.keySet().removeIf(id -> level.getEntity(id) == null);
		}
		search(level, eye);
		smoke(level, eye, random);
	}

	private static boolean breathes(LivingEntity entity) {
		return entity.isAlive() && !entity.isSpectator() && !entity.isInvisible() && !entity.isUnderWater() && !entity.getType().is(EntityTypeTags.UNDEAD)
				&& !(entity instanceof ArmorStand) && !(entity instanceof AbstractGolem) && !(entity instanceof Slime) && !(entity instanceof WaterAnimal)
				&& !(entity instanceof Spider);
	}

	private static void breathe(Minecraft client, ClientLevel level, LivingEntity entity, RandomSource random) {
		long time = level.getGameTime() + entity.getId() * 37L;
		if (time % 30L == 0L || !AIR.containsKey(entity.getId())) {
			AIR.put(entity.getId(), Climate.temperature(level, BlockPos.containing(entity.getEyePosition())));
		}
		float air = AIR.get(entity.getId());
		if (air > COLD) {
			return;
		}
		// The colder, the thicker the cloud.
		float cold = Mth.clamp((COLD - air) / 18.0F, 0.15F, 1.0F);
		// Faster after running, and not all at the same beat. One breath is a few puffs in a row.
		int rhythm = (entity.isSprinting() ? 22 : 54) + (entity.getId() & 7);
		long phase = time % rhythm;
		if (phase > 8L || phase % 2L != 0L) {
			return;
		}
		// Out of the mouth, the way the head is turned, not the body.
		Vec3 look = Vec3.directionFromRotation(entity.getXRot(), entity.getYHeadRot());
		boolean own = entity == client.player && client.options.getCameraType().isFirstPerson();
		float size = entity.getBbWidth();
		Vec3 mouth = own ? entity.getEyePosition().add(look.scale(0.55)).add(0.0, -0.26, 0.0)
				: entity.getEyePosition().add(look.scale(0.2 + size * 0.5)).add(0.0, -0.1 - 0.08 * size, 0.0);
		// Big animals breathe out more, and the last puffs of a breath are weaker.
		int puffs = Math.max(1, Math.round(cold * (1.0F + size) * (phase < 6L ? 1.0F : 0.5F)));
		Vec3 moving = entity.getDeltaMovement();
		for (int i = 0; i < puffs; i++) {
			double speed = 0.04 + 0.025 * random.nextDouble();
			level.addParticle(SeasonBlocks.BREATH_PARTICLE, mouth.x + (random.nextDouble() - 0.5) * 0.05 * size, mouth.y + (random.nextDouble() - 0.5) * 0.03,
					mouth.z + (random.nextDouble() - 0.5) * 0.05 * size, look.x * speed + random.nextGaussian() * 0.006 + moving.x,
					look.y * speed + 0.006 + random.nextGaussian() * 0.004, look.z * speed + random.nextGaussian() * 0.006 + moving.z);
		}
	}

	private static void search(ClientLevel level, BlockPos eye) {
		slice = (slice + 1) % SEARCH_TICKS;
		long now = level.getGameTime();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = slice; dx <= SEARCH * 2; dx += SEARCH_TICKS) {
			for (int dz = -SEARCH; dz <= SEARCH; dz++) {
				for (int dy = -SEARCH_UP; dy <= SEARCH_UP; dy++) {
					BlockState state = level.getBlockState(pos.set(eye.getX() - SEARCH + dx, eye.getY() + dy, eye.getZ() + dz));
					if (!state.isAir() && Climate.heat(state) >= 10.0F && state.getFluidState().isEmpty() && !state.is(WinterThings.HOT_SPRING_STONE)) {
						BlockPos source = pos.immutable();
						boolean stove = state.getBlock() instanceof AbstractFurnaceBlock || state.getBlock() instanceof CampfireBlock;
						FIRES.put(source, vent(level, source, stove, now));
					}
				}
			}
		}
		if (slice == 0) {
			for (Iterator<Fire> i = FIRES.values().iterator(); i.hasNext();) {
				if (now - i.next().seen > SEARCH_TICKS * 2L) {
					i.remove();
				}
			}
		}
	}

	/** A shaft from the stove to the sky is a chimney. It may start above the stove or right beside it. */
	private static Fire vent(ClientLevel level, BlockPos source, boolean stove, long now) {
		if (stove) {
			for (int i = 0; i < 5; i++) {
				BlockPos foot = i == 0 ? source.above() : source.above().relative(Direction.from2DDataValue(i - 1));
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, foot.getX(), foot.getZ());
				if (top <= foot.getY() && isWalled(level, foot)) {
					int rim = foot.getY();
					while (rim - foot.getY() < TALLEST_CHIMNEY && isWalled(level, foot.atY(rim + 1))) {
						rim++;
					}
					return new Fire(source, new Vec3(foot.getX() + 0.5, rim + 1.1, foot.getZ() + 0.5), true, now);
				}
			}
		}
		return new Fire(source, Vec3.atCenterOf(source).add(0.0, 0.7, 0.0), false, now);
	}

	private static boolean isWalled(ClientLevel level, BlockPos pos) {
		int walls = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			walls += level.getBlockState(pos.relative(side)).blocksMotion() ? 1 : 0;
		}
		return walls >= 3;
	}

	private static void smoke(ClientLevel level, BlockPos eye, RandomSource random) {
		Direction wind = SeasonClock.wind();
		double blow = 0.01 + 0.06 * SeasonClock.windStrength();
		for (Fire fire : FIRES.values()) {
			if (fire.chimney) {
				if (random.nextInt(5) == 0) {
					level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, fire.vent.x + (random.nextDouble() - 0.5) * 0.3, fire.vent.y,
							fire.vent.z + (random.nextDouble() - 0.5) * 0.3, wind.getStepX() * blow, 0.05, wind.getStepZ() * blow);
				}
			} else if (random.nextInt(14) == 0 && Climate.outdoorTemperature(level, fire.source) < COLD && Climate.isOutside(level, fire.source)) {
				level.addParticle(SeasonBlocks.BREATH_PARTICLE, fire.vent.x + (random.nextDouble() - 0.5) * 0.5, fire.vent.y,
						fire.vent.z + (random.nextDouble() - 0.5) * 0.5, wind.getStepX() * blow * 0.5, 0.05, wind.getStepZ() * blow * 0.5);
			}
		}
	}
}
