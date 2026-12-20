# PdfBox-Android references an optional JPEG 2000 decoder that isn't shipped; JPX images in statements are skipped.
-dontwarn com.gemalto.jp2.JP2Decoder

# LiteRT-LM's native code finds these classes and their getters by name, and the library ships no rules of its own.
# Without this every chat message crashed the release build (mid == null in nativeCreateConversation).
-keep class com.google.ai.edge.litertlm.** { *; }
