package ua.shadowself.client;

/**
 * Шкура істоти з рідкої тіні: піксельна розгортка на коробках, яка тече. Чиста математика без жодної залежності від гри.
 * Малюнок рахується з місця пікселя на тілі, а не з його місця на аркуші, тому жилки переходять через ребра без розривів.
 */
abstract class Hide {
    static final int SIZE = 128, DROP = 64;
    static final int LEFT = 0, RIGHT = 1, TOP = 2, BOTTOM = 3, FRONT = 4, BACK = 5;
    /** Місця на аркуші, де лежить суцільний колір: шерсть від темної до світлої, світло, обладунок. */
    static final int COAT = 0, GLOW = 6, PLATE = 9, TONES = 13;
    /** Чиї це кольори: три покоління скакуна, чужі тіні з розломів, бунтівна тінь, Володар розломів, кит Безодні, та, що запалила світло. */
    static final int RIFT = 3, REBEL = 4, LORD = 5, WHALE = 6, FIRST = 7,
            DEER = 8, FOX = 9, CRANE = 10, JELLY = 11, SERPENT = 12, TURTLE = 13, HOUND = 14, EEL = 15,
            /** Ярмаркові барви: слонова кістка із золотом, рожеве, мʼятне, вощений папір, просвічений ізсередини. */
            GILT = 16, ROSE = 17, MINT = 18, PAPER = 19,
            /** Приручена гонча: та сама ніч, тільки очі вже теплі. */
            PAL = 20,
            /** Сліпий: камінь, що ніколи не бачив світла, і блідий вогник там, де він чує. */
            BLIND = 21,
            /** Назирець: чорне, як мокра земля, і личина зі старої кістки. */
            STALK = 22,
            /** Вудильник: дно без світла й один теплий вогник. */
            LURE = 23,
            /** Равлик: чорнильне тіло й хатинка з теплими вікнами. */
            SNAIL = 24,
            /** Кровник: попіл і стара тканина, а світяться в ньому лише рани, які лишив ти. */
            AVENGE = 25,
            /** Слідопит: мокра шерсть кольору бурі й бурштиновий ніс. */
            SNOUT = 26,
            /** Квочка: сливове пір'я й тепло під крилами. */
            BROOD = 27,
            /** Незримий: місячне скло. */
            UNSEEN = 28,
            /** Німота: сірий повстяний шмат, кістяні борозни замість лиця й бліде світло ковтнутих звуків у горлі. */
            MUM = 29,
            /** Підлідник: чорна вода, крига на хребті й сліпі бліді очі. */
            RIME = 30,
            /** Опудало: стара свита, мішковина й солома, а в прорізах жевріє. */
            STRAW = 31,
            /** Лічильник: чорнильне сукно, рахункове дерево й пергамент, а золотом світиться те, чого ще не відняли. */
            CLERK = 32,
            /** Нічний маляр: синя ніч блузи, а на ній усі фарби, яких він торкався. */
            DAUB = 33,
            /** Безіменний: чорний плащ і папір, на якому нічого не написано. */
            BLANK = 34,
            /** Ходульник: бурі лахи мандрівця, мішковина й ліхтар. */
            STRIDE = 35,
            /** Повітряна куля: нічне сукно, старий шовк і плетений кошик. */
            SILK = 36,
            /** Водолаз: гнила парусина, мідь із патиною, а з віконця світить зелена глибина. */
            COPPER = 37,
            /** Риба-острів: мул, мох і бліде черево, а око старше за море. */
            BREAM = 38,
            /** Дві голови: зшита шкура, стара кістка й свіжі ясна. */
            ETTIN = 39,
            /** Кузня: кіптява, цегла, заліззя й жар. */
            HEARTH = 40,
            /** Грозова медуза: хмара, синій струм і бліді руки на кінцях щупалець. */
            STORM = 41,
            /** Колекціонер: запилений оксамит, темне дерево й слонова кістка. */
            VELVET = 42,
            /** Те, що тягне з того боку: ясна, зуби й жовті очі в темряві. */
            GULLET = 43, KINDS = 44;

