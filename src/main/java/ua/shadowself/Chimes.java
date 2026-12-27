package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Дзвінкі ліхтарі. Кожна крапля світла на пасмі має свій голос: що довше пасмо, то він нижчий.
 * Награй щось на різних, замовкни - і Безодня повторить мелодію, тільки глибше.
 */
public final class Chimes {
    /** Півтони пентатоніки: хай як вдариш, усе звучить у лад. */
    private static final int[] SCALE = {12, 9, 7, 4, 2, 0, -3, -5, -8, -10, -12};

    private record Note(BlockPos at, int step, int when) {
    }

    private static final Map<UUID, List<Note>> SONGS = new HashMap<>();
    private static AttachmentType<Long> day;

    private Chimes() {
    }

    static void init() {
        day = AttachmentRegistry.create(ShadowSelf.id("chimes"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    static void clear() {
        SONGS.clear();
    }

    /** Яку ноту має ліхтар: лічить пасма над ним. */
    public static int step(World w, BlockPos at) {
        int n = 0;
        while (n < SCALE.length - 1 && w.getBlockState(at.up(n + 1)).isOf(AbyssBlocks.STRAND)) n++;
        return n;
    }

    private static void sound(ServerWorld w, BlockPos at, int step, float loud, float shift) {
        w.playSound(null, at.getX() + 0.5, at.getY() + 0.4, at.getZ() + 0.5, ModSounds.CHIME, SoundCategory.RECORDS, loud, (float) Math.pow(2, SCALE[step] / 12.0) * shift);
        w.spawnParticles(ModParticles.SPARK, at.getX() + 0.5, at.getY() + 0.35, at.getZ() + 0.5, 9, 0.16, 0.12, 0.16, 0.05);
        w.spawnParticles(ModParticles.DROP, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 3, 0.08, 0.02, 0.08, 0.02);
    }

    /** Хтось торкнувся ліхтаря рукою, зброєю чи стрілою. */
    static void ring(ServerWorld w, BlockPos at, Entity by) {
        int step = step(w, at);
        sound(w, at, step, 1.6f, 1);
        if (!(by instanceof ServerPlayerEntity p)) return;
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, Vec3d.ofCenter(at).add(0, -0.25, 0), 0.5f, 1, 12));
        List<Note> song = SONGS.computeIfAbsent(p.getUuid(), k -> new ArrayList<>());
        if (!song.isEmpty() && p.age - song.get(song.size() - 1).when > 70) song.clear();
        song.add(new Note(at.toImmutable(), step, p.age));
        Lost.heard(p, at, step);
        int mine = song.size();
        // Мовчанка після останньої ноти: якщо награно досить, відгукується
        ShadowTasks.run(t -> {
            if (song.size() != mine || p.isRemoved()) return false;
            if (t < 34) return true;
            answer(p, w, song);
            return false;
        });
    }

    private static void answer(ServerPlayerEntity p, ServerWorld w, List<Note> song) {
        List<Note> all = List.copyOf(song);
        song.clear();
        if (all.size() < 6 || all.stream().mapToInt(Note::step).distinct().count() < 3 || w.getRegistryKey() != Abyss.WORLD) return;
        int first = all.get(0).when, long_ = all.get(all.size() - 1).when - first;
        ShadowLogic.sound(p, ModSounds.HUM, 0.7f);
        ShadowTasks.run(t -> {
            for (Note n : all) if (n.when - first == t && w.getBlockState(n.at).isOf(AbyssBlocks.LAMP)) {
                sound(w, n.at, n.step, 1.1f, 0.5f);
                w.spawnParticles(ModParticles.RISE, n.at.getX() + 0.5, n.at.getY() + 0.5, n.at.getZ() + 0.5, 6, 0.12, 0.3, 0.12, 0.02);
            }
            if (t < long_ + 16) return true;
            if (!p.isRemoved()) thank(p, w, all);
            return false;
        });
    }

    private static void thank(ServerPlayerEntity p, ServerWorld w, List<Note> all) {
        Path.done(p, Path.CHIME);
        Lore.say(p, Lore.Line.CHIME);
        long now = Rifts.day(p.getServer().getOverworld());
        Long last = p.getAttached(day);
        if (last != null && last >= now) return;
        p.setAttached(day, now);
        ShadowLogic.addXp(p, ShadowData.get(p), 40 + 5 * MathHelper.clamp(all.size(), 6, 16));
        BlockPos at = all.get(all.size() - 1).at;
        net.minecraft.block.Block.dropStack(w, at.down(), new ItemStack(ModItems.ESSENCE, 1 + p.getRandom().nextInt(2)));
        ShadowLogic.sound(p, ModSounds.SOUL, 1.2f);
    }
}
