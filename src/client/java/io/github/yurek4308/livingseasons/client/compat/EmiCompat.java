package io.github.yurek4308.livingseasons.client.compat;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ItemLike;

import java.util.List;

/** Explanations in EMI for what is made or used in a way no recipe shows: cutting snow bricks, ice fishing, the ice house and so on. */
@EmiEntrypoint
public final class EmiCompat implements EmiPlugin {
	@Override
	public void register(EmiRegistry registry) {
		for (ItemLike thing : Looking.EXPLAINED) {
			String key = Looking.keyOf(thing);
			registry.addRecipe(new EmiInfoRecipe(List.<EmiIngredient>of(EmiStack.of(thing)), List.of(Component.translatable(key)),
					LivingSeasons.id("info/" + key.substring(key.lastIndexOf('.') + 1))));
		}
	}
}
