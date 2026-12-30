package ua.shadowself;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import com.mojang.serialization.Codec;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ловець зірок. Ясної ночі падає зірка, і до неї вже біжать чужі тіні. Встиг перший - вона твоя, а в банці світить кожному місцю своїм кольором.
 * Поки летить, можна присісти й загадати бажання.
 */
public final class Stars {
    /** Скільки летить, скільки лежить і скільки злодюжка тікає, доки пірне. */
    public static final int FALLS = 46, LIES = 20 * 70, RUNS = 20 * 15;

    private static final class Fall {
        ServerPlayerEntity p;
        ServerWorld w;
        Wonder star, holder;
        final List<Wonder> imps = new ArrayList<>();
        int t, held, done = -1;
        boolean wished;
    }

    private static final Map<UUID, Fall> ON = new HashMap<>();
    private static AttachmentType<Long> last;
    private static AttachmentType<Integer> caught;

    private Stars() {
    }

    static void init() {
        StarJar.init();
        last = AttachmentRegistry.create(ShadowSelf.id("star_night"), b -> b.persistent(Codec.LONG).copyOnDeath());
        caught = AttachmentRegistry.create(ShadowSelf.id("stars"), b -> b.persistent(Codec.INT).copyOnDeath());
    }

    static void clear() {
        ON.clear();
    }

    static boolean clear(ServerWorld w) {
        long t = Math.floorMod(w.getTimeOfDay(), 24000L);
        return w.getRegistryKey() == World.OVERWORLD && t > 13300 && t < 22400 && !w.isRaining();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Fall f = ON.get(p.getUuid());
        if (f != null) {
            if (!run(f, d)) {
                f.star.discard();
                f.imps.forEach(net.minecraft.entity.Entity::discard);
                ON.remove(p.getUuid());
            }
            return;
        }
        if (p.age % 100 != 13 || !clear(p.getServerWorld()) || p.hasVehicle() || d.fighting() || d.dueling()) return;
        long night = p.getServerWorld().getTimeOfDay() / 24000;
        if (p.getAttachedOrElse(last, -1L) >= night || !Wonder.may(p) || !p.getServerWorld().isSkyVisible(p.getBlockPos().up())) return;
        if (p.getRandom().nextInt(16) != 0 || !fall(p, null)) return;
        p.setAttached(last, night);
    }

