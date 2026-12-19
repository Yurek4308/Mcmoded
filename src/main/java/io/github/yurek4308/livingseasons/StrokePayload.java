package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A player has drawn or wiped a line on one side of a block. Positions are parts of the side, from 0 to 1. */
public record StrokePayload(Canvas.Key key, float u0, float v0, float u1, float v1) implements CustomPacketPayload {
	public static final Type<StrokePayload> TYPE = new Type<>(LivingSeasons.id("stroke"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StrokePayload> CODEC = StreamCodec.of((buffer, payload) -> {
		CanvasPayload.writeKey(buffer, payload.key);
		buffer.writeFloat(payload.u0);
		buffer.writeFloat(payload.v0);
		buffer.writeFloat(payload.u1);
		buffer.writeFloat(payload.v1);
	}, buffer -> new StrokePayload(CanvasPayload.readKey(buffer), part(buffer), part(buffer), part(buffer), part(buffer)));

	private static float part(RegistryFriendlyByteBuf buffer) {
		float value = buffer.readFloat();
		return Float.isFinite(value) ? Math.clamp(value, 0.0F, 1.0F) : 0.0F;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
