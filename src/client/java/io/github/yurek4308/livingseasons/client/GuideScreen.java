package io.github.yurek4308.livingseasons.client;

import com.google.gson.JsonObject;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.GuideBook;
import io.github.yurek4308.livingseasons.GuideContents;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The open Book of Seasons: parchment in a leather cover with a ribbon, two pages side by side where there is room and
 * one where there is not. Pages turn with the wheel, the arrow keys and the buttons; links lead to other pages and the
 * way back is remembered; typing searches all pages in Ukrainian and English. It opens where it was closed.
 */
public final class GuideScreen extends Screen {
	static final String FRONT = "front";
	static final String CONTENTS = "contents";
	private static final String RESULTS = "results";
	private static final int MOST_WIDE = 440;
	private static final int MOST_HIGH = 270;
	/** A single page is easier to read when it is not too wide. */
	private static final int MOST_WIDE_SINGLE = 300;
	private static final int COVER = 6;
	private static final int PAD = 10;
	private static final int SPINE_PAD = 12;
	private static final int TOP = 9;
	private static final int FOOT = 21;
	/** Narrower than this, a page holds too few words, and the book shows one page at a time. */
	private static final int TWO_PAGES = 100;
	private static final int TAB = 22;
	private static final int MOST_SUGGESTIONS = 5;
	private static final int PARCHMENT = 0xFFF3E6C4;
	private static final int[] TAB_COLORS = {0xFF5F8F3A, 0xFFC0882E, 0xFFB0502A, 0xFF4E7FB0, 0xFF7A5A9A, 0xFF3F8F86, 0xFF9A6A3E, 0xFF8F3F5A};

	/** Where the book was left open. */
	private static String lastPlace = FRONT;

	@Nullable
	private final Screen parent;
	private final List<GuideContents.Chapter> chapters;
	/** Everything that can be searched on a page, in every language, by page. */
	private final Map<String, String> haystacks = new HashMap<>();
	private final Map<String, GuideContents.Page> pages = new HashMap<>();
	private final Map<String, GuideContents.Chapter> chapterOf = new HashMap<>();
	private final Deque<String> history = new ArrayDeque<>();
	private GuideLayout book;
	@Nullable
	private GuideLayout found;
	private int shown;
	private int foundShown;
	private String query = "";
	private EditBox search;
	private Arrow previous;
	private Arrow next;
	private int left;
	private int top;
	private int bookWidth;
	private int bookHeight;
	private int sides;
	private int pageWidth;
	private int textWidth;
	private int textHeight;
	private boolean tabs;
	@Nullable
	private ItemStack hovered;

	public GuideScreen(@Nullable Screen parent) {
		super(Component.translatable("item.livingseasons.guide"));
		this.parent = parent;
		String language = Minecraft.getInstance().getLanguageManager().getSelected();
		chapters = load(language).stream().filter(chapter -> chapter.pages().stream().anyMatch(page -> !page.blocks().isEmpty())).toList();
		for (GuideContents.Chapter chapter : chapters) {
			for (GuideContents.Page page : chapter.pages()) {
				pages.put(page.id(), page);
				chapterOf.put(page.id(), chapter);
			}
		}
		for (String code : new LinkedHashSet<>(List.of(language, GuideContents.FALLBACK, "uk_ua"))) {
			index(code.equals(language) ? chapters : load(code));
		}
	}

	/** Opens the book at a page or chapter, for links from elsewhere and for the pictures of the mod. */
	public static GuideScreen at(String place) {
		lastPlace = place;
		return new GuideScreen(null);
	}

	/** Opens the book with something typed into the search. */
	public static GuideScreen searching(String words) {
		GuideScreen screen = new GuideScreen(null);
		screen.query = words;
		return screen;
	}

