package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Somebody has caught a firefly in a bottle. Fireflies only exist on the screen, so the server checks the time and place instead. */
public record CatchPayload() implements CustomPacketPayload {
	public static final Type<CatchPayload> TYPE = new Type<>(LivingSeasons.id("catch_firefly"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CatchPayload> CODEC = StreamCodec.unit(new CatchPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
