# EU KI-GenC – R8-Regeln.
# Die App nutzt keine Reflection-basierten Serializer (JSON über org.json),
# daher sind keine zusätzlichen Keep-Regeln nötig.
-dontwarn org.jetbrains.annotations.**

# Musik-Baukasten: Methoden, die die Web-Seite aufruft (window.KIGenC.trAll / call)
-keepclassmembers class eu.kigenc.app.ui.tools.MusicKitBridge {
    @android.webkit.JavascriptInterface <methods>;
}
