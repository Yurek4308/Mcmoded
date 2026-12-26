package ua.shadowself;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Тур: тримати браму чотири хвилі поспіль і не дати загасити лампу. А тоді сказати йому, що вже досить. */
final class LampTrial extends Memories.Trial {
    static final int FLAMES = 5;
    private static final RiftShade.Kind S = RiftShade.Kind.STALKER, B = RiftShade.Kind.BRUTE, A = RiftShade.Kind.ARCHER;
    private static final RiftShade.Kind[][] WAVES = {{S, S, S, S}, {S, S, A, S, S, A}, {B, S, S, B, S, S}, {S, S, B, S, A, S, B, S}};

    private AbyssEcho tur;
    private final Vec3d lamp;
    private final List<RiftShade> foes = new ArrayList<>();
    private int wave = -1, sent, pause = 70, flames = FLAMES, calm = -1, beside;

    LampTrial(ServerPlayerEntity p) {
        super(p, AbyssLand.TUR);
        int[] l = AbyssWorks.lamp();
        lamp = new Vec3d(l[0] + 0.5, l[1], l[2] + 0.5);
    }

    @Override
    void begin() {
        tur = echo(AbyssEcho.Who.TUR, AbyssEcho.Pose.GUARD, lamp.add(-3.2, 0, -1.5), 0);
        Lore.say(p, Lore.Line.LAMP);
        title("bar", 1, WAVES.length, flames);
        show();
    }

    private void show() {
        tell(1, flames, Math.max(0, wave));
    }

    @Override
    void play() {
        if (calm >= 0) {
            silence();
            return;
        }
        foes.removeIf(f -> f.isRemoved() || !f.isAlive());
        if (pause > 0) {
            if (--pause == 0) {
                wave++;
                sent = 0;
                title("bar", wave + 1, WAVES.length, flames);
                show();
                sound(lamp.add(0, 0, 24), SoundEvents.ENTITY_WARDEN_AMBIENT, 1.4f, 0.7f);
            }
            return;
        }
        RiftShade.Kind[] now = WAVES[wave];
        if (sent < now.length) {
            if (time % 26 == 0) march(now[sent++]);
        } else if (foes.isEmpty()) {
            if (wave == WAVES.length - 1) {
                calm = 0;
                title("quiet");
                progress(1);
                return;
            }
            pause = 80;
        }
        progress((wave + (sent - foes.size()) / (float) now.length) / WAVES.length);
    }

    /** Іде з темряви просто до лампи. */
    private void march(RiftShade.Kind kind) {
        double a = Math.toRadians(90 + (p.getRandom().nextDouble() - 0.5) * 84), r = 21 + p.getRandom().nextDouble() * 4;
        double x = lamp.x + Math.cos(a) * r, z = lamp.z + Math.sin(a) * r;
        if (Math.hypot(x - isle.x(), z - isle.z()) > isle.r() * 0.86) { // не за край острова
            double k = isle.r() * 0.86 / Math.hypot(x - isle.x(), z - isle.z());
            x = isle.x() + (x - isle.x()) * k;
            z = isle.z() + (z - isle.z()) * k;
        }
        Vec3d at = Skills.ground(w, new Vec3d(x, isle.top() + 5, z));
        foes.add(shade(kind, at, this::rule));
    }

    /** Поки гравець не заступить дороги, їх цікавить лише лампа. */
    private boolean rule(RiftShade s, ServerWorld w) {
        if (won >= 0) return true;
        double far = s.getPos().subtract(lamp).horizontalLength(), near = s.distanceTo(p);
        boolean fights = s.windup() > 0 || near < (s.kind() == A ? 15 : 4.2) && s.canSee(p) || s.hurtTime > 0;
        if (fights && far > 3) return false;
        if (far > 2.1) {
            if (s.age % 6 == 0) s.getNavigation().startMovingTo(lamp.x, lamp.y, lamp.z, s.kind() == B ? 0.95 : 0.8);
            return true;
        }
        // Дістався: спалахує сам, але й полум'я меншає
        flames--;
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_BURST, lamp.add(0, 2, 0), 2.2f, 2, 16));
        sound(lamp, SoundEvents.BLOCK_FIRE_EXTINGUISH, 1.4f, 0.7f);
        s.vanish();
        title("bar", wave + 1, WAVES.length, flames);
        hot(flames <= 2);
        show();
        if (flames <= 0) lose("memory_dark");
        else hint("flame", flames);
        return true;
    }

    // ---- Досить ----

    private void silence() {
        calm++;
        hot(false);
        if (calm == 30) Lore.say(p, Lore.Line.LAMP_QUIET);
        if (calm > 90 && calm % 120 == 0) hint("enough");
        beside = p.isSneaking() && p.squaredDistanceTo(tur) < 3.4 * 3.4 ? beside + 1 : 0;
        if (beside > 30) win();
    }

    @Override
    void heard(String words) {
        if (calm < 0 || won >= 0) return;
        if ((words.contains("досить") || words.contains("enough") || words.contains("dosyt")) && p.squaredDistanceTo(tur) < 20 * 20) win();
    }

    @Override
    boolean farewell(int t) {
        if (t == 0) Lore.say(p, Lore.Line.ENOUGH);
        if (t > 10) tur.look(p);
        if (t == 30) tur.pose(AbyssEcho.Pose.STAND);
        if (t == 80) Lore.say(p, Lore.Line.TUR_DONE);
        if (t == 110) tur.pose(AbyssEcho.Pose.SIT);
        return t > 200;
    }

    @Override
    public void test(String what) {
        if (what.equals("gate")) wave = Math.max(wave, 2);
        for (MobEntity f : List.copyOf(foes)) f.damage(p.getDamageSources().playerAttack(p), 9999);
    }

    @Override
    public String toString() {
        return "wave " + wave + " sent " + sent + " foes " + foes.size() + " flames " + flames + " calm " + calm;
    }
}
