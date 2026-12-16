package com.omgchess.app.assets

import org.junit.Assert.assertEquals
import org.junit.Test

class SyzygyListingParserTest {

    @Test
    fun parsesNginxDirectoryAndSha256Manifest() {
        val html = """
            <html><body><pre>
            <a href="../">../</a>
            <a href="KPvK.rtbw">KPvK.rtbw</a>   25-Apr-2018 07:03   346
            <a href="KQRvKR.rtbw">KQRvKR.rtbw</a>   25-Apr-2018 07:03   1245678
            </pre></body></html>
        """.trimIndent()

        val files = SyzygyListingParser.parseDirectoryHtml("https://tablebase.lichess.ovh/tables/standard/3-4-5-wdl/", html)
        assertEquals(2, files.size)
        assertEquals("KPvK.rtbw", files[0].name)
        assertEquals("https://tablebase.lichess.ovh/tables/standard/3-4-5-wdl/KPvK.rtbw", files[0].url)
        assertEquals(346L, files[0].expectedSizeBytes)
        assertEquals(1245678L, files[1].expectedSizeBytes)

        val manifest = """
            02fd2bdcd92821c869458f019f63524def1c9e7a2862ca8d2b16dc7712b16183  KPvK.rtbw
            ad01af2076183c90ccee662ca6c5d74da3222ff1fee47c01b5d4e56ed01938de  KPvK.rtbz
        """.trimIndent()
        val hashes = SyzygyListingParser.parseSha256Manifest(manifest)
        assertEquals("02fd2bdcd92821c869458f019f63524def1c9e7a2862ca8d2b16dc7712b16183", hashes["KPvK.rtbw"])
        assertEquals("ad01af2076183c90ccee662ca6c5d74da3222ff1fee47c01b5d4e56ed01938de", hashes["KPvK.rtbz"])
    }
}
