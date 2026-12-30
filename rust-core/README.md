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


Current saves are written as versioned `CKS1:<turn>:<64-cell-board>` records.
Rust owns encoding and decoding through JNI. Android continues to persist the
opaque versioned record in `SharedPreferences`. Existing installations remain
compatible: when no valid versioned record is available, the app reads the
legacy `board` and `turn` keys and writes both legacy fields alongside the
versioned record during migration.

Rust also owns history validation, append/truncate operations, repetition
counting, and indexed entry decoding. Android keeps a bounded in-memory
snapshot list for UI and undo presentation, while persistence encoding and
history record parsing are performed by the Rust core when JNI is available.


The native AI also selects moves for all nine difficulty levels. Search depth and the allowed evaluation margin are applied in Rust, and Java uses its local search only when JNI is unavailable.
