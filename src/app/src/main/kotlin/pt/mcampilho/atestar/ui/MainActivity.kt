package pt.mcampilho.atestar.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import pt.mcampilho.atestar.AtestarApp
import pt.mcampilho.atestar.R

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as AtestarApp).container
        setContent {
            AtestarTheme {
                val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
                MainScreen(vm)
            }
        }
    }
}

@Composable
private fun MainScreen(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Text("⛽") }, label = { Text(stringResource(R.string.tab_list)) })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Text("🗺") }, label = { Text(stringResource(R.string.tab_map)) })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                    icon = { Text("⚙") }, label = { Text(stringResource(R.string.tab_settings)) })
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            0 -> ListScreen(state, vm, modifier)
            1 -> MapScreen(state, vm, modifier)
            else -> SettingsScreen(state, vm, modifier)
        }
    }
    val detail by vm.detail.collectAsStateWithLifecycle()
    detail?.let { DetailSheet(it, state, onDismiss = vm::closeDetail) }
}


