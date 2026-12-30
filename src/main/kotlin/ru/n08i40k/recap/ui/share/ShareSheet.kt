package ru.n08i40k.recap.ui.share

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.CheckBox2
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.palette.RecapPalette
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.share.Redactor
import ru.n08i40k.recap.core.share.ShareOptions
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.AnonymousPartnerDirectory
import ru.n08i40k.recap.ui.card.AnonymousPeerDirectory
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.Phrasing
import ru.n08i40k.recap.ui.card.SharedChannelDirectory
import ru.n08i40k.recap.ui.card.VisiblePeerDirectory
import ru.n08i40k.recap.ui.card.channel.ChannelContent
import ru.n08i40k.recap.ui.card.createCards
import ru.n08i40k.recap.util.dp
import ru.n08i40k.recap.util.runOnMainThread
import java.io.File

internal class ShareSheet(
    activity: Activity,
    private val accountId: Int,
    private val report: RecapReport,
    private val peers: PeerDirectory,
    private val gifts: List<TLRPC.Document>,
    private val palette: RecapPalette,
    private val phrasing: Phrasing,
    private val pattern: Bitmap?,
    firstKey: String,
    private val pair: PairReport?,
    private val startTexts: Map<Int, String>,
    private val channel: ChannelContent?,
    private val onShared: () -> Unit
) : BottomSheet(activity, false), EjectNotifier.Delegate {
    private companion object {
        const val PREVIEW_WIDTH = 396
        const val PREVIEW_WIDTH_DP = 132
        const val PREVIEW_HEIGHT_DP = 234
        const val READY_CHECK_MS = 300L
        const val MAX_READY_CHECKS = 20

        const val SELECTED_ALPHA = 1f
        const val UNSELECTED_ALPHA = 0.35f
        const val UNSELECTED_SCALE = 0.93f
        const val SELECTION_MS = 160L

        const val CHECK_BOX_STYLE = 7
        const val OPTION_PADDING = 22
    }

    private var options = ShareOptions()
    private val selectedKeys = hashSetOf(firstKey)

    private var images: List<ShareImage> = emptyList()
    private val previews = HashMap<String, Preview>()
    private val previewRow = LinearLayout(activity)
    private val previewScroll = HorizontalScrollView(activity)
    private val selectedCount = text("", 14f, Theme.key_dialogTextGray3)
    private val toggleAll = text("", 15f, Theme.key_dialogTextBlue2)
    private val targets = HashMap<ShareTarget, View>()

    private var refreshing: Job? = null
    private var exporting: Job? = null
    private var unsubscribeFromEject: (() -> Unit)? = null

    private inner class Preview(val key: String) : FrameLayout(context) {
        private val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(palette.card(0.0).surface)
            }
        }

        private val checkBox = CheckBox2(context, 24).apply {
            setColor(
                Theme.key_chat_attachCheckBoxBackground,
                Theme.key_chat_attachPhotoBackground,
                Theme.key_chat_attachCheckBoxCheck
            )
            setDrawUnchecked(true)
            setDrawBackgroundAsArc(CHECK_BOX_STYLE)
        }

        init {
            addView(image, LayoutParams(-1, -1))
            addView(
                checkBox,
                LayoutParams(dp(28), dp(28), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(6)
                    rightMargin = dp(6)
                }
            )

            setOnClickListener {
                if (!selectedKeys.remove(key))
                    selectedKeys.add(key)

                updateSelection(isAnimated = true)
            }
        }

        fun show(bitmap: Bitmap) = image.setImageBitmap(bitmap)

        fun setSelection(isSelected: Boolean, isAnimated: Boolean) {
            this.isSelected = isSelected
            checkBox.setChecked(isSelected, isAnimated)

            val scale = if (isSelected) 1f else UNSELECTED_SCALE

            image.animate()
                .scaleX(scale)
                .scaleY(scale)
                .setDuration(if (isAnimated) SELECTION_MS else 0L)
                .start()
        }
    }

    init {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(10))
        }

        content.addView(createHeader())

        previewRow.setPadding(dp(18), 0, dp(8), 0)
        previewScroll.isHorizontalScrollBarEnabled = false
        previewScroll.addView(previewRow)
        content.addView(previewScroll, LinearLayout.LayoutParams(-1, dp(PREVIEW_HEIGHT_DP)))

        content.addView(
            ScrollView(activity).apply { addView(createOptions()) },
            LinearLayout.LayoutParams(-1, -2, 1f)
        )
        content.addView(createTargets())

        setCustomView(content)
        rebuild()
        scrollToSelected()
    }

    private fun text(value: String, size: Float, colorKey: Int) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(Theme.getColor(colorKey))
        }

    private fun createHeader() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(22), 0, dp(10), dp(14))

        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                text(Strings.share_title(), 20f, Theme.key_dialogTextBlack)
                    .apply { typeface = AndroidUtilities.bold() }
            )
            addView(selectedCount)
        }

        toggleAll.typeface = AndroidUtilities.bold()
        toggleAll.setPadding(dp(12), dp(10), dp(12), dp(10))
        toggleAll.background = Theme.createSimpleSelectorRoundRectDrawable(
            dp(8),
            Color.TRANSPARENT,
            Theme.getColor(Theme.key_dialogButtonSelector)
        )
        toggleAll.setOnClickListener { toggleAll() }

        addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        addView(toggleAll)
    }

    private fun createOptions() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(16), 0, dp(6))

        addView(
            text(Strings.share_options_title(), 15f, Theme.key_dialogTextBlue2).apply {
                typeface = AndroidUtilities.bold()
                setPadding(dp(22), 0, dp(22), dp(4))
            }
        )

        if (channel != null) {
            addChannelOptions(this)
            return@apply
        }

        addOption(this, Strings.share_option_names(), options.showsNames) {
            options = options.copy(showsNames = it)
        }
        addOption(this, Strings.share_option_words(), options.showsWords) {
            options = options.copy(showsWords = it)
        }

        if (pair == null) {
            addOption(this, Strings.share_option_logins(), options.showsLogins) {
                options = options.copy(showsLogins = it)
            }
            addOption(this, Strings.share_option_account(), options.showsAccount) {
                options = options.copy(showsAccount = it)
            }
        }

        addOption(this, Strings.share_option_numbers(), options.showsExactNumbers) {
            options = options.copy(showsExactNumbers = it)
        }
        addOption(this, Strings.share_option_self(), options.showsSelf) {
            options = options.copy(showsSelf = it)
        }
    }

    private fun addChannelOptions(parent: LinearLayout) {
        addOption(parent, Strings.share_option_channel(), options.showsSelf) {
            options = options.copy(showsSelf = it)
        }
        addOption(parent, Strings.share_option_posts(), options.showsPosts) {
            options = options.copy(showsPosts = it)
        }
        addOption(parent, Strings.share_option_audience(), options.showsAudience) {
            options = options.copy(showsAudience = it)
        }
        addOption(parent, Strings.share_option_numbers(), options.showsExactNumbers) {
            options = options.copy(showsExactNumbers = it)
        }
    }

    private fun addOption(
        parent: LinearLayout,
        title: String,
        isChecked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val cell = TextCheckCell(context, OPTION_PADDING, true).apply {
            setTextAndCheck(title, isChecked, false)
            background = Theme.getSelectorDrawable(false)

            setOnClickListener {
                setChecked(!this.isChecked)
                onChanged(this.isChecked)
                rebuild()
            }
        }

        parent.addView(cell, LinearLayout.LayoutParams(-1, -2))
    }

    private fun createTargets() = LinearLayout(context).apply {
        setPadding(dp(12), dp(10), dp(12), 0)

        addTarget(this, Strings.share_target_chat(), R.drawable.msg_send, ShareTarget.CHAT)
        addTarget(this, Strings.share_target_story(), R.drawable.msg_menu_stories, ShareTarget.STORY)
        addTarget(this, Strings.share_target_gallery(), R.drawable.msg_gallery, ShareTarget.GALLERY)
        addTarget(this, Strings.share_target_app(), R.drawable.msg_shareout, ShareTarget.OTHER_APP)
    }

    private fun addTarget(parent: LinearLayout, title: String, iconId: Int, target: ShareTarget) {
        val accent = Theme.getColor(Theme.key_featuredStickers_addButton)

        val icon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(iconId)
            setColorFilter(Theme.getColor(Theme.key_featuredStickers_buttonText))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
        }

        val label = text(title, 13f, Theme.key_dialogTextBlack).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(6), 0, 0)
        }

        val button = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = title
            addView(icon, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(label, LinearLayout.LayoutParams(-1, -2))
            setOnClickListener { export(target) }
        }

        targets[target] = button
        parent.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun toggleAll() {
        if (selectedKeys.size == images.size)
            selectedKeys.clear()
        else
            images.mapTo(selectedKeys) { it.card.key }

        updateSelection(isAnimated = true)
    }

    private fun rebuild() {
        val self = peers.takeIf { options.showsSelf }

        val shownPeers = when {
            channel != null -> SharedChannelDirectory(self)
            options.showsNames -> VisiblePeerDirectory(peers, self)
            pair != null -> AnonymousPartnerDirectory(self)
            else -> AnonymousPeerDirectory(self)
        }

        val environment = CardEnvironment(
            accountId,
            Redactor.redact(report, options),
            palette,
            shownPeers,
            CardLabels(report.period, options.showsExactNumbers),
            phrasing,
            gifts = gifts,
            pair = pair?.let { Redactor.redact(it, options) },
            startTexts = if (options.showsWords) startTexts else emptyMap(),
            channel = channel?.let(::redact)
        )

        images.forEach { it.card.detach() }
        images = createCards(environment)
            .map { ShareImage(it, titleOf(environment.labels), pattern) }
        images.forEach { it.card.attach(previewScroll) }

        selectedKeys.retainAll(images.mapTo(HashSet()) { it.card.key })

        showPreviews()
        updateSelection(isAnimated = false)
        refreshPreviews()
    }

    private fun redact(channel: ChannelContent) =
        ChannelContent(
            Redactor.redact(channel.report, options),
            if (options.showsPosts) channel.previews else emptyMap(),
            channel.subscriberIds
        )

    private fun titleOf(labels: CardLabels): String {
        if (channel != null && options.showsSelf)
            return Strings.player_pair_title(peers.nameOf(channel.report.channelId), labels.periodName)

        if (pair != null || channel != null)
            return Strings.player_title(labels.periodName)

        val title = Strings.player_title(labels.periodName)

        val name = UserConfig.getInstance(accountId).currentUser?.first_name
            ?.takeIf { options.showsSelf && it.isNotBlank() }
            ?: return title

        return "$name · $title"
    }

    private fun showPreviews() {
        val scrollX = previewScroll.scrollX

        previewRow.removeAllViews()

        for (image in images) {
            val preview = previews.getOrPut(image.card.key) { Preview(image.card.key) }
            preview.contentDescription = image.card.description

            previewRow.addView(
                preview,
                LinearLayout.LayoutParams(dp(PREVIEW_WIDTH_DP), -1).apply { rightMargin = dp(10) }
            )
        }

        previewScroll.post { previewScroll.scrollTo(scrollX, 0) }
    }

    private fun updateSelection(isAnimated: Boolean) {
        previews.values.forEach { it.setSelection(it.key in selectedKeys, isAnimated) }

        selectedCount.text = Strings.share_selected(selectedKeys.size, images.size)
        toggleAll.text =
            if (selectedKeys.size == images.size)
                Strings.share_select_none()
            else
                Strings.share_select_all()

        updateTargets()
    }

    private fun updateTargets() =
        targets.forEach { (target, button) ->
            val isAvailable =
                if (target == ShareTarget.STORY)
                    selectedKeys.size == 1
                else
                    selectedKeys.isNotEmpty()

            button.isEnabled = selectedKeys.isNotEmpty()
            button.alpha = if (isAvailable) SELECTED_ALPHA else UNSELECTED_ALPHA
        }

    private fun scrollToSelected() = previewScroll.post {
        previews.values
            .firstOrNull { it.key in selectedKeys }
            ?.let { previewScroll.scrollTo(it.left - dp(18), 0) }
    }

    private fun refreshPreviews() {
        refreshing?.cancel()

        val shown = images.sortedByDescending { it.card.key in selectedKeys }

        refreshing = Plugin.getInstance().backgroundScope.launch {
            var unfinished = renderPreviews(shown)

            var checks = 0

            do {
                delay(READY_CHECK_MS)
                unfinished = renderPreviews(unfinished)
            } while (unfinished.isNotEmpty() && ++checks < MAX_READY_CHECKS)

            renderPreviews(shown)
        }
    }

    // по одной картинке за раз, чтобы лист не замирал
    private suspend fun renderPreviews(shown: List<ShareImage>): List<ShareImage> =
        shown.filterNot { image ->
            onMain {
                if (image in images)
                    previews[image.card.key]?.show(image.render(PREVIEW_WIDTH))

                image.card.isReady
            }
        }

    private suspend fun <T> onMain(block: () -> T): T {
        val result = CompletableDeferred<T>()
        runOnMainThread { result.complete(block()) }

        return result.await()
    }

    private fun export(target: ShareTarget) {
        if (exporting?.isActive == true)
            return

        if (!target.isAvailable(accountId)) {
            showError(Strings.share_error_account())
            return
        }

        val selected = images.filter { it.card.key in selectedKeys }

        if (target == ShareTarget.STORY && selected.size > 1) {
            showError(Strings.share_error_story())
            return
        }

        targets.values.forEach { it.alpha = UNSELECTED_ALPHA }

        exporting = Plugin.getInstance().backgroundScope.launch {
            repeat(MAX_READY_CHECKS) {
                if (onMain { selected.any { !it.card.isReady } })
                    delay(READY_CHECK_MS)
            }

            ShareTarget.deleteFiles()

            val files = selected.mapIndexed { index, image ->
                write(onMain { image.render(ShareImage.WIDTH) }, ShareTarget.createFile(index))
            }

            onMain {
                dismiss()
                onShared()
                target.send(accountId, files)
            }
        }
    }

    private fun showError(message: String) {
        AlertDialog.Builder(context)
            .setMessage(message)
            .setPositiveButton(Strings.dialog_ok(), null)
            .show()
    }

    private fun write(bitmap: Bitmap, file: File): File {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()

        return file
    }

    override fun onStart() {
        super.onStart()

        if (unsubscribeFromEject == null)
            unsubscribeFromEject = EjectNotifier.subscribe(this)
    }

    override fun onStop() {
        unsubscribeFromEject?.invoke()
        unsubscribeFromEject = null

        super.onStop()
    }

    override fun dismiss() {
        refreshing?.cancel()
        images.forEach { it.card.detach() }

        super.dismiss()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)

        if (SharedConfig.appLocked) {
            dismiss()
            onShared()
        }
    }

    override fun onEject() = runOnMainThread { dismiss() }
}