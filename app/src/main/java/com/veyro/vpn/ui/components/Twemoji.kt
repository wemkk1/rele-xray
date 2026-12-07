package com.veyro.vpn.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object TwemojiRepository {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    fun loadBitmap(context: Context, code: String): ImageBitmap? {
        cache[code]?.let { return it }
        if (missing.contains(code)) return null
        val loaded = runCatching {
            context.assets.open("twemoji/$code.png").use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
        if (loaded != null) {
            cache[code] = loaded
        } else {
            missing.add(code)
        }
        return loaded
    }

    fun hasAsset(context: Context, code: String): Boolean = loadBitmap(context, code) != null
}

/**
 * Material 3 Expressive soft rounded scalloped/cookie shape matching the selected flag & theme badges.
 */
class ScallopedCookieShape(
    private val lobes: Int = 9,
    private val depthFraction: Float = 0.055f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        if (depthFraction <= 0.002f || lobes <= 0) {
            return Outline.Generic(
                Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                }
            )
        }
        val cx = size.width / 2f
        val cy = size.height / 2f
        val effectiveDepth = depthFraction.coerceIn(0f, 0.14f)
        val baseRadius = min(cx, cy) * (1f - effectiveDepth)
        val amp = min(cx, cy) * effectiveDepth
        val path = Path()
        val steps = lobes * 12
        for (i in 0..steps) {
            val angle = (2.0 * PI * i) / steps
            val r = baseRadius + amp * cos(lobes * angle).toFloat()
            val x = cx + r * cos(angle).toFloat()
            val y = cy + r * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

private fun isSupportedSingleEmojiCp(cp: Int): Boolean =
    cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF || cp == 0x2B50

/**
 * Consumes one emoji sequence starting at [startIdx] in [text], returning:
 * Pair(twemojiFilenameWithoutExt, nextCharIndex) or null if not an emoji start.
 */
private fun matchEmojiAt(text: String, startIdx: Int): Pair<String, Int>? {
    if (startIdx >= text.length) return null
    val cp1 = text.codePointAt(startIdx)
    val len1 = Character.charCount(cp1)

    if (isRegionalIndicator(cp1) && startIdx + len1 < text.length) {
        val cp2 = text.codePointAt(startIdx + len1)
        if (isRegionalIndicator(cp2)) {
            val len2 = Character.charCount(cp2)
            val code = "${cp1.toString(16)}-${cp2.toString(16)}"
            return code to (startIdx + len1 + len2)
        }
    }

    if (isSupportedSingleEmojiCp(cp1)) {
        var nextIdx = startIdx + len1
        // Skip optional variation selector FE0F
        if (nextIdx < text.length && text.codePointAt(nextIdx) == 0xFE0F) {
            nextIdx += Character.charCount(0xFE0F)
        }
        val code = cp1.toString(16)
        return code to nextIdx
    }

    return null
}

/**
 * Extracts a leading flag/emoji code from [text] (e.g. "🇫🇮Финляндия" -> "1f1eb-1f1ee" to "Финляндия").
 */
fun extractLeadingTwemoji(text: String): Pair<String?, String> {
    val trimmed = text.trimStart()
    val match = matchEmojiAt(trimmed, 0) ?: return null to text
    val code = match.first
    val rest = trimmed.substring(match.second).trimStart()
    return code to (if (rest.isNotEmpty()) rest else text)
}

internal data class ServerNameDecoration(val name: String, val flag: String?, val badge: String?)

internal fun decorateServerName(name: String): ServerNameDecoration {
    var rest = name.trimStart()
    if (matchEmojiAt(rest, 0) == null) return ServerNameDecoration(name, null, null)
    var flag: String? = null
    var badge: String? = null
    val characters = android.icu.text.BreakIterator.getCharacterInstance()
    while (true) {
        val (code, matchedEnd) = matchEmojiAt(rest, 0) ?: break
        characters.setText(rest)
        val end = maxOf(matchedEnd, characters.following(0))
        val isFlag = isRegionalIndicator(rest.codePointAt(0))
        when {
            isFlag && flag == null -> flag = code
            !isFlag && badge == null -> badge = rest.substring(0, end)
            else -> break
        }
        rest = rest.substring(end).trimStart()
    }
    return ServerNameDecoration(rest.ifBlank { name }, flag, badge)
}

@Composable
internal fun ServerEmojiBadge(emoji: String, modifier: Modifier = Modifier) {
    val code = matchEmojiAt(emoji, 0)?.takeIf { it.second == emoji.length }?.first
    TwemojiIcon(code, size = 14.dp, modifier = modifier) {
        androidx.compose.material3.Text(emoji, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

@Composable
fun TwemojiIcon(
    code: String?,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val bitmap = remember(code) {
        code?.let { TwemojiRepository.loadBitmap(context, it) }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            fallback()
        }
    }
}

@Composable
fun TwemojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val context = LocalContext.current
    val emojiSize = remember(fontSize, style.fontSize) {
        when {
            fontSize != TextUnit.Unspecified -> fontSize * 1.15f
            style.fontSize != TextUnit.Unspecified -> style.fontSize * 1.15f
            else -> 16.sp
        }
    }

    val (annotated: AnnotatedString, inlineContent: Map<String, InlineTextContent>) =
        remember(text, emojiSize) {
            val inlineMap = mutableMapOf<String, InlineTextContent>()
            val built = buildAnnotatedString {
                var i = 0
                while (i < text.length) {
                    val m = matchEmojiAt(text, i)
                    if (m != null && TwemojiRepository.hasAsset(context, m.first)) {
                        val (code, nextIdx) = m
                        appendInlineContent(id = code, alternateText = text.substring(i, nextIdx))
                        if (!inlineMap.containsKey(code)) {
                            inlineMap[code] = InlineTextContent(
                                Placeholder(
                                    width = emojiSize,
                                    height = emojiSize,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                )
                            ) {
                                TwemojiImageInline(code = code)
                            }
                        }
                        i = nextIdx
                    } else {
                        val cp = text.codePointAt(i)
                        val count = Character.charCount(cp)
                        append(text, i, i + count)
                        i += count
                    }
                }
            }
            built to inlineMap
        }

    androidx.compose.material3.Text(
        text = annotated,
        inlineContent = inlineContent,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        style = style,
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
private fun TwemojiImageInline(code: String) {
    val context = LocalContext.current
    val bitmap = remember(code) { TwemojiRepository.loadBitmap(context, code) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}
