package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ua.shadowself.mixin.PlayerSleepAccessor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Сонний параліч. Зрідка, коли лягаєш, тіло спить, а очі ні. У кутку стоїть твоя тінь і сміється. Кліпнув, і вона ближче.
 * Можна пручатися, ворушачи пальцями то лівої, то правої, а можна й не встигнути: тоді вона залазить у тебе, і до ранку вас там двоє.
 */
public final class Palsy {
    /** Скільки тіків між кліпаннями, скільки кроків до ліжка, скільки сидить на грудях і скільки залазить. */
    public static final int BLINK = 26, STEPS = 4, SITS = 66, ENTERS = 30, HELD = 34;
    /** Як довго вас двоє. */
    private static final int BOTH = 20 * 180;

    private static final class Run {
        ServerPlayerEntity p;
        Wonder she;
        Vec3d far, near, chest;
        int t, side, free = -1;
        float push;
    }

    private static AttachmentType<Long> last;
    private static final Map<UUID, Run> ON = new HashMap<>();
    private static final Map<UUID, Integer> INSIDE = new HashMap<>();

    private Palsy() {
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("palsy"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    static void clear() {
        ON.clear();
        INSIDE.clear();
    }

    static void leave(ServerPlayerEntity p) {
        Run r = ON.remove(p.getUuid());
        if (r != null && r.she != null) r.she.discard();
        INSIDE.remove(p.getUuid());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        inside(p);
        Run r = ON.get(p.getUuid());
        if (r != null) {
            if (!run(r, d)) stop(r);
            return;
        }
        if (!p.isSleeping() || p.getSleepTimer() != HELD) return;
        long night = (p.getServer().getOverworld().getTimeOfDay() + 2000) / 24000;
        if (d.level < 2 || !Wonder.may(p) || !Nerve.may(p) || Lent.away(p) || night - p.getAttachedOrElse(last, -99L) < 5 || p.getRandom().nextInt(100) >= 6) return;
        begin(p);
    }

    public static boolean begin(ServerPlayerEntity p) {
        BlockPos bed = p.getSleepingPosition().orElse(null);
        if (bed == null || ON.containsKey(p.getUuid())) return false;
        ServerWorld w = p.getServerWorld();
        BlockState s = w.getBlockState(bed);
        if (!(s.getBlock() instanceof BedBlock)) return false;
        Vec3d way = Vec3d.of(s.get(BedBlock.FACING).getOpposite().getVector()), eye = Vec3d.ofBottomCenter(bed).add(0, 1.15, 0); // лежачи, видно ноги й стіну за ними
        HitResult wall = w.raycast(new RaycastContext(eye, eye.add(way.multiply(7)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        double far = Math.max(2.7, wall.getPos().distanceTo(eye) - 0.55);
        Run r = new Run();
        r.p = p;
        r.near = Vec3d.ofBottomCenter(bed).add(way.multiply(2.15));
        r.far = Vec3d.ofBottomCenter(bed).add(way.multiply(far));
        for (int i = 0; i < 3 && w.getBlockState(BlockPos.ofFloored(r.far).down()).getCollisionShape(w, BlockPos.ofFloored(r.far).down()).isEmpty(); i++) r.far = r.far.add(0, -1, 0);
        r.chest = Vec3d.ofBottomCenter(bed).add(way.multiply(1.02)).add(0, 0.56, 0);
        r.she = Wonder.make(w, Wonder.Kind.PALSY, r.far, (float) Math.toDegrees(MathHelper.atan2(way.x, -way.z)), 0, p);
        r.she.mind = e -> {
        };
        ON.put(p.getUuid(), r);
        long night = (p.getServer().getOverworld().getTimeOfDay() + 2000) / 24000;
        p.setAttached(last, night);
        Dreams.skip(p); // дві пригоди за ніч - забагато
        ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.7f);
        ServerPlayNetworking.send(p, new Net.Palsy(1, 0, 0));
        return true;
    }

    private static boolean run(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        if (p.isRemoved() || !p.isAlive() || !p.isSleeping() || r.she.isRemoved()) return false;
        ((PlayerSleepAccessor) p).shadowself$sleepTimer(HELD); // ніч чекає
        if (r.free >= 0) { // вирвався: вона знічено відступає
            if (++r.free == 26) r.she.stage(5);
            return r.free < 48;
        }
        r.t++;
        r.push = Math.max(0, r.push - 0.35f);
        int walks = BLINK * STEPS;
        if (r.t <= walks) {
            if (r.t % BLINK == BLINK - 3) { // саме тоді, коли повіки зімкнені
                int step = r.t / BLINK + 1;
                Vec3d at = r.far.lerp(r.near, step / (double) STEPS);
                r.she.refreshPositionAndAngles(at.x, MathHelper.lerp(step / (double) STEPS, r.far.y, r.near.y), at.z, r.she.getYaw(), 0);
                r.she.what(step);
            }
            if (r.t % BLINK == 4) laugh(r, 0.62f + 0.05f * r.t / BLINK, 0.5f + 0.12f * r.t / BLINK);
        } else if (r.t == walks + 4) {
            r.she.stage(2);
            r.she.refreshPositionAndAngles(r.chest.x, r.chest.y, r.chest.z, r.she.getYaw(), 0);
            ShadowLogic.sound(p, ModSounds.SPLAT, 0.6f);
        } else if (r.t > walks + 4 && r.t < walks + SITS) {
            if (r.t % 16 == 0) laugh(r, 0.85f + 0.1f * p.getRandom().nextFloat(), 1);
        } else if (r.t == walks + SITS) {
            r.she.stage(3);
            ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.5f);
            ServerPlayNetworking.send(p, new Net.Palsy(3, ENTERS, 0));
        } else if (r.t >= walks + SITS + ENTERS) {
            taken(r, d);
            return false;
        }
        if (r.t % 13 == 0) ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.8f + 0.5f * r.t / (walks + SITS));
        if (r.t % 2 == 0 && r.t < walks + SITS) ServerPlayNetworking.send(p, new Net.Palsy(r.t > walks ? 2 : 1, r.t, Math.round(r.push)));
        return true;
    }

    private static void laugh(Run r, float pitch, float loud) {
        r.p.getServerWorld().playSound(null, r.she.getX(), r.she.getY() + 1.4, r.she.getZ(), ModSounds.GIGGLE, net.minecraft.sound.SoundCategory.HOSTILE, loud, pitch);
        r.she.part(r.p.age % 1000); // від цієї миті трусяться плечі
    }

    /** Поворушив пальцем: рахується, лише коли по черзі. */
    static void wriggle(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        if (r == null || r.free >= 0 || r.t >= BLINK * STEPS + SITS) return;
        r.push += 5.5f;
        if (r.push < 100) return;
        r.free = 0;
        r.she.stage(4);
        ShadowLogic.sound(p, ModSounds.POP, 0.8f);
        ServerPlayNetworking.send(p, new Net.Palsy(0, 0, 100));
        ShadowLogic.speak(p, "palsy.free." + p.getRandom().nextInt(2), 0);
        ShadowLogic.task(p, "palsy", 0.06f);
        Path.done(p, Path.PALSY);
        Lore.open(p, Lore.Page.PALSY);
    }

    /** Не встиг: тепер вас двоє. */
    private static void taken(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        d.energy = d.maxEnergy();
        INSIDE.put(p.getUuid(), BOTH);
        for (var e : java.util.List.of(StatusEffects.STRENGTH, StatusEffects.NIGHT_VISION, StatusEffects.SPEED)) p.addStatusEffect(new StatusEffectInstance(e, BOTH, 0, false, false, true));
        ServerPlayNetworking.send(p, new Net.Palsy(0, 0, 0));
        ShadowLogic.sound(p, ModSounds.ABSORB, 0.7f);
        p.sendMessage(Text.translatable("chat.type.text", p.getDisplayName(), Text.translatable("say.shadowself.palsy.mouth")), false); // твоїм ротом, та не ти
        Skills.after(p, 50, () -> ShadowLogic.speak(p, "palsy.in." + p.getRandom().nextInt(3), 0));
        ShadowLogic.task(p, "palsy", 0.04f);
        Path.done(p, Path.PALSY);
        Lore.open(p, Lore.Page.PALSY);
        if (p.getRandom().nextBoolean()) Lore.say(p, Lore.Line.PALSY);
    }

    /** Поки вона всередині, з тіла крапає тінь і часом хихоче щось твоїм голосом. */
    private static void inside(ServerPlayerEntity p) {
        Integer left = INSIDE.get(p.getUuid());
        if (left == null) return;
        if (left <= 0 || !p.isAlive()) {
            INSIDE.remove(p.getUuid());
            ShadowLogic.puddle(p, 1.2f, 30);
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.9f);
            ShadowLogic.speak(p, "palsy.out", 0);
            return;
        }
        INSIDE.put(p.getUuid(), left - 1);
        if (p.isSleeping()) return;
        if (left % 9 == 0) p.getServerWorld().spawnParticles(ModParticles.DROP, p.getX(), p.getEyeY() - 0.1, p.getZ(), 1, 0.16, 0.05, 0.16, 0.01);
        if (left % 700 == 350) p.getServerWorld().playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.GIGGLE, net.minecraft.sound.SoundCategory.PLAYERS, 0.35f, 0.9f);
    }

    private static void stop(Run r) {
        ON.remove(r.p.getUuid());
        r.she.discard();
        if (!r.p.isRemoved()) ServerPlayNetworking.send(r.p, new Net.Palsy(0, 0, r.free >= 0 ? 100 : 0));
    }

    /** Для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? INSIDE.containsKey(p.getUuid()) ? "inside" : "none" : "t" + r.t + " stage " + r.she.stage() + " step " + r.she.what() + (r.free >= 0 ? " free" : "") + " push " + Math.round(r.push);
    }

    public static Wonder who(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.she;
    }

    public static void forget(ServerPlayerEntity p) {
        leave(p);
        p.removeAttached(last);
    }
}
