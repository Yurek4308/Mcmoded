package ua.shadowself;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Правила шахів і суперник, що вміє думати. Жодного Minecraft усередині: дошка, ходи, шах, мат, пат і пошук найкращого ходу.
 * Поле - ряд * 8 + стовпчик; білі стоять на перших двох рядах і мають додатні числа, чорні від'ємні.
 */
public final class Chess {
    public static final int PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
    /** Чим закінчилась гра: триває, виграли білі, виграли чорні, пат, нічия за правилами. */
    public static final int GOES = 0, WHITE = 1, BLACK = 2, STALE = 3, DRAW = 4;
    private static final int[][] LEAPS = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}}, WAYS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
    private static final String START = "RNBQKBNRPPPPPPPP................................pppppppprnbqkbnr";
    private static final long[][] KEYS = new long[13][64];
    private static final long TURN;

    static {
        Random r = new Random(20261230);
        for (long[] row : KEYS) for (int i = 0; i < 64; i++) row[i] = r.nextLong();
        TURN = r.nextLong();
    }

    public final byte[] at = new byte[64];
    /** Чий хід: 1 - білих, -1 - чорних. */
    public int side = 1;
    /** Права на рокіровку: білі коротка й довга, чорні коротка й довга. */
    int castle = 15;
    /** Поле, на якому пішака можна взяти на проході; -1 - нема. */
    int passing = -1;
    /** Ходів без взяття й без пішаків. */
    int quiet;
    private final List<Long> seen = new ArrayList<>();

    public Chess() {
        for (int i = 0; i < 64; i++) at[i] = (byte) code(START.charAt(i));
        seen.add(key());
    }

    private Chess(Chess c) {
        System.arraycopy(c.at, 0, at, 0, 64);
        side = c.side;
        castle = c.castle;
        passing = c.passing;
        quiet = c.quiet;
        seen.addAll(c.seen);
    }

    public Chess copy() {
        return new Chess(this);
    }

    private static int code(char c) {
        int k = ".PNBRQK".indexOf(Character.toUpperCase(c));
        return Character.isLowerCase(c) ? -k : k;
    }

    // ---- Записати й прочитати ----

    /** Уся гра одним рядком: дошка, чий хід, рокіровки, прохід, тихі ходи. */
    public String save() {
        StringBuilder s = new StringBuilder();
        for (byte b : at) s.append(b == 0 ? '.' : b > 0 ? ".PNBRQK".charAt(b) : ".pnbrqk".charAt(-b));
        return s.append(' ').append(side).append(' ').append(castle).append(' ').append(passing).append(' ').append(quiet).toString();
    }

    public static Chess load(String s) {
        Chess c = new Chess();
        try {
            String[] p = s.split(" ");
            for (int i = 0; i < 64; i++) c.at[i] = (byte) code(p[0].charAt(i));
            c.side = Integer.parseInt(p[1]) < 0 ? -1 : 1;
            c.castle = Integer.parseInt(p[2]);
            c.passing = Integer.parseInt(p[3]);
            c.quiet = Integer.parseInt(p[4]);
            c.seen.clear();
            c.seen.add(c.key());
        } catch (RuntimeException e) {
            return new Chess();
        }
        return c;
    }

    private long key() {
        long k = side > 0 ? 0 : TURN;
        for (int i = 0; i < 64; i++) if (at[i] != 0) k ^= KEYS[at[i] + 6][i];
        return k ^ (castle * 0x9E3779B97F4A7C15L) ^ (passing + 1) * 0xC2B2AE3D27D4EB4FL;
    }

    // ---- Ходи: звідки | куди << 6 | перетворення << 12 ----

    public static int from(int move) {
        return move & 63;
    }

    public static int to(int move) {
        return move >> 6 & 63;
    }

    public static int promo(int move) {
        return move >> 12;
    }

    private static int move(int a, int b, int promo) {
        return a | b << 6 | promo << 12;
    }

    /** Чи б'ють це поле фігури сторони by. */
    public boolean hit(int sq, int by) {
        int r = sq >> 3, f = sq & 7, pr = r - by;
        if (pr >= 0 && pr < 8) {
            if (f > 0 && at[pr * 8 + f - 1] == PAWN * by) return true;
            if (f < 7 && at[pr * 8 + f + 1] == PAWN * by) return true;
        }
        for (int[] l : LEAPS) {
            int y = r + l[0], x = f + l[1];
            if (y >= 0 && y < 8 && x >= 0 && x < 8 && at[y * 8 + x] == KNIGHT * by) return true;
        }
        for (int w = 0; w < 8; w++) for (int k = 1; k < 8; k++) {
            int y = r + WAYS[w][0] * k, x = f + WAYS[w][1] * k;
            if (y < 0 || y > 7 || x < 0 || x > 7) break;
            int q = at[y * 8 + x] * by;
            if (q == 0) continue;
            if (q == QUEEN || k == 1 && q == KING || q == (w < 4 ? ROOK : BISHOP)) return true;
            break;
        }
        return false;
    }

    public int king(int who) {
        for (int i = 0; i < 64; i++) if (at[i] == KING * who) return i;
        return -1;
    }

    /** Чи королю сторони who зараз шах. */
    public boolean check(int who) {
        int k = king(who);
        return k >= 0 && hit(k, -who);
    }

    /** Ходи без перевірки, чи не відкрив власного короля. all - із перетвореннями не лише на ферзя. */
    private void rough(List<Integer> out, boolean takes, boolean all) {
        for (int sq = 0; sq < 64; sq++) {
            int p = at[sq] * side;
            if (p <= 0) continue;
            int r = sq >> 3, f = sq & 7;
            if (p == PAWN) {
                int up = r + side;
                if (up < 0 || up > 7) continue;
                boolean last = up == 0 || up == 7;
                int one = up * 8 + f;
                if (at[one] == 0) {
                    if (!takes || last) pawn(out, sq, one, last, all);
                    int two = one + 8 * side;
                    if (!takes && r == (side > 0 ? 1 : 6) && at[two] == 0) out.add(move(sq, two, 0));
                }
                for (int d = -1; d <= 1; d += 2) {
                    int x = f + d;
                    if (x < 0 || x > 7) continue;
                    int to = up * 8 + x;
                    if (at[to] * side < 0 || to == passing && at[to] == 0) pawn(out, sq, to, last, all);
                }
                continue;
            }
            if (p == KNIGHT) {
                for (int[] l : LEAPS) step(out, sq, r + l[0], f + l[1], takes);
                continue;
            }
            for (int w = p == BISHOP ? 4 : 0; w < (p == ROOK ? 4 : 8); w++) for (int k = 1; k < (p == KING ? 2 : 8); k++) if (!step(out, sq, r + WAYS[w][0] * k, f + WAYS[w][1] * k, takes)) break;
            if (p == KING && !takes && f == 4 && r == (side > 0 ? 0 : 7) && !hit(sq, -side)) {
                int right = side > 0 ? 1 : 4;
                if ((castle & right) != 0 && at[sq + 1] == 0 && at[sq + 2] == 0 && at[sq + 3] == ROOK * side && !hit(sq + 1, -side)) out.add(move(sq, sq + 2, 0));
                if ((castle & right * 2) != 0 && at[sq - 1] == 0 && at[sq - 2] == 0 && at[sq - 3] == 0 && at[sq - 4] == ROOK * side && !hit(sq - 1, -side)) out.add(move(sq, sq - 2, 0));
            }
        }
    }

    private static void pawn(List<Integer> out, int a, int b, boolean last, boolean all) {
        if (!last) out.add(move(a, b, 0));
        else for (int k = QUEEN; k >= (all ? KNIGHT : QUEEN); k--) out.add(move(a, b, k));
    }

    /** true - шлях вільний, можна йти далі. */
    private boolean step(List<Integer> out, int sq, int y, int x, boolean takes) {
        if (y < 0 || y > 7 || x < 0 || x > 7) return false;
        int to = y * 8 + x, q = at[to] * side;
        if (q > 0) return false;
        if (q < 0 || !takes) out.add(move(sq, to, 0));
        return q == 0;
    }

    public List<Integer> moves() {
        return moves(false);
    }

    List<Integer> moves(boolean all) {
        List<Integer> rough = new ArrayList<>(48), good = new ArrayList<>(48);
        rough(rough, false, all);
        for (int m : rough) {
            long[] was = push(m);
            if (!check(-side)) good.add(m);
            pop(m, was);
        }
        return good;
    }

    /** Куди може піти фігура з цього поля. */
    public List<Integer> moves(int from) {
        List<Integer> all = moves();
        all.removeIf(m -> from(m) != from);
        return all;
    }

    /** Зробити хід; повертає все, що треба, щоб узяти його назад. */
    private long[] push(int m) {
        int a = from(m), b = to(m), p = at[a], k = Math.abs(p), taken = at[b], spot = b;
        if (k == PAWN && b == passing && taken == 0) {
            spot = b - 8 * side;
            taken = at[spot];
            at[spot] = 0;
        }
        long[] was = {taken, spot, castle, passing, quiet};
        at[a] = 0;
        at[b] = (byte) (promo(m) == 0 ? p : promo(m) * side);
        if (k == KING) {
            if (b - a == 2) {
                at[a + 1] = at[a + 3];
                at[a + 3] = 0;
            } else if (a - b == 2) {
                at[a - 1] = at[a - 4];
                at[a - 4] = 0;
            }
            castle &= side > 0 ? 12 : 3;
        }
        for (int c : new int[]{a, b}) castle &= c == 7 ? 14 : c == 0 ? 13 : c == 63 ? 11 : c == 56 ? 7 : 15;
        passing = k == PAWN && Math.abs(b - a) == 16 ? (a + b) / 2 : -1;
        quiet = k == PAWN || taken != 0 ? 0 : quiet + 1;
        side = -side;
        return was;
    }

    private void pop(int m, long[] was) {
        side = -side;
        int a = from(m), b = to(m);
        at[a] = promo(m) == 0 ? at[b] : (byte) (PAWN * side);
        at[b] = 0;
        at[(int) was[1]] = (byte) was[0];
        if (Math.abs(at[a]) == KING) {
            if (b - a == 2) {
                at[a + 3] = at[a + 1];
                at[a + 1] = 0;
            } else if (a - b == 2) {
                at[a - 4] = at[a - 1];
                at[a - 1] = 0;
            }
        }
        castle = (int) was[2];
        passing = (int) was[3];
        quiet = (int) was[4];
    }

    /** Де стояло те, що цей хід бере; -1 - нічого. */
    public int victim(int m) {
        if (at[to(m)] != 0) return to(m);
        return Math.abs(at[from(m)]) == PAWN && to(m) == passing ? to(m) - 8 * side : -1;
    }

    /** Справжній хід; false - так не ходять. */
    public boolean play(int m) {
        if (!moves(true).contains(m)) return false;
        push(m);
        if (quiet == 0) seen.clear();
        seen.add(key());
        return true;
    }

    public int over() {
        if (moves().isEmpty()) return !check(side) ? STALE : side > 0 ? BLACK : WHITE;
        if (quiet >= 100) return DRAW;
        long k = key();
        int n = 0;
        for (long s : seen) if (s == k) n++;
        if (n >= 3) return DRAW;
        int light = 0;
        for (byte b : at) {
            int p = Math.abs(b);
            if (p == PAWN || p == ROOK || p == QUEEN) return GOES;
            if (p == KNIGHT || p == BISHOP) light++;
        }
        return light < 2 ? DRAW : GOES;
    }

    // ---- Думати ----

    private static final int[] WORTH = {0, 100, 320, 330, 500, 900, 20000};
    private static final int[][] PLACE = {
            {},
            {0, 0, 0, 0, 0, 0, 0, 0, 5, 10, 10, -20, -20, 10, 10, 5, 5, -5, -10, 0, 0, -10, -5, 5, 0, 0, 0, 20, 20, 0, 0, 0, 5, 5, 10, 25, 25, 10, 5, 5, 10, 10, 20, 30, 30, 20, 10, 10, 50, 50, 50, 50, 50, 50, 50, 50, 0, 0, 0, 0, 0, 0, 0, 0},
            {-50, -40, -30, -30, -30, -30, -40, -50, -40, -20, 0, 5, 5, 0, -20, -40, -30, 5, 10, 15, 15, 10, 5, -30, -30, 0, 15, 20, 20, 15, 0, -30, -30, 5, 15, 20, 20, 15, 5, -30, -30, 0, 10, 15, 15, 10, 0, -30, -40, -20, 0, 0, 0, 0, -20, -40, -50, -40, -30, -30, -30, -30, -40, -50},
            {-20, -10, -10, -10, -10, -10, -10, -20, -10, 5, 0, 0, 0, 0, 5, -10, -10, 10, 10, 10, 10, 10, 10, -10, -10, 0, 10, 10, 10, 10, 0, -10, -10, 5, 5, 10, 10, 5, 5, -10, -10, 0, 5, 10, 10, 5, 0, -10, -10, 0, 0, 0, 0, 0, 0, -10, -20, -10, -10, -10, -10, -10, -10, -20},
            {0, 0, 0, 5, 5, 0, 0, 0, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, 5, 10, 10, 10, 10, 10, 10, 5, 0, 0, 0, 0, 0, 0, 0, 0},
            {-20, -10, -10, -5, -5, -10, -10, -20, -10, 0, 5, 0, 0, 0, 0, -10, -10, 5, 5, 5, 5, 5, 0, -10, 0, 0, 5, 5, 5, 5, 0, -5, -5, 0, 5, 5, 5, 5, 0, -5, -10, 0, 5, 5, 5, 5, 0, -10, -10, 0, 0, 0, 0, 0, 0, -10, -20, -10, -10, -5, -5, -10, -10, -20},
            {20, 30, 10, 0, 0, 10, 30, 20, 20, 20, 0, 0, 0, 0, 20, 20, -10, -20, -20, -20, -20, -20, -20, -10, -20, -30, -30, -40, -40, -30, -30, -20, -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30}};

    /** Наскільки добре тому, хто зараз ходить. */
    private int worth() {
        int sum = 0, heavy = 0;
        for (byte b : at) if (Math.abs(b) >= KNIGHT && Math.abs(b) < KING) heavy += WORTH[Math.abs(b)];
        for (int i = 0; i < 64; i++) {
            int p = at[i];
            if (p == 0) continue;
            int k = Math.abs(p), q = p > 0 ? i : i ^ 56, v = WORTH[k];
            if (k == KING && heavy < 2600) { // наприкінці король виходить на середину
                int r = q >> 3, f = q & 7;
                v += 24 - 8 * (Math.abs(2 * r - 7) + Math.abs(2 * f - 7)) / 2;
            } else v += PLACE[k][q];
            sum += p > 0 ? v : -v;
        }
        return sum * side;
    }

    private int nodes, most;

    private int order(int m) {
        int v = victim(m);
        return (v < 0 ? 0 : 1000 + 10 * WORTH[Math.abs(at[v])] / 10 - Math.abs(at[from(m)])) + (promo(m) > 0 ? 900 : 0);
    }

    private int calm(int a, int b, int deep) {
        int now = worth();
        if (now >= b || deep <= 0 || nodes > most) return now;
        a = Math.max(a, now);
        List<Integer> all = new ArrayList<>();
        rough(all, true, false);
        all.sort((x, y) -> order(y) - order(x));
        for (int m : all) {
            long[] was = push(m);
            nodes++;
            int s = check(-side) ? Integer.MIN_VALUE : -calm(-b, -a, deep - 1);
            pop(m, was);
            if (s == Integer.MIN_VALUE) continue;
            if (s >= b) return s;
            a = Math.max(a, s);
        }
        return a;
    }

    private int search(int depth, int a, int b, int ply) {
        if (depth <= 0) return calm(a, b, 6);
        if (nodes > most) return worth();
        List<Integer> all = new ArrayList<>(48);
        rough(all, false, false);
        all.sort((x, y) -> order(y) - order(x));
        boolean any = false;
        for (int m : all) {
            long[] was = push(m);
            nodes++;
            int s = check(-side) ? Integer.MIN_VALUE : -search(depth - 1 + (depth == 1 && check(side) ? 1 : 0), -b, -a, ply + 1);
            pop(m, was);
            if (s == Integer.MIN_VALUE) continue;
            any = true;
            if (s >= b) return s;
            a = Math.max(a, s);
        }
        if (!any) return check(side) ? -30000 + ply : 0;
        return a;
    }

    /** Найкращий хід, який побачить суперник такої сили: skill 0 - дитина, 5 - майстер. 0 - ходити нікуди. */
    public int think(int skill, long seed) {
        Chess c = copy();
        List<Integer> all = c.moves();
        if (all.isEmpty()) return 0;
        Random r = new Random(seed);
        int depth = new int[]{1, 1, 2, 3, 4, 5}[Math.max(0, Math.min(5, skill))];
        float blind = new float[]{0.55f, 0.28f, 0.12f, 0.03f, 0, 0}[Math.max(0, Math.min(5, skill))];
        if (r.nextFloat() < blind) return all.get(r.nextInt(all.size())); // задивився на карусель
        int noise = new int[]{90, 45, 25, 12, 6, 3}[Math.max(0, Math.min(5, skill))];
        c.most = 400_000;
        all.sort((x, y) -> c.order(y) - c.order(x));
        int best = all.get(0);
        for (int d = 1; d <= depth && c.nodes < c.most; d++) {
            int top = -99999, pick = best;
            for (int m : all) {
                long[] was = c.push(m);
                boolean seenIt = false;
                long k = c.key();
                for (long s : c.seen) seenIt |= s == k;
                int s = -c.search(d - 1, -99999, -(top - noise * 2), 1) + r.nextInt(noise * 2 + 1) - noise - (seenIt ? 40 : 0);
                c.pop(m, was);
                if (s > top) {
                    top = s;
                    pick = m;
                }
            }
            if (c.nodes < c.most || d == 1) best = pick;
            int first = best;
            all.sort((x, y) -> (y == first ? 1 : 0) - (x == first ? 1 : 0));
        }
        return best;
    }
}
