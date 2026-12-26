package ru.n08i40k.recap.util

import android.os.Bundle
import org.telegram.messenger.MessagesStorage
import org.telegram.ui.DialogsActivity
import java.lang.reflect.Proxy

private const val DIALOGS_TYPE_FORWARD = 3

fun createDialogPicker(onPicked: (peerId: Long) -> Unit): DialogsActivity {
    val fragment = DialogsActivity(Bundle().apply {
        putBoolean("onlySelect", true)
        putBoolean("resetDelegate", false)
        putBoolean("closeFragment", true)
        putInt("dialogsType", DIALOGS_TYPE_FORWARD)
    })

    val delegate = Proxy.newProxyInstance(
        DialogsActivity.DialogsActivityDelegate::class.java.classLoader,
        arrayOf(DialogsActivity.DialogsActivityDelegate::class.java)
    ) { _, method, args ->
        if (method.name != "didSelectDialogs")
            return@newProxyInstance false

        val peerId = (args?.getOrNull(1) as? List<*>)
            ?.filterIsInstance<MessagesStorage.TopicKey>()
            ?.firstOrNull()
            ?.dialogId

        // клиент не закрывает выбор чата сам
        fragment.finishFragment()

        peerId?.let(onPicked)

        true
    } as DialogsActivity.DialogsActivityDelegate

    fragment.setDelegate(delegate)

    return fragment
}