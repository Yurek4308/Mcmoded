package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.List;

/** Hangs a hammock up. It looks for the second post by itself, and says what is wrong if it cannot. */
public final class HammockItem extends BlockItem {
	/** Posts further apart than this are not even noticed. */
	private static final int SEARCH = 7;

	/** Where a hammock goes, or why it does not. */
	private record Place(BlockPos first, Direction facing, int length, String problem) {
		static Place wrong(String problem) {
			return new Place(BlockPos.ZERO, Direction.NORTH, 0, problem);
		}
	}

	public HammockItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		Place place = find(context);
		if (place.problem == null && !isAllowed(level, player, place, context.getItemInHand())) {
			return InteractionResult.FAIL;
		}
		if (place.problem != null) {
			if (player instanceof ServerPlayer) {
				player.displayClientMessage(Component.translatable("livingseasons.hammock." + place.problem), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level.isClientSide) {
			BlockState state = getBlock().defaultBlockState().setValue(HammockBlock.FACING, place.facing)
					.setValue(HammockBlock.LONGER, place.length == HammockBlock.LONG);
			for (int i = 0; i < place.length; i++) {
				level.setBlock(place.first.relative(place.facing, i), state.setValue(HammockBlock.PART, i), Block.UPDATE_ALL);
			}
			if (level.getBlockEntity(place.first) instanceof HammockBlockEntity hammock) {
				hammock.applyComponentsFromItemStack(context.getItemInHand());
				hammock.setChanged();
				level.sendBlockUpdated(place.first, state, state, Block.UPDATE_ALL);
			}
			level.playSound(null, place.first, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
			level.playSound(null, place.first, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
			level.gameEvent(player, GameEvent.BLOCK_PLACE, place.first);
			context.getItemInHand().consume(1, player);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	/** Everywhere between the posts the player must be allowed to build. */
	private static boolean isAllowed(Level level, Player player, Place place, ItemStack stack) {
		for (int i = 0; i < place.length; i++) {
			BlockPos pos = place.first.relative(place.facing, i);
			if (player != null && (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, stack))) {
				return false;
			}
		}
		return true;
	}

	private static Place find(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Direction.Axis clicked = context.getClickedFace().getAxis();
		if (clicked.isHorizontal()) {
			return between(level, pos, clicked);
		}
		// Somebody who clicks the ground between two posts means them too.
		Direction.Axis ahead = context.getHorizontalDirection().getAxis();
		Place across = between(level, pos, ahead == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
		if (across.problem == null) {
			return across;
		}
		Place along = between(level, pos, ahead);
		return along.problem == null || across.problem.equals("no_post") ? along : across;
	}

	private static Place between(Level level, BlockPos pos, Direction.Axis axis) {
		Direction facing = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
		if (!isFree(level, pos)) {
			return Place.wrong("in_the_way");
		}
		int before = free(level, pos, facing.getOpposite());
		int after = free(level, pos, facing);
		if (!HammockBlock.isPost(level, pos.relative(facing, -before - 1), facing) || !HammockBlock.isPost(level, pos.relative(facing, after + 1), facing.getOpposite())) {
			return Place.wrong("no_post");
		}
		int length = before + 1 + after;
		return length < HammockBlock.SHORT ? Place.wrong("too_near") : length > HammockBlock.LONG ? Place.wrong("too_far")
				: new Place(pos.relative(facing, -before), facing, length, null);
	}

	private static int free(Level level, BlockPos pos, Direction direction) {
		int count = 0;
		while (count < SEARCH && isFree(level, pos.relative(direction, count + 1))) {
			count++;
		}
		return count;
	}

	private static boolean isFree(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return level.isInWorldBounds(pos) && state.canBeReplaced() && state.getFluidState().isEmpty();
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("livingseasons.hammock.about").withStyle(ChatFormatting.GRAY));
	}
}