	/** The chapters in this language, with English for those that have not been translated yet. */
	private static List<GuideContents.Chapter> load(String language) {
		Map<String, GuideContents.Chapter> byId = new LinkedHashMap<>();
		for (String code : language.equals(GuideContents.FALLBACK) ? List.of(language) : List.of(GuideContents.FALLBACK, language)) {
			Map<ResourceLocation, Resource> found = Minecraft.getInstance().getResourceManager()
					.listResources(GuideContents.FOLDER + "/" + code, path -> path.getPath().endsWith(".json"));
			found.forEach((location, resource) -> {
				try (Reader reader = resource.openAsReader()) {
					GuideContents.Chapter chapter = GuideContents.read(reader);
					byId.put(chapter.id(), chapter);
				} catch (IOException | RuntimeException e) {
					LivingSeasons.LOGGER.warn("The Book of Seasons cannot read {}: {}", location, e.getMessage());
				}
			});
		}
		return byId.values().stream().sorted(Comparator.comparingInt(GuideContents.Chapter::order).thenComparing(GuideContents.Chapter::id)).toList();
	}

	private void index(List<GuideContents.Chapter> language) {
		for (GuideContents.Chapter chapter : language) {
			for (GuideContents.Page page : chapter.pages()) {
				StringBuilder text = new StringBuilder(page.title()).append(' ').append(chapter.title());
				GuideContents.texts(page).forEach(each -> text.append(' ').append(GuideLayout.plain(each)));
				for (String item : GuideContents.items(page)) {
					ItemStack stack = GuideLayout.stack(item);
					text.append(' ').append(item.replace('_', ' ')).append(' ').append(stack.isEmpty() ? "" : stack.getHoverName().getString());
				}
				GuideContents.recipes(page).forEach(recipe -> text.append(' ').append(recipe.replace('_', ' ')));
				haystacks.merge(page.id(), text.toString().toLowerCase(Locale.ROOT), (before, more) -> before + ' ' + more);
			}
		}
	}

	// Building ---------------------------------------------------------------------------------------

	@Override
	protected void init() {
		String place = book != null && shown < book.columns.size() ? book.columns.get(shown).place : lastPlace;
		measure();
		book = layOut();
		shown = align(book.places.getOrDefault(place, 0));
		int foot = top + bookHeight - COVER - FOOT + 4;
		int firstX = left + COVER;
		int lastX = left + COVER + (sides - 1) * pageWidth;
		previous = addRenderableWidget(new Arrow(firstX + PAD - 3, foot, false, () -> turn(-1)));
		next = addRenderableWidget(new Arrow(lastX + pageWidth - PAD - 20, foot, true, () -> turn(1)));
		int buttons = sides == 2 ? lastX + SPINE_PAD : lastX + pageWidth - PAD - 20 - 36;
		addRenderableWidget(new Corner(buttons, foot - 1, new ItemStack(GuideBook.GUIDE), Component.translatable("livingseasons.guide.contents"),
				() -> go(CONTENTS)));
		addRenderableWidget(new Corner(buttons + 17, foot - 1, new ItemStack(Items.ARROW), Component.translatable("livingseasons.guide.back"), this::back));
		int searchLeft = firstX + PAD + 24;
		int searchRight = sides == 2 ? firstX + pageWidth - SPINE_PAD : buttons - 6;
		search = new EditBox(font, searchLeft + 3, foot + 3, searchRight - searchLeft - 6, 10, Component.translatable("livingseasons.guide.search"));
		search.setBordered(false);
		search.setTextColor(GuideLayout.INK & 0xFFFFFF);
		search.setMaxLength(40);
		search.setValue(query);
		search.setResponder(this::find);
		addRenderableWidget(search);
		find(query);
		update();
	}

	/** How big the book can be. Two pages if each still holds enough words, room for bookmarks if there is any. */
	private void measure() {
		tabs = true;
		int wide = Math.min(width - 16 - TAB, MOST_WIDE);
		if (text(wide, 2) < TWO_PAGES) {
			tabs = false;
			wide = Math.min(width - 16, MOST_WIDE);
		}
		sides = text(wide, 2) >= TWO_PAGES ? 2 : 1;
		if (sides == 1) {
			tabs = width - 16 - TAB >= 160;
			wide = Math.min(width - 16 - (tabs ? TAB : 0), MOST_WIDE_SINGLE);
		}
		bookWidth = wide;
		bookHeight = Math.min(height - 10, MOST_HIGH);
		left = (width - wide - (tabs ? TAB : 0)) / 2;
		top = (height - bookHeight) / 2;
		pageWidth = (wide - 2 * COVER) / sides;
		textWidth = text(wide, sides);
		textHeight = bookHeight - 2 * COVER - TOP - FOOT;
	}