    static final int[][] FUR = {{0x0E0A18, 0x181227, 0x241B3B, 0x322653, 0x44336F, 0x5A4690}, {0x14090C, 0x210E13, 0x30161D, 0x441F29, 0x592A36, 0x733A46}, {0x0E090A, 0x1A1112, 0x2A1B19, 0x3E2920, 0x583B2A, 0x7A563A},
            {0x060D0E, 0x0B1819, 0x112627, 0x1A393A, 0x265250, 0x37706B}, {0x0B0608, 0x150A0E, 0x221017, 0x341721, 0x4B2130, 0x672F43}, {0x07080F, 0x0E1120, 0x161B33, 0x222A4C, 0x333F6B, 0x4A5A90}, {0x080612, 0x100C20, 0x1A1433, 0x271E4C, 0x382B69, 0x4F3F8E}, {0x8A5A2E, 0xC79250, 0xEFC582, 0xFBE0AC, 0xFFF0D0, 0xFFFBF0},
            {0x0D0B1E, 0x17142F, 0x232046, 0x353063, 0x4C4684, 0x6B64A8}, {0x160A12, 0x26121C, 0x3B1B26, 0x5A2A30, 0x7E3F3C, 0xA55C4C}, {0x232B48, 0x3C4870, 0x6C7BA2, 0x9DACCC, 0xC8D3E9, 0xEEF3FF},
            {0x0A1424, 0x10223A, 0x183656, 0x235077, 0x35709A, 0x5596BC}, {0x060A16, 0x0A1226, 0x101E3C, 0x18305A, 0x24487E, 0x3A69A8}, {0x0B0D18, 0x141A2B, 0x202A42, 0x303D5C, 0x46577B, 0x66799E}, {0x05090B, 0x0A1417, 0x112125, 0x1A3236, 0x274A4C, 0x3A6865}, {0x04080C, 0x08131A, 0x0E222B, 0x163740, 0x23545A, 0x3B7C7C}, {0x6E4E34, 0x8E6E4C, 0xB8986C, 0xD8BE92, 0xEEDDB8, 0xFFF6DE}, {0x5A2434, 0x8A3C50, 0xB85E70, 0xD88894, 0xF0B4B8, 0xFFE0DC}, {0x1E4A48, 0x34706A, 0x559A8C, 0x86C0AC, 0xB8E0CC, 0xE8FBEC}, {0x9A4E22, 0xC4722E, 0xE8983E, 0xF8B858, 0xFFD684, 0xFFF0BC}, {0x1D1530, 0x34264F, 0x523C7C, 0x7155A6, 0x9A7FD0, 0xD2C2F2}, {0x0A090F, 0x13121A, 0x201E2A, 0x322F3E, 0x494555, 0x686374}, {0x050406, 0x0C0A0D, 0x171318, 0x292327, 0x51474A, 0x857A74}, {0x0A0608, 0x160C10, 0x25151A, 0x3A2226, 0x563436, 0x7A4E4A}, {0x171029, 0x261B40, 0x38295C, 0x50397C, 0x7156A2, 0x9B80C8},
            {0x0A0809, 0x141012, 0x221B1E, 0x342A2E, 0x4B3E44, 0x6A5A61}, {0x0B0C10, 0x15171D, 0x242832, 0x373D4B, 0x5C667C, 0xC8D0DE}, {0x0D0914, 0x181024, 0x281B39, 0x3C2A53, 0x573E73, 0x7C5F9A}, {0x18202E, 0x283549, 0x40536F, 0x647C9C, 0x96AECA, 0xD0E2F2}, {0x131019, 0x27232F, 0x3E3848, 0x575064, 0x777085, 0xA199AC}, {0x050A14, 0x0A1424, 0x112036, 0x1B314E, 0x2B4B6E, 0x4A7498}, {0x0D0A0D, 0x191318, 0x2A2026, 0x403136, 0x5C4746, 0x826758}, {0x080B11, 0x111722, 0x1D2634, 0x2D3A4D, 0x465670, 0x6F84A4}, {0x0C0E1C, 0x171B33, 0x252B4E, 0x38406C, 0x555F92, 0x8490C2},
            {0x07060C, 0x100E18, 0x1B1826, 0x2A2638, 0x403A54, 0x625B7C}, {0x0D0911, 0x1B1322, 0x2F2139, 0x493453, 0x6A4E6C, 0x9A7C90}, {0x0E0B20, 0x1A1538, 0x2A2256, 0x3D3276, 0x574A9A, 0x8376C4}, {0x080B0B, 0x181D1A, 0x2C3129, 0x47493A, 0x7D795F, 0x4B8C78}, {0x0B1214, 0x16231F, 0x24392E, 0x38523A, 0x567047, 0x86986A}, {0x120D0E, 0x3D302C, 0x62534A, 0x897868, 0xAE9D86, 0xD3C5A9}, {0x0B090A, 0x1B1717, 0x332A28, 0x503F38, 0x73594A, 0x9C7F68}, {0x0A0D18, 0x141B30, 0x22304E, 0x35496F, 0x52689A, 0x8FA6CE}, {0x0D070B, 0x1F0F18, 0x381A28, 0x562838, 0x7A3C4A, 0xA8646A}, {0x08050A, 0x1C0F19, 0x341A28, 0x522738, 0x7A3A4A, 0xA65F68}};
    static final int[][] LIGHT = {{0x5E2BB0, 0x9A4DF0, 0xDDBEFF}, {0x92142A, 0xE8263F, 0xFFA79E}, {0xB8480C, 0xFF8E24, 0xFFE6A8}, {0x0F8A70, 0x2CE8B4, 0xD0FFF0}, {0x96102E, 0xFF2A4A, 0xFFC0B8}, {0x1C7FA0, 0x5FE6FF, 0xFFF1C4}, {0x5A32C4, 0xA277FF, 0xF1E6FF}, {0xFF9A3C, 0xFFD27A, 0xFFFFFF}, {0x8A46B8, 0xE58CEC, 0xFFE8FF}, {0xC0541A, 0xFF9A3C, 0xFFE7B0},
            {0x3A86C8, 0x7FD4FF, 0xEAFBFF}, {0x1C8FB0, 0x4FE3E8, 0xDCFFF8}, {0x1E6FD0, 0x56B8FF, 0xE0F4FF}, {0x5A32C4, 0xA06CFF, 0xE8D8FF}, {0x0F8A70, 0x2CE8B4, 0xD0FFF0}, {0x128C8C, 0x38F0D0, 0xE0FFF4}, {0xC87820, 0xFFB840, 0xFFF0B8}, {0xC83850, 0xFF7890, 0xFFE0E4}, {0x208888, 0x50D8C8, 0xE0FFF8}, {0xE86820, 0xFFC040, 0xFFFFD8}, {0xC07A1C, 0xFFC24E, 0xFFF2C8}, {0x6F7E2E, 0xCFE36C, 0xFBFFDC}, {0x5C1216, 0xDDD6C2, 0xFFFDF2}, {0xB8641C, 0xFFC45A, 0xFFF4C8}, {0xD88A28, 0xFFC860, 0xFFF2C0},
            {0x5E2BB0, 0xA05CFF, 0xEAD6FF}, {0xA8691C, 0xF2B344, 0xFFF0C0}, {0xB0401C, 0xFF8240, 0xFFE6B4}, {0x3C78D0, 0x9CD0FF, 0xF6FCFF}, {0x3F8296, 0x9ADCEC, 0xF4FEFF}, {0x2E7CB8, 0x8FDCFF, 0xF2FCFF}, {0xB4581A, 0xFFB43E, 0xFFF1C0}, {0xB07418, 0xFFC94A, 0xFFF4CC}, {0x7A4AD8, 0xC89AFF, 0xF6ECFF},
            {0x7C88A8, 0xD6E0F4, 0xFFFFFF}, {0xB45A14, 0xFFB23E, 0xFFF0BC}, {0xC8621C, 0xFFB64A, 0xFFF3C8}, {0x14664C, 0x4FD89A, 0xE4FFEA}, {0xA8641C, 0xFFC94A, 0xFFF6CC}, {0xA8281C, 0xFFB43A, 0xFFF2BE}, {0xC8400A, 0xFF9426, 0xFFEA9C}, {0x2E6FC8, 0x8FD4FF, 0xF4FCFF}, {0xC8962A, 0xFFD66A, 0xFFF6D0}, {0xC89A1A, 0xFFE24A, 0xFFFBD0}};
    static final int[][] STEEL = {{0x2B2146, 0x43346B, 0x5F4C93, 0x8671BF}, {0x6E564E, 0x9C8073, 0xC7AD9B, 0xEADAC8}, {0x5C3B16, 0x9C6B26, 0xDCA94A, 0xFFEBB8}, {0x475C58, 0x6E8A84, 0x9CBAB1, 0xD6ECE4}, {0x2E1219, 0x4E1D29, 0x7A3342, 0xB85866}, {0x33260F, 0x8A6420, 0xD2A23E, 0xFFE9A6}, {0x2C2850, 0x443E74, 0x625B9C, 0x8D86C6}, {0x7A4E22, 0xC48A3C, 0xF0C468, 0xFFF0C0}, {0x4A4670, 0x7672A0, 0xA8A6CC, 0xDDDCF2}, {0x6A5460, 0x97808A, 0xC6B2B6, 0xF0E2DE},
            {0x10131F, 0x1C2133, 0x2C3450, 0x46517A}, {0x2C5570, 0x4C86A4, 0x86C2D8, 0xD6F6FF}, {0x3A4A66, 0x62789A, 0x94AACC, 0xD0E0F4}, {0x3A3A52, 0x5E5E7C, 0x8A8AA8, 0xC4C4DC}, {0x3E4A48, 0x6A7E78, 0xA4B8AE, 0xE4F2EA}, {0x24464A, 0x4C7C7A, 0x8EC0B2, 0xE0F8EC}, {0x7A2A38, 0xA84452, 0xD06A70, 0xF0A8A0}, {0x6A5430, 0xA08048, 0xD8B468, 0xFFE8A8}, {0x6A4A78, 0x9468A8, 0xC094D0, 0xE8CCF0}, {0x7A3418, 0xA85024, 0xD07838, 0xFFB868}, {0x3A3450, 0x5C5478, 0x8A82A8, 0xEAE2FA}, {0x34323E, 0x56525F, 0x837E8B, 0xBFBAC0}, {0x6A5E55, 0x9F9283, 0xC6BAA7, 0xE6DCC9}, {0x4A3A36, 0x86736A, 0xB8A596, 0xEFE2D0}, {0x3E2A22, 0x6E4A34, 0x9C7048, 0xD0A468},
            {0x4A423C, 0x746A5E, 0xA39784, 0xD8CCB4}, {0x5A5248, 0x8E8474, 0xC4B9A2, 0xF0E8D4}, {0x5E4218, 0x94702E, 0xCDA04C, 0xF6DA94}, {0x34465E, 0x5A7494, 0x94B0CC, 0xE0F0FC}, {0x43343A, 0x8C767C, 0xC9B7B6, 0xF2E8E2}, {0x35637F, 0x6BA6C2, 0xB0DEEF, 0xF3FCFF}, {0x5E4822, 0x967638, 0xCDAA58, 0xF2DC98}, {0x4E3220, 0x8C6A42, 0xD3BE90, 0xF6ECD0}, {0x9C1F34, 0x2C6678, 0x94702A, 0xD6CFBC},
            {0x8A8378, 0xB9B1A2, 0xDED7C7, 0xF8F4EA}, {0x4A3524, 0x7C5C3C, 0xAE8858, 0xDEC08A}, {0x8C6A48, 0xB99066, 0xE0C08E, 0xFBE9C6}, {0x45210F, 0x7E3E21, 0xB9693A, 0xEDAE78}, {0x3A2A30, 0x77605F, 0xB3A08C, 0xE6DCC0}, {0x5A1E26, 0x5C432C, 0xB5A485, 0xF0E6CB}, {0x26282E, 0x4B505B, 0x858D9B, 0xD2DAE4}, {0x4A4456, 0x7E7688, 0xB4ACBA, 0xE6E0E6}, {0x3A2418, 0x6E4A30, 0xB9A588, 0xF0E8D6}, {0x5A4A40, 0x948468, 0xCDBE9A, 0xF6EED6}};

