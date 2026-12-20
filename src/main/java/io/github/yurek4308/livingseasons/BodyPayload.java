package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.Nullable;

/**
 * Tells players how warm and how thirsty they are.
 *
 * @param heat 1 for warm, 0 for frozen through
 * @param swelter 0 for fine, 1 for a heatstroke
 * @param water 1 for not thirsty, 0 for parched
 * @param soaked how wet the clothes are
 * @param sun how much sun gets through to the skin
 * @param felt the temperature as it feels
 * @param comfort the lowest temperature that these clothes are good for
 * @param hottest the highest one
 * @param hardyCold how used to the frost one is
 * @param hardyHeat and to the heat
 */
public record BodyPayload(float heat, float swelter, float water, float soaked, float sun, float felt, float comfort, float hottest,
		float hardyCold, float hardyHeat)
		implements CustomPacketPayload {
	public static final Type<BodyPayload> TYPE = new Type<>(LivingSeasons.id("body"));
	public static final BodyPayload FINE = new BodyPayload(1.0F, 0.0F, 1.0F, 0.0F, 0.0F, 15.0F, -7.0F, 35.0F, 0.0F, 0.0F);
	public static final StreamCodec<RegistryFriendlyByteBuf, BodyPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeFloat(payload.heat);
		buffer.writeFloat(payload.swelter);
		buffer.writeFloat(payload.water);
		buffer.writeFloat(payload.soaked);
		buffer.writeFloat(payload.sun);
		buffer.writeFloat(payload.felt);
		buffer.writeFloat(payload.comfort);
		buffer.writeFloat(payload.hottest);
		buffer.writeFloat(payload.hardyCold);
		buffer.writeFloat(payload.hardyHeat);
	}, buffer -> new BodyPayload(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
			buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));

	boolean isWorthTelling(@Nullable BodyPayload before) {
		return before == null || Math.abs(before.heat - heat) > 0.02F || Math.abs(before.swelter - swelter) > 0.02F
				|| Math.abs(before.water - water) > 0.02F || Math.abs(before.soaked - soaked) > 0.04F || Math.abs(before.sun - sun) > 0.3F
				|| Math.abs(before.felt - felt) > 1.0F || Math.abs(before.comfort - comfort) > 0.5F || Math.abs(before.hottest - hottest) > 0.5F;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
