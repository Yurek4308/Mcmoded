package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BellBlockEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Вільга: стріляти в дзвони над прірвою. Влучання натягує нитку, якою можна перейти, поки вона не розтала. */
final class BellTrial extends Memories.Trial {
    private static final int HOLDS = 190;

    /** Наступний дзвін, острівець під ногами, скільки разів нитка вже рвалася. */
    private int next, stands = -1, span = -1, since;
    private List<int[]> thread = List.of();
    private final Map<BlockPos, BlockState> were = new HashMap<>();
    private AbyssEcho archer;

    BellTrial(ServerPlayerEntity p) {
        super(p, AbyssLand.VILHA);
    }

    @Override
    double reach() {
        return 400; // острівці тягнуться далеко; межу тримає саме море
    }

    @Override
    void begin() {
        double a = AbyssLand.angle(AbyssLand.VILHA);
        archer = echo(AbyssEcho.Who.VILHA, AbyssEcho.Pose.AIM, new Vec3d(isle.x() + 0.5 + Math.cos(a) * 4.5 - Math.sin(a) * 3, isle.top() + 1, isle.z() + 0.5 + Math.sin(a) * 4.5 + Math.cos(a) * 3), (float) Math.toDegrees(a) - 90);
        opening = Lore.Line.BELLS;
        title("bar", 0, AbyssLand.PADS);
        tell(1, 0, 0);
    }

    @Override
    void play() {
        if (p.getX() < isle.x() - isle.r() - 14 && Math.hypot(p.getX(), p.getZ()) < Math.hypot(isle.x(), isle.z()) - isle.r() - 10) {
            lose("memory_left");
            return;
        }
        listen();
        bridge();
        int here = pad();
        if (here > stands) {
            stands = here;
            ShadowLogic.sound(p, ModSounds.SOUL, 1.2f + 0.1f * here);
            progress((here + 1f) / AbyssLand.PADS);
            title("bar", here + 1, AbyssLand.PADS);
            if (here == 1 || here == 3) guards(here + 1);
        }
        if (stands >= next - 1 && next < AbyssLand.PADS && time % 160 == 100) hint("shoot");
        if (stands == AbyssLand.PADS - 1) win();
    }

    /** На котрому острівці стоїть гравець; рахуються лише ті, куди вже натягнуто нитку. */
    private int pad() {
        for (int i = 0; i < next; i++) {
            AbyssLand.Isle s = AbyssLand.pad(i);
            if (p.isOnGround() && Math.hypot(p.getX() - s.x() - 0.5, p.getZ() - s.z() - 0.5) < (i == AbyssLand.PADS - 1 ? 9 : 5) && Math.abs(p.getY() - s.top() - 1) < 3) return i;
        }
        return -1;
    }

    private void listen() {
        // Якщо нитка розтала, доки гравець зволікав, той самий дзвін натягне її знов
        int want = span < 0 ? Math.min(next, stands + 1) : -1;
        for (int i = Math.max(0, stands); i <= Math.min(AbyssLand.PADS - 1, stands + 1); i++) {
            int[] b = AbyssWorks.bell(i);
            Box box = new Box(b[0] - 0.7, b[1] - 0.7, b[2] - 0.7, b[0] + 1.7, b[1] + 1.8, b[2] + 1.7);
            for (ProjectileEntity e : w.getEntitiesByClass(ProjectileEntity.class, box.expand(3), e -> e.getOwner() == p && !e.isRemoved())) {
                Vec3d a = e.getPos(), v = e.getVelocity();
                if (!box.contains(a) && box.raycast(a.subtract(v), a.add(v)).isEmpty()) continue;
                ring(i);
                e.discard();
                if (i == want) pull(i);
                return;
            }
        }
        if (time % 5 == 0) tell(1, span < 0 && stands + 1 < AbyssLand.PADS ? stands + 1 : 99, span + 1);
    }

