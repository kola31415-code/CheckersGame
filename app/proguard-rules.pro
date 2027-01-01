# Rust JNI symbols are resolved by exported names in libcheckers_core.so.
# Keep the boundary class and native method names stable during R8 shrinking.
-keep class com.checkersgame.RustCheckers { *; }
-keepclasseswithmembers,includedescriptorclasses class * {
    native <methods>;
}
