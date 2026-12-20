package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;

/** Any armour and some wool, fur or ice become lined armour. Shears take the lining out again. */
public final class LiningRecipe extends CustomRecipe {
	public static final RecipeSerializer<LiningRecipe> SERIALIZER = new SimpleCraftingRecipeSerializer<>(LiningRecipe::new);

	public LiningRecipe(CraftingBookCategory category) {
		super(category);
	}

	static void init() {
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("lining"), SERIALIZER);
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("take_lining_out"), TakeOut.SERIALIZER);
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("shown_lining"), Shown.SERIALIZER);
	}

	private static boolean canBeLined(ItemStack stack) {
		return Lining.needed(stack) > 0 && Lining.in(stack) == null;
	}

	@Override
	public boolean matches(CraftingInput grid, Level level) {
		ItemStack armor = ItemStack.EMPTY;
		Lining.Kind kind = null;
		int count = 0;
		for (ItemStack stack : grid.items()) {
			if (stack.isEmpty()) {
				continue;
			}
			Lining.Kind found = Lining.Kind.of(stack);
			if (found != null) {
				if (kind != null && kind != found) {
					return false;
				}
				kind = found;
				count++;
			} else if (armor.isEmpty() && canBeLined(stack)) {
				armor = stack;
			} else {
				return false;
			}
		}
		return !armor.isEmpty() && count == Lining.needed(armor);
	}

	@Override
	public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
		return sew(grid);
	}

	private static ItemStack sew(CraftingInput grid) {
		ItemStack armor = ItemStack.EMPTY;
		ItemStack material = ItemStack.EMPTY;
		for (ItemStack stack : grid.items()) {
			if (Lining.Kind.of(stack) != null) {
				material = stack;
			} else if (canBeLined(stack)) {
				armor = stack;
			}
		}
		return armor.isEmpty() ? ItemStack.EMPTY : Lining.sew(armor, material);
	}

	@Override
	public boolean canCraftInDimensions(int width, int height) {
		return width * height >= 3;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return SERIALIZER;
	}

	/** Lined armour and shears. The wool comes back in the place of the armour. */
	public static final class TakeOut extends CustomRecipe {
		static final RecipeSerializer<TakeOut> SERIALIZER = new SimpleCraftingRecipeSerializer<>(TakeOut::new);

		public TakeOut(CraftingBookCategory category) {
			super(category);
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

	/** The same for one kind of armour, so that the recipe book can show it. */
	public static final class Shown extends ShapelessRecipe {
		static final RecipeSerializer<Shown> SERIALIZER = new RecipeSerializer<>() {
			private final MapCodec<Shown> codec = RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(Shown::new, recipe -> recipe);
			private final StreamCodec<RegistryFriendlyByteBuf, Shown> streamCodec = RecipeSerializer.SHAPELESS_RECIPE.streamCodec()
					.map(Shown::new, recipe -> recipe);

			@Override
			public MapCodec<Shown> codec() {
				return codec;
			}

			@Override
			public StreamCodec<RegistryFriendlyByteBuf, Shown> streamCodec() {
				return streamCodec;
			}
		};

		private Shown(ShapelessRecipe recipe) {
			super(recipe.getGroup(), recipe.category(), recipe.getResultItem(null), recipe.getIngredients());
		}

		@Override
		public boolean matches(CraftingInput grid, Level level) {
			return super.matches(grid, level) && grid.items().stream().noneMatch(stack -> Lining.in(stack) != null);
		}

		@Override
		public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
			return sew(grid);
		}

		@Override
		public RecipeSerializer<?> getSerializer() {
			return SERIALIZER;
		}
	}
}
