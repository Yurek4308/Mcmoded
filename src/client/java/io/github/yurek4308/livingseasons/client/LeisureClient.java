package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SplashPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The side of {@link io.github.yurek4308.livingseasons.Leisure} that one sees. */
final class LeisureClient {
	private LeisureClient() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(SplashPayload.TYPE,
				(payload, context) -> context.client().execute(() -> WaterSplash.receive(context.client(), payload)));
	}
}
