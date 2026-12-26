package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Верес: лічилка перед вікном Зорі. По плитах від першої до десятої, а щойно вікно засвітиться - завмерти. */
final class RhymeTrial extends Memories.Trial {
    private AbyssEcho girl, father;
    /** Скільки плит уже полічено. */
    private int count, turn = 110, lit, eyes, best;
    private Vec3d still;

    RhymeTrial(ServerPlayerEntity p) {
        super(p, AbyssLand.VERES);
    }

    @Override
    void begin() {
        window(false);
        int[] h = AbyssWorks.home();
        girl = echo(AbyssEcho.Who.ZORYA, AbyssEcho.Pose.WAVE, new Vec3d(h[0] + 4.1, h[1] + 1.45, h[2] + 0.1), -90);
        Lore.say(p, Lore.Line.COUNTING);
        title("bar", 0);
        show();
    }

    private void show() {
        tell(1, count, lit > 0 ? 1 : 0);
    }

    @Override
    void play() {
        if (lit > 0) watch();
        else if (--turn <= 0) {
            // Попереджає подихом: за пів секунди вікно вже світиться
            lit = 44 + p.getRandom().nextInt(26) + count * 2;
            eyes = 11;
            window(true);
            sound(Vec3d.ofCenter(door()), SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.9f, 1.5f);
            girl.pose(AbyssEcho.Pose.WAVE);
            hot(true);
            show();
        } else if (turn == 14) sound(p.getPos(), SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 0.8f, 0.6f);
        if (count < AbyssWorks.STONES && lit == 0) {
            int[] s = AbyssWorks.stone(count);
            int y = AbyssWorks.stoneTop(count) + 1;
            if (Math.abs(p.getX() - s[0] - 0.5) < 1.5 && Math.abs(p.getZ() - s[1] - 0.5) < 1.5 && Math.abs(p.getY() - y) < 0.7) step(s, y);
        }
    }

    private void step(int[] s, int y) {
        count++;
        progress(count / (float) AbyssWorks.STONES);
        title("bar", count);
        sound(new Vec3d(s[0] + 0.5, y, s[1] + 0.5), SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 1.2f, (float) Math.pow(2, (new int[]{0, 0, 3, 2, 0, 0, 3, 7, 5, 12}[count - 1] - 6) / 12.0));
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, new Vec3d(s[0] + 0.5, y + 0.05, s[1] + 0.5), 1.9f, 3, 14));
        p.sendMessage(net.minecraft.text.Text.translatable("memory.shadowself.veres.count." + count).withColor(0xFFE9C0), true);
        best = Math.max(best, count);
        show();
        if (count == AbyssWorks.STONES) win();
    }

    /** Вікно світиться: хто ворухнувся, того помітили. */
    private void watch() {
        lit--;
        if (eyes > 0) {
            if (--eyes == 0) still = p.getPos();
        } else if (still != null && p.getPos().squaredDistanceTo(still) > 0.09) {
            count = Math.max(0, count - 3);
            progress(count / (float) AbyssWorks.STONES);
            title("bar", count);
            Lore.say(p, Lore.Line.SEEN);
            hint("seen");
            sound(p.getPos(), SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 1.2f, 0.5f);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, 1, 0), 1.8f, 3, 14));
            still = null;
            lit = Math.min(lit, 16);
            show();
        }
        if (lit == 0) {
            turn = Math.max(34, 96 - count * 5) + p.getRandom().nextInt(26);
            window(false);
            girl.pose(AbyssEcho.Pose.STAND);
            hot(false);
            show();
        }
    }

    private BlockPos door() {
        int[] h = AbyssWorks.home();
        return new BlockPos(h[0] + 5, h[1] + 2, h[2]);
    }

    private void window(boolean on) {
        int[] h = AbyssWorks.home();
        for (int z = -2; z <= 1; z++) for (int up = 2; up <= 3; up++) {
            BlockPos at = new BlockPos(h[0] + 5, h[1] + up, h[2] + z);
            BlockState s = w.getBlockState(at);
            if (s.isOf(AbyssBlocks.WINDOW)) w.setBlockState(at, s.with(Properties.LIT, on), 2);
        }
    }

    @Override
    void clean() {
        window(true);
    }

    @Override
    public void test(String what) {
        if (what.equals("light")) {
            turn = 1;
            return;
        }
        if (lit > 0) {
            window(false);
            lit = 0;
        }
        turn = 2000;
        show();
    }

    public boolean lit() {
        return lit > 0;
    }

    public int count() {
        return count;
    }

    @Override
    boolean farewell(int t) {
        int[] h = AbyssWorks.home();
        if (t == 0) {
            window(true);
            girl.fade();
            Lore.say(p, Lore.Line.COUNTED);
        }
        if (t == 30) { // виходить надвір, а він уже там
            double x = h[0] + 8.5, z = h[2] + 0.5;
            int y = AbyssLand.top(isle, (int) x, (int) z) + 1;
            father = echo(AbyssEcho.Who.VERES, AbyssEcho.Pose.KNEEL, new Vec3d(x + 1.4, y, z), 90);
            girl = echo(AbyssEcho.Who.ZORYA, AbyssEcho.Pose.STAND, new Vec3d(x, y, z), -90);
        }
        if (t == 80) girl.pose(AbyssEcho.Pose.WAVE);
        if (t == 100) Lore.say(p, Lore.Line.VERES_DONE);
        return t > 210;
    }

    @Override
    public String toString() {
        return "count " + count + " lit " + lit + " turn " + turn + " best " + best;
    }
}
