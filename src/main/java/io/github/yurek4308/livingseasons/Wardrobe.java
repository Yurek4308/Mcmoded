package io.github.yurek4308.livingseasons;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers what every player wears against frost and heat, and tells everybody who can see them. */
public final class Wardrobe {
	private static final List<ItemStack> NOTHING = Collections.nCopies(Clothes.values().length, ItemStack.EMPTY);
	/** If a mod is gone, only its own things are lost and not everything that somebody wears. */
	private static final Codec<ItemStack> STACK = Codec.either(ItemStack.OPTIONAL_CODEC, Codec.PASSTHROUGH)
			.xmap(read -> read.left().orElse(ItemStack.EMPTY), Either::left);
	@SuppressWarnings("deprecation")
	private static final AttachmentType<List<ItemStack>> WORN = AttachmentRegistry.<List<ItemStack>>builder()
			.persistent(STACK.listOf()).copyOnDeath().buildAndRegister(LivingSeasons.id("worn"));
	/** What a client has been told, by the number of the entity. */
	private static final Map<Integer, List<ItemStack>> SEEN = new ConcurrentHashMap<>();

	private Wardrobe() {
	}

	static void init() {
		// The client may hear of the clothes before it hears of the player. It keeps them by number until then.
		EntityTrackingEvents.START_TRACKING.register((entity, watcher) -> {
			if (entity instanceof ServerPlayer player) {
				tell(watcher, player);
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> {
			Body.forget(after);
			tell(after, after);
		});
		ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> tell(player, player));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && !player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
				for (ItemStack stack : all(player)) {
					if (!stack.isEmpty()) {
						player.drop(stack.copy(), true, false);
					}
				}
				set(player, NOTHING);
			}
		});
	}

	/** One stack for each place, in the order of {@link Clothes}. Do not change them. */
	public static List<ItemStack> all(Entity entity) {
		List<ItemStack> worn = entity.level().isClientSide ? SEEN.get(entity.getId()) : ((AttachmentTarget) entity).getAttached(WORN);
		return worn == null ? NOTHING : worn.size() == NOTHING.size() ? worn : padded(worn);
	}

	/** Worlds from before there were suits only know the first four places. */
	public static List<ItemStack> padded(List<ItemStack> worn) {
		List<ItemStack> all = new ArrayList<>(NOTHING);
		for (int i = 0; i < Math.min(worn.size(), all.size()); i++) {
			all.set(i, worn.get(i));
		}
		return all;
	}

	public static ItemStack worn(Entity entity, Clothes kind) {
		return all(entity).get(kind.ordinal());
	}

	public static boolean wears(Entity entity, Clothes kind) {
		return !worn(entity, kind).isEmpty();
	}

	/** Puts something on, on the server. An empty stack takes it off. */
	public static void wear(Player player, Clothes kind, ItemStack stack) {
		List<ItemStack> worn = new ArrayList<>(all(player));
		worn.set(kind.ordinal(), stack);
		set(player, worn);
	}

	private static void set(Player player, List<ItemStack> worn) {
		if (player instanceof ServerPlayer wearer) {
			((AttachmentTarget) wearer).setAttached(WORN, List.copyOf(worn));
			tell(wearer, wearer);
			for (ServerPlayer watcher : PlayerLookup.tracking(wearer)) {
				if (watcher != wearer) {
					tell(watcher, wearer);
				}
			}
		}
	}

	static void tell(ServerPlayer watcher, ServerPlayer wearer) {
		if (ServerPlayNetworking.canSend(watcher, WardrobePayload.TYPE)) {
			ServerPlayNetworking.send(watcher, new WardrobePayload(wearer.getId(), all(wearer)));
		}
	}

	/** On the client: what the server says somebody wears. */
	public static void receive(WardrobePayload payload) {
		SEEN.put(payload.entity(), payload.worn());
	}

	public static void forget() {
		SEEN.clear();
	}
}
