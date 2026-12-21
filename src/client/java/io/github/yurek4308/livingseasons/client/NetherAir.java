package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.NetherLife;
import io.github.yurek4308.livingseasons.NetherTime;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.WonderBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What the seasons of the Nether look and sound like: spores, embers, cold draughts and storms of ash. */
final class NetherAir {
	private static final float SIGHT = 22.0F;
	/** A helmet or a scarf keeps the ash out of the eyes. */
	private static final float COVERED_SIGHT = 34.0F;
	private static final float SHELTERED_SIGHT = 60.0F;
	private static final int FLAKES = 95;
	private static final int SPORE_TRIES = 22;
	private static final int EMBERS = 6;
	private static final int LAVA_TRIES = 12;
	private static final int DRAUGHT_EVERY = 1700;
	private static final int SECOND_RUMBLE = 430;
	private static final float PUSH = 0.011F;

	/** 1 out in the open, less in a tunnel or a house. */
	private static float open = 1.0F;
	private static float previousOpen = 1.0F;
	private static float sight = SIGHT;
	private static int draught;

	private NetherAir() {
	}

	static void reset() {
		open = 1.0F;
		previousOpen = 1.0F;
		draught = 0;
	}

	/** How thick the ash is around the camera, 0 to 1. */
	static float ash(Level level, float partialTick) {
		float storm = Happening.ASH_STORM.strength(level, partialTick);
		return storm <= 0.0F ? 0.0F : storm * storm * (3.0F - 2.0F * storm) * Mth.lerp(partialTick, previousOpen, open);
	}

