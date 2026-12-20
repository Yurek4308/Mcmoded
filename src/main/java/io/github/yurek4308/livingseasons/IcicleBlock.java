package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Icicles under an eave. Long ones go on in the block below. Without anything to hang from they fall, and that hurts. */
public class IcicleBlock extends Block implements Fallable {
	public static final MapCodec<IcicleBlock> CODEC = simpleCodec(IcicleBlock::new);
	/** Ends right at the bottom of its block. */
	public static final int LONG = 3;
	/** Goes on in the block below. */
	public static final int ENDLESS = 4;
	public static final IntegerProperty LENGTH = IntegerProperty.create("length", 1, ENDLESS);
	/** The lower end of one that began in the block above. */
	public static final BooleanProperty TAIL = BooleanProperty.create("tail");
	/** Hung up by a player. It neither grows nor melts. */
	public static final BooleanProperty PLACED = BooleanProperty.create("placed");
	private static final VoxelShape[] SHAPES = {box(11.0), box(6.0), box(0.0), box(0.0)};
	private static final VoxelShape[] TAIL_SHAPES = {tail(11.0), tail(6.0), tail(1.0), tail(0.0)};
	private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("icicle"));
	private static final int MOST_DAMAGE = 12;

	public IcicleBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LENGTH, 1).setValue(TAIL, false).setValue(PLACED, false));
	}

	private static VoxelShape box(double bottom) {
		return Block.box(2.0, bottom, 2.0, 14.0, 16.0, 14.0);
	}

	private static VoxelShape tail(double bottom) {
		return Block.box(6.0, bottom, 6.0, 10.0, 16.0, 10.0);
	}

	@Override
	protected MapCodec<IcicleBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LENGTH, TAIL, PLACED);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return (state.getValue(TAIL) ? TAIL_SHAPES : SHAPES)[state.getValue(LENGTH) - 1];
	}

	/** Nobody bumps into them, but arrows and snowballs hit them. */
	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return context instanceof EntityCollisionContext who && who.getEntity() instanceof Projectile ? getShape(state, level, pos, context) : Shapes.empty();
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockState above = level.getBlockState(pos.above());
		return above.is(this) ? above.getValue(LENGTH) >= LONG : above.isFaceSturdy(level, pos.above(), Direction.DOWN, SupportType.CENTER);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		if (direction == Direction.UP && !state.canSurvive(level, pos)) {
			level.scheduleTick(pos, this, 2);
		} else if (direction == Direction.DOWN) {
			int length = state.getValue(LENGTH);
			if (neighbour.is(this) && length == LONG) {
				return state.setValue(LENGTH, ENDLESS);
			}
			if (!neighbour.is(this) && length == ENDLESS) {
				return state.setValue(LENGTH, LONG);
			}
		}
		return state;
	}

	/** Somebody or something has shaken it loose, or it has cracked. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		fall(level, pos, state);
	}

	@Override
	protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
		if (level instanceof ServerLevel server && projectile.mayInteract(level, hit.getBlockPos())) {
			fall(server, hit.getBlockPos(), state);
		}
	}

	/** Lets it fall, the lower end first. */
	static void fall(ServerLevel level, BlockPos pos, BlockState state) {
		BlockPos below = pos.below();
		if (level.getBlockState(below).is(SeasonBlocks.ICICLE)) {
			fall(level, below, level.getBlockState(below));
		}
		FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state.setValue(LENGTH, Math.min(LONG, state.getValue(LENGTH))));
		falling.disableDrop();
		if (SeasonConfig.get().iciclesHurt) {
			// From the eaves of a low house there are only two blocks to fall.
			falling.setHurtsEntities(1.5F + 1.2F * state.getValue(LENGTH), MOST_DAMAGE);
		}
	}

	@Override
	public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity falling) {
		level.levelEvent(2001, pos, Block.getId(falling.getBlockState()));
	}

	@Override
	public DamageSource getFallDamageSource(Entity falling) {
		return new DamageSource(falling.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), falling);
	}

	@Override
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		return context.getItemInHand().is(asItem()) && !context.isSecondaryUseActive() && state.getValue(LENGTH) < LONG || super.canBeReplaced(state, context);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState there = context.getLevel().getBlockState(context.getClickedPos());
		if (there.is(this)) {
			return there.setValue(LENGTH, Math.min(LONG, there.getValue(LENGTH) + 1)).setValue(PLACED, true);
		}
		BlockState state = defaultBlockState().setValue(PLACED, true)
				.setValue(TAIL, context.getLevel().getBlockState(context.getClickedPos().above()).is(this));
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (state.getValue(LENGTH) == ENDLESS || random.nextInt(3) != 0 || !Icicles.drips(level, pos)) {
			return;
		}
		double bottom = pos.getY() + 1.0 - state.getValue(LENGTH) * 5.0 / 16.0;
		double spread = state.getValue(TAIL) ? 0.0 : 0.35;
		level.addParticle(ParticleTypes.DRIPPING_DRIPSTONE_WATER, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * spread * 2.0, bottom,
				pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * spread * 2.0, 0.0, 0.0, 0.0);
	}
}
