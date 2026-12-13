package com.victorious.victordrax.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.victorious.victordrax.data.Inet4Resolver
import com.victorious.victordrax.data.ScopeAddressWarning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Resolves a hostname target off the main thread and, when an address sits outside the
 * engagement's IP/CIDR scope, asks the operator to confirm. Confirm continues the scan.
 */
class HostScopeConfirmState(private val scope: CoroutineScope) {
    var message by mutableStateOf<String?>(null)
        private set
    private var proceed: (() -> Unit)? = null

    fun gate(target: String, scopeEntries: List<String>, action: () -> Unit) {
        if (target.isBlank()) {
            action()
            return
        }
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                ScopeAddressWarning.warnForTarget(target, scopeEntries, Inet4Resolver::resolve)
            }
            if (msg == null) action()
            else {
                proceed = action
                message = msg
            }
        }
    }

    fun confirm() {
        val action = proceed
        message = null
        proceed = null
        action?.invoke()
    }

    fun dismiss() {
        message = null
        proceed = null
    }
}

@Composable
fun rememberHostScopeConfirm(): HostScopeConfirmState {
    val scope = rememberCoroutineScope()
    return remember { HostScopeConfirmState(scope) }
}

@Composable
fun HostScopeConfirmDialog(state: HostScopeConfirmState) {
    val msg = state.message ?: return
    AlertDialog(
        onDismissRequest = { state.dismiss() },
        icon = { Icon(Icons.Default.Warning, contentDescription = null) },
        title = { Text("Resolved address outside IP scope") },
        text = { Text(msg) },
        confirmButton = { TextButton(onClick = { state.confirm() }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { state.dismiss() }) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
