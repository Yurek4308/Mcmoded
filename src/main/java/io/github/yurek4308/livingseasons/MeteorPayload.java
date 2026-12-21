package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** A meteor begins to fall. Clients draw its way themselves. With burnsUp it never reaches the ground. */
public record MeteorPayload(Vec3 from, Vec3 to, int ticks, boolean burnsUp) implements CustomPacketPayload {
	public static final Type<MeteorPayload> TYPE = new Type<>(LivingSeasons.id("meteor"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MeteorPayload> CODEC = StreamCodec.of((buffer, meteor) -> {
		buffer.writeVec3(meteor.from);
		buffer.writeVec3(meteor.to);
		buffer.writeVarInt(meteor.ticks);
		buffer.writeBoolean(meteor.burnsUp);
	}, buffer -> new MeteorPayload(buffer.readVec3(), buffer.readVec3(), buffer.readVarInt(), buffer.readBoolean()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
