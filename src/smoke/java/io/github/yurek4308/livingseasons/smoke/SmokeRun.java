package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.BareBranchesBlock;
import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Firefly;
import io.github.yurek4308.livingseasons.FlaskItem;
import io.github.yurek4308.livingseasons.IcicleBlock;
import io.github.yurek4308.livingseasons.Icicles;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Paintings;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.SeasonTicker;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import io.github.yurek4308.livingseasons.StrokePayload;
import io.github.yurek4308.livingseasons.TornadoEntity;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.WardrobeRequest;
import io.github.yurek4308.livingseasons.Wildfires;
import io.github.yurek4308.livingseasons.client.ClientWeather;
import io.github.yurek4308.livingseasons.client.SettingsScreen;
import io.github.yurek4308.livingseasons.client.ShaderSupport;
import io.github.yurek4308.livingseasons.client.SnowCover;
import io.github.yurek4308.livingseasons.client.SummerLife;
import io.github.yurek4308.livingseasons.client.TextureDetail;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.glfw.GLFW;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Starts a world by itself, plays through the year, photographs it and quits. Used only by the automatic build. */
public final class SmokeRun implements ClientModInitializer {
	private record View(int x, int y, int z, float yaw, float pitch) {
	}

	/** @param view where to stand, or null to stay */
	private record Scene(String name, int ticks, View view, boolean photo, Consumer<ServerLevel> start) {
	}

	private static final View VALLEY = new View(-4, 22, -34, 0.0F, 30.0F);
	private static final View HOUSE = new View(-13, 8, -9, -38.0F, 22.0F);
	private static final View PAVILION = new View(-18, 8, -2, -48.0F, 24.0F);
	private static final View BEHIND = new View(19, 9, -4, 62.0F, 24.0F);
	private static final View FARM = new View(6, 8, -19, -35.0F, 32.0F);
	private static final View FIELD = new View(7, 4, -10, -48.0F, 27.0F);
	private static final View DOORSTEP = new View(0, 2, -8, 0.0F, 4.0F);
	private static final View LAWN = new View(-9, 1, -6, -35.0F, 24.0F);
	private static final View TREES = new View(7, 8, 3, -38.0F, 8.0F);
	private static final View LITTER = new View(-16, 4, 9, -20.0F, 34.0F);
	private static final View GLASS = new View(-23, 2, -9, 0.0F, -4.0F);
	private static final View WINDOW = new View(3, 1, -2, 0.0F, -2.0F);
	private static final View INSIDE = new View(2, 1, 3, 165.0F, 0.0F);
	private static final View TRACKS = new View(-19, 5, -2, 0.0F, 48.0F);
	private static final View DESERT = new View(-10, 5, -336, -28.0F, 8.0F);
	private static final View SKY = new View(0, 12, -34, 0.0F, -22.0F);
	private static final View HERD = new View(-4, 3, -38, 0.0F, 14.0F);
	private static final View TRAIL = new View(-13, 4, -31, -80.0F, 38.0F);
	private static final View HERD_TRAIL = new View(-14, 4, -29, -90.0F, 38.0F);
	private static final View SANDY_TRAIL = new View(-11, 5, -335, -28.0F, 40.0F);
	private static final View WET_LAWN = new View(-14, 2, -6, -10.0F, 30.0F);
	private static final View WALL = new View(-1, 1, -4, 0.0F, -2.0F);
	private static final View SLOPE = new View(300, 24, 34, 180.0F, 14.0F);
	private static final View BURIED = new View(286, 10, 26, -152.0F, 18.0F);
	private static final View LAKE = new View(-300, 42, 27, 180.0F, 26.0F);
	private static final View RIVERSIDE = new View(0, 1, -19, 0.0F, 44.0F);
	private static final View EAVES = new View(-3, 1, -5, -22.0F, -10.0F);
	private static final View RIVER_AT_NIGHT = new View(-9, 2, -24, -14.0F, 6.0F);
	private static final View WOODS_AT_NIGHT = new View(12, 1, 1, -12.0F, 2.0F);
	private static final View LAMP = new View(8, 1, -13, 0.0F, 6.0F);
	private static final View MEADOW = new View(16, 1, -35, 0.0F, 24.0F);
	private static final View WEST = new View(26, 6, -14, 90.0F, -12.0F);
	private static final View NORTH = new View(2, 12, 34, 180.0F, -18.0F);
	private static final View STORM = new View(0, 8, 30, 180.0F, -12.0F);

	private static final boolean SHADERS = Boolean.getBoolean("livingseasons.shaders");
	/** Pictures taken with a shader pack. The others would only take time. */
	private static final Set<String> WITH_SHADERS = Set.of("loading", "02-autumn-trees", "04-winter", "06-snowy-house", "walking", "27-footprints", "walking-animals", "27-tracks",
			"in-warm-clothes", "35-dressed", "38-light-clothes", "39-icicles", "41-lined-armor", "41-snowed-over", "40-fireflies", "24-tornado", "25-window-rain-close", "28-drawing", "33-sandstorm");

	/** Scenes of single parts of the mod, by name. They come after the others, before the storms. */
	private static final Map<String, Extra> EXTRAS = new LinkedHashMap<>();
	/** The beginnings of the names of the only scenes to show, or nothing to show all of them. */
	private static final List<String> ONLY = Arrays.stream(System.getProperty("livingseasons.scenes", "").split("[ ,]+")).filter(name -> !name.isEmpty()).toList();

	static {
		Stream.of(NatureScenes.all(), LeisureScenes.all(), WorldScenes.all(), GuideScenes.all(), SnowScenes.all(), SpeedScenes.all(), ArtScenes.all(), Art2Scenes.all(), OutdoorScenes.all(), WinterLifeScenes.all(), HomeScenes.all(), WildScenes.all(), HomesteadScenes.all(), AdventureScenes.all(), AtmosphereScenes.all()).flatMap(List::stream).forEach(extra -> EXTRAS.put(extra.name, extra));
	}

	private static volatile BlockPos place = BlockPos.ZERO;
	private static volatile String shown = "";
	private volatile BlockPos valley = BlockPos.ZERO;
	private volatile String usualBiome = "minecraft:plains";

