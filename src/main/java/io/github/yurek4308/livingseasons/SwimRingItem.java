package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Puts a swim ring on the water, or on the ground. */
public final class SwimRingItem extends Item {
	private final RingDesign design;

	public SwimRingItem(RingDesign design, Properties properties) {
		super(properties);
		this.design = design;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
		if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, hit.getBlockPos())) {
			return InteractionResultHolder.pass(held);
		}
		Vec3 place = hit.getLocation();
		SwimRingEntity ring = new SwimRingEntity(Leisure.SWIM_RING, level);
		ring.setDesign(design);
		ring.setPos(place.x, place.y + 0.01, place.z);
		ring.setYRot(player.getYRot());
		ring.yRotO = ring.getYRot();
		if (!level.noCollision(ring, ring.getBoundingBox())) {
			return InteractionResultHolder.fail(held);
		}
		if (!level.isClientSide) {
			level.addFreshEntity(ring);
			level.gameEvent(player, GameEvent.ENTITY_PLACE, place);
			level.playSound(null, place.x, place.y, place.z, LeisureSounds.RING_SQUEAK, SoundSource.NEUTRAL, 0.5F, 0.9F);
			held.consume(1, player);
		}
		return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("livingseasons.swim_ring.about").withStyle(ChatFormatting.GRAY));
	}
}
