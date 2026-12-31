package ua.shadowself.client;

/** Якість ефектів: скільки граней у рідини, здалеку спрощується зброя, скільки тіней лягає й скільки частинок летить. */
public final class Quality {
    /** 1 - повна, 0.7 - середня, 0.45 - легка. */
    static float k = 1;
    /** Скільки вершин рідини намальовано: для перевірки. */
    public static long drawn;

    private Quality() {
    }

    static void tick() {
        set(Options.quality());
    }

    public static void set(int percent) {
        k = percent >= 100 ? 1 : percent >= 70 ? 0.7f : 0.45f;
        Metal.RICH = 9 * k;
        Metal.NEAR = 14 * k;
        Metal.SMOKY = 24 * k;
    }

    static boolean light() {
        return k < 0.6f;
    }

    /** Стільки поділок замість повної кількості. */
    static int cut(int n, int least) {
        return k >= 1 ? n : Math.max(Math.min(n, least), Math.round(n * k));
    }
}
