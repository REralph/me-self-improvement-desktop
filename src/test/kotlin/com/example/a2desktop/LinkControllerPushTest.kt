package com.example.a2desktop

import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.data.sampleSnapshot
import com.example.a2desktop.link.EditResult
import com.example.a2desktop.link.EditWriter
import com.example.a2desktop.link.LinkAddress
import com.example.a2desktop.link.LinkController
import com.example.a2desktop.link.LinkEditReply
import com.example.a2desktop.link.LinkEventCreate
import com.example.a2desktop.link.LinkPush
import com.example.a2desktop.link.LinkPushReply
import com.example.a2desktop.link.LinkPushResult
import com.example.a2desktop.link.LinkResult
import com.example.a2desktop.link.LinkStorage
import com.example.a2desktop.link.LinkTaskCreate
import com.example.a2desktop.link.Outbox
import com.example.a2desktop.link.SnapshotSource
import com.example.a2desktop.link.StoredPairing
import com.example.a2desktop.link.Unreachable
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * What the PC does with the phone's push (LinkController.acceptPush): it shows the phone's data, takes the phone's answers about the changes it was given, and hands over the changes still waiting — each
 * once, in order, and never the same one both by push and by this PC sending it itself. The "phone" here is one this PC cannot open a connection to (a VPN on the PC blocks them), which is when pushing matters.
 */
class LinkControllerPushTest {
    private val dir: File = Files.createTempDirectory("a2-push").toFile()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val today = LocalDate.of(2026, 12, 7)
    private val key = "ABCDEFGHJKLMNPQRSTUV"
    private var now = 1_800_000_000_000L

    @AfterTest fun cleanUp() {
        dir.deleteRecursively()
    }

    /** The phone as this PC sees it: unreachable (blocked on this PC) until [online] is set; records what it is sent. */
    private class Phone(private val today: LocalDate, private val json: Json) : SnapshotSource, EditWriter {
        var online = false
        val sent = mutableListOf<Pair<String, String>>()

        /** When set, [send] says it has started and then waits here: this PC is in the middle of giving the phone a change. */
        var gate: CountDownLatch? = null
        val started = CountDownLatch(1)

        override fun fetch(address: LinkAddress, pairingKey: String): LinkResult =
            if (online) sampleSnapshot(today).let { LinkResult.Ok(it, json.encodeToString(it)) }
            else LinkResult.Failed("Couldn't reach the phone at $address.", unreachable = true, why = Unreachable.BLOCKED)

        override fun send(address: LinkAddress, pairingKey: String, path: String, bodyJson: String): EditResult {
            if (!online) return EditResult.Failed("Couldn't reach the phone at $address.", unreachable = true)
            started.countDown()
            gate?.await(10, TimeUnit.SECONDS)
            sent += path to bodyJson
            return EditResult.Done(LinkEditReply(ok = true))
        }
    }

    private class Rig(val link: LinkController, val store: DesktopStore, val phone: Phone, val outbox: Outbox)

    private fun rig(paired: Boolean = true, pushLiveMillis: Long = LinkController.PUSH_LIVE_MILLIS): Rig {
        val storage = LinkStorage(dir)
        if (paired) storage.savePairing(StoredPairing("192.168.1.23:47321", key))
        val phone = Phone(today, json)
        val store = DesktopStore(today)
        val outbox = Outbox(File(dir, "outbox.json"))
        val link = LinkController(
            store, storage, phone, CoroutineScope(Job()), Dispatchers.Unconfined, editor = phone, outbox = outbox, clock = { now }, pushLiveMillis = pushLiveMillis,
        )
        return Rig(link, store, phone, outbox)
    }

    private fun pushedData(device: String = "Pushing Phone") = sampleSnapshot(today).copy(deviceName = device, generatedAtMillis = now)

    private fun Rig.addEvent(title: String) = link.addEvent(LinkEventCreate(title, 20_760, 600))

    // ---- what a push shows ----

    @Test fun aPushShowsThePhonesDataCachesItAndMakesThePushLive() {
        val r = rig()
        assertFalse(r.link.pushLive)
        assertNull(r.link.lastPushedMillis)
        val reply = r.link.acceptPush(LinkPush(pushedData()), "192.168.1.23")
        assertTrue(reply.changes.isEmpty(), "nothing waiting")
        assertEquals("Pushing Phone", r.store.deviceName)
        assertTrue(r.store.readOnly, "it is the phone's data now")
        assertTrue(r.link.pushLive)
        assertEquals(now, r.link.lastPushedMillis)
        assertEquals(now, r.link.lastSyncedMillis, "the data counts as fresh as of the phone's own clock")
        assertTrue(LinkStorage(dir).loadSnapshotJson()?.contains("Pushing Phone") == true, "and it is cached, as a fetched one is")
    }

