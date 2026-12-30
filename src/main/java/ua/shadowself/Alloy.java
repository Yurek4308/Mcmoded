package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Злиття стихій. Удар у чужій шкурі лишає на ворогові її стихію; якщо, перекинувшись, дістати його ще й іншою,
 * обидві зливаються в третю. Стихій сімнадцять, родів пʼять, тож злиттів десять.
 */
public final class Alloy {
    /** Рід стихії: вогонь, пута, вітер, гниль, сила. */
    enum Kin {FIRE, BIND, WIND, ROT, FORCE}

    /** Порядок - пари родів за абеткою номерів: 0-1, 0-2, 0-3, 0-4, 1-2, 1-3, 1-4, 2-3, 2-4, 3-4. */
    public enum Mix {
        EMBER_NET, FIRESTORM, SMOKE, DETONATION, UNDERTOW, COCOON, CRUSH, PLAGUE, THUNDER, FRACTURE;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private record Soaked(Absorbed kind, long until, long rest) {
    }

    private static final Map<Integer, Soaked> ON = new HashMap<>();
    /** Для перевірки: що злилося востаннє. */
    public static Mix last;

    private Alloy() {
    }

    static void clear() {
        ON.clear();
        last = null;
    }

    static Kin kin(Absorbed a) {
        return switch (a) {
            case BLAST, FIRE, FIREBALL -> Kin.FIRE;
            case WEB, HORDE, FANGS -> Kin.BIND;
            case WARP, ARROWS, SOAR, SWIFT -> Kin.WIND;
            case WITCH, DECAY, FEAST -> Kin.ROT;
            case BEAM, SONIC, FIST, FURY -> Kin.FORCE;
        };
    }

    static Mix of(Kin a, Kin b) {
        int x = Math.min(a.ordinal(), b.ordinal()), y = Math.max(a.ordinal(), b.ordinal());
        return Mix.values()[x == 0 ? y - 1 : x == 1 ? y + 2 : x == 2 ? y + 4 : 9];
    }

    /** Стихія kind торкнулася ворога; taken - скільки шкоди він щойно дістав. */
    static void touch(ServerPlayerEntity p, LivingEntity e, Absorbed kind, float taken) {
        long now = p.getWorld().getTime();
        Soaked was = ON.get(e.getId());
        if (ON.size() > 300) ON.clear();
        boolean fresh = was == null || now > was.until || now < was.rest - 200;
        if (!fresh && now >= was.rest && kin(was.kind) != kin(kind)) {
            ON.put(e.getId(), new Soaked(kind, now + 100, now + 30));
            mix(p, e, was.kind, kind, taken);
            return;
        }
        ON.put(e.getId(), new Soaked(kind, now + 100, fresh ? 0 : was.rest));
        if (fresh || was.kind != kind || now % 40 < 2) ShadowLogic.fx(e, Net.Fx.essence(e, Net.Fx.LINGER, kind.ordinal(), 0, 1, 100));
    }

