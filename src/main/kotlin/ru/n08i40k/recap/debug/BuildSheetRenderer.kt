package ru.n08i40k.recap.debug

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.SlideChooseView
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadProgress
import ru.n08i40k.recap.ui.build.BuildOptionsView
import ru.n08i40k.recap.ui.build.BuildProgressView
import ru.n08i40k.recap.ui.build.PairOptionsView
import ru.n08i40k.recap.util.Logger
import java.io.File
import java.time.LocalDate

internal object BuildSheetRenderer {
    private const val WIDTH = 1080
    private const val SETTLE_MS = 900L

    suspend fun render(activity: Activity) = withContext(Dispatchers.Main) {
        val options = BuildOptionsView(
            activity,
            RecapPeriod.default(LocalDate.now()),
            opensRecap = true,
            onStart = { _, _ -> },
            onStats = {}
        )

        save(activity, options, "build-normal")

        val slider = (0 until options.childCount)
            .map(options::getChildAt)
            .first { it is SlideChooseView }

        for ((position, name) in listOf(0.05f to "build-fast", 0.95f to "build-full")) {
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val now = SystemClock.uptimeMillis()
                val event = MotionEvent.obtain(
                    now,
                    now,
                    action,
                    slider.width * position,
                    slider.height * 0.7f,
                    0
                )

                slider.dispatchTouchEvent(event)
                event.recycle()
            }

            save(activity, options, name)
        }

        val progress = BuildProgressView(activity, singleChatStatus = null, {}, {}, {})

        progress.show(DownloadProgress(doneChats = 97, totalChats = 225, sentRequests = 400))
        save(activity, progress, "build-progress")

        val pairOptions = PairOptionsView(activity, RecapPeriod.default(LocalDate.now())) { _, _ -> }

        save(activity, pairOptions, "build-pair")
        Logger.info("[Render] all done")
    }

    private suspend fun save(activity: Activity, view: View, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        delay(SETTLE_MS)

        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)

        // анимации клиента отсчитывают время от первой отрисовки
        repeat(2) {
            bitmap.eraseColor(Theme.getColor(Theme.key_dialogBackground))
            view.draw(Canvas(bitmap))
            delay(SETTLE_MS)
        }

        File(activity.getExternalFilesDir("recap-debug"), "$name.png")
            .outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}