	private static int text(int wide, int sides) {
		return (wide - 2 * COVER) / sides - PAD - (sides == 2 ? SPINE_PAD : PAD);
	}

	private GuideLayout layOut() {
		GuideLayout layout = new GuideLayout(font, textWidth, textHeight);
		front(layout);
		layout.begin(CONTENTS);
		layout.add(new GuideLayout.Heading(font, new ItemStack(GuideBook.GUIDE), Component.translatable("livingseasons.guide.contents"), textWidth));
		for (GuideContents.Chapter chapter : chapters) {
			layout.add(new GuideLayout.Entry(GuideLayout.stack(chapter.icon()), Component.literal(chapter.title()), GuideContents.CHAPTER + chapter.id(), null));
		}
		for (GuideContents.Chapter chapter : chapters) {
			layout.begin(GuideContents.CHAPTER + chapter.id());
			layout.add(new GuideLayout.Big(Component.literal(chapter.title()), 1.6F));
			layout.items(List.of(GuideLayout.stack(chapter.icon())));
			layout.add(new GuideLayout.Gap(4));
			for (GuideContents.Page page : chapter.pages()) {
				if (!page.blocks().isEmpty()) {
					layout.add(new GuideLayout.Entry(GuideLayout.stack(page.icon()), Component.literal(page.title()), page.id(), null));
				}
			}
			for (GuideContents.Page page : chapter.pages()) {
				if (page.blocks().isEmpty()) {
					continue;
				}
				layout.begin(page.id());
				layout.add(new GuideLayout.Heading(font, GuideLayout.stack(page.icon()), Component.literal(page.title()), textWidth));
				for (JsonObject block : page.blocks()) {
					layout.block(block);
				}
			}
		}
		return layout;
	}

	/** The first page: the title, the time of the year, the weather outside and what is worth doing now. */
	private void front(GuideLayout layout) {
		layout.begin(FRONT);
		layout.add(new GuideLayout.Big(title, 1.8F));
		layout.centered(Component.literal("Living Seasons").withStyle(style -> style.withItalic(true).withColor(GuideLayout.FADED)));
		layout.add(new GuideLayout.Gap(3));
		layout.items(List.of(new ItemStack(SeasonBlocks.SNOWDROP_ITEM), new ItemStack(SeasonBlocks.FIREFLY_JARS.get(0)),
				new ItemStack(SeasonBlocks.LEAF_PILE_ITEM), new ItemStack(Items.SNOWBALL)));
		Minecraft client = Minecraft.getInstance();
		if (SeasonClock.isRunning() && client.player != null && client.level != null) {
			Phase phase = SeasonClock.phase();
			layout.text(Component.translatable("livingseasons.guide.now", phase.displayName()).withStyle(style -> style.withBold(true).withColor(GuideLayout.TITLE)), 0, false);
			int degrees = Math.round(Climate.temperature(client.level, client.player.blockPosition()));
			layout.text(Component.translatable("livingseasons.guide.outside", degrees,
					Component.translatable("livingseasons.settings.weather." + SeasonClock.weather().id)).withColor(GuideLayout.INK & 0xFFFFFF), 0, false);
			List<GuideContents.Page> fitting = new ArrayList<>();
			for (GuideContents.Chapter chapter : chapters) {
				chapter.pages().stream().filter(page -> !page.blocks().isEmpty() && page.phases().contains(phase.id)).forEach(fitting::add);
			}
			if (!fitting.isEmpty() && layout.fits(4 + 2 * GuideLayout.LINE + 18)) {
				layout.add(new GuideLayout.Gap(4));
				layout.text(Component.translatable("livingseasons.guide.worth").withColor(GuideLayout.INK & 0xFFFFFF), 0, false);
				for (GuideContents.Page page : fitting.subList(0, Math.min(MOST_SUGGESTIONS, fitting.size()))) {
					GuideLayout.Entry entry = new GuideLayout.Entry(GuideLayout.stack(page.icon()), Component.literal(page.title()), page.id(), null);
					if (layout.fits(entry.height())) {
						layout.add(entry);
					}
				}
			}
		}
		Component how = Component.translatable("livingseasons.guide.how", GuideLayout.key("key.livingseasons.guide"))
				.withStyle(style -> style.withItalic(true).withColor(GuideLayout.FADED));
		if (layout.fits(4 + font.split(how, textWidth).size() * GuideLayout.LINE)) {
			layout.add(new GuideLayout.Gap(4));
			layout.text(how, 0, false);
		}
	}

