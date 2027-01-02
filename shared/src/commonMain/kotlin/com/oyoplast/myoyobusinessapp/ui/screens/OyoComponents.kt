package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

// Unified presentation language extracted from the approved Lovable design.
// Only visual primitives live here; business rules stay in the engines.

// Deprecated aliases (Blue, Bg, Pale, Ink, Muted, Border, Green, Red, Shape) were removed in
// milestone 4. Every screen now reads the canonical `OyoCss` mirror of styles.css directly.

/** Soft card elevation used across every OYO surface. */
internal fun Modifier.oyoCard(
    shape: androidx.compose.ui.graphics.Shape = OyoRadius.cardShape,
    color: Color = OyoCss.card,
    elevation: Dp = OyoElevation.card,
    borderColor: Color? = null,
): Modifier = this.shadow(elevation, shape, clip = false)
    .background(color, shape)
    .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
    .clip(shape)

/**
 * Press feedback matching the reference app: a quick scale-down while pressed.
 * The reference has no Material ripple, so [oyoTap] also disables the indication.
 */
@Composable
internal fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.98f,
    durationMillis: Int = 90,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis),
        label = "press-scale",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Clickable with the reference press motion instead of the Material ripple. */
@Composable
internal fun Modifier.oyoTap(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role = Role.Button,
    pressedScale: Float = 0.98f,
    durationMillis: Int = 90,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return pressScale(interaction, pressedScale, durationMillis)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
}

