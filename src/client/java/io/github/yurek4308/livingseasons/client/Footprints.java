package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import io.github.yurek4308.livingseasons.RoofSnowBlock;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everybody who walks over snow, mud or sand leaves prints. New snow, wind and rain wipe them out again. */
final class Footprints {
	private static final int MOST = 4000;
	private static final double REACH = 48.0;
	private static final int REFRESH = 20;

	private static final class Print {
		double x;
		double y;
		double z;
		float turn;
		float half;
		PrintArt.Foot foot;
		PrintArt.Ground ground;
		BlockPos pos;
		float strength = 1.0F;
		int light;
	}

	private static final class Walker {
		double x;
		double z;
		double printed;
		double heard;
		boolean left;
		long seen;
	}

	/** The ground below a foot. */
	private record Spot(PrintArt.Ground ground, BlockPos pos, double y) {
	}

	private static final List<Print> PRINTS = new ArrayList<>();
	private static final Map<Integer, Walker> WALKERS = new HashMap<>();
	private static Overlays.Picture picture;
	private static PrintArt art;
	private static int cursor;

	private Footprints() {
	}

	static void reset() {
		PRINTS.clear();
		WALKERS.clear();
	}

	static void repaint() {
		art = null;
	}

	static int count() {
		return PRINTS.size();
	}

