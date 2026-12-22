package com.chesscoach.app;

import java.util.List;
import java.util.Random;

/** Всё, что говорит персонаж. Оценки в сотых долях пешки. */
public class Coach {
    public boolean sharp = false; // язвительный характер
    private final Random rnd = new Random();

    static int value(char p) {
        switch (Character.toLowerCase(p)) {
            case 'p': return 1; case 'n': case 'b': return 3; case 'r': return 5;
            case 'q': return 9; case 'k': return 100; default: return 0;
        }
    }
    static String nom(char p) { return word(p, "пешка", "конь", "слон", "ладья", "ферзь", "король"); }
    static String acc(char p) { return word(p, "пешку", "коня", "слона", "ладью", "ферзя", "короля"); }
    static String dat(char p) { return word(p, "пешке", "коню", "слону", "ладье", "ферзю", "королю"); }
    private static String word(char p, String... w) { return w["pnbrqk".indexOf(Character.toLowerCase(p))]; }

    private String pick(String... s) { return s[rnd.nextInt(s.length)]; }

    /** Клетка с самой ценной своей фигурой, которую можно выгодно забрать, или -1. */
    static int hanging(Board b, boolean side) {
        int best = -1;
        for (int s = 0; s < 64; s++) {
            char p = b.sq[s];
            if (p == '.' || Board.isWhite(p) != side || Character.toLowerCase(p) == 'k') continue;
            int cheapest = 1000;
            for (int a = 0; a < 64; a++)
                if (b.sq[a] != '.' && Board.isWhite(b.sq[a]) != side && b.attacksFrom(a).contains(s))
                    cheapest = Math.min(cheapest, value(b.sq[a]));
            if (cheapest == 1000) continue;
            boolean defended = b.attacked(s, side);
            if ((!defended || cheapest < value(p)) && (best < 0 || value(p) > value(b.sq[best]))) best = s;
        }
        return best;
    }

    /** Ход создаёт вилку: фигура бьёт две цели дороже себя, незащищённые или короля. */
    static boolean isFork(Board before, Board.Move m) {
        Board b = before.copy();
        b.apply(m);
        char p = b.sq[m.to];
        int targets = 0;
        for (int x : b.attacksFrom(m.to)) {
            char q = b.sq[x];
            if (q == '.' || Board.isWhite(q) == Board.isWhite(p) || value(q) < 3) continue;
            if (value(q) > value(p) || Character.toLowerCase(q) == 'k' || !b.attacked(x, Board.isWhite(q))) targets++;
        }
        return targets >= 2;
    }

