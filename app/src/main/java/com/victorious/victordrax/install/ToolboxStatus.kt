package com.victorious.victordrax.install

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.victorious.victordrax.ui.LinkButton

@Composable
fun ToolboxStatus(report: PortableCore.Report, victorSuiteInstalled: Boolean) {
    PortableCore.describe(report, victorSuiteInstalled).forEach { line ->
        Text(line, style = MaterialTheme.typography.bodySmall)
    }
    LinkButton("Optional Magisk BusyBox (osm0sis)", PortableCore.MAGISK_BUSYBOX)
}
