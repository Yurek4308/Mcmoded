package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Enchantments for armour and clothes. What they are and where they turn up is in the data of the mod, what they do is in {@link Body}. */
public final class SeasonEnchantments {
	/** Helps against the frost and against the heat alike. */
	public static final ResourceKey<Enchantment> THERMOREGULATION = key("thermoregulation");
	/** One gets thirsty more slowly. */
	public static final ResourceKey<Enchantment> DEW = key("dew");

	private SeasonEnchantments() {
	}

	private static ResourceKey<Enchantment> key(String name) {
		return ResourceKey.create(Registries.ENCHANTMENT, LivingSeasons.id(name));
	}

	/** The levels of an enchantment on everything that somebody wears, added up. */
	static int worn(LivingEntity wearer, ResourceKey<Enchantment> key) {
		int levels = 0;
		for (ItemStack armor : wearer.getArmorSlots()) {
			levels += on(wearer, key, armor);
		}
		for (ItemStack clothes : Wardrobe.all(wearer)) {
			levels += on(wearer, key, clothes);
		}
		return levels;
	}

	private static int on(LivingEntity wearer, ResourceKey<Enchantment> key, ItemStack stack) {
		if (!stack.isEnchanted()) {
			return 0;
		}
		return wearer.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(key)
				.map(enchantment -> EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack)).orElse(0);
	}
}
