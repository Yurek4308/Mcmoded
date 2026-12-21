package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Season;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Setting;
import io.github.yurek4308.livingseasons.SettingsPayload;
import io.github.yurek4308.livingseasons.SkyShow;
import io.github.yurek4308.livingseasons.Weather;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Everything the mod can do, with a button for each. The first page changes the season and the weather of this moment,
 * the others hold the settings. On a server only operators can change what counts for everybody.
 */
public final class SettingsScreen extends Screen {
	private static final int HEAD = 26;
	private static final int FOOT = 28;
	private static final int TAB_WIDTH = 104;
	private static final int TAB_HEIGHT = 21;
	private static final int ROW = 24;
	private static final int CONTROL = 96;
	private static final int[] SEASON_COLORS = {0xFF6FB53C, 0xFFE0B62C, 0xFFD0641E, 0xFF7FB2E0};
	private static final int PANEL = 0xB0101820;
	private static final int LABEL = 0xFFF2F2F2;
	private static final int FAINT = 0xFFA8B4C0;
	private static final int OPERATOR = 2;
	private static final int LIGHT_WIDTH = 176;

	/** A page: the weather of now, or one page of settings. */
	private enum Tab {
		NOW("now", Items.CLOCK, null),
		SEASONS("seasons", SeasonItems.SEASON_CLOCK, Setting.Page.SEASONS),
		SNOW("snow", Items.SNOWBALL, Setting.Page.SNOW),
		DISASTERS("disasters", Items.LIGHTNING_ROD, Setting.Page.DISASTERS),
		BODY("body", SeasonItems.WARM_HAT, Setting.Page.BODY),
		LOOKS("looks", Items.OAK_LEAVES, Setting.Page.LOOKS),
		WINDOWS("windows", Items.GLASS_PANE, Setting.Page.WINDOWS),
		SOUNDS("sounds", Items.NOTE_BLOCK, Setting.Page.SOUNDS),
		WONDERS("wonders", Items.END_CRYSTAL, Setting.Page.WONDERS);

		final String id;
		final ItemStack icon;
		@Nullable
		final Setting.Page page;

		Tab(String id, Item icon, @Nullable Setting.Page page) {
			this.id = id;
			this.icon = new ItemStack(icon);
			this.page = page;
		}

		Component title() {
			return Component.translatable("livingseasons.settings.tab." + id);
		}
	}

	/** One line of a page: a label, or nothing, and what belongs to it. The controls know their place in the line. */
	private record Row(@Nullable Component label, boolean heading, @Nullable Component about, List<AbstractWidget> controls, int height) {
	}

	/** The page that was open last. */
	private static Tab tab = Tab.NOW;
	private static Weather.Severity severity = Weather.Severity.MODERATE;

	@Nullable
	private final Screen parent;
	private final List<Row> rows = new ArrayList<>();
	private double scroll;
	private int contentHeight;
	private boolean dragging;
	private boolean changedWorld;
	private boolean changedLooks;
	private boolean changedTextures;
	@Nullable
	private Button lightButton;