	/** How loud the storm is. Walls muffle it. */
	static float wind() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0.0F : 0.9F * Happening.ASH_STORM.strength(level, 0.0F) * (0.3F + 0.7F * open);
	}

	static float sight() {
		return sight;
	}

	static void tick(Minecraft client, ClientLevel level) {
		if (!NetherTime.isHere(level)) {
			return;
		}
		RandomSource random = level.getRandom();
		BlockPos eye = client.gameRenderer.getMainCamera().getBlockPosition();
		LocalPlayer player = client.player;
		boolean outside = NetherLife.isOpen(level, eye);
		previousOpen = open;
		open = Mth.approach(open, outside ? 1.0F : 0.35F, 0.02F);
		boolean covered = !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() || Wardrobe.worn(player, Clothes.SCARF).is(SeasonItems.SCARF);
		sight = Mth.approach(sight, !outside ? SHELTERED_SIGHT : covered ? COVERED_SIGHT : SIGHT, 0.5F);

		long age = Happening.ASH_STORM.age(level);
		if (age == 1L || age == SECOND_RUMBLE) {
			Wonders.play(client, SeasonSounds.ASH_RUMBLE, SoundSource.WEATHER, age == 1L ? 0.55F : 0.9F, 1.0F);
		}
		float storm = Happening.ASH_STORM.strength(level, 0.0F);
		float calmAsh = NetherTime.ASH.strength();
		if (storm > 0.0F || calmAsh > 0.0F) {
			blow(level, eye, random, storm, calmAsh);
		}
		if (storm > 0.7F && outside && !covered && !player.isPassenger() && !player.getAbilities().flying && !player.isCrouching()) {
			Direction wind = SeasonClock.wind();
			player.push(wind.getStepX() * PUSH * storm, 0.0, wind.getStepZ() * PUSH * storm);
		}
		if (random.nextFloat() < NetherTime.SPORES.strength()) {
			spread(level, eye, random);
		}
		float heat = NetherTime.HEAT.strength();
		if (heat > 0.0F) {
			glow(level, eye, random, heat);
		}
		cool(client, level, eye, random, NetherTime.COOL.strength());
	}

	private static void blow(ClientLevel level, BlockPos eye, RandomSource random, float storm, float calm) {
		Direction wind = SeasonClock.wind();
		float shaders = ShaderSupport.isActive() ? 1.8F : 1.0F;
		int flakes = Math.round((FLAKES * storm * storm + 3.0F * Math.max(storm, calm)) * shaders);
		double speed = 0.05 + 0.75 * storm * storm;
		for (int i = 0; i < flakes; i++) {
			double x = eye.getX() + (random.nextDouble() - 0.5) * 26.0 - wind.getStepX() * 7.0 * storm;
			double y = eye.getY() + (random.nextDouble() - 0.4) * 12.0;
			double z = eye.getZ() + (random.nextDouble() - 0.5) * 26.0 - wind.getStepZ() * 7.0 * storm;
			BlockPos there = BlockPos.containing(x, y, z);
			if (level.getBlockState(there).isAir() && (random.nextInt(4) != 0 || NetherLife.isOpen(level, there))) {
				level.addParticle(WonderBlocks.ASH_PARTICLE, x, y, z, wind.getStepX() * speed + random.nextGaussian() * 0.03, -0.03 - 0.02 * random.nextDouble(),
						wind.getStepZ() * speed + random.nextGaussian() * 0.03);
			}
		}
	}

	/** Spores take the colour of the nylium below, so the forests of other mods have spores of their own. */
	private static void spread(ClientLevel level, BlockPos eye, RandomSource random) {
		for (int i = 0; i < SPORE_TRIES; i++) {
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(eye.getX() + random.nextInt(33) - 16, eye.getY() + random.nextInt(13) - 5, eye.getZ() + random.nextInt(33) - 16);
			if (!level.getBlockState(pos).isAir()) {
				continue;
			}
			double y = pos.getY() + random.nextDouble();
			for (int down = 0; down < 9; down++) {
				BlockState state = level.getBlockState(pos.move(Direction.DOWN));
				if (state.is(BlockTags.NYLIUM)) {
					level.addParticle(WonderBlocks.SPORE_PARTICLE, pos.getX() + random.nextDouble(), y, pos.getZ() + random.nextDouble(), state.getMapColor(level, pos).col, 0.0, 0.0);
				}
				if (state.blocksMotion()) {
					break;
				}
			}
		}
	}

	/** Embers in the air, and lava that spits. */
	private static void glow(ClientLevel level, BlockPos eye, RandomSource random, float heat) {
		for (int i = 0; i < EMBERS; i++) {
			if (random.nextFloat() < heat) {
				level.addParticle(WonderBlocks.EMBER_PARTICLE, eye.getX() + (random.nextDouble() - 0.5) * 30.0, eye.getY() + (random.nextDouble() - 0.55) * 14.0,
						eye.getZ() + (random.nextDouble() - 0.5) * 30.0, random.nextGaussian() * 0.02, 0.03, random.nextGaussian() * 0.02);
			}
		}
		for (int i = 0; i < LAVA_TRIES; i++) {
			BlockPos pos = eye.offset(random.nextInt(41) - 20, random.nextInt(21) - 16, random.nextInt(41) - 20);
			if (random.nextFloat() < heat * 0.5F && level.getFluidState(pos).is(FluidTags.LAVA) && level.getBlockState(pos.above()).isAir()) {
				level.addParticle(ParticleTypes.LAVA, pos.getX() + random.nextDouble(), pos.getY() + 1.0, pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
				if (random.nextInt(6) == 0) {
					level.playLocalSound(pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.4F, 0.8F + random.nextFloat() * 0.3F, false);
				}
			}
		}
	}

	/** Now and then a cold breath goes through the halls. */
	private static void cool(Minecraft client, ClientLevel level, BlockPos eye, RandomSource random, float cool) {
		if (cool > 0.5F && draught <= 0 && random.nextInt(DRAUGHT_EVERY) == 0) {
			draught = 70;
			Wonders.play(client, SeasonSounds.DRAUGHT, SoundSource.AMBIENT, 0.6F, 0.9F + random.nextFloat() * 0.2F);
		}
		Direction wind = SeasonClock.wind();
		int flakes = draught > 0 ? 7 : random.nextFloat() < cool * 0.6F ? 1 : 0;
		double speed = draught > 0 ? 0.28 : 0.02;
		draught = Math.max(0, draught - 1);
		for (int i = 0; i < flakes; i++) {
			level.addParticle(WonderBlocks.FROST_PARTICLE, eye.getX() + (random.nextDouble() - 0.5) * 20.0, eye.getY() + (random.nextDouble() - 0.4) * 8.0,
					eye.getZ() + (random.nextDouble() - 0.5) * 20.0, wind.getStepX() * speed, -0.012, wind.getStepZ() * speed);
		}
	}
}
