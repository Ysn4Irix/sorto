package com.sorto.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object SortoRadii {
    val None = 0.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val BentoTile = 24.dp
    val Hero = 28.dp
}

val SortoShapes = Shapes(
    extraSmall = RoundedCornerShape(SortoRadii.Sm),
    small = RoundedCornerShape(SortoRadii.Md),
    medium = RoundedCornerShape(SortoRadii.Lg),
    large = RoundedCornerShape(SortoRadii.Xl),
    extraLarge = RoundedCornerShape(SortoRadii.Hero),
)
