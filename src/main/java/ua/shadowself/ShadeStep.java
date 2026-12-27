package ua.shadowself;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

/** Сходинка з тіні вежі: тримає, доки не прийде її час, і стікає сама. Нічого справжнього не заміняє. */
public class ShadeStep extends SlabBlock {
    public ShadeStep(AbstractBlock.Settings s) {
        super(s);
    }

    /** half - котра половина блока, 2 - увесь; lasts - скільки тіків простоїть. */
    static boolean put(ServerWorld w, BlockPos at, int half, int lasts) {
        if (!w.isInBuildLimit(at) || !w.getBlockState(at).isAir()) return false;
        w.setBlockState(at, AbyssBlocks.STEP.getDefaultState().with(TYPE, half == 0 ? SlabType.BOTTOM : half == 1 ? SlabType.TOP : SlabType.DOUBLE), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        w.scheduleBlockTick(at, AbyssBlocks.STEP, lasts);
        return true;
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld w, BlockPos pos, Random random) {
        w.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        w.spawnParticles(ModParticles.DROP, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.03);
    }

    @Override
    protected void randomTick(BlockState state, ServerWorld w, BlockPos pos, Random random) {
        if (!w.getBlockTickScheduler().isQueued(pos, this)) scheduledTick(state, w, pos, random); // загубилася після перезапуску
    }
}
