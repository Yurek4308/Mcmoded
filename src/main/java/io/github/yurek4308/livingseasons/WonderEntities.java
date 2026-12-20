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

	public static final EntityType<BallLightningEntity> BALL_LIGHTNING = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("ball_lightning"),
			EntityType.Builder.<BallLightningEntity>of(BallLightningEntity::new, MobCategory.MISC).sized(0.7F, 0.7F).fireImmune().noSave()
					.clientTrackingRange(8).updateInterval(2).build("livingseasons_ball_lightning"));
	public static final EntityType<BottledLightningEntity> BOTTLED_LIGHTNING = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("bottled_lightning"),
			EntityType.Builder.<BottledLightningEntity>of(BottledLightningEntity::new, MobCategory.MISC).sized(0.25F, 0.25F)
					.clientTrackingRange(4).updateInterval(10).build("livingseasons_bottled_lightning"));

	private WonderEntities() {
	}

	static void init() {
	}
}