    /** Аркуш, на якому граням роздають місця: полицями, одна за одною. */
    static final class Sheet {
        private int x = TONES + 1, y, shelf = 1;

        private void place(Box b, int face) {
            int w = b.wide(face), h = b.tall(face);
            if (x + w > SIZE) {
                y += shelf;
                shelf = 0;
                x = 0;
            }
            b.u[face] = x;
            b.v[face] = y;
            x += w;
            shelf = Math.max(shelf, h);
            if (y + shelf > SIZE) throw new IllegalStateException("аркуш шкури замалий");
        }

        Box box(float x0, float y0, float z0, float w, float h, float d) {
            return new Box(this, x0, y0, z0, w, h, d, 1);
        }

        /** Велика коробка, на якій пікселі рідші: dense - скільки їх на одиницю. */
        Box box(float x0, float y0, float z0, float w, float h, float d, float dense) {
            return new Box(this, x0, y0, z0, w, h, d, dense);
        }

        /** Скільки рядків уже зайнято. */
        int used() {
            return y + shelf;
        }
    }

    /** Коробка в пікселях тіла: x ліворуч, y угору, z уперед; і де на аркуші лежить кожна з її шести граней. */
    static final class Box {
        final float x0, y0, z0, x1, y1, z1;
        final int w, h, d;
        final int[] u = new int[6], v = new int[6];