	public SettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("livingseasons.settings"));
		this.parent = parent;
	}

	/** Opens a page by its number. Used by the automatic pictures. */
	public static SettingsScreen at(int page) {
		tab = Tab.values()[Math.floorMod(page, Tab.values().length)];
		return new SettingsScreen(null);
	}

	// Building ---------------------------------------------------------------------------------------

	@Override
	protected void init() {
		int y = HEAD + 4;
		int tabHeight = Math.min(TAB_HEIGHT, (height - HEAD - 8) / Tab.values().length);
		for (Tab each : Tab.values()) {
			addRenderableWidget(new TabButton(4, y, TAB_WIDTH - 4, tabHeight - 1, each));
			y += tabHeight;
		}
		int right = width - 6;
		// For slow computers, on every page. It only changes what this computer shows.
		lightButton = addRenderableWidget(Button.builder(LightMode.label(), button -> {
			LightMode.next(this::change);
			rebuildWidgets();
		}).bounds(right - LIGHT_WIDTH, 3, LIGHT_WIDTH, 20).tooltip(Tooltip.create(Component.translatable("livingseasons.light.about"))).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(right - 90, height - FOOT + 5, 90, 20).build());
		if (tab.page != null) {
			addRenderableWidget(Button.builder(Component.translatable("livingseasons.settings.reset"), button -> resetPage())
					.bounds(listLeft(), height - FOOT + 5, 110, 20).build());
		}
		rows.clear();
		if (tab == Tab.NOW) {
			now();
		} else {
			settings();
		}
		contentHeight = rows.stream().mapToInt(Row::height).sum();
		for (Row row : rows) {
			for (AbstractWidget control : row.controls) {
				addWidget(control);
			}
		}
		place();
	}

	private int listLeft() {
		return TAB_WIDTH + 8;
	}

	private int listRight() {
		return width - 14;
	}

	private int listTop() {
		return HEAD + 4;
	}

	private int listBottom() {
		return height - FOOT;
	}

	private boolean isInGame() {
		return minecraft != null && minecraft.player != null && minecraft.level != null;
	}

	/** In a world of one's own everything may be changed, on a server only by operators. */
	private boolean mayChangeWorld() {
		return !isInGame() || minecraft.getSingleplayerServer() != null || minecraft.player.hasPermissions(OPERATOR);
	}

	private boolean mayCommand() {
		return isInGame() && SeasonClock.isRunning() && minecraft.player.hasPermissions(OPERATOR);
	}

	private void heading(String key) {
		rows.add(new Row(Component.translatable(key), true, null, List.of(), 16));
	}

	/** Buttons side by side, as many in a line as there is room for. */
	private void buttons(int least, List<Button.Builder> builders, BooleanSupplier usable) {
		int space = listRight() - listLeft();
		int columns = Math.max(1, Math.min(builders.size(), space / least));
		int wide = space / columns;
		for (int i = 0; i < builders.size(); i += columns) {
			List<AbstractWidget> line = new ArrayList<>();
			for (int n = i; n < Math.min(i + columns, builders.size()); n++) {
				Button button = builders.get(n).bounds(listLeft() + (n - i) * wide, 0, wide - 3, 20).build();
				button.active = usable.getAsBoolean();
				line.add(button);
			}
			rows.add(new Row(null, false, null, line, 22));
		}
	}

	private void now() {
		if (!mayCommand()) {
			rows.add(new Row(Component.translatable(isInGame() ? "livingseasons.settings.need_cheats" : "livingseasons.settings.need_world"), true, null, List.of(), 40));
		}
		heading("livingseasons.settings.season");
		List<Button.Builder> seasons = new ArrayList<>();
		for (Season season : Season.values()) {
			seasons.add(Button.builder(season.displayName(), button -> command("season set " + season.id)));
		}
		buttons(66, seasons, this::mayCommand);
		heading("livingseasons.settings.weather");
		List<Button.Builder> strengths = new ArrayList<>();
		for (Weather.Severity each : Weather.Severity.values()) {
			Component name = Component.translatable("livingseasons.severity." + each.id);
			strengths.add(Button.builder(each == severity ? Component.literal("» ").append(name).append(" «") : name, button -> {
				severity = each;
				rebuildWidgets();
			}));
		}
		buttons(70, strengths, () -> true);
		List<Button.Builder> kinds = new ArrayList<>();
		for (Weather weather : Weather.values()) {
			kinds.add(Button.builder(Component.translatable("livingseasons.settings.weather." + weather.id),
					button -> command("season weather " + weather.id + " " + severity.id + " 8")));
		}
		buttons(92, kinds, this::mayCommand);
		heading("livingseasons.settings.sky");
		List<Button.Builder> shows = new ArrayList<>();
		for (SkyShow show : SkyShow.values()) {
			shows.add(Button.builder(Component.translatable("livingseasons.sky." + show.id), button -> command("season sky " + show.id)));
		}
		buttons(92, shows, this::mayCommand);
		heading("livingseasons.settings.tab.wonders");
		List<Button.Builder> wonders = new ArrayList<>();
		for (String wonder : new String[] {"event eclipse", "event meteor", "event ball_lightning", "nether ash_storm", "end star_storm"}) {
			wonders.add(Button.builder(Component.translatable("livingseasons.settings.wonder." + wonder.substring(wonder.indexOf(' ') + 1)), button -> command("season " + wonder)));
		}
		buttons(92, wonders, this::mayCommand);
		heading("livingseasons.settings.time");
		List<Button.Builder> times = new ArrayList<>();
		for (String time : new String[] {"day", "noon", "night", "midnight"}) {
			times.add(Button.builder(Component.translatable("livingseasons.settings.time." + time), button -> command("time set " + time)));
		}
		buttons(66, times, this::mayCommand);
	}

	private void command(String text) {
		if (mayCommand()) {
			minecraft.player.connection.sendCommand(text);
		}
	}

	private void settings() {
		for (Setting setting : Setting.all()) {
			if (setting.page != tab.page) {
				continue;
			}
			String key = "livingseasons.setting." + setting.name;
			Component name = Component.translatable(key);
			boolean allowed = !setting.world || mayChangeWorld();
			AbstractWidget control;
			if (setting.isToggle()) {
				control = new Switch(listRight() - 34, 0, name, setting.get(SeasonConfig.get()) > 0.5, on -> change(setting, on ? 1.0 : 0.0));
			} else if (setting.choices != null) {
				control = Button.builder(choice(setting), button -> {
					int at = 0;
					for (int i = 0; i < setting.choices.length; i++) {
						at = setting.choices[i] == (int) setting.get(SeasonConfig.get()) ? i : at;
					}
					change(setting, setting.choices[(at + 1) % setting.choices.length]);
					button.setMessage(choice(setting));
				}).bounds(listRight() - CONTROL, 0, CONTROL, 18).build();
			} else {
				control = new Slider(listRight() - CONTROL, 0, setting);
			}
			control.active = allowed;
			MutableComponent about = Component.translatable(key + ".about");
			if (!allowed) {
				about.append("\n\n").append(Component.translatable("livingseasons.settings.need_operator"));
			}
			rows.add(new Row(name, false, about, List.of(control), ROW));
		}
	}

	private static Component choice(Setting setting) {
		int value = (int) setting.get(SeasonConfig.get());
		if (setting.name.equals("footprintStyle")) {
			return Component.translatable("livingseasons.settings.prints." + value);
		}
		if (setting.name.equals("thirst")) {
			return Component.translatable("livingseasons.settings.thirst." + value);
		}
		if (setting.name.equals("textureDetail") && value > 0) {
			return Component.translatable("livingseasons.settings.times", value);
		}
		return value == 0 ? Component.translatable("livingseasons.settings.auto") : Component.translatable("livingseasons.settings.dots", value);
	}

	private void change(Setting setting, double value) {
		if (setting.get(SeasonConfig.get()) == value) {
			return;
		}
		setting.set(SeasonConfig.get(), value);
		changedWorld |= setting.world;
		if (lightButton != null) {
			lightButton.setMessage(LightMode.label());
		}
		switch (setting.name) {
			case "windowDetail" -> {
				WindowPanes.repaint();
				Footprints.repaint();
			}
			case "textureDetail" -> changedTextures = true;
			case "bushyLeaves" -> changedLooks = true;
			case "footprints", "footprintStyle" -> {
				Footprints.reset();
				changedLooks = true;
			}
			default -> { }
		}
	}

	private void resetPage() {
		for (Setting setting : Setting.all()) {
			if (setting.page == tab.page && (!setting.world || mayChangeWorld())) {
				change(setting, setting.standard());
			}
		}
		rebuildWidgets();
	}

	/** Writes everything down. Called when the screen closes and when the game takes it away. */
	@Override
	public void removed() {
		if (changedWorld && isInGame()) {
			IntegratedServer server = minecraft.getSingleplayerServer();
			if (server != null) {
				server.execute(() -> SettingsPayload.tellAll(server));
			} else if (ClientPlayNetworking.canSend(SettingsPayload.TYPE)) {
				ClientPlayNetworking.send(SettingsPayload.of(SeasonConfig.get()));
			}
		}
		changedWorld = false;
		SeasonConfig.save();
		if (changedLooks && isInGame()) {
			minecraft.levelRenderer.allChanged();
		}
		changedLooks = false;
		if (changedTextures) {
			changedTextures = false;
			// The screen has to be gone first, because this loads all pictures again.
			Minecraft client = Minecraft.getInstance();
			client.execute(() -> TextureDetail.apply(client));
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		// The weather should go on while one picks it.
		return tab != Tab.NOW;
	}

	// Scrolling --------------------------------------------------------------------------------------

	private int scrollRange() {
		return Math.max(0, contentHeight - (listBottom() - listTop()));
	}

	private void place() {
		scroll = Mth.clamp(scroll, 0.0, scrollRange());
		int y = listTop() - (int) scroll;
		for (Row row : rows) {
			for (AbstractWidget control : row.controls) {
				control.setY(y + (row.height - control.getHeight()) / 2);
				// What has been scrolled away must not catch clicks.
				int middle = control.getY() + control.getHeight() / 2;
				control.visible = middle > listTop() && middle < listBottom();
			}
			y += row.height;
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double lines) {
		scroll -= lines * 18.0;
		place();
		return true;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (scrollRange() > 0 && mouseX >= width - 11 && mouseY >= listTop() && mouseY < listBottom()) {
			dragging = true;
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		if (dragging) {
			scroll += dy * contentHeight / Math.max(1, listBottom() - listTop());
			place();
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dx, dy);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		dragging = false;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	// Drawing ----------------------------------------------------------------------------------------

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (tab != Tab.NOW || !isInGame()) {
			super.renderBackground(graphics, mouseX, mouseY, partialTick);
		}
		graphics.fill(0, 0, width, HEAD, 0xC0101820);
		for (int i = 0; i < SEASON_COLORS.length; i++) {
			graphics.fill(width * i / 4, HEAD - 2, width * (i + 1) / 4, HEAD, SEASON_COLORS[i]);
		}
		graphics.fill(listLeft() - 4, HEAD, width, height, PANEL);
		graphics.fill(0, HEAD, listLeft() - 4, height, 0x80101820);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawString(font, title, 8, 8, 0xFFFFFFFF);
		if (isInGame() && SeasonClock.isRunning()) {
			Component now = Component.empty().append(SeasonClock.phase().displayName()).append(", ")
					.append(SeasonClock.weather().describe(SeasonClock.severity()));
			int room = width - LIGHT_WIDTH - 14;
			if (font.width(now) + font.width(title) + 24 < room) {
				graphics.drawString(font, now, room - 8 - font.width(now), 8, FAINT);
			}
		}
		int top = listTop();
		int bottom = listBottom();
		graphics.enableScissor(0, top, width, bottom);
		int y = top - (int) scroll;
		for (Row row : rows) {
			if (y + row.height > top && y < bottom) {
				draw(graphics, row, y, mouseX, mouseY, partialTick);
			}
			y += row.height;
		}
		graphics.disableScissor();
		if (scrollRange() > 0) {
			int track = bottom - top;
			int length = Math.max(16, track * track / contentHeight);
			int at = top + (int) ((track - length) * scroll / scrollRange());
			graphics.fill(width - 8, top, width - 4, bottom, 0x40000000);
			graphics.fill(width - 8, at, width - 4, at + length, dragging ? 0xFFE8EEF4 : 0xFF93A3B2);
		}
	}

	private void draw(GuiGraphics graphics, Row row, int y, int mouseX, int mouseY, float partialTick) {
		if (row.label != null) {
			boolean touched = !row.heading && mouseY >= Math.max(y, listTop()) && mouseY < Math.min(y + row.height, listBottom()) && mouseX >= listLeft();
			if (touched) {
				graphics.fill(listLeft() - 2, y + 1, listRight() + 2, y + row.height - 1, 0x28FFFFFF);
				if (row.about != null) {
					setTooltipForNextRenderPass(row.about);
				}
			}
			int space = row.heading ? listRight() - listLeft() : row.controls.getFirst().getX() - listLeft() - 8;
			List<FormattedCharSequence> lines = font.split(row.label, space);
			int count = Math.min(lines.size(), Math.max(1, row.height / 10));
			int line = y + (row.height - count * 10) / 2 + 1 + (row.heading ? 2 : 0);
			int color = row.heading ? 0xFFFFD27A : row.controls.getFirst().active ? LABEL : FAINT;
			for (int i = 0; i < count; i++) {
				graphics.drawString(font, lines.get(i), listLeft(), line + i * 10, color);
			}
		}
		for (AbstractWidget control : row.controls) {
			if (control.visible) {
				control.render(graphics, mouseX, mouseY, partialTick);
			}
		}
	}

	// Controls ---------------------------------------------------------------------------------------

	private final class TabButton extends AbstractWidget {
		private final Tab shows;

		TabButton(int x, int y, int width, int height, Tab shows) {
			super(x, y, width, height, shows.title());
			this.shows = shows;
		}

		@Override
		public void onClick(double mouseX, double mouseY) {
			tab = shows;
			scroll = 0.0;
			rebuildWidgets();
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			boolean open = tab == shows;
			graphics.fill(getX(), getY(), getX() + width, getY() + height, open ? 0xE0405468 : isHoveredOrFocused() ? 0xA0344452 : 0x60202C36);
			if (open) {
				graphics.fill(getX(), getY(), getX() + 2, getY() + height, 0xFFFFD27A);
			}
			graphics.renderItem(shows.icon, getX() + 4, getY() + (height - 16) / 2);
			graphics.drawString(Minecraft.getInstance().font, getMessage(), getX() + 23, getY() + (height - 8) / 2, open ? 0xFFFFFFFF : 0xFFD0D8E0);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			output.add(NarratedElementType.TITLE, getMessage());
		}
	}

	/** Green and to the right for on, dark and to the left for off. */
	private static final class Switch extends AbstractWidget {
		private final Consumer<Boolean> changed;
		private boolean on;
		private float knob;

		Switch(int x, int y, Component name, boolean on, Consumer<Boolean> changed) {
			super(x, y, 34, 16, name);
			this.on = on;
			this.changed = changed;
			knob = on ? 1.0F : 0.0F;
		}

		@Override
		public void onClick(double mouseX, double mouseY) {
			on = !on;
			changed.accept(on);
		}

		@Override
		public boolean keyPressed(int key, int scan, int modifiers) {
			if (active && visible && (key == 257 || key == 32 || key == 335)) {
				playDownSound(Minecraft.getInstance().getSoundManager());
				onClick(0.0, 0.0);
				return true;
			}
			return false;
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			knob = Mth.approach(knob, on ? 1.0F : 0.0F, 0.35F * Math.max(0.2F, Minecraft.getInstance().getTimer().getRealtimeDeltaTicks()));
			int x = getX();
			int y = getY();
			int edge = isHoveredOrFocused() && active ? 0xFFFFFFFF : 0xFF0A0E12;
			graphics.fill(x + 1, y, x + width - 1, y + height, edge);
			graphics.fill(x, y + 1, x + width, y + height - 1, edge);
			graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, !active ? 0xFF3C444C : on ? 0xFF4E9A3A : 0xFF55606A);
			graphics.fill(x + 1, y + 1, x + width - 1, y + 4, 0x30FFFFFF);
			int at = x + 2 + Math.round(knob * (width - 18));
			graphics.fill(at, y + 2, at + 14, y + height - 2, active ? 0xFFF4F6F8 : 0xFF8A949E);
			graphics.fill(at, y + height - 4, at + 14, y + height - 2, 0x40000000);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			output.add(NarratedElementType.TITLE, CommonComponents.optionStatus(getMessage(), on));
		}
	}

	private final class Slider extends AbstractSliderButton {
		private final Setting setting;

		Slider(int x, int y, Setting setting) {
			super(x, y, CONTROL, 18, Component.empty(), Mth.clamp((setting.get(SeasonConfig.get()) - setting.least) / (setting.most - setting.least), 0.0, 1.0));
			this.setting = setting;
			updateMessage();
		}

		private double chosen() {
			return setting.least + Math.round(value * (setting.most - setting.least) / setting.step) * setting.step;
		}

		@Override
		protected void updateMessage() {
			double chosen = chosen();
			setMessage(switch (setting.name) {
				case "daysPerSeason" -> Component.translatable("livingseasons.settings.days", (int) chosen);
				case "wildfireSize", "maxSnowLayers" -> Component.literal(String.valueOf((int) chosen));
				default -> Component.literal(Math.round(chosen * 100.0) + "%");
			});
		}

		@Override
		protected void applyValue() {
			change(setting, chosen());
		}
	}

}
