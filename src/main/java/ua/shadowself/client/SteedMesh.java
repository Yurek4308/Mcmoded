package ua.shadowself.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * Виліплене тіло скакуна в позі спокою: дві сітки (зблизька й здалеку), лінії світла та пластини обладунку.
 * Кожна точка знає, які кістки її тягнуть.
 */
final class SteedMesh {
    /** Точки з прив'язкою до кісток. */
    static final class Part {
        final int n;
        final float[] pos, nor, tone, weight;
        final int[] bone;

        Part(DataInputStream in, int n) throws IOException {
            this.n = n;
            pos = new float[n * 3];
            nor = new float[n * 3];
            tone = new float[n];
            bone = new int[n * 4];
            weight = new float[n * 4];
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < 3; k++) pos[i * 3 + k] = in.readShort() / 8192f;
                for (int k = 0; k < 3; k++) nor[i * 3 + k] = in.readByte() / 127f;
                tone[i] = in.readUnsignedByte() / 255f;
                for (int k = 0; k < 4; k++) bone[i * 4 + k] = in.readUnsignedByte();
                for (int k = 0; k < 4; k++) weight[i * 4 + k] = in.readUnsignedByte() / 255f;
            }
        }
    }

    record Line(Part part, float width) {
    }

    record Plate(int kind, int rows, int cols, Part part) {
    }

    final Part[] body = new Part[2];
    final int[][] quads = new int[2][];
    final Line[] lines;
    final Plate[] plates;

    private SteedMesh(DataInputStream in) throws IOException {
        for (int lod = 0; lod < 2; lod++) {
            int n = in.readInt(), q = in.readInt();
            body[lod] = new Part(in, n);
            quads[lod] = new int[q * 4];
            for (int i = 0; i < q * 4; i++) quads[lod][i] = in.readShort();
        }
        lines = new Line[in.readInt()];
        for (int i = 0; i < lines.length; i++) {
            int n = in.readInt();
            float width = in.readFloat();
            lines[i] = new Line(new Part(in, n), width);
        }
        plates = new Plate[in.readInt()];
        for (int i = 0; i < plates.length; i++) {
            int kind = in.readInt(), rows = in.readInt(), cols = in.readInt();
            plates[i] = new Plate(kind, rows, cols, new Part(in, rows * cols));
        }
    }

    static SteedMesh read(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            return new SteedMesh(in);
        }
    }
}
