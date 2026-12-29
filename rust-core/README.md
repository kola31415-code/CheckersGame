# Rust core

The Android UI and lifecycle remain in Java. The position evaluator is implemented
in Rust and called through JNI. A Java fallback is retained for host-side JVM tests.

Install Rust, Android NDK and cargo-ndk:

```sh
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
cargo test --manifest-path rust-core/Cargo.toml
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --release --manifest-path rust-core/Cargo.toml
```

No runtime network permission or remote service is required.


Move execution is also implemented in Rust and exposed through JNI. The Android engine validates the selected move against the current legal-move set before applying it; the Java implementation remains a fallback when the native library is unavailable.


Saved-position validation and match-history sanitation are also handled by Rust
through JNI. Rust validates the 64-cell board encoding and side-to-move value,
filters malformed history records, bounds stored history to the latest 101
entries, and limits move labels. Android `SharedPreferences` remains the
storage provider; Rust does not access Android storage APIs directly.

Rust also owns history append, truncation after undo, and threefold-position
repetition counting. The UI keeps lightweight snapshot objects for rendering,
while history serialization and these state operations cross JNI into Rust.
