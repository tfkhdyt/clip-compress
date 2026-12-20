package dev.hidayat.clipcompress

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.hidayat.clipcompress.ui.ClipCompressRoot
import dev.hidayat.clipcompress.ui.theme.ClipCompressTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClipCompressTheme {
                ClipCompressRoot()
            }
        }
    }
}
