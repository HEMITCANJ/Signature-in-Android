package com.signature.android

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

@Composable
fun SignatureTheme(content: @Composable () -> Unit) {
    SignatureTheme(UserPreferences(), content)
}

@Composable
fun SignatureTheme(preferences: UserPreferences, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        preferences.dynamicColor && Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        preferences.dynamicColor && Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> customDark(preferences.seedColor)
        else -> customLight(preferences.seedColor)
    }
    MaterialTheme(colorScheme = colors, content = content)
}

private fun customLight(seed: Long) = lightColorScheme(primary = Color(seed), onPrimary = Color.White, secondary = Color(seed).copy(alpha = .78f), tertiary = Color(seed).copy(alpha = .62f))
private fun customDark(seed: Long) = darkColorScheme(primary = Color(seed).copy(alpha = .88f), onPrimary = Color(0xFF1C1B1F), secondary = Color(seed).copy(alpha = .72f), tertiary = Color(seed).copy(alpha = .58f))
