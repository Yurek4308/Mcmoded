package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Resting in a hammock. By day somebody who lies still for a while takes a nap: time moves on to the late afternoon,
 * and the heat of the body is gone. At night it is slept in like in a bed, but the place to come back to stays.
 */
public final class Naps {
	/** Ticks of lying until the eyes close: by day, and at night, when the bed takes over and needs its own time. */
	public static final int NAP = 100;
	private static final int FALL_ASLEEP = 40;
	private static final int TRY_AGAIN = 60;
	private static final int REST_INTERVAL = 20;
	/** How much heat of the body lying in the shade of a tree takes away each second. */
	private static final float RELIEF = 0.015F;
	private static final float THIRST = 0.12F;
	/** Nobody wakes up in danger of dying of thirst. */
	private static final float LEAST_WATER = 0.3F;
	private static final float HEALING = 4.0F;
	private static final int REFRESHED_TICKS = 2400;
	private static final long DAY = 24000L;
	/** Late afternoon, and sunset for those who lie down in the late afternoon. */
	private static final long AFTERNOON = 10000L;
	private static final long SUNSET = 12000L;
	/** A nap is worth it if it lasts at least this long. */
	private static final long SHORTEST = 600L;

	private Naps() {
	}

	static void init() {
		EntitySleepEvents.ALLOW_BED.register((entity, pos, state, vanilla) -> state.getBlock() instanceof HammockBlock ? InteractionResult.SUCCESS : InteractionResult.PASS);
		EntitySleepEvents.MODIFY_SLEEPING_DIRECTION.register((entity, pos, direction) -> {
			BlockState state = entity.level().getBlockState(pos);
			return state.getBlock() instanceof HammockBlock ? headAt(state) : direction;
		});
		EntitySleepEvents.ALLOW_SETTING_SPAWN.register((player, pos) -> !(player.level().getBlockState(pos).getBlock() instanceof HammockBlock));
		EntitySleepEvents.MODIFY_WAKE_UP_POSITION.register((entity, pos, state, place) -> state.getBlock() instanceof HammockBlock
				? HammockSeat.beside(entity, HammockBlock.middle(state, pos), headAt(state)) : place);
	}

	/** Whoever sleeps does so on the part below the head. */
	private static Direction headAt(BlockState state) {
		Direction facing = state.getValue(HammockBlock.FACING);
		return state.getValue(HammockBlock.PART) == 0 ? facing.getOpposite() : facing;
	}

	/** The first part of the hammock that somebody lies in, awake or asleep, or null. */
	@Nullable
	public static BlockPos hammockOf(LivingEntity who) {
		BlockPos pos = who.getVehicle() instanceof HammockSeat seat ? seat.blockPosition() : who.getSleepingPos().orElse(null);
		if (pos == null) {
			return null;
		}
		BlockState state = who.level().getBlockState(pos);
		return state.getBlock() instanceof HammockBlock ? HammockBlock.first(state, pos) : null;
	}

	/** Where the head of somebody in a hammock points. */
	public static Direction headOf(LivingEntity who) {
		return who.getVehicle() instanceof HammockSeat seat ? seat.head() : who.getSleepingPos().map(pos -> who.level().getBlockState(pos))
				.filter(state -> state.getBlock() instanceof HammockBlock).map(Naps::headAt).orElse(Direction.NORTH);
	}

	static boolean isTaken(Level level, BlockPos first) {
		for (Player player : level.players()) {
			if ((player.isPassenger() || player.isSleeping()) && first.equals(hammockOf(player))) {
				return true;
			}
		}
		return false;
	}

	/** Time of the day at which a nap ends that begins now, or -1 if it is too late for one. */
	public static long wakeUpTime(long dayTime) {
		long now = Math.floorMod(dayTime, DAY);
		return now < AFTERNOON - SHORTEST ? AFTERNOON : now < SUNSET - SHORTEST ? SUNSET : -1L;
	}

