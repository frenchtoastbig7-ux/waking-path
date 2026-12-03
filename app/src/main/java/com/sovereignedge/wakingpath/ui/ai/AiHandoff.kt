package com.sovereignedge.wakingpath.ui.ai

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.ai.Prompts
import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.ui.common.AppIcon
import com.sovereignedge.wakingpath.ui.common.GroupLabel
import com.sovereignedge.wakingpath.ui.common.Monogram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An assistant the player may already pay for. The app never signs in to it or sees the answer: it hands the
 * question to the provider's own app, or to its website in the phone's browser, where the player is signed in to
 * their own subscription. [prefill] is the provider's link that opens a new chat with the text already typed.
 */
enum class AiProvider(val label: String, val maker: String, val appPackage: String, val site: String, val prefill: String?) {
    CLAUDE("Claude", "Anthropic", "com.anthropic.claude", "https://claude.ai/new", "https://claude.ai/new?q="),
    CHATGPT("ChatGPT", "OpenAI", "com.openai.chatgpt", "https://chatgpt.com/", "https://chatgpt.com/?q="),
    GEMINI("Gemini", "Google", "com.google.android.apps.bard", "https://gemini.google.com/app", null),
    ;

    fun installed(context: Context): Boolean = runCatching { context.packageManager.getPackageInfo(appPackage, 0) }.isSuccess
}

/** Links longer than this are unreliable, so longer questions go by clipboard instead. */
internal const val MAX_LINK_TEXT = 1800

/**
 * Sends [prompt] to [provider]. With its app installed, the question is shared straight into it. Otherwise the
 * provider's website opens in a Custom Tab: the phone's own browser, shown over the guide, so the player's existing
 * sign-in, "Continue with Google", passkeys and bot checks all work as they do in the browser. The guide cannot see
 * into it. The text is always put on the clipboard too, for a chat that opens empty.
 */
fun handOff(context: Context, provider: AiProvider, prompt: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Question for ${provider.label}", prompt))
    val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt).setPackage(provider.appPackage)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(share)
        return
    } catch (_: ActivityNotFoundException) {
        // Not installed (or it doesn't take shared text): open the website instead.
    }
    val prefilled = provider.prefill != null && prompt.length <= MAX_LINK_TEXT
    val link = if (prefilled) provider.prefill + Uri.encode(prompt) else provider.site
    try {
        CustomTabsIntent.Builder().setShowTitle(true).setShareState(CustomTabsIntent.SHARE_STATE_OFF).build()
            .apply { intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            .launchUrl(context, Uri.parse(link))
        if (!prefilled) Toast.makeText(context, "Question copied. Paste it into the chat.", Toast.LENGTH_LONG).show()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser to open ${provider.label}. The question is on your clipboard.", Toast.LENGTH_LONG).show()
    }
}

/**
 * The sheet behind the "AI" button: the player's question, then a choice of assistant. [entryId] is the page the
 * button was pressed on, if any, so the question can be about that mission or item.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSheet(app: GuideApp, entryId: Long?, onDismiss: () -> Unit, onOpenChat: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val entry by produceState<Entry?>(null, entryId) {
        value = entryId?.let { withContext(Dispatchers.IO) { app.repo.entryNow(it) } }
    }
    // What the assistant is told about the player, worked out once when the sheet opens.
    val brief by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            app.repo.playthroughNow(app.settings.current.activePlaythrough)?.let {
                Prompts.playthroughBrief(it, app.repo.entriesNow(Kind.STORY, it.id), app.repo.entriesNow(Kind.PUZZLE, it.id))
            }
        }
    }
    var question by remember(entry) {
        mutableStateOf(entry?.let { "Help me with \"${it.title}\"." } ?: "What should I do next?")
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("ASK YOUR OWN AI", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                "Uses the assistant you already have: its app if it is on this phone, otherwise its website in your browser, " +
                    "with your question and your playthrough filled in. You stay signed in with your own account; the guide never sees your login or the chat.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Your question") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            )
            GroupLabel("With your subscription")
            AiProvider.entries.forEach { provider ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = question.isNotBlank()) {
                            val prompt = Prompts.handOff(question.trim(), brief, entry, app.settings.current.spoilerFree)
                            onDismiss()
                            handOff(context, provider, prompt)
                        }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Monogram(provider.label)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(provider.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (provider.installed(context)) "${provider.maker}  ·  opens the ${provider.label} app" else "${provider.maker}  ·  opens ${Uri.parse(provider.site).host} in your browser",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppIcon(R.drawable.ic_chevron, null, Modifier.size(20.dp))
                }
            }
            // The other way in: an API key, billed by use. Players with one get the chat built into the app.
            GroupLabel("With an API key")
            val keyed = app.settings.current.hasApiKey
            Row(
                    Modifier.fillMaxWidth().clickable { onDismiss(); if (keyed) onOpenChat() else onOpenSettings() }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Monogram("K")
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (keyed) "Built-in chat" else "Add a Claude API key", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (keyed) "Answers here in the guide, billed to your API account"
                            else "For a chat inside the guide and AI-written pages. Billed by use; Claude Max includes monthly API credits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppIcon(R.drawable.ic_chevron, null, Modifier.size(20.dp))
                }
            Spacer(Modifier.height(4.dp))
            Text(
                "Subscriptions can't power features inside other apps, so the answer appears in the assistant itself. " +
                    "Waking Path is not affiliated with any of these services.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}
