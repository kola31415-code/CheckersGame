# Rust core

This crate is the first native component of CheckersGame. The Android UI, preferences,
animations and Android lifecycle remain in Java. The position evaluator is implemented
in Rust and called through JNI by the Java game layer.

## Local build

Install Rust, the Android NDK and cargo-ndk, then run:

```sh
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
cargo test --manifest-path rust-core/Cargo.toml
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --release --manifest-path rust-core/Cargo.toml
```

The app has no network permission. Rust code is compiled into the APK; no runtime
network access or remote service is used.
