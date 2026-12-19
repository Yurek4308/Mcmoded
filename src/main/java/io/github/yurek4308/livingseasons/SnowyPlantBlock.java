package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.ArrayList;
import java.util.List;

/**
 * Snow with a plant standing in it: grass, a flower, a tall bush or a crop. The plant comes back when the snow melts,
 * and it remembers how far it had grown. With air for a plant, this is plain snow that fits fields and paths,
 * which are a little lower than other ground.
 */
public class SnowyPlantBlock extends SnowLayerBlock {
	/** Handed to the block while it is being made, because the game asks for its properties before the constructor runs. */
	private static final ThreadLocal<IntegerProperty> NEXT_FORM = new ThreadLocal<>();

	private final Block plant;
	/** Everything the plant can look like, such as every age of wheat. */
	private final List<BlockState> forms;
	/** Which of the forms stands in the snow, or null if there is only one. */
	private final IntegerProperty form;

	private SnowyPlantBlock(Block plant, List<BlockState> forms) {
		super(Properties.of().mapColor(MapColor.SNOW).replaceable().forceSolidOff().randomTicks().strength(0.1F)
				.sound(SoundType.SNOW).pushReaction(PushReaction.DESTROY).noLootTable()
				.isViewBlocking((state, level, pos) -> state.getValue(LAYERS) >= 8));
		this.plant = plant;
		this.forms = forms;
		this.form = NEXT_FORM.get();
	}

	static SnowyPlantBlock around(Block plant, List<BlockState> forms) {
		if (forms.size() > 1) {
			NEXT_FORM.set(IntegerProperty.create("form", 0, forms.size() - 1));
		}
		try {
			return new SnowyPlantBlock(plant, List.copyOf(forms));
		} finally {
			NEXT_FORM.remove();
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		if (NEXT_FORM.get() != null) {
			builder.add(NEXT_FORM.get());
		}
	}

	/** The plant inside, as it was before the snow. */
	public BlockState plantIn(BlockState state) {
		return forms.get(form == null ? 0 : state.getValue(form));
	}

	/** One layer of snow around this plant. */
	BlockState cover(BlockState plantState) {
		BlockState lower = plantState.hasProperty(DoublePlantBlock.HALF)
				? plantState.setValue(DoublePlantBlock.HALF, forms.get(0).getValue(DoublePlantBlock.HALF)) : plantState;
		return form == null ? defaultBlockState() : defaultBlockState().setValue(form, Math.max(0, forms.indexOf(lower)));
	}

	/** Fields and paths end one sixteenth below the top of their block, and the snow on them has to reach down there. */
	public boolean isLow() {
		return plant == Blocks.AIR || plant instanceof CropBlock || plant instanceof StemBlock || plant instanceof AttachedStemBlock;
	}

	void uncover(ServerLevel level, BlockPos pos, BlockState state) {
		BlockState inside = plantIn(state);
		if (inside.isAir()) {
			level.removeBlock(pos, false);
		} else if (!(plant instanceof DoublePlantBlock)) {
			level.setBlockAndUpdate(pos, inside);
		} else if (level.getBlockState(pos.above()).isAir()) {
			DoublePlantBlock.placeAt(level, inside, pos, Block.UPDATE_ALL);
		} else if (plant == Blocks.TALL_GRASS || plant == Blocks.LARGE_FERN) {
			level.setBlockAndUpdate(pos, (plant == Blocks.TALL_GRASS ? Blocks.SHORT_GRASS : Blocks.FERN).defaultBlockState());
		} else {
			level.removeBlock(pos, false);
			popResource(level, pos, new ItemStack(plant));
		}
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		return super.canSurvive(state, level, pos) || !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
	}

	@Override
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		// Nobody should lose a field by placing a block on the snow.
		return (plant == Blocks.AIR || !isLow()) && super.canBeReplaced(state, context);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (level.getBrightness(LightLayer.BLOCK, pos) > 11) {
			uncover(level, pos, state);
		}
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		List<ItemStack> drops = new ArrayList<>(plantIn(state).getDrops(params));
		drops.add(new ItemStack(Items.SNOWBALL));
		return drops;
	}

	@Override
	public MutableComponent getName() {
		return plant == Blocks.AIR ? Blocks.SNOW.getName()
				: Component.translatable("block.livingseasons.snowy_plant", plant.getName());
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return plant == Blocks.AIR ? new ItemStack(Blocks.SNOW) : plant.getCloneItemStack(level, pos, plantIn(state));
	}
}
