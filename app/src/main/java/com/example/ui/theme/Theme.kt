package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IronboundDarkScheme = darkColorScheme(
    primary = TorchAmber,
    onPrimary = CryptVoid,
    primaryContainer = TorchAmberDim,
    onPrimaryContainer = ParchmentBone,
    secondary = BalanceGold,
    onSecondary = CryptVoid,
    secondaryContainer = IronElevated,
    onSecondaryContainer = ParchmentBone,
    tertiary = RaritySuperior,
    onTertiary = CryptVoid,
    background = CryptVoid,
    onBackground = ParchmentBone,
    surface = DeepSlate,
    onSurface = ParchmentBone,
    surfaceVariant = IronSurface,
    onSurfaceVariant = MutedAsh,
    surfaceContainer = IronSurface,
    surfaceContainerHigh = IronElevated,
    outline = IronBorder,
    outlineVariant = StoneMid,
    error = DriedBloodBright,
    onError = ParchmentBone,
    errorContainer = DriedBloodDark,
    onErrorContainer = ParchmentBone
)

private val IronboundShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun IronboundTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IronboundDarkScheme,
        typography = IronboundTypography,
        shapes = IronboundShapes,
        content = content
    )
}
