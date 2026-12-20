package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How warm and how thirsty every player is. Clothes decide how much cold and how much heat one can stand for as long
 * as one likes. In harder frost the body cools down bit by bit, in the blazing sun it heats up, and both pass again
 * in a better place: by the fire, or in the shade and in the water. Heat also makes thirsty.
 */
public final class Body {
	/** Each point of warmth lets one stand this many degrees more. */
	public static final float DEGREES_PER_WARMTH = 4.0F;
	/** Somebody without any warm clothes is fine down to this temperature. */
	private static final float BARE_COMFORT = -7.0F;
	/** And up to this one. */
	private static final float BARE_HEAT = 35.0F;
	private static final float LEATHER_WARMTH = 1.0F;
	private static final float ARMOR_WARMTH = 1.5F;
	private static final float TEA_WARMTH = 2.5F;
	private static final float TEA_COOLNESS = 4.0F;
	private static final float FIREPROOF = 40.0F;
	/** Down there one sweats less than the thermometer says. */
	private static final float NETHER_THIRST = 0.6F;
	/** Degrees too cold or too hot, times seconds, until somebody is frozen through or has a heatstroke. */
	private static final float STAMINA = 1100.0F;
	private static final float HEAT_STAMINA = 1500.0F;
	/** Below this share of warmth the frost shows. */
	private static final float SHIVERING = 0.6F;
	/** Above this share of heat one gets slow. */
	private static final float EXHAUSTED = 0.45F;
	/** Bare hands get clumsy below this temperature. */
	private static final float COLD_HANDS = -4.0F;
	/** Nobody sweats below this temperature. */
	private static final float SWEATING = 24.0F;
	private static final float PARCHED = 0.25F;
	private static final int INTERVAL = 10;
	private static final int TELL_INTERVAL = 40;
	/** What {@link SeasonConfig#thirst} means. */
	public static final int THIRST_IN_HEAT = 1;
	public static final int THIRST_ALWAYS = 2;

