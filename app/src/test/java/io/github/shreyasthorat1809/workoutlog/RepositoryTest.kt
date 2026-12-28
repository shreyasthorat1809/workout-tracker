package io.github.shreyasthorat1809.workoutlog

import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) // for Android's JSON classes
@Config(sdk = [34], application = android.app.Application::class)
class RepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 1_000_000L
    private val server = FakeServer()
    private val api = Supabase(server) { clock }
    private fun repository() = Repository(api, folder.root) { clock }

    private val monday = LocalDate.of(2026, 12, 28)
    private val sunday = LocalDate.of(2026, 12, 27)
    private val chest = parseParts("c")
    private val back = parseParts("b")

    private suspend fun join(email: String) = api.signUp(email, "password-1")!!
    private fun offline(block: suspend () -> Unit) {
        server.offline = true
        assertThrows(IOException::class.java) { runBlocking { block() } }
        server.offline = false
    }

    @Test fun `a new account answers the questions and finds its data again`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example"))
        assertNull(repository.account.value)
        repository.sync()
        assertNull(repository.account.value!!.settings)
        val settings = Settings(female = true, parts = parseParts("cbr"), mondayFirst = false)
        repository.saveName("Sam")
        repository.saveSettings(settings)
        repository.saveWorkout(monday, chest)
        repository.sync()
        assertFalse(repository.account.value!!.hasUnsent)
        assertTrue(repository.signOut())
        assertNull(repository.session.value)
        assertTrue("nothing personal stays on the phone", folder.root.listFiles()!!.isEmpty())

        val later = repository()
        later.open(api.signIn("a@test.example", "password-1"))
        later.sync()
        assertEquals(Account(mapOf(monday to chest), settings, "Sam"), later.account.value)
    }

    @Test fun `accounts stay apart`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        repository.saveWorkout(monday, chest); repository.sync(); repository.signOut()
        repository.open(join("b@test.example")); repository.sync()
        assertEquals(emptyMap<LocalDate, Set<Part>>(), repository.account.value!!.log)
        repository.saveWorkout(monday, back); repository.sync()
        assertEquals(listOf("c", "b"), server.users.map { it.workouts["$monday"] })
    }

    @Test fun `offline changes survive a restart and are sent later`() = runBlocking {
        val first = repository()
        first.open(join("a@test.example")); first.sync()
        first.saveWorkout(sunday, back); first.sync()
        first.saveWorkout(monday, chest)
        first.saveWorkout(sunday, emptySet())
        offline { first.sync() }

        val restarted = repository()
        assertEquals(mapOf(monday to chest), restarted.account.value!!.log)
        assertEquals(setOf(monday, sunday), restarted.account.value!!.unsentDays)
        restarted.sync()
        assertEquals(mapOf("$monday" to "c"), server.users[0].workouts.toMap())
        assertFalse(restarted.account.value!!.hasUnsent)
    }

    @Test fun `changes from another device arrive without losing unsent ones`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        server.users[0].workouts["$sunday"] = "q"
        repository.saveWorkout(monday, chest)
        repository.sync()
        assertEquals(mapOf(sunday to parseParts("q"), monday to chest), repository.account.value!!.log)
    }

    @Test fun `an edit made while sending is not lost`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        repository.saveWorkout(monday, chest)
        server.before = { if (it.startsWith("POST /rest/v1/workouts")) { server.before = {}; repository.saveWorkout(monday, back) } }
        repository.sync()
        assertEquals(back, repository.account.value!!.log[monday])
        repository.sync()
        assertEquals("b", server.users[0].workouts["$monday"])
        assertFalse(repository.account.value!!.hasUnsent)
    }

    @Test fun `more than a thousand workouts load`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example"))
        repeat(2100) { server.users[0].workouts["${monday.minusDays(it.toLong())}"] = "c" }
        repository.sync()
        assertEquals(2100, repository.account.value!!.log.size)
    }

    @Test fun `sign-in is renewed when it runs out or is refused`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        clock += 3590
        repository.sync()
        assertEquals(1, server.refreshes)
        server.expireAccess()
        repository.sync()
        assertEquals(2, server.refreshes)
        assertNotNull(repository().session.value)
    }

    @Test fun `an ended session signs out but keeps unsent work`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        repository.saveWorkout(monday, chest)
        server.endSessions()
        assertThrows(ServerException::class.java) { runBlocking { repository.sync() } }
        assertNull(repository.session.value)
        repository.open(api.signIn("a@test.example", "password-1")); repository.sync()
        assertEquals("c", server.users[0].workouts["$monday"])
    }

    @Test fun `being offline never signs anyone out`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        clock += 100_000
        offline { repository.sync() }
        assertNotNull(repository.session.value)
    }

    @Test fun `signing out waits for unsent work`() = runBlocking {
        val repository = repository()
        repository.open(join("a@test.example")); repository.sync()
        repository.saveWorkout(monday, chest)
        server.offline = true
        assertFalse(repository.signOut())
        assertNotNull(repository.session.value)
        server.offline = false
        assertTrue(repository.signOut())
        assertEquals("c", server.users[0].workouts["$monday"])
    }

    @Test fun `sign-up says when an email is taken`() = runBlocking {
        server.confirmEmail = true
        assertNull(api.signUp("a@test.example", "password-1"))
        val taken = assertThrows(ServerException::class.java) { runBlocking { api.signUp("a@test.example", "password-2") } }
        assertEquals("email_exists", taken.code)
        val wrong = assertThrows(ServerException::class.java) { runBlocking { api.signIn("a@test.example", "nope") } }
        assertEquals("invalid_credentials", wrong.code)
    }

    @Test fun `a chosen name wins over the one from Google`() = runBlocking {
        val repository = repository()
        val session = join("a@test.example")
        server.users[0].meta.put("name", "Google Name")
        repository.open(session); repository.sync()
        assertEquals("Google Name", repository.account.value!!.name)
        repository.saveName("Sam"); repository.sync()
        server.users[0].meta.put("name", "Google Name")
        repository.sync()
        assertEquals("Sam", repository.account.value!!.name)
    }
}
