package io.github.yurek4308.livingseasons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the Book of Seasons says. Each chapter is a file of its own in assets/livingseasons/guide/&lt;language&gt;/, so
 * that every part of the mod writes its own and new pages need no code. A page is a list of blocks:
 * {"text": "..."}, {"tip": "..."}, {"heading": "..."}, {"items": [ids]}, {"recipe": id or [ids]}, {"brewing": potion},
 * {"image": name, "caption": "..."} and {"table": [[cells], ...]}. Texts may hold **bold**, [links](page) and
 * {key:key.livingseasons.settings}, which shows the key the player has chosen.
 */
public final class GuideContents {
	public static final String FOLDER = "guide";
	public static final String FALLBACK = "en_us";
	/** Text that leads to another page or chapter, as [what to read](where). */
	public static final Pattern LINK = Pattern.compile("\\[([^\\]]+)]\\(([a-z0-9_:/]+)\\)");
	/** Prefix of a link that leads to the beginning of a chapter rather than a page. */
	public static final String CHAPTER = "chapter:";

	public record Chapter(String id, int order, String title, String icon, List<Page> pages) {
	}

	/** One subject, which may need several pages of the book. */
	public record Page(String id, String title, String icon, List<String> phases, List<JsonObject> blocks) {
	}

	private GuideContents() {
	}

	public static Chapter read(Reader reader) {
		JsonObject chapter = JsonParser.parseReader(reader).getAsJsonObject();
		List<Page> pages = new ArrayList<>();
		for (JsonElement each : chapter.getAsJsonArray("pages")) {
			JsonObject page = each.getAsJsonObject();
			List<JsonObject> blocks = new ArrayList<>();
			for (JsonElement block : page.getAsJsonArray("content")) {
				blocks.add(block.getAsJsonObject());
			}
			pages.add(new Page(page.get("id").getAsString(), page.get("title").getAsString(), text(page, "icon"), strings(page.get("phases")), blocks));
		}
		return new Chapter(chapter.get("id").getAsString(), chapter.has("order") ? chapter.get("order").getAsInt() : 1000,
				chapter.get("title").getAsString(), text(chapter, "icon"), pages);
	}

	/** Everything a page writes, cells of tables and captions included. */
	public static List<String> texts(Page page) {
		List<String> texts = new ArrayList<>();
		for (JsonObject block : page.blocks()) {
			for (String key : new String[] {"text", "tip", "heading", "caption"}) {
				if (block.has(key)) {
					texts.add(block.get(key).getAsString());
				}
			}
			if (block.has("table")) {
				for (JsonElement row : block.getAsJsonArray("table")) {
					texts.addAll(strings(row));
				}
			}
		}
		return texts;
	}

	/** Where the links of a page lead. */
	public static List<String> links(Page page) {
		List<String> targets = new ArrayList<>();
		for (String text : texts(page)) {
			Matcher matcher = LINK.matcher(text);
			while (matcher.find()) {
				targets.add(matcher.group(2));
			}
		}
		return targets;
	}

	/** The ids of the items a page shows, its icon included. */
	public static List<String> items(Page page) {
		List<String> items = new ArrayList<>();
		if (!page.icon().isEmpty()) {
			items.add(page.icon());
		}
		for (JsonObject block : page.blocks()) {
			items.addAll(strings(block.get("items")));
		}
		return items;
	}

	public static List<String> recipes(Page page) {
		List<String> recipes = new ArrayList<>();
		for (JsonObject block : page.blocks()) {
			recipes.addAll(strings(block.get("recipe")));
		}
		return recipes;
	}

	/** One string or a list of them; nothing for anything else. */
	public static List<String> strings(JsonElement element) {
		List<String> found = new ArrayList<>();
		if (element instanceof JsonArray array) {
			for (JsonElement each : array) {
				found.add(each.getAsString());
			}
		} else if (element != null && element.isJsonPrimitive()) {
			found.add(element.getAsString());
		}
		return found;
	}

	private static String text(JsonObject object, String key) {
		return object.has(key) ? object.get(key).getAsString() : "";
	}
}
