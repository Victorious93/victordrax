package com.victorious.victordrax.cve

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.ui.AuthorizedBanner
import com.victorious.victordrax.ui.GradientTitle
import com.victorious.victordrax.ui.Section

@Composable
fun CveLookupScreen(initialQuery: String = "") {
    val ctx = LocalContext.current
    var catalog by remember { mutableStateOf(runCatching { CveStore.merged(ctx) }.getOrNull()) }
    var query by remember { mutableStateOf(initialQuery) }
    var selected by remember { mutableStateOf<CveEntry?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val imported = remember(catalog) { CveStore.imported(ctx) != null }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        CveStore.importFromUri(ctx, uri).fold(
            onSuccess = {
                catalog = CveStore.merged(ctx)
                msg = "Imported ${it.entries.size} local advisories."
            },
            onFailure = { msg = it.message ?: "Import rejected." },
        )
    }
    val loaded = catalog
    val shown = remember(loaded, query) {
        if (loaded == null) emptyList()
        else if (query.isBlank()) loaded.entries
        else {
            val byId = CveMatcher.matchText(loaded, query)
            if (byId.isNotEmpty() && query.contains("CVE-", true)) byId.map { it.entry }
            else loaded.search(query)
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            GradientTitle("Offline CVE lookup")
            AuthorizedBanner()
            Text(
                "This catalog is bundled on the device. Lookup never contacts the network. " +
                    "You can import an extra local JSON pack; it is schema-checked and size-capped.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true, label = { Text("Search CVE ID, product, or keyword") })
            Section("Catalog") {
                Text(
                    if (loaded == null) "The bundled catalog could not be loaded."
                    else "${loaded.entries.size} advisories" + if (imported) " · imported pack active" else " · bundled only",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button({ pick.launch(arrayOf("application/json", "text/*", "*/*")) }, Modifier.padding(top = 6.dp)) {
                    Text("Import local JSON pack")
                }
                if (imported) OutlinedButton({
                    CveStore.clearImported(ctx)
                    catalog = CveStore.merged(ctx)
                    msg = "Imported pack removed."
                }) { Text("Remove imported pack") }
                msg?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
            }
        }
        selected?.let { e ->
            item {
                CveMatchCard(CveMatch(e, CveMatchReason.KEYWORD, query.ifBlank { e.id }))
                OutlinedButton({ selected = null }) { Text("Close detail") }
            }
        }
        items(shown, key = { it.id }) { e ->
            CatalogEntryCard(e) { selected = e }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
