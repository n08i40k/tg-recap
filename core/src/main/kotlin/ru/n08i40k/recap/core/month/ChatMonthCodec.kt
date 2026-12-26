package ru.n08i40k.recap.core.month

import ru.n08i40k.recap.core.history.Coverage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

object ChatMonthCodec {
    // повышается при любом изменении формата или правил подсчёта
    const val ALGORITHM_VERSION = 2

    fun encode(month: ChatMonth): ByteArray {
        val bytes = ByteArrayOutputStream()

        DataOutputStream(DeflaterOutputStream(bytes)).use { output ->
            output.writeInt(month.month)
            output.writeByte(month.coverage.ordinal)
            output.writeBoolean(month.isHistoryStart)

            writeTrace(output, month.trace)
            month.othersByDay.forEach { output.writeVarInt(it) }

            output.writeVarInt(month.counters.size)

            for ((kind, terms) in month.counters) {
                output.writeByte(kind.ordinal)
                output.writeVarInt(terms.size)

                for (term in terms) {
                    val encodedTerm = term.term.toByteArray()

                    output.writeVarInt(encodedTerm.size)
                    output.write(encodedTerm)
                    output.writeVarInt(term.count)
                    output.writeInt(term.days)
                }
            }

            output.writeVarInt(month.vocabulary.size)
            month.vocabulary.forEach(output::writeLong)

            output.writeVarInt(month.cyrillicLetters)
            output.writeVarInt(month.latinLetters)

            writeRef(output, month.longestMessage)
            writeRef(output, month.mostReactedMessage)
        }

        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): ChatMonth =
        DataInputStream(InflaterInputStream(ByteArrayInputStream(bytes)).buffered()).use { input ->
            ChatMonth(
                month = input.readInt(),
                coverage = Coverage.entries[input.readByte().toInt()],
                isHistoryStart = input.readBoolean(),
                trace = readTrace(input),
                othersByDay = IntArray(31) { input.readVarInt() },
                counters = List(input.readVarInt()) {
                    val kind = CounterKind.entries[input.readByte().toInt()]
                    val terms = List(input.readVarInt()) { readTerm(input) }

                    kind to terms
                }.toMap(),
                vocabulary = LongArray(input.readVarInt()) { input.readLong() },
                cyrillicLetters = input.readVarInt(),
                latinLetters = input.readVarInt(),
                longestMessage = readRef(input),
                mostReactedMessage = readRef(input)
            )
        }

    private fun writeTrace(output: DataOutputStream, trace: ActivityTrace) {
        output.writeVarInt(trace.size)

        var previousDate = 0

        for (index in 0 until trace.size) {
            output.writeVarInt(trace.dates[index] - previousDate)
            output.writeVarInt(trace.flags[index])
            output.writeVarInt(trace.chars[index])
            output.writeVarInt(trace.words[index])
            output.writeVarInt(trace.durations[index])

            previousDate = trace.dates[index]
        }
    }

    private fun readTrace(input: DataInputStream): ActivityTrace {
        val size = input.readVarInt()
        val trace = ActivityTrace(
            IntArray(size),
            IntArray(size),
            IntArray(size),
            IntArray(size),
            IntArray(size)
        )

        var previousDate = 0

        for (index in 0 until size) {
            previousDate += input.readVarInt()

            trace.dates[index] = previousDate
            trace.flags[index] = input.readVarInt()
            trace.chars[index] = input.readVarInt()
            trace.words[index] = input.readVarInt()
            trace.durations[index] = input.readVarInt()
        }

        return trace
    }

    private fun readTerm(input: DataInputStream): TermCount {
        val term = ByteArray(input.readVarInt())
            .also(input::readFully)
            .toString(Charsets.UTF_8)

        return TermCount(term, input.readVarInt(), input.readInt())
    }

    private fun writeRef(output: DataOutputStream, ref: MessageRef?) {
        output.writeBoolean(ref != null)

        if (ref == null)
            return

        output.writeLong(ref.dialogId)
        output.writeInt(ref.messageId)
        output.writeInt(ref.value)
    }

    private fun readRef(input: DataInputStream): MessageRef? {
        if (!input.readBoolean())
            return null

        return MessageRef(input.readLong(), input.readInt(), input.readInt())
    }

    private fun DataOutputStream.writeVarInt(value: Int) {
        var rest = value

        while (rest and 0x7F.inv() != 0) {
            writeByte(rest and 0x7F or 0x80)
            rest = rest ushr 7
        }

        writeByte(rest)
    }

    private fun DataInputStream.readVarInt(): Int {
        var result = 0
        var shift = 0

        while (true) {
            val byte = readUnsignedByte()
            result = result or (byte and 0x7F shl shift)

            if (byte and 0x80 == 0)
                return result

            shift += 7
        }
    }
}
