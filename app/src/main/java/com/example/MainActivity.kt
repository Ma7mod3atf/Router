package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.RouterLinkApp
import com.example.ui.theme.RouterLinkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val darkTheme by vm.darkTheme.collectAsStateWithLifecycle()
            RouterLinkTheme(darkTheme = darkTheme) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    RouterLinkApp(
                        viewModel = vm,
                        useRail = maxWidth >= 600.dp
                    )
                }
            }
        }
    }
}
