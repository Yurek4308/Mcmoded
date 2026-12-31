package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillageGossipType;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Хто під ліжком. Уночі маля стоїть коло ліжка й боїться лягати. Присядь і зазирни вниз: там справді хтось є, і щоразу інший.
 */
public final class UnderBed {
    /** Маленьке страховисько, що саме боїться; твоя ж тінь; рука; злодюжка згублених речей. */
    public static final int CUB = 0, YOU = 1, HAND = 2, THIEF = 3;
    private static final int[] REACH = {30, 30, 22, 26};

    private static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("night", -1L).forGetter(d -> d.night), Codec.INT.optionalFieldOf("met", 0).forGetter(d -> d.met)).apply(i, Data::new));
        long night;
        int met;

        Data(long night, int met) {
            this.night = night;
            this.met = met;
        }
    }

    private static final class Run {
        ServerPlayerEntity p;
        VillagerEntity kid;
        BlockPos bed;
        Vec3d stand, out;
        Wonder who;
        int kind, t, looks, open = -1;
    }

    private static AttachmentType<Data> type;
    private static final Map<UUID, Run> ON = new HashMap<>();

    private UnderBed() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("under_bed"), b -> b.persistent(Data.CODEC).initializer(() -> new Data(-1, 0)).copyOnDeath());
    }

    static void clear() {
        ON.clear();
    }

    private static boolean late(ServerWorld w) {
        long t = Math.floorMod(w.getTimeOfDay(), 24000L);
        return t > 12600 && t < 22600;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Run r = ON.get(p.getUuid());
        if (r != null) {
            if (!run(r, d)) {
                if (r.who != null) r.who.discard();
                ON.remove(p.getUuid());
            }
            return;
        }
        if (p.age % 60 != 21 || p.getWorld().getRegistryKey() != World.OVERWORLD || !late(p.getServerWorld())) return;
        Data a = p.getAttachedOrCreate(type);
        long night = p.getServerWorld().getTimeOfDay() / 24000;
        if (a.night >= night || !Wonder.may(p) || Nerve.of(p) == 0 || Nerve.of(p) < 100 && p.getRandom().nextInt(3) != 0) return;
        for (VillagerEntity v : p.getServerWorld().getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(16, 6, 16), e -> e.isBaby() && e.isAlive())) {
            if (Math.floorMod(v.getUuid().hashCode() + night * 7, 5) > 2) continue; // цьому сьогодні не страшно
            BlockPos bed = bed(v);
            if (bed == null) continue;
            int kind = (int) Math.floorMod(night + v.getUuid().getMostSignificantBits(), 4);
            for (int i = 0; i < 4 && (a.met >> kind & 1) != 0 && a.met != 15; i++) kind = (kind + 1) % 4; // спершу ті, кого ще не бачив
            if (!begin(p, v, bed, kind)) continue;
            a.night = night;
            p.setAttached(type, a);
            return;
        }
    }

    private static BlockPos bed(VillagerEntity v) {
        World w = v.getWorld();
        BlockPos home = v.getBrain().getOptionalRegisteredMemory(MemoryModuleType.HOME).filter(g -> g.dimension() == w.getRegistryKey()).map(net.minecraft.util.math.GlobalPos::pos).orElse(null);
        if (home != null && home.isWithinDistance(v.getPos(), 12) && w.getBlockState(home).getBlock() instanceof BedBlock) return home;
        BlockPos best = null;
        for (BlockPos b : BlockPos.iterateOutwards(v.getBlockPos(), 8, 2, 8)) if (w.getBlockState(b).getBlock() instanceof BedBlock) {
            best = b.toImmutable();
            break;
        }
        return best;
    }

    public static boolean begin(ServerPlayerEntity p, VillagerEntity kid, BlockPos bed, int kind) {
        ServerWorld w = p.getServerWorld();
        BlockState s = w.getBlockState(bed);
        if (!(s.getBlock() instanceof BedBlock) || ON.containsKey(p.getUuid())) return false;
        if (s.get(BedBlock.PART) == BedPart.HEAD) bed = bed.offset(s.get(BedBlock.FACING).getOpposite());
        Vec3d way = Vec3d.of(s.get(BedBlock.FACING).getVector()), mid = Vec3d.ofBottomCenter(bed).add(way.multiply(0.5));
        Run r = new Run();
        for (int side = 1; side >= -1 && r.stand == null; side -= 2) for (double f = 0.4; f >= -0.8 && r.stand == null; f -= 0.6) { // з якого боку є де стати
            Vec3d at = mid.add(new Vec3d(-way.z, 0, way.x).multiply(1.75 * side)).add(way.multiply(f));
            BlockPos b = BlockPos.ofFloored(at);
            if (!w.getBlockState(b).getCollisionShape(w, b).isEmpty() || !w.getBlockState(b.up()).getCollisionShape(w, b.up()).isEmpty() || w.getBlockState(b.down()).getCollisionShape(w, b.down()).isEmpty()) continue;
            r.stand = new Vec3d(at.x, bed.getY(), at.z);
            r.out = mid.add(new Vec3d(-way.z, 0, way.x).multiply(1.05 * side));
        }
        if (r.stand == null) return false;
        r.p = p;
        r.kid = kid;
        r.bed = bed.toImmutable();
        r.kind = kind;
        Vec3d to = r.stand.subtract(mid);
        r.who = Wonder.make(w, Wonder.Kind.UNDER, new Vec3d(mid.x + to.x * 0.12, bed.getY() + 0.02, mid.z + to.z * 0.12), (float) Math.toDegrees(MathHelper.atan2(-to.x, to.z)), kind, p);
        r.who.mind = e -> {
        };
        ON.put(p.getUuid(), r);
        return true;
    }

    private static boolean run(Run r, ShadowData d) {
        ServerPlayerEntity p = r.p;
        VillagerEntity v = r.kid;
        ServerWorld w = p.getServerWorld();
        r.t++;
        if (p.isRemoved() || !p.isAlive() || v.isRemoved() || !v.isAlive() || v.getWorld() != w || p.squaredDistanceTo(v) > 40 * 40 || !(w.getBlockState(r.bed).getBlock() instanceof BedBlock)) return false;
        if (r.open < 0 && (!late(w) || r.t > 20 * 400)) return false;
        if (v.isSleeping()) v.wakeUp();
        Vec3d bed = r.who.getPos();
        if (r.open < 0) {
            keep(v, r.stand, bed);
            if (r.t % 70 == 30) {
                w.sendEntityStatus(v, (byte) 42);
                if (v.isOnGround()) v.setVelocity(0, 0.18, 0);
                v.playSound(SoundEvents.ENTITY_VILLAGER_NO, 0.7f, 1.6f);
            }
            if (r.t % 260 == 40 && p.squaredDistanceTo(v) < 100) ShadowLogic.speak(p, "kid." + (r.t / 260) % 4, 0xFFD9A0);
            if (r.t % 90 == 60) w.playSound(null, bed.x, bed.y, bed.z, ModSounds.WHISPER, net.minecraft.sound.SoundCategory.NEUTRAL, 0.4f, 1.3f);
            // Зазирнути: присісти поруч і глянути вниз на ліжко
            Vec3d see = bed.add(0, 0.2, 0).subtract(p.getEyePos());
            boolean looks = p.isSneaking() && see.length() < 3.4 && see.normalize().dotProduct(p.getRotationVector()) > 0.8;
            r.looks = looks ? r.looks + 1 : 0;
            if (r.looks == 14) open(r, d);
            return true;
        }
        r.open++;
        return switch (r.kind) {
            case CUB -> cub(r, w, v);
            case YOU -> you(r, w, v);
            case HAND -> hand(r, w, v);
            default -> thief(r, w, v);
        };
    }

    /** Стоїть, де поставили, і дивиться, куди сказано. */
    private static void keep(VillagerEntity v, Vec3d at, Vec3d look) {
        if (v.squaredDistanceTo(at) > 0.6) v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(at, 0.6f, 0));
        else {
            v.getBrain().forget(MemoryModuleType.WALK_TARGET);
            v.getNavigation().stop();
        }
        v.getLookControl().lookAt(look.x, look.y + 0.2, look.z, 40, 40);
    }

    private static void open(Run r, ShadowData d) {
        r.open = 0;
        r.who.stage(1);
        ServerPlayerEntity p = r.p;
        ShadowLogic.sound(r.who, r.kind == HAND ? ModSounds.HEARTBEAT : ModSounds.GIGGLE, r.kind == HAND ? 0.6f : 1.5f);
        ShadowLogic.speak(p, "under." + r.kind, r.kind == YOU ? 0 : 0xCDBBE8);
        Data a = p.getAttachedOrCreate(type);
        a.met |= 1 << r.kind;
        p.setAttached(type, a);
        Path.done(p, Path.UNDER);
        if (a.met == 15) Path.done(p, Path.ALL_UNDER);
        Lore.open(p, Lore.Page.UNDER);
    }

    /** Виповзає з-під ліжка: до REACH тіків. */
    private static void crawl(Run r, Vec3d to) {
        Vec3d from = r.who.getPos();
        double k = Math.min(1, 1.0 / Math.max(1, REACH[r.kind] - r.open));
        r.who.setPosition(from.lerp(to, k));
    }

    private static boolean cub(Run r, ServerWorld w, VillagerEntity v) {
        int t = r.open;
        if (t < REACH[CUB]) {
            crawl(r, r.out);
            keep(v, r.stand.add(r.stand.subtract(r.out).multiply(0.4)), r.who.getPos());
            return true;
        }
        if (t == 40) ShadowLogic.speak(r.p, "cub", 0xCDBBE8);
        if (t == 64) {
            v.playSound(SoundEvents.ENTITY_VILLAGER_CELEBRATE, 0.8f, 1.7f);
            r.who.stage(2); // танцює
            w.sendEntityStatus(v, (byte) 12);
        }
        keep(v, r.stand, r.who.getPos());
        if (t > 64 && t < 190) {
            if (t % 14 == 0 && v.isOnGround()) v.setVelocity(0, 0.28, 0);
            if (t % 20 == 0) w.spawnParticles(net.minecraft.particle.ParticleTypes.NOTE, v.getX(), v.getY() + 1.2, v.getZ(), 0, w.random.nextDouble(), 0, 0, 1);
            if (t % 40 == 0) w.playSound(null, v.getBlockPos(), ModSounds.GIGGLE, net.minecraft.sound.SoundCategory.NEUTRAL, 0.8f, 1.5f);
        }
        if (t == 190) r.who.stage(3);
        if (t < 216) return true;
        reward(r, w, 14, new ItemStack(w.random.nextBoolean() ? Items.POPPY : Items.COOKIE, 1), new ItemStack(ModItems.ESSENCE, 2));
        return false;
    }

    private static boolean you(Run r, ServerWorld w, VillagerEntity v) {
        int t = r.open;
        keep(v, r.stand, r.who.getPos());
        if (t < REACH[YOU]) crawl(r, r.out);
        if (t == 34) ShadowLogic.speak(r.p, "you", 0);
        if (t == 80) {
            r.who.stage(2);
            v.playSound(SoundEvents.ENTITY_VILLAGER_YES, 0.8f, 1.6f);
        }
        if (t == 140) r.who.stage(3);
        if (t < 166) return true;
        reward(r, w, 10, new ItemStack(ModItems.ESSENCE, 3));
        ShadowData d = ShadowData.get(r.p);
        d.energy = d.maxEnergy();
        return false;
    }

    private static boolean hand(Run r, ServerWorld w, VillagerEntity v) {
        int t = r.open;
        keep(v, r.stand.add(r.stand.subtract(r.out).multiply(0.8)), r.who.getPos());
        if (t == 14) {
            r.who.stage(2); // хапає
            ShadowLogic.sound(r.p, ModSounds.BIND, 0.7f);
            r.p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 30, 6, false, false, false));
            v.playSound(SoundEvents.ENTITY_VILLAGER_HURT, 1, 1.6f);
        }
        if (t < 34) return true;
        if (r.p.getServer().getWorld(Abyss.WORLD) == null || r.p.squaredDistanceTo(r.who) > 36) {
            reward(r, w, 8, new ItemStack(ModItems.ESSENCE, 2));
            return false;
        }
        r.who.stage(3);
        Dreams.visit(r.p, v);
        return false;
    }

    private static boolean thief(Run r, ServerWorld w, VillagerEntity v) {
        int t = r.open;
        keep(v, r.stand, r.who.getPos());
        if (t < REACH[THIEF]) crawl(r, r.out);
        if (t == 40) {
            r.who.stage(2);
            Item[] lost = {Items.LEATHER_BOOTS, Items.GOLD_NUGGET, Items.SLIME_BALL, Items.COOKIE, Items.EMERALD, Items.STICK, Items.STRING, Items.IRON_NUGGET, Items.PAPER, Items.CLOCK, Items.AMETHYST_SHARD, Items.BONE, Items.HONEYCOMB, Items.LEAD};
            int n = 5 + w.random.nextInt(3);
            for (int i = 0; i < n; i++) {
                net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(w, r.who.getX(), r.who.getY() + 0.3, r.who.getZ(), new ItemStack(lost[w.random.nextInt(lost.length)]));
                e.setVelocity((w.random.nextDouble() - 0.5) * 0.24, 0.26, (w.random.nextDouble() - 0.5) * 0.24);
                w.spawnEntity(e);
            }
            w.playSound(null, r.who.getBlockPos(), ModSounds.POP, net.minecraft.sound.SoundCategory.NEUTRAL, 1, 1.2f);
        }
        if (t > 62) { // дременув
            Vec3d away = r.out.subtract(r.p.getPos()).multiply(1, 0, 1);
            away = away.lengthSquared() < 0.01 ? new Vec3d(1, 0, 0) : away.normalize();
            r.who.setPosition(r.who.getPos().add(away.multiply(0.2)));
        }
        if (t == 74) r.who.stage(3);
        if (t < 98) return true;
        reward(r, w, 10);
        return false;
    }

    private static void reward(Run r, ServerWorld w, int love, ItemStack... all) {
        ServerPlayerEntity p = r.p;
        for (ItemStack s : all) if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        for (VillagerEntity o : w.getEntitiesByClass(VillagerEntity.class, r.kid.getBoundingBox().expand(24), e -> !e.isBaby())) o.getGossip().startGossip(p.getUuid(), VillageGossipType.MINOR_POSITIVE, love);
        w.sendEntityStatus(r.kid, (byte) 14);
        ShadowLogic.say(p, "kid_sleeps");
        ShadowLogic.task(p, "under", 0.09f);
        Lore.say(p, Lore.Line.UNDER);
    }

    /** Для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? "none" : r.kind + (r.open < 0 ? " waits" : " open " + r.open);
    }

    public static Wonder who(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.who;
    }
}
