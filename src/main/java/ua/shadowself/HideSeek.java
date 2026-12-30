package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillageGossipType;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Хованки. Малеча в селі грає з твоєю тінню, а водиш ти. Тінь ховається чесно: лягає під чиюсь тінь і не ворушиться, хіба хихикне.
 * Діти чесно не вміють: один ходить у тебе за спиною, другий перебігає, щойно відвернешся, третій заплющив очі, тож його не видно.
 */
public final class HideSeek {
    /** Лічиш, шукаєш, а за стільки знайти всіх - майстерність. */
    public static final int COUNT = 110, LASTS = 20 * 100, FAST = 20 * 45;
    /** За спиною; перебігає; заплющив очі. */
    private static final int BEHIND = 0, RUNNER = 1, SHUT = 2;

    private static final class Kid {
        VillagerEntity v;
        int role, looks, runs, said;
        Vec3d spot;
        boolean found;
    }

    private static final class Run {
        ServerPlayerEntity p;
        final List<Kid> kids = new ArrayList<>();
        Wonder she;
        Vec3d from;
        int t, looks, ends = -1;
        boolean foundHer;

        int found() {
            int n = foundHer ? 1 : 0;
            for (Kid k : kids) if (k.found) n++;
            return n;
        }

        int all() {
            return kids.size() + 1;
        }
    }

    private static AttachmentType<Long> last;
    private static final Map<UUID, Run> ON = new HashMap<>();

