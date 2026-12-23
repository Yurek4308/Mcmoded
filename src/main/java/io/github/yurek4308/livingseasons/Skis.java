package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Skis, worn instead of boots. Over snow they run fast, and faster still downhill; they carry one over powder snow without sinking.
 * On bare ground they are clumsy and slow.
 */
public final class Skis {
	private static final ResourceLocation ON_SNOW = LivingSeasons.id("skis_on_snow");
	private static final ResourceLocation OFF_SNOW = LivingSeasons.id("skis_off_snow");
	private static final double FASTER = 0.55;
	/** More when the slope runs downwards. */
	private static final double DOWNHILL = 0.35;
	private static final double SLOWER = -0.5;

	private Skis() {
	}

	public static boolean wears(Entity entity) {
		return entity instanceof LivingEntity living && Wardrobe.worn(living, Clothes.BOOTS).is(ColdThings.SKIS);
	}

	/** Whether there is snow right under the skis. */
	public static boolean isOnSnow(LivingEntity entity) {
		BlockState at = entity.level().getBlockState(entity.blockPosition());
		if (Snow.isSnow(at)) {
			return true;
		}
		BlockState under = entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ()));
		return Snow.isSnow(under) || under.is(Blocks.SNOW_BLOCK) || under.is(Blocks.POWDER_SNOW) || under.is(WinterThings.SNOW_BRICKS);
	}

	/** Every tick for every player; public for the tests. */
	public static void tick(ServerPlayer player) {
		boolean skis = wears(player) && !player.isSpectator() && !player.isPassenger();
		boolean snow = skis && player.onGround() && isOnSnow(player);
		// Downhill is where one actually came lower since the last tick; standing on the ground the game always pulls down a little.
		double downhill = snow && player.getY() < player.yo - 0.03 ? DOWNHILL : 0.0;
		speed(player, ON_SNOW, snow ? FASTER + downhill : 0.0);
		speed(player, OFF_SNOW, skis && !snow && player.onGround() && !player.isInWater() ? SLOWER : 0.0);
		if (snow && player.isSprinting() && player.tickCount % 80 == 0) {
			SeasonTriggers.happened(player, "skiing");
		}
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
