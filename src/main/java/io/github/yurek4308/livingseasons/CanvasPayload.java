package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Shows a client what sticks to one side of a block. Without any spots, the side is clean again. */
public record CanvasPayload(Canvas.Key key, boolean dry, byte[] spots) implements CustomPacketPayload {
	public static final Type<CanvasPayload> TYPE = new Type<>(LivingSeasons.id("canvas"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CanvasPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		writeKey(buffer, payload.key);
		buffer.writeBoolean(payload.dry);
		buffer.writeByteArray(payload.spots);
	}, buffer -> new CanvasPayload(readKey(buffer), buffer.readBoolean(), buffer.readByteArray(Canvas.PACKED)));

	static void writeKey(RegistryFriendlyByteBuf buffer, Canvas.Key key) {
		buffer.writeBlockPos(key.pos());
		buffer.writeByte(key.face().get3DDataValue());
		buffer.writeByte(key.depth());
	}

	static Canvas.Key readKey(RegistryFriendlyByteBuf buffer) {
		BlockPos pos = buffer.readBlockPos();
		Direction face = Direction.from3DDataValue(buffer.readByte());
		return new Canvas.Key(pos, face, Math.clamp(buffer.readByte(), 0, Canvas.SIZE));
	}

	public Canvas canvas() {
		return Canvas.unpack(spots, dry);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
