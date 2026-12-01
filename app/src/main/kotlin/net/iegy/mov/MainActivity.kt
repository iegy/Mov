package net.iegy.mov

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import net.iegy.mov.ui.HomeScreen
import net.iegy.mov.ui.MovTheme
import net.iegy.mov.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MovViewModel = viewModel()
            var settings by rememberSaveable { mutableStateOf(false) }
            MovTheme(vm.theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (settings || !vm.hasToken) SettingsScreen(vm, canClose = vm.hasToken) { settings = false }
                    else HomeScreen(vm) { settings = true }
                }
            }
        }
    }
}
