package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.block.Blocks;

/**
 * Sharper pictures for the things of this mod. They are two resource packs inside of the mod, with 32 and 64 dots for
 * each block. They can be chosen by hand, or follow the pack that the rest of the game uses.
 */
public final class TextureDetail {
	private static final int CHECK_TICKS = 40;
	private static final int[] SIZES = {32, 64};

	/** What the pack of the rest of the game was like when somebody last looked. */
	private static int around = -1;
	private static int countdown;

	private TextureDetail() {
	}

	private static String pack(int size) {
		return LivingSeasons.MOD_ID + ":hd" + size;
	}

	static void register() {
		FabricLoader.getInstance().getModContainer(LivingSeasons.MOD_ID).ifPresent(mod -> {
			for (int size : SIZES) {
				ResourceManagerHelper.registerBuiltinResourcePack(LivingSeasons.id("hd" + size), mod,
						Component.translatable("livingseasons.pack", size), ResourcePackActivationType.NORMAL);
			}
		});
	}

	/** How many dots a block of the game has, as 16, 32 or 64. */
	private static int around(Minecraft client) {
		int dots = client.getModelManager().getBlockModelShaper().getParticleIcon(Blocks.STONE.defaultBlockState()).contents().width();
		return dots < 24 ? 16 : dots < 48 ? 32 : 64;
	}

	static void tick(Minecraft client) {
		// A server may force a pack on its players. Loading everything twice more for that would only be in the way.
		boolean visiting = client.level != null && client.getSingleplayerServer() == null;
		if (client.getOverlay() != null || visiting || countdown-- > 0) {
			return;
		}
		countdown = CHECK_TICKS;
		int wanted = SeasonConfig.get().textureDetail;
		if (around < 0) {
			around = around(client);
			boolean byHand = client.getResourcePackRepository().getSelectedIds().stream().anyMatch(pack -> pack.startsWith(LivingSeasons.MOD_ID + ":hd"));
			if (wanted != 0 || !byHand && around > 16) {
				use(client, wanted == 0 ? around : wanted);
			}
			return;
		}
		// A pack that somebody has switched on by hand stays until the rest of the game changes.
		if (wanted == 0 && around(client) != around) {
			around = around(client);
			use(client, around);
		}
	}

	/** After the setting has been changed. */
	public static void apply(Minecraft client) {
		int wanted = SeasonConfig.get().textureDetail;
		around = around(client);
		use(client, wanted == 0 ? around : wanted);
	}

	private static void use(Minecraft client, int dots) {
		PackRepository packs = client.getResourcePackRepository();
		boolean changed = false;
		for (int size : SIZES) {
			String pack = pack(size);
			boolean on = packs.getSelectedIds().contains(pack);
			if (on && size != dots) {
				changed |= packs.removePack(pack);
			} else if (!on && size == dots) {
				changed |= packs.addPack(pack);
			}
		}
		if (changed) {
			client.options.updateResourcePacks(packs);
		}
	}

	/** For tests: how wide the picture of an item of this mod is right now. */
	public static int shown(Minecraft client) {
		return client.getModelManager().getBlockModelShaper().getParticleIcon(SeasonBlocks.ICICLE.defaultBlockState()).contents().width();
	}
}
