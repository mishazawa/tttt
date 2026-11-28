# sherpa-onnx's native code reads the fields of its Kotlin config classes and creates its
# result classes through JNI by name, so R8 must not rename or remove any of them.
-keep class com.k2fsa.sherpa.onnx.** { *; }
