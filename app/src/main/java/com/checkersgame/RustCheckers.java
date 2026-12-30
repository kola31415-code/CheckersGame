package com.checkersgame;

/** JNI boundary with a host-test fallback for local JVM unit tests. */
public final class RustCheckers {
    private static final boolean NATIVE_AVAILABLE;
    static {
        boolean loaded;
        try { System.loadLibrary("checkers_core"); loaded = true; }
        catch (UnsatisfiedLinkError error) { loaded = false; }
        NATIVE_AVAILABLE = loaded;
    }
    private RustCheckers() { }
    private static native int nativeEvaluate(String serializedBoard, int perspective);
    private static native String nativeLegalMoves(String serializedBoard, int turn, int flags);
    private static native String nativeBestMove(String serializedBoard, int turn, int flags, int depth);
    private static native String nativeChooseMove(String serializedBoard, int turn, int flags, int difficulty);
    private static native String nativeApplyMove(String serializedBoard, int from, String path, String victims, int flags);
    private static native boolean nativeValidateSavedState(String serializedBoard, int turn);
    private static native String nativeValidateHistory(String history);
    private static native String nativeAppendHistory(String history, String board, int turn, String label);
    private static native String nativeTruncateHistory(String history, int keep);
    private static native int nativeRepetitionCount(String history, String board, int turn);
    private static native String nativeEncodeSavedState(String board, int turn);
    private static native String nativeDecodeSavedState(String encoded);
    private static native int nativeHistoryCount(String history);
    private static native String nativeHistoryEntry(String history, int index);

