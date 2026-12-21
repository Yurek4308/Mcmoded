package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import io.github.yurek4308.livingseasons.mixin.DispenserBlockAccessor;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Kinds of honey. Each is the honey bottle of the game with a mark of its own, so that every recipe and every other mod
 * still takes it. Which one the bees have made depends on what blooms around their hive, and on the time of the year.
 */
public enum Honey implements StringRepresentable {
	/** From cherries, azaleas and flowering trees. Good for the health. */
	MAY("may", 0.55F, 1.15F),
	/** From leafy woods in early summer. Good against the cold. */
	LINDEN("linden", 0.95F, 1.5F),
	/** From many kinds of flowers. */
	MEADOW("meadow", 0.6F, 2.5F),
	SUNFLOWER("sunflower", 1.2F, 2.3F),
	/** Dark, from the heath below spruces and dark oaks at the end of the summer. */
	HEATHER("heather", 1.6F, 2.6F);

	private static final int REACH = 10;
	private static final int BELOW = 4;
	private static final int ABOVE = 8;
	private static final int FULL = 5;
	/** With less than this in bloom it is just honey. */
	private static final int ENOUGH = 12;
	private static final int KINDS_OF_A_MEADOW = 3;
	private static final int MINUTE = 1200;

	public static final Codec<Honey> CODEC = StringRepresentable.fromEnum(Honey::values);
	public static final DataComponentType<Honey> KIND = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("honey"),
			DataComponentType.<Honey>builder().persistent(CODEC)
					.networkSynchronized(ByteBufCodecs.VAR_INT.map(index -> values()[Math.floorMod(index, values().length)], Honey::ordinal)).build());

	public final String id;
	private final float begins;
	private final float ends;

	Honey(String id, float begins, float ends) {
		this.id = id;
		this.begins = begins;
		this.ends = ends;
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	private boolean isInSeason(float year) {
		return year >= begins && year < ends;
	}

	/** The kind in this bottle, or null for plain honey. */
	@Nullable
	public static Honey in(ItemStack bottle) {
		return bottle.get(KIND);
	}

	public ItemStack bottle() {
		ItemStack bottle = new ItemStack(Items.HONEY_BOTTLE);
		bottle.set(KIND, this);
		bottle.set(DataComponents.ITEM_NAME, Component.translatable("livingseasons.honey." + id));
		return bottle;
	}

	/** A bottle of what the bees of this hive have gathered. */
	public static ItemStack from(Level level, BlockPos hive) {
		Honey kind = SeasonConfig.get().kindsOfHoney && level.dimension() == Level.OVERWORLD && SeasonClock.isRunning() ? blooming(level, hive) : null;
		return kind == null ? new ItemStack(Items.HONEY_BOTTLE) : kind.bottle();
	}

	@Nullable
	private static Honey blooming(Level level, BlockPos hive) {
		int[] score = new int[values().length];
		Set<Block> meadow = new HashSet<>();
		int flowers = 0;
		for (BlockPos pos : BlockPos.betweenClosed(hive.offset(-REACH, -BELOW, -REACH), hive.offset(REACH, ABOVE, REACH))) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			if (state.is(SeasonTags.BLOSSOMS)) {
				score[MAY.ordinal()] += 3;
			} else if (state.is(Blocks.SUNFLOWER)) {
				// Both halves count.
				score[SUNFLOWER.ordinal()] += 4;
			} else if (state.getBlock() instanceof LeavesBlock) {
				if (state.is(SeasonTags.HEATH)) {
					score[HEATHER.ordinal()]++;
				} else if (BareTrees.sheds(state.getBlock())) {
					score[LINDEN.ordinal()]++;
				}
			} else if (state.is(SeasonTags.HEATH)) {
				score[HEATHER.ordinal()] += 3;
			} else if (state.is(BlockTags.FLOWERS)) {
				meadow.add(state.getBlock());
				flowers++;
			}
		}
		score[LINDEN.ordinal()] /= 4;
		score[HEATHER.ordinal()] /= 3;
		score[MEADOW.ordinal()] = meadow.size() < KINDS_OF_A_MEADOW ? 0 : meadow.size() * 4 + flowers;
		Honey best = null;
		int most = ENOUGH - 1;
		for (Honey honey : values()) {
			if (honey.isInSeason(SeasonClock.year()) && score[honey.ordinal()] > most) {
				most = score[honey.ordinal()];
				best = honey;
			}
		}
		return best;
	}

	/** What this kind does besides curing a poisoning, like all honey. */
	public void help(LivingEntity eater) {
		eater.addEffect(switch (this) {
			case MAY -> new MobEffectInstance(MobEffects.REGENERATION, 100);
			case LINDEN -> new MobEffectInstance(SeasonItems.WARMED, 4 * MINUTE);
			case MEADOW -> new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40 * 20);
			case SUNFLOWER -> new MobEffectInstance(MobEffects.DIG_SPEED, 40 * 20);
			case HEATHER -> new MobEffectInstance(SeasonItems.REFRESHED, 4 * MINUTE);
		});
		if (this == LINDEN && eater instanceof ServerPlayer player) {
			Body.warm(player, 0.25F);
		}
	}

	private static boolean isFull(BlockState state) {
		return state.is(BlockTags.BEEHIVES) && state.getBlock() instanceof BeehiveBlock && state.hasProperty(BeehiveBlock.HONEY_LEVEL)
				&& state.getValue(BeehiveBlock.HONEY_LEVEL) >= FULL;
	}

	/** Takes honey out of a hive like the dispenser of the game does, but of the right kind. */
	private static final class Harvest extends OptionalDispenseItemBehavior {
		@Override
		protected ItemStack execute(BlockSource source, ItemStack bottles) {
			BlockPos pos = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
			BlockState hive = source.level().getBlockState(pos);
			ItemStack honey = from(source.level(), pos);
			((BeehiveBlock) hive.getBlock()).releaseBeesAndResetHoneyLevel(source.level(), hive, pos, null, BeehiveBlockEntity.BeeReleaseStatus.BEE_RELEASED);
			setSuccess(true);
			return consumeWithRemainder(source, bottles, honey);
		}
	}

	static void init() {
		DispenseItemBehavior usual = DispenserBlockAccessor.livingseasons$behaviors().getOrDefault(Items.GLASS_BOTTLE, DispenseItemBehavior.NOOP);
		DispenseItemBehavior harvest = new Harvest();
		DispenserBlock.registerBehavior(Items.GLASS_BOTTLE, (source, bottles) ->
				isFull(source.level().getBlockState(source.pos().relative(source.state().getValue(DispenserBlock.FACING))))
						? harvest.dispense(source, bottles) : usual.dispense(source, bottles));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries ->
				entries.addAfter(Items.HONEY_BOTTLE, Arrays.stream(values()).map(Honey::bottle).toList()));
	}
}
