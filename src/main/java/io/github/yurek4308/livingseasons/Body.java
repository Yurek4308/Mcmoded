package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How warm every player is. Clothes decide how much cold one can stand for as long as one likes. In harder frost
 * the body cools down bit by bit, and a fire, a roof or hot tea warms it up again. Wet clothes hardly help.
 */
public final class Body {
	/** Each point of warmth lets one stand this many degrees more. */
	public static final float DEGREES_PER_WARMTH = 4.0F;
	/** Somebody without any warm clothes is fine down to this temperature. */
	private static final float BARE_COMFORT = -7.0F;
	private static final float LEATHER_WARMTH = 1.0F;
	private static final float ARMOR_WARMTH = 1.5F;
	private static final float TEA_WARMTH = 2.5F;
	/** Degrees below what one can stand, times seconds, until somebody is frozen through. */
	private static final float STAMINA = 1100.0F;
	/** Below this share of warmth the frost shows. */
	private static final float SHIVERING = 0.6F;
	/** Bare hands get clumsy below this temperature. */
	private static final float COLD_HANDS = -4.0F;
	private static final int INTERVAL = 10;
	private static final int TELL_INTERVAL = 40;
	private static final ResourceLocation NUMB = LivingSeasons.id("numb_hands");

	/** The state of one player. All numbers but the temperatures go from 0 to 1. */
	public static final class State {
		float heat = 1.0F;
		float soaked;
		float felt = 15.0F;
		float comfort = BARE_COMFORT;
		private float numbness;
		private BodyPayload told;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	private Body() {
	}

	static void clear() {
		STATES.clear();
	}

	static void forget(ServerPlayer player) {
		STATES.remove(player.getUUID());
	}

	static State of(ServerPlayer player) {
		return STATES.computeIfAbsent(player.getUUID(), id -> new State());
	}

	public static float heat(ServerPlayer player) {
		return of(player).heat;
	}

	/** Hot tea, for example. */
	static void warm(ServerPlayer player, float share) {
		State state = of(player);
		state.heat = Math.min(1.0F, state.heat + share);
		player.setTicksFrozen(Math.round(player.getTicksFrozen() * (1.0F - share)));
	}

	/** How well somebody is dressed against the cold. */
	public static float warmthOf(LivingEntity entity) {
		float warmth = 0.0F;
		for (Clothes kind : Clothes.values()) {
			warmth += Wardrobe.wears(entity, kind) ? kind.warmth : 0.0F;
		}
		for (ItemStack armor : entity.getArmorSlots()) {
			warmth += armor.is(SeasonTags.WARM_ARMOR) ? ARMOR_WARMTH : armor.is(ItemTags.FREEZE_IMMUNE_WEARABLES) ? LEATHER_WARMTH : 0.0F;
		}
		return warmth;
	}

	/** The lowest temperature somebody can stand for as long as they like, in degrees Celsius. */
	public static float comfortOf(LivingEntity entity, float soaked) {
		float warmth = warmthOf(entity) * (1.0F - 0.75F * soaked) + (entity.hasEffect(SeasonItems.WARMED) ? TEA_WARMTH : 0.0F);
		return BARE_COMFORT + 6.0F * soaked - DEGREES_PER_WARMTH * (warmth + 0.6F * Climate.carriedWarmth(entity));
	}

	/** How cold it feels to this player. A scarf keeps out half of the wind, and water takes away warmth quickly. */
	public static float feltBy(LivingEntity entity) {
		Level level = entity.level();
		BlockPos pos = BlockPos.containing(entity.getEyePosition());
		float felt = Climate.feltTemperature(level, pos, Wardrobe.wears(entity, Clothes.SCARF) ? 0.5F : 1.0F);
		return entity.isInWater() && felt < 14.0F ? Math.min(felt, 4.0F) - 24.0F : felt;
	}

	static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			State state = of(player);
			boolean feels = SeasonConfig.get().freezingPlayers && !player.isSpectator() && !player.isCreative() && player.isAlive();
			if (player.tickCount % INTERVAL == 0) {
				if (feels) {
					live(player, state);
				} else {
					state.heat = 1.0F;
					state.soaked = 0.0F;
				}
				setNumbness(player, feels ? numbnessOf(player, state) : 0.0F);
				tell(player, state);
			}
			if (feels && state.heat < SHIVERING) {
				// The game thaws everybody by two every tick, so this has to be set again and again.
				int frost = Math.round((SHIVERING - state.heat) / SHIVERING * (player.getTicksRequiredToFreeze() + 11));
				if (player.getTicksFrozen() < frost) {
					player.setTicksFrozen(frost);
				}
			}
		}
	}

	private static void live(ServerPlayer player, State state) {
		float seconds = INTERVAL / 20.0F;
		Level level = player.level();
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		if (player.isInWater()) {
			state.soaked = Math.min(1.0F, state.soaked + seconds * 0.3F);
		} else if (level.isRainingAt(pos) && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN) {
			state.soaked = Math.min(1.0F, state.soaked + seconds / 80.0F);
		} else {
			float fire = Math.max(0.0F, Climate.warmth(level, player.blockPosition()));
			state.soaked = Math.max(0.0F, state.soaked - seconds * (1.0F / 180.0F + fire / 180.0F + Math.max(0.0F, state.felt) / 4000.0F));
		}
		state.felt = level.dimension() == Level.OVERWORLD ? feltBy(player) : 20.0F;
		state.comfort = comfortOf(player, state.soaked);
		float missing = state.comfort - state.felt;
		float change = missing > 0.0F ? -missing / STAMINA * (float) SeasonConfig.get().coldStrength
				: Math.min(0.09F, 0.015F - missing * 0.003F);
		state.heat = Mth.clamp(state.heat + change * seconds, 0.0F, 1.0F);
	}

	private static float numbnessOf(ServerPlayer player, State state) {
		float bare = !Wardrobe.wears(player, Clothes.MITTENS) && state.felt < COLD_HANDS ? 0.15F : 0.0F;
		return bare + (state.heat < SHIVERING ? 0.25F * (SHIVERING - state.heat) / SHIVERING : 0.0F);
	}

	/** Cold fingers dig and strike more slowly. */
	private static void setNumbness(ServerPlayer player, float numbness) {
		State state = of(player);
		float rounded = Math.round(numbness * 20.0F) / 20.0F;
		AttributeInstance digging = player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
		// Somebody who came back to life has new attributes.
		boolean missing = rounded > 0.0F && digging != null && digging.getModifier(NUMB) == null;
		if (rounded == state.numbness && !missing) {
			return;
		}
		state.numbness = rounded;
		slow(player, Attributes.BLOCK_BREAK_SPEED, rounded);
		slow(player, Attributes.ATTACK_SPEED, rounded * 0.7F);
	}

	private static void slow(ServerPlayer player, Holder<Attribute> attribute, float share) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(NUMB);
		if (share > 0.0F) {
			instance.addTransientModifier(new AttributeModifier(NUMB, -share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private static void tell(ServerPlayer player, State state) {
		BodyPayload now = new BodyPayload(state.heat, state.soaked, state.felt, state.comfort);
		if (now.isWorthTelling(state.told) || player.tickCount % TELL_INTERVAL == 0 && !now.equals(state.told)) {
			state.told = now;
			if (ServerPlayNetworking.canSend(player, BodyPayload.TYPE)) {
				ServerPlayNetworking.send(player, now);
			}
		}
	}
}