// ---------------------------------------------------------------------------
// Vector glyph set (no screenshots used as interactive UI).
// ---------------------------------------------------------------------------
@Composable
internal fun Glyph(kind: String, color: Color = OyoCss.primary, modifier: Modifier = Modifier.size(23.dp), filled: Boolean = false) {
    Canvas(modifier) {
        val u = size.minDimension / 24f; val w = 1.65f * u
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(color, p(x, y), p(x2, y2), w, StrokeCap.Round)
        fun rect(x: Float, y: Float, a: Float, b: Float, r: Float = 2f) =
            drawRoundRect(color, p(x, y), Size(a * u, b * u), CornerRadius(r * u), style = Stroke(w))
        fun circle(x: Float, y: Float, r: Float) = drawCircle(color, r * u, p(x, y), style = Stroke(w))
        fun dot(x: Float, y: Float, r: Float = 1f) = drawCircle(color, r * u, p(x, y))
        fun poly(vararg xy: Float, close: Boolean = false) {
            val path = Path(); path.moveTo(xy[0] * u, xy[1] * u)
            for (i in 2 until xy.size step 2) path.lineTo(xy[i] * u, xy[i + 1] * u)
            if (close) path.close()
            if (filled && close) drawPath(path, color) else drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round))
        }
        when (kind) {
            "return" -> { poly(9f, 3f, 3f, 9f, 9f, 15f); line(3f, 9f, 14f, 9f); drawArc(color, -90f, 180f, false, p(8f, 9f), Size(13*u, 12*u), style=Stroke(w)); line(14f, 21f, 9f, 21f) }
            "clipboard" -> { rect(5f, 4f, 14f, 18f); rect(9f, 2f, 6f, 4f); poly(8f, 13f, 11f, 16f, 17f, 10f) }
            "truck" -> { rect(2f, 4f, 12f, 14f); poly(14f, 8f, 19f, 8f, 23f, 13f, 23f, 18f, 14f, 18f); circle(6f, 19f, 2f); circle(19f, 19f, 2f) }
            "bank" -> { poly(2f, 8f, 12f, 2f, 22f, 8f, close=true); for(x in listOf(5f,10f,15f,20f)) line(x, 11f, x, 19f); line(2f,22f,22f,22f) }
            "building" -> { rect(3f, 7f, 8f, 15f); rect(11f, 2f, 10f, 20f); for(y in listOf(6f,10f,14f)) line(14f,y,18f,y); rect(14f,18f,4f,4f) }
            "safe" -> { rect(3f,3f,18f,18f); circle(12f,12f,4f); line(8f,8f,16f,16f); line(8f,16f,16f,8f) }
            "backup" -> { drawOval(color,p(3f,2f),Size(18*u,6*u),style=Stroke(w)); line(3f,5f,3f,20f); line(21f,5f,21f,11f); drawArc(color,0f,180f,false,p(3f,16f),Size(12*u,6*u),style=Stroke(w)); drawArc(color,-90f,270f,false,p(12f,13f),Size(10*u,9*u),style=Stroke(w)); poly(13f,11f,12f,16f,17f,16f) }
            "spark" -> { poly(10f, 2f, 12.8f, 9f, 20f, 12f, 12.8f, 14.5f, 10f, 22f, 7.4f, 14.5f, 1f, 12f, 7.4f, 9f, close = true); line(19f, 1f, 19f, 7f); line(16f, 4f, 22f, 4f) }
            "scan" -> { for (x in listOf(3f, 5f, 9f, 12f, 16f, 18f, 21f)) line(x, 4f, x, 18f); line(4f, 21f, 20f, 21f) }
            "camera" -> { rect(3f, 7f, 18f, 14f); poly(8f, 7f, 10f, 4f, 14f, 4f, 16f, 7f); circle(12f, 14f, 4.5f); circle(12f, 14f, 2.2f) }
            "store" -> { poly(2f, 10f, 5f, 3f, 19f, 3f, 22f, 10f, close = true); poly(4f, 11f, 4f, 21f, 20f, 21f, 20f, 11f); rect(9f, 14f, 6f, 7f, 0f); line(10f, 3f, 9f, 10f); line(14f, 3f, 15f, 10f) }
            "box" -> { poly(3f, 7f, 12f, 2f, 21f, 7f, 21f, 17f, 12f, 22f, 3f, 17f, close = true); poly(3f, 7f, 12f, 12f, 21f, 7f); line(12f, 12f, 12f, 22f); line(7.5f, 4.5f, 16.5f, 9.5f) }
            "home" -> poly(2f, 11f, 12f, 2f, 22f, 11f, 22f, 22f, 15f, 22f, 15f, 15f, 9f, 15f, 9f, 22f, 2f, 22f, close = true)
            "person" -> { circle(12f, 7f, 4f); drawArc(color, 180f, 180f, false, p(3f, 13f), Size(18 * u, 14 * u), style = Stroke(w)); line(3f, 20f, 21f, 20f) }
            "people" -> {
                circle(8f, 7f, 4f); circle(17f, 8f, 3f)
                drawArc(color, 180f, 180f, false, p(1f, 13f), Size(15 * u, 13 * u), style = Stroke(w))
                drawArc(color, 180f, 180f, false, p(12f, 14f), Size(11 * u, 11 * u), style = Stroke(w))
            }
            "pie" -> { drawArc(color, 0f, 270f, true, p(2f, 2f), Size(20 * u, 20 * u), style = Stroke(w)); line(12f, 12f, 12f, 1f); line(12f, 12f, 23f, 12f) }
            "coins" -> { for ((x, y) in listOf(4f to 10f, 13f to 3f)) { drawOval(color, p(x, y), Size(9 * u, 5 * u), style = Stroke(w)); line(x, y + 2, x, y + 10); line(x + 9, y + 2, x + 9, y + 10); drawArc(color, 0f, 180f, false, p(x, y + 7), Size(9 * u, 5 * u), style = Stroke(w)) } }
            "wallet" -> { rect(2f, 5f, 20f, 15f, 3f); line(4f, 5f, 16f, 2f); rect(15f, 10f, 7f, 5f); dot(18f, 12.5f, 0.9f) }
            "cart" -> { poly(1f, 3f, 4f, 3f, 7f, 16f, 20f, 16f, 23f, 6f, 5f, 6f); circle(9f, 20f, 1.5f); circle(19f, 20f, 1.5f) }
            "calculator" -> { rect(5f, 2f, 14f, 20f, 2.5f); line(9f, 7f, 15f, 7f); for (x in listOf(9f, 12f, 15f)) for (y in listOf(11f, 14.5f, 18f)) dot(x, y, 0.8f) }
            "boxes" -> {
                poly(12f, 2f, 17f, 5f, 17f, 10f, 12f, 13f, 7f, 10f, 7f, 5f, close = true)
                line(7f, 5f, 12f, 8f); line(12f, 8f, 17f, 5f); line(12f, 8f, 12f, 13f)
                poly(7f, 11f, 12f, 14f, 12f, 20f, 7f, 23f, 2f, 20f, 2f, 14f, close = true)
                line(2f, 14f, 7f, 17f); line(7f, 17f, 12f, 14f); line(7f, 17f, 7f, 23f)
                poly(17f, 11f, 22f, 14f, 22f, 20f, 17f, 23f, 12f, 20f, 12f, 14f, close = true)
                line(12f, 14f, 17f, 17f); line(17f, 17f, 22f, 14f); line(17f, 17f, 17f, 23f)
            }
            "more" -> for (x in listOf(4f, 12f, 20f)) dot(x, 12f, 1.8f)
            "plus" -> { rect(3f, 3f, 18f, 18f, 4f); line(12f, 7f, 12f, 17f); line(7f, 12f, 17f, 12f) }
            "bell" -> { poly(4f, 18f, 7f, 14f, 7f, 8f, 9f, 5f, 15f, 5f, 17f, 8f, 17f, 14f, 20f, 18f, close = true); drawArc(color, 0f, 180f, false, p(9f, 18f), Size(6 * u, 5 * u), style = Stroke(w)) }
            "calendar" -> { rect(3f, 4f, 18f, 18f); line(3f, 10f, 21f, 10f); line(8f, 2f, 8f, 7f); line(16f, 2f, 16f, 7f); for (x in listOf(8f, 12f, 16f)) for (y in listOf(13f, 17f)) dot(x, y) }
            "case" -> { rect(2f, 7f, 20f, 14f); rect(8f, 3f, 8f, 4f); line(2f, 13f, 22f, 13f); rect(10f, 11f, 4f, 4f) }
            "hand" -> { rect(8f, 2f, 12f, 7f); poly(1f, 14f, 5f, 12f, 10f, 15f, 14f, 15f, 16f, 12f, 22f, 12f, 18f, 18f, 9f, 21f, 1f, 18f) }
            "target" -> { circle(11f, 13f, 9f); circle(11f, 13f, 5f); line(11f, 13f, 22f, 2f); poly(17f, 2f, 22f, 2f, 22f, 7f) }
            "chart" -> { rect(3f, 14f, 4f, 7f); rect(10f, 8f, 4f, 13f); rect(17f, 3f, 4f, 18f) }
            "cloud" -> { poly(5f, 18f, 2f, 15f, 3f, 10f, 7f, 8f, 9f, 4f, 15f, 4f, 18f, 9f, 22f, 11f, 22f, 16f, 18f, 18f); line(12f, 20f, 12f, 10f); poly(8f, 14f, 12f, 10f, 16f, 14f) }
            "gear" -> { circle(12f, 12f, 8f); circle(12f, 12f, 3f); for ((x, y) in listOf(12f to 1f, 12f to 23f, 1f to 12f, 23f to 12f)) line(12f + (x - 12f) * .72f, 12f + (y - 12f) * .72f, x, y) }
            "edit" -> { poly(3f, 17f, 17f, 3f, 21f, 7f, 7f, 21f, 3f, 21f, close = true); line(14f, 6f, 18f, 10f) }
            "food" -> { line(5f, 2f, 5f, 11f); line(9f, 2f, 9f, 11f); line(7f, 11f, 7f, 22f); poly(5f, 11f, 7f, 13f, 9f, 11f); poly(17f, 2f, 14f, 9f, 14f, 13f, 18f, 13f, 18f, 22f) }
            "car" -> { rect(2f, 9f, 20f, 10f); poly(5f, 9f, 8f, 3f, 16f, 3f, 19f, 9f); line(5f, 19f, 5f, 22f); line(19f, 19f, 19f, 22f) }
            "receipt" -> { poly(4f, 2f, 20f, 2f, 20f, 22f, 16f, 19f, 12f, 22f, 8f, 19f, 4f, 22f, close = true); line(8f, 7f, 16f, 7f); line(8f, 11f, 16f, 11f); line(8f, 15f, 16f, 15f) }
            "transfer" -> { line(3f, 7f, 21f, 7f); poly(16f, 2f, 21f, 7f, 16f, 12f); line(21f, 17f, 3f, 17f); poly(8f, 12f, 3f, 17f, 8f, 22f) }
            "back" -> poly(15f, 4f, 7f, 12f, 15f, 20f)
            "backArrow" -> { line(20f, 12f, 5f, 12f); poly(11f, 5f, 4f, 12f, 11f, 19f) }
            "moreV" -> for (y in listOf(4f, 12f, 20f)) dot(12f, y, 1.9f)
            "plusThick" -> { val t = w * 2.2f; drawLine(color, p(12f, 4f), p(12f, 20f), t, StrokeCap.Round); drawLine(color, p(4f, 12f), p(20f, 12f), t, StrokeCap.Round) }
            "warning" -> { poly(12f, 2f, 23f, 21f, 1f, 21f, close = true); line(12f, 8f, 12f, 14f); dot(12f, 17f) }
            "support" -> { drawArc(color, 180f, 180f, false, p(4f, 6f), Size(16 * u, 16 * u), style = Stroke(w)); rect(2f, 12f, 4f, 7f, 2f); rect(18f, 12f, 4f, 7f, 2f); drawArc(color, 0f, 90f, false, p(14f, 18f), Size(6 * u, 5 * u), style = Stroke(w)) }
            "arrowUp" -> { line(12f, 20f, 12f, 5f); poly(5f, 12f, 12f, 5f, 19f, 12f) }
            "arrowDown" -> { line(12f, 4f, 12f, 19f); poly(5f, 12f, 12f, 19f, 19f, 12f) }
            "chevronDown" -> poly(6f, 9f, 12f, 15f, 18f, 9f)
            "chevronLeft" -> poly(15f, 4f, 8f, 12f, 15f, 20f)
            "grid" -> { rect(3f, 3f, 7f, 7f); rect(14f, 3f, 7f, 7f); rect(3f, 14f, 7f, 7f); rect(14f, 14f, 7f, 7f) }
            "search" -> { circle(10f, 10f, 7f); line(15.5f, 15.5f, 21f, 21f) }
            "check" -> poly(4f, 13f, 10f, 19f, 20f, 5f)
            "close" -> { line(5f, 5f, 19f, 19f); line(19f, 5f, 5f, 19f) }
            "list" -> { for (y in listOf(6f, 12f, 18f)) { dot(4f, y); line(8f, y, 21f, y) } }
            "info" -> { circle(12f, 12f, 9f); line(12f, 11f, 12f, 17f); dot(12f, 7.5f) }
            "trend" -> { poly(3f, 17f, 9f, 11f, 13f, 15f, 21f, 6f); poly(15f, 6f, 21f, 6f, 21f, 12f) }
            "clock" -> { circle(12f, 12f, 9f); line(12f, 12f, 12f, 6f); line(12f, 12f, 16f, 14f) }
            "trash" -> { line(4f, 6f, 20f, 6f); poly(8f, 6f, 8f, 3f, 16f, 3f, 16f, 6f); poly(6f, 6f, 7f, 21f, 17f, 21f, 18f, 6f); line(10f, 10f, 10f, 17f); line(14f, 10f, 14f, 17f) }
            "save" -> { rect(4f, 3f, 16f, 18f); rect(8f, 3f, 8f, 5f); rect(7f, 13f, 10f, 8f) }
            "print" -> { rect(5f, 8f, 14f, 8f); rect(8f, 14f, 8f, 7f); rect(4f, 3f, 16f, 5f) }
            "share" -> { circle(6f, 12f, 2.5f); circle(18f, 6f, 2.5f); circle(18f, 18f, 2.5f); line(8f, 11f, 16f, 7f); line(8f, 13f, 16f, 17f) }
            "flash" -> poly(13f, 2f, 5f, 14f, 11f, 14f, 9f, 22f, 19f, 9f, 13f, 9f, close = true)
            "doc" -> { poly(5f, 2f, 16f, 2f, 20f, 6f, 20f, 22f, 5f, 22f, close = true); line(15f, 2f, 15f, 7f); line(15f, 7f, 20f, 7f); line(9f, 12f, 16f, 12f); line(9f, 16f, 16f, 16f) }
            "report" -> {
                poly(5f, 2f, 16f, 2f, 20f, 6f, 20f, 22f, 5f, 22f, close = true)
                line(15f, 2f, 15f, 7f); line(15f, 7f, 20f, 7f)
                line(9f, 18f, 9f, 15f); line(13f, 18f, 13f, 11f); line(17f, 18f, 17f, 13f)
            }
            "filter" -> poly(3f, 5f, 21f, 5f, 14f, 13f, 14f, 20f, 10f, 18f, 10f, 13f, close = true)
            else -> { circle(12f, 12f, 10f); line(12f, 11f, 12f, 17f); dot(12f, 7f) }
        }
    }
}

