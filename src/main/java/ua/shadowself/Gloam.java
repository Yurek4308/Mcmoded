package ua.shadowself;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.BucketItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Темрява, яку можна налити у відро. Тече, мов вода. Ти в ній невидимий, а вони сліпі. На сонці швидко висихає. */
public final class Gloam {
    public static final FlowableFluid STILL = Registry.register(Registries.FLUID, ShadowSelf.id("gloam"), new Dark.Still()), FLOWING = Registry.register(Registries.FLUID, ShadowSelf.id("flowing_gloam"), new Dark.Flowing());
    public static final Block BLOCK = Registry.register(Registries.BLOCK, ShadowSelf.id("gloam"), new Pool(AbstractBlock.Settings.create().mapColor(MapColor.BLACK).replaceable().noCollision().strength(100).pistonBehavior(PistonBehavior.DESTROY).dropsNothing().liquid().sounds(net.minecraft.sound.BlockSoundGroup.INTENTIONALLY_EMPTY)));
    public static final Item BUCKET = Registry.register(Registries.ITEM, ShadowSelf.id("gloam_bucket"), new BucketItem(STILL, new Item.Settings().recipeRemainder(Items.BUCKET).maxCount(1).rarity(Rarity.RARE)) {
        @Override
        public void onEmptied(PlayerEntity player, World world, ItemStack stack, BlockPos pos) {
            super.onEmptied(player, world, stack, pos);
            if (!(player instanceof ServerPlayerEntity p)) return;
            Lore.open(p, Lore.Page.GLOAM);
            Lore.say(p, Lore.Line.GLOAM);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "gloam_bucket");
        }
    });
    /** Хто зараз у ній і відколи. */
    private static final Map<UUID, Integer> IN = new HashMap<>();
    private static final Map<UUID, Integer> STRUCK = new HashMap<>();

    private Gloam() {
    }

    static void init() {
    }

    static void clear() {
        IN.clear();
        STRUCK.clear();
    }

    /** Чи сховався він у ній просто зараз. */
    public static boolean hides(Entity e) {
        return !IN.isEmpty() && IN.containsKey(e.getUuid());
    }

    public static boolean is(FluidState f) {
        return f.getFluid() instanceof Dark;
    }

    public static boolean in(Entity e) {
        Box b = e.getBoundingBox().contract(0.05);
        for (BlockPos q : BlockPos.iterate(BlockPos.ofFloored(b.minX, b.minY, b.minZ), BlockPos.ofFloored(b.maxX, b.maxY, b.maxZ))) {
            FluidState f = e.getWorld().getFluidState(q);
            if (f.getFluid() instanceof Dark && q.getY() + f.getHeight(e.getWorld(), q) > b.minY) return true;
        }
        return false;
    }

    /** Удар із темряви, поки тебе не чекають, болить удвічі; після нього видно, де ти, ще дві секунди. */
    public static float ambush(ServerPlayerEntity p, LivingEntity e) {
        if (!hides(p) || e instanceof MobEntity m && m.getTarget() == p) return 1;
        STRUCK.put(p.getUuid(), p.getServer().getTicks() + 40);
        return 2;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        int now = p.getServer().getTicks();
        boolean in = p.isAlive() && !p.isSpectator() && in(p);
        if (!in) {
            IN.remove(p.getUuid());
            if (!STRUCK.isEmpty() && STRUCK.getOrDefault(p.getUuid(), 0) < now) STRUCK.remove(p.getUuid());
            return;
        }
        if (STRUCK.getOrDefault(p.getUuid(), 0) > now) {
            IN.remove(p.getUuid());
            return;
        }
        int since = IN.merge(p.getUuid(), 1, Integer::sum);
        if (p.age % 10 == 0 || since == 1) p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 16, 0, false, false));
        if (since == 1) ShadowLogic.say(p, "gloam_in");
        if (p.age % 4 != 0) return;
        ServerWorld w = p.getServerWorld();
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(26), e -> e.isAlive() && !(e instanceof ShadowEntity))) {
            if (m.getTarget() == p) {
                m.setTarget(null);
                m.getNavigation().stop();
                if (since > 10) Path.done(p, Path.GLOAM);
            }
            if (m.getMaxHealth() > 250 || !in(m)) continue;
            m.setTarget(null);
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 30, 0, false, false), p);
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1, false, false), p);
            if (w.random.nextInt(6) == 0) m.getNavigation().startMovingTo(m.getX() + w.random.nextInt(7) - 3, m.getY(), m.getZ() + w.random.nextInt(7) - 3, 0.7);
        }
    }

    private static final class Pool extends FluidBlock {
        Pool(Settings s) {
            super(STILL, s);
        }

        @Override
        public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState old, boolean notify) {
            super.onBlockAdded(state, world, pos, old, notify);
            if (!world.isClient && state.getFluidState().isStill()) world.scheduleBlockTick(pos, this, 20 * 75);
        }

        /** Удень просто неба висихає вчасно, а в темряві тримається втричі довше. */
        @Override
        protected void scheduledTick(BlockState state, ServerWorld w, BlockPos pos, Random random) {
            if (!state.getFluidState().isStill()) return;
            if (!(w.isDay() && w.isSkyVisible(pos.up())) && random.nextInt(3) > 0) {
                w.scheduleBlockTick(pos, this, 20 * 75);
                return;
            }
            w.setBlockState(pos, net.minecraft.block.Blocks.AIR.getDefaultState());
            w.spawnParticles(ModParticles.RISE, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 12, 0.35, 0.2, 0.35, 0.01);
            w.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.3f, 0.6f);
        }
    }

    public abstract static class Dark extends FlowableFluid {
        @Override
        public Fluid getFlowing() {
            return FLOWING;
        }

        @Override
        public Fluid getStill() {
            return STILL;
        }

        @Override
        public Item getBucketItem() {
            return BUCKET;
        }

        @Override
        public boolean matchesType(Fluid fluid) {
            return fluid == STILL || fluid == FLOWING;
        }

        @Override
        protected boolean isInfinite(World world) {
            return false;
        }

        @Override
        protected void beforeBreakingBlock(WorldAccess world, BlockPos pos, BlockState state) {
            BlockEntity e = state.hasBlockEntity() ? world.getBlockEntity(pos) : null;
            Block.dropStacks(state, world, pos, e);
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockView world, BlockPos pos, Fluid fluid, Direction direction) {
            return direction == Direction.DOWN && !matchesType(fluid);
        }

        @Override
        protected int getMaxFlowDistance(WorldView world) {
            return 4;
        }

        @Override
        protected int getLevelDecreasePerBlock(WorldView world) {
            return 1;
        }

        @Override
        public int getTickRate(WorldView world) {
            return 6;
        }

        @Override
        protected float getBlastResistance() {
            return 100;
        }

        @Override
        protected BlockState toBlockState(FluidState state) {
            return BLOCK.getDefaultState().with(Properties.LEVEL_15, getBlockStateLevel(state));
        }

        @Override
        protected void randomDisplayTick(World world, BlockPos pos, FluidState state, Random random) {
            if (random.nextInt(14) == 0 && world.getBlockState(pos.up()).isAir()) world.addParticle(ModParticles.RISE, pos.getX() + random.nextDouble(), pos.getY() + state.getHeight(world, pos), pos.getZ() + random.nextDouble(), 0, 0.02, 0);
        }

        static final class Flowing extends Dark {
            @Override
            protected void appendProperties(StateManager.Builder<Fluid, FluidState> b) {
                super.appendProperties(b);
                b.add(LEVEL);
            }

            @Override
            public int getLevel(FluidState state) {
                return state.get(LEVEL);
            }

            @Override
            public boolean isStill(FluidState state) {
                return false;
            }
        }

        static final class Still extends Dark {
            @Override
            public int getLevel(FluidState state) {
                return 8;
            }

            @Override
            public boolean isStill(FluidState state) {
                return true;
            }
        }
    }
}
