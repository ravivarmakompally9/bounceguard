package com.againstdefault.bounceguard.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A picture from the bundled unDraw illustrations (free licence, no credit needed; recoloured to the money-green accent and
 * converted to vector drawables `ill_*`). Decorative, so screen readers skip it.
 */
@Composable
fun Illustration(@DrawableRes res: Int, height: Dp = 170.dp, modifier: Modifier = Modifier.fillMaxWidth()) =
    Image(painterResource(res), contentDescription = null, modifier = modifier.height(height), contentScale = ContentScale.Fit)