@Composable
internal fun Tile(icon: String, color: Color = OyoCss.primary, dim: Int = 36) {
    Box(Modifier.size(dim.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
        Glyph(icon, color, Modifier.size((dim * 0.6).dp))
    }
}

// ---------------------------------------------------------------------------
// Cards and typography
// ---------------------------------------------------------------------------
@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = OyoCss.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val m = modifier.oyoCard(color = color)
    Column(
        if (onClick == null) m.padding(14.dp)
        else m.clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content
    )
}

@Composable
internal fun Heading(title: String) = Text(title, fontSize = OyoType.sectionTitle, fontWeight = FontWeight.Bold, color = OyoCss.foreground)

@Composable
internal fun SectionTitle(title: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = OyoType.sectionTitle, fontWeight = FontWeight.Bold, color = OyoCss.foreground, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
internal fun MenuRow(title: String, icon: String, onClick: () -> Unit, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().semantics { contentDescription = title }
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(icon, dim = 34)
        Column(Modifier.weight(1f)) {
            Text(title, color = OyoCss.foreground, fontWeight = FontWeight.SemiBold, fontSize = OyoType.body,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, color = OyoCss.mutedForeground, fontSize = OyoType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Glyph("back", OyoCss.mutedForeground, Modifier.size(16.dp))
    }
}

// ---------------------------------------------------------------------------
// Brand
// ---------------------------------------------------------------------------
@Composable
internal fun OyoMark(width: Int = 50) {
    Canvas(Modifier.size(width.dp, (width * 0.78f).dp).semantics { contentDescription = "OYO" }) {
        val u = size.width / 52f
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        val stroke = 4.4f * u
        for (x in listOf(9f, 43f)) drawCircle(OyoCss.primary, 6.6f * u, point(x, 12f), style = Stroke(stroke))
        fun segment(a: Float, b: Float, c: Float, d: Float) = drawLine(OyoCss.primary, point(a, b), point(c, d), stroke, StrokeCap.Round)
        segment(19f, 5.5f, 26f, 13f); segment(33f, 5.5f, 26f, 13f); segment(26f, 13f, 26f, 20f)
        val smile = Path().apply { moveTo(14 * u, 29 * u); quadraticTo(26 * u, 37 * u, 38 * u, 29 * u) }
        drawPath(smile, OyoCss.primary, style = Stroke(4.0f * u, cap = StrokeCap.Round))
    }
}

/** Text lockup used in headers: OYO / Business OS, matching the reference. */
@Composable
internal fun OyoLogoText(subtitle: String = "Business OS", align: Alignment.Horizontal = Alignment.End) {
    Column(horizontalAlignment = align, modifier = Modifier.semantics { contentDescription = "OYO $subtitle" }) {
        Text("OYO", fontSize = 22.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary, letterSpacing = (-0.4).sp)
        Text(subtitle, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}

// ---------------------------------------------------------------------------
// Buttons, chips, pills
// ---------------------------------------------------------------------------
internal enum class OyoButtonVariant { Primary, Outline }

@Composable
internal fun BigButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: OyoButtonVariant = OyoButtonVariant.Primary,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = OyoRadius.buttonShape
    val base = modifier.fillMaxWidth().heightIn(min = 52.dp)
        .oyoTap(onClick, enabled = enabled, pressedScale = 0.99f, durationMillis = 150)
    val m = when (variant) {
        OyoButtonVariant.Primary -> base
            .shadow(if (enabled) OyoElevation.fab else 0.dp, shape, clip = false, spotColor = OyoPrimary)
            .background(if (enabled) OyoGradientBrush else androidx.compose.ui.graphics.SolidColor(OyoMutedInk.copy(alpha = 0.35f)), shape)
            .clip(shape)
        OyoButtonVariant.Outline -> base.oyoCard(shape)
    }
    Row(m.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides
                if (variant == OyoButtonVariant.Primary) Color.White else OyoCss.foreground
        ) { content() }
    }
}

@Composable
internal fun OyoChip(label: String, active: Boolean, icon: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.clip(OyoRadius.pillShape)
            .then(if (active) Modifier.background(OyoCss.primary) else Modifier.oyoCard(OyoRadius.pillShape))
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.let { Glyph(it, if (active) Color.White else OyoCss.primary, Modifier.size(16.dp)) }
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else OyoCss.foreground, maxLines = 1)
    }
}

