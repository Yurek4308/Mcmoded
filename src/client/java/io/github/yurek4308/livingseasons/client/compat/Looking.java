package io.github.yurek4308.livingseasons.client.compat;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.Gear;
import io.github.yurek4308.livingseasons.Orchard;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SnowBricks;
import io.github.yurek4308.livingseasons.WinterThings;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the mod tells about a block or an animal under the crosshair, for Jade and WTHIT, and what it explains about its things for EMI and REI. */
public final class Looking {
	/** Things that are made or used in a way no recipe can show, with the key of their explanation. */
	public static final List<ItemLike> EXPLAINED = List.of(WinterThings.SNOW_BRICKS_ITEM, WinterThings.SKATES, WinterThings.PERCH, WinterThings.BURBOT,
			WinterThings.HOT_SPRING_STONE_ITEM, Gear.THERMOS, Gear.SLEEPING_BAG_ITEM, Gear.WEATHER_VANE_ITEM, Gear.ICE_CREAM, Items.APPLE, Items.ICE, ColdThings.SKIS, ColdThings.FISHING_NET_ITEM,
			io.github.yurek4308.livingseasons.HomeThings.FIREPLACE_ITEM, io.github.yurek4308.livingseasons.HomeThings.STRING_LIGHTS_ITEM,
			io.github.yurek4308.livingseasons.HomeThings.SNOWMAN_ITEM, io.github.yurek4308.livingseasons.Homestead.TILE_STOVE_ITEM,
			io.github.yurek4308.livingseasons.Homestead.SAUNA_STOVE_ITEM, io.github.yurek4308.livingseasons.Homestead.DRYING_RACK_ITEM,
			io.github.yurek4308.livingseasons.Homestead.ICE_SAW, io.github.yurek4308.livingseasons.Homestead.SNOW_GOGGLES,
			io.github.yurek4308.livingseasons.Homestead.BIRCH_WHISK, io.github.yurek4308.livingseasons.Homestead.HAY);

	private Looking() {
	}

	public static String keyOf(ItemLike thing) {
		return "livingseasons.info." + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(thing.asItem()).getPath();
	}

	public static ItemStack stackOf(ItemLike thing) {
		return new ItemStack(thing);
	}

	/** About a block: how warm it is right in front of it, and what it gives off, if anything. */
	public static List<Component> aboutBlock(Level level, BlockPos pos, BlockState state) {
		List<Component> lines = new ArrayList<>();
		if (!SeasonClock.isRunning()) {
			return lines;
		}
		float heat = Climate.heat(state);
		float cold = Climate.coldOf(state);
		if (heat > 0.0F) {
			lines.add(Component.translatable("livingseasons.look.warms", Math.round(heat)).withStyle(ChatFormatting.GOLD));
		} else if (cold > 0.0F) {
			lines.add(Component.translatable("livingseasons.look.cools", Math.round(cold)).withStyle(ChatFormatting.AQUA));
		}
		if (state.is(Orchard.HANGING_APPLE)) {
			lines.add(Component.translatable("livingseasons.look.apple." + state.getValue(Orchard.Hanging.RIPE)));
		} else if (state.is(Orchard.FALLEN_APPLE)) {
			lines.add(Component.translatable("livingseasons.look.fallen_apple." + state.getValue(Orchard.Fallen.ROT)));
		} else if (state.is(ColdThings.FISHING_NET)) {
			int caught = state.getValue(io.github.yurek4308.livingseasons.FishingNetBlock.CATCH);
			lines.add(Component.translatable(caught == 0 ? "livingseasons.look.net_empty" : "livingseasons.look.net", caught).withStyle(ChatFormatting.AQUA));
		} else if (state.getBlock() instanceof io.github.yurek4308.livingseasons.FireplaceBlock) {
			int left = io.github.yurek4308.livingseasons.FireplaceBlock.minutesLeft(state);
			lines.add(Component.translatable(left == 0 ? "livingseasons.look.fireplace_empty" : "livingseasons.look.fireplace", left).withStyle(ChatFormatting.GOLD));
			if (state.getBlock() instanceof io.github.yurek4308.livingseasons.TileStoveBlock && state.getValue(io.github.yurek4308.livingseasons.TileStoveBlock.WARMTH) > 0) {
				lines.add(Component.translatable("livingseasons.look.tiles_warm", Math.round(100.0F * state.getValue(io.github.yurek4308.livingseasons.TileStoveBlock.WARMTH)
						/ io.github.yurek4308.livingseasons.TileStoveBlock.MOST_WARMTH)).withStyle(ChatFormatting.GOLD));
			}
		} else if (state.is(io.github.yurek4308.livingseasons.Homestead.DRYING_RACK) && state.getValue(io.github.yurek4308.livingseasons.DryingRackBlock.COUNT) > 0) {
			lines.add(state.getValue(io.github.yurek4308.livingseasons.DryingRackBlock.DRY) ? Component.translatable("livingseasons.look.dried")
					: Component.translatable("livingseasons.look.drying", Math.round(100.0F * state.getValue(io.github.yurek4308.livingseasons.DryingRackBlock.DRYING)
							/ io.github.yurek4308.livingseasons.DryingRackBlock.DONE)));
		} else if (state.is(io.github.yurek4308.livingseasons.WildLife.NEST)) {
			lines.add(Component.translatable("livingseasons.look.nest", state.getValue(io.github.yurek4308.livingseasons.NestBlock.EGGS)).withStyle(ChatFormatting.AQUA));
		} else if (state.is(ColdThings.RINK_ICE)) {
			lines.add(Component.translatable("livingseasons.look.rink").withStyle(ChatFormatting.AQUA));
		} else if (state.is(WinterThings.GLAZE)) {
			lines.add(Component.translatable("livingseasons.look.glaze").withStyle(ChatFormatting.AQUA));
		} else if (SnowBricks.isSnowWall(state) && SnowBricks.isInIgloo(level, pos.above())) {
			lines.add(Component.translatable("livingseasons.look.igloo"));
		}
		lines.add(Component.translatable("livingseasons.look.temperature", degrees(Climate.temperature(level, pos.above()))).withStyle(ChatFormatting.GRAY));
		return lines;
	}

	/** About an animal or a person: how warm the air is around it. */
	public static List<Component> aboutEntity(Entity entity) {
		List<Component> lines = new ArrayList<>();
		if (entity instanceof io.github.yurek4308.livingseasons.BrownBear bear && bear.isHibernating()) {
			lines.add(Component.translatable("livingseasons.look.bear_asleep").withStyle(ChatFormatting.RED));
		}
		if (SeasonClock.isRunning() && entity instanceof LivingEntity) {
			lines.add(Component.translatable("livingseasons.look.temperature", degrees(Climate.temperature(entity.level(), BlockPos.containing(entity.getEyePosition()))))
					.withStyle(ChatFormatting.GRAY));
		}
		return lines;
	}

	private static String degrees(float temperature) {
		return String.format(Locale.ROOT, "%+.0f", temperature);
	}
}
