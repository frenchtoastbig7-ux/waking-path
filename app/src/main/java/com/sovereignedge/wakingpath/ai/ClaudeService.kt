package com.sovereignedge.wakingpath.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicInvalidDataException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaMessageParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.BetaWebSearchTool20260209
import com.anthropic.models.beta.messages.MessageCreateParams
import com.sovereignedge.wakingpath.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.jvm.optionals.getOrNull

data class Turn(val isUser: Boolean, val text: String)

/**
 * Direct calls to the Claude API with the user's own key. Nothing goes through a server of ours: the phone talks
 * to api.anthropic.com and the key only ever lives in [com.sovereignedge.wakingpath.SecretStore].
 */
class ClaudeService(private val settings: Settings) {
    private var cached: Pair<String, AnthropicClient>? = null

    sealed interface Event {
        data class Text(val delta: String) : Event
        data object Searching : Event
        data class Notice(val text: String) : Event
    }

    class NotConnected : Exception("Add your Claude API key in Settings first.")

    private fun client(): AnthropicClient {
        val key = settings.apiKey() ?: throw NotConnected()
        cached?.takeIf { it.first == key }?.let { return it.second }
        return AnthropicOkHttpClient.builder().apiKey(key).maxRetries(2).build().also { cached = key to it }
    }

    fun forget() {
        cached = null
    }

    /**
     * Streams one assistant turn for [history] and returns the full text. With web search on, the search runs on
     * Anthropic's side inside the same request; a long search can end the response early with `pause_turn`, in
     * which case the partial turn is sent back so the model carries on. Cancelling the calling coroutine closes the
     * HTTP response, which is the only way to interrupt the blocking read.
     */
    suspend fun stream(system: String, history: List<Turn>, onEvent: suspend (Event) -> Unit): String {
        val client = client()
        val snapshot = settings.current
        val messages = history.map { it.toParam() }.toMutableList()
        val text = StringBuilder()

        repeat(MAX_CONTINUATIONS) {
            val params = MessageCreateParams.builder()
                .model(snapshot.model)
                .maxTokens(MAX_TOKENS)
                .systemOfBetaTextBlockParams(listOf(BetaTextBlockParam.builder().text(system).build()))
                .messages(messages)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.of(snapshot.effort)).build())
                .apply {
                    if (snapshot.webSearch) addTool(BetaWebSearchTool20260209.builder().maxUses(MAX_SEARCHES).build())
                    // Server-side refusal fallbacks: if the model declines, the API continues on a fallback model in
                    // the same call. Haiku has no fallback route, so the parameter is only sent for Opus and Sonnet.
                    if (snapshot.model.supportsFallbacks()) {
                        addBeta(FALLBACK_BETA)
                        fallbacksDefault()
                    }
                }
                .build()

            val accumulator = BetaMessageAccumulator.create()
            withContext(Dispatchers.IO) {
                val response = client.beta().messages().createStreaming(params)
                coroutineScope {
                    val closer = launch {
                        try {
                            awaitCancellation()
                        } finally {
                            response.close()
                        }
                    }
                    try {
                        response.use { stream ->
                            val events = stream.stream().iterator()
                            while (events.hasNext()) {
                                val event = events.next()
                                accumulator.accumulate(event)
                                val started = event.contentBlockStart().getOrNull()?.contentBlock()
                                if (started?.isServerToolUse() == true) onEvent(Event.Searching)
                                started?.fallback()?.getOrNull()?.let {
                                    onEvent(Event.Notice("The first model declined; continuing on ${it.to().model()}."))
                                }
                                event.contentBlockDelta().getOrNull()?.delta()?.text()?.getOrNull()?.let {
                                    text.append(it.text())
                                    onEvent(Event.Text(it.text()))
                                }
                            }
                        }
                    } finally {
                        closer.cancel()
                    }
                }
            }
            val message = accumulator.message()
            when (message.stopReason().getOrNull()) {
                BetaStopReason.PAUSE_TURN -> {
                    messages += message.toParam()
                    return@repeat
                }
                BetaStopReason.REFUSAL -> {
                    val why = message.stopDetails().getOrNull()?.explanation()?.getOrNull()
                    onEvent(Event.Notice("Claude declined to answer this one." + (why?.let { " $it" } ?: "")))
                }
                BetaStopReason.MAX_TOKENS -> onEvent(Event.Notice("The reply hit the length limit and may be cut short."))
                else -> Unit
            }
            return text.toString()
        }
        onEvent(Event.Notice("The search took too long to finish; this answer may be incomplete."))
        return text.toString()
    }

    /** A cheap round trip that proves the key works. */
    suspend fun testConnection(): String = withContext(Dispatchers.IO) {
        val params = MessageCreateParams.builder()
            .model("claude-haiku-5-5")
            .maxTokens(32L)
            .addUserMessage("Reply with the single word OK.")
            .build()
        val reply = client().beta().messages().create(params)
        "Connected. Claude replied: " + reply.content().mapNotNull { it.text().getOrNull()?.text() }.joinToString("").trim()
    }

    private fun Turn.toParam(): BetaMessageParam =
        BetaMessageParam.builder()
            .role(if (isUser) BetaMessageParam.Role.USER else BetaMessageParam.Role.ASSISTANT)
            .contentOfBetaContentBlockParams(listOf(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(text.ifBlank { "(empty)" }).build())))
            .build()

    private fun String.supportsFallbacks() = startsWith("claude-opus") || startsWith("claude-sonnet")

    companion object {
        const val MAX_TOKENS = 32000L
        const val MAX_SEARCHES = 8L
        const val MAX_CONTINUATIONS = 4
        const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

        /** A one-line, user-facing description of an API failure. */
        fun describe(e: Throwable): String = when (e) {
            is NotConnected -> e.message!!
            is UnauthorizedException -> "The API key was rejected. Check it in Settings."
            is PermissionDeniedException -> "This key isn't allowed to use that model. Pick another model in Settings."
            is RateLimitException -> "Rate limited by the API. Wait a moment and try again."
            is AnthropicServiceException -> "API error ${e.statusCode()}: ${e.message?.lineSequence()?.firstOrNull() ?: "unknown"}"
            is AnthropicIoException -> "Couldn't reach the Claude API. Check your connection."
            is AnthropicInvalidDataException -> "Unexpected reply from the API: ${e.message}"
            else -> e.message ?: e.javaClass.simpleName
        }
    }
}
