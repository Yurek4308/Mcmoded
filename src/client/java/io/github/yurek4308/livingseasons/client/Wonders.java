package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.HappeningPayload;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.MeteorPayload;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.WonderEntities;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Matrix4f;

/** Everything a player sees and hears of rare events, and of the seasons of the Nether and the End. */
final class Wonders {
	private Wonders() {
	}

	static void register() {
		BlockRenderLayerMap.INSTANCE.putBlock(WonderBlocks.STAR_SHARD_BLOCK, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(WonderBlocks.STAR_LANTERN, RenderType.cutout());
		EntityRendererRegistry.register(WonderEntities.FALLING_STAR, NoopRenderer::new);
		EntityRendererRegistry.register(WonderEntities.BALL_LIGHTNING, NoopRenderer::new);
		EntityRendererRegistry.register(WonderEntities.BOTTLED_LIGHTNING, ThrownItemRenderer::new);
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> BallView.follow(entity));
		for (MoteParticle.Kind kind : MoteParticle.Kind.values()) {
			ParticleFactoryRegistry.getInstance().register(switch (kind) {
				case ASH -> WonderBlocks.ASH_PARTICLE;
				case EMBER -> WonderBlocks.EMBER_PARTICLE;
				case SPORE -> WonderBlocks.SPORE_PARTICLE;
				case FROST -> WonderBlocks.FROST_PARTICLE;
				case GLITTER -> WonderBlocks.GLITTER_PARTICLE;
				case CHORUS -> WonderBlocks.CHORUS_PARTICLE;
			}, sprites -> new MoteParticle.Provider(sprites, kind));
		}
		ClientPlayNetworking.registerGlobalReceiver(HappeningPayload.TYPE, (payload, context) -> context.client().execute(() -> {
			// In a world of one's own the server runs in the same game and has set the times already.
			if (context.client().getSingleplayerServer() == null) {
				payload.apply();
			}
		}));
		ClientPlayNetworking.registerGlobalReceiver(MeteorPayload.TYPE, (payload, context) -> context.client().execute(() -> MeteorView.receive(context.client(), payload)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			if (client.getSingleplayerServer() == null) {
				Happenings.forget();
			}
			EclipseSky.reset();
			MeteorView.reset();
			NetherAir.reset();
			EndSky.reset();
		}));
		WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
			float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
			EclipseSky.render(Minecraft.getInstance(), context.world(), new Matrix4f(context.projectionMatrix()).mul(context.positionMatrix()), partialTick);
			BallView.render(Minecraft.getInstance(), context.world(), context.camera().getPosition(), partialTick);
			EndSky.render(Minecraft.getInstance(), context.world(), context.camera().getPosition(), partialTick);
			MeteorView.render(Minecraft.getInstance(), context.world(), context.camera().getPosition(), partialTick);
		});
		HudRenderCallback.EVENT.register((graphics, tickCounter) -> Air.renderVeil(graphics, tickCounter.getGameTimeDeltaPartialTick(false)));
		ClientTickEvents.END_CLIENT_TICK.register(Wonders::tick);
	}

	/** A sound that is everywhere around the listener. */
	static void play(Minecraft client, SoundEvent sound, SoundSource source, float volume, float pitch) {
		if (SeasonConfig.get().weatherSounds) {
			client.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), source, volume * (float) SeasonConfig.get().weatherVolume, pitch,
					SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
		}
	}

	private static void tick(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null || client.player == null || client.isPaused()) {
			return;
		}
		EclipseSky.tick(client, level);
		MeteorView.tick(client, level);
		NetherAir.tick(client, level);
		EndSky.tick(client, level);
	}
}
