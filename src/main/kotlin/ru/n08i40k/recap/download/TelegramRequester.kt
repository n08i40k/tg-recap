package ru.n08i40k.recap.download

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.tl.TlMessages
import java.lang.reflect.Method
import kotlin.coroutines.resume

open class RequestException(val reason: String) : Exception(reason)

class AccountUnavailableException(reason: String) : RequestException(reason)

internal class TelegramRequester(
    private val accountId: Int,
    private val responseCache: ResponseCache?,
    private val awaitAllowed: suspend () -> Unit,
    private val onWait: (seconds: Int?) -> Unit,
    private val onSent: (count: Int) -> Unit = {}
) {
    private companion object {
        // без повторов силами клиента: паузы и ошибки обрабатываются здесь
        const val FLAGS = ConnectionsManager.RequestFlagFailOnServerErrors or
                ConnectionsManager.RequestFlagDoNotWaitFloodWait

        const val TIMEOUT_MS = 30_000L
        const val MAX_ATTEMPTS = 6
        const val RETRY_DELAY_SECONDS = 5

        const val MIN_PAUSE_MS = 250L
        const val MAX_PAUSE_MS = 3_000L
        const val REQUESTS_TO_SPEED_UP = 40

        const val PREFERENCES_NAME = "recap"
        const val FLOOD_KEY_PREFIX = "flood_until_"

        val FLOOD_REGEX = Regex("""FLOOD_(?:PREMIUM_)?WAIT_(\d+)""")
        val ACCOUNT_ERRORS = listOf("AUTH_KEY", "SESSION_", "USER_DEACTIVATED", "FROZEN_")

        // тип запроса в сигнатуре зависит от версии клиента: TLObject или TLMethod
        val SEND_REQUEST: Method = ConnectionsManager::class.java.methods
            .first { it.name == "sendRequest" && it.parameterCount == 8 }
    }

    private sealed interface Outcome {
        class Success(val response: TLObject) : Outcome
        class Failure(val error: TLRPC.TL_error) : Outcome
    }

    private val preferences = ApplicationLoader.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val floodKey = FLOOD_KEY_PREFIX + UserConfig.getInstance(accountId).clientUserId

    private var pauseMs = MIN_PAUSE_MS
    private var successesInRow = 0

    var sentRequests = 0
        private set

    suspend fun requestMessages(request: TLObject): List<TLRPC.Message> {
        responseCache?.read(request)
            ?.let { return it }

        val messages = TlMessages.messagesOf(request(request))
        responseCache?.write(request, messages)

        return messages
    }

    suspend fun request(
        request: TLObject,
        datacenterId: Int = ConnectionsManager.DEFAULT_DATACENTER_ID
    ): TLObject {
        repeat(MAX_ATTEMPTS) { attempt ->
            awaitFloodEnd()
            awaitAllowed()
            delay(pauseMs)

            onSent(++sentRequests)

            val outcome = withTimeoutOrNull(TIMEOUT_MS) { send(request, datacenterId) }

            when (outcome) {
                is Outcome.Success -> {
                    speedUp()
                    return outcome.response
                }

                is Outcome.Failure -> handleError(outcome.error, attempt)
                null -> waitSeconds(RETRY_DELAY_SECONDS)
            }
        }

        throw RequestException("NO_RESPONSE")
    }

    private suspend fun send(request: TLObject, datacenterId: Int): Outcome =
        suspendCancellableCoroutine { continuation ->
            val connections = ConnectionsManager.getInstance(accountId)

            val delegate = RequestDelegate { response, error ->
                if (continuation.isActive) {
                    continuation.resume(
                        if (response != null)
                            Outcome.Success(response)
                        else
                            Outcome.Failure(error)
                    )
                }
            }

            val requestId = SEND_REQUEST.invoke(
                connections,
                request,
                delegate,
                null,
                null,
                FLAGS,
                datacenterId,
                ConnectionsManager.ConnectionTypeGeneric,
                true
            ) as Int

            continuation.invokeOnCancellation { connections.cancelRequest(requestId, true) }
        }

    private suspend fun handleError(error: TLRPC.TL_error, attempt: Int) {
        val reason = error.text.orEmpty()

        val floodSeconds = FLOOD_REGEX.find(reason)
            ?.groupValues
            ?.get(1)
            ?.toLong()

        when {
            floodSeconds != null -> {
                slowDown()
                preferences.edit()
                    .putLong(floodKey, System.currentTimeMillis() + (floodSeconds + 1) * 1000)
                    .apply()
            }

            error.code == 401 || ACCOUNT_ERRORS.any { reason.startsWith(it) } ->
                throw AccountUnavailableException(reason)

            error.code == 429 || error.code >= 500 || error.code < 0 -> {
                slowDown()
                waitSeconds(RETRY_DELAY_SECONDS * (attempt + 1))
            }

            else -> throw RequestException(reason)
        }
    }

    private suspend fun awaitFloodEnd() {
        val floodUntil = preferences.getLong(floodKey, 0L)
        val seconds = (floodUntil - System.currentTimeMillis() + 999) / 1000

        if (seconds > 0)
            waitSeconds(seconds.toInt())
    }

    private suspend fun waitSeconds(seconds: Int) {
        try {
            for (left in seconds downTo 1) {
                onWait(left)
                delay(1000)
            }
        } finally {
            onWait(null)
        }
    }

    private fun slowDown() {
        pauseMs = (pauseMs * 2).coerceAtMost(MAX_PAUSE_MS)
        successesInRow = 0
    }

    private fun speedUp() {
        successesInRow++

        if (successesInRow < REQUESTS_TO_SPEED_UP)
            return

        pauseMs = (pauseMs * 3 / 4).coerceAtLeast(MIN_PAUSE_MS)
        successesInRow = 0
    }
}