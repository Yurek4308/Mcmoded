package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.List;

/** Дно: купол під пристанню, вісім стовпів і та, що запалила перше світло. */
public final class Depths {
    /** Мітка спалаху в пакеті спогадів. */
    public static final int FLASH = 7;
    public static final int PILLARS = 8;
    private static FirstLight she;
    private static final boolean[] GONE = new boolean[PILLARS];

    private Depths() {
    }

    static void clear() {
        she = null;
        java.util.Arrays.fill(GONE, false);
    }

    public static FirstLight she() {
        return she == null || she.isRemoved() ? null : she;
    }

    public static boolean inside(net.minecraft.entity.Entity e) {
        return Abyss.within(e) && e.getY() < AbyssLand.DOME_TOP + 1 && e.getY() > AbyssLand.FLOOR - 4 && Math.hypot(e.getX(), e.getZ()) < AbyssLand.DOME_R + 1;
    }

    /** Гості під куполом. */
    static List<ServerPlayerEntity> guests(ServerWorld w) {
        return w.getPlayers(p -> inside(p) && !p.isSpectator() && p.isAlive());
    }

    /** Велике озеро відпускає вниз. */
    static void sink(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        if (w.getDifficulty() == Difficulty.PEACEFUL) {
            ShadowLogic.say(p, "memory_peaceful");
            Abyss.get(p).busyUntil = w.getTime() + 60;
            return;
        }
        Abyss.dive(p, () -> {
            p.teleport(w, 0.5, AbyssLand.FLOOR + 14, 26.5, 180, 14);
            p.setVelocity(Vec3d.ZERO);
            Abyss.Data a = Abyss.get(p);
            a.safe = new Vec3d(0.5, AbyssLand.FLOOR, 26.5);
            a.safeYaw = 180;
            a.falling = true;
            a.floor = AbyssLand.FLOOR;
            settle(w, a.bottom > 0);
        });
    }

    /** Вона вже там; якщо ні - сідає посередині зі своєю свічкою. */
    private static void settle(ServerWorld w, boolean known) {
        if (she() != null) return;
        raise(w);
        FirstLight s = new FirstLight(ModEntities.FIRST, w);
        s.refreshPositionAndAngles(0.5, AbyssLand.FLOOR + 0.1, 0.5, 0, 0);
        s.setHealth(s.getMaxHealth());
        s.phase(known ? 4 : 0);
        w.spawnEntity(s);
        she = s;
    }

    /** Під куполом нікого: усе повертається на місця. */
    static void reset(ServerWorld w) {
        if (she != null) she.discard();
        she = null;
        raise(w);
    }

    // ---- Стовпи ----

    public static Vec3d pillar(int i) {
        double a = Math.toRadians(22.5 + i * 45);
        return new Vec3d(Math.round(Math.cos(a) * 20) + 0.5, AbyssLand.FLOOR, Math.round(Math.sin(a) * 20) + 0.5);
    }

    public static boolean stands(int i) {
        return !GONE[i];
    }

    /** Розтоплює стовп, найближчий до цієї точки. */
    static void melt(ServerWorld w, Vec3d near) {
        int best = -1;
        for (int i = 0; i < PILLARS; i++) if (!GONE[i] && (best < 0 || pillar(i).squaredDistanceTo(near) < pillar(best).squaredDistanceTo(near))) best = i;
        if (best >= 0) drip(w, best);
    }

    static void meltAll(ServerWorld w) {
        for (int i = 0; i < PILLARS; i++) if (!GONE[i]) drip(w, i);
    }

    private static void drip(ServerWorld w, int i) {
        GONE[i] = true;
        Vec3d c = pillar(i);
        w.playSound(null, c.x, c.y + 2, c.z, SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.BLOCKS, 1.4f, 0.6f);
        ShadowTasks.run(t -> { // згори донизу, ряд за рядом
            int y = AbyssLand.FLOOR + 17 - t;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                BlockPos at = BlockPos.ofFloored(c.x + x, y, c.z + z);
                if (w.getBlockState(at).isAir()) continue;
                if (GONE[i]) w.setBlockState(at, Blocks.AIR.getDefaultState(), 2);
                if ((x + z) % 2 == 0) w.spawnParticles(ModParticles.SPARK, at.getX() + 0.5, y + 0.5, at.getZ() + 0.5, 3, 0.4, 0.4, 0.4, 0.03);
            }
            return y > AbyssLand.FLOOR;
        });
    }

    /** Стовпи знову цілі: такі, як на кресленні. */
    static void raise(ServerWorld w) {
        java.util.Arrays.fill(GONE, false);
        for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) AbyssWorks.build(cx, cz, (x, y, z, m) -> {
            if (y < AbyssLand.FLOOR || y > AbyssLand.FLOOR + 18 || Math.hypot(x, z) > 25) return;
            BlockState s = AbyssGenerator.state(m);
            BlockPos at = new BlockPos(x, y, z);
            if (w.getBlockState(at) != s) w.setBlockState(at, s, 2);
        });
    }

    // ---- Кінець ----

    static void reward(ServerPlayerEntity p) {
        Abyss.Data a = Abyss.get(p);
        ShadowData d = ShadowData.get(p);
        boolean first = a.bottom == 0;
        a.bottom++;
        Abyss.send(p);
        d.energy = d.maxEnergy();
        List<ItemStack> gifts = new ArrayList<>();
        gifts.add(new ItemStack(ModItems.DARK_MATTER, first ? 8 : 3));
        gifts.add(new ItemStack(ModItems.CORE, first ? 9 : 4));
        if (first) gifts.add(new ItemStack(AbyssBlocks.FIRST_LAMP));
        for (ItemStack s : gifts) if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(12, 90, 30));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable(first ? "bottom.shadowself.gift" : "memory.shadowself.again").withColor(0xE8D9B0)));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.translatable("bottom.shadowself.done").withColor(0xFFE9B0)));
        p.getWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 0.9f);
        Lore.open(p, Lore.Page.FIRST);
        if (first) {
            p.sendMessage(Text.translatable("msg.shadowself.first_won").withColor(0xFFE9B0), false);
            Path.done(p, Path.FIRST);
        }
    }
}
