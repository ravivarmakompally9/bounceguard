package com.againstdefault.bounceguard.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/** Opens Ask with a question already filled in and asked (long-press to ask, spec 6). Provided by the app shell. */
val LocalAskAbout = staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * Long-press this element to ask the Money Brain about it (with a buzz). [question] is in the user's words and
 * language, e.g. tr("Is my {0} safe?", name). Pass the element's tap action as [onClick] instead of a second
 * clickable/pressable: it then also shrinks a little while held, like [pressable].
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.askAbout(question: String, onClick: (() -> Unit)? = null): Modifier = composed {
    val ask = LocalAskAbout.current
    val haptic = LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && onClick != null) 0.96f else 1f, tween(150), label = "askPress")
    this.scale(s).combinedClickable(
        interactionSource = src, indication = null, role = if (onClick != null) Role.Button else null,
        onLongClickLabel = question,
        onClick = { onClick?.invoke() },
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); ask(question) },
    )
}

/** Opens a screen by name from anywhere ("check_these", "accuracy", "what_if:0:0", "bounce", "plan", "fix", …). Provided by the app shell. */
val LocalOpen = staticCompositionLocalOf<(String) -> Unit> { {} }
