package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A player has brushed snow off somebody with the bare hand, and the hand got cold. */
public record SnowPayload() implements CustomPacketPayload {
	public static final Type<SnowPayload> TYPE = new Type<>(LivingSeasons.id("brushed_snow"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SnowPayload> CODEC = StreamCodec.unit(new SnowPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
