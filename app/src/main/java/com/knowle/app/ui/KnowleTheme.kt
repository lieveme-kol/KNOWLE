package com.knowle.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CreamSage = lightColorScheme(primary=Color(0xFF526D5B), onPrimary=Color.White, primaryContainer=Color(0xFFDCE8DC), onPrimaryContainer=Color(0xFF193A28), background=Color(0xFFF6F5EE), onBackground=Color(0xFF20251F), surface=Color(0xFFFEFDF8), onSurface=Color(0xFF20251F), secondary=Color(0xFF7C8B72))
private val VanillaTerracotta = lightColorScheme(primary=Color(0xFF985B43), onPrimary=Color.White, primaryContainer=Color(0xFFF3DCCF), onPrimaryContainer=Color(0xFF3B170B), background=Color(0xFFFAF4E9), onBackground=Color(0xFF2B241F), surface=Color(0xFFFFFCF5), onSurface=Color(0xFF2B241F), secondary=Color(0xFF876B56))
private val KnowleDark = darkColorScheme(primary=Color(0xFFB6D0B8), onPrimary=Color(0xFF203829), primaryContainer=Color(0xFF385341), onPrimaryContainer=Color(0xFFD2E9D3), background=Color(0xFF171B18), onBackground=Color(0xFFE4E9E1), surface=Color(0xFF202621), onSurface=Color(0xFFE4E9E1), secondary=Color(0xFFC5CDB8))

@Composable
fun KnowleTheme(paletteIndex: Int = 0, content: @Composable () -> Unit) {
    val scheme = when (paletteIndex) { 1 -> VanillaTerracotta; 2 -> KnowleDark; else -> CreamSage }
    MaterialTheme(colorScheme = scheme, content = content)
}
