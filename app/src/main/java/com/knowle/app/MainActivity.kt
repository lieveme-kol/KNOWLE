package com.knowle.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.knowle.app.ui.KnowleApp
import com.knowle.app.ui.KnowleTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app: KnowleApplication get() = application as KnowleApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val palette by app.preferences.themePalette.collectAsState(initial = 0)
            KnowleTheme(paletteIndex = palette) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    KnowleApp(onPaletteChange = {
                        lifecycleScope.launch {
                            app.preferences.setThemePalette((palette + 1) % 3)
                        }
                    })
                }
            }
        }
    }
}
