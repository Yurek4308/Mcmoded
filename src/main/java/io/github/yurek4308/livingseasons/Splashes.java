package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Whoever falls into water makes a splash that grows with the height and with the body. Curled up like a cannonball,
 * which is to say while sneaking, one makes a wave that pushes away whatever floats nearby and soaks everybody around.
 */
public final class Splashes {
	/** The game does not count the last step, so this is a jump from two blocks above the water. */
	private static final float LEAST_FALL = 1.4F;
	private static final float BIGGEST = 2.4F;
	private static final float CANNONBALL = 1.6F;
	/** From this size on it sounds big, and wets those who stand beside it. */
	private static final float BIG = 0.8F;
	private static final float ITEM_WEIGHT = 0.35F;
	/** The cube root of the space a player takes. */
	private static final float PLAYER = 0.865F;
	/** Somebody who bobs up and down splashes only once in this time. */
	private static final int PAUSE = 20;
	private static final double SEEN_FROM = 64.0;
	/** Less water than this only wets the feet. */
	private static final float SHALLOW = 0.35F;
	/** Nobody falls farther than this below the surface in one tick. */
	private static final int DEEPEST = 6;

	private static final Map<Integer, Long> LAST = new HashMap<>();

	private Splashes() {
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(SplashPayload.TYPE, SplashPayload.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST.clear());
	}

	/** Called when anything touches water after it has been dry, with the blocks it has fallen. */
	public static void enter(Entity entity, float fallen) {
		if (!(entity.level() instanceof ServerLevel level) || fallen < LEAST_FALL || entity.isPassenger() || !SeasonConfig.get().splashes) {
			return;
		}
		float weight = weightOf(entity);
		double surface = weight > 0.0F ? surfaceAt(level, entity.getX(), entity.getY(), entity.getZ()) : Double.NaN;
		if (Double.isNaN(surface) || !rested(entity, level.getGameTime())) {
			return;
		}
		boolean cannonball = entity instanceof Player && entity.isShiftKeyDown();
		splash(level, entity, new Vec3(entity.getX(), surface, entity.getZ()), sizeOf(fallen, weight, cannonball), cannonball);
		if (entity instanceof ServerPlayer player) {
			Body.plunge(player);
		}
	}

	static float sizeOf(float fall, float weight, boolean cannonball) {
		float height = 0.3F + 0.24F * Mth.sqrt(Math.max(0.0F, fall - 1.0F));
		return Math.min(BIGGEST, Math.min(1.5F, height) * weight * (cannonball ? CANNONBALL : 1.0F));
	}

	private static boolean rested(Entity entity, long now) {
		Long last = LAST.put(entity.getId(), now);
		if (LAST.size() > 200) {
			LAST.values().removeIf(time -> Math.abs(now - time) > PAUSE);
		}
		return last == null || Math.abs(now - last) > PAUSE;
	}

	/** 1 for a player. Small things like arrows make no splash of their own. */
	private static float weightOf(Entity entity) {
		if (entity instanceof ItemEntity item) {
			return item.getItem().getItem() instanceof BlockItem ? ITEM_WEIGHT : 0.0F;
		}
		if (!(entity instanceof LivingEntity || entity instanceof VehicleEntity || entity instanceof SledEntity || entity instanceof SwimRingEntity || entity instanceof FallingBlockEntity
				|| entity instanceof PrimedTnt)) {
			return 0.0F;
		}
		double space = entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight();
		return Mth.clamp((float) Math.cbrt(space) / PLAYER, 0.35F, 1.8F);
	}

	/** Height of the open water at this place, or not a number if there is none to splash in, as below a waterfall. */
	public static double surfaceAt(Level level, double x, double y, double z) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(x, y, z).mutable();
		if (!level.getFluidState(pos).is(FluidTags.WATER)) {
			pos.move(0, -1, 0);
		}
		for (int i = 0; i < DEEPEST && level.getFluidState(pos.above()).is(FluidTags.WATER); i++) {
			pos.move(0, 1, 0);
		}
		FluidState water = level.getFluidState(pos);
		if (!water.is(FluidTags.WATER) || water.hasProperty(FlowingFluid.FALLING) && water.getValue(FlowingFluid.FALLING)
				|| !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
			return Double.NaN;
		}
		float height = water.getHeight(level, pos);
		return height < SHALLOW ? Double.NaN : pos.getY() + height;
	}

	/** Makes a splash of a size, where 1 is a player from a high rock. */
	public static void splash(ServerLevel level, Entity source, Vec3 at, float size, boolean cannonball) {
		SplashPayload news = new SplashPayload(at.x, at.y, at.z, size);
		for (ServerPlayer player : PlayerLookup.around(level, at, SEEN_FROM)) {
			if (ServerPlayNetworking.canSend(player, SplashPayload.TYPE)) {
				ServerPlayNetworking.send(player, news);
			}
		}
		boolean big = size >= BIG;
		float pitch = (big ? 1.15F - 0.15F * size : 1.35F - 0.45F * size) * (0.94F + 0.12F * level.getRandom().nextFloat());
		level.playSound(null, at.x, at.y, at.z, big ? LeisureSounds.SPLASH_BIG : LeisureSounds.SPLASH_SMALL,
				source instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL, big ? 0.8F + 0.35F * size : 0.35F + 0.5F * size, pitch);
		if (big) {
			wet(level, source, at, size, cannonball);
		}
	}

	/** Those nearby get wet, and a cannonball pushes them and everything afloat away. */
	private static void wet(ServerLevel level, Entity source, Vec3 at, float size, boolean cannonball) {
		double reach = (cannonball ? 1.5 : 0.8) + size * 1.5;
		for (Entity other : level.getEntities(source, new AABB(at, at).inflate(reach, 2.0, reach))) {
			Vec3 away = new Vec3(other.getX() - at.x, 0.0, other.getZ() - at.z);
			float near = (float) (1.0 - away.length() / reach);
			if (near <= 0.0F || other.isSpectator()) {
				continue;
			}
			other.clearFire();
			if (other instanceof ServerPlayer player) {
				Body.soak(player, Math.min(1.0F, (cannonball ? 1.2F : 0.6F) * near));
			}
			if (cannonball && !other.isPassenger() && (other.isInWater() || other instanceof VehicleEntity)) {
				push(other, away.normalize().scale(0.3 * size * near).add(0.0, 0.12 * near, 0.0));
			}
		}
	}

	private static void push(Entity afloat, Vec3 wave) {
		afloat.setDeltaMovement(afloat.getDeltaMovement().add(wave));
		// What a player moves is moved by that player's computer, so it has to hear of the wave.
		ServerPlayer mover = afloat instanceof ServerPlayer player ? player : afloat.getControllingPassenger() instanceof ServerPlayer rider ? rider : null;
		if (mover != null) {
			mover.connection.send(new ClientboundSetEntityMotionPacket(afloat.getId(), wave));
		} else {
			afloat.hasImpulse = true;
		}
	}
}
