package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.AshBlock;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.RoofSnowBlock;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.AbstractGolem;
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
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everybody who walks over snow, mud or sand leaves prints. New snow, wind and rain wipe them out again. */
final class Footprints {
	private static final int MOST = 4000;
	private static final double REACH = 48.0;
	private static final int REFRESH = 20;
	/** The style in which prints go down into the ground. Anything else paints them. */
	private static final int PRESSED = 0;
	private static final double PRESS_REACH = 30.0;
	/** From this many layers on snow counts as deep. */
	private static final int DEEP = 4;
	/** How much water sticks to somebody who comes out of it. After rain it is less than 1. */
	private static final float BATHED = 1.7F;
	/** Prints lie this high above the ground, so that they do not flicker. */
	private static final double LIFT = 0.004;

	private static final class Print {
		double x;
		double y;
		double z;
		float turn;
		float half;
		/** How many times longer than wide. */
		float stretch = 1.0F;
		/** The left foot is the right one seen in a mirror. */
		boolean mirrored;
		PrintArt.Foot foot;
		PrintArt.Ground ground;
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
		/** The highest point since the feet left the ground. */
		double highest;
		boolean airborne;
		/** What sticks to the feet, and how much is left of it. */
		PrintArt.Ground carried = PrintArt.Ground.WET;
		float carrying;
	}

	/** The ground below a foot. Soft ground can be pressed down, on the rest prints are only painted. */
	private record Spot(PrintArt.Ground ground, double y, boolean soft) {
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
		Dents.reset();
		WALKERS.clear();
	}

	static void repaint() {
		art = null;
	}

	static int count() {
		return PRINTS.size() + Dents.count();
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
		Dents.tick(Minecraft.getInstance(), level);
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
		if (entity.isInWater()) {
			walker.carried = PrintArt.Ground.WET;
			walker.carrying = BATHED;
		}
		double dx = entity.getX() - walker.x;
		double dz = entity.getZ() - walker.z;
		walker.x = entity.getX();
		walker.z = entity.getZ();
		double moved = Math.sqrt(dx * dx + dz * dz);
		boolean grounded = entity.onGround() || entity instanceof SledEntity sled && sled.isGliding();
		if (!grounded) {
			walker.highest = walker.airborne ? Math.max(walker.highest, entity.getY()) : entity.getY();
			walker.airborne = true;
			return;
		}
		if (walker.airborne) {
			walker.airborne = false;
			if (SeasonConfig.get().footprints && moved < 4.0) {
				land(level, entity, walker.highest - entity.getY());
			}
		}
		if (moved > 4.0 || moved < 1.0E-4) {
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
			case BOOT, SMOOTH, BARE, BONE -> (entity.isCrouching() ? 0.42 : entity.isSprinting() ? 1.0 : 0.68) * Math.max(0.5, entity.getBbHeight() / 1.8);
			case DOT -> 0.3;
			case ROUND -> Math.max(0.4, size * 0.9);
			case BIRD -> 0.24;
			case RABBIT -> 0.55;
			case SQUARE -> 0.45 * size + 0.2;
			default -> 0.3 + 0.35 * size;
		};
		if (walker.printed < stride) {
			return;
		}
		walker.printed = walker.printed > stride * 2.0 ? 0.0 : walker.printed - stride;
		walker.left = !walker.left;
		float turn = (float) Math.atan2(dx, -dz);
		step(level, entity, walker, foot, turn);
	}

