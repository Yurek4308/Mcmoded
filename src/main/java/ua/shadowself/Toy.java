package ua.shadowself;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Іграшка з ярмарку: мʼяка звірина з Безодні. Поставиш - сидить, натиснеш - пискне. Усіх шість. */
public class Toy extends BlockWithEntity {
    public static final String[] NAMES = {"deer", "fox", "crane", "whale", "jelly", "hound"};
    public static final int KINDS = NAMES.length;
    public static final Block[] BLOCKS = new Block[KINDS];
    public static final Item[] ITEMS = new Item[KINDS];
    public static final IntProperty TURN = Properties.ROTATION;
    private static final VoxelShape SHAPE = Block.createCuboidShape(4, 0, 4, 12, 9, 12);
    public static BlockEntityType<Entity> ENTITY;

    static {
        for (int i = 0; i < KINDS; i++) {
            BLOCKS[i] = Registry.register(Registries.BLOCK, ShadowSelf.id("toy_" + NAMES[i]), new Toy(i, AbstractBlock.Settings.create().mapColor(MapColor.PURPLE).strength(0.2f).sounds(BlockSoundGroup.WOOL).nonOpaque()));
            ITEMS[i] = Registry.register(Registries.ITEM, ShadowSelf.id("toy_" + NAMES[i]), new BlockItem(BLOCKS[i], new Item.Settings().maxCount(16).rarity(Rarity.RARE)));
        }
    }

    public final int kind;

    Toy(int kind, Settings settings) {
        super(settings);
        this.kind = kind;
        setDefaultState(getDefaultState().with(TURN, 0));
    }

    static void init() {
        ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, ShadowSelf.id("toy"), BlockEntityType.Builder.create(Entity::new, BLOCKS).build(null));
    }

    /** Нова іграшка в колекції. */
    static void got(ServerPlayerEntity p, Item item) {
        Saga.Data d = Saga.get(p);
        for (int i = 0; i < KINDS; i++) if (item == ITEMS[i]) d.toys |= 1 << i;
        if (d.toys == (1 << KINDS) - 1) Path.done(p, Path.TOYS);
    }

    public static class Entity extends BlockEntity {
        /** Лише на екрані: коли востаннє натиснули. */
        public long squeezed = -100;

        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }

        @Override
        public boolean onSyncedBlockEvent(int type, int data) {
            if (world != null) squeezed = world.getTime();
            return true;
        }
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return MapCodec.unit(this);
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
        b.add(TURN);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(TURN, MathHelper.floor((ctx.getPlayerYaw() + 180) * 16 / 360 + 0.5) & 15);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient) {
            world.addSyncedBlockEvent(pos, this, 1, 0);
            world.playSound(null, pos, ModSounds.TOY, SoundCategory.BLOCKS, 0.8f, 0.75f + 0.12f * kind + 0.1f * world.random.nextFloat());
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }
}
