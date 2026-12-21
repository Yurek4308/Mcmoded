package io.github.yurek4308.livingseasons.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipes as the game itself knows them, drawn the way a crafting table, a furnace or a brewing stand shows them.
 * Ingredients that may be one of several things take turns. A recipe the game does not know is left out.
 */
final class GuideRecipes {
	private static final int SLOT = 18;
	private static final int EDGE_DARK = 0xFF8A7250;
	private static final int EDGE_LIGHT = 0xFFFBF3DF;
	private static final int INSIDE = 0xFFD9C79F;
	private static final int ARROW = 0xFF8A6A44;

	private GuideRecipes() {
	}

	@Nullable
	static GuideLayout.Piece recipe(String id) {
		Minecraft client = Minecraft.getInstance();
		ResourceLocation location = ResourceLocation.tryParse(id);
		if (location == null || client.level == null) {
			return null;
		}
		return client.level.getRecipeManager().byKey(location).map(holder -> piece(holder.value())).orElse(null);
	}

	@Nullable
	private static GuideLayout.Piece piece(Recipe<?> recipe) {
		ItemStack result = recipe.getResultItem(Minecraft.getInstance().level.registryAccess());
		NonNullList<Ingredient> ingredients = recipe.getIngredients();
		if (result.isEmpty() || ingredients.isEmpty()) {
			return null;
		}
		List<ItemStack[]> parts = ingredients.stream().map(Ingredient::getItems).toList();
		if (recipe instanceof AbstractCookingRecipe cooking) {
			Item station = cooking.getType() == RecipeType.SMOKING ? Items.SMOKER : cooking.getType() == RecipeType.CAMPFIRE_COOKING ? Items.CAMPFIRE
					: cooking.getType() == RecipeType.BLASTING ? Items.BLAST_FURNACE : Items.FURNACE;
			Component time = Component.translatable("livingseasons.guide.seconds", cooking.getCookingTime() / 20);
			return new Flow(parts.subList(0, 1), new ItemStack(station), time, result);
		}
		if (recipe instanceof CraftingRecipe) {
			int count = parts.size();
			int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : count <= 1 ? 1 : count <= 4 ? 2 : 3;
			return new Grid(parts, width, result);
		}
		return new Flow(parts, ItemStack.EMPTY, null, result);
	}

	/** Every way the brewing stand makes this potion, taking turns. */
	@Nullable
	static GuideLayout.Piece brewing(String id) {
		Minecraft client = Minecraft.getInstance();
		ResourceLocation location = ResourceLocation.tryParse(id);
		Holder<Potion> wanted = location == null ? null : BuiltInRegistries.POTION.getHolder(location).orElse(null);
		if (wanted == null || client.level == null) {
			return null;
		}
		PotionBrewing brewing = client.level.potionBrewing();
		List<ItemStack> ingredients = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(brewing::isIngredient).toList();
		List<ItemStack> bases = new ArrayList<>();
		List<ItemStack> added = new ArrayList<>();
		BuiltInRegistries.POTION.holders().forEach(base -> {
			ItemStack potion = PotionContents.createItemStack(Items.POTION, base);
			for (ItemStack ingredient : ingredients) {
				ItemStack made = brewing.mix(ingredient, potion);
				PotionContents contents = made.get(DataComponents.POTION_CONTENTS);
				if (made != potion && contents != null && contents.is(wanted)) {
					bases.add(potion);
					added.add(ingredient);
				}
			}
		});
		if (bases.isEmpty()) {
			return null;
		}
		return new Brewing(bases.toArray(ItemStack[]::new), added.toArray(ItemStack[]::new), PotionContents.createItemStack(Items.POTION, wanted));
	}

	/** One of several things, a different one each second. */
	static ItemStack turn(ItemStack[] options) {
		return options.length == 0 ? ItemStack.EMPTY : options[(int) (Util.getMillis() / 1000L % options.length)];
	}

