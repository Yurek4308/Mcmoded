package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A crackling ball of light with a will of its own. It slips through windows, glides along walls, and is drawn to lightning rods
 * and to metal armour. In the end it fades or bursts with a bang. It breaks nothing and lights no fire.
 */
public class BallLightningEntity extends Entity {
	private static final EntityDataAccessor<Integer> BORN = SynchedEntityData.defineId(BallLightningEntity.class, EntityDataSerializers.INT);
	private static final int SHORTEST = 400;
	private static final int LONGEST = 900;
	private static final int FADING = 30;
	/** How often it flares up and calms down again. */
	private static final float PULSE = Mth.TWO_PI / 46.0F;
	private static final float CALM = 0.1F;
	private static final double SPEED = 0.11;
	private static final double HOVER = 1.5;
	private static final int ROD_REACH = 24;
	private static final double METAL_REACH = 10.0;
	private static final double TOUCH = 0.95;
	private static final double SPARK_REACH = 2.6;
	private static final int THINK_INTERVAL = 10;

	private int lifetime = SHORTEST;
	private Vec3 wish = Vec3.ZERO;
	private boolean inGlass;
	private int lerpSteps;
	private Vec3 lerpTarget = Vec3.ZERO;

	public BallLightningEntity(EntityType<? extends BallLightningEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
		lifetime = SHORTEST + random.nextInt(LONGEST - SHORTEST);
		entityData.set(BORN, (int) (level.getGameTime() & Integer.MAX_VALUE));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(BORN, 0);
	}

	/** From -1, when it is calm, to 1, when it flares up. Everybody sees the same. */
	public float flare(float partialTick) {
		return Mth.sin(((int) (level().getGameTime() & Integer.MAX_VALUE) - entityData.get(BORN) + partialTick) * PULSE);
	}

