package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Midges on summer evenings by marshes and still water. They whine about one's head and now and then bite; the smoke of a
 * campfire or a fireplace close by keeps them off, and so does a wind.
 */
public final class Mosquitoes {
	public static final ResourceKey<DamageType> BITE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("mosquito"));
	/** Smoke this close keeps them away. */
	public static final int SMOKE_REACH = 7;

	private Mosquitoes() {
	}

	public static boolean isSummer(float year) {
		return year >= 0.85F && year < 2.25F;
	}

	/** How thick the swarm is here, from 0 to 1. The same is worked out by the game window, for the sight and the sound of it. */
	public static float swarm(Level level, BlockPos pos) {
		if (!SeasonConfig.get().mosquitoes || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD || !isSummer(SeasonClock.year())) {
			return 0.0F;
		}
		Holder<Biome> biome = level.getBiome(pos);
		boolean marsh = biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP);
		long time = level.getDayTime() % 24000L;
		// Evening and night, and all day in the shade of a marsh.
		float hour = time >= 11500L && time < 23500L ? 1.0F : marsh ? 0.45F : 0.0F;
		if (hour <= 0.0F || SeasonClock.weather().wet || SeasonClock.windStrength() > 0.45F || Climate.outdoorTemperature(level, pos) < 14.0F) {
			return 0.0F;
		}
		if (!marsh && !biome.is(BiomeTags.IS_RIVER) && !nearStillWater(level, pos)) {
			return 0.0F;
		}
		if (!Climate.isOutside(level, pos) && Rooms.around(level, pos) != null || isSmoky(level, pos)) {
			return 0.0F;
		}
		return hour * (marsh ? 1.0F : 0.6F);
	}

	private static boolean nearStillWater(Level level, BlockPos pos) {
		int found = 0;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-6, -3, -6), pos.offset(6, 1, 6))) {
			if (level.getFluidState(near).is(Fluids.WATER) && level.getFluidState(near).isSource() && ++found >= 12) {
				return true;
			}
		}
		return false;
	}

	/** A burning campfire or fireplace close by: its smoke drives the midges off. */
	public static boolean isSmoky(Level level, BlockPos pos) {
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-SMOKE_REACH, -3, -SMOKE_REACH), pos.offset(SMOKE_REACH, 3, SMOKE_REACH))) {
			BlockState state = level.getBlockState(near);
			if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)
					|| state.getBlock() instanceof FireplaceBlock && state.getValue(FireplaceBlock.LIT)) {
				return true;
			}
		}
		return false;
	}

	/** Now and then, in a thick swarm, a bite. Looked at once a second. */
	static void tick(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator() || player.isInWater()) {
			return;
		}
		float swarm = swarm(player.level(), player.blockPosition());
		if (swarm > 0.0F && player.getRandom().nextFloat() < swarm / 30.0F) {
			player.hurt(player.level().damageSources().source(BITE), 1.0F);
		}
	}
}
