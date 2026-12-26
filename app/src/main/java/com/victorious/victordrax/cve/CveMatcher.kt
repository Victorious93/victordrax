package com.victorious.victordrax.cve

import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.scan.ScanRow

/**
 * Matches findings and Nmap service/version strings against an offline [CveCatalog.Loaded].
 * Pure; unit tested. Does not contact the network.
 */
object CveMatcher {
    private val CVE_IN_TEXT = Regex("""CVE-\d{4}-\d{4,}""", RegexOption.IGNORE_CASE)

    fun extractCveIds(text: String): List<String> =
        CVE_IN_TEXT.findAll(text).map { it.value.uppercase() }.distinct().toList()

    fun matchText(catalog: CveCatalog.Loaded, text: String): List<CveMatch> {
        if (text.isBlank()) return emptyList()
        val hits = LinkedHashMap<String, CveMatch>()
        extractCveIds(text).forEach { id ->
            catalog.byId(id)?.let { hits[it.id] = CveMatch(it, CveMatchReason.CVE_ID, id) }
        }
        catalog.entries.forEach { entry ->
            if (entry.id in hits) return@forEach
            val alias = productHit(text, entry) ?: return@forEach
            val version = CveVersion.findVersion(text, entry.aliases + entry.product)
            if (version != null && entry.versionRanges.isNotEmpty()) {
                if (CveVersion.matchesAny(version, entry.versionRanges)) {
                    hits[entry.id] = CveMatch(entry, CveMatchReason.PRODUCT_VERSION, "$alias $version")
                }
            } else {
                hits[entry.id] = CveMatch(entry, CveMatchReason.PRODUCT, alias)
            }
        }
        if (hits.isEmpty()) {
            catalog.entries.forEach { entry ->
                val kw = entry.keywords.firstOrNull { containsPhrase(text, it) } ?: return@forEach
                hits[entry.id] = CveMatch(entry, CveMatchReason.KEYWORD, kw)
            }
        }
        return hits.values.sortedWith(compareByDescending<CveMatch> { severityRank(it.entry.severity) }.thenBy { it.entry.id })
    }

    fun matchFinding(catalog: CveCatalog.Loaded, finding: Finding): List<CveMatch> =
        matchText(catalog, findingBlob(finding))

    fun matchService(catalog: CveCatalog.Loaded, service: String, product: String, version: String): List<CveMatch> =
        matchText(catalog, listOf(service, product, version).filter { it.isNotBlank() }.joinToString(" "))

    fun matchScanRow(catalog: CveCatalog.Loaded, row: ScanRow): List<CveMatch> =
        matchService(catalog, row.service, row.product, row.version)

    fun findingBlob(f: Finding): String =
        listOf(f.title, f.description, f.evidence, f.remediation, f.target, f.tags).joinToString("\n")

    fun insertRemediation(existing: String, entry: CveEntry): String {
        val block = buildString {
            append(entry.id).append(": ").append(entry.title).append('\n')
            append(entry.remediationText())
        }
        if (existing.contains(entry.id, true) && existing.contains(entry.remediation.first(), true)) return existing
        return if (existing.isBlank()) block else existing.trimEnd() + "\n\n" + block
    }

    private fun productHit(text: String, entry: CveEntry): String? {
        val names = (listOf(entry.product) + entry.aliases).filter { it.length >= 3 }
        return names.firstOrNull { containsPhrase(text, it) }
    }

    /** Whole-token match so a short alias such as `dns` does not hit `dnsmasq`. */
    internal fun containsPhrase(text: String, phrase: String): Boolean {
        val p = phrase.trim()
        if (p.length < 3) return false
        val re = Regex("(?i)(?<![A-Za-z0-9_])${Regex.escape(p)}(?![A-Za-z0-9_])")
        return re.containsMatchIn(text)
    }

    private fun severityRank(label: String): Int = when (label.lowercase()) {
        "critical" -> 5
        "high" -> 4
        "medium" -> 3
        "low" -> 2
        else -> 1
    }
}
