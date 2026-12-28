import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.link.EditResult
import com.example.a2desktop.link.EditWriter
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkEventCreate
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.LinkTaskCreate
import com.example.a2desktop.link.Outbox
import com.example.a2desktop.link.PushListener
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.link.StoredPairing
import com.example.a2desktop.link.Unreachable
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.example.a2.link.LinkCrypto as PhoneCrypto
import com.example.a2.link.LinkEditReply as PhoneEditReply
import com.example.a2.link.LinkEventCreate as PhoneEventCreate
import com.example.a2.link.LinkHabit as PhoneHabit
import com.example.a2.link.LinkPusher as PhonePusher
import com.example.a2.link.LinkSnapshot as PhoneSnapshot
import com.example.a2.link.PhoneSubnet
import com.example.a2.link.PushFailure
import com.example.a2.link.PushOutcome
import com.example.a2.link.SocketPushTransport

/**
 * The phone's REAL push code (compiled in from the phone project — see build.gradle.kts) against the PC's REAL listener and controller, over a real socket, with the PC in the situation the push is for:
 * a VPN on it blocks every connection it opens to the phone. This is what proves the two separately held copies of the protocol, the crypto and the HTTP handling agree about the push, and that the
 * data and the changes really do cross with the PC unable to open a connection.
 */
class PhonePushInteropTest {
    private val phoneKey = PhoneCrypto.generatePairingKey()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val dir: File = Files.createTempDirectory("a2-push-interop").toFile()
    private val listeners = mutableListOf<PushListener>()
    private val phoneData = PhoneSnapshot(
        generatedAtMillis = System.currentTimeMillis(),
        todayEpochDay = 20_000,
        deviceName = "Interop Phone",
        habits = listOf(PhoneHabit(1, "🔥", "Daily streak", "Daily streak", -1, true, null, true, true, 0, listOf("STREAK", "TOTAL"))),
    )

    @AfterTest fun cleanUp() {
        listeners.forEach { it.close() }
        dir.deleteRecursively()
    }

    /** The phone as this PC finds it with the VPN on: every look and every send is refused before it leaves the PC. */
    private class BlockedPhone : SnapshotSource, EditWriter {
        val attempts = mutableListOf<String>()
        override fun fetch(address: LinkAddress, pairingKey: String): LinkResult {
            attempts += "fetch"
            return LinkResult.Failed("Couldn't reach the phone at $address.", unreachable = true, why = Unreachable.BLOCKED)
        }

        override fun send(address: LinkAddress, pairingKey: String, path: String, bodyJson: String): EditResult {
            attempts += path
            return EditResult.Failed("Couldn't reach the phone at $address.", unreachable = true)
        }
    }

    private class Pc(val link: LinkController, val store: DesktopStore, val blocked: BlockedPhone, val port: Int)

    private fun pc(): Pc {
        val storage = LinkStorage(dir).also { it.savePairing(StoredPairing("127.0.0.1:1", phoneKey.replace("-", ""))) }
        val blocked = BlockedPhone()
        val store = DesktopStore()
        val link = LinkController(store, storage, blocked, CoroutineScope(Job()), Dispatchers.Unconfined, editor = blocked, outbox = Outbox(File(dir, "outbox.json")))
        val listener = PushListener(keys = link::helloKeys, onPush = link::acceptPush, port = 0).also { listeners += it }
        return Pc(link, store, blocked, assertNotNull(listener.start()))
    }

    private fun pusher(
        pc: Pc,
        applied: MutableList<Pair<String, String>>,
        key: String = phoneKey,
        clock: () -> Long = System::currentTimeMillis,
        applyEdit: (String, String) -> String? = { _, _ -> json.encodeToString(PhoneEditReply(ok = true)) },
    ) = PhonePusher(
        pairingKey = { key },
        knownPcs = { listOf("127.0.0.1") },
        networks = { listOf(PhoneSubnet("127.0.0.7", 24)) },
        snapshot = { phoneData },
        applyEdit = { path, body -> applied += path to body; applyEdit(path, body) },
        transport = SocketPushTransport(port = pc.port),
        clock = clock,
    )

