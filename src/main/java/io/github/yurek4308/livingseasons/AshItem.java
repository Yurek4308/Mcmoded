package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Ash feeds plants, but only about every second handful does something. */
public class AshItem extends BlockItem {
	private static final int GROWTH_EFFECT = 1505;
	private static final int USELESS = 2;

	public AshItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		BlockState state = level.getBlockState(pos);
		// On a meadow or nylium one rather wants to put it down.
		if (!(state.getBlock() instanceof BonemealableBlock plant) || !plant.isValidBonemealTarget(level, pos, state) || state.isCollisionShapeFullBlock(level, pos)) {
			return super.useOn(context);
		}
		if (!level.isClientSide) {
			if (level.getRandom().nextInt(USELESS) == 0) {
				context.getItemInHand().shrink(1);
			} else if (BoneMealItem.growCrop(context.getItemInHand(), level, pos)) {
				level.levelEvent(GROWTH_EFFECT, pos, 15);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("item.livingseasons.ash.about").withStyle(ChatFormatting.GRAY));
	}
}