    private static void mix(ServerPlayerEntity p, LivingEntity e, Absorbed first, Absorbed second, float taken) {
        Mix m = of(kin(first), kin(second));
        last = m;
        float k = ShadowData.get(p).level, hit = Math.max(3, taken);
        List<LivingEntity> near = new ArrayList<>(ShadowLogic.enemies(p, e.getPos(), m == Mix.UNDERTOW ? 8 : m == Mix.PLAGUE ? 6 : 4.5));
        near.remove(e);
        switch (m) {
            case EMBER_NET -> { // пута, що горять
                Skills.hold(p, e, 50);
                e.setOnFireFor(6);
                Morph.hurt(p, e, hit * 0.4f);
            }
            case FIRESTORM -> { // вогонь перекидається на всіх поруч
                e.setOnFireFor(5);
                for (LivingEntity o : near) {
                    o.setOnFireFor(5);
                    Morph.hurt(p, o, hit * 0.6f);
                    push(o, e.getPos(), 0.35, 0.3);
                }
            }
            case SMOKE -> { // їдкий дим: труїть, а тебе губить з очей
                near.add(e);
                for (LivingEntity o : near) {
                    o.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 100, 1), p);
                    o.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 1), p);
                    if (o instanceof MobEntity mob && mob.getMaxHealth() < 200) mob.setTarget(null);
                }
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 50, 0, false, false));
            }
            case DETONATION -> {
                near.add(e);
                for (LivingEntity o : near) {
                    Morph.hurt(p, o, hit * (o == e ? 1.1f : 0.8f));
                    if (o != e) push(o, e.getPos(), 0.8, 0.45);
                }
                ShadowLogic.fx(e, Net.Fx.at(Net.FX_BURST, e.getPos().add(0, e.getHeight() / 2, 0), 3.4f, 0, 12));
            }
            case UNDERTOW -> { // нитки тягнуть усіх докупи
                for (LivingEntity o : near) {
                    Vec3d in = e.getPos().subtract(o.getPos()).multiply(1, 0, 1);
                    if (o.getMaxHealth() >= 200) continue;
                    o.addVelocity(in.x * 0.2, 0.3, in.z * 0.2);
                    o.velocityModified = true;
                    ShadowLogic.fx(o, new Net.Fx(Net.FX_BIND, o.getId(), e.getX(), e.getY() + 1, e.getZ(), 0, 0, 16));
                    Morph.hurt(p, o, hit * 0.4f);
                }
            }
            case COCOON -> { // кокон: ворог у ньому всихає, а тебе живить
                Skills.hold(p, e, 60);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 100, 1), p);
                p.heal(4 + k * 0.06f);
            }
            case CRUSH -> { // стиснуло
                Morph.hurt(p, e, hit * 0.9f);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 160, 1), p);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 2), p);
            }
            case PLAGUE -> { // усе, на що хворіє один, дістається сусідам
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 80, 0), p);
                for (LivingEntity o : near) for (StatusEffectInstance s : new ArrayList<>(e.getStatusEffects()))
                    if (Absorbed.harmful(s) && s.getEffectType() != ModEffects.BOUND) o.addStatusEffect(new StatusEffectInstance(s.getEffectType(), Math.min(200, s.getDuration() + 40), s.getAmplifier()), p);
            }
            case THUNDER -> { // підкидає і б'є згори
                push(e, p.getPos(), 0.1, e.getMaxHealth() >= 200 ? 0.2 : 0.75);
                Skills.after(p, 9, () -> {
                    if (!e.isAlive()) return;
                    Morph.hurt(p, e, hit * 1.2f);
                    e.setVelocity(0, -1.1, 0);
                    e.velocityModified = true;
                    ShadowLogic.fx(e, Net.Fx.essence(e.getPos(), Net.Fx.OWN, Net.Fx.CRATER, 2.4f, 20));
                    ShadowLogic.sound(e, ModSounds.SLAM, 1.1f);
                });
            }
            case FRACTURE -> Morph.hurt(p, e, Math.max(hit * 0.5f, Math.min(8 + k * 0.3f, e.getMaxHealth() * 0.12f))); // тріскає те, що було найміцніше
        }
        ShadowLogic.fx(e, Net.Fx.essence(e, Net.Fx.BLEND, first.ordinal(), second.ordinal(), 1.15f, 24));
        ShadowLogic.sound(e, ModSounds.BURST, 1.35f);
        ShadowLogic.sound(e, ModSounds.CHIME, 0.7f);
        ShadowLogic.addXp(p, ShadowData.get(p), 2);
        p.sendMessage(Text.translatable("mix.shadowself." + m.id()).withColor(0xFFE0A0), true);
    }

    private static void push(LivingEntity e, Vec3d from, double side, double up) {
        if (e.getMaxHealth() >= 300) return;
        Vec3d off = e.getPos().subtract(from).multiply(1, 0, 1);
        off = off.lengthSquared() < 0.01 ? Vec3d.ZERO : off.normalize();
        e.addVelocity(off.x * side, up, off.z * side);
        e.velocityModified = true;
    }
}
