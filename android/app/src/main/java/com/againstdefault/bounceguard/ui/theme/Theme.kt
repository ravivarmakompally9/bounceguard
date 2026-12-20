package com.againstdefault.bounceguard.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.R

/** One colour style of the app. Every token in [Bg] is derived from these, so switching the style re-colours every screen. */
data class Palette(
    val id: String, val dark: Boolean,
    val page: Color, val surface: Color, val ink: Color, val muted: Color, val soft: Color, val line: Color, val tint: Color,
    val primary: Color, val primaryDeep: Color, val primarySoft: Color,
    val money: Color, val moneySoft: Color, val moneyInk: Color,
    val warn: Color, val warnSoft: Color, val warnInk: Color,
    /** Full-bleed header / hero gradient (white text sits on it). */
    val heroA: Color, val heroB: Color, val heroC: Color,
    /** The AI orb: highlight, body, rim. */
    val orb: List<Color>,
)

/**
 * Three famous fintech directions (20 Dec 11:40; user: "first impression", not "low colours"):
 * EMERALD = Groww-style green + blue, VIOLET = PhonePe / Fi-style deep purple, DARK = Revolut / Robinhood-style night with one bright accent.
 */
object Palettes {
    val EMERALD = Palette("emerald", false,
        page = Color(0xFFF3F8F6), surface = Color(0xFFFFFFFF), ink = Color(0xFF0F2A2E), muted = Color(0xFF5E7377), soft = Color(0xFF2F4B4F),
        line = Color(0xFFDDE9E5), tint = Color(0xFFE6F4EF),
        primary = Color(0xFF00B386), primaryDeep = Color(0xFF008F6B), primarySoft = Color(0xFFD8F5EC),
        money = Color(0xFF00B386), moneySoft = Color(0xFFD8F5EC), moneyInk = Color(0xFF007A5C),
        warn = Color(0xFFFF8A00), warnSoft = Color(0xFFFFEDD5), warnInk = Color(0xFFB45309),
        heroA = Color(0xFF00C896), heroB = Color(0xFF00A07A), heroC = Color(0xFF5367FF),
        orb = listOf(Color(0xFFE9FFF7), Color(0xFF00D09C), Color(0xFF5367FF), Color(0xFF2A3AB8)))
    val VIOLET = Palette("violet", false,
        page = Color(0xFFF6F2FD), surface = Color(0xFFFFFFFF), ink = Color(0xFF1E1035), muted = Color(0xFF6E6585), soft = Color(0xFF3D2F5A),
        line = Color(0xFFE7E0F5), tint = Color(0xFFEFE8FC),
        primary = Color(0xFF6C2BD9), primaryDeep = Color(0xFF5A1FBF), primarySoft = Color(0xFFEDE3FF),
        money = Color(0xFF12B76A), moneySoft = Color(0xFFDCFAE6), moneyInk = Color(0xFF067647),
        warn = Color(0xFFF79009), warnSoft = Color(0xFFFEF0C7), warnInk = Color(0xFFB54708),
        heroA = Color(0xFF8E44EC), heroB = Color(0xFF5F259F), heroC = Color(0xFFE5487A),
        orb = listOf(Color(0xFFFFE4F0), Color(0xFFE5487A), Color(0xFF8E44EC), Color(0xFF3E1678)))
    val DARK = Palette("dark", true,
        page = Color(0xFF0B0E17), surface = Color(0xFF161B27), ink = Color(0xFFF3F6FB), muted = Color(0xFF8D96AB), soft = Color(0xFFC4CAD8),
        line = Color(0xFF252C3C), tint = Color(0xFF1E2432),
        primary = Color(0xFF3D7BFF), primaryDeep = Color(0xFF2B63E0), primarySoft = Color(0xFF1B2A4D),
        money = Color(0xFF2EE59D), moneySoft = Color(0xFF123A2C), moneyInk = Color(0xFF2EE59D),
        warn = Color(0xFFFFB547), warnSoft = Color(0xFF3A2C12), warnInk = Color(0xFFFFB547),
        heroA = Color(0xFF2B5BFF), heroB = Color(0xFF14237A), heroC = Color(0xFF2EE59D),
        orb = listOf(Color(0xFFE0FFF2), Color(0xFF2EE59D), Color(0xFF3D7BFF), Color(0xFF102A8A)))
    val ALL = listOf(EMERALD, VIOLET, DARK)
    fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: VIOLET
}

