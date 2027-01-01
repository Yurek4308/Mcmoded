package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ModItems;
import ua.shadowself.ShadowBolt;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/** Снаряди з рідкої тіні: стріла-крапля з хвостом або довгий спис зі спіраллю. */
public class BoltRenderer extends EntityRenderer<ShadowBolt> {
    public BoltRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    /** Колір рідини снаряда: чужі світяться кольором того, хто їх пустив. */
    static int color(ShadowBolt e) {
        if (e.getOwner() instanceof ua.shadowself.RiftLord) return WeaponRenderer.COLORS[4];
        if (e.getOwner() instanceof ua.shadowself.Rime) return ua.shadowself.Rime.HUE;
        if (e.getOwner() instanceof ua.shadowself.Avenger) return AvengerRenderer.VIOLET;
        if (e.isHeavy() && !(e.getOwner() instanceof RiftShade) && !(e.getOwner() instanceof RebelShadow)) return 0xC9A6FF;
        return e.getOwner() instanceof RiftShade ? ShadeRenderer.TEAL : e.getOwner() instanceof RebelShadow ? RebelRenderer.RED : WeaponRenderer.COLORS[ShadowWeaponItem.stage(e.getStack())];
    }

    @Override
    public void render(ShadowBolt e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        // Щойно випущений снаряд ще перед самими очима: не малюємо, щоб не затуляв усе
        if (e.age < 2 && dispatcher.camera.getFocusedEntity().squaredDistanceTo(e) < 12.25) return;
        Vec3d v = e.facing();
        Vector3f dir = new Vector3f((float) v.x, (float) v.y, (float) v.z);
        Vector3f a = dir.cross(Math.abs(dir.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = dir.cross(a, new Vector3f());
        boolean spear = e.getStack().isOf(ModItems.WEAPONS[ShadowWeapon.JAVELIN.ordinal()]), heavy = e.isHeavy();
        int stage = ShadowWeaponItem.stage(e.getStack()), color = color(e);
        float time = e.age + tickDelta;
        boolean foe = e.getOwner() instanceof RiftShade || e.getOwner() instanceof RebelShadow || e.getOwner() instanceof ua.shadowself.RiftLord || e.getOwner() instanceof ua.shadowself.Avenger;
        matrices.push();
        matrices.translate(0, 0.17f, 0);
        if (e.isSkull()) {
            Apparition.skull(v, time, matrices, buffers, dispatcher.camera.getPos(), light);
            matrices.pop();
            return;
        }
        if (e.isFlask()) {
            flask(matrices, buffers, e.brew().color, time, light);
            matrices.pop();
            return;
        }
        if (e.isCrow()) {
            crow(matrices, buffers, dir, a, time + e.getId() * 3, light);
            matrices.pop();
            return;
        }
        if (e.isBlade() || e.getStack().isOf(net.minecraft.item.Items.FEATHER)) { // справжня річ: меч крутиться млином, пір'їна летить вістрям уперед
            float size = e.isBlade() ? 1.7f : 0.75f;
            matrices.push();
            if (e.isBlade()) {
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(-time * 0.95f));
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(90));
            } else {
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(dir.x, dir.z) - MathHelper.HALF_PI));
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation((float) Math.asin(MathHelper.clamp(dir.y, -1, 1)) - MathHelper.PI / 4));
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(0.4f * MathHelper.sin(time * 0.9f)));
            }
            matrices.scale(size, size, size);
            net.minecraft.client.MinecraftClient.getInstance().getItemRenderer().renderItem(e.getStack(), net.minecraft.client.render.model.json.ModelTransformationMode.FIXED, light, net.minecraft.client.render.OverlayTexture.DEFAULT_UV, matrices, buffers, e.getWorld(), e.getId());
            matrices.pop();
            matrices.pop();
            return;
        }
        if (e.isJunk()) { // мотлох із мішка летить і перекидається
            matrices.push();
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(time * 0.31f + e.getId()));
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(time * 0.47f));
            matrices.scale(1.5f, 1.5f, 1.5f);
            net.minecraft.client.MinecraftClient.getInstance().getItemRenderer().renderItem(e.getStack(), net.minecraft.client.render.model.json.ModelTransformationMode.FIXED, light, net.minecraft.client.render.OverlayTexture.DEFAULT_UV, matrices, buffers, e.getWorld(), e.getId());
            matrices.pop();
            matrices.pop();
            return;
        }
        if (e.isBead()) {
            Heavens.bead(matrices, buffers, dir, time + e.getId() * 3, light);
            matrices.pop();
            return;
        }
        if (e.isLump() && e.getOwner() instanceof ua.shadowself.Rime) {
            Metal.draw(matrices, buffers, light, 1, o -> Frost.chunk(o, time + e.getId()));
            matrices.pop();
            return;
        }
        if (e.isLump()) {
            lump(matrices, buffers, dir, a, b, color, time, light);
            matrices.pop();
            return;
        }
        if (e.isSoul()) {
            SpecialFx.soul(matrices, buffers, new Vector3f(), dir, stage, time, 1.15f);
            matrices.pop();
            return;
        }
        if (spear) { // те саме копйо, що було в руці
            float size = 1.35f, back = e.isStuck() ? 0.42f : 0.5f;
            matrices.push();
            ShadowPose.multiply(matrices, new float[]{dir.x * size, a.x * size, b.x * size, -dir.x * back, dir.y * size, a.y * size, b.y * size, -dir.y * back, dir.z * size, a.z * size, b.z * size, -dir.z * back, 0, 0, 0, 1});
            Forge.State s = WeaponRenderer.state(null, e.getStack(), ShadowWeapon.JAVELIN, tickDelta, 1, matrices);
            // Вогонь у польоті тягнеться за вістрям хвостом
            if (stage == 2 && !e.isStuck() && s.rich()) s = new Forge.State(s.time(), 1, 0.35f, 0, 0, 0, 0, 0, s.rank(), true, lag -> Rig.move(-0.11f * lag, 0, 0));
            Metal.weapon(ShadowWeapon.JAVELIN, stage, s, Metal.distant(matrices), matrices, buffers, light);
            matrices.pop();
            if (e.isStuck()) { // чекає на господаря: місце пульсує
                Forge.Skin skin = Forge.skin(stage);
                float beat = 0.6f + 0.4f * MathHelper.sin(time * 0.3f);
                Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
                    o.spot(new float[]{0, 0, 0}, 1.1f, skin.glow(), 0.5f * beat);
                    for (int i = 0; i < 20; i++) {
                        float w = i * MathHelper.TAU / 20, w1 = w + MathHelper.TAU / 20, r = 0.3f + 0.35f * ((time * 0.04f) % 1), k = 1 - (time * 0.04f) % 1;
                        o.beam(ring(a, b, w, r), ring(a, b, w1, r), 0.08f, skin.edge(), k);
                    }
                });
                matrices.pop();
                return;
            }
        }
        float length = spear ? 1.7f : heavy ? 3.2f : 1.15f, thick = spear ? 0.03f : heavy ? 0.1f : 0.06f, from = spear ? -0.7f : 0.35f;
        Liquid.draw(matrices, buffers, Liquid.BRIGHT, time, heavy ? 2 : 1.1f, color, 1, q -> {
            int n = 9;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f);
                p[i] = new Vector3f(dir).mul(from - t * length).add(new Vector3f(a).mul(0.05f * t * MathHelper.sin(time * 1.3f - t * 7)));
                // Гостре вістря, важка голова, тонкий хвіст
                r[i] = i == 0 ? 0.004f : i == 1 ? thick * 1.6f : i == 2 ? thick * 1.35f : thick * (1.05f - t) + 0.005f;
            }
            q.tube(p, r, 6, 0.98f, 0.45f, 0.2f);
            if (!spear && !heavy) return;
            for (int s = 0; s < 2; s++) {
                Vector3f[] c = new Vector3f[12];
                float[] cr = new float[12];
                for (int i = 0; i < 12; i++) {
                    float t = i / 11f, w = t * 11 - time * 1.1f + s * MathHelper.PI, wide = heavy ? 0.2f : 0.13f;
                    c[i] = new Vector3f(dir).mul(from - 0.1f - t * length * 0.95f).add(new Vector3f(a).mul(MathHelper.cos(w) * wide)).add(new Vector3f(b).mul(MathHelper.sin(w) * wide));
                    cr[i] = (heavy ? 0.036f : 0.024f) * (1 - t) + 0.003f;
                }
                q.tube(c, cr, 5, 0.95f, 0.3f, 0.2f);
            }
        });
        if (heavy) Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
            float[] head = {dir.x * 0.5f, dir.y * 0.5f, dir.z * 0.5f}, tail = {-dir.x * 3, -dir.y * 3, -dir.z * 3};
            o.beam(tail, head, 0.55f, foe ? color : 0x8E4DFF, 0.8f);
            o.beam(tail, head, 0.12f, 0xF1E6FF, 1);
            o.spot(head, 1.2f, foe ? color : 0xB58AFF, 1);
        });
        matrices.pop();
    }

    /** Пляшка: рідина своєї барви хлюпає в животику, довкола тонке скло з тіні, на шийці корок. */
    private static void flask(MatrixStack m, VertexConsumerProvider buffers, int color, float time, int light) {
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(time * 0.31f));
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(time * 0.47f));
        m.translate(0, -0.12f, 0);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 0.02f, 0}, 0.62f, color, 0.85f);
            o.spot(new float[]{0, 0.02f, 0}, 0.3f, 0xFFFFFF, 0.35f);
        });
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 3.4f, color, 1, q -> {
            q.orb(0.02f * MathHelper.sin(time * 0.6f), 0, 0.02f * MathHelper.cos(time * 0.5f), 0.125f, 0.9f);
            for (int i = 0; i < 3; i++) {
                float t = (time * 0.06f + i / 3f) % 1;
                q.drop(0.05f * MathHelper.sin(i * 2.1f), -0.06f + 0.26f * t, 0.05f * MathHelper.cos(i * 2.1f), 0.022f * (1 - t), 0.9f);
            }
        });
        Liquid.draw(m, buffers, light, time, 0.8f, 1, q -> {
            float[][] glass = {{-0.15f, 0.03f}, {-0.13f, 0.1f}, {-0.05f, 0.165f}, {0.04f, 0.16f}, {0.12f, 0.09f}, {0.16f, 0.055f}, {0.25f, 0.055f}, {0.27f, 0.075f}, {0.3f, 0.06f}};
            for (int s = 0; s < 6; s++) { // скло з шести тонких ребер: крізь них видно зілля
                float w = s * MathHelper.TAU / 6;
                Vector3f[] p = new Vector3f[glass.length];
                float[] r = new float[glass.length];
                for (int i = 0; i < glass.length; i++) {
                    p[i] = new Vector3f(MathHelper.cos(w) * glass[i][1], glass[i][0], MathHelper.sin(w) * glass[i][1]);
                    r[i] = 0.016f;
                }
                q.tube(p, r, 5, 0.97f, 0.97f, 0.04f);
            }
            q.orb(0, 0.31f, 0, 0.05f, 0.98f);
        });
    }

    /** Ворона: темне тіло краплею, дзьоб, хвіст віялом і крила, що справді махають. */
    private static void crow(MatrixStack matrices, VertexConsumerProvider buffers, Vector3f dir, Vector3f side, float time, int light) {
        Vector3f up = new Vector3f(side).cross(dir).normalize();
        float flap = MathHelper.sin(time * 1.15f);
        Liquid.draw(matrices, buffers, light, time, 0.5f, 0x8A6AE0, 1, q -> {
            int n = 9;
            Vector3f[] p = new Vector3f[n];
            float[] r = {0.012f, 0.03f, 0.075f, 0.085f, 0.13f, 0.14f, 0.11f, 0.06f, 0.02f};
            for (int i = 0; i < n; i++) p[i] = new Vector3f(dir).mul(0.36f - 0.72f * i / (n - 1)).add(new Vector3f(up).mul(0.03f * flap));
            q.tube(p, r, 8, 0.99f, 0.99f, 0.04f);
            for (int s = -1; s <= 1; s += 2) {
                int w = s;
                q.sheet(6, 4, 1, 1, 0.03f, (t, k, out) -> { // крило: плече, лікоть і рване перо
                    float lift = flap * (0.55f * t + 0.5f * t * t) - 0.1f * t, back = -0.05f - 0.3f * k - 0.16f * t * t + 0.1f * k * MathHelper.sin(t * 19), far = 0.07f + 0.62f * t * (1 - 0.16f * Math.abs(flap));
                    out.set(side).mul(w * far).add(dir.x * (0.16f + back), dir.y * (0.16f + back), dir.z * (0.16f + back)).add(up.x * lift * 0.5f, up.y * lift * 0.5f, up.z * lift * 0.5f);
                }, (t, k) -> 0.98f);
            }
            q.sheet(3, 4, 1, 1, 0.03f, (t, k, out) -> {
                float wide = (k * 2 - 1) * (0.05f + 0.15f * t);
                out.set(side).mul(wide).add(new Vector3f(dir).mul(-0.3f - 0.26f * t)).add(new Vector3f(up).mul(0.02f * flap));
            }, (t, k) -> 0.97f);
        });
        Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
            for (int s = -1; s <= 1; s += 2) o.spot(new float[]{dir.x * 0.2f + side.x * 0.07f * s + up.x * 0.05f, dir.y * 0.2f + side.y * 0.07f * s + up.y * 0.05f, dir.z * 0.2f + side.z * 0.07f * s + up.z * 0.05f}, 0.11f, 0xFFB43E, 0.9f);
        });
    }

    /** Жива брила: гладке тіло, що хлюпає в польоті, і хвости, які тягнуться за ним. */
    private static void lump(MatrixStack matrices, VertexConsumerProvider buffers, Vector3f dir, Vector3f a, Vector3f b, int color, float time, int light) {
        Liquid.draw(matrices, buffers, light, time, 1.1f, color, 1, q -> {
            int n = 12;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), u = t * 2 - 1;
                p[i] = new Vector3f(dir).mul(u * 0.55f).add(new Vector3f(a).mul(0.05f * MathHelper.sin(time * 0.6f + t * 5))).add(new Vector3f(b).mul(0.05f * MathHelper.cos(time * 0.5f + t * 6)));
                r[i] = 0.5f * MathHelper.sqrt(Math.max(0.0005f, 1 - u * u)) * (1 + 0.1f * MathHelper.sin(time * 0.7f + t * 7));
            }
            q.tube(p, r, 12, 0.98f, 0.98f, 0.05f);
            for (int j = 0; j < 7; j++) {
                float w = j * 0.9f + time * 0.12f, wide = 0.3f + 0.1f * MathHelper.sin(j * 2.3f);
                Vector3f[] tail = new Vector3f[8];
                float[] thin = new float[8];
                for (int i = 0; i < 8; i++) {
                    float t = i / 7f, out = wide * (1 - 0.6f * t) + 0.06f * MathHelper.sin(time * 0.5f - t * 6 + j);
                    tail[i] = new Vector3f(dir).mul(-0.2f - (0.9f + 0.3f * MathHelper.sin(j * 1.7f)) * t).add(new Vector3f(a).mul(MathHelper.cos(w) * out)).add(new Vector3f(b).mul(MathHelper.sin(w) * out));
                    thin[i] = 0.1f * (1 - t) + 0.004f;
                }
                q.tube(tail, thin, 6, 0.96f, 0.2f, 0.1f);
            }
        });
    }

    private static float[] ring(Vector3f a, Vector3f b, float w, float r) {
        float c = MathHelper.cos(w) * r, s = MathHelper.sin(w) * r;
        return new float[]{a.x * c + b.x * s, a.y * c + b.y * s, a.z * c + b.z * s};
    }

    @Override
    public Identifier getTexture(ShadowBolt entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
