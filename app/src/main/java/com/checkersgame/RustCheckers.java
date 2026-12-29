package com.checkersgame;

/** Thin JNI boundary. Game rules and evaluation live in the Rust core. */
public final class RustCheckers {
    static {
        System.loadLibrary("checkers_core");
    }

    private RustCheckers() { }

    public static native int nativeEvaluate(String serializedBoard, int perspective);
}
