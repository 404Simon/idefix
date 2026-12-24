package dev.idefix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.idefix.app.ui.AppViewModel
import dev.idefix.app.ui.IdefixApp
import dev.idefix.app.ui.theme.IdefixTheme
import dev.idefix.app.ui.theme.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = (application as IdefixApplication).container
        setContent {
            val viewModel = viewModel { AppViewModel(app) }
            val state by viewModel.state.collectAsStateWithLifecycle()
            val dark = state.settings.theme.isDark()
            LaunchedEffect(dark) {
                val transparent = Color.Transparent.toArgb()
                val bars = SystemBarStyle.auto(transparent, transparent) { dark }
                enableEdgeToEdge(bars, bars)
            }
            IdefixTheme(dark) { IdefixApp(app, state, viewModel) }
        }
    }
}
