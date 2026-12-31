package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * What 1.13 brought: life that keeps the calendar. Days that grow and shrink, birds that come and go, herds that have their
 * young in spring, coats that turn white, fish that come to spawn, midges, and bears that sleep through the winter.
 */
public final class WildLife {
	/** A nest of twigs on top of a tree, with up to three eggs in spring. */
	public static final Block NEST = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("bird_nest"), new NestBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.WOOD).strength(0.2F).sound(SoundType.GRASS).noOcclusion().randomTicks().pushReaction(PushReaction.DESTROY)));
	public static final EntityType<BrownBear> BROWN_BEAR = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("brown_bear"),
			EntityType.Builder.<BrownBear>of(BrownBear::new, MobCategory.CREATURE).immuneTo(Blocks.POWDER_SNOW).sized(1.4F, 1.4F)
					.clientTrackingRange(10).build("livingseasons_brown_bear"));
	public static final Item BROWN_BEAR_SPAWN_EGG = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("brown_bear_spawn_egg"),
			new SpawnEggItem(BROWN_BEAR, 0x6B4A2E, 0x2E1E12, new Item.Properties()));
	/** A midge, dancing about one's head. */
	public static final SimpleParticleType MIDGE = Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id("midge"), FabricParticleTypes.simple());

	private WildLife() {
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(BROWN_BEAR, PolarBear.createAttributes());
		DayLength.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(BROWN_BEAR_SPAWN_EGG));
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(WildLife::tick));
	}

	/** The last flush of mushrooms each player was told about. */
	private static final Map<UUID, Integer> TOLD = new HashMap<>();

	/** A player in the woods during a flush of mushrooms smells it, once a flush. */
	static void mushroomNews(ServerPlayer player) {
		NatureData data = NatureData.get(player.serverLevel());
		if (!SeasonConfig.get().forage || !Forage.isFlush(data) || !player.serverLevel().getBiome(player.blockPosition()).is(BiomeTags.IS_FOREST)
				&& !player.serverLevel().getBiome(player.blockPosition()).is(BiomeTags.IS_TAIGA)) {
			return;
		}
		Integer told = TOLD.get(player.getUUID());
		if (told != null && told == data.rains()) {
			return;
		}
		TOLD.put(player.getUUID(), data.rains());
		player.displayClientMessage(Component.translatable("livingseasons.message.mushroom_rain"), true);
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		if (!overworld.tickRateManager().runsNormally() || !SeasonClock.isRunning()) {
			return;
		}
		for (ServerPlayer player : overworld.players()) {
			if (player.isSpectator()) {
				continue;
			}
			int beat = player.tickCount + player.getId() * 7;
			if (beat % 20 == 3) {
				Mosquitoes.tick(player);
			}
			if (beat % 200 == 31) {
				Herds.coats(player);
				NestBlock.build(player);
			}
			if (beat % 400 == 151) {
				Spawning.shoal(player);
			}
			if (beat % 600 == 97) {
				Herds.spring(player);
			}
			if (beat % 1200 == 401) {
				BrownBear.visit(player);
			}
			if (beat % 600 == 297) {
				mushroomNews(player);
			}
		}
	}
}