    /** Упала зірка; where - куди саме, null - десь перед очима. */
    public static boolean fall(ServerPlayerEntity p, Vec3d where) {
        if (ON.containsKey(p.getUuid())) return false;
        ServerWorld w = p.getServerWorld();
        Vec3d at = where;
        for (int i = 0; at == null && i < 16; i++) {
            double a = Math.toRadians(p.getYaw() + 90 + (w.random.nextDouble() - 0.5) * (110 + i * 12)), r = 38 + w.random.nextDouble() * 24;
            BlockPos b = BlockPos.ofFloored(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(b)) continue;
            b = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, b);
            if (!w.getFluidState(b.down()).isEmpty() || Math.abs(b.getY() - p.getY()) > 26) continue;
            at = Vec3d.ofBottomCenter(b);
        }
        if (at == null) return false;
        Fall f = new Fall();
        f.p = p;
        f.w = w;
        f.star = Wonder.make(w, Wonder.Kind.STAR, at, w.random.nextFloat() * 360, 0, p);
        f.star.mind = s -> {
        };
        f.star.touch = q -> take(f, q);
        ON.put(p.getUuid(), f);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.AMBIENT, 1.4f, 1.5f);
        return true;
    }

    private static boolean run(Fall f, ShadowData d) {
        ServerPlayerEntity p = f.p;
        if (p.isRemoved() || p.getWorld() != f.w || !p.isAlive()) return false;
        f.t++;
        if (f.done >= 0) return ++f.done < 30;
        if (f.t < FALLS) {
            if (!f.wished && p.isSneaking() && f.t > 6) { // встиг загадати
                f.wished = true;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LUCK, 20 * 600, 0));
                ShadowLogic.say(p, "star_wish");
                ShadowLogic.sound(p, ModSounds.CHIME, 1.4f);
            }
            return true;
        }
        if (f.t == FALLS) land(f, d);
        if (f.t > FALLS + LIES) { // догоріла
            f.star.stage(3);
            f.done = 0;
            return true;
        }
        if (f.holder == null) {
            if (p.squaredDistanceTo(f.star) < 1.7 * 1.7) take(f, p);
            else for (Wonder i : f.imps) if (i.stage() == 0 && i.squaredDistanceTo(f.star) < 0.8) {
                f.holder = i;
                f.held = 0;
                i.stage(1);
                f.star.stage(2);
                f.w.playSound(null, i.getX(), i.getY(), i.getZ(), ModSounds.GIGGLE, SoundCategory.NEUTRAL, 1.4f, 1.3f);
                ShadowLogic.say(p, "star_stolen");
                break;
            }
        } else {
            f.held++;
            Vec3d at = f.holder.getPos().add(0, 1.25, 0);
            f.star.setPosition(at);
            if (f.holder.squaredDistanceTo(p) < 1.6 * 1.6) drop(f);
            else if (f.held > RUNS) {
                for (Wonder i : f.imps) i.stage(2);
                f.star.stage(3);
                f.done = 0;
                ShadowLogic.say(p, "star_lost");
                ShadowLogic.sound(f.holder, ModSounds.FLOW_IN, 1.2f);
                return true;
            }
        }
        for (Wonder i : f.imps) go(f, i);
        return true;
    }

    private static void land(Fall f, ShadowData d) {
        f.star.stage(1);
        Vec3d at = f.star.getPos();
        f.w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.AMBIENT, 4, 0.6f);
        f.w.playSound(null, at.x, at.y, at.z, ModSounds.BURST, SoundCategory.AMBIENT, 2.6f, 1.5f);
        f.w.spawnParticles(ModParticles.SPARK, at.x, at.y + 0.4, at.z, 60, 0.5, 0.3, 0.5, 0.25);
        ShadowLogic.say(f.p, "star_fell");
        double far = f.p.getPos().distanceTo(at);
        int n = d.level >= 20 ? 3 : 2;
        double base = f.w.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) { // біжать так, щоб прийти трохи пізніше за того, хто не ґавить
            double a = base + i * Math.PI * 2 / n, r = MathHelper.clamp(far * (0.85 + 0.25 * f.w.random.nextDouble()), 14, 56);
            Vec3d s = Skills.ground(f.w, at.add(Math.cos(a) * r, 8, Math.sin(a) * r));
            Wonder w = Wonder.make(f.w, Wonder.Kind.IMP, s, 0, f.w.random.nextInt(1000), f.p);
            w.part((float) (r / (far / 0.232 + 34 + i * 16)));
            w.mind = q -> {
            };
            w.struck = q -> hit(f, w);
            f.imps.add(w);
        }
    }

    /** Ковзає землею, мов тінь: угору й униз разом із нею. */
    private static void go(Fall f, Wonder i) {
        if (i.stage() >= 2) return;
        Vec3d to, at = i.getPos();
        double fast = i.part();
        if (i == f.holder) {
            Vec3d away = at.subtract(f.p.getPos()).multiply(1, 0, 1);
            to = at.add((away.lengthSquared() < 1e-3 ? new Vec3d(1, 0, 0) : away.normalize()).rotateY(0.55f * MathHelper.sin(f.held * 0.06f)).multiply(4));
            fast = 0.225;
        } else if (f.holder != null) {
            to = f.holder.getPos();
            fast = 0.2;
            if (at.squaredDistanceTo(to) < 9) return;
        } else to = f.star.getPos();
        Vec3d way = to.subtract(at).multiply(1, 0, 1);
        if (way.lengthSquared() < 0.05) return;
        way = way.normalize().rotateY(i == f.holder ? 0 : 0.25f * MathHelper.sin(f.t * 0.11f + i.what()));
        Vec3d next = at.add(way.multiply(fast)), g = Skills.ground(f.w, next.add(0, 1.2, 0));
        double y = Math.abs(g.y - at.y) < 2.4 ? g.y : at.y + 0.35; // надто високо: лізе стіною
        i.refreshPositionAndAngles(next.x, y, next.z, (float) Math.toDegrees(MathHelper.atan2(-way.x, way.z)), 0);
        if (f.t % 3 == 0) f.w.spawnParticles(ModParticles.DROP, at.x, at.y + 0.05, at.z, 1, 0.1, 0, 0.1, 0.02);
    }

    private static void hit(Fall f, Wonder i) {
        if (i.stage() >= 2) return;
        if (f.holder == i) drop(f);
        else {
            i.stage(2);
            ShadowLogic.sound(i, ModSounds.SPLAT, 1.2f);
        }
    }

    private static void drop(Fall f) {
        Vec3d at = f.holder.getPos();
        f.holder.stage(2);
        ShadowLogic.sound(f.holder, ModSounds.SPLAT, 1.3f);
        f.holder = null;
        f.star.setPosition(at.add(0, 0.05, 0));
        f.star.stage(1);
    }

    private static boolean take(Fall f, ServerPlayerEntity p) {
        if (f.done >= 0 || f.t < FALLS || f.holder != null) return false;
        f.done = 0;
        f.star.stage(3);
        for (Wonder i : f.imps) i.stage(2);
        ItemStack s = new ItemStack(StarJar.ITEM);
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        int n = p.getAttachedOrElse(caught, 0) + 1;
        p.setAttached(caught, n);
        f.w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.CHIME, SoundCategory.PLAYERS, 1.2f, 1.2f);
        f.w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.PLAYERS, 1, 1.4f);
        f.w.spawnParticles(ModParticles.SPARK, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.6, 0.4, 0.1);
        ShadowLogic.say(p, "star_mine", n);
        ShadowLogic.task(p, "star", 0.1f);
        Path.done(p, Path.STAR);
        if (n >= 7) Path.done(p, Path.ALL_STARS);
        Lore.open(p, Lore.Page.STAR);
        Lore.say(p, Lore.Line.STAR);
        return true;
    }

    /** Для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Fall f = ON.get(p.getUuid());
        return f == null ? "none" : "t" + f.t + " star " + f.star.stage() + " imps " + f.imps.size() + (f.holder != null ? " stolen" : "") + (f.done >= 0 ? " done" : "");
    }

    public static Vec3d where(ServerPlayerEntity p) {
        Fall f = ON.get(p.getUuid());
        return f == null ? null : f.star.getPos();
    }
}
