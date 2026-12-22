package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A sleeping bag for nights out: rolled out anywhere, it keeps one warm through the coldest night, and lets the night pass like a bed.
 * It does not move the place where one wakes up after dying; that stays at home.
 */
public class SleepingBagBlock extends BedBlock {
	public static final MapCodec<SleepingBagBlock> CODEC = simpleCodec(SleepingBagBlock::new);
	private static final VoxelShape SHAPE = net.minecraft.world.level.block.Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

	public SleepingBagBlock(Properties properties) {
		super(DyeColor.GREEN, properties);
	}

	@Override
	public MapCodec<BedBlock> codec() {
		return (MapCodec<BedBlock>) (MapCodec<?>) CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** Lies flat on the ground: nothing to bounce on, unlike a bed. */
	@Override
	public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
		entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return null;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide) {
			return InteractionResult.CONSUME;
		}
		if (state.getValue(PART) != BedPart.HEAD) {
			pos = pos.relative(state.getValue(FACING));
			state = level.getBlockState(pos);
			if (!state.is(this)) {
				return InteractionResult.CONSUME;
			}
		}
		if (!canSetSpawn(level)) {
			player.displayClientMessage(Component.translatable("livingseasons.sleeping_bag.not_here"), true);
			return InteractionResult.SUCCESS;
		}
		if (state.getValue(OCCUPIED)) {
			player.displayClientMessage(Component.translatable("block.minecraft.bed.occupied"), true);
			return InteractionResult.SUCCESS;
		}
		if (level.isDay() && !level.isThundering()) {
			player.displayClientMessage(Component.translatable("block.minecraft.bed.no_sleep"), true);
			return InteractionResult.SUCCESS;
		}
		List<Monster> near = level.getEntitiesOfClass(Monster.class, new AABB(pos).inflate(8.0, 5.0, 8.0), monster -> monster.isPreventingPlayerRest(player));
		if (!near.isEmpty()) {
			player.displayClientMessage(Component.translatable("block.minecraft.bed.not_safe"), true);
			return InteractionResult.SUCCESS;
		}
		player.startSleeping(pos);
		player.displayClientMessage(Component.translatable("livingseasons.sleeping_bag.no_spawn"), true);
		if (level instanceof ServerLevel server) {
			server.updateSleepingPlayerList();
		}
		return InteractionResult.SUCCESS;
	}
}
