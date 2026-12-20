package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;

/**
 * Gets along with shader packs. A pack knows only the blocks of the game: it makes water shine and grass wave by a list.
 * This adds the mod's water, ice, snow and snowy plants to that list, next to the blocks they stand for.
 * Everything goes through reflection, because Iris is optional.
 */
public final class ShaderSupport {
	private static final int CHECK_INTERVAL = 10;

	private static boolean broken = !FabricLoader.getInstance().isModLoaded("iris");
	private static boolean active;
	private static Object known;
	private static int countdown;
	private static int translated;

	private ShaderSupport() {
	}

	/** Whether a shader pack draws the world right now. Packs often leave out the fog of the game. */
	public static boolean isActive() {
		return active;
	}

	/** How many block states the present shader pack has learned from this mod. */
	public static int translated() {
		return translated;
	}

	static void tick(Minecraft client) {
		if (broken || countdown-- > 0) {
			return;
		}
		countdown = CHECK_INTERVAL;
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object iris = api.getMethod("getInstance").invoke(null);
			active = (Boolean) api.getMethod("isShaderPackInUse").invoke(iris);
			if (active) {
				teachBlocks(client);
			} else {
				known = null;
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			broken = true;
			LivingSeasons.LOGGER.info("This version of Iris works differently. Shader packs run without extra help.");
			LivingSeasons.LOGGER.debug("Iris", e);
		}
	}

	@SuppressWarnings("unchecked")
	private static void teachBlocks(Minecraft client) throws ReflectiveOperationException {
		Class<?> settings = settingsClass();
		Method getter = settings.getMethod("getBlockStateIds");
		Object ids = getter.invoke(settings.getField("INSTANCE").get(null));
		if (ids == null || ids == known) {
			return;
		}
		known = ids;
		Object2IntMap<BlockState> map = (Object2IntMap<BlockState>) ids;
		translated = 0;
		copy(map, SeasonBlocks.RIVER_ICE, Blocks.ICE.defaultBlockState());
		copy(map, SeasonBlocks.ICICLE, Blocks.ICE.defaultBlockState());
		for (Block jar : SeasonBlocks.FIREFLY_JARS) {
			copy(map, jar, Blocks.LANTERN.defaultBlockState());
		}
		copy(map, SeasonBlocks.FLOOD_WATER, Blocks.WATER.defaultBlockState());
		copy(map, SeasonBlocks.GRASS_FIRE, Blocks.FIRE.defaultBlockState());
		copy(map, SeasonBlocks.ROOF_SNOW, Blocks.SNOW.defaultBlockState());
		for (SnowyPlantBlock snowy : SeasonModels.snowyBlocks()) {
			copy(map, snowy, Blocks.SNOW.defaultBlockState());
		}
		if (translated > 0) {
			client.levelRenderer.allChanged();
		}
	}

	private static Class<?> settingsClass() throws ClassNotFoundException {
		try {
			return Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
		} catch (ClassNotFoundException e) {
			return Class.forName("net.coderbot.iris.block_rendering.BlockRenderingSettings");
		}
	}

	private static void copy(Object2IntMap<BlockState> ids, Block block, BlockState like) {
		if (!ids.containsKey(like)) {
			return;
		}
		int id = ids.getInt(like);
		for (BlockState state : block.getStateDefinition().getPossibleStates()) {
			if (!ids.containsKey(state)) {
				ids.put(state, id);
				translated++;
			}
		}
	}
}
