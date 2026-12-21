package com.knowle.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.knowle.app.ui.KnowleApp
import com.knowle.app.ui.KnowleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var paletteIndex by rememberSaveable { mutableIntStateOf(0) }
            KnowleTheme(paletteIndex = paletteIndex) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    KnowleApp(onPaletteChange = { paletteIndex = (paletteIndex + 1) % 3 })
                }
            }
        }
    }
}
