package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashMap;
import java.util.Map;

/** Глод: він б'є молотом туди, де ти стояв. Заманити його удар на шість тонких місць у підлозі кузні. */
final class HammerTrial extends Memories.Trial {
    private RiftShade smith;
    private AbyssEcho echo;
    private int rest = 50, raise, broken, again;
    private Vec3d aim;
    private final boolean[] open = new boolean[AbyssWorks.PLATES];
    private final Map<BlockPos, BlockState> were = new LinkedHashMap<>();

    HammerTrial(ServerPlayerEntity p) {
        super(p, AbyssLand.HLOD);
    }

    @Override
    double reach() {
        return 31;
    }

    @Override
    void begin() {
        mend();
        Vec3d at = new Vec3d(isle.x() + 0.5 + Math.cos(AbyssLand.angle(memory)) * 9, isle.top() + 1, isle.z() + 0.5 + Math.sin(AbyssLand.angle(memory)) * 9);
        smith = shade(RiftShade.Kind.BRUTE, at, this::rule);
        smith.eternal = true;
        smith.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(1.75);
        smith.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
        Lore.say(p, Lore.Line.HAMMER);
        title("bar", 0, AbyssWorks.PLATES);
        tell(1, 0, 0);
    }

    @Override
    void play() {
        if (smith.isRemoved()) { // мирна складність чи чиясь команда
            lose("memory_lost");
            return;
        }
        if (time % 200 == 140) hint("lure");
    }

    /** Розум коваля: підійти, звести молот над місцем, де гравець стоїть зараз, ударити, віддихатись. */
    private boolean rule(RiftShade s, ServerWorld w) {
        if (won >= 0) return true;
        double far = s.distanceTo(p);
        s.getLookControl().lookAt(p, 40, 40);
        if (raise > 0) {
            s.getNavigation().stop();
            s.face(aim);
            s.warn(raise);
            if (raise == 4) s.pose(Skill.SLAM);
            if (--raise == 0) slam(s);
            return true;
        }
        s.warn(0);
        if (rest > 0) {
            rest--;
            if (far > 5 && rest < 18) s.getNavigation().startMovingTo(p, 1.15);
            else s.getNavigation().stop();
            return true;
        }
        if (far > 7.5 || Math.abs(p.getY() - s.getY()) > 3) {
            if (s.age % 5 == 0) s.getNavigation().startMovingTo(p, 1.25 + broken * 0.05);
            // Далеко не втечеш: він кидає те, що під рукою
            if (s.age % 90 == 0 && far > 9) {
                Vec3d at = Skills.ground(w, Blows.ahead(p, 14));
                s.pose(Skill.THROW);
                Blows.lump(s, at, 2.4f, 3, e -> s.blow(e, 0.8f, at, 0.8));
            }
            return true;
        }
        raise = Math.max(17, 28 - broken * 2);
        // Б'є саме туди, де гравець стоїть у цю мить: приманка - це ти
        aim = p.isOnGround() ? p.getPos() : Skills.ground(w, p.getPos());
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_PUDDLE, aim, 2.6f, 3, raise + 6));
        ShadowLogic.sound(s, ModSounds.CHARGE, 0.6f);
        return true;
    }

    private void slam(RiftShade s) {
        Vec3d at = aim;
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_SPIKES, at, 2.3f, 3, 18));
        sound(at, ModSounds.SLAM, 1.6f, 0.6f);
        sound(at, SoundEvents.BLOCK_ANVIL_LAND, 0.7f, 0.55f);
        for (ServerPlayerEntity e : Blows.prey(w, at, 4)) if (e.getPos().subtract(at).horizontalLength() < 2.7 && Math.abs(e.getY() - at.y) < 2) s.blow(e, 1.1f, at, 1);
        Blows.quake(s, at, 9, 20, 3, e -> s.blow(e, 0.5f, at, 0.8));
        for (int i = 0; i < AbyssWorks.PLATES; i++) {
            int[] q = AbyssWorks.plate(i);
            if (!open[i] && Math.hypot(at.x - q[0] - 0.5, at.z - q[1] - 0.5) < 3.1) crack(i, q);
        }
        rest = Math.max(20, 38 - broken * 3);
        if (broken >= 3 && again == 0 && won < 0) { // з половини він б'є двічі поспіль
            again = 1;
            rest = 5;
        } else again = 0;
    }

    private void crack(int i, int[] q) {
        open[i] = true;
        broken++;
        int y = isle.top();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x * x + z * z > 5) continue;
            for (int k = 0; k < 2; k++) {
                BlockPos at = new BlockPos(q[0] + x, y - k, q[1] + z);
                were.putIfAbsent(at, w.getBlockState(at));
                w.setBlockState(at, k == 1 ? AbyssBlocks.VEIN.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
            }
        }
        Vec3d mid = new Vec3d(q[0] + 0.5, y + 0.4, q[1] + 0.5);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, mid, 3.4f, 3, 18));
        w.spawnParticles(ModParticles.RISE, mid.x, mid.y, mid.z, 40, 1.2, 0.4, 1.2, 0.05);
        sound(mid, SoundEvents.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
        progress(broken / (float) AbyssWorks.PLATES);
        title("bar", broken, AbyssWorks.PLATES);
        int bits = 0;
        for (int k = 0; k < open.length; k++) if (open[k]) bits |= 1 << k;
        tell(1, bits, 0);
        if (broken == 3) Lore.say(p, Lore.Line.HAMMER_HALF);
        if (broken == AbyssWorks.PLATES) win();
    }

    @Override
    public void test(String what) {
        aim = p.getPos();
        slam(smith);
    }

    /** Підлога ціла: і на початку, і після всього. */
    private void mend() {
        for (int i = 0; i < AbyssWorks.PLATES; i++) {
            int[] q = AbyssWorks.plate(i);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + z * z <= 5) {
                w.setBlockState(new BlockPos(q[0] + x, isle.top(), q[1] + z), AbyssBlocks.THIN.getDefaultState(), 2);
                w.setBlockState(new BlockPos(q[0] + x, isle.top() - 1, q[1] + z), AbyssBlocks.VEIN.getDefaultState(), 2);
            }
        }
        // Хто стояв у ямі, той не лишається в підлозі
        for (ServerPlayerEntity e : w.getPlayers()) if (e.getY() < isle.top() + 1 && Math.hypot(e.getX() - isle.x(), e.getZ() - isle.z()) < 22 && e.getY() > isle.top() - 3) e.requestTeleport(e.getX(), isle.top() + 1.05, e.getZ());
    }

    @Override
    void clean() {
        mend();
    }

    @Override
    boolean farewell(int t) {
        if (t == 0) Lore.say(p, Lore.Line.HAMMER_THROUGH);
        if (t == 30) {
            Vec3d go = new Vec3d(isle.x() + 0.5 - Math.cos(AbyssLand.angle(memory)) * 6, isle.top() + 1, isle.z() + 0.5 - Math.sin(AbyssLand.angle(memory)) * 6);
            echo = echo(AbyssEcho.Who.HLOD, AbyssEcho.Pose.SIT, go, (float) Math.toDegrees(Math.atan2(go.x - p.getX(), p.getZ() - go.z)));
        }
        if (t > 30) echo.look(p);
        if (t == 90) Lore.say(p, Lore.Line.HLOD_DONE);
        return t > 180;
    }

    @Override
    public String toString() {
        return "broken " + broken + " raise " + raise + " rest " + rest;
    }
}
