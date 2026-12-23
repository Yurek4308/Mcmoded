package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Skates, worn instead of boots. On ice they glide fast and far, but a sharp turn at full speed can end on the ice. Off the ice
 * one wobbles along slowly on the blades.
 */
public final class Skates {
	private static final ResourceLocation GLIDING = LivingSeasons.id("skates_on_ice");
	private static final ResourceLocation WOBBLING = LivingSeasons.id("skates_off_ice");
	private static final double FASTER = 0.45;
	/** On a smooth rink still faster. */
	private static final double RINK = 0.8;
	private static final double SLOWER = -0.4;
	/** Blocks per tick from which a sharp turn can make one fall. */
	private static final double FAST = 0.22;
	/** Degrees of turn in one tick that are too sharp at that speed. */
	private static final float SHARP = 22.0F;

	private record Motion(Vec3 pos, float yaw) {
	}

	private static final Map<UUID, Motion> LAST = new HashMap<>();

	private Skates() {
	}

	static void forget() {
		LAST.clear();
	}

	public static boolean wears(LivingEntity entity) {
		return Wardrobe.worn(entity, Clothes.BOOTS).is(WinterThings.SKATES);
	}

	/** Whether there is ice right under the blades. */
	public static boolean isOnIce(LivingEntity entity) {
		if (!entity.onGround()) {
			return false;
		}
		BlockState at = entity.level().getBlockState(entity.blockPosition());
		if (at.is(WinterThings.GLAZE)) {
			return true;
		}
		return entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ())).is(BlockTags.ICE);
	}

	/** Whether the ice under the blades is a smooth rink. */
	public static boolean isOnRink(LivingEntity entity) {
		return entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ())).is(ColdThings.RINK_ICE);
	}

	/** On skates the ice is more slippery still: one pushes off and glides. */
	public static float friction(LivingEntity entity, float usual) {
		return usual >= 0.95F && wears(entity) ? Math.max(usual, 0.99F) : usual;
	}

	/** Every tick for every player; public for the tests. */
	public static void tick(ServerPlayer player) {
		boolean skates = wears(player) && !player.isSpectator();
		boolean ice = skates && isOnIce(player);
		speed(player, GLIDING, ice ? isOnRink(player) ? RINK : FASTER : 0.0);
		speed(player, WOBBLING, skates && !ice && player.onGround() && !player.isInWater() ? SLOWER : 0.0);
		Motion now = new Motion(player.position(), player.getYRot());
		Motion before = LAST.put(player.getUUID(), now);
		if (!ice || before == null || player.isCreative() || player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
			return;
		}
		double moved = now.pos.subtract(before.pos).horizontalDistance();
		if (moved > FAST && isOnRink(player) && player.tickCount % 20 == 0) {
			SeasonTriggers.happened(player, "rink");
		}
		float turned = Math.abs(Mth.wrapDegrees(now.yaw - before.yaw));
		if (moved > FAST && turned > SHARP && player.getRandom().nextInt(3) == 0) {
			fall(player);
		}
	}

	/** Down on the ice: a bump, a moment to get up again. */
	private static void fall(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, false, true));
		player.hurt(player.damageSources().fall(), 1.0F);
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_SMALL_FALL, SoundSource.PLAYERS, 1.0F, 0.9F);
		player.level().playSound(null, player.blockPosition(), SeasonSounds.ICE_CRACK, SoundSource.BLOCKS, 0.6F, 1.3F);
		SeasonTriggers.happened(player, "fall_on_ice");
	}

	private static void speed(ServerPlayer player, ResourceLocation id, double share) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		AttributeModifier now = speed.getModifier(id);
		if (share == 0.0) {
			if (now != null) {
				speed.removeModifier(id);
			}
		} else if (now == null || now.amount() != share) {
			speed.removeModifier(id);
			speed.addTransientModifier(new AttributeModifier(id, share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}
}
