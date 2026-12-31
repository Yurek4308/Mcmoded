package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.JournalItem;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The naturalist's journal open: what has been seen of the year, ticked off, and one's records. */
final class JournalScreen extends Screen {
	private static final int PAGE = 0xFFF2E6C8;
	private static final int EDGE = 0xFF8A6A44;
	private static final int INK = 0xFF3A2A1A;
	private static final int FADED = 0xFF9A8A70;
	private final List<String> seen;
	private final List<String> records;

	JournalScreen(List<String> seen, List<String> records) {
		super(Component.translatable("item.livingseasons.naturalist_journal"));
		this.seen = seen;
		this.records = records;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int w = Math.min(420, width - 20);
		int h = Math.min(240, height - 20);
		int left = (width - w) / 2;
		int top = (height - h) / 2;
		graphics.fill(left - 3, top - 3, left + w + 3, top + h + 3, EDGE);
		graphics.fill(left, top, left + w, top + h, PAGE);
		graphics.fill(left + w / 2 - 1, top + 6, left + w / 2 + 1, top + h - 6, 0x40000000);
		graphics.drawString(font, title, left + 10, top + 8, INK, false);
		Component count = Component.translatable("livingseasons.journal.count", seen.size(), JournalItem.ENTRIES.size());
		// On the right-hand page, so that it never runs into a long title.
		graphics.drawString(font, count, left + w - 10 - font.width(count), top + 8, INK, false);
		int perColumn = (JournalItem.ENTRIES.size() + 1) / 2;
		int line = Math.max(9, (h - 34) / perColumn);
		for (int i = 0; i < JournalItem.ENTRIES.size(); i++) {
			String entry = JournalItem.ENTRIES.get(i);
			boolean done = seen.contains(entry);
			int x = left + 10 + (i / perColumn) * (w / 2);
			int y = top + 24 + (i % perColumn) * line;
			graphics.drawString(font, done ? "✔" : "·", x, y, done ? 0xFF3A7A2A : FADED, false);
			graphics.drawString(font, Component.translatable("livingseasons.journal." + entry), x + 10, y, done ? INK : FADED, false);
		}
		// The records along the bottom.
		int x = left + 10;
		int y = top + h - 14;
		for (String record : records) {
			int split = record.indexOf('=');
			if (split < 0) {
				continue;
			}
			Component text = Component.translatable("livingseasons.journal.record", Component.translatable("livingseasons.record." + record.substring(0, split)),
					record.substring(split + 1));
			graphics.drawString(font, text, x, y, INK, false);
			x += font.width(text) + 14;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
