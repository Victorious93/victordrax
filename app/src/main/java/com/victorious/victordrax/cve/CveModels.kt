package com.victorious.victordrax.cve

import kotlinx.serialization.Serializable

/** One inclusive/exclusive version window. Empty bounds mean unbounded on that side. */
@Serializable
data class CveVersionRange(
    val minInclusive: String? = null,
    val maxInclusive: String? = null,
    val maxExclusive: String? = null,
)

/**
 * One offline advisory. [kind] is `cve` (id must be a real CVE-YYYY-NNNN form) or `advisory`
 * (configuration guidance that is not a CVE). CVSS is omitted for advisories.
 */
@Serializable
data class CveEntry(
    val id: String,
    val kind: String,
    val title: String,
    val severity: String,
    val cvss: Double? = null,
    val cvssVector: String = "",
    val cvssSource: String = "",
    val product: String,
    val aliases: List<String> = emptyList(),
    val affected: String,
    val versionRanges: List<CveVersionRange> = emptyList(),
    val summary: String,
    val remediation: List<String>,
    val keywords: List<String> = emptyList(),
) {
    val isCve: Boolean get() = kind.equals("cve", true)
    fun remediationText(): String = remediation.joinToString("\n") { "• $it" }
    fun searchBlob(): String = buildString {
        append(id).append(' ').append(title).append(' ').append(product).append(' ')
        append(aliases.joinToString(" ")).append(' ').append(affected).append(' ')
        append(summary).append(' ').append(keywords.joinToString(" ")).append(' ')
        append(remediation.joinToString(" "))
    }
}

@Serializable
data class CveCatalogFile(
    val schemaVersion: Int,
    val source: String = "",
    val entries: List<CveEntry>,
)

/** Why a finding or service string matched an advisory. */
enum class CveMatchReason { CVE_ID, PRODUCT_VERSION, PRODUCT, KEYWORD }

data class CveMatch(
    val entry: CveEntry,
    val reason: CveMatchReason,
    val evidence: String,
)
