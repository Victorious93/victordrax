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
import com.victorious.victordrax.data.HostAddressResolver
import com.victorious.victordrax.data.ScopeAddressWarning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Re-checks a hostname at run launch. Resolves it off the main thread (IPv4 and IPv6) and, when an
 * address sits outside the engagement's IP/CIDR scope, asks the operator to confirm. Confirm
 * continues the run. Cancel leaves it unstarted. This does not silently block.
 */
class HostScopeConfirmState(private val scope: CoroutineScope) {
    var message by mutableStateOf<String?>(null)
        private set
    private var proceed: ((List<String>) -> Unit)? = null
    private var pendingOutside: List<String> = emptyList()

    /** Continue with no extra data when the address is in range, or after the operator confirms. */
    fun gate(target: String, scopeEntries: List<String>, action: () -> Unit) {
        gateConfirmed(target, scopeEntries) { action() }
    }

    /**
     * Same check. [action] receives the canonical addresses that were outside scope and confirmed,
     * or an empty list when nothing was outside.
     */
    fun gateConfirmed(target: String, scopeEntries: List<String>, action: (List<String>) -> Unit) {
        if (target.isBlank()) {
            action(emptyList())
            return
        }
        scope.launch {
            val assessed = withContext(Dispatchers.IO) {
                ScopeAddressWarning.assess(target, scopeEntries, HostAddressResolver::resolve)
            }
            if (assessed == null) action(emptyList())
            else {
                pendingOutside = assessed.outside
                proceed = action
                message = assessed.message
            }
        }
    }

    fun confirm() {
        val action = proceed
        val outside = pendingOutside
        message = null
        proceed = null
        pendingOutside = emptyList()
        action?.invoke(outside)
    }

    fun dismiss() {
        message = null
        proceed = null
        pendingOutside = emptyList()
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
