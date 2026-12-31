package ua.shadowself;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

/** Коли й де відкриваються розломи тіні: раз на ніч, неподалік від того, чия тінь уже підросла. */
public final class Rifts {
    private Rifts() {
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (d.rift != null && d.rift.isRemoved()) d.rift = null;
        if (p.age % 20 != 0 || d.rift != null || d.level < ShadowData.LV_RIFT || p.isCreative() || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || !night(w) || d.riftDay == day(w) || Stalker.near(p)) return;
        float often = Rules.part(w, Rules.Rule.RIFTS);
        if (often < 1 && AbyssLand.rnd((int) day(w), 71, p.getUuid().hashCode()) >= often) return; // цієї ночі тихо
        if (p.getRandom().nextInt(45) != 0) return; // у середньому за хвилину після настання темряви
        Vec3d at = place(p, w);
        if (at != null) open(p, d, at, false);
    }

    static boolean night(ServerWorld w) {
        long t = w.getTimeOfDay() % 24000;
        return t > 13200 && t < 22200;
    }

    static long day(ServerWorld w) {
        return w.getTimeOfDay() / 24000;
    }

    private static Vec3d place(ServerPlayerEntity p, ServerWorld w) {
        for (int i = 0; i < 24; i++) {
            double a = p.getRandom().nextDouble() * Math.PI * 2, r = 22 + p.getRandom().nextDouble() * 22;
            BlockPos at = BlockPos.ofFloored(p.getX() + Math.cos(a) * r, p.getY(), p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(at.getX() >> 4, at.getZ() >> 4) || !w.getWorldBorder().contains(at)) continue;
            BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at);
            if (Math.abs(top.getY() - p.getY()) > 20 || !w.getFluidState(top.down()).isEmpty() || !w.getFluidState(top).isEmpty()) continue;
            if (!w.isAir(top.up()) || !w.isAir(top.up(2))) continue;
            return Vec3d.ofBottomCenter(top);
        }
        return null;
    }

    static RiftEntity open(ServerPlayerEntity p, ShadowData d, Vec3d at, boolean called) {
        RiftEntity r = RiftEntity.tear(p, d, at, called);
        d.rift = r;
        p.sendMessage(Text.translatable(called ? "msg.shadowself.rift_called" : "msg.shadowself.rift_open", Math.round(Math.sqrt(p.squaredDistanceTo(at)))).withColor(ShadowSelf.TEAL), false);
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.RIFT, net.minecraft.sound.SoundCategory.HOSTILE, 0.8f, 0.8f);
        return r;
    }

    /** Печатка кличе самого Володаря. */
    public static boolean summon(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (Abyss.within(p)) {
            ShadowLogic.say(p, "abyss_no_rift");
            return false;
        }
        if (d.level < ShadowData.LV_DEEP) {
            ShadowLogic.say(p, "locked", ShadowData.LV_DEEP);
            return false;
        }
        if (d.rift != null && !d.rift.isRemoved() || d.fighting() || d.dueling()) {
            ShadowLogic.say(p, "rift_already");
            return false;
        }
        if (p.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            ShadowLogic.say(p, "rebel_peaceful");
            return false;
        }
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 9; i++) { // просто перед гравцем, а як там стіна - трохи вбік
            float turn = (i + 1) / 2 * 40 * (i % 2 == 0 ? 1 : -1);
            Vec3d at = Skills.ground(w, p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + turn).multiply(9)));
            if (Math.abs(at.y - p.getY()) > 6 || !w.isSpaceEmpty(new net.minecraft.util.math.Box(at.x - 1.2, at.y + 0.1, at.z - 1.2, at.x + 1.2, at.y + 5, at.z + 1.2))) continue;
            for (ShadowEntity s : d.shadows) if (s.mode == ShadowEntity.Mode.SCOUT) s.mode = ShadowEntity.Mode.RETURN;
            d.lord = RiftLord.rise(p, at);
            p.sendMessage(Text.translatable("msg.shadowself.lord_start").withColor(ShadowSelf.TEAL), false);
            Lore.say(p, Lore.Line.VERES_START);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.DARKNESS, 70, 0, false, false));
            return true;
        }
        ShadowLogic.say(p, "no_space");
        return false;
    }

    /** Осколок розлому відкриває його просто зараз. */
    public static boolean call(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        if (Abyss.within(p)) {
            ShadowLogic.say(p, "abyss_no_rift");
            return false;
        }
        if (d.level < ShadowData.LV_RIFT) {
            ShadowLogic.say(p, "locked", ShadowData.LV_RIFT);
            return false;
        }
        if (d.rift != null && !d.rift.isRemoved() || d.fighting() || d.dueling()) {
            ShadowLogic.say(p, "rift_already");
            return false;
        }
        if (p.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            ShadowLogic.say(p, "rebel_peaceful");
            return false;
        }
        Vec3d dir = Vec3d.fromPolar(0, p.getYaw());
        for (double far : new double[]{8, 6, 10, 4}) {
            Vec3d at = Skills.ground(p.getServerWorld(), p.getPos().add(dir.multiply(far)));
            if (Math.abs(at.y - p.getY()) > 5 || !p.getServerWorld().getBlockState(BlockPos.ofFloored(at).up()).getCollisionShape(p.getServerWorld(), BlockPos.ofFloored(at).up()).isEmpty()) continue;
            open(p, d, at, true);
            return true;
        }
        ShadowLogic.say(p, "no_space");
        return false;
    }
}
