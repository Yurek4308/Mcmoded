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
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;

import java.util.List;

/** Зірка в банці. Яким світлом світить, залежить від місця, де стоїть: у пустелі бурштинова, на морі синя, у Незері жарина. */
public class StarJar extends BlockWithEntity {
    private static final MapCodec<StarJar> CODEC = createCodec(StarJar::new);
    private static final VoxelShape SHAPE = createCuboidShape(4, 0, 4, 12, 13, 12);

    public static final Block BLOCK = Registry.register(Registries.BLOCK, ShadowSelf.id("star_jar"), new StarJar(AbstractBlock.Settings.create()
            .mapColor(MapColor.PALE_YELLOW).strength(0.3f).sounds(BlockSoundGroup.GLASS).luminance(s -> 15).nonOpaque().noCollision().breakInstantly()));
    public static final Item ITEM = Registry.register(Registries.ITEM, ShadowSelf.id("star_jar"), new BlockItem(BLOCK, new Item.Settings().rarity(Rarity.RARE)) {
        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "star_jar");
        }
    });
    public static BlockEntityType<Entity> ENTITY;

    public StarJar(Settings s) {
        super(s);
    }

    static void init() {
        ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, ShadowSelf.id("star_jar"), BlockEntityType.Builder.create(Entity::new, BLOCK).build(null));
    }

    public static class Entity extends BlockEntity {
        /** Для екрана: колір, яким світить тут; рахується один раз. */
        public int color;

        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }
    }

    /** Колір зірки в цьому місці. */
    public static int color(World w, BlockPos p) {
        if (w.getRegistryKey() == World.NETHER) return 0xFF6430;
        if (w.getRegistryKey() == World.END) return 0xD79CFF;
        if (w.getRegistryKey() == Abyss.WORLD) return 0x64F0DA;
        RegistryEntry<Biome> b = w.getBiome(p);
        if (b.matchesKey(BiomeKeys.DEEP_DARK)) return 0x35D8EA;
        if (b.matchesKey(BiomeKeys.CHERRY_GROVE)) return 0xFF92C6;
        if (b.matchesKey(BiomeKeys.MUSHROOM_FIELDS)) return 0xE765D2;
        if (b.matchesKey(BiomeKeys.LUSH_CAVES)) return 0xA4F462;
        if (b.matchesKey(BiomeKeys.SWAMP) || b.matchesKey(BiomeKeys.MANGROVE_SWAMP)) return 0xA6D24E;
        if (b.isIn(BiomeTags.IS_OCEAN) || b.isIn(BiomeTags.IS_RIVER) || b.isIn(BiomeTags.IS_BEACH)) return 0x58A8FF;
        if (b.isIn(BiomeTags.IS_BADLANDS)) return 0xFF8A48;
        if (b.isIn(BiomeTags.IS_JUNGLE)) return 0x54E478;
        float t = b.value().getTemperature();
        if (t < 0.2f) return 0xBFEEFF;
        if (t > 1.4f) return 0xFFC04E;
        if (b.isIn(BiomeTags.IS_FOREST) || b.isIn(BiomeTags.IS_TAIGA)) return MathHelper.clamp(p.getY(), 0, 200) > 110 ? 0xBFEEFF : 0xC6EC82;
        return 0xFFE7A4;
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
