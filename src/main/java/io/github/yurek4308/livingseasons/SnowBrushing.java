package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Snow knocked off somebody. The snow itself only exists on the screens of the players, so this side does what the
 * snow cannot: it tells the others, gives a snowball now and then to whoever gathers it by hand, makes that hand cold,
 * and lets an untamed horse that has been brushed trust its rider a little more.
 */
public final class SnowBrushing {
	public static final byte BRUSH = 0;
	public static final byte HAND = 1;
	/** Somebody shook it off themselves. */
	public static final byte SELF = 2;
	/** How near one has to be to brush, in blocks. */
	private static final double REACH = 6.0;
	/** Snow brushed off by hand makes a snowball every so many times. */
	private static final int PER_SNOWBALL = 4;
	private static final int MOST_SNOWBALLS = 16;
	/** A horse that is brushed calms down by this much. */
	private static final int TRUST = 3;

	private record Brushed(int entity, int tick) {
	}

	/** Who brushed whom last, so that the click that did it does nothing else, such as opening a trade. */
	private static final Map<UUID, Brushed> LAST = new HashMap<>();
	private static final Map<UUID, Integer> GATHERED = new HashMap<>();

	private SnowBrushing() {
	}

	static void init() {
		PayloadTypeRegistry.playC2S().register(SnowPayload.TYPE, SnowPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SnowSeenPayload.TYPE, SnowSeenPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SnowPayload.TYPE, (payload, context) -> receive(context.player(), payload));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.player));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> !level.isClientSide() && player instanceof ServerPlayer server
				&& isJustBrushed(server, entity) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	private static boolean isJustBrushed(ServerPlayer player, Entity entity) {
		Brushed last = LAST.get(player.getUUID());
		return last != null && last.entity == entity.getId() && player.tickCount - last.tick <= 2;
	}

	static void receive(ServerPlayer player, SnowPayload payload) {
		Entity entity = player.level().getEntity(payload.entity());
		Brushed last = LAST.get(player.getUUID());
		// Not more than a few times a second, and only what is within reach.
		if (entity == null || last != null && player.tickCount - last.tick < 4 || payload.how() != SELF && entity.distanceToSqr(player) > REACH * REACH
				|| payload.how() == SELF && entity != player) {
			return;
		}
		LAST.put(player.getUUID(), new Brushed(entity.getId(), player.tickCount));
		if (payload.how() == HAND) {
			Body.touchSnow(player);
			gather(player);
		}
		if (payload.how() != SELF && entity instanceof AbstractHorse horse && !horse.isTamed()) {
			horse.modifyTemper(TRUST);
		}
		SnowSeenPayload seen = new SnowSeenPayload(payload.entity(), payload.how(), payload.seed());
		for (ServerPlayer other : PlayerLookup.tracking(entity)) {
			if (other != player) {
				ServerPlayNetworking.send(other, seen);
			}
		}
	}

	/** Every few handfuls make a snowball, in the hand that gathered them. */
	private static void gather(ServerPlayer player) {
		int handfuls = GATHERED.merge(player.getUUID(), 1, Integer::sum);
		if (handfuls % PER_SNOWBALL != 0 || player.isSpectator()) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		if (held.isEmpty()) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SNOWBALL));
		} else if (held.is(Items.SNOWBALL) && held.getCount() < MOST_SNOWBALLS) {
			held.grow(1);
		}
	}

	static void forget(ServerPlayer player) {
		LAST.remove(player.getUUID());
		GATHERED.remove(player.getUUID());
	}
}
