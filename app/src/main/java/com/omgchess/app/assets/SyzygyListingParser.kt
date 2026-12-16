package com.omgchess.app.assets

data class SyzygyRemoteFile(
    val name: String,
    val url: String,
    val expectedSizeBytes: Long
)

object SyzygyListingParser {

    private val ROW_REGEX = Regex(
        """<a\s+href="([^"]+\.(?:rtbw|rtbz))">[^<]+</a>\s+\S+\s+\S+\s+(\d+)""",
        RegexOption.IGNORE_CASE
    )

    private val HREF_FALLBACK_REGEX = Regex(
        """href="([^"]+\.(?:rtbw|rtbz))"""",
        RegexOption.IGNORE_CASE
    )

    fun parseDirectoryHtml(baseUrl: String, html: String): List<SyzygyRemoteFile> {
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val seen = LinkedHashMap<String, SyzygyRemoteFile>()

        for (match in ROW_REGEX.findAll(html)) {
            val href = match.groupValues[1].substringAfterLast('/')
            val size = match.groupValues[2].toLongOrNull() ?: -1L
            if (href.isNotEmpty() && !href.contains("..")) {
                seen[href] = SyzygyRemoteFile(
                    name = href,
                    url = normalizedBase + href,
                    expectedSizeBytes = size
                )
            }
        }

        if (seen.isEmpty()) {
            for (match in HREF_FALLBACK_REGEX.findAll(html)) {
                val href = match.groupValues[1].substringAfterLast('/')
                if (href.isNotEmpty() && !href.contains("..")) {
                    seen[href] = SyzygyRemoteFile(
                        name = href,
                        url = normalizedBase + href,
                        expectedSizeBytes = -1L
                    )
                }
            }
        }

        return seen.values.toList()
    }

    fun parseSha256Manifest(text: String): Map<String, String> {
        val result = HashMap<String, String>(512)
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && parts[0].length == 64) {
                val fileName = parts[1].trimStart('*').substringAfterLast('/')
                result[fileName] = parts[0].lowercase()
            }
        }
        return result
    }
}
