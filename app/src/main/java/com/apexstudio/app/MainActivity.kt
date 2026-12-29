package com.apexstudio.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.apexstudio.app.ui.ApexRoot
import com.apexstudio.app.ui.theme.ApexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    val showStudio = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
if (showStudio.value) { com.apexstudio.app.studio.ui.ApexStudioPrototypeScreen() } else { ApexRoot() }
androidx.compose.material3.Button(onClick = { showStudio.value = !showStudio.value }, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd)) { androidx.compose.material3.Text(if (showStudio.value) "Editor" else "Studio") }
}
                }
            }
        }
    }
}