	/** One step: where each foot comes down. Front is where the walker is heading. */
	private static void step(ClientLevel level, Entity entity, Walker walker, PrintArt.Foot foot, float turn) {
		float size = entity.getBbWidth();
		float side = walker.left ? -1.0F : 1.0F;
		float sneaking = entity.isCrouching() ? 0.6F : 1.0F;
		switch (foot) {
			case BOOT, SMOOTH, BARE, BONE -> {
				float half = (foot == PrintArt.Foot.BONE ? 0.15F : 0.18F) * size / 0.6F;
				// Zombies and the like shuffle along with their feet apart.
				boolean shuffling = entity instanceof Zombie;
				if (foot(level, entity, walker, foot, side * size * (shuffling ? 0.26F : 0.2F), 0.0F, turn + side * (shuffling ? 0.3F : 0.13F), half, 1.0F, sneaking)
						== PrintArt.Ground.DEEP_SNOW || shuffling) {
					// Through deep snow a leg leaves a furrow behind the foot.
					foot(level, entity, walker, PrintArt.Foot.DRAG, side * size * 0.2F, -half * 2.3F, turn, half * 0.85F, 1.5F, shuffling ? 0.75F : 0.6F);
				}
			}
			case BIRD -> foot(level, entity, walker, foot, side * 0.09F, 0.0F, turn - side * 0.12F, 0.1F, 1.0F, 1.0F);
			case ROUND -> foot(level, entity, walker, foot, 0.0F, 0.0F, turn, size * 0.42F, 1.0F, 1.0F);
			case RABBIT -> foot(level, entity, walker, foot, 0.0F, 0.0F, turn, 0.19F, 1.0F, 1.0F);
			case RUNNER -> {
				foot(level, entity, walker, foot, 0.37F, 0.0F, turn, 0.14F, 1.0F, 1.0F);
				foot(level, entity, walker, foot, -0.37F, 0.0F, turn, 0.14F, 1.0F, 1.0F);
			}
			default -> {
				// Four legs: one front foot, and the hind foot on the other side, which nearly steps into the print before it.
				float reach = size * 0.42F;
				float half = switch (foot) {
					case DOT -> 0.04F + 0.025F * size;
					case SQUARE -> entity instanceof Creeper ? 0.11F : 0.13F * size;
					case BEAR -> 0.15F * size;
					case HORSESHOE -> 0.13F;
					default -> 0.075F + 0.06F * size;
				};
				if (foot == PrintArt.Foot.SQUARE && !(entity instanceof Creeper)) {
					foot(level, entity, walker, foot, side * size * 0.28F, 0.0F, turn, half, 1.0F, 1.0F);
					return;
				}
				float apart = size * 0.24F;
				PrintArt.Ground ground = foot(level, entity, walker, foot, side * apart, reach, turn, half, 1.0F, 1.0F);
				foot(level, entity, walker, foot, -side * apart, -reach, turn, half * 0.94F, 1.0F, 1.0F);
				if (ground == PrintArt.Ground.DEEP_SNOW && size > 0.7F) {
					foot(level, entity, walker, PrintArt.Foot.DRAG, side * apart, reach - half * 2.2F, turn, half * 0.8F, 1.4F, 0.5F);
				}
			}
		}
	}

	/** Both feet at once, deeper the longer the fall was. After a long fall it is more than the feet. */
	private static void land(ClientLevel level, Entity entity, double fallen) {
		PrintArt.Foot foot = footOf(entity);
		Walker walker = WALKERS.get(entity.getId());
		if (fallen < 0.5 || foot == PrintArt.Foot.RUNNER || walker == null) {
			return;
		}
		float turn = (float) Math.toRadians(entity.getYRot() + 180.0F);
		float size = entity.getBbWidth();
		if (fallen > 3.5) {
			foot(level, entity, walker, PrintArt.Foot.ROUND, 0.0F, 0.0F, turn, Math.min(0.49F, size * 0.75F), 1.0F, 1.0F);
		}
		if (foot == PrintArt.Foot.BOOT || foot == PrintArt.Foot.SMOOTH || foot == PrintArt.Foot.BARE || foot == PrintArt.Foot.BONE) {
			foot(level, entity, walker, foot, size * 0.22F, 0.0F, turn + 0.15F, 0.195F * size / 0.6F, 1.0F, 1.0F);
			foot(level, entity, walker, foot, -size * 0.22F, 0.0F, turn - 0.15F, 0.195F * size / 0.6F, 1.0F, 1.0F);
		}
	}

