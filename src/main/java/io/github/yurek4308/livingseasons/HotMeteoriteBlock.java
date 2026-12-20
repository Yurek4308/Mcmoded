package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Rock from the sky that still glows. It cools down within minutes, or at once in water. */
public class HotMeteoriteBlock extends Block {
	public static final int HOTTEST = 3;
	public static final IntegerProperty HEAT = IntegerProperty.create("heat", 1, HOTTEST);
	private static final int COOLING_TICKS = 1300;

	public HotMeteoriteBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(HEAT, HOTTEST));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HEAT);
	}

	private static int coolingTime(RandomSource random) {
		return COOLING_TICKS + random.nextInt(COOLING_TICKS / 2);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
		if (!quench(level, pos)) {
			level.scheduleTick(pos, this, coolingTime(level.getRandom()));
		}
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moved) {
		quench(level, pos);
		super.neighborChanged(state, level, pos, neighbor, from, moved);
	}

	/** Water turns the glow into a cloud of steam. */
	private static boolean quench(Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			if (level.getFluidState(pos.relative(side)).is(FluidTags.WATER)) {
				level.setBlockAndUpdate(pos, WonderBlocks.METEORITE.defaultBlockState());
				level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.6F);
				if (level instanceof ServerLevel server) {
					server.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 8, 0.4, 0.2, 0.4, 0.02);
				}
				return true;
			}
		}
		return false;
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		int heat = state.getValue(HEAT);
		level.setBlockAndUpdate(pos, heat > 1 ? state.setValue(HEAT, heat - 1) : WonderBlocks.METEORITE.defaultBlockState());
		level.playSound(null, pos, SoundEvents.BASALT_BREAK, SoundSource.BLOCKS, 0.5F, 0.6F);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!entity.isSteppingCarefully() && entity instanceof LivingEntity) {
			entity.hurt(level.damageSources().hotFloor(), 1.0F);
		}
		super.stepOn(level, pos, state, entity);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!level.getBlockState(pos.above()).isAir() || random.nextInt(6) >= state.getValue(HEAT)) {
			return;
		}
		double x = pos.getX() + random.nextDouble();
		double z = pos.getZ() + random.nextDouble();
		level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.FLAME : ParticleTypes.SMOKE, x, pos.getY() + 1.05, z, 0.0, 0.02, 0.0);
		if (random.nextInt(12) == 0) {
			level.playLocalSound(pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.4F, 0.7F, false);
		}
	}
}
