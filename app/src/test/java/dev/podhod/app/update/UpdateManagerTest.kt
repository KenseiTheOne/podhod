package dev.podhod.app.update

import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateManagerTest {

    private class FakePrefs : UpdatePrefs {
        var lastCheck = 0L
        val dismissed = MutableStateFlow(0)
        var cached: String? = null
        override suspend fun lastUpdateCheck() = lastCheck
        override suspend fun setLastUpdateCheck(millis: Long) {
            lastCheck = millis
        }
        override val dismissedUpdateCode = dismissed
        override suspend fun setDismissedUpdateCode(code: Int) {
            dismissed.value = code
        }
        override suspend fun cachedUpdate() = cached
        override suspend fun setCachedUpdate(json: String?) {
            cached = json
        }
    }

    private class FakePlatform : UpdatePlatform {
        var failVerify: UpdateError? = null
        var failDownload: Exception? = null
        val installed = mutableListOf<File>()
        val cleanedKeeping = mutableListOf<AvailableUpdate?>()
        override suspend fun download(update: AvailableUpdate, onProgress: (Int) -> Unit): File {
            failDownload?.let { throw it }
            onProgress(50)
            onProgress(100)
            return File(Releases.fileName(update))
        }
        override suspend fun verify(file: File, update: AvailableUpdate) {
            failVerify?.let { throw UpdateException(it, "test") }
        }
        override suspend fun install(file: File) {
            installed += file
        }
        override suspend fun cleanUp(keep: AvailableUpdate?) {
            cleanedKeeping += keep
        }
    }

    private val hour = 60 * 60 * 1000L
    private val now = 1_000_000 * hour
    private val prefs = FakePrefs()
    private val platform = FakePlatform()
    private var release: GitHubRelease? = release(57)
    private var networkError: Exception? = null
    private var requests = 0

    private fun release(code: Int) = GitHubRelease(
        tagName = "v0.2.0",
        body = "- Новое",
        assets = listOf(GitHubAsset("podhod-0.2.0-$code.apk", 1000, "https://example.com/$code.apk")),
    )

    /** Runs the manager's work in [TestScope.backgroundScope], which `advanceUntilIdle` leaves alone. */
    private fun TestScope.settle() {
        advanceTimeBy(10_000)
        runCurrent()
    }

    private fun TestScope.manager(enabled: Boolean = true) = UpdateManager(
        enabled = enabled,
        currentVersion = "0.1.0",
        currentCode = 50,
        latestRelease = {
            requests++
            networkError?.let { throw it }
            release
        },
        prefs = prefs,
        platform = platform,
        scope = backgroundScope,
        now = { now },
        autoCheckDelayMillis = 1_000,
        log = { _, _ -> },
    )

    @Test
    fun `start checks when six hours passed and offers the update`() = runTest {
        prefs.lastCheck = now - 7 * hour
        val m = manager()
        m.start()
        settle()
        assertEquals(1, requests)
        assertEquals(57, m.state.value.available?.versionCode)
        assertEquals(UpdateStatus.Idle, m.state.value.status)
        assertTrue(m.state.value.showNotice)
        assertEquals(now, prefs.lastCheck)
        assertEquals(57, Releases.decode(prefs.cached)?.versionCode)
    }

    @Test
    fun `start skips the network within six hours but restores the cached update`() = runTest {
        prefs.lastCheck = now - hour
        prefs.cached = Releases.encode(AvailableUpdate("0.2.0", 57, "u", 1000))
        val m = manager()
        m.start()
        settle()
        assertEquals(0, requests)
        assertEquals(57, m.state.value.available?.versionCode)
        assertEquals(57, platform.cleanedKeeping.single()?.versionCode)
    }

    @Test
    fun `a cached update that is not newer than the running build is dropped`() = runTest {
        prefs.lastCheck = now - hour
        prefs.cached = Releases.encode(AvailableUpdate("0.1.0", 50, "u", 1000))
        val m = manager()
        m.start()
        settle()
        assertNull(m.state.value.available)
        assertNull(platform.cleanedKeeping.single())
    }

    @Test
    fun `automatic check failure is silent`() = runTest {
        networkError = IOException("offline")
        val m = manager()
        m.start()
        settle()
        assertEquals(1, requests)
        assertEquals(UpdateStatus.Idle, m.state.value.status)
        assertEquals("a failed check is not counted", 0L, prefs.lastCheck)
    }

    @Test
    fun `manual check failure is reported`() = runTest {
        networkError = IOException("offline")
        val m = manager()
        m.check()
        settle()
        assertEquals(UpdateStatus.Failed(UpdateError.Network), m.state.value.status)
    }

    @Test
    fun `manual check with nothing new says up to date and clears downloads`() = runTest {
        release = release(50)
        val m = manager()
        m.check()
        settle()
        assertEquals(UpdateStatus.UpToDate, m.state.value.status)
        assertNull(m.state.value.available)
        assertNull(prefs.cached)
        assertNull(platform.cleanedKeeping.single())
    }

    @Test
    fun `no releases at all is up to date`() = runTest {
        release = null
        val m = manager()
        m.check()
        settle()
        assertEquals(UpdateStatus.UpToDate, m.state.value.status)
    }

    @Test
    fun `debug builds never check`() = runTest {
        val m = manager(enabled = false)
        m.start()
        m.check()
        settle()
        assertEquals(0, requests)
        assertFalse(m.state.value.showNotice)
    }

    @Test
    fun `install downloads, verifies and hands the file to the installer`() = runTest {
        val m = manager()
        m.check()
        settle()
        m.install()
        settle()
        assertEquals(listOf(File("podhod-0.2.0-57.apk")), platform.installed)
        assertEquals(UpdateStatus.Installing, m.state.value.status)
        m.onInstallResult(InstallResult.Aborted)
        assertEquals("closing the system window offers the update again", UpdateStatus.Idle, m.state.value.status)
        assertEquals(57, m.state.value.available?.versionCode)
    }

    @Test
    fun `a foreign signature is refused`() = runTest {
        platform.failVerify = UpdateError.Signature
        val m = manager()
        m.check()
        settle()
        m.install()
        settle()
        assertTrue(platform.installed.isEmpty())
        assertEquals(UpdateStatus.Failed(UpdateError.Signature), m.state.value.status)
    }

    @Test
    fun `a broken download is a network error`() = runTest {
        platform.failDownload = IOException("reset")
        val m = manager()
        m.check()
        settle()
        m.install()
        settle()
        assertEquals(UpdateStatus.Failed(UpdateError.Network), m.state.value.status)
    }

    @Test
    fun `installer failure is reported`() = runTest {
        val m = manager()
        m.check()
        settle()
        m.install()
        settle()
        m.onInstallResult(InstallResult.Failed)
        assertEquals(UpdateStatus.Failed(UpdateError.Install), m.state.value.status)
    }

    @Test
    fun `dismiss hides the notice until a newer version`() = runTest {
        val m = manager()
        m.start()
        settle()
        m.dismiss()
        settle()
        assertEquals(57, prefs.dismissed.value)
        assertFalse(m.state.value.showNotice)

        release = release(60)
        m.check()
        settle()
        assertTrue(m.state.value.showNotice)
    }
}