    private void ring(int i) {
        int[] b = AbyssWorks.bell(i);
        BlockPos at = new BlockPos(b[0], b[1], b[2]);
        if (w.getBlockEntity(at) instanceof BellBlockEntity bell) {
            bell.activate(Direction.NORTH);
        }
        sound(Vec3d.ofCenter(at), SoundEvents.BLOCK_BELL_USE, 3, 0.8f + 0.08f * i);
        sound(p.getPos(), SoundEvents.BLOCK_BELL_RESONATE, 0.5f, 1.4f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, Vec3d.ofCenter(at), 1.6f, 3, 14));
    }

    @Override
    public void test(String what) {
        int i = stands + 1;
        ring(i);
        if (span < 0 && i < AbyssLand.PADS) pull(i);
    }

    private void pull(int i) {
        thread = AbyssWorks.thread(i);
        span = i;
        since = 0;
        next = Math.max(next, i + 1);
        tell(1, 99, i + 1);
    }

    /** Нитка росте від дзвона до стрільця, стоїть, а тоді тане з його ж боку. */
    private void bridge() {
        if (span < 0) return;
        int n = thread.size();
        for (int k = 0; k < 5; k++) {
            int j = n - 1 - (since * 5 + k);
            if (j >= 0) lay(thread.get(j));
        }
        int gone = (since - HOLDS) * 2;
        if (since == HOLDS - 40) hint("melts");
        for (int k = 0; k < 2; k++) if (gone + k >= 0 && gone + k < n) lift(thread.get(gone + k));
        since++;
        if (gone > n || stands == span && since > n / 5 + 10 && gone < 0 && pad() == span) {
            if (gone <= n) { // перейшов: решта тане одразу, назад дороги немає
                List<int[]> rest = thread;
                ShadowTasks.run(t -> {
                    for (int k = t * 4; k < Math.min(n, t * 4 + 4); k++) lift(rest.get(k));
                    return t * 4 < n;
                });
            }
            span = -1;
        }
    }

    private void lay(int[] b) {
        BlockPos at = new BlockPos(b[0], b[1], b[2]);
        BlockState old = w.getBlockState(at);
        if (!old.isAir() && !old.isReplaceable()) return;
        were.putIfAbsent(at, old);
        w.setBlockState(at, AbyssBlocks.FILM.getDefaultState(), 2);
        w.scheduleBlockTick(at, AbyssBlocks.FILM, 20 * 40);
        if (b[0] % 2 == 0) w.spawnParticles(ModParticles.SPARK, b[0] + 0.5, b[1] + 1.1, b[2] + 0.5, 1, 0.3, 0.1, 0.3, 0.01);
    }

    private void lift(int[] b) {
        BlockPos at = new BlockPos(b[0], b[1], b[2]);
        if (!w.isChunkLoaded(b[0] >> 4, b[2] >> 4)) return; // далеке не будимо заради прибирання: воно розтане саме
        if (!w.getBlockState(at).isOf(AbyssBlocks.FILM)) return;
        w.setBlockState(at, Blocks.AIR.getDefaultState(), 2);
        w.spawnParticles(ModParticles.RISE, b[0] + 0.5, b[1] + 0.5, b[2] + 0.5, 2, 0.3, 0.2, 0.3, 0.01);
    }

    private void guards(int pad) {
        AbyssLand.Isle s = AbyssLand.pad(pad);
        shade(RiftShade.Kind.ARCHER, new Vec3d(s.x() - 1.5, s.top() + 1, s.z() + 1.5), null);
    }

    @Override
    void clean() {
        for (int i = 0; i < AbyssLand.PADS; i++) for (int[] b : AbyssWorks.thread(i)) lift(b);
    }

    @Override
    boolean farewell(int t) {
        if (t == 0) {
            AbyssLand.Isle s = AbyssLand.pad(AbyssLand.PADS - 1);
            archer.fade();
            Vec3d at = new Vec3d(s.x() + 4.5, s.top() + 1, s.z() + 0.5);
            archer = echo(AbyssEcho.Who.VILHA, AbyssEcho.Pose.SIT, at, (float) Math.toDegrees(Math.atan2(at.x - p.getX(), p.getZ() - at.z)));
            Lore.say(p, Lore.Line.THREAD_PULLED);
        }
        if (t == 90) Lore.say(p, Lore.Line.VILHA_DONE);
        return t > 170;
    }

    @Override
    public String toString() {
        return "stands " + stands + " next " + next + " span " + span + " since " + since;
    }
}
