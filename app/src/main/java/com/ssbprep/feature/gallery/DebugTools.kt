package com.ssbprep.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.designsystem.component.AppCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DebugToolsViewModel @Inject constructor(private val prefs: AppPrefs) : ViewModel() {
    val fast = prefs.settings.map { it.fastTimers }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    fun setFast(on: Boolean) = viewModelScope.launch { prefs.setFastTimers(on) }
}

/** Debug-only QA switches (the gallery is only reachable in debug builds). */
@Composable
fun DebugTools(vm: DebugToolsViewModel = hiltViewModel()) {
    val fast by vm.fast.collectAsStateWithLifecycle()
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Fast timers (100×)", style = MaterialTheme.typography.titleSmall)
                Text("Debug builds only — for testing the full dossier quickly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = fast, onCheckedChange = vm::setFast)
        }
    }
}
