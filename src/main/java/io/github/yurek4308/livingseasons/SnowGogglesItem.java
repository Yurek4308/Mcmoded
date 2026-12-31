package io.github.yurek4308.livingseasons;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Goggles with narrow slits, worn on the head: the snow on a sunny day does not blind whoever wears them. */
public class SnowGogglesItem extends Item implements Equipable {
	public SnowGogglesItem(Properties properties) {
		super(properties);
	}

	@Override
	public EquipmentSlot getEquipmentSlot() {
		return EquipmentSlot.HEAD;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		return swapWithEquipmentSlot(this, level, player, hand);
	}

	public static boolean isWorn(LivingEntity entity) {
		return entity.getItemBySlot(EquipmentSlot.HEAD).is(Homestead.SNOW_GOGGLES);
	}
}
