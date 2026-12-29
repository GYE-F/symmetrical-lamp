package com.moneytrack.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Black = Color(0xFF101010)
val Panel = Color(0xFF1B1B1B)
val PanelLight = Color(0xFF2A2A2A)
val Gold = Color(0xFFD6B46A)
val Muted = Color(0xFFAAA39A)
val IncomeGreen = Color(0xFF72C79A)
val ExpenseRed = Color(0xFFE28A7A)

private val MoneyColorScheme = darkColorScheme(
    primary = Gold,
    onPrimary = Black,
    secondary = Gold,
    onSecondary = Black,
    background = Black,
    onBackground = Color.White,
    surface = Panel,
    onSurface = Color.White,
    surfaceVariant = PanelLight,
    onSurfaceVariant = Muted,
    outline = Color(0xFF4A4A4A),
    error = ExpenseRed,
    onError = Black
)

@Composable
fun MoneyTrackTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MoneyColorScheme,
        content = content
    )
}
