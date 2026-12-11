package dev.podhod.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {

    /** Trimmed shape of a real `releases/latest` answer, with fields the app does not read. */
    private val releaseJson = """
        {
          "url": "https://api.github.com/repos/KenseiTheOne/podhod/releases/1",
          "html_url": "https://github.com/KenseiTheOne/podhod/releases/tag/v0.2.0",
          "id": 1,
          "tag_name": "v0.2.0",
          "name": "Подход 0.2.0",
          "draft": false,
          "prerelease": false,
          "published_at": "2026-12-10T10:00:00Z",
          "author": { "login": "someone", "id": 7 },
          "assets": [
            {
              "id": 11,
              "name": "podhod-0.2.0-57.apk",
              "content_type": "application/vnd.android.package-archive",
              "state": "uploaded",
              "size": 7340032,
              "download_count": 0,
              "browser_download_url": "https://github.com/KenseiTheOne/podhod/releases/download/v0.2.0/podhod-0.2.0-57.apk"
            },
            {
              "id": 12,
              "name": "notes.txt",
              "state": "uploaded",
              "size": 10,
              "browser_download_url": "https://example.com/notes.txt"
            }
          ],
          "body": "## Что нового\r\n\r\n- Ручной ввод веса\r\n- Удаление подхода\r\n"
        }
    """.trimIndent()

    @Test
    fun `parses the fields the updater reads and ignores the rest`() {
        val release = Releases.parseRelease(releaseJson)
        assertEquals("v0.2.0", release.tagName)
        assertFalse(release.draft)
        assertFalse(release.prerelease)
        assertEquals(2, release.assets.size)
        val apk = release.assets[0]
        assertEquals("podhod-0.2.0-57.apk", apk.name)
        assertEquals(7_340_032L, apk.size)
        assertEquals("https://github.com/KenseiTheOne/podhod/releases/download/v0.2.0/podhod-0.2.0-57.apk", apk.downloadUrl)
    }

    @Test
    fun `parses a release without body or assets`() {
        val release = Releases.parseRelease("""{"tag_name":"v0.1.0","body":null}""")
        assertNull(release.body)
        assertTrue(release.assets.isEmpty())
    }

    @Test
    fun `asset name gives version name and code`() {
        assertEquals(AssetVersion("0.2.0", 57), Releases.parseAssetName("podhod-0.2.0-57.apk"))
        assertEquals(AssetVersion("1.10.3", 1203), Releases.parseAssetName("podhod-1.10.3-1203.apk"))
    }

    @Test
    fun `asset name of a dev build keeps everything before the last dash as the name`() {
        assertEquals(AssetVersion("0.2.0-3-gabc1234-dirty", 60), Releases.parseAssetName("podhod-0.2.0-3-gabc1234-dirty-60.apk"))
    }

    @Test
    fun `asset names off the contract are rejected`() {
        listOf(
            "app-release.apk",
            "podhod-0.2.0.apk",
            "podhod-0.2.0-57.aab",
            "podhod-0.2.0-abc.apk",
            "podhod--57.apk",
            "xpodhod-0.2.0-57.apk",
            "podhod-0.2.0-57.apk.sha256",
            "podhod-0.2.0-0.apk",
            "podhod-0.2.0-99999999999.apk",
        ).forEach { assertNull(it, Releases.parseAssetName(it)) }
    }

    @Test
    fun `only a higher version code is newer`() {
        assertTrue(Releases.isNewer(58, 57))
        assertFalse(Releases.isNewer(57, 57))
        assertFalse(Releases.isNewer(56, 57))
    }

    @Test
    fun `finds an update with a higher code`() {
        val update = Releases.findUpdate(Releases.parseRelease(releaseJson), currentCode = 50)!!
        assertEquals("0.2.0", update.versionName)
        assertEquals(57, update.versionCode)
        assertEquals(7_340_032L, update.size)
        assertEquals("Что нового\n• Ручной ввод веса\n• Удаление подхода", update.notes)
    }

    @Test
    fun `no update for the same or an older build`() {
        val release = Releases.parseRelease(releaseJson)
        assertNull(Releases.findUpdate(release, currentCode = 57))
        assertNull(Releases.findUpdate(release, currentCode = 80))
    }

    @Test
    fun `drafts and prereleases are ignored`() {
        val release = Releases.parseRelease(releaseJson)
        assertNull(Releases.findUpdate(release.copy(draft = true), currentCode = 1))
        assertNull(Releases.findUpdate(release.copy(prerelease = true), currentCode = 1))
    }

    @Test
    fun `assets still uploading or off the contract are ignored`() {
        val release = Releases.parseRelease(releaseJson)
        val uploading = release.copy(assets = release.assets.map { it.copy(state = "open") })
        assertNull(Releases.findUpdate(uploading, currentCode = 1))
        val renamed = release.copy(assets = release.assets.map { it.copy(name = "app-release.apk") })
        assertNull(Releases.findUpdate(renamed, currentCode = 1))
        assertNull(Releases.findUpdate(release.copy(assets = emptyList()), currentCode = 1))
    }

    @Test
    fun `the highest code wins among several apks`() {
        val asset = GitHubAsset("podhod-0.2.0-57.apk", 100, "https://example.com/57")
        val release = GitHubRelease(
            tagName = "v0.2.1",
            assets = listOf(asset, asset.copy(name = "podhod-0.2.1-59.apk", downloadUrl = "https://example.com/59"), asset.copy(name = "podhod-0.2.1-58.apk")),
        )
        val update = Releases.findUpdate(release, currentCode = 1)!!
        assertEquals(59, update.versionCode)
        assertEquals("https://example.com/59", update.downloadUrl)
    }

    @Test
    fun `long notes are cut`() {
        val notes = Releases.shortNotes("x".repeat(Releases.MAX_NOTES + 100))
        assertEquals(Releases.MAX_NOTES, notes.length)
        assertTrue(notes.endsWith("…"))
        assertEquals("", Releases.shortNotes(null))
    }

    @Test
    fun `auto check runs at most once per six hours`() {
        val hour = 60 * 60 * 1000L
        val last = 1_000_000 * hour
        assertTrue("never checked", Releases.shouldAutoCheck(nowMillis = last, lastCheckMillis = 0))
        assertFalse(Releases.shouldAutoCheck(nowMillis = last + 1, lastCheckMillis = last))
        assertFalse(Releases.shouldAutoCheck(nowMillis = last + 6 * hour - 1, lastCheckMillis = last))
        assertTrue(Releases.shouldAutoCheck(nowMillis = last + 6 * hour, lastCheckMillis = last))
        assertTrue("clock went back", Releases.shouldAutoCheck(nowMillis = last - hour, lastCheckMillis = last))
    }

    @Test
    fun `cached update survives a round trip and garbage reads as none`() {
        val update = AvailableUpdate("0.2.0", 57, "https://example.com/a.apk", 123, "• Новое")
        assertEquals(update, Releases.decode(Releases.encode(update)))
        assertNull(Releases.decode(null))
        assertNull(Releases.decode(""))
        assertNull(Releases.decode("{not json"))
    }

    @Test
    fun `download file is named by the contract`() {
        assertEquals("podhod-0.2.0-57.apk", Releases.fileName(AvailableUpdate("0.2.0", 57, "u", 1)))
    }

    @Test
    fun `signers match only when the certificate sets are equal`() {
        val a = byteArrayOf(1, 2, 3)
        val b = byteArrayOf(4, 5, 6)
        assertTrue(Releases.sameSigners(listOf(a), listOf(a.copyOf())))
        assertTrue(Releases.sameSigners(listOf(a, b), listOf(b, a)))
        assertFalse(Releases.sameSigners(listOf(a), listOf(b)))
        assertFalse(Releases.sameSigners(listOf(a), listOf(a, b)))
        assertFalse("unreadable apk", Releases.sameSigners(listOf(a), emptyList()))
        assertFalse("unreadable app", Releases.sameSigners(emptyList(), listOf(a)))
    }
}
