package com.againstdefault.bounceguard.ui.components

import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------- motion (same feel as the frames: rise-in, pop, press) ----------

/** Rise-in: fades up 14 dp with a small delay, like the frames' .rise. */
@Composable
fun Modifier.rise(delayMs: Int = 0): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); shown = true }
    val p by animateFloatAsState(if (shown) 1f else 0f, tween(600, easing = FastOutSlowInEasing), label = "rise")
    return this.graphicsLayer { alpha = p; translationY = (1 - p) * 14.dp.toPx() }
}

/** Press: shrinks a little while held, like the frames' .press. */
@Composable
fun Modifier.pressable(onClick: () -> Unit, role: Role = Role.Button): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, tween(150), label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, role = role, onClick = onClick)
}

// ---------- touch cursor (the Dribbble "Mobile App Animation" reference, frame by frame) ----------

/** One finger's mark on the screen. Plain fields: the frame clock redraws the canvas while any mark is alive. */
private class TouchMark(val id: Long, val start: Offset, val downAt: Long) {
    var pos = start
    var upAt = -1L
    var drag = false
    var dragAt = 0L
    var vel = Offset.Zero          // px per ms, smoothed
    var lastMoveAt = downAt
    var stretch = 1f               // capsule length ÷ width while dragging
    var angle = 0f                 // direction of travel, degrees
}

private val TouchInk = Bg.Deep   // near-black ink (redesign; was the reference's deep maroon)
private const val TAP_FILL_MS = 150f        // dot grows into a solid disc
private const val TAP_RING_MS = 350f        // disc opens into a ring that widens and thins
private const val TAP_FADE_FROM = 400f
private const val TAP_END_MS = 550f
private const val DRAG_END_MS = 230f

private fun easeOut(x: Float) = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }

/**
 * Wraps the whole app and draws the touch cursor from the reference video (spec: the touch ring on every screen).
 * Tap: a tiny dot grows into a solid deep-maroon disc (≈40 dp), its centre opens into a ring that widens to ≈60 dp
 * while the line thins, then fades (≈0.55 s). Holding keeps the disc full until the finger lifts.
 * Drag or scroll: a thin outline ring that stretches into a capsule along the direction of travel, and on release
 * shrinks back and fades. It only watches touches; it never takes them.
 */
@Composable
fun TouchRing(enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val marks = remember { androidx.compose.runtime.mutableStateListOf<TouchMark>() }
    var now by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val active = marks.isNotEmpty()
    LaunchedEffect(Unit) {
        while (true) {
            if (marks.isEmpty()) androidx.compose.runtime.snapshotFlow { marks.isNotEmpty() }.first { it }
            androidx.compose.runtime.withFrameMillis { }
            val t = android.os.SystemClock.uptimeMillis()
            now = t
            marks.forEach { m ->
                if (!m.drag) return@forEach
                val moving = m.upAt < 0 && t - m.lastMoveAt < 60
                val speed = m.vel.getDistance() / density                       // dp per ms
                val target = if (moving) 1f + minOf(speed * 0.9f, 1.6f) else 1f
                m.stretch += (target - m.stretch) * 0.3f
                if (moving && speed > 0.05f) m.angle = Math.toDegrees(kotlin.math.atan2(m.vel.y, m.vel.x).toDouble()).toFloat()
            }
            marks.removeAll { m ->
                // a cancelled gesture (e.g. the system back swipe) never lifts: drop it after 5 s without news
                (m.upAt < 0 && t - m.lastMoveAt > 5_000) ||
                    (m.upAt >= 0 && if (m.drag) t - m.upAt > DRAG_END_MS else tapTime(m, t) > TAP_END_MS)
            }
        }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val slop = viewConfiguration.touchSlop
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val t = android.os.SystemClock.uptimeMillis()
                    for (c in e.changes) {
                        val m = marks.lastOrNull { it.id == c.id.value && it.upAt < 0 }
                        when {
                            c.pressed && !c.previousPressed -> { marks.add(TouchMark(c.id.value, c.position, t)); now = t }
                            m == null -> Unit
                            c.pressed -> {
                                val dt = (t - m.lastMoveAt).coerceAtLeast(1L).toFloat()
                                val d = c.position - m.pos
                                if (d.getDistance() > 0f) { m.vel = m.vel * 0.6f + (d / dt) * 0.4f; m.lastMoveAt = t }
                                m.pos = c.position
                                if (!m.drag && (c.position - m.start).getDistance() > slop) { m.drag = true; m.dragAt = t }
                            }
                            else -> { m.pos = c.position; m.upAt = t }
                        }
                    }
                }
            }
        }
    ) {
        content()
        if (enabled && active) {
            Canvas(Modifier.fillMaxSize()) {
                val t = now
                val dp = density
                marks.forEach { m ->
                    if (!m.drag) drawTap(m.pos, tapTime(m, t), 1f, dp)
                    else {
                        // the disc that had started under the finger melts away as the drag takes over
                        val x = (t - m.dragAt) / 120f
                        if (x < 1f) drawTap(m.pos, tapTime(m, m.dragAt), 1f - x, dp)
                        drawDrag(m, t, dp)
                    }
                }
            }
        }
    }
}

