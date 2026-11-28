package com.droidhost.launcher.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.droidhost.launcher.R
import com.droidhost.launcher.session.SessionState
import com.droidhost.launcher.vm.VmCatalog
import com.droidhost.launcher.vm.VmStore
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The live-session pill in the page header (design §3.10, prototype `.run-pill`).
 *
 * The label inherited the theme's 24sp line height, so the top bar clipped its line box and the
 * glyphs were laid out below the middle of the pill. The label now carries a line height of its
 * own, and it must reach the bar whole.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class VmRunPillTest {
    @get:Rule val compose = createRobolectricComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private lateinit var distroName: String

    @Before fun reset() {
        ctx.getSharedPreferences("vm", Context.MODE_PRIVATE).edit().clear().commit()
        SessionState.machineId = null
        SessionState.suspended = false
        distroName = VmCatalog.distros.first { it.engine }.name
    }

    @Test fun theRunPillLabelReachesTheTopBarWhole() {
        VmStore.create(ctx, VmCatalog.distros.first { it.engine }, "vm-one")
        SessionState.machineId = "vm-one"
        val label = "$distroName · ${ctx.getString(R.string.vm_state_running)}"
        compose.mainClock.autoAdvance = false
        compose.setContent {
            DroidHostTheme {
                CompositionLocalProvider(LocalNarrowPane provides true) {
                    Box(Modifier.fillMaxSize()) {
                        DesktopPage(state(), actions(), Modifier.fillMaxSize(), onSelect = {})
                        // The same label style, measured where nothing clips it.
                        Text(
                            label, style = LocalTextStyle.current.merge(VmRunPillLabelStyle),
                            modifier = Modifier.testTag("reference-label"),
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000)

        val reference = compose.onNodeWithTag("reference-label").getUnclippedBoundsInRoot()
        // The pill carries the label as its only child; the pill is clickable, so its merged node
        // swallows the label and the unmerged tree is where the label's own box lives.
        val inPill = compose.onNodeWithTag("vm:runpill", useUnmergedTree = true).onChildren()[0]
            .getUnclippedBoundsInRoot()
        val referenceHeight = reference.bottom - reference.top
        val pillHeight = inPill.bottom - inPill.top
        assertTrue(
            "the pill's label must keep its whole line box, not the part the top bar leaves " +
                "(pill=${pillHeight} reference=${referenceHeight})",
            pillHeight >= referenceHeight,
        )
        assertTrue("the label must be there at all", pillHeight > 0.dp)
    }

    private fun state() = FrontEndState(
        installed = "r9", ready = true, available = null, busy = false, stage = "", percent = -1,
        desktopInstalled = true, desktopPresent = true, offlineAccount = null, offline = false,
        frameGenLabel = "", romsDir = null, logsEnabled = false, steamGames = emptyList(),
        emulators = emptyList(), running = null, sessionRunning = true,
    )

    private fun actions() = FrontEndActions(
        onPlay = {}, onPlayDesktopUi = {}, onSteamGame = {}, onDesktop = { _ -> }, onEmulator = {}, onRom = {},
        onResume = {}, onSteamSettings = {}, onDesktopSettings = {}, onInstallPackage = {}, onRemovePackage = {},
        onRuntime = {}, onFrameGenPick = {}, onImportLossless = {}, onProtons = {}, onComponents = {},
        onPerformance = {}, onRoms = {}, onFiles = {}, onLogs = {}, onOffline = {},
        onWirelessAdbPair = { _, _, _, _ -> }, onWirelessAdbApply = { _, _, _, _ -> },
        onSetPhantomProcessLimit = { _, _ -> }, onRemoveDesktop = {},
    )
}
