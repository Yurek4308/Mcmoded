package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.AbyssTurtle;
import ua.shadowself.Fauna;
import ua.shadowself.LairLand;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/** Лігво на екрані: сама черепаха, тіні переможених на своїх місцях, зброя над плінтами й мале китеня, якщо з китом подружилися. */
public class TurtleRenderer extends EntityRenderer<AbyssTurtle> {
    private static final Turtle.Skin SKIN = new Turtle.Skin();

    public TurtleRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(AbyssTurtle e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(AbyssTurtle e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        ClientWorld w = (ClientWorld) e.getWorld();
        float time = w.getTime() % 100000 + delta, rim = MathHelper.lerp(delta, e.lastRim, e.rim);
        int out = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(e.getX(), e.getY() + 6, e.getZ() - rim - 8));
        Turtle t = new Turtle(time);
        t.rim = rim;
        t.wake = MathHelper.lerp(delta, e.lastWake, e.wake);
        t.yaw = MathHelper.lerp(delta, e.lastYaw, e.yaw);
        t.pitch = MathHelper.lerp(delta, e.lastPitch, e.pitch);
        SKIN.open = Math.min(1, t.wake * 1.05f) * (time % 230 < 7 ? Math.abs(time % 230 - 3.5f) / 3.5f : 1);
        BeastRenderer.BOXES.clear();
        BeastRenderer.DROPS.clear();
        t.draw(BeastRenderer.BOXES, BeastRenderer.DROPS);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
        Coat coat = Coat.of("old_turtle", Hide.TURTLE, () -> SKIN, w.getTime());
        coat.boxes(BeastRenderer.BOXES, m, buffers, out, OverlayTexture.DEFAULT_UV, 0.85f + 0.15f * MathHelper.sin(time * 0.04f));
        coat.drops(BeastRenderer.DROPS, m, buffers, out);
        m.pop();
        Vec3d cam = dispatcher.camera.getPos();
        double far = Math.hypot(cam.x - e.getX(), cam.z - e.getZ());
        if (far > 64) return;
        float ground = (float) (LairLand.TOP + 1 - e.getY());
        for (int i = 0; i < LairLand.SHADES; i++) if (e.shade(i)) shade(e, i, ground, w, time, delta, m, buffers, cam);
        if (far < 40) for (int i = 0; i < LairLand.ARMS; i++) arm(e, i, ground, w, time, m, buffers);
        if (e.friend(Fauna.Species.WHALE)) calf(e, w, time, m, buffers);
    }

    private void shade(AbyssTurtle e, int i, float ground, ClientWorld w, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        double[] s = LairLand.shade(i);
        Vec3d at = new Vec3d(e.getX() + s[0], LairLand.TOP + 1, e.getZ() + s[1]);
        // Стоїть обличчям до серця Лігва, а того, хто підійшов, проводжає поглядом
        PlayerEntity p = MinecraftClient.getInstance().player;
        double dx = -s[0], dz = 4 - s[1];
        if (p != null && p.squaredDistanceTo(at) < 60) {
            dx = p.getX() - at.x;
            dz = p.getZ() - at.z;
        }
        m.push();
        m.translate(s[0], ground, s[1]);
        Apparition.statue(i, w, time + i * 37, (float) Math.toDegrees(Math.atan2(-dx, dz)), m, buffers, cam, WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(at.x, at.y + 1, at.z)), at.y);
        m.pop();
    }

    private void arm(AbyssTurtle e, int i, float ground, ClientWorld w, float time, MatrixStack m, VertexConsumerProvider buffers) {
        ShadowWeapon k = ShadowWeapon.values()[i];
        if (e.level() < k.level) return;
        int[] a = LairLand.arm(i);
        m.push();
        m.translate(a[0], ground + 1.35 + 0.08 * MathHelper.sin(time * 0.05f + i), a[1]);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(time * 0.8f + i * 45));
        m.scale(1.25f, 1.25f, 1.25f);
        MinecraftClient.getInstance().getItemRenderer().renderItem(ShadowWeaponItem.forged(k, ShadowData.stage(e.level()), ShadowData.rank(e.awakened(), k)), ModelTransformationMode.GROUND,
                WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(e.getX() + a[0], LairLand.TOP + 2, e.getZ() + a[1])), OverlayTexture.DEFAULT_UV, m, buffers, w, i);
        m.pop();
    }

    /** Китеня кружляє над кроною. */
    private void calf(AbyssTurtle e, ClientWorld w, float time, MatrixStack m, VertexConsumerProvider buffers) {
        BeastRenderer.BOXES.clear();
        BeastRenderer.DROPS.clear();
        Whale k = new Whale(time * 1.7f) {
            @Override
            float[] spine(float z) {
                float r = 74, a = (time * 0.42f + z) / r, b = time * 0.42f / r; // коло у мірках дорослого кита
                return new float[]{r * (cos(a) - cos(b)), 9 * (sin(a * 2) - sin(b * 2)) + wave(z, time * 0.1f), r * (sin(a) - sin(b))};
            }
        };
        k.draw(BeastRenderer.BOXES, BeastRenderer.DROPS);
        float r = 74 * 0.2f, b = time * 0.42f / 74;
        m.push();
        m.translate(r * MathHelper.cos(b), LairLand.TOP + 13 + e.stage() * 2 - e.getY() + 9 * 0.2f * MathHelper.sin(b * 2), r * MathHelper.sin(b));
        m.scale(0.2f, 0.2f, 0.2f);
        Coat coat = Coat.of("whale", Hide.WHALE, WhaleSkin::new, w.getTime());
        coat.boxes(BeastRenderer.BOXES, m, buffers, WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(e.getX(), LairLand.TOP + 18, e.getZ() + 10)), OverlayTexture.DEFAULT_UV, 1);
        m.pop();
    }
}