	/** A slot on parchment, with what lies in it and its name when the mouse is on it. */
	static void slot(GuiGraphics graphics, GuideScreen screen, ItemStack stack, int x, int y, int mouseX, int mouseY) {
		graphics.fill(x, y, x + SLOT, y + SLOT, EDGE_LIGHT);
		graphics.fill(x, y, x + SLOT - 1, y + SLOT - 1, EDGE_DARK);
		graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, INSIDE);
		if (stack.isEmpty()) {
			return;
		}
		graphics.renderItem(stack, x + 1, y + 1);
		graphics.renderItemDecorations(screen.font(), stack, x + 1, y + 1);
		if (mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT) {
			graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0x60FFFFFF);
			screen.hover(stack);
		}
	}

	/** A plain arrow to the right, 14 wide and 9 high. */
	static void arrow(GuiGraphics graphics, int x, int y) {
		graphics.fill(x, y + 3, x + 9, y + 6, ARROW);
		for (int i = 0; i < 5; i++) {
			graphics.fill(x + 9 + i, y + i, x + 10 + i, y + 9 - i, ARROW);
		}
	}

	/** A crafting grid of three by three, an arrow and what comes out. */
	static final class Grid extends GuideLayout.Piece {
		private final List<ItemStack[]> parts;
		private final int width;
		private final ItemStack result;

		Grid(List<ItemStack[]> parts, int width, ItemStack result) {
			this.parts = parts;
			this.width = width;
			this.result = result;
		}

		@Override
		int height() {
			return 3 * SLOT + 2;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int columnWidth, int mouseX, int mouseY) {
			int left = x + (columnWidth - (3 * SLOT + 22 + SLOT + 8)) / 2;
			for (int i = 0; i < 9; i++) {
				int column = i % 3;
				int row = i / 3;
				int part = column < width ? row * width + column : -1;
				ItemStack stack = part >= 0 && part < parts.size() ? turn(parts.get(part)) : ItemStack.EMPTY;
				slot(graphics, screen, stack, left + column * SLOT, y + row * SLOT, mouseX, mouseY);
			}
			int arrowX = left + 3 * SLOT + 4;
			graphics.renderItem(new ItemStack(Items.CRAFTING_TABLE), arrowX + 1, y + 2);
			arrow(graphics, arrowX + 2, y + SLOT + 5);
			int out = arrowX + 22;
			graphics.fill(out - 4, y + SLOT - 4, out + SLOT + 4, y + 2 * SLOT + 4, 0x30B07A30);
			slot(graphics, screen, result, out, y + SLOT, mouseX, mouseY);
		}
	}

	/** Things in a row, a station above the arrow and what comes out: a furnace, a campfire, a stonecutter. */
	static final class Flow extends GuideLayout.Piece {
		private final List<ItemStack[]> parts;
		private final ItemStack station;
		@Nullable
		private final Component note;
		private final ItemStack result;

		Flow(List<ItemStack[]> parts, ItemStack station, @Nullable Component note, ItemStack result) {
			this.parts = parts;
			this.station = station;
			this.note = note;
			this.result = result;
		}

		@Override
		int height() {
			return SLOT + 14 + (note == null ? 2 : GuideLayout.LINE + 1);
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int columnWidth, int mouseX, int mouseY) {
			int wide = parts.size() * SLOT + 30 + SLOT;
			int left = x + (columnWidth - wide) / 2;
			for (int i = 0; i < parts.size(); i++) {
				slot(graphics, screen, turn(parts.get(i)), left + i * SLOT, y + 14, mouseX, mouseY);
			}
			int arrowX = left + parts.size() * SLOT + 7;
			if (!station.isEmpty()) {
				graphics.renderItem(station, arrowX, y - 2);
			}
			arrow(graphics, arrowX + 1, y + 18);
			slot(graphics, screen, result, arrowX + 23, y + 14, mouseX, mouseY);
			if (note != null) {
				Font font = screen.font();
				graphics.drawString(font, note, arrowX + 8 - font.width(note) / 2, y + 14 + SLOT + 2, GuideLayout.FADED, false);
			}
		}
	}

	/** A bottle and what goes into it, as the brewing stand does it. */
	static final class Brewing extends GuideLayout.Piece {
		private final ItemStack[] bases;
		private final ItemStack[] ingredients;
		private final ItemStack result;

		Brewing(ItemStack[] bases, ItemStack[] ingredients, ItemStack result) {
			this.bases = bases;
			this.ingredients = ingredients;
			this.result = result;
		}

		@Override
		int height() {
			return SLOT + 16;
		}

		@Override
		void render(GuiGraphics graphics, GuideScreen screen, int x, int y, int columnWidth, int mouseX, int mouseY) {
			int way = (int) (Util.getMillis() / 1000L % bases.length);
			int left = x + (columnWidth - (2 * SLOT + 30 + SLOT)) / 2;
			slot(graphics, screen, ingredients[way], left, y + 14, mouseX, mouseY);
			slot(graphics, screen, bases[way], left + SLOT, y + 14, mouseX, mouseY);
			int arrowX = left + 2 * SLOT + 7;
			graphics.renderItem(new ItemStack(Items.BREWING_STAND), arrowX, y - 2);
			arrow(graphics, arrowX + 1, y + 18);
			slot(graphics, screen, result, arrowX + 23, y + 14, mouseX, mouseY);
		}
	}
}
