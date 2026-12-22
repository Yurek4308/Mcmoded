package io.github.yurek4308.livingseasons.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.yurek4308.livingseasons.GuideContents;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pours the pages of the Book of Seasons into columns of one size: lines of text, rows of items, recipes, pictures and
 * tables. A subject that is too long goes on in the next column, the way a real book turns over.
 */
final class GuideLayout {
	static final int LINE = 10;
	static final int INK = 0xFF3B2A1A;
	static final int FADED = 0xFF7A6650;
	static final int TITLE = 0xFF6A2E10;
	static final int LINK = 0xFF1F5A9A;
	static final int KEY = 0xFFB0581A;
	static final int RULE = 0x40553A20;
	/** Pictures are drawn in this shape, whatever the size of the column. */
	static final int PICTURE_WIDTH = 256;
	static final int PICTURE_HEIGHT = 144;
	private static final Pattern MARKS = Pattern.compile("\\*\\*(.+?)\\*\\*|" + GuideContents.LINK.pattern() + "|\\{key:([^}]+)}");

	/** One page of the book as it lies open. */
	static final class Column {
		final List<Piece> pieces = new ArrayList<>();
		final List<Integer> tops = new ArrayList<>();
		/** The subject this column belongs to. */
		String place = "";
		int used;
	}

	final Font font;
	final int width;
	final int height;
	final List<Column> columns = new ArrayList<>();
	/** Where each subject and chapter begins, by the names links use. */
	final Map<String, Integer> places = new HashMap<>();
	private Column current;

	GuideLayout(Font font, int width, int height) {
		this.font = font;
		this.width = width;
		this.height = height;
	}

	/** Begins a new column, and with it a subject that links can lead to. */
	void begin(String place) {
		current = new Column();
		current.place = place;
		columns.add(current);
		places.putIfAbsent(place, columns.size() - 1);
	}

	/** Goes on in the next column unless this much fits here, so that a title stays with what it names and a table stays whole. */
	void room(int needed) {
		if (current.used > 0 && current.used + needed > height && needed <= height) {
			Column next = new Column();
			next.place = current.place;
			columns.add(next);
			current = next;
		}
	}

	boolean fits(int needed) {
		return current.used + needed <= height;
	}

	void add(Piece piece) {
		if (piece instanceof Gap && (current.used == 0 || !fits(piece.height()))) {
			return;
		}
		if (current.used + piece.height() > height && current.used > 0) {
			Column next = new Column();
			next.place = current.place;
			columns.add(next);
			current = next;
		}
		current.pieces.add(piece);
		current.tops.add(current.used);
		current.used += piece.height();
	}

	/** Lines of text, broken to fit the column. */
	void text(Component text, int indent, boolean tip) {
		for (FormattedCharSequence line : font.split(text, width - indent - (tip ? 6 : 0))) {
			add(new Line(line, indent, tip, false));
		}
	}

	void centered(Component text) {
		for (FormattedCharSequence line : font.split(text, width)) {
			add(new Line(line, 0, false, true));
		}
	}

	/** One block of a page, as {@link GuideContents} describes them. Anything unknown is left out. */
	void block(JsonObject block) {
		if (block.has("text")) {
			text(rich(block.get("text").getAsString()), 0, false);
			add(new Gap(4));
		} else if (block.has("tip")) {
			text(rich(block.get("tip").getAsString()), 0, true);
			add(new Gap(5));
		} else if (block.has("heading")) {
			MutableComponent heading = rich(block.get("heading").getAsString()).withStyle(style -> style.withBold(true).withColor(TITLE));
			room(3 + font.split(heading, width).size() * LINE + 2 + 60);
			add(new Gap(3));
			text(heading, 0, false);
			add(new Gap(2));
		} else if (block.has("items")) {
			items(GuideContents.strings(block.get("items")).stream().map(GuideLayout::stack).filter(stack -> !stack.isEmpty()).toList());
		} else if (block.has("recipe")) {
			for (String id : GuideContents.strings(block.get("recipe"))) {
				Piece recipe = GuideRecipes.recipe(id);
				if (recipe != null) {
					add(recipe);
					add(new Gap(4));
				}
			}
		} else if (block.has("brewing")) {
			Piece brewing = GuideRecipes.brewing(block.get("brewing").getAsString());
			if (brewing != null) {
				add(brewing);
				add(new Gap(4));
			}
		} else if (block.has("image")) {
			ResourceLocation picture = LivingSeasons.id("textures/gui/guide/" + block.get("image").getAsString() + ".png");
			Picture shown = new Picture(picture, width, width * PICTURE_HEIGHT / PICTURE_WIDTH);
			MutableComponent caption = block.has("caption") ? rich(block.get("caption").getAsString()).withStyle(style -> style.withItalic(true).withColor(FADED)) : null;
			room(shown.height() + (caption == null ? 0 : font.split(caption, width).size() * LINE));
			add(shown);
			if (caption != null) {
				centered(caption);
			}
			add(new Gap(5));
		} else if (block.has("table")) {
			table(block.getAsJsonArray("table"));
			add(new Gap(5));
		}
	}