	private static final ResourceLocation NUMB = LivingSeasons.id("numb_hands");
	private static final ResourceLocation LANGUID = LivingSeasons.id("languid");
	private static final ResourceKey<DamageType> HEATSTROKE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("heatstroke"));
	private static final ResourceKey<DamageType> THIRST = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("thirst"));
	@SuppressWarnings("deprecation")
	private static final AttachmentType<Float> WATER = AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT)
			.buildAndRegister(LivingSeasons.id("water"));

	/** The state of one player. All numbers but the temperatures go from 0 to 1. */
	private static final class State {
		float heat = 1.0F;
		float swelter;
		float water = 1.0F;
		float soaked;
		float sun;
		float felt = 15.0F;
		float comfort = BARE_COMFORT;
		float hottest = BARE_HEAT;
		float numbness;
		float languor;
		BodyPayload told;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	private Body() {
	}

	static void init() {
		// Loading the class registers what players remember.
	}

	static void clear() {
		STATES.clear();
	}

	static void forget(ServerPlayer player) {
		STATES.remove(player.getUUID());
	}

	private static State of(ServerPlayer player) {
		return STATES.computeIfAbsent(player.getUUID(), id -> {
			State state = new State();
			Float water = ((AttachmentTarget) player).getAttached(WATER);
			state.water = water == null ? 1.0F : Mth.clamp(water, 0.0F, 1.0F);
			return state;
		});
	}

	public static float heat(ServerPlayer player) {
		return of(player).heat;
	}

	/** 0 for fine, 1 for a heatstroke. */
	public static float swelter(ServerPlayer player) {
		return of(player).swelter;
	}

	/** 1 for not thirsty at all. */
	public static float water(ServerPlayer player) {
		return of(player).water;
	}

	/** For tests and commands: how hot and how thirsty somebody is from now on. */
	public static void set(ServerPlayer player, float swelter, float water) {
		State state = of(player);
		state.swelter = Mth.clamp(swelter, 0.0F, 1.0F);
		state.water = Mth.clamp(water, 0.0F, 1.0F);
		remember(player, state);
		tell(player, state, true);
	}

	/** Hot tea, for example. */
	static void warm(ServerPlayer player, float share) {
		State state = of(player);
		state.heat = Math.min(1.0F, state.heat + share);
		player.setTicksFrozen(Math.round(player.getTicksFrozen() * (1.0F - share)));
	}

	/** A cold drink, for example. */
	static void cool(ServerPlayer player, float share) {
		State state = of(player);
		state.swelter = Math.max(0.0F, state.swelter - share);
	}

	// Drinking ---------------------------------------------------------------------------------------

	/** How much thirst something takes away when it has been drunk or eaten. */
	public static float waterIn(ItemStack stack) {
		return stack.is(SeasonTags.DRINKS) ? 0.35F : stack.is(SeasonTags.JUICY) ? 0.15F : stack.is(SeasonTags.FRUITS) ? 0.06F : 0.0F;
	}

	/** Called for everything that a player has finished drinking or eating. */
	public static void swallow(ServerPlayer player, ItemStack stack) {
		if (stack.is(SeasonTags.COLD_FOOD)) {
			State state = of(player);
			state.swelter = Math.max(0.0F, state.swelter - 0.12F);
			state.heat = Math.max(0.0F, state.heat - 0.05F);
		} else if (stack.is(SeasonTags.DRINKS)) {
			cool(player, 0.06F);
		}
		drink(player, waterIn(stack));
	}

	static void drink(ServerPlayer player, float share) {
		if (share > 0.0F) {
			State state = of(player);
			state.water = Math.min(1.0F, state.water + share);
			remember(player, state);
			tell(player, state, true);
		}
	}

	/** Water over the head, as from a splash bottle. The wet clothes go on cooling for a while. */
	public static void soak(ServerPlayer player, float share) {
		State state = of(player);
		state.soaked = Math.min(1.0F, state.soaked + share);
		state.swelter = Math.max(0.0F, state.swelter - 0.25F * share);
		tell(player, state, true);
	}

	static boolean isThirsty(ServerPlayer player) {
		return SeasonConfig.get().thirst > 0 && of(player).water < 0.98F;
	}

	private static void remember(ServerPlayer player, State state) {
		((AttachmentTarget) player).setAttached(WATER, state.water);
	}

	// Clothes ----------------------------------------------------------------------------------------

	/** How well somebody is dressed against the cold. */
	public static float warmthOf(LivingEntity entity) {
		float warmth = 0.0F;
		for (ItemStack worn : Wardrobe.all(entity)) {
			warmth += worn.getItem() instanceof ClothesItem item ? item.warmth : 0.0F;
		}
		for (ItemStack armor : entity.getArmorSlots()) {
			warmth += warmthOf(armor);
		}
		return warmth;
	}

	/** How warm a piece of armour is. Leather warms by itself, and any armour does with wool or fur inside. */
	public static float warmthOf(ItemStack armor) {
		Lining lining = Lining.in(armor);
		return (armor.is(SeasonTags.WARM_ARMOR) ? ARMOR_WARMTH : armor.is(ItemTags.FREEZE_IMMUNE_WEARABLES) ? LEATHER_WARMTH : 0.0F)
				+ (lining == null ? 0.0F : lining.kind().warmth);
	}

	/** The lowest temperature somebody can stand for as long as they like, in degrees Celsius. */
	public static float comfortOf(LivingEntity entity, float soaked) {
		float warmth = warmthOf(entity) * (1.0F - 0.75F * soaked) + (entity.hasEffect(SeasonItems.WARMED) ? TEA_WARMTH : 0.0F);
		return BARE_COMFORT + 6.0F * soaked - DEGREES_PER_WARMTH * (warmth + 0.6F * Climate.carriedWarmth(entity));
	}

	/** The highest temperature somebody can stand for as long as they like. Wool and armour make it worse, wet clothes help. */
	public static float hottestOf(LivingEntity entity, float soaked) {
		float airy = 0.0F;
		for (ItemStack worn : Wardrobe.all(entity)) {
			airy += worn.getItem() instanceof ClothesItem item ? item.airy : 0.0F;
		}
		for (ItemStack armor : entity.getArmorSlots()) {
			airy -= armor.isEmpty() ? 0.0F : armor.is(SeasonTags.HEATPROOF_ARMOR) ? -0.5F : armor.is(SeasonTags.WARM_ARMOR) ? 1.5F : 0.75F;
			Lining lining = Lining.in(armor);
			airy += lining == null ? 0.0F : lining.kind().airy;
		}
		return BARE_HEAT + airy + 8.0F * soaked + (entity.hasEffect(MobEffects.FIRE_RESISTANCE) ? FIREPROOF : 0.0F) + (entity.hasEffect(SeasonItems.REFRESHED) ? TEA_COOLNESS : 0.0F)
				- (entity.hasEffect(SeasonItems.WARMED) ? TEA_COOLNESS : 0.0F);
	}

	/** How much sun falls on somebody, 0 in the shade to 1 at noon. A straw hat is a little shade to carry along. */
	public static float sunOn(LivingEntity entity) {
		float sun = Climate.sun(entity.level(), BlockPos.containing(entity.getEyePosition()));
		return Wardrobe.worn(entity, Clothes.HAT).is(SeasonItems.STRAW_HAT) ? sun * 0.25F : sun;
	}

	/** How warm or cold it feels to this player. A scarf keeps out half of the wind, and water takes away warmth quickly. */
	public static float feltBy(LivingEntity entity) {
		Level level = entity.level();
		BlockPos pos = BlockPos.containing(entity.getEyePosition());
		float felt = Climate.feltTemperature(level, pos, Wardrobe.worn(entity, Clothes.SCARF).is(SeasonItems.SCARF) ? 0.5F : 1.0F);
		felt += Climate.SUN_DEGREES * sunOn(entity);
		if (!entity.isInWater()) {
			return felt;
		}
		return felt < 14.0F ? Math.min(felt, 4.0F) - 24.0F : felt - 12.0F;
	}

	// Living -----------------------------------------------------------------------------------------

	static void tick(MinecraftServer server) {
		SeasonConfig config = SeasonConfig.get();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			State state = of(player);
			boolean mortal = !player.isSpectator() && !player.isCreative() && player.isAlive();
			boolean freezes = mortal && config.freezingPlayers;
			boolean sweats = mortal && config.overheatingPlayers;
			if (player.tickCount % INTERVAL == 0) {
				feel(player, state);
				state.heat = freezes ? cooled(state) : 1.0F;
				state.swelter = sweats ? heated(state) : 0.0F;
				state.water = mortal && config.thirst > 0 ? dried(player, state, config.thirst) : 1.0F;
				remember(player, state);
				setNumbness(player, state, freezes ? numbnessOf(player, state) : 0.0F);
				setLanguor(player, state, languorOf(state));
				suffer(player, state);
				tell(player, state, false);
			}
			if (freezes && state.heat < SHIVERING) {
				// The game thaws everybody by two every tick, so this has to be set again and again.
				int frost = Math.round((SHIVERING - state.heat) / SHIVERING * (player.getTicksRequiredToFreeze() + 11));
				if (player.getTicksFrozen() < frost) {
					player.setTicksFrozen(frost);
				}
			}
		}
	}

	/** Looks around: how warm is it, and how wet are the clothes? */
	private static void feel(ServerPlayer player, State state) {
		float seconds = INTERVAL / 20.0F;
		Level level = player.level();
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		if (player.isInWater() || level.getBlockState(player.blockPosition()).is(Blocks.WATER_CAULDRON)) {
			state.soaked = Math.min(1.0F, state.soaked + seconds * 0.3F);
		} else if (level.isRainingAt(pos) && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN) {
			state.soaked = Math.min(1.0F, state.soaked + seconds / 80.0F);
		} else {
			float fire = Math.max(0.0F, Climate.warmth(level, player.blockPosition()));
			state.soaked = Math.max(0.0F, state.soaked - seconds * (1.0F / 180.0F + fire / 180.0F + Math.max(0.0F, state.felt) / 4000.0F));
		}
		boolean here = level.dimension() == Level.OVERWORLD;
		state.sun = here ? sunOn(player) : 0.0F;
		boolean below = level.dimension() == Level.NETHER;
		state.felt = here || below && SeasonConfig.get().netherHeat ? feltBy(player) : below ? SWEATING : 20.0F;
		state.comfort = comfortOf(player, state.soaked);
		state.hottest = hottestOf(player, state.soaked);
	}

	private static float cooled(State state) {
		float missing = state.comfort - state.felt;
		float change = missing > 0.0F ? -missing / STAMINA * (float) SeasonConfig.get().coldStrength
				: Math.min(0.09F, 0.015F - missing * 0.003F);
		return Mth.clamp(state.heat + change * INTERVAL / 20.0F, 0.0F, 1.0F);
	}

	private static float heated(State state) {
		float excess = state.felt - state.hottest;
		// Whoever has nothing left to sweat heats up faster.
		float change = excess > 0.0F ? excess / HEAT_STAMINA * (float) SeasonConfig.get().heatStrength * (state.water < PARCHED ? 1.6F : 1.0F)
				: -Math.min(0.09F, 0.012F - excess * 0.0035F);
		return Mth.clamp(state.swelter + change * INTERVAL / 20.0F, 0.0F, 1.0F);
	}

	private static float dried(ServerPlayer player, State state, int mode) {
		float perSecond = state.felt > SWEATING ? (state.felt - SWEATING) / 16.0F / 420.0F * (float) SeasonConfig.get().heatStrength : 0.0F;
		if (mode == THIRST_ALWAYS) {
			perSecond += 1.0F / 1800.0F;
		} else if (state.felt < SWEATING - 2.0F) {
			// Only the heat makes thirsty, so it passes by itself where it is cool.
			perSecond = -1.0F / 240.0F;
		}
		if (perSecond > 0.0F) {
			perSecond *= (player.isSprinting() ? 1.7F : 1.0F) * (player.level().dimension() == Level.NETHER ? NETHER_THIRST : 1.0F) * (player.hasEffect(SeasonItems.REFRESHED) ? 0.5F : 1.0F);
		}
		return Mth.clamp(state.water - perSecond * INTERVAL / 20.0F, 0.0F, 1.0F);
	}

	private static float numbnessOf(ServerPlayer player, State state) {
		float bare = !Wardrobe.worn(player, Clothes.MITTENS).is(SeasonItems.MITTENS) && state.felt < COLD_HANDS ? 0.15F : 0.0F;
		return bare + (state.heat < SHIVERING ? 0.25F * (SHIVERING - state.heat) / SHIVERING : 0.0F);
	}

	private static float languorOf(State state) {
		float heat = state.swelter > EXHAUSTED ? 0.2F * (state.swelter - EXHAUSTED) / (1.0F - EXHAUSTED) : 0.0F;
		return heat + (state.water < PARCHED ? 0.15F * (PARCHED - state.water) / PARCHED : 0.0F);
	}

	/** What happens to somebody who has had far too much sun or far too little water. */
	private static void suffer(ServerPlayer player, State state) {
		if (state.swelter > 0.85F && player.tickCount % 100 == 0) {
			player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 140, 0, true, false, false));
		}
		ServerLevel level = player.serverLevel();
		if (state.swelter >= 1.0F && player.tickCount % 40 == 0) {
			player.hurt(level.damageSources().source(HEATSTROKE), 1.0F);
		}
		if (state.water <= 0.0F && player.tickCount % 80 == 0) {
			// As with hunger, only the hard game lets anybody die of it.
			Difficulty difficulty = level.getDifficulty();
			float left = difficulty == Difficulty.HARD ? 0.0F : difficulty == Difficulty.NORMAL ? 1.0F : 10.0F;
			if (difficulty != Difficulty.PEACEFUL && player.getHealth() > left) {
				player.hurt(level.damageSources().source(THIRST), 1.0F);
			}
		}
	}

	/** Cold fingers dig and strike more slowly. */
	private static void setNumbness(ServerPlayer player, State state, float numbness) {
		float rounded = Math.round(numbness * 20.0F) / 20.0F;
		if (rounded != state.numbness || isMissing(player, Attributes.BLOCK_BREAK_SPEED, NUMB, rounded)) {
			state.numbness = rounded;
			slow(player, Attributes.BLOCK_BREAK_SPEED, NUMB, rounded);
			slow(player, Attributes.ATTACK_SPEED, NUMB, rounded * 0.7F);
		}
	}

	/** Heat and thirst make the legs heavy. */
	private static void setLanguor(ServerPlayer player, State state, float languor) {
		float rounded = Math.round(languor * 40.0F) / 40.0F;
		if (rounded != state.languor || isMissing(player, Attributes.MOVEMENT_SPEED, LANGUID, rounded)) {
			state.languor = rounded;
			slow(player, Attributes.MOVEMENT_SPEED, LANGUID, rounded);
			slow(player, Attributes.BLOCK_BREAK_SPEED, LANGUID, rounded);
		}
	}

	/** Somebody who came back to life has new attributes. */
	private static boolean isMissing(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, float share) {
		AttributeInstance instance = player.getAttribute(attribute);
		return share > 0.0F && instance != null && instance.getModifier(id) == null;
	}

	private static void slow(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, float share) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		if (share > 0.0F) {
			instance.addTransientModifier(new AttributeModifier(id, -share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private static void tell(ServerPlayer player, State state, boolean now) {
		BodyPayload news = new BodyPayload(state.heat, state.swelter, state.water, state.soaked, state.sun, state.felt, state.comfort, state.hottest);
		if (now || news.isWorthTelling(state.told) || player.tickCount % TELL_INTERVAL == 0 && !news.equals(state.told)) {
			state.told = news;
			if (ServerPlayNetworking.canSend(player, BodyPayload.TYPE)) {
				ServerPlayNetworking.send(player, news);
			}
		}
	}
}
