package io.github.yurek4308.livingseasons;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What a player has seen of the year, sent when they open their naturalist's journal.
 *
 * @param seen which entries of the journal are written in
 * @param records the player's records, each as its name and how it is written
 */
public record JournalPayload(List<String> seen, List<String> records) implements CustomPacketPayload {
	public static final Type<JournalPayload> TYPE = new Type<>(LivingSeasons.id("journal"));
	public static final StreamCodec<RegistryFriendlyByteBuf, JournalPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeVarInt(payload.seen.size());
		payload.seen.forEach(buffer::writeUtf);
		buffer.writeVarInt(payload.records.size());
		payload.records.forEach(buffer::writeUtf);
	}, buffer -> {
		List<String> seen = new ArrayList<>();
		for (int i = buffer.readVarInt(); i > 0; i--) {
			seen.add(buffer.readUtf());
		}
		List<String> records = new ArrayList<>();
		for (int i = buffer.readVarInt(); i > 0; i--) {
			records.add(buffer.readUtf());
		}
		return new JournalPayload(seen, records);
	});

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