	void items(List<ItemStack> stacks) {
		int perRow = Math.max(1, width / 18);
		for (int i = 0; i < stacks.size(); i += perRow) {
			add(new Items(stacks.subList(i, Math.min(stacks.size(), i + perRow))));
		}
		add(new Gap(3));
	}

	/** A table as wide as the column. Columns that need more room get more of it, and long cells wrap. */
	private void table(JsonArray rows) {
		List<List<Component>> cells = new ArrayList<>();
		int count = 0;
		for (JsonElement row : rows) {
			List<Component> line = new ArrayList<>();
			for (String cell : GuideContents.strings(row)) {
				line.add(cells.isEmpty() ? rich(cell).withStyle(ChatFormatting.BOLD) : rich(cell));
			}
			cells.add(line);
			count = Math.max(count, line.size());
		}
		if (count == 0) {
			return;
		}
		// Every column gets at least its longest word, and what is left goes to those that want more.
		int[] natural = new int[count];
		int[] least = new int[count];
		for (List<Component> row : cells) {
			for (int i = 0; i < row.size(); i++) {
				natural[i] = Math.max(natural[i], font.width(row.get(i)) + 4);
				for (String word : row.get(i).getString().split(" ")) {
					least[i] = Math.max(least[i], font.width(row.get(i).copy().getStyle().isBold() ? Component.literal(word).withStyle(ChatFormatting.BOLD) : Component.literal(word)) + 4);
				}
			}
		}
		int[] widths = new int[count];
		int wanted = 0;
		int needed = 0;
		for (int i = 0; i < count; i++) {
			least[i] = Math.min(least[i], natural[i]);
			wanted += natural[i];
			needed += least[i];
		}
		for (int i = 0; i < count; i++) {
			if (wanted <= width) {
				widths[i] = natural[i];
			} else if (needed >= width) {
				widths[i] = least[i] * width / needed;
			} else {
				widths[i] = least[i] + (width - needed) * (natural[i] - least[i]) / Math.max(1, wanted - needed);
			}
		}
		List<Row> made = new ArrayList<>();
		for (int r = 0; r < cells.size(); r++) {
			List<List<FormattedCharSequence>> wrapped = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				wrapped.add(i < cells.get(r).size() ? font.split(cells.get(r).get(i), widths[i] - 4) : List.of());
			}
			made.add(new Row(wrapped, widths, r == 0));
		}
		// A table may go on over the page, but not right after its head.
		room(made.stream().limit(3).mapToInt(Row::height).sum());
		made.forEach(this::add);
	}

	static ItemStack stack(String id) {
		ResourceLocation location = ResourceLocation.tryParse(id);
		return location == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(location).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}

	/** Text with **bold**, [links](page) and {key:name}, the key the player has chosen for it. */
	static MutableComponent rich(String text) {
		MutableComponent out = Component.empty();
		Matcher matcher = MARKS.matcher(text);
		int at = 0;
		while (matcher.find()) {
			out.append(Component.literal(text.substring(at, matcher.start())));
			if (matcher.group(1) != null) {
				out.append(Component.literal(matcher.group(1)).withStyle(ChatFormatting.BOLD));
			} else if (matcher.group(2) != null) {
				out.append(Component.literal(matcher.group(2)).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(LINK & 0xFFFFFF)).withUnderlined(true)
						.withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, matcher.group(3)))));
			} else {
				out.append(key(matcher.group(4)));
			}
			at = matcher.end();
		}
		out.append(Component.literal(text.substring(at)));
		return out.withColor(INK & 0xFFFFFF);
	}

	/** The name of the key that does this, bold and in colour, or of the key as such if nothing is bound to that name. */
	static Component key(String name) {
		for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
			if (mapping.getName().equals(name)) {
				return Component.literal("[").append(mapping.getTranslatedKeyMessage()).append("]")
						.withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(KEY & 0xFFFFFF)));
			}
		}
		return Component.translatable(name).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(KEY & 0xFFFFFF)));
	}

	/** Text without its marks, for searching. */
	static String plain(String text) {
		return GuideContents.LINK.matcher(text.replace("**", "")).replaceAll("$1").replaceAll("\\{key:[^}]+}", "");
	}

	// Pieces -----------------------------------------------------------------------------------------

	/** Something that takes up room in a column. */
	abstract static class Piece {
		abstract int height();

		abstract void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY);

		/** Where a click here leads, if anywhere. */
		@Nullable
		String linkAt(Font font, int x, int y, int width) {
			return null;
		}
	}

	static final class Gap extends Piece {
		private final int height;

		Gap(int height) {
			this.height = height;
		}

		@Override
		int height() {
			return height;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
		}
	}

	static final class Line extends Piece {
		private final FormattedCharSequence text;
		private final int indent;
		private final boolean tip;
		private final boolean centered;

		Line(FormattedCharSequence text, int indent, boolean tip, boolean centered) {
			this.text = text;
			this.indent = indent;
			this.tip = tip;
			this.centered = centered;
		}

		@Override
		int height() {
			return LINE;
		}

		private int left(Font font, int x, int width) {
			return centered ? x + (width - font.width(text)) / 2 : x + indent + (tip ? 6 : 0);
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			if (tip) {
				graphics.fill(x, y - 1, x + width, y + LINE - 1, 0x26B07A30);
				graphics.fill(x, y - 1, x + 2, y + LINE - 1, 0xFFC08A3A);
			}
			graphics.drawString(screen.font(), text, left(screen.font(), x, width), y, INK, false);
		}

		@Override
		String linkAt(Font font, int x, int y, int width) {
			int left = left(font, 0, width);
			if (y < 0 || y >= font.lineHeight || x < left) {
				return null;
			}
			Style style = font.getSplitter().componentStyleAtWidth(text, x - left);
			return style != null && style.getClickEvent() != null && style.getClickEvent().getAction() == ClickEvent.Action.CHANGE_PAGE
					? style.getClickEvent().getValue() : null;
		}
	}

	/** The title of a subject, with its picture and a line below. */
	static final class Heading extends Piece {
		private final ItemStack icon;
		private final List<FormattedCharSequence> lines;

		Heading(Font font, ItemStack icon, Component title, int width) {
			this.icon = icon;
			this.lines = font.split(title.copy().withStyle(style -> style.withBold(true).withColor(TITLE)), width - (icon.isEmpty() ? 0 : 20));
		}

		@Override
		int height() {
			return Math.max(18, lines.size() * LINE + 4) + 6;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			int textX = x;
			if (!icon.isEmpty()) {
				graphics.renderItem(icon, x, y);
				textX += 20;
			}
			int textY = y + Math.max(0, (16 - lines.size() * LINE) / 2) + 1;
			for (FormattedCharSequence line : lines) {
				graphics.drawString(screen.font(), line, textX, textY, TITLE, false);
				textY += LINE;
			}
			int rule = y + height() - 4;
			graphics.fill(x, rule, x + width, rule + 1, 0x60553A20);
			graphics.fill(x, rule + 1, x + width, rule + 2, 0x30FFFFFF);
		}
	}

	/** A big title in the middle, for the cover and the beginning of a chapter. */
	static final class Big extends Piece {
		private final Component title;
		private final float scale;

		Big(Component title, float scale) {
			this.title = title;
			this.scale = scale;
		}

		@Override
		int height() {
			return Math.round(9 * scale) + 4;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			float shown = Math.min(scale, width / (float) Math.max(1, screen.font().width(title)));
			graphics.pose().pushPose();
			graphics.pose().translate(x + width / 2.0F, y + (height() - 4 - 9 * shown) / 2.0F, 0.0F);
			graphics.pose().scale(shown, shown, 1.0F);
			graphics.drawString(screen.font(), title, -screen.font().width(title) / 2, 0, TITLE, false);
			graphics.pose().popPose();
		}
	}

	/** A row of items that tell their names when the mouse is on them. */
	static final class Items extends Piece {
		private final List<ItemStack> stacks;

		Items(List<ItemStack> stacks) {
			this.stacks = stacks;
		}

		@Override
		int height() {
			return 18;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			int left = x + (width - stacks.size() * 18) / 2;
			for (int i = 0; i < stacks.size(); i++) {
				GuideRecipes.slot(graphics, screen, stacks.get(i), left + i * 18, y, mouseX, mouseY);
			}
		}
	}

	/** One line that leads somewhere: a chapter in the contents, a subject in a chapter, a result of a search. */
	static final class Entry extends Piece {
		private final ItemStack icon;
		private final Component title;
		private final String target;
		@Nullable
		private final Component detail;

		Entry(ItemStack icon, Component title, String target, @Nullable Component detail) {
			this.icon = icon;
			this.title = title;
			this.target = target;
			this.detail = detail;
		}

		@Override
		int height() {
			return detail == null ? 18 : 24;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height() - 1;
			if (hovered) {
				graphics.fill(x - 2, y - 1, x + width + 2, y + height() - 1, 0x22FFFFFF);
				graphics.fill(x - 2, y - 1, x + width + 2, y + height() - 1, 0x18603A10);
			}
			if (!icon.isEmpty()) {
				graphics.renderItem(icon, x, y);
			}
			Font font = screen.font();
			int textX = x + 20;
			String shown = font.substrByWidth(title, width - 20).getString();
			graphics.drawString(font, shown, textX, y + (detail == null ? 5 : 1), hovered ? LINK : INK, false);
			if (hovered) {
				graphics.fill(textX, y + (detail == null ? 14 : 10), textX + font.width(shown), y + (detail == null ? 15 : 11), LINK);
			}
			if (detail != null) {
				graphics.drawString(font, font.substrByWidth(detail, width - 20).getString(), textX, y + 12, FADED, false);
			}
		}

		@Override
		String linkAt(Font font, int x, int y, int width) {
			return x >= 0 && x < width && y >= 0 && y < height() - 1 ? target : null;
		}
	}

	/** A picture made from the photographs of the mod, in a thin frame. */
	static final class Picture extends Piece {
		private final ResourceLocation texture;
		private final int width;
		private final int height;

		Picture(ResourceLocation texture, int width, int height) {
			this.texture = texture;
			this.width = width;
			this.height = height;
		}

		@Override
		int height() {
			return height + 3;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int columnWidth, int mouseX, int mouseY) {
			graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF6B5236);
			graphics.fill(x + 1, y + height + 1, x + width + 2, y + height + 2, 0x40000000);
			Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
			graphics.blit(texture, x, y, width, height, 0.0F, 0.0F, PICTURE_WIDTH, PICTURE_HEIGHT, PICTURE_WIDTH, PICTURE_HEIGHT);
		}
	}

	/** A row of a table. */
	static final class Row extends Piece {
		private final List<List<FormattedCharSequence>> cells;
		private final int[] widths;
		private final boolean header;

		Row(List<List<FormattedCharSequence>> cells, int[] widths, boolean header) {
			this.cells = cells;
			this.widths = widths;
			this.header = header;
		}

		@Override
		int height() {
			return cells.stream().mapToInt(List::size).max().orElse(1) * LINE + 3;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int width, int mouseX, int mouseY) {
			if (header) {
				graphics.fill(x, y - 1, x + width, y + height() - 2, 0x20603A10);
			}
			int left = x;
			for (int i = 0; i < cells.size(); i++) {
				int lineY = y + 1;
				for (FormattedCharSequence line : cells.get(i)) {
					graphics.drawString(screen.font(), line, left + 2, lineY, INK, false);
					lineY += LINE;
				}
				left += widths[i];
			}
			graphics.fill(x, y + height() - 2, x + width, y + height() - 1, header ? 0x70553A20 : RULE);
		}
	}
}
