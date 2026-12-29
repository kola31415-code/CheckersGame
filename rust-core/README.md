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
