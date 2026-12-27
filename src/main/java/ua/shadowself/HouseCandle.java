package ua.shadowself;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.List;
import java.util.UUID;

/**
 * Господарська свічка: поки горить, зграя її власника вночі порається довкола - жне, копає й розкладає по скринях.
 * Дотик рукою вибирає роботу, і від неї міняється барва полум'я.
 */
public class HouseCandle extends BlockWithEntity {
    private static final MapCodec<HouseCandle> CODEC = createCodec(HouseCandle::new);
    /** 0 - усе, 1 - лише поле, 2 - лише руда, 3 - погашена. */
    public static final IntProperty JOB = IntProperty.of("job", 0, 3);
    private static final VoxelShape SHAPE = createCuboidShape(4, 0, 4, 12, 10, 12);

    public static final Block BLOCK = Registry.register(Registries.BLOCK, ShadowSelf.id("house_candle"), new HouseCandle(AbstractBlock.Settings.create()
            .mapColor(MapColor.BLACK).strength(0.4f).sounds(BlockSoundGroup.CANDLE).luminance(s -> s.get(JOB) == 3 ? 0 : 9).nonOpaque()));
    public static final Item ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("house_candle"), new BlockItem(BLOCK, new Item.Settings().rarity(Rarity.UNCOMMON)) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "house_candle");
        }
    });
    public static final BlockEntityType<Entity> ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, ShadowSelf.id("house_candle"), BlockEntityType.Builder.create(Entity::new, BLOCK).build(null));

    public HouseCandle(Settings s) {
        super(s);
        setDefaultState(getStateManager().getDefaultState().with(JOB, 0));
    }

    static void init() {
    }

    public static class Entity extends BlockEntity {
        UUID owner;
        /** Скільки руди вже винесено цієї ночі й котра це ніч. */
        int dug;
        long night = -1;
        final Chores.Shift shift = new Chores.Shift();

        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }

        @Override
        protected void readNbt(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            super.readNbt(n, r);
            owner = n.containsUuid("owner") ? n.getUuid("owner") : null;
            dug = n.getInt("dug");
            night = n.getLong("night");
        }

        @Override
        protected void writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup r) {
            super.writeNbt(n, r);
            if (owner != null) n.putUuid("owner", owner);
            n.putInt("dug", dug);
            n.putLong("night", night);
        }

        @Override
        public void markRemoved() {
            super.markRemoved();
            shift.dismiss();
        }
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
        b.add(JOB);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : validateTicker(type, ENTITY, (w, pos, s, be) -> Chores.tick((ServerWorld) w, pos, s, be));
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.onPlaced(world, pos, state, placer, stack);
        if (!(placer instanceof ServerPlayerEntity p) || !(world.getBlockEntity(pos) instanceof Entity e)) return;
        e.owner = p.getUuid();
        e.markDirty();
        int level = ShadowData.get(p).level;
        if (level < ShadowData.LV_GUARD) ShadowLogic.say(p, "locked", ShadowData.LV_GUARD);
        else {
            if (Chores.elsewhere((ServerWorld) world, pos, p.getUuid())) ShadowLogic.say(p, "candle_one");
            else ShadowLogic.say(p, Chores.chests((ServerWorld) world, pos).isEmpty() ? "candle_chests" : "candle_job.0");
            Lore.say(p, Lore.Line.CANDLE);
        }
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (world.getBlockEntity(pos) instanceof Entity e) {
            if (e.owner == null) e.owner = p.getUuid();
            if (!e.owner.equals(p.getUuid())) {
                ShadowLogic.say(p, "candle_alien");
                return ActionResult.CONSUME;
            }
            e.shift.dismiss();
            e.markDirty();
        }
        int job = (state.get(JOB) + 1) % 4;
        world.setBlockState(pos, state.with(JOB, job), Block.NOTIFY_ALL);
        ShadowLogic.say(p, "candle_job." + job);
        world.playSound(null, pos, job == 3 ? net.minecraft.sound.SoundEvents.BLOCK_CANDLE_EXTINGUISH : net.minecraft.sound.SoundEvents.ITEM_FLINTANDSTEEL_USE, net.minecraft.sound.SoundCategory.BLOCKS, 0.7f, 1.2f);
        return ActionResult.CONSUME;
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (state.get(JOB) < 3 && random.nextInt(2) == 0) world.addParticle(ModParticles.RISE, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.3, pos.getY() + 0.72, pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.3, 0, 0.012, 0);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return Block.sideCoversSmallSquare(world, pos.down(), net.minecraft.util.math.Direction.UP);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, net.minecraft.util.math.Direction dir, BlockState near, net.minecraft.world.WorldAccess world, BlockPos pos, BlockPos from) {
        return dir == net.minecraft.util.math.Direction.DOWN && !state.canPlaceAt(world, pos) ? Blocks.AIR.getDefaultState() : super.getStateForNeighborUpdate(state, dir, near, world, pos, from);
    }
}
