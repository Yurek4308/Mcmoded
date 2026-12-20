package io.github.yurek4308.livingseasons;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;

/** Shears take the lining out of armour from version 1.6. The wool, fur or ice comes back in the place of the armour. */
public final class LiningRecipe extends CustomRecipe {
	private static final RecipeSerializer<LiningRecipe> SERIALIZER = new SimpleCraftingRecipeSerializer<>(LiningRecipe::new);

	public LiningRecipe(CraftingBookCategory category) {
		super(category);
	}

	static void init() {
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("take_lining_out"), SERIALIZER);
	}

	@Override
	public boolean matches(CraftingInput grid, Level level) {
		boolean shears = false;
		boolean armor = false;
		for (ItemStack stack : grid.items()) {
			if (stack.isEmpty()) {
				continue;
			}
			if (!shears && stack.is(Items.SHEARS)) {
				shears = true;
			} else if (!armor && Lining.in(stack) != null) {
				armor = true;
			} else {
				return false;
			}
		}
		return shears && armor;
	}

	@Override
	public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
		for (ItemStack stack : grid.items()) {
			if (Lining.in(stack) != null) {
				ItemStack plain = stack.copyWithCount(1);
				plain.remove(Lining.TYPE);
				return plain;
			}
		}
		return ItemStack.EMPTY;
	}

	@Override
	public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
		NonNullList<ItemStack> left = NonNullList.withSize(grid.size(), ItemStack.EMPTY);
		for (int i = 0; i < grid.size(); i++) {
			ItemStack stack = grid.getItem(i);
			Lining lining = Lining.in(stack);
			if (lining != null) {
				left.set(i, new ItemStack(lining.item(), Lining.needed(stack)));
			} else if (stack.is(Items.SHEARS) && stack.getDamageValue() + 1 < stack.getMaxDamage()) {
				ItemStack worn = stack.copyWithCount(1);
				worn.setDamageValue(stack.getDamageValue() + 1);
				left.set(i, worn);
			}
		}
		return left;
	}

	@Override
	public boolean canCraftInDimensions(int width, int height) {
		return width * height >= 2;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return SERIALIZER;
	}
}
