package com.epochiya.reader

import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object Fmt {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dividerF = DateTimeFormatter.ofPattern("MMMM d, yyyy")
    private val shortF = DateTimeFormatter.ofPattern("MMM d, yyyy")
    private val dateF = DateTimeFormatter.ofPattern("MM/dd/yyyy")
    private val t12 = DateTimeFormatter.ofPattern("h:mm a")
    private val t24 = DateTimeFormatter.ofPattern("HH:mm")

    fun day(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
    fun time(ts: Long, h24: Boolean): String = Instant.ofEpochMilli(ts).atZone(zone).format(if (h24) t24 else t12)
    fun divider(ts: Long): String = Instant.ofEpochMilli(ts).atZone(zone).format(dividerF)
    fun short(ts: Long): String = Instant.ofEpochMilli(ts).atZone(zone).format(shortF)

    /** Discord style: "Today at 3:04 PM", "Yesterday at …", or "10/16/2024 3:04 PM". */
    fun stamp(ts: Long, h24: Boolean): String {
        val d = day(ts)
        val today = LocalDate.now(zone)
        return when (ChronoUnit.DAYS.between(d, today)) {
            0L -> "Today at ${time(ts, h24)}"
            1L -> "Yesterday at ${time(ts, h24)}"
            else -> "${d.format(dateF)} ${time(ts, h24)}"
        }
    }

    /** Discord's DM list style: 5m, 3h, 2d, 4w, 6mo, 2y. */
    fun ago(ts: Long): String {
        val m = (System.currentTimeMillis() - ts) / 60_000
        return when {
            m < 60 -> "${m.coerceAtLeast(1)}m"
            m < 60 * 24 -> "${m / 60}h"
            m < 60 * 24 * 7 -> "${m / (60 * 24)}d"
            m < 60 * 24 * 30 -> "${m / (60 * 24 * 7)}w"
            m < 60 * 24 * 365 -> "${m / (60 * 24 * 30)}mo"
            else -> "${m / (60 * 24 * 365)}y"
        }
    }

    fun range(c: Channel): String =
        if (day(c.first) == day(c.last)) short(c.first) else "${short(c.first)} – ${short(c.last)}"

    fun fileName(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').trimEnd('/')
        return Uri.decode(path.substringAfterLast('/')).ifEmpty { url }
    }
}

/** Renders the Discord markdown subset into styled text. */
object Markdown {
    private val TOKEN = Regex(
        "```(?:[A-Za-z0-9_+-]*\\n)?([\\s\\S]*?)```" +          // 1 code block
            "|`([^`]+)`" +                                       // 2 inline code
            "|\\|\\|([\\s\\S]+?)\\|\\|" +                         // 3 spoiler
            "|\\*\\*([\\s\\S]+?)\\*\\*" +                         // 4 bold
            "|__([\\s\\S]+?)__" +                                 // 5 underline
            "|\\*([^*\\s](?:[^*]*?[^*\\s])?)\\*" +               // 6 italic *
            "|(?<![A-Za-z0-9])_([^_\\s](?:[^_]*?[^_\\s])?)_(?![A-Za-z0-9])" + // 7 italic _
            "|~~([\\s\\S]+?)~~" +                                 // 8 strike
            "|<a?:(\\w+):\\d+>" +                                 // 9 custom emoji
            "|<@!?(\\d+)>" +                                      // 10 user
            "|<@&(\\d+)>" +                                       // 11 role
            "|<#(\\d+)>" +                                        // 12 channel
            "|<t:(-?\\d+)(?::[tTdDfFR])?>" +                      // 13 timestamp
            "|(https?://[^\\s<>]+[^\\s<>.,:;\"')\\]])"            // 14 url
    )

        private val mention = SpanStyle(color = Color(0xFFC9CDFB), background = Color(0x4D5865F2), fontWeight = FontWeight.Medium)
    private val linkStyle get() = TextLinkStyles(
        SpanStyle(color = C.link, textDecoration = if (Store.underlineLinks) TextDecoration.Underline else null)
    )

    fun render(text: String, revealSpoilers: Boolean, h24: Boolean): AnnotatedString =
        buildAnnotatedString { emit(this, text, revealSpoilers, h24) }

    private fun emit(b: AnnotatedString.Builder, s: String, reveal: Boolean, h24: Boolean) {
        var pos = 0
        for (m in TOKEN.findAll(s)) {
            if (m.range.first > pos) b.append(s.substring(pos, m.range.first))
            val g = m.groups
            with(b) {
                when {
                    g[1] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = C.rail)) { append(g[1]!!.value.trimEnd('\n')) }
                    g[2] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = C.rail)) { append(g[2]!!.value) }
                    g[3] != null -> withStyle(
                        if (reveal) SpanStyle(background = Color(0x33FFFFFF))
                        else SpanStyle(background = Color(0xFF1A1B1E), color = Color(0xFF1A1B1E))
                    ) { emit(this, g[3]!!.value, reveal, h24) }
                    g[4] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { emit(this, g[4]!!.value, reveal, h24) }
                    g[5] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { emit(this, g[5]!!.value, reveal, h24) }
                    g[6] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { emit(this, g[6]!!.value, reveal, h24) }
                    g[7] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { emit(this, g[7]!!.value, reveal, h24) }
                    g[8] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { emit(this, g[8]!!.value, reveal, h24) }
                    g[9] != null -> append(":${g[9]!!.value}:")
                    g[10] != null -> withStyle(mention) { append("@user") }
                    g[11] != null -> withStyle(mention) { append("@role") }
                    g[12] != null -> withStyle(mention) { append("#channel") }
                    g[13] != null -> withStyle(SpanStyle(background = Color(0x1AFFFFFF))) {
                        val sec = g[13]!!.value.toLongOrNull() ?: 0L
                        append(Fmt.stamp(sec * 1000, h24))
                    }
                    g[14] != null -> withLink(LinkAnnotation.Url(g[14]!!.value, linkStyle)) { append(g[14]!!.value) }
                    else -> append(m.value)
                }
            }
            pos = m.range.last + 1
        }
        if (pos < s.length) b.append(s.substring(pos))
    }
}
