package ua.shadowself.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Хореографія. Кожен рух - таблиця ключових кадрів, між якими рух плавний і без ривків.
 * Клас не знає про гру: сама математика скелета, тому рухи можна переглядати окремо від неї.
 * <p>
 * Удар живе у власній площині: 0 градусів - уперед, плюс - праворуч (або вгору, якщо площина стоїть сторчма).
 * Лезо відстає від руки й наздоганяє її в кінці, як батіг.
 */
public enum Moves {
    // ---- Меч: навскоси, назад знизу, згори обіруч, оберт ----
    SWORD_1(11, 24, false, Edge.ANY, 1.0f, 5.2f, """
            0     92 -10  140 0   16   2   0    0   0 0    4  -4 3   -35 -48
            1.1  118  -4  188 0   36  -4   3    0  -2 0   14 -12 4   -10 -30
            2.2   62 -10  112 0   14   7   0    0   3 0   -8   8 5   -60 -30
            3.0    6 -14   30 0  -12  15  -4    0   6 0  -26  22 5   -95 -28
            3.9  -44 -14  -48 0  -30  18  -6    0   7 0  -32  27 5  -120 -26
            5.2  -66 -12  -96 0  -38  16  -6    0   7 0  -31  26 5  -128 -30
            7.5  -70 -12 -108 0  -36  12  -4    0   5 0  -22  18 4  -120 -40
            11   -58 -20  -92 0  -22   4   0    0   0 0   -4   4 3   -60 -62
            """),
    SWORD_2(11, 20, false, Edge.ANY, 0.9f, 5.2f, """
            0    -66 -12  -98 0  -32  10  -4    0   2 0  -10  10 3  -100 -40
            1.0  -82 -10 -146 0  -44  12  -6    0   0 0    0   2 4  -110 -44
            2.1  -34 -10  -82 0  -18  12  -2    0   4 0   12 -14 5   -80 -46
            2.9   22  -8    2 0    8  10   2    0   6 0   22 -26 5   -40 -44
            3.8   74  -4   82 0   30   6   5    0   7 0   26 -31 5   -14 -38
            5.2  100   0  132 0   40   3   6    0   7 0   25 -30 5    -4 -34
            7.5  104   0  142 0   37   2   5    0   4 0   16 -20 4    -8 -42
            11    92 -10  126 0   20   2   1    0   0 0    4  -4 3   -30 -62
            """),
    SWORD_3(12, 90, true, Edge.ANY, 1.8f, 5.0f, """
            0     70   4  100 0    6   0   0    0   0 1    2  -2 3     0 0
            1.7  138   6  222 0   12 -20   2    0  -2 5   16 -14 5     0 0
            2.8  104   4  150 0    8  -8   0    0   3 6   -2  -4 5     0 0
            3.6   42   2   52 0    0  16   0    0   7 2  -30  24 6     0 0
            4.4  -14   0  -22 0   -6  34   0    0   9 0  -44  38 6     0 0
            5.4  -24   0  -44 0   -8  38   0    0   9 0  -46  40 6     0 0
            8    -22   0  -40 0   -6  32   0    0   7 0  -36  32 5     0 0
            12   -20   0  -24 0    0   6   0    0   0 0   -6   6 3     0 0
            """),
    SWORD_4(14, 6, false, Edge.ANY, 1.6f, 8.4f, """
            0     80 -10  110 0   12   4   0    0   0 0    2  -2 4   -60 -30
            1.6  116 -14  186 0   44   8  -4  -42   0 0   10  -8 9    30 -20
            3.0  104  -8  168 0   26   4   0   40   2 3   12 -10 12  -80   0
            4.6   94  -2  138 0   10   2   0  170   2 5   16 -14 13 -100   8
            6.2   74  -4   96 0   -6   6   0  300   3 3   -4   4 12 -110   4
            7.4   10 -10   20 0  -22  14  -4  360   6 0  -26  24 8  -116  -8
            8.6  -56 -12  -84 0  -36  16  -6  366   7 0  -32  27 6  -124 -24
            10.5 -64 -14 -104 0  -34  12  -5  362   5 0  -24  20 5  -116 -38
            14   -54 -24  -86 0  -18   3   0  360   0 0   -4   4 3   -60 -62
            """),

    // ---- Кинджал: коротко й швидко ----
    DAGGER_1(8, 34, false, Edge.ANY, 0.6f, 3.6f, """
            0     70 -20  110 0   16   8   0    0   1 0    4  -6 4   -40 -20
            0.7   88 -14  150 0   30   6   3    0   0 0    8 -10 5   -30 -10
            1.6   22 -16   52 0    2  14  -2    0   5 0  -18  14 6   -70 -20
            2.4  -34 -16  -38 0  -22  18  -5    0   7 0  -28  24 6  -100 -24
            3.6  -56 -14  -84 0  -32  18  -6    0   7 0  -28  24 6  -110 -28
            8    -46 -24  -72 0  -18   6   0    0   1 0   -8   8 4   -60 -50
            """),
    DAGGER_2(8, -14, false, Edge.ANY, 0.6f, 3.6f, """
            0    -56 -10  -86 0  -28  16  -4    0   3 0  -14  12 5  -100 -26
            0.7  -72  -6 -128 0  -38  16  -6    0   2 0   -6   6 6  -110 -26
            1.6  -10  -8  -32 0   -8  15   0    0   5 0   12 -14 6   -70 -20
            2.4   46  -6   50 0   18  13   4    0   7 0   22 -26 6   -30 -16
            3.6   74  -4  100 0   30  12   5    0   7 0   22 -26 6   -20 -14
            8     62 -20   88 0   16   6   0    0   1 0    6  -8 4   -40 -40
            """),
    DAGGER_3(9, 0, false, Edge.ANY, 1.0f, 4.0f, """
            0     60 -40   20 0   26  10   0    0   1 0    6  -8 5   -10 -10
            1.1  104 -52    6 0   48   4   4    0  -3 0   20 -16 6    -4   4
            2.0   30 -20    0 -4   8  18   0    0   5 0  -24  20 6   -60 -20
            2.8   -2  -2    0 -6 -30  26  -4    0  11 0  -46  40 5  -120 -30
            4.2   -4  -2    0 -6 -34  26  -4    0  11 0  -46  40 5  -126 -34
            6      8 -16    4 -4 -18  18  -2    0   7 0  -28  26 5  -100 -40
            9     36 -46   10 0    0   6   0    0   1 0   -4   4 4   -60 -56
            """),
    DAGGER_4(11, 0, false, Edge.ANY, 1.0f, 6.6f, """
            0     70 -20  110 0   16  10   0    0   0 0    4  -4 6   -60 -20
            1.1  100 -18  168 0   40  14  -4  -50   0 0   10  -8 10   20 -20
            2.4   96  -8  150 0   18   8   0   60   2 4   14 -12 13  -90   0
            3.8   90  -2  130 0    6   6   0  210   2 5   10  -8 13 -100   6
            5.2   50  -6   70 0  -10  12   0  330   4 2  -14  12 10 -110   0
            6.6  -46 -10  -70 0  -32  18  -5  364   7 0  -30  26 7  -120 -20
            8    -54 -14  -86 0  -30  16  -4  362   5 0  -24  20 5  -112 -34
            11   -44 -26  -72 0  -16   6   0  360   0 0   -6   6 4   -60 -56
            """),

