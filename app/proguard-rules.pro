# Reglas ProGuard/R8 de EscudoWeb (blindaje anti-copia)
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable

# kotlinx.serialization (version.json de actualizaciones)
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.andymatt1.escudoweb.**$$serializer { *; }
-keepclassmembers class com.andymatt1.escudoweb.** {
    *** Companion;
}
-keepclasseswithmembers class com.andymatt1.escudoweb.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# El motor de análisis se llama por reflejo desde el monitor de apps:
# se mantiene estable para que la vigilancia en tiempo real no se rompa.
-keep class com.andymatt1.escudoweb.analysis.** { *; }
-keep class com.andymatt1.escudoweb.security.** { *; }
-keep class com.andymatt1.escudoweb.license.** { *; }

# Componentes declarados en el manifest
-keep class com.andymatt1.escudoweb.MainActivity
-keep class com.andymatt1.escudoweb.SplashActivity
-keep class com.andymatt1.escudoweb.vpn.DnsVpnService
-keep class com.andymatt1.escudoweb.analysis.ThreatMonitor
-keep class com.andymatt1.escudoweb.updater.PackageReplacedReceiver
