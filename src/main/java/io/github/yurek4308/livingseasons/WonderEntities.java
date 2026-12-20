package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** Short-lived things that come with rare events. None of them is ever saved. */
public final class WonderEntities {
	public static final EntityType<FallingStarEntity> FALLING_STAR = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("falling_star"),
			EntityType.Builder.<FallingStarEntity>of(FallingStarEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).fireImmune().noSave().noSummon()
					.clientTrackingRange(12).updateInterval(20).build("livingseasons_falling_star"));

	private WonderEntities() {
	}

	static void init() {
	}
}
