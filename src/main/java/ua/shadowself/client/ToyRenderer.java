package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Toy;

/** Мʼякі іграшки: та сама звірина, лише куца, шита й сидяча. Під рукою плющиться й пружинить назад. */
public final class ToyRenderer implements BlockEntityRenderer<Toy.Entity> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    private static final float[] SIZE = {0.5f, 0.68f, 0.42f, 0.088f, 0.34f, 0.5f};

    public ToyRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    static void register() {
        for (int i = 0; i < Toy.KINDS; i++) {
            int kind = i;
            BuiltinItemRendererRegistry.INSTANCE.register(Toy.ITEMS[i], (stack, mode, m, buffers, light, overlay) -> {
                m.push();
                m.translate(0.5, 0.02, 0.5);
                m.scale(1.45f, 1.45f, 1.45f);
                draw(kind, m, buffers, light, overlay, 0, 0);
                m.pop();
            });
        }
    }

    @Override
    public void render(Toy.Entity e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay) {
        if (e.getWorld() == null || !(e.getCachedState().getBlock() instanceof Toy toy)) return;
        float t = e.getWorld().getTime() - e.squeezed + delta, squash = t < 30 ? MathHelper.cos(t * 0.75f) * (float) Math.exp(-t * 0.16f) : 0;
        m.push();
        m.translate(0.5, 0, 0.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getCachedState().get(Toy.TURN) * 22.5f));
        draw(toy.kind, m, buffers, light, overlay, squash, t < 30 ? t : 0);
        m.pop();
    }

    private static void draw(int kind, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay, float squash, float time) {
        float s = SIZE[kind];
        m.push();
        m.scale(s * (1 + 0.22f * squash), s * (1 - 0.34f * squash), s * (1 + 0.22f * squash));
        BOXES.clear();
        DROPS.clear();
        Coat coat;
        switch (kind) {
            case 0 -> {
                Deer d = new Deer(30);
                d.rest = 1;
                d.horn = 0.45f;
                m.translate(0, 0.02, 0);
                d.draw(BOXES, DROPS);
                coat = Coat.of("ink_deer_toy", Hide.DEER, Deer.Skin::new, 0);
            }
            case 1 -> {
                Fox f = new Fox(30);
                f.sit = 1;
                f.wag = squash;
                f.draw(BOXES, DROPS);
                coat = Coat.of("dusk_fox_toy", Hide.FOX, Fox.Skin::new, 0);
            }
            case 2 -> {
                Crane c = new Crane(30);
                c.show = Math.max(0, squash);
                c.draw(BOXES, DROPS);
                coat = Coat.of("rhyme_crane_toy", Hide.CRANE, Crane.Skin::new, 0);
            }
            case 3 -> {
                m.translate(0, 1.9, 0);
                new Whale(30) {
                    @Override
                    float[] spine(float z) { // хвіст задертий, як у всіх іграшкових китів
                        float up = z < -1 ? 0.045f * (z + 1) * (z + 1) : 0;
                        return new float[]{0, up, z + 1};
                    }
                }.draw(BOXES, DROPS);
                coat = Coat.of("whale_toy", Hide.WHALE, WhaleSkin::new, 0);
            }
            case 4 -> {
                Jelly j = new Jelly(0);
                j.squash = squash * 0.5f;
                m.translate(0, 0.12, 0);
                j.draw(BOXES, DROPS);
                coat = Coat.of("sky_jelly_toy", Hide.JELLY, Jelly.Skin::new, 0);
            }
            default -> {
                Hound h = new Hound(30);
                h.low = 0.5f;
                h.draw(BOXES, DROPS);
                coat = Coat.of("abyss_hound_toy", Hide.HOUND, Hound.Skin::new, 0);
            }
        }
        coat.boxes(BOXES, m, buffers, light, overlay == 0 ? OverlayTexture.DEFAULT_UV : overlay, 0.8f);
        m.pop();
    }
}
