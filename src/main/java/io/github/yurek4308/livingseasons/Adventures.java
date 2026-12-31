package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/**
 * What 1.15 brought: the village and adventures through the year. Snowball fights, prices and wares by the season, villagers who
 * sit out storms, races and a fishing contest, the naturalist's journal and records, frost crystals in caves, droughts with
 * their sunken chests, the frost spirit and the will-o'-the-wisp, and the camps of travellers the winter caught.
 */
public final class Adventures {
	public static final Block FROST_CRYSTAL = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("frost_crystal"), new FrostCrystalBlock(
			BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(0.3F).sound(SoundType.AMETHYST_CLUSTER).noOcclusion().noCollission()
					.randomTicks().lightLevel(state -> 6).pushReaction(PushReaction.DESTROY)));
	public static final Block RACE_FLAG = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("race_flag"), new RaceFlagBlock(
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(0.3F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY)));
	public static final Item FROST_CRYSTAL_ITEM = item("frost_crystal", new BlockItem(FROST_CRYSTAL, new Item.Properties()));
	public static final Item RACE_FLAG_ITEM = item("race_flag", new BlockItem(RACE_FLAG, new Item.Properties()));
	public static final Item JOURNAL = item("naturalist_journal", new JournalItem(new Item.Properties().stacksTo(1)));
	public static final EntityType<SpiritEntity> SPIRIT = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("spirit"),
			EntityType.Builder.<SpiritEntity>of(SpiritEntity::new, MobCategory.MISC).sized(0.6F, 0.6F).noSave().clientTrackingRange(8)
					.build("livingseasons_spirit"));
	public static final ResourceKey<LootTable> CAMP_LOOT = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/winter_camp"));
	public static final ResourceKey<LootTable> SUNKEN_LOOT = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/sunken"));
	public static final ResourceKey<LootTable> WISP_LOOT = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/wisp"));

	private Adventures() {
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(SPIRIT, SpiritEntity.createAttributes());
		PayloadTypeRegistry.playS2C().register(JournalPayload.TYPE, JournalPayload.CODEC);
		Records.init();
		VillageSeasons.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(JOURNAL);
			entries.accept(RACE_FLAG_ITEM);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> entries.accept(FROST_CRYSTAL_ITEM));
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(Adventures::tick));
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		if (!overworld.tickRateManager().runsNormally() || !SeasonClock.isRunning()) {
			return;
		}
		VillageSeasons.tick(overworld);
		for (ServerPlayer player : overworld.players()) {
			if (player.isSpectator()) {
				continue;
			}
			int beat = player.tickCount + player.getId() * 17;
			if (beat % 4 == 1) {
				RaceFlagBlock.tick(player);
			}
			if (beat % 20 == 13) {
				Records.tick(player);
			}
			if (beat % 100 == 57) {
				Drought.tick(player);
			}
			if (beat % 400 == 211) {
				spirits(player);
			}
			if (beat % 2400 == 1201) {
				Camps.tick(player);
			}
		}
	}

	/** A frost spirit on a blizzard night, a wisp over a marsh on an autumn night. */
	static void spirits(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		RandomSource random = level.getRandom();
		if (!SeasonConfig.get().adventures || random.nextInt(3) != 0
				|| level.getEntitiesOfClass(SpiritEntity.class, new AABB(player.blockPosition()).inflate(64.0)).size() >= 2) {
			return;
		}
		boolean frost = SpiritEntity.isFrostNight(level);
		boolean wisp = SpiritEntity.isWispNight(level) && (level.getBiome(player.blockPosition()).is(Biomes.SWAMP)
				|| level.getBiome(player.blockPosition()).is(Biomes.MANGROVE_SWAMP) || level.getBiome(player.blockPosition()).is(BiomeTags.IS_RIVER));
		if (!frost && !wisp) {
			return;
		}
		double angle = random.nextDouble() * Math.PI * 2.0;
		double away = frost ? 24.0 + random.nextDouble() * 12.0 : 12.0 + random.nextDouble() * 8.0;
		BlockPos column = player.blockPosition().offset((int) Math.round(Math.cos(angle) * away), 0, (int) Math.round(Math.sin(angle) * away));
		if (!level.hasChunkAt(column)) {
			return;
		}
		BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).above(frost ? 2 : 1);
		SpiritEntity spirit = SPIRIT.spawn(level, at, MobSpawnType.EVENT);
		if (spirit != null) {
			spirit.setKind(frost ? SpiritEntity.FROST : SpiritEntity.WISP);
		}
	}

	static boolean isOverworld(Level level) {
		return level.dimension() == Level.OVERWORLD;
	}
}
