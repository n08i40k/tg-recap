package ru.n08i40k.recap.debug

import org.telegram.messenger.ApplicationLoader
import org.telegram.tgnet.SerializedData
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.download.ResponseCache
import java.io.File
import java.security.MessageDigest

internal object FileResponseCache : ResponseCache {
    private const val VECTOR_CONSTRUCTOR = 0x1cb5c415
    private const val FORMAT_MARKER = 0x52454341

    private val directory
        get() = File(ApplicationLoader.applicationContext.filesDir, "recap-debug-responses")

    override fun read(request: TLObject): TLRPC.messages_Messages? {
        val file = fileOf(request).takeIf { it.exists() }
            ?: return null

        return readMessages(file)
    }

    private fun readMessages(file: File): TLRPC.messages_Messages? =
        try {
            val data = SerializedData(file.readBytes())

            val messages =
                if (data.readInt32(true) == FORMAT_MARKER)
                    readBlocks(data)
                else
                    readClientFormat(data)

            TLRPC.TL_messages_messagesSlice()
                .apply { this.messages = ArrayList(messages) }
        } catch (_: Exception) {
            null
        }

    // часть сообщений клиент читает не до конца, поэтому у каждого свой блок
    private fun readBlocks(data: SerializedData): List<TLRPC.Message> =
        List(data.readInt32(true)) {
            readMessage(SerializedData(data.readByteArray(true)))
        }

    private fun readClientFormat(data: SerializedData): List<TLRPC.Message> {
        while (data.readInt32(true) != VECTOR_CONSTRUCTOR)
            continue

        return List(data.readInt32(true)) {
            // после сообщения клиент всегда пишет attachPath
            readMessage(data).also { data.readString(true) }
        }
    }

    private fun readMessage(data: SerializedData): TLRPC.Message =
        TLRPC.Message.TLdeserialize(data, data.readInt32(true), true)

    override fun write(request: TLObject, response: TLRPC.messages_Messages) {
        val data = SerializedData().apply {
            writeInt32(FORMAT_MARKER)
            writeInt32(response.messages.size)
            response.messages.forEach { writeByteArray(bytesOf(it)) }
        }

        directory.mkdirs()
        fileOf(request).writeBytes(data.toByteArray())
    }

    fun clear() {
        directory.deleteRecursively()
    }

    fun describe(): String {
        val files = directory.listFiles().orEmpty()

        val readable = files.count { readMessages(it) != null }

        return "${files.size} responses, $readable readable, ${files.sumOf { it.length() } / 1024} KiB"
    }

    private fun fileOf(request: TLObject): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytesOf(request))

        return File(directory, hash.joinToString("") { "%02x".format(it) })
    }

    private fun bytesOf(value: TLObject): ByteArray =
        SerializedData()
            .also(value::serializeToStream)
            .toByteArray()
}