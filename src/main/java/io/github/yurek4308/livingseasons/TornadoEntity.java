package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;


/**
 * A tornado wandering with the wind. It drags everything towards itself, lifts it up and throws it away, strips trees
 * and flattens crops. Buildings stay whole unless the settings say otherwise, and a roof is a good shelter.
 */
public class TornadoEntity extends Entity {
	private static final EntityDataAccessor<Float> SEVERITY =
			SynchedEntityData.defineId(TornadoEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> ENDING =
			SynchedEntityData.defineId(TornadoEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> POWER =
			SynchedEntityData.defineId(TornadoEntity.class, EntityDataSerializers.FLOAT);
	private static final int GROWING_TICKS = 100;
	private static final int ENDING_TICKS = 100;
	private static final int FARTHEST = 220;

	private int lifetime = 2400;
	private double heading;
	private double wobble;
	private int ending;
	/** 0 when it has just formed or is almost gone, 1 in full strength. */
	private float power;
	private float previousPower;

	private int lerpSteps;
	private Vec3 lerpTarget = Vec3.ZERO;

	public TornadoEntity(EntityType<? extends TornadoEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		noCulling = true;
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SEVERITY, 0.5F);
		builder.define(ENDING, false);
		builder.define(POWER, 0.0F);
	}

	/** During its weather, one tornado is always somewhere around the players. */
	static void keepOneNear(ServerLevel level, SeasonData data) {
		if (level.getGameTime() % 100L != 0L || level.players().isEmpty() || data.weatherTicks() < 800) {
			return;
		}
		ServerPlayer player = level.players().get(level.getRandom().nextInt(level.players().size()));
		if (level.getEntities(SeasonEntities.TORNADO, tornado -> tornado.distanceToSqr(player) < FARTHEST * FARTHEST).isEmpty()) {
			spawnNear(level, player.blockPosition(), data.severity());
		}
	}

	/** Starts a tornado upwind, on a course that passes by this point. A dreadful one comes closer. */
	public static TornadoEntity spawnNear(ServerLevel level, BlockPos around, float severity) {
		RandomSource random = level.getRandom();
		for (TornadoEntity old : level.getEntities(SeasonEntities.TORNADO, tornado -> true)) {
			old.end();
		}
		Direction wind = SeasonClock.wind();
		double angle = Math.atan2(wind.getStepZ(), wind.getStepX()) + (random.nextDouble() - 0.5) * 0.8;
		int view = level.getServer().getPlayerList().getViewDistance() * 16;
		double distance = Math.min(75.0, view * 0.6);
		double miss = (random.nextBoolean() ? 1 : -1) * (14.0 + random.nextDouble() * 16.0) * (1.3 - severity);
		double x = around.getX() - Math.cos(angle) * distance - Math.sin(angle) * miss;
		double z = around.getZ() - Math.sin(angle) * distance + Math.cos(angle) * miss;
		TornadoEntity tornado = new TornadoEntity(SeasonEntities.TORNADO, level);
		tornado.heading = angle;
		tornado.lifetime = 1800 + random.nextInt(900);
		tornado.entityData.set(SEVERITY, severity);
		int ground = Snow.isLoaded(level, Mth.floor(x), Mth.floor(z))
				? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z)) : around.getY();
		tornado.moveTo(x, ground, z);
		level.addFreshEntity(tornado);
		return tornado;
	}

	public float severity() {
		return entityData.get(SEVERITY);
	}

	public float power(float partialTick) {
		return Mth.lerp(partialTick, previousPower, power);
	}

	/** Half the width of the funnel where it touches the ground. */
	public float footRadius() {
		return 1.4F + 3.2F * severity();
	}

	public float height() {
		return 46.0F + 26.0F * severity();
	}

	/** As far as this, it pulls. */
	public float reach() {
		return 12.0F + 20.0F * severity();
	}

	public void end() {
		entityData.set(ENDING, true);
	}

	@Override
	public void tick() {
		super.tick();
		previousPower = power;
		boolean over = entityData.get(ENDING);
		power = over ? Math.max(0.0F, power - 1.0F / ENDING_TICKS) : Math.min(1.0F, power + 1.0F / GROWING_TICKS);
		if (level() instanceof ServerLevel server) {
			if (tickCount % 10 == 0) {
				entityData.set(POWER, power);
			}
			if (tickCount > lifetime || tickCount > 40 && SeasonClock.weather() != Weather.TORNADO) {
				end();
			}
			if (over && ++ending > ENDING_TICKS) {
				discard();
				return;
			}
			wander(server);
			for (Entity entity : server.getEntities(this, dangerZone(), entity -> !(entity instanceof Player))) {
				pull(entity);
			}
			ravage(server);
		} else {
			if (!over && power < entityData.get(POWER)) {
				// Somebody who meets it on its way sees it in full strength at once.
				power = entityData.get(POWER);
			}
			if (lerpSteps > 0) {
				setPos(position().add(lerpTarget.subtract(position()).scale(1.0 / lerpSteps--)));
			}
			for (Player player : level().players()) {
				if (player.isLocalPlayer()) {
					pull(player);
				}
			}
			whirl();
		}
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		lerpTarget = new Vec3(x, y, z);
		lerpSteps = Math.max(3, steps);
	}

	private AABB dangerZone() {
		return new AABB(getX(), getY(), getZ(), getX(), getY(), getZ()).inflate(reach(), 0.0, reach()).expandTowards(0.0, 34.0, 0.0)
				.expandTowards(0.0, -4.0, 0.0);
	}

	private void wander(ServerLevel level) {
		wobble = Mth.clamp(wobble + (random.nextDouble() - 0.5) * 0.006, -0.02, 0.02);
		heading += wobble;
		double speed = 0.11 + 0.09 * severity();
		double x = getX() + Math.cos(heading) * speed;
		double z = getZ() + Math.sin(heading) * speed;
		if (!Snow.isLoaded(level, Mth.floor(x), Mth.floor(z))) {
			end();
			return;
		}
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		setPos(x, Mth.approach((float) getY(), ground, 0.15F), z);
	}

	/** Drags an entity around the funnel, and upwards close to it. */
	void pull(Entity entity) {
		if (entity.isSpectator() || entity instanceof HangingEntity || entity instanceof TornadoEntity
				|| entity instanceof Player player && player.getAbilities().flying) {
			return;
		}
		double dx = getX() - entity.getX();
		double dz = getZ() - entity.getZ();
		double distance = Math.sqrt(dx * dx + dz * dz);
		double height = entity.getY() - getY();
		if (distance >= reach() || distance < 0.01 || height < -5.0 || height > 34.0) {
			return;
		}
		double force = Math.pow(1.0 - distance / reach(), 1.4) * (0.05 + 0.11 * severity()) * power;
		if (!Climate.isOutside(level(), BlockPos.containing(entity.getEyePosition()))) {
			// Walls and a roof take the worst of it.
			force *= 0.1;
		} else if (entity instanceof LivingEntity living && living.isCrouching()) {
			force *= 0.6;
		}
		dx /= distance;
		dz /= distance;
		double lift = 0.0;
		double ceiling = 7.0 + 17.0 * severity();
		if (distance < footRadius() * 2.2 + height * 0.25 && height < ceiling && force > 0.02) {
			lift = Math.max(0.0, 0.35 + 0.25 * severity() - entity.getDeltaMovement().y) * 0.45 * power;
		} else if (height >= ceiling) {
			// At the top it lets go and flings everything out.
			force = -force * 1.5;
		}
		entity.push(dx * force - dz * force * 1.3, lift, dz * force + dx * force * 1.3);
		if (lift > 0.0 && !level().isClientSide) {
			entity.fallDistance = Math.min(entity.fallDistance, 4.0F);
		}
		entity.hasImpulse = true;
	}

	/** Tears at a few blocks around the foot every tick. */
	private void ravage(ServerLevel level) {
		if (power < 0.5F) {
			return;
		}
		int tries = 10 + Math.round(26.0F * severity());
		for (int i = 0; i < tries; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double distance = random.nextDouble() * (footRadius() * 2.0 + 3.0);
			int x = Mth.floor(getX() + Math.cos(angle) * distance);
			int z = Mth.floor(getZ() + Math.sin(angle) * distance);
			if (Snow.isLoaded(level, x, z)) {
				strip(level, x, z, distance < footRadius());
			}
		}
	}

	private void strip(ServerLevel level, int x, int z, boolean core) {
		int crown = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
		int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = crown; y >= floor && y > crown - 12; y--) {
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof LeavesBlock && !(state.getBlock() instanceof BareBranchesBlock)
					&& !state.getValue(LeavesBlock.PERSISTENT)) {
				Trees.tearOff(level, pos, state, random);
			}
		}
		BlockPos ground = new BlockPos(x, floor, z);
		BlockState plant = level.getBlockState(ground);
		if (plant.getBlock() instanceof CropBlock crop) {
			int age = crop.getAge(plant);
			if (age > 0 && random.nextInt(3) == 0) {
				level.setBlockAndUpdate(ground, crop.getStateForAge(Math.max(0, age - 2)));
			}
		} else if (plant.getBlock() instanceof BushBlock || plant.is(SeasonBlocks.LEAF_PILE) || plant.is(SeasonBlocks.HAILSTONES)
				|| plant.is(SeasonBlocks.MUD_PUDDLE)) {
			if (random.nextInt(3) == 0) {
				level.removeBlock(ground, false);
			}
		} else if (core && plant.isAir() && level.getBlockState(ground.below()).is(Blocks.GRASS_BLOCK) && random.nextInt(16) == 0) {
			// The scar it leaves turns green again by itself.
			level.setBlockAndUpdate(ground.below(), Blocks.DIRT.defaultBlockState());
		}
		if (core && SeasonConfig.get().tornadoBreaksBlocks && severity() >= 0.55F && random.nextInt(3) == 0) {
			tearApart(level, ground.below());
		}
	}

	private void tearApart(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		float hardness = state.getDestroySpeed(level, pos);
		boolean loose = state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.WOOL) || state.is(BlockTags.IMPERMEABLE)
				|| state.is(Blocks.GLASS_PANE) || state.is(Blocks.HAY_BLOCK) || state.is(BlockTags.SAND);
		if (!loose || state.is(BlockTags.LOGS) || state.hasBlockEntity() || hardness < 0.0F || hardness > 0.5F + 2.0F * severity()
				|| !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
			return;
		}
		FallingBlockEntity debris = FallingBlockEntity.fall(level, pos, state);
		debris.setDeltaMovement((random.nextDouble() - 0.5) * 0.8, 0.8 + random.nextDouble() * 0.5, (random.nextDouble() - 0.5) * 0.8);
		debris.dropItem = random.nextInt(3) == 0;
	}

	/** Dust and leaves flying around the foot. Only on the client. */
	private void whirl() {
		int count = Math.round((14.0F + 30.0F * severity()) * power);
		BlockPos foot = blockPosition();
		BlockState dust = level().getBlockState(foot.below());
		if (dust.isAir() || !dust.getFluidState().isEmpty()) {
			dust = Blocks.DIRT.defaultBlockState();
		}
		for (int i = 0; i < count; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double high = random.nextDouble() * random.nextDouble() * 18.0;
			double radius = footRadius() * (1.1 + random.nextDouble() * 1.1) + high * 0.25;
			double x = getX() + Math.cos(angle) * radius;
			double z = getZ() + Math.sin(angle) * radius;
			double speed = 0.35 + 0.35 * severity();
			double vx = -Math.sin(angle) * speed - Math.cos(angle) * 0.1;
			double vz = Math.cos(angle) * speed - Math.sin(angle) * 0.1;
			switch (i % 4) {
				case 0 -> level().addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, x, getY() + high, z, vx, 0.12, vz);
				case 1 -> level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, getY() + high * 0.4, z, vx * 0.5, 0.05, vz * 0.5);
				case 2 -> level().addParticle(SeasonBlocks.LEAF_PARTICLE, true, x, getY() + high + 1.0, z, vx, 0.25, vz);
				default -> level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, dust), true, x, getY() + high * 0.5 + 0.3, z,
						vx * 10.0, 4.0, vz * 10.0);
			}
		}
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 400.0 * 400.0;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}
