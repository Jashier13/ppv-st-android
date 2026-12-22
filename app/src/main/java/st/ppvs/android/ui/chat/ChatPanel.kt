package st.ppvs.android.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import st.ppvs.android.domain.ChatBadge
import st.ppvs.android.domain.ChatConnectionState
import st.ppvs.android.domain.ChatMessage
import st.ppvs.android.domain.Poll
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import coil3.compose.AsyncImage
import st.ppvs.android.domain.ChatTextParser
import st.ppvs.android.ui.components.formatViewers

/**
 * Live chat panel (Phase 5) — the site's chat, native: pinned message, foul
 * language warning, viewer-count updates, polls, role badges, country flags,
 * colored/effect usernames and Discord-linked identities. Chat works for
 * guests without login; the Enter-to-join gate only unlocks the input.
 */
@Composable
fun ChatPanel(
    state: ChatUiState,
    emotes: Map<String, String> = emptyMap(),
    onJoin: () -> Unit,
    onSend: (String) -> Boolean,
    onVote: (pollId: Long, optionId: Long) -> Boolean,
    onDismissWarning: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val initialConnect = state.connection as? ChatConnectionState.Connecting

    Column(modifier.fillMaxSize()) {
        // Header: live viewer count + reconnect indicator.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(
                Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(st.ppvs.android.ui.theme.ViceCity.NeonPink),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = state.liveViewers?.let { "${formatViewers(it)} watching" } ?: "Live chat",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (state.connection is ChatConnectionState.Closed) {
                Text(
                    "Chat disconnected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (state.reconnecting) {
                Text(
                    "Reconnecting…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        if (initialConnect?.attempt == 1 && state.messages.isEmpty()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        // Pinned message (site parity: pinnedMessage state in the web client).
        state.pinned?.let { pinned -> PinnedMessageBar(pinned, Modifier.fillMaxWidth()) }

        // Foul-language warning, dismissed per session.
        if (!state.warningDismissed) {
            WarningBanner(onDismiss = onDismissWarning, Modifier.fillMaxWidth())
        }

        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                items(state.messages, key = { it.uuid }) { message ->
                    ChatMessageRow(message, emotes)
                }
                state.poll?.let { poll ->
                    item(key = "poll-${poll.id}") {
                        PollCard(
                            poll = poll,
                            myVote = state.myVote,
                            enabled = state.canSend,
                            onVote = { optionId -> onVote(poll.id, optionId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }

            // Auto-scroll to the newest entry.
            LaunchedEffect(state.messages.size, state.poll?.id) {
                val lastIndex = state.messages.size + (if (state.poll != null) 1 else 0) - 1
                if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
            }
        }

        if (state.joined) {
            Column(Modifier.fillMaxWidth()) {
                state.sendError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                }
                ChatInput(enabled = state.canSend, onSend = onSend, Modifier.fillMaxWidth())
            }
        } else {
            // Guest Enter-to-join gate (the site gates guest input the same way).
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Join the chat to send messages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onJoin, modifier = Modifier.testTag("chat-join")) {
                    Text("Enter chat")
                }
            }
        }
    }
}

@Composable
private fun PinnedMessageBar(message: ChatMessage, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.PushPin,
            contentDescription = "Pinned message",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "${message.username}: ${message.text}",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun WarningBanner(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "This chat may contain foul language. Viewer discretion is advised.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Dismiss warning",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** One chat row: flag + badges + styled username (+ Discord link) over the body. */
@Composable
private fun ChatMessageRow(message: ChatMessage, emotes: Map<String, String> = emptyMap()) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            message.country.toFlagEmoji()?.let { flag ->
                Text(flag, fontSize = FLAG_FONT_SIZE)
                Spacer(Modifier.width(4.dp))
            }
            message.badges
                .sortedBy { listOf(ChatBadge.ADMIN, ChatBadge.VIP, ChatBadge.SYSTEM).indexOf(it) }
                .forEach { badge -> BadgeChip(badge) }
            UserNameText(message)
            message.discordUsername?.takeIf { it.isNotBlank() }?.let { discord ->
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "· DC:$discord",
                    style = MaterialTheme.typography.labelSmall,
                    color = DISCORD_BLURPLE,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
        }
        if (message.text.isNotBlank()) {
            ChatMessageText(
                text = message.text,
                emotes = emotes,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

/** Username rendered with the server-provided color, shadow and effect. */
@Composable
private fun UserNameText(message: ChatMessage) {
    val color = parseChatColor(message.color) ?: MaterialTheme.colorScheme.onSurface
    val shadowColor = parseChatColor(message.shadowColor)
    val effect = message.effect?.lowercase()
    val style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.SemiBold,
        color = color,
        fontStyle = if (effect == "italic") FontStyle.Italic else FontStyle.Normal,
        // `glow` renders as a colored blur; an explicit shadow color wins.
        shadow = when {
            shadowColor != null -> Shadow(color = shadowColor, blurRadius = 6f, offset = ShadowOffsetPx)
            effect == "glow" -> Shadow(color = color, blurRadius = 10f)
            else -> null
        },
    )
    Text(
        text = message.username.ifBlank { "guest" },
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private val ShadowOffsetPx = Offset(1.5f, 1.5f)

private val FLAG_FONT_SIZE = 12.sp
private val DISCORD_BLURPLE = Color(0xFF5865F2)

@Composable
private fun BadgeChip(badge: ChatBadge) {
    val (label, color) = when (badge) {
        ChatBadge.ADMIN -> "ADMIN" to st.ppvs.android.ui.theme.ViceCity.NeonPink
        ChatBadge.VIP -> "VIP" to Color(0xFFE7A33E)
        ChatBadge.SYSTEM -> "SYS" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun PollCard(
    poll: Poll,
    myVote: Long?,
    enabled: Boolean,
    onVote: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
    ) {
        Text(
            text = poll.question ?: "Poll",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        val total = poll.options.sumOf { it.votes }.coerceAtLeast(1)
        poll.options.forEach { option ->
            val selected = myVote == option.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    )
                    .clickable(enabled = enabled && myVote == null) { onVote(option.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatViewers(option.votes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { option.votes.toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        if (myVote != null) {
            Text(
                "Thanks for voting",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChatInput(
    enabled: Boolean,
    onSend: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    Row(
        modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            enabled = enabled,
            placeholder = { Text(if (enabled) "Send a message…" else "Connecting…") },
            singleLine = true,
            // Stable hook for the E2E smoke test.
            modifier = Modifier
                .weight(1f)
                .testTag("chat-input"),
        )
        IconButton(
            enabled = enabled && text.isNotBlank(),
            onClick = {
                if (onSend(text)) text = ""
            },
            modifier = Modifier.testTag("chat-send"),
        ) {
            Icon(Icons.Filled.Send, contentDescription = "Send")
        }
    }
}

// -- username styling helpers ---------------------------------------------------

/** ISO 3166-1 alpha-2 → regional-indicator flag emoji; null when not 2 letters. */
internal fun String?.toFlagEmoji(): String? {
    val code = this?.uppercase() ?: return null
    if (code.length != 2 || code.any { it !in 'A'..'Z' }) return null
    return buildString { code.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) } }
}

/** Parse `#RGB` / `#RRGGBB` username colors; null on anything unparseable. */
internal fun parseChatColor(raw: String?): Color? {
    val value = raw?.trim()?.takeIf { it.matches(Regex("#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})")) }
        ?: return null
    val hex = value.removePrefix("#")
    val rgb = if (hex.length == 3) hex.map { "$it$it" }.joinToString("") else hex
    return Color(0xFF000000 or rgb.toLong(16))
}

/**
 * Chat body with 7TV emotes rendered as inline images and `@mentions`
 * highlighted. Emote tokens are [st.ppvs.android.domain.ChatTextParser]
 * segments resolved through the fetched [emotes] table; an empty table (fetch
 * failed / not yet loaded) leaves every token as plain text. Emote images
 * load through Coil and keep the line's height (18dp, centred).
 */
@Composable
internal fun ChatMessageText(
    text: String,
    emotes: Map<String, String>,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val segments = remember(text, emotes) { ChatTextParser.parse(text, emotes) }
    val mentionColor = MaterialTheme.colorScheme.primary
    val annotated = remember(segments) {
        buildAnnotatedString {
            segments.forEach { segment ->
                when (segment) {
                    is ChatTextParser.Segment.Text -> append(segment.value)
                    is ChatTextParser.Segment.Mention -> {
                        pushStyle(SpanStyle(color = mentionColor, fontWeight = FontWeight.SemiBold))
                        append("@${segment.name}")
                        pop()
                    }
                    is ChatTextParser.Segment.Emote -> appendInlineContent("emote-${segment.name}")
                }
            }
        }
    }
    val inlineContent = remember(segments) {
        segments.filterIsInstance<ChatTextParser.Segment.Emote>().associate { emote ->
            "emote-${emote.name}" to InlineTextContent(
                Placeholder(
                    width = 18.sp,
                    height = 18.sp,
                    PlaceholderVerticalAlign.Center,
                ),
            ) {
                AsyncImage(
                    model = "https://cdn.7tv.app/emote/${emote.id}/1x.webp",
                    contentDescription = emote.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    Text(
        text = annotated,
        style = style.copy(lineHeight = 22.sp),
        modifier = modifier,
        inlineContent = inlineContent,
    )
}