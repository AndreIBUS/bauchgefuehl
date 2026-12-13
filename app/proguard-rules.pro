# Nur ungenutzten Code entfernen, nichts umbenennen (sicher für Jackson/Reflexion).
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,RuntimeVisible*Annotations,KotlinMetadata
# Claude SDK + Jackson: Klassen, die benutzt werden, vollständig behalten
-keepclassmembers class com.anthropic.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class kotlin.Metadata { *; }
-keep class kotlin.reflect.** { *; }
-keep class kotlin.jvm.internal.** { *; }
-dontwarn **
# Room / App
-keep class de.bauchgefuehl.app.** { *; }
-keep class com.anthropic.core.** { *; }
-keep class com.anthropic.client.** { *; }
-keep class com.anthropic.errors.** { *; }
-keep class com.anthropic.models.beta.messages.** { *; }
-keep class com.anthropic.models.beta.AnthropicBeta { *; }
-keep class com.anthropic.models.messages.Model { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class com.anthropic.models.models.** { *; }
