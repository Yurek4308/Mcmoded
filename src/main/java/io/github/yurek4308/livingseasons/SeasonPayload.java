package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells a client the current position in the year and the weather. */
public record SeasonPayload(float year, int weather, float severity, int wind, float windStrength) implements CustomPacketPayload {
	public static final Type<SeasonPayload> TYPE = new Type<>(LivingSeasons.id("season"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SeasonPayload> CODEC =
			StreamCodec.composite(
					ByteBufCodecs.FLOAT, SeasonPayload::year,
					ByteBufCodecs.VAR_INT, SeasonPayload::weather,
					ByteBufCodecs.FLOAT, SeasonPayload::severity,
					ByteBufCodecs.VAR_INT, SeasonPayload::wind,
					ByteBufCodecs.FLOAT, SeasonPayload::windStrength,
					SeasonPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
