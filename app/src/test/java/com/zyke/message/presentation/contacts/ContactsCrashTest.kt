package com.zyke.message.presentation.contacts

import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.NoCalendarRepository
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactFiles
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.ContactsRepository
import com.zyke.message.domain.contacts.InMemoryContactsRepository
import com.zyke.message.domain.contacts.InMemoryContactsSettings
import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.contacts.MessagePreviewSource
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.NoCallLogRepository
import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermissionStates
import com.zyke.message.presentation.suite.SuitePhotoSampling
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The contact page must never take the app down: a port that throws (permission taken away, provider gone, database error) is an empty or
 * "gone" page, and the pure parts (initials, collapse maths, photo sampling, formats) are total over strange input.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactsCrashTest {
    private object Navigator : SuiteNavigator {
        override fun open(link: SuiteLink): SuiteOpenResult = SuiteOpenResult.OPENED_IN_SUITE
        override fun openApp(app: SuiteApps): SuiteOpenResult = SuiteOpenResult.UNAVAILABLE
        override fun openAccountSettings(): Boolean = true
    }

    private object NoFiles : ContactFiles {
        override suspend fun readText(location: String): String? = null
        override suspend fun writeText(location: String, text: String): Boolean = false
    }

    private val asha = Contact(1, "k1", "Asha Rao", "Asha", "Rao", phones = listOf(ContactPhone("+91 98765 00001")))
    private val good = InMemoryContactsRepository(listOf(asha))

    private fun deps(
        repository: ContactsRepository = good,
        callLog: CallLogRepository = NoCallLogRepository,
        texts: MessagePreviewSource = MessagePreviewSource { _, _ -> throw SecurityException("no sms") },
        calendar: CalendarRepository = NoCalendarRepository
    ) = ContactsDeps(
        repository, InMemoryContactsSettings(), NoFiles, Navigator, callLog,
        SuitePermissionStates { PermissionState.GRANTED }, false, texts, calendar
    )

    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun aCalendarThatRefusesLeavesThePageWithoutEvents() = runTest {
        val calendar = object : CalendarRepository by NoCalendarRepository {
            override suspend fun events(fromMillis: Long, toMillis: Long): List<DeviceEvent> = throw SecurityException("READ_CALENDAR")
        }
        val vm = ContactDetailViewModel(deps(calendar = calendar))
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.Id(1)))
        advanceUntilIdle()
        assertNotNull(vm.state.value.contact)
        assertTrue(vm.state.value.events.isEmpty())
    }

    @Test fun aCallLogAndAnInboxThatThrowLeaveThePageWithoutThem() = runTest {
        val log = object : CallLogRepository by NoCallLogRepository {
            override fun observeHistory(number: String): Flow<List<CallLogEntry>> = flow { throw SecurityException("READ_CALL_LOG") }
        }
        val texts = MessagePreviewSource { _, _ -> flow<List<MessagePreview>> { throw UnsupportedOperationException("inbox") } }
        val vm = ContactDetailViewModel(deps(callLog = log, texts = texts))
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.Id(1)))
        advanceUntilIdle()
        assertNotNull(vm.state.value.contact)
        assertTrue(vm.state.value.recentCalls.isEmpty())
        assertTrue(vm.state.value.messages.isEmpty())
    }

    @Test fun aProviderThatThrowsIsAContactThatIsGoneNotACrash() = runTest {
        val broken = object : ContactsRepository by good {
            override fun observeContacts(): Flow<List<ContactSummary>> = flow { throw SecurityException("READ_CONTACTS") }
            override suspend fun get(id: Long): Contact? = error("provider")
            override suspend fun getByLookupKey(lookupKey: String): Contact? = error("provider")
        }
        val vm = ContactDetailViewModel(deps(repository = broken))
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.LookupKey("stale")))
        advanceUntilIdle()
        assertNull(vm.state.value.contact)
    }

    @Test fun aDeletedContactIsTheGonePage() = runTest {
        val vm = ContactDetailViewModel(deps())
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.Id(404)))
        advanceUntilIdle()
        assertTrue(vm.state.value.notFound)
    }

    @Test fun theHomeSurvivesProvidersThatThrow() = runTest {
        val broken = object : ContactsRepository by good {
            override fun observeContacts(): Flow<List<ContactSummary>> = flow { throw SecurityException("READ_CONTACTS") }
            override fun observeFavourites(): Flow<List<ContactSummary>> = flow { throw UnsupportedOperationException("db") }
            override suspend fun groups() = throw UnsupportedOperationException("db")
            override suspend fun search(query: String, limit: Int): List<ContactSummary> = throw UnsupportedOperationException("db")
        }
        val vm = ContactsHomeViewModel(deps(repository = broken))
        vm.onIntent(ContactsHomeContract.Intent.Started)
        vm.onIntent(ContactsHomeContract.Intent.QueryChanged("a"))
        advanceUntilIdle()
        assertTrue(vm.state.value.contacts.isEmpty())
        assertTrue(vm.state.value.results.isEmpty())
    }

    @Test fun initialsAreTotalOverStrangeNames() {
        val names = listOf(
            "", " ", "   ", "-", ",,,", "---", "A", "a b c d", "😀", "👨‍👩‍👧 Family", "\uD800", "𐀀 x", "\u0000", "ǅ ǆ",
            "李 小龙", "  Asha   Rao  ", "Rao, Asha", "ÅSA", "x".repeat(10_000), "1234", "+91 98765 00001"
        )
        names.forEach { name ->
            val initials = ContactPresentation.initials(name)
            assertTrue("'$name' gave '$initials'", initials.isNotEmpty() && initials.length <= 4)
            assertTrue(ContactPresentation.tintIndex(name) in 0 until ContactPresentation.TINT_COUNT)
        }
        assertEquals("AR", ContactPresentation.initials("Asha Rao"))
        assertEquals("#", ContactPresentation.initials("😀"))
    }

    @Test fun theCollapseRangeNeverDividesByZero() {
        listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { range ->
            listOf(0, 1, 500, Int.MAX_VALUE).forEach { scroll ->
                val progress = DetailCollapse.progress(scroll, range)
                assertTrue("range $range scroll $scroll gave $progress", progress in 0f..1f)
            }
        }
        listOf(0f, -3f, Float.NaN, Float.POSITIVE_INFINITY, 1f, 2f, 9f).forEach { scale ->
            val range = DetailCollapse.range(450f, scale)
            assertTrue("font scale $scale gave $range", range.isFinite() && range > 0f)
        }
        assertEquals(900f, DetailCollapse.range(450f, 3f), 0f)
        assertEquals(450f, DetailCollapse.range(450f, 0.5f), 0f)
        assertEquals(0.5f, DetailCollapse.progress(100, 200f), 0f)
        assertEquals(0f, DetailCollapse.progress(-50, 200f), 0f)
    }

    @Test fun photoSamplingNeverReturnsLessThanOne() {
        listOf(
            Triple(0, 0, 0), Triple(-1, -1, 48), Triple(100, 100, 0), Triple(100, 100, -5), Triple(1, 1, 1000),
            Triple(Int.MAX_VALUE, Int.MAX_VALUE, 1), Triple(4000, 3000, 112), Triple(3000, 4000, 1)
        ).forEach { (w, h, px) ->
            val sample = SuitePhotoSampling.sampleSize(w, h, px)
            assertTrue("$w x $h at $px gave $sample", sample >= 1 && sample and (sample - 1) == 0)
        }
        assertEquals(16, SuitePhotoSampling.sampleSize(4000, 3000, 112))
    }

    @Test fun formatsAreTotalOverStrangeTimes() {
        val now = 1_700_000_000_000L
        listOf(0L, 1L, now, now + 1, now + 400L * 24 * 3600 * 1000, -1L).forEach { millis ->
            assertTrue(ContactFormat.stamp(millis, now).isNotEmpty())
        }
        assertFalse(ContactFormat.stamp(now, now).isEmpty())
    }
}
