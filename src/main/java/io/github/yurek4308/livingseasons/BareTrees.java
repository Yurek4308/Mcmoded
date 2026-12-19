package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.registry.RegistryEntryAddedCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gives every kind of leaves, from the game or from another mod, its own bare branches, and knows
 * which trees shed and which are evergreen.
 */
public final class BareTrees {
	/** Trees that keep their leaves. Used for leaves that no tag mentions. */
	private static final String[] EVERGREEN_NAMES = {
			"spruce", "pine", "fir", "cedar", "juniper", "redwood", "sequoia", "cypress", "hemlock", "yew", "holly",
			"conifer", "evergreen", "needle", "araucaria", "thuja", "palm", "jungle", "mangrove", "azalea", "eucalyptus",
			"bamboo", "olive", "citrus", "lemon", "orange_tree", "rubber", "ebony", "mahogany", "teak", "kapok", "baobab",
			"magic", "umbran", "hellbark", "nether", "ender", "crystal", "mushroom"
	};
	private static final Map<Block, BareBranchesBlock> BARE = new LinkedHashMap<>();
	private static final Map<Block, Boolean> SHEDS = new ConcurrentHashMap<>();

	private BareTrees() {
	}

	static void init() {
		for (Block block : new ArrayList<>(BuiltInRegistries.BLOCK.stream().toList())) {
			consider(BuiltInRegistries.BLOCK.getKey(block), block);
		}
		// Mods that load later add their leaves later.
		RegistryEntryAddedCallback.event(BuiltInRegistries.BLOCK).register((rawId, id, block) -> consider(id, block));
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> SHEDS.clear());
	}

	private static void consider(ResourceLocation id, Block block) {
		if (!(block instanceof LeavesBlock) || block instanceof BareBranchesBlock || BARE.containsKey(block)) {
			return;
		}
		String name = id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)
				? "bare_" + id.getPath().replace("_leaves", "") + "_branches"
				: "bare/" + id.getNamespace() + "/" + id.getPath();
		BareBranchesBlock bare = new BareBranchesBlock(block);
		BARE.put(block, bare);
		Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), bare);
	}

	/** All leaves, each with its bare branches. */
	public static Map<Block, BareBranchesBlock> all() {
		return Collections.unmodifiableMap(BARE);
	}

	/** Whether these leaves fall in autumn. */
	public static boolean sheds(Block leaves) {
		return leaves instanceof LeavesBlock && BARE.containsKey(leaves) && SHEDS.computeIfAbsent(leaves, BareTrees::decide);
	}

	private static boolean decide(Block leaves) {
		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(leaves);
		SeasonConfig config = SeasonConfig.get();
		if (config.evergreenLeaves.contains(id.toString())) {
			return false;
		}
		if (config.deciduousLeaves.contains(id.toString())) {
			return true;
		}
		if (leaves.defaultBlockState().is(SeasonTags.EVERGREEN)) {
			return false;
		}
		return leaves.defaultBlockState().is(SeasonTags.DECIDUOUS) || !hasEvergreenName(id.getPath());
	}

	static boolean hasEvergreenName(String path) {
		List<String> words = List.of(path.split("[_/]"));
		for (String name : EVERGREEN_NAMES) {
			if (name.contains("_") ? path.contains(name) : words.contains(name)) {
				return true;
			}
		}
		return false;
	}

	/** The colour of a tree's bark, taken from its log where there is one. */
	public static int barkColor(Block leaves) {
		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(leaves);
		switch (id.toString()) {
			case "minecraft:oak_leaves":
				return 0x7A6040;
			case "minecraft:dark_oak_leaves":
				return 0x5A4228;
			case "minecraft:birch_leaves":
				return 0xD8D2C4;
			case "minecraft:cherry_leaves":
				return 0x6B434B;
			case "minecraft:acacia_leaves":
				return 0x86807A;
			default:
		}
		ResourceLocation log = id.withPath(path -> path.replace("_leaves", "_log"));
		if (!log.equals(id) && BuiltInRegistries.BLOCK.containsKey(log)) {
			int color = BuiltInRegistries.BLOCK.get(log).defaultMapColor().col;
			if (color != 0) {
				return color;
			}
		}
		return id.getPath().matches(".*(birch|aspen|white|silver|pale).*") ? 0xD8D2C4 : 0x7A6040;
	}
}
