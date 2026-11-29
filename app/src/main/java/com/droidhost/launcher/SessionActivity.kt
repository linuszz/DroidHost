package com.droidhost.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import android.hardware.input.InputManager
import android.hardware.display.DisplayManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.Display
import android.view.SurfaceHolder
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.droidhost.launcher.core.FileUtils
import com.droidhost.launcher.core.TextureFiltering
import com.droidhost.launcher.files.InAppFilePicker
import com.droidhost.launcher.frontend.Library
import com.droidhost.launcher.agent.AgentGuest
import com.droidhost.launcher.frontend.LibraryCache
import com.droidhost.launcher.stores.Store
import com.droidhost.launcher.stores.StoreAchievements
import com.droidhost.launcher.stores.StoreGameSidecar
import com.droidhost.launcher.stores.StoreLaunchRequests
import com.droidhost.launcher.stores.epic.EpicClient
import com.droidhost.launcher.ui.SessionAchievements
import com.droidhost.launcher.ui.screenIsOff
import com.droidhost.launcher.gpu.Cardboard
import com.droidhost.launcher.gpu.FrameGen
import com.droidhost.launcher.gpu.HeadTracker
import com.droidhost.launcher.glasses.Glasses
import com.droidhost.launcher.glasses.GlassesScreen
import com.droidhost.launcher.glasses.GlassesRendering
import com.droidhost.launcher.glasses.SpatialTracking
import com.droidhost.launcher.glasses.TrackingRecovery
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.droidhost.launcher.gpu.SteamVr
import com.droidhost.launcher.gpu.ScreenEffectLooks
import com.droidhost.launcher.gpu.ScreenEffects
import com.droidhost.launcher.gpu.Lossless
import com.droidhost.launcher.gpu.TurnipDriver
import com.droidhost.launcher.input.HomeGuideInput
import com.droidhost.launcher.input.InputSpace
import com.droidhost.launcher.input.KeyboardHost
import com.droidhost.launcher.input.ControllerPrefs
import com.droidhost.launcher.input.SessionClipboard
import com.droidhost.launcher.input.OnScreenControls
import com.droidhost.launcher.input.InputRouter
import com.droidhost.launcher.input.InputOutput
import com.droidhost.launcher.input.InputCommand
import com.droidhost.launcher.input.quickButton
import com.droidhost.launcher.input.InputProfiles
import com.droidhost.launcher.input.InputProfile
import com.droidhost.launcher.input.InputAction
import com.droidhost.launcher.input.InputRole
import com.droidhost.launcher.input.InputControl
import com.droidhost.launcher.input.InputMotion
import com.droidhost.launcher.input.HeldInput
import com.droidhost.launcher.input.DeckControls
import com.droidhost.launcher.input.PadBridge
import com.droidhost.launcher.input.PhysicalShortcuts
import com.droidhost.launcher.input.PhysicalShortcutRouter
import com.droidhost.launcher.input.PadMouse
import com.droidhost.launcher.input.PadState
import com.droidhost.launcher.input.SteamControllerBle
import com.droidhost.launcher.input.DirectTouchHold
import com.droidhost.launcher.input.GestureTouchStreamGate
import com.droidhost.launcher.input.PointerGestures
import com.droidhost.launcher.input.PointerSpace
import com.droidhost.launcher.input.SecondScreenDisplay
import com.droidhost.launcher.input.SecondScreenDisplays
import com.droidhost.launcher.input.SecondScreenMode
import com.droidhost.launcher.input.TouchpadGestures
import com.droidhost.launcher.input.TouchscreenGestures
import com.droidhost.launcher.input.ScrollTouchGestures
import com.droidhost.launcher.runtime.LinuxRuntime
import com.droidhost.launcher.session.LoadingState
import com.droidhost.launcher.hud.DroidHostHudConfig
import com.droidhost.launcher.hud.DroidHostHudHost
import com.droidhost.launcher.session.PerfMode
import com.droidhost.launcher.session.RefreshRatePolicy
import com.droidhost.launcher.session.SteamRepair
import com.droidhost.launcher.session.GameEnvironmentStore
import com.droidhost.launcher.session.GameProfileFollowState
import com.droidhost.launcher.session.GameProfileInventoryCache
import com.droidhost.launcher.session.GameProfileRefreshState
import com.droidhost.launcher.session.SessionPrefs
import com.droidhost.launcher.session.SessionEvents
import com.droidhost.launcher.session.SessionArtifacts
import com.droidhost.launcher.session.SessionLogShare
import com.droidhost.launcher.session.SessionPhase
import com.droidhost.launcher.session.SessionPaths
import com.droidhost.launcher.session.SessionLoadingDecision
import com.droidhost.launcher.wayland.HdrSupport
import com.droidhost.launcher.session.SessionService
import com.droidhost.launcher.session.SessionState
import com.droidhost.launcher.session.ProtonDefault
import com.droidhost.launcher.session.SelectedGameProfile
import com.droidhost.launcher.session.WinComponents
import com.droidhost.launcher.ui.CursorOverlay
import androidx.compose.ui.graphics.asImageBitmap
import com.droidhost.launcher.ui.DrawerActions
import com.droidhost.launcher.ui.HudText
import com.droidhost.launcher.ui.LoadingOverlay
import com.droidhost.launcher.ui.SessionDrawer
import com.droidhost.launcher.ui.SessionPausedOverlay
import com.droidhost.launcher.ui.SecondScreenPresentation
import com.droidhost.launcher.ui.BottomDashboard
import com.droidhost.launcher.ui.BottomPage
import com.droidhost.launcher.ui.sessionBottomPages
import com.droidhost.launcher.ui.BottomPageActions
import com.droidhost.launcher.ui.DroidHostTheme
import com.droidhost.launcher.wayland.CompositorHost
import com.droidhost.launcher.wayland.WaylandCompositor
import java.io.File
import com.droidhost.launcher.session.ComponentsManager
import com.droidhost.launcher.session.LatestRequestCoordinator
import com.droidhost.launcher.ui.SessionDrawerPage
import com.droidhost.launcher.ui.sessionDrawerPages
import com.droidhost.launcher.ui.step
import kotlin.math.abs

