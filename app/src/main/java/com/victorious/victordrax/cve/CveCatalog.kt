package com.victorious.victordrax.cve

import com.victorious.victordrax.report.Cvss
import com.victorious.victordrax.report.Severity
import kotlinx.serialization.json.Json

/**
 * Offline CVE / advisory catalog. Parsing and validation are pure so unit tests can load the
 * bundled asset and reject a malformed imported pack without Android APIs.
 */
object CveCatalog {
    const val SCHEMA_VERSION = 1
    const val MAX_IMPORT_BYTES = 1_048_576
    const val MAX_ENTRIES = 1_500
    const val ASSET_PATH = "cve/catalog.json"

    private val json = Json { ignoreUnknownKeys = false; isLenient = false }
    private val CVE_ID = Regex("""^CVE-\d{4}-\d{4,}$""")
    private val ADV_ID = Regex("""^ADV-[A-Z0-9-]{3,40}$""")
    private val SEVERITIES = setOf("Critical", "High", "Medium", "Low", "Info")

    data class Loaded(val source: String, val entries: List<CveEntry>) {
        fun byId(id: String): CveEntry? = entries.firstOrNull { it.id.equals(id, true) }
        fun search(query: String): List<CveEntry> {
            val q = query.trim()
            if (q.isEmpty()) return entries
            return entries.filter { it.searchBlob().contains(q, true) || it.id.equals(q, true) }
        }
    }

    class InvalidCatalog(message: String) : IllegalArgumentException(message)

    fun parse(text: String, imported: Boolean = false): Loaded {
        if (text.length > MAX_IMPORT_BYTES) throw InvalidCatalog("Catalog is larger than the 1 MiB size cap.")
        val file = try {
            json.decodeFromString(CveCatalogFile.serializer(), text)
        } catch (e: Exception) {
            throw InvalidCatalog("Catalog JSON is malformed: ${e.message ?: "parse error"}")
        }
        return validate(file, imported)
    }

    fun validate(file: CveCatalogFile, imported: Boolean = false): Loaded {
        if (file.schemaVersion != SCHEMA_VERSION) {
            throw InvalidCatalog("Unsupported catalog schemaVersion ${file.schemaVersion}.")
        }
        if (file.entries.isEmpty()) throw InvalidCatalog("Catalog has no entries.")
        if (file.entries.size > MAX_ENTRIES) throw InvalidCatalog("Catalog has more than $MAX_ENTRIES entries.")
        val seen = HashSet<String>()
        file.entries.forEachIndexed { i, e -> validateEntry(e, i, seen, imported) }
        return Loaded(file.source, file.entries)
    }

    fun merge(bundled: Loaded, imported: Loaded?): Loaded {
        if (imported == null) return bundled
        val byId = LinkedHashMap<String, CveEntry>()
        bundled.entries.forEach { byId[it.id.uppercase()] = it }
        imported.entries.forEach { byId[it.id.uppercase()] = it }
        return Loaded(
            source = listOf(bundled.source, imported.source).filter { it.isNotBlank() }.joinToString(" + "),
            entries = byId.values.toList(),
        )
    }

    private fun validateEntry(e: CveEntry, index: Int, seen: MutableSet<String>, imported: Boolean) {
        val where = "entry[$index] ${e.id.ifBlank { "(blank id)" }}"
        if (e.id.isBlank()) throw InvalidCatalog("$where: id is required.")
        val idKey = e.id.uppercase()
        if (!seen.add(idKey)) throw InvalidCatalog("$where: duplicate id.")
        when (e.kind.lowercase()) {
            "cve" -> if (!CVE_ID.matches(e.id)) throw InvalidCatalog("$where: CVE id is malformed.")
            "advisory" -> if (!ADV_ID.matches(e.id)) throw InvalidCatalog("$where: advisory id must look like ADV-NAME.")
            else -> throw InvalidCatalog("$where: kind must be cve or advisory.")
        }
        if (e.title.isBlank() || e.product.isBlank() || e.affected.isBlank() || e.summary.isBlank()) {
            throw InvalidCatalog("$where: title, product, affected and summary are required.")
        }
        if (e.severity !in SEVERITIES) throw InvalidCatalog("$where: severity must be Critical, High, Medium, Low or Info.")
        if (e.remediation.isEmpty() || e.remediation.any { it.isBlank() }) {
            throw InvalidCatalog("$where: at least one remediation step is required.")
        }
        if (e.isCve) {
            val score = e.cvss ?: throw InvalidCatalog("$where: CVE entries need a CVSS score.")
            if (score < 0.0 || score > 10.0) throw InvalidCatalog("$where: CVSS must be between 0.0 and 10.0.")
            val expected = Severity.fromScore(score).label
            if (!e.severity.equals(expected, true)) {
                throw InvalidCatalog("$where: severity ${e.severity} does not match CVSS $score ($expected).")
            }
            if (e.cvssVector.isNotBlank() && Cvss.parseVector(e.cvssVector) == null) {
                throw InvalidCatalog("$where: CVSS vector is malformed.")
            }
        } else if (e.cvss != null) {
            throw InvalidCatalog("$where: configuration advisories must not invent a CVSS score.")
        }
        if (looksLikeExploit(e)) throw InvalidCatalog("$where: catalog text must stay defensive.")
        if (imported && e.isCve && e.cvssSource.isBlank()) {
            throw InvalidCatalog("$where: imported CVE entries must name a CVSS source.")
        }
        e.versionRanges.forEach { r ->
            listOfNotNull(r.minInclusive, r.maxInclusive, r.maxExclusive).forEach { v ->
                if (CveVersion.parse(v) == null) throw InvalidCatalog("$where: version bound '$v' is malformed.")
            }
        }
    }

    private fun looksLikeExploit(e: CveEntry): Boolean {
        val blob = (e.summary + " " + e.remediation.joinToString(" ")).lowercase()
        return EXPLOIT_MARKERS.any { it in blob }
    }

    private val EXPLOIT_MARKERS = listOf(
        "msfvenom", "exploit/", "meterpreter", "/bin/sh -c", "payload =",
    )
}
