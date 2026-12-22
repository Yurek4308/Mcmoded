package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;

/**
 * Fishing through a hole in the ice. Break one block of river ice with a pickaxe and cast into the water below: burbot and perch,
 * which bite nowhere else, come up from under the ice.
 */
public final class IceFishing {
	/** True where the hook hangs in water with ice around it. */
	public enum UnderIce implements LootItemCondition {
		INSTANCE;

		public static final MapCodec<UnderIce> CODEC = MapCodec.unit(INSTANCE);

		@Override
		public LootItemConditionType getType() {
			return UNDER_ICE;
		}

		@Override
		public boolean test(LootContext context) {
			Vec3 hook = context.getParamOrNull(LootContextParams.ORIGIN);
			return hook != null && isHole(context.getLevel(), BlockPos.containing(hook));
		}
	}

	public static final LootItemConditionType UNDER_ICE = Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE, LivingSeasons.id("under_ice"),
			new LootItemConditionType(UnderIce.CODEC));

	private IceFishing() {
	}

	static void init() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			if (key.equals(BuiltInLootTables.FISHING_FISH)) {
				table.modifyPools(pool -> {
					pool.add(LootItem.lootTableItem(WinterThings.PERCH).setWeight(55).when(() -> UnderIce.INSTANCE));
					pool.add(LootItem.lootTableItem(WinterThings.BURBOT).setWeight(35).when(() -> UnderIce.INSTANCE));
				});
			}
		});
	}

	/** Whether this water is a hole in the ice: ice on at least two of its sides, at the height of the water's surface. */
	public static boolean isHole(ServerLevel level, BlockPos hook) {
		BlockPos surface = hook;
		for (int i = 0; i < 4 && !level.getFluidState(surface.above()).isEmpty(); i++) {
			surface = surface.above();
		}
		int ice = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			ice += level.getBlockState(surface.relative(side)).is(BlockTags.ICE) ? 1 : 0;
		}
		return ice >= 2;
	}
}
