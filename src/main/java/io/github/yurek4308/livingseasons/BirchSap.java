package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Birches give sap from the first thaw until the blossom. A tree has only so much of it each spring, however many taps
 * hang on it, and more than two of them hinder each other.
 */
public final class BirchSap {
	/** Levels of a bucket, and so bottles, that one tree gives in a spring. */
	public static final int PER_TREE = 8;
	private static final int TAPS_PER_TREE = 2;
	private static final int MOST_LOGS = 96;
	private static final int REACH = 4;
	private static final int LEAST_LOGS = 3;
	private static final int LEAST_LEAVES = 4;

	public static final Block SAP_TAP = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("sap_tap"),
			new SapTapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.4F).sound(SoundType.WOOD)
					.noOcclusion().forceSolidOff().randomTicks().ignitedByLava().pushReaction(PushReaction.DESTROY)));
	public static final Item SAP_TAP_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("sap_tap"),
			new BlockItem(SAP_TAP, new Item.Properties()));
	public static final Item SAP = SeasonItems.tea("birch_sap", TeaItem.Kind.SAP, 4, 1, 0.2F);
	/** Keeps longer, and helps longer on a hot day. */
	public static final Item KVASS = SeasonItems.tea("birch_kvass", TeaItem.Kind.KVASS, 12, 3, 0.4F);

	/** A drop at the spout. */
	public static final SimpleParticleType DROP = Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id("sap_drop"), FabricParticleTypes.simple());

	/** What a tap does, and what to tell somebody who looks at it. */
	enum Flow {
		RUNS(1.0F, ChatFormatting.GREEN), CROWDED(0.2F, ChatFormatting.YELLOW), FROZEN(0.0F, ChatFormatting.AQUA),
		RESTING(0.0F, ChatFormatting.YELLOW), DRY(0.0F, ChatFormatting.YELLOW), NO_TREE(0.0F, ChatFormatting.YELLOW);

		final float speed;
		private final ChatFormatting color;

		Flow(float speed, ChatFormatting color) {
			this.speed = speed;
			this.color = color;
		}

		Component message() {
			return Component.translatable("livingseasons.sap." + name().toLowerCase(Locale.ROOT)).withStyle(color);
		}
	}

	/**
	 * @param id the column of the trunk, which stays the same when somebody cuts off the bottom of it
	 * @param alive whether it stands on the ground and has a crown of its own
	 */
	private record Tree(long id, int taps, boolean alive) {
	}

	private BirchSap() {
	}

	static boolean isSeason(float year) {
		return year >= Phase.FIRST_THAW.begins() && year < Phase.BLOSSOM.begins();
	}

	static boolean isTappable(BlockState log) {
		return log.is(SeasonTags.SAP_LOGS);
	}

	/** @param log the block that a tap hangs on */
	static Flow flow(ServerLevel level, BlockPos log) {
		Tree tree = find(level, log);
		if (!tree.alive) {
			return Flow.NO_TREE;
		}
		if (!SeasonConfig.get().birchSap || level.dimension() != ServerLevel.OVERWORLD || !isSeason(SeasonClock.year())) {
			return Flow.RESTING;
		}
		if (NatureData.get(level).sapGiven(tree.id) >= PER_TREE) {
			return Flow.DRY;
		}
		if (SeasonClock.isCold(level.getBiome(log).value(), log)) {
			return Flow.FROZEN;
		}
		return tree.taps > TAPS_PER_TREE ? Flow.CROWDED : Flow.RUNS;
	}

	static void give(ServerLevel level, BlockPos log) {
		NatureData.get(level).giveSap(find(level, log).id);
	}

	/** How likely a tap gets another level at a random tick: with one tap, a tree is empty well before the blossom. */
	static float chance(ServerLevel level, Flow flow) {
		float usual = (float) Math.clamp(1.8 / SeasonConfig.get().daysPerSeason, 0.02, 1.0);
		return usual * flow.speed * (level.isDay() ? 1.0F : 0.5F);
	}

	/** Follows the trunk from one of its logs. */
	private static Tree find(BlockGetter level, BlockPos start) {
		Set<BlockPos> logs = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		logs.add(start.immutable());
		open.add(start.immutable());
		BlockPos foot = start;
		int taps = 0;
		int leaves = 0;
		while (!open.isEmpty()) {
			BlockPos log = open.poll();
			if (log.getY() < foot.getY()) {
				foot = log;
			}
			for (Direction side : Direction.values()) {
				BlockState beside = level.getBlockState(log.relative(side));
				if (beside.is(SAP_TAP) && beside.getValue(SapTapBlock.FACING) == side) {
					taps++;
				} else if (log.getY() >= start.getY() && beside.getBlock() instanceof LeavesBlock
						&& (beside.getBlock() instanceof BareBranchesBlock || !beside.hasProperty(LeavesBlock.PERSISTENT) || !beside.getValue(LeavesBlock.PERSISTENT))) {
					leaves++;
				}
			}
			for (BlockPos next : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
				if (logs.size() < MOST_LOGS && Math.abs(next.getX() - start.getX()) <= REACH && Math.abs(next.getZ() - start.getZ()) <= REACH
						&& !logs.contains(next) && isTappable(level.getBlockState(next))) {
					BlockPos found = next.immutable();
					logs.add(found);
					open.add(found);
				}
			}
		}
		boolean alive = logs.size() >= LEAST_LOGS && leaves >= LEAST_LEAVES && level.getBlockState(foot.below()).is(BlockTags.DIRT);
		return new Tree(ChunkPos.asLong(foot.getX(), foot.getZ()), taps, alive);
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.addAfter(Items.BEEHIVE, SAP_TAP_ITEM));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> entries.addAfter(SeasonItems.WARPED_JUICE, SAP, KVASS));
	}
}