    @Test fun withTheVpnOnThePhonesDataReachesThePcAndTheChangesWaitingForThePhoneReachThePhone() {
        val pc = pc()
        assertFalse(pc.link.reachable, "the PC cannot open a connection to the phone")
        var outcome: EditResult? = null
        pc.link.addEvent(LinkEventCreate("Optician", 20_760, 600)) { outcome = it }
        pc.link.addTask(LinkTaskCreate("Water change", 20_761, 2, "WEEKS"))
        assertTrue(outcome is EditResult.Done, "not refused: it is kept")
        assertEquals(2, pc.link.pendingCount)

        val applied = mutableListOf<Pair<String, String>>()
        val result = runBlocking { pusher(pc, applied).push() }

        assertTrue(result is PushOutcome.Pushed, result.toString())
        result as PushOutcome.Pushed
        assertEquals(2, result.made)
        assertEquals(0, result.refused)
        assertEquals(2, result.rounds, "one trip to give the data and take the changes, one to say how they went")
        // The phone's own classes read exactly what the PC wrote, field for field.
        assertEquals(listOf("/v1/event", "/v1/task"), applied.map { it.first })
        val event = json.decodeFromString<PhoneEventCreate>(applied[0].second)
        assertEquals("Optician", event.title)
        assertNotNull(event.requestId, "the request number that stops a repeated add being made twice travels too")
        // And the PC: the phone's data is on screen and cached, the waiting changes are gone, and it still cannot open a connection itself.
        assertEquals("Interop Phone", pc.store.deviceName)
        assertEquals(listOf("Daily streak"), pc.store.habits.map { it.name })
        assertEquals(0, pc.link.pendingCount)
        assertTrue(pc.link.pushLive)
        assertTrue(LinkStorage(dir).loadSnapshotJson()?.contains("Interop Phone") == true)
        assertFalse(pc.link.reachable)
        assertTrue(pc.blocked.attempts.none { it.startsWith("/v1") }, "nothing was sent the blocked way: the changes went with the phone's push")
    }

    @Test fun whenThePhoneRefusesAChangeThePcKeepsItsReasonAsANote() {
        val pc = pc()
        pc.link.addEvent(LinkEventCreate("Optician", 20_760, 600))
        val applied = mutableListOf<Pair<String, String>>()
        val result = runBlocking {
            pusher(pc, applied, applyEdit = { _, _ -> json.encodeToString(PhoneEditReply(ok = false, message = "This event was changed on the phone later.")) }).push()
        }
        assertTrue(result is PushOutcome.Pushed, result.toString())
        assertEquals(1, (result as PushOutcome.Pushed).refused)
        assertEquals(0, pc.link.pendingCount)
        assertEquals(listOf("Add event “Optician”: This event was changed on the phone later."), pc.link.notes)
    }

    @Test fun moreChangesThanOneBatchCrossInOrderOverSeveralTrips() {
        val pc = pc()
        (0 until 30).forEach { pc.link.addEvent(LinkEventCreate("E$it", 20_760, 600)) }
        val applied = mutableListOf<Pair<String, String>>()
        val result = runBlocking { pusher(pc, applied).push() }
        assertTrue(result is PushOutcome.Pushed, result.toString())
        assertEquals(3, (result as PushOutcome.Pushed).rounds, "25, then 5, then the last answers")
        assertEquals((0 until 30).map { "E$it" }, applied.map { json.decodeFromString<PhoneEventCreate>(it.second).title }, "in the order they were made")
        assertEquals(0, pc.link.pendingCount)
    }

    @Test fun aPhoneWithAnotherKeyIsNeverSentASignatureAndTheDoorIsNotLockedForTheRightOne() {
        val pc = pc()
        val applied = mutableListOf<Pair<String, String>>()
        val strangerPhone = pusher(pc, applied, key = PhoneCrypto.generatePairingKey())
        repeat(12) {
            val result = runBlocking { strangerPhone.push() }
            assertTrue(result is PushOutcome.Failed && result.why == PushFailure.UNREACHABLE, result.toString())
        }
        assertNull(pc.link.lastPushedMillis, "nothing it sent counted")
        assertTrue(runBlocking { pusher(pc, applied).push() } is PushOutcome.Pushed, "the right phone still gets in: the strangers never got as far as a wrong signature")
    }

    @Test fun aPhoneWhoseClockIsFarOffIsToldWhy() {
        val pc = pc()
        val applied = mutableListOf<Pair<String, String>>()
        val result = runBlocking { pusher(pc, applied, clock = { System.currentTimeMillis() + 10 * 60_000 }).push() }
        assertTrue(result is PushOutcome.Failed && result.why == PushFailure.REJECTED, result.toString())
        assertTrue((result as PushOutcome.Failed).message.contains("clock"), result.message)
        assertTrue(applied.isEmpty())
    }

    @Test fun aPcThatIsNotListeningIsReportedAsNotAnswering() {
        val pc = pc()
        listeners.forEach { it.close() }
        val result = runBlocking { pusher(pc, mutableListOf()).push() }
        assertTrue(result is PushOutcome.Failed && result.why == PushFailure.UNREACHABLE, result.toString())
    }
}
