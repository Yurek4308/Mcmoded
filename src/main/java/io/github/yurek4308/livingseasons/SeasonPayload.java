package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells a client the current position in the year. */
public record SeasonPayload(float year) implements CustomPacketPayload {
	public static final Type<SeasonPayload> TYPE = new Type<>(LivingSeasons.id("season"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SeasonPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.FLOAT, SeasonPayload::year, SeasonPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
