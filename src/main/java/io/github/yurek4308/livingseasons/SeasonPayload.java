package io.github.yurek4308.livingseasons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** Tells a client the current position in the year, the weather and what comes next. */
public record SeasonPayload(float year, float daysPerSeason, Weather weather, float severity, int weatherTicks, int wind,
		float windStrength, float wetness, float grime, float plaster, float cloudiness, SkyShow sky, List<Forecast> forecast) implements CustomPacketPayload {
	public static final Type<SeasonPayload> TYPE = new Type<>(LivingSeasons.id("season"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SeasonPayload> CODEC =
			StreamCodec.of((buffer, payload) -> payload.write(buffer), SeasonPayload::read);

	private void write(RegistryFriendlyByteBuf buffer) {
		buffer.writeFloat(year);
		buffer.writeFloat(daysPerSeason);
		buffer.writeVarInt(weather.ordinal());
		buffer.writeFloat(severity);
		buffer.writeVarInt(Math.max(0, weatherTicks));
		buffer.writeVarInt(wind);
		buffer.writeFloat(windStrength);
		buffer.writeFloat(wetness);
		buffer.writeFloat(grime);
		buffer.writeFloat(plaster);
		buffer.writeFloat(cloudiness);
		buffer.writeVarInt(sky.ordinal());
		buffer.writeVarInt(forecast.size());
		for (Forecast next : forecast) {
			buffer.writeVarInt(next.weather().ordinal());
			buffer.writeFloat(next.severity());
			buffer.writeVarInt(next.ticks());
		}
	}

	private static SeasonPayload read(RegistryFriendlyByteBuf buffer) {
		float year = buffer.readFloat();
		float daysPerSeason = buffer.readFloat();
		Weather weather = Weather.byNumber(buffer.readVarInt());
		float severity = buffer.readFloat();
		int weatherTicks = buffer.readVarInt();
		int wind = buffer.readVarInt();
		float windStrength = buffer.readFloat();
		float wetness = buffer.readFloat();
		float grime = buffer.readFloat();
		float plaster = buffer.readFloat();
		float cloudiness = buffer.readFloat();
		SkyShow sky = SkyShow.values()[Math.floorMod(buffer.readVarInt(), SkyShow.values().length)];
		List<Forecast> forecast = new ArrayList<>();
		for (int i = buffer.readVarInt(); i > 0; i--) {
			forecast.add(new Forecast(Weather.byNumber(buffer.readVarInt()), buffer.readFloat(), buffer.readVarInt()));
		}
		return new SeasonPayload(year, daysPerSeason, weather, severity, weatherTicks, wind, windStrength, wetness, grime, plaster,
				cloudiness, sky, forecast);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
