package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Something has hit the water here. The size is about 1 for a player who jumps from a high rock. */
public record SplashPayload(double x, double y, double z, float size) implements CustomPacketPayload {
	public static final Type<SplashPayload> TYPE = new Type<>(LivingSeasons.id("splash"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SplashPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, SplashPayload::x, ByteBufCodecs.DOUBLE, SplashPayload::y, ByteBufCodecs.DOUBLE, SplashPayload::z,
			ByteBufCodecs.FLOAT, SplashPayload::size, SplashPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
