# Sherpa resolves Java class and field names in native code.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class app.getknit.translatenative.TranslateJni { *; }
# Duo : le code natif appelle invoke([F)Ljava/lang/Integer; par son nom exact.
-keep class fr.parlance.clavier.Interprete$Rappel { *; }
