package io.github.yurek4308.livingseasons;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * What 1.14 brought: the household and one's health through the year. Colds caught wet in the frost, the bath house that sees
 * them off, food put by for the winter, an ice house, crops each in its season, hay for the herds, the tiled stove, snow glare
 * and snow goggles, and snowballs gathered by hand.
 */
public final class Homestead {
	/** A cold: sneezing and coughing, a little slower, for a couple of days. */
	public static final Holder<MobEffect> CHILL = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("chill"),
			new MobEffect(MobEffectCategory.HARMFUL, 0x9AB8C8) {
			}.addAttributeModifier(Attributes.MOVEMENT_SPEED, LivingSeasons.id("chill_slowness"), -0.08, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.ATTACK_SPEED, LivingSeasons.id("chill_weakness"), -0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	/** After a good steam bath: full of strength. */
	public static final Holder<MobEffect> VIGOR = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("vigor"),
			new MobEffect(MobEffectCategory.BENEFICIAL, 0xE0784A) {
			}.addAttributeModifier(Attributes.MOVEMENT_SPEED, LivingSeasons.id("vigor_speed"), 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.ATTACK_SPEED, LivingSeasons.id("vigor_strength"), 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.BLOCK_BREAK_SPEED, LivingSeasons.id("vigor_work"), 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	public static final Block TILE_STOVE = block("tile_stove", new TileStoveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW)
			.instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(2.0F, 6.0F).sound(SoundType.STONE)
			.lightLevel(state -> state.getValue(FireplaceBlock.LIT) ? 8 : 0)));
	public static final Block SAUNA_STOVE = block("sauna_stove", new SaunaStoveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
			.instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(2.0F, 6.0F).sound(SoundType.STONE)
			.lightLevel(state -> state.getValue(FireplaceBlock.LIT) ? 10 : 0).noOcclusion()));
	public static final Block DRYING_RACK = block("drying_rack", new DryingRackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
			.strength(0.6F).sound(SoundType.WOOD).noOcclusion().randomTicks().ignitedByLava()));
	public static final Item TILE_STOVE_ITEM = item("tile_stove", new BlockItem(TILE_STOVE, new Item.Properties()));
	public static final Item SAUNA_STOVE_ITEM = item("sauna_stove", new BlockItem(SAUNA_STOVE, new Item.Properties()));
	public static final Item DRYING_RACK_ITEM = item("drying_rack", new BlockItem(DRYING_RACK, new Item.Properties()));

	public static final Item BIRCH_WHISK = item("birch_whisk", new Item(new Item.Properties().durability(24)));
	public static final Item ICE_SAW = item("ice_saw", new IceSawItem(new Item.Properties().durability(180)));
	public static final Item SNOW_GOGGLES = item("snow_goggles", new SnowGogglesItem(new Item.Properties().stacksTo(1)));
	public static final Item HAY = item("hay", new Item(new Item.Properties()));
	public static final Item JAM = item("jam", food(6, 0.5F, true));
	public static final Item PICKLES = item("pickles", food(5, 0.7F, true));
	public static final Item DRIED_MUSHROOMS = item("dried_mushrooms", food(3, 0.5F, false));
	public static final Item DRIED_FISH = item("dried_fish", food(5, 0.7F, false));
	public static final Item SMOKED_MEAT = item("smoked_meat", food(9, 1.0F, false));
	public static final Item SMOKED_FISH = item("smoked_fish", food(7, 0.9F, false));

	/** How long a cold lasts: two days. */
	public static final int CHILL_LASTS = 48000;
	public static final int VIGOR_LASTS = 3 * 1200;
	/** Seconds wet and cold before a cold may come. */
	public static final float CATCHES = 120.0F;
	/** Seconds in the steam before it has done its good. */
	public static final float STEAMED = 20.0F;
	private static final Map<UUID, Float> EXPOSED = new HashMap<>();
	private static final Map<UUID, Float> IN_STEAM = new HashMap<>();
	/** Bites the herds have taken of each bale of hay this winter. */
	private static final Map<Long, Integer> BITTEN = new HashMap<>();
	public static final int BITES_PER_BALE = 12;

	private Homestead() {
	}

	private static Block block(String name, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	private static Item item(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), item);
	}

	/** Food put by: it does not go off. Jam and pickles leave their bottle. */
	private static Item food(int nutrition, float saturation, boolean bottled) {
		FoodProperties.Builder food = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation);
		if (bottled) {
			food.usingConvertsTo(Items.GLASS_BOTTLE);
		}
		return new Item(new Item.Properties().food(food.build()).stacksTo(bottled ? 16 : 64));
	}

	static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
			entries.accept(TILE_STOVE_ITEM);
			entries.accept(SAUNA_STOVE_ITEM);
			entries.accept(DRYING_RACK_ITEM);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(ICE_SAW);
			entries.accept(BIRCH_WHISK);
			entries.accept(SNOW_GOGGLES);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
			for (Item food : new Item[] {JAM, PICKLES, DRIED_MUSHROOMS, DRIED_FISH, SMOKED_MEAT, SMOKED_FISH}) {
				entries.accept(food);
			}
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(HAY));
		UseBlockCallback.EVENT.register(Homestead::gatherSnow);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> entity instanceof Animal animal ? milk(player, level, hand, animal) : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !(level instanceof ServerLevel server) || !IceSawItem.cut(server, player, pos, state));
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> mow(level, player, pos, state));
		EntitySleepEvents.STOP_SLEEPING.register((entity, bed) -> {
			if (entity instanceof ServerPlayer player && Climate.temperature(player.level(), player.blockPosition()) >= WARM_BED) {
				cure(player);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(Homestead::tick));
	}

	/** A night in a warm bed sees a cold off. */
	public static final float WARM_BED = 16.0F;

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		if (!overworld.tickRateManager().runsNormally()) {
			return;
		}
		SaunaStoveBlock.tick(overworld);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isSpectator()) {
				continue;
			}
			int beat = player.tickCount + player.getId() * 13;
			if (beat % 20 == 9) {
				steam(player, 1.0F);
				catchCold(player, 1.0F);
			}
			if (beat % 40 == 17 && player.hasEffect(CHILL)) {
				sneeze(player);
			}
			if (beat % 600 == 223) {
				feedSheep(player);
			}
		}
	}

	// ---------------------------------------------------------------- colds

	/** Wet through and cold, a player catches a cold after a while. */
	public static void catchCold(ServerPlayer player, float seconds) {
		UUID id = player.getUUID();
		if (!SeasonConfig.get().colds || player.isCreative() || player.hasEffect(CHILL) || player.hasEffect(VIGOR)) {
			EXPOSED.remove(id);
			return;
		}
		boolean exposed = Body.soaked(player) > 0.4F && Body.heat(player) < 0.8F;
		float was = EXPOSED.getOrDefault(id, 0.0F);
		float now = exposed ? was + seconds : Math.max(0.0F, was - seconds * 0.5F);
		if (now >= CATCHES && player.getRandom().nextInt(3) == 0) {
			player.addEffect(new MobEffectInstance(CHILL, CHILL_LASTS, 0, false, false, true));
			player.displayClientMessage(Component.translatable("livingseasons.message.caught_cold"), true);
			SeasonTriggers.happened(player, "caught_cold");
			now = 0.0F;
		}
		EXPOSED.put(id, now);
	}

	/** Seconds wet and cold so far, for the tests. */
	public static float exposure(ServerPlayer player) {
		return EXPOSED.getOrDefault(player.getUUID(), 0.0F);
	}

	private static void sneeze(ServerPlayer player) {
		if (player.getRandom().nextInt(12) != 0) {
			return;
		}
		ServerLevel level = player.serverLevel();
		boolean cough = player.getRandom().nextInt(3) == 0;
		level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), cough ? SeasonSounds.COUGH : SeasonSounds.SNEEZE, SoundSource.PLAYERS,
				0.8F, 0.9F + player.getRandom().nextFloat() * 0.25F);
		var look = player.getLookAngle();
		level.sendParticles(ParticleTypes.SPIT, player.getX() + look.x * 0.4, player.getEyeY() - 0.1, player.getZ() + look.z * 0.4, cough ? 2 : 6,
				0.08, 0.05, 0.08, 0.05);
	}

	/** Honey, a steam bath or a warm bed: the cold is gone. */
	public static void cure(LivingEntity entity) {
		entity.removeEffect(CHILL);
	}

	/** Hot tea: half of what is left of the cold. */
	public static void ease(LivingEntity entity) {
		MobEffectInstance chill = entity.getEffect(CHILL);
		if (chill != null) {
			int left = chill.getDuration() / 2;
			entity.removeEffect(CHILL);
			if (left > 200) {
				entity.addEffect(new MobEffectInstance(CHILL, left, 0, false, false, true));
			}
		}
	}

	// ---------------------------------------------------------------- the bath house

	/** The steaming stove in the same closed room as the player, near enough, or null. */
	public static BlockPos steamingStove(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		Rooms.Room room = Rooms.around(level, player.blockPosition());
		if (room == null) {
			return null;
		}
		for (Rooms.Source source : room.sources()) {
			if (SaunaStoveBlock.isSteaming(level, source.pos()) && source.pos().distSqr(player.blockPosition()) < 64.0) {
				return source.pos();
			}
		}
		return null;
	}

	/** A while in the steam warms one through: a cold goes, and strength comes. The whisk makes it twice as good. */
	public static void steam(ServerPlayer player, float seconds) {
		UUID id = player.getUUID();
		BlockPos stove = steamingStove(player);
		if (stove == null) {
			IN_STEAM.remove(id);
			return;
		}
		float now = IN_STEAM.getOrDefault(id, 0.0F) + seconds;
		Body.warm(player, 0.05F * seconds);
		if (now >= STEAMED) {
			cure(player);
			boolean whisked = player.getMainHandItem().is(BIRCH_WHISK) || player.getOffhandItem().is(BIRCH_WHISK);
			player.addEffect(new MobEffectInstance(VIGOR, whisked ? 2 * VIGOR_LASTS : VIGOR_LASTS, 0, false, true, true));
			if (whisked) {
				player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 0, false, true, true));
				ItemStack whisk = player.getMainHandItem().is(BIRCH_WHISK) ? player.getMainHandItem() : player.getOffhandItem();
				whisk.hurtAndBreak(1, player, player.getMainHandItem().is(BIRCH_WHISK) ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
				player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AZALEA_LEAVES_HIT, SoundSource.PLAYERS, 1.0F, 0.9F);
			}
			player.displayClientMessage(Component.translatable("livingseasons.message.steamed"), true);
			SeasonTriggers.happened(player, "sauna");
			now = -60.0F;
		}
		IN_STEAM.put(id, now);
	}

	// ---------------------------------------------------------------- snow by hand

	/** An empty hand on snow gathers a snowball, and the hand gets cold. */
	public static InteractionResult gatherSnow(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		// With an empty hand, or one already holding snowballs: the first one scooped up lands in the hand, and more go on it.
		ItemStack held = player.getMainHandItem();
		boolean free = held.isEmpty() || held.is(Items.SNOWBALL) && held.getCount() < held.getMaxStackSize();
		if (hand != InteractionHand.MAIN_HAND || !free || player.isSpectator() || !player.mayBuild()) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		BlockState left;
		if (state.is(Blocks.SNOW_BLOCK)) {
			left = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 7);
		} else if (state.getBlock() instanceof SnowLayerBlock || state.getBlock() instanceof RoofSnowBlock) {
			int layers = state.getValue(BlockStateProperties.LAYERS);
			left = layers > 1 ? state.setValue(BlockStateProperties.LAYERS, layers - 1) : Blocks.AIR.defaultBlockState();
		} else {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			level.setBlockAndUpdate(pos, left);
			player.getInventory().placeItemBackInInventory(new ItemStack(Items.SNOWBALL));
			level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.PLAYERS, 0.6F, 1.2F);
			if (player instanceof ServerPlayer server) {
				Body.touchSnow(server);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	// ---------------------------------------------------------------- hay

	/** Whether it is the time of the year when the herds need hay: winter, and snow on the ground. */
	public static boolean needsHay(Level level, BlockPos pos) {
		return SeasonConfig.get().hayForHerds && SeasonClock.isRunning() && level.dimension() == Level.OVERWORLD && Herds.isWinter(SeasonClock.year())
				&& SeasonClock.hasSeasons(level.getBiome(pos).value());
	}

	/** A bale of hay within six blocks, or null. */
	public static BlockPos hayNear(Level level, BlockPos pos) {
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-6, -2, -6), pos.offset(6, 2, 6))) {
			if (level.getBlockState(near).is(Blocks.HAY_BLOCK)) {
				return near.immutable();
			}
		}
		return null;
	}

	/** An animal eats some of the hay; a bale lasts a dozen meals. */
	public static void bite(Level level, BlockPos hay) {
		int bites = BITTEN.merge(hay.asLong(), 1, Integer::sum);
		if (bites >= BITES_PER_BALE) {
			BITTEN.remove(hay.asLong());
			level.destroyBlock(hay, false);
		}
	}

	/** In winter a cow with no hay near gives no milk. */
	public static InteractionResult milk(Player player, Level level, InteractionHand hand, Animal animal) {
		if (!(animal instanceof Cow) || animal instanceof MushroomCow || animal.isBaby() || !player.getItemInHand(hand).is(Items.BUCKET)
				|| !needsHay(level, animal.blockPosition())) {
			return InteractionResult.PASS;
		}
		BlockPos hay = hayNear(level, animal.blockPosition());
		if (hay != null) {
			if (!level.isClientSide) {
				bite(level, hay);
			}
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			player.displayClientMessage(Component.translatable("livingseasons.message.needs_hay"), true);
		}
		return InteractionResult.FAIL;
	}

	/** In winter sheep cannot find grass under the snow: near hay, a shorn one grows its wool again now and then. */
	private static void feedSheep(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (!needsHay(level, player.blockPosition())) {
			return;
		}
		for (Sheep sheep : level.getEntitiesOfClass(Sheep.class, new AABB(player.blockPosition()).inflate(40.0, 12.0, 40.0), Sheep::isSheared)) {
			BlockPos hay = level.getRandom().nextInt(4) == 0 ? hayNear(level, sheep.blockPosition()) : null;
			if (hay != null) {
				sheep.setSheared(false);
				bite(level, hay);
			}
		}
	}

	/** Grass cut with shears in summer dries into hay. */
	public static void mow(Level level, Player player, BlockPos pos, BlockState state) {
		if (level.isClientSide || !(player.getMainHandItem().getItem() instanceof ShearsItem) || !SeasonConfig.get().hayForHerds
				|| !(state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN))
				|| !SeasonClock.isRunning() || SeasonClock.year() < 0.9F || SeasonClock.year() >= 2.6F) {
			return;
		}
		Block.popResource(level, pos, new ItemStack(HAY));
	}
}