	/** The moment to hold out a bottle. */
	public boolean isCalm() {
		return flare(0.0F) < CALM;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server)) {
			if (lerpSteps > 0) {
				setPos(position().add(lerpTarget.subtract(position()).scale(1.0 / lerpSteps--)));
			}
			if (random.nextFloat() < 0.35F + 0.3F * flare(0.0F)) {
				level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX() + random.nextGaussian() * 0.25, getY() + 0.35 + random.nextGaussian() * 0.25, getZ() + random.nextGaussian() * 0.25,
						random.nextGaussian() * 0.4, random.nextGaussian() * 0.4, random.nextGaussian() * 0.4);
			}
			return;
		}
		if (tickCount >= lifetime) {
			if (random.nextInt(3) == 0) {
				fade(server);
			} else {
				burst(server);
			}
			return;
		}
		if (tickCount % THINK_INTERVAL == 0) {
			think(server);
		}
		drift();
		touch(server);
	}

	/** Chooses where to go next. */
	private void think(ServerLevel level) {
		Vec3 target = attraction(level);
		Vec3 whim = new Vec3(random.nextGaussian(), 0.0, random.nextGaussian()).scale(0.7);
		Vec3 ahead = target != null ? target.subtract(position()).normalize().scale(1.4) : wish.scale(0.8);
		wish = ahead.add(whim);
		if (wish.lengthSqr() > 1.0) {
			wish = wish.normalize();
		}
		if (target == null) {
			// Not too high and not on the ground.
			BlockPos.MutableBlockPos below = blockPosition().mutable();
			int height = 0;
			while (height < 6 && canPass(level.getBlockState(below.move(Direction.DOWN)), below)) {
				height++;
			}
			wish = new Vec3(wish.x, Mth.clamp((HOVER - height - (getY() - Math.floor(getY()))) * 0.5, -0.6, 0.6), wish.z);
		}
	}

	@Nullable
	private Vec3 attraction(ServerLevel level) {
		BlockPos rod = level.getPoiManager().findClosest(type -> type.is(PoiTypes.LIGHTNING_ROD), blockPosition(), ROD_REACH, PoiManager.Occupancy.ANY).orElse(null);
		if (rod != null) {
			return Vec3.atCenterOf(rod);
		}
		LivingEntity nearest = null;
		for (LivingEntity bearer : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(METAL_REACH), BallLightningEntity::wearsMetal)) {
			if (nearest == null || bearer.distanceToSqr(this) < nearest.distanceToSqr(this)) {
				nearest = bearer;
			}
		}
		return nearest == null ? null : nearest.position().add(0.0, nearest.getBbHeight() * 0.6, 0.0);
	}

	private static boolean wearsMetal(LivingEntity entity) {
		if (entity.isSpectator()) {
			return false;
		}
		for (ItemStack stack : entity.getArmorSlots()) {
			if (stack.getItem() instanceof ArmorItem armor && (armor.getMaterial() == ArmorMaterials.IRON || armor.getMaterial() == ArmorMaterials.GOLD
					|| armor.getMaterial() == ArmorMaterials.CHAIN || armor.getMaterial() == ArmorMaterials.NETHERITE)) {
				return true;
			}
		}
		return false;
	}

	private boolean canPass(BlockState state, BlockPos pos) {
		return state.getCollisionShape(level(), pos).isEmpty() || Windows.isWindow(state);
	}

	private boolean canPass(double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y + 0.35, z);
		return canPass(level().getBlockState(pos), pos);
	}

	/** Moves on, through glass but not through walls, along which it slides. */
	private void drift() {
		Vec3 way = getDeltaMovement().lerp(wish.scale(SPEED), 0.12);
		double x = canPass(getX() + Math.signum(way.x) * 0.45 + way.x, getY(), getZ()) ? way.x : 0.0;
		double y = canPass(getX(), getY() + Math.signum(way.y) * 0.45 + way.y, getZ()) ? way.y : 0.0;
		double z = canPass(getX(), getY(), getZ() + Math.signum(way.z) * 0.45 + way.z) ? way.z : 0.0;
		if (x == 0.0 && Math.abs(wish.x) > 0.3) {
			wish = new Vec3(-wish.x * 0.2, wish.y, wish.z + Math.signum(wish.z) * 0.3);
		}
		if (z == 0.0 && Math.abs(wish.z) > 0.3) {
			wish = new Vec3(wish.x + Math.signum(wish.x) * 0.3, wish.y, -wish.z * 0.2);
		}
		setDeltaMovement(x, y, z);
		setPos(getX() + x, getY() + y, getZ() + z);
		boolean glass = Windows.isWindow(level().getBlockState(BlockPos.containing(getX(), getY() + 0.35, getZ())));
		if (glass && !inGlass) {
			level().playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.WEATHER, 0.8F, 1.7F);
		}
		inGlass = glass;
	}

	private void touch(ServerLevel level) {
		BlockPos here = blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(here.offset(-1, -1, -1), here.offset(1, 1, 1))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.LIGHTNING_ROD)) {
				((LightningRodBlock) state.getBlock()).onLightningStrike(state, level, pos.immutable());
				fade(level);
				return;
			}
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TOUCH))) {
			if (near instanceof Creeper creeper) {
				charge(creeper);
				fade(level);
				return;
			}
			if (!near.isSpectator()) {
				burst(level);
				return;
			}
		}
	}

	/** Charges a creeper as lightning does, but without hurting it. */
	static void charge(Creeper creeper) {
		CompoundTag tag = new CompoundTag();
		creeper.addAdditionalSaveData(tag);
		tag.putBoolean("powered", true);
		creeper.readAdditionalSaveData(tag);
	}

	/** Ends with a bang and a few sparks. */
	public void burst(ServerLevel level) {
		level.sendParticles(ParticleTypes.FLASH, getX(), getY() + 0.35, getZ(), 1, 0.0, 0.0, 0.0, 0.0);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.35, getZ(), 60, 0.3, 0.3, 0.3, 1.0);
		level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.35, getZ(), 12, 0.2, 0.2, 0.2, 0.03);
		level.playSound(null, blockPosition(), SeasonSounds.BALL_LIGHTNING_BURST, SoundSource.WEATHER, 1.6F, 0.95F + random.nextFloat() * 0.15F);
		discard();
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SPARK_REACH))) {
			if (near instanceof Creeper creeper) {
				charge(creeper);
			} else if (near.hurt(level.damageSources().lightningBolt(), wearsMetal(near) ? 4.0F : 2.0F)) {
				Vec3 away = near.position().subtract(position()).multiply(1.0, 0.0, 1.0).normalize();
				near.push(away.x * 0.5, 0.25, away.z * 0.5);
				near.hurtMarked = true;
			}
		}
	}

	private void fade(ServerLevel level) {
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.35, getZ(), 18, 0.2, 0.2, 0.2, 0.3);
		level.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.WEATHER, 0.6F, 1.9F);
		discard();
	}

	/** Smaller and dimmer in its last moments, and while it forms. */
	public float size(float partialTick) {
		return Math.min(1.0F, (tickCount + partialTick) / FADING);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(Items.GLASS_BOTTLE)) {
			return InteractionResult.PASS;
		}
		if (level() instanceof ServerLevel server && isAlive()) {
			if (isCalm()) {
				discard();
				server.playSound(null, blockPosition(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.PLAYERS, 1.0F, 1.2F);
				player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(WonderBlocks.BOTTLED_LIGHTNING)));
			} else {
				player.hurt(server.damageSources().lightningBolt(), 1.0F);
				server.playSound(null, blockPosition(), SeasonSounds.BALL_LIGHTNING_BURST, SoundSource.WEATHER, 0.4F, 1.8F);
				player.displayClientMessage(Component.translatable("livingseasons.message.ball_lightning.wild"), true);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (level() instanceof ServerLevel server && isAlive() && source.getEntity() != null) {
			burst(server);
		}
		return true;
	}

	@Override
	public boolean isPickable() {
		return true;
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		lerpTarget = new Vec3(x, y, z);
		lerpSteps = Math.max(3, steps);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}
