package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells a client when each {@link Happening} begins and ends. */
public record HappeningPayload(long[] times) implements CustomPacketPayload {
	public static final Type<HappeningPayload> TYPE = new Type<>(LivingSeasons.id("happenings"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HappeningPayload> CODEC = StreamCodec.of((buffer, payload) -> {
		for (long time : payload.times) {
			buffer.writeLong(time);
		}
	}, buffer -> {
		long[] times = new long[Happening.values().length * 2];
		for (int i = 0; i < times.length; i++) {
			times[i] = buffer.readLong();
		}
		return new HappeningPayload(times);
	});

	static HappeningPayload now() {
		long[] times = new long[Happening.values().length * 2];
		for (Happening happening : Happening.values()) {
			times[happening.ordinal() * 2] = happening.begin();
			times[happening.ordinal() * 2 + 1] = happening.end();
		}
		return new HappeningPayload(times);
	}

	/** Takes over what the server has sent. */
	public void apply() {
		for (Happening happening : Happening.values()) {
			happening.set(times[happening.ordinal() * 2], times[happening.ordinal() * 2 + 1]);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