	/** The pages that have every word that was typed, those with the words in their titles first. */
	private void find(String typed) {
		query = typed.trim();
		if (query.isEmpty()) {
			found = null;
			update();
			return;
		}
		String[] words = query.toLowerCase(Locale.ROOT).split("\\s+");
		List<GuideContents.Page> hits = new ArrayList<>();
		for (GuideContents.Chapter chapter : chapters) {
			for (GuideContents.Page page : chapter.pages()) {
				String haystack = haystacks.getOrDefault(page.id(), "");
				boolean all = !page.blocks().isEmpty();
				for (String word : words) {
					all &= haystack.contains(word);
				}
				if (all) {
					hits.add(page);
				}
			}
		}
		hits.sort(Comparator.comparing(page -> !page.title().toLowerCase(Locale.ROOT).contains(words[0])));
		found = new GuideLayout(font, textWidth, textHeight);
		found.begin(RESULTS);
		found.add(new GuideLayout.Heading(font, new ItemStack(Items.SPYGLASS), hits.isEmpty() ? Component.translatable("livingseasons.guide.nothing")
				: Component.translatable("livingseasons.guide.found", hits.size()), textWidth));
		for (GuideContents.Page page : hits) {
			found.add(new GuideLayout.Entry(GuideLayout.stack(page.icon()), Component.literal(page.title()), page.id(),
					Component.literal(chapterOf.get(page.id()).title())));
		}
		if (hits.isEmpty()) {
			found.text(Component.translatable("livingseasons.guide.try").withColor(GuideLayout.FADED & 0xFFFFFF), 0, false);
		}
		foundShown = 0;
		update();
	}

	// Turning pages ----------------------------------------------------------------------------------

	private GuideLayout layout() {
		return found != null ? found : book;
	}

	private int first() {
		return found != null ? foundShown : shown;
	}

	private int align(int column) {
		return column - column % sides;
	}

	private void turn(int direction) {
		int last = align(Math.max(0, layout().columns.size() - 1));
		int to = Mth.clamp(first() + direction * sides, 0, last);
		if (to == first()) {
			return;
		}
		if (found != null) {
			foundShown = to;
		} else {
			shown = to;
		}
		pageSound();
		update();
	}

	/** Follows a link to a page or chapter, and remembers the way back. */
	void go(String place) {
		Integer column = book.places.get(place);
		if (column == null) {
			return;
		}
		history.push(book.columns.get(shown).place);
		if (found != null) {
			search.setValue("");
		}
		shown = align(column);
		pageSound();
		update();
	}

	private void back() {
		if (found != null) {
			search.setValue("");
			return;
		}
		if (!history.isEmpty()) {
			shown = align(book.places.getOrDefault(history.pop(), 0));
			pageSound();
			update();
		}
	}

	private void update() {
		if (previous == null) {
			return;
		}
		previous.visible = first() > 0;
		next.visible = first() + sides < layout().columns.size();
		if (book != null && shown < book.columns.size()) {
			lastPlace = book.columns.get(shown).place;
		}
	}

