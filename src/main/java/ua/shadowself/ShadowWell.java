package ua.shadowself;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ai.pathing.NavigationType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Криниця тіні: тріщина, крізь яку ще видно Безодню. Повертає тіні сили, а раз на день додає досвіду. */
public class ShadowWell extends Block implements BlockEntityProvider {
    private static final VoxelShape SHAPE = VoxelShapes.combineAndSimplify(createCuboidShape(0, 0, 0, 16, 12, 16), createCuboidShape(3, 5, 3, 13, 12, 13), BooleanBiFunction.ONLY_FIRST);

    public ShadowWell(Settings settings) {
        super(settings);
    }

    /** Лише щоб малювати живу поверхню. */
    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ModBlocks.WELL_ENTITY, pos, state);
        }
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }

    @Override
    protected boolean canPathfindThrough(BlockState state, NavigationType type) {
        return false;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (player instanceof ServerPlayerEntity p) drink(p, (ServerWorld) world, pos);
        return ActionResult.success(world.isClient);
    }

    private static void drink(ServerPlayerEntity p, ServerWorld w, BlockPos pos) {
        ShadowData d = ShadowData.get(p);
        Abyss.remember(p, w, pos);
        Lore.Data l = Lore.get(p);
        long today = Rifts.day(w);
        boolean gives = l.well != today, thirsty = d.energy < d.maxEnergy() - 1;
        if (!gives && !thirsty) {
            ShadowLogic.say(p, "well_calm");
            return;
        }
        d.energy = d.maxEnergy();
        if (gives) {
            l.well = today;
            ShadowLogic.addXp(p, d, 30 + d.level * 2);
        }
        ShadowLogic.say(p, gives ? "well" : "well_energy");
        Lore.say(p, Lore.Line.WELL);
        w.playSound(null, pos, ModSounds.ABSORB, net.minecraft.sound.SoundCategory.BLOCKS, 0.9f, 0.8f);
        w.spawnParticles(ModParticles.SPARK, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 14, 0.2, 0.2, 0.2, 0.05);
        w.spawnParticles(ModParticles.DROP, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 12, 0.15, 0.1, 0.15, 0.12);
        // Краплі одна за одною летять до того, хто пʼє
        ShadowTasks.run(t -> {
            Vec3d from = new Vec3d(pos.getX() + 0.35 + p.getRandom().nextDouble() * 0.3, pos.getY() + 0.75, pos.getZ() + 0.35 + p.getRandom().nextDouble() * 0.3), to = p.getPos().add(0, p.getHeight() * 0.55, 0).subtract(from).multiply(0.09).add(0, 0.12, 0);
            w.spawnParticles(t % 3 == 0 ? ModParticles.SPARK : ModParticles.DROP, from.x, from.y, from.z, 0, to.x, to.y, to.z, 1);
            return t < 16;
        });
        w.addSyncedBlockEvent(pos, ModBlocks.WELL, 1, 0);
    }

    /** Поверхня здригнулась: про це клієнт дізнається подією блоку. */
    @Override
    protected boolean onSyncedBlockEvent(BlockState state, World world, BlockPos pos, int type, int data) {
        if (world.isClient) SPLASH.accept(pos);
        return true;
    }

    public static java.util.function.Consumer<BlockPos> SPLASH = pos -> {
    };

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (random.nextInt(3) == 0) world.addParticle(ModParticles.WISP, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.8, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.02, 0);
        if (random.nextInt(5) == 0) world.addParticle(ModParticles.SPARK, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.75, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.03, 0);
    }
}
