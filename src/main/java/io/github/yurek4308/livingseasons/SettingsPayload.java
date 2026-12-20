package io.github.yurek4308.livingseasons;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The settings of the world. The server tells them to everybody, and operators send back what they change. */
public record SettingsPayload(String json) implements CustomPacketPayload {
	public static final Type<SettingsPayload> TYPE = new Type<>(LivingSeasons.id("settings"));
	private static final int LONGEST = 8192;
	private static final int OPERATOR = 2;
	public static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> buffer.writeUtf(payload.json, LONGEST), buffer -> new SettingsPayload(buffer.readUtf(LONGEST)));

	public static SettingsPayload of(SeasonConfig config) {
		return new SettingsPayload(Setting.write(config).toString());
	}

	/** Nobody can break the game with this: unknown names are skipped and numbers are kept within their limits. */
	public JsonObject values() {
		try {
			return JsonParser.parseString(json).getAsJsonObject();
		} catch (JsonParseException | IllegalStateException e) {
			return new JsonObject();
		}
	}

	static void tell(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, TYPE)) {
			ServerPlayNetworking.send(player, of(SeasonConfig.get()));
		}
	}

	static void receive(ServerPlayer player, SettingsPayload wanted) {
		if (player.hasPermissions(OPERATOR)) {
			Setting.read(wanted.values(), SeasonConfig.get());
			SeasonConfig.save();
			LivingSeasons.LOGGER.info("{} changed the settings", player.getGameProfile().getName());
		}
		// Also after a refusal, so that the screen shows what is true.
		tellAll(player.server);
	}

	public static void tellAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			tell(player);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
