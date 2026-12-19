package io.github.yurek4308.livingseasons;

import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Puts a sled on the ground. */
public class SledItem extends Item {
	public SledItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (context.getClickedFace() == Direction.DOWN) {
			return InteractionResult.FAIL;
		}
		Vec3 place = context.getClickLocation();
		SledEntity sled = new SledEntity(SeasonEntities.SLED, level);
		sled.setPos(place.x, place.y + 0.01, place.z);
		sled.setYRot(context.getRotation());
		sled.yRotO = sled.getYRot();
		if (!level.noCollision(sled, sled.getBoundingBox())) {
			sled.setPos(place.x, place.y + 0.3, place.z);
			if (!level.noCollision(sled, sled.getBoundingBox())) {
				return InteractionResult.FAIL;
			}
		}
		if (!level.isClientSide) {
			level.addFreshEntity(sled);
			level.playSound(null, sled.blockPosition(), SoundEvents.SNOW_PLACE, SoundSource.NEUTRAL, 0.8F, 0.9F);
			context.getItemInHand().consume(1, context.getPlayer());
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
