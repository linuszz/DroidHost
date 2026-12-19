package com.droidhost.launcher.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.droidhost.launcher.R
import com.droidhost.launcher.input.ControllerPrefs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The About tab points at the GitHub repository, where the star and issues live. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SystemAboutTest {
    @get:Rule val compose = createRobolectricComposeRule()

    @Test fun aboutTabLinksToTheGitHubRepository() {
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            DroidHostTheme {
                CompositionLocalProvider(LocalNarrowPane provides false) {
                    SystemPage(state(context), actions(), Modifier)
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.system_tab_about)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.system_about_github)).assertExists()
        compose.onNodeWithText("github.com/linuszz/DroidHost").assertExists()
        compose.onNodeWithText(context.getString(R.string.system_about_star)).assertIsDisplayed()
    }

    private fun state(context: android.content.Context) = FrontEndState(
        installed = null, ready = false, available = null, busy = false, stage = "", percent = -1,
        desktopInstalled = false, offlineAccount = null, offline = false, frameGenLabel = "",
        romsDir = null, logsEnabled = false, steamGames = emptyList(), emulators = emptyList(), running = null,
        controller = ControllerPrefs.read(context),
    )

    private fun actions() = FrontEndActions(
        onPlay = {}, onPlayDesktopUi = {}, onSteamGame = {}, onDesktop = {}, onEmulator = {},
        onRom = {}, onResume = {}, onSteamSettings = {}, onDesktopSettings = {},
        onInstallPackage = {}, onRemovePackage = {}, onRuntime = {}, onFrameGenPick = {},
        onImportLossless = {}, onProtons = {}, onComponents = {}, onPerformance = {},
        onRoms = {}, onFiles = {}, onLogs = {}, onOffline = {},
        onWirelessAdbPair = { _, _, _, _ -> }, onWirelessAdbApply = { _, _, _, _ -> },
        onSetPhantomProcessLimit = { _, _ -> }, controller = ControllerActions({}),
    )
}
