package com.droidhost.launcher.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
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
 * The machine list in the portrait VM page scrolls under the floating capsule (design §3.10).
 *
 * The glass backdrop mirrors that list, and the mirror used to be sized to the whole content, so
 * its own scroll container measured a range of ~0 against the full content height and wrote that
 * back onto the shared scroll state: the list kept a range of zero and could not be dragged down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class VmListScrollTest {
    @get:Rule val compose = createRobolectricComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private lateinit var holder: GlassNavBackdrop

    @Before fun reset() {
        ctx.getSharedPreferences("vm", Context.MODE_PRIVATE).edit().clear().commit()
        holder = GlassNavBackdrop()
    }

    @Test fun theMachineListScrollsWhenTheCardsOverflowTheBar() {
        val distro = VmCatalog.distros.first { it.engine }
        repeat(10) { VmStore.create(ctx, distro, "vm-$it") }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            DroidHostTheme {
                CompositionLocalProvider(
                    LocalGlassActive provides true,
                    LocalGlassNav provides holder,
                    LocalNarrowPane provides true,
                ) {
                    LauncherLayout(
                        bottomNavigation = true,
                        divider = Color.Transparent,
                        modifier = Modifier.fillMaxSize(),
                        navigation = { GlassCapsule { Text("nav") } },
                    ) {
                        DesktopPage(state(), actions(), Modifier.fillMaxSize(), onSelect = {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(4_000)

        val scroll = requireNotNull(holder.scroll) { "the VM page must register its scroll state" }
        // The viewport is the visible part of the list; the backdrop copy must not claim the whole
        // content height as the viewport.
        assertTrue(
            "the scroll viewport must be the visible area, not the whole content (${scroll.viewportSize}px)",
            scroll.viewportSize <= 1782,
        )
        assertTrue(
            "the list must have room to scroll (maxValue=${scroll.maxValue}px)",
            scroll.maxValue > 500,
        )

        compose.onRoot().performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue("the list must move when it is dragged (value=${scroll.value}px)", scroll.value > 0)
    }

    private fun state() = FrontEndState(
        installed = "r9", ready = true, available = null, busy = false, stage = "", percent = -1,
        desktopInstalled = true, desktopPresent = true, offlineAccount = null, offline = false,
        frameGenLabel = "", romsDir = null, logsEnabled = false, steamGames = emptyList(),
        emulators = emptyList(), running = null,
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
