package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A glimmer that drifts on the air. The frost spirit comes on blizzard nights and creeps to every fire it finds, which goes
 * out; it shrinks from a torch held up to it. The will-o'-the-wisp floats over marshes on autumn nights and keeps ahead of
 * whoever follows it, until it stops over a hidden chest, or over deep water, and is gone.
 */
public class SpiritEntity extends Mob {
	public static final int FROST = 0;
	public static final int WISP = 1;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SpiritEntity.class, EntityDataSerializers.INT);
	/** How far a wisp leads before it stops, and how close it lets anyone come. */
	public static final double LEADS = 48.0;
	public static final double KEEPS_AWAY = 8.0;
	private static final int LIVES = 3600;
	@Nullable
	private Vec3 home;
	@Nullable
	private Vec3 heading;
	@Nullable
	private BlockPos fire;

	public SpiritEntity(EntityType<? extends Mob> type, Level level) {
		super(type, level);
		setNoGravity(true);
		noPhysics = true;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 4.0).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, FROST);
	}

	public int kind() {
		return entityData.get(KIND);
	}

	public void setKind(int kind) {
		entityData.set(KIND, kind);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("Kind", kind());
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setKind(tag.getInt("Kind"));
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(net.minecraft.world.entity.Entity entity) {
	}

	@Override
	public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
		return false;
	}

	/** A wisp cannot be caught. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (kind() == WISP) {
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			if (random.nextInt(3) == 0) {
				level().addParticle(kind() == FROST ? ParticleTypes.SNOWFLAKE : ParticleTypes.GLOW, getX() + (random.nextDouble() - 0.5) * 0.4,
						getY() + 0.3 + random.nextDouble() * 0.3, getZ() + (random.nextDouble() - 0.5) * 0.4, 0.0, kind() == FROST ? -0.02 : 0.01, 0.0);
			}
			return;
		}
		if (home == null) {
			home = position();
		}
		if (tickCount > LIVES || kind() == FROST && !isFrostNight(level()) || kind() == WISP && !isWispNight(level())) {
			discard();
			return;
		}
		if (kind() == FROST) {
			haunt((ServerLevel) level());
		} else {
			lead((ServerLevel) level());
		}
	}

	private void glide(Vec3 to, double speed) {
		Vec3 way = to.subtract(position());
		double length = way.length();
		Vec3 step = length < 0.05 ? Vec3.ZERO : way.scale(Math.min(speed, length) / length);
		// The game moves it by this much in the tick.
		setDeltaMovement(step);
		if (length > 0.1) {
			setYRot((float) (Math.atan2(-way.x, way.z) * 180.0 / Math.PI));
		}
	}

	/** On a blizzard night, the dark of a winter storm. */
	public static boolean isFrostNight(Level level) {
		long time = level.getDayTime() % 24000L;
		return SeasonClock.isRunning() && SeasonClock.weather() == Weather.BLIZZARD && time > 12500L && time < 23500L;
	}

	/** An autumn night. */
	public static boolean isWispNight(Level level) {
		long time = level.getDayTime() % 24000L;
		float year = SeasonClock.year();
		return SeasonClock.isRunning() && year >= 2.0F && year < 2.95F && time > 13000L && time < 23000L && !SeasonClock.weather().wet;
	}

	/** Whether a fire burns here that the frost spirit can put out. */
	public static boolean isFire(BlockState state) {
		return state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)
				|| state.getBlock() instanceof FireplaceBlock && state.getValue(FireplaceBlock.LIT);
	}

	/** Creeps to the nearest fire and puts it out; shrinks back from a player holding up a torch. */
	private void haunt(ServerLevel level) {
		Player near = level.getNearestPlayer(this, 5.0);
		if (near != null && (near.getMainHandItem().is(Items.TORCH) || near.getOffhandItem().is(Items.TORCH) || near.getMainHandItem().is(Items.LANTERN))) {
			glide(position().add(position().subtract(near.position()).normalize().scale(2.0)), 0.35);
			return;
		}
		if (tickCount % 20 == 0 && (fire == null || !isFire(level.getBlockState(fire)))) {
			fire = null;
			BlockPos at = blockPosition();
			double best = Double.MAX_VALUE;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-16, -6, -16), at.offset(16, 6, 16))) {
				if (isFire(level.getBlockState(pos)) && pos.distSqr(at) < best) {
					best = pos.distSqr(at);
					fire = pos.immutable();
				}
			}
		}
		if (fire == null) {
			Player watcher = level.getNearestPlayer(this, 32.0);
			if (watcher != null && distanceTo(watcher) > 7.0) {
				glide(watcher.position().add(0.0, 1.5, 0.0), 0.08);
			}
			return;
		}
		Vec3 over = Vec3.atCenterOf(fire).add(0.0, 0.6, 0.0);
		glide(over, 0.12);
		if (position().distanceTo(over) < 1.2) {
			douse(level, fire);
			fire = null;
		}
	}

	/** Puts out a fire. */
	public static void douse(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof CampfireBlock) {
			level.setBlockAndUpdate(pos, state.setValue(CampfireBlock.LIT, false));
		} else if (state.getBlock() instanceof FireplaceBlock) {
			level.setBlockAndUpdate(pos, state.setValue(FireplaceBlock.LIT, false));
		} else {
			return;
		}
		level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.6F);
		level.sendParticles(ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 24, 0.4, 0.3, 0.4, 0.02);
	}

	/** Keeps ahead of whoever comes near, on and on one way, till it has led far enough. */
	private void lead(ServerLevel level) {
		if (heading == null) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			heading = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
		}
		Player near = level.getNearestPlayer(this, KEEPS_AWAY);
		double bob = Math.sin(tickCount * 0.08) * 0.02;
		if (near != null) {
			Vec3 ahead = position().add(heading.scale(1.0));
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(ahead.x), (int) Math.floor(ahead.z));
			glide(new Vec3(ahead.x, ground + 1.3 + bob * 10.0, ahead.z), 0.15);
		} else {
			setDeltaMovement(0.0, bob, 0.0);
		}
		if (home != null && position().distanceTo(home) >= LEADS) {
			reveal(level);
		}
	}

	/** At the end of the way: a chest hidden under the moss, or only deep water. */
	private void reveal(ServerLevel level) {
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockPosition());
		if (level.getFluidState(ground.below()).isEmpty() && level.getBlockState(ground).isAir() && random.nextInt(5) < 3) {
			level.setBlockAndUpdate(ground, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
			if (level.getBlockEntity(ground) instanceof ChestBlockEntity chest) {
				chest.setLootTable(Adventures.WISP_LOOT, random.nextLong());
			}
			level.playSound(null, ground, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1.0F, 0.6F);
		}
		level.sendParticles(ParticleTypes.GLOW, getX(), getY(), getZ(), 30, 0.5, 0.5, 0.5, 0.05);
		discard();
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return true;
	}
}