internal enum class OyoTone { Neutral, Info, Success, Warning, Danger }

@Composable
internal fun OyoPill(label: String, tone: OyoTone = OyoTone.Neutral, icon: String? = null, modifier: Modifier = Modifier) {
    val bg = when (tone) {
        OyoTone.Neutral -> OyoMuted; OyoTone.Info -> OyoCss.primarySoft; OyoTone.Success -> OyoSuccessSoft
        OyoTone.Warning -> OyoWarningSoft; OyoTone.Danger -> OyoDangerSoft
    }
    val fg = when (tone) {
        OyoTone.Neutral -> OyoCss.foreground; OyoTone.Info -> OyoPrimaryDeep; OyoTone.Success -> OyoCss.success
        OyoTone.Warning -> Color(0xFF8A5A00); OyoTone.Danger -> OyoCss.destructive
    }
    Row(modifier.clip(OyoRadius.pillShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        icon?.let { Glyph(it, fg, Modifier.size(14.dp)) }
        Text(label, fontSize = OyoType.caption, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------
@Composable
private fun HeaderIcon(actionIcon: String, actionName: String, tag: String, badge: Boolean, onAction: () -> Unit) {
    val shape = RoundedCornerShape(OyoRadius.xl)
    Box(Modifier.size(44.dp).oyoTap(onAction, pressedScale = 0.95f)
        .shadow(2.dp, shape, clip = false).background(Color.White, shape).clip(shape)
        .testTag(tag).semantics { contentDescription = actionName },
        contentAlignment = Alignment.Center) {
        Glyph(actionIcon, OyoCss.foreground, Modifier.size(20.dp))
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).background(OyoCss.destructive, CircleShape))
    }
}

@Composable
internal fun OyoHeader(
    title: String,
    subtitle: String,
    alerts: Boolean,
    tag: String,
    actionIcon: String = "bell",
    actionName: String = "فتح الإشعارات",
    onSupport: (() -> Unit)? = null,
    logoSubtitle: String = "Business OS",
    subtitleChevron: Boolean = false,
    onSubtitleClick: (() -> Unit)? = null,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
    onAction: () -> Unit,
) {
    // Transparent, fixed header (56dp): OYO Business lockup above the shop switcher on the
    // start side; support + bell on the end side; screen title in between.
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("OYO", fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.primary, letterSpacing = (-0.4).sp)
                    Text(logoSubtitle, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground,
                        modifier = Modifier.padding(start = 3.dp, bottom = 1.dp))
                }
                Row(
                    Modifier.clip(OyoRadius.pillShape).then(
                        if (onSubtitleClick != null) Modifier.clickable(role = Role.Button) { onSubtitleClick() } else Modifier),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(subtitle, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (subtitleChevron) Glyph("chevronDown", OyoCss.primary, Modifier.size(13.dp))
                }
            }
            if (title.isNotBlank()) {
                Text(title, modifier = Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start)
            } else {
                Spacer(Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onSupport != null) HeaderIcon("support", "الدعم", "oyo-header-support", false, onSupport)
                HeaderIcon(actionIcon, actionName, tag, alerts, onAction)
            }
        }
        extra?.invoke(this)
    }
}