	private static PrintArt.Foot footOf(Entity entity) {
		if (entity instanceof SledEntity) {
			return PrintArt.Foot.RUNNER;
		}
		if (entity instanceof Player player) {
			return ClothesLayer.hasSmoothSoles(player) ? PrintArt.Foot.SMOOTH
					: player.getItemBySlot(EquipmentSlot.FEET).isEmpty() && SeasonConfig.get().bareFeet ? PrintArt.Foot.BARE : PrintArt.Foot.BOOT;
		}
		if (entity instanceof Chicken || entity instanceof Parrot) {
			return PrintArt.Foot.BIRD;
		}
		if (entity instanceof Rabbit) {
			return PrintArt.Foot.RABBIT;
		}
		if (entity instanceof PolarBear || entity instanceof Panda) {
			return PrintArt.Foot.BEAR;
		}
		if (entity instanceof Wolf || entity instanceof Cat || entity instanceof Ocelot || entity instanceof Fox) {
			return PrintArt.Foot.PAW;
		}
		if (entity instanceof Spider || entity instanceof Silverfish || entity instanceof Endermite) {
			return PrintArt.Foot.DOT;
		}
		if (entity instanceof Slime) {
			return PrintArt.Foot.ROUND;
		}
		if (entity instanceof Creeper || entity instanceof AbstractGolem) {
			return PrintArt.Foot.SQUARE;
		}
		if (entity instanceof AbstractSkeleton) {
			return PrintArt.Foot.BONE;
		}
		if (entity instanceof Camel) {
			return PrintArt.Foot.CLOVEN;
		}
		if (entity instanceof AbstractHorse) {
			return entity instanceof Llama ? PrintArt.Foot.CLOVEN : PrintArt.Foot.HORSESHOE;
		}
		if (entity instanceof Animal) {
			return PrintArt.Foot.CLOVEN;
		}
		// People and monsters on two legs are tall and narrow, whatever mod they come from.
		boolean upright = entity.getBbHeight() > entity.getBbWidth() * 1.7F;
		return !upright ? PrintArt.Foot.PAW : entity instanceof Zombie ? PrintArt.Foot.BARE : PrintArt.Foot.BOOT;
	}

	/**
	 * Puts down one foot.
	 *
	 * @param side to the right of the middle
	 * @param ahead in front of the middle
	 * @return the ground it came down on, or null if nothing can be seen there
	 */
	@Nullable
	private static PrintArt.Ground foot(ClientLevel level, Entity entity, Walker walker, PrintArt.Foot foot, float side, float ahead, float turn, float half,
			float stretch, float strength) {
		double heading = turn;
		double x = entity.getX() + Math.cos(heading) * side + Math.sin(heading) * ahead;
		double z = entity.getZ() + Math.sin(heading) * side - Math.cos(heading) * ahead;
		Spot spot = spotAt(level, x, entity.getY(), z);
		float clear = strength;
		if (spot == null) {
			if (walker.carrying < 0.08F || foot == PrintArt.Foot.DRAG || !SeasonConfig.get().dirtyFeet) {
				return null;
			}
			spot = floorAt(level, x, entity.getY(), z, walker.carried);
			clear = Math.min(1.0F, walker.carrying);
			walker.carrying -= spot == null ? 0.02F : 0.085F;
			if (spot == null) {
				return null;
			}
		} else if (spot.ground == PrintArt.Ground.MUD) {
			walker.carried = PrintArt.Ground.DIRT;
			walker.carrying = 1.0F;
		} else if (spot.ground != PrintArt.Ground.SAND && (walker.carried == PrintArt.Ground.WET || walker.carrying < 0.4F)) {
			walker.carried = PrintArt.Ground.WET;
			walker.carrying = 0.9F;
		} else {
			// Snow and sand brush the mud off.
			walker.carrying = Math.max(0.0F, walker.carrying - 0.06F);
		}
		boolean mirrored = side < 0.0F && (foot == PrintArt.Foot.BARE || foot == PrintArt.Foot.BOOT || foot == PrintArt.Foot.SMOOTH);
		if (spot.soft && SeasonConfig.get().footprintStyle == PRESSED) {
			if (foot == PrintArt.Foot.DRAG && !(entity instanceof Zombie)) {
				return spot.ground;
			}
			if (entity.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < PRESS_REACH * PRESS_REACH) {
				Dents.press(level, foot, x, spot.y, z, turn, half, stretch, mirrored,
						foot == PrintArt.Foot.DRAG || foot == PrintArt.Foot.BIRD || foot == PrintArt.Foot.DOT ? 1 : foot == PrintArt.Foot.ROUND && entity instanceof Player ? 3 : 2);
			}
			return spot.ground;
		}
		float wide = half * 0.8F;
		if (!isEven(level, x, z, entity.getY(), wide, spot)) {
			// A print over an edge would float in the air, so it moves onto the block that bears most of it.
			double cellX = Math.floor(x);
			double cellZ = Math.floor(z);
			x = Mth.clamp(x, cellX + wide, cellX + 1.0 - wide);
			z = Mth.clamp(z, cellZ + wide, cellZ + 1.0 - wide);
			if (wide > 0.45F || !isEven(level, x, z, entity.getY(), wide * 0.98F, spot)) {
				return spot.ground;
			}
		}
		if (PRINTS.size() >= MOST) {
			PRINTS.removeFirst();
		}
		Print print = new Print();
		print.x = x;
		print.y = spot.y + LIFT + PRINTS.size() % 16 * 0.0002;
		print.z = z;
		print.turn = turn;
		print.half = half * 1.1F;
		print.stretch = stretch;
		print.mirrored = mirrored;
		print.foot = foot;
		print.ground = spot.ground;
		print.strength = clear;
		print.light = LevelRenderer.getLightColor(level, BlockPos.containing(x, spot.y + 0.1, z));
		PRINTS.add(print);
		return spot.ground;
	}