    // ---- Коса: широко, низько й обіруч ----
    SCYTHE_1(16, 10, true, Edge.LEADS, 2.0f, 7.4f, """
            0     60 -30   70 -4  14   8   0    0   0 0    2  -2 5     0 0
            2.2  112 -22  158 4   50   2   6    0  -4 0   20 -16 8     0 0
            3.6   78 -26  108 0   30  12   2    0   1 0    4  -2 9     0 0
            4.8   18 -30   26 -4  -6  22  -4    0   7 0  -28  24 9     0 0
            6.0  -44 -28  -54 -2 -34  24  -8    0   9 0  -38  34 9     0 0
            7.6  -66 -22  -96 2  -48  18  -8    0   9 0  -38  34 8     0 0
            10.5 -62 -24  -88 2  -40  14  -6    0   7 0  -30  26 7     0 0
            16   -10 -34  -10 0  -10   8   0    0   0 0   -4   4 5     0 0
            """),
    SCYTHE_2(16, 12, true, Edge.LEADS, 1.8f, 7.2f, """
            0    -50 -26  -66 0  -34  12  -5    0   3 0  -12  10 6     0 0
            1.9  -70 -20 -128 4  -56  10  -8    0   0 0    2   0 8     0 0
            3.4  -48 -26  -88 0  -34  18  -4    0   3 0    8 -10 9     0 0
            4.6    8 -28  -10 -4  -2  20   2    0   7 0   24 -28 9     0 0
            5.8   62 -24   66 -2  28  16   7    0   9 0   32 -38 9     0 0
            7.4   98 -16  118 2   46   8   9    0   9 0   32 -38 8     0 0
            10.5  92 -20  108 2   38   6   6    0   6 0   24 -28 7     0 0
            16    40 -34   46 0    8   6   0    0   0 0    4  -4 5     0 0
            """),
    SCYTHE_3(17, 90, true, Edge.LEADS, 2.8f, 7.0f, """
            0     40   4   60 0    4   4   0    0   0 0    2  -2 4     0 0
            2.7  132   8  196 0   12 -22   2    0  -3 6   18 -16 6     0 0
            4.1  106   6  150 0    8 -12   0    0   2 9    8 -12 7     0 0
            5.2   46   2   58 0    0  18   0    0   8 4  -28  22 8     0 0
            6.2  -16   0  -12 0   -6  40   0    0  11 0  -50  44 8     0 0
            8    -30   0  -34 0  -10  44   0    0  11 0  -52  46 8     0 0
            11.5 -34   0  -26 0   -6  30   0    0   5 0  -34  32 7     0 0
            17   -30   0    0 0    0   6   0    0   0 0   -4   4 4     0 0
            """),
    SCYTHE_4(19, 4, true, Edge.LEADS, 2.4f, 12.0f, """
            0     60 -28   70 0   14   8   0    0   0 0    2  -2 5     0 0
            2.4  108 -28  160 0   50  14  -4  -60   0 0   12 -10 11    0 0
            4.4   84 -18  104 0   24   8   0   70   2 4   14 -12 14    0 0
            6.4   74 -10   92 0   12   4   0  250   2 7   12 -10 15    0 0
            8.4   72 -10   88 0    8   4   0  450   2 7   10  -8 15    0 0
            10.4  50 -20   58 0  -10  14  -2  630   5 3  -14  12 12    0 0
            12   -44 -28  -56 0  -40  24  -8  722   9 0  -38  34 9     0 0
            14.5 -56 -24  -82 0  -42  18  -7  720   8 0  -32  28 8     0 0
            19   -10 -34  -10 0  -10   8   0  720   0 0   -4   4 5     0 0
            """),

    // ---- Спис: уколи двома руками, широкий змах, оберт ----
    SPEAR_1(12, 0, true, Edge.ANY, 1.4f, 5.0f, """
            0     66 -58   -2 4   24   6   0    0   0 0    6  -8 5     0 0
            1.5  124 -54   -4 2   52  -2   4    0  -5 0   24 -20 6     0 0
            2.6   44 -34   -2 0   14  16   0    0   5 0  -16  14 6     0 0
            3.5    2 -14    0 -2 -26  26  -4    0  13 0  -48  42 6     0 0
            5.4   -2 -12    0 -2 -30  27  -4    0  14 0  -50  44 6     0 0
            7.6   24 -30   -1 0   -6  16  -2    0   8 0  -28  26 6     0 0
            12    62 -58   -2 4   20   5   0    0   0 0    2  -2 5     0 0
            """),
    SPEAR_2(12, 0, true, Edge.ANY, 1.4f, 5.0f, """
            0     60 -30   -2 -2  22   6   0    0   0 0   -4   4 5     0 0
            1.5  112  28   -4 -12 46 -10   4    0  -4 2   18 -16 6     0 0
            2.6   40  26   -2 -14 10   8   0    0   5 3  -10  10 6     0 0
            3.5    0  10    0 -14 -28 30  -4    0  13 0  -46  42 6     0 0
            5.4   -4   6    0 -14 -32 32  -4    0  14 0  -48  44 6     0 0
            7.6   20 -14   -1 -6  -8  18  -2    0   8 0  -28  26 6     0 0
            12    56 -50   -2 2   18   5   0    0   0 0    2  -2 5     0 0
            """),

    // ---- Рукавиці ----
    FIST_1(8, 0, false, Edge.FREE, 0.8f, 3.4f, """
            0     40 -50    0 0   24   8   0    0   0 0    6  -8 5   -24   8
            0.8   70 -58    0 0   42   4   3    0  -2 0   14 -12 6   -14  14
            1.7   12 -12    0 0   -4  16  -2    0   5 0  -16  14 6   -50 -10
            2.5   -6   4    0 0  -36  22  -5    0  10 0  -36  32 6   -70 -40
            3.8   -6   4    0 0  -38  22  -5    0  10 0  -36  32 6   -72 -42
            8     24 -30    0 0  -10   8   0    0   1 0   -4   4 5   -40 -14
            """),
    FIST_2(8, 0, false, Edge.FREE, 0.8f, 3.4f, """
            0     24  -4    0 0  -26  12   0    0   2 0   -6   4 5   -50 -46
            0.8   16  10    0 0  -44   8  -3    0   0 0  -10  12 6   -76 -56
            1.7   46 -12    0 0    2  16   2    0   5 0   14 -16 6   -14 -12
            2.5   72 -40    0 0   36  22   5    0  10 0   32 -36 6     6   4
            3.8   74 -42    0 0   38  22   5    0  10 0   32 -36 6     6   4
            8     40 -16    0 0   12   8   0    0   1 0    4  -4 5   -24 -28
            """),
    FIST_3(10, 0, false, Edge.FREE, 1.2f, 4.4f, """
            0     40 -40    0 0   20  14   0    0   0 0    4  -6 6   -30   0
            1.3   74 -74    0 0   40  26   6    0   1 0  -10  -6 9   -20  10
            2.3   24 -30    0 0    4  14   0    0   5 3  -14  12 8   -50 -10
            3.2   -4  54    0 0  -32  -8  -6    0   7 9    4  16 6   -80 -44
            4.6   -8  80    0 0  -38 -14  -7    0   7 10  12  22 5   -90 -50
            6.4    4  40    0 0  -22  -2  -3    0   4 3    2  10 5   -70 -40
            10    24 -30    0 0   -6   6   0    0   0 0   -4   4 5   -40 -20
            """),