    private HideSeek() {
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("hide_seek"), b -> b.persistent(Codec.LONG).copyOnDeath());
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(entity instanceof VillagerEntity v) || !v.isBaby() || hand != Hand.MAIN_HAND || !player.getMainHandStack().isEmpty() || player.isSpectator()) return ActionResult.PASS;
            if (!(player instanceof ServerPlayerEntity p)) return ActionResult.PASS;
            Run r = ON.get(p.getUuid());
            if (r != null) {
                for (Kid k : r.kids) if (k.v == v && !k.found && r.t > COUNT) caught(r, k);
                return ActionResult.SUCCESS;
            }
            return begin(p, v) ? ActionResult.SUCCESS : ActionResult.PASS;
        });
    }

    static void clear() {
        ON.clear();
    }

    static void leave(ServerPlayerEntity p) {
        Run r = ON.remove(p.getUuid());
        if (r != null) stop(r);
    }

    /** Чи тінь зараз ховається. */
    public static boolean hides(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r != null && !r.foundHer && r.ends < 0;
    }

    private static boolean day(ServerWorld w) {
        long t = Math.floorMod(w.getTimeOfDay(), 24000L);
        return t < 11800 && !w.isRaining();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Run r = ON.get(p.getUuid());
        if (r != null) {
            if (!run(r, d)) {
                stop(r);
                ON.remove(p.getUuid());
            }
            return;
        }
        // Малеча сама кличе гратися, раз на день
        if (p.age % 80 != 47 || p.getWorld().getRegistryKey() != World.OVERWORLD || !Wonder.may(p) || !day(p.getServerWorld())) return;
        long today = p.getServerWorld().getTimeOfDay() / 24000;
        if (p.getAttachedOrElse(last, -9L) >= today || Lent.away(p) || d.level < 2 || p.getRandom().nextInt(3) != 0) return;
        List<VillagerEntity> kids = kids(p, 9);
        if (kids.isEmpty()) return;
        p.setAttached(last, today);
        VillagerEntity v = kids.get(0);
        v.playSound(SoundEvents.ENTITY_VILLAGER_YES, 0.9f, 1.7f);
        if (v.isOnGround()) v.setVelocity(0, 0.3, 0);
        ShadowLogic.speak(p, "hide.ask." + p.getRandom().nextInt(2), 0xFFD9A0);
        ShadowLogic.say(p, "hide_ask", Text.keybind("key.use"));
    }

    private static List<VillagerEntity> kids(ServerPlayerEntity p, double far) {
        List<VillagerEntity> all = new ArrayList<>(p.getServerWorld().getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(far, 8, far), e -> e.isBaby() && e.isAlive() && !e.isSleeping()));
        all.sort(java.util.Comparator.comparingDouble(p::squaredDistanceTo));
        return all;
    }

    public static boolean begin(ServerPlayerEntity p, VillagerEntity first) {
        ShadowData d = ShadowData.get(p);
        ServerWorld w = p.getServerWorld();
        if (ON.containsKey(p.getUuid()) || d.level < 2 || w.getRegistryKey() != World.OVERWORLD || Lent.away(p) || d.fighting() || d.dueling()) return false;
        if (!day(w)) {
            ShadowLogic.say(p, "hide_late");
            return false;
        }
        Run r = new Run();
        r.p = p;
        r.from = p.getPos();
        List<VillagerEntity> all = kids(p, 24);
        all.remove(first);
        all.add(0, first);
        long today = w.getTimeOfDay() / 24000;
        for (int i = 0; i < Math.min(3, all.size()); i++) {
            Kid k = new Kid();
            k.v = all.get(i);
            k.role = (int) Math.floorMod(today + i, 3);
            r.kids.add(k);
        }
        ON.put(p.getUuid(), r);
        ShadowLogic.dissolve(p, d);
        d.steed = null;
        d.set(ShadowData.LENT, true);
        ShadowLogic.sound(p, ModSounds.GIGGLE, 1.2f);
        ShadowLogic.speak(p, "hide.count", 0xFFD9A0);
        tell(r);
        return true;
    }

    private static void tell(Run r) {
        ServerPlayNetworking.send(r.p, new Net.Seek(r.ends >= 0 ? 0 : r.t < COUNT ? 1 : 2, r.found(), r.all(), r.t < COUNT ? COUNT - r.t : COUNT + LASTS - r.t));
    }

    private static boolean run(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        if (p.isRemoved() || !p.isAlive() || p.getWorld().getRegistryKey() != World.OVERWORLD) return false;
        ServerWorld w = p.getServerWorld();
        r.kids.removeIf(k -> k.v.isRemoved() || !k.v.isAlive());
        if (r.ends >= 0) return ++r.ends < 60;
        r.t++;
        if (p.getPos().squaredDistanceTo(r.from) > 60 * 60) {
            ShadowLogic.say(p, "hide_far");
            return false;
        }
        if (r.t < COUNT) {
            if (p.getPos().squaredDistanceTo(r.from) > 0.5) p.requestTeleport(r.from.x, r.from.y, r.from.z); // водій стоїть, де став
            if (r.t == 20) scatter(r, w);
            if (r.t % 20 == 0) {
                ShadowLogic.sound(p, SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 1);
                tell(r);
            }
            return true;
        }
        if (r.t == COUNT) {
            ShadowLogic.say(p, "hide_go", r.all());
            tell(r);
        }
        if (r.t % 20 == 0) tell(r);
        for (Kid k : r.kids) if (!k.found) cheat(r, k, w);
        her(r, w);
        if (r.found() == r.all()) {
            win(r, w);
            return true;
        }
        if (r.t >= COUNT + LASTS) {
            r.ends = 0;
            tell(r);
            ShadowLogic.say(p, "hide_lost", r.found(), r.all());
            ShadowLogic.speak(p, "hide.lost", 0);
            if (!r.foundHer && r.she != null) r.she.stage(1);
        }
        return true;
    }

    // ---- Ховаються ----

    private static void scatter(Run r, ServerWorld w) {
        for (Kid k : r.kids) {
            k.spot = k.role == SHUT ? plain(r, w) : k.role == RUNNER ? nook(r, w, null) : behind(r.p, w, 4);
            if (k.spot == null) k.spot = plain(r, w);
            if (k.v.hasVehicle()) k.v.stopRiding();
            k.v.refreshPositionAndAngles(k.spot.x, k.spot.y, k.spot.z, k.v.getYaw(), 0);
        }
        Vec3d[] at = shade(r, w);
        r.she = Wonder.make(w, Wonder.Kind.HIDER, at[0], (float) Math.toDegrees(MathHelper.atan2(-at[1].x, at[1].z)), w.random.nextInt(1000), r.p);
        r.she.mind = e -> {
        };
        r.she.touch = q -> {
            if (q != r.p || r.foundHer || r.t <= COUNT) return false;
            her(r);
            return true;
        };
    }

    private static Vec3d floor(ServerWorld w, double x, double z, double near) {
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
        if (Math.abs(y - near) > 5) return null;
        BlockPos b = BlockPos.ofFloored(x, y, z);
        if (!w.getFluidState(b.down()).isEmpty() || !w.getBlockState(b).getCollisionShape(w, b).isEmpty() || w.getBlockState(b.down()).isIn(net.minecraft.registry.tag.BlockTags.LEAVES)) return null;
        return new Vec3d(b.getX() + 0.5, y, b.getZ() + 0.5);
    }

    private static boolean sees(ServerPlayerEntity p, Vec3d at) {
        return p.getWorld().raycast(new RaycastContext(p.getEyePos(), at, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** Закуток: звідси гравцеві не видно. */
    private static Vec3d nook(Run r, ServerWorld w, Vec3d not) {
        Vec3d any = null;
        for (int i = 0; i < 60; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, far = 8 + w.random.nextDouble() * 12;
            Vec3d at = floor(w, r.from.x + Math.cos(a) * far, r.from.z + Math.sin(a) * far, r.from.y);
            if (at == null || not != null && at.squaredDistanceTo(not) < 36) continue;
            if (!sees(r.p, at.add(0, 0.6, 0))) return at;
            any = at;
        }
        return any;
    }

    /** Просто посеред дороги. */
    private static Vec3d plain(Run r, ServerWorld w) {
        for (int i = 0; i < 60; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, far = 7 + w.random.nextDouble() * 6;
            Vec3d at = floor(w, r.from.x + Math.cos(a) * far, r.from.z + Math.sin(a) * far, r.from.y);
            if (at != null && sees(r.p, at.add(0, 0.8, 0))) return at;
        }
        return r.from.add(3, 0, 0);
    }

    private static Vec3d behind(ServerPlayerEntity p, ServerWorld w, double far) {
        Vec3d at = p.getPos().subtract(Vec3d.fromPolar(0, p.getYaw()).multiply(far));
        return floor(w, at.x, at.z, p.getY());
    }

    /** Місце для тіні: під чимось високим, і лягає вона майже туди ж, куди лягла б чесна тінь. */
    private static Vec3d[] shade(Run r, ServerWorld w) {
        float[] sun = Slant.of(w, r.from, 1);
        Vec3d way = sun == null ? new Vec3d(1, 0, 0.3).normalize() : new Vec3d(sun[0], 0, sun[1]).lengthSquared() < 0.001 ? new Vec3d(1, 0, 0) : new Vec3d(sun[0], 0, sun[1]).normalize();
        way = way.rotateY((float) Math.toRadians(w.random.nextBoolean() ? 38 : -38)); // на цьому її й ловлять
        Vec3d any = null;
        for (int i = 0; i < 140; i++) {
            double a = w.random.nextDouble() * MathHelper.TAU, far = 7 + w.random.nextDouble() * 13;
            Vec3d at = floor(w, r.from.x + Math.cos(a) * far, r.from.z + Math.sin(a) * far, r.from.y);
            if (at == null) continue;
            BlockPos b = BlockPos.ofFloored(at);
            boolean flat = true;
            for (int k = 1; k <= 2 && flat; k++) {
                BlockPos q = BlockPos.ofFloored(at.add(way.multiply(k)));
                flat = w.getBlockState(q).getCollisionShape(w, q).isEmpty() && !w.getBlockState(q.down()).getCollisionShape(w, q.down()).isEmpty();
            }
            if (!flat) continue;
            BlockPos back = BlockPos.ofFloored(at.subtract(way.multiply(1)));
            BlockState s = w.getBlockState(back);
            if (!s.getCollisionShape(w, back).isEmpty()) return new Vec3d[]{at, way}; // за спиною стіна, паркан чи стовбур
            if (any == null) any = at;
            if (!w.isSkyVisible(b)) any = at;
        }
        return new Vec3d[]{any == null ? r.from.add(6, 0, 0) : any, way};
    }

    // ---- Шахраюють ----

    private static void hold(VillagerEntity v, Vec3d look) {
        v.getBrain().forget(MemoryModuleType.WALK_TARGET);
        v.getNavigation().stop();
        if (look != null) v.getLookControl().lookAt(look.x, look.y, look.z, 40, 40);
    }

    private static boolean looks(ServerPlayerEntity p, Vec3d at, double far, double dot) {
        Vec3d to = at.subtract(p.getEyePos());
        return to.length() < far && to.normalize().dotProduct(p.getRotationVector()) > dot && sees(p, at);
    }

    private static void cheat(Run r, Kid k, ServerWorld w) {
        ServerPlayerEntity p = r.p;
        VillagerEntity v = k.v;
        Vec3d mid = v.getPos().add(0, v.getHeight() * 0.6, 0);
        k.looks = looks(p, mid, k.role == BEHIND ? 7 : 5.5, k.role == BEHIND ? 0.95 : 0.92) ? k.looks + 1 : 0;
        if (k.looks >= (k.role == BEHIND ? 5 : 7)) {
            caught(r, k);
            return;
        }
        switch (k.role) {
            case BEHIND -> { // завжди позаду; під поглядом завмирає, наче так і стояв
                Vec3d to = mid.subtract(p.getEyePos());
                boolean seen = to.normalize().dotProduct(p.getRotationVector()) > 0.45;
                if (seen) {
                    hold(v, null);
                    return;
                }
                double far = v.distanceTo(p);
                Vec3d at = p.getPos().subtract(Vec3d.fromPolar(0, p.getYaw()).multiply(2.8));
                if (far > 13) {
                    Vec3d near = behind(p, w, 6);
                    if (near != null) v.refreshPositionAndAngles(near.x, near.y, near.z, p.getYaw(), 0);
                } else if (v.getPos().squaredDistanceTo(at) > 1.4) v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(at, 1.05f, 0));
                else hold(v, p.getEyePos());
                if (r.t % 130 == 60) giggle(v, 1.6f);
            }
            case RUNNER -> {
                double far = v.distanceTo(p);
                boolean seen = looks(p, mid, 30, 0.5);
                if (v.getPos().squaredDistanceTo(k.spot) > 1.2) v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(k.spot, 1.15f, 0));
                else {
                    hold(v, p.getEyePos());
                    if (!seen && far < 8 && k.runs < 3) { // відвернувся - перебіг
                        Vec3d next = nook(r, w, k.spot);
                        if (next != null) {
                            k.spot = next;
                            k.runs++;
                            giggle(v, 1.8f);
                        }
                    }
                }
                if (r.t % 170 == 90) giggle(v, 1.7f);
            }
            default -> { // заплющив очі, отже, його не видно
                if (v.getPos().squaredDistanceTo(k.spot) > 1.2) v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(k.spot, 0.9f, 0));
                else hold(v, v.getPos().add(Vec3d.fromPolar(0, v.getYaw())));
                v.setHeadRollingTimeLeft(2);
                if (r.t % 200 == 40 && v.distanceTo(p) < 18) ShadowLogic.speak(p, "hide.shut." + k.said++ % 2, 0xFFD9A0);
            }
        }
    }

    private static void giggle(VillagerEntity v, float pitch) {
        v.getWorld().playSound(null, v.getX(), v.getY() + 0.8, v.getZ(), ModSounds.GIGGLE, net.minecraft.sound.SoundCategory.NEUTRAL, 0.7f, pitch);
    }

    private static void caught(Run r, Kid k) {
        k.found = true;
        ServerWorld w = r.p.getServerWorld();
        w.sendEntityStatus(k.v, (byte) 12);
        k.v.playSound(SoundEvents.ENTITY_VILLAGER_CELEBRATE, 0.9f, 1.7f);
        if (k.v.isOnGround()) k.v.setVelocity(0, 0.32, 0);
        ShadowLogic.sound(r.p, ModSounds.CHIME, 1 + 0.12f * r.found());
        ShadowLogic.speak(r.p, "hide.found." + k.role, 0xFFD9A0);
        tell(r);
    }

    private static void her(Run r, ServerWorld w) {
        if (r.foundHer || r.she == null || r.she.isRemoved()) return;
        ServerPlayerEntity p = r.p;
        Vec3d mid = r.she.getPos().add(Vec3d.fromPolar(0, r.she.getYaw()).multiply(1.1)).add(0, 0.1, 0);
        boolean near = looks(p, mid, 5, 0.9);
        r.looks = near ? r.looks + 1 : 0;
        r.she.part(near ? 1 : 0); // очі заплющує, коли дивишся впритул
        if (r.looks >= 14) {
            her(r);
            return;
        }
        if (r.t % 150 == 75) w.playSound(null, mid.x, mid.y, mid.z, ModSounds.GIGGLE, net.minecraft.sound.SoundCategory.NEUTRAL, 0.55f, 1.05f);
    }

    private static void her(Run r) {
        r.foundHer = true;
        r.she.stage(1);
        ShadowData.get(r.p).set(ShadowData.LENT, false);
        ShadowLogic.sound(r.she, ModSounds.POP, 0.8f);
        ShadowLogic.sound(r.p, ModSounds.CHIME, 1 + 0.12f * r.found());
        ShadowLogic.speak(r.p, "hide.her." + r.p.getRandom().nextInt(3), 0);
        tell(r);
    }

    private static void win(Run r, ServerWorld w) {
        r.ends = 0;
        tell(r);
        ServerPlayerEntity p = r.p;
        ShadowLogic.say(p, "hide_won", (r.t - COUNT) / 20);
        ShadowLogic.sound(p, ModSounds.CHEER, 1.2f);
        for (Kid k : r.kids) w.sendEntityStatus(k.v, (byte) 14);
        for (ItemStack s : new ItemStack[]{new ItemStack(w.random.nextBoolean() ? Items.COOKIE : Items.SWEET_BERRIES, 2 + w.random.nextInt(3)), new ItemStack(ModItems.ESSENCE, 1 + r.kids.size())}) if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        for (VillagerEntity o : w.getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(24), e -> !e.isBaby())) o.getGossip().startGossip(p.getUuid(), VillageGossipType.MINOR_POSITIVE, 10);
        ShadowLogic.task(p, "hide", 0.09f);
        Path.done(p, Path.HIDE);
        if (r.t - COUNT <= FAST) Path.done(p, Path.HIDE_FAST);
        Lore.open(p, Lore.Page.HIDE);
        Lore.say(p, Lore.Line.HIDE);
    }

    private static void stop(Run r) {
        if (r.she != null) r.she.discard();
        for (Kid k : r.kids) if (k.v.isAlive()) k.v.getBrain().forget(MemoryModuleType.WALK_TARGET);
        ShadowData.get(r.p).set(ShadowData.LENT, false);
        r.ends = 0;
        if (!r.p.isRemoved() && !r.p.isDisconnected()) tell(r);
    }

    // ---- Для перевірки ----

    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? "none" : "t" + r.t + " found " + r.found() + "/" + r.all() + (r.ends >= 0 ? " ends" : "");
    }

    public static Wonder who(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.she;
    }

    /** Де ховається котрийсь із малих, якого ще не знайдено. */
    public static VillagerEntity next(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        if (r != null) for (Kid k : r.kids) if (!k.found) return k.v;
        return null;
    }

    public static void forget(ServerPlayerEntity p) {
        leave(p);
        p.removeAttached(last);
    }
}
