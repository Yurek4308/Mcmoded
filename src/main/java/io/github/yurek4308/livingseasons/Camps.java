package io.github.yurek4308.livingseasons;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The camp of a traveller the winter caught out: a little tent snowed under, a dead campfire, and a chest with what was left, and a
 * note. Now and then one is found in the snowy woods.
 */
public final class Camps {
	private Camps() {
	}

	/** Once in a long while in winter, somewhere in the snowy woods not far from a player, a camp is found. */
	static void tick(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		RandomSource random = level.getRandom();
		if (!SeasonConfig.get().adventures || !SeasonClock.isRunning() || SeasonClock.year() < 3.0F || SeasonClock.year() >= 3.8F || random.nextInt(8) != 0) {
			return;
		}
		AdventureData data = AdventureData.get(level);
		for (int tries = 0; tries < 6; tries++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double away = 40.0 + random.nextDouble() * 24.0;
			BlockPos column = player.blockPosition().offset((int) Math.round(Math.cos(angle) * away), 0, (int) Math.round(Math.sin(angle) * away));
			if (!level.hasChunkAt(column) || data.campNear(column, 400)) {
				continue;
			}
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
			if (!level.getBiome(ground).is(BiomeTags.IS_FOREST) && !level.getBiome(ground).is(BiomeTags.IS_TAIGA)
					|| !SeasonClock.isCold(level.getBiome(ground).value(), ground)) {
				continue;
			}
			if (pitch(level, ground, random)) {
				data.addCamp(ground);
				return;
			}
		}
	}

	/** Whether the ground here is flat enough and free for a tent. */
	static boolean fits(ServerLevel level, BlockPos ground) {
		for (int x = -2; x <= 2; x++) {
			for (int z = -3; z <= 4; z++) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ground.offset(x, 0, z));
				BlockState below = level.getBlockState(top.below());
				if (Math.abs(top.getY() - ground.getY()) > 1 || !below.isFaceSturdy(level, top.below(), Direction.UP) && !Snow.isSnow(below)
						|| below.is(BlockTags.LEAVES) || !level.getFluidState(top.below()).isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	/** Pitches a snowed-under camp here. */
	public static boolean pitch(ServerLevel level, BlockPos ground, RandomSource random) {
		if (!fits(level, ground)) {
			return false;
		}
		BlockState wool = Blocks.WHITE_WOOL.defaultBlockState();
		BlockState post = Blocks.SPRUCE_FENCE.defaultBlockState();
		for (int z = -2; z <= 1; z++) {
			// An A-frame of wool on two posts at each end, the back closed.
			for (int x = -1; x <= 1; x++) {
				for (int y = 0; y <= 2; y++) {
					level.setBlockAndUpdate(ground.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
			level.setBlockAndUpdate(ground.offset(-1, 0, z), wool);
			level.setBlockAndUpdate(ground.offset(1, 0, z), wool);
			level.setBlockAndUpdate(ground.offset(0, 1, z), z == -2 ? wool : Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(ground.offset(-1, 1, z), wool);
			level.setBlockAndUpdate(ground.offset(1, 1, z), wool);
			level.setBlockAndUpdate(ground.offset(0, 2, z), wool);
		}
		level.setBlockAndUpdate(ground.offset(0, 0, -2), wool);
		level.setBlockAndUpdate(ground.offset(-1, 0, 2), post);
		level.setBlockAndUpdate(ground.offset(1, 0, 2), post);
		// Snow over the roof, and the cold campfire in front.
		for (int z = -2; z <= 1; z++) {
			level.setBlockAndUpdate(ground.offset(0, 3, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
		}
		level.setBlockAndUpdate(ground.offset(0, 0, 3), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
		BlockPos chestPos = ground.offset(0, 0, -1);
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(13, note(random));
			chest.setLootTable(Adventures.CAMP_LOOT, random.nextLong());
		}
		return true;
	}

	/** The note the traveller left. */
	public static ItemStack note(RandomSource random) {
		int which = random.nextInt(3);
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("…"), "?", 0,
				List.of(Filterable.passThrough(Component.translatable("livingseasons.camp.note_" + which))), true));
		book.set(DataComponents.CUSTOM_NAME, Component.translatable("livingseasons.camp.note_title"));
		return book;
	}
}
