package ua.shadowself;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Запах речі: за злитком - руда, за скринею - скрині, за ниткою - павуки. Ним користуються і гонча, і тінь у розвідці. */
public final class Scent {
    private static final Map<Item, EntityType<?>> BEASTS = new HashMap<>();
    private static final Map<Item, Set<Block>> ORES = new HashMap<>();

    static {
        BEASTS.put(Items.STRING, EntityType.SPIDER);
        BEASTS.put(Items.GUNPOWDER, EntityType.CREEPER);
        BEASTS.put(Items.ENDER_PEARL, EntityType.ENDERMAN);
        BEASTS.put(Items.SLIME_BALL, EntityType.SLIME);
        BEASTS.put(Items.ARROW, EntityType.SKELETON);
        BEASTS.put(Items.BLAZE_ROD, EntityType.BLAZE);
        BEASTS.put(Items.GHAST_TEAR, EntityType.GHAST);
        BEASTS.put(Items.LEATHER, EntityType.COW);
        BEASTS.put(Items.FEATHER, EntityType.CHICKEN);
        BEASTS.put(Items.RABBIT_FOOT, EntityType.RABBIT);
        BEASTS.put(Items.HONEYCOMB, EntityType.BEE);
        BEASTS.put(Items.WHITE_WOOL, EntityType.SHEEP);
        BEASTS.put(Items.EMERALD_BLOCK, EntityType.VILLAGER);
    }

    /** Що шукати: блоки або когось живого. */
    public final Predicate<BlockState> blocks;
    public final EntityType<?> beast;
    /** Назва того, чим пахне. */
    public final Text name;
    /** Чи варто копати: руда лежить у землі. */
    public final boolean ore;

    private Scent(Predicate<BlockState> blocks, EntityType<?> beast, Text name, boolean ore) {
        this.blocks = blocks;
        this.beast = beast;
        this.name = name;
        this.ore = ore;
    }

    /** null - ця річ нічим не пахне. */
    public static Scent of(ItemStack s) {
        if (s.isEmpty()) return null;
        Item i = s.getItem();
        EntityType<?> beast = BEASTS.get(i);
        if (beast != null) return new Scent(null, beast, beast.getName(), false);
        Set<Block> ores = ORES.computeIfAbsent(i, Scent::ores);
        if (!ores.isEmpty()) return new Scent(b -> ores.contains(b.getBlock()), null, s.getName(), true);
        if (!(i instanceof BlockItem b)) return null;
        Block k = b.getBlock();
        if (k instanceof AbstractChestBlock<?> || k instanceof BarrelBlock || k instanceof ShulkerBoxBlock)
            return new Scent(q -> q.getBlock() instanceof AbstractChestBlock<?> || q.getBlock() instanceof BarrelBlock || q.getBlock() instanceof ShulkerBoxBlock, null, s.getName(), false);
        return new Scent(q -> q.isOf(k), null, s.getName(), false);
    }

    /** Руди, з яких роблять цю річ: за спільним словом у назві, тож і чужі моди теж пахнуть. */
    private static Set<Block> ores(Item i) {
        Set<Block> all = new HashSet<>();
        String n = Registries.ITEM.getId(i).getPath();
        if (n.equals("charcoal")) n = "coal";
        if (n.startsWith("netherite") || n.equals("ancient_debris")) {
            all.add(Blocks.ANCIENT_DEBRIS);
            return all;
        }
        if (n.startsWith("amethyst")) {
            all.addAll(List.of(Blocks.AMETHYST_CLUSTER, Blocks.BUDDING_AMETHYST));
            return all;
        }
        String word = n.replaceAll("^(raw|deepslate|nether)_", "").replaceAll("_(ingot|nugget|block|ore|dust|gem|lazuli|shard|crystal)$", "");
        if (word.equals(n) && !n.matches("coal|redstone|diamond|emerald|quartz")) return all;
        for (RegistryEntry<Block> e : Registries.BLOCK.iterateEntries(ConventionalBlockTags.ORES))
            if (List.of(Registries.BLOCK.getId(e.value()).getPath().split("_")).contains(word)) all.add(e.value());
        return all;
    }

    /** Найближче таке; null - немає. */
    BlockPos find(ServerWorld w, BlockPos from, int wide, int deep) {
        if (blocks == null) return null;
        for (BlockPos p : BlockPos.iterateOutwards(from, wide, deep, wide)) {
            if (p.getSquaredDistance(from) < 6 && !ore || !w.isInBuildLimit(p) || !w.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
            if (blocks.test(w.getBlockState(p))) return p.toImmutable();
        }
        return null;
    }

    Entity find(ServerWorld w, Entity who, double range) {
        Entity best = null;
        if (beast != null) for (Entity e : w.getOtherEntities(who, Box.of(who.getPos(), range * 2, range, range * 2), e -> e.getType() == beast && e.isAlive()))
            if (best == null || e.squaredDistanceTo(who) < best.squaredDistanceTo(who)) best = e;
        return best;
    }

    /** Уся жила довкола знайденого блоку. */
    List<BlockPos> vein(ServerWorld w, BlockPos at) {
        List<BlockPos> all = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(at));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(at));
        while (!next.isEmpty() && all.size() < 24) {
            BlockPos p = next.poll();
            all.add(p);
            for (BlockPos q : BlockPos.iterate(p.add(-1, -1, -1), p.add(1, 1, 1))) if (!seen.contains(q) && blocks.test(w.getBlockState(q))) {
                seen.add(q.toImmutable());
                next.add(q.toImmutable());
            }
        }
        return all;
    }

    /** Барва позначки. */
    int color(BlockState s) {
        return ore ? ShadowEntity.oreColor(s.getBlock()) : 0xFFA726;
    }
}
