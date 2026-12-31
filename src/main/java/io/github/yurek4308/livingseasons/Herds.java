package io.github.yurek4308.livingseasons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Herds through the year. In spring the cows, sheep, pigs, goats and hens of a herd have their young by themselves, a few at a
 * time; in winter they hardly want any, and most of them turn away the food that would make them. Hares and foxes put on a white
 * coat for the winter and go brown again in spring.
 */
public final class Herds {
	private static final double AROUND = 40.0;
	/** No more of a kind than this near each other: a pen does not overflow. */
	public static final int MOST_IN_A_HERD = 10;
	/** A mother has young once in a spring at most: three days before she can have more. */
	private static final int RESTS = 72000;
	private static final String COAT = "livingseasons_summer_coat_";

	private Herds() {
	}

	/** Whether it is the time of the year for young: spring and the blossom after it. */
	public static boolean isSpring(float year) {
		return year >= 0.05F && year < 1.05F;
	}

	/** Whether it is the time of the year when animals want no young: the whole of winter. */
	public static boolean isWinter(float year) {
		return year >= 2.95F;
	}

	/** Farm animals that live in herds. */
	public static boolean isHerdAnimal(Animal animal) {
		return animal instanceof Cow || animal instanceof Sheep || animal instanceof Pig || animal instanceof Goat || animal instanceof Chicken;
	}

	/** Whether this animal turns away food that would make it want young: most of them do in winter, a different few each day. */
	public static boolean refusesInWinter(Animal animal) {
		Level level = animal.level();
		if (!SeasonConfig.get().seasonalYoung || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD || !isHerdAnimal(animal)
				|| !isWinter(SeasonClock.year()) || !SeasonClock.hasSeasons(level.getBiome(animal.blockPosition()).value())) {
			return false;
		}
		long day = Math.floorDiv(level.getDayTime(), 24000L);
		long mood = animal.getUUID().getLeastSignificantBits() * 31L + day * 0x9E3779B97F4A7C15L;
		return Math.floorMod(mood ^ mood >>> 29, 4L) != 0L;
	}

	/** Called when a player offers food: in winter most animals will not have it. */
	public static boolean turnsAway(Animal animal, Player player, ItemStack food) {
		if (animal.getAge() != 0 || !animal.isFood(food) || !refusesInWinter(animal)) {
			return false;
		}
		if (!animal.level().isClientSide) {
			player.displayClientMessage(Component.translatable("livingseasons.message.no_young_in_winter"), true);
		}
		return true;
	}

	/** In spring a mother of a herd near a player has her young. */
	static void spring(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (!SeasonConfig.get().seasonalYoung || !isSpring(SeasonClock.year())) {
			return;
		}
		RandomSource random = level.getRandom();
		List<Animal> adults = new ArrayList<>(level.getEntitiesOfClass(Animal.class, new AABB(player.blockPosition()).inflate(AROUND, 16.0, AROUND),
				animal -> isHerdAnimal(animal) && animal.isAlive() && !animal.isBaby() && animal.getAge() == 0
						&& SeasonClock.hasSeasons(level.getBiome(animal.blockPosition()).value())));
		Collections.shuffle(adults, new java.util.Random(random.nextLong()));
		for (Animal mother : adults) {
			if (random.nextInt(3) == 0 && haveYoung(level, mother) != null) {
				return;
			}
		}
	}

	/** The young of a mother with another of her kind close by, unless the herd is big already. */
	public static AgeableMob haveYoung(ServerLevel level, Animal mother) {
		if (mother.isBaby() || mother.getAge() != 0) {
			return null;
		}
		Animal partner = null;
		int herd = 0;
		for (Animal other : level.getEntitiesOfClass(Animal.class, mother.getBoundingBox().inflate(16.0, 4.0, 16.0), other -> other.getType() == mother.getType())) {
			herd++;
			if (other != mother && !other.isBaby() && other.distanceToSqr(mother) < 64.0) {
				partner = other;
			}
		}
		if (partner == null || herd > MOST_IN_A_HERD) {
			return null;
		}
		AgeableMob young = mother.getBreedOffspring(level, partner);
		if (young == null) {
			return null;
		}
		young.setBaby(true);
		young.moveTo(mother.getX(), mother.getY(), mother.getZ(), mother.getYRot(), 0.0F);
		level.addFreshEntityWithPassengers(young);
		mother.setAge(RESTS);
		level.broadcastEntityEvent(mother, (byte) 18);
		return young;
	}

	/** Hares and foxes near a player change their coat with the season, one now and one then. */
	static void coats(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		boolean on = SeasonConfig.get().winterCoats && SeasonClock.isRunning();
		float year = SeasonClock.year();
		RandomSource random = level.getRandom();
		AABB around = new AABB(player.blockPosition()).inflate(48.0, 24.0, 48.0);
		for (Rabbit rabbit : level.getEntitiesOfClass(Rabbit.class, around, Rabbit::isAlive)) {
			if (random.nextInt(3) == 0) {
				change(rabbit, on && winterCoat(level, rabbit, year));
			}
		}
		for (Fox fox : level.getEntitiesOfClass(Fox.class, around, Fox::isAlive)) {
			if (random.nextInt(3) == 0) {
				change(fox, on && winterCoat(level, fox, year));
			}
		}
	}

	/** White in winter where it snows. */
	private static boolean winterCoat(ServerLevel level, Animal animal, float year) {
		return year >= 2.9F && year < 3.8F && SeasonClock.hasSeasons(level.getBiome(animal.blockPosition()).value())
				&& SeasonClock.isCold(level.getBiome(animal.blockPosition()).value(), animal.blockPosition());
	}

	/** Puts the winter coat on, or takes it off again, remembering what the animal wore in summer. */
	public static void change(Animal animal, boolean winter) {
		String summer = null;
		for (String tag : animal.getTags()) {
			if (tag.startsWith(COAT)) {
				summer = tag.substring(COAT.length());
			}
		}
		if (animal instanceof Rabbit rabbit) {
			Rabbit.Variant now = rabbit.getVariant();
			if (winter && summer == null && now != Rabbit.Variant.WHITE && now != Rabbit.Variant.WHITE_SPLOTCHED && now != Rabbit.Variant.EVIL) {
				rabbit.addTag(COAT + now.id());
				rabbit.setVariant(Rabbit.Variant.WHITE);
			} else if (!winter && summer != null) {
				rabbit.removeTag(COAT + summer);
				try {
					rabbit.setVariant(Rabbit.Variant.byId(Integer.parseInt(summer)));
				} catch (NumberFormatException wrong) {
					rabbit.setVariant(Rabbit.Variant.BROWN);
				}
			}
		} else if (animal instanceof Fox fox) {
			if (winter && summer == null && fox.getVariant() == Fox.Type.RED) {
				fox.addTag(COAT + "red");
				fox.setVariant(Fox.Type.SNOW);
			} else if (!winter && summer != null) {
				fox.removeTag(COAT + summer);
				fox.setVariant(Fox.Type.RED);
			}
		}
	}

	/** Whether this animal wears its winter coat now. */
	public static boolean inWinterCoat(Animal animal) {
		return animal.getTags().stream().anyMatch(tag -> tag.startsWith(COAT));
	}
}
