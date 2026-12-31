package io.github.yurek4308.livingseasons;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A naturalist's journal. Each thing of the year one has seen is written in it: the first snow and the first snowdrop, a rainbow,
 * the northern lights, a tornado, a bear asleep... and the records one has set. Whoever fills it all in has seen a whole year.
 */
public class JournalItem extends Item {
	/** The entries of the journal, each the name of an advancement of the mod that says it was seen. */
	public static final List<String> ENTRIES = List.of("first_snow", "snowdrop", "birch_sap", "nest_eggs", "rainbow", "firefly", "hail_hit", "tornado",
			"sandstorm", "mushrooms", "apple_picked", "flood", "aurora", "meteorite", "star_shard", "ice_fishing", "net_catch", "rink", "igloo", "hot_spring",
			"woke_bear", "fallen_tree", "deep_winter", "sauna");

	public JournalItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			open(server);
		}
		return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
	}

	/** Which entries this player has written in. */
	public static List<String> seen(ServerPlayer player) {
		List<String> seen = new ArrayList<>();
		for (String entry : ENTRIES) {
			AdvancementHolder advancement = player.server.getAdvancements().get(LivingSeasons.id("seasons/" + entry));
			if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
				seen.add(entry);
			}
		}
		return seen;
	}

	public static void open(ServerPlayer player) {
		List<String> seen = seen(player);
		if (seen.size() == ENTRIES.size()) {
			SeasonTriggers.happened(player, "naturalist");
		}
		List<String> records = new ArrayList<>();
		for (Map.Entry<String, Float> record : Records.of(player).entrySet()) {
			records.add(record.getKey() + "=" + Records.format(record.getKey(), record.getValue()));
		}
		ServerPlayNetworking.send(player, new JournalPayload(seen, records));
	}
}