/** Time along the tap animation: held fingers stop at the full disc; the rest plays after release. */
private fun tapTime(m: TouchMark, t: Long): Float {
    val held = ((if (m.upAt < 0) t else m.upAt) - m.downAt).toFloat()
    return if (m.upAt < 0) minOf(held, TAP_FILL_MS) else minOf(held, TAP_FILL_MS) + (t - m.upAt)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTap(at: Offset, e: Float, fade: Float, dp: Float) {
    if (e < TAP_FILL_MS) {
        // 1. a tiny dot grows into a solid disc
        val r = (2.5f + 17.5f * easeOut(e / TAP_FILL_MS)) * dp
        drawCircle(TouchInk.copy(alpha = fade), r, at)
        return
    }
    // 2. the centre opens: a thick ring that widens and thins, then fades
    val u = ((e - TAP_FILL_MS) / TAP_RING_MS).coerceIn(0f, 1f)
    val outer = (20f + 10f * easeOut(u)) * dp
    val line = (outer - (outer - 1.5f * dp) * easeOut(u * 2.2f)).coerceAtLeast(1.5f * dp)
    val a = (1f - ((e - TAP_FADE_FROM) / (TAP_END_MS - TAP_FADE_FROM)).coerceIn(0f, 1f)) * fade
    if (a <= 0f) return
    drawCircle(TouchInk.copy(alpha = a), outer - line / 2, at, style = Stroke(line))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDrag(m: TouchMark, t: Long, dp: Float) {
    val appear = ((t - m.dragAt) / 120f).coerceIn(0f, 1f)
    val gone = if (m.upAt < 0) 0f else ((t - m.upAt) / DRAG_END_MS).coerceIn(0f, 1f)
    val alpha = (0.35f + 0.65f * appear) * (1f - gone)
    if (alpha <= 0f) return
    val r = 26f * dp * (1f - 0.4f * easeOut(gone))
    val len = 2 * r * (1f + (m.stretch - 1f) * (1f - gone))
    val line = (2f + 1f * appear) * dp
    rotate(m.angle, m.pos) {
        drawRoundRect(
            TouchInk.copy(alpha = alpha),
            topLeft = Offset(m.pos.x - len / 2, m.pos.y - r),
            size = androidx.compose.ui.geometry.Size(len, 2 * r),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(line),
        )
    }
}

// ---------- surfaces ----------

/** Neutral shadows (the warm maroon-tinted ones are gone in the redesign). */
private val ShadowSoft = Bg.Ink.copy(alpha = 0.06f)
private val ShadowMid = Bg.Ink.copy(alpha = 0.12f)
private val ShadowAccent = Bg.Accent.copy(alpha = 0.40f)

/** Pastel tile for an icon, picked by what the icon is (bills butter, charts sky, goals mint, the rest peach). */
fun tileFor(icon: String): Color = when (icon) {
    "bills", "receipt", "bolt", "rent", "calendar", "clock", "bell" -> Bg.TileButter
    "chart", "health", "bars", "trend_up", "trend_down", "bank", "card", "upi", "info", "help" -> Bg.TileSky
    "goals", "target", "spark", "sparkle", "cash", "wallet", "rupee", "shield", "check", "gift" -> Bg.TileMint
    else -> Bg.TilePeach
}

/** An icon on a soft pastel rounded tile (the redesign's main visual unit). */
@Composable
fun IconTile(icon: String, modifier: Modifier = Modifier, tile: Color = tileFor(icon), ink: Color = Bg.Ink, size: Dp = 40.dp) {
    Box(modifier.size(size).background(tile, RoundedCornerShape(size * 0.34f)), contentAlignment = Alignment.Center) {
        BgIcon(icon, ink, size * 0.5f)
    }
}

@Composable
fun BgCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(Bg.CardRadius), ambientColor = ShadowSoft, spotColor = ShadowSoft)
            .background(Bg.White, RoundedCornerShape(Bg.CardRadius))
            .border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius))
            .padding(padding),
        content = content,
    )
}

@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(Bg.HeroRadius), ambientColor = ShadowSoft, spotColor = ShadowSoft)
            .background(Bg.HeroBrush, RoundedCornerShape(Bg.HeroRadius))
            .border(1.dp, Color.White.copy(alpha = 0.70f), RoundedCornerShape(Bg.HeroRadius))
            .padding(16.dp),
        content = content,
    )
}

