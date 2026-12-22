package com.chesscoach.app;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.Random;

/** Stockfish как локальный процесс, общение по UCI. Вызывать не из главного потока. */
public class Engine {
    private final Process proc;
    private final BufferedReader in;
    private final BufferedWriter out;
    private final Random rnd = new Random();

    public static class Result {
        public String best;
        public int score; // для стороны, чей ход; мат = ±100000
    }

    public Engine(String path) throws IOException {
        proc = new ProcessBuilder(path).redirectErrorStream(true).start();
        in = new BufferedReader(new InputStreamReader(proc.getInputStream()));
        out = new BufferedWriter(new OutputStreamWriter(proc.getOutputStream()));
        send("uci");
        waitFor("uciok");
        send("setoption name Hash value 32");
        send("setoption name Threads value " + Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
        ready();
    }

    private void send(String s) throws IOException { out.write(s + "\n"); out.flush(); }

    private String waitFor(String prefix) throws IOException {
        String l;
        while ((l = in.readLine()) != null) if (l.startsWith(prefix)) return l;
        throw new IOException("Stockfish остановился");
    }

    private void ready() throws IOException { send("isready"); waitFor("readyok"); }

    public Result analyse(String fen, int ms) throws IOException {
        send("setoption name UCI_LimitStrength value false");
        send("setoption name Skill Level value 20");
        return search(fen, ms);
    }

    /** Ход бота с силой примерно elo (400–3000). */
    public String botMove(Board b, int elo, int ms) throws IOException {
        if (elo >= 1320) {
            send("setoption name Skill Level value 20");
            send("setoption name UCI_LimitStrength value true");
            send("setoption name UCI_Elo value " + Math.min(elo, 3000));
        } else {
            // ниже 1320 движок не умеет: добавляем случайные ходы
            if (rnd.nextInt(100) < (1320 - elo) * 70 / 920) {
                java.util.List<Board.Move> l = b.legal();
                return l.get(rnd.nextInt(l.size())).uci();
            }
            send("setoption name UCI_LimitStrength value false");
            send("setoption name Skill Level value 0");
        }
        return search(b.fen(), ms).best;
    }

    private Result search(String fen, int ms) throws IOException {
        ready();
        send("position fen " + fen);
        send("go movetime " + ms);
        Result r = new Result();
        String l;
        while ((l = in.readLine()) != null) {
            if (l.startsWith("bestmove")) {
                r.best = l.split(" ")[1];
                return r;
            }
            String[] t = l.split(" ");
            for (int i = 0; i + 2 < t.length; i++) {
                if (!t[i].equals("score")) continue;
                int v = Integer.parseInt(t[i + 2]);
                if (t[i + 1].equals("cp")) r.score = v;
                else r.score = v > 0 ? 100000 - v : -100000 - v;
            }
        }
        throw new IOException("Stockfish остановился");
    }

    public void close() { proc.destroy(); }
}
