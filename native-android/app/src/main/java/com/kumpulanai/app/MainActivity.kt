package com.kumpulanai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.kumpulanai.app.ui.KumpulanAiApp
import com.kumpulanai.app.ui.KumpulanAiTheme
import com.kumpulanai.app.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KumpulanAiTheme(darkTheme = viewModel.darkMode) {
                KumpulanAiApp(vm = viewModel)
            }
        }
    }
}
