package com.kodex.agent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kodex.agent.ui.KodexRoot
import com.kodex.agent.ui.theme.KodexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: KodexViewModel = viewModel(
                factory = KodexViewModel.factory(application)
            )
            val state by viewModel.uiState.collectAsState()
            KodexTheme(themeMode = state.settings.themeMode) {
                KodexRoot(viewModel)
            }
        }
    }
}
