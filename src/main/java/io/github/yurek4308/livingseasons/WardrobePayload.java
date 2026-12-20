package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Tells a client what somebody wears against the cold. */
public record WardrobePayload(int entity, List<ItemStack> worn) implements CustomPacketPayload {
	public static final Type<WardrobePayload> TYPE = new Type<>(LivingSeasons.id("wardrobe"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WardrobePayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeVarInt(payload.entity);
		ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buffer, payload.worn);
	}, buffer -> new WardrobePayload(buffer.readVarInt(), ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buffer)));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
