package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.Nullable;

/**
 * Tells players how warm they are.
 *
 * @param heat 1 for warm, 0 for frozen through
 * @param soaked how wet the clothes are
 * @param felt the temperature as it feels
 * @param comfort the lowest temperature that these clothes are good for
 */
public record BodyPayload(float heat, float soaked, float felt, float comfort) implements CustomPacketPayload {
	public static final Type<BodyPayload> TYPE = new Type<>(LivingSeasons.id("body"));
	public static final BodyPayload FINE = new BodyPayload(1.0F, 0.0F, 15.0F, -7.0F);
	public static final StreamCodec<RegistryFriendlyByteBuf, BodyPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeFloat(payload.heat);
		buffer.writeFloat(payload.soaked);
		buffer.writeFloat(payload.felt);
		buffer.writeFloat(payload.comfort);
	}, buffer -> new BodyPayload(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));

	boolean isWorthTelling(@Nullable BodyPayload before) {
		return before == null || Math.abs(before.heat - heat) > 0.02F || Math.abs(before.soaked - soaked) > 0.04F
				|| Math.abs(before.felt - felt) > 1.0F || Math.abs(before.comfort - comfort) > 0.5F;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
