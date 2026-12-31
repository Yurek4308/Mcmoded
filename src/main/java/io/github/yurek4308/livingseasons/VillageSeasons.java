package io.github.yurek4308.livingseasons;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * The village through the year. In a storm villagers hurry home and sit it out. Food costs more in winter and less in summer.
 * The wandering trader brings what belongs to the season. In winter the children have snowball fights and build snow forts by
 * the bell, and on some summer days the village holds a fishing contest.
 */
public final class VillageSeasons {
	private static final double AROUND = 40.0;
	/** Who threw a snowball at which child, and when: the child throws back. */
	private static final Map<UUID, UUID> PLAYMATES = new HashMap<>();
	/** The fish each player had caught when the day of a contest began. */
	private static final Map<UUID, Integer> CONTEST_START = new HashMap<>();
	private static long contestDay = -1L;
	/** Fish to catch in a contest for a prize. */
	public static final int CONTEST_FISH = 5;

	private VillageSeasons() {
	}

	static void init() {
		TradeOfferHelper.registerWanderingTraderOffers(1, VillageSeasons::seasonalOffers);
	}

	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (now % 100L == 33L) {
			shelter(level);
		}
		if (now % 40L == 11L) {
			snowballFights(level);
		}
		if (now % 200L == 77L) {
			contest(level);
		}
	}

	// ---------------------------------------------------------------- storms

	/** Weather to sit out at home. */
	public static boolean isStorm(Weather weather) {
		return weather == Weather.BLIZZARD || weather == Weather.THUNDERSTORM || weather == Weather.DOWNPOUR || weather == Weather.HAIL
				|| weather == Weather.TORNADO || weather == Weather.SANDSTORM;
	}

	/** In a storm the villagers near players run home and stay in, as when the bell rings. */
	private static void shelter(ServerLevel level) {
		if (!SeasonConfig.get().villageChores || !SeasonClock.isRunning() || !isStorm(SeasonClock.weather())) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(AROUND), Villager::isAlive)) {
				hide(level, villager);
			}
		}
	}

	public static void hide(ServerLevel level, Villager villager) {
		villager.getBrain().setMemory(MemoryModuleType.HEARD_BELL_TIME, level.getGameTime());
	}

	// ---------------------------------------------------------------- prices

	/** How much dearer, in items, a trade of food is now: more in winter, less in summer. */
	public static int seasonalPrice(MerchantOffer offer) {
		if (!SeasonConfig.get().seasonalPrices || !SeasonClock.isRunning()) {
			return 0;
		}
		float year = SeasonClock.year();
		boolean winter = year >= 2.95F;
		boolean summer = year >= 1.0F && year < 2.0F;
		if (!winter && !summer) {
			return 0;
		}
		ItemStack cost = offer.getBaseCostA();
		boolean sellsFood = offer.getResult().has(net.minecraft.core.component.DataComponents.FOOD) && cost.is(Items.EMERALD);
		boolean buysFood = cost.has(net.minecraft.core.component.DataComponents.FOOD) && offer.getResult().is(Items.EMERALD);
		if (sellsFood) {
			return winter ? Math.max(1, Math.round(cost.getCount() * 0.35F)) : -Math.round(cost.getCount() * 0.25F);
		}
		if (buysFood) {
			// Food is scarce in winter: a villager wants less of it for an emerald, and more in summer.
			return winter ? -Math.round(cost.getCount() * 0.3F) : Math.round(cost.getCount() * 0.25F);
		}
		return 0;
	}

	// ---------------------------------------------------------------- the wandering trader

	private static VillagerTrades.ItemListing sells(ItemLike item, int count, int emeralds, float from, float to) {
		return (trader, random) -> inSeason(from, to) ? new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), new ItemStack(item, count), 6, 1, 0.05F) : null;
	}

	private static VillagerTrades.ItemListing buys(ItemLike item, int count, int emeralds, float from, float to) {
		return (trader, random) -> inSeason(from, to) ? new MerchantOffer(new ItemCost(item, count), new ItemStack(Items.EMERALD, emeralds), 8, 1, 0.05F) : null;
	}

	private static boolean inSeason(float from, float to) {
		if (!SeasonConfig.get().seasonalPrices || !SeasonClock.isRunning()) {
			return false;
		}
		float year = SeasonClock.year();
		return year >= from && year < to;
	}

	/** What the wandering trader brings in each season, besides his usual wares. */
	private static void seasonalOffers(List<VillagerTrades.ItemListing> offers) {
		// Spring: seeds and young trees.
		offers.add(sells(Items.WHEAT_SEEDS, 8, 1, 0.0F, 1.0F));
		offers.add(sells(Items.BEETROOT_SEEDS, 8, 1, 0.0F, 1.0F));
		offers.add(sells(Items.CHERRY_SAPLING, 1, 3, 0.0F, 1.0F));
		// Summer: ice is worth much, and he buys it.
		offers.add(buys(Items.ICE, 6, 2, 1.0F, 2.0F));
		offers.add(buys(Items.PACKED_ICE, 2, 3, 1.0F, 2.0F));
		offers.add(sells(Items.MELON_SLICE, 6, 1, 1.0F, 2.0F));
		// Autumn: the harvest.
		offers.add(sells(Items.PUMPKIN, 2, 1, 2.0F, 3.0F));
		offers.add(sells(Items.HONEY_BOTTLE, 2, 2, 2.0F, 3.0F));
		offers.add(sells(Homestead.DRIED_MUSHROOMS, 4, 2, 2.0F, 3.0F));
		// Winter: what helps through it.
		offers.add(sells(Homestead.SNOW_GOGGLES, 1, 4, 3.0F, 4.0F));
		offers.add(sells(ColdThings.SKIS, 1, 6, 3.0F, 4.0F));
		offers.add(sells(Homestead.SMOKED_MEAT, 3, 3, 3.0F, 4.0F));
		offers.add(buys(Items.SWEET_BERRIES, 8, 2, 3.0F, 4.0F));
	}

	// ---------------------------------------------------------------- snowball fights

	/** A player threw a snowball at a child: the child will throw back. */
	public static void hitChild(Villager child, LivingEntity thrower) {
		if (thrower instanceof ServerPlayer player && child.isBaby()) {
			PLAYMATES.put(child.getUUID(), thrower.getUUID());
			SeasonTriggers.happened(player, "snowball_fight");
		}
	}

	/** In winter the village children throw snowballs at each other, and at whoever starts it with them. */
	private static void snowballFights(ServerLevel level) {
		if (!SeasonConfig.get().villageChores || !SeasonClock.isRunning() || !Herds.isWinter(SeasonClock.year()) || !level.isDay()) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			List<Villager> children = level.getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(32.0, 8.0, 32.0),
					villager -> villager.isBaby() && villager.isAlive() && !villager.isSleeping());
			for (Villager child : children) {
				if (random.nextInt(5) != 0 || !Snow.isSnow(level.getBlockState(child.blockPosition())) && !level.getBlockState(child.blockPosition().below()).is(Blocks.SNOW_BLOCK)) {
					continue;
				}
				LivingEntity target = null;
				UUID mate = PLAYMATES.get(child.getUUID());
				if (mate != null && level.getPlayerByUUID(mate) instanceof ServerPlayer back && back.distanceToSqr(child) < 144.0) {
					target = back;
				} else {
					for (Villager other : children) {
						if (other != child && other.distanceToSqr(child) < 100.0 && other.distanceToSqr(child) > 4.0) {
							target = other;
							break;
						}
					}
				}
				if (target != null) {
					throwAt(level, child, target);
				}
			}
			if (random.nextInt(30) == 0 && !children.isEmpty()) {
				buildFort(level, children.get(0), random);
			}
		}
	}

	public static void throwAt(ServerLevel level, Villager child, LivingEntity target) {
		Snowball ball = new Snowball(level, child);
		double dx = target.getX() - child.getX();
		double dy = target.getEyeY() - 0.4 - ball.getY();
		double dz = target.getZ() - child.getZ();
		ball.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.1F, 6.0F);
		child.getLookControl().setLookAt(target);
		level.addFreshEntity(ball);
		level.playSound(null, child.getX(), child.getY(), child.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F, 1.4F);
	}

	/** The children heap up a little wall of snow near the bell, if there is none there yet. */
	public static boolean buildFort(ServerLevel level, Villager child, RandomSource random) {
		Optional<BlockPos> found = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), child.blockPosition(), 48, PoiManager.Occupancy.ANY);
		if (found.isEmpty()) {
			return false;
		}
		BlockPos bell = found.get();
		int snow = 0;
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-10, -2, -10), bell.offset(10, 3, 10))) {
			if (level.getBlockState(pos).is(Blocks.SNOW_BLOCK) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
					&& !level.getBlockState(pos.below()).is(Blocks.SNOW_BLOCK)) {
				snow++;
			}
		}
		if (snow >= 3) {
			return false;
		}
		for (int tries = 0; tries < 12; tries++) {
			int dx = random.nextInt(15) - 7;
			int dz = random.nextInt(15) - 7;
			if (Math.abs(dx) < 4 && Math.abs(dz) < 4) {
				continue;
			}
			Direction along = Math.abs(dx) > Math.abs(dz) ? Direction.NORTH : Direction.EAST;
			BlockPos start = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bell.offset(dx, 0, dz));
			int built = 0;
			for (int i = -2; i <= 2; i++) {
				BlockPos pos = start.relative(along, i);
				pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
				if (Snow.isSnow(level.getBlockState(pos.below())) && !level.getBlockState(pos.below()).is(Blocks.SNOW_BLOCK)) {
					pos = pos.below();
				}
				if ((level.getBlockState(pos).isAir() || Snow.isSnow(level.getBlockState(pos))) && Math.abs(pos.getY() - bell.getY()) <= 3
						&& level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
					level.setBlockAndUpdate(pos, Blocks.SNOW_BLOCK.defaultBlockState());
					if (Math.abs(i) == 2 && level.getBlockState(pos.above()).isAir()) {
						level.setBlockAndUpdate(pos.above(), Blocks.SNOW_BLOCK.defaultBlockState());
					}
					built++;
				}
			}
			if (built >= 3) {
				level.playSound(null, start, SoundEvents.SNOW_PLACE, SoundSource.NEUTRAL, 1.0F, 1.0F);
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- the fishing contest

	/** Every third day of summer the village holds a fishing contest, from the morning till the sun goes down. */
	public static boolean isContestDay(long day, float year) {
		return year >= 1.0F && year < 2.0F && Math.floorMod(day, 3L) == 1L;
	}

	private static int fishCaught(ServerPlayer player) {
		return player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
	}

	private static void contest(ServerLevel level) {
		if (!SeasonConfig.get().villageChores || !SeasonClock.isRunning()) {
			return;
		}
		long day = Math.floorDiv(level.getDayTime(), 24000L);
		long time = Math.floorMod(level.getDayTime(), 24000L);
		if (!isContestDay(day, SeasonClock.year())) {
			CONTEST_START.clear();
			return;
		}
		if (contestDay != day) {
			contestDay = day;
			CONTEST_START.clear();
		}
		for (ServerPlayer player : level.players()) {
			if (!level.isVillage(player.blockPosition()) && level.getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(48.0)).isEmpty()) {
				continue;
			}
			if (time < 11500L && !CONTEST_START.containsKey(player.getUUID())) {
				CONTEST_START.put(player.getUUID(), fishCaught(player));
				player.displayClientMessage(Component.translatable("livingseasons.message.contest_begins", CONTEST_FISH), false);
			} else if (time >= 11800L && CONTEST_START.containsKey(player.getUUID())) {
				int caught = fishCaught(player) - CONTEST_START.remove(player.getUUID());
				if (caught >= CONTEST_FISH) {
					int prize = Math.min(16, caught / 2 + 1);
					player.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, prize));
					player.displayClientMessage(Component.translatable("livingseasons.message.contest_won", caught, prize), false);
					SeasonTriggers.happened(player, "fishing_contest");
				} else {
					player.displayClientMessage(Component.translatable("livingseasons.message.contest_over", caught), false);
				}
			}
		}
	}
}
