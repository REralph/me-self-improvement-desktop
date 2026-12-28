package com.example.a2desktop

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.CalendarEmojiStore
import com.example.a2desktop.data.SkinCareStore
import com.example.a2desktop.data.VitaminStore
import com.example.a2desktop.data.WeatherStore
import com.example.a2desktop.diag.AppLifecycle
import com.example.a2desktop.diag.AppLog
import com.example.a2desktop.diag.ExitGuard
import com.example.a2desktop.diag.UiWatchdog
import com.example.a2desktop.link.CrashLog
import com.example.a2desktop.link.LinkClient
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.ResizeHandles
import com.example.a2desktop.ui.WindowControls
import com.example.a2desktop.ui.dragsWindow
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.time.Duration
import java.time.Instant
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect

/** The size the window opens at, every time: not remembered from the last run, not changed by what is on the page. */
internal const val WINDOW_WIDTH_DP = 1360
internal const val WINDOW_HEIGHT_DP = 860

/** [WINDOW_WIDTH_DP] x [WINDOW_HEIGHT_DP], what the window's state starts from on every launch. */
internal fun openingWindowSize() = DpSize(WINDOW_WIDTH_DP.dp, WINDOW_HEIGHT_DP.dp)

fun main(args: Array<String>) {
    installCrashHandler()
    // `--demo`: invented sample data and a pretend phone, with nothing read from or saved to this PC (see DemoMode.kt). `--practice` is the installer's
    // run of the same thing, out of sight, closing itself (see isPractice).
    val practice = isPractice(args)
    val demo = practice || isDemo(args)
    // The activity log (see diag/AppLog.kt): how the app starts, runs, freezes and exits, and which pages and features are used. The demo writes nothing.
    AppLog.enabled = !demo
    // One ME at a time: a second one asks the first to come to the front and ends here (see SingleInstance.kt). Not for the demo or the practice run, which keep nothing on this PC.
    val single = if (demo) null else SingleInstance(AppLog.dir)
    if (single != null && !single.claim()) {
        AppLog.info("single", "already open: asked it to come to the front")
        return
    }
    AppLifecycle.start(if (demo) "demo" else "")
    // When Windows shuts down it has been seen to leave ME running for a minute or two after this line (2026-11-30): the guard makes sure the program really ends a few seconds after it (see diag/Diagnostics.kt).
    // Not for the practice run: Java writes down what it loaded as it closes, and must not be cut off half-way.
    Runtime.getRuntime().addShutdownHook(Thread { AppLifecycle.stop(); if (!practice) ExitGuard.arm() })
    UiWatchdog().start()
    application {
        val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        val demoSetup = remember { if (demo) DemoSetup(scope) else null }
        // The care day (what the Supplements and the Skin care call today) is set from the clock at once: opened at 00:30 the cards are still on the evening of the day before.
        val store = remember { demoSetup?.store ?: DesktopStore().also { it.refreshToday() } }
        // Loads the paired phone's last data (if any) and, if paired, asks the phone for fresh data.
        val skinCare = remember { if (demo) SkinCareStore() else SkinCareStore.default() }
        val weather = remember { if (demo) WeatherStore() else WeatherStore.default() }
        val vitamins = remember { if (demo) VitaminStore() else VitaminStore.default() }
        val emojis = remember { if (demo) CalendarEmojiStore() else CalendarEmojiStore.default() }
        val jobs = remember { demoSetup?.jobs ?: com.example.a2desktop.data.JobsStore.default() }
        val careSync = remember { if (demo) com.example.a2desktop.data.CareSync() else com.example.a2desktop.data.CareSync.default() }
        val dayOff = remember { if (demo) com.example.a2desktop.data.DayOffTimerStore() else com.example.a2desktop.data.DayOffTimerStore.default() }
        // The demo starts with nothing added (it writes nothing to this PC); the real app starts with Wellman in the list, once.
        val supplements = remember { if (demo) com.example.a2desktop.data.CustomSupplementStore() else com.example.a2desktop.data.CustomSupplementStore.default() }
        val vitality = remember { if (demo) com.example.a2desktop.data.VitalityStore() else com.example.a2desktop.data.VitalityStore.default() }
        val cardPrefs = remember { if (demo) com.example.a2desktop.data.CardPrefsStore() else com.example.a2desktop.data.CardPrefsStore.default() }
        // How wide the Calendar's side columns were left (dragged by the grips on the lines beside the month).
        val columns = remember { if (demo) com.example.a2desktop.data.ColumnWidthStore() else com.example.a2desktop.data.ColumnWidthStore.default() }
        // ME opening by itself when Windows does (the top-bar switch, on until switched off). The demo never touches Windows' start list.
        val startup = remember { if (demo) com.example.a2desktop.data.StartupLaunch.inMemory() else com.example.a2desktop.data.StartupLaunch.default() }
        // The request the Settings → Copy data pencil edits (the demo keeps it in memory and writes nothing).
        val copyData = remember { if (demo) com.example.a2desktop.data.CopyDataStore() else com.example.a2desktop.data.CopyDataStore.default() }
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { startup.apply() } }
        val link = remember {
            demoSetup?.link ?: run {
                val client = LinkClient()
                LinkController(
                    store, LinkStorage(), client, scope, writer = client, editor = client,
                    outbox = com.example.a2desktop.link.Outbox.default(),
                    finder = com.example.a2desktop.link.PhoneFinder(),
                    vpnCheck = com.example.a2desktop.link.LocalNetworks::vpnActive,
                )
            }
        }
        // Listens for the phone's "I'm here" (see link/HelloListener.kt): the phone says so when it wakes up, joins the Wi-Fi, opens ME or checks in, and this PC then asks it
        // for its data at once. Not in the demo. Stopped when the app closes.
        if (!demo) {
            DisposableEffect(Unit) {
                val hello = com.example.a2desktop.link.HelloListener(keys = link::helloKeys, onHello = link::phoneAnnounced)
                hello.start()
                // The phone's push (see link/PushListener.kt, 2026-12-07): when a VPN on this PC stops it opening connections to the phone, the phone opens one to this PC instead, hands over its data and takes
                // the changes made here that are waiting for it. Same key as the hello; nothing is listening while the app is closed.
                val push = com.example.a2desktop.link.PushListener(keys = link::helloKeys, onPush = link::acceptPush)
                push.start()
                onDispose { hello.close(); push.close() }
            }
        }
        // The Kindle page (see kindle/KindleServer.kt): today's habits, skin care and vitamins to tick, shifts and weather, for a
        // browser on the same Wi-Fi. Not in the demo. Stopped when the app closes.
        if (!demo) {
            DisposableEffect(Unit) {
                val kindle = com.example.a2desktop.kindle.KindleServer.startForApp(store, link, skinCare, vitamins, supplements, weather)
                onDispose { kindle?.stop() }
            }
        }
        val appTitle = if (demo) "ME (demo)" else "ME"
        val icon = remember { loadWindowIcon() }
        // Until a phone is paired there is nothing to look at, so open where pairing happens.
        val initialPage = remember { if (link.pairing == null) Page.PHONE else Page.CALENDAR }

        val windowState = rememberWindowState(size = openingWindowSize())
        // The practice run is drawn far off the screen and never takes the keyboard, so installing doesn't flash a window at the user.
        if (practice) windowState.position = WindowPosition((-20_000).dp, (-20_000).dp)

        // Closing: the window goes at once, and the program is ended shortly after even if Java is slow to finish (see ExitGuard.armForClose).
        val shownWindow = remember { arrayOfNulls<java.awt.Window>(1) }
        val close: () -> Unit = {
            shownWindow[0]?.isVisible = false
            single?.stopListening()
            if (!demo) ExitGuard.armForClose()
            exitApplication()
        }

        // No native frame: the app's top bar ends in red window buttons and an empty part of it drags the window (see TitleBar.kt),
        // and the thin handles around the edge (WindowResize.kt) do the resizing Windows would have.
        Window(
            onCloseRequest = close,
            title = appTitle, // still what the Windows taskbar shows
            icon = icon,
            state = windowState,
            undecorated = true,
            focusable = !practice,
        ) {
            window.minimumSize = Dimension(1060, 700)
            shownWindow[0] = window
            // A second ME asks this one to come to the front.
            DisposableEffect(Unit) {
                single?.onShow = {
                    SwingUtilities.invokeLater {
                        windowState.isMinimized = false
                        bringForward(window)
                    }
                }
                onDispose { single?.onShow = {} }
            }
            // How long this start took, from the program starting to the window being drawn, so the log report can say whether starts stay quick.
            LaunchedEffect(Unit) {
                withFrameNanos { }
                withFrameNanos { }
                AppLog.info("ready", "window drawn", "after_ms" to millisSinceStart())
                if (practice) {
                    delay(PRACTICE_MILLIS)
                    exitApplication()
                }
            }
            // Maximise is done by hand (remember the bounds, fill the usable area, put the bounds back)
            // rather than through the OS's maximised state, which an undecorated window restores badly.
            var maximised by remember { mutableStateOf(false) }
            var restoreBounds by remember { mutableStateOf<Rectangle?>(null) }
            val toggleMaximise = {
                if (maximised) {
                    restoreBounds?.let { window.bounds = it }
                    maximised = false
                } else {
                    restoreBounds = window.bounds
                    window.bounds = usableArea(window)
                    maximised = true
                }
            }
            A2Theme {
                Box(modifier = Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = if (maximised) 0f else 0.14f))) {
                    // The window buttons sit at the end of the app's own top bar. A maximised window stays put; the bar only drags it while it floats.
                    val controls = WindowControls(
                        maximised = maximised,
                        onMinimise = { windowState.isMinimized = true },
                        onToggleMaximise = toggleMaximise,
                        onClose = close,
                        drag = if (maximised) Modifier else Modifier.dragsWindow(window),
                    )
                    A2App(store, link, initialPage, skinCare = skinCare, weather = weather, vitamins = vitamins, emojis = emojis, careSync = careSync, jobs = jobs, dayOff = dayOff, supplements = supplements, vitality = vitality, cardPrefs = cardPrefs, startup = startup, copyData = copyData, initialDayOffOpen = true, columns = columns, windowControls = controls)
                    if (!maximised) ResizeHandles(window)
                }
            }
        }
    }
}

