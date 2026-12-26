package com.signature.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = PreferencesRepository(applicationContext)
        setContent {
            val prefsState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(repository.read()) }
            SignatureTheme(prefsState.value) {
                Surface {
                    SignatureApp(applicationContext, prefsState.value) { prefsState.value = repository.read() }
                }
            }
        }
    }
}
