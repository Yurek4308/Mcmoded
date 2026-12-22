package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Somebody nearby has knocked snow off, as told in a {@link SnowPayload}: now the others see it too. */
public record SnowSeenPayload(int entity, byte how, long seed) implements CustomPacketPayload {
	public static final Type<SnowSeenPayload> TYPE = new Type<>(LivingSeasons.id("snow_brushed_off"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SnowSeenPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeVarInt(payload.entity);
		buffer.writeByte(payload.how);
		buffer.writeLong(payload.seed);
	}, buffer -> new SnowSeenPayload(buffer.readVarInt(), buffer.readByte(), buffer.readLong()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
