package ru.n08i40k.recap.ui.share

import org.telegram.messenger.AccountInstance
import org.telegram.messenger.SendMessagesHelper
import java.io.File

internal object MediaSender {
    private const val FIXED_PARAMETERS = 3

    // набор параметров меняется почти в каждой версии клиента, а порядок флагов постоянный
    private val prepareSendingMedia by lazy {
        SendMessagesHelper::class.java.declaredMethods
            .filter { it.name == "prepareSendingMedia" }
            .minBy { it.parameterTypes.size }
    }

    fun send(accountId: Int, dialogId: Long, files: List<File>) {
        val media = files.mapTo(ArrayList()) { file ->
            SendMessagesHelper.SendingMediaInfo().apply { path = file.path }
        }

        val isForcedDocument = false
        val isGrouped = media.size > 1
        val hasNotification = true
        val flags = listOf(isForcedDocument, isGrouped, hasNotification).iterator()

        val defaults = prepareSendingMedia.parameterTypes
            .drop(FIXED_PARAMETERS)
            .map { type ->
                when (type) {
                    Boolean::class.javaPrimitiveType -> flags.hasNext() && flags.next()
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    else -> null
                }
            }

        prepareSendingMedia.invoke(
            null,
            AccountInstance.getInstance(accountId),
            media,
            dialogId,
            *defaults.toTypedArray<Any?>()
        )
    }
}
