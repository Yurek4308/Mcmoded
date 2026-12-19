package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class SeasonEntities {
	public static final EntityType<SledEntity> SLED = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("sled"),
			EntityType.Builder.<SledEntity>of(SledEntity::new, MobCategory.MISC).sized(1.1F, 0.45F).eyeHeight(0.4F)
					.clientTrackingRange(10).build("livingseasons_sled"));
	/** Never saved. A tornado belongs to its weather and goes with it. */
	public static final EntityType<TornadoEntity> TORNADO = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("tornado"),
			EntityType.Builder.<TornadoEntity>of(TornadoEntity::new, MobCategory.MISC).sized(2.0F, 4.0F).fireImmune().noSave()
					.noSummon().clientTrackingRange(20).updateInterval(2).build("livingseasons_tornado"));

	public static final EntityType<MudBallEntity> MUD_BALL = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("mud_ball"),
			EntityType.Builder.<MudBallEntity>of(MudBallEntity::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(4)
					.updateInterval(10).build("livingseasons_mud_ball"));

	private SeasonEntities() {
	}

	static void init() {
	}
}