    // ---- Жести навичок: руки задано просто напрямами ----
    SWIPE(10, 24, false, Edge.FREE, 1.0f, 4.6f, """
            0     92 -10    0 0   16   2   0    0   0 0    4  -4 3   -35 -48
            1.1  116  14    0 0   36  -4   3    0  -2 0   14 -12 4   -10 -30
            2.2   50   6    0 0   10   8   0    0   4 0  -10   8 5   -60 -30
            3.2  -20 -14    0 0  -20  17  -5    0   7 0  -28  24 5  -100 -28
            4.6  -60 -20    0 0  -38  18  -6    0   7 0  -31  26 5  -126 -28
            10   -40 -40    0 0  -16   4   0    0   0 0   -4   4 3   -60 -62
            """),
    THROW(10, 90, false, Edge.ANY, 1.6f, 4.4f, """
            0     60  10   70 0   20   0   0    0   0 0    6  -8 4   -20  10
            1.7  132  20   60 0   50 -14   6    0  -4 0   24 -20 6    -6  26
            2.9   74  10   30 0    6   8   0    0   5 1  -12  10 6   -50   0
            3.8    8   0   -8 0  -30  26  -6    0  10 0  -42  38 6   -96 -34
            5.4  -34  -4  -50 0  -40  30  -7    0  10 0  -44  40 6  -110 -46
            10   -50  -6  -40 0  -10   5   0    0   0 0   -4   4 3   -60 -66
            """),
    PUSH(12, 0, false, Edge.FREE, 9, 9, """
            0     50 -66    0 0  -16   6   0    0   0 0   -4   4 4   -20 -30
            1.4   64 -60    0 0  -34   0  -3    0  -2 0  -12  12 6   -30 -46
            2.8   86 -48    0 0   20  14   3    0   5 0   16 -20 7     0   2
            4.0   96 -40    0 0   30  17   4    0   7 0   22 -28 7     4   6
            7.5   92 -44    0 0   27  15   3    0   6 0   20 -26 6     4   3
            12    60 -70    0 0    4   3   0    0   0 0    2  -2 3   -20 -50
            """),
    RAISE(16, 0, false, Edge.FREE, 9, 9, """
            0     20 -40    0 0    0   8   0    0   0 0    2  -2 4   -20 -40
            2     16 -56    0 0    0  20   0    0   0 0   -8   6 7   -16 -56
            5     34  34    0 0    0  -8   0    0   0 1    6  -6 9   -34  34
            7.5   48  66    0 0    0 -17   0    0   0 2   10  -8 9   -48  66
            12    46  62    0 0    0 -15   0    0   0 1    8  -6 8   -46  62
            16    40 -30    0 0    0   0   0    0   0 0    2  -2 4   -40 -30
            """),
    // ---- Накази зграї: вказати на ворога, підняти й кинути в бій, поставити на місце ----
    POINT(14, 0, false, Edge.ANY, 99, 99, """
            0     44 -52   36 -24   4   4   0    0   0 0    2  -2 4   -34 -54
            1.7   78  12   84  46  26  -8   3    0  -2 0  -10  10 6   -40 -46
            3.1   10   6    8  10 -10  12  -2    0   5 0   20 -24 6   -74 -44
            4.2   -4   2   -2   2 -18  15  -3    0   7 0   26 -30 6   -88 -42
            5.4   -2   6    0   5 -16  13  -2    0   6 0   24 -28 6   -84 -46
            9.5   -2   5    0   4 -14  11  -2    0   5 0   20 -24 6   -80 -50
            14    44 -52   36 -24   0   2   0    0   0 0    2  -2 4   -34 -58
            """),
    COMMAND(17, 0, false, Edge.ANY, 99, 99, """
            0     40 -48   32 -20   2   6   0    0   0 0    2  -2 4   -36 -52
            1.6   46 -30   40  10   8  14   0    0   0 0  -10   8 6   -40 -40
            3.4   18  76    8  84   6 -18   0    0   0 2    8  -8 6   -54 -20
            5.6   16  80    4  88   4 -20   0    0  -1 2   10 -10 6   -60 -14
            6.8    6  46    2  50  -4   6   0    0   4 1   -8  10 7   -72 -24
            7.8    0  -2    0  -4 -10  26  -2    0   9 0  -36  34 7   -92 -34
            9.2   -2   4    0   2 -11  22  -2    0   8 0  -32  30 7   -88 -38
            12    -1   3    0   2  -9  17  -1    0   6 0  -24  22 6   -78 -46
            17    40 -48   32 -20   0   2   0    0   0 0    2  -2 4   -36 -56
            """),
    HALT(15, 0, false, Edge.ANY, 99, 99, """
            0     40 -48   32 -20   0   2   0    0   0 0    2  -2 4   -36 -52
            2.2   26  46   18  64   6 -10   0    0   0 1    6  -6 6   -20  30
            4.4   14 -34    6 -78   0  22   0    0   3 0   16 -16 9    -6  -6
            5.6   14 -30    6 -82   0  18   0    0   3 0   15 -15 9    -4   2
            10    14 -31    6 -82   0  16   0    0   2 0   13 -13 8    -6  -2
            15    40 -48   32 -20   0   2   0    0   0 0    2  -2 4   -36 -56
            """),
    PULL(14, 0, false, Edge.FREE, 9, 9, """
            0      8 -20    0 0    0  12   0    0   1 0   -8   8 5    -8 -20
            2.4    4   8    0 0    0  27   0    0   8 0  -34  30 7    -4   8
            4.6    6   6    0 0    0  26   0    0   8 0  -34  30 7    -6   6
            6.6   58 -34    0 0    0 -14   0    0  -4 0   24 -30 9   -58 -34
            9.5   66 -40    0 0    0 -16   0    0  -5 0   26 -32 9   -66 -40
            14    50 -70    0 0    0   0   0    0   0 0    2  -2 4   -50 -70
            """),
    SLAM(13, 0, false, Edge.FREE, 2.6f, 5.4f, """
            0     14  20    0 0    0   0   0    0   0 1    2  -2 4   -14  20
            2.6   22  98    0 0    0 -24   0    0  -2 8   20 -16 7   -22  98
            3.9   16  74    0 0    0 -10   0    0   3 9    6  -8 8   -16  74
            5.0    8 -10    0 0    0  34   0    0   9 0  -46  40 9    -8 -10
            6.2    8 -46    0 0    0  46   0    0  10 0  -54  46 10   -8 -46
            9      8 -44    0 0    0  38   0    0   8 0  -46  40 9    -8 -44
            13    20 -66    0 0    0   4   0    0   0 0   -4   4 4   -20 -66
            """),
    ROAR(22, 0, false, Edge.FREE, 9, 9, """
            0     20 -40    0 0    0  12   0    0   0 0   -4   4 5   -20 -40
            4     10 -30    0 0    0  38   0    0   0 0  -20  16 8   -10 -30
            7     72  14    0 0    0 -16   0    0   0 2    8  -6 12  -72  14
            10    96  12    0 0    0 -22   0    0   0 2   10  -8 13  -96  12
            17    94   6    0 0    0 -20   0    0   0 1   10  -8 13  -94   6
            22    60 -60    0 0    0   0   0    0   0 0    2  -2 4   -60 -60
            """),
    CROSS(18, 0, false, Edge.FREE, 9, 9, """
            0     30 -30    0 0    0   8   0    0   0 0   -2   2 5   -30 -30
            3    -34   6    0 0    0  14   0    0   0 0  -14  12 8    34  -4
            6    -40   8    0 0    0  16   0    0   1 0  -16  14 9    40  -2
            13   -38   6    0 0    0  15   0    0   1 0  -16  14 9    38  -4
            18    30 -60    0 0    0   2   0    0   0 0   -2   2 4   -30 -60
            """),
    RUSH(12, 0, false, Edge.FREE, 9, 9, """
            0     90 -60    0 0    0  20   0    0   0 0  -20  20 3   -90 -60
            1.6  150 -44    0 0    0  40   0    0   4 0  -50  44 3  -150 -44
            4    160 -30    0 0    0  46   0    0   8 0  -56  50 3  -160 -30
            8    158 -34    0 0    0  38   0    0   5 0  -40  38 3  -158 -34
            12   120 -70    0 0    0   6   0    0   0 0   -4   4 3  -120 -70
            """),
    LEAP(16, 0, false, Edge.FREE, 9, 9, """
            0     70 -60    0 0    0  12   0    0   0 0  -10  10 4   -70 -60
            3     60  60    0 0    0 -14   0    0   0 0   30  10 6   -60  60
            7     84  40    0 0    0   8   0    0   0 0   46  20 7   -84  40
            12    96  20    0 0    0  24   0    0   0 0   20  -8 6   -96  20
            16    70 -60    0 0    0   8   0    0   0 0   -4   4 4   -70 -60
            """),
    KNEEL(16, 0, false, Edge.FREE, 9, 9, """
            0     20 -50    0 0    0  12   0    0   0 0   -6   6 3   -40 -60
            3     10 -40    0 0   -8  40   0    0   4 0  -62  52 5   -90 -30
            5      6 -62    0 0  -12  50   0    0   6 0  -72  58 5  -110 -20
            11     6 -60    0 0  -12  48   0    0   6 0  -70  56 5  -110 -22
            16    20 -76    0 0    0   4   0    0   0 0   -4   4 3   -40 -76
            """),
    GRASP(16, 0, false, Edge.FREE, 9, 9, """
            0     40 -20    0 0    0  10   0    0   0 0   -4   4 6   -40 -20
            3     70  26    0 0    0  -8   0    0  -1 0    8  -6 8   -70  26
            5.6   62  30    0 0    0   2   0    0   3 0   -6   6 8   -62  30
            7.2   -4   2    0 0    0  30   0    0   8 0  -34  30 8     4   2
            11     2 -14    0 0    0  22   0    0   5 0  -26  22 7    -2 -14
            16    40 -70    0 0    0   2   0    0   0 0   -2   2 4   -40 -70
            """),