// ---------------------------------------------------------------------------
// Service tiles / quick actions
// ---------------------------------------------------------------------------
@Composable
internal fun ServiceTile(icon: String, label: String, onClick: () -> Unit, compact: Boolean = false, modifier: Modifier = Modifier) {
    Column(
        modifier.oyoTap(onClick).oyoCard()
            .padding(vertical = if (compact) 10.dp else 16.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Glyph(icon, OyoPrimaryDeep, Modifier.size(if (compact) 24.dp else 30.dp))
        Text(label, fontSize = if (compact) OyoType.micro else OyoType.body, fontWeight = FontWeight.SemiBold,
            color = OyoCss.foreground, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun ActionTile(icon: String, label: String, onClick: () -> Unit, small: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().oyoCard().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = if (small) 8.dp else 14.dp, vertical = if (small) 12.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Glyph(icon, OyoCss.primaryDeep, Modifier.size(if (small) 22.dp else 30.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = if (small) OyoType.micro else OyoType.body,
            color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal data class OyoAction(val label: String, val icon: String, val id: String, val click: () -> Unit)

@Composable
internal fun QuickActions(actions: List<OyoAction>, prefix: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { a ->
            Column(Modifier.weight(1f).oyoCard().testTag("$prefix-action-" + a.id)
                .semantics { contentDescription = a.label }
                .clickable(role = Role.Button, onClick = a.click).padding(horizontal = 4.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph(a.icon, OyoPrimaryDeep, Modifier.size(22.dp))
                }
                Text(a.label, fontSize = OyoType.micro, lineHeight = 15.sp, color = OyoCss.foreground,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Bottom navigation with the central floating action
// ---------------------------------------------------------------------------
internal data class OyoTab(val id: Int, val label: String, val icon: String)

@Composable
internal fun OyoNavigation(items: List<OyoTab>, current: Int, prefix: String, select: (Int) -> Unit,
    onQuickAdd: (() -> Unit)? = null) {
    val pillShape = RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
        .shadow(OyoElevation.nav, pillShape, clip = false).background(Color.White, pillShape)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val split = if (onQuickAdd != null) 2 else items.size
            items.take(split).forEach { NavItem(it, current, prefix, select) }
            if (onQuickAdd != null) {
                Box(Modifier.width(66.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.offset(y = (-18).dp).size(56.dp)
                        .oyoTap(onQuickAdd, pressedScale = 0.95f)
                        .shadow(OyoElevation.fab, CircleShape, clip = false, spotColor = OyoCss.primary)
                        .background(OyoCss.primary, CircleShape)
                        .semantics { contentDescription = "العمليات السريعة" },
                        contentAlignment = Alignment.Center) {
                        Glyph("plus", OyoCss.primaryForeground, Modifier.size(28.dp))
                    }
                }
            }
            items.drop(split).forEach { NavItem(it, current, prefix, select) }
        }
    }
}

@Composable
private fun RowScope.NavItem(item: OyoTab, current: Int, prefix: String, select: (Int) -> Unit) {
    val active = item.id == current
    val tint = if (active) OyoCss.primary else OyoCss.mutedForeground
    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
        .testTag("$prefix-tab-" + item.id).semantics { contentDescription = item.label; selected = active }
        .clickable(role = Role.Tab) { select(item.id) }
        .heightIn(min = 54.dp).padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) OyoCss.primarySoft else Color.Transparent),
            contentAlignment = Alignment.Center) {
            Glyph(item.icon, tint, Modifier.size(22.dp))
        }
        Text(item.label, color = tint, fontSize = OyoType.navLabel, lineHeight = 14.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------
// Financial hero banner
// ---------------------------------------------------------------------------
@Composable
internal fun AmountBanner(title: String, value: String, icon: String, onClick: (() -> Unit)? = null,
    extras: (@Composable ColumnScope.() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()
        .shadow(OyoElevation.fab, OyoRadius.heroShape, clip = false, spotColor = OyoPrimary)
        .background(OyoGradientBrush, OyoRadius.heroShape).clip(OyoRadius.heroShape)
        .padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Glyph(icon, Color.White, Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, lineHeight = 19.sp, color = Color.White.copy(alpha = 0.9f))
                Text(value, fontSize = 25.sp, lineHeight = 33.sp, color = Color.White, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onClick != null) Glyph("back", Color.White, Modifier.size(18.dp))
        }
        if (extras != null) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color.White.copy(alpha = 0.28f))
            extras()
        }
    }
}

// ---------------------------------------------------------------------------
// Empty state, sheets and charts
// ---------------------------------------------------------------------------
@Composable
internal fun EmptyState(title: String, hint: String? = null, icon: String = "box") {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(OyoMuted), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoCss.mutedForeground, Modifier.size(28.dp))
        }
        Text(title, color = OyoCss.foreground, fontWeight = FontWeight.SemiBold, fontSize = OyoType.body, textAlign = TextAlign.Center)
        hint?.let { Text(it, color = OyoCss.mutedForeground, fontSize = OyoType.caption, textAlign = TextAlign.Center) }
    }
}

@Composable
internal fun <T> SheetOptions(options: List<Pair<T, String>>, value: T, onSelect: (T) -> Unit) {
    Column {
        options.forEachIndexed { index, (optionValue, label) ->
            if (index > 0) HorizontalDivider(color = OyoCss.border)
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onSelect(optionValue) }
                .heightIn(min = 50.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f),
                    fontWeight = if (optionValue == value) FontWeight.Bold else FontWeight.Normal,
                    color = if (optionValue == value) OyoCss.primary else OyoCss.foreground, fontSize = OyoType.body)
                if (optionValue == value) Glyph("check", OyoCss.primary, Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OyoSheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = OyoRadius.sheetShape,
        containerColor = Color.White, contentColor = OyoCss.foreground, dragHandle = { BottomSheetDefaults.DragHandle(color = OyoCss.border) }) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text(title, fontSize = OyoType.sectionTitle, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** Small filled sparkline used by the home hero. Values are already normalized amounts. */
@Composable
internal fun MiniSparkline(values: List<Long>, modifier: Modifier = Modifier, color: Color = Color.White, filled: Boolean = true) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val maxValue = max(values.maxOrNull() ?: 0L, 1L)
        val minValue = min(values.minOrNull() ?: 0L, maxValue)
        val span = max(maxValue - minValue, 1L)
        val stepX = size.width / (values.size - 1)
        fun y(v: Long): Float = size.height - ((v - minValue).toFloat() / span) * size.height * 0.9f - size.height * 0.05f
        val line = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            if (i == 0) line.moveTo(x, y(v)) else {
                val prevX = (i - 1) * stepX
                val midX = (prevX + x) / 2
                line.cubicTo(midX, y(values[i - 1]), midX, y(v), x, y(v))
            }
        }
        if (filled) {
            val area = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.22f))
        }
        drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Single rounded search bar used by every list screen (matches the approved customers design). */
@Composable
internal fun OyoSearchField(
    value: String, onChange: (String) -> Unit, placeholder: String,
    modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().height(48.dp).oyoCard(OyoRadius.cardShape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Glyph("search", OyoCss.mutedForeground, Modifier.size(20.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, fontSize = 14.sp, color = OyoCss.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = OyoCss.foreground),
            )
        }
        trailing?.invoke()
    }
}

