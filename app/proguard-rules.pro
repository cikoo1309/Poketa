# Poketa release rules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Backup JSON: Gson reflection needs stable field names and generic signatures
-keep class com.poketa.app.core.model.** { *; }
-keep class com.poketa.app.data.backup.** { *; }

# SQLCipher
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
