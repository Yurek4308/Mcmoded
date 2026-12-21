package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Now and then a rock falls from the evening sky, far enough from everybody and everything. Smoke shows the way to it. */
public final class Meteors {
	static final int FLIGHT_TICKS = 150;
	/** On average once in so many nights. */
	private static final float NIGHTS_BETWEEN = 16.0F;
	private static final int ROLL_INTERVAL = 200;
	private static final int DUSK = 12400;
	private static final int LATE = 20400;
	private static final int DAY_LENGTH = 24000;
	private static final int NEAREST = 60;
	private static final int FARTHEST = 150;
	private static final int TRIES = 60;
	private static final double START_HEIGHT = 260.0;
	private static final double START_DISTANCE = 330.0;
	private static final double BURNS_UP_AT = 95.0;
	private static final int SMOKE_TICKS = 24000;
	private static final int SMOKE_INTERVAL = 4;
	private static final int PUFFS = 2;
	private static final int SMOKE_REACH = 14;
	private static final int SMOKE_VISIBLE = 288;
	private static final float CLOUDY = 0.8F;

	private record Falling(Vec3 to, @Nullable BlockPos place, long lands) {
	}

	private static final List<Falling> FALLING = new ArrayList<>();

	private Meteors() {
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(MeteorPayload.TYPE, MeteorPayload.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> FALLING.clear());
	}

	static void tick(ServerLevel level, HappeningData data) {
		for (Iterator<Falling> all = FALLING.iterator(); all.hasNext();) {
			Falling falling = all.next();
			if (level.getGameTime() >= falling.lands) {
				all.remove();
				if (falling.place != null) {
					land(level, falling.place, data);
				}
			}
		}
		if (level.getGameTime() % SMOKE_INTERVAL == 0L && !data.smokes().isEmpty()) {
			smoke(level, data);
		}
		int time = Math.floorMod(level.getDayTime(), DAY_LENGTH);
		if (time >= DUSK && time < LATE && time % ROLL_INTERVAL == 0 && SeasonConfig.get().meteorites && !level.players().isEmpty()
				&& !SeasonClock.weather().wet && SeasonClock.cloudiness() < CLOUDY
				&& Happenings.comesNow(level, NIGHTS_BETWEEN * (LATE - DUSK) / ROLL_INTERVAL)) {
			fall(level, level.players().get(level.getRandom().nextInt(level.players().size())));
		}
	}