// ---------------------------------------------------------------------------
// Unified OYO-UI-01..09 sub-screen chrome (blue top bar, sticky CTA footer,
// key/value info rows, and segmented toggle).
// ---------------------------------------------------------------------------
@Composable
internal fun OyoTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().background(OyoCss.primary).heightIn(min = 56.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Glyph("backArrow", Color.White, Modifier.size(22.dp)) }
        Text(
            title,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
internal fun OyoBottomActionBar(
    primaryLabel: String,
    onPrimary: () -> Unit,
    enabled: Boolean = true,
    summaryLabel: String? = null,
    summaryValue: String? = null,
    secondaryContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), clip = false)
            .background(OyoCss.card, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .border(1.dp, OyoCss.border, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (summaryLabel != null && summaryValue != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(summaryLabel, fontSize = 14.sp, color = OyoCss.mutedForeground, modifier = Modifier.weight(1f))
                Text(summaryValue, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
            }
        }
        Button(
            onClick = onPrimary,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = OyoCss.primary,
                contentColor = Color.White,
                disabledContainerColor = OyoCss.muted,
                disabledContentColor = OyoCss.mutedForeground,
            ),
        ) {
            Text(primaryLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        secondaryContent?.invoke(this)
    }
}

@Composable
internal fun OyoInfoRow(
    label: String,
    value: String,
    icon: String? = null,
    valueColor: Color = OyoCss.foreground,
    bold: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Glyph(icon, OyoCss.mutedForeground, Modifier.size(16.dp))
        Text(label, fontSize = 13.sp, color = OyoCss.mutedForeground, modifier = Modifier.weight(1f))
        Text(
            value,
            fontSize = if (bold) 15.sp else 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun <T> OyoSegmentedSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(OyoCss.muted).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (active) OyoCss.primary else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) Color.White else OyoCss.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
