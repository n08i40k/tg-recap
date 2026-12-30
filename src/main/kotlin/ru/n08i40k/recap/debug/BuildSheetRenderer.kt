package ru.n08i40k.recap.debug

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.SlideChooseView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.SettingsActivity
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadProgress
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.menu.SettingsEntry
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.recap.SubjectOption
import ru.n08i40k.recap.ui.build.BuildOptionsView
import ru.n08i40k.recap.ui.build.BuildProgressView
import ru.n08i40k.recap.ui.build.ChannelOptionsView
import ru.n08i40k.recap.ui.build.PairOptionsView
import ru.n08i40k.recap.ui.build.ProgressBubbleView
import ru.n08i40k.recap.ui.build.SubjectPickerView
import ru.n08i40k.recap.util.Logger
import ru.n08i40k.recap.util.dp
import java.io.File
import java.time.LocalDate

internal object BuildSheetRenderer {
    private const val WIDTH = 1080
    private const val SETTLE_MS = 900L
    private const val FRAMES = 40
    private const val FRAME_MS = 45L
    private const val SETTINGS_ITEMS = 7

    private val PEOPLE = listOf("Лена Морозова", "Кот Борис", "Максимилиан Константинопольский-Задунайский", "Аня 🌸", "Dad")
    private val CHANNELS = listOf("Котики и код", "Записки на полях")

    suspend fun render(activity: Activity) = withContext(Dispatchers.Main) {
        val options = BuildOptionsView(
            activity,
            demoOption(RecapSubject.Account, Strings.build_subject_account()),
            RecapPeriod.default(LocalDate.now()),
            opensRecap = true,
            onPickSubject = {},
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

        val progress = BuildProgressView(activity, singleChatStatus = null, {}, {}, {}, {})

        progress.show(DownloadProgress(doneChats = 97, totalChats = 225, sentRequests = 400))
        save(activity, progress, "build-progress")

        progress.show(DownloadProgress(doneChats = 97, totalChats = 225, isCalculating = true))
        save(activity, progress, "build-calculating")

        val bubbleStates = mapOf(
            "running" to DownloadState.Running(0, DownloadProgress(doneChats = 97, totalChats = 225)),
            "paused" to DownloadState.Running(
                0,
                DownloadProgress(doneChats = 97, totalChats = 225, isPaused = true)
            ),
            "waiting" to DownloadState.Running(0, DownloadProgress()),
            "finished" to DownloadState.Finished(0, 0),
            "failed" to DownloadState.Failed(0)
        )

        for ((name, state) in bubbleStates) {
            val bubble = ProgressBubbleView(activity, {}, {}).apply { show(state) }

            save(activity, bubble, "build-z-$name", dp(ProgressBubbleView.SIZE))
        }

        val period = RecapPeriod.default(LocalDate.now())
        val people = PEOPLE.mapIndexed { index, name -> demoOption(RecapSubject.Person(index + 1L), name) }
        val channels = CHANNELS.mapIndexed { index, name -> demoOption(RecapSubject.Channel(-index - 1L), name) }

        save(activity, PairOptionsView(activity, people[2], period, {}) { _, _ -> }, "build-pair")
        save(
            activity,
            ChannelOptionsView(activity, channels[0], period, {}, { _, onFound -> onFound(null) }, {}, {}),
            "build-channel"
        )

        val account = demoOption(RecapSubject.Account, Strings.build_subject_account())

        for (showsChannels in listOf(false, true)) {
            val picker = SubjectPickerView(activity, account) {}
                .apply { show(people + channels, showsChannels) }

            save(activity, picker, if (showsChannels) "build-pick-channels" else "build-pick-people")
        }

        renderSettings(activity)
        Logger.info("[Render] all done")
    }

    private fun demoOption(subject: RecapSubject, name: String) =
        SubjectOption(
            subject,
            name,
            TLRPC.TL_user().apply {
                id = name.length.toLong()
                first_name = name
            }
        )

    private fun createSettings(activity: Activity) =
        SettingsActivity().also { settings ->
            SettingsActivity::class.java
                .getDeclaredField("searchItem")
                .apply { isAccessible = true }
                .set(settings, ActionBarMenuItem(activity, null, 0, 0))
        }

    private fun attachImages(view: View) {
        if (view is BackupImageView)
            view.imageReceiver.onAttachedToWindow()

        if (view is ViewGroup)
            (0 until view.childCount).forEach { attachImages(view.getChildAt(it)) }
    }

    private suspend fun renderSettings(activity: Activity) {
        val items = ArrayList<UItem>()

        SettingsActivity::class.java
            .getDeclaredMethod("fillItems", ArrayList::class.java, UniversalAdapter::class.java)
            .apply { isAccessible = true }
            .invoke(createSettings(activity), items, null)

        val factory = SettingsActivity.SettingCell.Factory()
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        for (item in items.take(SETTINGS_ITEMS)) {
            val isCell = item.instanceOf(SettingsActivity.SettingCell.Factory::class.java)

            Logger.info("[Settings] cell=$isCell ours=${item.id == SettingsEntry.ITEM_ID}")

            val view =
                if (isCell)
                    factory.createView(activity, null, 0, 0, null)
                        .also { factory.bindView(it, item, false, null, null) }
                else
                    View(activity).apply { setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray)) }

            column.addView(view, LinearLayout.LayoutParams(-1, if (isCell) -2 else dp(12)))
        }

        save(activity, column, "build-settings")
    }

    private suspend fun save(activity: Activity, view: View, name: String, size: Int? = null) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(size ?: WIDTH, View.MeasureSpec.EXACTLY),
            if (size == null)
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            else
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        attachImages(view)
        delay(SETTLE_MS)

        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)

        // анимации клиента отсчитывают время от первой отрисовки
        repeat(FRAMES) {
            bitmap.eraseColor(Theme.getColor(Theme.key_dialogBackground))
            view.draw(Canvas(bitmap))
            delay(FRAME_MS)
        }

        File(activity.getExternalFilesDir("recap-debug"), "$name.png")
            .outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}