# вызывается из python через рефлексию
-keep class ru.n08i40k.recap.Plugin {
    java.lang.String getBuildDate();

    boolean inject(java.lang.String, android.webkit.ValueCallback);
    void eject();
}

# room
-keepnames class ru.n08i40k.recap.storage.RecapDatabase
-keep class ru.n08i40k.recap.storage.RecapDatabase_Impl {
    <init>();
}

# после оптимизации наследники классов клиента падают с IllegalAccessError
-keepclassmembers,allowshrinking class ru.n08i40k.** extends org.telegram.** {
    *;
}

-keep interface androidx.core.view.OnApplyWindowInsetsListener {
    *;
}

# kotlin у хоста
-keep,allowshrinking class androidx.** {
    *;
}

-dontobfuscate
-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature

# есть в рантайме ART, но отсутствует в android.jar
-dontwarn sun.misc.Unsafe