	static void tick(ClientLevel level, Vec3 camera) {
		long now = level.getGameTime();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity.distanceToSqr(camera) < REACH * REACH && leavesPrints(entity)) {
				walk(level, entity, now);
			}
		}
		if (now % 100L == 0L) {
			WALKERS.values().removeIf(walker -> now - walker.seen > 100L);
		}
		fade(level);
	}

	private static boolean leavesPrints(Entity entity) {
		if (entity.isPassenger() || entity.isSpectator() || entity.isInvisible()) {
			return false;
		}
		return entity instanceof SledEntity || entity instanceof LivingEntity && !(entity instanceof FlyingAnimal && !(entity instanceof Chicken) && !entity.onGround())
				&& !(entity instanceof AmbientCreature) && !(entity instanceof WaterAnimal) && !(entity instanceof ArmorStand);
	}

	private static void walk(ClientLevel level, Entity entity, long now) {
		Walker walker = WALKERS.get(entity.getId());
		if (walker == null) {
			walker = new Walker();
			walker.x = entity.getX();
			walker.z = entity.getZ();
			WALKERS.put(entity.getId(), walker);
		}
		walker.seen = now;
		double dx = entity.getX() - walker.x;
		double dz = entity.getZ() - walker.z;
		walker.x = entity.getX();
		walker.z = entity.getZ();
		double moved = Math.sqrt(dx * dx + dz * dz);
		if (moved > 4.0 || moved < 1.0E-4 || !entity.onGround() && !(entity instanceof SledEntity sled && sled.isGliding())) {
			return;
		}
		if (entity instanceof Player player && SeasonConfig.get().weatherSounds) {
			walker.heard += moved;
			if (walker.heard > (player.isCrouching() ? 0.95 : player.isSprinting() ? 1.9 : 1.6)) {
				walker.heard = 0.0;
				sound(level, player);
			}
		}
		if (!SeasonConfig.get().footprints) {
			return;
		}
		PrintArt.Foot foot = footOf(entity);
		walker.printed += moved;
		float size = entity.getBbWidth();
		double stride = switch (foot) {
			case RUNNER -> 0.24;
			case BOOT -> (entity.isCrouching() ? 0.42 : entity.isSprinting() ? 1.05 : 0.72) * Math.max(0.5, entity.getBbHeight() / 1.8);
			case DOT -> 0.3;
			case ROUND -> Math.max(0.4, size * 0.9);
			case BIRD -> 0.26;
			default -> 0.3 + 0.35 * size;
		};
		if (walker.printed < stride) {
			return;
		}
		walker.printed = 0.0;
		walker.left = !walker.left;
		float turn = (float) Math.atan2(dx, -dz);
		double sideX = Math.cos(turn);
		double sideZ = Math.sin(turn);
		double side = walker.left ? -1.0 : 1.0;
		double forwardX = Math.sin(turn);
		double forwardZ = -Math.cos(turn);
		switch (foot) {
			case BOOT -> print(level, entity, foot, sideX * side * size * 0.2, sideZ * side * size * 0.2, turn + (float) side * 0.12F, 0.17F * size / 0.6F);
			case BIRD -> print(level, entity, foot, sideX * side * 0.09, sideZ * side * 0.09, turn, 0.085F);
			case ROUND -> print(level, entity, foot, 0.0, 0.0, turn, size * 0.42F);
			case RUNNER -> {
				print(level, entity, foot, sideX * 0.37, sideZ * 0.37, turn, 0.14F);
				print(level, entity, foot, -sideX * 0.37, -sideZ * 0.37, turn, 0.14F);
			}
			default -> {
				// Four legs: one front foot and the hind foot on the other side.
				double half = size * 0.42;
				float print = foot == PrintArt.Foot.DOT ? 0.035F + 0.02F * size : 0.06F + 0.055F * size;
				print(level, entity, foot, forwardX * half + sideX * side * size * 0.27, forwardZ * half + sideZ * side * size * 0.27, turn, print);
				print(level, entity, foot, -forwardX * half - sideX * side * size * 0.27, -forwardZ * half - sideZ * side * size * 0.27, turn, print);
			}
		}
	}

	private static PrintArt.Foot footOf(Entity entity) {
		if (entity instanceof SledEntity) {
			return PrintArt.Foot.RUNNER;
		}
		if (entity instanceof Chicken || entity instanceof Parrot) {
			return PrintArt.Foot.BIRD;
		}
		if (entity instanceof Wolf || entity instanceof Cat || entity instanceof Ocelot || entity instanceof Fox || entity instanceof PolarBear
				|| entity instanceof Panda || entity instanceof Rabbit) {
			return PrintArt.Foot.PAW;
		}
		if (entity instanceof Spider || entity instanceof Silverfish || entity instanceof Endermite) {
			return PrintArt.Foot.DOT;
		}
		if (entity instanceof Slime) {
			return PrintArt.Foot.ROUND;
		}
		// People and monsters on two legs are tall and narrow, whatever mod they come from.
		if (entity instanceof Player || entity.getBbHeight() > entity.getBbWidth() * 1.7F && !(entity instanceof Animal)) {
			return PrintArt.Foot.BOOT;
		}
		return entity instanceof Animal ? PrintArt.Foot.HOOF : PrintArt.Foot.PAW;
	}

	private static void print(ClientLevel level, Entity entity, PrintArt.Foot foot, double dx, double dz, float turn, float half) {
		double x = entity.getX() + dx;
		double z = entity.getZ() + dz;
		Spot spot = spotAt(level, x, entity.getY(), z);
		if (spot == null || PRINTS.size() >= MOST) {
			return;
		}
		// A print over an edge would float in the air.
		for (int i = 0; i < 4; i++) {
			Spot corner = spotAt(level, x + (i % 2 == 0 ? half : -half), entity.getY(), z + (i < 2 ? half : -half));
			if (corner == null || Math.abs(corner.y - spot.y) > 0.01) {
				return;
			}
		}
		Print print = new Print();
		print.x = x;
		print.y = spot.y + 0.004 + PRINTS.size() % 16 * 0.0002;
		print.z = z;
		print.turn = turn;
		print.half = half * 1.1F;
		print.foot = foot;
		print.ground = spot.ground;
		print.pos = spot.pos;
		print.light = LevelRenderer.getLightColor(level, BlockPos.containing(x, spot.y + 0.1, z));
		PRINTS.add(print);
	}

	private static Spot spotAt(ClientLevel level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y + 0.15, z);
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.MUD_PUDDLE)) {
			return new Spot(PrintArt.Ground.MUD, pos, pos.getY() + 0.3 / 16.0);
		}
		if (Snow.isSnow(state)) {
			int layers = state.getValue(SnowLayerBlock.LAYERS);
			if (state.getBlock() instanceof RoofSnowBlock) {
				return null;
			}
			double low = state.getBlock() instanceof SnowyPlantBlock plant && plant.isLow() && layers < 8 ? 1.0 / 16.0 : 0.0;
			return new Spot(PrintArt.Ground.SNOW, pos, pos.getY() + layers / 8.0 - low);
		}
		if (!state.getCollisionShape(level, pos).isEmpty() || state.is(SeasonBlocks.LEAF_PILE) || !state.getFluidState().isEmpty()) {
			return null;
		}
		BlockPos under = pos.below();
		BlockState below = level.getBlockState(under);
		if (below.is(Blocks.SNOW_BLOCK) || Snow.isSnow(below) && below.getValue(SnowLayerBlock.LAYERS) == 8) {
			return new Spot(PrintArt.Ground.SNOW, under, pos.getY());
		}
		if (below.is(Blocks.MUD)) {
			return new Spot(PrintArt.Ground.MUD, under, pos.getY());
		}
		return below.is(BlockTags.SAND) ? new Spot(PrintArt.Ground.SAND, under, pos.getY()) : null;
	}

	/** Looks after a share of the prints every tick. */
	private static void fade(ClientLevel level) {
		int share = PRINTS.size() / REFRESH + 1;
		float wind = SeasonClock.isRunning() ? SeasonClock.windStrength() : 0.1F;
		boolean falling = level.isRaining();
		float severity = SeasonClock.severity();
		for (int n = 0; n < share && !PRINTS.isEmpty(); n++) {
			cursor = (cursor + 1) % PRINTS.size();
			Print print = PRINTS.get(cursor);
			BlockPos above = BlockPos.containing(print.x, print.y + 0.1, print.z);
			boolean open = level.canSeeSky(above);
			float loss = switch (print.ground) {
				case SNOW -> 1.0F / 12000.0F + (open ? wind * wind / 5000.0F + (falling ? (0.4F + severity) / 1100.0F : 0.0F)
						+ (SeasonClock.weather() == Weather.BLIZZARD ? 1.0F / 250.0F : 0.0F) : 0.0F);
				case MUD -> 1.0F / 8000.0F + (open && falling ? (0.4F + severity) / 900.0F : 0.0F);
				case SAND -> 1.0F / 4000.0F + (open ? wind * wind / 900.0F + (falling ? 1.0F / 300.0F : 0.0F) : 0.0F);
			};
			print.strength -= loss * REFRESH;
			print.light = LevelRenderer.getLightColor(level, above);
			Spot now = spotAt(level, print.x, print.y - 0.004, print.z);
			if (print.strength <= 0.0F || now == null || now.ground != print.ground || Math.abs(now.y - print.y) > 0.03) {
				PRINTS.set(cursor, PRINTS.getLast());
				PRINTS.removeLast();
			}
		}
	}

	// Sounds of steps --------------------------------------------------------------------------------

	private static void sound(ClientLevel level, Player player) {
		BlockPos pos = BlockPos.containing(player.getX(), player.getY() + 0.15, player.getZ());
		BlockState state = level.getBlockState(pos);
		Spot spot = spotAt(level, player.getX(), player.getY(), player.getZ());
		boolean quiet = player.isCrouching();
		RandomSource random = level.getRandom();
		SoundEvent sound;
		float volume;
		float pitch = 0.88F + random.nextFloat() * 0.26F;
		if (state.is(SeasonBlocks.LEAF_PILE)) {
			sound = quiet ? SeasonSounds.STEP_LEAVES_SOFT : SeasonSounds.LEAVES;
			volume = quiet ? 0.16F : 0.45F;
		} else if (spot != null && spot.ground == PrintArt.Ground.MUD) {
			sound = quiet ? SeasonSounds.STEP_MUD_SOFT : SeasonSounds.STEP_MUD;
			volume = quiet ? 0.16F : 0.5F;
		} else if (spot != null && spot.ground == PrintArt.Ground.SNOW) {
			sound = quiet ? SeasonSounds.STEP_SNOW_SOFT : SeasonSounds.STEP_SNOW;
			// Deep snow sounds dull, thin frozen snow crisp.
			int layers = Snow.isSnow(state) ? state.getValue(SnowLayerBlock.LAYERS) : 8;
			pitch *= 1.12F - layers * 0.03F;
			volume = quiet ? 0.14F : 0.42F;
		} else if (level.isRainingAt(pos.above()) || SeasonClock.wetness() > 0.6F && level.canSeeSky(pos) && !player.isInWater()) {
			sound = quiet ? SeasonSounds.STEP_WET_SOFT : SeasonSounds.STEP_WET;
			volume = (quiet ? 0.12F : 0.34F) * (level.isRaining() ? 1.0F : 0.6F);
		} else {
			return;
		}
		level.playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS,
				volume * (player.isSprinting() ? 1.25F : 1.0F) * (0.85F + random.nextFloat() * 0.3F), pitch, false);
	}

	// Drawing --------------------------------------------------------------------------------------

	static void render(Vec3 camera, MultiBufferSource.BufferSource buffers) {
		if (PRINTS.isEmpty()) {
			return;
		}
		if (art == null) {
			art = new PrintArt(Math.max(16, Overlays.detail() / 2));
			if (picture != null) {
				picture.close();
			}
			picture = new Overlays.Picture("footprints", art.width, art.height);
			picture.show(art.paint());
		}
		VertexConsumer buffer = buffers.getBuffer(picture.type);
		float columns = PrintArt.Foot.values().length;
		float rows = PrintArt.Ground.values().length;
		for (Print print : PRINTS) {
			double x = print.x - camera.x;
			double y = print.y - camera.y;
			double z = print.z - camera.z;
			if (x * x + y * y + z * z > REACH * REACH) {
				continue;
			}
			float cos = Mth.cos(print.turn) * print.half;
			float sin = Mth.sin(print.turn) * print.half;
			float u = print.foot.ordinal() / columns;
			float v = print.ground.ordinal() / rows;
			float alpha = Math.min(1.0F, print.strength * 1.6F);
			for (int corner = 0; corner < 4; corner++) {
				float cu = corner < 2 ? -1.0F : 1.0F;
				float cv = corner == 1 || corner == 2 ? 1.0F : -1.0F;
				Overlays.vertex(buffer, x + cu * cos - cv * sin, y, z + cu * sin + cv * cos, u + (cu + 1.0F) / 2.0F / columns,
						v + (cv + 1.0F) / 2.0F / rows, 0xFFFFFF, alpha, print.light);
			}
		}
		buffers.endBatch(picture.type);
	}
}
