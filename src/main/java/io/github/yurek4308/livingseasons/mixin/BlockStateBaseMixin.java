package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.Fields;
import io.github.yurek4308.livingseasons.SeasonTicker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nothing grows in winter: plants and fields under the open sky skip their growth ticks. Saplings on burnt ground grow fast. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Shadow
	public abstract Block getBlock();

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void livingseasons$stopGrowth(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		Block block = getBlock();
		if ((block instanceof CropBlock || block instanceof SaplingBlock || block instanceof StemBlock
				|| block instanceof SugarCaneBlock || block instanceof SweetBerryBushBlock)
				&& SeasonTicker.stopsGrowth(level, pos)) {
			ci.cancel();
		} else if ((block instanceof CropBlock || block instanceof StemBlock || block instanceof SweetBerryBushBlock)
				&& Fields.skips(level, pos, (BlockState) (Object) this, random)) {
			// Each crop grows in its own season.
			ci.cancel();
		} else if (block instanceof FarmBlock && (level.getBlockState(pos.above()).getBlock() instanceof SnowLayerBlock
				|| SeasonTicker.stopsGrowth(level, pos.above()))) {
			// Frozen ground does not dry out, so fields are still there in spring.
			ci.cancel();
		} else if (block instanceof SaplingBlock sapling
				&& level.getBlockState(pos.below()).is(SeasonBlocks.SCORCHED_EARTH)) {
			// Ash feeds young trees: they skip the usual waiting.
			sapling.advanceTree(level, pos, level.getBlockState(pos), random);
			ci.cancel();
		}
	}
}
