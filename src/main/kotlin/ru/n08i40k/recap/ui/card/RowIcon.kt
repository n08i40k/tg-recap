package ru.n08i40k.recap.ui.card

import org.telegram.messenger.ImageReceiver

private const val CUSTOM_EMOJI_PREFIX = "custom:"
private const val PAID_REACTION = "paid"

internal sealed interface RowIcon {
    data class Emoji(val emoji: String) : RowIcon
    data class CustomEmoji(val documentId: Long) : RowIcon
    data class Peer(val chatId: Long) : RowIcon
}

internal fun iconOf(term: String): RowIcon =
    when {
        term == PAID_REACTION -> RowIcon.Emoji("⭐")

        term.startsWith(CUSTOM_EMOJI_PREFIX) ->
            RowIcon.CustomEmoji(term.removePrefix(CUSTOM_EMOJI_PREFIX).toLong())

        else -> RowIcon.Emoji(term)
    }

internal fun RowIcon.bind(
    accountId: Int,
    peers: PeerDirectory,
    receiver: ImageReceiver,
    sizeDp: Int,
    avatarTextSize: Int,
    textColor: Int
) =
    when (this) {
        is RowIcon.Emoji -> EmojiAnimation.bind(accountId, emoji, receiver, sizeDp)

        is RowIcon.CustomEmoji ->
            EmojiAnimation.bindCustom(accountId, documentId, receiver, sizeDp, textColor)

        is RowIcon.Peer -> peers.bindAvatar(chatId, receiver, avatarTextSize)
    }
