package ua.shadowself;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

import java.util.List;

/** Лежанка гончої: торкнешся - і вона стерегтиме тут, де б це не було. */
public class HoundBed extends HorizontalFacingBlock {
    private static final MapCodec<HoundBed> CODEC = createCodec(HoundBed::new);
    private static final VoxelShape FLOOR = createCuboidShape(0, 0, 0, 16, 3, 16), SHAPE = VoxelShapes.union(FLOOR, createCuboidShape(0, 3, 0, 16, 6, 3), createCuboidShape(0, 3, 13, 16, 6, 16), createCuboidShape(0, 3, 3, 3, 6, 13), createCuboidShape(13, 3, 3, 16, 6, 13));

    public static final Block BLOCK = Registry.register(Registries.BLOCK, ShadowSelf.id("hound_bed"), new HoundBed(AbstractBlock.Settings.create().mapColor(MapColor.PURPLE).strength(0.8f).sounds(BlockSoundGroup.WOOL).nonOpaque()));
    public static final Item ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("hound_bed"), new BlockItem(BLOCK, new Item.Settings()) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "hound_bed");
        }
    });

    HoundBed(Settings s) {
        super(s);
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
    }

    static void init() {
    }

    @Override
    protected MapCodec<? extends HorizontalFacingBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }

    /** Для лап він пласкицею: бортики не заважають лягти. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return FLOOR;
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return world.getBlockState(pos.down()).isSideSolidFullSquare(world, pos.down(), Direction.UP);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction side, BlockState other, WorldAccess world, BlockPos pos, BlockPos from) {
        return side == Direction.DOWN && !state.canPlaceAt(world, pos) ? Blocks.AIR.getDefaultState() : super.getStateForNeighborUpdate(state, side, other, world, pos, from);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (player instanceof ServerPlayerEntity p) Kennel.bed(p, pos);
        return ActionResult.success(world.isClient);
    }
}