	/** @return whether it will reach the ground. Without a safe place it burns up in the air. */
	static boolean fall(ServerLevel level, ServerPlayer witness) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < TRIES; i++) {
			BlockPos place = around(witness.blockPosition(), random);
			if (Crater.fits(level, place)) {
				fallTo(level, place, random.nextFloat() * Mth.TWO_PI);
				return true;
			}
		}
		BlockPos above = around(witness.blockPosition(), random);
		send(level, new Vec3(above.getX(), witness.getY() + BURNS_UP_AT, above.getZ()), null, random.nextFloat() * Mth.TWO_PI);
		return false;
	}

	private static BlockPos around(BlockPos center, RandomSource random) {
		float angle = random.nextFloat() * Mth.TWO_PI;
		float distance = NEAREST + random.nextFloat() * (FARTHEST - NEAREST);
		return center.offset(Math.round(Mth.cos(angle) * distance), 0, Math.round(Mth.sin(angle) * distance));
	}

	/** Sends one to this very place, which has to be checked before. It comes from the east, turned by an angle. */
	public static void fallTo(ServerLevel level, BlockPos place, float angle) {
		BlockPos ground = Snow.ground(level, place.getX(), place.getZ());
		send(level, Vec3.atBottomCenterOf(ground), ground, angle);
	}

	private static void send(ServerLevel level, Vec3 to, @Nullable BlockPos place, float angle) {
		Vec3 from = to.add(Mth.cos(angle) * START_DISTANCE, START_HEIGHT, Mth.sin(angle) * START_DISTANCE);
		FALLING.add(new Falling(to, place, level.getGameTime() + FLIGHT_TICKS));
		for (ServerPlayer player : level.players()) {
			if (ServerPlayNetworking.canSend(player, MeteorPayload.TYPE)) {
				ServerPlayNetworking.send(player, new MeteorPayload(from, to, FLIGHT_TICKS, place == null));
			}
			player.displayClientMessage(Component.translatable("livingseasons.message.meteor.falls"), true);
		}
	}

	private static void land(ServerLevel level, BlockPos place, HappeningData data) {
		if (!Crater.isOpenLand(level, place)) {
			// Somebody has put something there in the meantime.
			return;
		}
		BlockPos rock = Crater.dig(level, place, level.getRandom());
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(place).inflate(9.0))) {
			Vec3 away = near.position().subtract(Vec3.atCenterOf(place)).normalize();
			near.push(away.x * 0.9, 0.5, away.z * 0.9);
		}
		data.smokes().add(new HappeningData.Smoke(rock, level.getGameTime() + SMOKE_TICKS));
		data.setDirty();
		for (ServerPlayer player : level.players()) {
			level.sendParticles(player, ParticleTypes.EXPLOSION_EMITTER, true, rock.getX() + 0.5, rock.getY() + 1.0, rock.getZ() + 0.5, 2, 1.5, 0.5, 1.5, 0.0);
			level.sendParticles(player, ParticleTypes.LAVA, true, rock.getX() + 0.5, rock.getY() + 1.0, rock.getZ() + 0.5, 60, 2.5, 0.8, 2.5, 0.0);
			level.sendParticles(player, ParticleTypes.CAMPFIRE_COSY_SMOKE, true, rock.getX() + 0.5, rock.getY() + 1.0, rock.getZ() + 0.5, 50, 3.0, 0.6, 3.0, 0.03);
			Direction where = Direction.getNearest((float) (rock.getX() - player.getX()), 0.0F, (float) (rock.getZ() - player.getZ()));
			if (player.blockPosition().closerThan(rock, SMOKE_VISIBLE)) {
				player.displayClientMessage(Component.translatable("livingseasons.message.meteor.landed",
						Component.translatable("livingseasons.direction." + where.getName())), false);
			}
		}
	}

	/** A tall column of smoke, as long as the rock lies there. */
	private static void smoke(ServerLevel level, HappeningData data) {
		boolean changed = data.smokes().removeIf(smoke -> level.getGameTime() > smoke.until()
				|| Snow.isLoaded(level, smoke.pos().getX(), smoke.pos().getZ()) && !hasRock(level, smoke.pos()));
		if (changed) {
			data.setDirty();
		}
		RandomSource random = level.getRandom();
		for (HappeningData.Smoke smoke : data.smokes()) {
			for (ServerPlayer player : level.players()) {
				if (player.blockPosition().closerThan(smoke.pos(), SMOKE_VISIBLE)) {
					for (int i = 0; i < PUFFS; i++) {
						level.sendParticles(player, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, smoke.pos().getX() + 0.5 + random.nextGaussian() * 0.8, smoke.pos().getY() + 1.0,
								smoke.pos().getZ() + 0.5 + random.nextGaussian() * 0.8, 0, 0.0, 0.09 + 0.07 * random.nextDouble(), 0.0, 1.0);
					}
				}
			}
		}
	}

	/** Nothing grows at a crater as long as it smokes. */
	static boolean smokesNear(ServerLevel level, BlockPos pos) {
		for (HappeningData.Smoke smoke : HappeningData.get(level).smokes()) {
			if (smoke.pos().closerThan(pos, SMOKE_REACH)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasRock(ServerLevel level, BlockPos top) {
		for (BlockPos pos : BlockPos.betweenClosed(top.offset(-1, -2, -1), top.offset(1, 0, 1))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(WonderBlocks.METEORIC_ORE) || state.is(WonderBlocks.HOT_METEORITE)) {
				return true;
			}
		}
		return false;
	}
}