/** Chip colours are read from the current style each time (getters), so switching App style re-colours them too. */
enum class Status {
    SAFE, WARN, SHORT, INFO, BRAND;
    val ink: Color get() = when (this) { SAFE -> Bg.SafeInk; WARN -> Bg.WarnInk; SHORT -> Bg.ShortInk; INFO -> Bg.InfoInk; BRAND -> Bg.Maroon }
    val bg: Color get() = when (this) { SAFE -> Bg.SafeBg; WARN -> Bg.WarnBg; SHORT -> Bg.ShortBg; INFO -> Bg.InfoBg; BRAND -> Bg.Tint }
}

@Composable
fun Chip(text: String, status: Status, modifier: Modifier = Modifier) {
    Text(
        tr(text), modifier.background(status.bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = status.ink, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1,
    )
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, dot: Color? = null) {
    Row(
        modifier.background(Bg.White, RoundedCornerShape(50)).border(1.dp, Bg.Line, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot != null) Box(Modifier.size(7.dp).background(dot, RoundedCornerShape(4.dp)))
        Text(text, fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Bg.Ink, maxLines = 1)
    }
}

/** White rounded square with an icon (back, settings). */
@Composable
fun IconSquare(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).background(Bg.White, RoundedCornerShape(14.dp)).border(1.dp, Bg.Line, RoundedCornerShape(14.dp))
            .semantics { contentDescription = label }.pressable(onClick),
        contentAlignment = Alignment.Center,
    ) { BgIcon(icon, Bg.Ink, 20.dp) }
}

/** Screen header: back button and one bold title; the eyebrow (if any) is a tiny muted line above it. */
@Composable
fun ScreenHeader(eyebrow: String, title: String, onBack: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) IconSquare("back", tr("Back"), onBack)
        Column(Modifier.weight(1f)) {
            // eyebrows removed (user: less text); the title alone names the screen
            Text(title, fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Bg.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp).shadow(6.dp, RoundedCornerShape(Bg.ButtonRadius), ambientColor = ShadowMid, spotColor = ShadowMid)
            .background(Bg.ButtonBrush, RoundedCornerShape(Bg.ButtonRadius)).pressable(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = androidx.compose.ui.graphics.Color.White, textAlign = TextAlign.Center) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp).background(Bg.White, RoundedCornerShape(Bg.ButtonRadius))
            .border(1.dp, Bg.Line, RoundedCornerShape(Bg.ButtonRadius)).pressable(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, textAlign = TextAlign.Center) }
}

/** Icon on a pastel tile + short title + (optional, one-line) sub + chevron (links between screens). */
@Composable
fun LinkCard(icon: String, title: String, sub: String, titleColor: Color = Bg.Ink, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(Bg.CardRadius), ambientColor = ShadowSoft, spotColor = ShadowSoft)
            .background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius))
            .pressable(onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(30.dp).background(Bg.Tint, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { BgIcon("chev", Bg.Ink, 16.dp) }
    }
}

// ---------- bottom navigation ----------

enum class Tab(val icon: String, val label: String) { HOME("home", "Home"), BILLS("bills", "Bills"), HEALTH("chart", "Insights"), GOALS("goals", "Goals") }

/** Bar height, and how far the curved hump over the mic rises above it. */
private val NavBarHeight = 72.dp
private val NavHump = 22.dp
private val NavHumpWidth = 140.dp
private val NavRadius = 28.dp

/** The bar's outline: a rounded pill whose top edge rises in one smooth curve over the centre (the mic). */
private val NavShape = object : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Generic(androidx.compose.ui.graphics.Path().apply { with(density) {
        val top = NavHump.toPx(); val r = NavRadius.toPx(); val half = NavHumpWidth.toPx() / 2
        val w = size.width; val h = size.height; val cx = w / 2
        moveTo(0f, top + r)
        quadraticTo(0f, top, r, top)
        lineTo(cx - half, top)
        cubicTo(cx - half * 0.45f, top, cx - half * 0.55f, 0f, cx, 0f)          // rise into the hump
        cubicTo(cx + half * 0.55f, 0f, cx + half * 0.45f, top, cx + half, top)  // and down again
        lineTo(w - r, top)
        quadraticTo(w, top, w, top + r)
        lineTo(w, h - r)
        quadraticTo(w, h, w - r, h)
        lineTo(r, h)
        quadraticTo(0f, h, 0f, h - r)
        close()
    } })
}

/**
 * Bottom navigation: Home · Bills · Ask · Insights · Goals, all labels on one line. A white glass bar; the mic is
 * the big money-green circle in the middle, sitting in a curved hump of the bar so it stands out.
 */
