package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkPush
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.link.StoredPairing
import com.example.a2desktop.link.Unreachable
import com.example.a2desktop.theme.A2Theme
import com.example.a2desktop.ui.A2App
import com.example.a2desktop.ui.Page
import com.example.a2desktop.ui.connectionHeading
import com.example.a2desktop.ui.pushOnlyNote
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/**
 * The Phone page while the phone is PUSHING its data here (2026-12-07) and this PC cannot open a connection to it because a VPN blocks them: the page says Connected (green dot, green phone button) and why,
 * instead of "Phone not reachable". Drawn for real and saved to build/test-shots.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PhonePushPageTest {
    /** The phone as this PC finds it with the VPN on: every look is refused before it leaves the PC. */
    private class BlockedPhone : SnapshotSource {
        override fun fetch(address: LinkAddress, pairingKey: String) = LinkResult.Failed("Couldn't reach the phone at $address.", unreachable = true, why = Unreachable.BLOCKED)
    }

    private fun picture(name: String, pushed: Boolean): Bitmap {
        val store = DesktopStore().also { it.loadSampleData() }
        val storage = LinkStorage(Files.createTempDirectory("a2-push-page").toFile()).also { it.savePairing(StoredPairing("192.168.0.16:47321", "ABCD-EFGH-JKLM-NPQR-STUV")) }
        val link = LinkController(store, storage, BlockedPhone(), CoroutineScope(Job()), Dispatchers.Unconfined, vpnCheck = { true })
        assertFalse(link.reachable, "this PC cannot open a connection to the phone")
        if (pushed) link.acceptPush(LinkPush(sampleSnapshot(LocalDate.now())), "192.168.0.16")
        assertEquals(pushed, link.pushLive)
        val scene = ImageComposeScene(width = 1360, height = 860, density = Density(1f)) { A2Theme { A2App(store, link, Page.PHONE) } }
        try {
            var time = 0L
            var image: org.jetbrains.skia.Image? = null
            repeat(10) { time += 50_000_000; image?.close(); image = scene.render(time) }
            File("build/test-shots").also { it.mkdirs() }.resolve("phone_push_$name.png").writeBytes(image!!.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return Bitmap.makeFromImage(image!!).also { image!!.close() }
        } finally {
            scene.close()
        }
    }

    /** Pixels that are the page's "connected" green (the dot) or the jelly phone's green neon. */
    private fun Bitmap.greens(): Int {
        var n = 0
        for (y in 0 until height) for (x in 0 until width) {
            val c = getColor(x, y)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (g > 170 && g - r > 40 && g - b > 15) n++
        }
        return n
    }

    @Test fun whileThePhonePushesThePageIsGreenEvenThoughThisPcCannotOpenAConnection() {
        val waiting = picture("blocked", pushed = false)
        val pushed = picture("pushing", pushed = true)
        println("green pixels: blocked=${waiting.greens()} pushing=${pushed.greens()}")
        assertTrue(waiting.greens() < 20, "with the VPN blocking and no push there is nothing green on the page (${waiting.greens()})")
        assertTrue(pushed.greens() > 150, "with the phone pushing the dot and the phone button are green (${pushed.greens()})")
    }

    @Test fun theHeadingSaysConnectedWhileThePhonePushesEvenWhenThisPcCannotOpenAConnection() {
        assertEquals("Connected", connectionHeading(syncing = false, reachable = true, pushLive = false, paired = true))
        assertEquals("Connected", connectionHeading(syncing = false, reachable = false, pushLive = true, paired = true))
        assertEquals("Phone not reachable", connectionHeading(syncing = false, reachable = false, pushLive = false, paired = true))
        assertEquals("Not connected", connectionHeading(syncing = false, reachable = false, pushLive = false, paired = false))
        assertEquals("Syncing…", connectionHeading(syncing = true, reachable = true, pushLive = true, paired = true))
    }

    @Test fun theNoteSaysWhatIsHappeningAndWhatToDoAboutAVpn() {
        val vpn = pushOnlyNote(vpnHint = true, lastAt = "12:30")
        assertTrue("A VPN is running" in vpn && "last at 12:30" in vpn && "Allow LAN connections" in vpn && "within a few minutes" in vpn, vpn)
        val plain = pushOnlyNote(vpnHint = false, lastAt = null)
        assertTrue("VPN" !in plain && "last at" !in plain && "can't open a connection" in plain && "within a few minutes" in plain, plain)
    }
}
