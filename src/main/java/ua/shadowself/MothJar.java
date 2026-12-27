package ua.shadowself;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/** Банка з нічницями. Вони там не в полоні: просто люблять тепло. */
public class MothJar extends BlockWithEntity {
    private static final MapCodec<MothJar> CODEC = createCodec(MothJar::new);
    private static final VoxelShape SHAPE = createCuboidShape(4, 0, 4, 12, 13, 12);
    public static BlockEntityType<Entity> ENTITY;

    public MothJar(Settings s) {
        super(s);
    }

    static void init() {
        ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, ShadowSelf.id("moth_jar"), BlockEntityType.Builder.create(Entity::new, Curios.JAR).build(null));
    }

    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }
}