/** Brings the window to the front, out of the taskbar if it was minimised. */
private fun bringForward(window: java.awt.Frame) {
    window.extendedState = window.extendedState and java.awt.Frame.ICONIFIED.inv()
    window.isAlwaysOnTop = true
    window.toFront()
    window.requestFocus()
    window.isAlwaysOnTop = false
}

/** Milliseconds since this program was started (null if Windows won't say). */
private fun millisSinceStart(): Long? =
    ProcessHandle.current().info().startInstant().map { Duration.between(it, Instant.now()).toMillis() }.orElse(null)

/**
 * The part of the screen the window is on that isn't covered by the Windows taskbar — what a
 * maximised window should fill (a frameless window maximised the usual way would cover the taskbar).
 */
private fun usableArea(window: java.awt.Window): Rectangle {
    val config = window.graphicsConfiguration ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val screen = config.bounds
    val inset = Toolkit.getDefaultToolkit().getScreenInsets(config)
    return Rectangle(
        screen.x + inset.left,
        screen.y + inset.top,
        screen.width - inset.left - inset.right,
        screen.height - inset.top - inset.bottom,
    )
}

/** The app icon from the bundled resources; a missing one just means the default window icon. */
private fun loadWindowIcon(): Painter? =
    runCatching { BitmapPainter(useResource("icon.png", ::loadImageBitmap)) }.getOrNull()

/**
 * Whatever happens, leave a trace. Every uncaught exception is written to the crash log. One on the
 * window's own (UI) thread leaves the window unusable, so that case tells the user what happened and
 * where the details are, then closes cleanly — rather than the app silently vanishing, which is all
 * a packaged app without a console would otherwise do. Background-thread problems (a sync, say) are
 * logged only; the app carries on.
 */
private fun installCrashHandler() {
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        CrashLog.record("Uncaught exception on thread '${thread.name}'", error)
        if (thread.name.startsWith("AWT-EventQueue")) {
            AppLifecycle.markCrashed()
            runCatching {
                JOptionPane.showMessageDialog(
                    null,
                    "ME hit a problem and has to close.\n\nDetails were saved to:\n${CrashLog.file.absolutePath}",
                    "ME",
                    JOptionPane.ERROR_MESSAGE,
                )
            }
            exitProcess(1)
        }
    }
}