    // ---- Права кнопка: у кожної зброї свій характер ----
    PARRY(11, 0, true, Edge.ANY, 99, 99, """
            0     30 -24  -10 24   6   4   0    0   0 0    2  -2 4     0 0
            1.1   14   6  -66 36  22   0   0    0  -2 0   16 -14 7     0 0
            2.2   10  10  -72 32  26  -2   0    0  -3 0   20 -18 8     0 0
            7.5   10   9  -70 32  25  -2   0    0  -3 0   20 -18 8     0 0
            11    44 -44   20  8   8   3   0    0   0 0    2  -2 4     0 0
            """),
    PARRIED(12, 10, false, Edge.ANY, 1.4f, 5.0f, """
            0     10  10  -72 32  26  -4   0    0  -4 0   24 -20 8   -30 -20
            1.3    2  24  -96 40  40 -10   2    0  -6 0   30 -26 8   -46 -10
            2.6   36  14  -10 14  16   4   2    0   0 0    6  -4 7   -60 -20
            3.8   92   6   96  4 -10  14   4    0   6 0  -20  18 6   -40 -34
            5.6  108   2  124  2 -16  14   4    0   6 0  -22  20 6   -34 -38
            12    70 -30   90  0  10   3   0    0   0 0    2  -2 4   -40 -60
            """),
    SOULS(16, 0, true, Edge.ANY, 99, 99, """
            0     40 -30   40 10  10   6   0    0   0 0    2  -2 5     0 0
            2.4   16  -6    8 62   0  20   0    0   0 0  -14  12 8     0 0
            4.4   10  58    2 86   0 -18   0    0   0 3   12 -10 9     0 0
            10    10  54    2 86   0 -15   0    0   0 2   10  -8 9     0 0
            16    34 -34   30 14   6   5   0    0   0 0    2  -2 5     0 0
            """),
    HAUL(16, 0, true, Edge.ANY, 99, 99, """
            0      2 -12    0  0 -28  26  -4    0  12 0  -46  40 6     0 0
            2.4    0   6    0  4 -22  46  -2    0  10 3  -62  28 4     0 0
            11     0   8    0  4 -22  46  -2    0  10 3  -64  34 4     0 0
            16    40 -44    0  4  10   8   0    0   0 0   -4   4 5     0 0
            """),
    CHARGE(12, 0, false, Edge.FREE, 99, 99, """
            0     40 -50    0 0   24   8   0    0   0 0    6  -8 5   -24   8
            2.5  126 -50    0 0   44  13   3    0  -3 0   24 -22 8   -12  16
            5    134 -48    0 0   50  15   3    0  -4 0   28 -26 9   -10  18
            8    134 -48    0 0   50  15   3    0  -4 0   28 -26 9   -10  18
            12    40 -50    0 0   20   6   0    0   0 0    4  -4 5   -30   0
            """),
    PUNCH(14, 0, false, Edge.FREE, 0.3f, 4.2f, """
            0    124 -48    0 0   46  15   3    0  -3 0   26 -24 9   -10  18
            0.9   40 -24    0 0    4  20  -2    0   8 0  -20  18 7   -46  -8
            1.8   -8   6    0 0  -44  27  -6    0  16 0  -48  44 7   -84 -46
            6     -8   6    0 0  -46  27  -6    0  16 0  -48  44 7   -86 -48
            14    26 -34    0 0  -10   6   0    0   0 0   -4   4 4   -40 -20
            """),

    // ---- Перетікання: старе лезо тане в замаху, нове б'є ----
    MORPH_SCYTHE(15, 6, true, Edge.LEADS, 1.6f, 8.8f, """
            0     70 -20   90 0   20   8   0    0   0 0    4  -4 5     0 0
            1.6  108 -22  160 0   46  12  -4  -40   0 0   12 -10 10    0 0
            3.4   84 -14  106 0   22   8   0   90   2 4   14 -12 13    0 0
            5.4   70 -12   86 0    8   6   0  240   4 5    8  -6 13    0 0
            7.2   20 -26   24 0  -20  18  -4  350   7 2  -22  20 10    0 0
            8.8  -50 -26  -64 0  -42  23  -7  362   9 0  -36  32 9     0 0
            11.5 -52 -24  -76 0  -38  16  -6  360   7 0  -28  24 8     0 0
            15   -10 -34  -10 0  -10   8   0  360   0 0   -4   4 5     0 0
            """),
    MORPH_SWORD(14, 90, true, Edge.ANY, 2.4f, 5.8f, """
            0     44   0   60 0    0  12   0    0   0 2   10  -8 5     0 0
            2.0  142   8  226 0   14 -26   2    0   4 11  42 -22 6     0 0
            3.3  108   6  156 0    8 -12   0    0   8 11  22  -6 6     0 0
            4.4   36   2   42 0    0  22   0    0  11 4  -34  28 7     0 0
            5.3  -20   0  -30 0   -6  40   0    0  12 0  -52  46 8     0 0
            6.6  -28   0  -48 0   -8  42   0    0  12 0  -54  48 8     0 0
            10   -24   0  -40 0   -6  32   0    0   7 0  -36  32 6     0 0
            14   -20   0  -24 0    0   6   0    0   0 0   -6   6 3     0 0
            """),
    MORPH_SPEAR(14, 0, true, Edge.ANY, 3.4f, 6.6f, """
            0     60 -20  120 0   20   6   0    0   0 0    4  -4 5     0 0
            1.6   82 -10  210 0   30   0   2  -70   0 3   10  -8 9     0 0
            3.2   66 -22  300 0   26   6   0 -230   3 4    4  -2 10    0 0
            4.6   10 -14  354 0  -18  24  -3 -350  12 0  -40  36 7     0 0
            5.6   -2 -12  360 0  -30  28  -4 -360  15 0  -50  46 7     0 0
            8     -2 -12  360 0  -30  28  -4 -360  15 0  -50  46 7     0 0
            10.5  30 -32  359 0   -4  15  -2 -360   7 0  -26  24 6     0 0
            14    62 -58  358 4   20   5   0 -360   0 0    2  -2 5     0 0
            """),
    MORPH_BOW(15, 0, false, Edge.FREE, 99, 99, """
            0     30 -10    0 0    0  12   0    0   2 0  -10  10 5   -30 -10
            2      6  10    0 0   30 -14   0    0  -4 8   34  46 6    20   8
            5      2   8    0 0   40 -12   0    0  -8 9   26  40 7    40   4
            9      2   4    0 0   38   8   0    0  -4 0  -34  38 9    44   0
            15    30 -40    0 0   10   4   0    0   0 0   -4   4 5   -10 -50
            """),

    // ---- Рух: таблиці в Steps ----
    ROLL_FORWARD(12, 0, false, Edge.FREE, 99, 99, Steps.ROLL), ROLL_BACK(12.5f, 0, false, Edge.FREE, 99, 99, Steps.ROLL_BACK),
    ROLL_LEFT(12, 0, false, Edge.FREE, 99, 99, Steps.ROLL_LEFT), ROLL_RIGHT(12, 0, false, Edge.FREE, 99, 99, Steps.ROLL_RIGHT),
    DASH(9, 0, false, Edge.FREE, 99, 99, Steps.DASH), DASH_BACK(9, 0, false, Edge.FREE, 99, 99, Steps.DASH_BACK),
    DASH_LEFT(9, 0, false, Edge.FREE, 99, 99, Steps.DASH_LEFT), DASH_RIGHT(9, 0, false, Edge.FREE, 99, 99, Steps.DASH_RIGHT),
    SLIDE(10, 0, false, Edge.FREE, 99, 99, Steps.SLIDE), KIP(10, 0, false, Edge.FREE, 99, 99, Steps.KIP), WALL_JUMP(10, 0, false, Edge.FREE, 99, 99, Steps.WALL_JUMP),

