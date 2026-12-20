package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A thirsty player scoops up water with the bare hand. The server looks for itself whether there is any. */
public record DrinkPayload() implements CustomPacketPayload {
	public static final Type<DrinkPayload> TYPE = new Type<>(LivingSeasons.id("drink"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DrinkPayload> CODEC = StreamCodec.unit(new DrinkPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
