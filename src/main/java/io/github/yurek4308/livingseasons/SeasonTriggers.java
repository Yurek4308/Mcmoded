package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * One advancement trigger for everything that happens in the seasons. An advancement waits for an event by name,
 * {@code {"trigger": "livingseasons:happened", "conditions": {"event": "avalanche"}}}, and whatever sees it happen
 * calls {@link #happened}. Nobody waiting costs one look into a map. A new event needs that one call and an
 * advancement made with advancement() in tools/part_guide.py.
 * <p>
 * Events so far: first_snow, rainbow, aurora, hid_from_hail, sandstorm, flood, lived_through_a_tornado, avalanche,
 * deep_winter, whole_year, faster_than_a_horse, cool_head_in_the_nether, dressed_from_head_to_foot, undersuit,
 * summer_clothes, hardened (all from {@link Feats}), caught_meadow, caught_dipper, caught_choir, caught_canopy,
 * caught_ghost, caught_glowworm ({@link Fireflies}), drew_with_mud and drew_with_snow ({@link Paintings}).
 */
public final class SeasonTriggers extends SimpleCriterionTrigger<SeasonTriggers.Event> {
	public static final SeasonTriggers HAPPENED = Registry.register(BuiltInRegistries.TRIGGER_TYPES, LivingSeasons.id("happened"), new SeasonTriggers());

	private SeasonTriggers() {
	}

	static void init() {
		// Loading the class registers the trigger.
	}

	/** Tells the advancements of this player that something happened to them. Only on the server. */
	public static void happened(ServerPlayer player, String event) {
		HAPPENED.trigger(player, wanted -> wanted.event().equals(event));
	}

	@Override
	public Codec<Event> codec() {
		return Event.CODEC;
	}

	/** What an advancement waits for. */
	public record Event(Optional<ContextAwarePredicate> player, String event) implements SimpleCriterionTrigger.SimpleInstance {
		static final Codec<Event> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Event::player),
				Codec.STRING.fieldOf("event").forGetter(Event::event)).apply(instance, Event::new));
	}
}