    // ---- Удари з руху: одна рука, держак, коса, кулаки ----
    JUMP_ONE(12, 90, false, Edge.ANY, 1.6f, 5.4f, Steps.HIT_JUMP), JUMP_POLE(12, 90, true, Edge.ANY, 1.6f, 5.4f, Steps.HIT_JUMP),
    JUMP_SCYTHE(12, 90, true, Edge.LEADS, 1.6f, 5.4f, Steps.HIT_JUMP), JUMP_FIST(11, 0, false, Edge.FREE, 1.6f, 4.6f, Steps.FIST_JUMP),
    FALL_ONE(14, 90, true, Edge.ANY, 4.1f, 6.4f, Steps.HIT_FALL), FALL_POLE(14, 90, true, Edge.ANY, 4.1f, 6.4f, Steps.HIT_FALL),
    FALL_SCYTHE(14, 90, true, Edge.LEADS, 4.1f, 6.4f, Steps.HIT_FALL), FALL_FIST(14, 0, false, Edge.FREE, 4.1f, 6.0f, Steps.FIST_FALL),
    CROUCH_ONE(12, -6, false, Edge.ANY, 1.7f, 7.8f, Steps.HIT_CROUCH), CROUCH_POLE(12, -6, true, Edge.ANY, 1.7f, 7.8f, Steps.HIT_CROUCH),
    CROUCH_SCYTHE(12, -6, true, Edge.LEADS, 1.7f, 7.8f, Steps.HIT_CROUCH), CROUCH_FIST(10, 0, false, Edge.FREE, 1.7f, 6.2f, Steps.FIST_CROUCH),
    PRONE_ONE(9, 0, false, Edge.ANY, 1.4f, 3.8f, Steps.HIT_PRONE), PRONE_POLE(9, 0, false, Edge.ANY, 1.4f, 3.8f, Steps.HIT_PRONE),
    PRONE_SCYTHE(9, 0, false, Edge.LEADS, 1.4f, 3.8f, Steps.HIT_PRONE), PRONE_FIST(8, 0, false, Edge.FREE, 1.2f, 2.8f, Steps.FIST_PRONE),
    RUN_ONE(12, -8, false, Edge.ANY, 1.6f, 4.6f, Steps.HIT_RUN), RUN_POLE(12, -8, true, Edge.ANY, 1.6f, 4.6f, Steps.HIT_RUN),
    RUN_SCYTHE(12, -8, true, Edge.LEADS, 1.6f, 4.6f, Steps.HIT_RUN), RUN_FIST(10, 0, false, Edge.FREE, 1.4f, 4.0f, Steps.FIST_RUN),
    ROLL_ONE(9, -34, false, Edge.ANY, 1.1f, 3.6f, Steps.HIT_ROLL), ROLL_POLE(9, -34, true, Edge.ANY, 1.1f, 3.6f, Steps.HIT_ROLL),
    ROLL_SCYTHE(9, -34, true, Edge.LEADS, 1.1f, 3.6f, Steps.HIT_ROLL), ROLL_FIST(9, 0, false, Edge.FREE, 1.0f, 3.4f, Steps.FIST_ROLL),
    SLIDE_ONE(9, 6, false, Edge.ANY, 1.2f, 4.0f, Steps.HIT_SLIDE), SLIDE_POLE(9, 6, false, Edge.ANY, 1.2f, 4.0f, Steps.HIT_SLIDE),
    SLIDE_SCYTHE(9, 6, false, Edge.LEADS, 1.2f, 4.0f, Steps.HIT_SLIDE), SLIDE_FIST(10, 0, false, Edge.FREE, 1.2f, 4.0f, Steps.FIST_SLIDE),
    DASH_ONE(12, 0, false, Edge.ANY, 0.9f, 8.0f, Steps.HIT_DASH), DASH_POLE(12, 0, true, Edge.ANY, 0.9f, 8.0f, Steps.HIT_DASH),
    DASH_SCYTHE(12, 0, true, Edge.LEADS, 0.9f, 8.0f, Steps.HIT_DASH), DASH_FIST(10, 0, false, Edge.FREE, 1.2f, 4.6f, Steps.FIST_DASH),

    // ---- Нова зброя з'являється ----
    DRAW_BLADE(13, 20, false, Edge.ANY, 4.4f, 7.4f, Steps.DRAW_BLADE), DRAW_POLE(13, 0, false, Edge.ANY, 99, 99, Steps.DRAW_POLE), DRAW_FIST(12, 0, false, Edge.FREE, 99, 99, Steps.DRAW_FIST), DRAW_BOW(13, 0, false, Edge.FREE, 99, 99, Steps.DRAW_BOW);

    /** Куди дивиться ріжуче лезо: будь-як (двосічне), уперед за рухом, чи зброя лежить у руці як звичайно. */
    public enum Edge {ANY, LEADS, FREE}

    static final int ARM = 1, LIFT = 2, BLADE = 3, BLADE_LIFT = 4, YAW = 5, PITCH = 6, ROLL = 7, ROOT = 8, STEP = 9, HOP = 10, LEG_R = 11, LEG_L = 12, SPREAD = 13, OFF = 14, OFF_LIFT = 15,
            /** Необов'язкові стовпчики: присід у пікселях, згин ліктів і колін у градусах, перевертання всього тіла. */
            SINK = 16, ELBOW = 17, OFF_ELBOW = 18, KNEE_R = 19, KNEE_L = 20, TUMBLE = 21, COLUMNS = 22;

    /** Частини скелета в масиві пози: по шість чисел - опорна точка й кути. */
    static final int HEAD = 0, BODY = 6, RIGHT_ARM = 12, LEFT_ARM = 18, RIGHT_LEG = 24, LEFT_LEG = 30, BEND_RIGHT = 36, BEND_LEFT = 37, KNEE_RIGHT = 38, KNEE_LEFT = 39,
            /** Кути таза в осях моделі й згин хребта, який із них виходить: див. Spine. */
            PELVIS = 40, SPINE = 43, SIZE = 46;

    /** На скільки тіків таз випереджає плечі, а вільна рука відстає від них. */
    private static final float LEAD = 0.55f, LAG = 0.45f;

    final float tilt;
    /** Скільки триває рух, коли лезо в русі, і мить, коли воно торкається ворога; -1 - це не удар. */
    float ticks, cutFrom, cutTo, contact;
    final boolean both;
    final Edge edge;
    private final float[][] keys, slopes;
    private boolean tumbles, whole;

    Moves(float ticks, float tilt, boolean both, Edge edge, float cutFrom, float cutTo, String table) {
        this.ticks = ticks;
        this.tilt = rad(tilt);
        this.both = both;
        this.edge = edge;
        this.cutFrom = cutFrom;
        this.cutTo = cutTo;
        List<float[]> rows = new ArrayList<>();
        for (String line : table.strip().split("\n")) {
            String[] cells = line.strip().split("\\s+");
            float[] row = new float[COLUMNS];
            for (int i = 0; i < cells.length; i++) row[i] = Float.parseFloat(cells[i]);
            if (cells.length <= SINK) flex(row);
            else whole = true;
            rows.add(row);
        }
        for (float[] row : rows) tumbles |= row[TUMBLE] != 0;
        keys = rows.toArray(new float[0][]);
        slopes = slopes(keys);
        contact = front();
        float want = wanted();
        if (contact <= 0 || want <= 0) return;
        // Замах стискається чи розтягується так, щоб лезо торкалось ворога в домовлену мить, а решта руху йде своєю швидкістю
        float was = contact;
        for (float[] row : keys) row[0] = retime(row[0], was, want);
        this.ticks = retime(ticks, was, want);
        this.cutFrom = retime(cutFrom, was, want);
        this.cutTo = retime(cutTo, was, want);
        contact = want;
        System.arraycopy(slopes(keys), 0, slopes, 0, slopes.length);
    }

    private static float retime(float t, float was, float want) {
        return t <= was ? t * want / was : t - was + want;
    }

    /** Коли удар має влучати; ті самі числа, що й у ShadowWeapon.contact, плюс частка тіка на дорогу до сервера. */
    private float wanted() {
        String n = name();
        if (n.startsWith("FALL_") || n.startsWith("PUNCH")) return 0;
        if (n.startsWith("SCYTHE_") || n.equals("MORPH_SCYTHE") || n.equals("MORPH_SWORD")) return 4.3f;
        if (n.startsWith("SWORD_") || n.startsWith("SPEAR_") || n.equals("SLAM") || n.equals("MORPH_SPEAR")) return 3.3f;
        if (!fists() && (n.startsWith("JUMP_") || n.startsWith("CROUCH_") || n.startsWith("RUN_"))) return 3.3f;
        return 2.3f;
    }

