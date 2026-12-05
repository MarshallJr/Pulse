package io.github.marshalljr.pulse.core.data

import kotlinx.serialization.json.Json
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateRepositoryTest {

    @Test
    fun `versions are compared numerically`() {
        assertTrue(UpdateRepository.isNewer("0.5.0", "0.4.0"))
        assertTrue(UpdateRepository.isNewer("v0.10.0", "0.9.3"))
        assertTrue(UpdateRepository.isNewer("1.0", "0.9.9"))
        assertFalse(UpdateRepository.isNewer("0.4.0", "0.4.0"))
        assertFalse(UpdateRepository.isNewer("0.4.0", "0.5.0"))
        assertFalse(UpdateRepository.isNewer("0.5.0", "0.5.0-debug"))
    }

    @Test
    fun `reads the latest release and its apk`() {
        val release = Json.parseToJsonElement(
            """
            {
              "tag_name": "v0.5.0",
              "html_url": "https://github.com/MarshallJr/Pulse/releases/tag/v0.5.0",
              "body": "Mises à jour intégrées",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.test/notes.txt", "size": 10},
                {"name": "Pulse-v0.5.0.apk", "browser_download_url": "https://example.test/Pulse-v0.5.0.apk", "size": 14242920}
              ]
            }
            """.trimIndent(),
        )
        val update: AppUpdate = assertNotNull(UpdateRepository.parseRelease(release))
        assertEquals("0.5.0", update.version)
        assertEquals("https://example.test/Pulse-v0.5.0.apk", update.apkUrl)
        assertEquals(14242920L, update.apkSizeBytes)
    }

    @Test
    fun `a release without apk is ignored`() {
        assertNull(UpdateRepository.parseRelease(Json.parseToJsonElement("""{"tag_name":"v0.5.0","assets":[]}""")))
    }
}
