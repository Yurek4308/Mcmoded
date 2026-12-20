package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Makes better clothes out of others. Enchantments, dye and name stay, so nobody loses anything by it. */
public final class ImprovedClothesRecipe extends ShapedRecipe {
	private static final RecipeSerializer<ImprovedClothesRecipe> SERIALIZER = new RecipeSerializer<>() {
		private static final MapCodec<ImprovedClothesRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.shape),
				ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.made)).apply(instance, ImprovedClothesRecipe::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, ImprovedClothesRecipe> STREAM_CODEC = StreamCodec.of((buffer, recipe) -> {
			ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.shape);
			ItemStack.STREAM_CODEC.encode(buffer, recipe.made);
		}, buffer -> new ImprovedClothesRecipe(ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer)));

		@Override
		public MapCodec<ImprovedClothesRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, ImprovedClothesRecipe> streamCodec() {
			return STREAM_CODEC;
		}
	};

	private final ShapedRecipePattern shape;
	private final ItemStack made;

	private ImprovedClothesRecipe(ShapedRecipePattern shape, ItemStack made) {
		super("", CraftingBookCategory.EQUIPMENT, shape, made);
		this.shape = shape;
		this.made = made;
	}

	static void init() {
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("improved_clothes"), SERIALIZER);
	}

	@Override
	public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
		ItemStack better = super.assemble(grid, registries);
		for (ItemStack part : grid.items()) {
			if (!(part.getItem() instanceof ClothesItem)) {
				continue;
			}
			if (part.has(DataComponents.DYED_COLOR)) {
				better.set(DataComponents.DYED_COLOR, part.get(DataComponents.DYED_COLOR));
			}
			if (part.has(DataComponents.CUSTOM_NAME)) {
				better.set(DataComponents.CUSTOM_NAME, part.get(DataComponents.CUSTOM_NAME));
			}
			EnchantmentHelper.updateEnchantments(better, all -> part.getEnchantments().entrySet().forEach(each -> all.upgrade(each.getKey(), each.getIntValue())));
		}
		return better;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return SERIALIZER;
	}
}
