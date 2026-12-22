package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Somebody has knocked snow off, with a brush, with the bare hand, or off themselves. Snow on bodies only exists on the
 * screen, so this goes to the server, which passes it on to the others who can see it as a {@link SnowSeenPayload}.
 *
 * @param entity whose snow it was
 * @param how {@link SnowBrushing#BRUSH}, {@link SnowBrushing#HAND} or {@link SnowBrushing#SELF}
 * @param seed where the bare patches lie, the same for everybody
 */
public record SnowPayload(int entity, byte how, long seed) implements CustomPacketPayload {
	public static final Type<SnowPayload> TYPE = new Type<>(LivingSeasons.id("brushed_snow"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SnowPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeVarInt(payload.entity);
		buffer.writeByte(payload.how);
		buffer.writeLong(payload.seed);
	}, buffer -> new SnowPayload(buffer.readVarInt(), buffer.readByte(), buffer.readLong()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
