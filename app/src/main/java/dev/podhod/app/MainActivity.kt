package dev.podhod.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.podhod.app.ui.PodhodRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bar icon colors follow the app theme once it is known (see PodhodRoot).
        enableEdgeToEdge()
        setContent { PodhodRoot() }
    }
}
