package com.chesscoach.app;

import java.util.ArrayList;
import java.util.List;

/** Правила шахмат. Клетка 0 = a1, 63 = h8. Белые заглавные, пусто = '.' */
public class Board {
    public final char[] sq = new char[64];
    public boolean white = true;
    boolean wk, wq, bk, bq;
    int ep = -1;
    int half = 0, full = 1;

    public static class Move {
        public final int from, to;
        public final char promo; // 0 или q r b n
        public Move(int f, int t, char p) { from = f; to = t; promo = p; }
        public String uci() { return name(from) + name(to) + (promo == 0 ? "" : String.valueOf(promo)); }
    }

    public static String name(int s) { return "" + (char) ('a' + s % 8) + (s / 8 + 1); }
    public static boolean isWhite(char p) { return Character.isUpperCase(p); }

    public static Board start() { return fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"); }

    public static Board fromFen(String fen) {
        Board b = new Board();
        String[] f = fen.split(" ");
        for (int i = 0; i < 64; i++) b.sq[i] = '.';
        int r = 7, c = 0;
        for (char ch : f[0].toCharArray()) {
            if (ch == '/') { r--; c = 0; }
            else if (Character.isDigit(ch)) c += ch - '0';
            else b.sq[r * 8 + c++] = ch;
        }
        b.white = f[1].equals("w");
        b.wk = f[2].contains("K"); b.wq = f[2].contains("Q");
        b.bk = f[2].contains("k"); b.bq = f[2].contains("q");
        if (!f[3].equals("-")) b.ep = (f[3].charAt(1) - '1') * 8 + f[3].charAt(0) - 'a';
        if (f.length > 5) { b.half = Integer.parseInt(f[4]); b.full = Integer.parseInt(f[5]); }
        return b;
    }

    /** Позиция без счётчиков ходов: для поиска повторений. */
    public String key() {
        StringBuilder s = new StringBuilder();
        for (int r = 7; r >= 0; r--) {
            int e = 0;
            for (int c = 0; c < 8; c++) {
                char p = sq[r * 8 + c];
                if (p == '.') e++;
                else { if (e > 0) s.append(e); e = 0; s.append(p); }
            }
            if (e > 0) s.append(e);
            if (r > 0) s.append('/');
        }
        s.append(white ? " w " : " b ");
        String c = (wk ? "K" : "") + (wq ? "Q" : "") + (bk ? "k" : "") + (bq ? "q" : "");
        s.append(c.isEmpty() ? "-" : c).append(' ').append(ep < 0 ? "-" : name(ep));
        return s.toString();
    }

    public String fen() { return key() + " " + half + " " + full; }

    public Board copy() {
        Board b = new Board();
        System.arraycopy(sq, 0, b.sq, 0, 64);
        b.white = white; b.wk = wk; b.wq = wq; b.bk = bk; b.bq = bq;
        b.ep = ep; b.half = half; b.full = full;
        return b;
    }

    private static final int[][] KN = {{1,2},{2,1},{2,-1},{1,-2},{-1,-2},{-2,-1},{-2,1},{-1,2}};
    private static final int[][] DIAG = {{1,1},{1,-1},{-1,1},{-1,-1}};
    private static final int[][] LINE = {{1,0},{-1,0},{0,1},{0,-1}};
    private static final int[][] ALL = {{1,1},{1,-1},{-1,1},{-1,-1},{1,0},{-1,0},{0,1},{0,-1}};

    private static int off(int s, int dc, int dr) {
        int c = s % 8 + dc, r = s / 8 + dr;
        return c < 0 || c > 7 || r < 0 || r > 7 ? -1 : r * 8 + c;
    }

    /** Какие клетки бьёт фигура с клетки s. */
    public List<Integer> attacksFrom(int s) {
        List<Integer> out = new ArrayList<>();
        char p = sq[s];
        char t = Character.toLowerCase(p);
        if (t == 'p') {
            int d = isWhite(p) ? 1 : -1;
            for (int dc = -1; dc <= 1; dc += 2) { int x = off(s, dc, d); if (x >= 0) out.add(x); }
        } else if (t == 'n' || t == 'k') {
            for (int[] v : t == 'n' ? KN : ALL) { int x = off(s, v[0], v[1]); if (x >= 0) out.add(x); }
        } else if (t != '.') {
            for (int[] v : t == 'b' ? DIAG : t == 'r' ? LINE : ALL) {
                int x = off(s, v[0], v[1]);
                while (x >= 0) {
                    out.add(x);
                    if (sq[x] != '.') break;
                    x = off(x, v[0], v[1]);
                }
            }
        }
        return out;
    }

    public boolean attacked(int target, boolean byWhite) {
        for (int s = 0; s < 64; s++)
            if (sq[s] != '.' && isWhite(sq[s]) == byWhite && attacksFrom(s).contains(target)) return true;
        return false;
    }

    public boolean inCheck(boolean side) {
        char k = side ? 'K' : 'k';
        for (int s = 0; s < 64; s++) if (sq[s] == k) return attacked(s, !side);
        return false;
    }

    public List<Move> legal() {
        List<Move> out = new ArrayList<>();
        for (int s = 0; s < 64; s++) {
            char p = sq[s];
            if (p == '.' || isWhite(p) != white) continue;
            char t = Character.toLowerCase(p);
            if (t == 'p') {
                int d = white ? 1 : -1;
                int one = off(s, 0, d);
                if (one >= 0 && sq[one] == '.') {
                    pawn(out, s, one);
                    if (s / 8 == (white ? 1 : 6) && sq[off(s, 0, 2 * d)] == '.') add(out, s, off(s, 0, 2 * d), (char) 0);
                }
                for (int x : attacksFrom(s))
                    if ((sq[x] != '.' && isWhite(sq[x]) != white) || x == ep) pawn(out, s, x);
            } else {
                for (int x : attacksFrom(s))
                    if (sq[x] == '.' || isWhite(sq[x]) != white) add(out, s, x, (char) 0);
                if (t == 'k') castles(out, s);
            }
        }
        return out;
    }

    private void castles(List<Move> out, int s) {
        int home = white ? 4 : 60;
        char rook = white ? 'R' : 'r';
        if (s != home || attacked(home, !white)) return;
        if ((white ? wk : bk) && sq[home + 3] == rook && sq[home + 1] == '.' && sq[home + 2] == '.'
                && !attacked(home + 1, !white)) add(out, home, home + 2, (char) 0);
        if ((white ? wq : bq) && sq[home - 4] == rook && sq[home - 1] == '.' && sq[home - 2] == '.'
                && sq[home - 3] == '.' && !attacked(home - 1, !white)) add(out, home, home - 2, (char) 0);
    }

    private void pawn(List<Move> out, int f, int t) {
        if (t / 8 == 0 || t / 8 == 7) for (char p : new char[]{'q', 'r', 'b', 'n'}) add(out, f, t, p);
        else add(out, f, t, (char) 0);
    }

    private void add(List<Move> out, int f, int t, char promo) {
        Move m = new Move(f, t, promo);
        Board b = copy();
        b.apply(m);
        if (!b.inCheck(white)) out.add(m);
    }

    public void apply(Move m) {
        char p = sq[m.from];
        char t = Character.toLowerCase(p);
        boolean capture = sq[m.to] != '.';
        if (t == 'p' && m.to == ep) { sq[m.to + (white ? -8 : 8)] = '.'; capture = true; }
        sq[m.to] = m.promo == 0 ? p : (white ? Character.toUpperCase(m.promo) : m.promo);
        sq[m.from] = '.';
        if (t == 'k' && Math.abs(m.to - m.from) == 2) {
            boolean shortSide = m.to > m.from;
            int rf = shortSide ? m.from + 3 : m.from - 4;
            int rt = shortSide ? m.from + 1 : m.from - 1;
            sq[rt] = sq[rf];
            sq[rf] = '.';
        }
        if (m.from == 4) wk = wq = false;
        if (m.from == 60) bk = bq = false;
        if (m.from == 7 || m.to == 7) wk = false;
        if (m.from == 0 || m.to == 0) wq = false;
        if (m.from == 63 || m.to == 63) bk = false;
        if (m.from == 56 || m.to == 56) bq = false;
        ep = -1;
        if (t == 'p' && Math.abs(m.to - m.from) == 16) {
            // взятие на проходе записываем, только если рядом есть чужая пешка
            char enemy = white ? 'p' : 'P';
            if ((m.to % 8 > 0 && sq[m.to - 1] == enemy) || (m.to % 8 < 7 && sq[m.to + 1] == enemy))
                ep = (m.from + m.to) / 2;
        }
        half = (t == 'p' || capture) ? 0 : half + 1;
        if (!white) full++;
        white = !white;
    }

    public Move find(String uci) {
        for (Move m : legal()) if (m.uci().equals(uci)) return m;
        return null;
    }

    public boolean insufficient() {
        int minor = 0;
        for (char p : sq) {
            char t = Character.toLowerCase(p);
            if (t == 'p' || t == 'r' || t == 'q') return false;
            if (t == 'b' || t == 'n') minor++;
        }
        return minor <= 1;
    }
}
