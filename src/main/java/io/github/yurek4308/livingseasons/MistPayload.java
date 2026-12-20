package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * How misty it is.
 *
 * @param now how thick the mist is at the moment, 0 to 1
 * @param coming how thick it will be next morning, as far as anybody knows
 */
public record MistPayload(float now, float coming) implements CustomPacketPayload {
	public static final Type<MistPayload> TYPE = new Type<>(LivingSeasons.id("mist"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MistPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, MistPayload::now, ByteBufCodecs.FLOAT, MistPayload::coming, MistPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