    /** Мить, коли лезо вперше проходить перед тілом, а для уколів і кулаків - коли рука вже дотягнулась. */
    private float front() {
        if (cutTo > 50 || cutFrom > 8.5f || name().startsWith("DRAW_") || name().equals("PARRIED")) return -1;
        float far = 0, reach = -1, from = cutFrom * 0.7f;
        for (float t = 0; t < cutTo + 1; t += 0.05f) far = Math.max(far, sample(t)[STEP]);
        for (float t = from; far > 2 && reach < 0 && t < cutTo + 1; t += 0.05f) if (sample(t)[STEP] > 0.72f * far) reach = t;
        if (reach > 0 && (edge == Edge.FREE || thrusts())) return reach;
        for (float t = from + 0.05f; t <= cutTo + 0.8f; t += 0.05f) {
            float a = angle(t - 0.05f), b = angle(t);
            for (int turn = -720; turn <= 720; turn += 360) if (a != b && (a - turn) * (b - turn) <= 0) return t;
        }
        return reach > 0 ? reach : (cutFrom + cutTo) / 2;
    }

    private float angle(float t) {
        float[] k = sample(t);
        return tilt > 1.4f ? k[ARM] - 15 : k[ARM] - k[ROOT];
    }

    /** Де згин не записаний, тіло здогадується само: у замаху лікоть зігнутий, в ударі рука розпрямляється, а випад опускає стегна. */
    private void flex(float[] row) {
        float t = row[0], far = cutFrom > 50 ? 0 : clamp((t - cutFrom + 0.4f) / 1.3f, 0, 1) * clamp((cutTo + 2.2f - t) / 2.2f, 0, 1), ends = t == 0 || t >= ticks ? 0 : 1;
        row[SINK] = ends * (0.9f + 0.4f * Math.abs(row[STEP])) * (row[HOP] > 1 ? 0.2f : 1);
        row[ELBOW] = 74 - 66 * ease(far) - (1 - ends) * 44;
        row[OFF_ELBOW] = 58 - 26 * ease(far) - (1 - ends) * 34;
        float air = clamp(row[HOP] / 6, 0, 1);
        row[KNEE_R] = 12 + 62 * air * clamp(row[LEG_R] / 20 + 0.6f, 0, 1.3f);
        row[KNEE_L] = 12 + 62 * air * clamp(row[LEG_L] / 20 + 0.6f, 0, 1.3f);
    }

    boolean cuts() {
        return edge != Edge.FREE;
    }

    /** Усе тіло перевертається: перекат, сальто, підкат. */
    boolean tumbles() {
        return tumbles;
    }

    /** Рух, що займає все тіло разом із ногами, навіть коли гравець біжить чи летить. */
    boolean whole() {
        return whole;
    }

    /** Нова зброя з'являється в руках. */
    boolean draws() {
        return name().startsWith("DRAW_");
    }

    /** Чи б'ють цим кулаки. */
    boolean fists() {
        return name().endsWith("_FIST");
    }

    /** Укол: слід тягнеться лінією, а не дугою. */
    boolean thrusts() {
        return switch (name()) {
            case "DAGGER_3", "SPEAR_1", "SPEAR_2", "MORPH_SPEAR" -> true;
            default -> false;
        };
    }

    /** Куди від першого лиця дивиться рука в жесті, в осях камери. */
    float[] gesture(float tick, boolean off) {
        float[] k = sample(tick), d = off ? direction(k[OFF], k[OFF_LIFT], 0, 0) : direction(k[ARM], k[LIFT], tilt, 0);
        return new float[]{-d[0], -d[1], d[2]};
    }

    // ---- Монотонна кубічна інтерполяція: без ривків у ключах і без перельотів ----

    private static float[][] slopes(float[][] k) {
        int n = k.length;
        float[][] m = new float[n][COLUMNS];
        for (int c = 1; c < COLUMNS; c++) {
            for (int i = 1; i < n - 1; i++) {
                float h0 = k[i][0] - k[i - 1][0], h1 = k[i + 1][0] - k[i][0];
                float d0 = (k[i][c] - k[i - 1][c]) / h0, d1 = (k[i + 1][c] - k[i][c]) / h1;
                if (d0 * d1 <= 0) continue;
                float w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
                m[i][c] = (w0 + w1) / (w0 / d0 + w1 / d1);
            }
        }
        return m;
    }

    float[] sample(float tick) {
        int n = keys.length, i = 0;
        tick = clamp(tick, 0, ticks);
        while (i < n - 2 && tick > keys[i + 1][0]) i++;
        float h = keys[i + 1][0] - keys[i][0], t = clamp((tick - keys[i][0]) / h, 0, 1), u = 1 - t;
        float[] out = new float[COLUMNS];
        for (int c = 1; c < COLUMNS; c++) {
            out[c] = (1 + 2 * t) * u * u * keys[i][c] + t * u * u * h * slopes[i][c] + t * t * (3 - 2 * t) * keys[i + 1][c] - t * t * u * h * slopes[i + 1][c];
        }
        return out;
    }

    /** Сила руху: швидко входить і м'яко відпускає. */
    float weight(float tick) {
        float in = clamp(tick / 1.3f, 0, 1), out = clamp((ticks - tick) / (ticks * 0.34f), 0, 1);
        return ease(in) * ease(out);
    }

    // ---- Напрями у просторі моделі: x ліворуч, y вниз, z назад ----

    /** aim - нахил погляду: удар летить туди, куди дивляться. */
    private static float[] direction(float angle, float lift, float tilt, float aim) {
        float a = rad(angle), l = rad(lift), ca = cos(a), sa = sin(a), cl = cos(l), sl = sin(l), ct = cos(tilt), st = sin(tilt);
        float forward = ca * cl, right = sa * cl * ct - sl * st, up = sa * cl * st + sl * ct;
        float f = forward * cos(aim) + up * sin(aim), u = up * cos(aim) - forward * sin(aim);
        return new float[]{-right, -u, -f};
    }

    private static float[] normal(float tilt, float aim) {
        return direction(0, 90, tilt, aim);
    }

    /** Кути руки, що дивиться в напрямі d. */
    private static float[] angles(float[] d, boolean over) {
        float pitch = -(float) Math.acos(clamp(d[1], -1, 1)), yaw = (float) Math.atan2(-d[0], -d[2]);
        if (over && Math.abs(yaw) > 1.75f) {
            pitch = -pitch - 2 * PI;
            yaw -= Math.signum(yaw) * PI;
        }
        return new float[]{pitch, yaw};
    }

    /**
     * Накладає рух на позу. Торс гнеться в поясі, тому голова й плечі їдуть разом із ним, а ноги лишаються на місці.
     */
    void apply(float[] pose, float[] base, float tick, float weight, float legs, float aim) {
        if (weight <= 0.001f) return;
        float[] k = sample(tick);
        aim = level(k, aim);
        float yaw = rad(k[YAW]), pitch = rad(k[PITCH]), roll = rad(k[ROLL]);
        torso(pose, base, weight, pitch, yaw, roll);
        // Удар починається зі стегон: таз повертається раніше за плечі, а ті вже тягнуть руку
        float[] lead = sample(Math.min(ticks, tick + LEAD));
        pose[PELVIS] += rad(lead[PITCH] - k[PITCH]) * 0.3f * weight;
        pose[PELVIS + 1] += rad(lead[YAW] - k[YAW]) * 0.6f * weight;
        // Голова хилиться за тілом, але очі тримають ціль
        pose[HEAD + 3] += pitch * 0.16f * weight;
        pose[HEAD + 5] += (roll * 0.5f - yaw * 0.1f) * weight;

        float[] arm = angles(direction(k[ARM], k[LIFT], tilt, aim), tilt > 1);
        arm(pose, RIGHT_ARM, weight, arm[0], arm[1], 0, rad(k[ELBOW]));
        if (!both) {
            // Вільна рука не робить нічого сама: її тягне за собою тіло, тому вона завжди трохи спізнюється, а передпліччя - ще більше
            float[] late = fists() || edge == Edge.FREE ? k : sample(Math.max(0, tick - LAG)), loose = fists() || edge == Edge.FREE ? k : sample(Math.max(0, tick - 2 * LAG));
            float[] off = angles(direction(late[OFF], late[OFF_LIFT], 0, aim * 0.5f), Math.abs(late[OFF_LIFT]) > 60);
            arm(pose, LEFT_ARM, weight, off[0], off[1], 0, rad(loose[OFF_ELBOW]));
        }
        pose[KNEE_RIGHT] += (rad(k[KNEE_R]) - pose[KNEE_RIGHT]) * weight * legs;
        pose[KNEE_LEFT] += (rad(k[KNEE_L]) - pose[KNEE_LEFT]) * weight * legs;
        angle(pose, RIGHT_LEG, weight * legs, rad(k[LEG_R]), 0.05f, rad(k[SPREAD]));
        angle(pose, LEFT_LEG, weight * legs, rad(k[LEG_L]), -0.05f, -rad(k[SPREAD]));
    }

