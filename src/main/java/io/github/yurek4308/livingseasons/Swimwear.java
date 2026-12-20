package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Trunks and swimsuits. Out of the water they are of little use, but one swims faster in them, cools down better and is dry again in no time. */
public final class Swimwear {
	private static final ResourceLocation EASY_SWIMMING = LivingSeasons.id("swimwear");
	/** Half of what the strongest enchantment for swimming does, which makes swimming about a quarter faster. */
	private static final double EASE = 0.5;
	private static final float QUICK_DRYING = 3.5F;
	/** Degrees that the water cools more when it gets to the skin. */
	static final float COOLER = 4.0F;
	private static final int INTERVAL = 10;

	private Swimwear() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount % INTERVAL == 0) {
					swimEasily(player);
				}
			}
		});
	}

	public static boolean is(ItemStack stack) {
		return stack.is(SeasonItems.SWIM_TRUNKS) || stack.is(SeasonItems.SWIMSUIT);
	}

	public static boolean isWorn(LivingEntity entity) {
		return is(Wardrobe.worn(entity, Clothes.UNDER));
	}

	/** How many times faster than others somebody dries. */
	static float drying(LivingEntity entity) {
		return isWorn(entity) ? QUICK_DRYING : 1.0F;
	}

	/** Gives or takes the advantage in the water, depending on what is worn. */
	public static void swimEasily(ServerPlayer player) {
		AttributeInstance swimming = player.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
		if (swimming == null) {
			return;
		}
		boolean easy = swimming.getModifier(EASY_SWIMMING) != null;
		if (isWorn(player) && !easy) {
			swimming.addTransientModifier(new AttributeModifier(EASY_SWIMMING, EASE, AttributeModifier.Operation.ADD_VALUE));
		} else if (easy && !isWorn(player)) {
			swimming.removeModifier(EASY_SWIMMING);
		}
	}
}
