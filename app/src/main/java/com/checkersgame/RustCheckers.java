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
