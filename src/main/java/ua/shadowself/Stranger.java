package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.BlockState;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Тінь за склом. У темному вікні чужого дому інколи стоїть хтось, схожий на тебе. Помахай, і він помаше й лишить гостинець.
 * Не помахай, і він зайде: іде слідом, поки не дивишся, і завмирає під поглядом. Помахати й тоді ще не пізно.
 */
public final class Stranger {
    /** Скільки чекає у вікні й за скільки кроків з'являється за спиною. */
    private static final int WAITS = 20 * 14;
    private static final double BEHIND = 11;

    private static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("night", -1L).forGetter(d -> d.night), ItemStack.OPTIONAL_CODEC.optionalFieldOf("taken", ItemStack.EMPTY).forGetter(d -> d.taken)).apply(i, Data::new));
        long night;
        ItemStack taken;

        Data(long night, ItemStack taken) {
            this.night = night;
            this.taken = taken;
        }
    }

    private static final class Run {
        ServerPlayerEntity p;
        Wonder he;
        Vec3d glass;
        int t, waved = -1, quiet = -1, follows, seen;
        double far = BEHIND;
        boolean inside;
    }

    private static AttachmentType<Data> type;
    private static final Map<UUID, Run> ON = new HashMap<>();

    private Stranger() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("stranger"), b -> b.persistent(Data.CODEC).initializer(() -> new Data(-1, ItemStack.EMPTY)).copyOnDeath());
    }

    static void clear() {
        ON.clear();
    }

    private static long hour(ServerWorld w) {
        return Math.floorMod(w.getTimeOfDay(), 24000L);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Run r = ON.get(p.getUuid());
        if (r != null) {
            if (!run(r, d)) {
                if (r.he != null) r.he.discard();
                ON.remove(p.getUuid());
            }
            return;
        }
        if (p.getWorld().getRegistryKey() != World.OVERWORLD) return;
        ServerWorld w = p.getServerWorld();
        long hour = hour(w);
        if (p.age % 100 == 31 && hour < 6000) back(p);
        if (p.age % 14 != 9 || hour < 13600 || hour > 22000) return;
        Data a = p.getAttachedOrCreate(type);
        long night = w.getTimeOfDay() / 24000;
        if (a.night >= night || !Wonder.may(p) || Nerve.of(p) == 0 || Nerve.of(p) < 100 && p.getRandom().nextInt(3) != 0 || Math.floorMod(night * 13 + p.getUuid().hashCode(), 3) != 1 && night - a.night < 6) return;
        Vec3d[] at = window(p);
        if (at == null || p.getRandom().nextInt(3) != 0) return;
        a.night = night;
        p.setAttached(type, a);
        begin(p, at[0], at[1]);
    }

    /** Темна кімната за шибкою, на яку дивиться: де скло і де там стати. */
    private static Vec3d[] window(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        if (!(p.raycast(15, 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockState s = w.getBlockState(hit.getBlockPos());
        if (!s.isIn(ConventionalBlockTags.GLASS_BLOCKS) && !s.isIn(ConventionalBlockTags.GLASS_PANES) || p.squaredDistanceTo(hit.getPos()) < 12) return null;
        BlockPos home = p.getSpawnPointPosition();
        if (home != null && home.isWithinDistance(hit.getBlockPos(), 14)) return null; // у власному домі - ні
        Vec3d in = p.getRotationVector().multiply(1, 0, 1).normalize(), at = Vec3d.ofCenter(hit.getBlockPos()).add(in.multiply(1.15));
        BlockPos b = BlockPos.ofFloored(at);
        for (int i = 0; i < 2 && w.getBlockState(b.down()).getCollisionShape(w, b.down()).isEmpty(); i++) b = b.down();
        if (w.getBlockState(b.down()).getCollisionShape(w, b.down()).isEmpty() || !w.getBlockState(b).getCollisionShape(w, b).isEmpty() || !w.getBlockState(b.up()).getCollisionShape(w, b.up()).isEmpty()) return null;
        if (w.isSkyVisible(b.up()) || w.getLightLevel(net.minecraft.world.LightType.BLOCK, b.up()) > 7) return null; // лише в домі й лише в темному
        return new Vec3d[]{Vec3d.ofCenter(hit.getBlockPos()), new Vec3d(at.x, b.getY(), at.z)};
    }

    public static void begin(ServerPlayerEntity p, Vec3d glass, Vec3d stand) {
        if (ON.containsKey(p.getUuid())) return;
        Run r = new Run();
        r.p = p;
        r.glass = glass;
        r.he = figure(p, stand);
        ON.put(p.getUuid(), r);
        ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.7f);
    }

    private static Wonder figure(ServerPlayerEntity p, Vec3d at) {
        Wonder e = Wonder.make(p.getServerWorld(), Wonder.Kind.STRANGER, at, face(at, p.getPos()), 0, p);
        e.mind = x -> {
        };
        return e;
    }

    private static float face(Vec3d from, Vec3d to) {
        return (float) Math.toDegrees(MathHelper.atan2(-(to.x - from.x), to.z - from.z));
    }

    /** Чи махає йому: порожня рука й погляд на нього. */
    private static boolean waves(ServerPlayerEntity p, Wonder he) {
        Vec3d to = he.getPos().add(0, 1.3, 0).subtract(p.getEyePos());
        return p.handSwinging && p.handSwingTicks < 3 && to.length() < 18 && to.normalize().dotProduct(p.getRotationVector()) > 0.93;
    }

    private static boolean run(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        r.t++;
        if (p.isRemoved() || !p.isAlive() || p.isSleeping()) return false;
        ServerWorld w = p.getServerWorld();
        if (r.he != null && r.he.getWorld() != w || w.getRegistryKey() != World.OVERWORLD) return false;
        if (r.waved >= 0) return farewell(r, d);
        if (!r.inside) {
            r.he.refreshPositionAndAngles(r.he.getX(), r.he.getY(), r.he.getZ(), face(r.he.getPos(), p.getPos()), 0);
            double far = p.getPos().distanceTo(r.glass);
            if (waves(p, r.he)) {
                greet(r);
                return true;
            }
            if (r.t == 50) ShadowLogic.say(p, "stranger");
            if (r.t < WAITS && far < 26) return true;
            r.inside = true; // не дочекався
            r.he.discard();
            r.he = null;
            r.quiet = 160 + w.random.nextInt(260);
            ShadowLogic.sound(p, SoundEvents.BLOCK_WOODEN_DOOR_OPEN, 0.6f);
            return true;
        }
        if (hour(w) < 12800 || hour(w) > 23600) return false; // світає: пішов
        if (r.quiet > 0) {
            if (--r.quiet == 0) ShadowLogic.say(p, "stranger_in");
            return true;
        }
        return follow(r, d, w);
    }

    private static boolean follow(Run r, ShadowData d, ServerWorld w) {
        ServerPlayerEntity p = r.p;
        r.follows++;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        if (r.he == null) {
            Vec3d at = Skills.ground(w, p.getPos().subtract(look.multiply(r.far)).add(0, 1.4, 0));
            if (Math.abs(at.y - p.getY()) > 4 || !w.isSpaceEmpty(ModEntities.WONDER.getDimensions().getBoxAt(at).expand(-0.1, 0, -0.1))) return true;
            r.he = figure(p, at);
            r.he.stage(1);
        }
        Vec3d to = r.he.getPos().add(0, 1.4, 0).subtract(p.getEyePos());
        boolean seen = to.normalize().dotProduct(p.getRotationVector()) > 0.5 && see(p, r.he);
        if (seen) {
            r.seen++;
            if (waves(p, r.he)) {
                greet(r);
                return true;
            }
            if (r.seen % 120 == 60) ShadowLogic.say(p, "stranger_wave");
            return true;
        }
        r.seen = 0;
        Vec3d at = r.he.getPos(), way = p.getPos().subtract(at).multiply(1, 0, 1);
        r.far = way.length();
        if (r.far > 24) { // загубив: знову десь позаду
            r.he.discard();
            r.he = null;
            r.far = BEHIND;
            return true;
        }
        if (r.far > 1.25) {
            Vec3d next = at.add(way.normalize().multiply(p.isSprinting() ? 0.16 : 0.085)), g = Skills.ground(w, next.add(0, 1.2, 0));
            r.he.refreshPositionAndAngles(next.x, Math.abs(g.y - at.y) < 2.2 ? g.y : p.getY(), next.z, face(next, p.getPos()), 0);
            int beat = (int) MathHelper.clamp(r.far * 4.5, 10, 50);
            if (r.follows % beat == 0) ShadowLogic.sound(p, ModSounds.HEARTBEAT, 1);
            return true;
        }
        // Дійшов
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0, false, false, false));
        ServerPlayNetworking.send(p, new Net.Dive(12));
        ShadowLogic.sound(p, ModSounds.WHISPER, 0.5f);
        ShadowLogic.sound(p, ModSounds.GIGGLE, 0.6f);
        Data a = p.getAttachedOrCreate(type);
        if (a.taken.isEmpty()) { // бере щось із рюкзака, не з рук; уранці поверне
            java.util.List<Integer> full = new java.util.ArrayList<>();
            for (int slot = 9; slot < 36; slot++) if (!p.getInventory().getStack(slot).isEmpty()) full.add(slot);
            if (!full.isEmpty()) a.taken = p.getInventory().removeStack(full.get(w.random.nextInt(full.size())));
        }
        p.setAttached(type, a);
        ShadowLogic.say(p, a.taken.isEmpty() ? "stranger_empty" : "stranger_took", a.taken.toHoverableText());
        Lore.say(p, Lore.Line.STRANGER);
        Lore.open(p, Lore.Page.STRANGER);
        return false;
    }

    private static boolean see(ServerPlayerEntity p, Wonder he) {
        return p.getWorld().raycast(new net.minecraft.world.RaycastContext(p.getEyePos(), he.getPos().add(0, 1.4, 0), net.minecraft.world.RaycastContext.ShapeType.VISUAL, net.minecraft.world.RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private static void greet(Run r) {
        r.waved = 0;
        r.he.what(r.he.what() + 1);
        ShadowLogic.sound(r.he, ModSounds.CHIME, 0.8f);
        Path.done(r.p, r.inside ? Path.STRANGER_IN : Path.STRANGER);
        Lore.open(r.p, Lore.Page.STRANGER);
    }

    private static boolean farewell(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        r.waved++;
        r.he.refreshPositionAndAngles(r.he.getX(), r.he.getY(), r.he.getZ(), face(r.he.getPos(), p.getPos()), 0);
        if (r.waved == 44) {
            r.he.stage(3);
            Item[] gifts = {Items.AMETHYST_SHARD, Items.GOLDEN_APPLE, Items.ECHO_SHARD, Items.EXPERIENCE_BOTTLE, Items.MUSIC_DISC_WARD, Items.NAME_TAG};
            ItemStack s = p.getRandom().nextInt(3) == 0 ? new ItemStack(gifts[p.getRandom().nextInt(gifts.length)]) : new ItemStack(ModItems.ESSENCE, 2 + p.getRandom().nextInt(3));
            Vec3d at = r.inside ? r.he.getPos().add(0, 1, 0) : r.glass.add(p.getPos().subtract(r.glass).multiply(1, 0, 1).normalize().multiply(0.9));
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(p.getServerWorld(), at.x, at.y, at.z, s);
            e.setVelocity(p.getPos().subtract(at).multiply(0.06).add(0, 0.12, 0));
            p.getServerWorld().spawnEntity(e);
            ShadowLogic.say(p, "stranger_bye");
            ShadowLogic.task(p, "stranger", r.inside ? 0.09f : 0.06f);
            Lore.say(p, Lore.Line.STRANGER);
        }
        return r.waved < 74;
    }

    /** Уранці взяте лежить удома в кишені: гостинець згори. */
    private static void back(ServerPlayerEntity p) {
        Data a = p.getAttached(type);
        if (a == null || a.taken.isEmpty()) return;
        ItemStack s = a.taken;
        a.taken = ItemStack.EMPTY;
        p.setAttached(type, a);
        Text name = s.toHoverableText();
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        ItemStack more = new ItemStack(ModItems.ESSENCE);
        if (!p.getInventory().insertStack(more)) p.dropItem(more, false);
        ShadowLogic.say(p, "stranger_back", name);
    }

    /** Для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? "none" : (r.inside ? "follows " + String.format(java.util.Locale.ROOT, "%.1f", r.far) + " quiet " + r.quiet : "window") + (r.waved >= 0 ? " waved" : "") + " t" + r.t;
    }

    /** Для перевірки: чекати вже досить. */
    public static void hurry(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        if (r == null) return;
        if (!r.inside) r.t = WAITS;
        else if (r.quiet > 2) r.quiet = 2;
    }

    public static Wonder who(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.he;
    }
}
