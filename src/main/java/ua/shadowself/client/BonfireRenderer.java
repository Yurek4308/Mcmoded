package ua.shadowself.client;

import net.minecraft.block.entity.BannerPattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BannerPatternsComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BannerItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Bonfire;
import ua.shadowself.HallLand;

/** Серце спільного Лігва: чорний вогонь у чаші, прапор на щоглі, тіні переможених і ті зі своїх, хто зараз не в грі. */
public class BonfireRenderer extends EntityRenderer<Bonfire> {
    public BonfireRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(Bonfire e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    private static int light(ClientWorld w, double x, double y, double z) {
        return WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(x, y, z));
    }

    @Override
    public void render(Bonfire e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        ClientWorld w = (ClientWorld) e.getWorld();
        float time = w.getTime() % 100000 + delta, heat = MathHelper.lerp(delta, e.lastHeat, e.heat), flare = MathHelper.lerp(delta, e.lastFlare, e.flare);
        Vec3d cam = dispatcher.camera.getPos();
        double far = Math.sqrt(cam.squaredDistanceTo(e.getPos()));
        fire(m, buffers, time, heat, flare, far < 40);
        flag(e, w, time, m, buffers);
        if (far > 70) return;
        for (int i = 0; i < 7; i++) if (e.shade(i)) shade(e, i, w, time, m, buffers, cam);
        NbtList away = e.folk().getList("away", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < away.size() && i < HallLand.SEATS; i++) seated(e, i, away.getCompound(i), w, time, delta, m, buffers, cam);
    }

