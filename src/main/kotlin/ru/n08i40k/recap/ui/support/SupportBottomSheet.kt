package ru.n08i40k.recap.ui.support

import android.graphics.Color
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.TLObject
import org.telegram.ui.ActionBar.BaseFragment
import ru.n08i40k.recap.i18n.Strings

object SupportBottomSheet {
    private const val ACCENT_COLOR = 0xFFCC0000.toInt()
    private const val SUPPORT_BOT_URL = "https://t.me/whitelisty_bot?start=streaks"

    fun open(fragment: BaseFragment, currentAccount: Int, user: TLObject) {
        val bottomSheet =
            CustomPremiumPreviewBottomSheet.Builder(
                fragment,
                currentAccount,
                user,
                Strings.sheet_support_title()
            )
                .withTitleIcon {
                    AnimatedEmojiView.apply(
                        this,
                        5258179403652801593,
                        90,
                        ACCENT_COLOR,
                        7
                    )
                }
                .withDescription(Strings.sheet_support_description())
                .withFeature(
                    R.drawable.msg_filled_datausage,
                    Strings.sheet_support_feature_subscription_title(),
                    Strings.sheet_support_feature_subscription_description()
                )
                .withFeature(
                    R.drawable.msg_filled_data_received,
                    Strings.sheet_support_feature_lte_title(),
                    Strings.sheet_support_feature_lte_description()
                )
                .withFeature(
                    R.drawable.msg_filled_shareout,
                    Strings.sheet_support_feature_referrals_title(),
                    Strings.sheet_support_feature_referrals_description()
                )
                .withFeature(
                    R.drawable.media_like_active,
                    Strings.sheet_support_feature_project_title(),
                    Strings.sheet_support_feature_project_description()
                )
                .withParticles(Color.valueOf(ACCENT_COLOR))
                .withFireworks(Color.valueOf(ACCENT_COLOR))
                .withButton(Strings.sheet_support_button()) {
                    val activity = fragment.parentActivity
                        ?: return@withButton

                    Browser.openUrl(activity, SUPPORT_BOT_URL)
                    dismiss()
                }
                .build()

        bottomSheet.show()
    }
}