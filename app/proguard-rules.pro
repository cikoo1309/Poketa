# Poketa release rules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

# SQLCipher
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
