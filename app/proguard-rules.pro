# FinMate AI — ProGuard / R8 Keep Rules (Release Build)

# Keep Gson annotations, generic type signatures & model classes
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.example.pjmobile.data.remote.** { *; }
-keep class com.example.pjmobile.data.local.CachedUserRecord { *; }
-keep class com.example.pjmobile.data.local.WalletBankInfo { *; }
-keep class com.example.pjmobile.ai.nlp.VocabSpec { *; }
-keep class com.example.pjmobile.domain.usecase.FinancialRagContext { *; }
-keep class com.example.pjmobile.domain.usecase.RagCategorySpend { *; }
-keep class com.example.pjmobile.domain.usecase.RagBudgetAlert { *; }
-keep class com.example.pjmobile.domain.usecase.RagGoalProgress { *; }

# Keep Room entities & DAOs
-keep class com.example.pjmobile.data.local.entity.** { *; }
-keep class com.example.pjmobile.data.local.dao.** { *; }

# Keep WorkManager Workers, Bank Notification Listener & Home Screen AppWidgetProvider
-keep class com.example.pjmobile.notifications.** { *; }
-keep class com.example.pjmobile.ai.bank.BankNotificationListenerService { *; }
-keep class com.example.pjmobile.data.sync.FinMateSyncWorker { *; }
-keep class com.example.pjmobile.widget.FinMateBalanceWidgetProvider { *; }

# Keep LiteRT / TensorFlow Lite JNI classes
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }

# Keep Google ML Kit Text Recognition & MediaPipe GenAI JNI
-keep class com.google.mlkit.** { *; }
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.mediapipe.**
-dontwarn org.tensorflow.lite.**