    @Test fun aPushDoesNotPretendThisPcCanOpenAConnectionToThePhone() {
        val r = rig()
        r.link.syncNow()
        assertFalse(r.link.reachable)
        r.link.acceptPush(LinkPush(pushedData()), "192.168.1.23")
        assertFalse(r.link.reachable, "what this PC can do itself is unchanged")
        assertEquals(Unreachable.BLOCKED, r.link.whyUnreachable)
        assertTrue(r.link.pushLive)
    }

    @Test fun aPushWhileNothingIsPairedChangesNothing() {
        val r = rig(paired = false)
        val reply = r.link.acceptPush(LinkPush(pushedData()), "192.168.1.23")
        assertTrue(reply.changes.isEmpty())
        assertNull(r.store.deviceName)
        assertFalse(r.link.pushLive)
    }

    @Test fun pushesKeepTheLinkLiveAndItEndsWhenTheyStop() {
        val r = rig(pushLiveMillis = 600)
        r.link.acceptPush(LinkPush(pushedData()), "x")
        Thread.sleep(400)
        r.link.acceptPush(LinkPush(pushedData()), "x") // starts the count again
        Thread.sleep(400)
        assertTrue(r.link.pushLive, "800 ms after the first push but only 400 after the latest")
        val end = System.nanoTime() + 5_000_000_000L
        while (r.link.pushLive && System.nanoTime() < end) Thread.sleep(25)
        assertFalse(r.link.pushLive, "and it ends once the pushes have stopped")
    }

    @Test fun forgettingThePhoneTakesThePushLinkDownToo() {
        val r = rig()
        r.link.acceptPush(LinkPush(pushedData()), "x")
        r.link.forget()
        assertFalse(r.link.pushLive)
        assertNull(r.link.lastPushedMillis)
        assertTrue(r.link.acceptPush(LinkPush(pushedData()), "x").changes.isEmpty(), "nothing is paired any more")
    }

    // ---- the changes waiting for the phone ----

    @Test fun theChangesMadeWhileTheLinkWasBlockedAreHandedOverOldestFirstExactlyAsTheDirectSendWouldHaveSentThem() {
        val r = rig()
        r.addEvent("Optician")
        r.link.addTask(LinkTaskCreate("Water change", 20_761))
        assertEquals(2, r.link.pendingCount)
        val reply = r.link.acceptPush(LinkPush(pushedData()), "x")
        assertEquals(listOf("/v1/event", "/v1/task"), reply.changes.map { it.path })
        r.outbox.changes.zip(reply.changes).forEach { (waiting, handed) ->
            assertEquals(waiting.id, handed.id)
            assertEquals(waiting.bodyJson(json), handed.body, "the very JSON the phone's own link server would have been sent")
        }
        assertEquals(2, r.link.pendingCount, "they stay on the list until the phone says how it went")
    }

    @Test fun changesHandedOverAreOutWithThePhoneAndNotHandedOverAgainUntilItAnswers() {
        val r = rig()
        r.addEvent("Optician")
        assertEquals(1, r.link.acceptPush(LinkPush(pushedData()), "x").changes.size)
        assertTrue(r.link.acceptPush(LinkPush(pushedData()), "x").changes.isEmpty(), "a second push before the answer is not given the same change")
        assertEquals(1, r.link.pendingCount)
    }

    @Test fun aHandOverThatIsNeverAnsweredIsOfferedAgainWhenTheLeaseRunsOut() {
        val r = rig()
        r.addEvent("Optician")
        val first = r.link.acceptPush(LinkPush(pushedData()), "x").changes.single()
        now += LinkController.LEASE_MILLIS - 1
        assertTrue(r.link.acceptPush(LinkPush(pushedData()), "x").changes.isEmpty(), "still out")
        now += 2
        assertEquals(first, r.link.acceptPush(LinkPush(pushedData()), "x").changes.single(), "the phone's answer was lost, so the same change goes again (the phone makes it harmlessly twice)")
    }

    @Test fun whatThePhoneSaysTakesAChangeOffTheListAndARefusalLeavesANoteWithItsReason() {
        val r = rig()
        r.addEvent("Optician")
        r.link.addTask(LinkTaskCreate("Water change", 20_761))
        val handed = r.link.acceptPush(LinkPush(pushedData()), "x").changes
        val reply = r.link.acceptPush(
            LinkPush(pushedData(), listOf(LinkPushResult(handed[0].id, true), LinkPushResult(handed[1].id, false, "This task was changed on the phone later."))),
            "x",
        )
        assertTrue(reply.changes.isEmpty())
        assertEquals(0, r.link.pendingCount)
        assertEquals(listOf("Add task “Water change”: This task was changed on the phone later."), r.link.notes)
    }

    @Test fun aRefusalWithNoReasonStillSaysSomething() {
        val r = rig()
        r.addEvent("Optician")
        val handed = r.link.acceptPush(LinkPush(pushedData()), "x").changes.single()
        r.link.acceptPush(LinkPush(pushedData(), listOf(LinkPushResult(handed.id, false))), "x")
        assertEquals(listOf("Add event “Optician”: The phone didn't make that change."), r.link.notes)
    }

