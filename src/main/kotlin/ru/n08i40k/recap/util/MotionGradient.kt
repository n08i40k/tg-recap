package ru.n08i40k.recap.util

import android.graphics.Bitmap
import android.graphics.drawable.Drawable

// пакет MotionBackgroundDrawable зависит от версии клиента
internal object MotionGradient {
    private val drawableClass: Class<*> =
        runCatching { Class.forName("org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable") }
            .getOrElse { Class.forName("org.telegram.ui.Components.MotionBackgroundDrawable") }

    private val intType = Int::class.javaPrimitiveType!!

    private val constructor = drawableClass.getConstructor(
        intType,
        intType,
        intType,
        intType,
        Boolean::class.javaPrimitiveType!!
    )

    private val setPhase = drawableClass.getMethod("setPhase", intType)
    private val getBitmap = drawableClass.getMethod("getBitmap")
    private val getPatternBitmap = drawableClass.getMethod("getPatternBitmap")

    fun create(colors: List<Int>, phase: Int): Bitmap {
        val drawable = constructor.newInstance(colors[0], colors[1], colors[2], colors[3], false)

        setPhase.invoke(drawable, phase)

        return getBitmap.invoke(drawable) as Bitmap
    }

    fun patternOf(wallpaper: Drawable): Bitmap? =
        wallpaper
            .takeIf(drawableClass::isInstance)
            ?.let { getPatternBitmap.invoke(it) as? Bitmap }
}