    /**
     * Оценка сделанного хода. best и after с точки зрения игрока:
     * best — сколько было при лучшей игре, after — сколько стало.
     */
    public String review(Board before, Board.Move m, int best, int after, boolean wasBest, Board.Move reply) {
        Board b = before.copy();
        b.apply(m);
        boolean me = before.white;
        char piece = before.sq[m.from];
        if (b.legal().isEmpty())
            return b.inCheck(b.white) ? pick("Мат! Чисто сделано.", "Это мат. Партия твоя!")
                                      : "Пат. Ходов у соперника нет, но и шаха нет — ничья.";
        int loss = wasBest ? 0 : Math.max(0, clamp(best) - clamp(after));
        StringBuilder s = new StringBuilder();
        if (wasBest) s.append(pick("Сильнейший ход.", "Точно в цель."));
        else if (loss < 40) s.append(pick("Хороший ход.", "Нормально, позицию держишь."));
        else if (loss < 100) s.append(pick("Неточность: было кое-что сильнее.", "Неплохо, но можно лучше."));
        else if (loss < 250) s.append(sharp ? pick("Ну и зачем?", "Ой. Это ты поторопился.") : "Ошибка. Ничего, разберём.");
        else s.append(sharp ? pick("Зевок! Соперник уже потирает руки.", "Шедевр. Только для соперника.")
                            : "Это зевок. В следующий раз проверь, что под боем.");
        s.append(' ');

        int h = hanging(b, me);
        if (loss >= 100) {
            if (after < -90000) s.append("Теперь тебе могут поставить мат.");
            else if (best > 90000) s.append("У тебя был форсированный мат, а ты прошёл мимо.");
            else if (h >= 0) s.append("Твоя фигура осталась без нормальной защиты: ").append(nom(b.sq[h])).append('.');
            else if (reply != null && isFork(b, reply)) s.append("Теперь сопернику доступна вилка.");
            else s.append("Позиция заметно ухудшилась: соперник получает инициативу.");
        } else {
            if (b.inCheck(b.white)) s.append("Шах — соперник обязан реагировать.");
            else if (m.to != m.from && before.sq[m.to] != '.')
                s.append("Ты забрал ").append(acc(before.sq[m.to])).append('.');
            else if (Character.toLowerCase(piece) == 'k' && Math.abs(m.to - m.from) == 2)
                s.append("Рокировка: король спрятан, ладья в игре.");
            else if (isFork(before, m)) s.append("Вилка! Две цели сразу.");
            else if (h >= 0) s.append("Только следи: под боем ").append(nom(b.sq[h])).append('.');
            else if ((Character.toLowerCase(piece) == 'n' || Character.toLowerCase(piece) == 'b')
                    && m.from / 8 == (me ? 0 : 7)) s.append("Фигура вышла в игру — это развитие.");
            else if (Character.toLowerCase(piece) == 'p' && (m.to == 27 || m.to == 28 || m.to == 35 || m.to == 36))
                s.append("Пешка в центре забирает пространство.");
            else s.append("Фигуры в порядке, играем дальше.");
        }
        return s.toString();
    }

    private static int clamp(int v) { return Math.max(-1500, Math.min(1500, v)); }

    /**
     * Предупреждение без подсказки хода: клетки и ход соперника не называются,
     * только род опасности и какая фигура может помочь.
     * now — оценка для игрока при его ходе, ifPass — если бы ходил соперник (его точка зрения).
     */
    public String warn(Board b, Board.Move threat, int ifPass, int now, Board.Move myBest) {
        String help = myBest == null ? "" : " Присмотрись к " + dat(b.sq[myBest.from]) + " — тут есть чем помочь.";
        if (b.inCheck(b.white)) return "Шах! Не спеши." + help;
        if (threat == null) return "";
        Board flipped = passed(b);
        int gain = clamp(ifPass) + clamp(now); // насколько соперник выиграл бы, пропусти ты ход
        if (ifPass > 90000) return "Внимание: пахнет матом. Проверь своего короля." + help;
        if (gain < 150) return "";
        if (isFork(flipped, threat)) return "Осторожно: соперник готовит вилку. Смотри на свои крупные фигуры." + help;
        if (flipped.sq[threat.to] != '.') return "Стоп. Что-то из твоего сейчас под ударом." + help;
        return "Соберись: у соперника есть опасная идея. Проверь все его шахи и взятия." + help;
    }

    /** Та же позиция, но ход передан сопернику. */
    static Board passed(Board b) {
        Board x = b.copy();
        x.white = !b.white;
        x.ep = -1;
        return x;
    }

    /** null, если партия идёт. history — ключи всех позиций, включая текущую. */
    public static String result(Board b, List<String> history) {
        if (b.legal().isEmpty())
            return b.inCheck(b.white) ? (b.white ? "Мат. Победили чёрные." : "Мат. Победили белые.") : "Пат. Ничья.";
        if (b.half >= 100) return "Ничья: правило 50 ходов.";
        if (b.insufficient()) return "Ничья: нечем ставить мат.";
        int n = 0;
        for (String k : history) if (k.equals(b.key())) n++;
        return n >= 3 ? "Ничья: троекратное повторение." : null;
    }
}
