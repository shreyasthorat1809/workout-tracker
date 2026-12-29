package io.github.shreyasthorat1809.workoutlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val site = "https://github.com/someone/app/releases"

    @Test fun `reads the version from GitHub's answer`() {
        assertEquals(Release("1.8", 8), releaseAt("$site/tag/v1.8"))
        assertEquals(Release("1.120", 120), releaseAt("$site/tag/v1.120"))
        assertNull("nothing published", releaseAt(site))
        assertNull(releaseAt("$site/tag/v1.8/../../evil"))
        assertNull(releaseAt("https://github.com/login"))
        assertNull(releaseAt(null))
    }

    @Test fun `later means a day, unless a newer version comes out`() {
        val hour = 60 * 60 * 1000L
        val now = 1000 * hour
        val release = Release("1.8", 8)
        assertTrue(shouldAsk(release, 0, 0, now))
        assertFalse(shouldAsk(release, 8, now - 23 * hour, now))
        assertTrue(shouldAsk(release, 8, now - 25 * hour, now))
        assertTrue(shouldAsk(release, 7, now - hour, now))
        assertTrue("the clock was turned back", shouldAsk(release, 8, now + hour, now))
    }
}