	private void pageSound() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
	}

	// Drawing ----------------------------------------------------------------------------------------

	Font font() {
		return font;
	}

	/** An item under the mouse, whose name shows once the page is drawn. */
	void hover(ItemStack stack) {
		hovered = stack;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.renderBackground(graphics, mouseX, mouseY, partialTick);
		drawTabs(graphics, mouseX, mouseY);
		drawCover(graphics);
		drawPages(graphics);
		drawRibbon(graphics);
		int foot = top + bookHeight - COVER - FOOT + 4;
		graphics.fill(search.getX() - 3, foot, search.getX() + search.getWidth() + 3, foot + 13, 0x30603A10);
		graphics.fill(search.getX() - 3, foot + 12, search.getX() + search.getWidth() + 3, foot + 13, 0x60603A10);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		hovered = null;
		GuideLayout layout = layout();
		for (int side = 0; side < sides; side++) {
			int column = first() + side;
			if (column >= layout.columns.size()) {
				break;
			}
			GuideLayout.Column page = layout.columns.get(column);
			int x = textLeft(side);
			for (int i = 0; i < page.pieces.size(); i++) {
				page.pieces.get(i).render(graphics, this, x, textTop() + page.tops.get(i), textWidth, mouseX, mouseY);
			}
		}
		if (sides == 2) {
			Component number = Component.literal(Math.min(first() + 2, layout.columns.size()) + " / " + layout.columns.size());
			int foot = top + bookHeight - COVER - FOOT + 7;
			int middle = (left + COVER + pageWidth + SPINE_PAD + 34 + next.getX()) / 2;
			graphics.drawString(font, number, middle - font.width(number) / 2, foot, GuideLayout.FADED, false);
		}
		if (search.getValue().isEmpty() && !search.isFocused()) {
			graphics.drawString(font, Component.translatable("livingseasons.guide.search").withStyle(ChatFormatting.ITALIC), search.getX(), search.getY(),
					GuideLayout.FADED, false);
		}
		GuideContents.Chapter tab = tabAt(mouseX, mouseY);
		if (hovered != null) {
			graphics.renderTooltip(font, hovered, mouseX, mouseY);
		} else if (tab != null) {
			graphics.renderTooltip(font, Component.literal(tab.title()), mouseX, mouseY);
		}
	}

	private int textLeft(int side) {
		return left + COVER + side * pageWidth + (side == 1 ? SPINE_PAD : PAD);
	}

	private int textTop() {
		return top + COVER + TOP;
	}

	private void drawCover(GuiGraphics graphics) {
		int x0 = left;
		int y0 = top;
		int x1 = left + bookWidth;
		int y1 = top + bookHeight;
		graphics.fill(x0 + 3, y0 + 4, x1 + 4, y1 + 5, 0x55000000);
		graphics.fill(x0, y0, x1, y1, 0xFF2E1C10);
		graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF6A4128);
		graphics.fillGradient(x0 + 1, y0 + 1, x1 - 1, y0 + COVER, 0xFF8A5A36, 0xFF6A4128);
		graphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, 0xFF4E2E1A);
		for (int x = x0 + 4; x < x1 - 4; x += 4) {
			graphics.fill(x, y0 + 2, x + 2, y0 + 3, 0xFFC9A46A);
			graphics.fill(x, y1 - 3, x + 2, y1 - 2, 0xFFB08A56);
		}
		for (int y = y0 + 4; y < y1 - 4; y += 4) {
			graphics.fill(x0 + 2, y, x0 + 3, y + 2, 0xFFB08A56);
			graphics.fill(x1 - 3, y, x1 - 2, y + 2, 0xFFB08A56);
		}
		for (int i = 0; i < 5; i++) {
			int color = i == 0 ? 0xFFE8C46A : 0xFFC0943E;
			graphics.fill(x0, y0 + i, x0 + 5 - i, y0 + i + 1, color);
			graphics.fill(x1 - 5 + i, y0 + i, x1, y0 + i + 1, color);
			graphics.fill(x0, y1 - 1 - i, x0 + 5 - i, y1 - i, color);
			graphics.fill(x1 - 5 + i, y1 - 1 - i, x1, y1 - i, color);
		}
	}

	private void drawPages(GuiGraphics graphics) {
		int x0 = left + COVER;
		int y0 = top + COVER - 1;
		int x1 = left + bookWidth - COVER;
		int y1 = top + bookHeight - COVER + 1;
		// The edges of the leaves below, then the open leaf.
		graphics.fill(x0, y0 + 1, x1, y1, 0xFFCDBB92);
		graphics.fill(x0, y1 - 2, x1, y1 - 1, 0xFFE4D5B0);
		graphics.fill(x0 + 1, y0, x1 - 1, y1 - 3, PARCHMENT);
		RandomSource spots = RandomSource.create(7L);
		for (int i = 0; i < 26; i++) {
			int x = x0 + 4 + spots.nextInt(Math.max(1, x1 - x0 - 16));
			int y = y0 + 4 + spots.nextInt(Math.max(1, y1 - y0 - 16));
			int size = 3 + spots.nextInt(9);
			graphics.fill(x, y, x + size, y + size / 2 + 2, 0x0C8A6030);
		}
		for (int i = 0; i < 4; i++) {
			int shade = (0x16 - i * 5) << 24 | 0x6A4A20;
			graphics.fill(x0 + 1 + i, y0, x0 + 2 + i, y1 - 3, shade);
			graphics.fill(x1 - 2 - i, y0, x1 - 1 - i, y1 - 3, shade);
		}
		if (sides == 2) {
			int middle = x0 + pageWidth;
			for (int i = 0; i < 12; i++) {
				int shade = Math.max(0, 0x40 - i * 5) << 24 | 0x5A3A18;
				graphics.fill(middle - 1 - i, y0, middle - i, y1 - 3, shade);
				graphics.fill(middle + i, y0, middle + 1 + i, y1 - 3, shade);
			}
			graphics.fill(middle - 1, y0 - 1, middle + 1, y1, 0xFF8E6A44);
		}
	}

	/** A red silk ribbon from the top of the book to below its edge. */
	private void drawRibbon(GuiGraphics graphics) {
		int x = sides == 2 ? left + COVER + pageWidth + 3 : left + bookWidth - COVER - 8;
		int y0 = top - 2;
		int y1 = top + bookHeight + 9;
		graphics.fill(x + 1, y0 + 1, x + 5, y1 - 1, 0x30000000);
		graphics.fill(x, y0, x + 4, y1 - 2, 0xFFA82E2A);
		graphics.fill(x + 1, y0, x + 2, y1 - 2, 0xFFC8504A);
		graphics.fill(x + 3, y0, x + 4, y1 - 2, 0xFF7E1E1C);
		graphics.fill(x, y1 - 2, x + 1, y1, 0xFFA82E2A);
		graphics.fill(x + 3, y1 - 2, x + 4, y1, 0xFF8E2422);
	}

	/** Bookmarks for the chapters, sticking out on the right. */
	private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
		if (!tabs) {
			return;
		}
		GuideContents.Chapter open = chapterShown();
		for (int i = 0; i < tabCount(); i++) {
			GuideContents.Chapter chapter = chapters.get(i);
			int x = left + bookWidth - 3;
			int y = tabTop(i);
			boolean lit = chapter == open || chapter == tabAt(mouseX, mouseY);
			int color = TAB_COLORS[i % TAB_COLORS.length];
			int out = lit ? TAB + 2 : TAB - 1;
			graphics.fill(x + 2, y + 2, x + out + 2, y + 19, 0x50000000);
			graphics.fill(x, y, x + out, y + 18, 0xFF2E1C10);
			graphics.fill(x, y + 1, x + out - 1, y + 17, color);
			graphics.fill(x, y + 1, x + out - 1, y + 3, 0x40FFFFFF);
			graphics.renderItem(GuideLayout.stack(chapter.icon()), x + out - 18, y + 1);
		}
	}

	private int tabCount() {
		return tabs ? Math.min(chapters.size(), (bookHeight - 16) / 20) : 0;
	}

	private int tabTop(int i) {
		return top + 10 + i * 20;
	}

	@Nullable
	private GuideContents.Chapter tabAt(double mouseX, double mouseY) {
		int x = left + bookWidth;
		for (int i = 0; i < tabCount(); i++) {
			if (mouseX >= x && mouseX < x + TAB && mouseY >= tabTop(i) && mouseY < tabTop(i) + 18) {
				return chapters.get(i);
			}
		}
		return null;
	}

	@Nullable
	private GuideContents.Chapter chapterShown() {
		if (found != null || shown >= book.columns.size()) {
			return null;
		}
		String place = book.columns.get(shown).place;
		GuideContents.Chapter chapter = chapterOf.get(place);
		if (chapter == null && place.startsWith(GuideContents.CHAPTER)) {
			return chapters.stream().filter(each -> place.equals(GuideContents.CHAPTER + each.id())).findFirst().orElse(null);
		}
		return chapter;
	}

	// Input ------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == GLFW.GLFW_MOUSE_BUTTON_4) {
			back();
			return true;
		}
		if (super.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		setFocused(null);
		GuideContents.Chapter tab = tabAt(mouseX, mouseY);
		if (tab != null) {
			go(GuideContents.CHAPTER + tab.id());
			return true;
		}
		String link = linkAt((int) mouseX, (int) mouseY);
		if (link != null) {
			go(link);
			return true;
		}
		return false;
	}

	@Nullable
	private String linkAt(int mouseX, int mouseY) {
		GuideLayout layout = layout();
		for (int side = 0; side < sides; side++) {
			int column = first() + side;
			if (column >= layout.columns.size()) {
				break;
			}
			GuideLayout.Column page = layout.columns.get(column);
			int x = textLeft(side);
			for (int i = 0; i < page.pieces.size(); i++) {
				int y = textTop() + page.tops.get(i);
				String link = page.pieces.get(i).linkAt(font, mouseX - x, mouseY - y, textWidth);
				if (link != null) {
					return link;
				}
			}
		}
		return null;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0.0) {
			turn(scrollY > 0.0 ? -1 : 1);
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		boolean typing = search.isFocused() && !search.getValue().isEmpty();
		if (!typing) {
			switch (keyCode) {
				case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> {
					turn(-1);
					return true;
				}
				case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> {
					turn(1);
					return true;
				}
				case GLFW.GLFW_KEY_HOME -> {
					go(CONTENTS);
					return true;
				}
				default -> {
				}
			}
		}
		if (!search.isFocused()) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
				back();
				return true;
			}
		}
		if (search.isFocused() && keyCode == GLFW.GLFW_KEY_ENTER && found != null) {
			String link = linkAt(textLeft(0) + 4, textTop() + 30);
			if (link != null) {
				go(link);
			}
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/** Typing anywhere searches. */
	@Override
	public boolean charTyped(char typed, int modifiers) {
		if (!search.isFocused() && Character.isLetterOrDigit(typed)) {
			setFocused(search);
		}
		return super.charTyped(typed, modifiers);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** An arrow drawn in ink, to turn the page. */
	private static final class Arrow extends Button {
		private final boolean forward;

		Arrow(int x, int y, boolean forward, Runnable action) {
			super(x, y, 20, 13, Component.translatable(forward ? "livingseasons.guide.next" : "livingseasons.guide.previous"), button -> action.run(),
					DEFAULT_NARRATION);
			this.forward = forward;
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			int color = isHoveredOrFocused() ? GuideLayout.TITLE : 0xFF8A6A44;
			int y = getY() + 6;
			int tip = forward ? getX() + 17 : getX() + 2;
			int tail = forward ? getX() + 2 : getX() + 17;
			graphics.fill(Math.min(tip, tail) + (forward ? 0 : 5), y - 1, Math.max(tip, tail) - (forward ? 5 : 0), y + 2, color);
			for (int i = 0; i < 6; i++) {
				int x = forward ? tip - i : tip + i;
				graphics.fill(x, y - i, x + 1, y + 1 + i, color);
			}
		}
	}

	/** A small picture button in the corner of a page. */
	private static final class Corner extends Button {
		private final ItemStack icon;

		Corner(int x, int y, ItemStack icon, Component name, Runnable action) {
			super(x, y, 16, 16, name, button -> action.run(), DEFAULT_NARRATION);
			this.icon = icon;
			setTooltip(Tooltip.create(name));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			if (isHoveredOrFocused()) {
				graphics.fill(getX(), getY(), getX() + width, getY() + height, 0x30603A10);
			}
			graphics.pose().pushPose();
			graphics.pose().translate(getX() + 2.0F, getY() + 2.0F, 0.0F);
			graphics.pose().scale(0.75F, 0.75F, 1.0F);
			graphics.renderItem(icon, 0, 0);
			graphics.pose().popPose();
		}
	}
}