@Composable
fun BottomNav(active: Tab, onTab: (Tab) -> Unit, onMic: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(NavBarHeight + NavHump)
            .shadow(16.dp, NavShape, ambientColor = ShadowMid, spotColor = ShadowMid)
            .background(Bg.NavBrush, NavShape).border(1.dp, Bg.CardBorder, NavShape),
    ) {
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(NavBarHeight), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun RowScope.item(t: Tab) {
                val on = t == active
                Column(Modifier.weight(1f).pressable({ onTab(t) }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        Modifier.width(48.dp).height(30.dp).then(if (on) Modifier.background(Bg.Tint, RoundedCornerShape(15.dp)) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { BgIcon(t.icon, if (on) Bg.Ink else Bg.Muted, 22.dp, if (on) 2f else 1.7f) }
                    Text(tr(t.label), fontFamily = Poppins, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Bg.Ink else Bg.Muted)
                }
            }
            item(Tab.HOME); item(Tab.BILLS)
            // the mic's slot keeps the same shape as a tab, so "Ask" sits on the same line as the other labels
            Column(Modifier.weight(1f).pressable(onMic), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.width(44.dp).height(30.dp))
                Text(tr("Ask"), fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Bg.AccentDeep)
            }
            item(Tab.HEALTH); item(Tab.GOALS)
        }
        // the enlarged mic, centred in the hump
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 5.dp).size(58.dp)
                .shadow(12.dp, androidx.compose.foundation.shape.CircleShape, ambientColor = ShadowAccent, spotColor = ShadowAccent)
                .background(AccentGradient, androidx.compose.foundation.shape.CircleShape)
                .border(3.dp, Bg.White, androidx.compose.foundation.shape.CircleShape)
                .pressable(onMic),
            contentAlignment = Alignment.Center,
        ) { BgIcon("mic", Bg.White, 28.dp, 1.9f) }
    }
}

/** The dark segmented toggle from the reference (black track, white sliding pill). */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, fill: Boolean = false) {
    // primary-coloured track with a white selected pill: readable in every style (light and dark)
    Row(modifier.background(Bg.Accent, RoundedCornerShape(18.dp)).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                (if (fill) Modifier.weight(1f) else Modifier).background(if (on) Color.White else Color.Transparent, RoundedCornerShape(14.dp)).pressable({ onSelect(i) }).padding(horizontal = 18.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = if (on) Bg.AccentDeep else Color.White) }
        }
    }
}

/** Sliding switch: dark track when on, white knob. */
@Composable
fun Switch(on: Boolean, onToggle: () -> Unit, dark: Boolean = true, onColor: Color? = null) {
    val x by animateFloatAsState(if (on) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "sw")
    Box(
        Modifier.width(52.dp).height(30.dp)
            .background(if (on) (onColor ?: if (dark) Bg.Accent else Color.White.copy(alpha = 0.25f)) else Bg.ToggleOff, RoundedCornerShape(15.dp))
            .pressable(onToggle, Role.Switch).padding(3.dp),
    ) {
        Box(Modifier.graphicsLayer { translationX = x * 22.dp.toPx() }.size(24.dp).background(Bg.White, RoundedCornerShape(12.dp)))
    }
}

/** Primary fill for buttons and icon discs. Name kept from the blush design; now near-black like [Bg.ButtonBrush]. */
val MaroonGradient: Brush = Bg.ButtonBrush

/** Money-green fill: the mic and good news. */
/**
 * The Money Brain's face: a glowing orange orb (the "AI orb" seen in the most-saved 21st.dev / Dribbble AI designs),
 * lit from the top-left. Used for the mic everywhere. Only orange shades, so it stays within the two colours.
 */
val AccentGradient: Brush = object : androidx.compose.ui.graphics.ShaderBrush() {
    // the AI orb: blurple body with a money-green glow, lit from the top-left (the "magic" of the three colours)
    override fun createShader(size: androidx.compose.ui.geometry.Size): androidx.compose.ui.graphics.Shader =
        androidx.compose.ui.graphics.RadialGradientShader(
            center = androidx.compose.ui.geometry.Offset(size.width * 0.32f, size.height * 0.28f),
            radius = size.maxDimension * 0.8f,
            colors = Bg.p.orb,
            colorStops = listOf(0f, 0.28f, 0.66f, 1f),
        )
}


/** Slider handle: a white disc with an indigo ring (Material's default thin bar looked like a black line). */
@Composable
fun RoundThumb(enabled: Boolean = true) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(26.dp).shadow(4.dp, androidx.compose.foundation.shape.CircleShape)
            .background(Bg.White, androidx.compose.foundation.shape.CircleShape)
            .border(4.dp, if (enabled) Bg.Accent else Bg.ToggleOff, androidx.compose.foundation.shape.CircleShape)
    )
}