class SessionActivity : ComponentActivity(), SurfaceHolder.Callback, com.droidhost.launcher.ui.AgentPetHost {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase)
        com.droidhost.launcher.core.AppLanguage.applyTo(this, newBase)
    }

    private lateinit var pip: com.droidhost.launcher.session.SessionPipController
    private var pipUi by mutableStateOf(false)

    override val petBlocked: Boolean get() = drawerOpenState || pipUi || pcKeyboardOpen
    private var pipAutoEnter by mutableStateOf(false)
    private var unfoldedControls by mutableStateOf(false)
    private var unfoldedControlsWithController by mutableStateOf(false)
    private var adaptiveSticks by mutableStateOf<Boolean?>(null)
    private var quickButtons by mutableStateOf<Map<InputCommand, Boolean>>(emptyMap())
    private var picturePosition by mutableStateOf("center")

    private fun applyGameAlignment() {
        if (!CompositorHost.isStarted) return
        val active = SessionState.mode == SessionService.MODE_STEAM &&
            !pipUi && !isInPictureInPictureMode && !cardboard.enabled
        val alignment = if (!active) ALIGN_CENTER else when (picturePosition) {
            "top" -> ALIGN_PICTURE_TOP
            "bottom" -> ALIGN_PICTURE_BOTTOM
            "left" -> ALIGN_PICTURE_LEFT
            "right" -> ALIGN_PICTURE_RIGHT
            else -> ALIGN_CENTER
        }
        WaylandCompositor.nativeSetScaleMode(SCALE_FIT, alignment)
    }
    private var unfoldedPanel by mutableStateOf<OnScreenControls?>(null)
    private var unfoldedColumn: android.widget.LinearLayout? = null
    private var unfoldedDeckSurface: com.droidhost.launcher.ui.InputSurfaceView? = null
    private var unfoldedDeckPanel by mutableStateOf<com.droidhost.launcher.input.DeckPanel?>(null)
    private var deckPanelLayouts: Map<com.droidhost.launcher.input.DeckPanel, com.droidhost.launcher.input.SavedInputLayout?> = emptyMap()
    private lateinit var sessionRoot: FrameLayout
    private var inputRouter: InputRouter? = null
    private var physicalInputBindings: com.droidhost.launcher.input.PhysicalInputBindings? = null
    private var inputSettingsOpen by mutableStateOf(false)
    @Volatile private var inputUsesLocalActions = false
    private var inputUsesPointer = false
    private var inputProfile = InputProfile.defaults(InputProfile.GAME)
    private val inputMotion = InputMotion { inputRouter }
    private val heldKeys = HeldInput { code, down -> WaylandCompositor.nativeSendKey(code, if (down) 1 else 0) }
    private val heldButtons = HeldInput(::sendSceneButton)
    private val inputOutput = object : InputOutput {
        override fun key(code: Int, down: Boolean) { heldKeys.set(4, code, down) }
        override fun button(code: Int, down: Boolean) { heldButtons.set(4, code, down) }
        override fun pointer(dx: Float, dy: Float) {
            if (Looper.myLooper() == Looper.getMainLooper()) moveInputPointer(dx, dy)
            else uiHandler.post {
                if (resumed && !SessionState.suspended && !pipUi && !drawerOpen && !inputSettingsOpen)
                    moveInputPointer(dx, dy)
            }
        }
        override fun scroll(steps: Int) { sendSceneWheel(steps) }
        override fun scrollHorizontal(steps: Int) { sendSceneWheel(steps, horizontal = true) }
        override fun requestMotion() { inputMotion.request() }
        override fun command(command: InputCommand) = command(command, InputRole.PHYSICAL)
        override fun command(command: InputCommand, role: InputRole) {
            uiHandler.post {
                if (!resumed || isDestroyed || pipUi || SessionState.suspended) return@post
                when (command) {
                    InputCommand.MENU -> { releasePads(); drawerOpen = true }
                    InputCommand.KEYBOARD -> if (role == InputRole.PRIMARY || secondScreenPresentation?.showKeyboard() != true) togglePcKeyboard()
                    InputCommand.STEAM -> tapSteamButton()
                    InputCommand.QUICK_ACCESS -> tapQam()
                }
            }
        }
    }
    private val guestKeysDown = mutableSetOf<Int>()
    private val guestButtonsDown = mutableMapOf<Int, Boolean>()
    private lateinit var surfaceView: SurfaceView
    private lateinit var sessionOverlay: ComposeView
    private var safeAreaMask: SafeAreaCornerMask? = null
    private lateinit var loading: LoadingState
    private lateinit var hud: DroidHostHudHost
    private lateinit var memoryHud: com.droidhost.launcher.session.MemoryHud
    private var padBridge: PadBridge? = null
    private val physicalShortcuts = PhysicalShortcutRouter()
    private var joyConVr: com.droidhost.launcher.input.JoyConVr? = null
    private var handCamera: com.droidhost.launcher.handtracking.HandCamera? = null
    private var padMotion: com.droidhost.launcher.input.PadMotion? = null
    private var resumed by mutableStateOf(false)
    private val deckPadListener: () -> Unit = { uiHandler.post { updatePadMotion(); openDeckRing("deck pad changed"); applyUnfoldedControls(); leaveDeckPanel() } }

    private fun openDeckRing(why: String) {
        val deck = SessionState.deckPad
        val opened = if (deck) padBridge?.start() else null
        Log.i(TAG, "deck ring ($why): deck pad $deck" + when (opened) {
            null -> ", left for first input"
            true -> ", ring open"
            false -> ", ring NOT open"
        })
    }

    private fun updatePadMotion() {
        if (resumed && !pipUi && SessionState.deckPad && !SteamControllerBle.connected) padMotion?.start()
        else padMotion?.stop()
    }
    private var steamController: SteamControllerBle? = null
    private var onScreenControls: OnScreenControls? = null
    private var bottomInputControls: OnScreenControls? = null
    private var primaryInputLayout: com.droidhost.launcher.input.SavedInputLayout? = null
    private var secondaryInputLayout by mutableStateOf<com.droidhost.launcher.input.SavedInputLayout?>(null)
    private var steamTouchControls: com.droidhost.launcher.input.SteamTouchControls? = null
    private var steamTouchAvailable by mutableStateOf(false)
    private var steamTouchInUse by mutableStateOf(false)
    private val steamTouchRetry = Runnable { updateOnScreenControls() }
    private var steamTouchOptions: com.droidhost.launcher.input.SteamTouchConfig.Options? = null
    private var routedTouchMode = SessionPrefs.TOUCH_AUTO
    private var touchRoute: com.droidhost.launcher.input.TouchRouter.Route? = null
    private var keyboard: KeyboardHost? = null
    private var imeHeightPx by mutableStateOf(0)
    private var keyToolbarVisible by mutableStateOf(false)
    private var keyToolbarHeightPx = 0
    private var pcKeyboardHeightPx = 0
    private var landscapeFabVisible by mutableStateOf(false)
    private var landscapeKeyBarVisible by mutableStateOf(false)
    private var landscapeKeyBarExpanded by mutableStateOf(false)
    private var landscapeKeyBarWidthPx = 0
    private var navBarHeightPx = 0
    private var secureKeyboard by mutableStateOf(true)
    private var refreshChoice by mutableStateOf(0)

    /**
     * Auto mode rides on the interaction state: the panel runs at the peak while the user
     * works and falls back to the idle rate once the interaction stops.
     */
    private var lastRefreshTouchAt = 0L
    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refreshBusyRunnable = Runnable { applyOutputPacing() }
    private val refreshIdleRunnable = Runnable { applyOutputPacing() }
    private var guestUiScale by mutableStateOf(100)
    private var desktopKeyboardButton: com.droidhost.launcher.input.DesktopKeyboardButton? = null
    private var lastUserPressMs = 0L
    private var pressDownX = 0f
    private var pressDownY = 0f
    private var pressTravel = 0f
    private var pressMoved = false
    private var controllerSettings by mutableStateOf<ControllerPrefs.Settings?>(null)
    private val sessionClipboard by lazy {
        SessionClipboard(this) {
            window.decorView.hasWindowFocus() || secondScreenPresentation?.window?.decorView?.hasWindowFocus() == true
        }
    }
    private var watching = true
    private lateinit var touchpad: TouchpadGestures
    private lateinit var directTouchHold: DirectTouchHold
    private lateinit var twoFingerGestures: com.droidhost.launcher.input.TwoFingerGestures
    private lateinit var threeFingerTap: com.droidhost.launcher.input.ThreeFingerTap
    private lateinit var touchscreenGestures: TouchscreenGestures
    private var gestureConfig = com.droidhost.launcher.input.TouchGestureConfig()
    private var gestureGame: String? = null
    private var gameStarts by mutableIntStateOf(0)
    private var gestureSettingsOpen by mutableStateOf(false)
    private var steamImportAsk by mutableStateOf<com.droidhost.launcher.session.SteamImportPrompt.Ask?>(null)
    private var steamImportAnswered: String? = null
    private var directHoldBehavior by mutableStateOf(com.droidhost.launcher.input.TouchGestureConfig.MOUSE_BEHAVIOR_CLICK)
    private var relativeMouseMode by mutableIntStateOf(0)
    @Volatile private var appliedRelativeMouseMode: Int? = null
    private val agentReadyListener: () -> Unit = { relativeMouseRetries = 0; requestRelativeMouse() }
    private val appTextFocus get() = wowChat.request != null
    private val wowChat by lazy { com.droidhost.launcher.ui.WowChat(this, ::sendWowChat, ::cancelWowChat, ::readGameField) }
    private var wowChatBottom: SecondScreenPresentation? = null
    private var wowChatOnTop by mutableStateOf(false)
    private var recognizedGesture by mutableStateOf<TouchscreenGestures.Gesture?>(null)
    private var gesturePointerX = 0f
    private var gesturePointerY = 0f
    private var gesturePointerReady = false
    private val gestureTouchStreamGate = GestureTouchStreamGate()
    private val clearRecognizedGesture = Runnable { recognizedGesture = null }
    private val gestureKeysDown = mutableSetOf<Int>()
    private lateinit var scrollTouch: ScrollTouchGestures
    private lateinit var padMouse: PadMouse
    @Volatile private var padMouseOn = false
    private var padMouseCheckedAt = 0L
    private var scrollTouchGesture = false
    private var scrollRestX = 0f
    private var scrollRestY = 0f
    private var touchMode by mutableStateOf(SessionPrefs.TOUCH_AUTO)
    private var cursorPos by mutableStateOf(androidx.compose.ui.geometry.Offset(-100f, -100f))
    private var cursorVisible by mutableStateOf(false)
    private var floodColor by mutableStateOf<Int?>(null)
    private val cursorHide = Runnable { cursorVisible = false }
    private var lastPadInputMs = 0L
    private val cursorBuf = IntArray(WaylandCompositor.CURSOR_BUF_INTS)
    private val cursorPosBuf = IntArray(2)
    private var cursorSerial = 0
    private var clientHidesCursor = false
    private var mouseOwnsCursor = false
    private var pointerLocked = false
    private var desktopGrabTapAt = 0L
    private var desktopGrabTaps = 0
    private var desktopMousePlaced = false
    private val pointerLockListener = WaylandCompositor.PointerLockListener { locked, _, _ ->
        uiHandler.post {
            if (pointerLocked == locked) return@post
            gesturePointerReady = false
            pointerLocked = locked
            Log.i(TAG, "pointer lock " + if (locked) "taken by a program" else "released")
            if (locked) desktopGrabTaps = 0
            if (programLocksPointer()) openEvdevMouse() else closeEvdevMouse()
            padMouseCheckedAt = 0L
            if (::padMouse.isInitialized) padMouseMode()
            if (locked && ::touchpad.isInitialized) {
                drawnRect()?.let { touchpad.place(it.centerX(), it.centerY()) }
                cursorVisible = false
            }
            if (!locked && mouseOwnsCursor) {
                uiHandler.removeCallbacks(cursorResync)
                uiHandler.post(cursorResync)
            }
            updatePointerCapture()
        }
    }
    private var cursorImage by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    private var cursorHotX by mutableStateOf(0)
    private var cursorHotY by mutableStateOf(0)
    private var cursorImageScale by mutableStateOf(1f)
    private var cursorResyncIdle = 0
    private val cursorResync = object : Runnable {
        override fun run() {
            if (syncClientCursor() && clientHidesCursor) {
                cursorVisible = false
                if (!mouseOwnsCursor) return
            }
            if (mouseOwnsCursor) {
                if (pointerLocked) return
                alignCursorToGuest()
                if (!clientHidesCursor) cursorVisible = true
                uiHandler.postDelayed(this, 60)
                return
            }
            if (touchDrivesPointer()) return
            cursorResyncIdle = if (alignCursorToGuest()) 0 else cursorResyncIdle + 1
            if (!cursorVisible || pointerLocked) return
            if (cursorResyncIdle > CURSOR_RESYNC_IDLE_TICKS) return
            uiHandler.postDelayed(this, 60)
        }
    }

    private fun alignCursorToGuest(): Boolean {
        if (pointerLocked || !CompositorHost.isStarted) return false
        if (!WaylandCompositor.nativeCursorInputPos(cursorPosBuf)) return false
        if (outputView().width <= 0 || outputView().height <= 0) return false
        val rect = pointerSurfaceRect() ?: return false
        val x = rect.left + cursorPosBuf[0] / InputSpace.WIDTH.toFloat() * rect.width()
        val y = rect.top + cursorPosBuf[1] / InputSpace.HEIGHT.toFloat() * rect.height()
        if (kotlin.math.abs(x - cursorPos.x) < 0.75f && kotlin.math.abs(y - cursorPos.y) < 0.75f) return false
        cursorPos = androidx.compose.ui.geometry.Offset(x, y)
        return true
    }
    private val uiHandler = Handler(Looper.getMainLooper())
    private var pendingBackAction: Runnable? = null
    private val backQamInput = com.droidhost.launcher.input.BackQamInput(
        setPressed = { padBridge?.setBackQamPressed(it) },
        onTap = { performBackAction(double = it) },
        doubleTapMs = { backDoubleTapMs.toLong() },
        onCancel = { padBridge?.cancelBackQam() },
        holds = { backHold },
    )
    private val mouseBackInput = com.droidhost.launcher.input.MouseBackInput(
        sendRight = { down -> heldButtons.set(32, PointerGestures.BTN_RIGHT, down) },
        mouseAttached = ::externalMouseAttached,
    )
    private var lastExternalMouse: InputDevice? = null
    private var drawerDirectionKey = KeyEvent.KEYCODE_UNKNOWN
    private var drawerDirectionDownTime = 0L
    private var drawerDirectionDeviceId = -1
    private var drawerDirectionRepeatCount = 0
    private val drawerFirstRepeatDelayMs = ViewConfiguration.getKeyRepeatTimeout().toLong()
    private val drawerSlowRepeatIntervalMs = maxOf(
        ViewConfiguration.getKeyRepeatDelay().toLong(), DRAWER_SLOW_REPEAT_FLOOR_MS,
    )
    private val drawerDirectionRepeat = object : Runnable {
        override fun run() {
            if (drawerDirectionKey == KeyEvent.KEYCODE_UNKNOWN) return

            val now = SystemClock.uptimeMillis()
            val heldMs = now - drawerDirectionDownTime
            val progress = ((heldMs - drawerFirstRepeatDelayMs).toFloat() / DRAWER_REPEAT_ACCELERATION_MS)
                .coerceIn(0f, 1f)
            val intervalMs = (
                drawerSlowRepeatIntervalMs +
                    (DRAWER_FAST_REPEAT_INTERVAL_MS - drawerSlowRepeatIntervalMs) * progress
                ).toLong()

            dispatchDrawerKey(KeyEvent.ACTION_DOWN, ++drawerDirectionRepeatCount, now)
            uiHandler.postDelayed(this, intervalMs)
        }
    }
    private val resumeKeysDown = mutableSetOf<Pair<Int, Int>>()
    private val drawerShortcutKeysDown = mutableSetOf<Pair<Int, Int>>()

    private var drawerOpenState by mutableStateOf(false)
    private var typingReturnMode: SecondScreenMode? = null
    private var drawerDocked by mutableStateOf(false)
    private var drawerPinned by mutableStateOf(false)
    private var drawerLayerOpen = false
    private var drawerBackRequests by mutableIntStateOf(0)
    private var drawerOpen: Boolean
        get() = drawerOpenState
        set(value) {
            if (value == drawerOpenState) {
                if (!value && drawerPinned) {
                    drawerPinned = false
                    if (drawerDocked) closeDockedMenu()
                }
                return
            }
            drawerLayerOpen = false
            drawerPinned = false
            if (value) drawerDocked = dockDrawer() && openDockedMenu()
            drawerOpenState = value
            if (!value && drawerDocked) closeDockedMenu()
        }
    private var quitFrom by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    private var quitFlooded = false
    private var leaving by mutableStateOf(false)
    private var closeAtOnce = false
    private var drawerComponents by mutableStateOf<ComponentsManager.Snapshot?>(null)
    private var drawerDefaultProton by mutableStateOf<String?>(null)
    private val drawerComponentMenu by lazy { ComponentsMenu(this, uiHandler) }
    private var drawerGameProfileId by mutableStateOf<Long?>(null)
    private var drawerGameProfileSelectionMade = false
    private var fpsLimit by mutableStateOf(SessionState.fpsLimit)

    private fun noSteamSession(): Boolean = (SessionState.mode == SessionService.MODE_RUN &&
        SessionState.program in setOf(
            com.droidhost.launcher.session.NoSteamLaunch.PROTON_RUN, com.droidhost.launcher.session.NoSteamLaunch.EPIC,
            com.droidhost.launcher.session.NoSteamLaunch.BATTLENET,
        )) || SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()
    private val drawerGameInventory = GameProfileInventoryCache<Library.SteamGame>()
    @Volatile private var drawerGameInventoryRevision = 0L
    private var drawerGameFexPresetSaving by mutableStateOf(false)
    private var drawerGameNoSteamSaving by mutableStateOf(false)
    private val drawerGameProfileFollowState = GameProfileFollowState()
    private data class DrawerGameProfileRefresh(
        val followsSteam: Boolean,
        val requestedAppId: Long?,
        val inventoryRevision: Long,
    )
    private data class DrawerGameProfileResult(
        val profiles: List<Pair<Long, String>>,
        val selectedAppId: Long?,
        val profile: SelectedGameProfile?,
        val error: Exception? = null,
    )
    private var drawerGameProfileRefresh by mutableStateOf(GameProfileRefreshState<DrawerGameProfileResult>())
    private val drawerGameProfileRefreshes = LatestRequestCoordinator<DrawerGameProfileRefresh>()
    private var drawerPage by mutableStateOf(SessionDrawerPage.CONTROLLER)
    private var drawerControllerActive by mutableStateOf(false)
    private var backHold by mutableStateOf(true)
    private var backActionsInverted by mutableStateOf(false)
    private var backDoubleTapMs by mutableStateOf(500)
    private var lowLatency by mutableStateOf(true)
    private var evdevMouseOn by mutableStateOf(false)
    private var directCursorOn by mutableStateOf(false)
    private var mouseWriter: com.droidhost.launcher.input.FakeInputWriter? = null
    private var evdevMouseActive = false
    private var lastMouseX = Float.NaN
    private var lastMouseY = Float.NaN
    private var padType by mutableStateOf(SessionPrefs.CONTROLLER_DECK)
    private var pcKeyboardOpen by mutableStateOf(false)
    private var achievementsInFront by mutableStateOf<AchievementsInFront?>(null)
    private var achievementsOpen by mutableStateOf(false)
    private var hudOn by mutableStateOf(true)
    private var hudConfig by mutableStateOf<Map<String, String>>(emptyMap())
    private var hudColor by mutableStateOf(SessionPrefs.HUD_COLOR_MINT)
    private var hudOpacity by mutableStateOf(SessionPrefs.HUD_OPACITY_DEFAULT)
    private var orientation by mutableStateOf(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    private var safeAreaMode by mutableStateOf(SessionPrefs.SAFE_AREA_INSET)
    private var upscaler by mutableStateOf(0)
    private var upscaleSharpness by mutableStateOf(75)
    private var effects by mutableStateOf(ScreenEffects.OFF)
    private var cardboard by mutableStateOf(Cardboard.OFF)
    private var headTracker: HeadTracker? = null
    private var steamVrStatus by mutableStateOf<SteamVr.Status?>(null)
    private var steamVrSwitchedPicture by mutableStateOf(false)
    private var steamVrSeenRunning = false
    private val steamVrRecovery by lazy { com.droidhost.launcher.gpu.SteamVrRecovery(this) {
        resumed && !ended && SessionState.running && !isInPictureInPictureMode
    } }
    private var activeCardboard = Cardboard.OFF
    private var glasses by mutableStateOf(Glasses.state.value)
    private var glassesSettings by mutableStateOf(Glasses.settings.value)
    private var glassesScreen: GlassesScreen? = null
    private var glassesOutputActive by mutableStateOf(false)
    private var bottomGame: com.droidhost.launcher.ui.BottomGameScreen? = null
    private var bottomOutputActive by mutableStateOf(false)
    private val topDesktopKeys = mutableSetOf<Pair<Int, Int>>()
    private var bottomRecoveries = 0
    private var gameOnBottom by mutableStateOf(SessionState.gameOnBottom)
    private var bottomSwapAvailable by mutableStateOf(false)
    private var pausedFrame by mutableStateOf<com.droidhost.launcher.ui.PausedFrame?>(null)
    private var pausedFrameWanted = false
    private var pauseAnimated by mutableStateOf(false)
    private var trackingRecovery by mutableStateOf<TrackingRecovery?>(null)
    private var glasses3dForVr = false
    private var ended = false
    private var glassesPresent = false
    private var steamVrAutoTried = false
    private var steamVrInstallTried = false
    @Volatile private var steamVrRequestGeneration = 0L
    private var headTracking by mutableStateOf(false)
    private var glassesSlot by mutableStateOf(0)
    private var glassesKey: List<Any?> = emptyList()
    private val glassesScope = kotlinx.coroutines.MainScope()
    private val hasRotationSensor by lazy {
        (getSystemService(SENSOR_SERVICE) as android.hardware.SensorManager).let {
            it.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: it.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
        } != null
    }
    private val cardboardPrefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == SessionPrefs.CARDBOARD_KEY) uiHandler.post { applyCardboard(SessionPrefs.cardboard(this)) }
    }
    private val shortcutPrefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == PhysicalShortcuts.KEY) {
            physicalShortcuts.bindings = PhysicalShortcuts.read(this)
        }
    }
    private var textureAnisotropy by mutableStateOf(0)
    private var textureLodBias by mutableStateOf(TextureFiltering.LOD_BIAS_OFF)
    private var drawerTextureAnisotropy by mutableStateOf<Int?>(null)
    private var drawerTextureLodBias by mutableStateOf<String?>(null)
    private var lossless by mutableStateOf(Lossless.State.NONE)
    private val pickLossless = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) InAppFilePicker.pickedFile(r.data)?.let { importLossless(it) }
    }
    private var frameGen by mutableStateOf(FrameGen.Mode.OFF)
    private var frameGenActiveGameId by mutableStateOf<Long?>(null)
    private var frameGenActiveGameName by mutableStateOf<String?>(null)
    private var frameGenHasGameOverride by mutableStateOf(false)
    private var frameGenPip = false
    private val frameGenRequests = java.util.concurrent.atomic.AtomicInteger()
    private val frameGenActivityGeneration = synchronized(frameGenGlobalLock) {
        frameGenGlobalGeneration.incrementAndGet()
    }
    @Volatile private var frameGenActivityActive = true
    private val frameGenForcePending = java.util.concurrent.atomic.AtomicBoolean()
    @Volatile private var frameGenInventoryIds: Set<Long>? = null
    @Volatile private var frameGenInventoryRevision = -1L
    private val frameGenInventoryLock = Any()
    @Volatile private var frameGenInventoryLastAttemptAt = 0L
    private val frameGenInventoryRetryScheduled = java.util.concurrent.atomic.AtomicBoolean()
    private val frameGenInventoryRefreshScheduled = java.util.concurrent.atomic.AtomicBoolean()

    @Volatile private var appliedFrameGenMode: FrameGen.Mode? = null
    @Volatile private var appliedFrameGenHz: Float? = null
    private var fexPreset by mutableStateOf("")
    private var suspendPolicy by mutableStateOf(SessionPrefs.SUSPEND_MANUAL)
    private var steamDownloadsInBackground by mutableStateOf(false)
    private var oscMode by mutableStateOf(SessionPrefs.OSC_AUTO)
    private var onScreenButtonsVisible by mutableStateOf(false)
    private var secondScreenMode by mutableStateOf(SessionState.secondScreenMode)
    private var secondScreenDisplays by mutableStateOf<List<SecondScreenDisplay>>(emptyList())
    private var selectedSecondScreenDisplay by mutableStateOf(SessionState.secondScreenDisplay)
    private var started = false
    private var dualControlsProvisional: Boolean
        get() = SessionState.secondScreenProvisional
        set(value) { SessionState.secondScreenProvisional = value }
    private var sessionActivityDisplayId = Display.DEFAULT_DISPLAY
    private lateinit var displayManager: DisplayManager
    private var secondScreenPresentation: SecondScreenPresentation? = null
    private val inputWindowDisplays = mutableListOf<Int>()
    private val bottomScreenListener: () -> Unit = {
        if (secondScreenPresentation?.display?.displayId?.let(com.droidhost.launcher.input.DualScreen::taken) == true) closeSecondScreen(reset = false)
        updateBottomGame()
        refreshSecondScreenDisplays()
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            notifyActivityDisplayStateChanged(displayId)
            refreshSecondScreenDisplays()
        }
        override fun onDisplayRemoved(displayId: Int) {
            if (refreshActivityDisplayId() && started) {
                SessionService.setActivityDisplay(this@SessionActivity, sessionActivityDisplayId)
            }
            refreshSecondScreenDisplays()
        }
        override fun onDisplayChanged(displayId: Int) {
            notifyActivityDisplayStateChanged(displayId)
            followPanelRefresh(displayId)
            updateBottomGame()
            refreshSecondScreenDisplays()
        }
    }

    @Suppress("DEPRECATION")
    private fun currentActivityDisplayId(): Int = windowManager.defaultDisplay.displayId

    private fun refreshActivityDisplayId(): Boolean {
        val current = if (Build.VERSION.SDK_INT >= 30) display?.displayId ?: currentActivityDisplayId()
            else currentActivityDisplayId()
        val changed = sessionActivityDisplayId != current
        sessionActivityDisplayId = current
        SessionState.activityDisplayId = current
        return changed
    }

    private fun notifyActivityDisplayStateChanged(changedDisplayId: Int) {
        val changed = refreshActivityDisplayId()
        if (started && (changed || changedDisplayId == sessionActivityDisplayId)) {
            SessionService.setActivityDisplay(this, sessionActivityDisplayId)
        }
    }

    private val refreshSettingObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            applyOutputPacing()
        }
    }

    private fun followPanelRefresh(displayId: Int) {
        if (!CompositorHost.isStarted) return
        val output = bottomGame?.takeIf { bottomOutputActive }?.display ?: glassesScreen?.display
            ?: (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return
        if (output.displayId != displayId) return
        applyOutputPacing()
    }
    private var isHomeApp by mutableStateOf(false)
    private var androidApps by mutableStateOf<List<HomeApp.LaunchableApp>>(emptyList())

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            logInputDevice("connected", deviceId)
            joyConVr?.refresh()
            padBridge?.syncConnectedControllers()
            refreshControls()
            updatePointerCapture()
            requestRelativeMouse()
            updateHandCamera()
            refreshSecondScreenDisplays()
        }
        override fun onInputDeviceRemoved(deviceId: Int) {
            physicalShortcuts.onDeviceRemoved(deviceId)
            Log.i(TAG, "input device $deviceId disconnected")
            dropMouseCursor()
            backQamInput.onDeviceRemoved(deviceId)
            mouseBackInput.onDeviceRemoved(deviceId)
            joyConVr?.refresh()
            physicalInputBindings?.disconnected(deviceId)
            padBridge?.onDeviceRemoved(deviceId)
            if (::padMouse.isInitialized) padMouse.reset()
            refreshControls()
            updatePointerCapture()
            requestRelativeMouse()
            updateHandCamera()
            refreshSecondScreenDisplays()
        }
        override fun onInputDeviceChanged(deviceId: Int) {
            joyConVr?.refresh()
            refreshControls()
            requestRelativeMouse()
            refreshSecondScreenDisplays()
        }
    }

    private var runtimeRemovalBlocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AgentGuest.readyListener = agentReadyListener
        com.droidhost.launcher.agent.AgentAttachments.gameFrame = gameFrame
        if (com.droidhost.launcher.runtime.LinuxRuntimeInstaller.isRemoving() ||
            com.droidhost.launcher.runtime.LinuxRuntimeInstaller.isMaintaining()) {
            runtimeRemovalBlocked = true
            android.widget.Toast.makeText(this, R.string.session_wait_removal, android.widget.Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (savedInstanceState == null && SessionState.installing != null && !SessionState.running) {
            runtimeRemovalBlocked = true
            android.widget.Toast.makeText(this, R.string.main_wait_desktop_install, android.widget.Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (!SessionState.running && SessionState.phase in setOf(SessionPhase.IDLE, SessionPhase.FAILED)) {
            val mode = intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionService.MODE_STEAM
            SessionState.programArgs = intent.getStringArrayExtra(SessionService.EXTRA_PROGRAM_ARGS)?.toList().orEmpty()
            SessionEvents.begin(this, mode, SessionPaths.label(mode, intent.getStringExtra(SessionService.EXTRA_PROGRAM)))
            SessionState.secondScreenAutoOpened = false
            SessionState.secondScreenProvisional = false
            SessionState.secondScreenAutomatic = false
            SessionState.gameOnBottom = false
            gameOnBottom = false
        }
        if (!SessionState.running && SessionState.phase in setOf(SessionPhase.IDLE, SessionPhase.FAILED)) {
            SessionState.program = intent.getStringExtra(SessionService.EXTRA_PROGRAM)
            SessionState.programArgs = intent.getStringArrayExtra(SessionService.EXTRA_PROGRAM_ARGS)?.toList().orEmpty()
            SessionState.machineId = intent.getStringExtra(SessionService.EXTRA_MACHINE)
            SessionState.steamUi = intent.getStringExtra(SessionService.EXTRA_STEAM_UI)
            SessionState.steamUrl = intent.getStringExtra(SessionService.EXTRA_STEAM_URL)
            SessionState.steamVr = intent.getBooleanExtra(EXTRA_STEAMVR, false)
        } else if (intent.getBooleanExtra(EXTRA_STEAMVR, false) && SessionState.mode == SessionService.MODE_STEAM) {
            SessionState.steamVr = true
        }
        if (SessionState.steamVr) Glasses.prepareSteamVrStart()
        if (intent.action == SessionService.ACTION_AGENT_START) {
            SessionEvents.record("agent.start_requested", mapOf("mode" to SessionState.mode))
        }
        com.droidhost.launcher.gpu.SteamVrHealth.begin(this, SessionState.sessionId)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!SessionState.running) {
            SessionState.fpsLimit = 0
            fpsLimit = 0
        }
        applyOutputPacing()
        if (!SessionState.running) {
            SessionState.followScreen = followChoice()
            SessionState.followScale = followScale()
        }
        applyFollowOrientation(resources.configuration)
        goFullscreen()
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        displayManager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        refreshSecondScreenDisplays()

        if (!LinuxRuntime.isInstalled(this)) Log.i(TAG, "the Linux runtime is not installed; the loading screen installs it")

        val root = object : FrameLayout(this) {
            override fun dispatchCapturedPointerEvent(event: MotionEvent): Boolean =
                onCapturedPointer(event) || super.dispatchCapturedPointerEvent(event)
            override fun dispatchPointerCaptureChanged(hasCapture: Boolean) {
                super.dispatchPointerCaptureChanged(hasCapture)
                Log.i(TAG, "pointer capture " + if (hasCapture) "on" else "off")
                if (!hasCapture) {
                    releaseHeldGuestInput()
                    uiHandler.postDelayed(::updatePointerCapture, 250)
                }
            }
        }
        sessionRoot = root
        surfaceView = SurfaceView(this)
        surfaceView.holder.addCallback(this)
        root.addView(surfaceView)
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) uiHandler.post { applyUnfoldedControls(); refreshKeyToolbar() }
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            uiHandler.post { applySafeArea("insets-change") }
            androidx.core.view.ViewCompat.onApplyWindowInsets(v, insets)
        }

        val bridge = PadBridge(File(LinuxRuntime.sessionRoot(this), "dev/input"))
        bridge.setStickDeadZone(ControllerPrefs.deadZone(this))
        bridge.setBuiltinPad(SessionState.mode != SessionService.MODE_STEAM || SessionPrefs.builtinPad(this))
        padBridge = bridge
        inputRouter = InputRouter(inputOutput).also { bridge.setInputRouter(it); DeckControls.setRouter(it); physicalInputBindings = com.droidhost.launcher.input.PhysicalInputBindings(it) }
        refreshInputProfile()
        bridge.setOnChordInput(backQamInput::onChordInput)
        SessionState.padBridge = bridge
        if (Build.VERSION.SDK_INT >= 31) {
            val vr = com.droidhost.launcher.input.JoyConVr(this, File(filesDir, ".wayland-rt/${com.droidhost.launcher.input.JoyConVr.FILE}")) { taken, released ->
                if (joyConVr == null) return@JoyConVr
                taken.forEach(bridge::onDeviceRemoved)
                if (released.isNotEmpty()) bridge.syncConnectedControllers()
                updateHandCamera()
            }
            bridge.setExcluded(vr::owns)
            joyConVr = vr
        }
        SteamControllerBle.listener = { uiHandler.post { updatePadMotion(); refreshControls() } }
        steamController = SteamControllerBle(this, inputRouter).also { it.start() }
        padMotion = com.droidhost.launcher.input.PadMotion(this) {
            @Suppress("DEPRECATION")
            (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay)?.rotation ?: android.view.Surface.ROTATION_0
        }
        SessionState.deckPadListener = deckPadListener
        openDeckRing("activity created")
        bridge.setOnPlayerInput(::onPadInput)
        onScreenControls = OnScreenControls(this, bridge).also { controls ->
            controls.updateLayout(primaryInputLayout)
            controls.onTouchMiss = miss@{ event ->
                if (!gestureTouchStreamGate.accepts(GestureTouchStreamGate.Source.ON_SCREEN_CONTROLS, event)) return@miss
                event.offsetLocation(controls.left - surfaceView.left.toFloat(), controls.top - surfaceView.top.toFloat())
                onTouchEvent(event)
            }
            root.addView(controls)
        }
        keyboard = KeyboardHost(this).also { host ->
            host.onImeChanged = { updateDesktopKeyboardButton() }
            host.onImeHeightChanged = { applyImeHeight(it) }
            host.onCommitText = { deliverGuestText(it) }
            host.shortcutActive = { heldKeys.anyDown(29, 97, 56, 100, 125, 126) }
            secureKeyboard = SessionPrefs.secureKeyboard(this)
            host.setSecureKeyboard(secureKeyboard)
            root.addView(host)
        }
        desktopKeyboardButton = com.droidhost.launcher.input.DesktopKeyboardButton(this) { keyboard?.show() }
            .also { root.addView(it) }
        touchpad = TouchpadGestures(PointerGestures.slop(this), pointerListener)
        directTouchHold = DirectTouchHold(PointerGestures.slop(this), pointerListener, directTouchSink)
        touchSlop = PointerGestures.slop(this)
        threeFingerTap = com.droidhost.launcher.input.ThreeFingerTap(PointerGestures.slop(this) * 2)
        twoFingerGestures = com.droidhost.launcher.input.TwoFingerGestures(PointerGestures.slop(this) * 2,
            object : com.droidhost.launcher.input.TwoFingerGestures.Listener {
                override fun cancelTouch() {
                    WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
                    directTouchHold.cancel()
                    scrollRestX = 0f
                    scrollRestY = 0f
                }
                override fun replay(event: MotionEvent) {
                    drawnRect()?.let { forwardTouch(event, it) }
                }
                override fun rightClick(x: Float, y: Float) {
                    pointerListener.onLongPress()
                    pointerListener.onButton(PointerGestures.BTN_RIGHT, true, x, y)
                    surfaceView.postDelayed({ pointerListener.onButton(PointerGestures.BTN_RIGHT, false, x, y) }, 50L)
                }
                override fun scrollStart(x: Float, y: Float) = scrollListener.onMove(x, y)
                override fun scroll(dx: Float, dy: Float) = fingerScroll(dx, dy)
                override fun scrollEnd() = fingerScrollEnd()
            })
        touchscreenGestures = TouchscreenGestures(
            ViewConfiguration.get(this).scaledTouchSlop.toFloat(), gestureOutput,
        )
        refreshGestureConfig()
        root.isMotionEventSplittingEnabled = true
        surfaceView.setOnTouchListener { _, event ->
            if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
                false
            } else if (!gestureTouchStreamGate.accepts(GestureTouchStreamGate.Source.SURFACE, event)) {
                false
            } else {
                // The listener receives surface-local coordinates, but onTouchEvent and the
                // picture rect work in the root frame; shift to root for the call, then restore
                // so the dispatcher's coordinate bookkeeping stays intact. Gesture detectors
                // copy the event during the call, so they keep the root-framed coordinates.
                val dx = surfaceView.left.toFloat()
                val dy = surfaceView.top.toFloat()
                event.offsetLocation(dx, dy)
                val handled = onTouchEvent(event)
                event.offsetLocation(-dx, -dy)
                handled
            }
        }
        padMouse = PadMouse(padMouseListener)
        bridge.setTouchRoute(object : PadBridge.TouchRoute {
            override fun active(): Boolean = if (Looper.myLooper() == Looper.getMainLooper()) padMouseMode() else padMouseOn
            override fun accept(state: PadState) {
                if (Looper.myLooper() == Looper.getMainLooper()) padMouse.onTouchPad(state)
                else PadState().also { it.copyFrom(state) }.let { copy -> uiHandler.post { padMouse.onTouchPad(copy) } }
            }
        })
        scrollTouch = ScrollTouchGestures(PointerGestures.slop(this),
            android.view.ViewConfiguration.get(this).scaledMinimumFlingVelocity.toFloat(), scrollListener)
        applyPlatformPointer(appUiOwnsPointer())

        loading = LoadingState(this, steam = loadingMode() == SessionService.MODE_STEAM)
        if (!SessionState.running) {
            val repair = intent.getBooleanExtra(EXTRA_REPAIR_RUNTIME, false)
            intent.removeExtra(EXTRA_REPAIR_RUNTIME)
            val needRuntime = repair || com.droidhost.launcher.runtime.LinuxRuntimeInstaller.installedVersion(this) == null
            val needResume = !needRuntime && com.droidhost.launcher.runtime.DesktopCatalog.interrupted(this).isNotEmpty()
            val desktopMode = intent.getStringExtra(SessionService.EXTRA_MODE) == SessionService.MODE_DESKTOP
            // The desktop auto-install only fits the shared runtime. A VM machine runs in its own
            // rootfs and carries its own desktop, so it must not trigger an install into the shared one.
            val sessionMachine = if (desktopMode)
                intent.getStringExtra(SessionService.EXTRA_MACHINE) ?: com.droidhost.launcher.vm.VmStore.load(this)?.id
            else null
            val needDesktop = desktopMode &&
                com.droidhost.launcher.vm.VmRuntime.ownRootfs(this, sessionMachine) == null &&
                (repair || !com.droidhost.launcher.runtime.DesktopCatalog.desktopInstalled(this))
            val program = intent.getStringExtra(SessionService.EXTRA_PROGRAM)
            val protonUser = (intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionService.MODE_STEAM) == SessionService.MODE_STEAM ||
                program == com.droidhost.launcher.runtime.BattleNet.PROGRAM || program == com.droidhost.launcher.session.NoSteamLaunch.PROTON_RUN
            val needProton = protonUser && com.droidhost.launcher.runtime.DesktopCatalog.protonSeedNeeded(this)
            if (needRuntime || needResume || needDesktop || needProton) installThenStart(needRuntime, needDesktop, needProton, needResume)
        }
        hud = DroidHostHudHost(this)
        hud.onConfigChanged = { hudConfig = DroidHostHudConfig.load(this) }
        hud.passesTouchAt = ::controlTakesTouchAt
        hud.attach(root, root.childCount)
        memoryHud = com.droidhost.launcher.session.MemoryHud(this)
        hud.onPresentingWindowChanged = {
            CompositorHost.rearmFrameGen { applyFrameGen(force = true) }
        }
        if (SessionState.running && SessionState.firstFrameSeen) {
            loading.visible = false
            hud.start()
            memoryHud.start()
        }
        readPrefs()
        safeAreaMask = SafeAreaCornerMask(this).also { root.addView(it) }
        applySafeArea("session-enter")

        intent.getIntExtra(com.droidhost.launcher.ui.EXTRA_FLOOD, 0).takeIf { it != 0 && loading.visible }?.let {
            floodColor = it
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(it))
        }
        sessionOverlay = createSessionOverlay()
        root.addView(object : FrameLayout(this) {
            override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): android.view.PointerIcon? =
                if (platformPointerShown == true) super.onResolvePointerIcon(event, pointerIndex) else null
        }.apply { addView(sessionOverlay) })
        setContentView(root)
        glassesScope.launch { Glasses.state.collect {
            glasses = it
            onGlassesChanged()
            updateJoyConTracking()
            updateHandCamera()
        } }
        glassesScope.launch { Glasses.settings.collect {
            glassesSettings = it
            onGlassesChanged()
            updateJoyConTracking()
            updateHandCamera()
        } }
        glassesScope.launch { com.droidhost.launcher.handtracking.HandTracking.settings.collect { updateHandCamera() } }
        glassesScope.launch {
            var lastRunGameId: String? = null
            while (true) {
                updateTrackingRecovery()
                if (SessionState.mode == SessionService.MODE_RUN) {
                    val gameId = SessionState.gameId
                        ?.takeIf { it.toLongOrNull() != null }
                        ?: intent.getStringExtra(SessionService.EXTRA_GAME_ID)
                            ?.takeIf { it.toLongOrNull() != null }
                    if (gameId != lastRunGameId) {
                        lastRunGameId = gameId
                        if (drawerGameProfileFollowState.followsSteam) {
                            loadFrameGenFor(gameId?.toLongOrNull())
                        }
                        applyFrameGen()
                    }
                } else {
                    lastRunGameId = null
                }
                kotlinx.coroutines.delay(100)
            }
        }
        glassesScope.launch {
            while (true) {
                if (SessionState.running && SessionState.mode == SessionService.MODE_STEAM &&
                    (SessionState.steamVr || steamVrStatus == SteamVr.Status.RUNNING)) {
                    val lost = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.droidhost.launcher.gpu.SteamVrHealth.deviceLost()
                    }
                    if (lost) steamVrRecovery.detected()
                }
                kotlinx.coroutines.delay(2000)
            }
        }
        pip = com.droidhost.launcher.session.SessionPipController(this, ::pipBounds, ::showPipUi)
        surfaceView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> pip.refresh() }
        pip.refresh()
        handleHomeGuideIntent(intent)

        updateOnScreenControls()
        WaylandCompositor.setFirstFrameListener(firstFrameListener)
        WaylandCompositor.setPointerLockListener(pointerLockListener)
        SessionEvents.markReadyIfPossible()
        SessionState.endListener = endListener
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (pipUi) return
                when {
                    ::loading.isInitialized && loading.ended -> finish()
                    inputSettingsOpen -> inputSettingsOpen = false
                    drawerOpen -> drawerOpen = false
                    achievementsOpen -> closeAchievements()
                    pcKeyboardOpen -> pcKeyboardOpen = false
                    else -> routeBackAction()
                }
            }
        })
        watchSession()
    }

    private fun createSessionOverlay(): ComposeView = ComposeView(this).apply {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        setContent {
            val uiPointer = appUiOwnsPointer()
            androidx.compose.runtime.SideEffect {
                com.droidhost.launcher.glasses.GlassesMenuMirror.setSessionMenuVisible(this@SessionActivity,
                    (drawerOpen || achievementsOpen || pcKeyboardOpen) && !pipUi && steamVrStatus != SteamVr.Status.RUNNING)
            }
            androidx.compose.runtime.SideEffect { applyPlatformPointer(uiPointer) }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { com.droidhost.launcher.glasses.GlassesMenuMirror.setSessionMenuVisible(this@SessionActivity, false) }
            }
            androidx.compose.runtime.LaunchedEffect(drawerOpen, pcKeyboardOpen, achievementsOpen, inputSettingsOpen, pipUi, bottomOutputActive) { updatePointerCapture() }
            androidx.compose.runtime.LaunchedEffect(bottomOutputActive) { hud.setHidden(pipUi || bottomOutputActive) }
            androidx.compose.runtime.LaunchedEffect(pipUi) {
                hud.setHidden(pipUi || bottomOutputActive)
                applyOutputPacing()
                if (pipUi != frameGenPip) {
                    frameGenPip = pipUi
                    if (::surfaceView.isInitialized) applyFrameGen()
                }
            }
            androidx.compose.runtime.LaunchedEffect(AgentGuest.steamKeyboard) { updateOnScreenControls() }
            androidx.compose.runtime.LaunchedEffect(AgentGuest.desktopTextField) { onDesktopTextField(AgentGuest.desktopTextField) }
            androidx.compose.runtime.LaunchedEffect(AgentGuest.gameTextField, AgentGuest.gameProgram) { onGameTextField(AgentGuest.gameTextField) }
            androidx.compose.runtime.LaunchedEffect(wowChat.request) { placeWowChat() }
            androidx.compose.runtime.LaunchedEffect(pipUi, pcKeyboardOpen) { updateDesktopKeyboardButton() }
            val keyboardRequestsSeen = androidx.compose.runtime.remember { intArrayOf(AgentGuest.keyboardRequests) }
            androidx.compose.runtime.LaunchedEffect(AgentGuest.keyboardRequests) {
                if (AgentGuest.keyboardRequests != keyboardRequestsSeen[0]) {
                    keyboardRequestsSeen[0] = AgentGuest.keyboardRequests
                    openBottomKeyboard()
                }
            }
            val keyboardDismissalsSeen = androidx.compose.runtime.remember { intArrayOf(AgentGuest.keyboardDismissals) }
            androidx.compose.runtime.LaunchedEffect(AgentGuest.keyboardDismissals) {
                if (AgentGuest.keyboardDismissals != keyboardDismissalsSeen[0]) {
                    keyboardDismissalsSeen[0] = AgentGuest.keyboardDismissals
                    secondScreenPresentation?.closeFieldKeyboard()
                }
            }
            androidx.compose.runtime.LaunchedEffect(picturePosition, SessionState.running, pipUi, cardboard.enabled) { applyGameAlignment() }
            DroidHostTheme {
            if (pipUi) {
                if (SessionState.suspended) androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.Text(getString(R.string.pip_suspended),
                        color = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f)).padding(6.dp))
                }
            } else {
            com.droidhost.launcher.ui.FocusGlideHost(androidx.compose.ui.Modifier.fillMaxSize()) {
                CursorOverlay({ cursorPos }, cursorVisible && (!uiPointer || onlyPcKeyboardOpen()) && !bottomOutputActive,
                    resources.displayMetrics.density,
                    cursorImage, cursorHotX, cursorHotY, cursorImageScale)
                if (memoryHud.text.isNotEmpty()) HudText(memoryHud.text, hudColor, hudOpacity)
                if (bottomOutputActive && !loading.visible) SwappedTopPanel()
                val phonePanel = glassesOutputActive && !loading.visible && !drawerOpen && !pcKeyboardOpen
                if (phonePanel) GlassesPhonePanel(glasses, steamVrStatus == SteamVr.Status.RUNNING, headTracking)
                if (trackingRecovery != null && !drawerOpen && !pcKeyboardOpen && !loading.visible) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { com.droidhost.launcher.ui.TrackingRecoveryView(it) },
                        modifier = Modifier.fillMaxSize(),
                        update = { it.update(trackingRecovery, !glassesOutputActive && glasses.usable && glasses.sbs) },
                    )
                }
                if (!phonePanel && GlassesRendering.usesGlasses(glasses, glassesOutputActive, steamVrStatus == SteamVr.Status.RUNNING) &&
                    headTracking && !drawerOpen && !pcKeyboardOpen && !loading.visible) com.droidhost.launcher.ui.GlassesRecenterButton(
                    controllerSettings?.tint ?: android.graphics.Color.rgb(90, 160, 255), controllerSettings?.opacity ?: 100,
                    onRecenterJoyCons = if (steamVrStatus == SteamVr.Status.RUNNING &&
                        glasses.usesSpatialControllers(glassesSettings) && glassesSettings.joyConTracking)
                        joyConVr?.let { { it.recenter() } } else null,
                ) { headTracker?.recenter() }
                if (!phonePanel && glasses.present && !drawerOpen && !pcKeyboardOpen && !loading.visible) com.droidhost.launcher.ui.GlassesCornerButton(glassesSlot,
                    controllerSettings?.tint ?: android.graphics.Color.rgb(90, 160, 255), controllerSettings?.opacity ?: 100) {
                    drawerPage = com.droidhost.launcher.ui.SessionDrawerPage.GLASSES
                    drawerOpen = true
                }
                if (loading.visible) LoadingOverlay(
                    loading.step, loading.percent, loading.elapsed, loading.hint, loading.ended,
                    topic = loading.topic, readable = loading.readable,
                    title = loadingTitle(), steam = loadingMode() == SessionService.MODE_STEAM,
                    onCancel = { SessionService.stop(this@SessionActivity); finish() },
                    endedDetail = loading.endedDetail,
                    onRetry = { retrySession() },
                    onRepair = if (repairOffered) ({ repairRuntime() }) else null,
                    onShareLogs = { shareCurrentSessionLogs() },
                    onClose = { finish() },
                    flood = floodColor?.let { androidx.compose.ui.graphics.Color(it) },
                    onFlooded = {
                        floodColor = null
                        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
                    },
                )
                LaunchedEffect(AgentGuest.focusRevision, secondScreenDisplays.isNotEmpty(), drawerGameInventoryRevision) {
                    val nextGame = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        if (SessionState.mode == SessionService.MODE_RUN) SessionState.program?.let { "program:$it" }
                        else {
                            val snapshot = AgentGuest.focus(this@SessionActivity)
                            val focused = snapshot?.optLong("focusedApp")?.takeIf { it > 0 && it != 769L }
                            val windows = snapshot?.optJSONArray("focusableApps")
                            focused?.toString() ?: windows?.let { values ->
                                (0 until values.length()).map { values.optLong(it) }
                                    .filter { it > 0 && it != 769L }.distinct().singleOrNull()?.toString()
                            }
                        }
                    }
                    if (SessionState.mode == SessionService.MODE_STEAM) {
                        val target = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val games = LibraryCache.load(this@SessionActivity)
                            val cachedIds = games.mapNotNull { it.profileKey.toLongOrNull() }.toSet()
                            val inventoryIds = synchronized(frameGenInventoryLock) {
                                frameGenInventoryIds
                            }.orEmpty()
                            val id = AgentGuest.activeSteamAppId(
                                this@SessionActivity, cachedIds + inventoryIds
                            )
                            val name = id?.let { activeId ->
                                games.firstOrNull { it.profileKey == activeId.toString() }?.name
                            }
                            id to name
                        }
                        if (target.first != frameGenActiveGameId) {
                            frameGenActiveGameId = target.first
                            if (drawerGameProfileFollowState.followsSteam) {
                                loadFrameGenFor(target.first)
                            }
                        }
                        frameGenActiveGameName = target.second
                    }
                    if (nextGame != gestureGame) {
                        if (nextGame != null) gameStarts++
                        gestureGame = nextGame
                        refreshGestureConfig()
                    }
                    if (
                        SessionState.mode == SessionService.MODE_STEAM &&
                        CompositorHost.isStarted
                    ) {
                        applyFrameGen()
                    }
                    if (secondScreenDisplays.isNotEmpty()) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { com.droidhost.launcher.session.TelemetryOutput.applyAutomatic(this@SessionActivity, nextGame) }
                    }
                }
                LaunchedEffect(drawerOpen, pcKeyboardOpen, achievementsOpen, gestureSettingsOpen, inputSettingsOpen, pipUi, SessionState.suspended, resumed, appTextFocus) {
                    updateOnScreenControls()
                    padBridge?.setInputEnabled(resumed && !drawerOpen && !pcKeyboardOpen && !achievementsOpen && !gestureSettingsOpen && !inputSettingsOpen && !pipUi && !appTextFocus && !SessionState.suspended)
                    if (drawerOpen || pcKeyboardOpen || achievementsOpen || gestureSettingsOpen || inputSettingsOpen || pipUi || appTextFocus || SessionState.suspended) {
                        backQamInput.cancel()
                        com.droidhost.launcher.input.HomeButtonShortcuts.cancel(this@SessionActivity)
                        cancelTouchGestures()
                    }
                }
                com.droidhost.launcher.ui.GestureFeedback(recognizedGesture)
                if (inputSettingsOpen) com.droidhost.launcher.ui.InputSettingsDialog(
                    onBack = { inputSettingsOpen = false; secondScreenPresentation?.refreshControls() },
                    onChanged = {
                        controllerSettings = ControllerPrefs.read(this@SessionActivity)
                        oscMode = SessionPrefs.oscMode(this@SessionActivity)
                        padBridge?.setStickDeadZone(ControllerPrefs.deadZone(this@SessionActivity))
                        joyConVr?.refresh()
                        onScreenControls?.reload()
                        refreshInputProfile()
                        refreshControls()
                    },
                )
                LaunchedEffect(Unit) {
                    val root = LinuxRuntime.rootDir(this@SessionActivity)
                    while (true) {
                        val ask = if (SessionState.running && SessionState.mode == SessionService.MODE_STEAM) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.droidhost.launcher.session.SteamImportPrompt.read(root) }
                        } else null
                        steamImportAsk = ask?.takeIf { it.token != steamImportAnswered }
                        kotlinx.coroutines.delay(1500)
                    }
                }
                steamImportAsk?.takeIf { !loading.visible }?.let { ask ->
                    androidx.compose.runtime.key(ask.token) {
                        com.droidhost.launcher.ui.SteamImportDialog(ask.games) { now ->
                            val root = LinuxRuntime.rootDir(this@SessionActivity)
                            Thread({
                                if (com.droidhost.launcher.session.SteamImportPrompt.answer(root, ask.token, now)) runOnUiThread {
                                    steamImportAnswered = ask.token
                                    if (steamImportAsk?.token == ask.token) steamImportAsk = null
                                }
                            }, "steam-import-answer").start()
                        }
                    }
                }
                if (wowChat.asking) com.droidhost.launcher.ui.WowChatChoiceDialog(wowChat)
                if (wowChatOnTop && wowChat.request != null) androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize().imePadding(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                ) { com.droidhost.launcher.ui.WowChatPanel(wowChat) }
                if (gestureSettingsOpen) com.droidhost.launcher.ui.TouchGestureDialog(
                    game = gestureGame,
                    onDismiss = { gestureSettingsOpen = false },
                    onSaved = { gestureSettingsOpen = false; refreshGestureConfig() },
                )
                androidx.compose.runtime.LaunchedEffect(drawerOpen) {
                    if (drawerOpen) {
                        syncLossless()
                        releasePads()
                        androidx.compose.runtime.withFrameNanos { }
                        val requested = focusDrawer()
                        Log.i(TAG, "drawer root focus requested=$requested docked=$drawerDocked")
                    } else {
                        releaseDrawerDirection()
                    }
                }
                val glassesVr = glasses.usable && glasses.canControl
                val steamVrRequested = SessionState.steamVr
                val pollSteamVr = SteamVr.shouldPoll(steamVrStatus, cardboard.enabled,
                    steamVrSwitchedPicture, glassesVr, steamVrRequested) || (drawerOpen && drawerPage == SessionDrawerPage.VR)
                LaunchedEffect(pollSteamVr) {
                    while (pollSteamVr) {
                        val request = steamVrRequestGeneration
                        val session = SessionState.sessionId
                        val now = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            SteamVr.status(this@SessionActivity)
                        }
                        if (request == steamVrRequestGeneration && session == SessionState.sessionId) onSteamVrStatus(now)
                        kotlinx.coroutines.delay(3000)
                    }
                }
                LaunchedEffect(drawerOpen, achievementsOpen, AgentGuest.focusRevision, StoreAchievements.revision) {
                    if (!drawerOpen && !achievementsOpen) return@LaunchedEffect
                    val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { resolveAchievementsInFront() }
                            .onFailure { Log.w(TAG, "achievements in front: ${it.javaClass.simpleName}") }.getOrNull()
                    }
                    achievementsInFront = found
                    if (found == null) achievementsOpen = false
                }
                androidx.compose.runtime.LaunchedEffect(pcKeyboardOpen) { if (pcKeyboardOpen) releasePads(); updateOnScreenControls() }
                LaunchedEffect(pcKeyboardOpen, drawerOpen, achievementsOpen) {
                    if (pcKeyboardOpen || drawerOpen || achievementsOpen) padMouse.reset()
                }
                if (keyToolbarVisible && !pcKeyboardOpen) com.droidhost.launcher.ui.SessionKeyToolbar(
                    bottomOffsetPx = toolbarBottomOffset(),
                    sendKey = { code, down -> if (CompositorHost.isStarted) sendGuestKey(code, down, 32) },
                    onToggleIme = { keyboard?.toggle() },
                    imeOpen = imeHeightPx > 0,
                    onPaste = { pasteToolbarText() },
                    config = quickConfigState(),
                    configActions = quickConfigActions(),
                    onHeightChanged = { keyToolbarHeightPx = it; layoutOutputForKeyboard() },
                )
                // The bar carries its own gear cell, so the standalone FAB only stands in when no bar is
                // shown; otherwise the right-edge column would cover the bottom-end FAB (Linus #7).
                if (landscapeFabVisible && !landscapeKeyBarVisible && !landscapeKeyBarExpanded && !pcKeyboardOpen && !loading.visible && !SessionState.suspended) {
                    val fabSafe = currentSafeInsets()
                    com.droidhost.launcher.ui.LandscapeControlsFab(
                        config = quickConfigState(),
                        actions = quickConfigActions(),
                        safeInsetRightPx = fabSafe.right,
                        safeInsetBottomPx = fabSafe.bottom,
                    )
                }
                // The drawer overlays the bar/FAB rather than hiding them: gating on drawerOpen would
                // dispose the bar, zero its width reserve and resize the guest (Linus 08:28 #6).
                if (landscapeKeyBarVisible && !pcKeyboardOpen && !loading.visible && !SessionState.suspended) {
                    val barSafe = currentSafeInsets()
                    com.droidhost.launcher.ui.SessionKeyBarVertical(
                        expanded = landscapeKeyBarExpanded,
                        onToggleExpanded = {
                            landscapeKeyBarExpanded = !landscapeKeyBarExpanded
                            SessionPrefs.setLandscapeKeyBarExpanded(this@SessionActivity, landscapeKeyBarExpanded)
                            refreshKeyToolbar()
                        },
                        sendKey = { code, down -> if (CompositorHost.isStarted) sendGuestKey(code, down, 32) },
                        onToggleIme = { keyboard?.toggle() },
                        imeOpen = imeHeightPx > 0,
                        onPaste = { pasteToolbarText() },
                        config = quickConfigState(),
                        configActions = quickConfigActions(),
                        safeInsetTopPx = barSafe.top,
                        safeInsetBottomPx = maxOf(barSafe.bottom, imeHeightPx),
                        safeInsetRightPx = barSafe.right,
                        onWidthChanged = { landscapeKeyBarWidthPx = it; layoutOutputForKeyboard() },
                    )
                }
                if (pcKeyboardOpen) com.droidhost.launcher.ui.PcKeyboard(
                    sendKey = { code, down -> if (CompositorHost.isStarted) sendGuestKey(code, down, 32) },
                    onAndroidKeyboard = { pcKeyboardOpen = false; keyboard?.toggle() },
                    onClose = { pcKeyboardOpen = false },
                    onHeightChanged = { pcKeyboardHeightPx = it; layoutOutputForKeyboard() },
                )
                if (!drawerDocked) SessionMenu(docked = false)
                LaunchedEffect(achievementsOpen) {
                    if (achievementsOpen) {
                        releasePads()
                        withFrameNanos { }
                        sessionOverlay.requestFocus()
                    }
                }
                achievementsInFront?.takeIf { achievementsOpen }?.let { inFront ->
                    SessionAchievements(inFront.game, inFront.title, onClose = ::closeAchievements)
                }
                com.droidhost.launcher.ui.AchievementNotificationOverlay()
                val autoResume = suspendPolicy == SessionPrefs.SUSPEND_AUTO || suspendPolicy == SessionPrefs.SUSPEND_NATIVE
                LaunchedEffect(SessionState.manualPause, SessionState.suspended) {
                    if (!SessionState.manualPause && !SessionState.suspended) pauseAnimated = false
                }
                SessionPausedOverlay(
                    suspended = SessionState.suspended && (!autoResume || SessionState.resumeFailed || SessionState.manualPause),
                    engaged = SessionState.resumeRequested || SessionState.resuming,
                    failures = SessionState.resumeFailures,
                    frame = pausedFrame,
                    animateIn = pauseAnimated,
                    title = pausedTitle(),
                    onResume = { SessionService.resume(this@SessionActivity) },
                    onFrameNeeded = ::requestPausedFrame,
                    onHidden = {
                        pausedFrame = null
                        pausedFrameWanted = false
                        pauseAnimated = false
                    },
                )
                if (leaving) com.droidhost.launcher.ui.FloodSpread(
                    com.droidhost.launcher.ui.LocalPalette.current.background,
                    ball = if (loading.visible) com.droidhost.launcher.ui.ThrobberSpot.ball else null,
                ) { completeLeave() }
                quitFrom?.let { from ->
                    val error = androidx.compose.material3.MaterialTheme.colorScheme.error
                    com.droidhost.launcher.ui.LaunchFlood(
                        from, onProgress = {},
                        fromColors = error to androidx.compose.ui.graphics.lerp(error, androidx.compose.ui.graphics.Color.Black, 0.12f),
                        cornerAtRest = 20.dp,
                    ) { finishFlooded() }
                }
            }
        }
        }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SessionMenu(docked: Boolean) {
        SessionDrawer(drawerOpen || (docked && drawerPinned), drawerPage, drawerControllerActive, onPageChange = { drawerPage = it }, docked = docked,
            backRequest = drawerBackRequests, onLayerChange = { drawerLayerOpen = it }, a = DrawerActions(
            steam = SessionState.mode == SessionService.MODE_STEAM,
            desktop = SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop(),
            systemPowerVr = com.droidhost.launcher.gpu.SystemVulkanDriver.usesDefault(
                SessionPrefs.linuxDriver(this@SessionActivity)),
            direct = noSteamSession(),
            title = if (SessionState.mode == SessionService.MODE_RUN)
                com.droidhost.launcher.frontend.Library.nameForProgram(SessionState.program) ?: getString(R.string.session_title_game) else null,
            isHomeApp = isHomeApp,
            androidApps = androidApps,
            hudOn = hudOn,
            hudConfig = hudConfig,
            orientation = orientation, upscaler = upscaler, upscaleSharpness = upscaleSharpness,
            safeAreaMode = safeAreaMode,
            effects = effects,
            cardboard = cardboard,
            cardboardSensor = hasRotationSensor,
            onCardboard = { c -> SessionPrefs.setCardboard(this@SessionActivity, c); applyCardboard(c) },
            onCardboardRecenter = { headTracker?.recenter() },
            glassesPresent = glasses.present,
            glassesOutput = glassesOutputActive,
            onGlassesRecenter = {
                headTracker?.recenter()
                com.droidhost.launcher.glasses.GlassesMenuMirror.recenter()
            },
            steamVr = steamVrStatus,
            immersiveSteamVr = com.droidhost.launcher.session.QuestExperimental.isSupported(),
            onSteamVr = { action -> steamVrAction(action) },
            textureAnisotropy = if (drawerGameProfileId == null) textureAnisotropy else drawerTextureAnisotropy,
            textureLodBias = if (drawerGameProfileId == null) textureLodBias else drawerTextureLodBias,
            frameGen = frameGen,
            frameGenTargetGameId = frameGenTargetGameId()?.toString(),
            frameGenTargetGameName = when {
                !drawerGameProfileFollowState.followsSteam ->
                    drawerGameProfileRefresh.data?.profiles
                        ?.firstOrNull { it.first == frameGenTargetGameId() }?.second
                SessionState.mode == SessionService.MODE_STEAM -> frameGenActiveGameName
                SessionState.mode == SessionService.MODE_RUN ->
                    com.droidhost.launcher.frontend.Library.nameForProgram(SessionState.program)
                else -> drawerGameProfileRefresh.data?.profiles
                    ?.firstOrNull { it.first == frameGenTargetGameId() }?.second
            },
            hasGameOverride = frameGenHasGameOverride,
            lossless = lossless,
            oscMode = oscMode, suspendPolicy = suspendPolicy,
            steamDownloadsInBackground = steamDownloadsInBackground, touchMode = touchMode,
            micAvailable = SessionState.micAvailable && !SessionState.suspended,
            micEnabled = SessionState.micEnabled,
            onMicEnabled = { SessionService.setMicEnabled(this@SessionActivity, it) },
            touchAuto = getString(if (usingTouchpad()) R.string.session_touch_auto_touchpad else R.string.session_touch_auto_direct),
            fexPreset = fexPreset,
            secondScreenMode = secondScreenMode,
            secondScreenNone = !bottomOutputActive && !dockDrawer(),
            gameOnBottom = bottomOutputActive,
            gameSwapAvailable = bottomSwapAvailable,
            onGameOnBottom = { on -> drawerOpen = false; putGameOnBottom(on) },
            dashboardAvailable = bottomPages().isNotEmpty(),
            desktopAvailable = com.droidhost.launcher.session.BottomDesktop.available(),
            secondScreenDisplays = secondScreenDisplays,
            selectedSecondScreenDisplay = selectedSecondScreenDisplay,
            onHud = { on -> SessionPrefs.setHudEnabled(this@SessionActivity, on); hudOn = on; hud.refresh() },
            onHudSetting = { key, value -> hudConfig = DroidHostHudConfig.set(this@SessionActivity, key, value); hud.applyConfig() },
            onHudOrder = { switches, order -> hudConfig = DroidHostHudConfig.choose(this@SessionActivity, switches, order); hud.applyConfig() },
            onHudReset = { hudConfig = DroidHostHudConfig.reset(this@SessionActivity); hud.applyConfig() },
            onHudOrderReset = { hudConfig = DroidHostHudConfig.clearOrder(this@SessionActivity); hud.applyConfig() },
            onHudExport = { exportHudDiagnostics() },
            onOrientation = { o -> applyOrientationChoice(o) },
            onSafeAreaMode = { m -> applySafeAreaChoice(m) },
            onUpscaler = { m ->
                SessionPrefs.setUpscaler(this@SessionActivity, m); upscaler = m
                WaylandCompositor.nativeSetUpscaler(m)
                WaylandCompositor.nativeSetLookName(ScreenEffectLooks.match(effects, m)?.name)
            },
            onUpscaleSharpness = { pct ->
                SessionPrefs.setUpscaleSharpness(this@SessionActivity, pct); upscaleSharpness = pct
                WaylandCompositor.nativeSetUpscaleSharpness(pct)
            },
            onEffects = { e ->
                SessionPrefs.setScreenEffects(this@SessionActivity, e); effects = e
                e.push(upscaler)
            },
            onTextureAnisotropy = { value ->
                drawerGameProfileId?.let { appId ->
                    SessionPrefs.setGameTextureAnisotropy(this@SessionActivity, appId.toString(), value)
                    drawerTextureAnisotropy = value
                } ?: value?.let {
                    SessionPrefs.setTextureAnisotropy(this@SessionActivity, it)
                    textureAnisotropy = it
                }
            },
            onTextureLodBias = { value ->
                drawerGameProfileId?.let { appId ->
                    SessionPrefs.setGameTextureLodBias(this@SessionActivity, appId.toString(), value)
                    drawerTextureLodBias = value
                } ?: value?.let {
                    SessionPrefs.setTextureLodBias(this@SessionActivity, it)
                    textureLodBias = it
                }
            },
            fpsLimit = fpsLimit,
            onFpsLimit = { fps ->
                SessionState.fpsLimit = fps
                fpsLimit = fps
                applyOutputPacing()
            },
            onFrameGenPick = { mode ->
                val appId = frameGenTargetGameId()

                if (appId == null) FrameGen.set(this@SessionActivity, mode)
                else FrameGen.setForGame(this@SessionActivity, appId.toString(), mode)
                loadFrameGenFor(appId)
                readPrefs()
                applyFrameGen(force = true)
            },
            onFrameGenReset = {
                val appId = frameGenTargetGameId()

                if (appId == null) FrameGen.clearGlobal(this@SessionActivity)
                else FrameGen.clearGame(this@SessionActivity, appId.toString())
                loadFrameGenFor(appId)
                readPrefs()
                applyFrameGen(force = true)
            },
            onImportLossless = {
                pickLossless.launch(InAppFilePicker.buildIntent(
                    this@SessionActivity, listOf("dll"), getString(R.string.lsfg_pick_title)))
            },
            onKeyboard = { drawerOpen = false; pcKeyboardOpen = false; keyboard?.toggle() },
            onHardwareKeyboard = ::togglePcKeyboard,
            wowChatShown = com.droidhost.launcher.ui.WowChat.isWow(AgentGuest.gameProgram),
            wowChat = wowChat.remembered,
            onWowChat = wowChat::choose,
            controller = controllerSettings,
            onRumble = { on -> updateControllerPrefs { ControllerPrefs.setRumble(this@SessionActivity, on) } },
            onSteamMenu = if (SessionState.mode == SessionService.MODE_STEAM) ({ sendSteamGuide() }) else null,
            onQam = if (SessionState.mode == SessionService.MODE_STEAM) ({ triggerSteamQam() }) else null,
            onAchievements = achievementsInFront?.let { { drawerOpen = false; achievementsOpen = true } },
            achievementsProgress = achievementsInFront?.progress,
            padType = if (SessionState.mode == SessionService.MODE_STEAM && SessionState.deckPad) padType else null,
            onPadType = { id ->
                SessionPrefs.setSteamController(this@SessionActivity, id)
                com.droidhost.launcher.session.SteamDeckPad.showPad(SessionPrefs.padType(id))
                com.droidhost.launcher.input.FakeInputWriter.setPadType(SessionPrefs.padType(id))
                com.droidhost.launcher.session.InputSysfsComponent.padTypeChanged(SessionPrefs.padType(id))
                padType = id
            },
            backHold = backHold,
            onBackHold = { on ->
                SessionPrefs.setBackHold(this@SessionActivity, on)
                backHold = on
            },
            backActionsInverted = backActionsInverted,
            backDoubleTapMs = backDoubleTapMs,
            onBackDoubleTapMs = { ms ->
                SessionPrefs.setBackDoubleTapMs(this@SessionActivity, ms)
                backDoubleTapMs = ms
            },
            onBackActionsInverted = { inverted ->
                SessionPrefs.setBackActionsInverted(this@SessionActivity, inverted)
                backActionsInverted = inverted
            },
            lowLatency = lowLatency,
            onLowLatency = { on ->
                SessionPrefs.setLowLatency(this@SessionActivity, on)
                lowLatency = on
                applyLowLatency()
            },
            evdevMouse = evdevMouseOn,
            onEvdevMouse = { on ->
                SessionPrefs.setEvdevMouse(this@SessionActivity, on)
                evdevMouseOn = on
                if (on) { if (programLocksPointer()) openEvdevMouse() } else releaseEvdevMouse()
            },
            directCursor = directCursorOn,
            onDirectCursor = { on ->
                SessionPrefs.setDirectCursor(this@SessionActivity, on)
                directCursorOn = on
                if (!on && directTouchCursorHidden()) cursorVisible = false
            },
            onOsc = { v ->
                SessionPrefs.setOscMode(this@SessionActivity, v)
                readPrefs()
                updateOnScreenControls()
                if (v == SessionPrefs.OSC_STEAM_TOUCH && com.droidhost.launcher.input.SteamTouchDevice.current == null)
                    Toast.makeText(this@SessionActivity, R.string.osc_style_next_session, Toast.LENGTH_LONG).show()
            },
            onEditSteamTouch = if (steamTouchAvailable && oscMode == SessionPrefs.OSC_STEAM_TOUCH && onScreenButtonsVisible) ({
                drawerOpen = false
                steamTouchControls?.startEditing()
            }) else null,
            onSuspendPolicy = { policy ->
                SessionPrefs.setSuspendPolicy(this@SessionActivity, SessionState.mode, policy)
                suspendPolicy = policy
                SessionService.suspendPolicyChanged(this@SessionActivity)
            },
            onSteamDownloadsInBackground = { enabled ->
                SessionPrefs.setSteamDownloadsInBackground(this@SessionActivity, enabled)
                steamDownloadsInBackground = enabled
                SessionService.suspendPolicyChanged(this@SessionActivity)
            },
            onTouch = { v -> SessionPrefs.setTouchMode(this@SessionActivity, v); readPrefs() },
            onInputSettings = { releasePads(); drawerOpen = false; inputSettingsOpen = true },
            onInputSelection = { releasePads(); refreshInputProfile() },
            onGestureSettings = { drawerOpen = false; gestureSettingsOpen = true },
            touchActive = drawerTouchMode(),
            directHoldBehavior = directHoldBehavior,
            onDirectHoldBehavior = { value ->
                val base = com.droidhost.launcher.input.GesturePrefs.read(this@SessionActivity, gestureGame)
                com.droidhost.launcher.input.GesturePrefs.save(this@SessionActivity, gestureGame, base.copy(directHoldBehavior = value))
                refreshGestureConfig()
            },
            relativeMouseMode = relativeMouseMode,
            onRelativeMouseMode = { mode ->
                val base = com.droidhost.launcher.input.GesturePrefs.read(this@SessionActivity, gestureGame)
                com.droidhost.launcher.input.GesturePrefs.save(this@SessionActivity, gestureGame, base.copy(relativeMouseMode = mode))
                relativeMouseMode = mode
                setRelativeMouse(mode)
            },
            onFexPreset = { v -> SessionPrefs.setFexPreset(this@SessionActivity, v); readPrefs() },
            onSecondScreenMode = { mode ->
                if (docked) drawerOpen = false
                typingReturnMode = null
                automaticPanel = false
                if (mode != SecondScreenMode.NONE) SessionPrefs.setSecondScreenPanel(this@SessionActivity, desktopSession, mode.id)
                selectSecondScreenMode(mode)
            },
            onSecondScreenDisplay = ::selectSecondScreenDisplay,
            onLaunchAndroidApp = { app, displayId ->
                drawerOpen = false
                try {
                    HomeApp.launch(this@SessionActivity, app, displayId)
                } catch (_: Exception) {
                    val label = secondScreenDisplays.firstOrNull { it.id == displayId }?.label
                    val message = when {
                        displayId == null || displayId == Display.DEFAULT_DISPLAY -> getString(R.string.android_app_open_failed_primary, app.label)
                        label != null -> getString(R.string.android_app_open_failed_on, app.label, label)
                        else -> getString(R.string.android_app_open_failed_display, app.label, displayId)
                    }
                    Toast.makeText(this@SessionActivity, message, Toast.LENGTH_SHORT).show()
                }
            },
            pipSupported = com.droidhost.launcher.session.SessionPipController.supported(this@SessionActivity),
            pipAutoEnter = pipAutoEnter,
            onPip = { pip.enter() },
            onPause = ::pauseNow,
            onPipAutoEnter = { on ->
                SessionPrefs.setPipAutoEnter(this@SessionActivity, on)
                pipAutoEnter = on
                pip.refresh(true)
            },
            unfoldedControls = unfoldedControls,
            onUnfoldedControls = ::chooseUnfoldedControls,
            adaptiveSticks = adaptiveSticks.takeIf {
                unfoldedPanel != null || oscMode != SessionPrefs.OSC_NEVER && oscMode != SessionPrefs.OSC_STEAM_QAM && !steamTouchInUse
            },
            onAdaptiveSticks = { on ->
                primaryInputLayout?.let { com.droidhost.launcher.input.InputLibraries.setAdaptiveSticks(this@SessionActivity, it.id, on) }
                refreshInputProfile()
            },
            quickButtons = quickButtons.takeIf {
                unfoldedPanel != null || oscMode != SessionPrefs.OSC_NEVER && !steamTouchInUse
            }.orEmpty(),
            onQuickButton = { button, on ->
                primaryInputLayout?.let { com.droidhost.launcher.input.InputLibraries.setQuickButton(this@SessionActivity, it.id, button, on) }
                refreshInputProfile()
                updateOnScreenControls()
            },
            unfoldedControlsWithController = unfoldedControlsWithController,
            onUnfoldedControlsWithController = ::chooseUnfoldedControlsWithController,
            onBackground = { drawerOpen = false; pip.background(); moveTaskToBack(true) },
            onShareLogs = { drawerOpen = false; shareCurrentSessionLogs() },
            onStop = { drawerOpen = false; SessionService.stop(this@SessionActivity); finish() },
            onStopFrom = { onScreen ->
                drawerOpen = false
                if (onScreen == null || com.droidhost.launcher.ui.Motion.scale == 0f || quitFrom != null) {
                    if (quitFrom == null) { SessionService.stop(this@SessionActivity); finish() }
                } else {
                    val at = IntArray(2).also { sessionOverlay.getLocationOnScreen(it) }
                    quitFrom = onScreen.translate(-at[0].toFloat(), -at[1].toFloat())
                }
            },
            onClose = { drawerOpen = false },
            onDismissScreen = if (docked) ({ selectSecondScreenMode(SecondScreenMode.NONE) }) else null,
            components = drawerComponents,
            onComponentsRefresh = {
                refreshDrawerComponents()
                drawerComponentMenu.refreshComponentCatalog(force = false)
            },
            componentCatalog = drawerComponentMenu.compCatalog,
            componentCatalogAt = drawerComponentMenu.compCatalogAt,
            componentCatalogChecking = drawerComponentMenu.compChecking,
            componentDownloads = drawerComponentMenu.compDownloads,
            componentDownloadRevision = drawerComponentMenu.compDownloadRevision,
            onComponentCatalogRefresh = { drawerComponentMenu.refreshComponentCatalog() },
            onComponentDownload = drawerComponentMenu::downloadComponent,
            gameProfiles = drawerGameProfileRefresh.data?.profiles.orEmpty(),
            selectedGameProfileId = drawerGameProfileId,
            selectedGameProfile = drawerGameProfileRefresh.data
                ?.takeIf { it.selectedAppId == drawerGameProfileId }?.profile,
            gameProfilesLoaded = drawerGameProfileRefresh.loaded,
            gameProfileRefreshFailed = drawerGameProfileRefresh.failed,
            onSelectedGameProfile = ::selectDrawerGameProfile,
            onGameProfilesPageOpened = {
                drawerGameProfileFollowState.resumeFollowingSteam()
                drawerGameInventoryRevision++
            },
            onSelectedGameProfileRefresh = ::refreshDrawerGameProfile,
            gameFexPresetSaving = drawerGameFexPresetSaving,
            onGameFexPreset = ::setDrawerGameFexPreset,
            gameNoSteamSaving = drawerGameNoSteamSaving,
            onGameNoSteam = ::setDrawerGameNoSteam,
            onComponentSwap = { pid, comp, value -> swapDrawerComponent(pid, comp, value) },
            onGameComponent = ::setDrawerGameComponent,
            defaultProtonId = drawerDefaultProton,
            onDefaultProton = ::chooseDrawerDefaultProton,
            onGameProton = ::setDrawerGameProton,
        ))
    }

    private fun refreshHomeApp() {
        isHomeApp = HomeApp.isDefault(this)
        androidApps = if (isHomeApp) HomeApp.launchableApps(this) else emptyList()
    }

    private fun sendSteamGuide() {
        drawerOpen = false
        padBridge?.triggerSteamMenu()
    }

    @androidx.compose.runtime.Composable
    private fun GlassesPhonePanel(glasses: com.droidhost.launcher.glasses.GlassesState, vr: Boolean, headTracking: Boolean) {
        val battery by androidx.compose.runtime.produceState<String?>(null) {
            while (true) {
                val b = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
                val level = b?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = b?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
                val tenths = b?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
                value = if (level < 0) null else getString(R.string.glasses_phone_battery, level * 100 / scale.coerceAtLeast(1), tenths / 10)
                kotlinx.coroutines.delay(30_000)
            }
        }
        val pads = com.droidhost.launcher.input.VrControllers.settings.collectAsState().value
        com.droidhost.launcher.ui.GlassesPhonePanel(glasses.model, battery, com.droidhost.launcher.ui.GlassesPhoneActions(
            onRecenter = if (headTracking) ({ headTracker?.recenter() }) else null,
            onRecenterJoyCons = if (vr && glasses.usesSpatialControllers(glassesSettings) && glassesSettings.joyConTracking)
                joyConVr?.let { { it.recenter() } } else null,
            onSteamVrMenu = if (vr && SessionState.mode == SessionService.MODE_STEAM) ({ sendSteamGuide() }) else null,
            onSwitchSticks = if (vr && pads.emulate != com.droidhost.launcher.input.VrControllers.Emulate.OFF) ({ switchVrSticks() }) else null,
            controllers = getString(when (pads.emulate) {
                com.droidhost.launcher.input.VrControllers.Emulate.OFF -> R.string.vr_controllers_off
                com.droidhost.launcher.input.VrControllers.Emulate.INDEX -> R.string.vr_controllers_index
                com.droidhost.launcher.input.VrControllers.Emulate.TOUCH -> R.string.vr_controllers_touch
                com.droidhost.launcher.input.VrControllers.Emulate.VIVE -> R.string.vr_controllers_vive
            }),
            onNextControllers = if (vr) ({
                val all = com.droidhost.launcher.input.VrControllers.Emulate.entries
                com.droidhost.launcher.input.VrControllers.setEmulate(this, all[(pads.emulate.ordinal + 1) % all.size])
            }) else null,
            onKeyboard = { keyboard?.toggle() },
            onSessionMenu = { drawerOpen = true },
            onStopSteamVr = if (vr) ({ steamVrAction("stop") }) else null,
            brightness = glasses.brightness,
            brightnessMax = glasses.brightnessMax,
            onBrightness = if (glasses.canControl && glasses.hardwareControls) Glasses::setBrightness else null,
        ))
    }

    private fun switchVrSticks() {
        padBridge?.triggerVrStickSwitch()
    }

    private fun triggerSteamQam() {
        drawerOpen = false
        padBridge?.triggerQam()
    }

    private fun closeAchievements() { achievementsOpen = false }

    private fun resolveAchievementsInFront(): AchievementsInFront? {
        if (!SessionState.running || SessionState.mode != SessionService.MODE_STEAM) return null
        val snapshot = AgentGuest.focus(this) ?: return null
        val games = LibraryCache.load(this)
        val byKey = games.mapNotNull { g -> g.profileKey.toLongOrNull()?.let { it to g } }.toMap()
        val windows = snapshot.optJSONArray("focusableApps")?.let { list -> List(list.length()) { list.optLong(it) } }.orEmpty()
        val focusedId = snapshot.optLong("focusedApp").takeUnless { snapshot.isNull("focusedApp") }
        val appId = com.droidhost.launcher.session.SessionAchievementGame.activeAppId(focusedId, windows, byKey.keys) ?: return null
        val focused = byKey[appId] ?: return null
        val store = Store.byId(focused.source) ?: return null
        val id = focused.storeId ?: return null
        val source = StoreAchievements.forSource(store.id) ?: return null
        val sidecar = StoreGameSidecar.find(this, store, id) ?: return null
        val game = StoreAchievements.Game.of(sidecar)
        val list = source.cached(this, game) ?: (source.fetch(this, game) as? StoreAchievements.Result.Found)?.list ?: return null
        if (list.isEmpty()) return null
        return AchievementsInFront(game, sidecar.title, list.count { it.unlocked } to list.size)
    }

    private fun togglePcKeyboard() {
        drawerOpen = false
        keyboard?.hide()
        onScreenControls?.releaseAll()
        bottomInputControls?.releaseAll()
        pcKeyboardOpen = !pcKeyboardOpen
    }

    private fun updateControllerPrefs(change: () -> Unit) {
        change()
        controllerSettings = ControllerPrefs.read(this)
        onScreenControls?.reload()
    }

    private fun routeBackAction() {
        pendingBackAction?.let { pending ->
            uiHandler.removeCallbacks(pending)
            pendingBackAction = null
            performBackAction(double = true)
            return
        }
        val pending = Runnable {
            pendingBackAction = null
            performBackAction(double = false)
        }
        pendingBackAction = pending
        uiHandler.postDelayed(pending, backDoubleTapMs.toLong())
    }

    private fun performBackAction(double: Boolean) {
        val isSteam = SessionState.mode == SessionService.MODE_STEAM
        val opensQam = isSteam && (double xor backActionsInverted)
        if (opensQam) triggerSteamQam() else drawerOpen = !drawerOpen
    }

    private fun handleHomeGuideIntent(incoming: Intent?) {
        if (incoming?.action != SessionService.ACTION_HOME_GUIDE) return
        incoming.action = null
        setIntent(incoming)
        if (SessionState.suspended) SessionService.resume(this)
        else if (SessionState.running && SessionState.mode == SessionService.MODE_STEAM) sendSteamGuide()
    }


    private fun refreshDrawerComponents() {
        Thread({
            val applied = runCatching { ComponentsManager.applyQueued(this) }.getOrDefault(emptyList())
            val snap = runCatching { ComponentsManager.snapshot(this) }.getOrNull()
            val chosen = snap?.let { s -> runCatching { ProtonDefault.selectedId(this, s.protons.map { it.proton }) }.getOrNull() }
            uiHandler.post {
                drawerComponents = snap
                drawerDefaultProton = chosen
                if (applied.isNotEmpty()) android.widget.Toast.makeText(this, getString(R.string.main_applied, applied.joinToString(", ")), android.widget.Toast.LENGTH_LONG).show()
            }
        }, "drawer-components").start()
    }

    private fun frameGenTargetGameId(): Long? {
        if (!drawerGameProfileFollowState.followsSteam) {
            return drawerGameProfileId
        }
        if (SessionState.mode == SessionService.MODE_RUN) {
            return (
                SessionState.gameId?.toLongOrNull()
                    ?: intent.getStringExtra(SessionService.EXTRA_GAME_ID)?.toLongOrNull()
            )
        }
        if (SessionState.mode == SessionService.MODE_STEAM) {
            return frameGenActiveGameId
        }
        return drawerGameProfileId
    }

    private fun loadFrameGenFor(appId: Long?) {
        val profileId = appId?.toString()
        frameGen = FrameGen.mode(this, profileId)
        frameGenHasGameOverride = appId?.let {
            FrameGen.hasGameOverride(this, it.toString())
        } == true
    }

    private fun selectDrawerGameProfile(appId: Long?) {
        drawerGameProfileFollowState.selectManually()
        drawerGameProfileSelectionMade = true
        drawerGameProfileId = appId
        loadFrameGenFor(frameGenTargetGameId())
        drawerGameProfileRefresh = drawerGameProfileRefresh.retrying()
        readDrawerTextureFiltering(appId)
        refreshDrawerGameProfile()
    }

    private fun readDrawerTextureFiltering(appId: Long?) {
        val choice = appId?.let { SessionPrefs.gameTextureFiltering(this, it.toString()) }
        drawerTextureAnisotropy = choice?.anisotropy
        drawerTextureLodBias = choice?.lodBias
    }

    private fun refreshDrawerGameProfile() {
        val refresh = DrawerGameProfileRefresh(
            drawerGameProfileFollowState.followsSteam,
            drawerGameProfileId,
            drawerGameInventoryRevision,
        )
        if (!drawerGameProfileRefreshes.submit(refresh)) return
        Thread({
            var request = drawerGameProfileRefreshes.takeLatest()
            while (request != null) {
                val current = request
                val result = resolveDrawerGameProfileRefresh(current.value)
                uiHandler.post {
                    if (!drawerGameProfileRefreshes.isLatest(current)) return@post
                    applyDrawerGameProfileRefresh(current.value, result)
                }
                request = drawerGameProfileRefreshes.takeLatest()
            }
        }, "drawer-game-profile").start()
    }

    private fun resolveDrawerGameProfileRefresh(
        refresh: DrawerGameProfileRefresh,
    ): DrawerGameProfileResult {
        return try {
            val games = drawerGameInventory.get(refresh.inventoryRevision) { Library.launchableGames(this) }
            val options = games.mapNotNull { game ->
                game.profileKey.toLongOrNull()?.let { it to game.name }
            }.sortedBy { it.second.lowercase() }
            val installedAppIds = options.mapTo(mutableSetOf()) { it.first }
            val selectedAppId = if (refresh.followsSteam) {
                val activeAppId = AgentGuest.activeSteamAppId(this, installedAppIds)
                val selectedSteamAppId = runCatching { AgentGuest.selectedSteamAppId(this) }
                AgentGuest.selectedOrActiveInstalledSteamAppId(selectedSteamAppId, activeAppId, installedAppIds)
                    ?: SessionState.gameId?.toLongOrNull()
                    ?: refresh.requestedAppId
            } else {
                refresh.requestedAppId
            }
            val profile = selectedAppId?.let { resolveDrawerGameProfile(it, games) }
            DrawerGameProfileResult(options, selectedAppId, profile)
        } catch (error: Exception) {
            DrawerGameProfileResult(emptyList(), refresh.requestedAppId, null, error)
        }
    }

    private fun applyDrawerGameProfileRefresh(
        refresh: DrawerGameProfileRefresh,
        result: DrawerGameProfileResult,
    ) {
        if (result.error != null) {
            if (!drawerGameProfileRefresh.failed) {
                Log.w(TAG, "Could not refresh the selected game profile", result.error)
            }
            drawerGameProfileRefresh = drawerGameProfileRefresh.failed()
            return
        }
        drawerGameProfileRefresh = drawerGameProfileRefresh.succeeded(result)
        if (refresh.followsSteam) {
            if (drawerGameProfileFollowState.followsSteam) {
                drawerGameProfileId = result.selectedAppId
                loadFrameGenFor(result.selectedAppId)
                readDrawerTextureFiltering(result.selectedAppId)
            }
        }
    }

    private fun resolveDrawerGameProfile(
        selectedAppId: Long,
        games: List<Library.SteamGame>,
    ): SelectedGameProfile? {
        val game = games.firstOrNull { it.profileKey == selectedAppId.toString() } ?: return null
        val snapshot = drawerComponents ?: ComponentsManager.snapshot(this)
        val protons = snapshot.protons.map { it.proton }
        val gameChoice = ProtonDefault.gameChoice(this, game.profileKey)
        return SelectedGameProfile.resolve(
            selectedAppId = selectedAppId,
            games = games,
            generalFexPreset = SessionPrefs.fexPreset(this),
            environment = GameEnvironmentStore.read(this),
            snapshot = snapshot,
            generalProtonId = ProtonDefault.selectedId(this, protons),
            gameProtonChoice = gameChoice,
            gameProtonId = ProtonDefault.gameSelectedId(this, game.profileKey, protons),
            gameComponents = ComponentsManager.gameComponents(this, game.profileKey),
            gameWindowsComponents = WinComponents.picks(this, game.profileKey),
            frameGenMode = FrameGen.mode(this, game.profileKey),
            frameGenInherited = !FrameGen.hasGameOverride(this, game.profileKey),
        )
    }

    private fun swapDrawerComponent(protonId: String, comp: String, value: String) {
        Thread({
            val message = runCatching {
                val snap = ComponentsManager.snapshot(this)
                val queued = snap.protons.firstOrNull { it.proton.id == protonId }?.components?.get(comp)?.queued
                val active = snap.protons.firstOrNull { it.proton.id == protonId }?.components?.get(comp)?.activeFile
                val build = snap.protons.firstOrNull { it.proton.id == protonId }?.proton?.version?.let(ComponentsManager::safeName)
                val current = active ?: "orig:$build"
                if (queued != null && value == current) {
                    ComponentsManager.cancelQueued(this, protonId, comp); getString(R.string.comp_swap_cancelled)
                } else if (value.startsWith("orig:")) ComponentsManager.restore(this, protonId, comp, value.removePrefix("orig:"))
                else ComponentsManager.swap(this, protonId, value)
            }.getOrElse { e -> getString(R.string.session_swap_failed, e.message ?: e.javaClass.simpleName) }
            uiHandler.post {
                android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
                refreshDrawerComponents()
            }
        }, "drawer-components-swap").start()
    }

    private fun setDrawerGameComponent(appId: Long, comp: String, file: String?) {
        val name = drawerGameProfileRefresh.data?.profiles?.firstOrNull { it.first == appId }?.second ?: appId.toString()
        Thread({
            val message = runCatching {
                ComponentsManager.setGameComponent(this, appId.toString(), comp, file)
                getString(R.string.comp_game_saved_next, name)
            }.getOrElse { e ->
                getString(R.string.session_profile_save_failed, e.message ?: e.javaClass.simpleName)
            }
            uiHandler.post {
                android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
                refreshDrawerComponents()
                refreshDrawerGameProfile()
            }
        }, "drawer-game-component").start()
    }

    private fun chooseDrawerDefaultProton(protonId: String) {
        val proton = drawerComponents?.protons?.firstOrNull { it.proton.id == protonId }?.proton ?: return
        drawerDefaultProton = protonId
        Thread({
            val message = runCatching {
                when (ProtonDefault.request(this, proton)) {
                    ProtonDefault.Outcome.LIVE -> getString(R.string.comp_default_live, proton.name)
                    ProtonDefault.Outcome.NEXT_START -> getString(R.string.comp_default_next, proton.name)
                    ProtonDefault.Outcome.NOT_RUNNABLE -> getString(R.string.comp_default_not_runnable, proton.name)
                }
            }.getOrElse { e -> getString(R.string.comp_default_failed, e.message ?: e.javaClass.simpleName) }
            uiHandler.post {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                refreshDrawerComponents()
                refreshDrawerGameProfile()
            }
        }, "drawer-default-proton").start()
    }

    private fun setDrawerGameProton(appId: Long, protonId: String?) {
        val name = drawerGameProfileRefresh.data?.profiles?.firstOrNull { it.first == appId }?.second ?: appId.toString()
        val proton = protonId?.let { id -> drawerComponents?.protons?.firstOrNull { it.proton.id == id }?.proton ?: return }
        Thread({
            val message = runCatching {
                getString(
                    when (ProtonDefault.requestGame(this, appId.toString(), proton)) {
                        ProtonDefault.Outcome.LIVE -> R.string.comp_game_proton_live
                        ProtonDefault.Outcome.NEXT_START -> R.string.comp_game_proton_next
                        ProtonDefault.Outcome.NOT_RUNNABLE -> R.string.comp_game_proton_not_runnable
                    },
                    name,
                )
            }.getOrElse { e -> getString(R.string.session_profile_save_failed, e.message ?: e.javaClass.simpleName) }
            uiHandler.post {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                refreshDrawerGameProfile()
            }
        }, "drawer-game-proton").start()
    }

    private fun setDrawerGameFexPreset(appId: Long, preset: String?) {
        if (drawerGameFexPresetSaving) return
        drawerGameFexPresetSaving = true
        val name = drawerGameProfileRefresh.data?.profiles?.firstOrNull { it.first == appId }?.second ?: appId.toString()
        Thread({
            val message = try {
                GameEnvironmentStore.setGameFexPreset(this, appId.toString(), preset)
                getString(R.string.comp_game_saved_next, name)
            } catch (error: Exception) {
                Log.w(TAG, "Could not save the game FEX preset for $appId", error)
                getString(R.string.session_profile_save_failed, error.message ?: error.javaClass.simpleName)
            }
            uiHandler.post {
                drawerGameFexPresetSaving = false
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                refreshDrawerGameProfile()
            }
        }, "drawer-game-fex-preset").start()
    }

    private fun setDrawerGameNoSteam(appId: Long, on: Boolean) {
        if (drawerGameNoSteamSaving) return
        drawerGameNoSteamSaving = true
        val name = drawerGameProfileRefresh.data?.profiles?.firstOrNull { it.first == appId }?.second ?: appId.toString()
        Thread({
            val message = try {
                GameEnvironmentStore.setGameNoSteam(this, appId.toString(), on)
                getString(R.string.comp_game_saved_next, name)
            } catch (error: Exception) {
                Log.w(TAG, "Could not save Start without Steam for $appId", error)
                getString(R.string.session_profile_save_failed, error.message ?: error.javaClass.simpleName)
            }
            uiHandler.post {
                drawerGameNoSteamSaving = false
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                refreshDrawerGameProfile()
            }
        }, "drawer-game-no-steam").start()
    }

    private fun loadingMode(): String =
        if (SessionState.running) SessionState.mode
        else intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionService.MODE_STEAM

    private fun pausedTitle(): String = when (SessionState.mode) {
        SessionService.MODE_DESKTOP -> getString(R.string.session_desktop_paused)
        SessionService.MODE_RUN -> com.droidhost.launcher.frontend.Library.nameForProgram(SessionState.program)
            ?.let { getString(R.string.session_named_paused, it) } ?: getString(R.string.session_program_paused)
        else -> getString(R.string.load_steam_paused)
    }

    private fun loadingTitle(): String = when (loadingMode()) {
        SessionService.MODE_DESKTOP -> getString(R.string.session_starting_desktop)
        SessionService.MODE_RUN -> {
            val program = if (SessionState.running) SessionState.program else intent.getStringExtra(SessionService.EXTRA_PROGRAM)
            com.droidhost.launcher.frontend.Library.nameForProgram(program)?.let { getString(R.string.session_starting_named, it) }
                ?: getString(R.string.session_starting_program)
        }
        else -> if (com.droidhost.launcher.session.SessionPrefs.activeSteamClientArch(this) == "x86_64") getString(R.string.load_starting_steam_x64)
            else getString(R.string.load_starting_steam)
    }

    private fun exportHudDiagnostics() {
        glassesScope.launch {
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { hud.exportDiagnostics() }
            android.widget.Toast.makeText(this@SessionActivity,
                if (file != null) getString(R.string.hud_export_done, file.path) else getString(R.string.hud_export_failed),
                android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun shareCurrentSessionLogs() {
        val folder = SessionPaths.current() ?: SessionPaths.lastEnded()
        if (folder == null || !folder.isDirectory) {
            Toast.makeText(this, R.string.session_no_logs, Toast.LENGTH_LONG).show()
            return
        }
        if (com.droidhost.launcher.session.EnhancedDiagnostics.isActive(this, folder)) {
            SessionLogShare.prepareEnhanced(this, { folder }) { zips ->
                if (zips.isEmpty()) {
                    Toast.makeText(this, R.string.session_logs_archive_failed, Toast.LENGTH_LONG).show()
                } else runCatching { shareEnhancedArchives(zips) }
                    .onFailure {
                        Log.w(TAG, "could not share current session logs", it)
                        Toast.makeText(this, R.string.session_logs_share_failed, Toast.LENGTH_LONG).show()
                    }
            }
        } else SessionLogShare.prepare(this, { folder }) { zip ->
            if (zip == null) {
                Toast.makeText(this, R.string.session_logs_archive_failed, Toast.LENGTH_LONG).show()
            } else {
                runCatching { startActivity(SessionLogShare.shareIntent(this, zip)) }
                    .onFailure {
                        Log.w(TAG, "could not share current session logs", it)
                        Toast.makeText(this, R.string.session_logs_share_failed, Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    private fun shareEnhancedArchives(zips: List<File>) {
        val choices = zips.map { zip ->
            val label = when {
                zip.name.endsWith("-session.zip") -> getString(R.string.diagnostics_share_session)
                zip.name.endsWith("-graphics.zip") -> getString(R.string.diagnostics_share_graphics)
                else -> getString(R.string.diagnostics_share_games)
            }
            label to listOf(zip)
        } + (getString(R.string.diagnostics_share_all) to zips)
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.diagnostics_share_title)
            .setItems(choices.map { it.first }.toTypedArray()) { _, which ->
                val selected = choices[which].second
                runCatching {
                    startActivity(if (selected.size == 1) SessionLogShare.shareIntent(this, selected.single())
                        else SessionLogShare.shareEnhancedIntent(this, selected))
                }.onFailure {
                    Log.w(TAG, "could not share current session logs", it)
                    Toast.makeText(this, R.string.session_logs_share_failed, Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun readPrefs() {
        pipAutoEnter = SessionPrefs.pipAutoEnter(this)
        unfoldedControls = SessionPrefs.unfoldedControls(this)
        unfoldedControlsWithController = SessionPrefs.unfoldedControlsWithController(this)
        picturePosition = SessionPrefs.picturePosition(this)
        hudOn = SessionPrefs.hudEnabled(this)
        hudConfig = DroidHostHudConfig.load(this)
        hudColor = SessionPrefs.hudColor(this)
        hudOpacity = SessionPrefs.hudOpacity(this)
        orientation = SessionPrefs.orientation(this)
        safeAreaMode = SessionPrefs.safeAreaMode(this)
        upscaler = SessionPrefs.upscaler(this)
        upscaleSharpness = SessionPrefs.upscaleSharpness(this)
        effects = SessionPrefs.screenEffects(this)
        applyCardboard(SessionPrefs.cardboard(this))
        if (SessionPrefs.cardboardSourceBeforeSteamVr(this) >= 0 && !steamVrSwitchedPicture) {
            steamVrSwitchedPicture = true
            steamVrSeenRunning = true
        }
        textureAnisotropy = SessionPrefs.textureAnisotropy(this)
        textureLodBias = SessionPrefs.textureLodBias(this)
        val nextTouchMode = SessionPrefs.touchMode(this)
        if (touchMode != nextTouchMode) {
            if (::touchpad.isInitialized) touchpad.cancel()
            if (::directTouchHold.isInitialized) directTouchHold.cancel()
            if (::twoFingerGestures.isInitialized) twoFingerGestures.cancel()
            if (::scrollTouch.isInitialized) scrollTouch.cancel()
            if (CompositorHost.isStarted) {
                WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
                listOf(PointerGestures.BTN_LEFT, PointerGestures.BTN_RIGHT, PointerGestures.BTN_MIDDLE).forEach {
                    heldButtons.set(1, it, false)
                }
            }
            if (nextTouchMode == SessionPrefs.TOUCH_OFF || !usingTouchpad()) cursorVisible = false
        }
        touchMode = nextTouchMode
        val nextRoutedTouchMode = effectiveTouchMode()
        if (routedTouchMode != nextRoutedTouchMode) gestureTouchStreamGate.reset()
        routedTouchMode = nextRoutedTouchMode
        requestRelativeMouse()
        loadFrameGenFor(frameGenTargetGameId())
        fexPreset = SessionPrefs.fexPreset(this)
        suspendPolicy = SessionPrefs.suspendPolicy(this, SessionState.mode)
        steamDownloadsInBackground = SessionPrefs.steamDownloadsInBackground(this)
        oscMode = SessionPrefs.oscMode(this)
        refreshChoice = SessionPrefs.refreshRateChoice(this)
        guestUiScale = SessionPrefs.guestUiScalePercent(this)
        landscapeKeyBarExpanded = SessionPrefs.landscapeKeyBarExpanded(this)
        backHold = SessionPrefs.backHold(this)
        backActionsInverted = SessionPrefs.backActionsInverted(this)
        physicalShortcuts.bindings = PhysicalShortcuts.read(this)
        backDoubleTapMs = SessionPrefs.backDoubleTapMs(this)
        lowLatency = SessionPrefs.lowLatency(this)
        evdevMouseOn = SessionPrefs.evdevMouse(this)
        if (!evdevMouseOn) releaseEvdevMouse()
        directCursorOn = SessionPrefs.directCursor(this)
        padType = SessionPrefs.steamController(this)
    }


    private var localInstalling = false
    private val installingRuntime get() = localInstalling || SessionState.installing != null
    private var repairOffered by mutableStateOf(false)

    private fun installThenStart(runtime: Boolean, desktop: Boolean, proton: Boolean = false, resume: Boolean = false) {
        if (SessionState.stopRequested) return
        val worker = Any()
        activeInstallWorker = worker
        localInstalling = true
        SessionState.installing = if (runtime) "runtime" else if (resume) "package" else if (desktop) "desktop" else "proton"
        SessionEvents.transition(
            SessionPhase.INSTALLING_RUNTIME,
            "${SessionState.installing}.installing",
            mapOf("component" to SessionState.installing),
        )
        val first = if (runtime || resume) RUNTIME_LINES else if (desktop) DESKTOP_LINES else PROTON_LINES
        loading.say(getString(first.downloading), first.topic, readable = true)
        loading.percent = -1
        Thread({
            var failedComponent: String? = null
            var problem: String? = null
            if (runtime) {
                problem = installRuntime()
                if (problem == null) SessionEvents.record("runtime.ready") else failedComponent = "runtime"
            }
            if (problem == null && resume && !SessionState.stopRequested) {
                if (activeInstallWorker === worker) SessionState.installing = "package"
                SessionEvents.transition(SessionPhase.INSTALLING_RUNTIME, "package.resuming", mapOf("component" to "package"))
                val cancellation = com.droidhost.launcher.core.Downloader.Cancellation { SessionState.stopRequested }
                SessionState.installCancellation = cancellation
                problem = try {
                    com.droidhost.launcher.runtime.DesktopCatalog.resumeInterrupted(this, cancellation, progressAsIs())
                        ?.let { getString(R.string.session_package_resume_failed, it) }
                } finally {
                    if (SessionState.installCancellation === cancellation) SessionState.installCancellation = null
                }
                if (problem == null) SessionEvents.record("package.ready") else failedComponent = "package"
            }
            if (problem == null && desktop && !SessionState.stopRequested &&
                !((runtime || resume) && com.droidhost.launcher.runtime.DesktopCatalog.desktopInstalled(this))) {
                if (activeInstallWorker === worker) SessionState.installing = "desktop"
                SessionEvents.transition(SessionPhase.INSTALLING_RUNTIME, "desktop.installing", mapOf("component" to "desktop"))
                problem = installDesktop()
                if (problem == null) SessionEvents.record("desktop.ready") else failedComponent = "desktop"
            }
            if (problem == null && proton && !SessionState.stopRequested) {
                if (activeInstallWorker === worker) SessionState.installing = "proton"
                SessionEvents.transition(SessionPhase.INSTALLING_RUNTIME, "proton.installing", mapOf("component" to "proton"))
                val protonProblem = installProton()
                if (protonProblem == null) SessionEvents.record("proton.ready")
                else SessionEvents.record("proton.skipped", mapOf("reason" to protonProblem))
            }
            uiHandler.post {
                localInstalling = false
                if (activeInstallWorker === worker) {
                    activeInstallWorker = null
                    SessionState.installing = null
                }
                if (SessionState.stopRequested) {
                    if (activeInstallWorker == null) SessionState.stopRequested = false
                    SessionEvents.transition(SessionPhase.IDLE, "session.cancelled")
                    collectStartArtifacts("session start cancelled")
                    finish()
                    return@post
                }
                if (problem != null) {
                    val code = when (failedComponent) {
                        "runtime" -> "RUNTIME_INSTALL_FAILED"
                        "package" -> "PACKAGE_RESUME_FAILED"
                        else -> "DESKTOP_INSTALL_FAILED"
                    }
                    SessionEvents.fail(code, problem)
                    collectStartArtifacts("session start failed")
                    loading.showEnded(problem)
                    focusEndedScreen()
                    return@post
                }
                loading.percent = -1
                loading.say(getString(R.string.session_starting_session), LoadingState.Topic.SESSION, readable = false)
                outputHolder().let { if (it.surface?.isValid == true) surfaceCreated(it) }
            }
        }, "runtime-install").start()
    }

    private fun collectStartArtifacts(reason: String) {
        val dir = SessionPaths.take() ?: return
        val appContext = applicationContext
        Thread({
            SessionArtifacts.collect(appContext, dir, reason)
            SessionPaths.release(appContext, dir)
        }, "session-failure-artifacts").start()
    }

    private class PackageLines(
        val downloading: Int, val downloadingMb: Int, val checking: Int, val unpacking: Int,
        val topic: LoadingState.Topic, val checkingReadable: Boolean,
    )

    private fun progressFor(what: PackageLines, mb: Long) = object : com.droidhost.launcher.runtime.LinuxRuntimeInstaller.ProgressListener {
        override fun onProgress(stage: String, percent: Int) =
            onProgress(com.droidhost.launcher.runtime.LinuxRuntimeInstaller.Step.OTHER, stage, percent)

        override fun onProgress(step: com.droidhost.launcher.runtime.LinuxRuntimeInstaller.Step, stage: String, percent: Int) {
            uiHandler.post {
                loading.percent = percent
                when (step) {
                    com.droidhost.launcher.runtime.LinuxRuntimeInstaller.Step.DOWNLOADING -> loading.say(
                        if (percent >= 0 && mb > 0) getString(what.downloadingMb, percent * mb / 100, mb) else getString(what.downloading),
                        what.topic, readable = true,
                    )
                    com.droidhost.launcher.runtime.LinuxRuntimeInstaller.Step.VERIFYING ->
                        loading.say(getString(what.checking), what.topic, what.checkingReadable)
                    else -> loading.say(getString(what.unpacking), what.topic, readable = true)
                }
            }
        }
    }

    private fun progressAsIs() = com.droidhost.launcher.runtime.LinuxRuntimeInstaller.ProgressListener { stage, percent ->
        uiHandler.post {
            loading.percent = percent
            loading.say(stage, LoadingState.Topic.RUNTIME, readable = true)
        }
    }

    private fun installRuntime(): String? {
        val release = com.droidhost.launcher.runtime.LinuxRuntimeInstaller.fetchRelease()
        if (release == null) {
            SessionEvents.record("runtime.failed", mapOf("step" to "catalog", "reason" to com.droidhost.launcher.runtime.LinuxRuntimeInstaller.catalogError()))
            return getString(R.string.session_runtime_catalog_unreachable)
        }
        runCatching { com.droidhost.launcher.runtime.RuntimeInstallService.start(this, release) }
        val ok = com.droidhost.launcher.runtime.LinuxRuntimeInstaller.install(this, release,
            progressFor(RUNTIME_LINES, release.size / 1_000_000))
        if (ok) return null
        SessionEvents.record("runtime.failed", mapOf("step" to "install", "reason" to com.droidhost.launcher.runtime.LinuxRuntimeInstaller.installError()))
        return getString(R.string.session_runtime_install_failed)
    }

    private fun installDesktop(): String? {
        uiHandler.post { loading.percent = -1; loading.say(getString(DESKTOP_LINES.downloading), DESKTOP_LINES.topic, readable = true) }
        val entry = com.droidhost.launcher.runtime.DesktopCatalog.desktopEntry(this)
        val cancellation = com.droidhost.launcher.core.Downloader.Cancellation { SessionState.stopRequested }
        SessionState.installCancellation = cancellation
        return try {
            val problem = com.droidhost.launcher.runtime.DesktopCatalog.install(this, entry, cancellation,
                progressFor(DESKTOP_LINES, entry.size / 1_000_000))
            problem?.let { getString(R.string.session_desktop_install_failed, it) }
        } finally {
            if (SessionState.installCancellation === cancellation) SessionState.installCancellation = null
        }
    }

    private fun installProton(): String? {
        uiHandler.post { loading.percent = -1; loading.say(getString(PROTON_LINES.downloading), PROTON_LINES.topic, readable = true) }
        val catalog = com.droidhost.launcher.runtime.DesktopCatalog
        val cancellation = com.droidhost.launcher.core.Downloader.Cancellation { SessionState.stopRequested }
        SessionState.installCancellation = cancellation
        return try {
            val entry = catalog.fetch(catalog.STEAM_SEED_URL, cancellation)?.firstOrNull { it.id == catalog.PROTON_SEED_ID }
                ?: return if (cancellation.asBoolean) "cancelled" else "catalog unreachable"
            catalog.install(this, entry, cancellation, progressFor(PROTON_LINES, entry.size / 1_000_000))
        } finally {
            if (SessionState.installCancellation === cancellation) SessionState.installCancellation = null
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (holder !== outputHolder()) return
        if (installingRuntime || SessionState.stopRequested || ended) return
        if (!SessionState.running) {
            SessionEvents.transition(SessionPhase.STARTING_COMPOSITOR, "compositor.starting")
        }
        val runtimeDir = File(filesDir, ".wayland-rt").apply { mkdirs() }
        FileUtils.copyAsset(this, "wayland/keymap.xkb", File(runtimeDir, "keymap.xkb"))
        com.droidhost.launcher.input.VrControllers.publish(this)

        val turnip = TurnipDriver(this)
        com.droidhost.launcher.gpu.DriverSetupLog.write(this, "surface.driver-setup")
        if (!CompositorHost.isStarted) {
            CompositorHost.displayChoice = SessionPrefs.androidDriver(this)
            com.droidhost.launcher.gpu.AutoDriverTrial.displayStarting(this, SessionPrefs.androidDriver(this))
        }
        val driverId = if (CompositorHost.isStarted) null else turnip.install()

        val previous = SessionState.outputSize
        val live = windowOutputSize(holder.surfaceFrame.width(), holder.surfaceFrame.height())
        val size = live ?: if (SessionState.running) previous else glassesOutputSize() ?: outputSize()
        SessionState.outputSize = size
        if (!SessionState.running) SessionState.refreshHz = refreshHz(holder)
        val panel = panelBounds()
        SessionState.upscaleRatio = maxOf(panel.width(), panel.height()).toFloat() / maxOf(size.first, size.second).coerceAtLeast(1)
        Thread({
            runCatching { GameEnvironmentStore.publish(this) }
                .onFailure { Log.e(TAG, "Could not update game environment", it) }
        }, "game-env-publish").start()
        WaylandCompositor.nativeSetScaleMode(SCALE_FIT, ALIGN_CENTER)
        WaylandCompositor.nativeSetUpscaler(SessionPrefs.upscaler(this))
        WaylandCompositor.nativeSetUpscaleSharpness(SessionPrefs.upscaleSharpness(this))
        SessionPrefs.screenEffects(this).push(SessionPrefs.upscaler(this))
        activeCardboard = effectiveCardboard(SessionPrefs.cardboard(this))
        pushCardboard(activeCardboard)
        WaylandCompositor.nativeSetCardboardPoseFile(File(filesDir, ".wayland-rt/droiddeck-headpose").path)
        com.droidhost.launcher.glasses.SpatialTracking.attachPublisher(File(filesDir, ".wayland-rt/droiddeck-spatialpose").path)
        if (!SessionState.running) {
            val waylandLog = File(SessionPaths.beginOrCurrent(this), "wayland.log")
            WaylandCompositor.setSessionLogFile(waylandLog)
            try {
                android.system.Os.setenv("BL_WAYLAND_LOG", waylandLog.path, true)
            } catch (e: Exception) {
                Log.w(TAG, "could not point the compositor's log at $waylandLog", e)
            }
        }
        if (!CompositorHost.isStarted) {
            val mode = SessionPrefs.prefMode(intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionService.MODE_STEAM)
            val probe = HdrSupport.probe(this, glassesScreen?.display)
            WaylandCompositor.nativeSetHdrDisplay(
                probe.displayId, probe.name, probe.formats, probe.hdr10,
                probe.maxLuminance, probe.maxAverageLuminance, probe.minLuminance,
                probe.ratioAvailable, probe.ratio, Build.VERSION.SDK_INT,
            )
            val wanted = SessionPrefs.hdr(this, mode)
            val on = wanted && probe.reason == null
            SessionState.hdr = on
            if (on) {
                try { android.system.Os.setenv("DROIDHOST_WAYLAND_HDR", "1", true) } catch (e: Exception) { Log.w(TAG, "DROIDHOST_WAYLAND_HDR", e) }
                WaylandCompositor.nativeSetZeroCopy(true)
            }
            WaylandCompositor.nativeSetHdrRequest(
                if (on) WaylandCompositor.HDR_MODE_ON else WaylandCompositor.HDR_MODE_OFF,
                "$mode session settings" + (if (wanted && !on) " (refused: ${probe.reason})" else ""),
                on, on,
            )
            Log.i(TAG, "hdr: " + (if (on) "on" else if (wanted) "wanted but ${probe.reason}" else "off") + " · display ${probe.formats.ifEmpty { "SDR" }}")
        }
        com.droidhost.launcher.gpu.DriverSetupLog.write(this, "compositor.start driver=$driverId")
        CompositorHost.startOrAttach(
            this, holder.surface, runtimeDir.path,
            driverId?.let { turnip.driverPath(it) }, driverId?.let { turnip.libraryName(it) },
            applicationInfo.nativeLibraryDir, size.first, size.second, refreshHz(holder), outputFpsLimit(),
        )
        onOutputAttached(holder)
        if (SessionState.running && size != previous) {
            Log.i(TAG, "output resized: ${previous.first}x${previous.second} -> ${size.first}x${size.second} on a new surface")
            WaylandCompositor.nativeResizeOutput(size.first, size.second)
        }
        if (!SessionState.running) SessionEvents.record("compositor.started")
        if (!SessionState.running) {
            SessionEvents.transition(SessionPhase.STARTING_GUEST, "guest.starting")
            SessionService.start(
                this, intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionService.MODE_STEAM,
                intent.getStringExtra(SessionService.EXTRA_PROGRAM),
                intent.getStringExtra(SessionService.EXTRA_STEAM_UI),
                intent.getStringExtra(SessionService.EXTRA_STEAM_URL),
                intent.getStringArrayExtra(SessionService.EXTRA_PROGRAM_ARGS),
                intent.getStringExtra(SessionService.EXTRA_GAME_ID),
                sessionActivityDisplayId,
                machineId = intent.getStringExtra(SessionService.EXTRA_MACHINE),
            )
            intent.getStringExtra(EXTRA_PLAYED_GAME)?.let { com.droidhost.launcher.frontend.Library.recordPlayed(this, it) }
        }
        applyFrameGen()
        applyGameAlignment()
    }

    private var surfaceW = 0
    private var surfaceH = 0

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (holder !== outputHolder()) return
        val resized = surfaceW != 0 && (width != surfaceW || height != surfaceH)
        surfaceW = width
        surfaceH = height
        if (resized) {
            cancelTouchGestures()
            Log.i(TAG, "surface resized to ${width}x$height - rebinding the compositor")
            CompositorHost.resize(holder.surface) { applyFrameGen(force = true) }
            resizeOutputForWindow(width, height)
        }
    }

    private fun windowOutputSize(width: Int, height: Int): Pair<Int, Int>? {
        val base = baseWindowOutputSize(width, height) ?: return null
        val scale = guestUiScale / 100f
        if (scale <= 1f) return base
        return (Math.round(base.first / scale) and 1.inv()) to (Math.round(base.second / scale) and 1.inv())
    }

    private fun baseWindowOutputSize(width: Int, height: Int): Pair<Int, Int>? {
        if (width <= 0 || height <= 0 || isInPictureInPictureMode) return null
        if (bottomGame != null) return when {
            SessionState.followScreen ->
                com.droidhost.launcher.session.SessionDisplay.followSize(width, height, false, SessionState.followScale)
            resolutionChoice() == com.droidhost.launcher.session.SessionDisplay.MATCH_SCREEN ->
                (width and 1.inv()) to (height and 1.inv())
            else -> null
        }
        if (keyboardAdaptActive())
            return com.droidhost.launcher.session.SessionDisplay.followSize(width, height, false,
                if (SessionState.followScreen) SessionState.followScale else 1f)
        // The landscape right-edge bar narrows the surface (applySafeArea reserves its width). A fixed
        // preset would keep its resolution and letterbox inside the narrower surface, so follow the
        // surface size instead and let the guest resize to it (Linus 08:28 #4).
        if (landscapeKeyBarVisible && landscapeKeyBarWidthPx > 0 && glassesScreen == null)
            return com.droidhost.launcher.session.SessionDisplay.followSize(width, height, controlsBelowWanted(),
                if (SessionState.followScreen) SessionState.followScale else 1f)
        return if (SessionState.followScreen)
            com.droidhost.launcher.session.SessionDisplay.followSize(width, height, controlsBelowWanted(), SessionState.followScale)
        else if (glassesScreen == null) outputSize() else null
    }

    private fun resizeOutputForWindow(width: Int, height: Int) {
        if (!CompositorHost.isStarted) return
        val size = windowOutputSize(width, height) ?: return
        if (size == SessionState.outputSize) return
        Log.i(TAG, "output resized: ${SessionState.outputSize.first}x${SessionState.outputSize.second} -> ${size.first}x${size.second}")
        SessionState.outputSize = size
        val panel = panelBounds()
        SessionState.upscaleRatio = maxOf(panel.width(), panel.height()).toFloat() / maxOf(size.first, size.second).coerceAtLeast(1)
        WaylandCompositor.nativeResizeOutput(size.first, size.second)
    }

    private fun keyToolbarWanted(): Boolean {
        if (!::surfaceView.isInitialized || !::sessionRoot.isInitialized) return false
        if (resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_PORTRAIT) return false
        if (glassesScreen != null || bottomGame != null || isInPictureInPictureMode || controlsBelowWanted()) return false
        if (!SessionPrefs.keyToolbar(this)) return false
        return displayMode() == SessionService.MODE_DESKTOP || userAppDesktop() || imeHeightPx > 0
    }

    // Landscape counterpart of the portrait extra-keys bar: a zero-height gear FAB instead of a bar,
    // because landscape height is scarce. Reactive keyboard/loading guards live at the call site; the
    // drawer overlays the bar without hiding it (see the bar call site).
    private fun landscapeFabWanted(): Boolean {
        if (!::surfaceView.isInitialized || !::sessionRoot.isInitialized) return false
        if (resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE) return false
        if (glassesScreen != null || bottomGame != null || isInPictureInPictureMode || controlsBelowWanted()) return false
        return displayMode() == SessionService.MODE_DESKTOP || userAppDesktop()
    }

    private fun refreshKeyToolbar() {
        if (::sessionRoot.isInitialized) {
            navBarHeightPx = androidx.core.view.ViewCompat.getRootWindowInsets(sessionRoot)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        }
        val wanted = keyToolbarWanted()
        if (wanted != keyToolbarVisible) keyToolbarVisible = wanted
        if (!wanted) keyToolbarHeightPx = 0
        val barWanted = landscapeFabWanted()
        if (barWanted != landscapeKeyBarVisible) landscapeKeyBarVisible = barWanted
        if (!barWanted) landscapeKeyBarWidthPx = 0
        if (barWanted != landscapeFabVisible) landscapeFabVisible = barWanted
        updateDesktopKeyboardButton()
        layoutOutputForKeyboard()
    }

    private fun keyToolbarReserved(): Int = if (keyToolbarVisible) keyToolbarHeightPx else 0

    // Bottom inset the output must clear: the soft keyboard, or — when the toolbar is up but the
    // keyboard is hidden — the navigation/gesture bar, so the toolbar never sits on the gesture zone.
    private fun toolbarBottomOffset(): Int =
        maxOf(if (keyToolbarVisible) maxOf(imeHeightPx, navBarHeightPx) else imeHeightPx, pcKeyboardHeightPx)

    private fun keyboardAdaptActive(): Boolean {
        if (toolbarBottomOffset() + keyToolbarReserved() <= 0 || !::surfaceView.isInitialized || !::sessionRoot.isInitialized) return false
        val ori = resources.configuration.orientation
        if (ori != android.content.res.Configuration.ORIENTATION_PORTRAIT && ori != android.content.res.Configuration.ORIENTATION_LANDSCAPE) return false
        if (glassesScreen != null || bottomGame != null || isInPictureInPictureMode || controlsBelowWanted()) return false
        return com.droidhost.launcher.session.SessionDisplay.keyboardArea(sessionRoot.width, sessionRoot.height, toolbarBottomOffset(), keyToolbarReserved()) != null
    }

    private fun applyImeHeight(height: Int) {
        imeHeightPx = height.coerceAtLeast(0)
        refreshKeyToolbar()
    }

    // In portrait the soft keyboard and extra-keys toolbar overlay the fullscreen surface; shrink the
    // output view to the area above them so the compositor draws there and the guest resolution follows.
    private fun layoutOutputForKeyboard() {
        if (!::surfaceView.isInitialized || !::sessionRoot.isInitialized) return
        applySafeArea("keyboard")
    }

    // Single writer of the output surface layout: safe-area margins compose with the keyboard and
    // unfolded-controls height paths so the three never overwrite each other. Follow/screen resolutions
    // track the inset surface via surfaceChanged; fixed presets keep their resolution and letterbox.
    private fun applySafeArea(trigger: String) {
        if (!::surfaceView.isInitialized || !::sessionRoot.isInitialized) return
        val inPip = pipUi || isInPictureInPictureMode
        val snap = safeAreaSnapshot()
        val applied = if (safeAreaMode == SessionPrefs.SAFE_AREA_INSET && !inPip) appliedSafeInset(snap) else android.graphics.Rect()
        // The landscape right-edge key bar overlays the output; reserve its full footprint (the bar
        // reports visible width + end padding, which already includes the right safe inset, so take the
        // max rather than adding to avoid double-counting the inset). 0 when collapsed-away/disposed.
        if (landscapeKeyBarVisible) applied.right = maxOf(applied.right, landscapeKeyBarWidthPx)
        val rootLoc = IntArray(2)
        sessionRoot.getLocationOnScreen(rootLoc)
        val before = android.graphics.Rect(surfaceView.left + rootLoc[0], surfaceView.top + rootLoc[1], surfaceView.right + rootLoc[0], surfaceView.bottom + rootLoc[1])
        val rel = layoutOutputSurface(applied)
        val after = android.graphics.Rect(rel.left + rootLoc[0], rel.top + rootLoc[1], rel.right + rootLoc[0], rel.bottom + rootLoc[1])
        updateCornerMask(snap, inPip)
        recordInsetsProbe(trigger, snap, applied, before, after)
        if (::pip.isInitialized) pip.refresh()
    }

    private fun applyOrientationChoice(o: Int) {
        SessionPrefs.setOrientation(this, o); orientation = o
        applyFollowOrientation(resources.configuration)
    }

    private fun applySafeAreaChoice(m: Int) {
        SessionPrefs.setSafeAreaMode(this, m); safeAreaMode = m
        goFullscreen()
        applySafeArea("mode-change")
    }

    @androidx.compose.runtime.Composable
    private fun quickConfigState() = com.droidhost.launcher.ui.QuickConfigState(
        secureKeyboard = secureKeyboard,
        touchpadActive = touchMode.let { usingTouchpad() },
        refreshHz = if (refreshChoice > 0) refreshChoice else refreshHz().toInt(),
        refreshAuto = refreshChoice == 0,
        uiScalePercent = guestUiScale,
        hudOn = hudOn,
        orientationLabel = androidx.compose.ui.res.stringResource(SessionPrefs.orientationOptions.firstOrNull { it.first == orientation }?.second ?: R.string.setup_orientation_auto),
        safeAreaLabel = androidx.compose.ui.res.stringResource(SessionPrefs.safeAreaModeOptions.firstOrNull { it.first == safeAreaMode }?.second ?: R.string.safe_area_inset),
    )

    private fun quickConfigActions() = com.droidhost.launcher.ui.QuickConfigActions(
        onToggleSecureKeyboard = { toggleToolbarSecureKeyboard() },
        onToggleTouchMode = { toggleToolbarTouchMode() },
        onCycleRefreshRate = { toggleToolbarRefreshRate() },
        onCycleUiScale = { toggleToolbarUiScale() },
        onToggleHud = { val on = !hudOn; SessionPrefs.setHudEnabled(this, on); hudOn = on; hud.refresh() },
        onCycleOrientation = {
            val opts = SessionPrefs.orientationOptions
            applyOrientationChoice(opts[(opts.indexOfFirst { it.first == orientation } + 1) % opts.size].first)
        },
        onCycleSafeArea = {
            val opts = SessionPrefs.safeAreaModeOptions
            applySafeAreaChoice(opts[(opts.indexOfFirst { it.first == safeAreaMode } + 1) % opts.size].first)
        },
    )

    private fun layoutOutputSurface() = layoutOutputSurface(currentSafeInsets())

    private fun layoutOutputSurface(safe: android.graphics.Rect): android.graphics.Rect {
        val rootW = sessionRoot.width
        val rootH = sessionRoot.height
        val tabRow = unfoldedColumn?.getChildAt(0)?.height?.let {
            it - (com.droidhost.launcher.ui.BAR_HEIGHT.value * resources.displayMetrics.density + 0.5f).toInt()
        } ?: 0
        val pathHeight = when {
            controlsBelowWanted() -> com.droidhost.launcher.session.SessionDisplay.unfoldedGameHeight(rootW, rootH, tabRow)
            keyboardAdaptActive() -> com.droidhost.launcher.session.SessionDisplay.keyboardArea(rootW, rootH, toolbarBottomOffset(), keyToolbarReserved())!!.second
            else -> FrameLayout.LayoutParams.MATCH_PARENT
        }
        // Fixed-height paths end at the keyboard/controls top edge (pathHeight), which already covers
        // the bottom corners, so only safe.top is subtracted — not safe.bottom (F-7).
        val targetHeight = if (pathHeight == FrameLayout.LayoutParams.MATCH_PARENT) FrameLayout.LayoutParams.MATCH_PARENT
            else (pathHeight - safe.top).coerceAtLeast(0)
        val params = surfaceView.layoutParams as? FrameLayout.LayoutParams
        if (params == null || params.width != FrameLayout.LayoutParams.MATCH_PARENT || params.height != targetHeight ||
            params.leftMargin != safe.left || params.topMargin != safe.top || params.rightMargin != safe.right ||
            params.bottomMargin != safe.bottom || params.gravity != Gravity.TOP) {
            surfaceView.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, targetHeight, Gravity.TOP).apply {
                setMargins(safe.left, safe.top, safe.right, safe.bottom)
            }
        }
        val w = (rootW - safe.left - safe.right).coerceAtLeast(0)
        val h = (if (targetHeight == FrameLayout.LayoutParams.MATCH_PARENT) rootH - safe.top - safe.bottom else targetHeight).coerceAtLeast(0)
        return android.graphics.Rect(safe.left, safe.top, safe.left + w, safe.top + h)
    }

    private fun currentSafeInsets(): android.graphics.Rect {
        if (pipUi || isInPictureInPictureMode || safeAreaMode != SessionPrefs.SAFE_AREA_INSET) return android.graphics.Rect()
        return appliedSafeInset(safeAreaSnapshot())
    }

    // B-mode visual inset = per-edge max(cutout safeInset, rounded-corner inset). The corner inset is
    // r*(1-1/sqrt2) so a square clears the quarter-circle; the navigation bar is deliberately excluded
    // (immersive mode hides it, F-6). Cutout safeInsets are already in the current rotation's frame.
    private fun appliedSafeInset(snap: InsetsSnapshot): android.graphics.Rect {
        val f = 1f - 1f / kotlin.math.sqrt(2f)
        val r = snap.cornerRadii
        fun corner(a: Int, b: Int) = Math.ceil(f * maxOf(r[a], r[b]).toDouble()).toInt()
        return android.graphics.Rect(
            maxOf(snap.cutout.left, corner(0, 2)),
            maxOf(snap.cutout.top, corner(0, 1)),
            maxOf(snap.cutout.right, corner(1, 3)),
            maxOf(snap.cutout.bottom, corner(2, 3)),
        )
    }

    private fun safeAreaSnapshot(): InsetsSnapshot {
        val insets = if (::sessionRoot.isInitialized) androidx.core.view.ViewCompat.getRootWindowInsets(sessionRoot) else null
        val cut = insets?.displayCutout
        val cutout = android.graphics.Rect(cut?.safeInsetLeft ?: 0, cut?.safeInsetTop ?: 0, cut?.safeInsetRight ?: 0, cut?.safeInsetBottom ?: 0)
        val nav = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        val ges = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures())
        val navBars = android.graphics.Rect(nav?.left ?: 0, nav?.top ?: 0, nav?.right ?: 0, nav?.bottom ?: 0)
        val gestures = android.graphics.Rect(ges?.left ?: 0, ges?.top ?: 0, ges?.right ?: 0, ges?.bottom ?: 0)
        val radii = IntArray(4)
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            val d = (if (Build.VERSION.SDK_INT >= 30) display else null) ?: windowManager.defaultDisplay
            radii[0] = d.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            radii[1] = d.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
            radii[2] = d.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
            radii[3] = d.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
        }
        return InsetsSnapshot(cutout, navBars, gestures, radii)
    }

    private fun updateCornerMask(snap: InsetsSnapshot, pip: Boolean) {
        val mask = safeAreaMask ?: return
        val radius = snap.cornerRadii.maxOrNull() ?: 0
        mask.radius = radius
        mask.visibility = if (safeAreaMode == SessionPrefs.SAFE_AREA_INSET && !pip && radius > 0) View.VISIBLE else View.GONE
    }

    private fun recordInsetsProbe(trigger: String, snap: InsetsSnapshot, applied: android.graphics.Rect,
                                  before: android.graphics.Rect, after: android.graphics.Rect) {
        fun rect(r: android.graphics.Rect) = org.json.JSONObject()
            .put("left", r.left).put("top", r.top).put("right", r.right).put("bottom", r.bottom)
        val corners = org.json.JSONObject()
            .put("topLeft", snap.cornerRadii[0]).put("topRight", snap.cornerRadii[1])
            .put("bottomLeft", snap.cornerRadii[2]).put("bottomRight", snap.cornerRadii[3])
        val payload = org.json.JSONObject()
            .put("rotation", currentRotation())
            .put("safeAreaMode", safeAreaMode)
            .put("reported", org.json.JSONObject()
                .put("cutout", rect(snap.cutout))
                .put("navigationBars", rect(snap.navBars))
                .put("mandatorySystemGestures", rect(snap.gestures))
                .put("roundedCorner", corners))
            .put("appliedInset", rect(applied))
            .put("appliedRect", rect(after))
            .put("before", rect(before))
            .put("after", rect(after))
        com.droidhost.launcher.session.InsetsProbe.record(this, trigger, payload)
    }

    private fun currentRotation(): Int {
        @Suppress("DEPRECATION")
        return (if (Build.VERSION.SDK_INT >= 30) display else null)?.rotation ?: windowManager.defaultDisplay.rotation
    }

    private fun pasteToolbarText() {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        if (text.isNotEmpty()) deliverGuestText(text)
    }

    // The guest desktop is X11 (QT_QPA_PLATFORM=xcb): its apps never bind text-input-v3, so a commit
    // string is dropped ("no program accepts text input"). Deliver CJK/emoji and pasted text through the
    // guest clipboard + Ctrl+V instead, which any paste-capable X11/Wayland client accepts.
    private val guestTextQueue = ArrayDeque<String>()
    private var guestTextPumping = false

    private fun deliverGuestText(text: String) {
        if (text.isEmpty() || !CompositorHost.isStarted) return
        guestTextQueue.addLast(text)
        if (!guestTextPumping) pumpGuestText()
    }

    // The guest X11 clipboard is owned by droiddeck-clipboard, which serves the android-clipboard file
    // (inotify-driven); a Wayland-only setClipboardText never reaches X11 apps, so publish through
    // SessionClipboard to write that file, then wait for the watcher to re-read it before Ctrl+V. Commits
    // are serialized: the clipboard is one shared buffer, so overlapping set+paste pairs from a fast IME
    // would otherwise race and paste a later string twice.
    private fun pumpGuestText() {
        if (!CompositorHost.isStarted) { guestTextPumping = false; guestTextQueue.clear(); return }
        val text = guestTextQueue.removeFirstOrNull()
        if (text == null) { guestTextPumping = false; return }
        guestTextPumping = true
        sessionClipboard.publishText(text)
        uiHandler.postDelayed({
            if (CompositorHost.isStarted) {
                sendGuestKey(29, true, 16); sendGuestKey(47, true, 16)
                sendGuestKey(47, false, 16); sendGuestKey(29, false, 16)
            }
            uiHandler.postDelayed({ pumpGuestText() }, 40)
        }, 150)
    }

    private fun toggleToolbarTouchMode() {
        val next = if (usingTouchpad()) SessionPrefs.TOUCH_DIRECT else SessionPrefs.TOUCH_PAD
        SessionPrefs.setTouchMode(this, next)
        readPrefs()
    }

    private fun toggleToolbarSecureKeyboard() {
        secureKeyboard = !secureKeyboard
        SessionPrefs.setSecureKeyboard(this, secureKeyboard)
        keyboard?.setSecureKeyboard(secureKeyboard)
    }

    private fun toggleToolbarRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        val cur = display?.mode
        val rates = display?.supportedModes
            ?.filter { cur != null && it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            ?.map { it.refreshRate.toInt() }?.distinct()?.sortedDescending()
            ?: emptyList()
        if (rates.isEmpty()) return
        // Auto (0), follow the system peak and every supported rate below it, so the panel's top
        // rate stays an explicit choice rather than hidden behind auto; each tap steps down one
        // rate, then wraps.
        val peak = PerfMode.peakRefreshCap(this)
        val offered = rates.filter { peak <= 0f || it <= peak + 0.5f }.ifEmpty { rates }
        val sequence = listOf(0, RefreshRatePolicy.FOLLOW_PEAK) + offered
        val idx = sequence.indexOf(refreshChoice).coerceAtLeast(0)
        val next = sequence[(idx + 1) % sequence.size]
        SessionPrefs.setRefreshRateChoice(this, next)
        refreshChoice = next
        applyOutputPacing()
    }

    private fun toggleToolbarUiScale() {
        val next = when (guestUiScale) { 100 -> 150; 150 -> 200; else -> 100 }
        SessionPrefs.setGuestUiScalePercent(this, next)
        guestUiScale = next
        resizeOutputForWindow(surfaceW, surfaceH)
    }

    private fun followScale(): Float {
        val mode = displayMode()
        val choice = SessionPrefs.resolutionChoice(this, mode, com.droidhost.launcher.session.SessionDisplay.panelSize(this))
        return com.droidhost.launcher.session.SessionDisplay.followScale(choice) ?: 1f
    }

    private fun followChoice(): Boolean {
        val mode = displayMode()
        return com.droidhost.launcher.session.SessionDisplay.isFollow(
            SessionPrefs.resolutionChoice(this, mode, com.droidhost.launcher.session.SessionDisplay.panelSize(this)))
    }

    private fun applyFollowOrientation(config: android.content.res.Configuration) {
        val wanted = SessionPrefs.windowOrientation(this, SessionState.followScreen, config.smallestScreenWidthDp)
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (refreshActivityDisplayId() && started) {
            SessionService.setActivityDisplay(this, sessionActivityDisplayId)
        }
        cancelTouchGestures()
        applyFollowOrientation(newConfig)
        applyUnfoldedControls()
        resizeOutputForWindow(surfaceW, surfaceH)
        applySafeArea("orientation-change")
        // Orientation settles asynchronously after a resume/PiP exit; re-evaluate the key bar/FAB
        // here so they reappear once landscape is restored (Linus 08:28 #5).
        refreshKeyToolbar()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (holder !== outputHolder()) return
        cancelOutputTouches()
        surfaceW = 0
        surfaceH = 0
        glassesOutputActive = false
        bottomOutputActive = false
        if (CompositorHost.isStarted) WaylandCompositor.nativeSetCursorComposite(false)
        CompositorHost.detach(holder.surface)
        bottomGame?.takeIf { it.holder === holder }?.let { screen -> uiHandler.post { recoverBottomOutput(screen) } }
    }

    private fun cancelTouchGestures() {
        if (::touchscreenGestures.isInitialized) touchscreenGestures.cancel()
        if (::touchpad.isInitialized) touchpad.cancel()
        if (::directTouchHold.isInitialized) directTouchHold.cancel()
        if (::twoFingerGestures.isInitialized) twoFingerGestures.cancel()
        if (::scrollTouch.isInitialized) scrollTouch.cancel()
        scrollTouchGesture = false
        gesturePointerReady = false
        if (sessionTouchDown) dismissTouch = true
    }

    private fun panelBounds(): android.graphics.Rect = if (Build.VERSION.SDK_INT >= 30) {
        windowManager.maximumWindowMetrics.bounds
    } else {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun displayMode(): String = SessionPrefs.displayMode(this,
        // A resume intent (ACTION_RESUME) carries no EXTRA_MODE and onNewIntent replaces the activity
        // intent; fall back to the running session's mode so the key bar/FAB and the resolution prefs
        // stay on the desktop after a resume instead of flipping to Steam (Linus 08:28 #5).
        intent.getStringExtra(SessionService.EXTRA_MODE) ?: SessionState.mode, intent.getStringExtra(SessionService.EXTRA_PROGRAM))

    private fun outputSize(): Pair<Int, Int> =
        com.droidhost.launcher.session.SessionDisplay.resolveChoice(com.droidhost.launcher.session.SessionDisplay.panelSize(this),
            resolutionChoice(), SessionPrefs.portrait(this) && !controlsBelowWanted())

    private fun resolutionChoice(): String {
        val mode = displayMode()
        val program = intent.getStringExtra(SessionService.EXTRA_PROGRAM)
        // A flatpak app routed into the KWin desktop draws at the panel like the desktop does,
        // so it fills the screen and follows keyboard resize instead of a fixed gamescope size.
        val flatpakDesktop = intent.getStringExtra(SessionService.EXTRA_MODE) == SessionService.MODE_DESKTOP &&
            program == com.droidhost.launcher.runtime.FlatpakManager.LAUNCHER
        return if (!SessionPrefs.resolutionChosen(this, mode) &&
            ((intent.getStringExtra(SessionService.EXTRA_MODE) == SessionService.MODE_RUN &&
                Library.drawsAtPanel(program)) || flatpakDesktop))
            com.droidhost.launcher.session.SessionDisplay.MATCH_SCREEN
        else SessionPrefs.resolutionChoice(this, mode, com.droidhost.launcher.session.SessionDisplay.panelSize(this))
    }

    private fun refreshHz(): Float = refreshHz(null)

    private fun refreshHz(holder: SurfaceHolder?): Float {
        bottomGame?.takeIf { if (holder != null) holder === it.holder else bottomOutputActive }
            ?.hz?.takeIf { it > 1f }?.let { return minOf(it, PerfMode.peakRefreshCap(this)) }
        glassesScreen?.hz?.takeIf { it > 1f }?.let { return it }
        // The guest keeps rendering at the rate it can sustain; the panel vote below is what
        // follows the interaction, so the guest never sees a mode change.
        val intent = refreshIntent(true)
        return if (intent.maxHz > 1f) intent.maxHz else 60f
    }

    /** The rate the panel is asked for right now: idle low, peak while the user works. */
    private fun panelVoteHz(): Float {
        val intent = refreshIntent(refreshInteracting())
        return if (intent.dynamic) intent.targetHz else intent.maxHz
    }

    private fun refreshIntent(touching: Boolean): RefreshRatePolicy.Intent {
        val display = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        val cur = display?.mode
        // Aim at the panel's highest supported rate, never at its instantaneous rate: voting
        // that back to SurfaceControl feedback-locks the panel at its start rate (60 Hz).
        val modes = display?.supportedModes
            ?.filter { cur != null && it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            ?.map { RefreshRatePolicy.Mode(it.modeId, it.refreshRate) }
            .orEmpty()
        return RefreshRatePolicy.decide(
            RefreshRatePolicy.Request(
                modes = modes,
                systemPeakHz = PerfMode.peakRefreshCap(this),
                manualHz = SessionPrefs.refreshRateChoice(this),
                mirrorCapHz = mirrorRefreshLimit(),
                contentHz = 0f,
                touching = touching,
                idleHz = RefreshRatePolicy.IDLE_HZ,
                fpsLimit = outputFpsLimit(false),
            )
        )
    }

    private fun mirrorRefreshLimit(): Int =
        GlassesRendering.mirrorRefreshLimit(glassesSettings, glasses, glassesScreen != null)

    private fun outputFpsLimit(): Int = outputFpsLimit(pipUi)

    private fun outputFpsLimit(pip: Boolean): Int =
        SessionPrefs.compositorFpsLimit(mirrorRefreshLimit(), if (noSteamSession()) SessionState.fpsLimit else 0, pip)

    /**
     * True while the user is (or just was) interacting with the session.
     */
    private fun refreshInteracting(): Boolean =
        lastRefreshTouchAt > 0L && SystemClock.uptimeMillis() - lastRefreshTouchAt < REFRESH_IDLE_MS

    /**
     * Records an interaction and re-applies the pacing around it: the panel comes up to the
     * peak when the user starts working and falls back once the interaction stops.
     */
    private fun noteRefreshTouch(start: Boolean) {
        lastRefreshTouchAt = SystemClock.uptimeMillis()
        refreshHandler.removeCallbacks(refreshIdleRunnable)
        refreshHandler.postDelayed(refreshIdleRunnable, REFRESH_IDLE_MS)
        if (start) {
            refreshHandler.removeCallbacks(refreshBusyRunnable)
            refreshHandler.post(refreshBusyRunnable)
        }
    }

    /** The rate the content itself asks for: a running game or a glasses session. */
    private fun contentRefreshHz(): Float {
        bottomGame?.takeIf { bottomOutputActive }?.hz?.takeIf { it > 1f }?.let { return it }
        glassesScreen?.hz?.takeIf { it > 1f }?.let { return it }
        return 0f
    }

    private fun applyOutputPacing() {
        Log.i(TAG, "perf: " + PerfMode.apply(this, outputFpsLimit(false), mirrorRefreshLimit(), contentRefreshHz()))
        if (CompositorHost.isStarted) {
            val hz = refreshHz()
            val changed = kotlin.math.abs(SessionState.refreshHz - hz) > 0.1f
            CompositorHost.updatePacing(hz, outputFpsLimit())
            CompositorHost.setPanelVote(panelVoteHz())
            pushCardboard(activeCardboard)
            if (changed && ::surfaceView.isInitialized) applyFrameGen()
        }
    }

    private fun frameGenModeForActiveGame(request: Int): FrameGen.Mode {
        if (SessionState.mode == SessionService.MODE_RUN) {
            val activeAppId = (
                SessionState.gameId?.takeIf { it.toLongOrNull() != null }
                    ?: intent.getStringExtra(SessionService.EXTRA_GAME_ID)
            )?.toLongOrNull()
            return FrameGen.mode(this, activeAppId?.toString())
        }

        val cachedIds = LibraryCache.load(this)
            .mapNotNull { it.profileKey.toLongOrNull() }
            .toSet()

        var inventoryRevision = drawerGameInventoryRevision
        var ids = synchronized(frameGenInventoryLock) {
            if (frameGenInventoryRevision != inventoryRevision) {
                frameGenInventoryIds = null
                frameGenInventoryRevision = inventoryRevision
                frameGenInventoryLastAttemptAt = 0L
            }
            frameGenInventoryIds
        }
        if (ids == null) {
            val now = SystemClock.elapsedRealtime()
            val shouldScan = synchronized(frameGenInventoryLock) {
                val currentRevision = drawerGameInventoryRevision
                if (frameGenInventoryRevision != currentRevision) {
                    frameGenInventoryIds = null
                    frameGenInventoryRevision = currentRevision
                    frameGenInventoryLastAttemptAt = 0L
                }
                inventoryRevision = currentRevision
                if (frameGenInventoryIds != null) {
                    false
                } else if (
                    frameGenInventoryLastAttemptAt != 0L &&
                    now - frameGenInventoryLastAttemptAt < 15_000L
                ) {
                    false
                } else {
                    frameGenInventoryLastAttemptAt = now
                    true
                }
            }

            if (shouldScan) {
                val currentIds = runCatching {
                    Library.launchableGames(this, strictRead = true)
                        .mapNotNull { it.profileKey.toLongOrNull() }
                        .toSet()
                }.getOrNull()

                if (currentIds == null) {
                    if (frameGenInventoryRetryScheduled.compareAndSet(false, true)) {
                        uiHandler.postDelayed({
                            frameGenInventoryRetryScheduled.set(false)
                            val retry = synchronized(frameGenInventoryLock) {
                                frameGenInventoryIds == null
                            }
                            if (retry && !isFinishing && !isDestroyed) {
                                applyFrameGen()
                            }
                        }, 15_000L)
                    }
                } else {
                    var published = false
                    synchronized(frameGenInventoryLock) {
                        if (drawerGameInventoryRevision == inventoryRevision &&
                            frameGenInventoryRevision == inventoryRevision
                        ) {
                            ids = cachedIds + currentIds
                            frameGenInventoryIds = ids
                            published = true
                        }
                    }
                    if (published) {
                        if (frameGenInventoryRefreshScheduled.compareAndSet(false, true)) {
                            uiHandler.postDelayed({
                                frameGenInventoryRefreshScheduled.set(false)
                                if (frameGenActivityActive && !isFinishing && !isDestroyed) {
                                    synchronized(frameGenInventoryLock) {
                                        frameGenInventoryIds = null
                                        frameGenInventoryLastAttemptAt = 0L
                                    }
                                    applyFrameGen()
                                }
                            }, 15_000L)
                        }
                        if (frameGenRequests.get() != request) {
                            applyFrameGen()
                        }
                    }
                }
            }

            if (ids == null) {
                ids = synchronized(frameGenInventoryLock) {
                    frameGenInventoryIds
                } ?: emptySet()
            }
        }

        val activeAppId = AgentGuest.activeSteamAppId(
            this, cachedIds + (ids ?: emptySet())
        )
        if (activeAppId == null) return FrameGen.Mode.OFF
        return FrameGen.mode(this, activeAppId.toString())
    }

    private fun applyFrameGen(force: Boolean = false) {
        val request = synchronized(frameGenGlobalLock) {
            if (force) frameGenForcePending.set(true)
            frameGenRequests.incrementAndGet()
        }
        val hz = refreshHz()
        val pip = pipUi && mirrorRefreshLimit() <= 0
        Thread({
            val mode = if (pip) FrameGen.Mode.OFF else frameGenModeForActiveGame(request)
            val needsApply = synchronized(frameGenGlobalLock) {
                if (frameGenActivityGeneration != frameGenGlobalGeneration.get()) return@Thread
                if (request != frameGenRequests.get()) return@Thread
                if (!frameGenActivityActive || isFinishing || isDestroyed) return@Thread
                val lastAppliedHz = appliedFrameGenHz
                frameGenForcePending.get() || appliedFrameGenMode == null ||
                    mode != appliedFrameGenMode || lastAppliedHz == null ||
                    kotlin.math.abs(lastAppliedHz - hz) > 0.1f
            }
            val prepared = if (needsApply) FrameGen.prepareApply(this, mode) else null
            val problem = synchronized(frameGenGlobalLock) {
                if (frameGenActivityGeneration != frameGenGlobalGeneration.get()) return@Thread
                if (request != frameGenRequests.get()) return@Thread
                if (!frameGenActivityActive || isFinishing || isDestroyed) return@Thread
                val forcePending = frameGenForcePending.get()
                val lastAppliedHz = appliedFrameGenHz
                if (!forcePending && appliedFrameGenMode != null && mode == appliedFrameGenMode &&
                    lastAppliedHz != null && kotlin.math.abs(lastAppliedHz - hz) <= 0.1f
                ) {
                    null
                } else {
                    val ready = prepared ?: return@Thread
                    frameGenForcePending.set(false)
                    FrameGen.applyPrepared(this, ready, hz).also { problem ->
                        if (problem == null) {
                            appliedFrameGenMode = mode
                            appliedFrameGenHz = hz
                        } else {
                            appliedFrameGenMode = null
                            appliedFrameGenHz = null
                        }
                    }
                }
            }
            val state = Lossless.state(this)
            runOnUiThread {
                if (frameGenActivityGeneration != frameGenGlobalGeneration.get()) return@runOnUiThread
                lossless = state
                if (problem != null) Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
            }
        }, "frame-gen").start()
    }

    private fun syncLossless() {
        Thread({
            Lossless.sync(this)
            val state = Lossless.state(this)
            runOnUiThread { lossless = state }
        }, "lossless-sync").start()
    }

    private fun importLossless(dll: File) {
        Thread({
            val result = Lossless.import(this, dll)
            val message = Lossless.message(this, result)
            val state = Lossless.state(this)
            runOnUiThread {
                lossless = state
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                applyFrameGen(force = result == Lossless.ImportResult.UPDATED)
            }
        }, "lossless-import").start()
    }


    private fun watchSession() {
        val handler = Handler(Looper.getMainLooper())
        var ticks = 0
        val loadingStartedAt = SystemClock.elapsedRealtime()
        val poll = object : Runnable {
            override fun run() {
                if (!watching) return
                if (::pip.isInitialized) pip.refresh()
                if (SessionState.stopRequested && !SessionState.running && !installingRuntime &&
                    SessionState.phase != SessionPhase.STOPPING) {
                    SessionState.stopRequested = false
                    SessionEvents.transition(SessionPhase.IDLE, "session.cancelled")
                    collectStartArtifacts("session start cancelled")
                    finish()
                    return
                }
                if (loading.visible && !loading.ended && !SessionState.running && !installingRuntime &&
                    SessionLoadingDecision.shouldReturnToLauncher(
                        loadingStartedAt, SystemClock.elapsedRealtime(), SessionState.running, SessionState.phase)) {
                    finish()
                    return
                }
                if (loading.visible && !loading.ended) {
                    if (!installingRuntime) loading.update(this@SessionActivity, SessionState.logFile)
                    if (ticks++ % 2 == 0) loading.tick()
                }
                handler.postDelayed(this, 500)
            }
        }
        handler.post(poll)
    }

    private fun onSessionEnded(status: Int) {
        ended = true
        ++steamVrRequestGeneration
        if (isInPictureInPictureMode) {
            runOnUiThread { finish() }
            return
        }
        closeSecondScreen(reset = true)
        updateGlassesScreen()
        updateHeadTracker()
        Thread({
            val hint = sessionExitHint(status)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (status == 0) SessionState.takeRelaunch()?.let { next ->
                    next.putExtra(EXTRA_RETURN_HOME, intent.getBooleanExtra(EXTRA_RETURN_HOME, false))
                    next.putExtra(EXTRA_LINK_TASK, intent.getIntExtra(EXTRA_LINK_TASK, -1))
                    setIntent(next)
                    recreate()
                    return@runOnUiThread
                }
                showEnded(status, hint)
            }
        }, "session-end-hint").start()
    }

    private fun showEnded(status: Int, hint: EndHint?) {
        if (status == 0 && hint?.evenOnSuccess != true) {
            finish()
            return
        }
        val stopped = when (SessionState.mode) {
            SessionService.MODE_RUN -> com.droidhost.launcher.frontend.Library.nameForProgram(SessionState.program)
                ?.let { getString(R.string.session_ended_named, it) } ?: getString(R.string.session_ended_program)
            SessionService.MODE_DESKTOP -> getString(R.string.session_ended_desktop)
            else -> getString(R.string.session_ended_named, "Steam")
        }
        repairOffered = hint?.repair == true
        loading.showEnded(
            hint?.text ?: stopped,
            getString(R.string.session_ended_detail, status,
                SessionState.logFile?.path?.let { android.text.BidiFormatter.getInstance().unicodeWrap(it, android.text.TextDirectionHeuristics.LTR) }
                    ?: getString(R.string.session_ended_no_log)),
        )
        focusEndedScreen()
    }

    private fun releasePads() {
        inputMotion.stop()
        physicalInputBindings?.release()
        com.droidhost.launcher.input.HomeButtonShortcuts.cancel(this)
        backQamInput.cancel()
        padBridge?.releaseAll()
        joyConVr?.releaseButtons()
    }

    private fun focusEndedScreen() {
        drawerOpen = false
        releasePads()
        uiHandler.post { sessionOverlay.requestFocus() }
    }

    private fun repairRuntime() {
        val again = Intent(intent).putExtra(EXTRA_REPAIR_RUNTIME, true)
        closeAtOnce = true
        finish()
        startActivity(again)
    }

    private fun retrySession() {
        val again = Intent(intent)
        closeAtOnce = true
        finish()
        startActivity(again)
    }

    private class EndHint(val text: String, val evenOnSuccess: Boolean = false, val repair: Boolean = false)

    private fun runtimeDamageHint(): EndHint? {
        val broken = runCatching { com.droidhost.launcher.runtime.RuntimeHealth.brokenLibraryLinks(this) }.getOrDefault(emptyList())
        if (broken.isEmpty()) return null
        Log.w(TAG, "runtime has ${broken.size} broken library link(s): ${broken.take(8).joinToString()}")
        return EndHint(resources.getQuantityString(R.plurals.session_end_runtime_damaged, broken.size, broken.size, broken.first()), repair = true)
    }

    private fun presentationFault(): String? {
        runCatching { com.droidhost.launcher.wayland.WaylandCompositor.compositorFault() }.getOrNull()
            ?.takeIf { it.isNotEmpty() }?.let { return it }
        val waylandLog = SessionState.logDirectory?.let { File(it, "wayland.log") }?.takeIf { it.isFile } ?: return null
        return try {
            java.io.RandomAccessFile(waylandLog, "r").use { f ->
                val start = maxOf(0L, waylandLog.length() - 256L * 1024)
                f.seek(start)
                val bytes = ByteArray((waylandLog.length() - start).toInt())
                f.readFully(bytes)
                var fault: String? = null
                String(bytes, Charsets.ISO_8859_1).lineSequence().forEach { line ->
                    val i = line.indexOf("DD_PRESENT_FAULT: ")
                    if (i >= 0) fault = line.substring(i + 18).trim().ifEmpty { null }
                    else if (line.contains("presentation recovered: fault cleared")) fault = null
                }
                fault
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun prootFailureHint(): EndHint? {
        if (SessionState.failureCode != "PROOT_MISSING") return null
        val message = SessionState.failureMessage ?: return null
        return EndHint(message)
    }

    private fun presentationFaultHint(): EndHint? = presentationFault()?.let {
        EndHint(getString(R.string.session_end_present_fault, it), evenOnSuccess = true)
    }

    private fun sessionExitHint(status: Int): EndHint? = if (status == 0) presentationFaultHint()
        else runtimeDamageHint() ?: sessionEndHint(SessionState.logFile) ?: prootFailureHint()

    private fun sessionEndHint(log: File?): EndHint? {
        presentationFaultHint()?.let { return it }
        if (log == null || !log.isFile) return null
        return try {
            var enosys = 0
            var fexMissing = false
            val size = log.length()
            val text = java.io.RandomAccessFile(log, "r").use { f ->
                val start = maxOf(0L, size - 512L * 1024)
                f.seek(start)
                val bytes = ByteArray((size - start).toInt())
                f.readFully(bytes)
                String(bytes, Charsets.ISO_8859_1)
            }
            text.lineSequence().forEach { line ->
                if (line.contains("Function not implemented")) enosys++
                if (line.contains(FEX_MISSING)) fexMissing = true
            }
            val steamSetup = com.droidhost.launcher.session.SteamClientSetupFailure.find(text.lineSequence())
            val launchFailure = com.droidhost.launcher.session.SessionLaunchFailure.find(text.lineSequence())
            if (steamSetup != null) {
                val message = getString(if (steamSetup.download) R.string.session_end_steam_download else R.string.session_end_steam_setup)
                EndHint(listOfNotNull(message, steamSetup.curlError).joinToString("\n"))
            } else if (launchFailure == com.droidhost.launcher.session.SessionLaunchFailure.STEAM_ILLEGAL_INSTRUCTION) {
                val message = getString(R.string.session_end_steam_sigill)
                val fallback = if (SessionState.steamClientArch == "arm64") getString(R.string.session_end_steam_try_x64) else null
                EndHint(listOfNotNull(message, fallback).joinToString("\n"))
            } else if (launchFailure == com.droidhost.launcher.session.SessionLaunchFailure.VULKAN_DEVICE_MISSING) {
                val gpu = com.droidhost.launcher.gpu.GpuInfo.detect()
                val family = gpu.family
                val adreno = family != com.droidhost.launcher.gpu.GpuInfo.Family.NOT_ADRENO &&
                    family != com.droidhost.launcher.gpu.GpuInfo.Family.POWERVR && !family.mali
                val message = getString(R.string.session_end_vulkan_device)
                EndHint(if (adreno) message else "${gpu.name} (${family.label(gpu.name)})\n$message")
            } else if (fexMissing) {
                val what = com.droidhost.launcher.frontend.Library.nameForProgram(SessionState.program) ?: getString(R.string.session_end_program)
                EndHint(getString(R.string.session_end_fex_missing, what), evenOnSuccess = true)
            } else if (enosys >= 8) {
                EndHint(resources.getQuantityString(R.plurals.session_hint_enosys, enosys, enosys,
                    getString(R.string.perf_title), getString(R.string.perf_seccomp), getString(R.string.perf_xalia)))
            } else null
        } catch (e: Exception) {
            null
        }
    }


    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (com.droidhost.launcher.ui.AgentPet.handleBack(this, event)) return true
        // A keyboard or gamepad produces no touch events, so it would never wake the
        // refresh rate up to the peak rate.
        if (event.action == KeyEvent.ACTION_DOWN) noteRefreshTouch(true)
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                val steamVolume =
                    SessionState.mode == SessionService.MODE_STEAM && SessionState.running &&
                    SessionState.firstFrameSeen && !SessionState.suspended && !ended &&
                    !pipUi && !drawerOpen && !pcKeyboardOpen && !achievementsOpen &&
                    !gestureSettingsOpen && !inputSettingsOpen && !appTextFocus && window.decorView.hasWindowFocus()
                if (steamVolume) {
                    val audio = getSystemService(android.media.AudioManager::class.java)
                    if (com.droidhost.launcher.input.SteamVolumeKeys.dispatch(event, !audio.isVolumeFixed) { direction ->
                            audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, direction, 0)
                        }) return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        if (appTextFocus) return super.dispatchKeyEvent(event)
        if (!pipUi) {
            if (physicalInputBindings?.onKey(event, resumed && !drawerOpen && !pcKeyboardOpen && !achievementsOpen &&
                    !inputSettingsOpen && !gestureSettingsOpen && !SessionState.suspended && !loading.visible) == true) return true
            if (physicalShortcuts.onKey(
                    event,
                    enabled = resumed && SessionState.running && !SessionState.suspended &&
                        !(drawerOpen && event.keyCode == KeyEvent.KEYCODE_BUTTON_A) &&
                        !(drawerOpen && PhysicalShortcuts.isDrawerNavigationKey(event)) &&
                        (event.deviceId to event.keyCode) !in resumeKeysDown &&
                        !(::loading.isInitialized && (loading.visible || loading.ended)) &&
                        !pcKeyboardOpen && !achievementsOpen && !gestureSettingsOpen && !inputSettingsOpen,
                    steam = SessionState.mode == SessionService.MODE_STEAM,
                ) { action ->
                    pendingBackAction?.let(uiHandler::removeCallbacks)
                    pendingBackAction = null
                    drawerControllerActive = true
                    Log.i(TAG, "physical shortcut ${action.name} device=${event.deviceId} key=${event.keyCode} scan=${event.scanCode}")
                    when (action) {
                        PhysicalShortcuts.Action.STEAM -> sendSteamGuide()
                        PhysicalShortcuts.Action.QAM -> triggerSteamQam()
                        PhysicalShortcuts.Action.DROIDDECK -> drawerOpen = !drawerOpen
                    }
                }) return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            Log.i(TAG, String.format(java.util.Locale.ROOT, "back key device=%d (%s) source=0x%x flags=0x%x",
                event.deviceId, event.device?.name, event.source, event.flags))
        }
        val mouseToGuest = !pipUi && !appTextFocus && !drawerOpen && !pcKeyboardOpen && !achievementsOpen && !gestureSettingsOpen && !inputSettingsOpen &&
            !SessionState.suspended && !(::loading.isInitialized && (loading.visible || loading.ended))
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            com.droidhost.launcher.input.MouseBackInput.isInjectedBack(event)) lastExternalMouse = null
        val mouseBackHandled = mouseBackInput.onKeyEvent(event, mouseToGuest)
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            com.droidhost.launcher.input.MouseBackInput.isInjectedBack(event) && mouseToGuest) {
            val device = lastExternalMouse
            if (mouseBackHandled && device != null) {
                Log.i(TAG, String.format(java.util.Locale.ROOT,
                    "injected Back right-click mouse=\"%s\" (%04x:%04x, id %d, sources 0x%x, external=%s, virtual=%s)",
                    device.name, device.vendorId, device.productId, device.id, device.sources,
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || device.isExternal, device.isVirtual))
            } else if (!mouseBackHandled) {
                Log.i(TAG, "injected Back no external mouse found")
            }
        }
        if (mouseBackHandled) return true
        val backToQam = !pipUi && !appTextFocus && !drawerOpen && !pcKeyboardOpen && !achievementsOpen &&
            !inputSettingsOpen && !gestureSettingsOpen &&
            SessionState.mode == SessionService.MODE_STEAM && SessionState.running && SessionState.firstFrameSeen &&
            !SessionState.suspended && padBridge?.canHoldQam() == true
        if (backQamInput.onKeyEvent(event, backToQam)) {
            pendingBackAction?.let(uiHandler::removeCallbacks)
            pendingBackAction = null
            return true
        }
        if (pipUi) return true
        val pad = com.droidhost.launcher.input.JoyCon.normalize(event)
        if (pad !== event) return dispatchKeyEvent(pad)
        val fromController = PadBridge.isControllerKeyEvent(event)
        if (fromController && (drawerOpen || pcKeyboardOpen || achievementsOpen || inputSettingsOpen || gestureSettingsOpen || SessionState.suspended)) {
            padBridge?.setInputEnabled(false)
            padBridge?.onKeyEvent(event)
        }
        if (fromController && event.action == KeyEvent.ACTION_DOWN) {
            if (drawerOpen && !drawerControllerActive) focusDrawer()
            drawerControllerActive = true
        }
        if (fromController && event.keyCode == KeyEvent.KEYCODE_BUTTON_B && ::loading.isInitialized && loading.visible && !loading.ended && !drawerOpen) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                SessionService.stop(this)
                finish()
            }
            return true
        }
        if (::loading.isInitialized && loading.ended) {
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_B || event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) finish()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        val drawerShortcutKey = event.deviceId to event.keyCode
        if (fromController && (event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT || event.keyCode == KeyEvent.KEYCODE_BUTTON_START) &&
            ((drawerOpen && SessionState.mode == SessionService.MODE_STEAM) || drawerShortcutKey in drawerShortcutKeysDown)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                drawerShortcutKeysDown.add(drawerShortcutKey)
                if (event.repeatCount == 0) {
                    releaseDrawerDirection()
                    if (event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) sendSteamGuide() else triggerSteamQam()
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                drawerShortcutKeysDown.remove(drawerShortcutKey)
            }
            return true
        }
        if (drawerOpen) {
            if (fromController && (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 || event.keyCode == KeyEvent.KEYCODE_BUTTON_R1)) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    drawerPage = sessionDrawerPages(secondScreenDisplays.isNotEmpty(), glasses.present)
                        .step(drawerPage, if (event.keyCode == KeyEvent.KEYCODE_BUTTON_R1) 1 else -1)
                    releaseDrawerDirection()
                }
                return true
            }
            val handled = dispatchToDrawer(event)
            if (event.action == KeyEvent.ACTION_DOWN) {
                Log.i(TAG, "drawer key=${KeyEvent.keyCodeToString(event.keyCode)} handled=$handled viewFocused=${sessionOverlay.hasFocus()}")
            }
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_B || event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (!handled && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    if (drawerLayerOpen) drawerBackRequests++ else drawerOpen = false
                }
                releaseDrawerDirection()
            }
            return true
        }
        val resumeKey = event.keyCode == KeyEvent.KEYCODE_BUTTON_A || event.keyCode == KeyEvent.KEYCODE_BUTTON_START ||
            event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE || HomeGuideInput.isHome(event.keyCode)
        val resumeKeyId = event.deviceId to event.keyCode
        if (fromController && resumeKey && (SessionState.suspended || resumeKeyId in resumeKeysDown)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                resumeKeysDown.add(resumeKeyId)
                if (event.repeatCount == 0 && SessionState.suspended) SessionService.resume(this)
            } else if (event.action == KeyEvent.ACTION_UP) {
                resumeKeysDown.remove(resumeKeyId)
            }
            return true
        }
        if ((pcKeyboardOpen || achievementsOpen || inputSettingsOpen) && fromController) return super.dispatchKeyEvent(event)
        if (!fromController && event.keyCode != KeyEvent.KEYCODE_BACK && sendToTopDesktop(event)) return true
        if (joyConVr?.onKeyEvent(event) == true) return true
        if (fromController && event.keyCode != KeyEvent.KEYCODE_BACK && padMouseMode() && padMouse.onKey(event)) return true
        if (event.keyCode != KeyEvent.KEYCODE_BACK && padBridge?.onKeyEvent(event) == true) return true
        val keyboardKey = event.keyCode != KeyEvent.KEYCODE_BACK ||
            com.droidhost.launcher.input.GuestKeys.isKeyboardEscape(event.keyCode, event.scanCode)
        if (CompositorHost.isStarted && keyboardKey && !fromController) {
            val down = event.action == KeyEvent.ACTION_DOWN
            if (down && event.repeatCount > 0) return true
            val owner = if (event.deviceId <= 0) 16 else 8
            // Ctrl/Alt/Super (evdev L/R) held means a shortcut, not text: skip the soft-IME auto-cap Shift.
            val shortcutActive = heldKeys.anyDown(29, 97, 56, 100, 125, 126)
            if (com.droidhost.launcher.input.GuestKeys.send(event, shortcutActive) { code, pressed -> sendGuestKey(code, pressed, owner) }) return true
            // evdev carries only physical-key scancodes; CJK/emoji committed by a soft IME have none,
            // so deliver them through the Wayland text-input path (the same one toolbar Paste uses).
            val ch = event.unicodeChar
            if (down && ch > 0) {
                WaylandCompositor.textInputCommit(String(Character.toChars(ch)))
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun sendToTopDesktop(event: KeyEvent): Boolean {
        val key = event.deviceId to event.keyCode
        val owned = if (event.action == KeyEvent.ACTION_UP) topDesktopKeys.remove(key) else topDesktopFocused()
        if (!owned || !super.dispatchKeyEvent(event)) return false
        if (event.action == KeyEvent.ACTION_DOWN) topDesktopKeys += key
        return true
    }

    private fun topDesktopFocused(): Boolean {
        if (!bottomOutputActive) return false
        var view: View? = currentFocus
        while (view != null) {
            if (view is com.droidhost.launcher.ui.BottomDesktopPanel) return true
            view = view.parent as? View
        }
        return false
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (pipUi) return true
        notePress(event)
        if (PadBridge.isControllerMotionEvent(event) && (drawerOpen || pcKeyboardOpen || achievementsOpen || inputSettingsOpen || gestureSettingsOpen || SessionState.suspended)) {
            padBridge?.setInputEnabled(false)
            padBridge?.onMotionEvent(event)
        }
        if (drawerOpen && PadBridge.isControllerMotionEvent(event)) {
            if (!drawerControllerActive) focusDrawer()
            drawerControllerActive = true
            if (event.actionMasked == MotionEvent.ACTION_MOVE &&
                event.isFromSource(InputDevice.SOURCE_JOYSTICK)
            ) {
                dispatchDrawerDirection(event)
            }
            return true
        }
        if (drawerDirectionKey != KeyEvent.KEYCODE_UNKNOWN) releaseDrawerDirection()
        if ((pcKeyboardOpen || achievementsOpen || inputSettingsOpen) && PadBridge.isControllerMotionEvent(event)) return super.dispatchGenericMotionEvent(event)
        if (joyConVr?.onMotionEvent(event) == true) return true
        if (PadBridge.isControllerMotionEvent(event) && padMouseMode() && padMouse.onMotion(event)) return true
        if (padBridge?.onMotionEvent(event) == true) return true
        if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE) && !drawerOpen) {
            if (appUiOwnsPointer()) {
                if (super.dispatchGenericMotionEvent(event)) return true
                if (touchEditorOpen) return false
                if (onMouse(event)) return true
                return false
            }
            if (onMouse(event)) return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTrackballEvent(event: MotionEvent): Boolean =
        onCapturedPointer(event) || super.dispatchTrackballEvent(event)

    private fun controlTakesTouchAt(rawX: Float, rawY: Float): Boolean {
        val at = IntArray(2)
        fun takes(view: View, hit: (Float, Float) -> Boolean): Boolean {
            if (!view.isShown) return false
            view.getLocationOnScreen(at)
            val x = rawX - at[0]
            val y = rawY - at[1]
            return x >= 0f && y >= 0f && x < view.width && y < view.height && hit(x, y)
        }
        return onScreenControls?.let { takes(it, it::takesTouchAt) } == true ||
            steamTouchControls?.let { takes(it, it::takesTouchAt) } == true ||
            unfoldedPanel?.let { takes(it, it::takesTouchAt) } == true ||
            unfoldedDeckSurface?.let { takes(it, it::takesTouchAt) } == true ||
            unfoldedColumn?.getChildAt(0)?.let { takes(it) { _, _ -> true } } == true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (pipUi) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> noteRefreshTouch(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> noteRefreshTouch(false)
            MotionEvent.ACTION_MOVE -> lastRefreshTouchAt = SystemClock.uptimeMillis()
        }
        notePress(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN && event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
            drawerControllerActive = false
            gestureTouchStreamGate.reset()
        }
        return super.dispatchTouchEvent(event)
    }

    private fun dispatchDrawerDirection(event: MotionEvent) {
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val hatActive = maxOf(abs(hatX), abs(hatY)) >= DRAWER_HAT_THRESHOLD
        val x = if (hatActive) hatX else centeredStickAxis(event, MotionEvent.AXIS_X)
        val y = if (hatActive) hatY else centeredStickAxis(event, MotionEvent.AXIS_Y)
        val directionThreshold = if (drawerDirectionKey == KeyEvent.KEYCODE_UNKNOWN) {
            DRAWER_STICK_ENTER_THRESHOLD
        } else {
            DRAWER_STICK_EXIT_THRESHOLD
        }
        val previousWasHorizontal = drawerDirectionKey == KeyEvent.KEYCODE_DPAD_LEFT ||
            drawerDirectionKey == KeyEvent.KEYCODE_DPAD_RIGHT
        val horizontalWins = if (previousWasHorizontal) {
            abs(x) >= abs(y) * DRAWER_ACTIVE_DIRECTION_MARGIN
        } else {
            abs(x) > abs(y) * DRAWER_DIRECTION_MARGIN
        }
        val keyCode = when {
            maxOf(abs(x), abs(y)) < directionThreshold -> KeyEvent.KEYCODE_UNKNOWN
            horizontalWins && x < 0f -> KeyEvent.KEYCODE_DPAD_LEFT
            horizontalWins -> KeyEvent.KEYCODE_DPAD_RIGHT
            y < 0f -> KeyEvent.KEYCODE_DPAD_UP
            else -> KeyEvent.KEYCODE_DPAD_DOWN
        }
        val now = SystemClock.uptimeMillis()
        if (keyCode == drawerDirectionKey) return

        Log.i(TAG, "drawer axis source=${event.source} x=$x y=$y direction=$keyCode")
        releaseDrawerDirection()
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return

        drawerDirectionKey = keyCode
        drawerDirectionDeviceId = event.deviceId
        drawerDirectionDownTime = now
        drawerDirectionRepeatCount = 0
        dispatchDrawerKey(KeyEvent.ACTION_DOWN, 0, now)
        uiHandler.postDelayed(drawerDirectionRepeat, drawerFirstRepeatDelayMs)
    }

    private fun centeredStickAxis(event: MotionEvent, axis: Int): Float {
        val value = event.getAxisValue(axis)
        val flat = (event.device?.getMotionRange(axis, event.source)?.flat ?: 0f)
            .coerceIn(0f, 0.95f)
        val magnitude = abs(value)
        if (magnitude <= flat) return 0f

        val centered = ((magnitude - flat) / (1f - flat)).coerceIn(0f, 1f)
        return if (value < 0f) -centered else centered
    }

    private fun releaseDrawerDirection() {
        uiHandler.removeCallbacks(drawerDirectionRepeat)
        if (drawerDirectionKey == KeyEvent.KEYCODE_UNKNOWN) return
        dispatchDrawerKey(KeyEvent.ACTION_UP, 0, SystemClock.uptimeMillis())
        drawerDirectionKey = KeyEvent.KEYCODE_UNKNOWN
        drawerDirectionDeviceId = -1
        drawerDirectionRepeatCount = 0
    }

    private fun dispatchDrawerKey(action: Int, repeatCount: Int, eventTime: Long) {
        val event = KeyEvent(
            drawerDirectionDownTime, eventTime, action, drawerDirectionKey,
            repeatCount, 0, drawerDirectionDeviceId, 0, 0, InputDevice.SOURCE_DPAD,
        )
        if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
            Log.i(TAG, "drawer synthetic key=${KeyEvent.keyCodeToString(drawerDirectionKey)} viewFocused=${sessionOverlay.hasFocus()}")
        }
        dispatchToDrawer(event)
    }

    private fun dockedMenu(): SecondScreenPresentation? = secondScreenPresentation?.takeIf { drawerDocked && it.menuShown }

    private fun dispatchToDrawer(event: KeyEvent): Boolean {
        val bottom = dockedMenu()
        if (bottom != null && event.keyCode != KeyEvent.KEYCODE_BACK) return bottom.dispatchMenuKey(event)
        return super.dispatchKeyEvent(event)
    }

    private fun focusDrawer(): Boolean = dockedMenu()?.focusMenu() ?: sessionOverlay.requestFocus()

    private fun dockDrawer(): Boolean {
        if (pipUi || !started || glassesScreen != null || bottomGame != null || !::displayManager.isInitialized) return false
        val target = com.droidhost.launcher.input.DualScreen.sessionDisplay(this, displayManager, shownOnDisplayId) ?: return false
        if (secondScreenDisplays.none { it.id == target.displayId }) return false
        val shown = secondScreenPresentation?.display?.displayId
        return shown == null || shown == target.displayId
    }

    private fun openDockedMenu(): Boolean {
        val target = com.droidhost.launcher.input.DualScreen.sessionDisplay(this, displayManager, shownOnDisplayId) ?: return false
        return try {
            val presentation = secondScreenPresentation ?: secondScreenPresentation(target).also {
                selectedSecondScreenDisplay = target.displayId
                secondScreenPresentation = it
            }
            if (!presentation.isShowing) presentation.show()
            presentation.showMenu(true)
            updateKeyboardRoute()
            presentation.menuShown
        } catch (e: Exception) {
            Log.w(TAG, "could not open the menu on ${target.name}", e)
            if (secondScreenMode == SecondScreenMode.NONE) closeSecondScreen(reset = false)
            false
        }
    }

    private fun closeDockedMenu() {
        drawerDocked = false
        val presentation = secondScreenPresentation ?: return
        presentation.showMenu(false)
        if (secondScreenMode == SecondScreenMode.NONE) closeSecondScreen(reset = false) else updateKeyboardRoute()
    }


    private val relativeMouseRequests = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "relative-mouse").apply { isDaemon = true }
    }
    @Volatile private var desiredRelativeMouseMode = 0

    @Volatile private var relativeMouseRetries = 0

    private fun setRelativeMouse(mode: Int) {
        desiredRelativeMouseMode = mode
        relativeMouseRetries = 0
        requestRelativeMouse()
    }

    private fun requestRelativeMouse() {
        runCatching { relativeMouseRequests.execute { applyRelativeMouse() } }
    }

    private fun applyRelativeMouse() {
        val wanted = desiredRelativeMouseMode
        val touchpadRoute = com.droidhost.launcher.input.TouchRouter.decide(com.droidhost.launcher.input.TouchRouter.Snapshot(
            uiBlocking = false,
            mode = routedTouchMode,
            scrollLayer = false,
            steamSession = SessionState.mode == SessionService.MODE_STEAM,
            steamDesktopUi = SessionState.steamUi == "desktop",
        )) == com.droidhost.launcher.input.TouchRouter.Route.TOUCHPAD
        val mode = com.droidhost.launcher.input.TouchGestureConfig.gamescopeRelativeMouse(wanted, mouseAttached(), touchpadRoute)
        if (appliedRelativeMouseMode == mode) return
        val request = org.json.JSONObject()
            .put("kind", "exec")
            .put("argv", org.json.JSONArray(listOf("gamescopectl", "relative_mouse", mode.toString())))
            .put("timeout", 5.0)
        val result = runCatching { AgentGuest.call(this, request, 8_000, trusted = true) }
        val answer = result.getOrNull()
        val applied = answer?.optBoolean("ok") == true
            && answer.optInt("exitCode", -1) == 0
            && !answer.optBoolean("timedOut")
        if (applied) appliedRelativeMouseMode = mode
        else {
            Log.w(TAG, "gamescope did not take relative mouse $mode: ${result.exceptionOrNull() ?: answer}")
            if (relativeMouseRetries++ < RELATIVE_MOUSE_MAX_RETRIES) uiHandler.postDelayed({ requestRelativeMouse() }, 2_000)
        }
        if (desiredRelativeMouseMode != wanted) requestRelativeMouse()
    }

    private fun refreshGestureConfig() {
        gestureConfig = com.droidhost.launcher.input.GesturePrefs.read(this, gestureGame)
        directHoldBehavior = gestureConfig.directHoldBehavior
        relativeMouseMode = gestureConfig.relativeMouseMode
        setRelativeMouse(relativeMouseMode)
        gestureTouchStreamGate.reset()
        if (::touchscreenGestures.isInitialized) touchscreenGestures.configure(gestureConfig)
        if (::directTouchHold.isInitialized) directTouchHold.configure(gestureConfig)
        gesturePointerReady = false
        recognizedGesture = null
    }

    private val gestureOutput = object : TouchscreenGestures.Output {
        override fun moveTo(x: Float, y: Float) {
            val rect = pointerSurfaceRect() ?: return
            if (pointerLocked) {
                if (gesturePointerReady) moveBy(x - gesturePointerX, y - gesturePointerY, true)
            } else movePointer(x, y)
            gesturePointerX = if (pointerLocked) x else x.coerceIn(rect.left, rect.right)
            gesturePointerY = if (pointerLocked) y else y.coerceIn(rect.top, rect.bottom)
            gesturePointerReady = true
            cursorVisible = false
        }
        override fun moveBy(dx: Float, dy: Float, relative: Boolean) {
            val rect = (if (pointerLocked) drawnRect() else pointerSurfaceRect()) ?: return
            if (relative || pointerLocked) {
                val scale = sceneScale(rect)
                sendSceneDelta(dx * scale, dy * scale)
            } else moveTo(gesturePointerX + dx, gesturePointerY + dy)
        }
        override fun button(code: Int, down: Boolean) {
            heldButtons.set(16, code, down)
        }
        override fun prepareRelativePan() {
            if (pointerLocked) return
            val rect = pointerSurfaceRect() ?: return
            moveTo(rect.centerX(), rect.centerY())
        }
        override fun key(code: Int, down: Boolean) {
            if (down) gestureKeysDown.add(code) else gestureKeysDown.remove(code)
            heldKeys.set(2, code, down)
        }
        override fun wheel(steps: Int) { sendSceneWheel(steps) }
        override fun showKeyboard() { uiHandler.post { touchscreenGestures.cancel(); togglePcKeyboard() } }
        override fun gesture(gesture: TouchscreenGestures.Gesture) {
            recognizedGesture = gesture
            uiHandler.removeCallbacks(clearRecognizedGesture)
            uiHandler.postDelayed(clearRecognizedGesture, 1200)
        }
    }

    private val pointerListener = object : PointerGestures.Listener {
        override fun onMove(x: Float, y: Float) {
            if (pointerLocked) moveLockedPointer(x, y) else movePointer(x, y)
        }
        override fun onButton(button: Int, pressed: Boolean, x: Float, y: Float) {
            if (!pointerLocked) movePointer(x, y)
            heldButtons.set(1, button, pressed)
        }
        override fun onWheel(steps: Int) { sendSceneWheel(steps) }
        override fun onScroll(dx: Float, dy: Float) = fingerScroll(dx, dy)
        override fun onScrollEnd() = fingerScrollEnd()
        override fun onThreeFingerTap(): Boolean {
            uiHandler.post { togglePcKeyboard() }
            return true
        }
        override fun onZoom(steps: Int) {
            heldKeys.set(128, KEY_LEFTCTRL, true)
            sendSceneWheel(steps)
            heldKeys.set(128, KEY_LEFTCTRL, false)
        }
        override fun onLongPress() {
            @Suppress("DEPRECATION")
            (getSystemService(VIBRATOR_SERVICE) as? android.os.Vibrator)?.vibrate(15)
        }
    }

    private val scrollListener = object : ScrollTouchGestures.Listener {
        override fun onMove(x: Float, y: Float) {
            val rect = pointerSurfaceRect() ?: return
            val cx = x.coerceIn(rect.left, rect.right)
            val cy = y.coerceIn(rect.top, rect.bottom)
            WaylandCompositor.nativeSendPointer(1, InputSpace.x(cx - rect.left, rect.width()), InputSpace.y(cy - rect.top, rect.height()))
            cursorVisible = false
        }
        override fun onButton(button: Int, pressed: Boolean) {
            heldButtons.set(1, button, pressed)
        }
        override fun onScroll(dx: Float, dy: Float) {
            val rect = pointerSurfaceRect() ?: return
            val out = SessionState.outputSize
            scrollRestX += dx * out.first / rect.width()
            scrollRestY += dy * out.second / rect.height()
            val h = scrollRestX.toInt()
            val v = scrollRestY.toInt()
            if (h == 0 && v == 0) return
            scrollRestX -= h
            scrollRestY -= v
            WaylandCompositor.nativeSendSceneInput(11, ScrollTouchGestures.wheelUnits(v, out.second), ScrollTouchGestures.wheelUnits(h, out.first))
        }
        override fun onLongPress() = pointerListener.onLongPress()
    }

    private val padMouseListener = object : PadMouse.Listener {
        override fun active(): Boolean = padMouseMode()
        override fun onScrollStart() {
            scrollRestX = 0f
            scrollRestY = 0f
            val rect = pointerSurfaceRect() ?: return
            val x = rect.left + rect.width() * PAD_SCROLL_POINTER_X
            WaylandCompositor.nativeSendPointer(1, InputSpace.x(x - rect.left, rect.width()), InputSpace.y(rect.centerY() - rect.top, rect.height()))
            cursorVisible = false
        }
        override fun onScroll(dx: Float, dy: Float) = scrollListener.onScroll(dx, dy)
        override fun onKey(evdev: Int, pressed: Boolean) = sendGuestKey(evdev, pressed)
        override fun onKeyboard() {
            uiHandler.post { togglePcKeyboard() }
        }
        override fun onNavigate() {
            cursorVisible = false
        }
        override fun scrollSpeed(): Float = (pointerSurfaceRect()?.height() ?: 0f) * PAD_SCROLL_HEIGHTS_PER_S
    }

    private fun padMouseMode(): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (inputUsesLocalActions) {
            if (padMouseOn) padMouse.reset()
            padMouseOn = false
            return false
        }
        if (now - padMouseCheckedAt < PAD_MOUSE_CHECK_MS) return padMouseOn
        padMouseCheckedAt = now
        val on = !pointerLocked && EpicClient.launcherFocused(this) && !EpicClient.playing(this)
        if (padMouseOn && !on) padMouse.reset()
        if (!padMouseOn && on) padBridge?.releaseAll()
        padMouseOn = on
        return on
    }

    private fun scrollTouchMode(): Boolean =
        (routedTouchMode == SessionPrefs.TOUCH_AUTO || routedTouchMode == SessionPrefs.TOUCH_DIRECT) && padMouseMode()

    private fun fingerScroll(dx: Float, dy: Float) {
        val rect = pointerSurfaceRect() ?: return
        val out = SessionState.outputSize
        scrollRestX += dx * out.first / rect.width() * AXIS_UNITS_PER_PIXEL
        scrollRestY += dy * out.second / rect.height() * AXIS_UNITS_PER_PIXEL
        val h = scrollRestX.toInt()
        val v = scrollRestY.toInt()
        if (h == 0 && v == 0) return
        scrollRestX -= h
        scrollRestY -= v
        WaylandCompositor.nativeSendSceneInput(12, v, h)
    }

    private fun fingerScrollEnd() {
        scrollRestX = 0f
        scrollRestY = 0f
        WaylandCompositor.nativeSendSceneInput(12, 0, 0)
    }

    private fun placeTouchpadAtGuest(rect: android.graphics.RectF) {
        if (pointerLocked || !CompositorHost.isStarted || outputView().width <= 0 || outputView().height <= 0) return
        if (!WaylandCompositor.nativeCursorInputPos(cursorPosBuf)) return
        val x = rect.left + cursorPosBuf[0] / InputSpace.WIDTH.toFloat() * rect.width()
        val y = rect.top + cursorPosBuf[1] / InputSpace.HEIGHT.toFloat() * rect.height()
        touchpad.place(x.coerceIn(rect.left, rect.right), y.coerceIn(rect.top, rect.bottom))
    }

    private fun moveLockedPointer(x: Float, y: Float) {
        val rect = drawnRect() ?: return
        val scale = sceneScale(rect)
        sendSceneDelta((x - rect.centerX()) * scale, (y - rect.centerY()) * scale)
        touchpad.place(rect.centerX(), rect.centerY())
        cursorVisible = false
    }

    private fun movePointer(x: Float, y: Float, fromMouse: Boolean = false) {
        val rect = pointerSurfaceRect() ?: return
        val cx = x.coerceIn(rect.left, rect.right)
        val cy = y.coerceIn(rect.top, rect.bottom)
        WaylandCompositor.nativeSendPointer(1, InputSpace.x(cx - rect.left, rect.width()), InputSpace.y(cy - rect.top, rect.height()))
        showCursor(cx, cy, fromMouse)
    }

    private fun moveInputPointer(dx: Float, dy: Float) {
        if (pointerLocked) {
            sendSceneDelta(dx, dy)
            cursorVisible = false
            return
        }
        val rect = if (glassesOutputActive) pointerSurfaceRect() else drawnRect()
        val pointerRect = rect ?: return
        val position = cursorPos
        val x = if (position.x >= 0f) position.x.coerceIn(pointerRect.left, pointerRect.right) else pointerRect.centerX()
        val y = if (position.y >= 0f) position.y.coerceIn(pointerRect.top, pointerRect.bottom) else pointerRect.centerY()
        val out = SessionState.outputSize
        val nextX = (x + dx * pointerRect.width() / out.first)
            .coerceIn(pointerRect.left, pointerRect.right)
        val nextY = (y + dy * pointerRect.height() / out.second)
            .coerceIn(pointerRect.top, pointerRect.bottom)
        movePointer(nextX, nextY)
        // Make frame-callback updates visible to drawing before this frame's traversal.
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    }

    private fun onPadInput() {
        if (inputUsesPointer && !pointerLocked) return
        lastPadInputMs = android.os.SystemClock.uptimeMillis()
        uiHandler.removeCallbacks(cursorHide)
        mouseOwnsCursor = false
        cursorVisible = false
    }

    private fun moveCapturedMouse(dx: Float, dy: Float) {
        val rect = drawnRect() ?: return
        val scale = sceneScale(rect)
        WaylandCompositor.sendPointerDelta(dx, dy)
        showCursor(
            (cursorPos.x + dx / scale).coerceIn(rect.left, rect.right),
            (cursorPos.y + dy / scale).coerceIn(rect.top, rect.bottom),
            fromMouse = true,
        )
    }

    private fun showCursor(x: Float, y: Float, fromMouse: Boolean = false) {
        cursorPos = androidx.compose.ui.geometry.Offset(x, y)
        syncClientCursor()
        mouseOwnsCursor = fromMouse
        uiHandler.removeCallbacks(cursorResync)
        cursorResyncIdle = 0
        if (fromMouse || !touchDrivesPointer()) uiHandler.postDelayed(cursorResync, 60)
        if (clientHidesCursor) { cursorVisible = false; return }
        if (!inputUsesPointer && !fromMouse && directTouchCursorHidden()) { cursorVisible = false; return }
        if (!inputUsesPointer && android.os.SystemClock.uptimeMillis() - lastPadInputMs < CURSOR_PAD_HOLD_MS) return
        cursorVisible = true
        uiHandler.removeCallbacks(cursorHide)
        if (!fromMouse && SessionState.mode == SessionService.MODE_STEAM && SessionState.steamUi != "desktop") uiHandler.postDelayed(cursorHide, 2500)
    }

    private fun touchDrivesPointer(): Boolean =
        routedTouchMode == SessionPrefs.TOUCH_DIRECT ||
            (routedTouchMode == SessionPrefs.TOUCH_AUTO && !usingTouchpad())

    private fun directTouchCursorHidden(): Boolean = !directCursorOn && touchDrivesPointer()

    private fun syncClientCursor(): Boolean {
        if (!CompositorHost.isStarted) return false
        if (WaylandCompositor.nativeCursorSerial() == cursorSerial) return false
        val n = WaylandCompositor.nativeCursorSnapshot(cursorBuf)
        if (n < 6) return false
        val serial = cursorBuf[0]
        if (serial == 0 || serial == cursorSerial) return false
        cursorSerial = serial
        clientHidesCursor = cursorBuf[1] != 0
        if (clientHidesCursor) return true
        val w = cursorBuf[2]
        val h = cursorBuf[3]
        if (w <= 0 || h <= 0 || n < 6 + w * h) return false
        val bitmap = try {
            android.graphics.Bitmap.createBitmap(cursorBuf, 6, w, w, h, android.graphics.Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.w(TAG, "cursor bitmap failed", e)
            return false
        }
        cursorImage = bitmap.asImageBitmap()
        cursorHotX = cursorBuf[4]
        cursorHotY = cursorBuf[5]
        val width = surfaceView.width.takeIf { it > 0 }
        val height = surfaceView.height.takeIf { it > 0 }
        val out = SessionState.outputSize
        if (width != null && height != null)
            cursorImageScale = minOf(width / out.first.toFloat(), height / out.second.toFloat())
        return true
    }

    private var dockedToDisplay = false
    private var automaticPanel: Boolean
        get() = SessionState.secondScreenAutomatic
        set(value) { SessionState.secondScreenAutomatic = value }

    private val shownOnDisplayId: Int get() =
        if (Build.VERSION.SDK_INT >= 30) display?.displayId ?: windowManager.defaultDisplay.displayId
        else windowManager.defaultDisplay.displayId

    private fun refreshSecondScreenDisplays() {
        if (!::displayManager.isInitialized) return
        val primaryId = shownOnDisplayId
        val candidates = SecondScreenDisplays.available(displayManager, primaryId)
            .filter { glassesScreen == null || it.id != glasses.displayId }
        val oldIds = secondScreenDisplays.map { it.id }.toSet()
        secondScreenDisplays = candidates
        reconcileDock(primaryId)
        bottomSwapAvailable = bottomGame != null || bottomGameDisplay() != null
        val newIds = candidates.map { it.id }.toSet()
        if (secondScreenMode != SecondScreenMode.NONE && oldIds.isNotEmpty() && selectedSecondScreenDisplay !in newIds) {
            closeSecondScreen(reset = true)
            SessionState.secondScreenAutoOpened = false
            return
        }
        if (selectedSecondScreenDisplay !in newIds) selectedSecondScreenDisplay = candidates.firstOrNull()?.id ?: -1
        if (secondScreenMode != SecondScreenMode.NONE && candidates.isEmpty()) {
            closeSecondScreen(reset = true)
            SessionState.secondScreenAutoOpened = false
        } else if (started && secondScreenMode != SecondScreenMode.NONE && secondScreenPresentation == null) showSecondScreen(secondScreenMode)
        else if (started && !ended && ::loading.isInitialized && !loading.visible) openDualScreenControls()
        updateKeyboardRoute()
    }

    private fun reconcileDock(primaryId: Int) {
        val nowDocked = com.droidhost.launcher.input.DualScreen.dockedToDisplay(displayManager, primaryId)
        val automaticOnBuiltIn = automaticPanel && secondScreenMode != SecondScreenMode.NONE &&
            displayManager.getDisplay(selectedSecondScreenDisplay)?.let(com.droidhost.launcher.input.DualScreen::builtIn) == true
        if (com.droidhost.launcher.input.DualScreen.leavesBottomOnDock(dockedToDisplay, nowDocked, SessionPrefs.dualScreenSessionMode(this), automaticOnBuiltIn)) {
            closeSecondScreen(reset = true)
            SessionState.secondScreenAutoOpened = false
        }
        dockedToDisplay = nowDocked
    }

    private fun openDualScreenControls() {
        if (SessionState.secondScreenAutoOpened || secondScreenMode != SecondScreenMode.NONE || pipUi) return
        if (!SessionPrefs.dualScreenSessionControls(this)) return
        val target = com.droidhost.launcher.input.DualScreen.sessionDisplay(this, displayManager, shownOnDisplayId) ?: return
        if (secondScreenDisplays.none { it.id == target.displayId }) return
        SessionState.secondScreenAutoOpened = true
        selectedSecondScreenDisplay = target.displayId
        selectSecondScreenMode(openingPanel())
        automaticPanel = secondScreenMode != SecondScreenMode.NONE
        dualControlsProvisional = ::loading.isInitialized && loading.visible
    }

    private val desktopSession get() = loadingMode() == SessionService.MODE_DESKTOP || userAppDesktop()

    private fun leaveDeckPanel() {
        if (secondScreenMode == SecondScreenMode.DECK_CONTROLS && !SessionState.deckPad) selectSecondScreenMode(secondScreenMode)
    }

    private fun openingPanel() = SecondScreenMode.opening(SessionPrefs.secondScreenPanel(this, desktopSession), SessionState.deckPad,
        bottomPages().isNotEmpty(), com.droidhost.launcher.session.BottomDesktop.available(), desktopSession)

    private fun settleDualScreenControls() {
        if (!dualControlsProvisional || pipUi || !started || (::loading.isInitialized && loading.visible)) return
        dualControlsProvisional = false
        if (secondScreenMode == SecondScreenMode.NONE) return
        val wanted = openingPanel()
        if (wanted != secondScreenMode) selectSecondScreenMode(wanted) else secondScreenPresentation?.retryTerminal()
    }

    private fun selectSecondScreenDisplay(displayId: Int) {
        if (secondScreenDisplays.none { it.id == displayId }) return
        selectedSecondScreenDisplay = displayId
        SessionState.secondScreenDisplay = displayId
        if (secondScreenMode != SecondScreenMode.NONE) showSecondScreen(secondScreenMode)
    }

    private fun closeBottomPanel() {
        if (dockDrawer()) drawerOpen = true else selectSecondScreenMode(SecondScreenMode.NONE)
    }

    private fun selectSecondScreenMode(mode: SecondScreenMode) {
        dualControlsProvisional = false
        if (mode == SecondScreenMode.NONE) {
            closeSecondScreen(reset = true)
            return
        }
        if (secondScreenDisplays.isEmpty()) {
            panelMode(SecondScreenMode.NONE)
            return
        }
        if (selectedSecondScreenDisplay !in secondScreenDisplays.map { it.id }) {
            selectedSecondScreenDisplay = secondScreenDisplays.first().id
        }
        showSecondScreen(mode)
    }

    private fun showSecondScreen(requested: SecondScreenMode) {
        if (pipUi || !started) return
        val mode = if (requested == SecondScreenMode.DECK_CONTROLS && !SessionState.deckPad) openingPanel() else requested
        val target = displayManager.getDisplay(selectedSecondScreenDisplay)
        if (target == null || !target.isValid || (target.flags and Display.FLAG_PRESENTATION) == 0) {
            closeSecondScreen(reset = false)
            return
        }
        if (com.droidhost.launcher.input.DualScreen.taken(target.displayId) || bottomGame?.display?.displayId == target.displayId) {
            if (secondScreenPresentation != null) closeSecondScreen(reset = false)
            panelMode(mode)
            return
        }
        var presentation = secondScreenPresentation
        if (presentation?.display?.displayId != target.displayId) {
            if (target.displayId in inputWindowDisplays) {
                panelMode(mode)
                return
            }
            dropDockedDrawer()
            presentation?.closeControls()
            presentation = secondScreenPresentation(target)
            secondScreenPresentation = presentation
        }
        try {
            if (!presentation.isShowing) presentation.show()
            presentation.showMode(mode)
            panelMode(mode)
            SessionState.secondScreenDisplay = selectedSecondScreenDisplay
            updateKeyboardRoute()
        } catch (e: Exception) {
            Log.w(TAG, "could not show second-screen controls on ${target.name}", e)
            closeSecondScreen(reset = true)
        }
    }

    private fun secondScreenPresentation(target: Display) = SecondScreenPresentation(
        this, target,
        onSteamMenu = ::tapSteamButton,
        onQam = ::tapQam,
        onClose = ::closeBottomPanel,
        pad = padBridge,
        onKeyboardClosed = ::bottomKeyboardClosed,
        onMenu = { drawerOpen = true },
        onMenuTouched = {
            if (drawerPinned) {
                drawerPinned = false
                drawerOpenState = true
                updateKeyboardRoute()
            }
        },
        menu = {
            DroidHostTheme { SessionMenu(docked = true) }
        },
        onSwap = if (bottomSwapAvailable && com.droidhost.launcher.input.DualScreen.builtIn(target)) ({ putGameOnBottom(true) }) else null,
        onDeckPanel = ::selectDeckPanel,
        dashboard = if (bottomPages().isEmpty()) null else ({
            DroidHostTheme {
                BottomDashboard(
                    bottomPages(), com.droidhost.launcher.ui.SessionBottomTab.picked(SessionState.sessionId),
                    gameStarts = gameStarts,
                    onPage = { com.droidhost.launcher.ui.SessionBottomTab.pick(SessionState.sessionId, it) },
                    strip = { pageId ->
                        com.droidhost.launcher.ui.SessionBottomStrip(pageId) { if (::hud.isInitialized) hud.liveFps else null }
                    },
                )
            }
        }),
    )

    private fun bottomPages(): List<BottomPage> = sessionBottomPages(BottomPageActions(
        takeScreenshot = ::captureScreenshot,
        fps = { if (::hud.isInitialized) hud.liveFps else null },
        runningGame = { gestureGame },
    ))

    private fun captureScreenshot(onDone: (Boolean) -> Unit) = copyGameFrame { bitmap ->
        if (bitmap == null) {
            onDone(false)
            return@copyGameFrame
        }
        Thread {
            val saved = com.droidhost.launcher.session.BottomScreenshots.save(applicationContext, bitmap)
            bitmap.recycle()
            runOnUiThread { onDone(saved) }
        }.start()
    }

    private val gameFrame: ((android.graphics.Bitmap?) -> Unit) -> Unit = { copyGameFrame(it) }

    /** The game's own surface, without anything DroidHost draws over it; the caller recycles the bitmap. */
    private fun copyGameFrame(onFrame: (android.graphics.Bitmap?) -> Unit) {
        val source = if (glassesOutputActive) glassesScreen?.surfaceView else if (bottomOutputActive) bottomGame?.surfaceView
            else if (::surfaceView.isInitialized) surfaceView else null
        val width = source?.width ?: 0
        val height = source?.height ?: 0
        if (source == null || width <= 0 || height <= 0 || source.holder.surface?.isValid != true) {
            onFrame(null)
            return
        }
        val bitmap = try {
            android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            onFrame(null)
            return
        }
        try {
            android.view.PixelCopy.request(source, bitmap, { result ->
                if (result != android.view.PixelCopy.SUCCESS) {
                    bitmap.recycle()
                    onFrame(null)
                } else onFrame(bitmap)
            }, uiHandler)
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
            onFrame(null)
        }
    }

    private fun tapSteamButton() {
        if (SessionState.mode == SessionService.MODE_STEAM) padBridge?.triggerSteamMenu()
    }

    fun inputEditorDisplay(role: InputRole): Display? {
        val main = window.decorView.display
        if (role == InputRole.PRIMARY) return bottomGame?.display ?: main
        if (bottomGame != null) return main
        return com.droidhost.launcher.input.SecondScreenDisplays.editorCandidates(selectedSecondScreenDisplay,
            secondScreenDisplays.map { it.id }, com.droidhost.launcher.input.DualScreen::taken).firstNotNullOfOrNull(displayManager::getDisplay)
    }

    fun inputWindowShown(displayId: Int) { inputWindowDisplays += displayId }

    fun inputWindowClosed(displayId: Int) {
        inputWindowDisplays -= displayId
        if (started && displayId !in inputWindowDisplays && secondScreenMode != SecondScreenMode.NONE && secondScreenPresentation == null) showSecondScreen(secondScreenMode)
    }

    /** A flatpak/AppImage/script app runs in its own X11 session (MODE_RUN) but is a
     *  desktop app: it shares the VM desktop's touchpad cursor, mouse buttons and
     *  two-row key toolbar rather than the game pad. */
    private fun userAppDesktop(): Boolean =
        SessionState.mode == SessionService.MODE_RUN &&
            com.droidhost.launcher.runtime.UserApps.launches(intent.getStringExtra(SessionService.EXTRA_PROGRAM))

    private fun refreshInputProfile() {
        val library = com.droidhost.launcher.input.InputLibraries.read(this)
        val desktop = loadingMode() == SessionService.MODE_DESKTOP || userAppDesktop()
        inputProfile = library.compileActive(desktop, secondScreenMode.panel(this))
        primaryInputLayout = library.activeLayout(desktop, InputRole.PRIMARY)
        adaptiveSticks = primaryInputLayout?.adaptiveSticks
        quickButtons = primaryInputLayout?.takeIf { it.editable }?.let { l -> l.quickButtons.associateWith { it !in l.style.hidden } }.orEmpty()
        secondaryInputLayout = library.panelLayout(desktop, secondScreenMode.panel(this))
        deckPanelLayouts = com.droidhost.launcher.input.DeckPanel.entries.associateWith { library.panelLayout(desktop, it.bindings) }
        inputUsesLocalActions = InputControl.padControls.any { inputProfile.action(InputRole.PHYSICAL, it) !is InputAction.Native }
        inputUsesPointer = inputProfile.bindings.values.any { bindings ->
            bindings.values.any { it is InputAction.Pointer || it is InputAction.MouseButton || it is InputAction.Scroll }
        } || inputProfile.elements.values.any { bindings ->
            bindings.values.any { it is InputAction.Pointer || it is InputAction.MouseButton || it is InputAction.Scroll }
        } || inputProfile.clicks.values.any { bindings -> bindings.values.any { it is InputAction.MouseButton } }
            || inputProfile.keys.any { it.action is InputAction.MouseButton }
        physicalInputBindings?.configure(inputProfile.keys)
        padBridge?.setInputProfile(inputProfile)
        DeckControls.refresh()
        onScreenControls?.updateLayout(primaryInputLayout)
        bottomInputControls?.updateLayout(primaryInputLayout)
        unfoldedPanel?.updateLayout(primaryInputLayout)
        if (unfoldedPanel != null) applyUnfoldedControls()
        showUnfoldedDeckPanel()
        updateOnScreenPad()
        secondScreenPresentation?.refreshControls()
    }

    private fun tapQam() {
        if (SessionState.mode == SessionService.MODE_STEAM) padBridge?.triggerQam()
    }

    private fun selectDeckPanel(panel: com.droidhost.launcher.input.DeckPanel) {
        if (SessionPrefs.deckPanel(this) == panel) return
        releasePads()
        SessionPrefs.setDeckPanel(this, panel)
        refreshInputProfile()
    }

    private fun chooseUnfoldedControls(on: Boolean) {
        SessionPrefs.setUnfoldedControls(this, on)
        unfoldedControls = on
        applyUnfoldedControls()
    }

    private fun chooseUnfoldedControlsWithController(on: Boolean) {
        SessionPrefs.setUnfoldedControlsWithController(this, on)
        unfoldedControlsWithController = on
        applyUnfoldedControls()
    }

    private fun refreshControls() {
        applyUnfoldedControls()
        updateOnScreenControls()
    }

    private fun controlsBelowWanted(): Boolean {
        if (!::sessionRoot.isInitialized || glassesScreen != null || bottomGame != null || cardboard.enabled) return false
        return SessionPrefs.controlsBelowWanted(this, SessionState.mode, sessionRoot.width, sessionRoot.height,
            pipUi || isInPictureInPictureMode)
    }

    private fun applyUnfoldedControls() {
        if (!::sessionRoot.isInitialized) return
        val width = sessionRoot.width
        val height = sessionRoot.height
        val wanted = controlsBelowWanted()
        val tabRow = unfoldedColumn?.getChildAt(0)?.height?.let {
            it - (com.droidhost.launcher.ui.BAR_HEIGHT.value * resources.displayMetrics.density + 0.5f).toInt()
        } ?: 0
        val gameHeight = if (wanted) com.droidhost.launcher.session.SessionDisplay.unfoldedGameHeight(width, height, tabRow)
            else FrameLayout.LayoutParams.MATCH_PARENT
        applySafeArea("unfolded")
        val portrait = !com.droidhost.launcher.session.SessionDisplay.foldable(this)
        val dock = if (SessionState.deckPad) com.droidhost.launcher.input.OnScreenLayout.Dock.deck(portrait, deckPanelLayouts[com.droidhost.launcher.input.DeckPanel.GAMEPAD])
            else com.droidhost.launcher.input.OnScreenLayout.Dock(portrait, false)
        var panel = unfoldedPanel
        if (panel != null && (!wanted || panel.dock != dock)) {
            sessionRoot.removeView(unfoldedColumn)
            unfoldedColumn = null
            unfoldedDeckSurface = null
            unfoldedDeckPanel = null
            unfoldedPanel = null
            panel = null
            if (!wanted) updateOnScreenControls()
        }
        if (!wanted) return
        if (panel == null) {
            panel = OnScreenControls(this, padBridge, dock).also { it.updateLayout(primaryInputLayout) }
            val column = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                addView(unfoldedBar().apply {
                    addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                        if (bottom - top != oldBottom - oldTop) post { applyUnfoldedControls() }
                    }
                }, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(panel, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            }
            sessionRoot.addView(column, sessionRoot.indexOfChild(surfaceView) + 1)
            unfoldedColumn = column
            unfoldedPanel = panel
            showUnfoldedDeckPanel()
            updateOnScreenControls()
        }
        unfoldedColumn?.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height - gameHeight, Gravity.BOTTOM)
    }

    private fun unfoldedBar(): View = com.droidhost.launcher.ui.bottomScreenBarView(this) {
        val deck = unfoldedDeckPanel
        com.droidhost.launcher.ui.sessionBarModel(getString(if (deck != null) R.string.second_mode_deck_controls else R.string.deck_tab_gamepad),
            { chooseUnfoldedControls(false) }, { drawerOpen = true }, ::tapSteamButton, ::tapQam,
            tabs = deck?.let { com.droidhost.launcher.ui.deckPanelTabs(this, it, ::selectDeckPanel) })
    }

    private fun showUnfoldedDeckPanel() {
        val column = unfoldedColumn
        val panel = unfoldedPanel
        val selected = SessionPrefs.deckPanel(this).takeIf { column != null && panel?.dock?.grips == true }
        unfoldedDeckPanel = selected
        val layout = selected?.takeIf { it != com.droidhost.launcher.input.DeckPanel.GAMEPAD }?.let { deckPanelLayouts[it] }
        if (layout != null && unfoldedDeckSurface?.tag == layout) return
        unfoldedDeckSurface?.let { it.releaseInputs(); column?.removeView(it) }
        unfoldedDeckSurface = null
        if (column == null || panel == null) return
        if (layout == null) { panel.visibility = View.VISIBLE; return }
        panel.releaseAll()
        panel.visibility = View.GONE
        unfoldedDeckSurface = com.droidhost.launcher.ui.InputSurfaceView(this, padBridge, layout.elements, InputRole.PRIMARY, layout.style, haptics = true).also {
            it.tag = layout
            column.addView(it, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun bottomKeyboardPresentation(): SecondScreenPresentation? {
        if (!started) return null
        if (secondScreenPresentation?.showsKeyboard != true && dockDrawer()) {
            val target = com.droidhost.launcher.input.DualScreen.sessionDisplay(this, displayManager, shownOnDisplayId) ?: return null
            if (drawerOpen || drawerPinned) drawerOpen = false
            typingReturnMode = secondScreenMode
            selectedSecondScreenDisplay = target.displayId
            selectSecondScreenMode(SecondScreenMode.KEYBOARD_TRACKPAD)
        }
        return secondScreenPresentation?.takeIf { it.showsKeyboard && it.display != null }
    }

    private fun openBottomKeyboard() {
        val presentation = bottomKeyboardPresentation() ?: return
        presentation.requestKeyboard(forField = true)
        com.droidhost.launcher.ui.SessionTyping.focusDisplay(this, presentation.display.displayId)
    }

    private fun onGameTextField(focused: Boolean) {
        if (!focused || !com.droidhost.launcher.ui.WowChat.isWow(AgentGuest.gameProgram)) wowChat.chatClosed()
        else if (resumed && !pipUi && !pcKeyboardOpen &&
            resources.configuration.hardKeyboardHidden != android.content.res.Configuration.HARDKEYBOARDHIDDEN_NO) {
            keyboard?.takeIf { it.shown }?.hide()
            wowChat.chatOpened()
        }
    }

    private fun placeWowChat() {
        val open = wowChat.request != null
        val shown = wowChatBottom
        wowChatOnTop = false
        if (open && shown == null) {
            val presentation = bottomKeyboardPresentation()
            if (presentation == null) {
                wowChatOnTop = true
                return
            }
            wowChatBottom = presentation
            presentation.showChat(onLost = {
                if (wowChatBottom === presentation) {
                    wowChatBottom = null
                    wowChatOnTop = wowChat.request != null
                }
            }) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.activity.compose.LocalActivityResultRegistryOwner provides this,
                    androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides this,
                ) { DroidHostTheme { com.droidhost.launcher.ui.WowChatPanel(wowChat) } }
            }
            com.droidhost.launcher.ui.SessionTyping.focusDisplay(this, presentation.display.displayId)
        } else if (!open && shown != null) {
            wowChatBottom = null
            shown.hideChat()
            if (secondScreenPresentation === shown) bottomKeyboardClosed()
        }
    }

    private fun sendWowChat(text: String, replace: Boolean) {
        val host = keyboard ?: return
        if (replace) {
            selectGameField()
            if (text.isEmpty()) host.tap(KeyEvent.KEYCODE_DEL)
        } else {
            endGameField()
        }
        host.type(text)
        host.tap(KeyEvent.KEYCODE_ENTER)
        uiHandler.postDelayed({
            if (AgentGuest.gameTextField && com.droidhost.launcher.ui.WowChat.isWow(AgentGuest.gameProgram)) endGameField()
        }, FIELD_SETTLE_MS)
    }

    private fun endGameField() {
        WaylandCompositor.nativeSendKey(KEY_END, 1)
        WaylandCompositor.nativeSendKey(KEY_END, 0)
    }

    private fun selectGameField(vararg then: Int) {
        heldKeys.set(256, KEY_LEFTCTRL, true)
        try {
            for (key in intArrayOf(KEY_A) + then) {
                heldKeys.set(256, key, true)
                heldKeys.set(256, key, false)
            }
        } finally { heldKeys.release(256) }
    }

    private fun readGameField(done: (String?) -> Unit) {
        val opened = wowChat.request
        val stillOpen = { wowChat.request === opened && AgentGuest.gameTextField }
        sessionClipboard.captureGuest(FIELD_READ_MS, onTimeout = { if (stillOpen()) endGameField() }) { text ->
            if (text != null && stillOpen()) endGameField()
            done(text)
        }
        selectGameField(KEY_C)
    }

    private fun cancelWowChat() {
        keyboard?.tap(KeyEvent.KEYCODE_ESCAPE)
    }

    private fun bottomKeyboardClosed() {
        com.droidhost.launcher.ui.SessionTyping.returnFocus(this, taskId)
        val mode = typingReturnMode ?: return
        typingReturnMode = null
        uiHandler.post { if (secondScreenMode == SecondScreenMode.KEYBOARD_TRACKPAD) selectSecondScreenMode(mode) }
    }

    private fun updateKeyboardRoute() {
        AgentGuest.routeKeyboard(this, SessionState.mode == SessionService.MODE_STEAM &&
            (secondScreenPresentation?.showsKeyboard == true || dockDrawer()) &&
            SessionPrefs.androidTextFieldKeyboard(this))
    }

    private fun dropDockedDrawer() {
        drawerPinned = false
        if (!drawerDocked) return
        drawerDocked = false
        drawerLayerOpen = false
        drawerOpenState = false
    }

    private fun closeSecondScreen(reset: Boolean) {
        dropDockedDrawer()
        val focused = secondScreenPresentation?.window?.decorView?.hasWindowFocus() == true
        secondScreenPresentation?.closeControls()
        secondScreenPresentation = null
        if (focused && started) com.droidhost.launcher.ui.SessionTyping.returnFocus(this, taskId)
        else com.droidhost.launcher.ui.SessionTyping.close()
        updateKeyboardRoute()
        if (reset) {
            panelMode(SecondScreenMode.NONE)
            automaticPanel = false
        }
    }

    private fun panelMode(mode: SecondScreenMode) {
        val rebind = secondScreenMode.panel(this) != mode.panel(this)
        secondScreenMode = mode
        SessionState.secondScreenMode = mode
        if (rebind) refreshInputProfile()
    }

    private fun effectiveTouchMode(): String {
        val options = steamTouchOptions
        if (options == null || steamTouchControls?.visibility != View.VISIBLE) return SessionPrefs.touchMode(this)
        return when {
            options.inputMode == com.droidhost.launcher.input.SteamTouchConfig.INPUT_CONTROLLER -> SessionPrefs.TOUCH_OFF
            SessionPrefs.touchMode(this) == SessionPrefs.TOUCH_GESTURES -> SessionPrefs.TOUCH_GESTURES
            options.mouseMode == com.droidhost.launcher.input.SteamTouchConfig.MOUSE_RELATIVE -> SessionPrefs.TOUCH_PAD
            else -> SessionPrefs.TOUCH_DIRECT
        }
    }

    private fun applyTouchRouting() {
        val next = effectiveTouchMode()
        if (::touchpad.isInitialized) {
            val speed = steamTouchOptions?.trackpadSensitivity?.takeIf { steamTouchControls?.visibility == View.VISIBLE } ?: 1f
            touchpad.sensitivity = 1.15f * speed
        }
        if (next == routedTouchMode) return
        if (::touchscreenGestures.isInitialized) touchscreenGestures.cancel()
        gesturePointerReady = false
        if (::touchpad.isInitialized) touchpad.cancel()
        if (::directTouchHold.isInitialized) directTouchHold.cancel()
        if (::twoFingerGestures.isInitialized) twoFingerGestures.cancel()
        if (::scrollTouch.isInitialized) scrollTouch.cancel()
        if (CompositorHost.isStarted &&
            (deliversTouches(routedTouchMode) || deliversTouches(next)))
            WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
        if (next == SessionPrefs.TOUCH_OFF) cursorVisible = false
        gestureTouchStreamGate.reset()
        routedTouchMode = next
        requestRelativeMouse()
        if (directTouchCursorHidden()) cursorVisible = false
    }

    private fun deliversTouches(mode: String) =
        mode == SessionPrefs.TOUCH_DIRECT || mode == SessionPrefs.TOUCH_AUTO

    private fun usingTouchpad(): Boolean = when (routedTouchMode) {
        SessionPrefs.TOUCH_PAD -> true
        SessionPrefs.TOUCH_DIRECT -> false
        else -> SessionState.mode != SessionService.MODE_STEAM || SessionState.steamUi == "desktop"
    }

    private fun drawerTouchMode(): String = when (routedTouchMode) {
        SessionPrefs.TOUCH_GESTURES, SessionPrefs.TOUCH_DIRECT,
        SessionPrefs.TOUCH_OFF, SessionPrefs.TOUCH_PAD -> routedTouchMode
        else -> if (usingTouchpad()) SessionPrefs.TOUCH_PAD else SessionPrefs.TOUCH_DIRECT
    }

    private val gamePictureBounds = FloatArray(4)
    private var topPictureMapped = false

    private fun sceneScale(rect: android.graphics.RectF): Float =
        SessionState.outputSize.first / rect.width()

    // Clearing button owners emits releases, so backend transitions share their lock with all mouse writes.
    private fun openEvdevMouse(): Unit = synchronized(heldButtons) {
        if (evdevMouseActive || !evdevMouseOn) return
        val writer = mouseWriter ?: com.droidhost.launcher.input.FakeInputWriter(
            File(LinuxRuntime.sessionRoot(this), "dev/input").absolutePath,
            com.droidhost.launcher.input.FakeInputWriter.MOUSE_SLOT,
        ).also { mouseWriter = it }
        if (!writer.open()) return
        heldButtons.clear()
        evdevMouseActive = true
        lastMouseX = Float.NaN
        lastMouseY = Float.NaN
        Log.i(TAG, "raw mouse channel active (pointer locked)")
    }

    private fun closeEvdevMouse(): Unit = synchronized(heldButtons) {
        if (!evdevMouseActive) return
        heldButtons.clear()
        mouseWriter?.softRelease()
        evdevMouseActive = false
        Log.i(TAG, "raw mouse channel idle")
    }

    private fun releaseEvdevMouse(): Unit = synchronized(heldButtons) {
        if (evdevMouseActive) heldButtons.clear()
        evdevMouseActive = false
        mouseWriter?.destroy()
        mouseWriter = null
        Log.i(TAG, "raw mouse channel removed")
    }

    private fun sendSceneDelta(dx: Float, dy: Float): Unit = synchronized(heldButtons) {
        val writer = if (evdevMouseActive) mouseWriter else null
        if (writer != null) writer.writeMouseDelta(dx, dy)
        else WaylandCompositor.sendPointerDelta(dx, dy)
    }

    private fun sendSceneButton(code: Int, down: Boolean): Unit = synchronized(heldButtons) {
        val raw = if (down) evdevMouseActive.also { guestButtonsDown[code] = it }
            else guestButtonsDown.remove(code) ?: evdevMouseActive
        val writer = if (raw) mouseWriter else null
        if (writer != null) writer.writeMouseButton(code.toShort(), down)
        else WaylandCompositor.nativeSendSceneInput(3, code, if (down) 1 else 0)
    }

    private fun sendSceneWheel(steps: Int, horizontal: Boolean = false): Unit = synchronized(heldButtons) {
        val writer = if (evdevMouseActive) mouseWriter else null
        if (writer != null) writer.writeMouseWheel(if (horizontal) 0 else -steps, if (horizontal) steps else 0, 120)
        else if (horizontal) WaylandCompositor.nativeSendSceneInput(11, 0, steps * 120)
        else WaylandCompositor.nativeSendSceneInput(4, steps, 0)
    }

    private fun sendMouseDelta(x: Float, y: Float) {
        cursorVisible = false
        val previousX = lastMouseX
        val previousY = lastMouseY
        lastMouseX = x
        lastMouseY = y
        val rect = drawnRect() ?: return
        if (previousX.isNaN() || previousY.isNaN()) return
        val scale = sceneScale(rect)
        sendSceneDelta((x - previousX) * scale, (y - previousY) * scale)
    }

    private fun drawnRect(): android.graphics.RectF? {
        val view = outputView()
        val width = view.width.takeIf { it > 0 } ?: return null
        val height = view.height.takeIf { it > 0 } ?: return null
        // Touch/mouse events and the cursor overlay are in the root view's frame, while the
        // surface is inset by the safe-area margins; express the picture rect in root
        // coordinates so input mapping and cursor placement share one frame.
        val viewLeft = view.left.toFloat()
        val viewTop = view.top.toFloat()
        topPictureMapped = CompositorHost.isStarted && WaylandCompositor.nativeGamePictureRect(gamePictureBounds)
        if (topPictureMapped) {
            val rect = android.graphics.RectF(
                gamePictureBounds[0], gamePictureBounds[1],
                gamePictureBounds[2], gamePictureBounds[3]
            )

            if (glassesOutputActive) {
                val mode = glassesScreen?.display?.mode ?: return null
                val outputWidth = mode.physicalWidth.takeIf { it > 0 } ?: return null
                val outputHeight = mode.physicalHeight.takeIf { it > 0 } ?: return null
                val scaleX = width.toFloat() / outputWidth
                val scaleY = height.toFloat() / outputHeight

                return android.graphics.RectF(
                    rect.left * scaleX + viewLeft,
                    rect.top * scaleY + viewTop,
                    rect.right * scaleX + viewLeft,
                    rect.bottom * scaleY + viewTop
                )
            }

            rect.offset(viewLeft, viewTop)
            return rect
        }
        val out = SessionState.outputSize
        val scale = minOf(width / out.first.toFloat(), height / out.second.toFloat())
        val drawnW = out.first * scale
        val drawnH = out.second * scale
        val left = (width - drawnW) / 2f
        val top = (height - drawnH) / 2f
        return android.graphics.RectF(left + viewLeft, top + viewTop, left + drawnW + viewLeft, top + drawnH + viewTop)
    }

    /**
     * Where the pointer can travel on this view. With the glasses owning the output the view is
     * not showing the picture, so the whole view is the touchpad; using the letterboxed picture
     * rect there would leave the pointer unable to reach the scene edges.
     */
    private fun pointerSurfaceRect(): android.graphics.RectF? {
        val view = outputView()
        val area = PointerSpace.area(view.width, view.height, glassesOutputActive, drawnRect())
        // drawnRect() is root-framed already; the glasses full-view rect is surface-local.
        if (glassesOutputActive) area?.offset(view.left.toFloat(), view.top.toFloat())
        return area
    }

    private var ignoreGameTouch = false
    private var touchEditorOpen by mutableStateOf(false)
    private var lockedSwipeUsed = false
    private var touchSlop = 0f
    private var lockedSwipeX = 0f
    private var lockedSwipeY = 0f
    private var dismissTouch = false
    private var sessionTouchDown = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) return onMouse(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sessionTouchDown = true
                dismissTouch = false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> sessionTouchDown = false
        }
        if (drawerOpen && drawerDocked && event.actionMasked == MotionEvent.ACTION_DOWN) {
            drawerLayerOpen = false
            drawerOpenState = false
            drawerPinned = true
            updateKeyboardRoute()
            dismissTouch = true
        }
        if (dismissTouch) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) dismissTouch = false
            return true
        }
        val uiBlocking = drawerOpen || achievementsOpen || gestureSettingsOpen || inputSettingsOpen || pipUi || SessionState.suspended
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !uiBlocking && routedTouchMode != SessionPrefs.TOUCH_GESTURES) {
            scrollTouchGesture = scrollTouchMode()
            scrollRestX = 0f
            scrollRestY = 0f
        }
        val snapshot = com.droidhost.launcher.input.TouchRouter.Snapshot(
            uiBlocking = uiBlocking,
            mode = routedTouchMode,
            scrollLayer = scrollTouchGesture,
            steamSession = SessionState.mode == SessionService.MODE_STEAM,
            steamDesktopUi = SessionState.steamUi == "desktop",
        )
        val route = com.droidhost.launcher.input.TouchRouter.decide(snapshot)
        if (route != touchRoute) {
            Log.i(TAG, "touch route $touchRoute -> $route (mode=$routedTouchMode steamUi=${SessionState.steamUi} scrollLayer=$scrollTouchGesture)")
            touchRoute = route
        }
        return when (route) {
            com.droidhost.launcher.input.TouchRouter.Route.BLOCKED,
            com.droidhost.launcher.input.TouchRouter.Route.OFF -> true
            com.droidhost.launcher.input.TouchRouter.Route.GESTURES -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) gesturePointerReady = false
                touchscreenGestures.onTouch(event)
            }
            com.droidhost.launcher.input.TouchRouter.Route.SCROLL -> scrollTouch.onTouch(event)
            else -> {
                if (com.droidhost.launcher.input.TouchRouter.steamKeyboardZone(snapshot)) {
                    val wasActive = threeFingerTap.active && event.actionMasked != MotionEvent.ACTION_DOWN
                    if (threeFingerTap.onTouch(event)) padBridge?.triggerSteamKeyboard()
                    if (threeFingerTap.active && !wasActive) {
                        if (route == com.droidhost.launcher.input.TouchRouter.Route.TOUCHPAD) touchpad.cancel()
                        else {
                            directTouchHold.cancel()
                            WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
                        }
                    }
                    if (threeFingerTap.active || wasActive) return true
                }
                if (route == com.droidhost.launcher.input.TouchRouter.Route.TOUCHPAD) {
                    val rect = (if (pointerLocked) drawnRect() else pointerSurfaceRect()) ?: return false
                    if (touchpad.bounds != rect) {
                        val fresh = touchpad.bounds.width() <= 1f
                        touchpad.bounds = rect
                        if (fresh) touchpad.place(rect.centerX(), rect.centerY())
                    }
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        touchpad.desktop = SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()
                        placeTouchpadAtGuest(rect)
                    }
                    touchpad.onTouch(event)
                } else {
                    dispatchDirectTouch(event)
                }
            }
        }
    }

    private val directTouchSink = object : DirectTouchHold.Touch {
        override fun down(pointerId: Int, x: Float, y: Float) = sendDirectTouch(0, pointerId, x, y)
        override fun move(pointerId: Int, x: Float, y: Float) = sendDirectTouch(1, pointerId, x, y)
        override fun up(pointerId: Int, x: Float, y: Float) = sendDirectTouch(2, pointerId, x, y)
        override fun cancel() = WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
    }

    private fun sendDirectTouch(action: Int, pointerId: Int, x: Float, y: Float) {
        val rect = drawnRect() ?: return
        val cx = x.coerceIn(rect.left, rect.right)
        val cy = y.coerceIn(rect.top, rect.bottom)
        WaylandCompositor.nativeSendTouch(action, pointerId,
            InputSpace.x(cx - rect.left, rect.width()), InputSpace.y(cy - rect.top, rect.height()))
        showCursor(cx, cy)
    }

    private fun dispatchDirectTouch(event: MotionEvent): Boolean {
        val rect = drawnRect() ?: return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN)
            ignoreGameTouch = topPictureMapped && !rect.contains(event.x, event.y)
        if (ignoreGameTouch) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                directTouchHold.cancel()
                WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
            }
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) ignoreGameTouch = false
            return true
        }
        if ((SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()) && twoFingerGestures.onTouch(event)) return true
        return forwardTouch(event, rect)
    }

    private fun forwardTouch(event: MotionEvent, rect: android.graphics.RectF): Boolean {
        val swipeX = lockedSwipeX
        val swipeY = lockedSwipeY
        if (programLocksPointer() && event.actionMasked == MotionEvent.ACTION_MOVE && !lockedSwipeUsed &&
            abs(event.x - swipeX) <= touchSlop && abs(event.y - swipeY) <= touchSlop) return true
        val anchor = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && event.actionIndex == 0 && event.pointerCount > 1) 1 else 0
        lockedSwipeX = event.getX(anchor)
        lockedSwipeY = event.getY(anchor)
        if ((event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) && lockedSwipeUsed) {
            lockedSwipeUsed = false
            directTouchHold.cancel()
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) lockedSwipeUsed = false
        if (lockedSwipeUsed && (event.actionMasked != MotionEvent.ACTION_MOVE || !programLocksPointer())) return true
        if (programLocksPointer() && event.actionMasked == MotionEvent.ACTION_MOVE) {
            if (lockedSwipeUsed) directTouchHold.cancelPendingHold() else directTouchHold.cancelTouch()
            lockedSwipeUsed = true
            val scale = sceneScale(rect)
            sendSceneDelta((event.x - swipeX) * scale, (event.y - swipeY) * scale)
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!pointerLocked) showCursor(event.x.coerceIn(rect.left, rect.right), event.y.coerceIn(rect.top, rect.bottom))
            if (WaylandCompositor.nativeFocusTakesTouch()) {
                listOf(PointerGestures.BTN_LEFT, PointerGestures.BTN_RIGHT, PointerGestures.BTN_MIDDLE).forEach {
                    heldButtons.set(1, it, false)
                }
            }
        }
        directTouchHold.onTouch(event)
        return true
    }

    private fun onMouse(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_ENTER ->
                if (evdevMouseActive) sendMouseDelta(event.x, event.y) else movePointer(event.x, event.y, fromMouse = true)
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (evdevMouseActive) sendMouseDelta(event.x, event.y) else movePointer(event.x, event.y, fromMouse = true)
                guestMouseButton(event.actionButton)?.let { heldButtons.set(8, it, event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS) }
            }
            MotionEvent.ACTION_SCROLL -> {
                val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (v != 0f) sendSceneWheel(-Math.round(v))
            }
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {}
            else -> return false
        }
        return true
    }

    private fun isHardwareMouse(d: InputDevice?): Boolean =
        d != null && !d.isVirtual && (d.supportsSource(InputDevice.SOURCE_MOUSE) || d.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE))

    /** Android also sends the Back and Forward buttons as key events, so they are handled as keys. */
    private fun guestMouseButton(actionButton: Int): Int? = when (actionButton) {
        MotionEvent.BUTTON_SECONDARY -> PointerGestures.BTN_RIGHT
        MotionEvent.BUTTON_TERTIARY -> PointerGestures.BTN_MIDDLE
        MotionEvent.BUTTON_BACK, MotionEvent.BUTTON_FORWARD -> null
        else -> PointerGestures.BTN_LEFT
    }

    private fun mouseAttached(): Boolean = InputDevice.getDeviceIds().any { id ->
        val d = InputDevice.getDevice(id)
        isHardwareMouse(d) && d?.supportsSource(InputDevice.SOURCE_TOUCHPAD) != true
    }

    private fun externalMouseAttached(): Boolean {
        lastExternalMouse = InputDevice.getDeviceIds().map { InputDevice.getDevice(it) }
            .firstOrNull { device -> device != null && com.droidhost.launcher.input.MouseBackInput.isExternalMouse(device) }
        return lastExternalMouse != null
    }

    private fun relativeMouseAttached(): Boolean = !isInMultiWindowMode && !glassesOutputActive && InputDevice.getDeviceIds().any { id ->
        val d = InputDevice.getDevice(id)
        isHardwareMouse(d) && d?.supportsSource(InputDevice.SOURCE_TOUCHPAD) != true
    }

    private fun updatePointerCapture() {
        if (!::surfaceView.isInitialized) return
        val view = window.decorView
        val want = (pointerLocked || relativeMouseAttached()) && resumed && hasWindowFocus() && !drawerOpen && !pcKeyboardOpen && !achievementsOpen && !inputSettingsOpen && !pipUi && !bottomOutputActive && !touchEditorOpen && mouseAttached()
        releaseDesktopMouseGrab()
        if (want == view.hasPointerCapture()) return
        if (want) view.requestPointerCapture() else view.releasePointerCapture()
    }

    private fun programLocksPointer(): Boolean =
        pointerLocked && SessionState.mode != SessionService.MODE_DESKTOP && !userAppDesktop()

    private fun desktopMouseGrabAllowed(): Boolean =
        (SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()) && relativeMouseAttached() && !bottomOutputActive

    private fun tapDesktopGrabKey() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - desktopGrabTapAt < DESKTOP_GRAB_TAP_MS) return
        desktopGrabTapAt = now
        desktopGrabTaps++
        WaylandCompositor.nativeSendKey(KEY_RIGHTCTRL, 1)
        uiHandler.postDelayed({ WaylandCompositor.nativeSendKey(KEY_RIGHTCTRL, 0) }, DESKTOP_GRAB_KEY_HOLD_MS)
    }

    private fun grabDesktopMouse() {
        if (!desktopMouseGrabAllowed()) return
        if (desktopGrabTaps >= DESKTOP_GRAB_MAX_TAPS) {
            if (android.os.SystemClock.uptimeMillis() - desktopGrabTapAt < DESKTOP_GRAB_RETRY_MS) return
            desktopGrabTaps = 0
        }
        if (!desktopMousePlaced) {
            desktopMousePlaced = true
            drawnRect()?.let { movePointer(it.centerX(), it.centerY()) }
        }
        tapDesktopGrabKey()
    }

    private fun releaseDesktopMouseGrab() {
        if (pointerLocked && (SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()) && !desktopMouseGrabAllowed()) tapDesktopGrabKey()
    }

    private fun dropMouseCursor() {
        if (!mouseOwnsCursor || mouseAttached()) return
        mouseOwnsCursor = false
        uiHandler.removeCallbacks(cursorResync)
        cursorVisible = false
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        updatePointerCapture()
    }

    private var platformPointerShown: Boolean? = null

    private fun touchEditorChanged() {
        touchEditorOpen = steamTouchControls?.isEditing == true
        updatePointerCapture()
        applyPlatformPointer(appUiOwnsPointer())
    }

    private fun onlyPcKeyboardOpen(): Boolean =
        pcKeyboardOpen && !drawerOpen && !achievementsOpen && !inputSettingsOpen && !pipUi && !glassesOutputActive && !touchEditorOpen && !wowChatOnTop

    private fun appUiOwnsPointer(): Boolean =
        drawerOpen || pcKeyboardOpen || achievementsOpen || inputSettingsOpen || pipUi || glassesOutputActive || bottomOutputActive || touchEditorOpen || wowChatOnTop

    private fun applyPlatformPointer(shown: Boolean) {
        if (!::sessionRoot.isInitialized || !::surfaceView.isInitialized) return
        if (shown == platformPointerShown) return
        platformPointerShown = shown
        val icon = if (shown) null
            else android.view.PointerIcon.getSystemIcon(this, android.view.PointerIcon.TYPE_NULL)
        sessionRoot.pointerIcon = icon
        surfaceView.pointerIcon = icon
    }

    private fun onCapturedPointer(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) return false
        notePress(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                var dx = event.x
                var dy = event.y
                for (i in 0 until event.historySize) {
                    dx += event.getHistoricalX(i)
                    dy += event.getHistoricalY(i)
                }
                if (pointerLocked) sendSceneDelta(dx, dy)
                else {
                    grabDesktopMouse()
                    moveCapturedMouse(dx, dy)
                }
            }
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE ->
                guestMouseButton(event.actionButton)?.let { heldButtons.set(8, it, event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS) }
            MotionEvent.ACTION_SCROLL -> {
                val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (v != 0f) sendSceneWheel(-Math.round(v))
            }
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {}
            else -> return false
        }
        return true
    }

    private fun logInputDevice(what: String, deviceId: Int) {
        val d = InputDevice.getDevice(deviceId) ?: return
        if (!PadBridge.isFromController(d)) return
        Log.i(TAG, String.format(java.util.Locale.ROOT, "controller %s: \"%s\" (%04x:%04x, id %d, sources 0x%x)",
            what, d.name, d.vendorId, d.productId, d.id, d.sources))
    }

    private fun steamTouch(): com.droidhost.launcher.input.SteamTouchControls? {
        val device = com.droidhost.launcher.input.SteamTouchDevice.current ?: return null
        steamTouchControls?.let { view ->
            if (view.device === device) return view
            view.cancelEditing()
            view.releaseAll()
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            steamTouchControls = null
        }
        val root = onScreenControls?.parent as? android.view.ViewGroup ?: return null
        val view = com.droidhost.launcher.input.SteamTouchControls(this, device,
            onMenu = { drawerOpen = true }, onKeyboard = ::togglePcKeyboard)
        view.visibility = View.GONE
        view.onEditingChanged = { touchEditorChanged() }
        view.onOptions = { options ->
            steamTouchOptions = options
            applyTouchRouting()
        }
        view.onPaste = {
            sendGuestKey(29, true); sendGuestKey(47, true)
            sendGuestKey(47, false); sendGuestKey(29, false)
        }
        view.onSaved = {
            device.plugged = false
            uiHandler.postDelayed({ updateOnScreenControls() }, 700)
        }
        view.onTouchMiss = miss@{ event ->
            if (!gestureTouchStreamGate.accepts(GestureTouchStreamGate.Source.ON_SCREEN_CONTROLS, event)) return@miss
            event.offsetLocation(view.left - surfaceView.left.toFloat(), view.top - surfaceView.top.toFloat())
            onTouchEvent(event)
        }
        root.addView(view, root.indexOfChild(onScreenControls) + 1)
        steamTouchControls = view
        steamTouchAvailable = true
        return view
    }

    private fun updateOnScreenControls() {
        updateOnScreenPad()
        refreshKeyToolbar()
        val c = onScreenControls
        glassesSlot = when {
            c == null || c.visibility != View.VISIBLE || c.isPinnedOnly -> 0
            c.isButtonsOnly -> -1
            primaryInputLayout?.let { l -> l.elements.any { it.quickButton == InputCommand.KEYBOARD && !l.style.hides(it) } }
                ?: (controllerSettings?.keyboardButton != false) -> 2
            else -> 1
        }
    }

    private fun updateOnScreenPad() {
        fun hideBottomControls() { bottomInputControls?.takeIf { it.visibility == View.VISIBLE }?.let { it.releaseAll(); it.visibility = View.GONE } }
        val forced = File(Environment.getExternalStorageDirectory(), "Download/droiddeck-osc")
            .takeIf { it.isFile }
            ?.let { FileUtils.readString(it)?.trim()?.lowercase() }
            ?: SessionPrefs.oscMode(this)
        val controls = onScreenControls ?: return
        fun showPinned() {
            controls.setPinnedOnly(true)
            val pinned = controls.hasPinned && !pipUi && !inputSettingsOpen
            if (!pinned) controls.releaseAll()
            controls.visibility = if (pinned) View.VISIBLE else View.GONE
        }
        if (pipUi || unfoldedPanel != null || pcKeyboardOpen || inputSettingsOpen ||
            (SessionState.mode == SessionService.MODE_STEAM && !SessionPrefs.builtinPad(this))) {
            onScreenButtonsVisible = false
            hideBottomControls()
            showPinned()
            steamTouchControls?.let { it.cancelEditing(); it.releaseAll(); it.visibility = View.GONE }
            com.droidhost.launcher.input.SteamTouchDevice.current?.plugged = false
            applyTouchRouting()
            return
        }
        val buttonsOnly = forced == SessionPrefs.OSC_STEAM_QAM
        val wantsSteam = forced == SessionPrefs.OSC_STEAM_TOUCH && SessionState.mode == SessionService.MODE_STEAM
        val steam = if (wantsSteam) steamTouch() else null
        steamTouchInUse = steam != null
        if (wantsSteam && steam == null && !isFinishing && !isDestroyed) {
            uiHandler.removeCallbacks(steamTouchRetry)
            uiHandler.postDelayed(steamTouchRetry, 1000)
        }
        if (steam == null) {
            steamTouchControls?.let { it.cancelEditing(); it.releaseAll(); it.visibility = View.GONE }
            com.droidhost.launcher.input.SteamTouchDevice.current?.plugged = false
            applyTouchRouting()
        }
        controls.setButtonsOnly(buttonsOnly)
        val show = when (forced) {
            SessionPrefs.OSC_ALWAYS -> true
            SessionPrefs.OSC_STEAM_QAM -> true
            SessionPrefs.OSC_NEVER -> false
            SessionPrefs.OSC_STEAM_TOUCH -> SessionState.mode == SessionService.MODE_STEAM ||
                (!PadBridge.anyControllerConnected() && SessionState.mode != SessionService.MODE_DESKTOP && !userAppDesktop())
            else -> !PadBridge.anyControllerConnected() && !SteamControllerBle.connected &&
                SessionState.mode != SessionService.MODE_DESKTOP && !userAppDesktop()
        }
        onScreenButtonsVisible = show
        val drawn = show && !keyboardCoversPad()
        if (steam != null) {
            hideBottomControls()
            showPinned()
            if (!drawn) { steam.cancelEditing(); steam.releaseAll() }
            steam.visibility = if (drawn) View.VISIBLE else View.GONE
            com.droidhost.launcher.input.SteamTouchDevice.current?.plugged = show
            applyTouchRouting()
            Log.i(TAG, "on-screen controls: Steam's touch controller " + if (drawn) "shown" else "hidden")
            return
        }
        val bottomRoot = bottomGame?.surfaceView?.parent as? android.view.ViewGroup
        if (bottomRoot != null && (drawn || controls.hasPinned)) {
            controls.releaseAll(); controls.visibility = View.GONE
            var bottom = bottomInputControls
            if (bottom?.parent !== bottomRoot) {
                (bottom?.parent as? android.view.ViewGroup)?.removeView(bottom)
                bottom = OnScreenControls(bottomRoot.context, padBridge).also { view ->
                    view.onTouchMiss = { event -> onBottomGameTouch(event) }
                    bottomRoot.addView(view, android.view.ViewGroup.LayoutParams(-1, -1))
                }
                bottomInputControls = bottom
            }
            bottom.updateLayout(primaryInputLayout)
            bottom.setButtonsOnly(buttonsOnly)
            bottom.setPinnedOnly(!drawn)
            bottom.visibility = View.VISIBLE
            return
        }
        hideBottomControls()
        val wasDrawn = controls.visibility == View.VISIBLE && !controls.isPinnedOnly
        if (!drawn) showPinned() else { controls.setPinnedOnly(false); controls.visibility = View.VISIBLE }
        if (drawn == wasDrawn) return
        Log.i(TAG, "on-screen controls " + when {
            !drawn -> "hidden"
            buttonsOnly -> "Steam + QAM"
            else -> "full pad"
        })
    }

    private fun desktopTextInput() =
        (SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop()) && SessionState.running && !pipUi

    private fun notePress(event: MotionEvent) {
        val touch = event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_BUTTON_PRESS -> {
                pressDownX = event.x
                pressDownY = event.y
                pressTravel = 0f
                pressMoved = false
                if (!touch) lastUserPressMs = android.os.SystemClock.uptimeMillis()
            }
            MotionEvent.ACTION_POINTER_DOWN -> pressMoved = true
            MotionEvent.ACTION_MOVE -> if (touch || event.buttonState != 0) {
                val moved = if (event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) {
                    pressTravel += kotlin.math.hypot(event.x, event.y)
                    pressTravel
                } else {
                    kotlin.math.hypot(event.x - pressDownX, event.y - pressDownY)
                }
                if (moved >= android.view.ViewConfiguration.get(this).scaledTouchSlop * 2f) {
                    pressMoved = true
                    if (!touch) lastUserPressMs = 0L
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_BUTTON_RELEASE -> {
                val quick = !touch || event.eventTime - event.downTime < android.view.ViewConfiguration.getLongPressTimeout()
                if (!pressMoved && quick) lastUserPressMs = android.os.SystemClock.uptimeMillis()
            }
        }
    }

    private fun onDesktopTextField(focused: Boolean) {
        val host = keyboard
        if (host != null && desktopTextInput()) {
            val tapped = android.os.SystemClock.uptimeMillis() - lastUserPressMs < TEXT_FIELD_TAP_MS
            if (focused && tapped && resumed && !pcKeyboardOpen &&
                resources.configuration.hardKeyboardHidden != android.content.res.Configuration.HARDKEYBOARDHIDDEN_NO) host.show()
            // No auto-hide on focus loss: hiding resized the guest output and dismissed transient
            // popups (e.g. the Firefox search-engine menu). The keyboard stays until closed via the toolbar.
        }
        updateDesktopKeyboardButton()
    }

    private fun updateDesktopKeyboardButton() {
        val button = desktopKeyboardButton ?: return
        val show = desktopTextInput() && AgentGuest.desktopTextField && !pcKeyboardOpen && !keyToolbarVisible &&
            !(keyboard?.let { it.shown && (Build.VERSION.SDK_INT < 30 || it.imeShowing) } ?: false)
        val visibility = if (show) View.VISIBLE else View.GONE
        if (button.visibility == visibility) return
        if (show) button.applyColors()
        button.visibility = visibility
    }

    private fun keyboardCoversPad() =
        SessionState.mode == SessionService.MODE_STEAM && AgentGuest.steamKeyboard

    private fun releaseHeldGuestInput() {
        mouseBackInput.cancel()
        heldButtons.release(1 or 2 or 8 or 16)
        guestKeysDown.toList().forEach { sendGuestKey(it, false) }
        heldKeys.release(8 or 16 or 32)
    }

    private fun sendGuestKey(key: Int, down: Boolean, owner: Int = 1) {
        if (down && pipUi) return
        val code = if (key == KEY_RIGHTCTRL && (SessionState.mode == SessionService.MODE_DESKTOP || userAppDesktop())) KEY_LEFTCTRL else key
        if (owner == 1) { if (down) guestKeysDown.add(code) else guestKeysDown.remove(code) }
        heldKeys.set(owner, code, down)
    }

    private fun capturePausedFrame(manual: Boolean = false) {
        if (!SessionState.running || pipUi || isInPictureInPictureMode || glassesOutputActive || bottomOutputActive) return
        if (SessionState.suspended && pausedFrame != null) return
        if ((suspendPolicy == SessionPrefs.SUSPEND_NEVER && !manual && !SessionState.manualPause) || !::surfaceView.isInitialized) return
        if (surfaceView.holder.surface?.isValid != true) return
        val width = surfaceView.width
        val height = surfaceView.height
        if (width <= 0 || height <= 0) return
        val scale = minOf(1f, PAUSED_FRAME_MAX_EDGE / maxOf(width, height).toFloat())
        val bitmap = try {
            android.graphics.Bitmap.createBitmap(
                maxOf(1, (width * scale).toInt()), maxOf(1, (height * scale).toInt()), android.graphics.Bitmap.Config.ARGB_8888,
            )
        } catch (_: OutOfMemoryError) {
            return
        }
        val surfaceAt = IntArray(2).also { surfaceView.getLocationInWindow(it) }
        val overlayAt = IntArray(2).also { sessionOverlay.getLocationInWindow(it) }
        val left = surfaceAt[0] - overlayAt[0]
        val top = surfaceAt[1] - overlayAt[1]
        val bounds = android.graphics.Rect(left, top, left + width, top + height)
        try {
            android.view.PixelCopy.request(surfaceView, bitmap, { result ->
                if (result == android.view.PixelCopy.SUCCESS && !isDestroyed) {
                    pausedFrame = com.droidhost.launcher.ui.PausedFrame(bitmap.asImageBitmap(), bounds)
                    pausedFrameWanted = false
                } else {
                    bitmap.recycle()
                }
            }, uiHandler)
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
        }
    }

    private fun pauseNow() {
        if (!SessionState.running || SessionState.suspended) return
        if (SessionState.mode != SessionService.MODE_STEAM) {
            // finish() keeps SessionService alive; manualHold holds the VM suspended after exit.
            drawerOpen = false
            SessionService.pause(this)
            finish()
            return
        }
        pauseAnimated = true
        drawerOpen = false
        pausedFrame = null
        capturePausedFrame(manual = true)
        SessionService.pause(this)
    }

    private fun requestPausedFrame() {
        if (pausedFrame != null) return
        pausedFrameWanted = true
        if (resumed && surfaceW > 0) capturePausedFrame()
    }

    private fun pipBounds(): android.graphics.Rect {
        val rect = android.graphics.Rect()
        if (!::surfaceView.isInitialized || !surfaceView.getGlobalVisibleRect(rect)) return rect
        val (w, h) = SessionState.outputSize
        if (w <= 0 || h <= 0) return rect
        val scale = minOf(rect.width().toFloat() / w, rect.height().toFloat() / h)
        val fittedW = (w * scale).toInt()
        val fittedH = (h * scale).toInt()
        rect.inset((rect.width() - fittedW) / 2, (rect.height() - fittedH) / 2)
        // F-3: nudge the PiP source hint clear of the cutout per edge in the current rotation. The hint
        // is advisory only; HyperOS picks the actual landing rect (verify on device, T-07).
        val cut = safeAreaSnapshot().cutout
        rect.left += cut.left
        rect.top += cut.top
        rect.right -= cut.right
        rect.bottom -= cut.bottom
        if (rect.left >= rect.right || rect.top >= rect.bottom) rect.setEmpty()
        return rect
    }

    private fun showPipUi(show: Boolean) {
        pipUi = show
        if (show) {
            if (::hud.isInitialized) hud.setHidden(true)
            drawerOpen = false
            pcKeyboardOpen = false
            achievementsOpen = false
            pendingBackAction?.let(uiHandler::removeCallbacks)
            pendingBackAction = null
            releaseDrawerDirection()
            onScreenControls?.releaseAll()
            bottomInputControls?.releaseAll()
            releasePads()
            touchpad.cancel()
            scrollTouch.cancel()
            directTouchHold.cancel()
            twoFingerGestures.cancel()
            guestKeysDown.toList().forEach { sendGuestKey(it, false) }
            heldKeys.clear()
            heldButtons.clear()
            keyboard?.hide()
            sessionClipboard.stop()
            padMotion?.stop()
            cursorVisible = false
            closeSecondScreen(reset = false)
            onScreenControls?.visibility = View.GONE
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (CompositorHost.isStarted) {
                WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
                listOf(PointerGestures.BTN_LEFT, PointerGestures.BTN_RIGHT, PointerGestures.BTN_MIDDLE).forEach {
                    heldButtons.set(1, it, false)
                }
                WaylandCompositor.nativeSetScaleMode(SCALE_FIT, ALIGN_CENTER)
            }
        } else if (!isFinishing && !isDestroyed) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            updateOnScreenControls()
            if (resumed) { sessionClipboard.start(); updatePadMotion() }
            if (started) {
                settleDualScreenControls()
                refreshSecondScreenDisplays()
            }
            if (CompositorHost.isStarted) applyFrameGen()
        }
    }

    override fun onUserLeaveHint() {
        if (::pip.isInitialized) pip.leaving()
        super.onUserLeaveHint()
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPip, newConfig)
        if (::pip.isInitialized) pip.changed(inPip)
        if (!inPip && surfaceW > 0) resizeOutputForWindow(surfaceW, surfaceH)
        applyUnfoldedControls()
        updateGlassesScreen()
        updateBottomGame()
        // Leaving PiP restores the full landscape window; re-evaluate the key bar/FAB so a resumed
        // session shows them again (Linus 08:28 #5).
        refreshKeyToolbar()
    }

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        if (::pip.isInitialized && (requestCode >= 0 || intent.component?.packageName == packageName ||
                intent.action in setOf(Intent.ACTION_CHOOSER, Intent.ACTION_SEND, Intent.ACTION_OPEN_DOCUMENT,
                    Intent.ACTION_GET_CONTENT, "android.settings.PICTURE_IN_PICTURE_SETTINGS"))) pip.background()
        super.startActivityForResult(intent, requestCode, options)
    }


    override fun onStart() {
        super.onStart()
        if (runtimeRemovalBlocked) return
        started = true
        if (::hud.isInitialized) hud.setBackgrounded(false)
        refreshActivityDisplayId()
        displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        com.droidhost.launcher.input.DualScreen.watchTaken(bottomScreenListener)
        for (name in arrayOf("peak_refresh_rate", "min_refresh_rate")) {
            contentResolver.registerContentObserver(android.provider.Settings.System.getUriFor(name), false, refreshSettingObserver)
        }
        reconcileDock(shownOnDisplayId)
        settleDualScreenControls()
        refreshSecondScreenDisplays()
        if (secondScreenMode != SecondScreenMode.NONE && secondScreenPresentation == null) showSecondScreen(secondScreenMode)
        else openDualScreenControls()
        startedScreens++
        SessionService.setActivityVisible(this, true, sessionActivityDisplayId)
        Glasses.rescan()
        updateGlassesScreen()
        updateBottomGame()
        updateHandCamera()
    }

    override fun onStop() {
        if (runtimeRemovalBlocked) { super.onStop(); return }
        started = false
        if (::hud.isInitialized) hud.setBackgrounded(true)
        updateHandCamera()
        displayManager.unregisterDisplayListener(displayListener)
        com.droidhost.launcher.input.DualScreen.unwatchTaken(bottomScreenListener)
        contentResolver.unregisterContentObserver(refreshSettingObserver)
        if (!screenIsOff()) closeSecondScreen(reset = false)
        startedScreens = (startedScreens - 1).coerceAtLeast(0)
        updateGlassesScreen()
        updateBottomGame()
        if (startedScreens == 0) SessionService.setActivityVisible(this, false, sessionActivityDisplayId)
        super.onStop()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.action == SessionService.ACTION_AGENT_START) {
            if (SessionState.running || SessionState.phase !in setOf(SessionPhase.IDLE, SessionPhase.FAILED)) {
                Log.w(TAG, "ignoring agent start while session phase is ${SessionState.phase}")
                return
            }
            setIntent(intent)
            recreate()
            return
        }
        if (this.intent.getBooleanExtra(EXTRA_RETURN_HOME, false)) intent.putExtra(EXTRA_RETURN_HOME, true)
        if (!intent.hasExtra(EXTRA_LINK_TASK)) intent.putExtra(EXTRA_LINK_TASK, this.intent.getIntExtra(EXTRA_LINK_TASK, -1))
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_STEAMVR, false) && SessionState.mode == SessionService.MODE_STEAM) {
            SessionState.steamVr = true
            steamVrAutoTried = false
        }
        if (intent.action == SessionService.ACTION_HOME_GUIDE) {
            handleHomeGuideIntent(intent)
        } else if (intent.action == SessionService.ACTION_RESUME) {
            intent.action = null
            SessionService.resume(this)
        }
    }

    override fun onResume() {
        super.onResume()
        drawerGameInventoryRevision++
        com.droidhost.launcher.input.SystemKeyCapture.attach(this, { hasWindowFocus() && !appUiOwnsPointer() && CompositorHost.isStarted }) { event ->
            com.droidhost.launcher.input.GuestKeys.send(event) { code, down -> sendGuestKey(code, down, 8) }
        }
        if (refreshActivityDisplayId() && started) {
            SessionService.setActivityDisplay(this, sessionActivityDisplayId)
        }
        if (CompositorHost.isStarted) applyFrameGen(force = true)
        applyFollowOrientation(resources.configuration)
        if (runtimeRemovalBlocked) return
        if (!SessionState.suspended) pausedFrame = null
        com.droidhost.launcher.ui.Motion.refresh(this)
        refreshHomeApp()
        if (::memoryHud.isInitialized && SessionState.running && SessionState.firstFrameSeen) memoryHud.refresh()
        if (intent?.action == SessionService.ACTION_RESUME) {
            intent.action = null
            SessionService.resume(this)
        }
        (getSystemService(INPUT_SERVICE) as? InputManager)
            ?.registerInputDeviceListener(deviceListener, Handler(Looper.getMainLooper()))
        padBridge?.setStickDeadZone(ControllerPrefs.deadZone(this))
        refreshSecondScreenDisplays()
        if (SessionState.guestPid > 1) padBridge?.syncConnectedControllers()
        joyConVr?.refresh()
        onScreenControls?.reload()
        controllerSettings = ControllerPrefs.read(this)
        resumed = true
        updateDesktopKeyboardButton()
        com.droidhost.launcher.input.HomeButtonShortcuts.attach(this,
            enabled = {
                resumed && window.decorView.hasWindowFocus() && !ended && !drawerOpen && !pcKeyboardOpen &&
                    !achievementsOpen && !gestureSettingsOpen && !inputSettingsOpen && !pipUi && SessionState.running && !SessionState.suspended &&
                    SessionState.mode == SessionService.MODE_STEAM && padBridge != null
            },
            setPressed = { padBridge?.setHomeGuidePressed(it) },
            onCancel = { padBridge?.cancelHomeGuide() },
        )
        updatePointerCapture()
        if (!pipUi) sessionClipboard.start()
        updatePadMotion()
        ControllerPrefs.prefs(this).registerOnSharedPreferenceChangeListener(shortcutPrefListener)
        readPrefs()
        refreshInputProfile()
        refreshControls()
        if (::pip.isInitialized) pip.resumed()
        if (CompositorHost.isStarted) applyFrameGen()
        SessionPrefs.sessionPrefs(this).registerOnSharedPreferenceChangeListener(cardboardPrefListener)
    }

    override fun onPause() {
        com.droidhost.launcher.input.SystemKeyCapture.detach(this)
        com.droidhost.launcher.input.HomeButtonShortcuts.detach(this)
        if (runtimeRemovalBlocked) { super.onPause(); return }
        physicalShortcuts.clear()
        backQamInput.cancel()
        mouseBackInput.cancel()
        capturePausedFrame()
        padBridge?.setInputEnabled(false)
        sessionClipboard.stop()
        if (::touchscreenGestures.isInitialized) touchscreenGestures.cancel()
        if (::touchpad.isInitialized) touchpad.cancel()
        if (::directTouchHold.isInitialized) directTouchHold.cancel()
        if (::twoFingerGestures.isInitialized) twoFingerGestures.cancel()
        uiHandler.removeCallbacks(clearRecognizedGesture)
        uiHandler.removeCallbacks(cursorResync)
        val screenOff = screenIsOff()
        if (!screenOff) {
            gestureSettingsOpen = false
            inputSettingsOpen = false
        }
        releasePads()
        heldKeys.clear()
        heldButtons.clear()
        if (!screenOff) {
            drawerOpen = false
            pcKeyboardOpen = false
            achievementsOpen = false
        }
        (getSystemService(INPUT_SERVICE) as? InputManager)?.unregisterInputDeviceListener(deviceListener)
        releaseDrawerDirection()
        onScreenControls?.releaseAll()
        bottomInputControls?.releaseAll()
        if (::scrollTouch.isInitialized) scrollTouch.cancel()
        if (::padMouse.isInitialized) padMouse.reset()
        resumed = false
        updatePointerCapture()
        updatePadMotion()
        keyboard?.takeIf { it.shown }?.hide()
        SessionPrefs.sessionPrefs(this).unregisterOnSharedPreferenceChangeListener(cardboardPrefListener)
        ControllerPrefs.prefs(this).unregisterOnSharedPreferenceChangeListener(shortcutPrefListener)
        updateHeadTracker()
        super.onPause()
    }

    private fun steamVrAction(action: String) {
        if (action == "start" && com.droidhost.launcher.session.QuestExperimental.isSupported()) {
            startActivity(android.content.Intent(this, QuestXrActivity::class.java))
            return
        }
        val request = ++steamVrRequestGeneration
        val session = SessionState.sessionId
        fun currentRequest() = request == steamVrRequestGeneration && session == SessionState.sessionId && !isDestroyed && !ended
        if (action == "start") {
            SessionState.steamVr = true
            steamVrAutoTried = true
        }
        if (action == "stop") {
            SessionState.steamVr = false
            Glasses.cancelSteamVrStart()
        }
        if (glasses.present) {
            if (action == "install") steamVrStatus = SteamVr.Status.INSTALLING
            runSteamVrAction(action, ::currentRequest) {
                val ok = SteamVr.run(this, action)
                val now = SteamVr.status(this)
                uiHandler.post {
                    if (!currentRequest()) return@post
                    if (!ok && now != SteamVr.Status.RUNNING) Glasses.cancelSteamVrStart()
                    onSteamVrStatus(now)
                    if (!ok) Toast.makeText(this, getString(R.string.cardboard_steamvr_failed), Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        if (action == "start") {
            switchPictureForSteamVr()
            steamVrSeenRunning = false
        }
        if (action == "stop") restoreSteamVrPicture()
        if (action == "install") steamVrStatus = SteamVr.Status.INSTALLING
        runSteamVrAction(action, ::currentRequest) {
            val ok = SteamVr.run(this, action)
            val now = SteamVr.status(this)
            uiHandler.post {
                if (!currentRequest()) return@post
                if (!ok && now != SteamVr.Status.RUNNING) Glasses.cancelSteamVrStart()
                if (!ok && action == "start" && now != SteamVr.Status.RUNNING) restoreSteamVrPicture()
                onSteamVrStatus(now)
                if (!ok) Toast.makeText(this, getString(R.string.cardboard_steamvr_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun runSteamVrAction(action: String, currentRequest: () -> Boolean, run: () -> Unit) {
        if (action != "start") {
            steamVrWorker.execute(run)
            return
        }
        Glasses.prepareSteamVrStart {
            uiHandler.post {
                if (SessionState.steamVr && currentRequest()) steamVrWorker.execute {
                    if (SessionState.steamVr && currentRequest()) run()
                }
            }
        }
    }

    private fun switchPictureForSteamVr() {
        if (cardboard.source != Cardboard.SOURCE_SBS) {
            SessionPrefs.setCardboardSourceBeforeSteamVr(this, cardboard.source)
            val c = cardboard.copy(source = Cardboard.SOURCE_SBS)
            SessionPrefs.setCardboard(this, c)
            applyCardboard(c)
        }
        steamVrSwitchedPicture = SessionPrefs.cardboardSourceBeforeSteamVr(this) >= 0
    }

    private fun usesSpatialControllers() =
        GlassesRendering.usesGlasses(glasses, glassesScreen != null, steamVrStatus == SteamVr.Status.RUNNING) &&
            glasses.usesSpatialControllers(glassesSettings)

    private fun updateJoyConTracking() {
        joyConVr?.setActive(steamVrStatus == SteamVr.Status.RUNNING &&
            (ControllerPrefs.joyConVr(this) ||
                (usesSpatialControllers() && glassesSettings.joyConTracking)))
    }

    private fun updateHandCamera() {
        val joyCons = joyConVr?.holding == true
        val bare = !joyCons && !controllerConnected()
        val want = started && steamVrStatus == SteamVr.Status.RUNNING && (joyCons || bare) &&
            !usesSpatialControllers() &&
            com.droidhost.launcher.handtracking.HandTracking.wanted(this)
        handCamera?.bareHands = bare
        if (want == (handCamera != null)) return
        if (want) {
            handCamera = com.droidhost.launcher.handtracking.HandCamera(this,
                File(filesDir, ".wayland-rt/${com.droidhost.launcher.handtracking.HandCameraShm.FILE}"), preview = false)
                .also {
                    it.bareHands = bare
                    it.start(com.droidhost.launcher.handtracking.HandTracking.settings.value.side)
                }
        } else {
            handCamera?.stop()
            handCamera = null
        }
    }

    private fun controllerConnected(): Boolean = InputDevice.getDeviceIds().any { id ->
        joyConVr?.owns(id) != true && com.droidhost.launcher.input.PadBridge.isFromController(InputDevice.getDevice(id))
    }

    private fun onSteamVrStatus(now: SteamVr.Status) {
        if (ended || isDestroyed) return
        val was = steamVrStatus
        steamVrStatus = now
        updateJoyConTracking()
        updateHandCamera()
        autoStartSteamVr(now)
        if ((was == SteamVr.Status.RUNNING) != (now == SteamVr.Status.RUNNING)) applyCardboard(cardboard)
        if (now != SteamVr.Status.UNAVAILABLE) Glasses.setVrActive(now == SteamVr.Status.RUNNING)
        if (glasses.present) onGlassesSteamVr(now)
        if (GlassesRendering.usesGlasses(glasses, glassesScreen != null, now == SteamVr.Status.RUNNING)) {
            return
        }
        if (now == SteamVr.Status.RUNNING && cardboard.enabled && !steamVrSwitchedPicture &&
            cardboard.source != Cardboard.SOURCE_SBS) {
            switchPictureForSteamVr()
            steamVrSeenRunning = true
        }
        if (!steamVrSwitchedPicture) return
        if (now == SteamVr.Status.RUNNING) steamVrSeenRunning = true
        else if (steamVrSeenRunning && now != SteamVr.Status.UNAVAILABLE) restoreSteamVrPicture()
    }

    private fun restoreSteamVrPicture() {
        val before = SessionPrefs.cardboardSourceBeforeSteamVr(this)
        SessionPrefs.setCardboardSourceBeforeSteamVr(this, -1)
        steamVrSwitchedPicture = false
        steamVrSeenRunning = false
        if (before < 0 || cardboard.source == before) return
        val c = cardboard.copy(source = before)
        SessionPrefs.setCardboard(this, c)
        applyCardboard(c)
    }

    private fun applyCardboard(c: Cardboard) {
        val was = activeCardboard
        cardboard = c
        val e = effectiveCardboard(c)
        activeCardboard = e
        if (CompositorHost.isStarted) pushCardboard(e)
        if (e.enabled && !was.enabled) headTracker?.recenter()
        updateHeadTracker()
    }

    private fun pushCardboard(c: Cardboard) {
        val fov = when {
            c.viewer != Cardboard.Viewer.VITURE.id -> 0f
            c.source == Cardboard.SOURCE_SBS -> glassesSettings.vrFovDeg.toFloat()
            else -> glasses.verticalFovDeg
        }
        panelSizeMm().let { (w, h) -> c.push(w, h, fov, refreshHz()) }
    }

    private fun effectiveCardboard(c: Cardboard): Cardboard = GlassesRendering.cardboard(
        base = c,
        settings = glassesSettings,
        state = glasses,
        outputActive = glassesScreen != null,
        steamVrRunning = steamVrStatus == SteamVr.Status.RUNNING,
    )

    private fun updateHeadTracker() {
        val onGlasses = GlassesRendering.usesGlasses(glasses, glassesScreen != null,
            steamVrStatus == SteamVr.Status.RUNNING)
        SpatialTracking.setOutputUsesGlasses(onGlasses && !ended)
        val c = activeCardboard
        val centerView = onGlasses && c.source == Cardboard.SOURCE_SCREEN
        val want = !ended && (resumed || (glassesScreen != null && started)) && c.enabled && c.headTracking
        val current = headTracker
        if (current != null && (!want || current.usesGlasses != onGlasses || current.centerView != centerView)) {
            current.stop()
            headTracker = null
        }
        if (want) {
            val t = headTracker ?: HeadTracker(this, glasses = onGlasses, centerView = centerView) {
                @Suppress("DEPRECATION")
                (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay)?.rotation ?: android.view.Surface.ROTATION_0
            }.also { headTracker = it }
            t.start()
        }
        headTracking = headTracker != null
    }

    private fun updateTrackingRecovery() {
        val onGlasses = GlassesRendering.usesGlasses(glasses, glassesScreen != null,
            steamVrStatus == SteamVr.Status.RUNNING)
        val spatialView = onGlasses && SpatialTracking.selected && glassesSettings.positionalTracking &&
            (SessionState.steamVr || steamVrStatus == SteamVr.Status.RUNNING ||
                (glassesOutputActive && glassesSettings.headTracking && glassesSettings.picture3d == com.droidhost.launcher.glasses.GlassesSettings.PICTURE_SCREEN))
        val active = started && !ended && SessionState.running && !loading.visible && !pipUi && spatialView
        if (active) SpatialTracking.refreshStatus()
        trackingRecovery = TrackingRecovery.forSession(active, glasses.canControl, SpatialTracking.status.value)
        glassesScreen?.trackingRecovery?.update(trackingRecovery, glasses.sbs)
    }

    private fun outputHolder(): SurfaceHolder = glassesScreen?.holder ?: bottomGame?.holder ?: surfaceView.holder

    private fun outputView(): SurfaceView = bottomGame?.takeIf { bottomOutputActive }?.surfaceView ?: surfaceView

    private fun onOutputAttached(holder: SurfaceHolder) {
        if (holder !== outputHolder()) return
        glassesOutputActive = glassesScreen?.holder === holder
        bottomOutputActive = bottomGame?.holder === holder
        updateOnScreenPad()
        updatePointerCapture()
        if (bottomOutputActive) bottomRecoveries = 0
        if (CompositorHost.isStarted) WaylandCompositor.nativeSetCursorComposite(glassesOutputActive || bottomOutputActive)
        surfaceView.visibility = if (glassesOutputActive || bottomOutputActive) View.INVISIBLE else View.VISIBLE
        Log.i(TAG, "compositor output attached: " +
            if (glassesOutputActive) "glasses display ${glassesScreen?.display?.displayId}"
            else if (bottomOutputActive) "bottom screen display ${bottomGame?.display?.displayId}" else "phone")
        if (pausedFrameWanted) uiHandler.postDelayed({
            if (pausedFrameWanted && pausedFrame == null && resumed) capturePausedFrame()
        }, PAUSED_FRAME_REDRAW_MS)
    }

    private fun restorePhoneOutput(screen: GlassesScreen) {
        if (glassesScreen !== screen) return
        glassesScreen = null
        glassesOutputActive = false
        surfaceW = 0
        surfaceH = 0
        CompositorHost.detach(screen.holder.surface)
        surfaceView.visibility = View.VISIBLE
        applyOutputPacing()
        if (surfaceView.holder.surface?.isValid == true) surfaceCreated(surfaceView.holder)
    }

    private fun bottomGameDisplay(): Display? {
        if (!::displayManager.isInitialized) return null
        return com.droidhost.launcher.input.DualScreen.sessionDisplay(this, displayManager, shownOnDisplayId)
            ?.takeIf { it.isValid && com.droidhost.launcher.input.DualScreen.builtIn(it) }
    }

    private fun putGameOnBottom(on: Boolean) {
        if (on && bottomGame == null && bottomGameDisplay() == null) {
            android.widget.Toast.makeText(this, R.string.swap_screens_unavailable, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        SessionState.gameOnBottom = on
        gameOnBottom = on
        Log.i(TAG, "game screen: " + if (on) "bottom" else "top")
        updateBottomGame()
    }

    private fun updateBottomGame() {
        if (!::surfaceView.isInitialized) return
        val target = bottomGameDisplay()
        val want = com.droidhost.launcher.ui.GameScreenSwap.wanted(
            requested = gameOnBottom,
            activityStarted = started && !runtimeRemovalBlocked,
            sessionEnded = ended,
            inPip = pipUi || isInPictureInPictureMode,
            glassesOutput = glassesScreen != null,
            bottomScreenFree = target != null,
        )
        val shown = if (want) target else null
        val current = bottomGame
        if (current != null && current.display.displayId == shown?.displayId) return
        if (current != null || shown != null) cancelOutputTouches()
        if (current != null) {
            restoreTopOutput(current)
            runCatching { current.dismiss() }
        }
        if (shown != null) {
            closeSecondScreen(reset = false)
            val screen = com.droidhost.launcher.ui.BottomGameScreen(this, shown, this, ::onBottomGameTouch)
            bottomGame = screen
            surfaceW = 0
            surfaceH = 0
            screen.setOnDismissListener {
                if (bottomGame === screen) {
                    restoreTopOutput(screen)
                    refreshSecondScreenDisplays()
                }
            }
            try {
                screen.show()
            } catch (e: Exception) {
                restoreTopOutput(screen)
                runCatching { screen.dismiss() }
                Log.w(TAG, "could not show the game on ${shown.name}", e)
            }
            if (bottomGame === screen) Log.i(TAG, "requested game output on the bottom screen (display ${shown.displayId})")
        }
        refreshSecondScreenDisplays()
    }

    private fun cancelOutputTouches() {
        cancelTouchGestures()
        if (::directTouchHold.isInitialized) directTouchHold.cancel()
        if (::twoFingerGestures.isInitialized) twoFingerGestures.cancel()
        if (CompositorHost.isStarted && deliversTouches(routedTouchMode)) WaylandCompositor.nativeSendTouch(3, -1, 0, 0)
    }

    private fun recoverBottomOutput(screen: com.droidhost.launcher.ui.BottomGameScreen) {
        if (bottomGame !== screen || bottomOutputActive || !started || screen.holder.surface?.isValid == true) return
        Log.i(TAG, "bottom screen surface gone - game back on the top screen")
        restoreTopOutput(screen)
        runCatching { screen.dismiss() }
        refreshSecondScreenDisplays()
        if (++bottomRecoveries <= BOTTOM_RECOVERY_TRIES) uiHandler.postDelayed({ updateBottomGame() }, BOTTOM_RECOVERY_MS)
    }

    private fun restoreTopOutput(screen: com.droidhost.launcher.ui.BottomGameScreen) {
        if (bottomGame !== screen) return
        bottomGame = null
        bottomOutputActive = false
        updateOnScreenPad()
        surfaceW = 0
        surfaceH = 0
        CompositorHost.detach(screen.holder.surface)
        if (glassesScreen != null) return
        surfaceView.visibility = View.VISIBLE
        applyOutputPacing()
        if (surfaceView.holder.surface?.isValid == true) surfaceCreated(surfaceView.holder)
    }

    private fun onBottomGameTouch(event: MotionEvent): Boolean {
        if (pipUi) return true
        if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
        notePress(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            drawerControllerActive = false
            gestureTouchStreamGate.reset()
        }
        if (!gestureTouchStreamGate.accepts(GestureTouchStreamGate.Source.SURFACE, event)) return false
        return onTouchEvent(event)
    }

    @androidx.compose.runtime.Composable
    private fun SwappedTopPanel() {
        val pages = bottomPages()
        val swapBack = { putGameOnBottom(false) }
        val steam = SessionState.mode == SessionService.MODE_STEAM
        val openMenu = { drawerOpen = true }
        fun bar(title: String?, extras: List<com.droidhost.launcher.ui.BarExtra> = emptyList(), tabs: com.droidhost.launcher.ui.BarTabs? = null) =
            com.droidhost.launcher.ui.BottomBarModel(
                title, openMenu, openMenu, if (steam) ({ tapSteamButton() }) else null, if (steam) ({ tapQam() }) else null,
                extras + com.droidhost.launcher.ui.BarExtra(getString(R.string.swap_screens), icon = R.drawable.ic_bottom_swap, onClick = swapBack),
                tabs = tabs,
            )
        val keyboardExtra = com.droidhost.launcher.ui.BarExtra(getString(R.string.second_show_keyboard), icon = R.drawable.ic_bottom_keyboard) {
            keyboard?.toggle()
        }
        val profileLayout = secondaryInputLayout
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) {
            when {
                secondScreenMode == SecondScreenMode.DESKTOP && com.droidhost.launcher.session.BottomDesktop.available() ->
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { context ->
                            com.droidhost.launcher.ui.BottomDesktopPanel(context, openMenu, openMenu,
                                (({ tapSteamButton() }) to ({ tapQam() })).takeIf { steam }, swapBack, fullResolution = true)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                secondScreenMode.controls && (secondScreenMode != SecondScreenMode.DECK_CONTROLS || SessionState.deckPad) ->
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                        when (secondScreenMode) {
                            SecondScreenMode.KEYBOARD_TRACKPAD ->
                                com.droidhost.launcher.ui.BottomScreenBar(bar(getString(SecondScreenMode.KEYBOARD_TRACKPAD.label), listOf(keyboardExtra)))
                            SecondScreenMode.DECK_CONTROLS -> com.droidhost.launcher.ui.BottomScreenBar(bar(getString(SecondScreenMode.DECK_CONTROLS.label),
                                tabs = com.droidhost.launcher.ui.deckPanelTabs(this@SessionActivity, SessionPrefs.deckPanel(this@SessionActivity), ::selectDeckPanel)))
                            else -> com.droidhost.launcher.ui.BottomScreenBar(bar(getString(secondScreenMode.label)))
                        }
                        androidx.compose.runtime.key(profileLayout) {
                            androidx.compose.ui.viewinterop.AndroidView(
                                factory = { context -> com.droidhost.launcher.ui.InputSurfaceView(context, padBridge, profileLayout?.elements.orEmpty(),
                                    surfaceStyle = profileLayout?.style ?: com.droidhost.launcher.input.InputSurfaceStyle()) },
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                secondScreenMode == SecondScreenMode.TERMINAL -> androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    var terminal by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.droidhost.launcher.ui.SessionTerminalPanel?>(null) }
                    com.droidhost.launcher.ui.BottomScreenBar(bar(getString(SecondScreenMode.TERMINAL.label), listOf(
                        com.droidhost.launcher.ui.BarExtra(getString(R.string.drawer_keyboard), icon = R.drawable.ic_bottom_keyboard) { terminal?.showKeyboard() },
                    )))
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { context -> com.droidhost.launcher.ui.SessionTerminalPanel(context).also { terminal = it } },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
                pages.isEmpty() -> com.droidhost.launcher.ui.BottomScreenBar(bar(null))
                else -> BottomDashboard(
                    pages, com.droidhost.launcher.ui.SessionBottomTab.picked(SessionState.sessionId),
                    gameStarts = gameStarts,
                    onPage = { com.droidhost.launcher.ui.SessionBottomTab.pick(SessionState.sessionId, it) },
                    bar = bar(getString(R.string.second_mode_dashboard)),
                    strip = { pageId ->
                        com.droidhost.launcher.ui.SessionBottomStrip(pageId) { if (::hud.isInitialized) hud.liveFps else null }
                    },
                )
            }
        }
    }

    private fun glassesOutputSize(): Pair<Int, Int>? {
        if (glassesScreen == null || glasses.width <= 0 || glasses.height <= 0) return null
        val panel = (if (glasses.sbs) glasses.width / 2 else glasses.width) to glasses.height
        val mode = displayMode()
        val display = com.droidhost.launcher.session.SessionDisplay
        val choice = SessionPrefs.resolutionChoice(this, mode, panel)
        val size = display.resolveChoice(panel, choice)
        val fixed = choice != display.MATCH_SCREEN && !display.isFollow(choice) && display.presetHeight(choice) == null
        return if (fixed) display.resolve(panel, minOf(size.first, size.second), SessionPrefs.SHAPE_AUTO) else size
    }

    private fun onGlassesChanged() {
        val g = glasses
        val s = glassesSettings
        val key = listOf(g.present, g.usable, g.displayId, g.sbs, g.sbs90, g.supports30Hz, g.switching3d, g.canControl, g.width, g.height, g.hz, g.resolutions, g.vrActive, s)
        if (key == glassesKey) return
        glassesKey = key
        updateGlassesScreen()
        applyCardboard(cardboard)
        if (!g.switching3d) {
            if (glassesPresent && !g.present) onGlassesUnplugged()
            glassesPresent = g.present
        }
    }

    private fun onGlassesUnplugged() {
        val hadVr = steamVrAutoTried
        steamVrAutoTried = false
        glasses3dForVr = false
        if (hadVr && !cardboard.enabled) steamVrAction("stop")
    }

    private fun autoStartSteamVr(now: SteamVr.Status) {
        if (now == SteamVr.Status.RUNNING) steamVrAutoTried = true
        val action = SteamVr.autoAction(now, SessionState.steamVr, loading.visible,
            SessionState.mode == SessionService.MODE_STEAM, steamVrAutoTried, steamVrInstallTried) ?: return
        if (action == "start") steamVrAutoTried = true else steamVrInstallTried = true
        Log.i(TAG, "requested SteamVR $action (glasses=${glasses.model}, output=$glassesOutputActive, control=${glasses.canControl})")
        steamVrAction(action)
    }

    private fun updateGlassesScreen() {
        if (!::surfaceView.isInitialized) return
        val g = glasses
        val want = started && !ended && !isInPictureInPictureMode && !runtimeRemovalBlocked && g.usable && glassesSettings.gameOnGlasses
        val target = if (want) Glasses.glassesDisplay()?.takeIf { it.isValid } else null
        val current = glassesScreen
        if (current != null && current.display.displayId == target?.displayId) {
            current.prefer(Glasses.outputHz(), Glasses.outputResolution())
            applyOutputPacing()
            return
        }
        if (current != null) {
            restorePhoneOutput(current)
            runCatching { current.dismiss() }
        }
        if (target != null) {
            bottomGame?.let { restoreTopOutput(it); runCatching { it.dismiss() } }
            val screen = GlassesScreen(this, target, Glasses.outputHz(), this, Glasses.outputResolution())
            glassesScreen = screen
            applyOutputPacing()
            surfaceW = 0
            surfaceH = 0
            screen.setOnDismissListener {
                if (glassesScreen === screen) {
                    restorePhoneOutput(screen)
                    refreshSecondScreenDisplays()
                    applyCardboard(cardboard)
                }
            }
            try {
                screen.show()
            } catch (e: Exception) {
                restorePhoneOutput(screen)
                runCatching { screen.dismiss() }
                Log.w(TAG, "could not show the game on ${target.name}", e)
                return
            }
            Log.i(TAG, "requested game output on ${g.model} (display ${target.displayId})")
        }
        applyOutputPacing()
        refreshSecondScreenDisplays()
        applyCardboard(cardboard)
        if (target == null) updateBottomGame()
    }

    private fun onGlassesSteamVr(now: SteamVr.Status) {
        val g = glasses
        if (now == SteamVr.Status.RUNNING) {
            if (glassesSettings.auto3d && g.can3d && !g.sbs && !glasses3dForVr) {
                glasses3dForVr = true
                Glasses.set3dForVr(true)
            }
        } else if (glasses3dForVr && now != SteamVr.Status.UNAVAILABLE) {
            glasses3dForVr = false
            Glasses.set3dForVr(false)
        }
    }

    private fun panelSizeMm(): Pair<Float, Float> {
        val dm = resources.displayMetrics
        val landscape = dm.widthPixels >= dm.heightPixels
        val longPx = maxOf(dm.widthPixels, dm.heightPixels).toFloat()
        val shortPx = minOf(dm.widthPixels, dm.heightPixels).toFloat()
        val longDpi = if (landscape) dm.xdpi else dm.ydpi
        val shortDpi = if (landscape) dm.ydpi else dm.xdpi
        return (if (longDpi > 0f) longPx / longDpi * 25.4f else 0f) to (if (shortDpi > 0f) shortPx / shortDpi * 25.4f else 0f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val decor = window.decorView
        decor.requestUnbufferedDispatch(unbufferedSources())
        decor.viewTreeObserver.addOnGlobalFocusChangeListener { _, _ -> decor.post { decor.requestUnbufferedDispatch(unbufferedSources()) } }
    }

    private fun unbufferedSources() =
        if (lowLatency) UNBUFFERED_SOURCES or InputDevice.SOURCE_CLASS_POINTER else UNBUFFERED_SOURCES

    private fun applyLowLatency() {
        com.droidhost.launcher.input.FakeInputWriter.setLowLatency(lowLatency)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window.decorView.requestUnbufferedDispatch(unbufferedSources())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) com.droidhost.launcher.input.HomeButtonShortcuts.cancel(this)
        if (!hasFocus) backQamInput.cancel()
        if (!hasFocus) mouseBackInput.cancel()
        if (!hasFocus && ::padMouse.isInitialized) padMouse.reset()
        if (runtimeRemovalBlocked) return
        if (!hasFocus) {
            if (::touchscreenGestures.isInitialized) touchscreenGestures.cancel()
            if (::touchpad.isInitialized) touchpad.cancel()
            if (::scrollTouch.isInitialized) scrollTouch.cancel()
            releaseHeldGuestInput()
        }
        if (hasFocus && !pipUi) {
            goFullscreen()
            refreshClipboard()
        }
        updatePointerCapture()
    }

    fun refreshClipboard() {
        if (resumed) sessionClipboard.refresh()
    }

    private fun goFullscreen() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        if (Build.VERSION.SDK_INT >= 28) {
            // Both modes render edge-to-edge; inset mode additionally shrinks the surface in
            // applySafeArea. NEVER would double the cutout avoidance (system + manual) and shift the
            // corner mask off the physical screen corners.
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30)
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private val endListener: (Int) -> Unit = { status -> onSessionEnded(status) }
    private val firstFrameListener = Runnable {
        SessionEvents.firstFrame()
        if (SessionState.mode == SessionService.MODE_STEAM) SteamRepair.clientShown(this)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            loading.visible = false
            hud.start()
            memoryHud.start()
            if (started) {
                settleDualScreenControls()
                openDualScreenControls()
            }
            applySafeArea("first-frame")
            // Re-evaluate the key bar/FAB now the guest is rendering: after a resume the earlier
            // refresh can run before the session is ready, leaving them hidden (Linus 08:28 #5).
            refreshKeyToolbar()
        }
    }

    override fun onDestroy() {
        synchronized(frameGenGlobalLock) {
            frameGenActivityActive = false
            frameGenRequests.incrementAndGet()
        }
        if (AgentGuest.readyListener === agentReadyListener) AgentGuest.readyListener = null
        if (com.droidhost.launcher.agent.AgentAttachments.gameFrame === gameFrame) com.droidhost.launcher.agent.AgentAttachments.gameFrame = null
        com.droidhost.launcher.input.HomeButtonShortcuts.detach(this)
        relativeMouseRequests.shutdownNow()
        backQamInput.cancel()
        steamVrRecovery.close()
        uiHandler.removeCallbacks(steamTouchRetry)
        uiHandler.removeCallbacks(cursorResync)
        releaseEvdevMouse()
        if (runtimeRemovalBlocked) { super.onDestroy(); return }
        watching = false
        releaseDrawerDirection()
        pendingBackAction?.let(uiHandler::removeCallbacks)
        pendingBackAction = null
        if (::pip.isInitialized) pip.destroyed()
        closeSecondScreen(reset = false)
        glassesScope.cancel()
        glassesScreen?.let { screen -> glassesScreen = null; runCatching { screen.dismiss() } }
        bottomInputControls?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        bottomInputControls = null
        bottomGame?.let { screen -> bottomGame = null; runCatching { screen.dismiss() } }
        headTracker?.stop()
        if (::hud.isInitialized) hud.stop()
        if (::memoryHud.isInitialized) memoryHud.stop()
        joyConVr?.close()
        joyConVr = null
        handCamera?.stop()
        handCamera = null
        inputMotion.stop()
        padBridge?.setInputEnabled(false)
        physicalInputBindings?.close()
        padBridge?.stop()
        DeckControls.clearRouter(inputRouter)
        inputRouter = null
        heldKeys.clear()
        heldButtons.clear()
        steamController?.stop()
        if (SessionState.padBridge === padBridge) SessionState.padBridge = null
        padMotion?.stop()
        if (SessionState.deckPadListener === deckPadListener) SessionState.deckPadListener = null
        if (SessionState.endListener === endListener) SessionState.endListener = null
        WaylandCompositor.clearFirstFrameListener(firstFrameListener)
        WaylandCompositor.clearPointerLockListener(pointerLockListener)
        super.onDestroy()
    }

    private fun finishFlooded() {
        if (isFinishing) return
        val flood = com.droidhost.launcher.ui.Themes.current(this).background
        com.droidhost.launcher.ui.QuitFlood.mark(flood.toArgb())
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(flood.toArgb()))
        quitFlooded = true
        SessionService.stop(this)
        finish()
    }

    override fun finish() {
        if (isFinishing) return
        if (!quitFlooded && !closeAtOnce && com.droidhost.launcher.ui.Motion.scale != 0f &&
            lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            if (!leaving) {
                leaving = true
                uiHandler.postDelayed({ completeLeave() }, LEAVE_TIMEOUT_MS)
            }
            return
        }
        if (!closeAtOnce && intent.getBooleanExtra(EXTRA_RETURN_HOME, false)) {
            com.droidhost.launcher.ui.QuitFlood.take()
            com.droidhost.launcher.ui.LaunchOrigin.flooding = null
            closeLinkTasks()
            if (!isTaskRoot) moveTaskToBack(true)
            super.finishAndRemoveTask()
        } else super.finish()
        if (quitFlooded) overridePendingTransition(0, 0)
        else overridePendingTransition(R.anim.session_hold, R.anim.session_sink)
    }

    private fun closeLinkTasks() {
        val linkTask = intent.getIntExtra(EXTRA_LINK_TASK, -1)
        if (linkTask == -1) return
        val tasks = runCatching { getSystemService(android.app.ActivityManager::class.java)?.appTasks }.getOrNull().orEmpty()
        for (task in tasks) {
            runCatching {
                val info = task.taskInfo
                @Suppress("DEPRECATION")
                val id = if (android.os.Build.VERSION.SDK_INT >= 29) info.taskId else info.persistentId
                val base = info.baseIntent
                if (id == linkTask && base.component?.className == FrontEndActivity::class.java.name &&
                    com.droidhost.launcher.frontend.GameLaunchIntent.accepts(base.action)) task.finishAndRemoveTask()
            }
        }
    }

    private fun completeLeave() {
        if (isFinishing) return
        val flood = com.droidhost.launcher.ui.Themes.current(this).background
        com.droidhost.launcher.ui.QuitFlood.mark(flood.toArgb())
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(flood.toArgb()))
        quitFlooded = true
        finish()
    }

    companion object {
        /** How long the panel keeps the peak rate after the last interaction. */
        private const val REFRESH_IDLE_MS = 3000L
        const val EXTRA_RETURN_HOME = "returnHome"
        const val EXTRA_LINK_TASK = "linkTask"
        const val EXTRA_STEAMVR = "steamVr"
        const val EXTRA_PLAYED_GAME = "com.droidhost.launcher.PLAYED_GAME"
        const val EXTRA_REPAIR_RUNTIME = "repairRuntime"
        private const val LEAVE_TIMEOUT_MS = 1_500L
        private const val TEXT_FIELD_TAP_MS = 1_000L
        private const val PAUSED_FRAME_MAX_EDGE = 1920f
        private const val PAUSED_FRAME_REDRAW_MS = 150L
        private const val BOTTOM_RECOVERY_MS = 1_000L
        private const val BOTTOM_RECOVERY_TRIES = 3
        private const val TAG = "SessionActivity"
        private val frameGenGlobalLock = Any()
        private val frameGenGlobalGeneration = java.util.concurrent.atomic.AtomicLong(0L)
        private var startedScreens = 0
        @Volatile private var activeInstallWorker: Any? = null
        private const val FEX_MISSING = "droiddeck-fex: x86 Linux programs need"
        private const val UNBUFFERED_SOURCES = InputDevice.SOURCE_CLASS_JOYSTICK or InputDevice.SOURCE_CLASS_TRACKBALL or InputDevice.SOURCE_CLASS_POSITION
        private const val CURSOR_PAD_HOLD_MS = 1200L
        private const val CURSOR_RESYNC_IDLE_TICKS = 33
        private const val PAD_MOUSE_CHECK_MS = 500L
        private const val PAD_SCROLL_POINTER_X = 0.985f
        private const val PAD_SCROLL_HEIGHTS_PER_S = 3f
        private const val AXIS_UNITS_PER_PIXEL = 3f
        private const val KEY_LEFTCTRL = 29
        private const val KEY_RIGHTCTRL = 97
        private const val KEY_A = 30
        private const val KEY_C = 46
        private const val KEY_END = 107
        private const val FIELD_READ_MS = 600L
        private const val FIELD_SETTLE_MS = 200L
        private const val BTN_SIDE = 0x113
        private const val BTN_EXTRA = 0x114
        private const val DESKTOP_GRAB_TAP_MS = 500L
        private const val DESKTOP_GRAB_MAX_TAPS = 8
        private const val DESKTOP_GRAB_RETRY_MS = 30_000L
        private const val DESKTOP_GRAB_KEY_HOLD_MS = 40L
        private const val RELATIVE_MOUSE_MAX_RETRIES = 5
        private const val DRAWER_HAT_THRESHOLD = 0.5f
        private const val DRAWER_STICK_ENTER_THRESHOLD = 0.55f
        private const val DRAWER_STICK_EXIT_THRESHOLD = 0.35f
        private const val DRAWER_DIRECTION_MARGIN = 1.15f
        private const val DRAWER_ACTIVE_DIRECTION_MARGIN = 0.85f
        private const val DRAWER_SLOW_REPEAT_FLOOR_MS = 240L
        private const val DRAWER_FAST_REPEAT_INTERVAL_MS = 90L
        private const val DRAWER_REPEAT_ACCELERATION_MS = 1_400L
        private val steamVrWorker = java.util.concurrent.ThreadPoolExecutor(0, 1, 30, java.util.concurrent.TimeUnit.SECONDS,
            java.util.concurrent.LinkedBlockingQueue()) { Thread(it, "steamvr") }
        private const val SCALE_FIT = 1
        private const val ALIGN_CENTER = 0
        private const val ALIGN_PICTURE_TOP = 3
        private const val ALIGN_PICTURE_BOTTOM = 4
        private const val ALIGN_PICTURE_LEFT = 5
        private const val ALIGN_PICTURE_RIGHT = 6
        private val RUNTIME_LINES = PackageLines(
            R.string.session_runtime_downloading, R.string.session_runtime_downloading_mb,
            R.string.session_runtime_checking, R.string.session_runtime_unpacking,
            LoadingState.Topic.RUNTIME, checkingReadable = true,
        )
        private val DESKTOP_LINES = PackageLines(
            R.string.session_desktop_downloading, R.string.session_desktop_downloading_mb,
            R.string.session_desktop_checking, R.string.session_desktop_unpacking,
            LoadingState.Topic.DESKTOP, checkingReadable = false,
        )
        private val PROTON_LINES = PackageLines(
            R.string.session_proton_downloading, R.string.session_proton_downloading_mb,
            R.string.session_proton_checking, R.string.session_proton_unpacking,
            LoadingState.Topic.STEAM, checkingReadable = false,
        )
    }
}

private class AchievementsInFront(val game: StoreAchievements.Game, val title: String, val progress: Pair<Int, Int>?)

private class InsetsSnapshot(
    val cutout: android.graphics.Rect,
    val navBars: android.graphics.Rect,
    val gestures: android.graphics.Rect,
    val cornerRadii: IntArray,
)

// Black inverse-rounded-corner mask over the panel corners; passes touch through like BuildWatermark.
private class SafeAreaCornerMask(context: android.content.Context) : View(context) {
    var radius = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.FILL
    }
    private val path = android.graphics.Path()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(event: MotionEvent) = false

    override fun onDraw(canvas: android.graphics.Canvas) {
        val r = radius.toFloat()
        if (r <= 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        path.reset()
        path.moveTo(0f, 0f); path.lineTo(r, 0f)
        path.arcTo(android.graphics.RectF(0f, 0f, 2 * r, 2 * r), 270f, -90f)
        path.lineTo(0f, 0f); path.close()
        path.moveTo(w, 0f); path.lineTo(w - r, 0f)
        path.arcTo(android.graphics.RectF(w - 2 * r, 0f, w, 2 * r), 270f, 90f)
        path.lineTo(w, 0f); path.close()
        path.moveTo(0f, h); path.lineTo(r, h)
        path.arcTo(android.graphics.RectF(0f, h - 2 * r, 2 * r, h), 90f, 90f)
        path.lineTo(0f, h); path.close()
        path.moveTo(w, h); path.lineTo(w - r, h)
        path.arcTo(android.graphics.RectF(w - 2 * r, h - 2 * r, w, h), 90f, -90f)
        path.lineTo(w, h); path.close()
        canvas.drawPath(path, paint)
    }
}
