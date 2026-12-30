package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.recap.SubjectOption
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class SubjectRowView(context: Context) : LinearLayout(context) {
    companion object {
        const val HEIGHT = 60

        private const val AVATAR_SIZE = 40

        fun createButton(context: Context, option: SubjectOption, onClick: () -> Unit) =
            SubjectRowView(context).apply {
                show(option)
                setPadding(dp(12), 0, dp(16), 0)
                background = sheetSurface(radius = 18)
                setOnClickListener { onClick() }

                addView(
                    sheetText(
                        context,
                        Strings.build_subject_change(),
                        15f,
                        Theme.key_dialogTextBlue2,
                        isBold = true
                    )
                )
            }
    }

    private val avatar = BackupImageView(context).apply { setRoundRadius(dp(AVATAR_SIZE / 2)) }
    private val title = line(16f, Theme.key_dialogTextBlack, isBold = true)
    private val kind = line(13f, Theme.key_dialogTextGray3, isBold = false)

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(avatar, LayoutParams(dp(AVATAR_SIZE), dp(AVATAR_SIZE)))

        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(title)
            addView(kind)
        }

        addView(
            texts,
            LayoutParams(0, -2, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            }
        )
    }

    private fun line(size: Float, colorKey: Int, isBold: Boolean) =
        sheetText(context, "", size, colorKey, isBold).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }

    fun show(option: SubjectOption) {
        title.text = option.title
        kind.text = when (option.subject) {
            RecapSubject.Account -> Strings.build_subject_account_info()
            is RecapSubject.Person -> Strings.build_subject_person_info()
            is RecapSubject.Channel -> Strings.build_subject_channel_info()
        }

        avatar.setForUserOrChat(option.peer, AvatarDrawable().apply { setInfo(option.peer) })
    }
}
