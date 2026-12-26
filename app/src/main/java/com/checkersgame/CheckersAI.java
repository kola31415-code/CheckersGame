package com.checkersgame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class CheckersAI {
    private static final int MATE = 100000;
    private static final Random RANDOM = new Random();

    private CheckersAI() { }

    public static GameEngine.Move chooseMove(GameEngine position, int difficulty) {
        ArrayList<GameEngine.Move> moves = position.legalMoves();
        if (moves.isEmpty()) return null;

        int level = Math.max(1, Math.min(9, difficulty));
        if (level == 1) return moves.get(RANDOM.nextInt(moves.size()));

        sortMoves(moves);
        // Nine gradual levels, from one-ply lookahead to a deeper alpha-beta search.
        int depth = 1 + (level - 1) / 2;
        int rootSide = position.turn;
        int alpha = -MATE, beta = MATE;
        int bestScore = -MATE;
        ArrayList<GameEngine.Move> best = new ArrayList<>();

        for (GameEngine.Move move : moves) {
            GameEngine next = position.copy();
            next.apply(move);
            int score = minimax(next, depth - 1, alpha, beta, rootSide);
            if (score > bestScore) {
                bestScore = score;
                best.clear();
                best.add(move);
            } else if (score == bestScore) {
                best.add(move);
            }
            alpha = Math.max(alpha, bestScore);
        }

        // Lower levels sometimes choose a close alternative, while level 9
        // always selects one of the best-scoring moves.
        int tolerance = (9 - level) * 22;
        if (tolerance > 0) {
            ArrayList<GameEngine.Move> alternatives = new ArrayList<>();
            for (GameEngine.Move move : moves) {
                GameEngine next = position.copy();
                next.apply(move);
                int score = minimax(next, depth - 1, -MATE, MATE, rootSide);
                if (score >= bestScore - tolerance) alternatives.add(move);
            }
            if (!alternatives.isEmpty()) best = alternatives;
        }
        return best.get(RANDOM.nextInt(best.size()));
    }

    private static int minimax(GameEngine position, int depth, int alpha, int beta, int rootSide) {
        ArrayList<GameEngine.Move> moves = position.legalMoves();
        if (moves.isEmpty()) return position.turn == rootSide ? -MATE + depth : MATE - depth;
        if (depth <= 0) return position.evaluate(rootSide);
        sortMoves(moves);
        boolean maximizing = position.turn == rootSide;
        if (maximizing) {
            int value = -MATE;
            for (GameEngine.Move move : moves) {
                GameEngine next = position.copy();
                next.apply(move);
                value = Math.max(value, minimax(next, depth - 1, alpha, beta, rootSide));
                alpha = Math.max(alpha, value);
                if (beta <= alpha) break;
            }
            return value;
        } else {
            int value = MATE;
            for (GameEngine.Move move : moves) {
                GameEngine next = position.copy();
                next.apply(move);
                value = Math.min(value, minimax(next, depth - 1, alpha, beta, rootSide));
                beta = Math.min(beta, value);
                if (beta <= alpha) break;
            }
            return value;
        }
    }

    private static void sortMoves(List<GameEngine.Move> moves) {
        Collections.sort(moves, new Comparator<GameEngine.Move>() {
            @Override public int compare(GameEngine.Move a, GameEngine.Move b) {
                return Integer.compare(b.captured.size(), a.captured.size());
            }
        });
    }
}
