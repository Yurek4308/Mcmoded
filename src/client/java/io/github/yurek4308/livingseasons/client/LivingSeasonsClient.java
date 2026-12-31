package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.BodyPayload;
import io.github.yurek4308.livingseasons.CanvasPayload;
import io.github.yurek4308.livingseasons.ClothesItem;
import io.github.yurek4308.livingseasons.MoreParticles;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.SeasonPayload;
import io.github.yurek4308.livingseasons.SettingsPayload;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.WardrobePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class LivingSeasonsClient implements ClientModInitializer {
	/** Colour steps per season. */
	private static final float STEPS = 40.0F;
	/** Chunk columns redrawn per tick after a colour step. */
	private static final int COLUMNS_PER_TICK = 4;

	private static final ArrayDeque<ChunkPos> REDRAW = new ArrayDeque<>();

	@Override
	public void onInitializeClient() {
		SeasonColors.register();
		Wonders.register();
		LeisureClient.init();
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.RIVER_ICE, RenderType.translucent());
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.GRASS_FIRE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.HAILSTONES, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.LEAF_PILE, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.MUD_PUDDLE, RenderType.cutout());
		for (Block snowy : SeasonModels.snowyBlocks()) {
			BlockRenderLayerMap.INSTANCE.putBlock(snowy, RenderType.cutout());
		}
		for (Block branches : BareTrees.all().values()) {
			BlockRenderLayerMap.INSTANCE.putBlock(branches, RenderType.cutoutMipped());
		}
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.LEAF_PARTICLE, LeafParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.HAIL_PARTICLE, HailParticle.Provider::new);
		for (FloatingParticle.Kind kind : FloatingParticle.Kind.values()) {
			ParticleFactoryRegistry.getInstance().register(switch (kind) {
				case FLUFF -> SeasonBlocks.FLUFF_PARTICLE;
				case GOSSAMER -> SeasonBlocks.GOSSAMER_PARTICLE;
				case PETAL -> SeasonBlocks.PETAL_PARTICLE;
				case BREATH -> SeasonBlocks.BREATH_PARTICLE;
				case SAND -> SeasonBlocks.SAND_PARTICLE;
				case STEAM -> MoreParticles.STEAM;
				case SLEET -> MoreParticles.SLEET;
			}, sprites -> new FloatingParticle.Provider(sprites, kind));
		}
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.FIREFLY_PARTICLE, sprites -> new FireflyParticle.Provider(sprites, false));
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.JAR_FIREFLY_PARTICLE, sprites -> new FireflyParticle.Provider(sprites, true));
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.BUTTERFLY_PARTICLE, sprites -> new ButterflyParticle.Provider(sprites, false));
		ParticleFactoryRegistry.getInstance().register(SeasonBlocks.MOTH_PARTICLE, sprites -> new ButterflyParticle.Provider(sprites, true));
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.SNOWDROP, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(SeasonBlocks.ICICLE, RenderType.translucent());
		for (Block jar : SeasonBlocks.FIREFLY_JARS) {
			BlockRenderLayerMap.INSTANCE.putBlock(jar, RenderType.cutout());
		}
		NatureClient.init();
		Outdoors.init();
		WildLifeClient.init();
		HomesteadClient.init();
		AdventuresClient.init();
		LightMode.init();
		SnowCover.init();
		ClientTickEvents.END_CLIENT_TICK.register(ParticleBudget::tick);
		TextureDetail.register();
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> ArmorTips.add(stack, lines));
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			ClothesLayer.bake(context.getModelSet());
			LiningLayer.bake(context.getModelSet());
			SuitModel.bake(context.getModelSet());
			if (WinterCoat.fits(renderer, type)) {
				addCoat(renderer, helper);
			}
			addLayers(renderer, helper);
		});
		ModelLoadingPlugin.register(SeasonModels::load);
		EntityModelLayerRegistry.registerModelLayer(SledRenderer.LAYER, SledRenderer::createLayer);
		EntityRendererRegistry.register(SeasonEntities.SLED, SledRenderer::new);
		EntityRendererRegistry.register(SeasonEntities.TORNADO, TornadoRenderer::new);
		InstrumentHud.register();
		Menus.register();
		GuideClient.register();
		EntityModelLayerRegistry.registerModelLayer(ClothesModel.LAYER, ClothesModel::createLayer);
		EntityModelLayerRegistry.registerModelLayer(SuitModel.WIDE, () -> SuitModel.createLayer(false));
		EntityModelLayerRegistry.registerModelLayer(SuitModel.SLIM, () -> SuitModel.createLayer(true));
		EntityModelLayerRegistry.registerModelLayer(LiningLayer.LAYER, LiningLayer::createLayer);
		EntityModelLayerRegistry.registerModelLayer(LightClothesModel.LAYER, LightClothesModel::createLayer);
		EntityModelLayerRegistry.registerModelLayer(VillagerWear.LAYER, VillagerWear::createLayer);
		EntityModelLayerRegistry.registerModelLayer(SkiModel.LAYER, SkiModel::createLayer);
		ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 0 && stack.getItem() instanceof ClothesItem item
				? 0xFF000000 | DyedItemColor.getOrDefault(stack, item.color) : -1, SeasonItems.allClothes());
		ClientPlayNetworking.registerGlobalReceiver(WardrobePayload.TYPE, (payload, context) -> context.client().execute(() -> Wardrobe.receive(payload)));
		ClientPlayNetworking.registerGlobalReceiver(BodyPayload.TYPE, (payload, context) -> context.client().execute(() -> BodyHud.receive(context.client(), payload)));
		ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> context.client().execute(() -> {
			if (context.client().getSingleplayerServer() == null) {
				SeasonConfig.borrow(payload.values());
			}
		}));
		HudRenderCallback.EVENT.register((graphics, tickCounter) -> {
			ClientWeather.renderVeil(graphics, tickCounter.getGameTimeDeltaPartialTick(false));
			LensFog.render(graphics, tickCounter.getGameTimeDeltaPartialTick(false));
			InstrumentHud.render(Minecraft.getInstance(), graphics);
			BodyHud.render(Minecraft.getInstance(), graphics);
		});
		EntityRendererRegistry.register(SeasonEntities.MUD_BALL, ThrownItemRenderer::new);
		CanvasView.reset();
		ClientPlayNetworking.registerGlobalReceiver(CanvasPayload.TYPE,
				(payload, context) -> context.client().execute(() -> CanvasView.receive(payload)));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> WindowCommand.register(dispatcher));
		// Before water and stained glass, so that those still cover what lies behind them.
		WorldRenderEvents.AFTER_ENTITIES.register(context -> {
			Minecraft client = Minecraft.getInstance();
			Vec3 camera = context.camera().getPosition();
			MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
			Footprints.render(camera, buffers);
			WindowPanes.render(client, context.world(), camera, buffers);
			Outdoors.render(client, context.world(), camera, buffers, context.tickCounter().getGameTimeDeltaPartialTick(false));
			CanvasView.render(context.world(), camera, buffers);
			TornadoRenderer.renderAll(context.world(), camera, context.tickCounter().getGameTimeDeltaPartialTick(false), buffers);
		});
		WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
			float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
			SkyRenderer.render(Minecraft.getInstance(), context.world(), partialTick);
			MistLights.render(Minecraft.getInstance(), context.world(), context.camera(), partialTick);
			FarSnowfall.render(Minecraft.getInstance(), context.world(), context.camera(), partialTick);
		});
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> AmbientSounds.follow(entity));
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> SeasonColors.adoptOtherMods());

		ClientPlayNetworking.registerGlobalReceiver(SeasonPayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					// In a world of one's own the server runs in the same game and has set the clock already.
					// News that come late must not turn it back.
					if (context.client().getSingleplayerServer() == null) {
						SeasonClock.receive(payload);
					}
				}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			SeasonClock.stop();
			SeasonConfig.giveBack();
			Wardrobe.forget();
			ClientWeather.reset();
			SeasonColors.show(SeasonClock.OFF);
			Outdoors.reset();
			FarSnowfall.reset();
			REDRAW.clear();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(LivingSeasonsClient::tick);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void addCoat(LivingEntityRenderer<?, ?> renderer, LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper) {
		// Below the snow, so that the snow lies on the white coat.
		helper.register(new WinterCoat(renderer));
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void addLayers(LivingEntityRenderer<?, ?> renderer, LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper) {
		helper.register(new SnowCover.Layer(renderer));
		if (renderer.getModel() instanceof HumanoidModel) {
			helper.register(new LiningLayer(renderer));
		}
		RenderLayer clothes = ClothesLayer.layerFor(renderer);
		if (clothes != null) {
			helper.register(clothes);
		}
	}

	private static void tick(Minecraft client) {
		TextureDetail.tick(client);
		ClientLevel level = client.level;
		if (level == null || client.player == null) {
			return;
		}
		Menus.tick(client);
		float shown = SeasonColors.shownYear();
		float year = SeasonClock.year() < 0.0F ? SeasonClock.OFF : (float) Math.floor(SeasonClock.year() * STEPS) / STEPS;
		if (year != shown) {
			SeasonColors.show(year);
			if (shown < 0.0F || year < 0.0F || Math.abs(year - shown) > 0.1F) {
				// A jump, such as joining a world or using the command: redraw everything at once.
				REDRAW.clear();
				client.levelRenderer.allChanged();
			} else {
				queueRedraw(client);
			}
		}
		if (PhaseDetails.hoar() != SeasonColors.shownHoar() && REDRAW.isEmpty()) {
			SeasonColors.showHoar(PhaseDetails.hoar());
			queueRedraw(client);
		}
		ShaderSupport.tick(client);
		for (int i = 0; i < COLUMNS_PER_TICK && !REDRAW.isEmpty(); i++) {
			redraw(client, level, REDRAW.poll());
		}
		if (!client.isPaused()) {
			ClientWeather.tick(client, level);
			SkyRenderer.tick(level);
			WindowPanes.tick(client, level);
			Footprints.tick(level, client.gameRenderer.getMainCamera().getPosition());
			Painter.tick(client, level, client.player);
			SnowCover.tick(level, client.gameRenderer.getMainCamera().getPosition());
			Clouds.tick(level);
			InstrumentHud.tick(client.player);
			BodyHud.tick(client, level, client.player);
		}
	}

	private static void queueRedraw(Minecraft client) {
		ChunkPos center = client.player.chunkPosition();
		int distance = client.options.getEffectiveRenderDistance();
		List<ChunkPos> columns = new ArrayList<>();
		for (int x = -distance; x <= distance; x++) {
			for (int z = -distance; z <= distance; z++) {
				columns.add(new ChunkPos(center.x + x, center.z + z));
			}
		}
		columns.sort(Comparator.comparingInt(pos -> pos.distanceSquared(center)));
		REDRAW.clear();
		REDRAW.addAll(columns);
	}

	private static void redraw(Minecraft client, ClientLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunk(pos.x, pos.z);
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			if (!sections[i].hasOnlyAir()) {
				client.levelRenderer.setSectionDirty(pos.x, level.getSectionYFromSectionIndex(i), pos.z);
			}
		}
	}
}
