package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;

/**
 * A player's records of the year: the coldest night lived through, the longest run on skis, the most fish in one day, and the
 * fastest time between two race flags. A new one is told; /season records lists them.
 */
public final class Records {
	public static final String COLDEST = "coldest";
	public static final String SKI_RUN = "ski_run";
	public static final String CATCH = "catch";
	public static final String RACE = "race";
	@SuppressWarnings("deprecation")
	private static final AttachmentType<Map<String, Float>> KEPT = AttachmentRegistry.<Map<String, Float>>builder()
			.persistent(Codec.unboundedMap(Codec.STRING, Codec.FLOAT)).copyOnDeath().buildAndRegister(LivingSeasons.id("records"));
	/** Blocks run on skis so far without stopping, and the fish at the start of the day. */
	private static final Map<UUID, Float> RUN = new HashMap<>();
	private static final Map<UUID, long[]> DAY_FISH = new HashMap<>();

	private Records() {
	}

	static void init() {
	}

	public static Map<String, Float> of(ServerPlayer player) {
		Map<String, Float> kept = ((AttachmentTarget) player).getAttached(KEPT);
		return kept == null ? Map.of() : kept;
	}

	/** Remembers a value if it beats the record: lower is better for the cold and for race times. @return whether it was a new record */
	public static boolean offer(ServerPlayer player, String record, float value, boolean lowerIsBetter) {
		return offer(player, record, value, lowerIsBetter, true);
	}

	/** @param tell whether to tell the player of a new record */
	public static boolean offer(ServerPlayer player, String record, float value, boolean lowerIsBetter, boolean tell) {
		Map<String, Float> kept = new HashMap<>(of(player));
		Float best = kept.get(record);
		if (best != null && (lowerIsBetter ? value >= best : value <= best)) {
			return false;
		}
		kept.put(record, value);
		((AttachmentTarget) player).setAttached(KEPT, kept);
		if (best != null && tell) {
			player.displayClientMessage(Component.translatable("livingseasons.message.record", Component.translatable("livingseasons.record." + record),
					format(record, value)), true);
		}
		return true;
	}

	public static String format(String record, float value) {
		return switch (record) {
			case COLDEST -> String.format(Locale.ROOT, "%+.0f°C", value);
			case SKI_RUN -> String.format(Locale.ROOT, "%.0f", value);
			case CATCH -> String.format(Locale.ROOT, "%.0f", value);
			default -> String.format(Locale.ROOT, "%.1f", value);
		};
	}

	/** Looked at every second: the cold felt, a run on skis, the fish caught today. */
	static void tick(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		if (player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD && SeasonClock.isRunning() && !player.isSleeping()) {
			offer(player, COLDEST, Math.round(Body.feltBy(player)), true, false);
		}
		UUID id = player.getUUID();
		boolean skiing = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(ColdThings.SKIS) && player.onGround()
				&& Snow.isSnow(player.level().getBlockState(player.blockPosition())) && player.getDeltaMovement().horizontalDistance() > 0.15;
		if (skiing) {
			RUN.merge(id, (float) player.getDeltaMovement().horizontalDistance() * 20.0F, Float::sum);
		} else {
			Float run = RUN.remove(id);
			if (run != null && run >= 20.0F) {
				offer(player, SKI_RUN, Math.round(run), false);
			}
		}
		long day = Math.floorDiv(player.level().getDayTime(), 24000L);
		int fish = player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
		long[] start = DAY_FISH.get(id);
		if (start == null || start[0] != day) {
			DAY_FISH.put(id, new long[] {day, fish});
		} else if (fish - start[1] > 0) {
			offer(player, CATCH, fish - start[1], false);
		}
	}

	static LiteralArgumentBuilder<CommandSourceStack> command() {
		return Commands.literal("records").executes(context -> {
			ServerPlayer player = context.getSource().getPlayerOrException();
			Map<String, Float> kept = of(player);
			if (kept.isEmpty()) {
				context.getSource().sendSuccess(() -> Component.translatable("livingseasons.command.records_none"), false);
				return 0;
			}
			for (String record : new String[] {COLDEST, SKI_RUN, CATCH, RACE}) {
				Float value = kept.get(record);
				if (value != null) {
					context.getSource().sendSuccess(() -> Component.translatable("livingseasons.command.record_line",
							Component.translatable("livingseasons.record." + record), format(record, value)), false);
				}
			}
			return kept.size();
		});
	}
}