    /** Number of validated history entries, or null when native code is unavailable. */
    public static Integer historyCount(String history) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeHistoryCount(history == null ? "" : history);
    }

    /** Returns one validated history entry in board:turn:label form. */
    public static String historyEntry(String history, int index) {
        if (!NATIVE_AVAILABLE || index < 0) return null;
        return nativeHistoryEntry(history == null ? "" : history, index);
    }

    /** Encodes a versioned save record; null means invalid data or unavailable JNI. */
    public static String encodeSavedState(String board, int turn) {
        if (!NATIVE_AVAILABLE || board == null) return null;
        return nativeEncodeSavedState(board, turn);
    }

    /** Decodes a versioned save record to [board, turn], or null if invalid/unavailable. */
    public static String[] decodeSavedState(String encoded) {
        if (!NATIVE_AVAILABLE || encoded == null) return null;
        String decoded = nativeDecodeSavedState(encoded);
        if (decoded == null || (decoded.length() != 66 && decoded.length() != 67) || decoded.charAt(64) != ':') return null;
        return new String[] { decoded.substring(0, 64), decoded.substring(65) };
    }

    public static GameEngine.Move bestMove(String board, int turn, int flags, int depth) {
        if (!NATIVE_AVAILABLE) return null;
        return decodeMove(nativeBestMove(board, turn, flags, depth));
    }

    /** Rust applies the full nine-level difficulty policy, including controlled mistakes. */
    public static GameEngine.Move chooseMove(String board, int turn, int flags, int difficulty) {
        if (!NATIVE_AVAILABLE) return null;
        return decodeMove(nativeChooseMove(board, turn, flags, difficulty));
    }

    private static GameEngine.Move decodeMove(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        String[] fields = encoded.split("\\|", -1);
        if (fields.length != 3) return null;
        try {
            int from = Integer.parseInt(fields[0]);
            java.util.ArrayList<GameEngine.Cell> path = new java.util.ArrayList<>();
            java.util.ArrayList<GameEngine.Cell> captured = new java.util.ArrayList<>();
            if (!fields[1].isEmpty()) for (String value : fields[1].split(",")) {
                int index = Integer.parseInt(value);
                if (index < 0 || index >= 64) return null;
                path.add(new GameEngine.Cell(index / 8, index % 8));
            }
            if (!fields[2].isEmpty()) for (String value : fields[2].split(",")) {
                int index = Integer.parseInt(value);
                if (index < 0 || index >= 64) return null;
                captured.add(new GameEngine.Cell(index / 8, index % 8));
            }
            if (from < 0 || from >= 64 || path.isEmpty()) return null;
            return new GameEngine.Move(from / 8, from % 8, path, captured);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static java.util.ArrayList<GameEngine.Move> legalMoves(String board, int turn, int flags) {
        if (!NATIVE_AVAILABLE) return null;
        String encoded = nativeLegalMoves(board, turn, flags);
        java.util.ArrayList<GameEngine.Move> result = new java.util.ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return result;
        for (String item : encoded.split(";")) {
            String[] fields = item.split("\\|", -1);
            if (fields.length != 3) continue;
            try {
                int from = Integer.parseInt(fields[0]);
                java.util.ArrayList<GameEngine.Cell> path = new java.util.ArrayList<>();
                java.util.ArrayList<GameEngine.Cell> captured = new java.util.ArrayList<>();
                if (!fields[1].isEmpty()) for (String value : fields[1].split(",")) {
                    int index = Integer.parseInt(value);
                    path.add(new GameEngine.Cell(index / 8, index % 8));
                }
                if (!fields[2].isEmpty()) for (String value : fields[2].split(",")) {
                    int index = Integer.parseInt(value);
                    captured.add(new GameEngine.Cell(index / 8, index % 8));
                }
                if (!path.isEmpty()) result.add(new GameEngine.Move(from / 8, from % 8, path, captured));
            } catch (NumberFormatException ignored) { }
        }
        return result;
    }

    public static String applyMove(String board, GameEngine.Move move, int flags) {
        if (!NATIVE_AVAILABLE || move == null || move.path == null || move.path.isEmpty()) return null;
        StringBuilder path = new StringBuilder();
        for (GameEngine.Cell cell : move.path) {
            if (path.length() > 0) path.append(',');
            path.append(cell.row * 8 + cell.col);
        }
        StringBuilder victims = new StringBuilder();
        for (GameEngine.Cell cell : move.captured) {
            if (victims.length() > 0) victims.append(',');
            victims.append(cell.row * 8 + cell.col);
        }
        return nativeApplyMove(board, move.fromRow * 8 + move.fromCol,
                path.toString(), victims.toString(), flags);
    }

    /** Returns null when JNI is unavailable, otherwise the Rust validation result. */
    public static Boolean validateSavedState(String board, int turn) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeValidateSavedState(board, turn);
    }

    /** Returns null when JNI is unavailable; otherwise a sanitized, bounded history string. */
    public static String validateHistory(String history) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeValidateHistory(history == null ? "" : history);
    }

    /** Appends a validated snapshot and keeps the newest 101 entries. */
    public static String appendHistory(String history, String board, int turn, String label) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeAppendHistory(history == null ? "" : history, board, turn, label == null ? "" : label);
    }

    /** Keeps only the newest requested number of valid snapshots. */
    public static String truncateHistory(String history, int keep) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeTruncateHistory(history == null ? "" : history, Math.max(0, keep));
    }

    /** Counts occurrences of a position with the same side to move. */
    public static Integer repetitionCount(String history, String board, int turn) {
        if (!NATIVE_AVAILABLE) return null;
        return nativeRepetitionCount(history == null ? "" : history, board, turn);
    }

    public static int evaluate(String board, int perspective) {
        if (NATIVE_AVAILABLE) return nativeEvaluate(board, perspective);
        if (board == null || board.length() != 64 || (perspective != 1 && perspective != -1)) return 0;
        int score = 0;
        for (int i = 0; i < 64; i++) {
            int row = i / 8, col = i % 8, side, value;
            switch (board.charAt(i)) {
                case 'w': side = 1; value = 100 + (6 - row) * 3; break;
                case 'b': side = -1; value = 100 + (row - 1) * 3; break;
                case 'W': side = 1; value = 320; break;
                case 'B': side = -1; value = 320; break;
                case '.': continue;
                default: return 0;
            }
            if (row >= 2 && row <= 5 && col >= 2 && col <= 5) value += 4;
            score += side * value;
        }
        return score * perspective;
    }
}
