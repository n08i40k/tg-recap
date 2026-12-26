package ru.n08i40k.recap.ui.player

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.util.dp
import ru.n08i40k.recap.util.runOnMainThread

internal class ReturnButton private constructor(
    private val activity: Activity,
    private val chat: ChatActivity,
    private val onReturn: () -> Unit
) : View.OnAttachStateChangeListener, EjectNotifier.Delegate {
    companion object {
        private const val BOTTOM_MARGIN = 132

        fun openChat(activity: Activity, message: MessageRef, onReturn: () -> Unit) {
            val arguments = Bundle().apply {
                if (message.dialogId > 0)
                    putLong("user_id", message.dialogId)
                else
                    putLong("chat_id", -message.dialogId)

                putInt("message_id", message.messageId)
            }

            val chat = ChatActivity(arguments)

            if (LaunchActivity.getSafeLastFragment()?.presentFragment(chat) != true)
                return

            ReturnButton(activity, chat, onReturn).follow()
        }
    }

    private val button = TextView(activity).apply {
        text = Strings.player_return()
        textSize = 15f
        typeface = AndroidUtilities.bold()
        gravity = Gravity.CENTER
        setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        setPadding(dp(20), 0, dp(20), 0)
        elevation = dp(4).toFloat()

        background = GradientDrawable().apply {
            cornerRadius = dp(21).toFloat()
            setColor(Theme.getColor(Theme.key_featuredStickers_addButton) or Color.BLACK)
        }

        setOnClickListener {
            stop()
            chat.finishFragment()
            onReturn()
        }
    }

    private var unsubscribeFromEject: (() -> Unit)? = null

    private fun follow() {
        val chatView = chat.fragmentView
            ?: return

        unsubscribeFromEject = EjectNotifier.subscribe(this)
        chatView.addOnAttachStateChangeListener(this)

        if (chatView.isAttachedToWindow)
            show()
    }

    private fun show() {
        if (button.parent != null)
            return

        val layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(42),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(BOTTOM_MARGIN) }

        (activity.window.decorView as ViewGroup).addView(button, layoutParams)
    }

    private fun remove() {
        (button.parent as? ViewGroup)?.removeView(button)
    }

    private fun stop() {
        chat.fragmentView?.removeOnAttachStateChangeListener(this)
        unsubscribeFromEject?.invoke()
        remove()
    }

    override fun onViewAttachedToWindow(view: View) = show()

    override fun onViewDetachedFromWindow(view: View) = remove()

    override fun onEject() = runOnMainThread { stop() }
}