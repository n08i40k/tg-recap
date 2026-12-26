package ru.n08i40k.recap.core.account

enum class LoginKind {
    ACCOUNT,
    WEBSITE,
    INCOMPLETE,
}

data class LoginEvent(
    val date: Int,
    val kind: LoginKind,
    val device: String?,
    val place: String?,
)

object LoginMessageParser {
    private const val MAX_LABEL_LENGTH = 24
    private const val MAX_VALUE_LENGTH = 64

    private val FIELD = Regex("^([^:\\d]{2,$MAX_LABEL_LENGTH}):\\s*(\\S.*)$")
    private val IP_ADDRESS = Regex("\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-f]{0,4}(:[0-9a-f]{0,4}){3,}", RegexOption.IGNORE_CASE)
    private val PARENTHESES = Regex("\\s*\\([^)]*\\)")
    private val PHONE = Regex("\\+?\\d[\\d\\s-]{8,}\\d")

    private val DEVICE_LABELS = setOf("device", "устройство")
    private val PLACE_LABELS = setOf("location", "место", "местоположение")
    private val PASSKEY_LABEL = Regex("passkey.*")
    private val BROWSER_LABELS = setOf("browser", "браузер")
    private val INCOMPLETE_MARKERS = listOf("incomplete login", "незавершен", "незавершён")

    fun parse(text: String, date: Int): LoginEvent? {
        val fields = text.lines()
            .mapNotNull { FIELD.find(it.trim()) }
            .map { it.groupValues[1].trim().lowercase() to it.groupValues[2] }

        if (fields.size < 2)
            return null

        // уведомление о новом ключе доступа перечисляет те же поля, что и вход
        if (fields.any { PASSKEY_LABEL.matches(it.first) })
            return null

        val browser = fields.valueOf(BROWSER_LABELS)
        val device = fields.valueOf(DEVICE_LABELS)
        val place = fields.valueOf(PLACE_LABELS)

        val isIncomplete = INCOMPLETE_MARKERS.any { it in text.lowercase() }

        if (device != null && place != null) {
            val kind =
                if (isIncomplete)
                    LoginKind.INCOMPLETE
                else
                    LoginKind.ACCOUNT

            return LoginEvent(date, kind, clean(device), clean(place))
        }

        if (browser != null || device != null)
            return LoginEvent(date, LoginKind.WEBSITE, clean(browser ?: device), clean(place))

        // на других языках вход узнаётся по паре «устройство, место», где в месте указан IP
        val placeIndex = fields.indexOfFirst { IP_ADDRESS.containsMatchIn(it.second) }

        if (placeIndex < 1)
            return null

        return LoginEvent(
            date,
            LoginKind.ACCOUNT,
            clean(fields[placeIndex - 1].second),
            clean(fields[placeIndex].second)
        )
    }

    private fun List<Pair<String, String>>.valueOf(labels: Set<String>): String? =
        firstOrNull { it.first in labels }?.second

    private fun clean(value: String?): String? =
        value
            ?.replace(PARENTHESES, "")
            ?.replace(IP_ADDRESS, "")
            ?.replace(PHONE, "")
            ?.trim(' ', ',', '.', '-', '–', '—')
            ?.take(MAX_VALUE_LENGTH)
            ?.takeIf { it.isNotEmpty() }
}