    @Test fun aBatchIsTwentyFiveChangesAndTheRestFollowInOrderOnceThoseAreAnswered() {
        val r = rig()
        (0 until 30).forEach { r.addEvent("E$it") }
        val first = r.link.acceptPush(LinkPush(pushedData()), "x").changes
        assertEquals((0 until 25).map { "E$it" }, first.map { json.decodeFromString<LinkEventCreate>(it.body).title })
        assertTrue(r.link.acceptPush(LinkPush(pushedData()), "x").changes.isEmpty(), "the rest wait for the first batch to be answered: the changes keep their order")
        val second = r.link.acceptPush(LinkPush(pushedData(), first.map { LinkPushResult(it.id, true) }), "x").changes
        assertEquals((25 until 30).map { "E$it" }, second.map { json.decodeFromString<LinkEventCreate>(it.body).title })
        assertTrue(r.link.acceptPush(LinkPush(pushedData(), second.map { LinkPushResult(it.id, true) }), "x").changes.isEmpty())
        assertEquals(0, r.link.pendingCount)
    }

    @Test fun anAnswerAboutAChangeThatIsNotWaitingIsIgnored() {
        val r = rig()
        r.addEvent("Optician")
        val reply = r.link.acceptPush(LinkPush(pushedData(), listOf(LinkPushResult("nobody-knows-this-one", false, "no"))), "x")
        assertEquals(1, reply.changes.size, "the waiting change is handed over as usual")
        assertTrue(r.link.notes.isEmpty())
        assertEquals(1, r.link.pendingCount)
    }

    // ---- push and this PC's own sending never both deliver the same change ----

    @Test fun aChangeThatIsOutWithAPushIsNotSentStraightAwayByTheNextLookEvenIfThisPcCanReachThePhoneNow() {
        val r = rig()
        r.addEvent("Optician")
        val handed = r.link.acceptPush(LinkPush(pushedData()), "x").changes.single()
        r.phone.online = true // the VPN is switched off: this PC can open connections again
        r.link.syncNow()
        assertTrue(r.link.reachable)
        assertTrue(r.phone.sent.isEmpty(), "the phone has this change already (it is making it): sending it again would make it twice")
        assertEquals(1, r.link.pendingCount, "it stays on the list until the phone says how it went")
        r.link.acceptPush(LinkPush(pushedData(), listOf(LinkPushResult(handed.id, true))), "x")
        assertEquals(0, r.link.pendingCount)
    }

    @Test fun changesThisPcSentItselfAreNotHandedOverByAPushAfterwards() {
        val r = rig()
        r.addEvent("Optician")
        r.phone.online = true
        r.link.syncNow()
        assertEquals(listOf("/v1/event"), r.phone.sent.map { it.first })
        assertEquals(0, r.link.pendingCount)
        assertTrue(r.link.acceptPush(LinkPush(pushedData()), "x").changes.isEmpty())
    }

    @Test fun aPushThatArrivesWhileThisPcIsSendingTheChangesItselfHandsNoneOver() {
        val r = rig()
        r.addEvent("Optician")
        r.phone.online = true
        val gate = CountDownLatch(1)
        r.phone.gate = gate
        val sending = Thread { r.link.syncNow() }.also { it.start() } // this PC starts giving the phone the change, and the phone is slow to answer
        assertTrue(r.phone.started.await(10, TimeUnit.SECONDS), "the direct send is under way")
        val reply = r.link.acceptPush(LinkPush(pushedData()), "x")
        assertTrue(reply.changes.isEmpty(), "the same change is not handed over by the push as well")
        gate.countDown()
        sending.join(10_000)
        assertEquals(listOf("/v1/event"), r.phone.sent.map { it.first }, "it was sent once")
        assertEquals(0, r.link.pendingCount)
        assertNotNull(r.link.lastPushedMillis)
    }

    @Test fun aLookThatStartsWhileAPushIsTakingItsChangesSendsNothingItself() {
        val r = rig()
        r.addEvent("Optician")
        r.phone.online = true // this PC can open connections just now: its own look would send the change
        val inside = CountDownLatch(1)
        val letGo = CountDownLatch(1)
        r.link.whileHandingOver = { inside.countDown(); letGo.await(10, TimeUnit.SECONDS) }
        var reply: LinkPushReply? = null
        val pushing = Thread { reply = r.link.acceptPush(LinkPush(pushedData()), "x") }.also { it.start() }
        assertTrue(inside.await(10, TimeUnit.SECONDS), "the push is in the middle of taking its changes")
        r.link.syncNow()
        assertTrue(r.phone.sent.isEmpty(), "this PC did not send the change itself while the push was taking it: the phone would get it twice")
        letGo.countDown()
        pushing.join(10_000)
        assertEquals(1, reply?.changes?.size, "the push took it")
        assertTrue(r.phone.sent.isEmpty(), "and it was not sent the other way after all")
        assertEquals(1, r.link.pendingCount, "it stays on the list until the phone says how it went")
    }
}