    /** Тіло відкинулось чи нахилилось, а лезо однаково йде вздовж землі. */
    private float level(float[] k, float aim) {
        return tumbles && cuts() ? aim - rad(k[TUMBLE]) : aim;
    }

    /** Згин у поясі: стегна на місці, шия й плечі їдуть. */
    static void torso(float[] pose, float[] base, float w, float pitch, float yaw, float roll) {
        float[] r = euler(pitch, yaw, roll), neck = mul(r, 0, 12, 0);
        float nx = -neck[0], ny = 12 - neck[1], nz = -neck[2];
        float[] rs = mul(r, -5, 2, 0), ls = mul(r, 5, 2, 0);
        pivot(pose, base, BODY, w, nx, ny, nz);
        angle(pose, BODY, w, pitch, yaw, roll);
        pose[PELVIS] += (pitch * Spine.PITCH - pose[PELVIS]) * w;
        pose[PELVIS + 1] += (yaw * Spine.YAW - pose[PELVIS + 1]) * w;
        pose[PELVIS + 2] += (roll * Spine.ROLL - pose[PELVIS + 2]) * w;
        pivot(pose, base, HEAD, w, nx, ny, nz);
        pivot(pose, base, RIGHT_ARM, w, nx + rs[0], ny + rs[1], nz + rs[2]);
        pivot(pose, base, LEFT_ARM, w, nx + ls[0], ny + ls[1], nz + ls[2]);
    }

    /** Плече й передпліччя в пікселях: від опори до ліктя й від ліктя до долоні. */
    static final float UPPER = 4, FORE = 6, THIGH = 6, SHIN = 6;

    /** На скільки відходить плече, коли лікоть зігнутий на flex, а долоня лишилась на тому самому напрямі. */
    private static float drop(float flex) {
        return (float) Math.atan2(FORE * sin(flex), UPPER + FORE * cos(flex));
    }

    /** Рука дивиться долонею туди, куди вказують кути, а лікоть зігнутий на flex. */
    static void arm(float[] pose, int arm, float w, float pitch, float yaw, float roll, float flex) {
        int bend = arm == RIGHT_ARM ? BEND_RIGHT : BEND_LEFT;
        pose[arm + 3] -= drop(-pose[bend]);
        angle(pose, arm, w, pitch, yaw, roll);
        pose[bend] += (-flex - pose[bend]) * w;
        pose[arm + 3] += drop(-pose[bend]);
    }

    /**
     * Кінцівка за двома напрямами: near - плече чи стегно, far - передпліччя чи гомілка. Повертає {нахил, поворот, крен, згин}.
     * Коліно гнеться назад, лікоть - уперед, тож far лягає саме туди, куди показано.
     */
    static float[] limb(float[] near, float[] far, boolean arm) {
        float[] y = near.clone(), z = far.clone();
        normalize(y);
        normalize(z);
        float dot = clamp(y[0] * z[0] + y[1] * z[1] + y[2] * z[2], -1, 1), bend = (float) Math.acos(dot);
        for (int i = 0; i < 3; i++) z[i] = (z[i] - y[i] * dot) * (arm ? -1 : 1);
        normalize(z);
        float[] x = cross(y, z);
        return new float[]{(float) Math.atan2(y[2], z[2]), (float) Math.asin(clamp(-x[2], -1, 1)), (float) Math.atan2(x[1], x[0]), arm ? -bend : bend};
    }

