package io.github.ygpatch.mocklocation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.ygpatch.mocklocation.ui.MainScreen
import io.github.ygpatch.mocklocation.ui.theme.MockLocationTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MockLocationTheme {
                MainScreen()
            }
        }
    }
}
