package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A saw for cutting blocks of ice out of a frozen lake or river, whole, to keep in an ice house through the summer. */
public class IceSawItem extends Item {
	public IceSawItem(Properties properties) {
		super(properties);
	}

	public static boolean isIce(BlockState state) {
		return state.is(BlockTags.ICE) || state.is(SeasonBlocks.RIVER_ICE) || state.is(ColdThings.RINK_ICE);
	}

	@Override
	public float getDestroySpeed(ItemStack stack, BlockState state) {
		return isIce(state) ? 12.0F : 1.0F;
	}

	/** Cuts out a whole block of ice: it does not shatter into water. @return whether the saw did it */
	static boolean cut(ServerLevel level, Player player, BlockPos pos, BlockState state) {
		ItemStack saw = player.getMainHandItem();
		if (!saw.is(Homestead.ICE_SAW) || !isIce(state) || player.isCreative()) {
			return false;
		}
		cutOut(level, pos, state);
		saw.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		return true;
	}

	/** The block of ice comes away whole, and no water is left where it was. */
	public static void cutOut(ServerLevel level, BlockPos pos, BlockState state) {
		level.levelEvent(2001, pos, Block.getId(state));
		level.removeBlock(pos, false);
		Block.popResource(level, pos, new ItemStack(state.is(Blocks.PACKED_ICE) ? Items.PACKED_ICE : state.is(Blocks.BLUE_ICE) ? Items.BLUE_ICE : Items.ICE));
	}
}