    /** Друга рука тягнеться до держака: point - де його тримати, у пікселях моделі. Лікоть згинається рівно на стільки, щоб дістати. */
    static void reach(float[] pose, int arm, float w, float[] point) {
        float[] d = {point[0] - pose[arm], point[1] - pose[arm + 1], point[2] - pose[arm + 2]};
        float far = clamp((float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]), 4.5f, UPPER + FORE - 0.01f);
        normalize(d);
        float[] a = angles(d, false);
        arm(pose, arm, w, a[0], a[1], 0, (float) Math.acos(clamp((far * far - UPPER * UPPER - FORE * FORE) / (2 * UPPER * FORE), -1, 1)));
    }

    /**
     * Стопи на землі: стегна опускаються на sink, а коліна згинаються настільки, щоб нога дістала туди ж, куди й пряма.
     * ground - де земля в осях моделі, у пікселях.
     */
    static void plant(float[] pose, float ground, float sink, float w) {
        for (int i = HEAD; i <= LEFT_LEG; i += 6) pose[i + 1] += sink;
        if (w <= 0.01f) return;
        for (int i = RIGHT_LEG; i <= LEFT_LEG; i += 6) {
            int knee = i == RIGHT_LEG ? KNEE_RIGHT : KNEE_LEFT;
            float pitch = pose[i + 3], roll = pose[i + 5], back = 12 * sin(pitch), high = Math.max(2, ground - pose[i + 1]) / Math.max(0.4f, cos(roll));
            float far = clamp((float) Math.sqrt(back * back + high * high), 3, 11.98f), flex = 2 * (float) Math.acos(far / 12);
            pose[i + 3] += ((float) Math.atan2(back, high) - flex / 2 - pitch) * w;
            pose[knee] += (flex - pose[knee]) * w;
        }
    }

    /**
     * Куди має дивитися лезо й куди його різучий край: {лезо xyz, край xyz}.
     * rest - як вони лежали б у руці самі.
     */
    float[] blade(float tick, float weight, float aim, float[] rest) {
        float[] k = sample(tick);
        aim = level(k, aim);
        float[] b = direction(k[BLADE], k[BLADE_LIFT], tilt, aim), n = normal(tilt, aim);
        float[] e = cross(n, b); // напрям зростання кута з точністю до знака
        float[] plus = direction(k[BLADE] + 5, k[BLADE_LIFT], tilt, aim);
        float ahead = (plus[0] - b[0]) * e[0] + (plus[1] - b[1]) * e[1] + (plus[2] - b[2]) * e[2];
        float sign;
        if (edge == Edge.LEADS) {
            float mid = (cutFrom + cutTo) / 2, move = sample(mid + 0.3f)[BLADE] - sample(mid - 0.3f)[BLADE];
            sign = Math.signum(move * ahead);
        } else {
            sign = e[0] * rest[3] + e[1] * rest[4] + e[2] * rest[5] >= 0 ? 1 : -1;
        }
        float[] out = new float[6];
        for (int i = 0; i < 3; i++) {
            out[i] = rest[i] + (b[i] - rest[i]) * weight;
            out[i + 3] = rest[i + 3] + (e[i] * sign - rest[i + 3]) * weight;
        }
        return out;
    }

    /** Поворот 3x3 (рядками), що переводить пару (a0, e0) у пару (a, e). */
    static float[] align(float[] a0, float[] e0, float[] a, float[] e) {
        float[][] from = basis(a0, e0), to = basis(a, e);
        float[] m = new float[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int v = 0; v < 3; v++) m[i * 3 + j] += to[v][i] * from[v][j];
        return m;
    }

    private static float[][] basis(float[] a, float[] e) {
        float[] x = a.clone();
        normalize(x);
        float d = x[0] * e[0] + x[1] * e[1] + x[2] * e[2];
        float[] y = {e[0] - x[0] * d, e[1] - x[1] * d, e[2] - x[2] * d};
        if (y[0] * y[0] + y[1] * y[1] + y[2] * y[2] < 1e-6f) y = Math.abs(x[1]) < 0.9f ? cross(x, new float[]{0, 1, 0}) : cross(x, new float[]{1, 0, 0});
        normalize(y);
        return new float[][]{x, y, cross(x, y)};
    }

    /** Вага руху від першого лиця: щойно удар завершився, зброя повертається на місце. */
    float viewWeight(float tick) {
        float end = cuts() && cutTo < ticks ? cutTo + 0.6f : ticks * 0.68f;
        return ease(clamp(tick / 1.1f, 0, 1)) * ease(clamp((end + Math.min(5, ticks - end) - tick) / Math.min(5, ticks - end), 0, 1));
    }

    /**
     * Від першого лиця: положення кисті й напрям леза в осях камери (x праворуч, y вгору, z до ока).
     * Повертає {кисть xyz, лезо xyz, край xyz}.
     */
    float[] view(float tick) {
        // Парирування: лезо лягає впоперек, просто перед очима
        if (this == PARRY) return new float[]{0.36f, -0.27f + 0.02f * (float) Math.exp(-tick), -0.72f, -0.9f, 0.4f, -0.14f, 0.4f, 0.9f, 0.1f};
        float[] k = sample(tick);
        if (thrusts() && this != MORPH_SPEAR) return stab(k);
        boolean down = tilt > 1, spins = !down && keys[keys.length - 1][ROOT] != 0;
        boolean reap = edge == Edge.LEADS && !down && !spins;
        float plane = down ? 1.12f : reap ? tilt + 0.62f : tilt * 1.25f; // коса перед очима йде навскоси: так видно весь серп, а не ребро
        // Оберт око бачить по-справжньому: лезо пролітає перед ним, зникає за спиною і повертається
        float arm = spins ? k[ARM] - k[ROOT] : k[ARM] * (down ? 0.62f : 0.46f), blade = spins ? k[BLADE] - k[ROOT] : k[BLADE] * (down ? 0.7f : 0.62f);
        if (down) { // занесена зброя стоїть над головою, а не ховається за нею
            arm = soften(arm, -60, 48, 12);
            blade = soften(blade, -60, 78, 22);
        }
        float[] h = direction(arm, k[LIFT] * 0.4f, plane, 0), b = direction(blade, k[BLADE_LIFT] + (down ? 0 : 12), plane, 0), e = cross(normal(plane, 0), b);
        float mid = (cutFrom + cutTo) / 2, sign = edge == Edge.LEADS ? -Math.signum(sample(mid + 0.3f)[BLADE] - sample(mid - 0.3f)[BLADE]) : 1;
        float far = both && !down && !spins ? 0.46f + 0.36f * k[STEP] / 14 : 0.6f, sx = down ? 0.16f : both ? 0.06f : 0.1f, sy = down ? -0.5f : spins ? -0.3f : reap ? -0.26f : -0.4f, sz = spins ? -0.05f : down && both ? -0.56f : -0.24f;
        float x = sx - h[0] * far, y = sy - h[1] * far * 0.75f, up = -b[1];
        if (!spins && !down) { // удар проходить крізь кадр, а не під ним
            y = soften(y, -0.4f, 0.02f, 0.13f);
            x = soften(x, -0.34f, 0.5f, 0.2f);
            up = soften(up, thrusts() ? -0.05f : -0.02f, 0.95f, 0.3f);
        } else if (down) y = soften(y, -0.44f, 0.2f, 0.14f);
        return new float[]{x, y, sz + h[2] * far, -b[0], up, b[2], -e[0] * sign, -e[1] * sign, e[2] * sign};
    }

    /** Укол від першого лиця: зброя відходить до плеча, а тоді летить уперед, у саме перехрестя, провертаючись навколо себе. */
    private float[] stab(float[] k) {
        float go = 1 - ease(clamp(k[ARM] / keys[1][ARM], 0, 1)), low = this == SPEAR_2 ? 1 : 0, turn = rad(-70 + 125 * go) * (low > 0 ? -1 : 1);
        // Держак іде з-під руки просто в перехрестя: так видно, як він росте вперед, а не сам лише кінець
        float[] hand = {mix(go, 0.62f, both ? 0.25f : 0.2f), mix(go, -0.4f - 0.16f * low, both ? -0.37f : -0.27f), mix(go, -0.16f, both ? -0.98f : -1.02f)};
        float[] b = {mix(go, -0.5f, -0.15f), mix(go, 0.22f + 0.24f * low, both ? 0.21f : 0.17f), -1}, side = {0.86f, 0.5f, 0.1f};
        normalize(b);
        float[] n = cross(b, side);
        normalize(n);
        float[] flat = cross(n, b);
        float c = cos(turn), s = sin(turn);
        return new float[]{hand[0], hand[1], hand[2], b[0], b[1], b[2], flat[0] * c + n[0] * s, flat[1] * c + n[1] * s, flat[2] * c + n[2] * s};
    }

    private static float mix(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /** У межах від lo до hi без змін, а далі м'яко гальмує, не заходячи за край більше ніж на give. */
    static float soften(float v, float lo, float hi, float give) {
        if (v < lo) return lo - give * (1 - (float) Math.exp((v - lo) / give));
        return v > hi ? hi + give * (1 - (float) Math.exp((hi - v) / give)) : v;
    }

    /** Дзеркало для шульги: сторони міняються місцями. */
    static void mirror(float[] p) {
        swap(p, RIGHT_ARM, LEFT_ARM);
        swap(p, RIGHT_LEG, LEFT_LEG);
        for (int i = BEND_RIGHT; i < PELVIS; i += 2) {
            float t = p[i];
            p[i] = p[i + 1];
            p[i + 1] = t;
        }
        for (int i = 0; i < BEND_RIGHT; i += 6) {
            p[i] = -p[i];
            p[i + 4] = -p[i + 4];
            p[i + 5] = -p[i + 5];
        }
        for (int i = PELVIS; i < SIZE; i++) if ((i - PELVIS) % 3 != 0) p[i] = -p[i];
    }

    private static void swap(float[] p, int a, int b) {
        for (int i = 0; i < 6; i++) {
            float t = p[a + i];
            p[a + i] = p[b + i];
            p[b + i] = t;
        }
    }

    /**
     * Руки не заходять у крила за спиною: рука, що тягнеться назад далі за межу, лягає вздовж тіла рівно настільки, щоб їх не торкнутись.
     */
    static void clearOfWings(float[] pose, int arm, float weight) {
        if (weight <= 0.01f) return;
        float body = pose[BODY + 4], pitch = pose[arm + 3], yaw = pose[arm + 4], roll = pose[arm + 5];
        float limit = 0.1f + (1 - weight) * 1.2f;
        if (back(pitch, yaw, roll, body) <= limit) return;
        float lo = 0, hi = 1;
        for (int i = 0; i < 9; i++) {
            float f = (lo + hi) / 2;
            if (back(pitch * f, body + (yaw - body) * f, roll * f, body) <= limit) lo = f;
            else hi = f;
        }
        pose[arm + 3] = pitch * lo;
        pose[arm + 4] = body + (yaw - body) * lo;
        pose[arm + 5] = roll * lo;
    }

    /** Наскільки кисть заходить за спину: 1 - просто назад. */
    private static float back(float pitch, float yaw, float roll, float body) {
        float[] d = mul(euler(pitch, yaw, roll), 0, 1, 0);
        return d[0] * sin(body) + d[2] * cos(body);
    }

    // ---- Дрібна математика ----

    private static void pivot(float[] p, float[] base, int part, float w, float x, float y, float z) {
        // База може бути зсунута (присідання), тому додається різниця зі звичайною опорою
        float bx = part == RIGHT_ARM ? -5 : part == LEFT_ARM ? 5 : 0, by = part == RIGHT_ARM || part == LEFT_ARM ? 2 : 0;
        p[part] += (base[part] + x - bx - p[part]) * w;
        p[part + 1] += (base[part + 1] + y - by - p[part + 1]) * w;
        p[part + 2] += (base[part + 2] + z - p[part + 2]) * w;
    }

    static void angle(float[] p, int part, float w, float pitch, float yaw, float roll) {
        p[part + 3] += (pitch - p[part + 3]) * w;
        p[part + 4] += (yaw - p[part + 4]) * w;
        p[part + 5] += (roll - p[part + 5]) * w;
    }

    /** Rz * Ry * Rx, як у ModelPart. */
    static float[] euler(float pitch, float yaw, float roll) {
        float cx = cos(pitch), sx = sin(pitch), cy = cos(yaw), sy = sin(yaw), cz = cos(roll), sz = sin(roll);
        return new float[]{cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
                sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
                -sy, cy * sx, cy * cx};
    }

    static float[] mul(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static void normalize(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1e-6f) return;
        v[0] /= l;
        v[1] /= l;
        v[2] /= l;
    }

    static final float PI = (float) Math.PI;

    static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    static float rad(float degrees) {
        return degrees * PI / 180;
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }
}
