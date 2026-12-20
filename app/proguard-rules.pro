# ProGuard / R8 rules for Cinetra (v1.8.9)

# Preserve annotations, JavascriptInterface metadata, generic signatures, and stack trace lines.
-keepattributes *Annotation*,JavascriptInterface,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Keep all WebView @JavascriptInterface classes and methods so R8 never strips JS bridges in release.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.example.ui.screens.InlineEmbedFrameBridge { *; }
-keepclassmembers class com.example.ui.player.VidRiftJsBridge { *; }
-keepclassmembers class com.example.ui.player.ChromelessFrameBridge { *; }

# Keep inline top player & WebView security manager classes used by Compose/WebView callbacks.
-keep class com.example.ui.screens.InlineTopPlayerKt { *; }
-keep class com.example.ui.screens.InlinePreviewState { *; }
-keep class com.example.ui.screens.InlinePreviewState$* { *; }
-keep class com.example.ui.screens.InlinePreviewFailureReason { *; }
-keep class com.example.ui.screens.DetailsRedesignLogic { *; }
-keep class com.example.ui.player.SmartWebViewSecurityManager { *; }
-keep class com.example.ui.player.SmartWebViewSecurityManager$* { *; }

# Keep libmpv JNI classes, callbacks, and observers so native C++ invocations never fail in release.
-keep class is.xyz.mpv.** { *; }
-keepclassmembers class is.xyz.mpv.** { *; }
-keep class com.example.player.CinetraMpvEngine { *; }
-keep class com.example.player.CinetraMpvEngine$* { *; }
-keep interface com.example.player.CinetraEngineSink { *; }
-keepclassmembers class * implements is.xyz.mpv.MPV$EventObserver { *; }
-keepclassmembers class * implements is.xyz.mpv.MPV$LogObserver { *; }

# Keep Match Centre Firestore model and broadcast receivers for v1.9.0
-keep class com.cinetra.shared.model.SportsMatchFixture { *; }
-keep class com.example.sports.MatchReminderReceiver { *; }
-keep class com.example.sports.MatchReminderBootReceiver { *; }
