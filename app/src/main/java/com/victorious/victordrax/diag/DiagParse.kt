package com.victorious.victordrax.diag

import com.victorious.victordrax.data.Validation

/** Pull a version or a path out of diagnostic command output. Raw output is not kept. */
object DiagParse {
    private val NMAP_VERSION = Regex("""Nmap version ([0-9][0-9A-Za-z._+-]{0,31})""")
    private val TOKEN = Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,39}")
    private val MODULE_ID = Regex("[a-z0-9][a-z0-9._-]{0,31}")

    data class ModuleProp(val id: String?, val version: String?)

    /** A tool path we are willing to print: safe, and not a home directory. */
    fun toolPath(path: String): Boolean {
        if (!Validation.isSafePath(path)) return false
        if (path.startsWith("/home/") || path.startsWith("/Users/")) return false
        return true
    }

    /** First absolute tool path. Other lines, and home-directory paths, are dropped. */
    fun whichPath(out: String): String? =
        out.lineSequence().map { it.trim() }.firstOrNull { toolPath(it) }

    /** The `Nmap version X` token, or null. The rest of the line (URLs, extra text) is ignored. */
    fun nmapVersion(out: String): String? = NMAP_VERSION.find(out)?.groupValues?.getOrNull(1)

    /**
     * Read `id` and `version` from a module.prop. Other keys are ignored, including anything
     * that is not a short token.
     */
    fun moduleProp(text: String): ModuleProp {
        val map = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            val key = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            if (key.isNotEmpty() && key !in map) map[key] = value
        }
        val id = map["id"]?.takeIf { MODULE_ID.matches(it) }
        val version = map["version"]?.takeIf { TOKEN.matches(it) }
        return ModuleProp(id, version)
    }

    fun fileExists(code: Int): Boolean = code == 0
}
