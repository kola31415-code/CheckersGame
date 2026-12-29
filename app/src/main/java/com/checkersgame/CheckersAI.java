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

        int level = clampDifficulty(difficulty);
        if (level == 1) return moves.get(RANDOM.nextInt(moves.size()));

        int flags = (position.rules.mandatoryCapture ? 1 : 0)
                | (position.rules.menCaptureBackward ? 2 : 0)
                | (position.rules.turkishStrike ? 4 : 0)
                | (position.rules.promotionContinuesAsKing ? 8 : 0)
                | (position.rules.majorityCapture ? 16 : 0);
        GameEngine.Move nativeChoice = RustCheckers.bestMove(position.serialize(), position.turn,
                flags, searchDepthForDifficulty(level));
        if (nativeChoice != null) return nativeChoice;

        sortMoves(moves);
        int depth = searchDepthForDifficulty(level);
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
        int tolerance = mistakeToleranceForDifficulty(level);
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

    private static int clampDifficulty(int difficulty) {
        return Math.max(1, Math.min(9, difficulty));
    }

    /**
     * Search depth for each of the nine user-visible levels.
     * Level 1 is random; higher levels search progressively deeper.
     */
    public static int searchDepthForDifficulty(int difficulty) {
        switch (clampDifficulty(difficulty)) {
            case 1: return 0;
            case 2: return 1;
            case 3:
            case 4: return 2;
            case 5:
            case 6: return 3;
            case 7:
            case 8: return 4;
            default: return 5;
        }
    }

    /**
     * A lower-level opponent may choose a move within this score distance
     * from the best move. The tolerance narrows at every level and is zero
     * for the strongest level.
     */
    public static int mistakeToleranceForDifficulty(int difficulty) {
        int level = clampDifficulty(difficulty);
        return (9 - level) * 22;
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
