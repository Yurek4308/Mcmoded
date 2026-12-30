package ua.shadowself.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import ua.shadowself.OddShadow;

/** Чужа тінь: силует, що лягає на землю за її рельєфом, доки не торкнешся; далі - дракон або постать, вилиті з рідини. */
public class OddRenderer extends EntityRenderer<OddShadow> {
    public OddRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public void render(OddShadow e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float shown = MathHelper.lerp(delta, e.lastShown, e.shown), time = e.age + delta;
        if (shown <= 0.01f) return;
        float up = MathHelper.lerp(delta, e.lastUp, e.up);
        // Доки лежить - пласка, як і годиться тіні; а торкнулися - підводиться вже обʼємна
        if (up < 0.98f && (e.state() != OddShadow.GOING || !e.stood)) {
            float[] lie = e.lie(delta);
            lay(e.getWorld(), e.getLerpedPos(delta), lie[0], e.kind().wide, e.kind().tall * lie[1] * (1 - 0.6f * up), -0.3f * up, time, 0.86f * shown * (1 - up), 0xFFFFFF, m, buffers.getBuffer(Layers.decal(e.kind().id())), dispatcher.camera.getPos());
        }
        if (up <= 0.02f) return;
        if (e.kind() == OddShadow.Kind.DRAGON) Drake.draw(e, delta, up, shown, m, buffers, light, dispatcher.camera.getPos());
        else Folk.draw(e, delta, up, m, buffers, light, dispatcher.camera.getPos());
    }

    /**
     * Лягти на землю: at - де ноги, yaw - куди голова, back - на яку частку довжини відступити назад.
     * Кожен блок під силуетом - чотири клаптики, що беруть висоту з його поверхні.
     */
    static void lay(World w, Vec3d at, float yaw, float wide, float tall, float back, float time, float alpha, int color, MatrixStack m, VertexConsumer v, Vec3d eye) {
        Vec3d way = Vec3d.fromPolar(0, yaw), side = Vec3d.fromPolar(0, yaw + 90);
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < 4; i++) {
            double a = (back + (i < 2 ? 0 : 1)) * tall, c = (i % 2 == 0 ? -0.5 : 0.5) * wide, x = at.x + way.x * a + side.x * c, z = at.z + way.z * a + side.z * c;
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
        }
        Matrix4f p = m.peek().getPositionMatrix();
        BlockPos.Mutable b = new BlockPos.Mutable();
        int a8 = MathHelper.clamp((int) (255 * alpha), 0, 255) << 24;
        double up = 0.012 + Math.sqrt(at.squaredDistanceTo(eye)) * 0.0012;
        for (int x = MathHelper.floor(x0); x <= MathHelper.floor(x1); x++) for (int z = MathHelper.floor(z0); z <= MathHelper.floor(z1); z++) {
            double high = top(w, b, x, MathHelper.floor(at.y + 0.01), z);
            if (Double.isNaN(high)) continue;
            for (int q = 0; q < 4; q++) {
                double cx = x + (q % 2) * 0.5, cz = z + (q / 2) * 0.5;
                float[] u = new float[8];
                boolean in = false;
                float lu = 9, hu = -9, lv = 9, hv = -9;
                for (int k = 0; k < 4; k++) {
                    double px = cx + (k == 1 || k == 2 ? 0.5 : 0) - at.x, pz = cz + (k >= 2 ? 0.5 : 0) - at.z;
                    double along = (px * way.x + pz * way.z) / tall - back, across = (px * side.x + pz * side.z) / wide;
                    float shake = 0.011f * MathHelper.sin(time * 0.09f + (float) along * 9) * (float) along;
                    u[k * 2] = 0.5f + (float) across + shake;
                    u[k * 2 + 1] = 1 - (float) along;
                    lu = Math.min(lu, u[k * 2]);
                    hu = Math.max(hu, u[k * 2]);
                    lv = Math.min(lv, u[k * 2 + 1]);
                    hv = Math.max(hv, u[k * 2 + 1]);
                }
                in = hu > 0 && lu < 1 && hv > 0 && lv < 1;
                if (!in) continue;
                for (int k = 0; k < 4; k++) {
                    double px = cx + (k == 1 || k == 2 ? 0.5 : 0) - at.x, pz = cz + (k >= 2 ? 0.5 : 0) - at.z;
                    v.vertex(p, (float) px, (float) (high - at.y + up), (float) pz).texture(u[k * 2], u[k * 2 + 1]).color(a8 | color);
                }
            }
        }
    }

    /** Поверхня цього стовпчика поблизу висоти y, або NaN. */
    private static double top(World w, BlockPos.Mutable b, int x, int y, int z) {
        for (int i = 2; i >= -4; i--) {
            BlockState s = w.getBlockState(b.set(x, y + i, z));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(w, b);
            if (shape.isEmpty()) {
                if (!s.getFluidState().isEmpty()) return y + i + s.getFluidState().getHeight(w, b);
                continue;
            }
            if (i == 2) return Double.NaN; // стіна
            return y + i + shape.getMax(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    @Override
    public Identifier getTexture(OddShadow e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
