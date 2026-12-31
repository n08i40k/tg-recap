package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject

// с 13.5.0 часть классов TLRPC лежит в org.telegram.tlgen под другими именами
internal class TlClass(legacyName: String, generatedName: String) {
    private val generatedType: Class<*>? =
        runCatching { Class.forName("org.telegram.tlgen.$generatedName") }.getOrNull()

    val type: Class<*> =
        generatedType
            ?: Class.forName("org.telegram.tgnet.$legacyName")

    val isGenerated: Boolean =
        generatedType != null

    fun isInstance(value: Any?): Boolean =
        type.isInstance(value)

    fun create(vararg values: Pair<String, Any?>): TLObject {
        val instance = type.getConstructor().newInstance() as TLObject

        for ((name, value) in values)
            type.getField(name).set(instance, value)

        return instance
    }

    fun <T> field(name: String): TlField<T> =
        TlField(type, name)
}

internal class TlField<T>(owner: Class<*>, name: String) {
    private val field = owner.getField(name)

    @Suppress("UNCHECKED_CAST")
    operator fun get(target: TLObject): T =
        field.get(target) as T
}
