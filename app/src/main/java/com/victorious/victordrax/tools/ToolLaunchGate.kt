package com.victorious.victordrax.tools

import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement

/**
 * Gate for opening a tool from its detail page. The full authorization record is required:
 * who, date, signed document, and an end date that is still ahead. There is no override.
 */
object ToolLaunchGate {
    fun denial(engagement: Engagement?, now: Long = System.currentTimeMillis()): String? = when {
        engagement == null -> "No active engagement is selected."
        else -> Authorization.denial(
            engagement,
            "Active engagement \"${engagement.name}\" has no complete authorization record (who, date, document).",
            now,
        )
    }
}