/** Design tokens, all derived from the current [Palette] (names kept so every screen follows). */
object Bg {
    @Volatile var p: Palette = Palettes.VIOLET
    val Navy get() = p.ink; val Indigo get() = p.primary; val Coral get() = p.money; val MoneyGreen get() = p.money; val AmberC get() = p.warn
    val Ink get() = p.ink
    val Muted get() = p.muted
    val Soft get() = p.soft
    val Maroon get() = p.ink
    val Deep get() = p.ink
    val Line get() = p.line
    val CardBorder get() = p.line
    val White get() = p.surface
    val Tint get() = p.tint
    val Dark get() = p.ink
    val ToggleOff get() = p.line

    val Accent get() = p.primary
    val AccentDeep get() = p.primaryDeep
    val AccentSoft get() = p.primarySoft
    val Warm get() = p.money
    val WarmSoft get() = p.moneySoft

    val TileMint get() = p.primarySoft; val TileSky get() = p.primarySoft; val TileButter get() = p.warnSoft; val TilePeach get() = p.moneySoft

    val SafeInk get() = p.moneyInk; val SafeBg get() = p.moneySoft
    val WarnInk get() = p.warnInk; val WarnBg get() = p.warnSoft
    val ShortInk get() = p.warnInk; val ShortBg get() = p.warnSoft
    val InfoInk get() = p.soft; val InfoBg get() = p.tint

    val Green get() = p.money; val Amber get() = p.warn; val Red get() = p.warnInk

    val PageBrush get() = Brush.verticalGradient(0f to p.page, 1f to p.page)
    val HeroBrush get() = Brush.linearGradient(listOf(p.primarySoft, p.moneySoft))
    /** Saturated full-bleed header / dark hero (white text). */
    val DarkHeroBrush get() = Brush.linearGradient(listOf(p.heroA, p.heroB))
    val HeaderBrush get() = Brush.linearGradient(listOf(p.heroA, p.heroB, p.heroC))
    val MagicBrush get() = Brush.linearGradient(listOf(p.heroA, p.heroB, p.heroC))
    val ButtonBrush get() = Brush.linearGradient(listOf(p.primary, p.primaryDeep))
    val BarBrush get() = Brush.verticalGradient(listOf(p.tint, p.tint))
    val CardRadius = 22.dp
    val HeroRadius = 26.dp
    val ButtonRadius = 18.dp
    val NavBrush get() = Brush.verticalGradient(listOf(p.surface.copy(alpha = 0.97f), p.surface.copy(alpha = 0.97f)))
}

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

/** Headings: the serif is gone in the redesign; headings use Poppins too (name kept so every screen follows). */
val Playfair = FontFamily(
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

private val BgTypography = Typography(
    displaySmall = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 46.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    titleLarge = TextStyle(fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Normal, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodySmall = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    labelLarge = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    labelSmall = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.9.sp),
)

private fun bgColors() = if (Bg.p.dark) androidx.compose.material3.darkColorScheme(
    primary = Bg.Accent, onPrimary = Color.White, secondary = Bg.Accent, background = Bg.White,
    surface = Bg.White, onSurface = Bg.Ink, onBackground = Bg.Ink, outline = Bg.Line,
) else lightColorScheme(
    primary = Bg.Accent, onPrimary = Color.White, secondary = Bg.Accent, background = Bg.White,
    surface = Bg.White, onSurface = Bg.Ink, onBackground = Bg.Ink, outline = Bg.Line,
)

@Composable
fun BounceGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = bgColors(), typography = BgTypography, content = content)
}

/** The page background every screen sits on. */
@Composable
fun BgPage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Bg.PageBrush), content = content)
}
