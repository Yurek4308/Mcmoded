package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Things to take outdoors: a thermos for hot tea, a sleeping bag for cold nights, a weather vane for the roof, and what an ice house
 * is good for in summer, ice cream and iced compote.
 */
public final class Gear {
	public static final net.minecraft.world.level.block.Block SLEEPING_BAG = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("sleeping_bag"),
			new SleepingBagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).sound(SoundType.WOOL).strength(0.2F).noOcclusion()
					.ignitedByLava().pushReaction(PushReaction.DESTROY)));
	public static final Item SLEEPING_BAG_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("sleeping_bag"),
			new BedItem(SLEEPING_BAG, new Item.Properties().stacksTo(1)));
	public static final net.minecraft.world.level.block.Block WEATHER_VANE = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("weather_vane"),
			new WeatherVaneBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).sound(SoundType.COPPER).strength(1.5F).noOcclusion()
					.requiresCorrectToolForDrops()));
	public static final Item WEATHER_VANE_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("weather_vane"),
			new BlockItem(WEATHER_VANE, new Item.Properties()));
	public static final BlockEntityType<WeatherVaneBlock.Vane> WEATHER_VANE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			LivingSeasons.id("weather_vane"), BlockEntityType.Builder.of(WeatherVaneBlock.Vane::new, WEATHER_VANE).build(null));
	public static final Item THERMOS = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("thermos"), new ThermosItem(new Item.Properties().stacksTo(1)));
	/** Made with ice kept from the winter. */
	public static final Item ICE_CREAM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("ice_cream"), new ColdTreatItem(
			new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(4).saturationModifier(0.4F).alwaysEdible().build())));
	public static final Item ICED_COMPOTE = SeasonItems.tea("iced_compote", TeaItem.Kind.ICED, 6, 3, 0.4F);

	/** What keeps ice from melting when packed around it: ice, snow, straw, wool, earth. Data packs can add sawdust and the like. */
	public static final TagKey<net.minecraft.world.level.block.Block> INSULATES_ICE = TagKey.create(Registries.BLOCK, LivingSeasons.id("insulates_ice"));

	private Gear() {
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(THERMOS);
			entries.accept(SLEEPING_BAG_ITEM);
			entries.accept(WEATHER_VANE_ITEM);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
			entries.accept(ICE_CREAM);
			entries.accept(ICED_COMPOTE);
		});
	}

	/** Hot tea goes cold in a bottle out in the frost, now and then a bottle. In a thermos it would stay hot. */
	static void coolDown(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator() || Body.feltBy(player) > 4.0F) {
			return;
		}
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			Item cold = stack.is(SeasonItems.HERB_TEA) ? SeasonItems.COLD_HERB_TEA : stack.is(SeasonItems.BERRY_TEA) ? SeasonItems.COLD_BERRY_TEA : null;
			if (cold != null && player.getRandom().nextInt(6) == 0) {
				stack.shrink(1);
				player.getInventory().placeItemBackInInventory(new ItemStack(cold));
				player.displayClientMessage(Component.translatable("livingseasons.thermos.tea_cooled"), true);
				return;
			}
		}
	}

	/**
	 * Ice keeps through the summer in an ice house: in a cellar out of the sun, or packed among other ice, snow, straw, wool or earth
	 * (the block tag livingseasons:insulates_ice).
	 * Anywhere else it melts away when it is warm.
	 */
	public static boolean meltsInTheWarmth(ServerLevel level, BlockPos pos, BlockState state) {
		if (!SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD || !state.is(Blocks.ICE)) {
			return false;
		}
		float warm = Climate.temperature(level, pos);
		if (warm < 4.0F) {
			return false;
		}
		if (level.getBrightness(LightLayer.SKY, pos) == 0 && level.getBrightness(LightLayer.BLOCK, pos) < 8) {
			// Down in the cellar.
			return false;
		}
		int packed = 0;
		for (Direction side : Direction.values()) {
			BlockState next = level.getBlockState(pos.relative(side));
			packed += next.is(INSULATES_ICE) ? 1 : 0;
		}
		return packed < 5 && level.getRandom().nextFloat() < Math.min(0.6F, (warm - 4.0F) / 25.0F);
	}

	/** Ice cream and the like: cold, sweet, and a help against the heat. */
	public static final class ColdTreatItem extends Item {
		ColdTreatItem(Properties properties) {
			super(properties);
		}

		@Override
		public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
			if (!level.isClientSide) {
				eater.addEffect(new MobEffectInstance(SeasonItems.REFRESHED, 4 * 1200));
				eater.removeEffect(SeasonItems.WARMED);
				if (eater instanceof ServerPlayer player) {
					Body.cool(player, 0.6F);
				}
			}
			return super.finishUsingItem(stack, level, eater);
		}
	}
}
