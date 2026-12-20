package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A player wants to open the wardrobe. */
public record WardrobeRequest() implements CustomPacketPayload {
	public static final Type<WardrobeRequest> TYPE = new Type<>(LivingSeasons.id("open_wardrobe"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WardrobeRequest> CODEC = StreamCodec.unit(new WardrobeRequest());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
