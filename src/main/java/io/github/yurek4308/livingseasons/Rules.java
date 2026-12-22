package io.github.yurek4308.livingseasons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How warm or cold blocks and things are, as the data packs of a mod pack say. Every file in data/(any)/livingseasons/temperature
 * can name blocks and items, or tags of them with a #:
 * <pre>
 * {"blocks": {"somemod:heater": 12, "#somemod:coolers": -10}, "items": {"somemod:hand_warmer": 2, "somemod:ice_pack": -2}}
 * </pre>
 * For a block, a positive number is warmth right next to it: 8 for a torch, 10 for a furnace, 14 for a fire. A negative one is
 * cold: -7 for ice, -13 for packed ice, -17 for blue ice. For something held in the hand, 1 or 2 warms, and -1 to -3 cools.
 * Whatever is named here comes before what the mod would guess; 0 makes something neither warm nor cold.
 */
public final class Rules {
	private static final String FOLDER = "livingseasons/temperature";

	private record Tagged<T>(TagKey<T> tag, float amount) {
	}

	private static final Map<Block, Float> BLOCKS = new HashMap<>();
	private static final List<Tagged<Block>> BLOCK_TAGS = new ArrayList<>();
	private static final Map<Item, Float> ITEMS = new HashMap<>();
	private static final List<Tagged<Item>> ITEM_TAGS = new ArrayList<>();

	private Rules() {
	}

	static void init() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public ResourceLocation getFabricId() {
				return LivingSeasons.id("temperature_rules");
			}

			@Override
			public void onResourceManagerReload(ResourceManager manager) {
				load(manager);
			}
		});
	}

	private static void load(ResourceManager manager) {
		BLOCKS.clear();
		BLOCK_TAGS.clear();
		ITEMS.clear();
		ITEM_TAGS.clear();
		for (Map.Entry<ResourceLocation, Resource> file : manager.listResources(FOLDER, path -> path.getPath().endsWith(".json")).entrySet()) {
			try (Reader reader = file.getValue().openAsReader()) {
				JsonObject rules = JsonParser.parseReader(reader).getAsJsonObject();
				if (rules.has("blocks")) {
					for (Map.Entry<String, JsonElement> rule : rules.getAsJsonObject("blocks").entrySet()) {
						float amount = rule.getValue().getAsFloat();
						if (rule.getKey().startsWith("#")) {
							BLOCK_TAGS.add(new Tagged<>(TagKey.create(Registries.BLOCK, ResourceLocation.parse(rule.getKey().substring(1))), amount));
						} else {
							BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(rule.getKey())).ifPresent(block -> BLOCKS.put(block, amount));
						}
					}
				}
				if (rules.has("items")) {
					for (Map.Entry<String, JsonElement> rule : rules.getAsJsonObject("items").entrySet()) {
						float amount = rule.getValue().getAsFloat();
						if (rule.getKey().startsWith("#")) {
							ITEM_TAGS.add(new Tagged<>(TagKey.create(Registries.ITEM, ResourceLocation.parse(rule.getKey().substring(1))), amount));
						} else {
							BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(rule.getKey())).ifPresent(item -> ITEMS.put(item, amount));
						}
					}
				}
			} catch (Exception e) {
				LivingSeasons.LOGGER.warn("Could not read the temperature rules in {}", file.getKey(), e);
			}
		}
		Climate.forget();
	}

	/** What the rules say of this block: warmth if positive, cold if negative, or null if they say nothing. */
	@Nullable
	public static Float heatOf(BlockState state) {
		if (BLOCKS.isEmpty() && BLOCK_TAGS.isEmpty()) {
			return null;
		}
		Float named = BLOCKS.get(state.getBlock());
		if (named != null) {
			return named;
		}
		for (Tagged<Block> rule : BLOCK_TAGS) {
			if (state.is(rule.tag)) {
				return rule.amount;
			}
		}
		return null;
	}

	/** What the rules say of something held: warmth if positive, cold if negative, or null. */
	@Nullable
	public static Float heatOf(ItemStack stack) {
		if (ITEMS.isEmpty() && ITEM_TAGS.isEmpty() || stack.isEmpty()) {
			return null;
		}
		Float named = ITEMS.get(stack.getItem());
		if (named != null) {
			return named;
		}
		for (Tagged<Item> rule : ITEM_TAGS) {
			if (stack.is(rule.tag)) {
				return rule.amount;
			}
		}
		return null;
	}
}