	static void lieDown(Player player, BlockState state, BlockPos pos) {
		Level level = player.level();
		if (!level.dimensionType().natural()) {
			player.displayClientMessage(Component.translatable("livingseasons.hammock.not_here"), true);
		} else if (isTaken(level, HammockBlock.first(state, pos))) {
			player.displayClientMessage(Component.translatable("livingseasons.hammock.taken"), true);
		} else if (!player.isPassenger() && !player.isSleeping()) {
			HammockSeat seat = new HammockSeat(Leisure.HAMMOCK_SEAT, level);
			Vec3 middle = HammockBlock.middle(state, pos);
			// The feet go where the player looks, so that the view stays the same.
			Direction facing = state.getValue(HammockBlock.FACING);
			Direction feet = facing.getStepX() * player.getLookAngle().x + facing.getStepZ() * player.getLookAngle().z < 0.0 ? facing.getOpposite() : facing;
			seat.moveTo(middle.x, middle.y + 0.3, middle.z, feet.toYRot(), 0.0F);
			level.addFreshEntity(seat);
			if (player.startRiding(seat)) {
				level.playSound(null, middle.x, middle.y, middle.z, LeisureSounds.HAMMOCK, SoundSource.BLOCKS, 0.6F, 0.95F + 0.1F * level.getRandom().nextFloat());
			} else {
				seat.discard();
			}
		}
	}

	/** Called every tick for somebody who lies awake. */
	static void rest(HammockSeat seat, ServerPlayer player, BlockState state) {
		int lying = seat.tickCount;
		if (lying % REST_INTERVAL == 0) {
			Body.cool(player, RELIEF);
		}
		ServerLevel level = player.serverLevel();
		if (level.isDay()) {
			if (lying >= NAP && lying % 10 == 0 && SeasonConfig.get().hammockNaps) {
				nap(level, player);
			}
		} else if (lying >= FALL_ASLEEP && (lying - FALL_ASLEEP) % TRY_AGAIN == 0) {
			boolean first = seat.head() != state.getValue(HammockBlock.FACING);
			BlockPos pillow = HammockBlock.first(state, seat.blockPosition()).relative(state.getValue(HammockBlock.FACING), first ? 0 : HammockBlock.length(state) - 1);
			player.startSleepInBed(pillow).ifLeft(problem -> {
				if (problem.getMessage() != null && !seat.told) {
					seat.told = true;
					player.displayClientMessage(problem.getMessage(), true);
				}
			});
		}
	}

	/** Time passes if enough players of this world nap, by the same rule as for beds at night. */
	private static void nap(ServerLevel level, ServerPlayer asking) {
		ServerLevel overworld = level.getServer().overworld();
		long until = wakeUpTime(overworld.getDayTime());
		int share = level.getGameRules().getInt(GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE);
		if (until < 0L || share > 100) {
			return;
		}
		int awake = 0;
		List<ServerPlayer> napping = new ArrayList<>();
		for (ServerPlayer player : level.players()) {
			if (player.getVehicle() instanceof HammockSeat seat && seat.tickCount >= NAP) {
				napping.add(player);
			} else if (!player.isSpectator()) {
				awake++;
			}
		}
		int needed = Math.max(1, Mth.ceil((awake + napping.size()) * share / 100.0F));
		if (napping.size() < needed) {
			asking.displayClientMessage(Component.translatable("sleep.players_sleeping", napping.size(), needed), true);
			return;
		}
		if (level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
			long now = overworld.getDayTime();
			overworld.setDayTime(now - Math.floorMod(now, DAY) + until);
		}
		napping.forEach(player -> wakeUp(player, until));
	}

	private static void wakeUp(ServerPlayer player, long until) {
		float water = Body.water(player);
		Body.set(player, 0.0F, Math.min(water, Math.max(LEAST_WATER, water - THIRST)));
		player.heal(HEALING);
		player.addEffect(new MobEffectInstance(SeasonItems.REFRESHED, REFRESHED_TICKS));
		player.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
		player.stopRiding();
		player.displayClientMessage(Component.translatable(until == SUNSET ? "livingseasons.hammock.sunset" : "livingseasons.hammock.rested"), true);
	}
}
