package ru.n08i40k.recap.debug

import org.telegram.messenger.ImageReceiver
import org.telegram.ui.Components.AvatarDrawable
import ru.n08i40k.recap.ui.card.PeerDirectory

internal object DemoPeerDirectory : PeerDirectory {
    private val names = listOf("Лена Морозова", "Кот Борис", "Максимилиан Константинопольский", "Аня 🌸", "محمد", "Dad")

    private val order = ArrayList<Long>()

    private fun indexOf(dialogId: Long): Int {
        if (dialogId !in order)
            order.add(dialogId)

        return order.indexOf(dialogId)
    }

    override fun nameOf(dialogId: Long): String =
        if (dialogId < 0)
            "Котики и код"
        else
            names[indexOf(dialogId) % names.size]

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bind(indexOf(dialogId).toLong(), nameOf(dialogId), receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bind(names.size.toLong(), "Я", receiver, textSize)

    private fun bind(colorId: Long, name: String, receiver: ImageReceiver, textSize: Int) {
        val placeholder = AvatarDrawable().apply {
            setInfo(colorId, name, null)
            setTextSize(textSize)
        }

        receiver.setImageBitmap(placeholder)
    }
}