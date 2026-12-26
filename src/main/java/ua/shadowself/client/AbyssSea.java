package ua.shadowself.client;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.Heightmap;
import org.joml.Matrix4f;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssLand;
import ua.shadowself.ShadowSelf;

import java.util.ArrayList;
import java.util.List;

/** Море Безодні: та сама вода, але чорна й зі світними жилами. З неї вгору падають великі краплі, лишаючи по собі кола. */
final class AbyssSea {
    private static final int MOST = 34, LIFE = 420;

    private static final class Drop {
        final double x, z;
        final float size, speed, seed;
        int age;

        Drop(double x, double z, float size, float speed, float seed) {
            this.x = x;
            this.z = z;
            this.size = size;
            this.speed = speed;
            this.seed = seed;
        }

        /** Спершу висить на поверхні, потім відривається й летить чимдалі швидше. */
        float high(float t) {
            float free = Math.max(0, t - 40);
            return (t < 40 ? size * 0.9f * t / 40 : size * 0.9f) + free * speed * Math.min(1, free / 60);
        }
    }

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final Random RANDOM = Random.create();

    private AbyssSea() {
    }

    static boolean here(ClientWorld w) {
        return w != null && w.getRegistryKey() == Abyss.WORLD;
    }

    /** Нижче моря жива рідина своя, а деінде вода лишається водою, хто б її не малював. */
    static void init() {
        FluidRenderHandler old = FluidRenderHandlerRegistry.INSTANCE.get(Fluids.WATER);
        if (old == null) return;
        FluidRenderHandler mine = new FluidRenderHandler() {
            private Sprite[] dark;

            private boolean deep() {
                return dark != null && here(MinecraftClient.getInstance().world);
            }

            @Override
            public Sprite[] getFluidSprites(BlockRenderView view, BlockPos pos, FluidState state) {
                return deep() ? dark : old.getFluidSprites(view, pos, state);
            }

            @Override
            public int getFluidColor(BlockRenderView view, BlockPos pos, FluidState state) {
                if (!deep() || pos == null) return old.getFluidColor(view, pos, state);
                // Великі розводи, щоб море не складалося з однакових квадратів
                float x = pos.getX() * 0.05f, z = pos.getZ() * 0.05f;
                float a = MathHelper.sin(x + 1.8f * MathHelper.sin(z * 0.8f)), c = MathHelper.sin(z * 1.3f + 2.1f * MathHelper.sin(x * 0.7f)), w = 1 - Math.min(1, Math.abs(a + 0.8f * c));
                int k = MathHelper.clamp((int) (118 + 137 * w * w), 0, 255);
                return k << 16 | (int) (k * 0.93f) << 8 | Math.min(255, k + 14);
            }

            @Override
            public void renderFluid(BlockPos pos, BlockRenderView world, VertexConsumer vertices, net.minecraft.block.BlockState block, FluidState state) {
                if (deep()) FluidRenderHandler.super.renderFluid(pos, world, vertices, block, state);
                else old.renderFluid(pos, world, vertices, block, state);
            }

            @Override
            public void reloadTextures(SpriteAtlasTexture atlas) {
                old.reloadTextures(atlas);
                dark = new Sprite[]{atlas.getSprite(ShadowSelf.id("block/abyss_sea_still")), atlas.getSprite(ShadowSelf.id("block/abyss_sea_flow"))};
            }
        };
        FluidRenderHandlerRegistry.INSTANCE.register(Fluids.WATER, Fluids.FLOWING_WATER, mine);
    }

    static void clear() {
        DROPS.clear();
    }

    static void tick(MinecraftClient client) {
        if (!here(client.world) || client.player == null) {
            DROPS.clear();
            return;
        }
        DROPS.removeIf(d -> ++d.age > LIFE || Math.hypot(d.x - client.player.getX(), d.z - client.player.getZ()) > 130);
        if (DROPS.size() < MOST && RANDOM.nextInt(5) == 0) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = 14 + 90 * Math.sqrt(RANDOM.nextDouble());
            double x = client.player.getX() + Math.cos(a) * r, z = client.player.getZ() + Math.sin(a) * r;
            BlockPos at = BlockPos.ofFloored(x, 0, z);
            // Лише там, де над морем справді порожньо
            if (client.world.isChunkLoaded(at.getX() >> 4, at.getZ() >> 4) && client.world.getTopY(Heightmap.Type.WORLD_SURFACE, at.getX(), at.getZ()) <= AbyssLand.SEA + 1)
                DROPS.add(new Drop(x, z, 0.35f + 1.3f * RANDOM.nextFloat() * RANDOM.nextFloat(), 0.09f + 0.13f * RANDOM.nextFloat(), RANDOM.nextFloat()));
        }
    }

    static void render(WorldRenderContext ctx) {
        if (!here(ctx.world()) || DROPS.isEmpty() || ctx.matrixStack() == null || ctx.consumers() == null) return;
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider buffers = ctx.consumers();
        Vec3d cam = ctx.camera().getPos();
        float delta = ctx.tickCounter().getTickDelta(false), time = ctx.world().getTime() % 100000 + delta;
        for (Drop d : DROPS) {
            float t = d.age + delta, high = d.high(t), end = MathHelper.clamp((LIFE - t) / 60, 0, 1), born = Math.min(1, t / 30), r = d.size * born * (0.4f + 0.6f * end);
            m.push();
            m.translate(d.x - cam.x, AbyssLand.SEA + 0.88 - cam.y, d.z - cam.z);
            ring(m.peek().getPositionMatrix(), buffers.getBuffer(RenderLayer.getLightning()), t - 34, d.size);
            ring(m.peek().getPositionMatrix(), buffers.getBuffer(RenderLayer.getLightning()), t - 62, d.size * 0.8f);
            float stretch = 1 + 0.5f * MathHelper.clamp((t - 40) / 40, 0, 1) + 0.12f * MathHelper.sin(time * 0.16f + d.seed * 20);
            m.translate(0, high, 0);
            m.scale(1 / MathHelper.sqrt(stretch), stretch, 1 / MathHelper.sqrt(stretch));
            int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
            Liquid.draw(m, buffers, light, time + d.seed * 300, 0.75f, Liquid.VIOLET, 1, q -> q.orb(0, 0, 0, r, 0.96f));
            m.pop();
        }
    }

    /** Коло на воді: світний гребінь, що ширшає й тане. */
    private static void ring(Matrix4f m, VertexConsumer out, float t, float size) {
        if (t < 0 || t > 90) return;
        float r = size * 0.7f + t * 0.075f, wide = 0.12f + t * 0.006f, a = 0.5f * (1 - t / 90) * Math.min(1, t / 6);
        int n = 36;
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) {
            float w0 = i * MathHelper.TAU / n, w1 = (i + 1) * MathHelper.TAU / n;
            for (int k = 0; k < 4; k++) {
                float w = k == 0 || k == 1 ? w0 : w1, q = k == 0 || k == 3 ? r : r + side * wide;
                out.vertex(m, MathHelper.cos(w) * q, 0.03f, MathHelper.sin(w) * q).color(0.66f, 0.46f, 1, k == 0 || k == 3 ? a : 0);
            }
        }
    }
}