        private Box(Sheet sheet, float x0, float y0, float z0, float w, float h, float d, float dense) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            x1 = x0 + w;
            y1 = y0 + h;
            z1 = z0 + d;
            this.w = (int) Math.ceil(w * dense - 0.2f);
            this.h = (int) Math.ceil(h * dense - 0.2f);
            this.d = (int) Math.ceil(d * dense - 0.2f);
            for (int f = 0; f < 6; f++) sheet.place(this, f);
        }

        int wide(int face) {
            return face < TOP ? d : w;
        }

        int tall(int face) {
            return face == TOP || face == BOTTOM ? d : h;
        }
    }

    final int[] coat = new int[SIZE * SIZE], glow = new int[SIZE * SIZE];
    final int[] fur, light, steel;
    /** Серед жилок спалахують майже білі іскри. */
    boolean sparks;
    float time;

    Hide(int kind) {
        this(kind, LIGHT[kind]);
    }

    /** Та сама шкура, тільки світиться іншим. */
    Hide(int kind, int[] light) {
        fur = FUR[kind];
        this.light = light;
        steel = STEEL[kind];
        for (int i = 0; i < TONES; i++) coat[i] = 0xFF000000 | (i < GLOW ? fur[i] : i < PLATE ? light[i - GLOW] : steel[i - PLATE]);
    }

    /** Перемальовує те, що тече; time - у тіках. */
    abstract void flow(float time);

    /** Зернистий малюнок кістки, криги чи булату для {@link Brush#slab}. */
    final void grain(Box b) {
        paint(b, (f, u, v, x, y, z) -> PLATE + Math.max(0, Math.min(3, Math.round(1.1f + (f == TOP ? 0.8f : v == 0 ? 0.9f : v == b.h - 1 ? -0.8f : 0) + (hash(u, v, f + 60) - 0.5f) * 1.5f))));
    }

    /** Аркуш складається з ARGB: у шкури діри мають нульову альфу, у світла темне - це просто чорне. */
    interface Paint {
        /** Колір пікселя з місця на тілі: до 5 - шерсть, далі світло й обладунок, -1 - діра. */
        int at(int face, int u, int v, float x, float y, float z);
    }

    final void paint(Box b, Paint p) {
        for (int f = 0; f < 6; f++) {
            int w = b.wide(f), h = b.tall(f);
            float dx = (b.x1 - b.x0) / b.w, dy = (b.y1 - b.y0) / b.h, dz = (b.z1 - b.z0) / b.d;
            for (int v = 0; v < h; v++) for (int u = 0; u < w; u++) {
                float x = f == LEFT ? b.x1 : f == RIGHT ? b.x0 : b.x0 + dx * (u + 0.5f);
                float y = f == TOP ? b.y1 : f == BOTTOM ? b.y0 : b.y1 - dy * (v + 0.5f);
                float z = f == FRONT ? b.z1 : f == BACK ? b.z0 : b.z1 - dz * ((f < TOP ? u : v) + 0.5f);
                int c = p.at(f, u, v, x, y, z), i = (b.v[f] + v) * SIZE + b.u[f] + u;
                boolean shine = c >= GLOW && c < PLATE;
                coat[i] = c < 0 ? 0 : 0xFF000000 | (shine ? fur[1] : c < GLOW ? fur[c] : steel[c - PLATE]);
                glow[i] = 0xFF000000 | (shine ? light[c - GLOW] : 0);
            }
        }
    }

    static float hash(int a, int b, int c) {
        int n = a * 374761393 + b * 668265263 + c * 1442695041;
        n = (n ^ n >>> 13) * 1274126177;
        n ^= n >>> 16;
        return (n & 0xFFFF) / 65535f;
    }

    static float sin(float a) {
        return (float) Math.sin(a);
    }

    /** Рідка тінь: смуги темнішого й світлішого повільно перетікають, поміж ними проступають жилки. */
    final int liquid(int face, float x, float y, float z, float up, float add, float thin, int seed) {
        float t = time * 0.045f, q = sin(z * 0.5f + sin(y * 0.55f + x * 0.42f + seed - t * 0.7f) * 1.7f + seed * 1.3f + t) + sin(y * 0.66f - x * 0.5f + sin(z * 0.38f + seed + t * 0.5f) * 1.5f + t * 0.6f);
        int i = Math.round(x * 2), j = Math.round(y * 2), k = Math.round(z * 2);
        if (Math.abs(q) < thin && face != BOTTOM && hash(i, j + (int) (time * 0.05f), k) > 0.28f) return GLOW + (hash(i, j, k + (int) (time * 0.12f)) > 0.74f ? 1 : 0) + (sparks && hash(j, k, i) > 0.9f ? 1 : 0);
        // Мокрий відблиск: одна смуга світліша, поруч провал у темряву
        float v = 0.75f + 1.75f * up + add + (q > 1.05f ? 1.1f : q < -1.05f ? -0.9f : 0) + (hash(i / 3, j / 3, k / 3 + seed) - 0.5f) * 0.9f;
        return Math.max(0, Math.min(5, Math.round(v)));
    }

    static float sq(float v) {
        return v * v;
    }

    /** Краплі, намальовані до світла: кругла темна, видовжена темна, кругла світна, видовжена світна; голова краплі вгорі. */
    static int[] drops(int kind) {
        return drops(FUR[kind], LIGHT[kind]);
    }

    static int[] drops(int[] fur, int[] light) {
        int[] out = new int[DROP * 4 * DROP];
        for (int k = 0; k < 4; k++) for (int j = 0; j < DROP; j++) for (int i = 0; i < DROP; i++) {
            float x = (i + 0.5f) / DROP * 2 - 1, y = 1 - (j + 0.5f) / DROP * 2, wide, ny;
            if (k % 2 == 0) {
                wide = (float) Math.sqrt(Math.max(0, 0.94f - y * y));
                ny = y;
            } else if (y > 0.36f) {
                wide = (float) Math.sqrt(Math.max(0, 0.38f - sq(y - 0.36f)));
                ny = (y - 0.36f) / 0.62f;
            } else {
                float t = (y + 0.98f) / 1.34f;
                wide = t <= 0 ? 0 : 0.616f * (float) Math.pow(t, 1.35f);
                ny = -0.25f * (1 - t);
            }
            if (Math.abs(x) >= wide) continue;
            float nx = x / Math.max(wide, 0.01f), rim = (float) Math.pow(Math.max(Math.abs(nx), Math.min(1, ny * ny)), 3);
            int c;
            if (k < 2) { // чорнило: згори відблиск неба, знизу крізь край пробивається світло
                c = Brush.mixed(Brush.mixed(fur[0], fur[2], 0.5f + 0.5f * ny), light[0], 0.7f * rim * (float) Math.max(0, 0.35f - ny * 0.7f + nx * 0.25f));
                c = Brush.mixed(c, fur[5], 0.85f * (float) Math.exp(-sq((ny - 0.62f) / 0.2f) - sq(nx / 0.55f)));
                c = Brush.mixed(c, 0xF4F0FF, 0.95f * (float) Math.exp(-sq((ny - 0.42f) / 0.13f) - sq((nx + 0.36f) / 0.15f)));
            } else {
                c = Brush.mixed(Brush.mixed(light[2], light[1], 0.5f + 0.7f * (float) Math.sqrt(sq(nx) + sq(ny))), light[0], 0.85f * rim);
                c = Brush.mixed(c, 0xFFFFFF, 0.9f * (float) Math.exp(-sq((ny - 0.42f) / 0.16f) - sq((nx + 0.34f) / 0.17f)));
            }
            out[j * DROP * 4 + k * DROP + i] = 0xFF000000 | c;
        }
        return out;
    }
}
