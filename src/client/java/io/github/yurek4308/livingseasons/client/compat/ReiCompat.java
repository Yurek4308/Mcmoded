package io.github.yurek4308.livingseasons.client.compat;

import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.common.util.EntryStacks;
import me.shedaniel.rei.plugin.client.BuiltinClientPlugin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ItemLike;

/** The same explanations in REI, on its pages of information. */
public final class ReiCompat implements REIClientPlugin {
	@Override
	public void registerDisplays(DisplayRegistry registry) {
		for (ItemLike thing : Looking.EXPLAINED) {
			String key = Looking.keyOf(thing);
			BuiltinClientPlugin.getInstance().registerInformation(EntryStacks.of(thing), Component.translatable(thing.asItem().getDescriptionId()), lines -> {
				lines.add(Component.translatable(key));
				return lines;
			});
		}
	}
}
