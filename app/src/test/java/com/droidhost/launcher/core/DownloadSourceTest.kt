package com.droidhost.launcher.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DownloadSourceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val target = "https://github.com/owner/repo/releases/download/v1/big.tar.zst"
    private val com = "https://gh-proxy.com/$target"
    private val org = "https://gh-proxy.org/$target"

    @Before fun setUp() {
        DownloadSource.reset(ctx)
        DownloadSource.init(ctx)
        DownloadSource.setMode(ctx, DownloadSource.MODE_AUTO)
    }

    @Test fun deadMirrorsAreNoLongerOffered() {
        assertEquals(listOf("gh-proxy.com", "gh-proxy.org"), DownloadSource.MIRRORS.map { it.host })
    }

    @Test fun unmeasuredSourcesKeepDirectThenMirrors() {
        assertEquals(listOf(target, com, org), DownloadSource.candidates(target))
    }

    @Test fun measuredThroughputOrdersTheCandidates() {
        DownloadSource.recordRate(com, 5_000_000)
        DownloadSource.recordRate(target, 2_000_000)
        DownloadSource.recordRate(org, 1_000_000)
        assertEquals(listOf(com, target, org), DownloadSource.candidates(target))
    }

    @Test fun aFailedSourceIsMovedBehindTheUnmeasuredOnes() {
        DownloadSource.recordRate(com, 5_000_000)
        DownloadSource.failedSource(com)
        assertEquals(listOf(target, org, com), DownloadSource.candidates(target))
    }

    @Test fun anUnreachableMirrorIsDemotedWithoutTouchingDirect() {
        DownloadSource.markUnreachable("gh-proxy.com")
        assertEquals(listOf(target, org, com), DownloadSource.candidates(target))
    }

    @Test fun anUnreachableDirectSourceIsDemotedBehindTheMirrors() {
        DownloadSource.markUnreachable(null)
        assertEquals(listOf(com, org, target), DownloadSource.candidates(target))
    }

    @Test fun anExpiredMeasurementIsIgnored() {
        DownloadSource.recordRate(com, 5_000_000, System.currentTimeMillis() - 25L * 60 * 60 * 1000)
        assertEquals(listOf(target, com, org), DownloadSource.candidates(target))
    }

    @Test fun measuredThroughputSurvivesARestart() {
        DownloadSource.recordRate(com, 5_000_000)
        clearInMemoryRates()
        DownloadSource.init(ctx)
        assertEquals(listOf(com, target, org), DownloadSource.candidates(target))
    }

    private fun clearInMemoryRates() {
        for (name in listOf("rates", "rateAt")) {
            val field = DownloadSource::class.java.getDeclaredField(name).apply { isAccessible = true }
            (field.get(DownloadSource) as MutableMap<*, *>).clear()
        }
    }

    @Test fun apiAndCatalogRequestsStayDirect() {
        DownloadSource.recordRate(com, 5_000_000)
        val api = "https://api.github.com/repos/owner/repo/releases"
        assertEquals(listOf(api), DownloadSource.candidates(api))
        val catalog = "https://raw.githubusercontent.com/linuszz/DroidHost-CI/main/catalog.json"
        assertEquals(listOf(catalog), DownloadSource.candidates(catalog))
        val other = "https://example.com/big.tar.zst"
        assertEquals(listOf(other), DownloadSource.candidates(other))
    }

    @Test fun directModeIgnoresMeasurements() {
        DownloadSource.recordRate(com, 5_000_000)
        DownloadSource.setMode(ctx, DownloadSource.MODE_DIRECT)
        assertEquals(listOf(target), DownloadSource.candidates(target))
    }

    @Test fun mirrorModePutsTheChosenMirrorFirst() {
        DownloadSource.recordRate(com, 5_000_000)
        DownloadSource.setMode(ctx, DownloadSource.MODE_MIRROR)
        DownloadSource.setMirror(ctx, "gh-proxy.org")
        assertEquals(listOf(org, target, com), DownloadSource.candidates(target))
    }
}
