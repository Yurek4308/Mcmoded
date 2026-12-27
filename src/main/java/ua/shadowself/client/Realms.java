package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssRealm;
import ua.shadowself.ModParticles;

import java.util.Map;

/** Чотири краї на екрані: барва землі й листя, далечінь, а в повітрі сніжинки, пелюстки чи попіл. */
final class Realms {
    private static float[] now = {1, 0, 0, 0};
    private static final int[] FAR = {AbyssRealm.VIOLET.color(AbyssRealm.FOG), AbyssRealm.VIOLET.color(AbyssRealm.SKY), AbyssRealm.VIOLET.color(AbyssRealm.TOP)};

    private Realms() {
    }

    static void init() {
        Map<Block, Integer> what = Map.ofEntries(Map.entry(AbyssBlocks.TURF, AbyssRealm.TURF), Map.entry(AbyssBlocks.GRASS, AbyssRealm.GRASS), Map.entry(AbyssBlocks.LEAF, AbyssRealm.LEAF), Map.entry(AbyssBlocks.STRAND, AbyssRealm.STRAND),
                Map.entry(AbyssBlocks.STONE, AbyssRealm.STONE), Map.entry(AbyssBlocks.SOIL, AbyssRealm.STONE), Map.entry(AbyssBlocks.VEIN, AbyssRealm.VEIN), Map.entry(AbyssBlocks.LEAF_PALE, AbyssRealm.PALE), Map.entry(AbyssBlocks.LEAF_EMBER, AbyssRealm.EMBER),
                Map.entry(AbyssBlocks.LAMP, AbyssRealm.LAMP));
        what.forEach((b, k) -> {
            // Удома, нагорі, усе лишається фіолетовим: барва краю тримається лише внизу
            ColorProviderRegistry.BLOCK.register((state, view, pos, index) -> pos != null && AbyssSea.here(MinecraftClient.getInstance().world) ? tint(k, pos) : AbyssRealm.VIOLET.color(k), b);
            ColorProviderRegistry.ITEM.register((stack, index) -> 0xFF000000 | AbyssRealm.VIOLET.color(k), b);
        });
    }

    private static final class Spot {
        int x = Integer.MIN_VALUE, z;
        float[] w;
    }

    /** Чанки будують кілька потоків, і кожен питає той самий стовпчик десятки разів поспіль. */
    private static final ThreadLocal<Spot> LAST = ThreadLocal.withInitial(Spot::new);

    private static int tint(int what, BlockPos pos) {
        Spot s = LAST.get();
        if (s.w == null || s.x != pos.getX() || s.z != pos.getZ()) {
            s.x = pos.getX();
            s.z = pos.getZ();
            s.w = AbyssRealm.weights(s.x, s.z);
        }
        return AbyssRealm.mix(what, s.w);
    }

    static void clear() {
        now = new float[]{1, 0, 0, 0};
        paint();
    }

    private static void paint() {
        for (int i = 0; i < 3; i++) FAR[i] = AbyssRealm.mix(AbyssRealm.FOG + i, now);
    }

    /** Колір далечі, неба над обрієм і зеніту - там, де зараз око. */
    static int far() {
        return FAR[0];
    }

    static int sky() {
        return FAR[1];
    }

    static int top() {
        return FAR[2];
    }

    /** Скільки зараз від цього краю. */
    static float part(AbyssRealm r) {
        return now[r.ordinal()];
    }

    static void tick(MinecraftClient client) {
        if (!AbyssSea.here(client.world) || client.player == null) {
            if (now[0] < 1) clear();
            return;
        }
        float[] to = AbyssRealm.weights((float) client.player.getX(), (float) client.player.getZ());
        for (int i = 0; i < to.length; i++) now[i] += (to[i] - now[i]) * 0.04f;
        paint();
        if (client.isPaused()) return;
        ClientWorld w = client.world;
        Random r = w.random;
        Vec3d eye = client.gameRenderer.getCamera().getPos();
        fall(w, r, eye, ModParticles.FLAKE, Options.falls() * 2.2f * part(AbyssRealm.ICE));
        fall(w, r, eye, ModParticles.PETAL, Options.falls() * 1.3f * part(AbyssRealm.BLOOM));
        fall(w, r, eye, ModParticles.CINDER, Options.falls() * 1.8f * part(AbyssRealm.ASH));
        if (r.nextFloat() < Options.falls() * 0.35f * part(AbyssRealm.ASH)) { // іскра з-під землі
            Vec3d at = eye.add((r.nextFloat() - 0.5) * 22, -2 + r.nextFloat() * 3, (r.nextFloat() - 0.5) * 22);
            if (w.getBlockState(BlockPos.ofFloored(at)).isAir()) w.addParticle(ModParticles.SPARK, at.x, at.y, at.z, 0, 0.05, 0);
        }
    }

    private static void fall(ClientWorld w, Random r, Vec3d eye, net.minecraft.particle.ParticleEffect p, float many) {
        int n = MathHelper.floor(many + r.nextFloat());
        for (int i = 0; i < n; i++) {
            Vec3d at = eye.add((r.nextFloat() - 0.5) * 34, r.nextFloat() * 14 - 3, (r.nextFloat() - 0.5) * 34);
            if (w.getBlockState(BlockPos.ofFloored(at)).isAir()) w.addParticle(p, at.x, at.y, at.z, 0, 0, 0);
        }
    }
}