    /** Чаша повна чорної рідини, а з неї б'є полум'я; що тепліше, то вище. */
    private static void fire(MatrixStack m, VertexConsumerProvider buffers, float time, float heat, float flare, boolean rich) {
        float k = MathHelper.clamp((heat - 1) / 4, 0, 1.1f), wide = 1.05f + 0.55f * k, tall = 1.35f + 2.5f * k + 1.6f * flare;
        Forge.Skin s = Forge.skin(2);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, s.glow(), 1, q -> {
            q.puddle(0, 0.78f, 0, 1.62f, 0.98f);
            for (int j = 0; j < 5; j++) { // колоди з рідини складено шатром
                float a = j * MathHelper.TAU / 5 + 0.4f, c = MathHelper.cos(a), z = MathHelper.sin(a);
                q.tube(new Vector3f[]{new Vector3f(c * 1.05f, 0.82f, z * 1.05f), new Vector3f(c * 0.5f, 1.2f, z * 0.5f), new Vector3f(-c * 0.12f, 1.75f + 0.25f * k, -z * 0.12f)}, new float[]{0.17f, 0.15f, 0.06f}, 7, 0.99f, 0.99f, 0.015f);
            }
        });
        m.push();
        m.translate(0, 0.75, 0);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, q -> {
            Forge.blaze(q, new Forge.State(time, 1, 0, 0, 0, 0, 0, 0, 0, rich, null), wide, tall, 1.4f);
            Forge.blaze(q, new Forge.State(time + 517, 1, 0, 0, 0, 0, 0, 0, 0, rich, null), wide * 0.55f, tall * 1.25f, 1.6f);
            q.spot(new float[]{0, 0.7f, 0}, 3.4f + 1.6f * k + 2.5f * flare, s.glow(), 0.6f + 0.06f * MathHelper.sin(time * 0.31f) + 0.05f * MathHelper.sin(time * 0.73f));
            q.spot(new float[]{0, 0.45f, 0}, 1.6f, s.edge(), 0.55f);
            for (int i = 0; i < 14; i++) { // жарини летять угору й гаснуть
                float life = MathHelper.fractionalPart(time * 0.009f * (1 + 0.6f * MathHelper.fractionalPart(i * 0.37f)) + i * 0.618f), a = i * 2.4f + life * 2.6f, r = 0.25f + life * (0.8f + 0.5f * k);
                float[] p = {MathHelper.cos(a) * r, 0.5f + life * (3.2f + 3 * k), MathHelper.sin(a) * r};
                q.spot(p, 0.13f * (1 - life), s.glow(), 1 - life);
                q.spot(p, 0.045f, s.core(), 1 - life);
            }
        });
        m.pop();
    }

    /** Прапор громади: справжня тканина, що хвилюється; поки свого нема, висить темний клапоть. */
    private void flag(Bonfire e, ClientWorld w, float time, MatrixStack m, VertexConsumerProvider buffers) {
        double x = HallLand.MAST[0], z = HallLand.MAST[1];
        float top = HallLand.mast(Math.max(1, e.stage())) + 0.72f, wide = 1.9f, tall = 3.8f;
        int light = light(w, e.getX() + x, e.getY() + top - 1, e.getZ() + z + 1);
        light = LightmapTextureManager.pack(Math.max(12, LightmapTextureManager.getBlockLightCoordinates(light)), LightmapTextureManager.getSkyLightCoordinates(light));
        m.push();
        m.translate(x, top, z);
        Liquid.draw(m, buffers, light, time, 0.8f, 1, q -> { // поперечка
            q.tube(new Vector3f[]{new Vector3f(-1.3f, 0, 0.52f), new Vector3f(0, 0.06f, 0.56f), new Vector3f(1.3f, 0, 0.52f)}, new float[]{0.05f, 0.09f, 0.05f}, 7, 0.99f, 0.99f, 0.03f);
            q.tube(new Vector3f[]{new Vector3f(0, 0.03f, 0), new Vector3f(0, 0.05f, 0.3f), new Vector3f(0, 0.06f, 0.56f)}, new float[]{0.08f, 0.07f, 0.09f}, 6, 0.99f, 0.99f, 0.03f);
            for (int i = -1; i <= 1; i += 2) q.drop(1.32f * i, -0.05f, 0.52f, 0.12f, 0.99f);
        });
        m.translate(0, -0.05, 0.55);
        ItemStack s = e.banner();
        boolean own = s.getItem() instanceof BannerItem;
        DyeColor base = own ? ((BannerItem) s.getItem()).getColor() : DyeColor.BLACK;
        cloth(m, ModelLoader.BANNER_BASE.getVertexConsumer(buffers, RenderLayer::getEntitySolid), wide, tall, time, light, 0xFFFFFFFF);
        cloth(m, TexturedRenderLayers.BANNER_BASE.getVertexConsumer(buffers, RenderLayer::getEntityNoOutline), wide, tall, time, light, 0xFF000000 | (own ? base.getEntityColor() : 0x2A1A46));
        if (own) for (BannerPatternsComponent.Layer l : s.getOrDefault(DataComponentTypes.BANNER_PATTERNS, BannerPatternsComponent.DEFAULT).layers()) {
            SpriteIdentifier id = TexturedRenderLayers.getBannerPatternTextureId(l.pattern());
            cloth(m, id.getVertexConsumer(buffers, RenderLayer::getEntityNoOutline), wide, tall, time, light, 0xFF000000 | l.color().getEntityColor());
        }
        m.pop();
    }

    /** Одне полотнище з двох боків: 20 на 40 точок ванільного прапора, складених у брижі. */
    private static void cloth(MatrixStack m, VertexConsumer out, float wide, float tall, float time, int light, int color) {
        MatrixStack.Entry at = m.peek();
        Matrix4f p = at.getPositionMatrix();
        int rows = 14, cols = 7;
        Vector3f[] v = new Vector3f[4], n = new Vector3f[4];
        for (int side = 0; side < 2; side++) for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
            float[][] c = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (int k = 0; k < 4; k++) {
                float s = c[k][0] / rows, t = c[k][1] / cols;
                v[k] = fold(s, t, wide, tall, time);
                Vector3f ds = fold(s + 0.02f, t, wide, tall, time).sub(v[k]), dt = fold(s, t + 0.02f, wide, tall, time).sub(v[k]);
                n[k] = ds.cross(dt).normalize();
                if (side == 1) n[k].negate();
            }
            for (int q = 0; q < 4; q++) {
                int k = side == 0 ? q : 3 - q;
                float s = c[k][0] / rows, t = c[k][1] / cols, u = ((side == 0 ? 1 : 22) + 20 * (side == 0 ? t : 1 - t)) / 64f, y = (1 + 40 * s) / 64f;
                out.vertex(p, v[k].x, v[k].y, v[k].z + (side == 0 ? 0.004f : -0.004f)).color(color).texture(u, y).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(at, n[k].x, n[k].y, n[k].z);
            }
        }
    }

    private static Vector3f fold(float s, float t, float wide, float tall, float time) {
        float w = 0.05f + 0.34f * s, x = (t - 0.5f) * wide;
        return new Vector3f(x * (1 - 0.05f * s) + 0.05f * s * MathHelper.sin(time * 0.05f), -s * tall * 0.985f, w * MathHelper.sin(time * 0.085f - s * 4.6f + t * 1.7f) + 0.14f * s * MathHelper.sin(time * 0.13f + t * 5.2f) + 0.3f * s * s);
    }

    private void shade(Bonfire e, int i, ClientWorld w, float time, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        double[] s = HallLand.shade(i);
        Vec3d at = new Vec3d(e.getX() + s[0], HallLand.TOP + 1, e.getZ() + s[1]);
        PlayerEntity p = MinecraftClient.getInstance().player;
        double dx = -s[0], dz = -s[1];
        if (p != null && p.squaredDistanceTo(at) < 30) {
            dx = p.getX() - at.x;
            dz = p.getZ() - at.z;
        }
        m.push();
        m.translate(s[0], at.y - e.getY(), s[1]);
        Apparition.statue(i, w, time + i * 37, (float) Math.toDegrees(Math.atan2(-dx, dz)), m, buffers, cam, light(w, at.x, at.y + 1, at.z), at.y);
        m.pop();
    }

    /** Той, кого зараз нема: його тінь сидить на своєму місці, а підійдеш - підводить голову й махає. */
    private void seated(Bonfire e, int i, NbtCompound who, ClientWorld w, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam) {
        double[] s = HallLand.seat(i);
        Vec3d at = new Vec3d(e.getX() + s[0], HallLand.TOP + 1.5, e.getZ() + s[1]);
        PlayerEntity p = MinecraftClient.getInstance().player;
        Likeness l = Likeness.of("fire" + i, w, Likeness.profile(who));
        float yaw = (float) Math.toDegrees(Math.atan2(s[0], -s[1])), head = yaw, pitch = 16 + 3 * MathHelper.sin(time * 0.03f + i);
        boolean near = p != null && p.squaredDistanceTo(at) < 30;
        if (near) {
            double dx = p.getX() - at.x, dz = p.getZ() - at.z;
            head = yaw + MathHelper.clamp(MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw), -75, 75);
            pitch = (float) -Math.toDegrees(Math.atan2(p.getEyeY() - at.y - 0.9, Math.hypot(dx, dz)));
        }
        l.sit = 1;
        l.alert = l.right = l.left = 0;
        l.wave += ((near && time % 260 < 46 ? 1 : 0) - l.wave) * 0.12f;
        l.stand(at, yaw, head, pitch);
        m.push();
        m.translate(s[0], at.y - e.getY(), s[1]);
        l.draw(m, buffers, cam, light(w, at.x, at.y + 0.6, at.z), time, delta, 1, 0.55f, 0x5A4A84, 0xFFE2A8);
        m.pop();
        if (near) name(who.getString("name"), s[0], at.y - e.getY() + 1.62, s[1], m, buffers, light(w, at.x, at.y + 1, at.z));
    }

    private void name(String who, double x, double y, double z, MatrixStack m, VertexConsumerProvider buffers, int light) {
        TextRenderer font = getTextRenderer();
        m.push();
        m.translate(x, y, z);
        m.multiply(dispatcher.getRotation());
        m.scale(0.022f, -0.022f, 0.022f);
        label(font, who, 0xFFD9C8FF, m, buffers, light);
        m.pop();
    }

    /** Напис із темним тлом. Тло йде першим і трохи далі: разом із літерами воно зблизька їх ховає. */
    static void label(TextRenderer font, String who, int color, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float x = -font.getWidth(who) / 2f;
        m.push();
        m.translate(0, 0, -0.6f);
        font.draw(who, x, 0, 0x04000000, false, m.peek().getPositionMatrix(), buffers, TextRenderer.TextLayerType.NORMAL, 0x500A0418, light);
        m.pop();
        font.draw(who, x, 0, color, false, m.peek().getPositionMatrix(), buffers, TextRenderer.TextLayerType.POLYGON_OFFSET, 0, light);
    }
}
