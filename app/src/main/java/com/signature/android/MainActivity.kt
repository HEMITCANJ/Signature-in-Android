package com.signature.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = PreferencesRepository(applicationContext)
        setContent {
            val prefsState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(repository.read()) }
            var splash by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) { delay(650); splash = false }
            SignatureTheme(prefsState.value) {
                Box(Modifier.fillMaxSize()) {
                    Surface(Modifier.fillMaxSize()) {
                        SignatureApp(applicationContext, prefsState.value) { prefsState.value = repository.read() }
                    }
                    AnimatedVisibility(visible = splash, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(128.dp)) {
                                    drawRoundRect(Color(0xFF6750A4), cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx()))
                                    val path = Path().apply { moveTo(size.width*.28f, size.height*.5f); lineTo(size.width*.42f, size.height*.64f); lineTo(size.width*.73f, size.height*.34f) }
                                    drawPath(path, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
