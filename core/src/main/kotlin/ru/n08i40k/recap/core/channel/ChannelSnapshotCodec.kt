package ru.n08i40k.recap.core.channel

import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.ChatMonthCodec
import ru.n08i40k.recap.core.report.DayCount
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.time.LocalDate
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

object ChannelSnapshotCodec {
    private const val FORMAT_VERSION = 1

    // месяцы внутри снимка записаны своим форматом
    const val VERSION = FORMAT_VERSION * 1000 + ChatMonthCodec.ALGORITHM_VERSION

    fun encode(snapshot: ChannelSnapshot): ByteArray {
        val bytes = ByteArrayOutputStream()

        DataOutputStream(DeflaterOutputStream(bytes)).use { output ->
            output.writeInt(snapshot.savedAt)
            output.writeInt(snapshot.subscribers)
            output.writeAll(snapshot.posts, ::writePost)
            output.writeAll(snapshot.months) { target, month ->
                val payload = ChatMonthCodec.encode(month)

                target.writeInt(payload.size)
                target.write(payload)
            }

            output.writeBoolean(snapshot.audience != null)
            snapshot.audience?.let { writeAudience(output, it) }
        }

        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): ChannelSnapshot =
        DataInputStream(InflaterInputStream(ByteArrayInputStream(bytes)).buffered()).use { input ->
            ChannelSnapshot(
                savedAt = input.readInt(),
                subscribers = input.readInt(),
                posts = input.readAll(::readPost),
                months = input.readAll {
                    ChatMonthCodec.decode(ByteArray(it.readInt()).also(it::readFully))
                },
                audience =
                    if (input.readBoolean())
                        readAudience(input)
                    else
                        null
            )
        }

    private fun writePost(output: DataOutputStream, post: ChannelPost) {
        output.writeInt(post.id)
        output.writeInt(post.date)
        output.writeByte(post.kind.ordinal)
        output.writeLong(post.albumId)
        output.writeBoolean(post.isRepost)
        output.writeInt(post.views)
        output.writeInt(post.forwards)
        output.writeInt(post.comments)
        output.writeAll(post.reactions) { target, reaction ->
            target.writeUTF(reaction.key)
            target.writeInt(reaction.count)
        }
    }

    private fun readPost(input: DataInputStream) = ChannelPost(
        id = input.readInt(),
        date = input.readInt(),
        kind = MessageKind.entries[input.readByte().toInt()],
        albumId = input.readLong(),
        isRepost = input.readBoolean(),
        views = input.readInt(),
        forwards = input.readInt(),
        comments = input.readInt(),
        reactions = input.readAll { PostReaction(it.readUTF(), it.readInt()) }
    )

    private fun writeAudience(output: DataOutputStream, audience: ChannelAudience) {
        output.writeLong(audience.firstDay.toEpochDay())
        output.writeLong(audience.lastDay.toEpochDay())
        output.writeAll(audience.growth, ::writeDay)
        output.writeAll(audience.joined, ::writeDay)
        output.writeAll(audience.left, ::writeDay)
        output.writeAll(audience.followerSources, ::writeNamed)
        output.writeAll(audience.languages, ::writeNamed)
        output.writeDouble(audience.notificationsShare ?: Double.NaN)
    }

    private fun readAudience(input: DataInputStream) = ChannelAudience(
        firstDay = LocalDate.ofEpochDay(input.readLong()),
        lastDay = LocalDate.ofEpochDay(input.readLong()),
        growth = input.readAll(::readDay),
        joined = input.readAll(::readDay),
        left = input.readAll(::readDay),
        followerSources = input.readAll(::readNamed),
        languages = input.readAll(::readNamed),
        notificationsShare = input.readDouble().takeUnless { it.isNaN() }
    )

    private fun writeDay(output: DataOutputStream, day: DayCount) {
        output.writeLong(day.day.toEpochDay())
        output.writeInt(day.count)
    }

    private fun readDay(input: DataInputStream) =
        DayCount(LocalDate.ofEpochDay(input.readLong()), input.readInt())

    private fun writeNamed(output: DataOutputStream, named: NamedCount) {
        output.writeUTF(named.name)
        output.writeLong(named.count)
    }

    private fun readNamed(input: DataInputStream) =
        NamedCount(input.readUTF(), input.readLong())

    private fun <T> DataOutputStream.writeAll(items: List<T>, write: (DataOutputStream, T) -> Unit) {
        writeInt(items.size)
        items.forEach { write(this, it) }
    }

    private fun <T> DataInputStream.readAll(read: (DataInputStream) -> T): List<T> =
        List(readInt()) { read(this) }
}