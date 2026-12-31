package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Setting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ObjDoubleConsumer;

/**
 * One button for slow computers. Its first two steps set the looks that cost the most to gentler values, and the third
 * gives back exactly what the player had before. Whatever the player changes by hand afterwards stays as it is.
 * It only touches what this computer shows, never the rules of the world.
 */
public final class LightMode {
	public static final int PRETTY = 0;
	public static final int BALANCED = 1;
	public static final int LIGHT = 2;
	private static final String[] NAMES = {"pretty", "balanced", "light"};
	/** The player's own value stays. */
	private static final double OWN = Double.NaN;
	/** A computer with this little memory for the game, this few cores or this short a view is likely slow. */
	private static final long LITTLE_MEMORY = 1536L * 1024L * 1024L;
	private static final int FEW_CORES = 2;
	private static final int SHORT_VIEW = 5;

	/** For each setting: its value when balanced and when light. */
	private static final Map<String, double[]> STEPS = new LinkedHashMap<>();

	static {
		STEPS.put("bushyLeaves", new double[] {OWN, 0.0});
		STEPS.put("textureDetail", new double[] {OWN, 16.0});
		STEPS.put("windowDetail", new double[] {OWN, 32.0});
		STEPS.put("footprintStyle", new double[] {OWN, 1.0});
		STEPS.put("lightsInMist", new double[] {OWN, 0.0});
		STEPS.put("particles", new double[] {0.75, 0.5});
		STEPS.put("snowfallDistance", new double[] {OWN, 10.0});
	}

	private LightMode() {
	}

	static void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> suggest(client)));
	}

	/** The step the button is at. */
	public static int step() {
		return SeasonConfig.get().lightMode;
	}

	/** Whether the settings are what the step sets, or the player has changed some of them since. */
	public static boolean isOwn() {
		SeasonConfig config = SeasonConfig.get();
		for (Setting setting : Setting.all()) {
			double[] values = STEPS.get(setting.name);
			if (values != null && setting.get(config) != wanted(setting, values)) {
				return true;
			}
		}
		return false;
	}

	/** What the button says. */
	public static Component label() {
		String name = isOwn() ? "own" : NAMES[step()];
		return Component.translatable("livingseasons.light", Component.translatable("livingseasons.light." + name));
	}

	/** Moves on to the next step. Each change goes through the screen, which knows what has to be drawn again. */
	public static void next(ObjDoubleConsumer<Setting> change) {
		SeasonConfig config = SeasonConfig.get();
		int step = step();
		if (step == PRETTY) {
			config.beforeLightMode.clear();
			for (Setting setting : Setting.all()) {
				if (STEPS.containsKey(setting.name)) {
					config.beforeLightMode.put(setting.name, setting.get(config));
				}
			}
		}
		config.lightMode = (step + 1) % NAMES.length;
		for (Setting setting : Setting.all()) {
			double[] values = STEPS.get(setting.name);
			if (values != null) {
				change.accept(setting, wanted(setting, values));
			}
		}
		if (config.lightMode == PRETTY) {
			config.beforeLightMode.clear();
		}
	}

	/** Goes to a step at once, outside of the settings screen. */
	public static void set(int step) {
		for (int i = 0; i < NAMES.length && step() != step; i++) {
			next(LightMode::changeNow);
		}
	}

	/** Changes a setting outside of the settings screen, with everything that has to follow at once. */
	public static void changeNow(Setting setting, double value) {
		Minecraft client = Minecraft.getInstance();
		if (setting.get(SeasonConfig.get()) == value) {
			return;
		}
		setting.set(SeasonConfig.get(), value);
		switch (setting.name) {
			case "windowDetail" -> {
				WindowPanes.repaint();
				Footprints.repaint();
			}
			case "textureDetail" -> TextureDetail.apply(client);
			case "bushyLeaves" -> client.levelRenderer.allChanged();
			case "footprints", "footprintStyle" -> {
				Footprints.reset();
				client.levelRenderer.allChanged();
			}
			default -> { }
		}
	}

	private static double wanted(Setting setting, double[] values) {
		SeasonConfig config = SeasonConfig.get();
		int step = config.lightMode;
		double before = config.beforeLightMode.getOrDefault(setting.name, setting.standard());
		if (step == PRETTY) {
			return config.beforeLightMode.isEmpty() ? setting.get(config) : before;
		}
		double value = values[step - 1];
		return Double.isNaN(value) ? before : value;
	}

	/** Once, on a computer that looks slow, a friendly word about the light mode instead of switching it on unasked. */
	private static void suggest(Minecraft client) {
		SeasonConfig config = SeasonConfig.get();
		if (config.lightModeSuggested || client.player == null) {
			return;
		}
		config.lightModeSuggested = true;
		SeasonConfig.save();
		if (step() == PRETTY && isSlow(client)) {
			client.player.displayClientMessage(Component.translatable("livingseasons.light.suggest", settingsKey(client)), false);
		}
	}

	private static Component settingsKey(Minecraft client) {
		for (KeyMapping key : client.options.keyMappings) {
			if (key.getName().equals("key.livingseasons.settings")) {
				return key.getTranslatedKeyMessage();
			}
		}
		return Component.literal("J");
	}

	private static boolean isSlow(Minecraft client) {
		return Runtime.getRuntime().maxMemory() < LITTLE_MEMORY || Runtime.getRuntime().availableProcessors() <= FEW_CORES
				|| client.options.renderDistance().get() <= SHORT_VIEW;
	}
}
