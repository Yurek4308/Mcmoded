package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** Коробки з рідкої тіні: вагони, шафи, усе прямокутне. Поверхня тече світом, а низ тане в калюжі на висоті floor. */
final class Slabs {
    private static final float[][] FACES = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    private final MatrixStack m;
    private final VertexConsumer out;
    private final Vector3f p = new Vector3f(), n = new Vector3f();

    private Slabs(MatrixStack m, VertexConsumer out) {
        this.m = m;
        this.out = out;
    }

    static void draw(MatrixStack m, VertexConsumerProvider buffers, int light, float time, float glow, int color, Vec3d cam, double floor, Consumer<Slabs> shape) {
        shape.accept(new Slabs(m, Liquid.soak(buffers, false, light, time, glow, color, cam, 0.98f, floor)));
        shape.accept(new Slabs(m, Liquid.soak(buffers, true, light, time, glow, color, cam, 0.8f, floor)));
    }

    private void put(float x, float y, float z, float[] f) {
        MatrixStack.Entry e = m.peek();
        Matrix4f at = e.getPositionMatrix();
        at.transformPosition(x, y, z, p);
        e.getNormalMatrix().transform(f[0], f[1], f[2], n);
        out.vertex(p.x, p.y, p.z, -1, 0, 0, 0, 0, n.x, n.y, n.z);
    }

    void box(double ax, double ay, double az, double bx, double by, double bz) {
        float x0 = (float) ax, y0 = (float) ay, z0 = (float) az, x1 = (float) bx, y1 = (float) by, z1 = (float) bz;
        float[] f = FACES[0];
        put(x0, y0, z1, f);
        put(x1, y0, z1, f);
        put(x1, y1, z1, f);
        put(x0, y1, z1, f);
        f = FACES[1];
        put(x1, y0, z0, f);
        put(x0, y0, z0, f);
        put(x0, y1, z0, f);
        put(x1, y1, z0, f);
        f = FACES[2];
        put(x1, y0, z1, f);
        put(x1, y0, z0, f);
        put(x1, y1, z0, f);
        put(x1, y1, z1, f);
        f = FACES[3];
        put(x0, y0, z0, f);
        put(x0, y0, z1, f);
        put(x0, y1, z1, f);
        put(x0, y1, z0, f);
        f = FACES[4];
        put(x0, y1, z1, f);
        put(x1, y1, z1, f);
        put(x1, y1, z0, f);
        put(x0, y1, z0, f);
        f = FACES[5];
        put(x0, y0, z0, f);
        put(x1, y0, z0, f);
        put(x1, y0, z1, f);
        put(x0, y0, z1, f);
    }

    /** Дошка на двох боках одразу: x дзеркалиться. */
    void both(double ax, double ay, double az, double bx, double by, double bz) {
        box(ax, ay, az, bx, by, bz);
        box(-bx, ay, az, -ax, by, bz);
    }
}