	private final List<Scene> scenes = List.of(
			new Scene("loading", 500, VALLEY, false, level -> {
				// A fire that breaks out by chance would burn what later scenes need.
				SeasonConfig.get().wildfires = false;
				Site.buildValley(level, valley);
				if (!SHADERS) {
					Site.buildMountain(level, valley.offset(300, 0, 0));
					Site.buildLake(level, valley.offset(-300, 0, 0));
				}
				Site.buildDesert(level, valley.offset(0, 0, -320));
				year(level, 1.2F);
			}),
			new Scene("01-summer", 120, VALLEY, true, level -> { }),
			new Scene("02-autumn-begins", 200, TREES, true, level -> year(level, 2.3F)),
			new Scene("02-autumn", 260, VALLEY, true, level -> year(level, 2.52F)),
			new Scene("02-autumn-trees", 60, TREES, true, level -> { }),
			new Scene("03-leaves-begin-to-fall", 400, TREES, true, level -> year(level, 2.72F)),
			new Scene("03-window-leaves", 260, GLASS, true, level -> { }),
			new Scene("03-leaf-fall", 600, HOUSE, true, level -> year(level, 2.8F)),
			new Scene("03-leaves-on-the-ground", 40, LITTER, true, level -> { }),
			new Scene("31-hoarfrost", 400, VALLEY, true, level -> {
				year(level, 2.74F);
				level.setDayTime(700L);
			}),
			new Scene("winter-at-normal-speed", 200, VALLEY, false, level -> {
				level.setDayTime(4000L);
				SeasonConfig.get().changeSpeed = 1.0;
				year(level, 3.2F);
			}),
			new Scene("04-winter", 1500, VALLEY, true, level -> {
				SeasonConfig.get().changeSpeed = 10.0;
				year(level, 3.2F);
				command(level, "season weather snowfall extreme 60");
			}),
			new Scene("05-drifts", 60, BEHIND, true, level -> { }),
			new Scene("05-field-in-snow", 60, FIELD, true, level -> { }),
			new Scene("06-snowy-house", 60, HOUSE, true, level -> { }),
			new Scene("39-icicles", 60, EAVES, true, level -> {
				for (int x = -10; x <= 10; x++) {
					for (int z = -8; z <= 0; z++) {
						if (z < -1 || Math.abs(x) > 6) {
							int depth = Snow.depth(level, valley.getX() + x, valley.getZ() + z);
							Snow.remove(level, valley.getX() + x, valley.getZ() + z, Math.max(0, depth - 2));
						} else if (z == -1) {
							for (int y = 1; y <= 3; y++) {
								BlockPos pos = new BlockPos(valley.getX() + x, Site.GROUND + y, valley.getZ() + z);
								if (Snow.isSnow(level.getBlockState(pos))) {
									level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
								}
							}
							for (int i = 0; i < 60; i++) {
								SeasonTicker.tickColumn(level, valley.getX() + x, valley.getZ() + z, level.getRandom(), false);
							}
						}
					}
				}
			}),
			new Scene("06-snowy-pavilion", 60, PAVILION, true, level -> { }),
			new Scene("19-aurora", 260, NORTH, true, level -> {
				level.setDayTime(18000L);
				command(level, "season sky aurora");
			}),
			new Scene("26-window-frost", 700, GLASS, true, level -> {
				level.setDayTime(23600L);
				command(level, "season windows snow 70");
				wipe(level);
			}),
			new Scene("26-window-frost-close", 60, WINDOW, true, level -> { }),
			new Scene("walking", 70, null, false, level -> {
				level.setDayTime(4000L);
				// A floor in the middle of the field shows what wet soles leave behind.
				for (int x = -6; x <= 2; x++) {
					for (int z = -32; z <= -29; z++) {
						level.setBlockAndUpdate(new BlockPos(valley.getX() + x, Site.GROUND + 1, valley.getZ() + z), Blocks.BIRCH_PLANKS.defaultBlockState());
					}
				}
				walk(level, -12.5, 3.0, -30.5, -90.0F);
			}),
			new Scene("27-footprints", 40, TRAIL, true, level -> { }),
			new Scene("walking-animals", 120, HERD_TRAIL, false, level -> {
				String[] kinds = {"polar_bear", "horse", "cow", "wolf", "rabbit", "chicken", "villager"};
				for (int i = 0; i < kinds.length; i++) {
					command(level, "summon minecraft:%s %d %d %d {Tags:[\"parade\"],NoAI:1b,Rotation:[-90f,0f]}".formatted(kinds[i], valley.getX() - 12, Site.GROUND + 2,
							valley.getZ() - 24 - i * 2 - (i == 0 ? -1 : 0)));
				}
			}),
			new Scene("27-tracks", 40, HERD_TRAIL, true, level -> { }),
			new Scene("27-animal-tracks", 500, TRACKS, true, level -> {
				for (int i = 0; i < 3; i++) {
					command(level, "summon minecraft:cow %d %d %d".formatted(valley.getX() - 22 + i * 3, Site.GROUND + 3, valley.getZ() + 4));
					command(level, "summon minecraft:chicken %d %d %d".formatted(valley.getX() - 20 + i * 2, Site.GROUND + 3, valley.getZ() + 6));
					command(level, "summon minecraft:wolf %d %d %d".formatted(valley.getX() - 18 + i, Site.GROUND + 3, valley.getZ() + 3));
				}
			}),
			new Scene("32-snowy-animals", 900, HERD, true, level -> {
				command(level, "season weather snowfall extreme 20");
				String[] kinds = {"cow", "villager", "wolf", "sheep", "horse", "chicken"};
				for (int i = 0; i < kinds.length; i++) {
					command(level, "summon minecraft:%s %d %d %d {Tags:[\"posing\"],Rotation:[180f,0f]}".formatted(kinds[i], valley.getX() - 10 + i * 2, Site.GROUND + 3,
							valley.getZ() - 32));
				}
				command(level, "effect give @e[tag=posing] minecraft:slowness infinite 20 true");
			}),
			new Scene("07-blizzard", 800, DOORSTEP, true, level -> {
				level.setDayTime(4000L);
				SeasonConfig.get().changeSpeed = 4.0;
				player(level).setGameMode(GameType.SURVIVAL);
				command(level, "season weather blizzard severe 20");
			}),
			new Scene("in-warm-clothes", 500, DOORSTEP, false, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				LivingSeasons.LOGGER.info("SMOKE heat without warm clothes {}", Body.heat(player));
				Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.WARM_HAT));
				Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.SCARF));
				Wardrobe.wear(player, Clothes.MITTENS, new ItemStack(SeasonItems.MITTENS));
				Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(SeasonItems.FELT_BOOTS));
			}),
			new Scene("35-dressed", 100, DOORSTEP, true, level -> {
				player(level).setGameMode(GameType.SURVIVAL);
				command(level, "weather clear");
			}),
			new Scene("36-wardrobe", 40, DOORSTEP, true, level -> player(level).setGameMode(GameType.SURVIVAL)),
			new Scene("36-inventory", 20, DOORSTEP, true, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				showItems(player);
			}),
			armor("41-lined-armor"),
			suit("41-suit-wool", SeasonItems.WOOL_UNDERSUIT),
			suit("41-suit-fur", SeasonItems.FUR_UNDERSUIT),
			suit("41-suit-linen", SeasonItems.LINEN_UNDERSUIT),
			suit("41-suit-ice", SeasonItems.ICE_UNDERSUIT),
			suit("41-suit-all-season", SeasonItems.ALL_SEASON_UNDERSUIT),
			new Scene("41-snowed-over", 60, DOORSTEP, true, level -> {
				undress(level, Items.AIR);
				String[] kinds = {"cow", "sheep", "husk", "villager"};
				for (int i = 0; i < kinds.length; i++) {
					command(level, "summon minecraft:%s %d %d %d {Tags:[\"snowman\"],NoAI:1b,Rotation:[180f,0f]}".formatted(kinds[i],
							valley.getX() + (i < 2 ? -4 + i * 2 : i * 2 - 2), Site.GROUND + 2, valley.getZ() - 7));
				}
			}),
			new Scene("41-snowed-over-hat", 30, DOORSTEP, true, level -> {
				ServerPlayer player = undress(level, SeasonItems.WOOL_UNDERSUIT);
				Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.WARM_HAT));
				Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.SCARF));
			}),
			new Scene("41-snowed-over-armor", 30, DOORSTEP, true, level -> {
				ServerPlayer player = undress(level, SeasonItems.FUR_UNDERSUIT);
				player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
				player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			}),
			new Scene("41-snow-melts", 20, DOORSTEP, false, level -> command(level, "kill @e[tag=snowman]")),
			new Scene("37-settings-0", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-1", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-2", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-3", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-4", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-5", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-6", 20, DOORSTEP, true, level -> { }),
			new Scene("37-settings-7", 20, DOORSTEP, true, level -> { }),
			new Scene("37-pause", 20, DOORSTEP, true, level -> { }),
			new Scene("08-slope", 400, SLOPE, true, level -> {
				player(level).setGameMode(GameType.SPECTATOR);
				command(level, "weather clear");
				BlockPos foot = valley.offset(300, 0, 0);
				for (int x = -32; x <= 32; x++) {
					for (int z = -56; z < 0; z++) {
						int missing = 7 - Snow.depth(level, foot.getX() + x, foot.getZ() + z);
						Snow.add(level, foot.getX() + x, foot.getZ() + z, missing, 8, false);
					}
				}
			}),
			new Scene("21-sled", 80, null, true, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.CREATIVE);
				BlockPos top = Snow.top(level, valley.getX() + 284, valley.getZ() - 44);
				SledEntity sled = new SledEntity(SeasonEntities.SLED, level);
				sled.moveTo(top.getX() + 0.5, top.getY() + 1.0, top.getZ() + 0.5, 0.0F, 0.0F);
				level.addFreshEntity(sled);
				player.teleportTo(level, sled.getX(), sled.getY(), sled.getZ(), 25.0F, 14.0F);
				check(player.startRiding(sled, true), "Nobody got on the sled");
			}),
			new Scene("09-avalanche", 45, SLOPE, true, level -> {
				player(level).setGameMode(GameType.SPECTATOR);
				BlockPos high = Snow.top(level, valley.getX() + 300, valley.getZ() - 40);
				check(Avalanche.trigger(level, high), "The avalanche did not start");
			}),
			new Scene("10-buried", 300, SLOPE, true, level -> { }),
			new Scene("10-buried-house", 60, BURIED, true, level -> { }),
			new Scene("to-the-house", 120, DOORSTEP, false, level -> { }),
			new Scene("under-an-icicle", 45, null, false, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				for (EquipmentSlot slot : EquipmentSlot.values()) {
					player.setItemSlot(slot, ItemStack.EMPTY);
				}
				player.setHealth(player.getMaxHealth());
				BlockPos eave = valley.offset(2, 3, -1);
				Snow.remove(level, eave.getX(), eave.getZ(), 40);
				for (int y = 1; y <= 3; y++) {
					level.setBlockAndUpdate(eave.atY(Site.GROUND + y), Blocks.AIR.defaultBlockState());
				}
				level.setBlockAndUpdate(eave, SeasonBlocks.ICICLE.defaultBlockState().setValue(IcicleBlock.LENGTH, IcicleBlock.LONG));
				player.teleportTo(level, eave.getX() + 0.5, Site.GROUND + 1, eave.getZ() + 0.5, 180.0F, -30.0F);
				Icicles.shake(level, eave, 1);
			}),
			new Scene("11-melting", 260, VALLEY, true, level -> {
				SeasonConfig.get().changeSpeed = 10.0;
				year(level, 0.12F);
			}),
			new Scene("30-first-thaw", 500, DOORSTEP, true, level -> year(level, 0.3F)),
			new Scene("12-flood", 900, FARM, true, level -> year(level, 0.5F)),
			new Scene("30-snowdrops", 200, WET_LAWN, true, level -> { }),
			new Scene("12-lake-flood", 200, LAKE, true, level -> { }),
			new Scene("22-mud", 900, HOUSE, true, level -> {
				year(level, 0.95F);
				command(level, "season mud 100");
			}),
			new Scene("22-mud-close", 40, LAWN, true, level -> { }),
			new Scene("20-rainbow", 260, WEST, true, level -> {
				level.setDayTime(1600L);
				command(level, "season weather clear");
				command(level, "season sky rainbow");
			}),
			new Scene("23-calendar-and-station", 60, DOORSTEP, true, level -> {
				level.setDayTime(4000L);
				ServerPlayer player = player(level);
				player.setGameMode(GameType.CREATIVE);
				command(level, "season weather rain moderate 4");
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SeasonItems.CALENDAR));
				player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(SeasonItems.BAROMETER));
			}),
			new Scene("23-season-clock-and-thermometer", 40, DOORSTEP, true, level -> {
				ServerPlayer player = player(level);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SeasonItems.SEASON_CLOCK));
				player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(SeasonItems.THERMOMETER));
			}),
			new Scene("28-drawing", 60, WALL, true, level -> {
				player(level).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				player(level).setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				command(level, "season weather clear");
				draw(level);
			}),
			new Scene("summer-sun", 900, VALLEY, false, level -> {
				player(level).setGameMode(GameType.SPECTATOR);
				command(level, "season weather clear");
				command(level, "season mud 0");
				year(level, 1.1F);
			}),
			new Scene("in-the-heat", 160, DOORSTEP, false, level -> {
				level.setDayTime(6000L);
				year(level, 1.4F);
				command(level, "season weather heatwave extreme 60");
				SeasonConfig.get().heatStrength = 6.0;
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				for (Clothes place : Clothes.values()) {
					Wardrobe.wear(player, place, ItemStack.EMPTY);
				}
				Body.set(player, 0.3F, 0.75F);
			}),
			new Scene("38-heat", 160, DOORSTEP, true, level -> {
				player(level).setGameMode(GameType.SURVIVAL);
				Body.set(player(level), 0.6F, 0.65F);
			}),
			new Scene("38-light-clothes", SHADERS ? 500 : 100, DOORSTEP, true, level -> {
				level.setDayTime(4000L);
				year(level, 1.4F);
				SeasonConfig.get().heatStrength = 1.0;
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.STRAW_HAT));
				Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.LINEN_SHIRT));
				Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(SeasonItems.SANDALS));
				Body.set(player, 0.3F, 0.5F);
			}),
			new Scene("36-wardrobe-in-summer", 40, DOORSTEP, true, level -> player(level).setGameMode(GameType.SURVIVAL)),
			new Scene("38-drinking", 60, RIVERSIDE, true, level -> {
				player(level).setGameMode(GameType.SURVIVAL);
				Body.set(player(level), 0.3F, 0.2F);
			}),
			new Scene("38-straw-hats", 60, HERD, true, level -> { }),
			new Scene("38-shade", 900, TREES, true, level -> {
				for (int i = 0; i < 8; i++) {
					command(level, "summon minecraft:%s %d %d %d {Tags:[\"hot\"]}".formatted(i % 2 == 0 ? "cow" : "sheep", valley.getX() + 12 + i % 4, Site.GROUND + 1,
							valley.getZ() + 5 + i / 4 * 2));
				}
			}),
			new Scene("40-butterflies", 500, MEADOW, true, level -> {
				level.setDayTime(4000L);
				year(level, 1.2F);
				command(level, "season weather clear");
				Block[] flowers = {Blocks.POPPY, Blocks.CORNFLOWER, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.ALLIUM, Blocks.RED_TULIP};
				command(level, "kill @e[tag=posing]");
				for (int x = 11; x <= 21; x++) {
					for (int z = -33; z <= -25; z++) {
						BlockPos pos = new BlockPos(valley.getX() + x, Site.GROUND + 1, valley.getZ() + z);
						if (Math.floorMod(x * 7 + z * 3, 5) < 2) {
							level.setBlockAndUpdate(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
							level.setBlockAndUpdate(pos, flowers[Math.floorMod(x * 5 + z, flowers.length)].defaultBlockState());
						}
					}
				}
			}),
			new Scene("40-fireflies", SHADERS ? 700 : 500, RIVER_AT_NIGHT, true, level -> {
				level.setDayTime(14000L);
				year(level, 1.5F);
				SeasonConfig.get().changeSpeed = 10.0;
				command(level, "season weather clear");
				for (int x = 6; x <= 10; x++) {
					level.setBlockAndUpdate(new BlockPos(valley.getX() + x, Site.GROUND + 1, valley.getZ() - 9), Blocks.OAK_FENCE.defaultBlockState());
				}
				level.setBlockAndUpdate(new BlockPos(valley.getX() + 7, Site.GROUND + 2, valley.getZ() - 9), SeasonBlocks.FIREFLY_JARS.get(0).defaultBlockState());
				level.setBlockAndUpdate(new BlockPos(valley.getX() + 9, Site.GROUND + 2, valley.getZ() - 9), Blocks.LANTERN.defaultBlockState());
				for (int i = 1; i < 4; i++) {
					level.setBlockAndUpdate(new BlockPos(valley.getX() + (i == 1 ? 6 : i == 2 ? 8 : 10), Site.GROUND + 2, valley.getZ() - 9), SeasonBlocks.FIREFLY_JARS.get(i).defaultBlockState());
				}
			}),
			new Scene("40-lamp", 300, LAMP, true, level -> { }),
			new Scene("40-woods-at-night", 400, WOODS_AT_NIGHT, true, level -> { }),
			new Scene("catching", 60, null, false, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 3));
				player.teleportTo(level, valley.getX() + 0.5, Site.GROUND + 1, valley.getZ() - 22.5, 180.0F, -10.0F);
			}),
			new Scene("40-swamp-at-night", 500, RIVER_AT_NIGHT, true, level -> {
				usualBiome = level.getBiome(valley).unwrapKey().orElseThrow().location().toString();
				biome(level, "minecraft:swamp");
			}),
			new Scene("42-nether", 300, null, true, level -> {
				ServerLevel nether = level.getServer().getLevel(Level.NETHER);
				nether.setBlockAndUpdate(new BlockPos(0, 69, 5), Blocks.SHROOMLIGHT.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(-6, 63, -6, 6, 68, 6)) {
					nether.setBlockAndUpdate(pos, (pos.getY() == 63 ? Blocks.NETHERRACK : Blocks.AIR).defaultBlockState());
				}
				ServerPlayer player = player(level);
				player.getInventory().clearContent();
				for (Clothes place : Clothes.values()) {
					Wardrobe.wear(player, place, ItemStack.EMPTY);
				}
				player.setGameMode(GameType.SURVIVAL);
				player.teleportTo(nether, 0.5, 64.0, 0.5, 0.0F, 10.0F);
				Body.set(player, 0.2F, 0.8F);
			}),
			new Scene("42-nether-with-ice", 60, null, true, level -> {
				ServerLevel nether = level.getServer().getLevel(Level.NETHER);
				nether.setBlockAndUpdate(new BlockPos(1, 64, 2), Blocks.BLUE_ICE.defaultBlockState());
				nether.setBlockAndUpdate(new BlockPos(-1, 64, 2), Blocks.BLUE_ICE.defaultBlockState());
				player(level).setGameMode(GameType.SURVIVAL);
			}),
			new Scene("42-nether-by-soul-fire", 60, null, true, level -> {
				ServerLevel nether = level.getServer().getLevel(Level.NETHER);
				nether.setBlockAndUpdate(new BlockPos(1, 64, 2), Blocks.SOUL_CAMPFIRE.defaultBlockState());
				nether.setBlockAndUpdate(new BlockPos(-1, 64, 2), Blocks.AIR.defaultBlockState());
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				ItemStack flask = new ItemStack(SeasonItems.FLASK);
				flask.set(FlaskItem.SIPS, 6);
				player.getInventory().setItem(0, flask);
				player.getInventory().setItem(1, new ItemStack(SeasonItems.FAN));
				player.getInventory().setItem(2, new ItemStack(SeasonItems.WARPED_JUICE, 3));
			}),
			new Scene("back-home", 100, VALLEY, false, level -> {
				level.setDayTime(4000L);
				biome(level, usualBiome);
			}),
			new Scene("textures-64", 200, VALLEY, false, level -> { }),
			new Scene("43-inventory-64", 40, DOORSTEP, true, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				showItems(player);
			}),
			new Scene("43-wardrobe-64", 40, DOORSTEP, true, level -> {
				ServerPlayer player = player(level);
				player.setGameMode(GameType.SURVIVAL);
				Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.STRAW_HAT));
				Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.LINEN_SHIRT));
				Wardrobe.wear(player, Clothes.UNDER, new ItemStack(SeasonItems.ALL_SEASON_UNDERSUIT));
				Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(SeasonItems.SANDALS));
			}),
			new Scene("43-dressed-64", 60, DOORSTEP, true, level -> player(level).setGameMode(GameType.SURVIVAL)),
			armor("43-lined-armor-64"),
			suit("43-suit-wool-64", SeasonItems.WOOL_UNDERSUIT),
			suit("43-suit-fur-64", SeasonItems.FUR_UNDERSUIT),
			suit("43-suit-linen-64", SeasonItems.LINEN_UNDERSUIT),
			suit("43-suit-ice-64", SeasonItems.ICE_UNDERSUIT),
			suit("43-suit-all-season-64", SeasonItems.ALL_SEASON_UNDERSUIT),
			new Scene("textures-16", 200, VALLEY, false, level -> { }),
			new Scene("16-hail", 700, HOUSE, true, level -> command(level, "season weather hail extreme 20")),
			new Scene("16-hailstones", 60, LAWN, true, level -> { }),
			new Scene("17-thunderstorm", 200, HOUSE, true, level -> command(level, "season weather thunderstorm extreme 20")),
			new Scene("34-storm-clouds", 900, SKY, true, level -> { }),
			new Scene("25-window-rain", 60, GLASS, true, level -> { }),
			new Scene("25-window-rain-close", 40, WINDOW, true, level -> wipe(level)),
			new Scene("25-window-rain-inside", 40, INSIDE, true, level -> { }),
			new Scene("18-fog", 260, VALLEY, true, level -> command(level, "season weather fog severe 20")),
			new Scene("13-dry-summer", 400, VALLEY, true, level -> {
				command(level, "season weather clear");
				year(level, 1.85F);
			}),
			new Scene("25-window-dust", 80, GLASS, true, level -> command(level, "season windows dust 100")),
			new Scene("34-fair-clouds", 900, SKY, true, level -> command(level, "season weather clear")),
			new Scene("walking-sand", 70, null, false, level -> walk(level, -10.0, 5.0, -334.0, -28.0F)),
			new Scene("27-sand", 30, SANDY_TRAIL, true, level -> { }),
			new Scene("33-sandstorm", 260, DESERT, true, level -> command(level, "season weather sandstorm severe 10")),
			new Scene("14-grass-fire", 130, VALLEY, true, level -> {
				command(level, "season weather clear");
				// Earlier scenes may have left that very spot burnt or muddy, so then somewhere near it.
				BlockPos spot = Snow.ground(level, valley.getX() - 24, valley.getZ() + 20);
				check(Wildfires.strike(level, spot) || Wildfires.strikeNear(level, spot, 1, 14), "No fire");
			}),
			new Scene("15-burnt", 500, VALLEY, true, level -> { }),
			new Scene("24-tornado", 200, STORM, true, level -> {
				year(level, 1.5F);
				command(level, "season wind east 80");
				command(level, "season weather tornado extreme 5");
				for (TornadoEntity tornado : level.getEntities(SeasonEntities.TORNADO, entity -> true)) {
					tornado.moveTo(valley.getX() - 26, Site.GROUND + 1, valley.getZ() - 14);
				}
			}),
			new Scene("24-after-the-tornado", 420, VALLEY, true, level -> { })).stream()
			.flatMap(scene -> scene.name().equals("16-hail") ? Stream.concat(EXTRAS.values().stream().map(SmokeRun::scene), Stream.of(scene)) : Stream.of(scene))
			.filter(scene -> !SHADERS || WITH_SHADERS.contains(scene.name()) || EXTRAS.containsKey(scene.name()) && EXTRAS.get(scene.name()).withShaders)
			.filter(scene -> ONLY.isEmpty() || scene.name().equals("loading") || ONLY.stream().anyMatch(scene.name()::startsWith)).toList();

	private boolean started;
	private int scene = -1;
	private int step;
	private int lastServerTick = -1;
	private long worstTickMillis;
	private long seasonStart;
	private volatile long seasonMicros;
	private volatile long seasonWorstMicros;
	private volatile int seasonSamples;
	private volatile RuntimeException failure;
	private double fastest;
	private float lowestHealth = 20.0F;
	private final Set<String> heard = new TreeSet<>();

	private static Scene scene(Extra extra) {
		View view = extra.hasPlace ? new View(extra.x, extra.y, extra.z, extra.yaw, extra.pitch) : null;
		return new Scene(extra.name, extra.ticks, view, extra.photo, level -> extra.start.accept(new Stage(level, place, player(level))));
	}

	@Override
	public void onInitializeClient() {
		// Time the seasons alone, between a listener that runs before them and one that runs after.
		ResourceLocation before = LivingSeasons.id("smoke_before");
		ResourceLocation after = LivingSeasons.id("smoke_after");
		ServerTickEvents.END_WORLD_TICK.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		ServerTickEvents.END_WORLD_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, after);
		ServerTickEvents.END_WORLD_TICK.register(before, level -> seasonStart = cpuTime());
		ServerTickEvents.END_WORLD_TICK.register(after, level -> {
			if (level.dimension() == Level.OVERWORLD) {
				long micros = (cpuTime() - seasonStart) / 1000L;
				seasonMicros += micros;
				seasonWorstMicros = Math.max(seasonWorstMicros, micros);
				seasonSamples++;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.getSoundManager().addListener((sound, events, range) -> {
			if (sound.getLocation().getNamespace().equals(LivingSeasons.MOD_ID)) {
				heard.add(sound.getLocation().getPath());
			}
		}));
	}

	private static long cpuTime() {
		return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	private void tick(Minecraft client) {
		if (failure != null) {
			throw failure;
		}
		if (!started) {
			if (client.screen instanceof TitleScreen) {
				started = true;
				SeasonConfig.get().changeSpeed = 10.0;
				client.createWorldOpenFlows().createFreshLevel("smoke",
						new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
								new GameRules(), WorldDataConfiguration.DEFAULT),
						new WorldOptions(20261219L, true, false),
						WorldPresets::createNormalWorldDimensions, client.screen);
			}
			return;
		}
		IntegratedServer server = client.getSingleplayerServer();
		if (client.level == null || client.player == null || server == null) {
			return;
		}
		// Follow the server, which may be slower than the client on a build machine.
		int serverTick = server.getTickCount();
		if (serverTick == lastServerTick && client.screen == null) {
			return;
		}
		lastServerTick = serverTick;
		worstTickMillis = Math.max(worstTickMillis, server.getAverageTickTimeNanos() / 1_000_000L);

		if (scene < 0) {
			client.options.hideGui = true;
			BlockPos spawn = client.player.blockPosition();
			valley = new BlockPos(spawn.getX(), Site.GROUND, spawn.getZ());
			place = valley;
			server.execute(() -> {
				ServerLevel level = server.overworld();
				level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
				level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
				level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
				level.setDayTime(4000L);
				player(level).setGameMode(GameType.SPECTATOR);
			});
			begin(client, server, 0);
			return;
		}
		Scene current = scenes.get(scene);
		step++;
		if (client.player.getVehicle() instanceof SledEntity sled) {
			fastest = Math.max(fastest, sled.speed());
		}
		Extra extra = EXTRAS.get(current.name());
		if (extra != null) {
			extra.everyTick.accept(client, step);
		}
		if (current.name().startsWith("41-snowed-over")) {
			client.level.entitiesForRendering().forEach(entity -> {
				if (entity instanceof LivingEntity) {
					SnowCover.bury(entity, 1.0F);
				}
			});
		}
		if (current.name().equals("24-tornado")) {
			// It has to wait for the picture.
			server.execute(() -> {
				for (TornadoEntity tornado : server.overworld().getEntities(SeasonEntities.TORNADO, entity -> true)) {
					tornado.moveTo(valley.getX() + 4, Site.GROUND + 1, valley.getZ() - 16);
				}
			});
		}
		if (current.name().equals("catching") && step % 6 == 0) {
			Vec3 before = client.player.getEyePosition().add(client.player.getViewVector(1.0F).scale(2.0));
			client.level.addParticle(SeasonBlocks.FIREFLY_PARTICLE, before.x, before.y, before.z, Firefly.MEADOW.ordinal(), 0.0, 0.0);
		}
		if (current.name().equals("40-butterflies") && step > 340 && step % 20 == 0) {
			BlockPos flower = valley.offset(13 + step / 20 % 7, 1, -32 + step / 20 % 3);
			if (client.level.getBlockState(flower).is(BlockTags.FLOWERS)) {
				client.level.addParticle(SeasonBlocks.BUTTERFLY_PARTICLE, flower.getX() + 0.5, flower.getY() + 0.8, flower.getZ() + 0.5, 0.0, 0.0, 0.0);
			}
		}
		// In a peaceful world wounds heal within a second or two.
		lowestHealth = Math.min(lowestHealth, client.player.getHealth());
		if (current.name().equals("walking-animals")) {
			server.execute(() -> {
				for (Entity entity : server.overworld().getEntities((Entity) null, new AABB(valley).inflate(60.0), each -> each.getTags().contains("parade"))) {
					entity.move(MoverType.SELF, new Vec3(0.11, -0.2, 0.0));
				}
			});
		}
		if (step < current.ticks() && (extra == null || !extra.done.getAsBoolean())) {
			if (step == current.ticks() - 150 && current.name().equals("04-winter")) {
				// A clear sky for the winter photographs, and time for the picture to catch up.
				SeasonConfig.get().changeSpeed = 0.0;
				server.execute(() -> Site.command(server, "weather clear"));
			}
			return;
		}
		report(client, current);
		if (scene + 1 == scenes.size()) {
			LivingSeasons.LOGGER.info("SMOKE heard {}", heard);
			if (SHADERS) {
				LivingSeasons.LOGGER.info("SMOKE shaders active {} blocks taught {}", ShaderSupport.isActive(), ShaderSupport.translated());
			}
			LivingSeasons.LOGGER.info("SMOKE OK");
			client.stop();
		} else {
			begin(client, server, scene + 1);
		}
	}

	private void begin(Minecraft client, IntegratedServer server, int number) {
		scene = number;
		step = 0;
		// Away from the middle, where it would only open tooltips.
		GLFW.glfwSetCursorPos(client.getWindow().getWindow(), 3.0, 3.0);
		lowestHealth = 20.0F;
		if (client.player.containerMenu != client.player.inventoryMenu) {
			client.player.closeContainer();
		}
		worstTickMillis = 0;
		seasonMicros = 0;
		seasonWorstMicros = 0;
		seasonSamples = 0;
		Scene next = scenes.get(number);
		shown = next.name();
		client.setScreen(next.name().startsWith("37-settings") ? SettingsScreen.at(next.name().charAt(12) - '0')
				: next.name().equals("37-pause") ? new PauseScreen(true) : next.name().equals("36-inventory") || next.name().equals("43-inventory-64") ? new InventoryScreen(client.player) : null);
		if ((next.name().startsWith("36-wardrobe") || next.name().equals("43-wardrobe-64"))) {
			ClientPlayNetworking.send(new WardrobeRequest());
		}
		client.options.hideGui = !next.name().contains("blizzard") && !next.name().startsWith("36") && !next.name().startsWith("37") && !next.name().startsWith("23") && !next.name().equals("38-heat") && !next.name().equals("38-drinking") && !next.name().startsWith("42") && !next.name().equals("43-inventory-64") && !next.name().equals("43-wardrobe-64")
				&& !(SHADERS && next.name().contains("sandstorm"));
		boolean sledding = next.name().contains("sled");
		boolean walking = next.name().equals("walking") || next.name().equals("walking-sand");
		boolean posing = next.name().equals("35-dressed") || next.name().equals("38-light-clothes") || next.name().startsWith("41-") || next.name().equals("43-dressed-64")
				|| next.name().startsWith("43-suit-") || next.name().equals("43-lined-armor-64");
		Extra extra = EXTRAS.get(next.name());
		if (extra != null) {
			client.options.hideGui = !extra.gui;
		}
		if (next.name().startsWith("textures-")) {
			SeasonConfig.get().textureDetail = next.name().equals("textures-64") ? 64 : 0;
			TextureDetail.apply(client);
		}
		client.options.keyUse.setDown(next.name().equals("38-drinking") || next.name().equals("catching"));
		client.options.keyUp.setDown(sledding || walking);
		client.options.setCameraType(extra != null ? extra.camera : sledding ? CameraType.THIRD_PERSON_BACK : walking || posing ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
		if (next.view() == DOORSTEP && client.screen != null && client.screen.isPauseScreen()) {
			// The world stands still behind a menu, so nobody has to be moved.
			return;
		}
		server.execute(() -> {
			player(server.overworld()).stopRiding();
			player(server.overworld()).setGameMode(GameType.SPECTATOR);
			try {
				next.start().accept(server.overworld());
			} catch (RuntimeException e) {
				failure = e;
			}
			View view = next.view();
			if (view == null) {
				return;
			}
			player(server.overworld()).teleportTo(server.overworld(), valley.getX() + view.x() + 0.5, Site.GROUND + view.y(),
					valley.getZ() + view.z() + 0.5, view.yaw(), view.pitch());
		});
	}

	private void report(Minecraft client, Scene current) {
		int snow = 0;
		int piles = 0;
		int bare = 0;
		int flood = 0;
		int burnt = 0;
		int mud = 0;
		int snowdrops = 0;
		for (BlockPos pos : BlockPos.betweenClosed(valley.offset(-40, 0, -40), valley.offset(40, 16, 40))) {
			BlockState state = client.level.getBlockState(pos);
			snow += state.getBlock() instanceof SnowLayerBlock ? 1 : 0;
			piles += state.is(SeasonBlocks.LEAF_PILE) ? 1 : 0;
			bare += state.getBlock() instanceof BareBranchesBlock ? 1 : 0;
			flood += state.is(SeasonBlocks.FLOOD_WATER) ? 1 : 0;
			burnt += state.is(SeasonBlocks.SCORCHED_EARTH) ? 1 : 0;
			mud += state.is(SeasonBlocks.MUD_PUDDLE) ? 1 : 0;
			snowdrops += state.is(SeasonBlocks.SNOWDROP) ? 1 : 0;
		}
		LivingSeasons.LOGGER.info("SMOKE {}: snow {} piles {} bare {} flood {} burnt {} mud {} snowdrops {} frozen {} | mod {} us, worst {} us, tick {} ms",
				current.name(), snow, piles, bare, flood, burnt, mud, snowdrops, client.player.getTicksFrozen(),
				seasonMicros / Math.max(1, seasonSamples), seasonWorstMicros, worstTickMillis);
		if (current.photo()) {
			Screenshot.grab(client.gameDirectory, current.name() + ".png", client.getMainRenderTarget(),
					message -> LivingSeasons.LOGGER.info(message.getString()));
		}
		if (EXTRAS.containsKey(current.name())) {
			EXTRAS.get(current.name()).check.accept(client);
		}
		switch (current.name()) {
			case "01-summer" -> check(snow == 0 && bare == 0, "Summer should be green");
			case "03-leaf-fall" -> check(piles > 0 && bare > 0, "Leaves should fall in autumn");
			case "04-winter" -> check(snow > 4000 && bare > 0, "Winter should be white");
			case "05-field-in-snow" -> check(client.level.getBlockState(valley.offset(12, 1, -4)).getBlock() instanceof SnowyPlantBlock,
					"Fields should lie under snow");
			case "07-blizzard" -> {
				ServerPlayer player = player(client.getSingleplayerServer().overworld());
				LivingSeasons.LOGGER.info("SMOKE in the blizzard felt {} down to {}, eyes in {}", Body.feltBy(player), Body.comfortOf(player, 0.0F),
						client.level.getBlockState(BlockPos.containing(player.getEyePosition())));
				problem(client.player.getTicksFrozen() <= 0, "A blizzard should freeze players");
			}
			case "21-sled" -> {
				LivingSeasons.LOGGER.info("SMOKE sled top speed {} blocks per second", Math.round(fastest * 20.0));
				problem(fastest < 0.5, "A sled should run down a snowy slope");
			}
			case "10-buried" -> {
				int deepest = 0;
				int total = 0;
				int count = 0;
				for (int x = -5; x <= 5; x++) {
					for (int z = 7; z <= 15; z++) {
						int depth = roofSnow(client, x, z);
						deepest = Math.max(deepest, depth);
						total += depth;
						count++;
					}
				}
				LivingSeasons.LOGGER.info("SMOKE snow on the roof: {} layers on average, {} at most", total / count, deepest);
				check(total / count >= 4, "A big avalanche should bury the house up to the roof");
			}
			case "12-flood" -> check(flood > 0, "Rivers should rise in spring");
			case "walking" -> {
				LivingSeasons.LOGGER.info("SMOKE footprints {}", ClientWeather.footprints());
				problem(ClientWeather.footprints() < 5, "Somebody who walks through snow should leave prints");
			}
			case "27-sand" -> {
				LivingSeasons.LOGGER.info("SMOKE footprints in the sand {}", ClientWeather.footprints());
				problem(ClientWeather.footprints() < 2, "Somebody who walks through sand should leave prints");
			}
			case "in-warm-clothes" -> {
				LivingSeasons.LOGGER.info("SMOKE heat in warm clothes {}", Body.heat(player(client.getSingleplayerServer().overworld())));
				problem(client.player.getTicksFrozen() > 0, "Warm clothes should help against a blizzard");
				problem(!Wardrobe.wears(client.player, Clothes.SCARF), "The client should know what is worn");
			}
			case "in-the-heat", "38-heat" -> {
				ServerPlayer player = player(client.getSingleplayerServer().overworld());
				LivingSeasons.LOGGER.info("SMOKE swelter {} water {} felt {} up to {}", Body.swelter(player), Body.water(player), Body.feltBy(player), Body.hottestOf(player, 0.0F));
				problem(Body.swelter(player) < 0.35F || Body.water(player) > 0.74F, "A heat wave should be hard on players");
			}
			case "38-light-clothes" -> {
				ServerPlayer player = player(client.getSingleplayerServer().overworld());
				LivingSeasons.LOGGER.info("SMOKE in light clothes swelter {} felt {} up to {}", Body.swelter(player), Body.feltBy(player), Body.hottestOf(player, 0.0F));
				problem(Body.swelter(player) > 0.3F, "Light clothes should help in the heat");
			}
			case "38-drinking" -> {
				float water = Body.water(player(client.getSingleplayerServer().overworld()));
				LivingSeasons.LOGGER.info("SMOKE water after drinking from the river {}", water);
				problem(water < 0.4F, "An empty hand should scoop up water");
			}
			case "39-icicles" -> {
				int hanging = 0;
				for (int x = -6; x <= 6; x++) {
					hanging += client.level.getBlockState(valley.offset(x, 3, -1)).is(SeasonBlocks.ICICLE) ? 1 : 0;
				}
				LivingSeasons.LOGGER.info("SMOKE icicles on one eave {}", hanging);
				problem(hanging < 4, "Icicles should hang from the eaves in winter");
			}
			case "under-an-icicle" -> {
				LivingSeasons.LOGGER.info("SMOKE icicle left {} of 20 health", lowestHealth);
				problem(lowestHealth >= 20.0F, "A falling icicle should hurt");
			}
			case "40-butterflies" -> {
				LivingSeasons.LOGGER.info("SMOKE butterflies {}", SummerLife.butterflies());
				problem(SummerLife.butterflies() < 2, "Butterflies should come to the flowers");
			}
			case "40-fireflies" -> {
				LivingSeasons.LOGGER.info("SMOKE fireflies {}", SummerLife.fireflies());
				problem(SummerLife.fireflies() < 10, "Fireflies should come out on a summer night");
				problem(countFireflies(Firefly.MEADOW) + countFireflies(Firefly.DIPPER) < 5, "Meadows should have their own fireflies");
			}
			case "40-woods-at-night" -> {
				problem(countFireflies(Firefly.CANOPY) < 1, "Fireflies should fly between the branches");
				problem(countFireflies(Firefly.GHOST) < 1, "Blue ghosts should fly below the trees");
				problem(countFireflies(Firefly.GLOWWORM) < 1, "Glowworms should sit in the grass");
			}
			case "40-swamp-at-night" -> problem(countFireflies(Firefly.CHOIR) < 10, "A choir should shine in the swamp");
			case "40-lamp" -> {
				LivingSeasons.LOGGER.info("SMOKE moths {}", SummerLife.moths());
				problem(SummerLife.moths() < 1, "Moths should come to the lamp");
			}
			case "textures-64", "textures-16" -> {
				LivingSeasons.LOGGER.info("SMOKE pictures have {} dots", TextureDetail.shown(client));
				problem(TextureDetail.shown(client) != (current.name().equals("textures-64") ? 64 : 16), "The pictures should change");
			}
			case "catching" -> {
				int jars = client.player.getInventory().countItem(SeasonBlocks.FIREFLY_JARS.get(0).asItem());
				LivingSeasons.LOGGER.info("SMOKE fireflies caught {}", jars);
				problem(jars < 1, "A bottle should catch fireflies");
			}
			case "42-nether", "42-nether-with-ice", "42-nether-by-soul-fire" -> {
				ServerPlayer player = player(client.getSingleplayerServer().overworld());
				LivingSeasons.LOGGER.info("SMOKE swelter {} in the nether, felt {} up to {}", Body.swelter(player), Body.feltBy(player), Body.hottestOf(player, 0.0F));
				problem(current.name().equals("42-nether") ? Body.swelter(player) < 0.21F : Body.feltBy(player) > 36.0F, "The nether should be hot, and ice should cool");
			}
			case "38-shade" -> {
				int cool = 0;
				for (Entity entity : client.level.entitiesForRendering()) {
					cool += (entity instanceof Cow || entity instanceof Sheep) && entity.position().distanceTo(Vec3.atCenterOf(valley.offset(14, 1, 8))) < 24.0
							&& !Climate.isOutside(client.level, BlockPos.containing(entity.getEyePosition())) ? 1 : 0;
				}
				LivingSeasons.LOGGER.info("SMOKE animals in the shade {}", cool);
				problem(cool < 3, "Animals should look for shade");
			}
			case "36-wardrobe", "36-wardrobe-in-summer" -> problem(client.screen == null, "The wardrobe should open");
			case "30-snowdrops" -> problem(snowdrops == 0, "Snowdrops should come up where the snow has gone");
			case "15-burnt" -> check(burnt > 100, "Dry grass should burn");
			default -> { }
		}
	}

	/** Lets the player walk from a place in the valley, in the direction of the view. */
	private void walk(ServerLevel level, double x, double y, double z, float yaw) {
		ServerPlayer player = player(level);
		player.setGameMode(GameType.SURVIVAL);
		player.teleportTo(level, valley.getX() + x, Site.GROUND + y, valley.getZ() + z, yaw, 24.0F);
	}

	/** Everything new at a glance, with a picture of the player in it. */
	private static void showItems(ServerPlayer player) {
		List<ItemStack> all = new ArrayList<>();
		for (Item item : SeasonItems.allClothes()) {
			all.add(new ItemStack(item));
		}
		for (Item item : new Item[] {SeasonItems.HERB_TEA, SeasonItems.COLD_BERRY_TEA, SeasonItems.ICED_TEA, SeasonItems.WARPED_JUICE, SeasonItems.FAN, SeasonBlocks.ICICLE_ITEM,
				SeasonItems.CALENDAR, SeasonItems.SEASON_CLOCK, SeasonItems.THERMOMETER, SeasonItems.BAROMETER, SeasonItems.SLED, SeasonItems.MUD_BALL}) {
			all.add(new ItemStack(item));
		}
		SeasonBlocks.FIREFLY_JARS.forEach(jar -> all.add(new ItemStack(jar)));
		ItemStack flask = new ItemStack(SeasonItems.FLASK);
		flask.set(FlaskItem.SIPS, 6);
		all.add(flask);
		for (int i = 0; i < all.size(); i++) {
			player.getInventory().setItem((i + 9) % 36, all.get(i));
		}
	}

	/** The player in one of the suits and nothing else. */
	private Scene suit(String name, Item suit) {
		return new Scene(name, 50, DOORSTEP, true, level -> undress(level, suit));
	}

	/** Fur that looks out below armour. */
	private Scene armor(String name) {
		return new Scene(name, 60, DOORSTEP, true, level -> {
			ServerPlayer player = undress(level, SeasonItems.FUR_UNDERSUIT);
			player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
			player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
			player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
			LivingSeasons.LOGGER.info("SMOKE a fur suit below diamond is good down to {}", Body.comfortOf(player, 0.0F));
		});
	}

	private ServerPlayer undress(ServerLevel level, Item suit) {
		// Nothing should grow between the player and the camera.
		for (BlockPos pos : BlockPos.betweenClosed(valley.offset(-3, 0, -13).atY(Site.GROUND + 1), valley.offset(3, 0, -6).atY(Site.GROUND + 3))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof BushBlock) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			} else if (state.getBlock() instanceof SnowyPlantBlock) {
				level.setBlock(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, state.getValue(SnowLayerBlock.LAYERS)),
						Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		ServerPlayer player = player(level);
		player.setGameMode(GameType.SURVIVAL);
		player.getInventory().clearContent();
		for (Clothes place : Clothes.values()) {
			Wardrobe.wear(player, place, ItemStack.EMPTY);
		}
		Wardrobe.wear(player, Clothes.UNDER, new ItemStack(suit));
		return player;
	}

	/** Layers of snow above a place on the roof of the house below the mountain. */
	private int roofSnow(Minecraft client, int x, int z) {
		int layers = 0;
		for (int y = 4; y < 20; y++) {
			BlockState state = client.level.getBlockState(valley.offset(300 + x, y, z));
			layers += Snow.isSnow(state) ? state.getValue(SnowLayerBlock.LAYERS) : 0;
		}
		return layers;
	}

	/** Draws a line on the north side of a wall, in blocks from a corner, as a player would. */
	private static void line(ServerLevel level, BlockPos corner, int depth, byte tool, double... points) {
		for (int i = 0; i + 3 < points.length; i += 2) {
			double x0 = points[i];
			double y0 = points[i + 1];
			double x1 = points[i + 2];
			double y1 = points[i + 3];
			int steps = 1 + (int) (Math.hypot(x1 - x0, y1 - y0) * 24.0);
			for (int s = 0; s < steps; s++) {
				double ax = x0 + (x1 - x0) * s / steps;
				double ay = y0 + (y1 - y0) * s / steps;
				double bx = x0 + (x1 - x0) * (s + 1) / steps;
				double by = y0 + (y1 - y0) * (s + 1) / steps;
				BlockPos pos = corner.offset((int) Math.floor((ax + bx) / 2.0), (int) Math.floor((ay + by) / 2.0), 0);
				float dx = pos.getX() - corner.getX();
				float dy = pos.getY() - corner.getY() + 1.0F;
				Paintings.get(level).draw(level, new StrokePayload(new Canvas.Key(pos, Direction.NORTH, depth), (float) ax - dx, dy - (float) ay,
						(float) bx - dx, dy - (float) by), tool);
			}
		}
	}

	private static void circle(ServerLevel level, BlockPos corner, int depth, byte tool, double x, double y, double radius, double from, double to) {
		double[] points = new double[50];
		for (int i = 0; i < 25; i++) {
			double angle = Math.toRadians(from + (to - from) * i / 24.0);
			points[i * 2] = x + Math.cos(angle) * radius;
			points[i * 2 + 1] = y + Math.sin(angle) * radius;
		}
		line(level, corner, depth, tool, points);
	}

	private static void face(ServerLevel level, BlockPos corner, int depth, byte tool, double x, double y, double size) {
		circle(level, corner, depth, tool, x, y, size, 0.0, 360.0);
		circle(level, corner, depth, tool, x, y, size * 0.6, 200.0, 340.0);
		line(level, corner, depth, tool, x - size * 0.35, y + size * 0.25, x - size * 0.35, y + size * 0.45);
		line(level, corner, depth, tool, x + size * 0.35, y + size * 0.25, x + size * 0.35, y + size * 0.45);
	}

	/** A smiling face on the glass blocks, and a wiped stripe on the panes and on the window of the house. */
	private void wipe(ServerLevel level) {
		BlockPos glass = new BlockPos(valley.getX() - 26, Site.GROUND + 2, valley.getZ() - 4);
		face(level, glass, 0, Canvas.CLEAN, 1.5, 1.5, 1.1);
		line(level, glass, 14, Canvas.CLEAN, 4.1, 0.4, 6.9, 2.6);
		line(level, new BlockPos(valley.getX() + 3, Site.GROUND + 2, valley.getZ()), 0, Canvas.CLEAN, 0.2, 0.8, 0.8, 0.3);
	}

	/** A face of snow and one of mud on the wall of the house, and a blot from a thrown ball. */
	private void draw(ServerLevel level) {
		BlockPos wall = new BlockPos(valley.getX() - 2, Site.GROUND + 2, valley.getZ());
		face(level, wall, 0, Canvas.SNOW, 0.95, 1.1, 0.8);
		face(level, wall.offset(3, 0, 0), 0, Canvas.MUD, 0.9, 1.8, 0.6);
		Paintings.splat(level, new BlockHitResult(new Vec3(valley.getX() + 0.7, Site.GROUND + 4.3, valley.getZ()), Direction.NORTH,
				new BlockPos(valley.getX(), Site.GROUND + 4, valley.getZ()), false), Canvas.MUD);
	}

	private static void command(ServerLevel level, String command) {
		Site.command(level.getServer(), command);
	}

	private static int countFireflies(Firefly kind) {
		int count = SummerLife.fireflies(kind);
		LivingSeasons.LOGGER.info("SMOKE fireflies of the kind {}: {}", kind, count);
		return count;
	}

	/** Makes the land around the river another biome. */
	private void biome(ServerLevel level, String name) {
		command(level, "fillbiome %d %d %d %d %d %d %s".formatted(valley.getX() - 20, Site.GROUND - 4, valley.getZ() - 40,
				valley.getX() + 20, Site.GROUND + 8, valley.getZ(), name));
	}

	/** Something to look into, but no reason to stop taking pictures. */
	static void problem(boolean wrong, String message) {
		if (wrong) {
			LivingSeasons.LOGGER.info("SMOKE PROBLEM {}", message);
		}
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	static void year(ServerLevel level, float year) {
		LivingSeasons.changeYear(level.getServer(), year);
	}

	/** The name of the scene that runs now. */
	static String current() {
		return shown;
	}

	static ServerPlayer player(ServerLevel level) {
		return level.getServer().getPlayerList().getPlayers().get(0);
	}
}
