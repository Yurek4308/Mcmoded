package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Drinking without a bottle: from a river with the bare hand, or from a cauldron. */
public final class Drinking {
	private static final double REACH = 3.5;
	private static final float SIP = 0.08F;
	private static final float CAULDRON = 0.35F;
	/** Nobody can drink faster than this. */
	private static final int SIP_TICKS = 8;

	private static final Map<UUID, Integer> LAST = new HashMap<>();

	private Drinking() {
	}

	static void clear() {
		LAST.clear();
	}

	/** Water that somebody looks at from close by, or null. */
	@Nullable
	public static BlockPos waterBefore(Player player) {
		if (!player.getMainHandItem().isEmpty() || player.isSpectator() || player.isUnderWater()) {
			return null;
		}
		Vec3 eye = player.getEyePosition();
		BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(1.0F).scale(REACH)), ClipContext.Block.OUTLINE,
				ClipContext.Fluid.ANY, player));
		return hit.getType() == HitResult.Type.BLOCK && player.level().getFluidState(hit.getBlockPos()).is(FluidTags.WATER) ? hit.getBlockPos() : null;
	}

	static void sip(ServerPlayer player) {
		int now = player.server.getTickCount();
		Integer last = LAST.get(player.getUUID());
		BlockPos water = waterBefore(player);
		if (water == null || !Body.isThirsty(player) || last != null && Math.abs(now - last) < SIP_TICKS) {
			return;
		}
		LAST.put(player.getUUID(), now);
		Body.drink(player, SIP);
		Body.cool(player, 0.03F);
		player.swing(InteractionHand.MAIN_HAND, true);
		splash(player.serverLevel(), player, water);
	}

	/** A bare hand takes one third of the water out of a cauldron. */
	static InteractionResult fromCauldron(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		if (hand != InteractionHand.MAIN_HAND || !state.is(Blocks.WATER_CAULDRON) || !player.getMainHandItem().isEmpty() || player.isSpectator()
				|| SeasonConfig.get().thirst == 0) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer drinker) {
			if (!Body.isThirsty(drinker)) {
				return InteractionResult.PASS;
			}
			LayeredCauldronBlock.lowerFillLevel(state, level, pos);
			Body.drink(drinker, CAULDRON);
			splash(drinker.serverLevel(), drinker, pos.above());
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	private static void splash(ServerLevel level, ServerPlayer player, BlockPos water) {
		level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.6F, 0.9F + level.getRandom().nextFloat() * 0.25F);
		level.sendParticles(ParticleTypes.SPLASH, water.getX() + 0.5, water.getY() + 1.0, water.getZ() + 0.5, 6, 0.2, 0.0, 0.2, 0.0);
	}
}