	private static boolean isEven(ClientLevel level, double x, double z, double y, float half, Spot spot) {
		for (int i = 0; i < 4; i++) {
			double cx = x + (i % 2 == 0 ? half : -half);
			double cz = z + (i < 2 ? half : -half);
			Spot corner = isCarried(spot.ground) ? floorAt(level, cx, y, cz, spot.ground) : spotAt(level, cx, y, cz);
			if (corner == null || Math.abs(corner.y - spot.y) > 0.01) {
				return false;
			}
		}
		return true;
	}

	private static boolean isCarried(PrintArt.Ground ground) {
		return ground == PrintArt.Ground.DIRT || ground == PrintArt.Ground.WET;
	}

	/** Ground soft enough to take a print, or null. */
	@Nullable
	private static Spot spotAt(ClientLevel level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y + 0.15, z);
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.MUD_PUDDLE)) {
			return new Spot(PrintArt.Ground.MUD, pos.getY() + 0.3 / 16.0, false);
		}
		if (state.is(WonderBlocks.ASH)) {
			return new Spot(PrintArt.Ground.SAND, pos.getY() + state.getValue(AshBlock.LAYERS) * AshBlock.LAYER_HEIGHT / 16.0, false);
		}
		if (Snow.isSnow(state)) {
			int layers = state.getValue(SnowLayerBlock.LAYERS);
			if (state.getBlock() instanceof RoofSnowBlock) {
				return null;
			}
			double low = state.getBlock() instanceof SnowyPlantBlock plant && plant.isLow() && layers < 8 ? 1.0 / 16.0 : 0.0;
			boolean deep = layers >= DEEP || Snow.isSnow(level.getBlockState(pos.below()));
			return new Spot(deep ? PrintArt.Ground.DEEP_SNOW : PrintArt.Ground.SNOW, pos.getY() + layers / 8.0 - low, Dents.surfaceOf(state) > 0);
		}
		if (!state.getCollisionShape(level, pos).isEmpty() || state.is(SeasonBlocks.LEAF_PILE) || !state.getFluidState().isEmpty()) {
			return null;
		}
		BlockState below = level.getBlockState(pos.below());
		if (below.is(Blocks.SNOW_BLOCK) || Snow.isSnow(below) && below.getValue(SnowLayerBlock.LAYERS) == 8) {
			return new Spot(PrintArt.Ground.DEEP_SNOW, pos.getY(), Dents.surfaceOf(below) > 0);
		}
		if (below.is(Blocks.MUD)) {
			return new Spot(PrintArt.Ground.MUD, pos.getY(), true);
		}
		return below.is(BlockTags.SAND) ? new Spot(PrintArt.Ground.SAND, pos.getY(), Dents.surfaceOf(below) > 0) : null;
	}

	/** A clean, hard floor on which dirty or wet feet can be seen, or null. */
	@Nullable
	private static Spot floorAt(ClientLevel level, double x, double y, double z, PrintArt.Ground carried) {
		BlockPos under = BlockPos.containing(x, y - 0.05, z);
		BlockState state = level.getBlockState(under);
		if (state.is(BlockTags.DIRT) || state.is(BlockTags.LEAVES) || state.is(BlockTags.ICE) || state.is(BlockTags.SAND) || Snow.isSnow(state)) {
			return null;
		}
		VoxelShape shape = state.getCollisionShape(level, under);
		if (shape.isEmpty() || !state.getFluidState().isEmpty()) {
			return null;
		}
		double top = under.getY() + shape.max(Direction.Axis.Y);
		// Only flat tops: full blocks, slabs and carpets, but no fences and stairs.
		boolean flat = shape.min(Direction.Axis.X) <= 0.0 && shape.max(Direction.Axis.X) >= 1.0 && shape.min(Direction.Axis.Z) <= 0.0
				&& shape.max(Direction.Axis.Z) >= 1.0 && shape.toAabbs().size() == 1;
		return flat && Math.abs(top - y) < 0.06 ? new Spot(carried, top, false) : null;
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
				case SNOW, DEEP_SNOW -> (1.0F / 12000.0F + (open ? wind * wind / 5000.0F + (falling ? (0.4F + severity) / 1100.0F : 0.0F)
						+ (SeasonClock.weather() == Weather.BLIZZARD ? 1.0F / 250.0F : 0.0F) : 0.0F)) * (print.ground == PrintArt.Ground.DEEP_SNOW ? 0.6F : 1.0F);
				case MUD -> 1.0F / 8000.0F + (open && falling ? (0.4F + severity) / 900.0F : 0.0F);
				case SAND -> 1.0F / 4000.0F + (open ? wind * wind / 900.0F + (falling ? 1.0F / 300.0F : 0.0F) : 0.0F);
				case DIRT -> 1.0F / 9000.0F + (open && falling ? 1.0F / 200.0F : 0.0F);
				// Water dries within a minute.
				case WET -> 1.0F / 1100.0F;
			};
			print.strength -= loss * REFRESH;
			print.light = LevelRenderer.getLightColor(level, above);
			double surface = print.y - LIFT;
			Spot now = isCarried(print.ground) ? floorAt(level, print.x, surface, print.z, print.ground) : spotAt(level, print.x, surface, print.z);
			if (now != null && !isCarried(print.ground) && isSnow(now.ground) == isSnow(print.ground) && now.y < surface - 0.01 && now.y > surface - 0.3) {
				// Others have trodden the snow down around it.
				print.y = now.y + LIFT;
				surface = now.y;
			}
			if (print.strength <= 0.0F || now == null || isSnow(now.ground) != isSnow(print.ground) || Math.abs(now.y - surface) > 0.03) {
				PRINTS.set(cursor, PRINTS.getLast());
				PRINTS.removeLast();
			}
		}
	}

	private static boolean isSnow(PrintArt.Ground ground) {
		return ground == PrintArt.Ground.SNOW || ground == PrintArt.Ground.DEEP_SNOW;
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
		} else if (spot != null && isSnow(spot.ground)) {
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
				volume * (float) SeasonConfig.get().stepVolume * (player.isSprinting() ? 1.25F : 1.0F) * (0.85F + random.nextFloat() * 0.3F), pitch, false);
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
			float tall = print.stretch;
			float u = print.foot.ordinal() / columns;
			float v = print.ground.ordinal() / rows;
			float alpha = Math.min(1.0F, print.strength * 1.6F);
			for (int corner = 0; corner < 4; corner++) {
				float cu = corner < 2 ? -1.0F : 1.0F;
				float cv = corner == 1 || corner == 2 ? 1.0F : -1.0F;
				Overlays.vertex(buffer, x + cu * cos - cv * tall * sin, y, z + cu * sin + cv * tall * cos, u + ((print.mirrored ? -cu : cu) + 1.0F) / 2.0F / columns,
						v + (cv + 1.0F) / 2.0F / rows, 0xFFFFFF, alpha, print.light);
			}
		}
		buffers.endBatch(picture.type);
	}
}
